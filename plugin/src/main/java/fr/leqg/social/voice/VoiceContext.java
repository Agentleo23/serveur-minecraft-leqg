package fr.leqg.social.voice;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.MuteService;
import fr.leqg.core.SpyService;

import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * État d'exécution partagé entre le thread principal (module) et le thread réseau de Simple Voice Chat
 * (extension). Tout ici est THREAD-SAFE : champs volatils vers des objets immuables, structures
 * concurrentes, file d'événements vers le thread principal.
 */
public final class VoiceContext {

    /** Action à faire sur le thread principal, postée depuis le thread du vocal. */
    public sealed interface Event permits OpenBeep, CloseBeep, MutedNotice, GroupRefused {
    }

    /** Début de réception : bip d'ouverture pour {@code receivers}, clic pour l'émetteur si {@code senderClick}. */
    public record OpenBeep(UUID sender, int frequency, List<UUID> receivers, boolean senderClick) implements Event {
    }

    /**
     * Fin de transmission : bip de fermeture pour {@code receivers} (s'ils sont remis), clic de fin pour l'émetteur
     * (bouton relâché) si {@code senderClick}.
     */
    public record CloseBeep(UUID sender, int frequency, Set<UUID> receivers, boolean senderClick) implements Event {
    }

    /** Un joueur muet essaie de parler. */
    public record MutedNotice(UUID player) implements Event {
    }

    /** Un participant du Loup-Garou a voulu rejoindre ou créer un groupe du vocal (refusé). */
    public record GroupRefused(UUID player) implements Event {
    }

    /** Intervalle minimal entre deux rappels « tu es muet » pour un même joueur. */
    public static final long MUTED_REMINDER_MS = 20_000;

    private static final int MAX_QUEUED_EVENTS = 4096;

    private final LeqgPlugin plugin;
    private volatile VoiceConfig config = VoiceConfig.defaults();
    private volatile VoiceSnapshot snapshot = VoiceSnapshot.EMPTY;
    private volatile boolean active;
    private final SpeakerTracker speakers = new SpeakerTracker();
    private final TransmissionTracker transmissions = new TransmissionTracker();
    private final VoiceStats stats = new VoiceStats();
    private final Queue<Event> events = new ConcurrentLinkedQueue<>();
    private final AtomicInteger queued = new AtomicInteger();
    private final Map<String, Long> rateLimits = new ConcurrentHashMap<>();

    public VoiceContext(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    public LeqgPlugin plugin() {
        return plugin;
    }

    public VoiceConfig config() {
        return config;
    }

    void setConfig(VoiceConfig config) {
        this.config = config;
    }

    public VoiceSnapshot snapshot() {
        return snapshot;
    }

    void setSnapshot(VoiceSnapshot snapshot) {
        this.snapshot = snapshot;
    }

    /** false avant enable() et après disable() : le thread du vocal ne doit alors plus rien faire. */
    public boolean isActive() {
        return active;
    }

    void setActive(boolean active) {
        this.active = active;
    }

    public SpeakerTracker speakers() {
        return speakers;
    }

    public TransmissionTracker transmissions() {
        return transmissions;
    }

    public VoiceStats stats() {
        return stats;
    }

    public SpyService spy() {
        return plugin.spy();
    }

    public MuteService mutes() {
        return plugin.mutes();
    }

    public Logger logger() {
        return plugin.getLogger();
    }

    /** Poste une action pour le thread principal (ignorée si le module est arrêté ou la file pleine). */
    public void post(Event event) {
        if (!active || event == null) {
            return;
        }
        if (queued.incrementAndGet() > MAX_QUEUED_EVENTS) {
            queued.decrementAndGet();
            return; // le thread principal est bloqué : on préfère perdre un bip que la mémoire
        }
        events.add(event);
    }

    /** Prochaine action en attente (thread principal), ou null. */
    Event poll() {
        Event e = events.poll();
        if (e != null) {
            queued.decrementAndGet();
        }
        return e;
    }

    void clearEvents() {
        events.clear();
        queued.set(0);
    }

    /** @return true au plus une fois par {@code intervalMs} pour cette clé */
    public boolean rateLimit(String key, long nowMillis, long intervalMs) {
        Long last = rateLimits.get(key);
        if (last != null && nowMillis - last < intervalMs) {
            return false;
        }
        rateLimits.put(key, nowMillis);
        return true;
    }

    /** Anomalie signalée au plus une fois par minute et par clé (console + /leqg diag). */
    public void problem(String key, String text) {
        if (rateLimit("probleme:" + key, System.currentTimeMillis(), 60_000)) {
            plugin.debug().problem("voice", text);
        }
    }

    /** Journal détaillé (/leqg debug voice on), construit seulement si actif. */
    public void debug(Supplier<String> message) {
        plugin.debug().log("voice", message);
    }

    void forget(UUID player) {
        String suffix = ":" + player;
        rateLimits.keySet().removeIf(k -> k.endsWith(suffix));
    }
}
