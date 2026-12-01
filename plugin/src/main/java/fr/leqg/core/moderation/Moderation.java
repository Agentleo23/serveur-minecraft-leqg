package fr.leqg.core.moderation;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import com.destroystokyo.paper.profile.PlayerProfile;
import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import io.papermc.paper.ban.BanListType;
import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.connection.PlayerConnection;
import io.papermc.paper.connection.PlayerLoginConnection;
import io.papermc.paper.event.connection.PlayerConnectionValidateLoginEvent;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.BanEntry;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.ban.ProfileBanList;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * La modération du QG : maintenance ({@link Maintenance}), expulsions, bans (temporaires ou définitifs), avertissements,
 * journal des sanctions ({@link Journal}), et les beaux écrans de déconnexion aux couleurs du QG ({@link Ecran}) : ceux
 * de LEQG, mais aussi ceux de Minecraft (liste blanche, ban, serveur plein, inactivité, /minecraft:kick), remplacés à la
 * volée par leur version en français.
 *
 * <p>Les bans vont dans la liste de bans de Minecraft (banned-players.json, avec date de fin) : ils tiennent même sans
 * LEQG, et Minecraft les lève tout seul à la fin. Démarre avant les modules, même en mode sécurité (ses fichiers sont
 * les siens : moderation.yml, sanctions.yml, etat-maintenance.yml).</p>
 */
public final class Moderation implements Listener {

    public static final String PERM_ADMIN = "leqg.admin";
    public static final String PERM_MODERATION = "leqg.moderation";

    private static final Sound SON_AVERTISSEMENT = Sound.sound(Key.key("minecraft:block.note_block.didgeridoo"),
            Sound.Source.MASTER, 1f, 0.8f);
    /** Remplacé par le message d'origine (composant) dans l'écran « refus ». */
    private static final String MARQUE_MESSAGE = "LEQGMESSAGEORIGINE";

    private final LeqgPlugin plugin;
    private final Journal journal;
    private final Maintenance maintenance;
    private volatile ReglagesModeration reglages = ReglagesModeration.defauts();

    public Moderation(LeqgPlugin plugin) {
        this.plugin = plugin;
        this.journal = new Journal(new File(plugin.getDataFolder(), "sanctions.yml"),
                w -> plugin.getLogger().warning("⚠ " + w));
        this.maintenance = new Maintenance(plugin, this);
    }

    /** Démarrage : réglages, journal, état de la maintenance, écouteurs et commandes. */
    public void enable() {
        reload();
        journal.charger();
        maintenance.demarrer();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        CommandesModeration.enregistrer(plugin, this);
    }

    /** /leqg reload : relit moderation.yml. */
    public void reload() {
        YamlConfiguration cfg = plugin.loadModuleConfig(ReglagesModeration.FICHIER);
        List<String> avertissements = new ArrayList<>();
        reglages = ReglagesModeration.lire(cfg, w -> {
            avertissements.add(w);
            plugin.getLogger().warning("⚠ " + w);
        });
        plugin.configFiles().setValueWarnings(ReglagesModeration.FICHIER, avertissements);
    }

    public void disable() {
        maintenance.arreter();
    }

    public ReglagesModeration reglages() {
        return reglages;
    }

    public Maintenance maintenance() {
        return maintenance;
    }

    public Journal journal() {
        return journal;
    }

    /**
     * La commande /maintenance (pour {@code leqg maintenance off|etat|autoriser|retirer}, qui lui passe la main : mêmes
     * réponses).
     */
    public fr.leqg.core.command.LeqgCommand commandeMaintenance() {
        return new CommandesModeration.MaintenanceCommande(plugin, this);
    }

    /** « Pseudo » ou « la console » (journal des sanctions, auteur de la maintenance). */
    public static String auteur(CommandSender s) {
        return nom(s);
    }

    // ════════════════════════════════════════════════════════════
    //  Écrans
    // ════════════════════════════════════════════════════════════

    /** Un écran de moderation.yml dans le cadre commun du QG. */
    public Component ecran(String cle, Map<String, String> valeurs) {
        return Msg.mm(Ecran.composer(reglages.cadre(), reglages.ecran(cle), valeurs, discord()));
    }

