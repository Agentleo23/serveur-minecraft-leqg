package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.BrumeService;
import fr.leqg.core.ChunkKey;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Module;
import fr.leqg.core.Msg;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Module "brume" : fait respecter la Brume dans le monde (SPEC §6).
 *
 * <ul>
 *   <li>{@link GuardListener} : personne (hors bypass) n'entre dans un chunk verrouillé — marche, saut, chute,
 *       élytres, véhicules, perles, chorus, portails, connexion, réapparition, vérification périodique ;</li>
 *   <li>{@link ProtectionListener} : rien ne se casse / pose / coule / brûle / explose à travers la frontière ;</li>
 *   <li>{@link MistRenderer} : mur de particules près de chaque joueur + message d'approche ;</li>
 *   <li>{@link UnlockEffects} : annonce, sons et éclat de lumière quand un chunk est libéré ;</li>
 *   <li>{@link BrumeMap} (/brume) et {@link LueurCommand} (/lueur) : dépenser les Lueurs ;</li>
 *   <li>{@link NetherGate} : Nether fermé avant le chapitre 4, bordure du Nether ensuite ;</li>
 *   <li>{@link BrumeAdmin} : /leqg brume ….</li>
 * </ul>
 */
public final class BrumeModule implements Module {

    /**
     * Réponse aux joueurs (/lueur, /brume, carte) entre « /leqg reset confirmer » et le redémarrage : la Brume n'est
     * pas dissipée, elle est suspendue (la nouvelle partie la remettra partout sauf au départ).
     */
    static final String SUSPENDED = "<#B8BCC8>🌫 La Brume est suspendue :</#B8BCC8> <gray>la partie vient d'être remise"
            + " à zéro. <white>Attends le redémarrage du serveur</white> : une toute nouvelle aventure commence bientôt !";

    private final LeqgPlugin plugin;

    private BrumeConfig cfg;
    private Territory territory;
    private final Cooldowns cooldowns = new Cooldowns();
    private final LogThrottle logThrottle = new LogThrottle();
    private BiomeLookup biomes;
    private SafeSpots safeSpots;
    private GuardListener guard;
    private ProtectionListener protection;
    private MistRenderer mist;
    private UnlockEffects effects;
    private BrumeMap map;
    private LueurCommand lueurCommand;
    private NetherGate nether;
    private final Listener quitListener = new QuitListener();

    private final List<Listener> listeners = new ArrayList<>();
    private final List<BukkitTask> tasks = new ArrayList<>();
    /** Données persistantes lues avant enable() (section modules.brume de data.yml). */
    private ConfigurationSection pendingData;
    /** Dernier état connu de la Brume (pour détecter /leqg brume off, la victoire, etc.). */
    private boolean lastActive;
    private boolean warnedEmpty;

    public BrumeModule(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "brume";
    }

    // ════════════════════════════════════════════════════════════
    //  Cycle de vie
    // ════════════════════════════════════════════════════════════

    @Override
    public void load(ConfigurationSection data) {
        this.pendingData = data;
    }

    @Override
    public void enable() {
        this.cfg = BrumeConfig.load(plugin.loadModuleConfig("brume.yml"), plugin.getLogger());
        this.territory = new Territory(plugin);
        this.biomes = new BiomeLookup();
        this.safeSpots = new SafeSpots(plugin, territory);
        this.guard = new GuardListener(this);
        this.protection = new ProtectionListener(this);
        this.mist = new MistRenderer(this);
        this.effects = new UnlockEffects(this);
        this.map = new BrumeMap(this);
        this.nether = new NetherGate(this);
        if (pendingData != null) {
            nether.load(pendingData);
        }
        nether.adoptLeftoverBorder(); // après une remise à zéro : la bordure de l'ancienne partie devient la nôtre
        nether.reloadNarration();

        PluginManager pm = plugin.getServer().getPluginManager();
        for (Listener l : List.of(guard, protection, effects, map, nether, quitListener)) {
            pm.registerEvents(l, plugin);
            listeners.add(l);
        }

        this.lueurCommand = new LueurCommand(this);
        plugin.registerCommand("brume", "Carte de la Brume : voir et libérer des chunks", List.of("carte"),
                new BrumeCommand(this));
        plugin.registerCommand("lueur", "Dépenser une Lueur pour libérer le chunk de Brume devant toi", List.of(),
                lueurCommand);
        BrumeAdmin.register(this);

        startTasks();
        lastActive = territory.active();
        nether.sync(-1);
        checkEmptyTerritory();
    }

