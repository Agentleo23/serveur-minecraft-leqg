package fr.leqg.brume;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Délais anti-spam par joueur et par type de message/effet (thread principal uniquement).
 */
final class Cooldowns {

    private final Map<UUID, Map<String, Long>> last = new HashMap<>();

    /**
     * @return true (et mémorise l'instant) si au moins {@code cooldownMs} se sont écoulées depuis la
     * dernière fois pour ce joueur et cette clé.
     */
    boolean ready(UUID id, String key, long nowMs, long cooldownMs) {
        Map<String, Long> m = last.computeIfAbsent(id, k -> new HashMap<>());
        Long t = m.get(key);
        if (t != null && nowMs - t < cooldownMs) {
            return false;
        }
        m.put(key, nowMs);
        return true;
    }

    void clear(UUID id) {
        last.remove(id);
    }

    void clearAll() {
        last.clear();
    }
}
