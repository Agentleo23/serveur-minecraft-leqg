package fr.leqg.social.voice;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Suit les transmissions radio en cours pour jouer les bips d'ouverture et de fermeture
 * (logique pure, testée unitairement).
 *
 * <p>Une transmission commence au premier paquet radio d'un émetteur et se termine quand il n'envoie
 * plus rien pendant {@code timeoutMs} (fin de « push-to-talk »), quand il change de fréquence, lâche
 * sa radio, ou quand un paquet vide (fin de flux) arrive.</p>
 *
 * <p>THREAD-SAFE (méthodes synchronisées) : alimenté par le thread réseau du vocal, purgé par le
 * thread principal.</p>
 */
public final class TransmissionTracker {

    /**
     * Ce qu'il faut faire après un paquet.
     *
     * @param started      nouvelle transmission (bip côté émetteur, remise à zéro des codecs)
     * @param newReceivers récepteurs qui commencent à l'entendre (bip d'ouverture pour eux)
     * @param previous     transmission précédente terminée par un changement de fréquence (ou null)
     */
    public record Update(boolean started, List<UUID> newReceivers, Ended previous) {
    }

    /**
     * Transmission terminée.
     *
     * @param sender     émetteur
     * @param frequency  fréquence
     * @param receivers  tous ceux qui l'ont entendue (bip de fermeture)
     * @param durationMs durée
     */
    public record Ended(UUID sender, int frequency, Set<UUID> receivers, long durationMs) {
    }

    private static final class Tx {
        final int frequency;
        final long startedAt;
        long lastPacketAt;
        final Set<UUID> receivers = new LinkedHashSet<>();

        Tx(int frequency, long now) {
            this.frequency = frequency;
            this.startedAt = now;
            this.lastPacketAt = now;
        }

        Ended end(UUID sender) {
            return new Ended(sender, frequency, Set.copyOf(receivers), Math.max(0, lastPacketAt - startedAt));
        }
    }

    private final Map<UUID, Tx> active = new HashMap<>();

    /** Un paquet radio de {@code sender} sur {@code frequency} part vers {@code receivers}. */
    public synchronized Update onPacket(UUID sender, int frequency, Collection<UUID> receivers, long now) {
        Ended previous = null;
        Tx tx = active.get(sender);
        if (tx != null && tx.frequency != frequency) {
            previous = tx.end(sender);
            tx = null;
        }
        boolean started = false;
        if (tx == null) {
            tx = new Tx(frequency, now);
            active.put(sender, tx);
            started = true;
        }
        tx.lastPacketAt = Math.max(tx.lastPacketAt, now);
        List<UUID> fresh = List.of();
        for (UUID r : receivers) {
            if (tx.receivers.add(r)) {
                if (fresh.isEmpty()) {
                    fresh = new ArrayList<>(2);
                }
                fresh.add(r);
            }
        }
        return new Update(started, fresh.isEmpty() ? List.of() : List.copyOf(fresh), previous);
    }

    /** Fin explicite (paquet vide, radio lâchée, déconnexion). @return la transmission terminée, ou null */
    public synchronized Ended end(UUID sender) {
        Tx tx = active.remove(sender);
        return tx == null ? null : tx.end(sender);
    }

    /** Termine les transmissions silencieuses depuis plus de {@code timeoutMs}. */
    public synchronized List<Ended> expire(long now, long timeoutMs) {
        if (active.isEmpty()) {
            return List.of();
        }
        List<Ended> out = null;
        Iterator<Map.Entry<UUID, Tx>> it = active.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Tx> e = it.next();
            if (now - e.getValue().lastPacketAt > timeoutMs) {
                if (out == null) {
                    out = new ArrayList<>(2);
                }
                out.add(e.getValue().end(e.getKey()));
                it.remove();
            }
        }
        return out == null ? List.of() : out;
    }

    public synchronized boolean isActive(UUID sender) {
        return active.containsKey(sender);
    }

    /** Copie : émetteur → fréquence, pour /leqg voix info. */
    public synchronized Map<UUID, Integer> activeFrequencies() {
        Map<UUID, Integer> out = new HashMap<>();
        active.forEach((k, v) -> out.put(k, v.frequency));
        return out;
    }

    /** Nombre d'auditeurs de la transmission en cours de {@code sender} (0 si aucune). */
    public synchronized int receiverCount(UUID sender) {
        Tx tx = active.get(sender);
        return tx == null ? 0 : tx.receivers.size();
    }

    public synchronized void clear() {
        active.clear();
    }
}