    @Override
    public void disable() {
        stopTasks();
        if (nether != null) {
            nether.cancelPending();
        }
        if (map != null) {
            map.closeAll();
        }
        if (lueurCommand != null) {
            lueurCommand.clearAll();
        }
        if (effects != null) {
            effects.stopAll();
        }
        for (Listener l : listeners) {
            HandlerList.unregisterAll(l);
        }
        listeners.clear();
        cooldowns.clearAll();
        logThrottle.clear();
    }

    @Override
    public void reload() {
        this.cfg = BrumeConfig.load(plugin.loadModuleConfig("brume.yml"), plugin.getLogger());
        territory.refreshWorld();
        biomes.clear();
        stopTasks();
        startTasks();
        nether.reloadNarration();
        nether.sync(-1);
    }

    @Override
    public void save(ConfigurationSection data) {
        if (nether != null) {
            nether.save(data);
        }
    }

    private void startTasks() {
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, this::safeTick, cfg.checkTicks, cfg.checkTicks));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, mist, cfg.particleInterval, cfg.particleInterval));
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, map::refreshAll, 40L, 40L));
    }

    private void stopTasks() {
        for (BukkitTask t : tasks) {
            t.cancel();
        }
        tasks.clear();
    }

    /** Tâche périodique : vérification de sécurité + détection des changements d'état de la Brume. */
    private void safeTick() {
        try {
            boolean active = territory.active();
            if (active != lastActive) {
                lastActive = active;
                onBrumeStateChanged();
            }
            guard.periodicCheck();
        } catch (Throwable t) {
            plugin.debug().problem(id(), "Erreur dans la vérification périodique de la frontière", t);
        }
    }

    /** Appelé quand la Brume passe d'active à inactive (ou l'inverse) : Nether, carte… */
    void onBrumeStateChanged() {
        nether.sync(-1);
        map.refreshAll(); // (partie remise à zéro : les cartes ouvertes se ferment)
        checkEmptyTerritory();
    }

    private void checkEmptyTerritory() {
        BrumeService b = plugin.brume();
        if (b.isEnabled() && b.unlockedCount() == 0) {
            if (!warnedEmpty) {
                plugin.getLogger().warning("[brume] La Brume est active mais AUCUN chunk n'est libéré : par sécurité, "
                        + "elle n'est pas appliquée tant que le Sanctuaire n'a pas libéré sa zone de départ "
                        + "(ou /leqg brume liberer).");
                warnedEmpty = true;
            }
        } else {
            warnedEmpty = false;
        }
    }

    @Override
    public void diagnose(Diagnostics d) {
        if (cfg == null || territory == null || nether == null) {
            d.error("Module non initialisé");
            return;
        }
        BrumeService b = plugin.brume();
        if (!b.isEnabled()) {
            d.info(plugin.state().isVictory() ? "Brume dissipée (victoire) : plus aucune restriction"
                    : plugin.state().isResetPending() ? "Brume suspendue jusqu'au redémarrage (partie remise à zéro)"
                    : "Brume désactivée par un admin : /leqg brume on pour la remettre");
        } else if (b.unlockedCount() == 0) {
            d.error("La Brume est active mais aucun chunk n'est libéré : elle n'est pas appliquée (/leqg brume liberer)");
        } else {
            int frontier = 0;
            java.util.Set<Long> seen = new java.util.HashSet<>();
            for (long key : b.unlockedView()) {
                int x = ChunkKey.x(key);
                int z = ChunkKey.z(key);
                for (int[] n : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    long k = ChunkKey.of(x + n[0], z + n[1]);
                    if (!b.isUnlocked(x + n[0], z + n[1]) && seen.add(k)) {
                        frontier++;
                    }
                }
            }
            d.ok("Brume active : " + fr.leqg.progression.TextUtil.count(b.unlockedCount(), "chunk libéré", "chunks libérés") + ", "
                    + fr.leqg.progression.TextUtil.count(frontier, "chunk libérable", "chunks libérables") + " en bordure");
        }
        World n = NetherGate.nether();
        if (n == null) {
            d.warn("Monde du Nether introuvable (allow-nether désactivé ?) : le chapitre 4 ne pourra pas s'y dérouler");
        } else if (plugin.state().isResetPending()) {
            d.info("Nether " + nether.describe() + " (bordure gardée telle quelle jusqu'au redémarrage)");
        } else if (nether.isLocked()) {
            d.info("Nether scellé jusqu'au chapitre " + cfg.netherChapter + " (allumage des portails bloqué)");
        } else if (!b.isEnabled()) {
            d.info("Nether ouvert sans bordure (Brume dissipée) — bordure actuelle " + Math.round(n.getWorldBorder().getSize()) + " blocs");
        } else {
            d.ok("Nether ouvert — bordure actuelle " + Math.round(n.getWorldBorder().getSize()) + " blocs (taille prévue "
                    + Math.round(nether.size()) + ")" + (nether.fortress() != null ? ", forteresse incluse" : ""));
        }
        boolean tasksOk = tasks.size() >= 3 && tasks.stream().noneMatch(BukkitTask::isCancelled);
        d.check(tasksOk, "Tâches actives : surveillance de la frontière (toutes les " + cfg.checkTicks
                        + " ticks), mur de particules, cartes ouvertes",
                "Une tâche de la Brume est arrêtée : redémarrer le serveur");
    }

    // ════════════════════════════════════════════════════════════
    //  API publique (autres modules)
    // ════════════════════════════════════════════════════════════

    /** Ouvre la carte de la Brume (menu) pour ce joueur. Appelé aussi depuis le menu du Cœur. */
    public void openMap(Player player) {
        if (map == null || player == null) {
            return;
        }
        if (plugin.state().isResetPending()) {
            plugin.msg().send(player, SUSPENDED); // la carte de l'ancienne partie n'a plus de sens
            return;
        }
        map.open(player);
    }

    /** true si les portails du Nether peuvent s'allumer (chapitre suffisant ou Brume dissipée). */
    public boolean isNetherOpen() {
        return nether != null && !nether.isLocked();
    }

    /** Taille actuelle mémorisée de la bordure du Nether (0 si jamais ouverte). */
    public double netherBorderSize() {
        return nether == null ? 0 : nether.size();
    }

    /** Biome de surface d'un chunk de l'Overworld (calculé sans charger le chunk, mis en cache). */
    public @Nullable Biome biomeOf(int chunkX, int chunkZ) {
        World w = territory == null ? null : territory.overworld();
        return w == null ? null : biomes.biome(w, chunkX, chunkZ);
    }

    /** Nom (traduit par le client) du biome de surface d'un chunk. */
    public Component biomeName(int chunkX, int chunkZ) {
        Biome b = biomeOf(chunkX, chunkZ);
        return b == null ? Component.text("?") : BiomeLookup.name(b);
    }

    /** Direction d'un chunk vu depuis le Sanctuaire, avec article (« le nord-est », « l'ouest »...). */
    public String directionFromSanctuary(int chunkX, int chunkZ) {
        int[] c = sanctuaryChunk();
        String d = Compass.withArticle(chunkX - c[0], chunkZ - c[1]);
        return d == null ? "le cœur du Sanctuaire" : d;
    }

    /** Ramène un joueur en lieu sûr (dernière position libre connue, sinon le Sanctuaire). */
    public void rescue(Player player) {
        if (guard != null && player != null) {
            guard.rescue(player, "secours");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Outils internes partagés
    // ════════════════════════════════════════════════════════════

    LeqgPlugin plugin() {
        return plugin;
    }

    BrumeConfig cfg() {
        return cfg;
    }

    Territory territory() {
        return territory;
    }

    Cooldowns cooldowns() {
        return cooldowns;
    }

    BiomeLookup biomes() {
        return biomes;
    }

    SafeSpots safeSpots() {
        return safeSpots;
    }

    GuardListener guard() {
        return guard;
    }

    BrumeMap map() {
        return map;
    }

    NetherGate nether() {
        return nether;
    }

    LueurCommand lueurCommand() {
        return lueurCommand;
    }

    boolean bypass(Player p) {
        return plugin.bypass().isBypassing(p);
    }

    /** Chunk du Sanctuaire (ou du spawn du monde s'il n'est pas construit). */
    int[] sanctuaryChunk() {
        if (plugin.sanctuary().isBuilt()) {
            return new int[]{plugin.sanctuary().centerChunkX(), plugin.sanctuary().centerChunkZ()};
        }
        World w = territory.overworld();
        if (w == null) {
            return new int[]{0, 0};
        }
        return new int[]{w.getSpawnLocation().getBlockX() >> 4, w.getSpawnLocation().getBlockZ() >> 4};
    }

    /** Résolveurs communs à tous les messages : {@code <lueurs>}, {@code <chapitre>} (chapitre d'ouverture du Nether). */
    TagResolver[] common(TagResolver... extra) {
        TagResolver[] out = Arrays.copyOf(extra, extra.length + 2);
        out[extra.length] = Msg.p("lueurs", plugin.state().getLueurs());
        out[extra.length + 1] = Msg.p("chapitre", cfg.netherChapter);
        return out;
    }

    /** Message de brume.yml dans le chat (avec préfixe LEQG). */
    void chat(CommandSender to, String key, TagResolver... resolvers) {
        String text = cfg.message(key);
        if (!text.isEmpty()) {
            plugin.msg().send(to, text, common(resolvers));
        }
    }

    /** Message de brume.yml dans le chat, au plus une fois par {@code cooldownMs} pour ce joueur. */
    void chatThrottled(Player to, String key, long cooldownMs, TagResolver... resolvers) {
        if (cooldowns.ready(to.getUniqueId(), "chat:" + key, System.currentTimeMillis(), cooldownMs)) {
            chat(to, key, resolvers);
        }
    }

    /** Message de brume.yml en barre d'action, au plus une fois par {@code cooldownMs}. */
    void actionBar(Player to, String key, long cooldownMs, TagResolver... resolvers) {
        long now = System.currentTimeMillis();
        if (cooldownMs > 0 && !cooldowns.ready(to.getUniqueId(), "ab:" + key, now, cooldownMs)) {
            return;
        }
        String text = cfg.message(key);
        if (!text.isEmpty()) {
            plugin.msg().actionBar(to, text, common(resolvers));
        }
    }

    /** Joue un son configuré pour ce seul joueur. */
    void play(Player to, BrumeConfig.SoundSpec s) {
        if (s != null && s.volume() > 0) {
            to.playSound(s.sound(Sound.Source.AMBIENT), Sound.Emitter.self());
        }
    }

    /** Joue un son vanilla (clé "minecraft:...") pour ce seul joueur. */
    void play(Player to, String key, float volume, float pitch) {
        to.playSound(Sound.sound(Key.key(key), Sound.Source.MASTER, volume, pitch), Sound.Emitter.self());
    }

    /**
     * Message selon le résultat d'une tentative de libération (carte, /lueur), et la raison d'un refus dans
     * le journal de débogage.
     *
     * @param source d'où vient la tentative (« carte », « /lueur »…)
     */
    void sendUnlockResult(Player p, int cx, int cz, String source, BrumeService.UnlockResult result) {
        debug(() -> p.getName() + " (" + source + ") : libération du chunk " + cx + ", " + cz + " → " + switch (result) {
            case OK -> "libéré (1 Lueur dépensée, il en reste " + plugin.state().getLueurs() + ")";
            case ALREADY_UNLOCKED -> "refusée : ce chunk est déjà libre";
            case NOT_ADJACENT -> "refusée : il ne touche pas (N/S/E/O) un chunk libéré";
            case NOT_ENOUGH_LUEURS -> plugin.state().isResetPending()
                    ? "refusée : partie remise à zéro, progression figée jusqu'au redémarrage"
                    : "refusée : pas assez de Lueurs (" + plugin.state().getLueurs() + " en réserve, il en faut "
                    + BrumeService.LUEUR_COST_PER_CHUNK + ")";
            case BRUME_DISABLED -> plugin.state().isResetPending()
                    ? "refusée : Brume suspendue (remise à zéro en attente du redémarrage)"
                    : "refusée : la Brume est dissipée (plus rien à libérer)";
            case WRONG_WORLD -> "refusée : la Brume ne couvre que l'Overworld";
        });
        if (result == BrumeService.UnlockResult.BRUME_DISABLED && plugin.state().isResetPending()) {
            plugin.msg().send(p, SUSPENDED);
            play(p, "minecraft:entity.villager.no", 0.6f, 1.1f);
            return;
        }
        String key = switch (result) {
            case OK -> "resultat-ok";
            case ALREADY_UNLOCKED -> "resultat-deja-libre";
            case NOT_ADJACENT -> "resultat-pas-adjacent";
            case NOT_ENOUGH_LUEURS -> "resultat-pas-assez";
            case BRUME_DISABLED -> "resultat-brume-dissipee";
            case WRONG_WORLD -> "resultat-mauvais-monde";
        };
        chat(p, key);
        if (result != BrumeService.UnlockResult.OK) {
            play(p, "minecraft:entity.villager.no", 0.6f, 1.1f);
        }
    }

    /** Rafraîchit le HUD du module progression (s'il est actif). */
    void refreshHud() {
        if (!plugin.isModuleActive("progression") || plugin.progression() == null) {
            return;
        }
        try {
            plugin.progression().refreshHud();
        } catch (Throwable t) {
            plugin.getLogger().log(Level.FINE, "[brume] refreshHud a échoué", t);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Journal de débogage (/leqg debug brume on)
    // ════════════════════════════════════════════════════════════

    /** true si le journal détaillé du module est actif (test très bon marché). */
    boolean debugging() {
        return plugin.debug().isEnabled("brume");
    }

    /** Ligne du journal détaillé : le texte n'est construit que si le débogage est actif. */
    void debug(Supplier<String> message) {
        plugin.debug().log("brume", message);
    }

    /**
     * Comme {@link #debug}, mais au plus une ligne par {@code everyMs} pour ce joueur (null = le monde) et cette
     * clé : un joueur qui pousse contre la Brume est refusé à chaque déplacement.
     */
    void debugThrottled(@Nullable UUID who, String key, long everyMs, Supplier<String> message) {
        if (!debugging()) {
            return;
        }
        int skipped = logThrottle.pass((who == null ? "*" : who.toString()) + ":" + key, System.currentTimeMillis(), everyMs);
        if (skipped < 0) {
            return;
        }
        plugin.debug().log("brume", skipped == 0 ? message
                : () -> message.get() + " (+" + skipped + " fois depuis la ligne précédente)");
    }

    /** Mode de jeu en français, pour le journal. */
    static String mode(Player p) {
        return switch (p.getGameMode()) {
            case SURVIVAL -> "survie";
            case ADVENTURE -> "aventure";
            case CREATIVE -> "créatif";
            case SPECTATOR -> "spectateur";
        };
    }

    /** « x, y, z (chunk cx, cz, Brume|libre) » (+ le monde s'il ne s'agit pas de l'Overworld). */
    String at(@Nullable Location l) {
        if (l == null || l.getWorld() == null) {
            return "?";
        }
        int cx = BorderMath.cell(l.getX());
        int cz = BorderMath.cell(l.getZ());
        boolean ow = territory.isOverworld(l.getWorld());
        return String.format(Locale.ROOT, "%.1f, %.1f, %.1f (", l.getX(), l.getY(), l.getZ())
                + (ow ? "chunk " + cx + ", " + cz + (plugin.brume().isUnlocked(cx, cz) ? ", libre" : ", Brume")
                : l.getWorld().getName()) + ")";
    }

    /** Nettoyage par joueur à la déconnexion. */
    private final class QuitListener implements Listener {
        @EventHandler
        public void onQuit(PlayerQuitEvent e) {
            Player p = e.getPlayer();
            cooldowns.clear(p.getUniqueId());
            logThrottle.forget(p.getUniqueId().toString());
            guard.forget(p.getUniqueId());
            mist.forget(p.getUniqueId());
            lueurCommand.forget(p.getUniqueId());
            map.forget(p.getUniqueId());
        }
    }
}
