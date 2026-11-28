package fr.leqg.progression;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.GameState;
import fr.leqg.core.ItemSpec;
import fr.leqg.core.Keys;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.Sanctuary;
import fr.leqg.core.event.ChapterChangeEvent;
import fr.leqg.core.event.ChunkUnlockEvent;
import fr.leqg.core.event.RequestCompleteEvent;
import fr.leqg.core.event.VictoryEvent;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.boss.DragonBattle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Module « progression » : Sanctuaire, Cœur et offrandes, chapitres et rites, HUD, journal, victoire.
 * Voir docs/dev/SPEC.md §5.
 *
 * <p>Tout se passe sur le thread principal. L'état propre au module (offrande en cours, préférences
 * d'affichage, récompenses en attente) est sauvegardé dans la section « modules.progression » de data.yml.</p>
 */
public final class ProgressionModule implements Module {

    static final String ROLE_FIREWORK = "feu:victoire";
    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V"};

    private final LeqgPlugin plugin;
    private final Random random = new Random();

    private ChaptersConfig config;
    private SanctuaryBuilder builder;
    private Hud hud;
    private Displays displays;
    private SanctuaryProtection protection;

    private ConfigurationSection savedData = new MemoryConfiguration();
    /** Préférences /hud lues au chargement, appliquées dès que le Hud existe. */
    private @Nullable ConfigurationSection hudPrefsToRestore;
    private @Nullable Offering current;
    private int completedInChapter;
    private long completedTotal;
    private final Set<UUID> knownPlayers = new HashSet<>();
    private final Map<UUID, List<String>> pendingRewards = new HashMap<>();
    /** Remises qui ont trouvé l'écran de mort : elles se font à la réapparition (les récompenses restent ci-dessus). */
    private final RespawnDelivery awaitingRespawn = new RespawnDelivery();

    private final List<BukkitTask> tasks = new ArrayList<>();
    private final Set<BukkitTask> oneShots = new HashSet<>();
    private final Map<UUID, Boolean> dragonKilledSeen = new HashMap<>();
    /**
     * Étape de la mise en scène : incrémentée à chaque rite, changement de chapitre ou victoire.
     * Les annonces différées d'une étape dépassée sont abandonnées (sinon « Le Rite commence : … »
     * pouvait s'afficher après le rite, avec la liste de l'offrande du chapitre suivant).
     */
    private int stage;
    private boolean hudDirty = true;
    private boolean enabled;

