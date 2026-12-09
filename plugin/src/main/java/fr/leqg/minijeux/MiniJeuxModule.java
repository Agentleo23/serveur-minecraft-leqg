package fr.leqg.minijeux;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.VersionServeur;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import fr.leqg.core.TextUtil;
import fr.leqg.core.command.LeqgCommand;
import fr.leqg.core.espace.Espace;
import fr.leqg.core.espace.EspaceService;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.espace.MiniJeuxPorte;
import fr.leqg.core.event.EspaceChangeEvent;
import fr.leqg.minijeux.jeu.Cadre;
import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.FileAttente;
import fr.leqg.minijeux.jeu.Partie;
import fr.leqg.minijeux.jeu.Presence;
import fr.leqg.minijeux.jeu.RegistreJeux;
import fr.leqg.minijeux.jeu.Tableau;
import fr.leqg.minijeux.jeu.TypeDeJeu;
import fr.leqg.minijeux.jeux.bedwars.BedWars;
import fr.leqg.minijeux.jeux.buildbattle.BuildBattle;
import fr.leqg.minijeux.jeux.buildbattle.EcouteurBuildBattle;
import fr.leqg.minijeux.jeux.loupgarou.EcouteurLoupGarou;
import fr.leqg.minijeux.jeux.blockparty.BlockParty;
import fr.leqg.minijeux.jeux.blockparty.EcouteurBlockParty;
import fr.leqg.minijeux.jeux.cachecache.CacheCache;
import fr.leqg.minijeux.jeux.cachecache.EcouteurCacheCache;
import fr.leqg.minijeux.jeux.dessine.Dessine;
import fr.leqg.minijeux.jeux.dessine.EcouteurDessine;
import fr.leqg.minijeux.jeux.dessine.PorteDessine;
import fr.leqg.minijeux.jeux.drapeau.Drapeau;
import fr.leqg.minijeux.jeux.drapeau.EcouteurDrapeau;
import fr.leqg.minijeux.jeux.defense.Defense;
import fr.leqg.minijeux.jeux.deathrun.DeathRun;
import fr.leqg.minijeux.jeux.deathrun.EcouteurDeathRun;
import fr.leqg.minijeux.jeux.lemur.LeMur;
import fr.leqg.minijeux.jeux.parkour.EcouteurParkour;
import fr.leqg.minijeux.jeux.manhunt.EcouteurManhunt;
import fr.leqg.minijeux.jeux.manhunt.Manhunt;
import fr.leqg.minijeux.jeux.parkour.Parkour;
import fr.leqg.minijeux.jeux.defense.EcouteurDefense;
import fr.leqg.minijeux.jeux.skywars.EcouteurSkyWars;
import fr.leqg.minijeux.jeux.skywars.SkyWars;
import fr.leqg.minijeux.jeux.tntrun.EcouteurTntRun;
import fr.leqg.minijeux.jeux.tntrun.TntRun;
import fr.leqg.minijeux.jeux.meurtre.EcouteurMeurtre;
import fr.leqg.minijeux.jeux.meurtre.Meurtre;
import fr.leqg.minijeux.jeux.meurtre.PartieMeurtre;
import fr.leqg.minijeux.jeux.loupgarou.LoupGarouTranquille;
import fr.leqg.minijeux.jeux.loupgarou.PartieLoupGarou;
import fr.leqg.minijeux.jeux.essai.JeuEssai;
import fr.leqg.minijeux.jeux.spleef.Spleef;
import fr.leqg.minijeux.monde.Arenes;
import fr.leqg.minijeux.monde.Salon;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WeatherType;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * Module « minijeux » : le salon des mini-jeux (un monde vide, {@code leqg:minijeux}), les files d'attente, les
 * parties dans des arènes jetables générées par le code, et le cadre commun des jeux. Le coffre de survie et les
 * passages appartiennent au noyau ({@code fr.leqg.core.espace}) : ce module ne fait que s'y brancher
 * ({@link MiniJeuxPorte}). Il démarre en dernier ; en mode sécurité, il ne démarre pas (les départs sont alors
 * refusés, les retours marchent toujours). Thread principal.
 */
public final class MiniJeuxModule implements Module, MiniJeuxPorte, Cadre {

    private final LeqgPlugin plugin;
    private MiniJeuxSettings settings = MiniJeuxSettings.defaults();
    private List<String> configWarnings = List.of();
    private final Salon salon;
    private final Arenes arenes;
    private final Map<String, FileAttente> files = new LinkedHashMap<>();
    private final List<Partie> parties = new ArrayList<>();
    private final Tableau tableau = new Tableau();
    private final Map<UUID, Integer> victoires = new HashMap<>();
    private int partiesJouees;
    /** Fermé par /leqg minijeux fermer (gardé dans data.yml), en plus de « ouvert » de minijeux.yml. */
    private boolean fermeParAdmin;
    private boolean tempsDuMonde = true;
    private @Nullable World salonWorld;
    private EcouteurJeux listener;
    private EcouteurBuildBattle ecouteurBuildBattle;
    private EcouteurLoupGarou ecouteurLoupGarou;
    private EcouteurTntRun ecouteurTntRun;
    private EcouteurMeurtre ecouteurMeurtre;
    private EcouteurBlockParty ecouteurBlockParty;
    private EcouteurCacheCache ecouteurCacheCache;
    private EcouteurSkyWars ecouteurSkyWars;
    private EcouteurDessine ecouteurDessine;
    private EcouteurDrapeau ecouteurDrapeau;
    private EcouteurDefense ecouteurDefense;
    private EcouteurDeathRun ecouteurDeathRun;
    private EcouteurParkour ecouteurParkour;
    private EcouteurManhunt ecouteurManhunt;
    /** Les joueurs de la file d'un jeu qui se proposent (au Manhunt : comme coureur) : jeu → joueurs. */
    private final Map<String, java.util.Set<UUID>> volontaires = new HashMap<>();
    private BukkitTask task;
    private long dernierTableauSalon;
    private boolean enabled;
    /** Change à chaque démarrage du module : un dessin fini après un arrêt (ou un rechargement) est oublié. */
    private int generation;
    /** Les joueurs d'une partie dont la carte se dessine en arrière-plan (ni file, ni autre partie en attendant). */
    private final java.util.Set<UUID> enPreparation = new java.util.HashSet<>();
    /** Le vote de carte de chaque joueur d'une file (jeux à plusieurs cartes) : jeu → joueur → carte. */
    private final Map<String, Map<UUID, String>> votesCartes = new HashMap<>();

    public MiniJeuxModule(LeqgPlugin plugin) {
        this.plugin = plugin;
        this.salon = new Salon(plugin);
        this.arenes = new Arenes(plugin);
    }

    @Override
    public String id() {
        return "minijeux";
    }

    @Override
    public void load(ConfigurationSection data) {
        fermeParAdmin = data.getBoolean("ferme-par-admin", false);
        partiesJouees = data.getInt("parties-jouees", 0);
        victoires.clear();
        ConfigurationSection v = data.getConfigurationSection("victoires");
        if (v != null) {
            for (String k : v.getKeys(false)) {
                try {
                    victoires.put(UUID.fromString(k), v.getInt(k));
                } catch (IllegalArgumentException ignored) {
                    // identifiant abîmé
                }
            }
        }
    }

