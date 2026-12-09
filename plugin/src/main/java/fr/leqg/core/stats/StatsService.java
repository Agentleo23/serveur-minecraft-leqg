package fr.leqg.core.stats;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.leqg.LeqgPlugin;
import fr.leqg.core.espace.Espace;
import fr.leqg.core.espace.Espaces;
import fr.leqg.core.event.EspaceChangeEvent;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Les statistiques des joueurs (docs/dev/DISCORD.md § 5), dans le noyau : elles tournent même module Discord
 * désactivé (et ne démarrent pas en mode sécurité).
 *
 * <ul>
 *   <li>{@link Compteurs} : les compteurs du QG, et ceux de la survie que ce service relève lui-même (sessions,
 *       causes de mort, temps au Nether et dans l'End, profondeur, biomes, nuits blanches, temps immobile).</li>
 *   <li>{@link Isolation} : photo des stats de Minecraft à chaque passage survie ↔ mini-jeux
 *       ({@link EspaceChangeEvent}) et à la déconnexion aux mini-jeux, pour que la survie ne compte que la survie.</li>
 *   <li>{@link Instantanes} : un instantané par jour à 20 h (Paris), pour les chiffres « de la semaine ».</li>
 * </ul>
 *
 * <p>Rien ne doit coûter au jeu : les fichiers sont lus et écrits par un fil à part (dans l'ordre) ; le thread
 * principal ne fait que lire les stats des joueurs en ligne (photo) et copier.</p>
 */
public final class StatsService implements Listener {

    private static final long MINUTE_TICKS = 1200L;

    private final LeqgPlugin plugin;
    private final Path racine;
    private final Skins skins;
    private final Compteurs compteurs;
    private final Instantanes instantanes;
    private final Map<UUID, Isolation> isolations = new ConcurrentHashMap<>();
    private final List<BukkitTask> taches = new ArrayList<>();
    private @Nullable ExecutorService fil;
    private final List<String> avertissements = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Relevés de la minute précédente (thread principal). */
    private final Map<UUID, long[]> derniersReleves = new HashMap<>();
    private final Map<UUID, Long> connexions = new HashMap<>();
    private volatile int joursInstantanes = 60;
    private volatile boolean instantaneEnCours;
    private volatile long dernierInstantane;
    private volatile long dureeDernierePhotoMicros;
    private volatile @Nullable Path dossierStatsMonde;
    private boolean demarre;

    public StatsService(LeqgPlugin plugin) {
        this.plugin = plugin;
        this.racine = plugin.getDataFolder().toPath().resolve("stats");
        this.compteurs = new Compteurs(racine.resolve("compteurs"), this::avert);
        this.instantanes = new Instantanes(racine.resolve("instantanes"));
        this.skins = new Skins(racine.resolve("skins.json"), this::avert);
    }

    private void avert(String w) {
        avertissements.add(w);
        plugin.getLogger().warning("⚠ [Stats] " + w);
    }

    public void enable() {
        fil = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "LEQG-stats");
            t.setDaemon(true);
            return t;
        });
        compteurs.charger();
        skins.charger();
        chargerIsolations();
        Compteurs.brancher(compteurs);
        candidatsStats = candidatsStats();
        dossierStatsMonde = chercherDossierStatsMonde();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player p : Bukkit.getOnlinePlayers()) {
            connexions.put(p.getUniqueId(), System.currentTimeMillis());
            noterSkin(p);
        }
        taches.add(Bukkit.getScheduler().runTaskTimer(plugin, this::chaqueMinute, MINUTE_TICKS, MINUTE_TICKS));
        taches.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> executer(() -> {
            compteurs.sauver();
            skins.sauver();
        }), 1200L, 1200L));
        // instantané : vérifié chaque minute (le premier une minute après le démarrage, quand tout est chargé)
        taches.add(Bukkit.getScheduler().runTaskTimer(plugin, this::verifierInstantane, 1200L, 1200L));
        demarre = true;
    }

    public void disable() {
        if (!demarre) {
            return;
        }
        demarre = false;
        for (BukkitTask t : taches) {
            t.cancel();
        }
        taches.clear();
        HandlerList.unregisterAll(this);
        long maintenant = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> e : connexions.entrySet()) {
            Compteurs.max(e.getKey(), "plus-longue-session", (maintenant - e.getValue()) / 1000);
        }
        ExecutorService f = fil;
        if (f != null) {
            f.shutdown();
            try {
                f.awaitTermination(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        compteurs.sauver();
        skins.sauver();
        Compteurs.brancher(null);
    }

    /** Écrit les compteurs modifiés tout de suite (sur le fil des stats), ex. après un effacement par un admin. */
    public void sauverBientot() {
        executer(() -> {
            compteurs.sauver();
            skins.sauver();
        });
    }

    /** Une tâche sur le fil des stats (dans l'ordre) ; tout de suite si le service est arrêté. */
    private void executer(Runnable r) {
        ExecutorService f = fil;
        if (f != null && !f.isShutdown()) {
            try {
                f.execute(() -> {
                    try {
                        r.run();
                    } catch (Throwable t) {
                        plugin.getLogger().log(Level.WARNING, "[Stats] tâche", t);
                    }
                });
                return;
            } catch (RuntimeException e) {
                // fil arrêté entre-temps
            }
        }
        r.run();
    }

    public void reglages(int jours) {
        this.joursInstantanes = Math.max(7, Math.min(3650, jours));
    }

    /** L'heure de connexion d'un joueur en ligne (thread principal), ou null. */
    public @Nullable Long connexion(UUID id) {
        return connexions.get(id);
    }

    public Compteurs compteurs() {
        return compteurs;
    }

    public Instantanes instantanes() {
        return instantanes;
    }

    /** Le dernier skin vu de chaque joueur (2.5.2, pour la tête sur la carte de /stat du bot). */
    public Skins skins() {
        return skins;
    }

    /**
     * Relit la propriété {@code textures} du profil d'un joueur connecté (THREAD PRINCIPAL) : celle que SkinsRestorer
     * remplace, donc le skin vu en jeu. Sans textures (serveur hors ligne), la valeur gardée reste.
     */
    public void noterSkin(Player p) {
        try {
            String brute = null;
            for (ProfileProperty pp : p.getPlayerProfile().getProperties()) {
                if ("textures".equals(pp.getName())) {
                    brute = pp.getValue();
                    break;
                }
            }
            skins.noter(p.getUniqueId(), brute);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.FINE, "[Stats] skin de " + p.getName(), t);
        }
    }

    public List<String> avertissements() {
        return List.copyOf(avertissements);
    }

    public long dureeDernierePhotoMicros() {
        return dureeDernierePhotoMicros;
    }

    public long dernierInstantane() {
        return dernierInstantane;
    }

    // ════════════════════════════════════════════════════════════
    //  Stats de Minecraft
    // ════════════════════════════════════════════════════════════

    /**
     * Le dossier {@code <monde>/players/stats} (Paper 26.3 ; {@code <monde>/stats} dans les anciens mondes). Le dossier
     * du monde principal n'est pas toujours celui que donne Bukkit (Paper 26.3 range la surface dans
     * {@code world/dimensions/…}) : on remonte jusqu'au dossier qui contient {@code players/}.
     */
    private volatile List<Path> candidatsStats = List.of();

    /** Les dossiers où chercher (thread principal, au démarrage). */
    private List<Path> candidatsStats() {
        List<Path> candidats = new ArrayList<>();
        try {
            World w = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst();
            if (w != null) {
                Path racineMondes = Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();
                Path d = w.getWorldFolder().toPath().toAbsolutePath().normalize();
                for (int i = 0; i < 5 && d != null && d.startsWith(racineMondes) && !d.equals(racineMondes); i++,
                        d = d.getParent()) {
                    candidats.add(d);
                }
                candidats.add(Bukkit.getWorldContainer().toPath().toAbsolutePath().resolve(w.getName()));
            }
            candidats.add(Bukkit.getWorldContainer().toPath().toAbsolutePath().resolve("world"));
        } catch (Throwable t) {
            // rien de plus
        }
        return List.copyOf(candidats);
    }

    /** Cherche le dossier des stats parmi les candidats (sans Bukkit : n'importe quel fil). */
    private @Nullable Path chercherDossierStatsMonde() {
        try {
            List<Path> candidats = candidatsStats;
            for (Path c : candidats) {
                if (Files.isDirectory(c.resolve("players").resolve("stats"))) {
                    return c.resolve("players").resolve("stats");
                }
            }
            for (Path c : candidats) {
                if (Files.isDirectory(c.resolve("stats")) && Files.exists(c.resolve("level.dat"))) {
                    return c.resolve("stats");
                }
            }
            for (Path c : candidats) {
                if (Files.exists(c.resolve("level.dat"))) {
                    return c.resolve("players").resolve("stats"); // pas encore de joueur
                }
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Le dossier des stats de Minecraft (recherché de nouveau s'il n'existe pas encore). */
    private @Nullable Path dossierStats() {
        Path d = dossierStatsMonde;
        if (d == null || !Files.isDirectory(d)) {
            Path n = chercherDossierStatsMonde();
            if (n != null) {
                dossierStatsMonde = n;
                d = n;
            }
        }
        return d;
    }

    /** Le fichier de stats de Minecraft d'un joueur (peut ne pas exister). */
    public @Nullable Path fichierStats(UUID id) {
        Path d = dossierStats();
        return d == null ? null : d.resolve(id + ".json");
    }

    /** Les joueurs qui ont un fichier de stats (tous ceux venus depuis la création du monde). HORS thread principal. */
    public Set<UUID> joueursConnus() {
        Set<UUID> out = new TreeSet<>(compteurs.joueurs());
        Path d = dossierStats();
        if (d != null && Files.isDirectory(d)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(d, "*.json")) {
                for (Path f : ds) {
                    String n = f.getFileName().toString();
                    try {
                        out.add(UUID.fromString(n.substring(0, n.length() - 5)));
                    } catch (IllegalArgumentException e) {
                        // autre fichier
                    }
                }
            } catch (IOException e) {
                // tant pis
            }
        }
        return out;
    }

    /** Lit les stats de Minecraft d'un joueur sur le disque (HORS du thread principal) ; vide en cas de problème. */
    public Map<String, Long> lireFichierStats(UUID id) {
        Path f = fichierStats(id);
        if (f == null) {
            return new TreeMap<>();
        }
        try {
            return StatsVanilla.lireFichier(f);
        } catch (IOException | RuntimeException e) {
            return new TreeMap<>();
        }
    }

    /** Photo des stats d'un joueur en ligne (THREAD PRINCIPAL), chronométrée pour le diagnostic. */
    public Map<String, Long> photo(Player p) {
        long t0 = System.nanoTime();
        Map<String, Long> m = StatsVanilla.photo(p);
        dureeDernierePhotoMicros = (System.nanoTime() - t0) / 1000;
        return m;
    }

    public Isolation isolation(UUID id) {
        return isolations.getOrDefault(id, Isolation.vide());
    }

    /**
     * Les trois parties des stats d'un joueur, d'après ses stats de Minecraft : {@code survie}, {@code minijeux},
     * {@code leqg} (compteurs du QG), et {@code textes}. Tout thread.
     */
    public JsonObject bilan(UUID id, Map<String, Long> vanilla) {
        Isolation iso = isolation(id);
        JsonObject o = new JsonObject();
        o.add("survie", enJson(iso.survie(vanilla)));
        o.add("minijeux", enJson(iso.miniJeux(vanilla)));
        o.add("leqg", enJson(compteurs.valeurs(id)));
        JsonObject t = new JsonObject();
        compteurs.textes(id).forEach(t::addProperty);
        o.add("textes", t);
        return o;
    }

    public static JsonObject enJson(Map<String, Long> m) {
        JsonObject o = new JsonObject();
        new TreeMap<>(m).forEach(o::addProperty);
        return o;
    }

    public static Map<String, Long> depuisJson(@Nullable JsonElement e) {
        Map<String, Long> out = new TreeMap<>();
        if (e instanceof JsonObject o) {
            for (Map.Entry<String, JsonElement> x : o.entrySet()) {
                try {
                    out.put(x.getKey(), x.getValue().getAsLong());
                } catch (RuntimeException ex) {
                    // ignoré
                }
            }
        }
        return out;
    }

    /**
     * La différence entre deux bilans ({@link #bilan}) : survie, minijeux et compteurs additifs (une valeur « plus
     * grande / plus petite vue » n'a pas de différence : elle est omise). Logique pure.
     */
    public static JsonObject difference(JsonObject maintenant, @Nullable JsonObject avant, Set<String> nonAdditives) {
        JsonObject o = new JsonObject();
        for (String partie : List.of("survie", "minijeux", "leqg")) {
            Map<String, Long> a = depuisJson(maintenant.get(partie));
            Map<String, Long> b = avant == null ? Map.of() : depuisJson(avant.get(partie));
            Map<String, Long> d = StatsVanilla.moins(StatsVanilla.cumulees(a), b);
            if (partie.equals("leqg")) {
                nonAdditives.forEach(d::remove);
            }
            o.add(partie, enJson(d));
        }
        return o;
    }

    // ════════════════════════════════════════════════════════════
    //  Isolation survie / mini-jeux
    // ════════════════════════════════════════════════════════════

    private Path fichierIsolation(UUID id) {
        return racine.resolve("isolation").resolve(id + ".json");
    }

    private void chargerIsolations() {
        Path d = racine.resolve("isolation");
        if (!Files.isDirectory(d)) {
            return;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d, "*.json")) {
            for (Path f : ds) {
                String n = f.getFileName().toString();
                try {
                    UUID id = UUID.fromString(n.substring(0, n.length() - 5));
                    JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
                    Map<String, Long> depart = o.has("depart") ? depuisJson(o.get("depart")) : null;
                    Map<String, Long> releve = o.has("releve") ? depuisJson(o.get("releve")) : depart;
                    isolations.put(id, new Isolation(depart, depart == null ? null : releve,
                            depuisJson(o.get("horsSurvie"))));
                } catch (IllegalArgumentException | IOException | IllegalStateException e) {
                    avert("stats/isolation/" + n + " illisible (" + e.getMessage() + ") : ignoré");
                }
            }
        } catch (IOException e) {
            avert("stats/isolation illisible : " + e.getMessage());
        }
    }

    private void majIsolation(UUID id, Isolation iso) {
        isolations.put(id, iso);
        JsonObject o = new JsonObject();
        if (iso.depart() != null) {
            o.add("depart", enJson(iso.depart()));
        }
        if (iso.releve() != null) {
            o.add("releve", enJson(iso.releve()));
        }
        o.add("horsSurvie", enJson(iso.horsSurvie()));
        o.addProperty("maj", System.currentTimeMillis());
        byte[] data = o.toString().getBytes(StandardCharsets.UTF_8);
        Path f = fichierIsolation(id);
        executer(() -> {
            try {
                Fichiers.ecrireAtomique(f, data);
            } catch (IOException e) {
                avert("stats/isolation/" + id + ".json non écrit : " + e.getMessage());
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEspace(EspaceChangeEvent event) {
        try {
            Player p = event.getPlayer();
            UUID id = p.getUniqueId();
            Isolation iso = isolation(id);
            if (event.to() == Espace.MINIJEUX && event.from() == Espace.SURVIE) {
                majIsolation(id, iso.partir(photo(p)));
            } else if (event.to() == Espace.SURVIE && iso.enSejour()) {
                majIsolation(id, iso.revenir(photo(p)));
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "[Stats] passage de " + event.getPlayer().getName(), t);
        }
    }

    /**
     * Appelé par le retour en survie (core.espace) juste AVANT que le coffre remette l'état de survie : il remet les
     * stats sans sous-type à leur valeur de départ, ce relevé garde donc ce qui a été fait aux mini-jeux (morts,
     * sauts…). Thread principal ; ne lève jamais d'exception.
     */
    public void avantRemise(Player p) {
        try {
            Isolation iso = isolation(p.getUniqueId());
            if (iso.enSejour()) {
                majIsolation(p.getUniqueId(), iso.relever(photo(p)));
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "[Stats] relevé avant le retour de " + p.getName(), t);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Compteurs de la survie
    // ════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        connexions.put(p.getUniqueId(), System.currentTimeMillis());
        Compteurs.pseudo(p.getUniqueId(), p.getName());
        Compteurs.ajouter(p.getUniqueId(), "sessions", 1);
        noterSkin(p);
        // SkinsRestorer peut poser le skin juste après la connexion : relu 3 s plus tard
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                noterSkin(p);
            }
        }, 60L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        UUID id = p.getUniqueId();
        Long debut = connexions.remove(id);
        if (debut != null) {
            Compteurs.max(id, "plus-longue-session", (System.currentTimeMillis() - debut) / 1000);
        }
        derniersReleves.remove(id);
        noterSkin(p);
        skins.oublierBrute(id);
        executer(() -> { // ses compteurs (et son skin) sur le disque tout de suite (pas seulement chaque minute)
            compteurs.sauver();
            skins.sauver();
        });
        try {
            Isolation iso = isolation(id);
            if (iso.enSejour()) {
                // déconnexion aux mini-jeux : la tranche est close maintenant (§ 5.1, cas limite 2)
                majIsolation(id, iso.relever(photo(p)));
            }
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "[Stats] déconnexion de " + p.getName(), t);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getPlayer();
        if (Espaces.of(p) != Espace.SURVIE) {
            return;
        }
        try {
            String cause = causeDeMort(event.getDamageSource(), p.getKiller() != null);
            Compteurs.ajouter(p.getUniqueId(), "survie.morts." + cause, 1);
            Location l = p.getLocation();
            Compteurs.texte(p.getUniqueId(), "survie.derniere-mort", cause + "|" + l.getWorld().getName() + "|"
                    + l.getBlockX() + "|" + l.getBlockY() + "|" + l.getBlockZ() + "|" + System.currentTimeMillis());
        } catch (Throwable t) {
            plugin.getLogger().log(Level.FINE, "[Stats] mort", t);
        }
    }

    /** « chute », « lave », « joueur », « creeper »… (le nom de la créature, ou du type de dégâts). */
    static String causeDeMort(DamageSource src, boolean tueParUnJoueur) {
        Entity e = src.getCausingEntity();
        if (tueParUnJoueur || e instanceof Player) {
            return "joueur";
        }
        if (e != null) {
            return StatsVanilla.court(e.getType().getKey().toString());
        }
        return traduireDegats(src.getDamageType().getKey().getKey());
    }

    static String traduireDegats(String type) {
        return switch (type) {
            case "fall", "fly_into_wall", "stalagmite" -> "chute";
            case "lava", "hot_floor" -> "lave";
            case "in_fire", "on_fire", "campfire" -> "feu";
            case "drown" -> "noyade";
            case "out_of_world", "outside_border" -> "vide";
            case "starve" -> "faim";
            case "explosion", "player_explosion", "bad_respawn_point" -> "explosion";
            case "freeze" -> "froid";
            case "lightning_bolt" -> "foudre";
            case "cactus", "sweet_berry_bush" -> "piquants";
            case "in_wall", "cramming" -> "etouffe";
            default -> type.replaceAll("[^a-z0-9_]", "");
        };
    }

    /** Chaque minute, thread principal : temps passé, profondeur, biomes, nuits blanches, temps immobile. */
    private void chaqueMinute() {
        int heureParis = Instant.now().atZone(Instantanes.PARIS).getHour();
        for (Player p : Bukkit.getOnlinePlayers()) {
            noterSkin(p); // un /skin set en cours de partie est vu dans la minute
            try {
                UUID id = p.getUniqueId();
                if (Espaces.of(p) != Espace.SURVIE) {
                    derniersReleves.remove(id);
                    continue;
                }
                Location l = p.getLocation();
                World w = l.getWorld();
                switch (w.getEnvironment()) {
                    case NETHER -> Compteurs.ajouter(id, "survie.temps-nether", 60);
                    case THE_END -> Compteurs.ajouter(id, "survie.temps-end", 60);
                    default -> {
                        Location spawn = w.getSpawnLocation();
                        long dist = Math.round(Math.hypot(l.getX() - spawn.getX(), l.getZ() - spawn.getZ()));
                        Compteurs.max(id, "survie.distance-max-spawn", dist);
                    }
                }
                Compteurs.min(id, "survie.y-min", l.getBlockY());
                Compteurs.max(id, "survie.y-max", l.getBlockY());
                try {
                    Compteurs.ensemble(id, "survie.biomes", w.getBiome(l.getBlockX(), l.getBlockY(), l.getBlockZ())
                            .getKey().toString());
                } catch (Throwable t) {
                    // biome sans clé
                }
                if (heureParis < 6) {
                    Compteurs.ajouter(id, "survie.temps-nuit-reelle", 60);
                }
                Map<String, Long> v = compteurs.valeurs(id);
                long messages = v.getOrDefault("chat.messages", 0L) + v.getOrDefault("chat.global", 0L);
                long[] avant = derniersReleves.get(id);
                long[] maintenant = {l.getBlockX(), l.getBlockY(), l.getBlockZ(), messages, w.getName().hashCode()};
                if (avant != null && java.util.Arrays.equals(avant, maintenant)) {
                    Compteurs.ajouter(id, "survie.immobile", 60);
                }
                derniersReleves.put(id, maintenant);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.FINE, "[Stats] relevé de " + p.getName(), t);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Instantanés (20 h, Paris)
    // ════════════════════════════════════════════════════════════

    private void verifierInstantane() {
        long maintenant = System.currentTimeMillis();
        if (instantaneEnCours || !instantanes.manque(maintenant)) {
            return;
        }
        LocalDate d = Instantanes.creneau(maintenant);
        // levé AVANT de lancer : le fil des stats peut finir (et le baisser) avant que cette méthode ne rende la main
        instantaneEnCours = true;
        CompletableFuture<Tout> tous;
        try {
            tous = prendreTout();
        } catch (RuntimeException e) {
            instantaneEnCours = false;
            avert("instantané du " + d + " non pris : " + e.getMessage());
            return;
        }
        tous.thenAccept(tout -> executer(() -> {
            try {
                JsonObject o = new JsonObject();
                o.addProperty("date", d.toString());
                o.addProperty("t", tout.t());
                o.add("joueurs", tout.joueurs());
                instantanes.ecrire(d, o);
                dernierInstantane = tout.t();
                int purges = instantanes.purger(maintenant, joursInstantanes);
                plugin.getLogger().info("[Stats] Instantané du " + d + " écrit (" + fr.leqg.core.TextUtil.count(
                        tout.joueurs().size(), "joueur", "joueurs") + (purges > 0 ? ", " + fr.leqg.core.TextUtil.count(
                        purges, "ancien effacé", "anciens effacés") : "") + ").");
            } catch (IOException | RuntimeException e) {
                avert("instantané du " + d + " non écrit : " + e.getMessage());
            } finally {
                instantaneEnCours = false;
            }
        })).exceptionally(t -> {
            instantaneEnCours = false;
            return null;
        });
    }

    /** Les stats de tous les joueurs connus, à l'instant {@code t}. */
    public record Tout(long t, JsonObject joueurs) {
    }

    /**
     * Les stats de tous les joueurs connus (THREAD PRINCIPAL pour lancer) : photo des joueurs en ligne, un par tick,
     * puis le reste (fichiers) sur le fil des stats.
     */
    public CompletableFuture<Tout> prendreTout() {
        CompletableFuture<Tout> fin = new CompletableFuture<>();
        List<Player> enLigne = new ArrayList<>(Bukkit.getOnlinePlayers());
        Map<UUID, Map<String, Long>> photos = new LinkedHashMap<>();
        Map<UUID, String> noms = new HashMap<>();
        for (Player p : enLigne) {
            noms.put(p.getUniqueId(), p.getName());
        }
        Runnable suite = () -> executer(() -> {
            try {
                long t = System.currentTimeMillis();
                JsonObject joueurs = new JsonObject();
                for (UUID id : joueursConnus()) {
                    Map<String, Long> vanilla = photos.containsKey(id) ? photos.get(id) : lireFichierStats(id);
                    JsonObject b = bilan(id, vanilla);
                    if (b.getAsJsonObject("survie").isEmpty() && b.getAsJsonObject("leqg").isEmpty()
                            && b.getAsJsonObject("minijeux").isEmpty()) {
                        continue;
                    }
                    String nom = noms.get(id);
                    if (nom == null) {
                        nom = compteurs.pseudoDe(id);
                    }
                    if (nom == null) {
                        try {
                            nom = Bukkit.getOfflinePlayer(id).getName(); // cache des joueurs, sans requête vers Mojang
                        } catch (Throwable ex) {
                            nom = null;
                        }
                    }
                    b.addProperty("pseudo", nom == null ? "" : nom);
                    b.remove("textes");
                    joueurs.add(id.toString(), b);
                }
                fin.complete(new Tout(t, joueurs));
            } catch (Throwable e) {
                fin.completeExceptionally(e);
            }
        });
        if (enLigne.isEmpty()) {
            suite.run();
            return fin;
        }
        // un joueur par tick : la photo d'un joueur coûte quelques millisecondes
        int[] i = {0};
        BukkitTask[] tache = new BukkitTask[1];
        tache[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            try {
                if (i[0] < enLigne.size()) {
                    Player p = enLigne.get(i[0]++);
                    if (p.isOnline()) {
                        photos.put(p.getUniqueId(), photo(p));
                    }
                    return;
                }
            } catch (Throwable t) {
                plugin.getLogger().log(Level.FINE, "[Stats] photo", t);
                return;
            }
            tache[0].cancel();
            suite.run();
        }, 1L, 1L);
        return fin;
    }

    /** Pseudo connu d'un joueur (compteurs, puis Bukkit). THREAD PRINCIPAL pour Bukkit. */
    public @Nullable String pseudo(UUID id) {
        String n = compteurs.pseudoDe(id);
        if (n != null) {
            return n;
        }
        OfflinePlayer o = Bukkit.getOfflinePlayer(id);
        return o.getName();
    }
}