    /** Un texte MiniMessage (l'au revoir de l'arrêt, par exemple) placé dans le cadre commun du QG. */
    public Component cadre(String texteMiniMessage) {
        return Msg.mm(Ecran.composer(reglages.cadre(), List.of(texteMiniMessage), Map.of(), discord()));
    }

    /** L'écran « refus » autour d'un message de Minecraft (gardé tel quel : le jeu le traduit). */
    Component ecranRefus(Component origine) {
        String texte = Ecran.composer(reglages.cadre(), reglages.ecran("refus"), Map.of("message", MARQUE_MESSAGE), discord());
        return Msg.mm(texte.replace(MARQUE_MESSAGE, "<leqg_origine>"), Placeholder.component("leqg_origine", origine));
    }

    private String discord() {
        String d = plugin.getConfig().getString("discord", "");
        return d == null ? "" : d;
    }

    /** L'écran d'un ban de la liste de Minecraft (le nôtre ou un /minecraft:ban). */
    Component ecranBan(BanEntry<?> e) {
        String raison = raisonVisible(e.getReason());
        String par = parVisible(e.getSource());
        Date exp = e.getExpiration();
        if (exp == null) {
            return ecran("ban-definitif", Map.of("raison", raison, "par", par));
        }
        long now = System.currentTimeMillis();
        long fin = exp.getTime();
        long debut = e.getCreated() == null ? now : e.getCreated().getTime();
        return ecran("ban-temporaire", Map.of("raison", raison, "par", par,
                "duree", Temps.enLettres(Math.max(1, Math.round((fin - debut) / 1000.0))), "reste", Temps.restant(fin, now),
                "fin", Temps.date(Instant.ofEpochMilli(fin), Instant.ofEpochMilli(now))));
    }

    /** La raison d'un ban telle que montrée : vide pour celle, en anglais, que Minecraft met par défaut. */
    static String raisonVisible(@Nullable String raison) {
        if (raison == null || raison.isBlank()) {
            return "";
        }
        String r = raison.strip();
        return r.equalsIgnoreCase("Banned by an operator.") || r.equalsIgnoreCase("Banned by an operator") ? "" : r;
    }

    /** Qui a sanctionné, tel que montré au joueur : la console devient « l'admin ». */
    static String parVisible(@Nullable String source) {
        if (source == null || source.isBlank()) {
            return "l'admin";
        }
        String s = source.strip();
        return switch (s.toLowerCase(java.util.Locale.ROOT)) {
            case "server", "console", "la console", "rcon", "@", "(unknown)" -> "l'admin";
            default -> s;
        };
    }

    /** « La console » pour la console (journal, console), le pseudo sinon. */
    static String nom(CommandSender s) {
        CommandSender r = reel(s);
        if (r instanceof Player) {
            return r.getName();
        }
        return r instanceof org.bukkit.command.BlockCommandSender || r instanceof org.bukkit.entity.minecart.CommandMinecart
                ? "un bloc de commande" : "la console";
    }

    /** Celui qui a vraiment tapé la commande : pour « /execute as … run ban … », celui qui a lancé /execute. */
    static CommandSender reel(CommandSender s) {
        CommandSender r = s;
        for (int i = 0; i < 8 && r instanceof org.bukkit.command.ProxiedCommandSender px; i++) {
            r = px.getCaller();
        }
        return r;
    }

    // ════════════════════════════════════════════════════════════
    //  Qui peut sanctionner qui
    // ════════════════════════════════════════════════════════════

    /**
     * Un admin : op ou permission leqg.admin (un joueur hors ligne : op). La console et RCON sont admins ; un bloc de
     * commande ne l'est pas (il ne peut pas sanctionner un admin : pas de piège sur une plaque de pression).
     */
    static boolean admin(CommandSender s) {
        CommandSender r = reel(s);
        if (r instanceof org.bukkit.command.ConsoleCommandSender || r instanceof org.bukkit.command.RemoteConsoleCommandSender) {
            return true;
        }
        return r instanceof Player && (r.isOp() || r.hasPermission(PERM_ADMIN));
    }

    static boolean admin(OfflinePlayer o) {
        Player p = o.getPlayer();
        return o.isOp() || (p != null && p.hasPermission(PERM_ADMIN));
    }

