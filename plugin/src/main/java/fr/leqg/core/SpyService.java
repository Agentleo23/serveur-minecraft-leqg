package fr.leqg.core;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mode "écoute" des admins (/ecoute) : entendre tout le vocal ET lire tout le chat de proximité.
 *
 * <p>THREAD-SAFE : lu depuis le thread réseau de Simple Voice Chat. Non persistant (redémarrage = désactivé).</p>
 */
public final class SpyService {

    public enum Mode { OFF, ALL, TARGET }

    /** État d'écoute d'un admin. {@code target} n'est utilisé qu'en mode TARGET. */
    public record SpyState(Mode mode, UUID target) {
        public static final SpyState OFF = new SpyState(Mode.OFF, null);
    }

    private final Map<UUID, SpyState> states = new ConcurrentHashMap<>();

    /** Écoute de tout le serveur. */
    public void listenAll(UUID admin) {
        states.put(admin, new SpyState(Mode.ALL, null));
    }

    /** Écoute d'un seul joueur. */
    public void listenTarget(UUID admin, UUID target) {
        states.put(admin, new SpyState(Mode.TARGET, target));
    }

    public void off(UUID admin) {
        states.remove(admin);
    }

    public SpyState get(UUID admin) {
        return states.getOrDefault(admin, SpyState.OFF);
    }

    public boolean isSpying(UUID admin) {
        return get(admin).mode() != Mode.OFF;
    }

    /** L'admin doit-il recevoir ce que dit {@code speaker} ? (jamais lui-même) */
    public boolean shouldHear(UUID admin, UUID speaker) {
        if (admin.equals(speaker)) {
            return false;
        }
        SpyState s = get(admin);
        return switch (s.mode()) {
            case OFF -> false;
            case ALL -> true;
            case TARGET -> speaker.equals(s.target());
        };
    }

    /** Liste instantanée des admins en écoute. */
    public List<UUID> spies() {
        return List.copyOf(states.keySet());
    }
}
