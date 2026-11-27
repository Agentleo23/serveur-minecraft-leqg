package fr.leqg.social.voice;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Qui parle en ce moment ? Horodatage du dernier paquet micro (non vide) de chaque joueur.
 *
 * <p>THREAD-SAFE : écrit par le thread réseau du vocal, lu par le module de chat (indicateur des admins
 * en écoute) et par le thread principal.</p>
 */
public final class SpeakerTracker {

    private final Map<UUID, Long> lastPacket = new ConcurrentHashMap<>();

    /** Un paquet micro non vide vient d'arriver. */
    public void spoke(UUID player, long nowMillis) {
        lastPacket.put(player, nowMillis);
    }

    /** Fin de parole (paquet vide, mute, déconnexion). */
    public void stopped(UUID player) {
        lastPacket.remove(player);
    }

    /** Joueurs ayant parlé dans les {@code windowMs} dernières millisecondes. */
    public Set<UUID> current(long nowMillis, long windowMs) {
        if (lastPacket.isEmpty()) {
            return Set.of();
        }
        Set<UUID> out = new HashSet<>();
        for (Map.Entry<UUID, Long> e : lastPacket.entrySet()) {
            if (nowMillis - e.getValue() <= windowMs) {
                out.add(e.getKey());
            }
        }
        return out.isEmpty() ? Set.of() : Set.copyOf(out);
    }

    /** Oublie les entrées plus vieilles que {@code maxAgeMs} (évite toute croissance sans fin). */
    public void prune(long nowMillis, long maxAgeMs) {
        lastPacket.entrySet().removeIf(e -> nowMillis - e.getValue() > maxAgeMs);
    }

    public int size() {
        return lastPacket.size();
    }

    public void clear() {
        lastPacket.clear();
    }
}
