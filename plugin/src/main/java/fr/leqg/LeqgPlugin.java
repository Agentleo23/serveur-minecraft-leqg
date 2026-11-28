package fr.leqg;

import fr.leqg.brume.BrumeModule;
import fr.leqg.core.ActionBars;
import fr.leqg.core.Bypass;
import fr.leqg.core.BrumeService;
import fr.leqg.core.ConfigFiles;
import fr.leqg.core.Debug;
import fr.leqg.core.GameState;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.MuteService;
import fr.leqg.core.Sanctuary;
import fr.leqg.core.SpyService;
import fr.leqg.core.command.AdminCommand;
import fr.leqg.core.command.CoreSubcommands;
import fr.leqg.core.command.DiagSubcommands;
import fr.leqg.monde.MondeModule;
import fr.leqg.progression.ProgressionModule;
import fr.leqg.social.ChatModule;
import fr.leqg.social.voice.VoiceModule;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * Point d'entrée du plugin LEQG.
 *
 * <p>Ordre d'activation des modules (important : la progression construit le
 * Sanctuaire avant que les autres modules ne s'en servent) :
 * progression → brume → monde → chat → voice.</p>
 */
public final class LeqgPlugin extends JavaPlugin implements Listener {

    private static LeqgPlugin instance;

    private Msg msg;
    private GameState state;
    private BrumeService brume;
    private Sanctuary sanctuary;
    private SpyService spy;
    private MuteService mutes;
    private Bypass bypass;
    private Debug debug;
    private ConfigFiles configFiles;
    private YamlConfiguration coreConfig;
    private AdminCommand adminCommand;
    /** Sauvegarde automatique de data.yml et sa période (s), replanifiée par /leqg reload. */
    private BukkitTask autosaveTask;
    private long autosaveSeconds;

    private ProgressionModule progressionModule;
    private BrumeModule brumeModule;
    private MondeModule mondeModule;
    private ChatModule chatModule;
    private VoiceModule voiceModule;

    private final List<Module> modules = new ArrayList<>();
    /** id du module -> true si activé sans erreur. */
    private final Map<String, Boolean> moduleStatus = new LinkedHashMap<>();
    /** id du module -> erreur de démarrage (si échec). */
    private final Map<String, String> moduleErrors = new LinkedHashMap<>();

    public static LeqgPlugin get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        this.debug = new Debug(this);
        this.configFiles = new ConfigFiles(this);
        reloadConfig();

        this.msg = new Msg(this);
        this.state = new GameState(this, new File(getDataFolder(), "data.yml"));
        this.state.load();
        this.brume = new BrumeService(this);
        this.sanctuary = new Sanctuary(this);
        this.spy = new SpyService();
        this.mutes = new MuteService(this);
        this.bypass = new Bypass();
        this.adminCommand = new AdminCommand(this);
        CoreSubcommands.registerAll(this, adminCommand);
        DiagSubcommands.registerAll(this, adminCommand);

        getServer().getPluginManager().registerEvents(this, this);

        this.progressionModule = new ProgressionModule(this);
        this.brumeModule = new BrumeModule(this);
        this.mondeModule = new MondeModule(this);
        this.chatModule = new ChatModule(this);
        this.voiceModule = new VoiceModule(this);
        modules.add(progressionModule);
        modules.add(brumeModule);
        modules.add(mondeModule);
        modules.add(chatModule);
        modules.add(voiceModule);

        for (Module module : modules) {
            if (state.isLoadFailed()) {
                // mode sécurité : sans état fiable, aucun module ne doit toucher au monde (Sanctuaire reconstruit...)
                moduleStatus.put(module.id(), false);
                moduleErrors.put(module.id(), "non démarré : data.yml illisible (mode sécurité)");
                continue;
            }
            try {
                module.load(state.moduleSection(module.id()));
                module.enable();
                moduleStatus.put(module.id(), true);
                getLogger().info("Module '" + module.id() + "' activé.");
            } catch (Throwable t) {
                moduleStatus.put(module.id(), false);
                moduleErrors.put(module.id(), t.getClass().getSimpleName() + ": " + t.getMessage());
                getLogger().log(Level.SEVERE, "Le module '" + module.id() + "' n'a pas pu démarrer", t);
                try {
                    module.disable(); // pas d'écouteurs ni de tâches à moitié démarrés
                } catch (Throwable t2) {
                    getLogger().log(Level.WARNING, "Nettoyage du module '" + module.id() + "' après l'échec", t2);
                }
            }
        }

