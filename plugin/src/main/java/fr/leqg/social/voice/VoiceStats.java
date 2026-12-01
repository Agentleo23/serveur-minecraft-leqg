package fr.leqg.social.voice;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * Compteurs du vocal pour /leqg voix info et /leqg diag. THREAD-SAFE (incrémentés par le thread réseau).
 */
public final class VoiceStats {

    public final LongAdder micPackets = new LongAdder();
    public final LongAdder mutedPackets = new LongAdder();
    public final LongAdder spyPacketsSent = new LongAdder();
    public final LongAdder radioPacketsSent = new LongAdder();
    public final LongAdder radioFrames = new LongAdder();
    public final LongAdder transmissions = new LongAdder();
    public final LongAdder errors = new LongAdder();
    /** Trames radio jetées parce que le fil radio avait trop de retard. */
    public final LongAdder radioDropped = new LongAdder();
    /** Trames des sons de début et de fin de la radio (sons enregistrés ou grésillement) envoyées, tous auditeurs confondus. */
    public final LongAdder staticPacketsSent = new LongAdder();
    /** Loup-Garou : paquets de morts du jeu (annulés pour les vivants), relais vers les autres morts, groupes refusés. */
    public final LongAdder ghostPackets = new LongAdder();
    public final LongAdder ghostPacketsSent = new LongAdder();
    public final LongAdder groupsRefused = new LongAdder();

    private final LongAdder dspNanos = new LongAdder();
    private final AtomicLong dspMaxNanos = new AtomicLong();
    private volatile String lastError;
    private volatile long lastErrorAt;

    /** Durée d'un décodage + effet + ré-encodage. */
    public void recordDsp(long nanos) {
        dspNanos.add(nanos);
        dspMaxNanos.accumulateAndGet(nanos, Math::max);
    }

    /** Durée moyenne d'une trame radio (µs), 0 si aucune. */
    public double averageDspMicros() {
        long frames = radioFrames.sum();
        return frames == 0 ? 0 : dspNanos.sum() / 1000.0 / frames;
    }

    public double maxDspMicros() {
        return dspMaxNanos.get() / 1000.0;
    }

    public void error(String text, long nowMillis) {
        errors.increment();
        lastError = text;
        lastErrorAt = nowMillis;
    }

    public String lastError() {
        return lastError;
    }

    public long lastErrorAt() {
        return lastErrorAt;
    }
}
