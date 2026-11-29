package fr.leqg.social.voice.svc;

import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoderMode;
import fr.leqg.social.voice.RadioEffect;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Chaîne radio d'UN émetteur : décodeur Opus → {@link RadioEffect} → encodeur Opus, plus son canal
 * statique (identifiant stable) et son numéro de séquence. Les sons de début et de fin de la radio
 * ({@link fr.leqg.social.voice.RadioClips} : sons enregistrés, ou grésillement) passent par le même encodeur et le même
 * canal, juste avant la première trame de voix et juste après la dernière.
 *
 * <p>THREAD-SAFE : les codecs ont un état interne, toutes les opérations sont synchronisées sur
 * l'instance (le fil « LEQG-radio » transcode, le thread principal ferme les codecs inactifs).</p>
 */
final class RadioCodec {

    /** Taille d'une trame Simple Voice Chat : 20 ms à 48 kHz. */
    static final int FRAME = 960;
    /** Un silence plus long = nouvelle phrase : on repart d'un état propre. */
    private static final long GAP_RESET_MS = 250;

    private final UUID sender;
    private final UUID channelId;
    /**
     * Séquence du canal. Elle démarre à « maintenant / 20 ms » : même si ce codec est recréé (inactivité,
     * redémarrage), les numéros restent croissants pour le client, qui ignore les paquets « en retard ».
     */
    private final AtomicLong sequence = new AtomicLong(System.currentTimeMillis() / 20);

    private OpusDecoder decoder;
    private OpusEncoder encoder;
    private RadioEffect effect;
    private int effectVersion = Integer.MIN_VALUE;
    private long lastTranscodeAt;
    private volatile long lastUsedAt = System.currentTimeMillis();
    private boolean closed;

    RadioCodec(UUID sender) {
        this(sender, "leqg-radio:");
    }

    /** @param prefix préfixe du canal (« leqg-radio: » pour la radio, « leqg-radio-test: » pour /leqg voix test) */
    RadioCodec(UUID sender, String prefix) {
        this.sender = sender;
        this.channelId = channelFor(prefix, sender);
    }

    /** Identifiant de canal statique, stable pour un joueur (distinct de son canal de proximité). */
    static UUID channelFor(String prefix, UUID player) {
        return UUID.nameUUIDFromBytes((prefix + player).getBytes(StandardCharsets.UTF_8));
    }

    UUID channelId() {
        return channelId;
    }

    long nextSequence() {
        return sequence.getAndIncrement();
    }

    /** Réserve {@code count} numéros de séquence consécutifs (0 : aucun) et renvoie le premier. */
    long reserveSequences(int count) {
        return sequence.getAndAdd(Math.max(0, count));
    }

    long idleMillis(long now) {
        return now - lastUsedAt;
    }

    void touch() {
        lastUsedAt = System.currentTimeMillis();
    }

    /**
     * Applique l'effet radio à un paquet Opus.
     *
     * @return le paquet ré-encodé, ou null (codec fermé, trame vide)
     * @throws RuntimeException si le décodage / l'encodage échoue (les codecs sont alors réinitialisés)
     */
    synchronized byte[] transcode(VoicechatServerApi api, byte[] opus, RadioEffect.Settings settings, int version) {
        if (closed || opus == null || opus.length == 0) {
            return null;
        }
        long now = System.currentTimeMillis();
        lastUsedAt = now;
        try {
            if (decoder == null || decoder.isClosed()) {
                decoder = api.createDecoder();
            }
            if (encoder == null || encoder.isClosed()) {
                encoder = api.createEncoder(OpusEncoderMode.VOIP);
            }
            if (effect == null || effectVersion != version) {
                effect = new RadioEffect(settings, sender.getLeastSignificantBits() ^ sender.getMostSignificantBits());
                effectVersion = version;
            }
            if (now - lastTranscodeAt > GAP_RESET_MS) {
                decoder.resetState();
                encoder.resetState();
                effect.reset();
            }
            short[] pcm = decoder.decode(opus);
            if (pcm == null || pcm.length == 0) {
                return null;
            }
            if (pcm.length != FRAME) {
                pcm = Arrays.copyOf(pcm, FRAME);
            }
            effect.process(pcm);
            byte[] out = encoder.encode(pcm);
            lastTranscodeAt = now;
            return out == null || out.length == 0 ? null : out;
        } catch (RuntimeException e) {
            closeCodecs(); // repartira de zéro au prochain paquet
            throw e;
        }
    }

    /**
     * Encode une trame PCM d'un son de la radio (début ou fin) avec l'encodeur de ce canal (le même flux que la voix
     * qui suit ou qui précède). Après un silence, les états repartent de zéro, comme pour une nouvelle phrase.
     *
     * @return le paquet Opus, ou null (codec fermé, trame vide)
     * @throws RuntimeException si l'encodage échoue (les codecs sont alors réinitialisés)
     */
    synchronized byte[] encodeStatic(VoicechatServerApi api, short[] pcm) {
        if (closed || pcm == null || pcm.length == 0) {
            return null;
        }
        long now = System.currentTimeMillis();
        lastUsedAt = now;
        try {
            if (decoder == null || decoder.isClosed()) {
                decoder = api.createDecoder();
            }
            if (encoder == null || encoder.isClosed()) {
                encoder = api.createEncoder(OpusEncoderMode.VOIP);
            }
            if (now - lastTranscodeAt > GAP_RESET_MS) {
                decoder.resetState();
                encoder.resetState();
                if (effect != null) {
                    effect.reset();
                }
            }
            byte[] out = encoder.encode(pcm.length == FRAME ? pcm : Arrays.copyOf(pcm, FRAME));
            lastTranscodeAt = now;
            return out == null || out.length == 0 ? null : out;
        } catch (RuntimeException e) {
            closeCodecs();
            throw e;
        }
    }

    synchronized void close() {
        closed = true;
        closeCodecs();
    }

    private void closeCodecs() {
        try {
            if (decoder != null) {
                decoder.close();
            }
        } catch (RuntimeException ignored) {
            // déjà fermé
        }
        try {
            if (encoder != null) {
                encoder.close();
            }
        } catch (RuntimeException ignored) {
            // déjà fermé
        }
        decoder = null;
        encoder = null;
        lastTranscodeAt = 0;
    }
}