    /** null si {@code par} peut sanctionner {@code cible}, sinon le refus (MiniMessage, {@code <n>} = la cible). */
    public @Nullable String refus(CommandSender par, OfflinePlayer cible) {
        if ((reel(par) instanceof Player p && p.getUniqueId().equals(cible.getUniqueId()))
                || (par instanceof Player q && q.getUniqueId().equals(cible.getUniqueId()))) {
            return "<gray>Tu ne peux pas te sanctionner toi-même 😉";
        }
        if (admin(cible) && !admin(par)) {
            return "<red><white><n></white> est admin : seul un autre admin peut le sanctionner.";
        }
        return null;
    }

    // ════════════════════════════════════════════════════════════
    //  Sanctions
    // ════════════════════════════════════════════════════════════

    /** Expulse un joueur connecté (écran « expulsion »), le note et l'annonce. */
    public void expulser(CommandSender par, Player cible, String raison) {
        String r = nettoyer(raison);
        journal.noter(cible.getUniqueId(), cible.getName(), Journal.Type.EXPULSION, nom(par), r, 0, true);
        cible.kick(ecran("expulsion", Map.of("par", par instanceof Player ? par.getName() : "l'admin", "raison", r)));
        plugin.getLogger().info("[Modération] " + nom(par) + " a expulsé " + cible.getName() + (r.isEmpty() ? "" : " : " + r));
        if (reglages.annonceExpulsion()) {
            plugin.msg().broadcast("<gold>✖ <white><n></white> a été expulsé du QG.", Msg.p("n", cible.getName()));
        }
    }

    /**
     * Bannit un joueur (connu du serveur, en ligne ou non) : liste de bans de Minecraft (avec date de fin si
     * {@code secondes} > 0), journal, départ avec l'écran du ban s'il est connecté, annonce.
     */
    public void bannir(CommandSender par, OfflinePlayer cible, long secondes, String raison) {
        String r = nettoyer(raison);
        String pseudo = cible.getName() == null ? cible.getUniqueId().toString() : cible.getName();
        Instant fin = secondes > 0 ? Instant.now().plusSeconds(Math.min(Temps.MAX_SECONDES, secondes)) : null;
        PlayerProfile profil = cible.getPlayerProfile();
        ProfileBanList liste = Bukkit.getBanList(BanListType.PROFILE);
        BanEntry<?> entree = liste.addBan(profil, r.isEmpty() ? null : r, fin, nom(par));
        journal.noter(cible.getUniqueId(), pseudo, Journal.Type.BAN, nom(par), r, fin == null ? 0 : fin.toEpochMilli(), true);
        Player p = cible.getPlayer();
        if (p != null) {
            p.kick(entree != null ? ecranBan(entree) : ecran("ban-definitif", Map.of("raison", r, "par", nom(par))));
        }
        String duree = fin == null ? "définitivement" : "pour " + Temps.enLettres(secondes);
        plugin.getLogger().info("[Modération] " + nom(par) + " a banni " + pseudo + " " + duree + (r.isEmpty() ? "" : " : " + r));
        if (reglages.annonceBan()) {
            plugin.msg().broadcast("<red>⛔ <white><n></white> a été banni du QG <d>.", Msg.p("n", pseudo), Msg.p("d", duree));
        }
    }

    /** Lève le ban d'un pseudo. @return le pseudo débanni, ou null s'il n'était pas banni */
    public @Nullable String debannir(CommandSender par, String pseudo) {
        ProfileBanList liste = Bukkit.getBanList(BanListType.PROFILE);
        for (BanEntry<?> e : liste.getEntries()) {
            if (e.getBanTarget() instanceof PlayerProfile pr && pr.getName() != null && pr.getName().equalsIgnoreCase(pseudo)) {
                liste.pardon(pr);
                if (pr.getId() != null) {
                    journal.noter(pr.getId(), pr.getName(), Journal.Type.DEBAN, nom(par), "", 0, true);
                }
                plugin.getLogger().info("[Modération] " + nom(par) + " a levé le ban de " + pr.getName() + ".");
                return pr.getName();
            }
        }
        return null;
    }

