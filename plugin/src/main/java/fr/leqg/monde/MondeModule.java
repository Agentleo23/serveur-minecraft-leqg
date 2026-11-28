package fr.leqg.monde;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Module;
import fr.leqg.core.event.ChapterChangeEvent;
import fr.leqg.core.event.VictoryEvent;
import fr.leqg.monde.coffre.BrumeChestManager;
import fr.leqg.monde.coffre.ChestConfig;
import fr.leqg.monde.marchand.MerchantConfig;
import fr.leqg.monde.marchand.MerchantManager;
import fr.leqg.monde.nuit.NightConfig;
import fr.leqg.monde.nuit.NightManager;
import fr.leqg.monde.pnj.DialogueService;
import fr.leqg.monde.pnj.NpcConfig;
import fr.leqg.monde.pnj.NpcManager;
import fr.leqg.monde.quete.QuestConfig;
import fr.leqg.monde.quete.QuestDef;
import fr.leqg.monde.quete.QuestManager;
import fr.leqg.monde.util.DayPhase;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Module "monde" : les Gardiens du Sanctuaire (PNJ et dialogues), leurs quêtes communes, Orvin le
 * marchand ambulant, les Coffres de Brume (et les Pages perdues d'Aldric) et les Nuits de Brume.
 * Voir docs/dev/SPEC.md §7.
 *
 * <p>Tout fonctionne même si le Sanctuaire n'est pas encore construit : les Gardiens attendent
 * (l'entretien réessaie toutes les 5 s et à chaque changement de chapitre).</p>
 */
public final class MondeModule implements Module, Listener {

    private final LeqgPlugin plugin;
    private ConfigurationSection data = new MemoryConfiguration();

    private NpcConfig npcConfig;
    private QuestConfig questConfig;
    private MerchantConfig merchantConfig;
    private ChestConfig chestConfig;
    private NightConfig nightConfig;
    private Texts pnjTexts;
    private Texts questTexts;
    private Texts merchantTexts;
    private Texts chestTexts;
    private Texts eventTexts;
    private final List<String> configProblems = new ArrayList<>();

    private NpcManager npcs;
    private DialogueService dialogues;
    private QuestManager quests;
    private MerchantManager merchant;
    private BrumeChestManager chests;
    private NightManager night;

    private final DayPhase.Tracker dayTracker = new DayPhase.Tracker();
    private final List<BukkitTask> tasks = new ArrayList<>();
    private final List<Listener> listeners = new ArrayList<>();

    public MondeModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "monde";
    }

    @Override
    public void load(ConfigurationSection data) {
        this.data = data;
    }

    @Override
    public void enable() {
        loadConfigs();
        npcs = new NpcManager(plugin, this, npcConfig);
        dialogues = new DialogueService(plugin, this, npcConfig, pnjTexts);
        quests = new QuestManager(plugin, this, questConfig, questTexts);
        merchant = new MerchantManager(plugin, this, merchantConfig, merchantTexts);
        chests = new BrumeChestManager(plugin, this, chestConfig, chestTexts);
        night = new NightManager(plugin, this, nightConfig, eventTexts);

        npcs.load(data.getConfigurationSection("pnj"));
        quests.load(data.getConfigurationSection("quetes"));
        merchant.load(data.getConfigurationSection("marchand"));
        chests.load(data.getConfigurationSection("coffres"));
        night.load(data.getConfigurationSection("nuit"));

        for (Listener l : List.of(this, npcs, quests, merchant, chests, night)) {
            plugin.getServer().getPluginManager().registerEvents(l, plugin);
            listeners.add(l);
        }
        MondeCommands.register(plugin, this);

        var sch = Bukkit.getScheduler();
        tasks.add(sch.runTaskTimer(plugin, safe("entretien des PNJ", npcs::maintainAll), 40L, 100L));
        tasks.add(sch.runTaskTimer(plugin, safe("regard des PNJ", npcs::lookAround), 30L, 10L));
        tasks.add(sch.runTaskTimer(plugin, safe("cycle jour/nuit", this::pollDayCycle), 60L, 100L));
        tasks.add(sch.runTaskTimer(plugin, safe("particules des coffres", chests::particles), 40L, 20L));
        tasks.add(sch.runTaskTimer(plugin, safe("quêtes d'exploration", quests::checkExploration), 80L, 40L));
        tasks.add(sch.runTaskTimer(plugin, safe("ambiance de la Nuit de Brume", night::ambient), 50L, 40L));
        tasks.add(sch.runTaskTimer(plugin, safe("tirage des quêtes", quests::ensureQuests), 1200L, 1200L));
        // une fois tous les modules démarrés (le Sanctuaire est construit par la progression)
        sch.runTask(plugin, safe("démarrage", () -> {
            npcs.sweepLoaded();
            npcs.maintainAll();
            quests.ensureQuests();
            sanityChecks();
        }));
        plugin.getLogger().info("Monde : " + questConfig.quests().size() + " quêtes, " + merchantConfig.offers().size()
                + " offres d'Orvin, " + chestConfig.pages().size() + " pages d'Aldric"
                + (configProblems.isEmpty() ? "" : " — " + configProblems.size() + " problème(s) de config (voir /leqg diag monde)"));
    }

    @Override
    public void disable() {
        for (BukkitTask t : tasks) {
            t.cancel();
        }
        tasks.clear();
        if (dialogues != null) {
            dialogues.cancelAll();
        }
        if (merchant != null) {
            merchant.closeAll();
        }
        for (Listener l : listeners) {
            HandlerList.unregisterAll(l);
        }
        listeners.clear();
        // les PNJ restent dans le monde (persistants) : ils seront retrouvés au prochain démarrage
    }

    @Override
    public void reload() {
        loadConfigs();
        npcs.setConfig(npcConfig);
        dialogues.setConfig(npcConfig, pnjTexts);
        quests.setConfig(questConfig, questTexts);
        merchant.setConfig(merchantConfig, merchantTexts);
        chests.setConfig(chestConfig, chestTexts);
        night.setConfig(nightConfig, eventTexts);
        npcs.maintainAll();
        quests.ensureQuests();
    }

    @Override
    public void save(ConfigurationSection data) {
        npcs.save(data.createSection("pnj"));
        quests.save(data.createSection("quetes"));
        merchant.save(data.createSection("marchand"));
        chests.save(data.createSection("coffres"));
        night.save(data.createSection("nuit"));
    }

    // ════════════════════════════════════════════════════════════
    //  Configuration
    // ════════════════════════════════════════════════════════════

    private void loadConfigs() {
        configProblems.clear();
        Consumer<String> warn = s -> {
            configProblems.add(s);
            plugin.debug().problem("monde", s);
        };
        YamlConfiguration pnj = moduleConfig("pnj.yml", warn);
        YamlConfiguration quetes = moduleConfig("quetes.yml", warn);
        YamlConfiguration marchand = moduleConfig("marchand.yml", warn);
        YamlConfiguration coffres = moduleConfig("coffres.yml", warn);
        YamlConfiguration evenements = moduleConfig("evenements.yml", warn);
        npcConfig = NpcConfig.parse(pnj, defaultsOf(pnj), warn);
        questConfig = QuestConfig.parse(quetes, warn);
        YamlConfiguration questDefaults = defaultsOf(quetes);
        if (questConfig.quests().isEmpty() && questDefaults != null) {
            // fichier lisible mais aucune quête utilisable : les Gardiens n'auraient plus rien à proposer
            QuestConfig fallback = QuestConfig.parse(questDefaults, x -> { });
            if (!fallback.quests().isEmpty()) {
                warn.accept("quetes.yml : aucune quête utilisable : quêtes d'origine utilisées (corrige le fichier puis /leqg reload)");
                questConfig = fallback;
            }
        }
        merchantConfig = MerchantConfig.parse(marchand, warn);
        YamlConfiguration merchantDefaults = defaultsOf(marchand);
        if (merchantConfig.offers().isEmpty() && merchantDefaults != null) {
            MerchantConfig fallback = MerchantConfig.parse(merchantDefaults, x -> { });
            if (!fallback.offers().isEmpty()) {
                warn.accept("marchand.yml : aucune offre utilisable : marchandises d'origine utilisées (corrige le fichier puis /leqg reload)");
                merchantConfig = fallback;
            }
        }
        chestConfig = ChestConfig.parse(coffres, defaultsOf(coffres), warn);
        nightConfig = NightConfig.parse(evenements, warn);
        pnjTexts = new Texts(pnj);
        questTexts = new Texts(quetes);
        merchantTexts = new Texts(marchand);
        chestTexts = new Texts(coffres);
        eventTexts = new Texts(evenements);
    }

    /** Valeurs d'origine (embarquées dans le jar) d'un fichier chargé, ou null (déjà les valeurs d'origine, ou absentes). */
    private static @Nullable YamlConfiguration defaultsOf(YamlConfiguration cfg) {
        Configuration defaults = cfg.getDefaults();
        return defaults instanceof YamlConfiguration y && y != cfg && !y.getKeys(false).isEmpty() ? y : null;
    }

    /** Charge un fichier du module ; s'il est illisible ou vide, les valeurs embarquées dans le jar sont utilisées. */
    private YamlConfiguration moduleConfig(String name, Consumer<String> warn) {
        YamlConfiguration cfg = plugin.loadModuleConfig(name);
        if (cfg.getKeys(false).isEmpty()) {
            Configuration defaults = cfg.getDefaults();
            if (defaults instanceof YamlConfiguration y && !y.getKeys(false).isEmpty()) {
                warn.accept(name + " illisible ou vide : valeurs par défaut utilisées (corrige le fichier puis /leqg reload)");
                return y;
            }
        }
        return cfg;
    }

    private Runnable safe(String what, Runnable r) {
        return () -> {
            try {
                r.run();
            } catch (RuntimeException ex) {
                plugin.debug().problem("monde", "Tâche « " + what + " » en échec : " + ex);
            }
        };
    }

    // ════════════════════════════════════════════════════════════
    //  Jour / nuit
    // ════════════════════════════════════════════════════════════

    private void pollDayCycle() {
        World w = plugin.brume().overworld();
        for (DayPhase.Transition t : dayTracker.update(w.getTime())) {
            plugin.debug().log("monde", () -> "Cycle du jour : " + t + " (temps " + w.getTime() + ")");
            switch (t) {
                case DUSK -> merchant.onDusk(w);
                case NIGHTFALL -> night.onNightfall(w);
                case DAWN -> {
                    night.onDawn(w);
                    merchant.onDawn(w);
                }
            }
        }
    }

    /** Après un redémarrage : une Nuit de Brume finie pendant l'arrêt est clôturée, Orvin ne dort pas au Sanctuaire. */
    private void sanityChecks() {
        DayPhase phase = DayPhase.of(plugin.brume().overworld().getTime());
        if (night.isActive() && phase != DayPhase.NIGHT) {
            night.end(true);
        }
        if (merchant.isPresent() && (phase == DayPhase.DUSK || phase == DayPhase.NIGHT)) {
            merchant.depart(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Grands moments
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChapterChange(ChapterChangeEvent event) {
        merchant.onChapterChange(event.getOldChapter(), event.getNewChapter());
        npcs.maintainAll();
        quests.ensureQuests();
        if (!event.isSilent() && event.getNewChapter() > event.getOldChapter()) {
            dialogues.reactToChapter(event.getNewChapter());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVictory(VictoryEvent event) {
        dialogues.reactToVictory();
        // les Gardiens d'abord, puis la Brume rend les derniers mots d'Aldric
        long after = npcConfig.reactionDelayTicks()
                + (long) npcConfig.victoryReactions().size() * Math.max(20, npcConfig.lineDelayTicks() * 2L) + 60L;
        Bukkit.getScheduler().runTaskLater(plugin, safe("pages d'Aldric à la victoire", chests::onVictory), after);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        dialogues.forget(event.getPlayer().getUniqueId());
    }

    // ════════════════════════════════════════════════════════════
    //  Diagnostic
    // ════════════════════════════════════════════════════════════

    @Override
    public void diagnose(Diagnostics d) {
        if (configProblems.isEmpty()) {
            d.ok("pnj.yml, quetes.yml, marchand.yml, coffres.yml, evenements.yml lus sans erreur");
        } else {
            d.warn(configProblems.size() + " problème(s) dans les fichiers de config :");
            configProblems.stream().limit(10).forEach(p -> d.warn("  " + p));
        }
        int sila = questConfig.forGiver(NpcConfig.ECLAIREUSE).size();
        int bram = questConfig.forGiver(NpcConfig.FORGERON).size();
        int elya = questConfig.forGiver(NpcConfig.ORACLE).size();
        d.info("Quêtes définies : Sila " + sila + ", Bram " + bram + ", Elya " + elya
                + (quests.invalidQuests().isEmpty() ? "" : " — invalides : " + String.join(", ", quests.invalidQuests())));
        if (!plugin.sanctuary().isBuilt()) {
            d.warn("Sanctuaire pas encore construit : les Gardiens attendent (nouvel essai toutes les 5 s)");
        } else {
            for (String id : NpcConfig.IDS) {
                NpcConfig.NpcDef def = npcConfig.npc(id);
                String name = def == null ? id : def.name();
                if (!npcs.shouldExist(id)) {
                    continue;
                }
                Location a = plugin.sanctuary().npcAnchor(id);
                boolean loaded = a.getWorld() != null && a.getWorld().isChunkLoaded(a.getBlockX() >> 4, a.getBlockZ() >> 4);
                if (npcs.isHealthy(id)) {
                    d.ok(name + " est à sa place au Sanctuaire");
                } else if (!loaded) {
                    d.info(name + " : chunk du Sanctuaire non chargé (vérification à la prochaine visite d'un joueur)");
                } else {
                    d.warn(name + " absent alors que le Sanctuaire est chargé (réapparition dans ≤ 5 s, sinon /leqg pnj respawn)");
                }
            }
        }
        quests.diagnostics().forEach(s -> d.info("Quête — " + s));
        merchant.describe().forEach(d::info);
        chests.describe().forEach(d::info);
        night.describe().forEach(d::info);
        World w = plugin.brume().overworld();
        d.info("Heure du monde : " + w.getTime() + " (" + DayPhase.of(w.getTime()).name().toLowerCase(java.util.Locale.ROOT) + ")");
    }

    // ════════════════════════════════════════════════════════════
    //  API publique (pour les autres modules)
    // ════════════════════════════════════════════════════════════

    /** true pendant une Nuit de Brume. */
    public boolean isNuitDeBrume() {
        return night != null && night.isActive();
    }

    /** true si Orvin le marchand est au Sanctuaire. */
    public boolean isMerchantPresent() {
        return merchant != null && merchant.isPresent();
    }

    /** Nombre de Pages perdues d'Aldric retrouvées. */
    public int pagesFound() {
        return chests == null ? 0 : chests.pagesFound();
    }

    /** Entité chargée d'un Gardien ("oracle", "eclaireuse", "forgeron", "marchand"), ou null. */
    public @Nullable Entity npcEntity(String id) {
        return npcs == null ? null : npcs.entity(id);
    }

    /** Fait apparaître un Coffre de Brume à cet endroit (butin du chapitre courant). @return false si impossible */
    public boolean spawnBrumeChest(Block where) {
        return chests != null && chests.place(where, plugin.state().getChapter());
    }

    /** Titre de la quête active d'un Gardien (MiniMessage), ou null. */
    public @Nullable String activeQuestTitle(String giver) {
        QuestDef def = quests == null ? null : quests.activeDef(giver);
        return def == null ? null : def.title();
    }

    // accès internes (sous-paquets du module)

    public NpcManager npcs() {
        return npcs;
    }

    public DialogueService dialogues() {
        return dialogues;
    }

    public QuestManager quests() {
        return quests;
    }

    public MerchantManager merchant() {
        return merchant;
    }

    public BrumeChestManager chests() {
        return chests;
    }

    public NightManager night() {
        return night;
    }

    public NpcConfig npcConfig() {
        return npcConfig;
    }
}