    public ProgressionModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "progression";
    }

    // ════════════════════════════════════════════════════════════
    //  Cycle de vie
    // ════════════════════════════════════════════════════════════

    @Override
    public void load(ConfigurationSection data) {
        this.savedData = data;
    }

    @Override
    public void enable() {
        config = loadConfig();
        builder = new SanctuaryBuilder(plugin.getLogger());
        hud = new Hud(plugin.getLogger());
        displays = new Displays(plugin);

        readSavedData();

        if (!plugin.state().isSanctuaryBuilt()) {
            firstBuild();
        } else if (plugin.state().getChapter() >= GameState.MAX_CHAPTER) {
            ensureSealOpen();
        }
        applySleepPercentage(plugin.brume().overworld()); // (déjà posé si le Sanctuaire vient d'être bâti)

        if (current == null || current.chapter() != plugin.state().getChapter() || current.isComplete()) {
            if (current != null && current.chapter() != plugin.state().getChapter()) {
                plugin.getLogger().info("Le chapitre a changé hors du jeu : nouvelle offrande générée.");
                completedInChapter = 0;
            }
            ChaptersConfig.ChapterDef ch = config.chapter(plugin.state().getChapter());
            current = generate(plugin.state().getChapter(), ch.hasRite() && completedInChapter >= ch.quota());
        }

        var pm = plugin.getServer().getPluginManager();
        pm.registerEvents(new ProgressionListener(plugin, this), plugin);
        protection = new SanctuaryProtection(plugin);
        pm.registerEvents(protection, plugin);
        ProgressionCommands.register(plugin, this);

        applyHudSettings();
        hud.start();
        for (Player p : Bukkit.getOnlinePlayers()) {
            knownPlayers.add(p.getUniqueId());
            hud.attach(p);
        }
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() == World.Environment.THE_END && w.getEnderDragonBattle() != null) {
                dragonKilledSeen.put(w.getUID(), w.getEnderDragonBattle().hasBeenPreviouslyKilled());
            }
        }

        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (hudDirty) {
                hudDirty = false;
                safely("rafraîchissement du HUD", this::applyHud);
            }
        }, 20L, 10L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            hudDirty = true; // joueurs en ligne, Lueurs dépensées ailleurs...
            safely("affichages du Sanctuaire", displays::ensure);
            safely("feu d'artifice de la victoire", this::checkPendingShow);
            safely("refuge du Sanctuaire", protection::calmMonsters);
        }, 40L, 40L));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> safely("rotation du Cœur", displays::rotate),
                25L, Displays.rotatePeriodTicks()));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> safely("surveillance du Dragon", this::pollDragon),
                100L, 100L));
        enabled = true;
    }

    @Override
    public void disable() {
        enabled = false;
        for (BukkitTask t : tasks) {
            t.cancel();
        }
        tasks.clear();
        for (BukkitTask t : oneShots) {
            t.cancel();
        }
        oneShots.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof CoeurMenu) {
                p.closeInventory();
            }
        }
        if (displays != null) {
            displays.removeAll();
        }
        if (hud != null) {
            hud.stop();
        }
    }

    @Override
    public void reload() {
        config = loadConfig();
        applySleepPercentage(plugin.brume().overworld());
        applyHudSettings();
        hud.stop();
        hud.start();
        for (Player p : Bukkit.getOnlinePlayers()) {
            hud.attach(p);
        }
        refreshHud();
        refreshMenus();
    }

    @Override
    public void save(ConfigurationSection data) {
        // Après « /leqg reset confirmer » et jusqu'au redémarrage, on n'écrit pas l'avancement (offrande, compteurs,
        // récompenses mises de côté), pour repartir vraiment de zéro. (Le noyau n'appelle d'ailleurs plus save().)
        boolean resetPending = resetPending();
        if (current != null && !resetPending) {
            current.save(data.createSection("offrande"));
        }
        data.set("offrandes-terminees", resetPending ? 0 : completedInChapter);
        data.set("offrandes-total", resetPending ? 0 : completedTotal);
        if (hud != null) {
            data.set("hud.barre-masquee", hud.hiddenBar().stream().map(UUID::toString).sorted().toList());
            data.set("hud.tableau-masque", hud.hiddenBoard().stream().map(UUID::toString).sorted().toList());
        }
        data.set("joueurs-connus", knownPlayers.stream().map(UUID::toString).sorted().toList());
        ConfigurationSection pr = data.createSection("recompenses-en-attente");
        for (Map.Entry<UUID, List<String>> e : pendingRewards.entrySet()) {
            if (!e.getValue().isEmpty() && !resetPending) {
                pr.set(e.getKey().toString(), new ArrayList<>(e.getValue()));
            }
        }
    }

    private void readSavedData() {
        ConfigurationSection d = savedData;
        current = Offering.load(d.getConfigurationSection("offrande"), plugin.getLogger());
        completedInChapter = Math.max(0, d.getInt("offrandes-terminees", 0));
        completedTotal = Math.max(0, d.getLong("offrandes-total", 0));
        knownPlayers.clear();
        knownPlayers.addAll(uuids(d.getStringList("joueurs-connus")));
        pendingRewards.clear();
        ConfigurationSection pr = d.getConfigurationSection("recompenses-en-attente");
        if (pr != null) {
            for (String k : pr.getKeys(false)) {
                uuids(List.of(k)).forEach(id -> pendingRewards.put(id, new ArrayList<>(pr.getStringList(k))));
            }
        }
        // les préférences HUD sont relues après la création du Hud
        hudPrefsToRestore = d;
    }

    private void applyHudSettings() {
        ChaptersConfig.Settings s = config.settings();
        hud.configure(s.hudBar(), s.hudSidebar(), s.hudTab());
        if (hudPrefsToRestore != null) {
            hud.hiddenBar().addAll(uuids(hudPrefsToRestore.getStringList("hud.barre-masquee")));
            hud.hiddenBoard().addAll(uuids(hudPrefsToRestore.getStringList("hud.tableau-masque")));
            hudPrefsToRestore = null;
        }
    }

    private static List<UUID> uuids(List<String> raw) {
        List<UUID> out = new ArrayList<>();
        for (String s : raw) {
            try {
                out.add(UUID.fromString(s.trim()));
            } catch (IllegalArgumentException ignored) {
                // entrée invalide ignorée
            }
        }
        return out;
    }

    private ChaptersConfig loadConfig() {
        var yml = plugin.loadModuleConfig("chapitres.yml");
        ChaptersConfig cfg = ChaptersConfig.load(yml, w -> plugin.debug().problem(id(), w),
                spec -> ItemSpec.tryParse(spec, plugin.getLogger(), "chapitres.yml") != null);
        int entries = 0;
        int checked = 0;
        int impossible = 0;
        for (int n = GameState.MIN_CHAPTER; n <= GameState.MAX_CHAPTER; n++) {
            ChaptersConfig.ChapterDef ch = cfg.chapter(n);
            entries += ch.pool().size();
            List<PoolEntry> all = new ArrayList<>(ch.pool());
            if (ch.rite() != null) {
                all.addAll(ch.rite().items());
            }
            for (PoolEntry e : all) {
                checked++;
                String why = whyNeverDepositable(e.spec());
                if (why != null) {
                    impossible++;
                    plugin.debug().problem(id(), "[chapitres.yml, chapitre " + n + "] « " + e.spec()
                            + " » ne pourra jamais être déposé au Cœur : " + why + ".");
                }
            }
        }
        linesChecked = checked;
        linesImpossible = impossible;
        plugin.getLogger().info("chapitres.yml chargé : 5 chapitres, " + TextUtil.count(entries, "objet possible", "objets possibles")
                + " dans les offrandes" + (impossible == 0
                ? " (" + TextUtil.count(checked, "ligne d'offrande ou de rite vérifiée", "lignes d'offrandes et de rites vérifiées")
                + " : un objet neuf remplit chacune)."
                : " — " + TextUtil.count(impossible, "ligne IMPOSSIBLE", "lignes IMPOSSIBLES")
                + " à remplir, voir les avertissements ci-dessus."));
        return cfg;
    }

    /** Lignes d'offrandes et de rites vérifiées au chargement, et celles qu'aucun objet neuf ne peut remplir. */
    private int linesChecked;
    private int linesImpossible;

    /**
     * Pourquoi aucun objet NEUF (fraîchement obtenu, ni usé, ni enchanté, ni renommé) ne pourrait remplir cette
     * ligne, ou null si elle peut l'être : vérifié avec les vraies règles (noyau + {@link DepositRules}).
     */
    private @Nullable String whyNeverDepositable(String raw) {
        ItemSpec spec = ItemSpec.tryParse(raw, plugin.getLogger(), "chapitres.yml");
        if (spec == null) {
            return "objet inconnu";
        }
        List<Material> members = acceptedMaterials(spec);
        String why = DepositRules.impossibleReason(members, spec.kind() != ItemSpec.Kind.MATERIAL);
        if (why != null) {
            return why;
        }
        for (Material m : members) {
            if (!DepositRules.NEVER_FRESH.contains(m) && verdictOf(ItemStack.of(m), spec) == DepositRules.Verdict.TAKE) {
                return null;
            }
        }
        return "le Cœur refuse même un objet neuf de ce type";
    }

    /** Les matériaux qu'une ligne accepte (le matériau, les objets du tag, ou tous les aliments). */
    private static List<Material> acceptedMaterials(ItemSpec spec) {
        if (spec.kind() == ItemSpec.Kind.MATERIAL) {
            return spec.material() == null ? List.of() : List.of(spec.material());
        }
        List<Material> out = new ArrayList<>();
        if (spec.kind() == ItemSpec.Kind.TAG) {
            String key = spec.raw().split("\\|", 2)[0].trim().substring(1).toLowerCase(java.util.Locale.ROOT);
            org.bukkit.NamespacedKey nk = key.contains(":") ? org.bukkit.NamespacedKey.fromString(key) : org.bukkit.NamespacedKey.minecraft(key);
            org.bukkit.Tag<Material> tag = nk == null ? null : Bukkit.getTag(org.bukkit.Tag.REGISTRY_ITEMS, nk, Material.class);
            if (tag != null) {
                for (Material m : tag.getValues()) {
                    if (m.isItem() && !m.isAir()) {
                        out.add(m);
                    }
                }
            }
            return out;
        }
        for (Material m : Material.values()) {
            if (!m.isLegacy() && m.isItem() && m.isEdible()) {
                out.add(m);
            }
        }
        return out;
    }

    ChaptersConfig config() {
        return config;
    }

    SanctuaryBuilder builder() {
        return builder;
    }

    Hud hud() {
        return hud;
    }

    Displays displays() {
        return displays;
    }

    /** Journal détaillé du module : rien n'est construit tant que « /leqg debug progression on » n'est pas actif. */
    void debug(java.util.function.Supplier<String> message) {
        plugin.debug().log(id(), message);
    }

    /** Réponse des commandes admin refusées entre « /leqg reset confirmer » et le redémarrage (texte commun du noyau). */
    static final String RESET_REFUSED = fr.leqg.core.Msg.RESET_REFUSED;

    /**
     * Ligne de « leqg diag progression » entre « /leqg reset confirmer » et le redémarrage, à la place de l'offrande et
     * des compteurs de l'ancienne partie (et sans conseil de commande : elles sont refusées jusque-là).
     */
    static final String RESET_DIAG = "Partie remise à zéro : redémarre le serveur. Au redémarrage, la partie repart du"
            + " chapitre I ; l'offrande en cours, les récompenses mises de côté et les compteurs d'offrandes sont"
            + " abandonnés (d'ici là, tout est figé)";

    /** Même chose pour « leqg requete info » (MiniMessage), à la place des lignes de l'ancienne offrande. */
    static final String RESET_OFFERING_INFO = " <yellow>Partie remise à zéro : tout est figé jusqu'au redémarrage du"
            + " serveur.</yellow> <gray>La partie repartira alors du chapitre I, sans l'offrande en cours.";

    /** « leqg diag » : les récompenses de Rite mises de côté, et pour combien de joueurs. */
    static String pendingRewardsLine(int players) {
        return "Récompenses de Rite mises de côté pour " + TextUtil.count(players, "joueur", "joueurs")
                + (players >= 2 ? " : remises à leur retour" : " : remises à son retour");
    }

    /** « leqg diag » après la victoire : « 1 héros gravé au Sanctuaire », « aucun héros gravé… ». */
    static String heroesEngraved(int n) {
        return (n <= 0 ? "aucun héros gravé" : TextUtil.count(n, "héros gravé", "héros gravés")) + " au Sanctuaire";
    }

    /**
     * true entre « /leqg reset confirmer » et le redémarrage : le noyau refuse alors tout changement de la
     * partie, le module ne joue donc aucune mise en scène (titres, récit, événements) ni changement d'étape.
     */
    boolean resetPending() {
        return plugin.state().isResetPending();
    }

    /** Exécute une tâche en journalisant (sans planter la tâche répétitive) une éventuelle erreur. */
    private void safely(String what, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            plugin.debug().problem(id(), "Erreur (" + what + ")", e);
        }
    }

    /** Tâche différée suivie (annulée à l'arrêt du module). */
    void later(long ticks, Runnable r) {
        if (!plugin.isEnabled()) {
            return;
        }
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            oneShots.remove(holder[0]);
            safely("tâche différée", r);
        }, Math.max(1, ticks));
        oneShots.add(holder[0]);
    }

    // ════════════════════════════════════════════════════════════
    //  Le Sanctuaire
    // ════════════════════════════════════════════════════════════

    private void firstBuild() {
        ChaptersConfig.Settings s = config.settings();
        if (rebuildAfterReset(s)) {
            return;
        }
        World world = plugin.brume().overworld();
        long t0 = System.currentTimeMillis();
        plugin.getLogger().info("Premier démarrage : recherche d'un emplacement pour le Sanctuaire…");
        SanctuaryBuilder.Site site = builder.findSite(world, s, line -> debug(() -> "site : " + line));
        int floorY = builder.computeFloorY(world, site.x(), site.z());
        plugin.getLogger().info("Emplacement retenu : " + site.x() + " " + floorY + " " + site.z() + " (biome " + site.biome()
                + ", note " + String.format(java.util.Locale.ROOT, "%.1f", site.score()) + ", arbres autour "
                + site.woodPercent() + " %" + (site.darkChunks() > 0
                ? ", " + TextUtil.count(site.darkChunks(), "chunk de forêt noire", "chunks de forêt noire") : "")
                + ", " + TextUtil.count(site.evaluated(), "emplacement examiné", "emplacements examinés") + ", "
                + (System.currentTimeMillis() - t0) + " ms)");
        builder.build(world, site.x(), floorY, site.z(),
                new SanctuaryBuilder.Options(s.blendWidth(), s.clearHeight(), true, s.fellTrees()),
                plugin.state().getChapter() >= GameState.MAX_CHAPTER);
        installSanctuary(world, site.x(), floorY, site.z());
        reportStartWood(world, site.x(), site.z());
    }

    /**
     * Après {@code /leqg reset confirmer} + redémarrage, le noyau connaît encore l'ancien Sanctuaire
     * (construit = false, mais monde et coordonnées gardés) : on le reconstruit À SA PLACE, Sceau refermé et
     * Cœur neuf, au lieu d'en bâtir un second ailleurs (l'ancien restait sinon, sans protection, avec un
     * portail de l'End encore actif au chapitre 5). Si le monde a été régénéré entre-temps (plus aucun bloc
     * du Sanctuaire à cet endroit), on cherche un nouvel emplacement.
     *
     * @return true si le Sanctuaire a été reconstruit sur place
     */
    private boolean rebuildAfterReset(ChaptersConfig.Settings s) {
        GameState st = plugin.state();
        String worldName = st.getSanctuaryWorld();
        World w = worldName == null ? null : Bukkit.getWorld(worldName);
        if (w == null) {
            return false;
        }
        int x = st.getSanctuaryX();
        int y = st.getSanctuaryY();
        int z = st.getSanctuaryZ();
        int marks = builder.sanctuaryMarks(w, x, y, z);
        debug(() -> "nouvelle partie : ancien Sanctuaire " + worldName + " " + x + " " + y + " " + z + ", "
                + TextUtil.count(marks, "repère retrouvé", "repères retrouvés") + " sur " + SanctuaryBuilder.MARKS);
        if (marks < 2) {
            plugin.getLogger().info("Ancien Sanctuaire introuvable en " + x + " " + y + " " + z
                    + " (monde régénéré ?) : recherche d'un nouvel emplacement.");
            return false;
        }
        boolean wasOpen = builder.isSealOpen(w, x, y, z);
        int eyes = wasOpen ? builder.eyeCount(w, x, y, z) : 0;
        String summary = builder.build(w, x, y, z, new SanctuaryBuilder.Options(0, s.clearHeight(), false, false), false);
        plugin.getLogger().info("Nouvelle partie : le Sanctuaire est reconstruit à sa place (" + x + " " + y + " " + z
                + "), Sceau refermé" + (wasOpen ? " (il était ouvert, " + eyes + "/12 yeux)" : "") + ", Cœur neuf. " + summary);
        installSanctuary(w, x, y, z);
        reportStartWood(w, x, z);
        return true;
    }

    /** Journalise le bois des chunks de départ (et le signale à /leqg diag s'il en manque). */
    private void reportStartWood(World world, int x, int z) {
        int radius = Math.max(1, config.settings().startRadius());
        SanctuaryBuilder.Wood wood = builder.countStartWood(world, x >> 4, z >> 4, radius);
        plugin.getLogger().info(wood.describe() + ".");
        // seuil sur le total : le chunk du Sanctuaire (vidé par la plateforme) y compte pour presque rien
        if (wood.logs() < 20) {
            plugin.debug().problem(id(), "Très peu de bois dans les chunks de départ (" + TextUtil.count(wood.logs(), "bûche", "bûches")
                    + ") : il faudra "
                    + "libérer vite un chunk boisé (/leqg lueurs donner 1), ou repartir d'une autre graine.");
        }
    }

    /** Enregistre le Sanctuaire, règle le spawn, les gamerules et libère la zone de départ. */
    private void installSanctuary(World world, int x, int floorY, int z) {
        plugin.state().setSanctuary(world.getName(), x, floorY, z);
        Location spawn = plugin.sanctuary().spawn();
        world.setSpawnLocation(spawn);
        world.setGameRule(GameRules.RESPAWN_RADIUS, 0);
        applySleepPercentage(world);
        int n = plugin.brume().unlockSquare(plugin.sanctuary().centerChunkX(), plugin.sanctuary().centerChunkZ(),
                config.settings().startRadius(), null, ChunkUnlockEvent.Cause.START);
        plugin.state().save(false);
        plugin.getLogger().info("Sanctuaire prêt : spawn en " + spawn.getBlockX() + " " + spawn.getBlockY() + " "
                + spawn.getBlockZ() + ", " + TextUtil.count(n, "chunk libéré", "chunks libérés") + " au départ.");
    }

    /**
     * Le réglage « pourcentage-sommeil » de chapitres.yml, posé sur le monde (gamerule players_sleeping_percentage) :
     * au démarrage, à chaque /leqg reload et quand le Sanctuaire est bâti, s'il a changé (une ligne dans la console).
     * Ainsi une modification de chapitres.yml ou un nouveau réglage par défaut arrive bien dans le monde.
     */
    private void applySleepPercentage(@Nullable World world) {
        if (world == null || config == null) {
            return;
        }
        int wanted = config.settings().sleepPercentage();
        Integer before = world.getGameRuleValue(GameRules.PLAYERS_SLEEPING_PERCENTAGE);
        if (before != null && before == wanted) {
            return;
        }
        world.setGameRule(GameRules.PLAYERS_SLEEPING_PERCENTAGE, wanted);
        plugin.getLogger().info(sleepRuleLine(before, wanted));
    }

    /** Ligne de la console quand le pourcentage de sommeil du monde change. */
    static String sleepRuleLine(@Nullable Integer before, int wanted) {
        return "Sommeil : " + wanted + " % des joueurs du monde principal doivent dormir pour passer la nuit (gamerule"
                + " players_sleeping_percentage " + (before == null ? "" : before + " → ") + wanted
                + ", réglage pourcentage-sommeil de chapitres.yml).";
    }

    /** Reconstruit le Sanctuaire sur place (sans retoucher le terrain autour). */
    String rebuildSanctuary() {
        Sanctuary s = plugin.sanctuary();
        ChaptersConfig.Settings st = config.settings();
        String summary = builder.build(s.world(), s.centerX(), s.floorY(), s.centerZ(),
                new SanctuaryBuilder.Options(0, st.clearHeight(), false, false),
                plugin.state().getChapter() >= GameState.MAX_CHAPTER);
        displays.removeAll();
        refreshHud();
        return summary;
    }

    /** Déplace le Sanctuaire à cette position (le joueur se tient sur le futur sol). */
    String moveSanctuary(Location at) {
        World w = at.getWorld();
        int x = at.getBlockX();
        int z = at.getBlockZ();
        int floorY = at.getBlockY() - 1;
        ChaptersConfig.Settings st = config.settings();
        displays.removeAll();
        String summary = builder.build(w, x, floorY, z,
                new SanctuaryBuilder.Options(st.blendWidth(), st.clearHeight(), true, false),
                plugin.state().getChapter() >= GameState.MAX_CHAPTER);
        installSanctuary(w, x, floorY, z);
        refreshHud();
        return summary;
    }

    /** Au chapitre 5 : s'assure que les 12 cadres sont là (ex. après une mise à jour). */
    void ensureSealOpen() {
        Sanctuary s = plugin.sanctuary();
        if (!s.isBuilt()) {
            return;
        }
        int placed = builder.openSeal(s.world(), s.centerX(), s.floorY(), s.centerZ());
        if (placed > 0) {
            plugin.getLogger().info("Sceau du Sanctuaire ouvert : " + TextUtil.count(placed, "cadre de portail de l'End posé",
                    "cadres de portail de l'End posés") + ".");
        }
    }

    void closeSeal() {
        Sanctuary s = plugin.sanctuary();
        if (s.isBuilt()) {
            builder.closeSeal(s.world(), s.centerX(), s.floorY(), s.centerZ());
        }
    }

    @Override
    public void diagnose(Diagnostics d) {
        if (config == null || current == null) {
            d.error("Module non initialisé (chapitres.yml ou offrande en cours manquants)");
            return;
        }
        int entries = 0;
        for (int n = GameState.MIN_CHAPTER; n <= GameState.MAX_CHAPTER; n++) {
            entries += config.chapter(n).pool().size();
        }
        d.ok("chapitres.yml chargé : 5 chapitres, " + TextUtil.count(entries, "objet possible", "objets possibles")
                + " dans les offrandes");
        d.check(linesImpossible == 0, "Chaque ligne des offrandes et des rites accepte un objet neuf ("
                        + TextUtil.count(linesChecked, "ligne vérifiée", "lignes vérifiées") + ")",
                TextUtil.count(linesImpossible, "ligne de chapitres.yml impossible", "lignes de chapitres.yml impossibles")
                        + " à remplir (détail dans la console et plus bas) : corriger chapitres.yml puis /leqg reload");

        int ch = plugin.state().getChapter();
        if (resetPending()) {
            // l'offrande et les compteurs en mémoire sont ceux de l'ancienne partie : rien d'autre à en dire
            d.warn(RESET_DIAG);
        } else {
            ChaptersConfig.ChapterDef def = config.chapter(ch);
            String step = current.isRite() ? "Rite du chapitre"
                    : def.hasRite() ? "Offrande " + Math.min(completedInChapter + 1, def.quota()) + "/" + def.quota()
                    : "Offrande bonus";
            d.info("Chapitre " + ch + " (" + def.name() + ") — " + step + " : " + Math.round(current.progress() * 100)
                    + " %, " + TextUtil.count(current.lines().size(), "objet", "objets")
                    + (current.isRite() ? "" : ", " + TextUtil.rerolls(current.rerolls(), config.settings().rerollsPerOffering()))
                    + " — " + TextUtil.count(completedTotal, "offrande remplie", "offrandes remplies") + " depuis le début");
            if (current.chapter() != ch) {
                d.warn("L'offrande en cours date du chapitre " + current.chapter() + " (chapitre actuel : " + ch
                        + ") : /leqg requete reroll");
            }
        }

        Sanctuary s = plugin.sanctuary();
        World w = s.isBuilt() ? s.world() : null;
        if (!s.isBuilt() && s.isStanding()) {
            d.info("Ancien Sanctuaire en " + s.centerX() + " " + s.floorY() + " " + s.centerZ() + " : gardé tel quel et"
                    + " protégé jusqu'au redémarrage, qui le reconstruit à sa place");
        } else if (!s.isBuilt()) {
            d.error("Sanctuaire non construit : /leqg sanctuaire ici (là où tu te trouves)");
        } else if (w == null) {
            d.error("Le monde du Sanctuaire est introuvable");
        } else {
            Location spawn = w.getSpawnLocation();
            d.check(spawn.distanceSquared(s.spawn()) <= 9,
                    "Les joueurs apparaissent au Sanctuaire",
                    "Le point d'apparition du monde n'est plus au Sanctuaire (" + spawn.getBlockX() + " " + spawn.getBlockY()
                            + " " + spawn.getBlockZ() + ") : /leqg sanctuaire rebuild");
            Integer radius = w.getGameRuleValue(GameRules.RESPAWN_RADIUS);
            d.check(radius == null || radius == 0, "Réapparition exactement au Sanctuaire (respawn_radius = 0)",
                    "respawn_radius = " + radius + " : des joueurs peuvent apparaître dans la Brume (/leqg sanctuaire rebuild)");
            if (w.isChunkLoaded(s.centerChunkX(), s.centerChunkZ())) {
                Material coeur = s.coeurBlock().getType();
                d.check(coeur == Material.CRYING_OBSIDIAN, "Le Cœur est en place",
                        "Le bloc du Cœur est « " + coeur.name().toLowerCase(java.util.Locale.ROOT)
                                + " » au lieu de l'obsidienne pleureuse : /leqg sanctuaire rebuild");
                boolean open = isSealOpen();
                if (ch >= GameState.MAX_CHAPTER) {
                    d.check(open, "Sceau ouvert : portail de l'End, "
                                    + builder.eyeCount(w, s.centerX(), s.floorY(), s.centerZ()) + "/12 yeux posés",
                            "Chapitre 5 mais le Sceau est fermé : /leqg sanctuaire sceau ouvrir");
                } else if (open) {
                    d.warn("Sceau ouvert alors qu'on est au chapitre " + ch + " : /leqg sanctuaire sceau fermer");
                }
                List<String> missing = displays.missing();
                if (missing != null) {
                    d.check(missing.isEmpty(), "Affichages du Cœur et du Hall des héros présents",
                            (missing.size() >= 2 ? "Affichages absents : " : "Affichage absent : ") + String.join(", ", missing)
                                    + " (recréés seuls sous 2 s, sinon /leqg sanctuaire affichages)");
                }
            } else {
                d.info("Personne près du Sanctuaire (chunk non chargé) : Cœur, Sceau et affichages vérifiés à la prochaine visite");
            }
        }
        boolean tasksOk = tasks.size() >= 4 && tasks.stream().noneMatch(BukkitTask::isCancelled);
        d.check(tasksOk, "Tâches actives : HUD, affichages, rotation du Cœur, surveillance du Dragon",
                "Une tâche du module est arrêtée : redémarrer le serveur");
        if (!pendingRewards.isEmpty() && !resetPending()) {
            // (pendant une remise à zéro, ces récompenses sont abandonnées : voir RESET_DIAG)
            d.info(pendingRewardsLine(pendingRewards.size()));
        }
        if (plugin.state().isVictory()) {
            d.check(!plugin.brume().isEnabled(), "Victoire : la Brume est dissipée, "
                            + heroesEngraved(plugin.state().getHeroes().size()),
                    "Victoire enregistrée mais la Brume est encore active : /leqg brume off");
        }
    }

    /** true si le Sceau est ouvert (12 cadres en place). */
    public boolean isSealOpen() {
        Sanctuary s = plugin.sanctuary();
        return s.isBuilt() && builder.isSealOpen(s.world(), s.centerX(), s.floorY(), s.centerZ());
    }

    // ════════════════════════════════════════════════════════════
    //  API publique (contrat avec les autres modules)
    // ════════════════════════════════════════════════════════════

    /** Ouvre le menu du Cœur (offrandes) pour ce joueur. Appelé aussi par d'autres modules. */
    public void openCoeurMenu(Player player) {
        if (!enabled || player == null || !player.isOnline()) {
            return;
        }
        CoeurMenu menu = new CoeurMenu(this, player);
        player.openInventory(menu.getInventory());
        player.playSound(player, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.2f);
    }

    /** Nom affiché d'un chapitre (ex. "L'Éveil"). */
    public String chapterName(int chapter) {
        return config == null ? "Chapitre " + chapter : config.chapter(chapter).name();
    }

    /** Sous-titre d'un chapitre (ex. "Le fer chante de nouveau sous le marteau"). */
    public String chapterSubtitle(int chapter) {
        return config == null ? "" : config.chapter(chapter).subtitle();
    }

    /** Demande un rafraîchissement du HUD (barre de boss, tableau latéral, affichages du Cœur). */
    public void refreshHud() {
        hudDirty = true;
    }

    /** Passe au chapitre suivant avec toute la mise en scène. @return false si déjà au dernier chapitre */
    public boolean advanceChapter() {
        return setChapter(plugin.state().getChapter() + 1, false);
    }

    /**
     * Change de chapitre (admin, ou fin de rite). Génère la première offrande du chapitre, ouvre ou
     * referme le Sceau, déclenche {@link ChapterChangeEvent}. {@code silent} = sans titres ni récit.
     *
     * @return false si le chapitre demandé est déjà le chapitre courant
     */
    public boolean setChapter(int chapter, boolean silent) {
        return changeChapter(chapter, silent, 0);
    }

    /** Changement de chapitre immédiat ; seule la mise en scène est différée de {@code ceremonyDelay} ticks. */
    private boolean changeChapter(int chapter, boolean silent, long ceremonyDelay) {
        int old = plugin.state().getChapter();
        int target = GameState.clampChapter(chapter);
        if (target == old) {
            return false;
        }
        if (resetPending()) {
            plugin.getLogger().info("Chapitre " + old + " → " + target + " ignoré : partie remise à zéro, redémarrage attendu.");
            return false;
        }
        debug(() -> "chapitre " + old + " → " + target + (silent ? " (silencieux)" : ", mise en scène dans "
                + ceremonyDelay / 20.0 + " s") + ", offrandes remplies remises à 0");
        plugin.state().setChapterRaw(target);
        completedInChapter = 0;
        current = generate(target, false);
        int myStage = ++stage; // les annonces encore prévues pour l'étape précédente sont abandonnées
        Offering first = current;
        if (target >= GameState.MAX_CHAPTER) {
            ensureSealOpen();
        } else if (old >= GameState.MAX_CHAPTER) {
            closeSeal();
        }
        plugin.state().markDirty();
        Bukkit.getPluginManager().callEvent(new ChapterChangeEvent(old, target, silent));
        if (!silent) {
            if (ceremonyDelay > 0) {
                later(ceremonyDelay, () -> chapterCeremony(target, myStage, first));
            } else {
                chapterCeremony(target, myStage, first);
            }
        }
        plugin.getLogger().info("Chapitre " + old + " → " + target + (silent ? " (silencieux)" : "") + ".");
        refreshHud();
        refreshMenus();
        return true;
    }

    /** Progression (0..1) de l'offrande en cours. */
    public double currentOfferingProgress() {
        return current == null ? 0 : current.progress();
    }

    /** true si l'offrande en cours est le rite de fin de chapitre. */
    public boolean isRiteActive() {
        return current != null && current.isRite();
    }

    /** Offrandes remplies dans le chapitre courant. */
    public int offeringsCompletedInChapter() {
        return completedInChapter;
    }

    /** Nombre d'offrandes à remplir avant le rite (0 = offrandes bonus illimitées). */
    public int offeringQuota() {
        return config.chapter(plugin.state().getChapter()).quota();
    }

    /** Résumé lisible de l'offrande en cours (ex. pour un PNJ) : « 12/32 Bûches, 3/8 Laine ». */
    public Component currentOfferingSummary() {
        if (current == null) {
            return Component.text("—");
        }
        List<Component> parts = new ArrayList<>();
        for (Offering.Line l : current.lines()) {
            parts.add(Component.text(l.deposited() + "/" + l.required() + " ", l.complete() ? NamedTextColor.GREEN : NamedTextColor.WHITE)
                    .append(l.item().displayName()));
        }
        return Component.join(JoinConfiguration.separator(Component.text(", ", NamedTextColor.GRAY)), parts);
    }

    // ════════════════════════════════════════════════════════════
    //  Offrandes
    // ════════════════════════════════════════════════════════════

    @Nullable Offering current() {
        return current;
    }

    /** Génère une offrande (ou le rite) pour un chapitre. */
    Offering generate(int chapter, boolean rite) {
        ChaptersConfig.ChapterDef ch = config.chapter(chapter);
        ChaptersConfig.Settings s = config.settings();
        double mult = plugin.state().effectiveCostMultiplier();
        // les premières offrandes du chapitre I ne demandent rien qui dépende du biome (« selon-biome »)
        List<PoolEntry> pool = OffrandeGenerator.poolFor(ch.pool(), chapter, completedInChapter, s.firstOfferingsWithoutBiome());
        List<OffrandeGenerator.Line> drawn = rite && ch.rite() != null
                ? OffrandeGenerator.fixedList(ch.rite().items(), mult, s.globalMax())
                : OffrandeGenerator.draw(pool, ch.minItems(), ch.maxItems(), mult, s.variation(), s.globalMax(), random);
        Offering off = new Offering(chapter, rite && ch.rite() != null, toLines(drawn), 0);
        boolean filtered = !off.isRite() && pool != ch.pool();
        debug(() -> "nouvelle " + (off.isRite() ? "offrande du rite" : "offrande") + " (chapitre " + chapter
                + ", multiplicateur " + String.format(java.util.Locale.ROOT, "%.2f", mult)
                + (filtered ? ", sans objet selon le biome" : "") + ") : " + requestedSummary(off, -1));
        return off;
    }

    private List<Offering.Line> toLines(List<OffrandeGenerator.Line> drawn) {
        List<Offering.Line> lines = new ArrayList<>();
        for (OffrandeGenerator.Line d : drawn) {
            ItemSpec spec = ItemSpec.tryParse(d.spec(), plugin.getLogger(), "offrande");
            if (spec != null) {
                lines.add(new Offering.Line(d.spec(), spec, d.required(), d.points(), 0));
            }
        }
        if (lines.isEmpty()) {
            lines.add(new Offering.Line("COBBLESTONE", ItemSpec.parse("COBBLESTONE"), 32, 1, 0));
        }
        return lines;
    }

    /** Distance max au Cœur pour déposer, au carré. */
    boolean isNearCoeur(Player p) {
        Sanctuary s = plugin.sanctuary();
        if (!s.isBuilt() || !p.getWorld().equals(s.world())) {
            return false;
        }
        double d = config.settings().depositDistance();
        Location c = s.coeurBlock().getLocation().add(0.5, 0.5, 0.5);
        return p.getLocation().distanceSquared(c) <= d * d;
    }

    /**
     * Dépose au Cœur tout ce qui sert (ou seulement la ligne {@code onlyLine} si ≥ 0).
     *
     * @return nombre d'objets déposés
     */
    int deposit(Player p, int onlyLine) {
        if (plugin.state().isVictory()) {
            plugin.msg().send(p, "<gray>Le Cœur brille de tout son éclat : il n'a plus besoin d'offrandes. Merci, Éveillé !");
            return 0;
        }
        if (resetPending()) {
            plugin.msg().send(p, "<gray>Le Cœur sommeille : la partie vient d'être remise à zéro. "
                    + "<white>Attends le redémarrage du serveur</white> pour lui faire des offrandes (tes objets restent à toi).");
            debug(() -> p.getName() + " : dépôt refusé (partie remise à zéro, redémarrage attendu)");
            return 0;
        }
        if (!isNearCoeur(p)) {
            plugin.msg().send(p, "<red>Approche-toi du Cœur (moins de <d> blocs) pour lui faire une offrande.",
                    Msg.p("d", (int) config.settings().depositDistance()));
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
            debug(() -> p.getName() + " : dépôt refusé, trop loin du Cœur (" + distanceToCoeur(p) + ")");
            return 0;
        }
        Offering off = current;
        if (off == null) {
            return 0;
        }
        List<Component> parts = new ArrayList<>();
        int total = 0;
        int points = 0;
        DepositRules.Tally kept = new DepositRules.Tally();
        org.bukkit.inventory.PlayerInventory inv = p.getInventory();
        // Le bouton « Déposer » (toute l'offrande) laisse l'équipement tenu en main secondaire (bouclier, totem,
        // boussole…) : il n'y prend qu'une pile de torches, de nourriture, de flèches… Un clic sur la ligne le prend.
        ItemStack held = inv.getItemInOffHand();
        boolean keepHeld = onlyLine < 0 && !held.isEmpty()
                && !DepositRules.depositAllTakesOffHand(held.getType(), held.getMaxStackSize());
        boolean heldLeft = false;
        List<Offering.Line> lines = off.lines();
        for (int i = 0; i < lines.size(); i++) {
            Offering.Line l = lines.get(i);
            if ((onlyLine >= 0 && i != onlyLine) || l.complete()) {
                continue;
            }
            int remaining = l.remaining();
            DepositRules.Tally lineKept = new DepositRules.Tally();
            int offrable = scan(inv, l.item(), lineKept);
            int taken = take(inv, l.item(), remaining, keepHeld);
            // l'objet tenu en main secondaire aurait servi à cette ligne : le joueur est prévenu
            boolean heldWanted = keepHeld && taken < remaining && verdictOf(held, l.item()) == DepositRules.Verdict.TAKE;
            heldLeft |= heldWanted;
            kept.addAll(lineKept);
            final int line = i + 1;
            debug(() -> p.getName() + " dépose — ligne " + line + " « " + l.spec() + " » : il en manque " + remaining
                    + ", " + TextUtil.count(offrable, "offrable", "offrables") + " sur lui, " + taken + " pris"
                    + (lineKept.isEmpty() ? "" : " (gardés exprès : " + lineKept.describe() + ")")
                    + (heldWanted ? " (objet de la main secondaire laissé : clic sur la ligne pour l'offrir)" : ""));
            if (taken <= 0) {
                continue;
            }
            l.add(taken);
            total += taken;
            points += taken * l.points();
            parts.add(Component.text(taken + " × ", NamedTextColor.WHITE).append(l.item().displayName().color(NamedTextColor.WHITE)));
        }
        if (total == 0) {
            debug(() -> p.getName() + " : rien de pris. Demandé : " + requestedSummary(off, onlyLine)
                    + " — inventaire : " + inventorySummary(inv));
            if (!kept.isEmpty()) {
                plugin.msg().send(p, "<gray>Le Cœur a laissé exprès <white><n></white> objet<s> dans ton inventaire "
                                + "<dark_gray>(<why>)</dark_gray> : il ne prend jamais tes objets <white>usés</white>, <white>enchantés</white> "
                                + "ou <white>renommés</white>, ni tes objets spéciaux, ni tes trésors (pommes et carottes dorées…) "
                                + "quand l'offrande laisse le choix. <yellow>Apporte des objets neufs et ordinaires.",
                        Msg.p("n", kept.total()), Msg.p("s", kept.total() >= 2 ? "s" : ""), Msg.p("why", kept.describe()));
            } else if (!heldLeft) {
                plugin.msg().send(p, onlyLine >= 0
                        ? "<gray>Tu n'as pas cet objet sur toi. <dark_gray>(Il doit être dans ton inventaire ou dans ta main "
                        + "secondaire, pas dans un coffre ni un sac.)"
                        : "<gray>Tu n'as rien sur toi de ce que réclame le Cœur… <dark_gray>(Les objets doivent être dans ton "
                        + "inventaire ou dans ta main secondaire. Le Cœur ne prend jamais tes objets usés, enchantés, renommés "
                        + "ou précieux : ils restent à toi.)");
            }
            if (heldLeft) {
                sendHeldLeft(p, held);
            }
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.7f);
            return 0;
        }
        plugin.state().addContribution(p.getUniqueId(), p.getName(), points);
        plugin.state().markDirty();
        Component list = Component.join(JoinConfiguration.separator(Component.text(", ", NamedTextColor.GRAY)), parts);
        plugin.msg().send(p, "<light_purple>✦</light_purple> Le Cœur accepte ton offrande : <list> <dark_gray>(+<pts> point<s> de contribution)",
                Msg.c("list", list), Msg.p("pts", points), Msg.p("s", points >= 2 ? "s" : ""));
        if (!kept.isEmpty()) {
            plugin.msg().send(p, "<dark_gray>Gardés exprès dans ton inventaire : <why> (le Cœur ne prend jamais les objets usés, "
                    + "enchantés, renommés ou précieux).", Msg.p("why", kept.describe()));
        }
        if (heldLeft) {
            sendHeldLeft(p, held);
        }
        if (config.settings().announceDeposits()) {
            Component c = plugin.msg().prefix().append(Msg.mm("<gray><name> a offert <list> au Cœur.",
                    Msg.p("name", p.getName()), Msg.c("list", list)));
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.equals(p)) {
                    other.sendMessage(c);
                }
            }
            Bukkit.getConsoleSender().sendMessage(c);
        }
        final int fTotal = total;
        final int fPoints = points;
        debug(() -> p.getName() + " a déposé " + TextUtil.count(fTotal, "objet", "objets") + ", +"
                + TextUtil.count(fPoints, "point", "points") + " ; offrande à " + TextUtil.percent(off.progress()) + " %");
        p.playSound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.5f);
        p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.2f);
        coeurParticles(Particle.END_ROD, 24);
        if (off.isComplete()) {
            completeCurrent(p, true);
        }
        refreshHud();
        refreshMenus();
        return total;
    }

    /**
     * Après « Déposer » : ce que le joueur tient en main secondaire est resté, et comment l'offrir quand même. Le même
     * texte pour tout ce que « Déposer » y laisse : bouclier ou totem, mais aussi lit, wagonnet ou ragoût
     * ({@link DepositRules#depositAllTakesOffHand}).
     */
    static final String HELD_LEFT = "<gray>Ce que tu tiens en main secondaire (<white><item></white>) reste à toi : pour"
            + " l'offrir, <yellow>clique sur sa ligne</yellow> dans le menu du Cœur.";

    private void sendHeldLeft(Player p, ItemStack held) {
        plugin.msg().send(p, HELD_LEFT, Msg.c("item", held.effectiveName()));
    }

    private String distanceToCoeur(Player p) {
        Sanctuary s = plugin.sanctuary();
        if (!s.isBuilt() || !p.getWorld().equals(s.world())) {
            return "autre monde";
        }
        return String.format(java.util.Locale.ROOT, "%.1f blocs, maximum %.0f",
                p.getLocation().distance(s.coeurBlock().getLocation().add(0.5, 0.5, 0.5)), config.settings().depositDistance());
    }

    /** « #logs ×48, BREAD ×12 » : ce qui reste à apporter (pour le débogage). */
    private static String requestedSummary(Offering off, int onlyLine) {
        StringBuilder sb = new StringBuilder();
        List<Offering.Line> lines = off.lines();
        for (int i = 0; i < lines.size(); i++) {
            Offering.Line l = lines.get(i);
            if ((onlyLine >= 0 && i != onlyLine) || l.complete()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(l.spec()).append(" ×").append(l.remaining());
        }
        return sb.isEmpty() ? "—" : sb.toString();
    }

    /** « OAK_LOG ×12, IRON_PICKAXE ×1 (usé) … » : l'inventaire et la main secondaire (pour le débogage). */
    private static String inventorySummary(org.bukkit.inventory.PlayerInventory inv) {
        Map<String, Integer> counts = new java.util.TreeMap<>();
        for (ItemStack it : ItemSpec.carriedSlots(inv)) {
            if (it == null || it.isEmpty()) {
                continue;
            }
            String key = it.getType().name();
            if (Keys.isCustom(it)) {
                key += " (spécial)";
            } else if (ItemSpec.isPersonal(it)) {
                key += " (usé/enchanté/renommé)";
            }
            counts.merge(key, it.getAmount(), Integer::sum);
        }
        if (counts.isEmpty()) {
            return "vide";
        }
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (n++ == 16) {
                sb.append(", …");
                break;
            }
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(e.getKey()).append(" ×").append(e.getValue());
        }
        return sb.toString();
    }

    /**
     * Ce que le Cœur ferait de cet objet pour cette ligne : null si l'objet ne correspond pas à la ligne,
     * {@link DepositRules.Verdict#TAKE} s'il est pris, sinon la raison pour laquelle il reste au joueur.
     */
    static @Nullable DepositRules.Verdict verdictOf(@Nullable ItemStack it, ItemSpec spec) {
        if (it == null || it.isEmpty()) {
            return null;
        }
        boolean generic = spec.kind() != ItemSpec.Kind.MATERIAL;
        if (spec.matches(it)) {
            return DepositRules.verdict(it.getType(), false, false, false, false, generic);
        }
        if (!spec.matches(ItemStack.of(it.getType()))) {
            return null; // un autre objet
        }
        // même type d'objet, mais refusé par le noyau : spécial LEQG, ou objet « personnel »
        var meta = it.getItemMeta();
        boolean renamed = meta != null && meta.hasCustomName();
        boolean enchanted = meta != null && meta.hasEnchants();
        boolean damaged = meta instanceof org.bukkit.inventory.meta.Damageable d && d.hasDamage() && d.getDamage() > 0;
        DepositRules.Verdict v = DepositRules.verdict(it.getType(), Keys.isCustom(it), damaged, enchanted, renamed, generic);
        return v == DepositRules.Verdict.TAKE ? DepositRules.Verdict.OTHER : v;
    }

    /** Objets sur le joueur (inventaire et main secondaire) que le Cœur accepterait pour cette ligne (« Sur toi : N »). */
    int countOffrable(org.bukkit.inventory.PlayerInventory inv, ItemSpec spec) {
        return scan(inv, spec, null);
    }

    /** Objets du bon type que le Cœur laisse exprès au joueur pour cette ligne (usés, enchantés, renommés…). */
    DepositRules.Tally keptFor(org.bukkit.inventory.PlayerInventory inv, ItemSpec spec) {
        DepositRules.Tally t = new DepositRules.Tally();
        scan(inv, spec, t);
        return t;
    }

    /**
     * Compte les objets offrables pour la ligne et, si {@code kept} n'est pas null, ceux gardés exprès. On regarde
     * l'inventaire et la main secondaire (torches, nourriture…), jamais l'armure portée.
     */
    private static int scan(org.bukkit.inventory.PlayerInventory inv, ItemSpec spec, @Nullable DepositRules.Tally kept) {
        int n = 0;
        for (ItemStack it : ItemSpec.carriedSlots(inv)) {
            DepositRules.Verdict v = verdictOf(it, spec);
            if (v == DepositRules.Verdict.TAKE) {
                n += it.getAmount();
            } else if (v != null && kept != null) {
                kept.add(v, it.getAmount());
            }
        }
        return n;
    }

    /**
     * Comme {@link ItemSpec#take} (inventaire, puis main secondaire), sans jamais prendre ce que {@link DepositRules}
     * protège : les mêmes règles valent pour l'objet tenu dans la main secondaire.
     *
     * @param keepHeld true = ne pas toucher à la main secondaire (bouton « Déposer » et équipement tenu en main,
     *                 voir {@link DepositRules#depositAllTakesOffHand})
     */
    private static int take(org.bukkit.inventory.PlayerInventory inv, ItemSpec spec, int max, boolean keepHeld) {
        if (max <= 0) {
            return 0;
        }
        ItemStack[] slots = ItemSpec.carriedSlots(inv);
        int[] amounts = new int[slots.length];
        boolean[] ok = new boolean[slots.length];
        for (int i = 0; i < slots.length; i++) {
            ok[i] = verdictOf(slots[i], spec) == DepositRules.Verdict.TAKE;
            amounts[i] = ok[i] ? slots[i].getAmount() : 0;
        }
        if (keepHeld) {
            ok[ItemSpec.offHandIndex(slots)] = false;
        }
        return ItemSpec.applyTakePlan(inv, slots, ItemSpec.takePlan(amounts, ok, max));
    }

    /**
     * Relance l'offrande : les objets non entamés sont remplacés. Limité par offrande ; pas pour le rite.
     *
     * @param admin true = commande admin (pas de limite, pas de distance)
     */
    boolean reroll(@Nullable Player p, boolean admin) {
        Offering off = current;
        if (off == null) {
            return false;
        }
        if (resetPending()) {
            if (p != null) {
                plugin.msg().send(p, "<gray>Le Cœur sommeille : la partie vient d'être remise à zéro. Attends le redémarrage du serveur.");
            }
            return false;
        }
        if (admin) {
            // admin : offrande entièrement neuve (le rite garde sa liste, quantités recalculées)
            String before = requestedSummary(off, -1);
            current = generate(off.chapter(), off.isRite());
            debug(() -> "relance admin : " + before + " → " + requestedSummary(current, -1));
            plugin.state().markDirty();
            refreshHud();
            refreshMenus();
            return true;
        }
        if (p == null || plugin.state().isVictory()) {
            return false;
        }
        if (off.isRite()) {
            plugin.msg().send(p, "<gray>Le Rite ne se relance pas : c'est l'offrande finale du chapitre.");
            return false;
        }
        if (!isNearCoeur(p)) {
            plugin.msg().send(p, "<red>Approche-toi du Cœur pour relancer l'offrande.");
            return false;
        }
        if (off.rerolls() >= config.settings().rerollsPerOffering()) {
            plugin.msg().send(p, "<gray>Cette offrande a déjà été relancée autant que possible.");
            return false;
        }
        if (off.untouchedCount() == 0) {
            plugin.msg().send(p, "<gray>Tous les objets sont déjà entamés : rien à relancer.");
            return false;
        }
        ChaptersConfig.ChapterDef ch = config.chapter(off.chapter());
        ChaptersConfig.Settings s = config.settings();
        // Objets conservés (déjà entamés) et leurs groupes : jamais tirés de nouveau.
        // On évite aussi, si possible, de retirer les objets qu'on remplace (pour varier).
        Set<String> kept = new HashSet<>();
        Set<String> replaced = new HashSet<>();
        for (Offering.Line l : off.lines()) {
            (l.deposited() > 0 ? kept : replaced).add(OffrandeGenerator.normalize(l.spec()));
        }
        Set<String> keptGroups = new HashSet<>();
        for (PoolEntry e : ch.pool()) {
            if (e.group() != null && kept.contains(OffrandeGenerator.normalize(e.spec()))) {
                keptGroups.add(e.group());
            }
        }
        List<PoolEntry> allowed = new ArrayList<>();
        List<PoolEntry> fresh = new ArrayList<>();
        // même règle que pour l'offrande : rien qui dépende du biome dans les premières offrandes du chapitre I
        List<PoolEntry> candidates = OffrandeGenerator.poolFor(ch.pool(), off.chapter(), completedInChapter,
                s.firstOfferingsWithoutBiome());
        for (PoolEntry e : candidates) {
            String key = OffrandeGenerator.normalize(e.spec());
            if (kept.contains(key) || (e.group() != null && keptGroups.contains(e.group()))) {
                continue;
            }
            allowed.add(e);
            if (!replaced.contains(key)) {
                fresh.add(e);
            }
        }
        int n = off.untouchedCount();
        List<PoolEntry> pool = fresh.size() >= n ? fresh : allowed; // pool trop petit : on reprend les mêmes
        List<OffrandeGenerator.Line> drawn = OffrandeGenerator.draw(pool, n, n, plugin.state().effectiveCostMultiplier(),
                s.variation(), s.globalMax(), random);
        if (drawn.isEmpty()) {
            plugin.msg().send(p, "<gray>Le Cœur n'a rien d'autre à demander pour l'instant.");
            debug(() -> p.getName() + " : relance impossible, rien d'autre à tirer (pool de "
                    + TextUtil.count(pool.size(), "entrée", "entrées") + ")");
            return false;
        }
        String before = requestedSummary(off, -1);
        off.replaceUntouched(toLines(drawn));
        off.incrementRerolls();
        debug(() -> p.getName() + " relance l'offrande (" + off.rerolls() + "/" + s.rerollsPerOffering() + ") : "
                + before + " → " + requestedSummary(off, -1) + " (gardés car entamés : " + kept.size() + ", tirés dans "
                + TextUtil.count(pool.size(), "entrée", "entrées") + (pool == fresh
                ? (pool.size() >= 2 ? " jamais vues" : " jamais vue") : ", reprises comprises") + ")");
        plugin.state().markDirty();
        plugin.msg().broadcast("<gray><name> a relancé l'offrande. Le Cœur réclame désormais : <list>",
                Msg.p("name", p.getName()), Msg.c("list", currentOfferingSummary()));
        p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.9f);
        refreshHud();
        refreshMenus();
        return true;
    }

    /**
     * L'offrande en cours est remplie : Lueurs, annonce, événement, puis offrande suivante, rite ou
     * chapitre suivant.
     *
     * @param grant false = passage admin sans récompense
     */
    void completeCurrent(@Nullable Player by, boolean grant) {
        Offering done = current;
        if (done == null) {
            return;
        }
        if (resetPending()) {
            plugin.getLogger().info("Offrande remplie ignorée : partie remise à zéro, redémarrage attendu.");
            return;
        }
        int chapter = done.chapter();
        ChaptersConfig.ChapterDef ch = config.chapter(chapter);
        completedTotal++;
        debug(() -> (done.isRite() ? "rite du chapitre " + chapter + " accompli" : "offrande du chapitre " + chapter + " remplie")
                + (by != null ? " par " + by.getName() : " (admin/console)") + (grant ? "" : ", sans récompense")
                + " — offrandes remplies : " + (done.isRite() ? completedInChapter : completedInChapter + 1)
                + (ch.quota() > 0 ? "/" + ch.quota() : " (bonus)") + ", total depuis le début : " + completedTotal);
        if (done.isRite() && ch.rite() != null) {
            ChaptersConfig.RiteDef rite = ch.rite();
            int l = grant ? rite.lueurs() : 0;
            if (l > 0) {
                plugin.state().addLueurs(l);
            }
            plugin.msg().broadcast("<gradient:#e0c3fc:#8ec5fc><bold><rite> accompli !</bold></gradient> <gray>Le Cœur s'illumine"
                            + (l > 0 ? " et libère <yellow><l> <lw></yellow>." : "."),
                    Msg.p("rite", rite.name()), Msg.p("l", l), Msg.p("lw", TextUtil.plural(l, "Lueur", "Lueurs")));
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.playSound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1f);
            }
            if (grant) {
                giveRiteRewards(rite);
            }
            Bukkit.getPluginManager().callEvent(new RequestCompleteEvent(chapter, true, l, by));
            if (chapter < GameState.MAX_CHAPTER) {
                // chapitre suivant tout de suite ; la mise en scène attend 3 s pour laisser lire l'annonce
                changeChapter(chapter + 1, false, 60);
            } else {
                current = generate(chapter, false);
            }
            refreshHud();
            return;
        }

        int l = grant ? ch.lueursPerOffering() : 0;
        if (l > 0) {
            plugin.state().addLueurs(l);
        }
        completedInChapter++;
        plugin.msg().broadcast("<light_purple><bold>✦ Offrande remplie !</bold></light_purple> "
                        + (l > 0 ? "<gray>Le Cœur libère <yellow><l> <lw></yellow> <dark_gray>(l'équipe en a <t>)</dark_gray>. "
                        + "<gray>Dépensez-les sur la carte de la Brume : <yellow>/brume</yellow>" : "<gray>(sans récompense)"),
                Msg.p("l", l), Msg.p("lw", TextUtil.plural(l, "Lueur", "Lueurs")), Msg.p("t", plugin.state().getLueurs()));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.1f);
        }
        coeurParticles(Particle.TOTEM_OF_UNDYING, 60);
        Bukkit.getPluginManager().callEvent(new RequestCompleteEvent(chapter, false, l, by));

        if (ch.quota() > 0 && completedInChapter >= ch.quota()) {
            if (ch.hasRite()) {
                startRite(ch);
            } else if (chapter < GameState.MAX_CHAPTER) {
                changeChapter(chapter + 1, false, 40); // chapitre sans rite configuré
            } else {
                current = generate(chapter, false);
                announceOffering(false);
            }
        } else {
            current = generate(chapter, false);
            announceOffering(false);
        }
        refreshHud();
    }

    /** Passe directement au rite du chapitre courant (admin). */
    boolean jumpToRite() {
        ChaptersConfig.ChapterDef ch = config.chapter(plugin.state().getChapter());
        if (!ch.hasRite() || resetPending()) {
            return false;
        }
        debug(() -> "passage direct au rite du chapitre " + ch.number() + " (admin)");
        completedInChapter = Math.max(completedInChapter, ch.quota());
        startRite(ch);
        refreshHud();
        refreshMenus();
        return true;
    }

    private void startRite(ChaptersConfig.ChapterDef ch) {
        current = generate(ch.number(), true);
        Offering rite = current;
        debug(() -> "le rite du chapitre " + ch.number() + " commence : " + requestedSummary(rite, -1));
        int myStage = ++stage;
        plugin.state().markDirty();
        plugin.msg().titleAll("<light_purple><bold><rite></bold></light_purple>", "<gray>Le Cœur attend son offrande finale…",
                10, 70, 20, Msg.p("rite", ch.rite().name()));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p, Sound.BLOCK_BELL_USE, 1f, 0.8f);
            p.playSound(p, Sound.BLOCK_END_PORTAL_FRAME_FILL, 1f, 0.7f);
        }
        // Le rite peut être rempli (ou passé par un admin) avant la fin de son annonce, ou la partie remise à zéro :
        // on se tait alors.
        java.util.function.BooleanSupplier still = () -> stageStill(myStage) && current == rite;
        long delay = 30;
        for (String line : ch.rite().announce()) {
            later(delay, () -> {
                if (still.getAsBoolean()) {
                    Bukkit.getServer().sendMessage(Msg.mm(line));
                }
            });
            delay += 50;
        }
        later(delay, () -> {
            if (still.getAsBoolean()) {
                announceOffering(true);
            }
        });
    }

    /** Annonce l'offrande en cours à tous, avec un lien cliquable vers le menu. */
    void announceOffering(boolean rite) {
        if (current == null) {
            return;
        }
        Component view = Component.text("[Voir]", NamedTextColor.LIGHT_PURPLE)
                .hoverEvent(HoverEvent.showText(Component.text("Ouvrir le menu du Cœur", NamedTextColor.GRAY)))
                .clickEvent(ClickEvent.callback(a -> {
                    if (a instanceof Player p) {
                        openCoeurMenu(p);
                    }
                }, o -> o.uses(-1).lifetime(java.time.Duration.ofHours(6))));
        plugin.msg().broadcast((rite ? "<light_purple>✦ Le Rite commence :</light_purple>" : "<light_purple>✦</light_purple> <gray>Le Cœur réclame une nouvelle offrande :")
                        + " <list> <view>",
                Msg.c("list", requestList()), Msg.c("view", view));
    }

    /** « 32 Bûches, 16 Pain » (quantités restantes). */
    private Component requestList() {
        List<Component> parts = new ArrayList<>();
        if (current != null) {
            for (Offering.Line l : current.lines()) {
                parts.add(Component.text(l.required() + " ", NamedTextColor.WHITE).append(l.item().displayName().color(NamedTextColor.WHITE)));
            }
        }
        return Component.join(JoinConfiguration.separator(Component.text(", ", NamedTextColor.GRAY)), parts);
    }

    // ── récompenses des rites ──

    private void giveRiteRewards(ChaptersConfig.RiteDef rite) {
        if (rite.rewards().isEmpty()) {
            return;
        }
        Set<UUID> online = new HashSet<>();
        List<String> given = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            online.add(p.getUniqueId());
            giveRewards(p, rite.rewards());
            given.add(p.getName());
        }
        List<String> waiting = new ArrayList<>();
        for (UUID id : knownPlayers) {
            if (!online.contains(id)) {
                pendingRewards.computeIfAbsent(id, k -> new ArrayList<>()).addAll(rite.rewards());
                String name = Bukkit.getOfflinePlayer(id).getName();
                waiting.add(name != null ? name : id.toString());
            }
        }
        debug(() -> "récompenses du rite « " + rite.name() + " » " + rite.rewards() + " : remises à "
                + TextUtil.count(given.size(), "joueur en ligne", "joueurs en ligne") + " " + given + ", mises de côté pour "
                + TextUtil.count(waiting.size(), "absent", "absents") + " " + waiting);
        plugin.state().markDirty();
    }

    /**
     * Remet les récompenses mises de côté quand le joueur est là et vivant. Sur l'écran de mort (il s'est déconnecté
     * mort, ou vient de mourir), son inventaire va être vidé : on attend qu'il réapparaisse (nouvel essai toutes les
     * 2 s pendant 3 minutes, et de toute façon à sa réapparition, voir {@link #onRespawn}). Rien n'est perdu s'il part
     * avant ou si le serveur s'arrête : tout reste mis de côté (et sauvegardé) jusqu'à sa prochaine connexion.
     *
     * @param pastRites nombre de rites dont la part vient d'être mise de côté pour ce nouveau venu (0 = retour
     *                  d'un joueur absent)
     * @param retries   nouveaux essais encore permis s'il est sur l'écran de mort
     */
    private void deliverWhenReady(Player p, int pastRites, int retries) {
        if (!p.isConnected()) {
            return;
        }
        if (p.isDead()) {
            if (pendingRewards.containsKey(p.getUniqueId())) {
                awaitingRespawn.dead(p.getUniqueId(), pastRites);
            }
            if (retries > 0) {
                later(PENDING_RETRY, () -> deliverWhenReady(p, pastRites, retries - 1));
            }
            return;
        }
        deliverPending(p, pastRites);
    }

    /**
     * Le joueur réapparaît (après l'écran de mort) : si sa remise attendait ce moment, elle a lieu un instant après,
     * quel que soit le temps passé sur l'écran de mort. Jamais avant l'heure de la remise prévue à la connexion (donc
     * toujours après le message de transparence et l'accueil), et jamais deux fois : {@link #deliverPending} retire
     * les récompenses de la liste avant de les donner.
     */
    void onRespawn(Player p) {
        Integer pastRites = awaitingRespawn.respawned(p.getUniqueId());
        if (pastRites != null) {
            debug(() -> p.getName() + " réapparaît : ses récompenses mises de côté lui sont remises dans "
                    + RESPAWN_DELAY / 20.0 + " s");
            later(RESPAWN_DELAY, () -> deliverWhenReady(p, pastRites, 0));
        }
    }

    /** Le joueur part : ce qui attendait sa réapparition attend maintenant sa prochaine connexion (rien n'est perdu). */
    void onQuit(Player p) {
        awaitingRespawn.forget(p.getUniqueId());
    }

    void deliverPending(Player p, int pastRites) {
        awaitingRespawn.forget(p.getUniqueId());
        if (resetPending()) {
            // l'ancienne partie est finie : ses récompenses ne sont plus dues (elles ne sont pas sauvegardées non plus)
            if (pendingRewards.containsKey(p.getUniqueId())) {
                debug(() -> p.getName() + " : récompenses mises de côté non remises (partie remise à zéro)");
            }
            return;
        }
        List<String> list = pendingRewards.remove(p.getUniqueId());
        if (list != null && !list.isEmpty()) {
            debug(() -> p.getName() + (pastRites > 0
                    ? " arrive en cours de partie : sa part de " + pastRites + " " + TextUtil.plural(pastRites, "rite", "rites")
                    + " lui est remise " : " revient : récompenses de rite mises de côté remises ") + list);
            plugin.msg().send(p, pastRites <= 0
                    ? "<light_purple>✦</light_purple> <gray>Pendant ton absence, les Gardiens t'ont mis ceci de côté :"
                    : pastRites == 1
                    ? "<light_purple>✦</light_purple> <gray>Ta part du Rite déjà accompli t'attendait :"
                    : "<light_purple>✦</light_purple> <gray>Ta part des Rites déjà accomplis t'attendait :");
            giveRewards(p, list);
            // écrit tout de suite : après un arrêt brutal, une ancienne sauvegarde les redonnerait une seconde fois
            plugin.state().markDirty();
            plugin.state().save(false);
        }
    }

    /**
     * Tout premier passage d'un joueur : sa part des rites déjà accomplis (ceux des chapitres précédents, tous
     * après la victoire) est mise de côté comme pour un absent, puis remise par {@link #deliverPending}. Appelé une
     * seule fois par joueur (la liste des joueurs connus est sauvegardée) ; après une remise à zéro, rien n'est dû.
     *
     * @return nombre de rites dont la part a été mise de côté
     */
    private int setAsidePastRiteRewards(Player p) {
        if (resetPending()) {
            return 0;
        }
        List<String> owed = new ArrayList<>();
        int rites = 0;
        for (ChaptersConfig.RiteDef rite : config.ritesBefore(plugin.state().getChapter(), plugin.state().isVictory())) {
            if (!rite.rewards().isEmpty()) {
                owed.addAll(rite.rewards());
                rites++;
            }
        }
        if (owed.isEmpty()) {
            return 0;
        }
        pendingRewards.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>()).addAll(owed);
        plugin.state().markDirty();
        final int n = rites;
        debug(() -> p.getName() + " arrive pour la première fois au chapitre " + plugin.state().getChapter()
                + (plugin.state().isVictory() ? " (après la victoire)" : "") + " : sa part de " + n + " "
                + TextUtil.plural(n, "rite", "rites") + " est mise de côté " + owed);
        return rites;
    }

    /** Un objet de récompense prêt à donner : modèle (quantité 1) + nombre d'exemplaires. */
    private record Reward(ItemStack prototype, int amount) {
    }

    private void giveRewards(Player p, List<String> rewards) {
        List<Component> names = new ArrayList<>();
        boolean dropped = false;
        for (String raw : rewards) {
            Reward rw = rewardItem(raw);
            if (rw == null) {
                continue;
            }
            names.add(Component.text(rw.amount() + " × ", NamedTextColor.WHITE).append(rw.prototype().effectiveName()));
            // objets non empilables (outils, potions...) : une pile par exemplaire
            int perStack = Math.max(1, rw.prototype().getMaxStackSize());
            for (int left = rw.amount(); left > 0; left -= perStack) {
                ItemStack stack = rw.prototype().clone();
                stack.setAmount(Math.min(perStack, left));
                for (ItemStack rest : p.getInventory().addItem(stack).values()) {
                    dropFor(p, rest);
                    dropped = true;
                }
            }
        }
        if (!names.isEmpty()) {
            plugin.msg().send(p, "<gray>Les Gardiens te remettent : <list>",
                    Msg.c("list", Component.join(JoinConfiguration.separator(Component.text(", ", NamedTextColor.GRAY)), names)));
        }
        if (dropped) {
            plugin.msg().send(p, "<yellow>Ton inventaire est plein : le reste t'attend à tes pieds. "
                    + "<gray>Toi seul peux le ramasser, et il ne disparaîtra pas.");
            p.playSound(p, Sound.ENTITY_ITEM_PICKUP, 0.8f, 0.6f);
        }
    }

    /**
     * Récompense qui ne tient pas dans l'inventaire : posée aux pieds du joueur, réservée à lui
     * (un voisin ne la ramasse pas), sans limite de durée et à l'abri du feu et de la lave.
     */
    private static void dropFor(Player p, ItemStack stack) {
        p.getWorld().dropItem(p.getLocation(), stack, it -> {
            it.setOwner(p.getUniqueId());
            it.setUnlimitedLifetime(true);
            it.setInvulnerable(true);
            it.setCanMobPickup(false);
            it.setPickupDelay(10);
        });
    }

    private @Nullable Reward rewardItem(String raw) {
        RewardSpec r;
        try {
            r = RewardSpec.parse(raw);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("[chapitres.yml, récompense] " + e.getMessage());
            return null;
        }
        Material m = Material.matchMaterial(r.material());
        if (m == null || !m.isItem() || m.isAir()) {
            plugin.getLogger().warning("[chapitres.yml, récompense] objet inconnu : " + r.material());
            return null;
        }
        ItemStack it = ItemStack.of(m, 1);
        if (r.potion() != null) {
            PotionType type = RegistryAccess.registryAccess().getRegistry(RegistryKey.POTION).get(Key.key(r.potion()));
            if (type == null) {
                plugin.getLogger().warning("[chapitres.yml, récompense] potion inconnue : " + r.potion());
            } else {
                it.editMeta(PotionMeta.class, meta -> meta.setBasePotionType(type));
            }
        }
        if (r.displayName() != null) {
            it.editMeta(meta -> meta.displayName(Component.text(r.displayName(), NamedTextColor.LIGHT_PURPLE)
                    .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false)));
            Keys.markCustom(it);
        }
        return new Reward(it, r.amount());
    }

    // ════════════════════════════════════════════════════════════
    //  Mise en scène
    // ════════════════════════════════════════════════════════════

    /**
     * true tant que la mise en scène de l'étape {@code myStage} peut continuer : aucun autre rite, chapitre ou victoire
     * n'est passé depuis, et la partie n'a pas été remise à zéro (« leqg reset confirmer » ne change pas l'étape :
     * sans ce test, le récit et l'annonce de l'offrande arrivaient après l'annonce de la remise à zéro).
     */
    private boolean stageStill(int myStage) {
        return stage == myStage && !resetPending();
    }

    private void chapterCeremony(int chapter, int myStage, Offering first) {
        if (!stageStill(myStage) || plugin.state().getChapter() != chapter) {
            return; // un autre changement de chapitre, la victoire ou une remise à zéro est passé entre-temps
        }
        ChaptersConfig.ChapterDef ch = config.chapter(chapter);
        plugin.msg().titleAll(ch.title(), ch.titleSub(), 20, 100, 30);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            p.playSound(p, Sound.BLOCK_BEACON_ACTIVATE, 1f, 0.9f);
            if (chapter >= GameState.MAX_CHAPTER) {
                p.playSound(p, Sound.BLOCK_END_PORTAL_SPAWN, 0.8f, 1f);
            }
        }
        coeurParticles(Particle.REVERSE_PORTAL, 120);
        long delay = 50;
        for (String line : ch.intro()) {
            later(delay, () -> {
                if (stageStill(myStage)) {
                    Bukkit.getServer().sendMessage(Msg.mm(line));
                }
            });
            delay += 60;
        }
        // si la première offrande a déjà été remplie pendant le récit, la suivante a eu sa propre annonce
        later(delay + 20, () -> {
            if (stageStill(myStage) && current == first) {
                announceOffering(false);
            }
        });
    }

    private void coeurParticles(Particle particle, int count) {
        Sanctuary s = plugin.sanctuary();
        if (!s.isBuilt()) {
            return;
        }
        Location c = s.at(0.5, 2.6, -5.5);
        if (c.getWorld() == null || !c.getWorld().isChunkLoaded(c.getBlockX() >> 4, c.getBlockZ() >> 4)) {
            return;
        }
        c.getWorld().spawnParticle(particle, c, count, 0.4, 0.6, 0.4, 0.05);
    }

    // ════════════════════════════════════════════════════════════
    //  Victoire
    // ════════════════════════════════════════════════════════════

    private void pollDragon() {
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() != World.Environment.THE_END) {
                continue;
            }
            DragonBattle battle = w.getEnderDragonBattle();
            if (battle == null) {
                continue;
            }
            boolean killed = battle.hasBeenPreviouslyKilled();
            Boolean before = dragonKilledSeen.put(w.getUID(), killed);
            if (killed && Boolean.FALSE.equals(before) && !plugin.state().isVictory()) {
                plugin.getLogger().info("Le Dragon de l'End a été vaincu (combat terminé dans " + w.getName() + ").");
                triggerVictory(false);
            }
        }
    }

    /**
     * La victoire : la Brume se dissipe, les héros sont gravés au Sanctuaire. Sans effet si déjà gagné.
     *
     * @param simulated true pour /leqg victoire (mêmes effets, mention dans le journal du serveur)
     * @return false si la victoire avait déjà eu lieu
     */
    public boolean triggerVictory(boolean simulated) {
        if (plugin.state().isVictory()) {
            return false;
        }
        if (resetPending()) {
            plugin.getLogger().info("Victoire ignorée : partie remise à zéro, redémarrage attendu.");
            return false;
        }
        List<String> offered = new ArrayList<>();
        for (Map.Entry<String, Integer> e : plugin.state().leaderboard()) {
            offered.add(e.getKey());
        }
        List<Present> inEnd = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() == World.Environment.THE_END) {
                for (Player p : w.getPlayers()) {
                    inEnd.add(Present.of(p));
                }
            }
        }
        List<Present> online = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            online.add(Present.of(p));
        }
        List<String> list = victoryHeroes(offered, inEnd, online);
        plugin.state().setHeroes(list);
        plugin.state().setVictory(true);
        plugin.brume().setEnabled(false);
        plugin.state().save(false);
        plugin.getLogger().info("VICTOIRE" + (simulated ? " (simulée par un admin)" : "") + " — "
                + (list.isEmpty() ? "aucun héros gravé : " + NO_HERO_REASON : "héros : " + String.join(", ", list)));
        Bukkit.getPluginManager().callEvent(new VictoryEvent(list));

        ChaptersConfig.Settings s = config.settings();
        plugin.msg().titleAll(s.victoryTitle(), s.victorySubtitle(), 20, 140, 40);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            p.playSound(p, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.2f);
        }
        int myStage = ++stage;
        long delay = 60;
        // aucun nom gravé (victoire simulée sans offrande ni joueur en jeu) : le récit ne parle pas des noms gravés
        for (String line : s.victoryStory(list.isEmpty())) {
            later(delay, () -> {
                if (stageStill(myStage) && plugin.state().isVictory()) {
                    Bukkit.getServer().sendMessage(Msg.mm(line));
                }
            });
            delay += 70;
        }
        if (!list.isEmpty()) { // aucun nom (personne pour la voir) : pas de ligne vide
            later(delay, () -> {
                if (stageStill(myStage) && plugin.state().isVictory()) {
                    plugin.msg().broadcast("<gold>✦ Héros de Valbrume :</gold> <white><names>",
                            Msg.p("names", String.join(", ", list)));
                }
            });
        }
        celebrate(s.fireworks());
        refreshHud();
        refreshMenus();
        return true;
    }

    /**
     * Pourquoi aucun nom n'est gravé (réponse de « leqg victoire » et console) : seulement possible avec une victoire
     * simulée sur une partie sans offrande, quand les seuls connectés sont des spectateurs (ou que personne ne l'est).
     */
    static final String NO_HERO_REASON = "personne n'a fait d'offrande et aucun joueur n'est en jeu"
            + " (les spectateurs ne comptent pas)";

    /** Un joueur présent à la victoire, dans l'End ou simplement connecté : son pseudo, et s'il est spectateur. */
    record Present(String name, boolean spectator) {
        static Present of(Player p) {
            return new Present(p.getName(), p.getGameMode() == org.bukkit.GameMode.SPECTATOR);
        }
    }

    /**
     * Les héros gravés au Hall à la victoire : ceux qui ont fait des offrandes au Cœur (classement) puis les joueurs
     * présents dans l'End, sans doublon. Si la liste est vide (« leqg victoire » sur une partie sans offrande, personne
     * dans l'End), les joueurs connectés ; et sans eux, aucun nom. Un spectateur (l'admin qui regarde le combat) ne
     * compte jamais, ni dans l'End ni parmi les connectés ; celui qui a fait des offrandes reste un héros.
     */
    static List<String> victoryHeroes(List<String> offered, List<Present> inEnd, List<Present> online) {
        LinkedHashSet<String> heroes = new LinkedHashSet<>();
        for (String n : offered) {
            if (n != null && !n.isBlank()) {
                heroes.add(n);
            }
        }
        addPlaying(heroes, inEnd);
        if (heroes.isEmpty()) {
            addPlaying(heroes, online);
        }
        return new ArrayList<>(heroes);
    }

    private static void addPlaying(Set<String> heroes, List<Present> present) {
        for (Present p : present) {
            if (p != null && !p.spectator() && p.name() != null && !p.name().isBlank()) {
                heroes.add(p.name());
            }
        }
    }

    /** Annule la victoire (admin) : la Brume revient. Les effets des autres modules ne sont pas annulés. */
    boolean cancelVictory() {
        if (!plugin.state().isVictory() || resetPending()) {
            return false;
        }
        stage++; // plus de récit de victoire ni de feux d'artifice en attente
        showPendingUntil = 0;
        returningHeroes.clear();
        plugin.state().setVictory(false);
        plugin.state().setHeroes(List.of());
        plugin.brume().setEnabled(true);
        refreshHud();
        refreshMenus();
        return true;
    }

    private static final Color[] FIREWORK_COLORS = {Color.fromRGB(0xE0C3FC), Color.fromRGB(0x8EC5FC), Color.fromRGB(0xFFD86B),
            Color.fromRGB(0xFFFFFF), Color.fromRGB(0xC08CFF), Color.fromRGB(0x9BE7A6)};

    /** Délai pendant lequel le feu d'artifice du Sanctuaire attend le retour des héros (ils sont dans l'End). */
    private static final long SHOW_WAIT_MS = 20 * 60 * 1000L;
    /** Feu d'artifice du Sanctuaire encore à tirer (0 = aucun) : heure limite, en ms. */
    private long showPendingUntil;
    /** Les héros qui étaient dans l'End à la victoire : le feu d'artifice part quand l'un d'eux revient. */
    private final Set<UUID> returningHeroes = new HashSet<>();

    /** Quelqu'un est-il au Sanctuaire pour voir le spectacle ? */
    private boolean someoneAtSanctuary() {
        Sanctuary s = plugin.sanctuary();
        if (!s.isBuilt()) {
            return false;
        }
        Location c = s.at(0.5, 1, 0.5);
        return c.getWorld() != null && c.getWorld().isChunkLoaded(c.getBlockX() >> 4, c.getBlockZ() >> 4)
                && !c.getNearbyPlayers(64).isEmpty();
    }

    /**
     * Au moment de la victoire, les héros sont dans l'End : une gerbe de fusées autour de chacun d'eux,
     * puis le grand feu d'artifice du Sanctuaire dès que l'un d'eux y revient (ou tout de suite s'il y a du monde).
     * Un spectateur dans l'End n'a ni gerbe de fusées ni retour attendu (même s'il est gravé pour ses offrandes, voir
     * {@link #victoryHeroes}).
     */
    private void celebrate(int total) {
        int myStage = stage;
        int n = 0;
        returningHeroes.clear();
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() != World.Environment.THE_END) {
                continue;
            }
            for (Player p : w.getPlayers()) {
                if (p.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
                    continue;
                }
                returningHeroes.add(p.getUniqueId());
                for (int i = 0; i < 8; i++) {
                    final int k = n++;
                    later(30 + i * 10L, () -> {
                        if (stageStill(myStage) && plugin.state().isVictory() && p.isConnected() && p.getWorld().equals(w)) {
                            double angle = k * 2.399;
                            spawnRocket(p.getLocation().add(Math.cos(angle) * 4, 1, Math.sin(angle) * 4), k);
                        }
                    });
                }
            }
        }
        if (someoneAtSanctuary()) {
            launchFireworks(total);
        }
        if (!returningHeroes.isEmpty()) {
            showPendingUntil = System.currentTimeMillis() + SHOW_WAIT_MS;
        }
    }

    /** Appelé régulièrement : tire le feu d'artifice en attente dès que quelqu'un revient au Sanctuaire. */
    private void checkPendingShow() {
        if (showPendingUntil == 0) {
            return;
        }
        if (!plugin.state().isVictory() || System.currentTimeMillis() > showPendingUntil) {
            showPendingUntil = 0;
            return;
        }
        Sanctuary s = plugin.sanctuary();
        if (!s.isBuilt()) {
            return;
        }
        Location c = s.at(0.5, 1, 0.5);
        for (UUID id : returningHeroes) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.getWorld().equals(c.getWorld()) && p.getLocation().distanceSquared(c) <= 64 * 64) {
                showPendingUntil = 0;
                returningHeroes.clear();
                plugin.msg().broadcast("<gold>✦</gold> <gray>Le Sanctuaire fête le retour de ses héros !");
                launchFireworks(config.settings().fireworks());
                return;
            }
        }
    }

    private void launchFireworks(int total) {
        Sanctuary s = plugin.sanctuary();
        if (!s.isBuilt() || total <= 0) {
            return;
        }
        int myStage = stage;
        for (int i = 0; i < total; i++) {
            final int k = i;
            later(40 + i * 8L, () -> {
                if (!stageStill(myStage) || !plugin.state().isVictory()) {
                    return;
                }
                Location c = s.at(0.5, 1, 0.5);
                World w = c.getWorld();
                if (w == null || !w.isChunkLoaded(c.getBlockX() >> 4, c.getBlockZ() >> 4)
                        || c.getNearbyPlayers(96).isEmpty()) {
                    return;
                }
                double angle = k * 2.399; // angle d'or : réparti tout autour de la plateforme
                double radius = 3 + (k % 5);
                spawnRocket(c.clone().add(Math.cos(angle) * radius, 0.5, Math.sin(angle) * radius), k);
            });
        }
    }

    /** Une fusée de la victoire (inoffensive : voir ProgressionListener#onFireworkDamage). */
    private static void spawnRocket(Location at, int k) {
        World w = at.getWorld();
        if (w == null || !w.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
            return;
        }
        w.spawn(at, Firework.class, fw -> {
            fw.getPersistentDataContainer().set(Keys.ENTITY_ROLE, PersistentDataType.STRING, ROLE_FIREWORK);
            FireworkMeta meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder()
                    .with(FireworkEffect.Type.values()[k % FireworkEffect.Type.values().length])
                    .withColor(FIREWORK_COLORS[k % FIREWORK_COLORS.length], FIREWORK_COLORS[(k + 2) % FIREWORK_COLORS.length])
                    .withFade(FIREWORK_COLORS[(k + 4) % FIREWORK_COLORS.length])
                    .trail(true).flicker(k % 2 == 0).build());
            meta.setPower(1 + (k % 2));
            fw.setFireworkMeta(meta);
        });
    }

    // ════════════════════════════════════════════════════════════
    //  HUD et affichages
    // ════════════════════════════════════════════════════════════

    static String roman(int chapter) {
        return chapter >= 1 && chapter < ROMAN.length ? ROMAN[chapter] : String.valueOf(chapter);
    }

    /** Libellé court de l'étape : « Offrande 3/10 », « Le Rite de la Forge », « Offrande bonus »... */
    String stepLabel() {
        int chapter = plugin.state().getChapter();
        ChaptersConfig.ChapterDef ch = config.chapter(chapter);
        if (plugin.state().isVictory()) {
            return "Valbrume est libérée";
        }
        if (resetPending()) {
            return "En attente du redémarrage"; // l'offrande en mémoire est celle de l'ancienne partie
        }
        if (current != null && current.isRite() && ch.rite() != null) {
            return ch.rite().name();
        }
        if (ch.quota() <= 0) {
            return "Offrande bonus";
        }
        return "Offrande " + Math.min(ch.quota(), completedInChapter + 1) + "/" + ch.quota();
    }

    private void applyHud() {
        GameState st = plugin.state();
        int chapter = st.getChapter();
        ChaptersConfig.ChapterDef ch = config.chapter(chapter);
        boolean victory = st.isVictory();
        // remise à zéro en attente : l'offrande en mémoire est celle de l'ancienne partie, on ne la montre plus
        boolean reset = resetPending();
        double progress = victory ? 1 : reset ? 0 : currentOfferingProgress();
        int pct = TextUtil.percent(progress);
        String color = ch.color();
        var r = new net.kyori.adventure.text.minimessage.tag.resolver.TagResolver[]{
                Msg.p("roman", roman(chapter)), Msg.p("name", ch.name()), Msg.p("step", stepLabel()),
                Msg.p("pct", pct), Msg.p("lueurs", st.getLueurs()), Msg.p("chunks", plugin.brume().unlockedCount()),
                Msg.p("online", Bukkit.getOnlinePlayers().size()), Msg.p("obj", ch.objective() == null ? "" : ch.objective())};

        Component barName;
        if (victory) {
            barName = Msg.mm("<gold>✦ Valbrume est libérée ✦</gold> <gray>— merci, Éveillés !");
        } else if (reset) {
            barName = Msg.mm("<gray>Partie remise à zéro</gray> <dark_gray>—</dark_gray> <white>une toute nouvelle aventure"
                    + " commence au redémarrage du serveur");
        } else if (chapter >= GameState.MAX_CHAPTER && ch.objective() != null) {
            barName = Msg.mm("<" + color + ">Chapitre <roman> · <name></" + color + "> <dark_gray>—</dark_gray> <light_purple><obj></light_purple> <gray>· bonus <pct> %", r);
        } else {
            barName = Msg.mm("<" + color + ">Chapitre <roman> · <name></" + color + "> <dark_gray>—</dark_gray> <white><step></white> <gray><pct> %", r);
        }

        List<Component> lines;
        Component header;
        Component footer;
        if (reset) {
            // le chapitre, les Lueurs et les chunks sont déjà ceux de la NOUVELLE partie (à zéro), alors que l'ancien
            // monde, son Sanctuaire et ses chunks libérés sont toujours là : le tableau et la liste n'en montrent rien
            lines = resetSidebarLines(Bukkit.getOnlinePlayers().size());
            header = resetTabHeader();
            footer = resetTabFooter();
        } else {
            lines = new ArrayList<>();
            lines.add(Component.empty());
            lines.add(Msg.mm("<gray>Chapitre <white><roman></white> · <" + color + "><name>", r));
            lines.add(Msg.mm("<yellow>✦ Lueurs : <white><lueurs>", r));
            if (victory) {
                lines.add(Msg.mm("<gold>❖ Valbrume libérée !"));
            } else if (current != null && current.isRite()) {
                lines.add(Msg.mm("<light_purple>❖ Rite : <white><pct> %", r));
            } else if (ch.quota() <= 0) {
                lines.add(Msg.mm("<light_purple>❖ Bonus : <white><pct> %", r));
            } else {
                lines.add(Msg.mm("<light_purple>❖ <step> · <white><pct> %", r));
            }
            lines.add(Msg.mm("<aqua>☁ Chunks libérés : <white><chunks>", r));
            lines.add(Msg.mm("<green>☺ En ligne : <white><online>", r));
            if (!victory && chapter >= GameState.MAX_CHAPTER && ch.objective() != null) {
                lines.add(Msg.mm("<dark_purple>☠ Vaincre l'Ombre Ailée"));
            }
            lines.add(Component.text(" "));
            lines.add(Msg.mm(SIDEBAR_HELP));

            header = Msg.mm("\n" + TAB_TITLE + "\n<gray>Chapitre <roman> · <" + color + "><name></" + color + ">\n", r);
            footer = Msg.mm("\n<yellow>✦ <lueurs> " + TextUtil.plural(st.getLueurs(), "Lueur", "Lueurs")
                    + "</yellow> <dark_gray>·</dark_gray> <aqua><chunks> "
                    + TextUtil.plural(plugin.brume().unlockedCount(), "chunk libéré", "chunks libérés") + "</aqua> "
                    + "<dark_gray>·</dark_gray> " + (victory ? "<gold>Valbrume libérée</gold>"
                    : "<light_purple><step> · <pct> %</light_purple>")
                    + "\n" + TAB_HELP + "\n", r);
        }

        hud.apply(new Hud.Model(barName, (float) progress, victory ? BossBar.Color.YELLOW : ch.barColor(),
                Msg.mm(config.settings().sidebarTitle()), lines, header, footer), Bukkit.getOnlinePlayers());
        displays.update(coeurDisplayText(r, progress, color, victory, ch), hallText());
    }

    /** Titre de la liste des joueurs (Tab), et les commandes rappelées en bas du tableau et de la liste. */
    private static final String TAB_TITLE = "<gradient:#8ec5fc:#e0c3fc><bold>LEQG — La Brume</bold></gradient>";
    private static final String SIDEBAR_HELP = "<dark_gray>/coeur · /journal · /hud";
    private static final String TAB_HELP = "<dark_gray>/journal · /coeur · /classement · /brume · /hud</dark_gray>";

    /**
     * Le tableau latéral entre « leqg reset confirmer » et le redémarrage : ni chapitre, ni Lueurs, ni chunks libérés
     * (ceux de la nouvelle partie, encore à zéro), seulement la remise à zéro, les joueurs en ligne et les commandes.
     */
    static List<Component> resetSidebarLines(int online) {
        return List.of(Component.empty(),
                Msg.mm("<gray>❖ Partie remise à zéro"),
                Msg.mm("<white>Nouvelle partie au redémarrage"),
                Msg.mm("<green>☺ En ligne : <white><online>", Msg.p("online", online)),
                Component.text(" "),
                Msg.mm(SIDEBAR_HELP));
    }

    /** En-tête de la liste des joueurs pendant une remise à zéro en attente (sans le chapitre de la nouvelle partie). */
    static Component resetTabHeader() {
        return Msg.mm("\n" + TAB_TITLE + "\n<gray>Partie remise à zéro\n");
    }

    /** Pied de la liste des joueurs pendant une remise à zéro en attente (sans Lueurs ni chunks). */
    static Component resetTabFooter() {
        return Msg.mm("\n<white>Une toute nouvelle aventure commence au redémarrage du serveur</white>\n" + TAB_HELP + "\n");
    }

    private Component coeurDisplayText(net.kyori.adventure.text.minimessage.tag.resolver.TagResolver[] r, double progress,
                                       String color, boolean victory, ChaptersConfig.ChapterDef ch) {
        if (victory) {
            return Msg.mm("<gradient:#ffd86b:#fff6c9><bold>✦ Le Cœur de Valbrume ✦</bold></gradient>\n"
                    + "<gold>La Brume s'est dissipée</gold>\n<gray><i>Merci, Éveillés de LEQG</i></gray>");
        }
        if (resetPending()) {
            return Msg.mm("<light_purple><bold>✦ Le Cœur de Valbrume ✦</bold></light_purple>\n<gray>Le Cœur sommeille</gray>\n"
                    + "<gray><i>Une toute nouvelle aventure commence\nau redémarrage du serveur</i></gray>");
        }
        String bar = TextUtil.bar(progress, 14, "light_purple");
        String step = ch.quota() <= 0 && ch.objective() != null
                ? "<light_purple>Le Sceau est ouvert</light_purple>\n<white><obj></white>\n<gray>Offrande bonus · <yellow><pct> %</yellow>"
                : "<white><step></white> <dark_gray>·</dark_gray> <yellow><pct> %</yellow>";
        return Msg.mm("<light_purple><bold>✦ Le Cœur de Valbrume ✦</bold></light_purple>\n"
                + "<" + color + ">Chapitre <roman> — <name></" + color + ">\n" + step + "\n" + bar
                + "\n<gray><i>Clic droit pour offrir</i></gray>", r);
    }

    /**
     * Les héros de la partie gagnée, relevés à chaque rafraîchissement du HUD : « leqg reset confirmer » les efface
     * de l'état, le Hall les montre encore jusqu'au redémarrage.
     */
    private List<String> heroesOfWonGame = List.of();

    private Component hallText() {
        GameState st = plugin.state();
        if (resetPending()) {
            return hallResetText(heroesOfWonGame);
        }
        heroesOfWonGame = st.isVictory() ? List.copyOf(st.getHeroes()) : List.of();
        if (st.isVictory()) {
            String date = st.getVictoryAt() > 0
                    ? java.time.Instant.ofEpochMilli(st.getVictoryAt()).atZone(ZoneId.systemDefault()).toLocalDate()
                    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    : LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            return hallVictoryText(st.getHeroes(), date);
        }
        StringBuilder sb = new StringBuilder("<gold><bold>⚑ Hall des Éveillés ⚑</bold></gold>\n"
                + "<gray><i>Les plus généreux envers le Cœur</i></gray>\n");
        List<Map.Entry<String, Integer>> top = st.leaderboard();
        List<net.kyori.adventure.text.minimessage.tag.resolver.TagResolver> rs = new ArrayList<>();
        if (top.isEmpty()) {
            sb.append("\n<gray><i>Personne n'a encore rien offert…\nsoyez les premiers !</i></gray>");
        }
        String[] medals = {"<#ffd700>", "<#d8d8d8>", "<#cd7f32>", "<gray>", "<gray>"};
        for (int i = 0; i < top.size() && i < 5; i++) {
            sb.append('\n').append(medals[i]).append(i + 1).append(".</").append(medals[i], 1, medals[i].length() - 1)
                    .append("> <white><n").append(i).append("></white> <dark_gray>—</dark_gray> <yellow><p").append(i).append("></yellow>");
            rs.add(Msg.p("n" + i, top.get(i).getKey()));
            rs.add(Msg.p("p" + i, top.get(i).getValue()));
        }
        return Msg.mm(sb.toString(), rs.toArray(new net.kyori.adventure.text.minimessage.tag.resolver.TagResolver[0]));
    }

    /** Les noms en lignes de « <white><h0></white> »… (12 lignes au plus), ajoutés à {@code sb} et {@code rs}. */
    private static void appendNames(StringBuilder sb, List<net.kyori.adventure.text.minimessage.tag.resolver.TagResolver> rs,
                                    List<String> names) {
        List<String> lines = TextUtil.wrapNames(names, " · ", 34);
        for (int i = 0; i < lines.size() && i < 12; i++) {
            sb.append("\n<white><h").append(i).append("></white>");
            rs.add(Msg.p("h" + i, lines.get(i)));
        }
    }

    /**
     * Le Hall après la victoire : les noms des héros et la date. Sans aucun nom (victoire forcée par l'admin, sans
     * offrande ni joueur pour la voir), il dit seulement que Valbrume est libérée.
     */
    static Component hallVictoryText(List<String> heroes, String date) {
        List<net.kyori.adventure.text.minimessage.tag.resolver.TagResolver> rs = new ArrayList<>();
        StringBuilder sb = new StringBuilder("<gradient:#ffd86b:#fff6c9><bold>✦ Hall des héros ✦</bold></gradient>\n");
        if (TextUtil.wrapNames(heroes, " · ", 34).isEmpty()) {
            sb.append("<gray><i>Valbrume est libérée de la Brume</i></gray>");
        } else {
            sb.append("<gray><i>Ici sont gravés les noms des Éveillés\nqui ont libéré Valbrume de la Brume</i></gray>\n");
            appendNames(sb, rs, heroes);
        }
        sb.append("\n\n<dark_gray>— le <date> —</dark_gray>");
        rs.add(Msg.p("date", date));
        return Msg.mm(sb.toString(), rs.toArray(new net.kyori.adventure.text.minimessage.tag.resolver.TagResolver[0]));
    }

    /**
     * Le Hall entre « leqg reset confirmer » et le redémarrage, comme le texte du Cœur : une nouvelle aventure commence
     * au redémarrage (plus d'invitation à offrir). Si l'ancienne partie était gagnée, ses héros restent affichés.
     */
    static Component hallResetText(List<String> heroesOfWonGame) {
        List<net.kyori.adventure.text.minimessage.tag.resolver.TagResolver> rs = new ArrayList<>();
        StringBuilder sb = new StringBuilder("<gold><bold>⚑ Hall des Éveillés ⚑</bold></gold>\n"
                + "<gray><i>Une toute nouvelle aventure commence\nau redémarrage du serveur</i></gray>");
        if (!TextUtil.wrapNames(heroesOfWonGame, " · ", 34).isEmpty()) {
            sb.append("\n\n<gold>Héros de la partie précédente :</gold>");
            appendNames(sb, rs, heroesOfWonGame);
        }
        return Msg.mm(sb.toString(), rs.toArray(new net.kyori.adventure.text.minimessage.tag.resolver.TagResolver[0]));
    }

    /** Redessine les menus du Cœur ouverts (après un dépôt, une relance...). */
    void refreshMenus() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof CoeurMenu menu) {
                menu.render(p);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Joueurs : connexion, journal, classement
    // ════════════════════════════════════════════════════════════

    /** Accueil d'un joueur (ticks après la connexion) : après le message de transparence du chat (40 ticks). */
    static final long WELCOME_DELAY = 70;
    /**
     * Remise des récompenses mises de côté (part des rites déjà accomplis pour un nouveau venu, ou ce que les Gardiens
     * ont gardé pour un absent) : après le message de transparence (40 ticks) et l'accueil (70 ticks), jamais mêlée à eux.
     */
    static final long PENDING_DELAY = WELCOME_DELAY + 30;
    /**
     * Joueur sur l'écran de mort à ce moment-là : nouvel essai toutes les 2 s, pendant 3 minutes au plus ; au-delà,
     * la remise se fait à sa réapparition ({@link #RESPAWN_DELAY} ticks après).
     */
    static final long PENDING_RETRY = 40;
    static final int PENDING_RETRIES = 90;
    /** Après la réapparition : le temps que l'écran de mort se ferme et que le monde s'affiche. */
    static final long RESPAWN_DELAY = 20;
    /** Écart entre deux lignes de récit, comme pendant la mise en scène d'un chapitre. */
    static final long NARRATION_SPACING = 60;

    /** Partie remise à zéro, en attendant le redémarrage : ce que l'accueil dit à la place de l'offrande. */
    static final String RESET_WELCOME = "<gray>La partie vient d'être remise à zéro : une toute nouvelle aventure commence"
            + " au redémarrage du serveur.";

    /**
     * L'accueil d'un joueur (textes MiniMessage, {@code <name>} = son pseudo), choisi au moment de l'afficher.
     *
     * @param lines    lignes à envoyer, dans l'ordre
     * @param offering suivies de la ligne « Chapitre … · offrande en cours [Voir l'offrande] »
     */
    record Welcome(List<String> lines, boolean offering) {
    }

    /**
     * @param first        tout premier passage du joueur
     * @param introTold    le récit de l'Éveil va suivre (il dit déjà comment commencer)
     * @param hero         son nom est gravé au Hall des héros
     * @param resetPending « leqg reset confirmer » attend le redémarrage : plus d'offrande à montrer
     * @param noHeroes     la victoire n'a gravé aucun nom au Hall (victoire simulée sans offrande ni joueur en jeu) :
     *                     l'accueil ne parle pas des noms des héros
     */
    static Welcome welcome(boolean first, boolean introTold, boolean victory, boolean hero, boolean resetPending,
                           boolean noHeroes) {
        if (resetPending) {
            return new Welcome(List.of(first
                    ? "<light_purple>✦</light_purple> Bienvenue au Sanctuaire, <white><name></white> ! " + RESET_WELCOME
                    : "<light_purple>✦</light_purple> " + RESET_WELCOME), false);
        }
        if (victory) {
            if (first) {
                // plus d'offrande ni de carte à expliquer : la Brume est partie
                return new Welcome(List.of("<light_purple>✦</light_purple> Bienvenue au Sanctuaire, <white><name></white> ! "
                        + "<gray>La Brume s'est dissipée : <gold>Valbrume est libérée</gold>, et le monde entier est à toi."
                        + (noHeroes ? " <yellow>/journal</yellow> raconte toute l'histoire."
                        : " Les noms de ses héros sont gravés au Sanctuaire, et <yellow>/journal</yellow> raconte toute"
                        + " l'histoire.")), false);
            }
            return new Welcome(List.of(hero
                    ? "<gold>✦ Valbrume est libérée !</gold> <gray>Ton nom brille au Hall des héros, au Sanctuaire."
                    : noHeroes ? "<gold>✦ Valbrume est libérée !</gold> <gray>Le monde entier est à toi !"
                    : "<gold>✦ Valbrume est libérée !</gold> <gray>Les noms de ses héros brillent au Sanctuaire. Le monde"
                    + " entier est à toi !"), false);
        }
        if (first && introTold) {
            // le récit qui suit dit déjà comment commencer (clic droit sur le Cœur, /brume, /journal)
            return new Welcome(List.of("<light_purple>✦</light_purple> Bienvenue au Sanctuaire, <white><name></white> ! "
                    + "<gray>Le Cœur de Valbrume compte sur toi."), true);
        }
        if (first) {
            return new Welcome(List.of("<light_purple>✦</light_purple> Bienvenue au Sanctuaire, <white><name></white> ! "
                    + "<gray>Le Cœur de Valbrume compte sur toi : <yellow>clic droit</yellow> sur le Cœur pour voir"
                    + " son offrande, <yellow>/brume</yellow> pour la carte, <yellow>/journal</yellow> pour l'histoire."), true);
        }
        return new Welcome(List.of(), true);
    }

    void onJoin(Player p) {
        // une réapparition ne remet rien avant l'heure de la remise prévue ci-dessous (après l'accueil)
        awaitingRespawn.joined(p.getUniqueId());
        boolean first = knownPlayers.add(p.getUniqueId());
        int pastRites = first ? setAsidePastRiteRewards(p) : 0;
        plugin.state().markDirty();
        hud.attach(p);
        refreshHud();
        // Les tâches différées testent isConnected() et non isOnline() : si le joueur se reconnecte entre-temps,
        // isOnline() de l'ANCIEN objet Player redevient vrai, et des objets donnés à cet ancien inventaire seraient
        // perdus. La nouvelle connexion a ses propres tâches ; ce qui n'est pas remis reste mis de côté (sauvegardé).
        later(PENDING_DELAY, () -> deliverWhenReady(p, pastRites, PENDING_RETRIES));
        // tout premier passage au chapitre I : le récit de l'Éveil (la mise en scène n'a lieu qu'aux changements
        // de chapitre), après l'accueil et le message de transparence
        boolean intro = first && plugin.state().getChapter() == GameState.MIN_CHAPTER && !plugin.state().isVictory()
                && !resetPending() && !config.chapter(GameState.MIN_CHAPTER).intro().isEmpty();
        int joinStage = stage;
        if (intro) {
            long delay = WELCOME_DELAY;
            for (String line : config.chapter(GameState.MIN_CHAPTER).intro()) {
                delay += NARRATION_SPACING;
                later(delay, () -> {
                    if (p.isConnected() && stageStill(joinStage)) {
                        p.sendMessage(Msg.mm(line));
                    }
                });
            }
        }
        if (!config.settings().welcome()) {
            return;
        }
        later(WELCOME_DELAY, () -> {
            if (!p.isConnected()) {
                return;
            }
            // choisi maintenant : une victoire, une remise à zéro ou un autre chapitre a pu passer depuis la connexion
            Welcome w = welcome(first, intro && stageStill(joinStage), plugin.state().isVictory(),
                    plugin.state().getHeroes().contains(p.getName()), resetPending(), plugin.state().getHeroes().isEmpty());
            for (String line : w.lines()) {
                plugin.msg().send(p, line, Msg.p("name", p.getName()));
            }
            if (!w.offering()) {
                return;
            }
            Component view = Component.text("[Voir l'offrande]", NamedTextColor.LIGHT_PURPLE)
                    .clickEvent(ClickEvent.callback(a -> {
                        if (a instanceof Player pl) {
                            openCoeurMenu(pl);
                        }
                    }, o -> o.uses(-1).lifetime(java.time.Duration.ofHours(1))));
            plugin.msg().send(p, "<gray>Chapitre <white><roman> — <name></white> · <step> : <list> <view>",
                    Msg.p("roman", roman(plugin.state().getChapter())), Msg.p("name", chapterName(plugin.state().getChapter())),
                    Msg.p("step", stepLabel()), Msg.c("list", currentOfferingSummary()), Msg.c("view", view));
        });
    }

    /** Première page du journal entre « leqg reset confirmer » et le redémarrage (à la place du chapitre et des chiffres). */
    static final String RESET_JOURNAL_PAGE = "<dark_purple><bold>Journal des\nÉveillés</bold></dark_purple>\n\n"
            + "<black>Partie remise à zéro.</black>\n\n<dark_gray>Une toute nouvelle aventure commence au redémarrage du"
            + " serveur.</dark_gray>\n\n<gray><i>Tenu par Elya l'Oracle</i></gray>";

    /** Dernière page du journal après la victoire ; sans aucun nom gravé, elle ne parle pas des noms des héros. */
    static String epilogue(boolean noHeroes) {
        return "<gold><bold>Épilogue</bold></gold>\n\nL'Ombre Ailée est tombée. La Brume s'est retirée de Valbrume, "
                + "et les rivières chantent de nouveau.\n\n" + (noHeroes ? "" : "Les noms des héros sont gravés au Sanctuaire.\n\n")
                + "<dark_purple>Merci, Éveillés.</dark_purple>";
    }

    /** Ouvre le journal (livre) : pages des chapitres atteints. */
    void openJournal(Player p) {
        GameState st = plugin.state();
        int chapter = st.getChapter();
        List<Component> pages = new ArrayList<>();
        if (resetPending()) {
            // chapitre, Lueurs et chunks sont déjà ceux de la nouvelle partie (à zéro) : comme le tableau, on n'en dit rien
            pages.add(Msg.mm(RESET_JOURNAL_PAGE));
        } else {
            // après la victoire, l'offrande en mémoire n'a plus de sens : pas de pourcentage
            String step = st.isVictory() ? "<dark_purple>Valbrume est libérée !</dark_purple>" : "<step> : <black><pct> %</black>";
            pages.add(Msg.mm("<dark_purple><bold>Journal des\nÉveillés</bold></dark_purple>\n\n<black>Chapitre actuel :</black>\n"
                            + "<dark_blue><roman> — <name></dark_blue>\n\n<dark_gray>Lueurs : <black><l></black>\nChunks libérés : <black><c></black>\n"
                            + step + "</dark_gray>\n\n<gray><i>Tenu par Elya l'Oracle</i></gray>",
                    Msg.p("roman", roman(chapter)), Msg.p("name", chapterName(chapter)), Msg.p("l", st.getLueurs()),
                    Msg.p("c", plugin.brume().unlockedCount()), Msg.p("step", stepLabel()),
                    Msg.p("pct", TextUtil.percent(currentOfferingProgress()))));
        }
        for (int n = GameState.MIN_CHAPTER; n <= chapter; n++) {
            for (String page : config.chapter(n).journal()) {
                pages.add(Msg.mm(page));
            }
        }
        if (st.isVictory()) {
            pages.add(Msg.mm(epilogue(st.getHeroes().isEmpty())));
        }
        p.openBook(Book.book(Component.text("Journal des Éveillés"), Component.text("Elya l'Oracle"), pages));
        p.playSound(p, Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
    }

    /** /classement entre « leqg reset confirmer » et le redémarrage. */
    static final String RESET_LEADERBOARD = " <gray>Partie remise à zéro : le classement repart de zéro avec la"
            + " nouvelle partie, qui commence au redémarrage du serveur.";

    /** Classement des contributions (chat, lisible aussi en console). */
    void sendLeaderboard(org.bukkit.command.CommandSender to) {
        List<Map.Entry<String, Integer>> top = plugin.state().leaderboard();
        plugin.msg().send(to, "<gold><bold>Classement des Éveillés</bold></gold> <dark_gray>(points de contribution au Cœur)");
        if (resetPending()) {
            // les contributions sont déjà celles de la nouvelle partie (aucune) : pas de « À toi de jouer ! » au Cœur
            // qui sommeille
            plugin.msg().raw(to, RESET_LEADERBOARD);
            return;
        }
        if (top.isEmpty()) {
            plugin.msg().raw(to, " <gray><i>Personne n'a encore rien offert au Cœur. À toi de jouer !");
            return;
        }
        String[] colors = {"#ffd700", "#d8d8d8", "#cd7f32"};
        for (int i = 0; i < top.size() && i < 10; i++) {
            String c = i < 3 ? colors[i] : "gray";
            plugin.msg().raw(to, " <" + c + "><rank>.</" + c + "> <white><n></white> <dark_gray>—</dark_gray> <yellow><p></yellow> <gray>point<s>",
                    Msg.p("rank", i + 1), Msg.p("n", top.get(i).getKey()), Msg.p("p", top.get(i).getValue()),
                    Msg.p("s", top.get(i).getValue() >= 2 ? "s" : ""));
        }
        if (to instanceof Player p) {
            int mine = plugin.state().getContribution(p.getUniqueId());
            int rank = 0;
            for (int i = 0; i < top.size(); i++) {
                if (top.get(i).getKey().equals(p.getName())) {
                    rank = i + 1;
                    break;
                }
            }
            plugin.msg().raw(to, rank > 0
                            ? " <gray>Toi : <white><r><e></white> place <dark_gray>(score : <yellow><p></yellow>)</dark_gray>."
                            : " <gray>Toi : pas encore d'offrande. Le Cœur t'attend !",
                    Msg.p("r", rank), Msg.p("e", rank == 1 ? "re" : "e"), Msg.p("p", mine));
        }
    }

    long completedTotal() {
        return completedTotal;
    }
}
