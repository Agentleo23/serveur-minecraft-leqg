package fr.leqg.core.admin;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Msg;
import fr.leqg.core.MuteService;
import fr.leqg.core.SpyService;
import fr.leqg.core.TextUtil;
import fr.leqg.core.espace.Espace;
import fr.leqg.core.espace.Espaces;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Le menu administrateur en jeu ({@code /leqg menu}, ou {@code /admin}) : des menus coffre pour gérer les joueurs, le
 * serveur, le monde et la liste blanche. Réservé aux ops (permission {@value #PERM}, vérifiée à chaque clic).
 *
 * <p>Rien ne peut sortir d'un menu : tous les clics et glissés y sont annulés, et les vues d'inventaire sont des
 * copies. Chaque action est écrite dans la console (« [LEQG] Admin Pseudo : … ») et confirmée à l'admin dans le
 * chat. Les actions qui existent déjà en commande passent par elle (mute, /ecoute, leqg diag, leqg reload, chunky,
 * whitelist) : mêmes messages, mêmes journaux, et le mode écoute reste annoncé aux joueurs comme avant.</p>
 */
public final class AdminMenus implements Listener {

    public static final String PERM = "leqg.admin";
    /** Deux clics plus rapprochés sont comptés pour un (double-clic). */
    static final long CLICK_COOLDOWN_MS = 250;
    /** Joueurs affichés au plus (5 rangées) : au-delà, {@code /leqg menu <pseudo>}. */
    static final int MAX_HEADS = 45;

    private final LeqgPlugin plugin;
    private final RestartCountdown countdown;
    private final Map<UUID, Long> lastClick = new HashMap<>();
    /** Maintenance, expulser, bannir, avertir ({@link fr.leqg.core.moderation.Moderation}). */
    private final MenusModeration moderation;
    /** {@code leqg redemarrer} : durée du compte à rebours, puis redémarrer, arrêter ou maintenance. */
    private final MenusRedemarrage redemarrage;

    public AdminMenus(LeqgPlugin plugin, RestartCountdown countdown) {
        this.plugin = plugin;
        this.countdown = countdown;
        this.moderation = new MenusModeration(plugin, this);
        this.redemarrage = new MenusRedemarrage(plugin, this, countdown);
    }

    /** Pour {@link MenusModeration} : le compte à rebours (maintenance puis redémarrage ou arrêt). */
    RestartCountdown countdown() {
        return countdown;
    }

    /** {@code leqg redemarrer} en jeu, sans argument : le menu (durée du compte à rebours, puis la fin). */
    public void ouvrirRedemarrage(Player admin) {
        redemarrage.duree(this::server).open(admin);
    }

    /** Sections que {@code /leqg menu <section>} ouvre directement. */
    static final List<String> SECTIONS = List.of("joueurs", "serveur", "monde", "liste", "maintenance", "redemarrer");

    /**
     * Ouvre le menu principal (section vide), une section ({@link #SECTIONS}, « liste » = liste blanche) ou le menu d'un
     * joueur connecté. @return false si la section n'existe pas et qu'aucun joueur connecté ne porte ce nom
     */
    public boolean open(Player admin, String section) {
        String s = section == null ? "" : section.strip().toLowerCase(Locale.ROOT);
        Menu menu = switch (s) {
            case "", "principal", "accueil" -> main();
            case "joueurs", "joueur" -> players();
            case "serveur" -> server();
            case "monde" -> world();
            case "liste", "liste-blanche", "listeblanche", "whitelist" -> whitelist();
            case "maintenance" -> plugin.moderation() == null ? null : moderation.maintenance(this::main);
            case "redemarrer", "redémarrer", "redemarrage" -> redemarrage.duree(this::server);
            default -> {
                Player target = Bukkit.getPlayerExact(section.strip());
                yield target == null ? null : player(target.getUniqueId());
            }
        };
        if (menu == null) {
            return false;
        }
        menu.open(admin);
        return true;
    }

    /** Arrêt du plugin : les menus ouverts sont fermés (ils ne répondraient plus). */
    public void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
                p.closeInventory();
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Clics : tout est annulé, l'action part au tick suivant
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player admin)) {
            return;
        }
        int raw = event.getRawSlot();
        ClickType click = event.getClick();
        if (raw < 0 || raw >= menu.size() || !Menu.pressesButton(click) || !menu.hasAction(raw)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastClick.get(admin.getUniqueId());
        if (last != null && now - last < CLICK_COOLDOWN_MS) {
            return;
        }
        lastClick.put(admin.getUniqueId(), now);
        // jamais d'ouverture ni de fermeture d'inventaire pendant l'événement de clic (règle de Bukkit)
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!admin.isOnline() || admin.getOpenInventory().getTopInventory().getHolder(false) != menu) {
                return;
            }
            if (!admin.hasPermission(PERM)) {
                admin.closeInventory();
                plugin.msg().send(admin, "<red>Tu n'as plus la permission d'utiliser le menu admin.");
                return;
            }
            try {
                menu.click(admin, raw, click);
            } catch (Throwable t) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Erreur dans le menu admin (" + menu.id() + ")", t);
                plugin.msg().send(admin, "<red>Erreur interne : <white><e></white> (voir la console)",
                        Msg.p("e", t.getClass().getSimpleName() + ": " + t.getMessage()));
            }
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Menu) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        lastClick.remove(p.getUniqueId());
        if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
            p.closeInventory();
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Menu principal
    // ════════════════════════════════════════════════════════════

    private Menu main() {
        return new Menu("principal", 3, "<dark_red>⚙ Menu admin</dark_red> <dark_gray>— LEQG", null, m -> {
            int online = Bukkit.getOnlinePlayers().size();
            m.set(10, Menu.button(Material.PLAYER_HEAD, "<yellow><b>Joueurs",
                    "<gray>" + TextUtil.count(online, "joueur en ligne", "joueurs en ligne"), "",
                    "<gray>Se téléporter, faire venir, mode de jeu,", "<gray>soigner, voir l'inventaire, muter,",
                    "<gray>expulser, bannir, écouter.", "", "<yellow>Clic : ouvrir"), (a, c) -> players().open(a));
            List<String> serverLore = new ArrayList<>();
            if (countdown.isActive()) {
                serverLore.add("<gold>⏳ " + Menu.esc(capitalize(countdown.describe())));
                serverLore.add("");
            }
            serverLore.addAll(List.of("<gray>Redémarrage programmé, sauvegarde,", "<gray>diagnostic, rechargement de LEQG,",
                    "<gray>TPS et mémoire.", "", "<yellow>Clic : ouvrir"));
            m.set(12, Menu.button(ItemStack.of(Material.COMPARATOR), "<aqua><b>Serveur", serverLore),
                    (a, c) -> server().open(a));
            m.set(14, Menu.button(Material.GRASS_BLOCK, "<green><b>Monde", "<gray>Jour, nuit, météo, difficulté"
                    + (chunky() != null ? "," : "."), chunky() != null ? "<gray>pré-génération (Chunky)." : "", "",
                    "<yellow>Clic : ouvrir"), (a, c) -> world().open(a));
            int listed = Bukkit.getWhitelistedPlayers().size();
            m.set(16, Menu.button(Material.WRITABLE_BOOK, "<gold><b>Liste blanche",
                    Bukkit.hasWhitelist() ? "<green>Activée" : "<red>Désactivée</red> <gray>(tout le monde peut entrer)",
                    "<gray>" + TextUtil.count(listed, "joueur inscrit", "joueurs inscrits"), "",
                    "<yellow>Clic : ouvrir"), (a, c) -> whitelist().open(a));
            if (plugin.moderation() != null) {
                m.set(20, moderation.bouton(), (a, c) -> moderation.maintenance(this::main).open(a));
            }
            spyButton(m, 22, null);
            m.set(26, closeButton(), (a, c) -> a.closeInventory());
        });
    }

    /**
     * Le bouton du mode écoute (menu principal : tout le serveur ; menu d'un joueur : ce joueur). Il passe par la
     * commande /ecoute : mêmes messages, même journal, même indicateur, et les joueurs en restent prévenus à la
     * connexion (règlement de transparence).
     */
    private void spyButton(Menu m, int slot, @Nullable Player target) {
        if (!plugin.isModuleActive("chat")) {
            m.set(slot, Menu.button(Material.GRAY_DYE, "<gray>🎧 Mode écoute indisponible",
                    "<dark_gray>Le module chat n'a pas démarré", "<dark_gray>(voir leqg diag chat)."));
            return;
        }
        m.set(slot, spyItem(m, target), (a, c) -> {
            SpyService.SpyState st = plugin.spy().get(a.getUniqueId());
            if (target == null) {
                run(a, st.mode() == SpyService.Mode.OFF ? "ecoute tout" : "ecoute off",
                        st.mode() == SpyService.Mode.OFF ? "active le mode écoute (tout le serveur)" : "arrête le mode écoute");
            } else {
                Player t = Bukkit.getPlayer(target.getUniqueId());
                if (t == null) {
                    gone(a, target.getName());
                    return;
                }
                if (t.equals(a)) {
                    self(a);
                    return;
                }
                boolean listening = st.mode() == SpyService.Mode.TARGET && t.getUniqueId().equals(st.target());
                run(a, listening ? "ecoute off" : "ecoute " + t.getName(),
                        listening ? "arrête d'écouter " + t.getName() : "écoute " + t.getName());
            }
            m.render();
        });
    }

    /** Le bouton du mode écoute selon l'état de l'admin qui regarde le menu. */
    private ItemStack spyItem(Menu m, @Nullable Player target) {
        Player viewer = viewerOf(m);
        SpyService.SpyState st = viewer == null ? SpyService.SpyState.OFF : plugin.spy().get(viewer.getUniqueId());
        if (target == null) {
            return switch (st.mode()) {
                case OFF -> Menu.button(Material.SCULK_SENSOR, "<dark_aqua>🎧 Mode écoute : désactivé",
                        "<gray>Entendre tout le vocal et lire tout le", "<gray>chat, pour la modération. Les joueurs",
                        "<gray>en sont prévenus à chaque connexion.", "", "<yellow>Clic : écouter tout le serveur");
                case ALL -> Menu.glow(Menu.button(Material.SCULK_SENSOR, "<aqua>🎧 Mode écoute : tout le serveur",
                        "<gray>Tu lis tout le chat et entends", "<gray>tout le vocal.", "", "<yellow>Clic : arrêter l'écoute"));
                case TARGET -> {
                    Player t = st.target() == null ? null : Bukkit.getPlayer(st.target());
                    yield Menu.glow(Menu.button(Material.SCULK_SENSOR, "<aqua>🎧 Mode écoute : "
                                    + (t == null ? "un joueur" : Menu.esc(t.getName())),
                            "<gray>Tu lis ses messages et entends sa", "<gray>voix, où qu'il soit.", "",
                            "<yellow>Clic : arrêter l'écoute"));
                }
            };
        }
        String n = Menu.esc(target.getName());
        boolean listening = st.mode() == SpyService.Mode.TARGET && target.getUniqueId().equals(st.target());
        if (listening) {
            return Menu.glow(Menu.button(Material.SCULK_SENSOR, "<aqua>🎧 Tu écoutes " + n,
                    "<gray>Tu lis ses messages et entends sa", "<gray>voix, où qu'il soit.", "", "<yellow>Clic : arrêter l'écoute"));
        }
        List<String> lore = new ArrayList<>(List.of("<gray>Lire ses messages et entendre sa voix,",
                "<gray>où qu'il soit (mode écoute : les joueurs", "<gray>en sont prévenus à chaque connexion)."));
        if (st.mode() == SpyService.Mode.ALL) {
            lore.add("<gray>(Tu écoutes déjà tout le serveur.)");
        }
        lore.add("");
        lore.add("<yellow>Clic : n'écouter que lui");
        return Menu.button(ItemStack.of(Material.SCULK_SENSOR), "<dark_aqua>🎧 Écouter " + n, lore);
    }

    // ════════════════════════════════════════════════════════════
    //  Joueurs
    // ════════════════════════════════════════════════════════════

    private Menu players() {
        return new Menu("joueurs", 6, "<dark_green>Joueurs</dark_green> <dark_gray>— menu admin", null, m -> {
            List<Player> list = new ArrayList<>(Bukkit.getOnlinePlayers());
            list.sort(Comparator.comparing(p -> p.getName().toLowerCase(Locale.ROOT)));
            for (int i = 0; i < list.size() && i < MAX_HEADS; i++) {
                Player p = list.get(i);
                List<String> lore = new ArrayList<>(playerInfo(p));
                lore.add("");
                lore.add("<yellow>Clic : gérer ce joueur");
                UUID id = p.getUniqueId();
                m.set(i, head(p, "<yellow>" + Menu.esc(p.getName()), lore), (a, c) -> {
                    Player t = Bukkit.getPlayer(id);
                    if (t == null) {
                        gone(a, p.getName());
                        m.render();
                        return;
                    }
                    player(id).open(a);
                });
            }
            if (list.size() > MAX_HEADS) {
                m.set(47, Menu.button(Material.PAPER, "<gray>… et " + (list.size() - MAX_HEADS) + " autres",
                        "<gray>Pour eux : <white>/leqg menu \\<pseudo>"));
            }
            m.set(45, backButton(), (a, c) -> main().open(a));
            m.set(49, closeButton(), (a, c) -> a.closeInventory());
            m.set(53, Menu.button(Material.CLOCK, "<gray>Actualiser"), (a, c) -> m.render());
        });
    }

    /** Lignes d'information sur un joueur (liste et menu du joueur). */
    private List<String> playerInfo(Player p) {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Mode de jeu : <white>" + MenuTexts.gameMode(p.getGameMode()));
        AttributeInstance maxHealth = p.getAttribute(Attribute.MAX_HEALTH);
        long max = Math.round(maxHealth == null ? 20 : maxHealth.getValue());
        lore.add("<gray>Vie : <white>" + (long) Math.ceil(p.getHealth()) + "/" + max + "</white> · Faim : <white>"
                + p.getFoodLevel() + "/20");
        Location l = p.getLocation();
        lore.add("<gray>Monde : <white>" + MenuTexts.dimension(p.getWorld().getEnvironment(), Menu.esc(p.getWorld().getName()))
                + "</white> <dark_gray>(" + Menu.esc(p.getWorld().getName()) + ")");
        lore.add("<gray>Position : <white>X " + l.getBlockX() + ", Y " + l.getBlockY() + ", Z " + l.getBlockZ());
        lore.add("<gray>Ping : <white>" + p.getPing() + " ms");
        MuteService.Mute mute = plugin.mutes().get(p.getUniqueId()).orElse(null);
        if (mute != null) {
            lore.add("<red>🔇 Muet " + muteUntil(mute));
        }
        if (p.isOp()) {
            lore.add("<gold>★ Op (admin)");
        }
        return lore;
    }

    private static String muteUntil(MuteService.Mute mute) {
        if (mute.until() <= 0) {
            return "jusqu'à nouvel ordre";
        }
        long left = Math.max(1, (mute.until() - System.currentTimeMillis() + 59_999) / 60_000);
        return "encore " + TextUtil.count(left, "minute", "minutes");
    }

    private Menu player(UUID id) {
        Player first = Bukkit.getPlayer(id);
        String name = first == null ? "?" : first.getName();
        return new Menu("joueur", 5, "<dark_green>" + Menu.esc(name) + "</dark_green> <dark_gray>— menu admin", id, m -> {
            Player t = Bukkit.getPlayer(id);
            if (t == null) {
                m.set(13, Menu.button(Material.BARRIER, "<red>" + Menu.esc(name) + " n'est plus connecté"));
                m.set(36, backButton(), (a, c) -> players().open(a));
                m.set(40, closeButton(), (a, c) -> a.closeInventory());
                return;
            }
            String n = Menu.esc(t.getName());
            m.set(4, head(t, "<yellow>" + n, playerInfo(t)));

            m.set(10, Menu.button(Material.ENDER_PEARL, "<aqua>Aller vers " + n, "<gray>Tu es téléporté à côté de lui."),
                    (a, c) -> onTarget(a, id, true, x -> {
                        String refus = autreEspace(a, x, true);
                        if (refus == null) {
                            refus = refusJeu(a, x);
                        }
                        if (refus != null) {
                            plugin.msg().send(a, refus, Msg.p("n", x.getName()));
                            return;
                        }
                        a.teleport(x.getLocation());
                        done(a, "s'est téléporté vers " + x.getName(), "Te voilà à côté de <white><n></white>.",
                                Msg.p("n", x.getName()));
                    }));
            m.set(11, Menu.button(Material.LEAD, "<aqua>Faire venir " + n, "<gray>Il est téléporté près de toi",
                    "<gray>(il en est prévenu)."), (a, c) -> onTarget(a, id, true, x -> {
                String refus = autreEspace(a, x, false);
                if (refus == null) {
                    refus = refusJeu(a, x);
                }
                if (refus != null) {
                    plugin.msg().send(a, refus, Msg.p("n", x.getName()));
                    return;
                }
                x.teleport(a.getLocation());
                plugin.msg().send(x, "<gray>Un admin (<white><a></white>) t'a fait venir près de lui.", Msg.p("a", a.getName()));
                done(a, "a fait venir " + x.getName(), "<white><n></white> est près de toi.", Msg.p("n", x.getName()));
            }));
            m.set(13, Menu.button(Material.GOLDEN_APPLE, "<green>Soigner et nourrir",
                    "<gray>Vie, faim et air au maximum, feu", "<gray>éteint (il en est prévenu)."),
                    (a, c) -> onTarget(a, id, false, x -> {
                        heal(x);
                        if (!x.equals(a)) {
                            plugin.msg().send(x, "<green>❤ Un admin t'a soigné et nourri.");
                        }
                        done(a, "a soigné et nourri " + x.getName(), "<white><n></white> est soigné et nourri.",
                                Msg.p("n", x.getName()));
                        m.render();
                    }));
            int effects = t.getActivePotionEffects().size();
            m.set(14, Menu.button(Material.MILK_BUCKET, "<green>Retirer ses effets",
                    effects == 0 ? "<gray>Aucun effet en cours." : "<gray>" + TextUtil.count(effects, "effet en cours", "effets en cours")
                            + " (potions, poison…)."), (a, c) -> onTarget(a, id, false, x -> {
                int count = x.getActivePotionEffects().size();
                x.clearActivePotionEffects();
                if (count > 0 && !x.equals(a)) {
                    plugin.msg().send(x, "<gray>Un admin a retiré tes effets.");
                }
                done(a, "a retiré les effets de " + x.getName() + " (" + count + ")", count == 0
                        ? "<white><n></white> n'avait aucun effet."
                        : "<white><n></white> : " + TextUtil.count(count, "effet retiré", "effets retirés") + ".",
                        Msg.p("n", x.getName()));
                m.render();
            }));
            m.set(15, Menu.button(Material.CHEST, "<gold>Voir son inventaire", "<gray>Lecture seule : rien ne peut être pris."),
                    (a, c) -> onTarget(a, id, false, x -> {
                        log(a, "regarde l'inventaire de " + x.getName());
                        inventoryView(x.getUniqueId()).open(a);
                    }));
            m.set(16, Menu.button(Material.ENDER_CHEST, "<dark_purple>Voir son coffre de l'Ender",
                    "<gray>Lecture seule : rien ne peut être pris."), (a, c) -> onTarget(a, id, false, x -> {
                log(a, "regarde le coffre de l'Ender de " + x.getName());
                enderView(x.getUniqueId()).open(a);
            }));

            gameModeButton(m, 19, t, GameMode.SURVIVAL, Material.IRON_SWORD);
            gameModeButton(m, 20, t, GameMode.CREATIVE, Material.GRASS_BLOCK);
            gameModeButton(m, 21, t, GameMode.ADVENTURE, Material.MAP);
            gameModeButton(m, 22, t, GameMode.SPECTATOR, Material.ENDER_EYE);
            spyButton(m, 24, t);

            muteButtons(m, t);
            if (plugin.moderation() != null) {
                m.set(32, Menu.button(Material.IRON_DOOR, "<red>Expulser " + n, "<gray>Il est déconnecté (écran avec la",
                        "<gray>raison) et peut revenir tout de suite.", "", "<yellow>Clic : choisir la raison"),
                        (a, c) -> onTarget(a, id, true, x -> moderation.expulser(id).open(a)));
                m.set(33, Menu.button(Material.ANVIL, "<red>Bannir " + n, "<gray>Pour un temps ou définitivement :",
                        "<gray>il voit la raison et le temps restant.", "<gray>Pour lever : <white>/unban " + n, "",
                        "<yellow>Clic : choisir la durée"), (a, c) -> onTarget(a, id, true, x -> moderation.bannir(id).open(a)));
                m.set(34, Menu.button(Material.YELLOW_DYE, "<gold>Avertir " + n, "<gray>Titre, message et son ;",
                        "<gray>noté dans ses sanctions.", "", "<yellow>Clic : choisir la raison"),
                        (a, c) -> onTarget(a, id, true, x -> moderation.avertir(id).open(a)));
                m.set(35, Menu.button(Material.BOOK, "<gray>Ses sanctions", "<gray>Avertissements, expulsions, bans,",
                        "<gray>mutes (dans le chat).", "", "<yellow>Clic : afficher"), (a, c) -> {
                    a.closeInventory();
                    run(a, "sanctions " + t.getName(), "affiche les sanctions de " + t.getName());
                });
            }

            m.set(36, backButton(), (a, c) -> players().open(a));
            m.set(40, closeButton(), (a, c) -> a.closeInventory());
            m.set(44, Menu.button(Material.CLOCK, "<gray>Actualiser"), (a, c) -> m.render());
        });
    }

    private void gameModeButton(Menu m, int slot, Player t, GameMode mode, Material icon) {
        String name = MenuTexts.gameMode(mode);
        UUID id = t.getUniqueId();
        boolean current = t.getGameMode() == mode;
        ItemStack item = Menu.button(icon, (current ? "<green>▶ " : "<white>") + "Mode " + name,
                current ? "<green>Son mode actuel" : "<yellow>Clic : passer en mode " + name);
        m.set(slot, current ? Menu.glow(item) : item, current ? null : (a, c) -> onTarget(a, id, false, x -> {
            x.setGameMode(mode);
            if (!x.equals(a)) {
                plugin.msg().send(x, "<gray>Un admin t'a mis en <white>mode <m></white>.", Msg.p("m", name));
            }
            done(a, "a mis " + x.getName() + " en mode " + name, "<white><n></white> est en mode <white><m></white>.",
                    Msg.p("n", x.getName()), Msg.p("m", name));
            m.render();
        }));
    }

    private void muteButtons(Menu m, Player t) {
        if (!plugin.isModuleActive("chat")) {
            m.set(28, Menu.button(Material.GRAY_DYE, "<gray>Mute indisponible", "<dark_gray>Le module chat n'a pas démarré."));
            return;
        }
        String n = Menu.esc(t.getName());
        UUID id = t.getUniqueId();
        MuteService.Mute mute = plugin.mutes().get(id).orElse(null);
        if (mute != null) {
            List<String> lore = new ArrayList<>();
            lore.add("<red>🔇 Muet " + muteUntil(mute));
            if (!mute.reason().isBlank()) {
                lore.add("<gray>Raison : <white>" + Menu.esc(mute.reason()));
            }
            lore.add("");
            lore.add("<yellow>Clic : lui rendre la parole (chat et vocal)");
            m.set(28, Menu.button(ItemStack.of(Material.LIME_DYE), "<green>Rendre la parole à " + n, lore),
                    (a, c) -> onTarget(a, id, true, x -> {
                        run(a, "unmute " + x.getName(), "rend la parole à " + x.getName());
                        m.render();
                    }));
            return;
        }
        String[][] choices = {{"10m", "10 minutes"}, {"1h", "1 heure"}, {"", "jusqu'à nouvel ordre"}};
        Material[] icons = {Material.ORANGE_DYE, Material.RED_DYE, Material.BLACK_DYE};
        for (int i = 0; i < choices.length; i++) {
            String arg = choices[i][0];
            String label = choices[i][1];
            m.set(28 + i, Menu.button(icons[i], "<gold>🔇 Muter " + label, "<gray>Chat écrit et vocal coupés",
                    "<gray>(il en est prévenu)."), (a, c) -> onTarget(a, id, true, x -> {
                run(a, ("mute " + x.getName() + " " + arg).strip(), "rend muet " + x.getName() + " (" + label + ")");
                m.render();
            }));
        }
    }

    /** Vue en lecture seule de l'inventaire d'un joueur (copie : armure, main secondaire, barre d'objets). */
    private Menu inventoryView(UUID id) {
        Player first = Bukkit.getPlayer(id);
        String name = first == null ? "?" : first.getName();
        // titre court : un titre trop long déborde du coffre (« lecture seule » est dans le livre en bas à droite)
        return new Menu("inventaire", 6, "<dark_gray>Inventaire de " + Menu.esc(name), id, m -> {
            Player t = Bukkit.getPlayer(id);
            if (t != null) {
                PlayerInventory inv = t.getInventory();
                for (int i = 0; i < 27; i++) {
                    m.set(i, copy(inv.getItem(9 + i)));
                }
                for (int i = 0; i < 9; i++) {
                    m.set(27 + i, copy(inv.getItem(i)));
                }
                m.set(36, piece(inv.getHelmet(), "Casque"));
                m.set(37, piece(inv.getChestplate(), "Plastron"));
                m.set(38, piece(inv.getLeggings(), "Jambières"));
                m.set(39, piece(inv.getBoots(), "Bottes"));
                m.set(40, piece(inv.getItemInOffHand(), "Main secondaire"));
            } else {
                m.set(22, Menu.button(Material.BARRIER, "<red>" + Menu.esc(name) + " n'est plus connecté"));
            }
            m.set(44, Menu.button(Material.BOOK, "<gray>Lecture seule", "<gray>En haut : l'inventaire, puis la barre",
                    "<gray>d'objets ; en bas : l'armure et la", "<gray>main secondaire. Rien ne peut être pris."));
            m.set(45, backButton(), (a, c) -> openPlayerOrList(a, id));
            m.set(49, closeButton(), (a, c) -> a.closeInventory());
            m.set(53, Menu.button(Material.CLOCK, "<gray>Actualiser"), (a, c) -> m.render());
        });
    }

    /** Vue en lecture seule du coffre de l'Ender d'un joueur (copie). */
    private Menu enderView(UUID id) {
        Player first = Bukkit.getPlayer(id);
        String name = first == null ? "?" : first.getName();
        String title = name.length() <= 10 ? "Coffre de l'Ender de " + Menu.esc(name) : Menu.esc(name) + " : coffre de l'Ender";
        return new Menu("ender", 4, "<dark_purple>" + title, id, m -> {
            Player t = Bukkit.getPlayer(id);
            if (t != null) {
                for (int i = 0; i < 27 && i < t.getEnderChest().getSize(); i++) {
                    m.set(i, copy(t.getEnderChest().getItem(i)));
                }
            } else {
                m.set(13, Menu.button(Material.BARRIER, "<red>" + Menu.esc(name) + " n'est plus connecté"));
            }
            m.set(27, backButton(), (a, c) -> openPlayerOrList(a, id));
            m.set(31, closeButton(), (a, c) -> a.closeInventory());
            m.set(34, Menu.button(Material.BOOK, "<gray>Lecture seule", "<gray>Une copie de son coffre de l'Ender :",
                    "<gray>rien ne peut être pris."));
            m.set(35, Menu.button(Material.CLOCK, "<gray>Actualiser"), (a, c) -> m.render());
        });
    }

    /** Pour {@link MenusModeration} : le menu du joueur (ou la liste s'il est parti). */
    void ouvrirJoueur(Player admin, UUID id) {
        openPlayerOrList(admin, id);
    }

    /** Pour {@link MenusModeration} : la confirmation « Oui / Non ». */
    Menu confirmer(String question, String yes, List<String> details, java.util.function.Consumer<Player> onYes,
                   java.util.function.Supplier<Menu> back) {
        return confirm(question, yes, details, onYes, back);
    }

    /** Pour {@link MenusModeration} : la ligne de la console « Admin Pseudo : … ». */
    void journaliser(Player admin, String what) {
        log(admin, what + " (menu admin)");
    }

    private void openPlayerOrList(Player admin, UUID id) {
        if (Bukkit.getPlayer(id) != null) {
            player(id).open(admin);
        } else {
            players().open(admin);
        }
    }

    private static @Nullable ItemStack copy(@Nullable ItemStack item) {
        return item == null || item.getType().isAir() ? null : item.clone();
    }

    private static ItemStack piece(@Nullable ItemStack item, String what) {
        ItemStack c = copy(item);
        return c != null ? c : Menu.button(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "<gray>" + what + " : rien");
    }

    private static void heal(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setExhaustion(0f);
        p.setFireTicks(0);
        p.setFreezeTicks(0);
        p.setRemainingAir(p.getMaximumAir());
    }

    // ════════════════════════════════════════════════════════════
    //  Serveur
    // ════════════════════════════════════════════════════════════

    private Menu server() {
        return new Menu("serveur", 4, "<dark_aqua>Serveur</dark_aqua> <dark_gray>— menu admin", null, m -> {
            m.set(4, Menu.button(ItemStack.of(Material.BEACON), "<aqua><b>État du serveur", serverInfo()),
                    (a, c) -> m.render());

            RestartCountdown.End end = countdown.end();
            String word = end.word();
            int[] minutes = {1, 5, 10, 15};
            for (int i = 0; i < minutes.length; i++) {
                int min = minutes[i];
                List<String> lore = new ArrayList<>(List.of("<gray>Compte à rebours annoncé à tout le monde",
                        "<gray>(chat, barre en haut de l'écran, son).",
                        end == RestartCountdown.End.ARRET ? "<gray>À la fin : sauvegarde, puis le serveur s'arrête."
                                : "<gray>À la fin : sauvegarde, puis le serveur redémarre.",
                        end == RestartCountdown.End.ARRET ? "<gray>S'il ne repart pas tout seul : « Démarrer » (panneau)."
                                : "<gray>Minestrator le relance tout seul (nouvelle version prise)."));
                if (countdown.isActive()) {
                    lore.add("<gold>Remplace le compte à rebours en cours.");
                }
                lore.add("");
                lore.add("<yellow>Clic : lancer");
                ItemStack clock = Menu.button(ItemStack.of(Material.CLOCK, min), "<gold>" + word + " dans "
                        + TextUtil.count(min, "minute", "minutes"), lore);
                m.set(10 + i, clock, (a, c) -> {
                    long previous = countdown.start(min * 60L, "", a.getName());
                    done(a, "lance le compte à rebours : " + countdown.describe()
                                    + (previous >= 0 ? " (remplace le précédent)" : ""),
                            "Compte à rebours lancé : <white><e></white>.", Msg.p("e", countdown.describe()));
                    m.render();
                });
            }
            if (countdown.isActive()) {
                List<String> lore = new ArrayList<>();
                lore.add("<gray>En cours : <white>" + Menu.esc(countdown.describe()));
                lore.add("<gray>Demandé par <white>" + Menu.esc(countdown.requestedBy()));
                if (!countdown.reason().isEmpty()) {
                    lore.add("<gray>Raison : <white>" + Menu.esc(countdown.reason()));
                }
                lore.add("");
                lore.add("<yellow>Clic : annuler (annoncé à tout le monde)");
                m.set(15, Menu.button(ItemStack.of(Material.RED_CONCRETE), "<red><b>Annuler le compte à rebours", lore),
                        (a, c) -> {
                            if (countdown.cancel(a.getName())) {
                                done(a, "annule le compte à rebours", "Compte à rebours annulé.");
                            }
                            m.render();
                        });
            } else {
                m.set(15, Menu.button(Material.GRAY_DYE, "<gray>Aucun compte à rebours",
                        "<dark_gray>Lance-en un avec les horloges."));
            }
            m.set(16, Menu.button(Material.COMPASS, "<gold>Choisir : redémarrer, arrêter, maintenance",
                    "<gray>Durée du compte à rebours, puis ce qui",
                    "<gray>se passe à la fin (aussi <white>/leqg redemarrer</white>).",
                    "<gray>Avec une raison, dans le chat ou la console :", "<white>leqg redemarrer 30m mise à jour",
                    "<white>leqg redemarrer 10m maintenance 1h", "", "<yellow>Clic : ouvrir"),
                    (a, c) -> redemarrage.duree(this::server).open(a));

            m.set(19, Menu.button(Material.CHEST_MINECART, "<green>Sauvegarder maintenant", "<gray>Le monde (save-all) et l'état de",
                    "<gray>LEQG (mutes, réglages des joueurs)."), (a, c) -> {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "save-all");
                if (plugin.state().isLoadFailed()) {
                    log(a, "sauvegarde le monde (save-all) ; état LEQG non écrit (mode sécurité)");
                    plugin.msg().send(a, "<yellow>Monde sauvegardé.</yellow> <red>Mode sécurité : l'état de LEQG (data.yml)"
                            + " n'est pas écrit</red> <gray>(voir /leqg diag partie).");
                } else {
                    plugin.state().save(false);
                    done(a, "sauvegarde le monde (save-all) et l'état de LEQG", "Monde et état de LEQG sauvegardés.");
                }
            });
            m.set(21, Menu.button(Material.SPYGLASS, "<aqua>Diagnostic", "<gray>Lance <white>leqg diag</white> : le bilan",
                    "<gray>s'affiche dans le chat (le menu se ferme)."), (a, c) -> {
                a.closeInventory();
                run(a, "leqg diag", "lance le diagnostic (leqg diag)");
            });
            m.set(23, Menu.button(Material.REPEATER, "<aqua>Recharger LEQG", "<gray>Relit les fichiers de réglages",
                    "<gray>de plugins/LEQG (<white>leqg reload</white>)."), (a, c) -> {
                run(a, "leqg reload", "recharge LEQG (leqg reload)");
                m.render();
            });
            if (plugin.moderation() != null) {
                m.set(25, moderation.bouton(), (a, c) -> moderation.maintenance(this::server).open(a));
            }
            m.set(27, backButton(), (a, c) -> main().open(a));
            m.set(31, closeButton(), (a, c) -> a.closeInventory());
        });
    }

    private List<String> serverInfo() {
        double[] tps = Bukkit.getTPS();
        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory();
        List<String> lore = new ArrayList<>();
        lore.add("<gray>TPS : <white>" + MenuTexts.tps(tps[0]) + "</white> <dark_gray>(" + MenuTexts.tpsVerdict(tps[0]) + ")");
        lore.add("<dark_gray>sur 5 et 15 min : " + MenuTexts.tps(tps[1]) + " · " + MenuTexts.tps(tps[2]) + " — 20 = parfait");
        lore.add("<gray>Mémoire : <white>" + MenuTexts.memory(used, rt.maxMemory()));
        lore.add("<gray>Joueurs : <white>" + Bukkit.getOnlinePlayers().size() + " en ligne / " + Bukkit.getMaxPlayers());
        lore.add("<gray>Allumé depuis : <white>" + MenuTexts.uptime(ManagementFactory.getRuntimeMXBean().getUptime()));
        lore.add("<gray>Version : <white>LEQG " + Menu.esc(plugin.getPluginMeta().getVersion()) + "</white> · Minecraft <white>"
                + Menu.esc(Bukkit.getMinecraftVersion()));
        if (countdown.isActive()) {
            lore.add("<gold>⏳ " + Menu.esc(capitalize(countdown.describe())));
        }
        lore.add("");
        lore.add("<yellow>Clic : actualiser");
        return lore;
    }

    // ════════════════════════════════════════════════════════════
    //  Monde
    // ════════════════════════════════════════════════════════════

    /**
     * Le monde du jour, de la nuit et de la météo : celui de l'admin s'il est à la surface de la survie, sinon le monde
     * principal (jamais un monde des mini-jeux : leur temps et leur météo sont réglés par le module).
     */
    private static World surface(Player admin) {
        World w = admin.getWorld();
        return w.getEnvironment() == World.Environment.NORMAL && !Espaces.isMiniJeux(w) ? w : Bukkit.getWorlds().getFirst();
    }

    private Menu world() {
        return new Menu("monde", 4, "<dark_green>Monde</dark_green> <dark_gray>— menu admin", null, m -> {
            Player viewer = viewerOf(m);
            World w = viewer == null ? Bukkit.getWorlds().getFirst() : surface(viewer);
            String weather = w.isThundering() ? "orage" : w.hasStorm() ? "pluie" : "beau temps";
            m.set(4, Menu.button(Material.FILLED_MAP, "<green><b>" + MenuTexts.dimension(w.getEnvironment(), Menu.esc(w.getName()))
                            + "</b> <dark_gray>(" + Menu.esc(w.getName()) + ")",
                    "<gray>Il fait <white>" + MenuTexts.timeOfDay(w.getTime()) + "</white>, météo : <white>" + weather,
                    "<gray>Difficulté : <white>" + MenuTexts.difficulty(w.getDifficulty())));

            m.set(10, Menu.button(Material.SUNFLOWER, "<yellow>Jour", "<gray>Le matin se lève (comme « time set day »)."),
                    (a, c) -> {
                        World x = surface(a);
                        x.setTime(1000);
                        done(a, "met le jour (" + x.getName() + ")", "C'est le matin.");
                        m.render();
                    });
            m.set(11, Menu.button(Material.BLACK_BED, "<blue>Nuit", "<gray>La nuit tombe (comme « time set night »)."),
                    (a, c) -> {
                        World x = surface(a);
                        x.setTime(13000);
                        done(a, "met la nuit (" + x.getName() + ")", "La nuit tombe.");
                        m.render();
                    });
            m.set(13, Menu.button(Material.DANDELION, "<yellow>Beau temps", "<gray>Fin de la pluie et de l'orage."),
                    (a, c) -> {
                        World x = surface(a);
                        weather(x, false, false);
                        done(a, "met le beau temps (" + x.getName() + ")", "Beau temps.");
                        m.render();
                    });
            m.set(14, Menu.button(Material.WATER_BUCKET, "<aqua>Pluie", "<gray>Il pleut (il neige en montagne)."),
                    (a, c) -> {
                        World x = surface(a);
                        weather(x, true, false);
                        done(a, "fait pleuvoir (" + x.getName() + ")", "Il pleut.");
                        m.render();
                    });
            m.set(15, Menu.button(Material.LIGHTNING_ROD, "<dark_aqua>Orage", "<gray>Pluie et éclairs."), (a, c) -> {
                World x = surface(a);
                weather(x, true, true);
                done(a, "lance un orage (" + x.getName() + ")", "Orage !");
                m.render();
            });

            difficultyButton(m, 19, w, Difficulty.PEACEFUL, Material.POPPY);
            difficultyButton(m, 20, w, Difficulty.EASY, Material.WOODEN_SWORD);
            difficultyButton(m, 21, w, Difficulty.NORMAL, Material.IRON_SWORD);
            difficultyButton(m, 22, w, Difficulty.HARD, Material.DIAMOND_SWORD);

            chunkyButton(m, 24, w);
            m.set(27, backButton(), (a, c) -> main().open(a));
            m.set(31, closeButton(), (a, c) -> a.closeInventory());
        });
    }

    /**
     * Météo comme la commande « weather » de Minecraft : durée tirée au hasard comme dans le jeu (beau temps : 10 min
     * à 2 h 30 ; pluie : 10 à 20 min ; orage : 3 à 13 min). Le temps de « beau temps forcé » d'un ancien
     * « weather clear » est remis à zéro d'abord, sinon le jeu arrêterait aussitôt la pluie.
     */
    static void weather(World w, boolean rain, boolean thunder) {
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        w.setClearWeatherDuration(0);
        w.setStorm(rain);
        w.setThundering(thunder);
        if (!rain) {
            w.setClearWeatherDuration(12000 + r.nextInt(168001));
        } else {
            int d = thunder ? 3600 + r.nextInt(12001) : 12000 + r.nextInt(12001);
            w.setWeatherDuration(d);
            if (thunder) {
                w.setThunderDuration(d);
            }
        }
    }

    private void difficultyButton(Menu m, int slot, World w, Difficulty d, Material icon) {
        String name = MenuTexts.difficulty(d);
        boolean current = w.getDifficulty() == d;
        ItemStack item = Menu.button(icon, (current ? "<green>▶ " : "<white>") + "Difficulté " + name,
                current ? "<green>Difficulté actuelle" : "<yellow>Clic : passer en " + name,
                "<dark_gray>Surface, Nether et End ; gardée", "<dark_gray>quand le serveur redémarre.");
        m.set(slot, current ? Menu.glow(item) : item, current ? null : (a, c) -> {
            for (World x : Bukkit.getWorlds()) {
                if (!Espaces.isMiniJeux(x)) {
                    x.setDifficulty(d); // la survie ; les mondes des mini-jeux gardent la leur
                }
            }
            done(a, "met la difficulté " + name, "Difficulté : <white><d></white>.", Msg.p("d", name));
            m.render();
        });
    }

    /** Chunky (pré-génération), s'il est là : son API dit si une pré-génération tourne ; les boutons passent par ses commandes. */
    private void chunkyButton(Menu m, int slot, World w) {
        Object api = chunky();
        if (api == null) {
            return;
        }
        Boolean running = chunkyRunning(api, w.getName());
        if (Boolean.TRUE.equals(running)) {
            m.set(slot, Menu.button(Material.IRON_PICKAXE, "<gold>Pré-génération : en cours",
                    "<gray>Chunky prépare le terrain de " + Menu.esc(w.getName()) + ".", "",
                    "<yellow>Clic : mettre en pause (chunky pause)"), (a, c) -> {
                run(a, "chunky pause", "met la pré-génération en pause (chunky pause)");
                m.render();
            });
        } else {
            m.set(slot, Menu.button(Material.STONE_PICKAXE, "<gray>Pré-génération : arrêtée",
                    "<gray>Aucune pré-génération en cours (ou en pause).", "",
                    "<yellow>Clic : reprendre (chunky continue)"), (a, c) -> {
                run(a, "chunky continue", "reprend la pré-génération (chunky continue)");
                m.render();
            });
        }
    }

    /** L'API de Chunky (service Bukkit), ou null si Chunky n'est pas là. */
    private static @Nullable Object chunky() {
        Plugin p = Bukkit.getPluginManager().getPlugin("Chunky");
        if (p == null || !p.isEnabled()) {
            return null;
        }
        try {
            Class<?> type = Class.forName("org.popcraft.chunky.api.ChunkyAPI", false, p.getClass().getClassLoader());
            return Bukkit.getServicesManager().load(type);
        } catch (Throwable t) {
            return null;
        }
    }

    private static @Nullable Boolean chunkyRunning(Object api, String world) {
        try {
            Method m = api.getClass().getMethod("isRunning", String.class);
            return (Boolean) m.invoke(api, world);
        } catch (Throwable t) {
            return null;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Liste blanche
    // ════════════════════════════════════════════════════════════

    private Menu whitelist() {
        return new Menu("liste", 6, "<gold>Liste blanche</gold> <dark_gray>— menu admin", null, m -> {
            boolean on = Bukkit.hasWhitelist();
            List<OfflinePlayer> listed = new ArrayList<>(Bukkit.getWhitelistedPlayers());
            listed.sort(Comparator.comparing(o -> o.getName() == null ? "" : o.getName().toLowerCase(Locale.ROOT)));
            m.set(4, Menu.button(on ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                    on ? "<green><b>Liste blanche activée" : "<red><b>Liste blanche désactivée",
                    on ? "<gray>Seuls les inscrits (et les ops) entrent." : "<gray>Tout le monde peut entrer !",
                    "<gray>" + TextUtil.count(listed.size(), "joueur inscrit", "joueurs inscrits"), "",
                    on ? "<yellow>Clic : la désactiver (confirmation)" : "<yellow>Clic : l'activer (confirmation)"),
                    (a, c) -> confirm(on ? "Désactiver la liste blanche ?" : "Activer la liste blanche ?",
                            on ? "Oui, la désactiver" : "Oui, l'activer",
                            on ? List.of("<gray>Tout le monde pourra entrer.")
                                    : List.of("<gray>Seuls les inscrits et les ops pourront", "<gray>entrer."),
                            b -> {
                                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), on ? "whitelist off" : "whitelist on");
                                done(b, on ? "désactive la liste blanche" : "active la liste blanche",
                                        on ? "Liste blanche désactivée : tout le monde peut entrer."
                                                : "Liste blanche activée : seuls les inscrits et les ops entrent.");
                                whitelist().open(b);
                            }, this::whitelist).open(a));

            for (int i = 0; i < listed.size() && i < 27; i++) {
                OfflinePlayer o = listed.get(i);
                String name = o.getName() == null ? o.getUniqueId().toString() : o.getName();
                UUID id = o.getUniqueId();
                m.set(9 + i, head(o, "<white>" + Menu.esc(name), List.of(o.isOnline() ? "<green>En ligne" : "<gray>Hors ligne",
                        "", "<yellow>Clic : le retirer (confirmation)")), (a, c) -> confirm("Retirer " + name + " ?",
                        "Oui, le retirer", List.of("<gray>Il ne pourra plus entrer tant que la", "<gray>liste blanche est activée."),
                        b -> {
                            OfflinePlayer x = Bukkit.getOfflinePlayer(id);
                            if (x.getName() != null) {
                                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "whitelist remove " + x.getName());
                            } else {
                                x.setWhitelisted(false);
                            }
                            done(b, "retire " + name + " de la liste blanche", "<white><n></white> est retiré de la liste blanche.",
                                    Msg.p("n", name));
                            whitelist().open(b);
                        }, this::whitelist).open(a));
            }
            if (listed.size() > 27) {
                m.set(35, Menu.button(Material.PAPER, "<gray>… et " + (listed.size() - 27) + " autres",
                        "<gray>Liste complète : <white>whitelist list</white> dans la console."));
            }
            List<Player> outside = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.isWhitelisted()) {
                    outside.add(p);
                }
            }
            outside.sort(Comparator.comparing(p -> p.getName().toLowerCase(Locale.ROOT)));
            if (outside.isEmpty()) {
                m.set(40, Menu.button(Material.LIME_STAINED_GLASS_PANE, "<green>Tous les joueurs en ligne sont inscrits",
                        "<gray>Pour inscrire un ami pas encore venu :", "<white>whitelist add \\<pseudo></white> <gray>dans la console."));
            }
            for (int i = 0; i < outside.size() && i < 9; i++) {
                Player p = outside.get(i);
                String name = p.getName();
                m.set(36 + i, head(p, "<yellow>" + Menu.esc(name) + " <gray>(pas inscrit)", List.of("<gray>Connecté, mais pas dans la liste.",
                        "", "<green>Clic : l'inscrire")), (a, c) -> {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "whitelist add " + name);
                    done(a, "inscrit " + name + " dans la liste blanche", "<white><n></white> est inscrit dans la liste blanche.",
                            Msg.p("n", name));
                    m.render();
                });
            }
            m.set(45, backButton(), (a, c) -> main().open(a));
            m.set(49, closeButton(), (a, c) -> a.closeInventory());
        });
    }

    // ════════════════════════════════════════════════════════════
    //  Confirmation, boutons communs, journal
    // ════════════════════════════════════════════════════════════

    /** Menu « Oui / Non » avant une action qu'on ne peut pas défaire d'un clic (expulser, bannir, liste blanche). */
    private Menu confirm(String question, String yes, List<String> details, java.util.function.Consumer<Player> onYes,
                         java.util.function.Supplier<Menu> back) {
        return new Menu("confirmation", 3, "<dark_red>" + Menu.esc(question), null, m -> {
            m.set(4, Menu.button(ItemStack.of(Material.PAPER), "<white>" + Menu.esc(question), details));
            m.set(11, Menu.button(Material.LIME_CONCRETE, "<green><b>" + Menu.esc(yes)), (a, c) -> onYes.accept(a));
            m.set(15, Menu.button(Material.RED_CONCRETE, "<red><b>Non, annuler"), (a, c) -> {
                plugin.msg().send(a, "<gray>Rien n'a été fait.");
                back.get().open(a);
            });
        });
    }

    private static ItemStack backButton() {
        return Menu.button(Material.ARROW, "<gray>← Retour");
    }

    private static ItemStack closeButton() {
        return Menu.button(Material.BARRIER, "<red>Fermer");
    }

    /** Tête d'un joueur (nom personnalisé : une tête nommée afficherait sinon « Tête de … »). */
    private static ItemStack head(OfflinePlayer who, String nameMiniMessage, List<String> lore) {
        ItemStack item = Menu.button(ItemStack.of(Material.PLAYER_HEAD), nameMiniMessage, lore);
        item.editMeta(SkullMeta.class, meta -> {
            if (who instanceof Player online) {
                meta.setPlayerProfile(online.getPlayerProfile());
            } else {
                meta.setOwningPlayer(who);
            }
            meta.customName(Msg.mm("<!i>" + nameMiniMessage));
        });
        return item;
    }

    /** L'admin qui a ouvert ce menu (pour le dessiner selon son monde et son mode écoute), ou null. */
    private static @Nullable Player viewerOf(Menu m) {
        return m.viewer() == null ? null : Bukkit.getPlayer(m.viewer());
    }

    /**
     * Action sur un joueur encore connecté ; {@code notSelf} : refusée sur soi-même (téléportation, expulsion,
     * bannissement, mute, écoute).
     */
    private void onTarget(Player admin, UUID id, boolean notSelf, java.util.function.Consumer<Player> action) {
        Player t = Bukkit.getPlayer(id);
        if (t == null) {
            OfflinePlayer o = Bukkit.getOfflinePlayer(id);
            gone(admin, o.getName() == null ? "Ce joueur" : o.getName());
            players().open(admin);
            return;
        }
        if (notSelf && t.equals(admin)) {
            self(admin);
            return;
        }
        action.accept(t);
    }

    /**
     * Une téléportation d'un espace à l'autre (survie ↔ mini-jeux) ne passe jamais par ce menu : elle ferait passer
     * des affaires sans le coffre de survie. null si les deux joueurs sont dans le même espace, sinon le refus
     * ({@code <n>} = le joueur visé).
     *
     * @param aller true pour « Aller vers », false pour « Faire venir »
     */
    /** Loup-Garou (§ 7.6) : un admin qui joue ne se téléporte pas vers un participant, ni ne le fait venir. */
    private @Nullable String refusJeu(Player admin, Player target) {
        fr.leqg.social.CalqueJeu c = plugin.calqueJeu();
        if (c.joue(admin.getUniqueId()) && c.joue(target.getUniqueId())) {
            return "<red>🐺 Tu joues au Loup-Garou avec <white><n></white></red> <gray>: pas de téléportation entre joueurs"
                    + " de la partie.";
        }
        return null;
    }

    static @Nullable String autreEspace(Player admin, Player target, boolean aller) {
        Espace a = Espaces.of(admin);
        Espace t = Espaces.of(target);
        if (a == t) {
            return null;
        }
        return aideAutreEspace(t == Espace.MINIJEUX, aller);
    }

    /** Texte du refus (logique pure, testée). */
    static String aideAutreEspace(boolean targetInGames, boolean aller) {
        if (targetInGames) {
            return aller ? "<yellow><n> est aux mini-jeux</yellow> <gray>: pour l'y rejoindre, tape <white>/minijeux</white>"
                    + " (tes affaires de survie sont mises de côté, comme pour tout le monde).</gray>"
                    : "<yellow><n> est aux mini-jeux</yellow> <gray>: renvoie-le d'abord en survie avec <white>/leqg minijeux"
                    + " renvoyer <n></white> (il retrouve ses affaires), puis fais-le venir.</gray>";
        }
        return aller ? "<yellow><n> est en survie et toi aux mini-jeux</yellow> <gray>: rentre d'abord avec"
                + " <white>/survie</white>.</gray>"
                : "<yellow><n> est en survie et toi aux mini-jeux</yellow> <gray>: rentre d'abord avec <white>/survie</white>"
                + " pour le faire venir.</gray>";
    }

    private void gone(Player admin, @Nullable String name) {
        plugin.msg().send(admin, "<gray><white><n></white> n'est plus connecté.", Msg.p("n", name == null ? "Ce joueur" : name));
    }

    private void self(Player admin) {
        plugin.msg().send(admin, "<gray>C'est toi 😉 : choisis un autre joueur.");
    }

    /** Une commande existante, lancée par l'admin lui-même (elle lui répond), et notée dans la console. */
    private void run(Player admin, String command, String what) {
        log(admin, what + " depuis le menu");
        admin.performCommand(command);
    }

    /** Action faite : une ligne dans la console et une confirmation dans le chat de l'admin. */
    private void done(Player admin, String what, String confirmation, TagResolver... resolvers) {
        log(admin, what);
        plugin.msg().send(admin, "<green>✔ " + confirmation, resolvers);
    }

    private void log(Player admin, String what) {
        plugin.getLogger().info(MenuTexts.logLine(admin.getName(), what));
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
