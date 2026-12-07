package fr.leqg;

import fr.leqg.core.VersionServeur;
import fr.leqg.core.ActionBars;
import fr.leqg.core.ConfigFiles;
import fr.leqg.core.Debug;
import fr.leqg.core.GameState;
import fr.leqg.core.JarEnMemoire;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.MuteService;
import fr.leqg.core.SpyService;
import fr.leqg.core.TextUtil;
import fr.leqg.core.admin.AdminMenus;
import fr.leqg.core.admin.AdminTools;
import fr.leqg.core.admin.RestartCountdown;
import fr.leqg.core.command.AdminCommand;
import fr.leqg.core.command.CoreSubcommands;
import fr.leqg.core.command.DiagSubcommands;
import fr.leqg.core.espace.EspaceCommandes;
import fr.leqg.core.espace.EspaceService;
import fr.leqg.core.moderation.Moderation;
import fr.leqg.discord.DiscordModule;
import fr.leqg.loupgarou.LoupGarouModule;
import fr.leqg.minijeux.MiniJeuxModule;
import fr.leqg.social.ChatModule;
import fr.leqg.social.voice.VoiceModule;
import fr.leqg.survie.SurvieModule;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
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
 * Point d'entrée du plugin LEQG (édition « LEQG — Survie »).
 *
 * <p>Ordre d'activation des modules : survie → chat → voice → minijeux → loupgarou → discord (seul à démarrer aussi
 * en mode sécurité). Un module en erreur n'empêche pas les
 * autres. Le service des espaces (coffres de survie des mini-jeux, {@link EspaceService}) démarre avant eux, même en
 * mode sécurité : les affaires de survie reviennent toujours.</p>
 */
public final class LeqgPlugin extends JavaPlugin implements Listener {

    private static LeqgPlugin instance;

    private Msg msg;
    private GameState state;
    private SpyService spy;
    private MuteService mutes;
    private Debug debug;
    private ConfigFiles configFiles;
    private YamlConfiguration coreConfig;
    private AdminCommand adminCommand;
    private RestartCountdown countdown;
    private AdminMenus adminMenus;
    private VersionServeur versionServeur;
    /** Notes de mise à jour (Discord et écran en jeu), null si elles n'ont pas pu démarrer. */
    private fr.leqg.core.patchnotes.ServicePatchNotes patchNotes;
    private EspaceService espaces;
    private Moderation moderation;
    private fr.leqg.core.stats.StatsService stats;
    /** Sauvegarde automatique de data.yml et sa période (s), replanifiée par /leqg reload. */
    private BukkitTask autosaveTask;
    private long autosaveSeconds;