    /**
     * Avertit un joueur : titre, message et son s'il est connecté, sinon à sa prochaine connexion. Noté dans le
     * journal ; seuils automatiques de moderation.yml (désactivés par défaut). @return le nombre d'avertissements
     */
    public int avertir(CommandSender par, OfflinePlayer cible, String raison) {
        String r = nettoyer(raison);
        String pseudo = cible.getName() == null ? cible.getUniqueId().toString() : cible.getName();
        Player p = cible.getPlayer();
        journal.noter(cible.getUniqueId(), pseudo, Journal.Type.AVERTISSEMENT, nom(par), r, 0, p != null);
        int n = journal.avertissements(cible.getUniqueId()).size();
        if (p != null) {
            montrerAvertissement(p, par instanceof Player ? par.getName() : "l'admin", r, n);
        }
        plugin.getLogger().info("[Modération] " + nom(par) + " a averti " + pseudo + " (avertissement n° " + n + ")"
                + (r.isEmpty() ? "" : " : " + r) + (p == null ? " — hors ligne : il le verra à sa prochaine connexion" : ""));
        if (reglages.annonceAvertissement()) {
            plugin.msg().broadcast("<gold>⚠ <white><n></white> a reçu un avertissement.", Msg.p("n", pseudo));
        }
        seuils(cible, n);
        return n;
    }

    /** Sanctions automatiques après plusieurs avertissements (moderation.yml, « sanctions.seuils »). */
    private void seuils(OfflinePlayer cible, int n) {
        ReglagesModeration rg = reglages;
        if (!rg.seuilsActifs() || admin(cible)) {
            return;
        }
        CommandSender auto = Bukkit.getConsoleSender();
        String raison = TextUtil.count(n, "avertissement", "avertissements") + " (sanction automatique)";
        if (n >= rg.seuilBan()) {
            bannir(auto, cible, rg.dureeBanSeuil(), raison);
        } else if (n >= rg.seuilExpulsion() && cible.getPlayer() != null) {
            expulser(auto, cible.getPlayer(), raison);
        }
    }