    @Override
    public void save(ConfigurationSection data) {
        data.set("ferme-par-admin", fermeParAdmin);
        data.set("parties-jouees", partiesJouees);
        ConfigurationSection v = data.createSection("victoires");
        victoires.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> v.set(e.getKey().toString(), e.getValue()));
    }

    @Override
    public void enable() {
        try {
            loadSettings();
            tempsDuMonde = !tempsPartage();
            if (!tempsDuMonde) {
                plugin.getLogger().warning("[minijeux] paper-global.yml : time.affects-all-worlds est vrai : le temps des"
                        + " mondes des mini-jeux ne sera jamais changé (temps propre à chaque joueur à la place).");
            }
            salonWorld = salon.ouvrir(tempsDuMonde);
            Location arrival = salon.arrivee();
            int left = arenes.nettoyerRestes(dossierLeqg(), arrival == null ? salonWorld.getSpawnLocation() : arrival);
            if (left > 0) {
                plugin.getLogger().info("[minijeux] " + TextUtil.count(left, "ancienne arène supprimée", "anciennes arènes"
                        + " supprimées") + " (arrêt du serveur pendant une partie).");
            }
            registrerJeux();
            listener = new EcouteurJeux(this);
            plugin.getServer().getPluginManager().registerEvents(listener, plugin);
            ecouteurBuildBattle = new EcouteurBuildBattle(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurBuildBattle, plugin);
            ecouteurLoupGarou = new EcouteurLoupGarou(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurLoupGarou, plugin);
            ecouteurTntRun = new EcouteurTntRun(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurTntRun, plugin);
            ecouteurMeurtre = new EcouteurMeurtre(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurMeurtre, plugin);
            ecouteurBlockParty = new EcouteurBlockParty(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurBlockParty, plugin);
            ecouteurCacheCache = new EcouteurCacheCache(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurCacheCache, plugin);
            ecouteurSkyWars = new EcouteurSkyWars(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurSkyWars, plugin);
            ecouteurDessine = new EcouteurDessine(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurDessine, plugin);
            ecouteurDrapeau = new EcouteurDrapeau(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurDrapeau, plugin);
            ecouteurDefense = new EcouteurDefense(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurDefense, plugin);
            ecouteurDeathRun = new EcouteurDeathRun(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurDeathRun, plugin);
            ecouteurParkour = new EcouteurParkour(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurParkour, plugin);
            ecouteurManhunt = new EcouteurManhunt(this::partieDuMonde);
            plugin.getServer().getPluginManager().registerEvents(ecouteurManhunt, plugin);
            // le chat des salons du Loup-Garou en rond (les loups la nuit, les morts…), des morts du Meurtre au QG et
            // de toute la salle du Dessine et devine
            plugin.sallesJeu().ecrivain((p, texte) -> {
                Partie pa = partieDuMonde(p.getWorld());
                if (pa != null && pa.jeu() instanceof PartieLoupGarou lg) {
                    lg.ecrire(p, texte);
                } else if (pa != null && pa.jeu() instanceof PartieMeurtre mm) {
                    mm.ecrire(p, texte);
                } else if (pa != null) {
                    PorteDessine.ecrire(pa, p, texte);
                }
            });
            plugin.adminCommand().register(new MiniJeuxAdmin(plugin, this));
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
            generation++;
            enPreparation.clear();
            enabled = true;
            plugin.espaces().setPorte(this);
            plugin.getLogger().info("[minijeux] Salon prêt : monde " + salonWorld.getName() + " (" + salonWorld.getWorldPath()
                    + "), " + TextUtil.count(registreContenu.size(), "jeu", "jeux") + " (" + String.join(", ",
                    registreContenu.keySet()) + ").");
        } catch (RuntimeException | Error e) {
            disable();
            throw e;
        }
    }

    @Override
    public void disable() {
        enabled = false;
        generation++;
        enPreparation.clear();
        if (plugin.espaces() != null) {
            plugin.espaces().setPorte(null);
        }
        if (task != null) {
            task.cancel();
            task = null;
        }
        // les joueurs sont déjà rentrés en survie (noyau, au début de l'arrêt) ; les parties restantes sont nettoyées
        for (Partie p : new ArrayList<>(parties)) {
            try {
                p.arreter(true);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "[minijeux] Arrêt de la partie " + p.id(), t);
            }
        }
        parties.clear();
        files.values().forEach(FileAttente::vider);
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        if (ecouteurBuildBattle != null) {
            HandlerList.unregisterAll(ecouteurBuildBattle);
            ecouteurBuildBattle = null;
        }
        if (ecouteurLoupGarou != null) {
            HandlerList.unregisterAll(ecouteurLoupGarou);
            ecouteurLoupGarou = null;
        }
        if (ecouteurTntRun != null) {
            HandlerList.unregisterAll(ecouteurTntRun);
            ecouteurTntRun = null;
        }
        if (ecouteurMeurtre != null) {
            HandlerList.unregisterAll(ecouteurMeurtre);
            ecouteurMeurtre = null;
        }
        if (ecouteurBlockParty != null) {
            HandlerList.unregisterAll(ecouteurBlockParty);
            ecouteurBlockParty = null;
        }
        if (ecouteurCacheCache != null) {
            HandlerList.unregisterAll(ecouteurCacheCache);
            ecouteurCacheCache = null;
        }
        if (ecouteurSkyWars != null) {
            HandlerList.unregisterAll(ecouteurSkyWars);
            ecouteurSkyWars = null;
        }
        if (ecouteurDessine != null) {
            HandlerList.unregisterAll(ecouteurDessine);
            ecouteurDessine = null;
        }
        if (ecouteurDrapeau != null) {
            HandlerList.unregisterAll(ecouteurDrapeau);
            ecouteurDrapeau = null;
        }
        if (ecouteurDefense != null) {
            HandlerList.unregisterAll(ecouteurDefense);
            ecouteurDefense = null;
        }
        if (ecouteurDeathRun != null) {
            HandlerList.unregisterAll(ecouteurDeathRun);
            ecouteurDeathRun = null;
        }
        if (ecouteurParkour != null) {
            HandlerList.unregisterAll(ecouteurParkour);
            ecouteurParkour = null;
        }
        if (ecouteurManhunt != null) {
            HandlerList.unregisterAll(ecouteurManhunt);
            ecouteurManhunt = null;
        }
        if (plugin.sallesJeu() != null) {
            plugin.sallesJeu().ecrivain(null);
            plugin.sallesJeu().retirerSi(s -> true);
        }
        tableau.retirerTous();
        salon.fermer();
    }

    @Override
    public void reload() {
        loadSettings();
        registrerJeux();
    }

    private void loadSettings() {
        List<String> warnings = new ArrayList<>();
        MiniJeuxSettings s;
        try {
            s = MiniJeuxSettings.from(plugin.loadModuleConfig("minijeux.yml"), warnings::add);
        } catch (RuntimeException e) {
            warnings.add("minijeux.yml illisible (" + e.getMessage() + ") : réglages par défaut");
            s = MiniJeuxSettings.from(new MemoryConfiguration(), w -> { });
        }
        for (String w : warnings) {
            plugin.getLogger().warning("[minijeux] " + w);
        }
        configWarnings = List.copyOf(warnings);
        settings = s;
    }

    /** Les jeux connus (relu à /leqg reload : visibilité, durées). Les files existantes sont gardées. */
    private void registrerJeux() {
        RegistreJeux fresh = new RegistreJeux();
        fresh.enregistrer(new Spleef(settings.spleef()));
        fresh.enregistrer(new BedWars(settings.bedwars()));
        fresh.enregistrer(new BuildBattle(settings.buildBattle()));
        fresh.enregistrer(new LoupGarouTranquille(settings.loupGarou()));
        fresh.enregistrer(new TntRun(settings.tntrun()));
        fresh.enregistrer(new Meurtre(settings.meurtre()));
        fresh.enregistrer(new BlockParty(settings.blockparty()));
        fresh.enregistrer(new CacheCache(settings.cachecache()));
        fresh.enregistrer(new SkyWars(settings.skywars()));
        fresh.enregistrer(new Dessine(settings.dessine()));
        fresh.enregistrer(new Drapeau(settings.drapeau()));
        fresh.enregistrer(new Defense(settings.defense()));
        fresh.enregistrer(new DeathRun(settings.deathrun()));
        fresh.enregistrer(new LeMur(settings.lemur()));
        fresh.enregistrer(new Parkour(settings.parkour()));
        fresh.enregistrer(new Manhunt(settings.manhunt()));
        fresh.enregistrer(new JeuEssai(settings.essaiVisible(), settings.essaiDureeSecondes()));
        registreRemplacer(fresh);
    }

    private void registreRemplacer(RegistreJeux fresh) {
        registreContenu.clear();
        for (TypeDeJeu t : fresh.tous()) {
            registreContenu.put(t.id(), t);
            FileAttente old = files.get(t.id());
            FileAttente f = new FileAttente(t.minJoueurs(), t.maxJoueurs(), settings.fileDelaiSecondes() * 1000L,
                    settings.fileCompletSecondes() * 1000L);
            if (old != null) {
                old.joueurs().forEach(f::ajouter);
            }
            files.put(t.id(), f);
        }
    }

    /** Contenu courant des jeux (id → type), dans l'ordre du menu. */
    private final Map<String, TypeDeJeu> registreContenu = new LinkedHashMap<>();

    /** Le registre courant. */
    RegistreJeux registre() {
        RegistreJeux r = new RegistreJeux();
        registreContenu.values().forEach(r::enregistrer);
        return r;
    }

    private @Nullable TypeDeJeu type(String id) {
        return id == null ? null : registreContenu.get(id.toLowerCase(Locale.ROOT));
    }

    /** true si paper-global.yml fait avancer le temps de tous les mondes ensemble. */
    private boolean tempsPartage() {
        for (File f : List.of(new File("config", "paper-global.yml"),
                new File(Bukkit.getWorldContainer(), "config/paper-global.yml"))) {
            if (f.isFile()) {
                try {
                    YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
                    return y.getBoolean("time.affects-all-worlds", false);
                } catch (RuntimeException e) {
                    return false;
                }
            }
        }
        return false;
    }

    /** Le dossier des mondes leqg (à côté du salon). */
    @Nullable Path dossierLeqg() {
        World w = salonWorld;
        return w == null ? null : w.getWorldPath().getParent();
    }

    // ════════════════════════════════════════════════════════════
    //  La boucle (tous les 5 ticks)
    // ════════════════════════════════════════════════════════════

    private void tick() {
        long now = System.currentTimeMillis();
        for (Partie p : new ArrayList<>(parties)) {
            try {
                p.tick(now);
            } catch (Throwable t) {
                plugin.debug().problem(id(), "Partie " + p.id() + " en erreur", t);
                try {
                    p.arreter(true);
                } catch (Throwable ignored) {
                    parties.remove(p);
                }
            }
        }
        for (Map.Entry<String, FileAttente> e : files.entrySet()) {
            TypeDeJeu t = type(e.getKey());
            if (t == null) {
                continue;
            }
            FileAttente f = e.getValue();
            f.joueurs().forEach(id -> {
                Player p = Bukkit.getPlayer(id);
                if (p == null || !salonWorldContains(p)) {
                    f.retirer(id);
                }
            });
            if (complet(t)) {
                continue; // une seule partie à la fois (Manhunt) : la file attend la fin de celle en cours
            }
            FileAttente.Evenement ev = f.tick(now);
            if (ev != null) {
                fileEvenement(t, f, ev);
            }
        }
        if (now - dernierTableauSalon >= 1000) {
            dernierTableauSalon = now;
            afficherSalon(now);
        }
    }

    private boolean salonWorldContains(Player p) {
        World w = salonWorld;
        return w != null && p.getWorld().getUID().equals(w.getUID());
    }

    private void fileEvenement(TypeDeJeu t, FileAttente f, FileAttente.Evenement ev) {
        switch (ev) {
            case FileAttente.Debut d -> annoncerFile(f, "<aqua>" + t.nom() + "</aqua> <gray>: la partie commence dans <white>"
                    + d.secondes() + " s</white> (" + TextUtil.count(f.taille(), "joueur", "joueurs") + ")."
                    + (t instanceof fr.leqg.minijeux.jeu.AvecCartes ac && ac.voteOuvert()
                    ? " Vote pour la carte dans le menu des jeux (la boussole)." : ""));
            case FileAttente.Raccourci r -> annoncerFile(f, "<aqua>" + t.nom() + "</aqua> <gray>: c'est complet, départ dans"
                    + " <white>" + r.secondes() + " s</white> !");
            case FileAttente.Annule a -> annoncerFile(f, "<aqua>" + t.nom() + "</aqua> <gray>: départ annulé, il manque <white>"
                    + TextUtil.count(a.manque(), "joueur", "joueurs") + "</white>.");
            case FileAttente.Lancement l -> {
                List<Player> players = new ArrayList<>();
                for (UUID id : l.joueurs()) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null && salonWorldContains(p)) {
                        players.add(p);
                    }
                }
                if (players.size() < t.minJoueurs()) {
                    players.forEach(p -> f.ajouter(p.getUniqueId()));
                    return;
                }
                lancer(t, players, ThreadLocalRandom.current().nextLong());
            }
        }
    }

    private void annoncerFile(FileAttente f, String text) {
        for (UUID id : f.joueurs()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                plugin.msg().send(p, text);
            }
        }
    }

    /** Lance une partie avec ces joueurs (déjà au salon). */
    void lancer(TypeDeJeu t, List<Player> players, long graine) {
        lancer(t, players, graine, p -> {
        });
    }

    /**
     * Lance une partie avec ces joueurs (déjà au salon). Si le jeu a un long dessin de carte
     * ({@link TypeDeJeu#dessinLong()}), il est fait hors du thread principal, puis l'arène est créée ici, sur le thread
     * principal ; en attendant (quelques dixièmes de seconde), ces joueurs ne peuvent ni rejoindre une file ni regarder
     * une partie. Celui qui s'en va entre-temps (survie, déconnexion) n'entrera simplement pas dans l'arène.
     *
     * @param ensuite reçoit la partie lancée (null si elle n'a pas pu l'être), sur le thread principal
     */
    void lancer(TypeDeJeu t, List<Player> players, long graine, java.util.function.Consumer<@Nullable Partie> ensuite) {
        lancer(t, players, graine, null, ensuite);
    }

    /**
     * Lance une partie ; pour un jeu à plusieurs cartes, la carte est celle imposée par l'admin ({@code carte}), sinon
     * celle du vote des joueurs qui partent, sinon celle des réglages.
     */
    void lancer(TypeDeJeu t, List<Player> players, long graine, @Nullable String carte,
                java.util.function.Consumer<@Nullable Partie> ensuite) {
        String carteRetenue = null;
        if (t instanceof fr.leqg.minijeux.jeu.AvecCartes ac) {
            Map<UUID, String> tous = votesCartes.getOrDefault(t.id(), Map.of());
            Map<UUID, String> votes = new HashMap<>();
            for (Player p : players) {
                String v = tous.get(p.getUniqueId());
                if (v != null) {
                    votes.put(p.getUniqueId(), v);
                }
            }
            fr.leqg.minijeux.jeu.AvecCartes.Choix c = ac.preparerCarte(graine, votes, carte);
            carteRetenue = c == null ? null : c.id();
            if (c != null && carte == null && !votes.isEmpty()) {
                long pour = votes.values().stream().filter(c.id()::equals).count();
                for (Player p : players) {
                    plugin.msg().send(p, "<gray>Carte choisie au vote : <aqua>" + c.nom() + "</aqua> ("
                            + TextUtil.count((int) pour, "voix", "voix") + ").</gray>");
                }
            }
            Map<UUID, String> v = votesCartes.get(t.id());
            if (v != null) {
                players.forEach(p -> v.remove(p.getUniqueId()));
            }
        }
        for (Player p : players) {
            files.values().forEach(f -> f.retirer(p.getUniqueId()));
            p.closeInventory();
        }
        if (t.mondeComplet()) {
            // un monde complet : rien à dessiner (le jeu cherche son départ une fois le monde créé)
            Object d;
            try {
                d = t.dessin(graine, players.size(), carteRetenue);
            } catch (Throwable e) {
                d = null;
            }
            Partie cree = creerPartie(t, players, graine, d, -1);
            java.util.Set<UUID> v = volontaires.get(t.id());
            if (v != null) {
                players.forEach(p -> v.remove(p.getUniqueId())); // lus par la partie : on oublie
            }
            ensuite.accept(cree);
            return;
        }
        if (!t.dessinLong()) {
            ensuite.accept(creerPartie(t, players, graine, null, -1));
            return;
        }
        List<UUID> ids = players.stream().map(Player::getUniqueId).toList();
        enPreparation.addAll(ids);
        int gen = generation;
        int n = players.size();
        String voulue = carteRetenue;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            long t0 = System.nanoTime();
            Object dessin = null;
            Throwable erreur = null;
            try {
                dessin = t.dessin(graine, n, voulue);
            } catch (Throwable e) {
                erreur = e;
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            Object d = dessin;
            Throwable err = erreur;
            if (!plugin.isEnabled()) {
                return;
            }
            try {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!enabled || gen != generation) {
                        return; // module arrêté ou rechargé entre-temps : les joueurs sont restés au salon
                    }
                    ids.forEach(enPreparation::remove);
                    Object dd = d;
                    if (err != null) {
                        plugin.getLogger().log(Level.WARNING, "[minijeux] Carte de " + t.id() + " non dessinée en"
                                + " arrière-plan : nouvel essai sur le thread principal.", err);
                        try {
                            dd = t.dessin(graine, n, voulue);
                        } catch (Throwable e2) {
                            dd = null; // l'arène le refera (et signalera l'erreur)
                        }
                    }
                    ensuite.accept(creerPartie(t, players, graine, dd, err == null ? ms : -1));
                });
            } catch (RuntimeException e) {
                // plugin arrêté pendant le dessin : rien à lancer
            }
        });
    }

    /** Crée l'arène et la partie (thread principal), d'après le dessin s'il y en a un. */
    private @Nullable Partie creerPartie(TypeDeJeu t, List<Player> players, long graine, @Nullable Object dessin,
                                         long dessinMs) {
        try {
            Partie partie = Partie.lancer(this, t, players, graine, dossierLeqg(), dessin);
            parties.add(partie);
            plugin.getLogger().info("[minijeux] Partie " + partie.id() + " lancée (" + TextUtil.count(players.size(),
                    "joueur", "joueurs") + (players.isEmpty() ? "" : " : " + String.join(", ", players.stream()
                    .map(Player::getName).toList())) + (dessinMs >= 0 ? ", carte dessinée en arrière-plan en " + dessinMs
                    + " ms" : "") + ", arène créée en " + arenes.dernierCreationMs() + " ms).");
            if (settings.annoncesSurvie() && !players.isEmpty()) {
                for (Player x : Bukkit.getOnlinePlayers()) {
                    if (Espaces.of(x) == Espace.SURVIE) {
                        plugin.msg().send(x, "<dark_gray>🎮 Une partie " + deJeu(t.nom()) + " commence aux mini-jeux"
                                + " (<white>/minijeux</white>).");
                    }
                }
            }
            return partie;
        } catch (Throwable e) {
            plugin.getLogger().log(Level.SEVERE, "[minijeux] Partie de " + t.id() + " impossible à lancer", e);
            for (Player p : players) {
                plugin.msg().send(p, "<red>La partie n'a pas pu démarrer (erreur).</red> <gray>Préviens un admin.</gray>");
            }
            return null;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Salon : affichage, objets, retour
    // ════════════════════════════════════════════════════════════

    private void afficherSalon(long now) {
        World w = salonWorld;
        if (w == null) {
            return;
        }
        int ici = w.getPlayers().size();
        int enJeu = 0;
        for (Partie p : parties) {
            for (World x : p.mondes()) {
                enJeu += x.getPlayers().size();
            }
        }
        Component title = Msg.mm("<gradient:#8ec5fc:#e0c3fc><bold>LEQG</bold></gradient> <white>Mini-jeux");
        for (Player p : w.getPlayers()) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.empty());
            lines.add(Msg.mm("<#8ec5fc>Au salon :</#8ec5fc> <white><n>", Msg.p("n", TextUtil.count(ici, "joueur", "joueurs"))));
            lines.add(Msg.mm("<#8ec5fc>En partie :</#8ec5fc> <white><n>", Msg.p("n", TextUtil.count(enJeu, "joueur", "joueurs"))));
            String queued = null;
            for (Map.Entry<String, FileAttente> e : files.entrySet()) {
                if (e.getValue().contient(p.getUniqueId())) {
                    TypeDeJeu t = type(e.getKey());
                    long s = e.getValue().secondes(now);
                    queued = (t == null ? e.getKey() : t.nom()) + (s >= 0 ? " — " + s + " s" : " — " + e.getValue().taille()
                            + "/" + e.getValue().min());
                }
            }
            lines.add(Component.empty());
            if (enPreparation.contains(p.getUniqueId())) {
                lines.add(Msg.mm("<yellow>Ta partie se prépare…"));
            } else {
                lines.add(queued == null ? Msg.mm("<gray>Boussole : choisir un jeu")
                        : Msg.mm("<yellow>File :</yellow> <white><q>", Msg.p("q", queued)));
            }
            Integer wins = victoires.get(p.getUniqueId());
            if (wins != null && wins > 0) {
                lines.add(Msg.mm("<gold>Victoires :</gold> <white><v>", Msg.p("v", wins)));
            }
            lines.add(Component.empty());
            lines.add(Msg.mm("<gray>/survie : retour en survie"));
            tableau.afficher(p, title, lines);
        }
    }

    /**
     * Remet un joueur au salon (après une partie, /qg quitter…). Seulement un joueur aux mini-jeux avec son coffre de
     * survie : un joueur en survie (ou sans coffre) n'est jamais touché.
     */
    @Override
    public void auSalon(Player p) {
        Location at = salon.arrivee();
        if (at == null) {
            return;
        }
        if (Espaces.of(p) != Espace.MINIJEUX || !EspaceService.marque(p) || EspaceService.enQuarantaine(p)) {
            plugin.getLogger().warning("[minijeux] " + p.getName() + " n'est pas aux mini-jeux avec son coffre de survie :"
                    + " il n'est pas remis au salon (rien n'est touché).");
            return;
        }
        p.closeInventory();
        p.getInventory().clear();
        p.setItemOnCursor(null);
        p.clearActivePotionEffects();
        p.setFireTicks(0);
        p.setFallDistance(0);
        var max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setExp(0);
        p.setLevel(0);
        p.setGameMode(GameMode.ADVENTURE);
        p.setAllowFlight(false);
        if (!salonWorldContains(p)) {
            p.teleport(autourDe(at));
        } else if (p.getLocation().distanceSquared(at) < 1.0) {
            // arrivé de la survie sur le point d'arrivée : on ne s'empile pas sur le même bloc que les autres
            p.teleport(autourDe(at));
        }
        ObjetsSalon.donner(p);
        tempsEtMeteo(p);
        afficherSalon(System.currentTimeMillis());
        p.sendPlayerListHeaderAndFooter(Msg.mm("\n<gradient:#8ec5fc:#e0c3fc><bold>LEQG</bold></gradient> <gray>— mini-jeux</gray>\n"),
                Msg.mm("\n<gray>/minijeux : choisir un jeu · /survie : retour en survie</gray>\n\n"
                        + VersionServeur.ligneTab(plugin.getPluginMeta().getVersion(), Bukkit.getMinecraftVersion())));
    }

    /** Tour de la ronde des retours au salon (chacun à une place différente). */
    private int rondeSalon;

    /**
     * Une place libre en cercle (3 ou 4 blocs) autour du point d'arrivée (au retour d'une partie, tout le monde n'arrive pas sur le
     * même bloc) ; le point d'arrivée lui-même si la place n'est pas libre (mur, fontaine…).
     */
    private Location autourDe(Location at) {
        int i = rondeSalon++ & 0xFFFF;
        if (i % 9 == 0) {
            return at;
        }
        double a = (i % 9) * (2 * Math.PI / 8) + (i / 9 % 2) * (Math.PI / 8);
        double r = 3.0 + (i / 9 % 2);
        Location l = at.clone().add(Math.round(Math.cos(a) * r), 0, Math.round(Math.sin(a) * r));
        org.bukkit.block.Block pieds = l.getBlock();
        if (!pieds.isPassable() || pieds.isLiquid() || !pieds.getRelative(0, 1, 0).isPassable()
                || !pieds.getRelative(0, -1, 0).getType().isSolid()) {
            return at;
        }
        // face au centre du salon
        l.setYaw((float) Math.toDegrees(Math.atan2(l.getX() - at.getX(), at.getZ() - l.getZ())));
        l.setPitch(0f);
        return l;
    }

    private void tempsEtMeteo(Player p) {
        if (!tempsDuMonde) {
            p.setPlayerTime(6000, false);
            p.setPlayerWeather(WeatherType.CLEAR);
        }
    }

    void versArrivee(Player p) {
        Location at = salon.arrivee();
        if (at != null) {
            p.setFallDistance(0);
            p.teleport(at);
        }
    }

    void ouvrirMenu(Player p) {
        MenuJeux menu = new MenuJeux();
        menu.dessiner(this, p);
        p.openInventory(menu.getInventory());
    }

    void retourEnSurvie(Player p) {
        plugin.espaces().passage().revenir(p, EspaceChangeEvent.Cause.RETOUR, false);
    }

    /** /qg quitter : quitter sa partie (ou de regarder) pour le salon. */
    void quitterPartie(Player p) {
        Partie partie = partieDe(p.getUniqueId());
        if (partie == null) {
            if (!salonWorldContains(p) && Espaces.isMiniJeux(p)) {
                auSalon(p);
                return;
            }
            plugin.msg().send(p, "<gray>Tu n'es dans aucune partie. Pour rentrer en survie : <white>/survie</white>.</gray>");
            return;
        }
        quitterLesParties(p);
        auSalon(p);
        plugin.msg().send(p, "<gray>Te revoilà au salon.</gray>");
    }

    /**
     * Le joueur quitte toutes les parties dont il fait encore partie (abandon, ou fin de spectateur) : après, aucune
     * partie ne le touche plus. Toutes, et pas seulement la première : il a pu en quitter une puis en rejoindre une
     * autre.
     */
    void quitterLesParties(Player p) {
        for (Partie x : Presence.partiesDe(parties, p.getUniqueId())) {
            // un absent (déconnecté, sa place gardée) n'est pas dans l'arène : son retour en survie à la connexion ne
            // lui fait pas perdre sa place ; seule la fin de son absence (ou de la partie) la lui retire
            if (!x.absent(p.getUniqueId())) {
                x.quitter(p);
            }
        }
    }

    /** Rejoindre ou quitter la file d'un jeu. */
    void basculerFile(Player p, TypeDeJeu t) {
        if (!salonWorldContains(p)) {
            plugin.msg().send(p, "<yellow>Reviens d'abord au salon</yellow> <gray>(<white>/qg quitter</white>).</gray>");
            return;
        }
        if (!t.visible() && !p.hasPermission("leqg.admin")) {
            plugin.msg().send(p, "<red>Ce jeu n'est pas ouvert.</red>");
            return;
        }
        if (partieDe(p.getUniqueId()) != null || enPreparation.contains(p.getUniqueId())) {
            plugin.msg().send(p, "<yellow>Ta partie se prépare</yellow> <gray>: patiente un instant.</gray>");
            return;
        }
        FileAttente f = files.get(t.id());
        if (f == null) {
            return;
        }
        if (f.retirer(p.getUniqueId())) {
            volontaires.values().forEach(x -> x.remove(p.getUniqueId()));
            plugin.msg().send(p, "<gray>Tu as quitté la file " + deJeu(t.nom()) + ".</gray>");
            return;
        }
        files.values().forEach(x -> x.retirer(p.getUniqueId())); // une seule file à la fois
        volontaires.values().forEach(x -> x.remove(p.getUniqueId()));
        f.ajouter(p.getUniqueId());
        if (complet(t)) {
            plugin.msg().send(p, "<green>Tu es dans la file " + deJeu(t.nom()) + ".</green> <gray>Une partie est déjà en"
                    + " cours : la tienne partira quand elle sera finie (une à la fois).</gray>");
            return;
        }
        int missing = t.minJoueurs() - f.taille();
        plugin.msg().send(p, "<green>Tu es dans la file " + deJeu(t.nom()) + ".</green> <gray>" + (missing > 0
                ? "Il manque encore " + TextUtil.count(missing, "joueur", "joueurs") + "."
                : "La partie va bientôt commencer.") + "</gray>");
        if (t instanceof fr.leqg.minijeux.jeux.manhunt.Manhunt mh && mh.reglages().volontaires()) {
            plugin.msg().send(p, "<gray>Tu veux être coureur ? Propose-toi dans <white>/minijeux</white> (les bottes"
                    + " sous les jeux) ou <click:run_command:'/minijeux'><hover:show_text:'<gray>Ouvrir le menu des"
                    + " jeux'><aqua>[clique ici]</aqua></hover></click>.</gray>");
        }
    }

    @Override
    public java.util.Set<UUID> volontaires(String jeu) {
        java.util.Set<UUID> v = volontaires.get(jeu);
        return v == null ? java.util.Set.of() : java.util.Set.copyOf(v);
    }

    /** Ce joueur s'est-il proposé (comme coureur, au Manhunt) dans la file de ce jeu ? */
    boolean volontaire(TypeDeJeu t, UUID id) {
        java.util.Set<UUID> v = volontaires.get(t.id());
        return v != null && v.contains(id);
    }

    /** Se proposer (ou ne plus se proposer) comme coureur, seulement dans la file du jeu. */
    void basculerVolontaire(Player p, TypeDeJeu t) {
        FileAttente f = files.get(t.id());
        if (f == null || !f.contient(p.getUniqueId())) {
            plugin.msg().send(p, "<gray>Rejoins d'abord la file " + deJeu(t.nom()) + ".</gray>");
            return;
        }
        java.util.Set<UUID> v = volontaires.computeIfAbsent(t.id(), k -> new java.util.LinkedHashSet<>());
        if (v.remove(p.getUniqueId())) {
            plugin.msg().send(p, "<gray>Tu ne te proposes plus comme coureur : le rôle sera tiré au sort.</gray>");
        } else {
            v.add(p.getUniqueId());
            plugin.msg().send(p, "<aqua>Tu te proposes comme coureur.</aqua> <gray>S'il y a plus de volontaires que de"
                    + " places, on tire au sort entre eux.</gray>");
        }
    }

    /** La carte pour laquelle ce joueur a voté dans la file de ce jeu (null : aucun vote, « au hasard »). */
    @Nullable String voteCarte(TypeDeJeu t, UUID id) {
        Map<UUID, String> v = votesCartes.get(t.id());
        return v == null ? null : v.get(id);
    }

    /** Voix d'une carte parmi les joueurs encore dans la file du jeu. */
    int voixCarte(TypeDeJeu t, String carte) {
        Map<UUID, String> v = votesCartes.get(t.id());
        FileAttente f = files.get(t.id());
        if (v == null || f == null) {
            return 0;
        }
        int n = 0;
        for (Map.Entry<UUID, String> e : v.entrySet()) {
            if (carte.equals(e.getValue()) && f.contient(e.getKey())) {
                n++;
            }
        }
        return n;
    }

    /** Voter pour une carte (ou retirer son vote : null), seulement dans la file du jeu et si le vote est ouvert. */
    void voterCarte(Player p, TypeDeJeu t, @Nullable String carte) {
        FileAttente f = files.get(t.id());
        if (!(t instanceof fr.leqg.minijeux.jeu.AvecCartes ac) || !ac.voteOuvert() || f == null
                || !f.contient(p.getUniqueId())) {
            plugin.msg().send(p, "<gray>Rejoins d'abord la file " + deJeu(t.nom()) + " pour voter.</gray>");
            return;
        }
        Map<UUID, String> v = votesCartes.computeIfAbsent(t.id(), k -> new HashMap<>());
        fr.leqg.minijeux.jeu.AvecCartes.Choix c = carte == null ? null : ac.carte(carte);
        if (c == null) {
            v.remove(p.getUniqueId());
            plugin.msg().send(p, "<gray>Pas de préférence : " + Msg.mini().escapeTags(ac.phrasePasDePreference())
                    + "</gray>");
            return;
        }
        v.put(p.getUniqueId(), c.id());
        for (UUID id : f.joueurs()) {
            Player x = Bukkit.getPlayer(id);
            if (x != null) {
                plugin.msg().send(x, "<gray><white>" + Msg.mini().escapeTags(p.getName()) + "</white> vote pour la carte"
                        + " <aqua>" + c.nom() + "</aqua> (" + TextUtil.count(voixCarte(t, c.id()), "voix", "voix")
                        + ").</gray>");
            }
        }
    }

    void regarder(Player p, Partie partie) {
        if (!salonWorldContains(p)) {
            plugin.msg().send(p, "<yellow>Reviens d'abord au salon.</yellow>");
            return;
        }
        if (partieDe(p.getUniqueId()) != null || enPreparation.contains(p.getUniqueId())) {
            plugin.msg().send(p, "<yellow>Ta partie se prépare</yellow> <gray>: patiente un instant.</gray>");
            return;
        }
        files.values().forEach(x -> x.retirer(p.getUniqueId()));
        if (!partie.regarder(p)) {
            plugin.msg().send(p, "<gray>Cette partie ne se regarde pas.</gray>");
            auSalon(p);
            return;
        }
        p.getInventory().setItem(8, ObjetsSalon.quitter());
        plugin.msg().send(p, "<gray>Tu regardes la partie " + deJeu(partie.type().nom()) + ". Pour revenir au"
                + " salon : <white>/qg quitter</white>.</gray>");
    }

    /** Déconnexion : il quitte sa file et sa partie (abandon) ; sa survie l'attend (noyau). */
    void oublier(Player p) {
        UUID id = p.getUniqueId();
        files.values().forEach(f -> f.retirer(id));
        // un jeu peut garder sa place à un joueur en vie qui se déconnecte (le Manhunt) ; sinon, c'est un abandon
        for (Partie x : Presence.partiesDe(parties, id)) {
            if (!x.absent(id)) { // revenu en survie puis reparti : son absence continue, elle ne recommence pas
                x.deconnexion(p);
            }
        }
        tableau.oublier(id);
    }

    void annonceConnexion(Player p) {
        if (enabled && !partiesQuiAttendent(p.getUniqueId()).isEmpty()) {
            UUID qui = p.getUniqueId();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Player now = Bukkit.getPlayer(qui);
                if (now == null || !enabled || Espaces.of(now) != Espace.SURVIE) {
                    return;
                }
                List<Partie> attendent = partiesQuiAttendent(qui);
                if (attendent.isEmpty()) {
                    return;
                }
                for (Partie x : attendent) {
                    long ms = -1;
                    try {
                        ms = x.jeu().absenceRestanteMs(qui);
                    } catch (Throwable ignored) {
                        // sans le temps
                    }
                    plugin.msg().send(now, "<gold>Ta partie " + deJeu(x.type().nom()) + " t'attend !</gold> <gray>"
                            + (ms > 0 ? "Tu as encore <white>" + dureeCourte(ms) + "</white> pour revenir. " : "")
                            + "On t'y ramène tout de suite ; si tu bouges, tu restes en survie et tu peux revenir avec "
                            + "</gray><click:run_command:'/minijeux'><hover:show_text:'<gray>Retourner aux mini-jeux'>"
                            + "<green>[Reprendre ma partie]</green></hover></click> <gray>(ou <white>/minijeux</white>)."
                            + " Tes affaires de survie ne bougent pas.</gray>");
                }
                // le retour, comme un /minijeux (quelques secondes sans bouger, toutes les vérifications du départ)
                plugin.espaces().passage().demanderDepart(now, "COMMANDE", true);
            }, 40L);
        }
        if (!enabled || !settings.annonceConnexion() || settings.annonceTexte().isBlank()) {
            return;
        }
        UUID id = p.getUniqueId();
        long delay = 140L; // après l'accueil du module survie
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player now = Bukkit.getPlayer(id);
            if (now != null && enabled && Espaces.of(now) == Espace.SURVIE && !EspaceService.marque(now)) {
                try {
                    plugin.msg().raw(now, settings.annonceTexte());
                } catch (RuntimeException e) {
                    plugin.msg().raw(now, MiniJeuxSettings.DEF_ANNONCE);
                }
            }
        }, delay);
    }

    // ════════════════════════════════════════════════════════════
    //  MiniJeuxPorte (pour le noyau)
    // ════════════════════════════════════════════════════════════

    @Override
    public @Nullable String fermeture(Player player) {
        if (!enabled) {
            return "<red>Les mini-jeux sont fermés pour le moment.</red>";
        }
        if (!settings.ouvert()) {
            return "<red>Les mini-jeux sont fermés pour le moment</red> <gray>(l'admin les a fermés).</gray>";
        }
        if (fermeParAdmin) {
            return "<red>Les mini-jeux sont fermés pour un moment</red> <gray>(l'admin les rouvrira bientôt).</gray>";
        }
        if (plugin.isModuleActive("loupgarou") && plugin.loupGarou() != null
                && plugin.loupGarou().enJeu(player.getUniqueId())) {
            return "<red>Tu joues au Loup-Garou :</red> <gray>pas de mini-jeux pendant la partie. Quitte-la d'abord"
                    + " (<white>/lg quitter</white>).</gray>";
        }
        return null;
    }

    @Override
    public @Nullable Location arrivee() {
        return enabled ? salon.arrivee() : null;
    }

    @Override
    public void arrive(Player player) {
        auSalon(player);
        if (!partiesQuiAttendent(player.getUniqueId()).isEmpty()) {
            // un peu plus tard : le passage vers les mini-jeux est fini (fin du transfert, 5 ticks)
            UUID id = player.getUniqueId();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Player p = Bukkit.getPlayer(id);
                if (p != null && salonWorldContains(p) && !Espaces.isInTransfer(id)) {
                    reprendreSaPlace(p);
                }
            }, 8L);
        }
    }

    /**
     * De retour aux mini-jeux, un joueur dont une partie garde la place (déconnecté pendant un Manhunt) y retourne tout
     * de suite ; s'il ne peut pas (partie finie entre-temps…), sa place est rendue : il reste au salon, libre.
     */
    private void reprendreSaPlace(Player p) {
        UUID id = p.getUniqueId();
        for (Partie x : new ArrayList<>(parties)) {
            if (!x.absent(id)) {
                continue;
            }
            if (x.reprendre(p)) {
                plugin.msg().send(p, "<green>Te revoilà dans ta partie " + deJeu(x.type().nom()) + " !</green> <gray>Tu"
                        + " reprends là où tu étais, avec tes affaires.</gray>");
                tableau.retirer(p);
                return;
            }
            plugin.getLogger().info("[minijeux] " + p.getName() + " : la partie " + x.id() + " ne peut plus le reprendre.");
            x.finAbsence(id);
            plugin.msg().send(p, "<gray>Ta partie " + deJeu(x.type().nom()) + " ne peut plus te reprendre.</gray>");
        }
    }

    /** « 1 min 30 s », « 45 s », « 2 min ». */
    static String dureeCourte(long ms) {
        long sec = Math.max(1, (ms + 999) / 1000);
        long m = sec / 60;
        long r = sec % 60;
        if (m == 0) {
            return r + " s";
        }
        return m + " min" + (r == 0 ? "" : " " + r + " s");
    }

    /** Les parties qui gardent la place de ce joueur (déconnecté pendant le jeu). */
    List<Partie> partiesQuiAttendent(UUID id) {
        return parties.stream().filter(x -> x.absent(id) && !x.nettoyee()).toList();
    }

    /** Combien de parties de ce jeu tournent (ou se préparent). */
    int partiesDe(TypeDeJeu t) {
        return (int) parties.stream().filter(x -> x.type().id().equals(t.id()) && !x.nettoyee()).count();
    }

    /** Le jeu a-t-il déjà toutes les parties qu'il permet en même temps ({@link TypeDeJeu#partiesMax}) ? */
    boolean complet(TypeDeJeu t) {
        return t.partiesMax() > 0 && partiesDe(t) >= t.partiesMax();
    }

    @Override
    public void quitte(Player player) {
        UUID id = player.getUniqueId();
        files.values().forEach(f -> f.retirer(id));
        quitterLesParties(player);
        player.closeInventory();
        tableau.retirer(player);
        player.resetPlayerTime();
        player.resetPlayerWeather();
    }

    @Override
    public @Nullable Location reapparition(Player player) {
        Partie partie = partieDe(player.getUniqueId());
        if (partie != null && !partie.nettoyee()) {
            return partie.reapparition();
        }
        return salon.arrivee();
    }

    @Override
    public int preparationSecondes() {
        return settings.preparationSecondes();
    }

    @Override
    public int combatSecondes() {
        return settings.combatSecondes();
    }

    @Override
    public void commande(Player p, String label, String[] args) {
        String sub = args.length == 0 ? "jeux" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "jeux", "menu" -> {
                if (salonWorldContains(p)) {
                    ouvrirMenu(p);
                } else {
                    plugin.msg().send(p, "<gray>Le menu des jeux s'ouvre au salon (<white>/qg quitter</white> pour y"
                            + " revenir).</gray>");
                }
            }
            case "rejoindre" -> {
                if (args.length < 2) {
                    plugin.msg().send(p, "<gray>Usage : <white>/qg rejoindre \\<jeu></white> (les jeux : <white>/qg jeux</white>).");
                    return;
                }
                TypeDeJeu t = type(args[1]);
                if (t == null || (!t.visible() && !p.hasPermission("leqg.admin"))) {
                    plugin.msg().send(p, "<red>Jeu inconnu : <white><j></white>.</red>", Msg.p("j", args[1]));
                    return;
                }
                FileAttente f = files.get(t.id());
                if (f != null && f.contient(p.getUniqueId())) {
                    plugin.msg().send(p, "<gray>Tu es déjà dans la file " + deJeu(t.nom()) + ".</gray>");
                    return;
                }
                basculerFile(p, t);
            }
            case "quitter" -> {
                FileAttente queued = files.values().stream().filter(f -> f.contient(p.getUniqueId())).findFirst().orElse(null);
                if (queued != null && partieDe(p.getUniqueId()) == null) {
                    queued.retirer(p.getUniqueId());
                    plugin.msg().send(p, "<gray>Tu as quitté la file d'attente.</gray>");
                    return;
                }
                quitterPartie(p);
            }
            case "regarder" -> {
                List<Partie> watchable = parties.stream().filter(x -> x.type().regles().spectateurs() && !x.nettoyee()).toList();
                if (watchable.isEmpty()) {
                    plugin.msg().send(p, "<gray>Aucune partie à regarder pour le moment.</gray>");
                    return;
                }
                Partie target = watchable.getFirst();
                if (args.length >= 2) {
                    for (Partie x : watchable) {
                        if (x.id().equalsIgnoreCase(args[1]) || x.type().id().equalsIgnoreCase(args[1])) {
                            target = x;
                        }
                    }
                }
                regarder(p, target);
            }
            default -> plugin.msg().send(p, "<gray>Aux mini-jeux : <white>/qg jeux</white> (menu), <white>/qg rejoindre"
                    + " \\<jeu></white>, <white>/qg quitter</white>, <white>/qg regarder</white>, <white>/survie</white>.</gray>");
        }
    }

    @Override
    public List<String> completer(CommandSender sender, String[] args) {
        if (args.length <= 1) {
            return LeqgCommand.filter(List.of("jeux", "rejoindre", "quitter", "regarder"), args);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("rejoindre")) {
            boolean admin = sender.hasPermission("leqg.admin");
            return LeqgCommand.filter(registreContenu.values().stream().filter(t -> t.visible() || admin)
                    .map(TypeDeJeu::id).toList(), args);
        }
        return List.of();
    }

    // ════════════════════════════════════════════════════════════
    //  Cadre (pour les parties)
    // ════════════════════════════════════════════════════════════

    @Override
    public org.bukkit.plugin.Plugin plugin() {
        return plugin;
    }

    @Override
    public Msg msg() {
        return plugin.msg();
    }

    @Override
    public @Nullable Location salon() {
        return salon.arrivee();
    }

    @Override
    public Arenes arenes() {
        return arenes;
    }

    @Override
    public Tableau tableau() {
        return tableau;
    }

    @Override
    public long attenteMs() {
        return settings.attenteSecondes() * 1000L;
    }

    @Override
    public long finMs() {
        return settings.finSecondes() * 1000L;
    }

    @Override
    public boolean tempsDuMonde() {
        return tempsDuMonde;
    }

    @Override
    public void partieFinie(Partie p, Classement.Resultat r) {
        if (p.participants().isEmpty()) {
            return;
        }
        partiesJouees++;
        for (String name : r.gagnants()) {
            Player w = Bukkit.getPlayerExact(name);
            if (w != null) {
                victoires.merge(w.getUniqueId(), 1, Integer::sum);
            }
        }
        plugin.state().markDirty();
        String comment = switch (p.issue()) {
            case ARRETEE -> "arrêtée par un admin.";
            case ANNULEE -> "annulée (pas assez de joueurs).";
            case DESERTEE -> "abandonnée par tous les joueurs.";
            default -> r.phrase();
        };
        plugin.getLogger().info("[minijeux] Partie " + p.id() + " terminée : " + comment);
    }

    @Override
    public void partieNettoyee(Partie p) {
        parties.remove(p);
    }

    // ════════════════════════════════════════════════════════════
    //  Accès
    // ════════════════════════════════════════════════════════════

    public @Nullable World salonWorld() {
        return salonWorld;
    }

    Salon salonObj() {
        return salon;
    }

    MiniJeuxSettings settings() {
        return settings;
    }

    List<Partie> parties() {
        return List.copyOf(parties);
    }

    /** Parties pas encore finies et nettoyées (la mise à jour automatique n'interrompt jamais une partie). */
    public int partiesEnCours() {
        return (int) parties.stream().filter(p -> !p.nettoyee()).count();
    }

    @Nullable FileAttente file(String id) {
        return files.get(id);
    }

    @Nullable TypeDeJeu typeDeJeu(String id) {
        return type(id);
    }

    List<TypeDeJeu> types() {
        return List.copyOf(registreContenu.values());
    }

    /** Une partie de mini-jeu vue de l'extérieur (fiche des admins, Discord L4). */
    public record PartieVue(String partie, String jeu, String nomJeu, String etat, boolean spectateur) {
    }

    /** La partie de ce joueur (même règle que {@link #partieDe}), ou null. Thread principal. */
    public @Nullable PartieVue partieVue(UUID id) {
        Partie p = partieDe(id);
        if (p == null) {
            return null;
        }
        return new PartieVue(p.id(), p.type().id(), p.type().nom(), p.etat().name().toLowerCase(java.util.Locale.ROOT),
                p.visiteur(id));
    }

    /** La partie dont ce joueur fait encore partie (en jeu, éliminé ou spectateur) ; jamais une partie qu'il a quittée. */
    @Nullable Partie partieDe(UUID id) {
        return Presence.partieDe(parties, id);
    }

    @Nullable Partie partieDuMonde(World w) {
        for (Partie p : parties) {
            if (p.contientMonde(w)) {
                return p;
            }
        }
        return null;
    }

    boolean fermeParAdmin() {
        return fermeParAdmin;
    }

    void setFermeParAdmin(boolean ferme) {
        this.fermeParAdmin = ferme;
        plugin.state().markDirty();
    }

    boolean isEnabled() {
        return enabled;
    }

    // ════════════════════════════════════════════════════════════
    //  Diagnostic
    // ════════════════════════════════════════════════════════════

    @Override
    public void diagnose(Diagnostics d) {
        World w = salonWorld;
        if (w == null || Bukkit.getWorld(w.getUID()) == null) {
            d.error("Salon des mini-jeux non chargé");
        } else {
            d.ok("Salon : monde " + w.getName() + " chargé (" + plugin.getServer().getWorldContainer().toPath().toAbsolutePath()
                    .normalize().relativize(w.getWorldPath().toAbsolutePath().normalize()) + "), "
                    + TextUtil.count(w.getPlayers().size(), "joueur", "joueurs") + " au salon");
        }
        String closed = !settings.ouvert() ? "fermés (minijeux.yml : ouvert: false)"
                : fermeParAdmin ? "fermés par /leqg minijeux fermer" : null;
        if (closed != null) {
            d.warn("Départs " + closed);
        } else {
            d.ok("Départs ouverts (préparation " + settings.preparationSecondes() + " s, " + settings.combatSecondes()
                    + " s sans dégâts)");
        }
        d.info("Jeux : " + String.join(", ", registreContenu.values().stream().map(t -> t.id() + (t.visible() ? ""
                : " (caché)") + " " + t.minJoueurs() + "-" + t.maxJoueurs()).toList()));
        int queued = files.values().stream().mapToInt(FileAttente::taille).sum();
        d.info("Parties en cours : " + parties.size() + (parties.isEmpty() ? "" : " — " + String.join(" ; ",
                parties.stream().map(Partie::resume).toList())) + " — " + TextUtil.count(queued, "joueur", "joueurs")
                + " en file d'attente");
        List<String> loadedArenas = new ArrayList<>();
        for (World x : Bukkit.getWorlds()) {
            if (Espaces.isMiniJeux(x) && x.getKey().getKey().startsWith("partie_")) {
                loadedArenas.add(x.getName());
            }
        }
        long orphanArenas = loadedArenas.stream().filter(n -> parties.stream().noneMatch(p -> p.mondes().stream().anyMatch(x -> x.getName().equals(n))))
                .count();
        if (orphanArenas > 0) {
            d.warn(TextUtil.count(orphanArenas, "arène chargée sans partie", "arènes chargées sans partie")
                    + " : supprimées au prochain démarrage");
        }
        d.info("Arènes : " + TextUtil.count(arenes.creees(), "créée", "créées") + ", " + TextUtil.count(arenes.supprimees(),
                "supprimée", "supprimées") + " depuis le démarrage" + (arenes.creees() > 0 ? " (dernière créée en "
                + arenes.dernierCreationMs() + " ms)" : ""));
        for (String e : arenes.erreurs()) {
            d.warn(e);
        }
        if (tempsDuMonde) {
            d.ok("Temps : propre à chaque monde (paper-global.yml time.affects-all-worlds faux) : la survie n'est pas touchée");
        } else {
            d.warn("paper-global.yml : time.affects-all-worlds vrai : temps propre à chaque joueur aux mini-jeux");
        }
        squaremapDiag(d);
        if (settings.manhunt().visible() && (!Bukkit.getAllowNether() || !Bukkit.getAllowEnd())) {
            d.warn("Manhunt : le Nether ou l'End est coupé (server.properties allow-nether, bukkit.yml allow-end) :"
                    + " les portails des parties ne marcheront pas");
        }
        voiceDiag(d);
        d.info("Statistiques des mini-jeux : " + TextUtil.count(partiesJouees, "partie jouée", "parties jouées") + ", "
                + TextUtil.count(victoires.values().stream().mapToInt(Integer::intValue).sum(), "victoire", "victoires")
                + " (gardées dans data.yml, jamais en survie)");
        for (String warn : configWarnings) {
            d.warn(warn);
        }
    }

    /** squaremap ne doit pas dessiner les mondes des mini-jeux (world-settings.default.map.enabled: false). */
    private void squaremapDiag(Diagnostics d) {
        if (Bukkit.getPluginManager().getPlugin("squaremap") == null) {
            return;
        }
        File f = new File(plugin.getDataFolder().getParentFile(), "squaremap/config.yml");
        if (!f.isFile()) {
            d.info("squaremap : config.yml introuvable");
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        boolean byDefault = y.getBoolean("world-settings.default.map.enabled", true);
        boolean lobby = y.getBoolean("world-settings.\"leqg:minijeux\".map.enabled", byDefault)
                && y.getBoolean("world-settings.leqg:minijeux.map.enabled", byDefault);
        if (byDefault || lobby) {
            d.warn("squaremap dessinerait les mondes des mini-jeux : mettre world-settings.default.map.enabled à false"
                    + " (le pack serveur LEQG le fait)");
        } else {
            d.ok("squaremap : seuls les mondes de survie sont sur la carte web");
        }
    }

    /** Simple Voice Chat : un spectateur (éliminé) ne doit pas être entendu des joueurs encore en jeu. */
    private void voiceDiag(Diagnostics d) {
        File f = new File(plugin.getDataFolder().getParentFile(), "voicechat/voicechat-server.properties");
        if (!f.isFile()) {
            return;
        }
        try {
            java.util.Properties props = new java.util.Properties();
            try (var in = java.nio.file.Files.newBufferedReader(f.toPath())) {
                props.load(in);
            }
            String v = props.getProperty("spectator_interaction", "false").strip();
            if (v.equalsIgnoreCase("true")) {
                d.warn("Simple Voice Chat : spectator_interaction=true : les éliminés (spectateurs) seraient entendus des"
                        + " joueurs encore en jeu");
            } else {
                d.ok("Simple Voice Chat : vocal de proximité par monde (salon et arènes à part de la survie),"
                        + " spectateurs non entendus des joueurs en jeu");
            }
        } catch (Exception e) {
            d.info("Simple Voice Chat : réglages illisibles (" + e.getMessage() + ")");
        }
    }

    /**
     * « de <white>Spleef</white> », mais « du <white>Mur</white> » pour Le Mur (et « des … » pour un nom en « Les ») :
     * le complément d'un nom de jeu, en MiniMessage.
     */
    public static String deJeu(String nom) {
        if (nom.startsWith("Le ")) {
            return "du <white>" + nom.substring(3) + "</white>";
        }
        if (nom.startsWith("Les ")) {
            return "des <white>" + nom.substring(4) + "</white>";
        }
        return "de <white>" + nom + "</white>";
    }
}