    private SurvieModule survieModule;
    private ChatModule chatModule;
    private VoiceModule voiceModule;
    private MiniJeuxModule miniJeuxModule;
    private LoupGarouModule loupGarouModule;
    private DiscordModule discordModule;
    private fr.leqg.core.maj.MajAuto majAuto;
    private volatile fr.leqg.social.CalqueJeu calqueJeu = fr.leqg.social.CalqueJeu.AUCUN;
    /** Les salons des mini-jeux (Loup-Garou en rond) pour le chat et le vocal. */
    private final fr.leqg.social.SallesJeu sallesJeu = new fr.leqg.social.SallesJeu();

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
        try {
            demarrer();
        } catch (Throwable t) {
            // une version tout juste installée par la mise à jour automatique qui plante ici : retour à la précédente
            fr.leqg.core.maj.MajAuto.secours(this, t);
            throw t;
        }
    }

    private void demarrer() {
        instance = this;
        // d'abord : tout le jar en mémoire, pour qu'on puisse le remplacer serveur allumé (mise à jour à chaud)
        try {
            JarEnMemoire.Bilan jar = JarEnMemoire.charger(getFile(), getClassLoader());
            if (jar.problemes().isEmpty()) {
                getLogger().info(jar.ligne());
            } else {
                getLogger().warning(jar.ligne());
            }
        } catch (Throwable t) {
            getLogger().log(Level.WARNING, "Lecture complète de LEQG.jar au démarrage impossible : ne le remplace"
                    + " qu'une fois le serveur arrêté", t);
        }
        this.debug = new Debug(this);
        this.configFiles = new ConfigFiles(this);
        reloadConfig();

        this.msg = new Msg(this);
        this.state = new GameState(this, new File(getDataFolder(), "data.yml"));
        this.state.load();
        this.spy = new SpyService();
        this.mutes = new MuteService(this);
        this.adminCommand = new AdminCommand(this);
        CoreSubcommands.registerAll(this, adminCommand);
        DiagSubcommands.registerAll(this, adminCommand);
        this.countdown = new RestartCountdown(this);
        this.adminMenus = new AdminMenus(this, countdown);
        AdminTools.registerAll(this, adminCommand, countdown, adminMenus);

        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(countdown, this);
        getServer().getPluginManager().registerEvents(adminMenus, this);
        this.versionServeur = new VersionServeur(() -> getPluginMeta().getVersion(), Bukkit::getMinecraftVersion);
        getServer().getPluginManager().registerEvents(versionServeur, this);

        // maintenance, bans et écrans de déconnexion : avant les modules et même en mode sécurité (fichiers à part)
        this.moderation = new Moderation(this);
        moderation.enable();

        // les stats des joueurs (compteurs du QG, survie séparée des mini-jeux, instantanés) : pas en mode sécurité
        if (!state.isLoadFailed()) {
            this.stats = new fr.leqg.core.stats.StatsService(this);
            try {
                stats.enable();
            } catch (Throwable t) {
                getLogger().log(Level.SEVERE, "Les stats des joueurs n'ont pas pu démarrer (le reste marche)", t);
                stats = null;
            }
        }

        // les coffres de survie des mini-jeux : avant les modules et même en mode sécurité
        this.espaces = new EspaceService(this);
        espaces.enable();
        EspaceCommandes.registerAll(this, espaces, adminCommand);

        this.survieModule = new SurvieModule(this);
        this.chatModule = new ChatModule(this);
        this.voiceModule = new VoiceModule(this);
        this.miniJeuxModule = new MiniJeuxModule(this);
        this.loupGarouModule = new LoupGarouModule(this);
        modules.add(survieModule);
        modules.add(chatModule);
        modules.add(voiceModule);
        modules.add(miniJeuxModule); // il prend la main sur le tableau des joueurs aux mini-jeux
        modules.add(loupGarouModule); // le Loup-Garou se pose sur la survie (après les autres)
        this.discordModule = new DiscordModule(this);
        modules.add(discordModule); // en dernier : il note les événements des autres (et s'arrête en premier)

        for (Module module : modules) {
            if (state.isLoadFailed() && !module.demarreEnModeSecurite()) {
                // mode sécurité : sans état fiable, aucun module ne démarre (rien ne doit écraser data.yml)
                moduleStatus.put(module.id(), false);
                moduleErrors.put(module.id(), "non démarré : data.yml illisible (mode sécurité)");
                continue;
            }
            try {
                if (!state.isLoadFailed()) {
                    module.load(state.moduleSection(module.id()));
                }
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

        // mise à jour automatique : la précédente a-t-elle pris ? puis vérifications (même en mode sécurité)
        try {
            this.majAuto = new fr.leqg.core.maj.MajAuto(this);
            adminCommand.register(majAuto.commande());
            getServer().getPluginManager().registerEvents(majAuto, this);
        } catch (Throwable t) {
            getLogger().log(Level.SEVERE, "La mise à jour automatique n'a pas pu démarrer (le reste marche)", t);
            majAuto = null;
        }
        // les notes de mise à jour (Discord et écran en jeu) : après les modules (le journal Discord est ouvert)
        try {
            this.patchNotes = new fr.leqg.core.patchnotes.ServicePatchNotes(this);
            patchNotes.enable();
        } catch (Throwable t) {
            getLogger().log(Level.WARNING, "Les notes de mise à jour n'ont pas pu démarrer (le reste marche)", t);
            patchNotes = null;
        }
        testPanne("module");

        registerCommand("leqg", "Administration du serveur LEQG", List.of("lq"), adminCommand);
        registerCommand("admin", "Menu administrateur LEQG", List.of(), AdminTools.adminCommand(this, adminMenus));

        scheduleAutosave();

        // en mode sécurité, mutes et réglages des joueurs sont des valeurs par défaut : ne pas les donner pour vrais
        getLogger().info(state.isLoadFailed() ? safeModeReadyLine() : readyLine(getPluginMeta().getVersion(), activeModules()));
        testPanne("demarrage");
        if (majAuto != null) {
            majAuto.demarrer(activeModules(), state.isLoadFailed());
        }
    }

    /**
     * Bancs de test seulement : {@code -Dleqg.maj.test-panne=<version>:demarrage|module} fait mal démarrer CETTE
     * version (plantage à la fin du démarrage, ou module « survie » arrêté), pour vérifier le retour en arrière
     * automatique. Sans cette propriété Java (le vrai serveur), rien.
     */
    private void testPanne(String quoi) {
        String p = System.getProperty("leqg.maj.test-panne");
        if (p == null || !p.strip().equals(getPluginMeta().getVersion() + ":" + quoi)) {
            return;
        }
        if (quoi.equals("demarrage")) {
            throw new IllegalStateException("panne de banc (leqg.maj.test-panne)");
        }
        if (survieModule != null && Boolean.TRUE.equals(moduleStatus.get(survieModule.id()))) {
            try {
                survieModule.disable();
            } catch (Throwable ignored) {
                // banc
            }
            moduleStatus.put(survieModule.id(), false);
            moduleErrors.put(survieModule.id(), "panne de banc (leqg.maj.test-panne)");
            getLogger().severe("Le module '" + survieModule.id() + "' n'a pas pu démarrer (panne de banc)");
        }
    }

    @Override
    public void onDisable() {
        if (majAuto != null) {
            majAuto.arreter();
        }
        if (patchNotes != null) {
            patchNotes.disable();
        }
        if (espaces != null) {
            espaces.disable(); // d'abord : tout le monde rentre en survie avec ses affaires (avant l'au revoir)
        }
        if (stats != null) {
            stats.disable(); // après les retours en survie (leurs photos de stats sont écrites)
        }
        if (adminMenus != null) {
            adminMenus.closeAll();
        }
        if (countdown != null) {
            countdown.shutdown();
        }
        if (moderation != null) {
            moderation.disable();
        }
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

    /** Modules démarrés, dans l'ordre d'activation. */
    private List<String> activeModules() {
        List<String> out = new ArrayList<>();
        moduleStatus.forEach((id, ok) -> {
            if (ok) {
                out.add(id);
            }
        });
        return out;
    }

    /** Ligne de la console à la fin du démarrage (logique pure, testée). */
    static String readyLine(String version, List<String> active) {
        return "LEQG " + version + " prêt (édition Survie) — " + (active.isEmpty() ? "aucun module actif."
                : TextUtil.plural(active.size(), "module actif", "modules actifs") + " : " + String.join(", ", active) + ".");
    }

    /** Ligne de la console à la fin d'un démarrage en mode sécurité (data.yml et data.yml.bak illisibles). */
    static String safeModeReadyLine() {
        return "LEQG prêt, en MODE SÉCURITÉ : data.yml n'a pas été lu (mutes et réglages des joueurs inconnus, modules"
                + " arrêtés, voir leqg diag partie).";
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
            // dans le cadre commun des écrans du QG (moderation.yml), le texte restant celui de config.yml
            message = moderation != null ? moderation.cadre(stopMessage(getConfig())) : Msg.mm(stopMessage(getConfig()));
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
        if (majAuto != null) {
            majAuto.recharger();
        }
        if (moderation != null) {
            moderation.reload();
        }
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
     * Charge (et crée si absent) un fichier de configuration de module, par ex. "survie.yml".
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
     * Mode sécurité (data.yml illisible) : seuls les opérateurs restent, pour réparer sans que le serveur ne tourne
     * sans mutes ni sauvegarde. (Vérifié à la connexion, sur le thread principal.)
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (state.isLoadFailed()) {
            if (!p.isOp()) {
                p.kick(moderation != null ? moderation.ecran("reparation", Map.of())
                        : Msg.mm("<gold>LEQG est en maintenance</gold><newline><gray>La sauvegarde du serveur doit être"
                        + " réparée par l'admin. Reviens un peu plus tard !"));
                return;
            }
            msg.send(p, "<red><bold>MODE SÉCURITÉ</bold></red> <gray>: data.yml est illisible, les modules"
                    + " LEQG sont arrêtés et rien n'est sauvegardé. Voir <white>/leqg diag</white> et la console.");
        }
        state.touchPlayer(p.getUniqueId(), p.getName());
        if (p.hasPermission("leqg.admin")) {
            // une nouvelle version de LEQG posée qui attend le redémarrage : l'admin le voit en arrivant
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (!p.isOnline()) {
                    return;
                }
                for (String ligne : lignesNouveauJar()) {
                    msg.send(p, "<aqua>ℹ <white><t>", Msg.p("t", ligne));
                }
            }, 60L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        state.touchPlayer(event.getPlayer().getUniqueId(), event.getPlayer().getName());
        ActionBars.shared().forget(event.getPlayer().getUniqueId());
    }

    // ── Accès aux services partagés ───────────────────────────────

    public Msg msg() { return msg; }
    public GameState state() { return state; }
    public SpyService spy() { return spy; }
    public MuteService mutes() { return mutes; }
    public Debug debug() { return debug; }
    public AdminCommand adminCommand() { return adminCommand; }
    public RestartCountdown countdown() { return countdown; }
    public EspaceService espaces() { return espaces; }
    /** Maintenance, sanctions et écrans de déconnexion (null avant le démarrage). */
    public Moderation moderation() { return moderation; }
    /** Stats des joueurs (null en mode sécurité ou si elles n'ont pas démarré). */
    public fr.leqg.core.stats.StatsService stats() { return stats; }

    /** Le calque d'un jeu posé sur la survie (Loup-Garou) : lu par le chat et le vocal, jamais null. */
    public fr.leqg.social.CalqueJeu calqueJeu() { return calqueJeu; }

    /** Les salons des mini-jeux (chat et vocal). */
    public fr.leqg.social.SallesJeu sallesJeu() { return sallesJeu; }

    /** Pose (ou retire, avec null) le calque du jeu. */
    public void calqueJeu(fr.leqg.social.CalqueJeu calque) {
        this.calqueJeu = calque == null ? fr.leqg.social.CalqueJeu.AUCUN : calque;
    }

    // ── Accès aux modules ─────────────────────────────────────────

    public SurvieModule survie() { return survieModule; }
    public ChatModule chat() { return chatModule; }
    public VoiceModule voice() { return voiceModule; }
    public MiniJeuxModule miniJeux() { return miniJeuxModule; }
    public LoupGarouModule loupGarou() { return loupGarouModule; }
    public DiscordModule discord() { return discordModule; }
    /** Mise à jour automatique (null si elle n'a pas démarré). */
    public fr.leqg.core.maj.MajAuto majAuto() { return majAuto; }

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

    /** Le fichier LEQG.jar d'où ce plugin a été chargé (il a pu être remplacé depuis par une nouvelle version). */
    public File jarFile() {
        return getFile();
    }

    /**
     * Ce que {@code leqg diag} et l'admin qui arrive doivent savoir d'un LEQG.jar posé serveur allumé (dans plugins/ ou
     * dans plugins/update/) : nouvelle version, plus ancienne, illisible, absent. Liste vide s'il n'y a rien.
     */
    public List<String> lignesNouveauJar() {
        List<String> l = new ArrayList<>();
        String v = getPluginMeta().getVersion();
        String ici = JarEnMemoire.ligneDiag(JarEnMemoire.surDisque(getFile()), v);
        if (ici != null) {
            l.add(ici);
        }
        File dossier = getServer().getUpdateFolderFile();
        if (dossier != null) {
            String up = JarEnMemoire.ligneDiagUpdate(JarEnMemoire.surDisque(new File(dossier, getFile().getName())), v);
            // le jar posé par la mise à jour automatique : elle le dit elle-même (quand, comment l'annuler)
            if (up != null && !(majAuto != null && majAuto.fichierUpdateEstLeNotre())) {
                l.add(up);
            }
        }
        return l;
    }

    /** La version du serveur (MOTD, bas de la liste des joueurs). */
    public VersionServeur versionServeur() {
        return versionServeur;
    }

}