    private void montrerAvertissement(Player p, String par, String raison, int numero) {
        // titre court (« Attention ! ») et raison raccourcie : rien ne déborde ni ne passe sous le tableau de droite,
        // même sur un petit écran ; le détail complet est dans le chat juste en dessous
        p.showTitle(Title.title(Msg.mm("<gold>Attention !"),
                Msg.mm(raison.isEmpty() ? "<gray>Avertissement de <white><p>" : "<white><r>",
                        Msg.p("p", par), Msg.p("r", raccourcir(raison, 24))),
                Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(4), Duration.ofMillis(750))));
        p.playSound(SON_AVERTISSEMENT, Sound.Emitter.self());
        Map<String, String> v = Map.of("par", par, "raison", raison, "avertissements", String.valueOf(numero));
        String sep = reglages.cadre().separateur();
        Msg.deliver(p, Msg.mm(sep));
        for (String ligne : reglages.ecran("avertissement")) {
            String l = Ecran.remplir(ligne, v);
            if (l != null) {
                Msg.deliver(p, Msg.mm(l));
            }
        }
        Msg.deliver(p, Msg.mm(sep));
    }

    /** Longueur maximale d'une raison (au-delà, elle est coupée). */
    public static final int RAISON_MAX = 200;

    /**
     * Une raison propre : sans codes de couleur « § » ni caractères de contrôle (qui changeraient l'écran du joueur),
     * espaces resserrés, {@value #RAISON_MAX} caractères au plus. Les balises MiniMessage, elles, sont toujours
     * échappées à l'affichage.
     */
    public static String nettoyer(@Nullable String raison) {
        if (raison == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(raison.length());
        for (int i = 0; i < raison.length(); i++) {
            char c = raison.charAt(i);
            if (c == '\u00a7') {
                i++; // le code qui suit (« §c ») part avec
                continue;
            }
            b.append(Character.isISOControl(c) ? ' ' : c);
        }
        String r = b.toString().replaceAll("\\s+", " ").strip();
        return r.length() > RAISON_MAX ? r.substring(0, RAISON_MAX).stripTrailing() : r;
    }

    /** Coupe un texte trop long pour un sous-titre (« … » au bout). */
    static String raccourcir(String texte, int max) {
        String t = texte.strip();
        return t.length() <= max ? t : t.substring(0, max - 1).stripTrailing() + "…";
    }

    // ════════════════════════════════════════════════════════════
    //  Écouteurs
    // ════════════════════════════════════════════════════════════

    /** Maintenance : la porte est fermée à ceux qui ne sont ni ops ni autorisés. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED || !maintenance.fermee()) {
            return;
        }
        if (maintenance.autoriseA(event.getUniqueId(), event.getName())) {
            return;
        }
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, maintenance.ecran());
    }

    /** Les refus de Minecraft (ban, liste blanche, serveur plein…) avec le bel écran du QG. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onValidateLogin(PlayerConnectionValidateLoginEvent event) {
        if (event.isAllowed()) {
            return;
        }
        try {
            Component ecran = ecranDeRefus(profil(event.getConnection()), event.getKickMessage());
            if (ecran != null) {
                event.kickMessage(ecran);
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Écran de refus de connexion", t);
        }
    }

    private static @Nullable PlayerProfile profil(PlayerConnection c) {
        if (c instanceof PlayerLoginConnection l) {
            PlayerProfile p = l.getAuthenticatedProfile();
            return p != null ? p : l.getUnsafeProfile();
        }
        if (c instanceof PlayerConfigurationConnection cc) {
            return cc.getProfile();
        }
        return null;
    }

    private @Nullable Component ecranDeRefus(@Nullable PlayerProfile profil, @Nullable Component origine) {
        if (profil != null) {
            BanEntry<?> e = Bukkit.getBanList(BanListType.PROFILE).getBanEntry(profil);
            if (e != null) {
                return ecranBan(e);
            }
            if (Bukkit.hasWhitelist() && profil.getId() != null) {
                OfflinePlayer o = Bukkit.getOfflinePlayer(profil.getId());
                if (!o.isWhitelisted() && !o.isOp()) {
                    return ecran("liste-blanche", Map.of("pseudo", profil.getName() == null ? "?" : profil.getName()));
                }
            }
        }
        int enLigne = Bukkit.getOnlinePlayers().size();
        if (enLigne >= Bukkit.getMaxPlayers()) {
            return ecran("serveur-plein", Map.of("joueurs", TextUtil.count(enLigne, "joueur", "joueurs")));
        }
        return origine == null ? null : ecranRefus(origine);
    }

    /**
     * /minecraft:kick (ou /kick si le nôtre n'a pas pu remplacer celui de Minecraft) vient d'être tapé : la commande
     * expulse dans le même tick, avec la cause « PLUGIN » comme n'importe quel plugin. On le repère donc à la commande.
     */
    private volatile String kickVanillaPar;

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommandeJoueur(org.bukkit.event.player.PlayerCommandPreprocessEvent event) {
        reperer(event.getMessage(), event.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommandeConsole(org.bukkit.event.server.ServerCommandEvent event) {
        reperer(event.getCommand(), "l'admin");
    }

    /** RCON (sa propre liste d'écouteurs : il ne passe pas par ServerCommandEvent). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommandeRcon(org.bukkit.event.server.RemoteServerCommandEvent event) {
        reperer(event.getCommand(), "l'admin");
    }

    private void reperer(String commande, String par) {
        String c = commande == null ? "" : commande.strip().toLowerCase(java.util.Locale.ROOT);
        if (c.startsWith("/")) {
            c = c.substring(1);
        }
        if (c.startsWith("minecraft:kick ")) {
            kickVanillaPar = par;
            Bukkit.getScheduler().runTask(plugin, () -> kickVanillaPar = null); // seulement pour cette commande
        }
    }

    /** Les déconnexions de Minecraft (/minecraft:kick, inactivité, liste blanche, ban…) en français. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        Player p = event.getPlayer();
        try {
            Component nouveau = switch (event.getCause()) {
                case PLUGIN, KICKED -> {
                    // /minecraft:kick : cause « KICKED » dans Paper 26.3 (ou « PLUGIN », repéré par la commande tapée)
                    String par = kickVanillaPar;
                    Component r0 = event.reason();
                    boolean vanilla = event.getCause() == PlayerKickEvent.Cause.KICKED || par != null
                            || (r0 instanceof TranslatableComponent t && t.key().equals("multiplayer.disconnect.kicked"));
                    if (!vanilla) {
                        yield null; // un départ voulu par un plugin (LEQG compris) garde son message
                    }
                    String r = texteLibre(r0);
                    journal.noter(p.getUniqueId(), p.getName(), Journal.Type.EXPULSION,
                            par == null ? "commande Minecraft" : par, r, 0, true);
                    plugin.getLogger().info("[Modération] " + p.getName() + " expulsé par la commande de Minecraft"
                            + (r.isEmpty() ? "" : " : " + r));
                    yield ecran("expulsion", Map.of("par", par == null ? "l'admin" : par, "raison", r));
                }
                case IDLING -> ecran("inactif", Map.of());
                case WHITELIST -> ecran("liste-blanche", Map.of("pseudo", p.getName()));
                case BANNED -> {
                    BanEntry<?> e = Bukkit.getBanList(BanListType.PROFILE).getBanEntry(p.getPlayerProfile());
                    yield e != null ? ecranBan(e) : ecran("ban-definitif", Map.of());
                }
                case DUPLICATE_LOGIN -> ecran("ailleurs", Map.of());
                default -> null;
            };
            if (nouveau != null) {
                event.reason(nouveau);
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Écran de déconnexion de " + p.getName(), t);
        }
    }

    /**
     * Le texte d'une raison donnée à /minecraft:kick (vide pour le message par défaut de Minecraft, « Kicked by an
     * operator », qui est une traduction).
     */
    static String texteLibre(@Nullable Component c) {
        if (c == null || c instanceof TranslatableComponent) {
            return "";
        }
        String t = Msg.plain(c).strip();
        if (c instanceof TextComponent && t.equalsIgnoreCase("Kicked by an operator")) {
            return "";
        }
        return t;
    }

    /** Arrivée : avertissements reçus hors ligne, et la barre de la maintenance qui commence. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        maintenance.connexion(p);
        List<Journal.Sanction> aMontrer = journal.aMontrer(p.getUniqueId());
        if (aMontrer.isEmpty()) {
            return;
        }
        UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player x = Bukkit.getPlayer(id);
            if (x == null) {
                return;
            }
            int n = journal.avertissements(id).size();
            if (aMontrer.size() > 1) {
                plugin.msg().send(x, "<gold>Pendant ton absence, tu as reçu <n>.",
                        Msg.p("n", TextUtil.count(aMontrer.size(), "avertissement", "avertissements")));
            }
            Journal.Sanction s = aMontrer.getLast();
            montrerAvertissement(x, parVisible(s.par()), s.raison(), n);
        }, 60L);
    }

    /** La liste des serveurs pendant la maintenance (la version de LEQG est ajoutée ensuite, à la priorité HIGH). */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPing(PaperServerListPingEvent event) {
        if (!maintenance.fermee()) {
            return;
        }
        try {
            ReglagesModeration rg = reglages;
            Component motd = Msg.mm(rg.motdLigne1()).append(Component.newline())
                    .append(Msg.mm(rg.motdLigne2(), Msg.p("temps", maintenance.tempsMotd())));
            event.motd(LegacyComponentSerializer.legacySection().deserialize(
                    LegacyComponentSerializer.legacySection().serialize(motd)));
            if (rg.versionRouge()) {
                event.setVersion(rg.version());
                event.setProtocolVersion(-1);
            }
        } catch (RuntimeException e) {
            // la liste des serveurs ne doit jamais casser
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Diagnostic
    // ════════════════════════════════════════════════════════════

    /** Une ligne de leqg diag : la maintenance (et un problème du journal s'il y en a un). */
    public void diagnose(Diagnostics d) {
        if (maintenance.active()) {
            d.info("⚒ Maintenance ACTIVE depuis " + Temps.dateCourte(maintenance.etat().debut()) + " (par "
                    + maintenance.par() + ", " + maintenance.descriptionCourte() + ") : seuls les ops et "
                    + TextUtil.count(maintenance.autorises().size(), "autorisé", "autorisés") + " entrent."
                    + " « maintenance off » pour rouvrir");
        } else {
            d.ok("Maintenance : désactivée (tout le monde peut entrer)");
        }
        if (journal.probleme() != null) {
            d.warn(journal.probleme());
        }
    }

    /** Pour /sanctions : les lignes d'un joueur, avec ce qui est en cours (ban, mute). */
    List<String> historique(OfflinePlayer o) {
        List<String> out = new ArrayList<>();
        for (Journal.Sanction s : journal.de(o.getUniqueId())) {
            out.add(Journal.ligne(s));
        }
        return out;
    }
}
