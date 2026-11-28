package fr.leqg.monde;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Module;
import fr.leqg.core.event.ChapterChangeEvent;
import fr.leqg.core.event.RequestCompleteEvent;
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
import fr.leqg.monde.util.Narration;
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

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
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
    /** chapitres.yml (lu sans rien signaler : c'est le fichier du module progression), pour caler les réactions. */
    private ConfigurationSection chapitres = new MemoryConfiguration();
    /** Tick du dernier rite accompli. */
    private int lastRiteTick = Integer.MIN_VALUE;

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
                + " offres d'Orvin, " + chestConfig.pages().size() + " Pages d'Aldric"
                + (configProblems.isEmpty() ? "" : " — problèmes de config : " + configProblems.size() + " (voir /leqg diag monde)"));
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
        // les mauvaises valeurs, fichier par fichier, aussi dans /leqg diag config (en plus de /leqg diag monde)
        if (plugin.configFiles() != null) {
            for (String f : List.of("pnj.yml", "quetes.yml", "marchand.yml", "coffres.yml", "evenements.yml")) {
                plugin.configFiles().setValueWarnings(f, configProblems.stream().filter(s -> s.startsWith(f)).toList());
            }
        }
        chapitres = readChapitres();
        pnjTexts = new Texts(pnj);
        questTexts = new Texts(quetes);
        merchantTexts = new Texts(marchand);
        chestTexts = new Texts(coffres);
        eventTexts = new Texts(evenements);
    }

    /**
     * chapitres.yml tel que le module progression le raconte : le fichier du serveur, complété par celui du jar
     * (ou celui du jar seul s'il est illisible). Lu en silence : la progression signale déjà ses erreurs.
     */
    private ConfigurationSection readChapitres() {
        YamlConfiguration embedded = new YamlConfiguration();
        try (InputStream in = plugin.getResource("chapitres.yml")) {
            if (in != null) {
                embedded.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // jar abîmé : les réactions arriveraient seulement un peu plus tôt
        }
        File f = new File(plugin.getDataFolder(), "chapitres.yml");
        if (f.isFile()) {
            try {
                YamlConfiguration y = new YamlConfiguration();
                y.load(f);
                if (!y.getKeys(false).isEmpty()) {
                    y.setDefaults(embedded);
                    return y;
                }
            } catch (Exception ignored) {
                // erreur de syntaxe : la progression raconte alors le contenu du jar, nous aussi
            }
        }
        return embedded;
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
        // temps absolu : une nuit sautée au crépuscule (lit dès ~12540) donne quand même l'aube
        for (DayPhase.Transition t : dayTracker.update(w.getFullTime())) {
            plugin.debug().log("monde", () -> "Cycle du jour : " + t + " (temps " + w.getTime() + ", jour "
                    + DayPhase.dayOf(w.getFullTime()) + ")");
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
        World w = plugin.brume().overworld();
        DayPhase phase = DayPhase.of(w.getTime());
        // une Nuit de Brume peut avoir commencé dès le crépuscule (lit) : elle ne finit qu'à l'aube de son jour
        if (night.isActive() && plugin.state().isVictory()) {
            night.endAtVictory();
        } else if (night.isActive() && night.isOver(w.getFullTime())) {
            night.end(true);
        }
        if (merchant.isPresent() && (phase == DayPhase.DUSK || phase == DayPhase.NIGHT)) {
            merchant.depart(true);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Grands moments
    // ════════════════════════════════════════════════════════════

    /** Un rite vient d'être accompli (tick du serveur) : la mise en scène du chapitre suivant est alors différée. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onRequestComplete(RequestCompleteEvent event) {
        if (event.isRite()) {
            lastRiteTick = Bukkit.getCurrentTick();
        }
    }

    /**
     * Nouveau chapitre : le module progression raconte d'abord (titre, intro de chapitres.yml, annonce de
     * l'offrande), puis les Gardiens réagissent, une réplique chacun (pnj.yml, reactions.chapitre).
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onChapterChange(ChapterChangeEvent event) {
        merchant.onChapterChange(event.getOldChapter(), event.getNewChapter());
        npcs.maintainAll();
        quests.ensureQuests();
        int chapter = event.getNewChapter();
        if (event.isSilent() || chapter <= event.getOldChapter() || plugin.state().isResetPending()) {
            return;
        }
        int moment = dialogues.beginMoment();
        boolean afterRite = lastRiteTick == Bukkit.getCurrentTick();
        long start = Narration.chapterNarrationEnd(Narration.introLines(chapitres, chapter), afterRite)
                + npcConfig.reactionDelayTicks();
        dialogues.scheduleReactions(npcConfig.chapterReactions(chapter), start,
                () -> dialogues.isMoment(moment) && plugin.state().getChapter() == chapter && !plugin.state().isVictory()
                        && !plugin.state().isResetPending());
    }

    /**
     * Victoire : récit du module progression (messages de chapitres.yml, liste des héros), puis la Brume rend les
     * Pages d'Aldric qui manquaient encore, puis les Gardiens (pnj.yml, reactions.victoire). Tout se tait si la
     * victoire est annulée entre-temps.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onVictory(VictoryEvent event) {
        // la Brume est vaincue : plus de Nuit de Brume, et les quêtes d'avant la victoire (préparatifs du combat,
        // Coffres de Brume…) laissent la place à d'autres
        night.endAtVictory();
        quests.onVictory();
        int moment = dialogues.beginMoment();
        // (« leqg reset confirmer » remet aussi la victoire à faux : la suite se tait)
        BooleanSupplier still = () -> dialogues.isMoment(moment) && plugin.state().isVictory()
                && !plugin.state().isResetPending();
        long t = Narration.victoryNarrationEnd(Narration.victoryMessages(chapitres, event.getHeroes().isEmpty()))
                + npcConfig.reactionDelayTicks();
        long reveal = chests.victoryRevealTicks(dialogues.reactionStep());
        if (reveal > 0) {
            Bukkit.getScheduler().runTaskLater(plugin, safe("pages d'Aldric à la victoire", () -> {
                if (still.getAsBoolean()) {
                    chests.onVictory(still);
                }
            }), t);
            t += reveal;
        }
        dialogues.scheduleReactions(npcConfig.victoryReactions(), t, still);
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
            d.warn("Problèmes dans les fichiers de config : " + configProblems.size());
            configProblems.stream().limit(12).forEach(p -> d.warn("  " + p));
            if (configProblems.size() > 12) {
                d.warn("  … et encore " + (configProblems.size() - 12) + " : voir /leqg diag config ou la console");
            }
        }
        int sila = questConfig.forGiver(NpcConfig.ECLAIREUSE).size();
        int bram = questConfig.forGiver(NpcConfig.FORGERON).size();
        int elya = questConfig.forGiver(NpcConfig.ORACLE).size();
        d.info("Quêtes définies : Sila " + sila + ", Bram " + bram + ", Elya " + elya
                + (quests.invalidQuests().isEmpty() ? "" : " — invalides : " + String.join(", ", quests.invalidQuests())));
        if (!plugin.sanctuary().isBuilt()) {
            d.warn(plugin.state().isResetPending()
                    ? "Partie remise à zéro : les Gardiens restent où ils sont et les quêtes sont figées jusqu'au redémarrage"
                    : "Sanctuaire pas encore construit : les Gardiens attendent (nouvel essai toutes les 5 s)");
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
        d.info("Heure du monde : " + w.getTime() + " (" + DayPhase.of(w.getTime()).label() + ") — compteur des jours : "
                + DayPhase.dayOf(w.getFullTime()));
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