        registerCommand("leqg", "Administration du serveur LEQG", List.of("lq"), adminCommand);

        scheduleAutosave();

        // en mode sécurité, chapitre, chunks et Lueurs seraient des valeurs par défaut : ne pas les donner pour vrais
        getLogger().info(state.isLoadFailed()
                ? "LEQG prêt, en MODE SÉCURITÉ : data.yml n'a pas été lu (chapitre, chunks libérés et Lueurs inconnus,"
                + " voir leqg diag partie)."
                : "LEQG prêt — chapitre " + state.getChapter() + ", chunks libérés de la Brume : " + brume.unlockedCount()
                + ", Lueurs en réserve : " + state.getLueurs() + ".");
    }

    @Override
    public void onDisable() {
        if (Bukkit.isStopping()) {
            sayGoodbye(); // seulement à l'arrêt du serveur (jamais au rechargement ni quand un module rate son démarrage)
        }
        List<Module> reversed = new ArrayList<>(modules);
        Collections.reverse(reversed);
        for (Module module : reversed) {
            if (!Boolean.TRUE.equals(moduleStatus.get(module.id()))) {
                continue;
            }
            try {
                module.disable();
            } catch (Throwable t) {
                getLogger().log(Level.WARNING, "Erreur à l'arrêt du module '" + module.id() + "'", t);
            }
        }
        if (state != null) {
            state.save(true);
        }
        instance = null;
    }

    /** Au revoir par défaut (config.yml, « message-arret »). */
    static final String DEFAULT_STOP_MESSAGE = "<gold>Le serveur s'arrête pour le moment.</gold><newline>"
            + "<gray>Tu pourras revenir dès que l'admin l'aura relancé. À bientôt !";

    /**
     * Arrêt du serveur : chaque joueur encore connecté part avec un au revoir en français (sinon le jeu affiche
     * « Server closed », en anglais), avant l'arrêt des modules.
     *
     * <p>Dans Paper 26.3, la déconnexion n'est traitée qu'au tick suivant : à l'arrêt, c'est après « Saving players »
     * (Paper sauvegarde alors les joueurs comme d'habitude) et après l'arrêt de LEQG, dont les écouteurs de
     * PlayerQuitEvent ne sont donc pas appelés. Jusque-là, le joueur reste dans la liste des connectés.</p>
     */
    private void sayGoodbye() {
        net.kyori.adventure.text.Component message;
        try {
            message = Msg.mm(stopMessage(getConfig()));
        } catch (RuntimeException e) {
            message = Msg.mm(DEFAULT_STOP_MESSAGE);
        }
        for (Player p : new ArrayList<>(Bukkit.getOnlinePlayers())) {
            try {
                p.kick(message);
            } catch (Throwable t) {
                getLogger().log(Level.WARNING, "Au revoir impossible pour " + p.getName() + " à l'arrêt", t);
            }
        }
    }

    /**
     * Texte MiniMessage de l'au revoir (config.yml, « message-arret ») : le texte par défaut si la clé manque, est vide
     * ou n'est pas un texte.
     */
    static String stopMessage(org.bukkit.configuration.ConfigurationSection cfg) {
        Object v = cfg == null ? null : cfg.get("message-arret");
        return v instanceof String s && !s.isBlank() ? s : DEFAULT_STOP_MESSAGE;
    }

    /**
     * (Re)programme la sauvegarde automatique de data.yml avec la période de config.yml (10 à 3600 s). Au
     * rechargement, l'ancien minuteur n'est remplacé que si la période a changé.
     */
    private void scheduleAutosave() {
        long seconds = ConfigFiles.autosaveSeconds(getConfig());
        if (autosaveTask != null && !autosaveTask.isCancelled() && seconds == autosaveSeconds) {
            return;
        }
        if (autosaveTask != null) {
            autosaveTask.cancel();
            getLogger().info("Sauvegarde automatique : toutes les " + seconds + " s (au lieu de " + autosaveSeconds + " s).");
        }
        autosaveSeconds = seconds;
        long ticks = seconds * 20L;
        autosaveTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (state.isDirty()) {
                state.save(false);
            }
        }, ticks, ticks);
    }

    /** Période (s) de la sauvegarde automatique en place. */
    public long autosaveSeconds() {
        return autosaveSeconds;
    }

    /** Recharge config.yml (et la période de sauvegarde) puis demande à chaque module actif de recharger ses fichiers. */
    public void reloadAll() {
        reloadConfig();
        scheduleAutosave();
        msg.reload();
        for (Module module : modules) {
            if (!Boolean.TRUE.equals(moduleStatus.get(module.id()))) {
                continue;
            }
            try {
                module.reload();
            } catch (Throwable t) {
                getLogger().log(Level.WARNING, "Erreur au rechargement du module '" + module.id() + "'", t);
            }
        }
    }

    /**
     * Charge (et crée si absent) un fichier de configuration de module, par ex. "brume.yml".
     * Les valeurs par défaut du fichier embarqué dans le jar sont utilisées pour toute clé manquante ;
     * si le fichier a une erreur de syntaxe YAML, tout son contenu embarqué est utilisé (avertissement en
     * français avec la ligne fautive, visible aussi dans {@code /leqg diag}). Ne lève jamais d'exception.
     */
    public YamlConfiguration loadModuleConfig(String fileName) {
        return configFiles.load(fileName);
    }

    /** config.yml, chargé de façon robuste (voir {@link #loadModuleConfig}). */
    @Override
    public FileConfiguration getConfig() {
        if (coreConfig == null) {
            reloadConfig();
        }
        return coreConfig;
    }

    @Override
    public void reloadConfig() {
        if (configFiles == null) {
            configFiles = new ConfigFiles(this);
        }
        YamlConfiguration cfg = configFiles.load("config.yml");
        configFiles.setValueWarnings("config.yml", ConfigFiles.validateCore(cfg, w -> getLogger().warning("⚠ " + w)));
        coreConfig = cfg;
    }

    /** État des fichiers de configuration (pour /leqg diag). */
    public ConfigFiles configFiles() {
        return configFiles;
    }

    /**
     * Mode sécurité (data.yml illisible) : seuls les opérateurs restent, pour réparer sans que la partie ne
     * continue sans Brume ni sauvegarde. (Vérifié à la connexion, sur le thread principal.)
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (state.isLoadFailed()) {
            if (!p.isOp()) {
                p.kick(Msg.mm("<gold>LEQG est en maintenance</gold><newline><gray>La sauvegarde de la partie doit être"
                        + " réparée par l'admin. Reviens un peu plus tard !"));
                return;
            }
            msg.send(p, "<red><bold>MODE SÉCURITÉ</bold></red> <gray>: data.yml est illisible, les modules"
                    + " LEQG sont arrêtés et rien n'est sauvegardé. Voir <white>/leqg diag</white> et la console.");
        }
        state.touchPlayer(p.getUniqueId(), p.getName());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        state.touchPlayer(event.getPlayer().getUniqueId(), event.getPlayer().getName());
        bypass.clear(event.getPlayer().getUniqueId());
        ActionBars.shared().forget(event.getPlayer().getUniqueId());
    }

    // ── Accès aux services partagés ───────────────────────────────

    public Msg msg() { return msg; }
    public GameState state() { return state; }
    public BrumeService brume() { return brume; }
    public Sanctuary sanctuary() { return sanctuary; }
    public SpyService spy() { return spy; }
    public MuteService mutes() { return mutes; }
    public Bypass bypass() { return bypass; }
    public Debug debug() { return debug; }
    public AdminCommand adminCommand() { return adminCommand; }

    // ── Accès aux modules ─────────────────────────────────────────

    public ProgressionModule progression() { return progressionModule; }
    public BrumeModule brumeModule() { return brumeModule; }
    public MondeModule monde() { return mondeModule; }
    public ChatModule chat() { return chatModule; }
    public VoiceModule voice() { return voiceModule; }

    public boolean isModuleActive(String id) {
        return Boolean.TRUE.equals(moduleStatus.get(id));
    }

    public Map<String, Boolean> moduleStatus() {
        return Collections.unmodifiableMap(moduleStatus);
    }

    /** Erreur de démarrage d'un module (null si aucune). */
    public String moduleError(String id) {
        return moduleErrors.get(id);
    }

    public List<Module> modules() {
        return Collections.unmodifiableList(modules);
    }
}
