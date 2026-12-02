package fr.leqg.social.voice.svc;

import fr.leqg.core.TextUtil;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.ServerPlayer;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.GroupEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoderMode;
import de.maxhenkel.voicechat.api.packets.EntitySoundPacket;
import de.maxhenkel.voicechat.api.packets.MicrophonePacket;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;
import fr.leqg.social.voice.RadioClips;
import fr.leqg.social.voice.RadioEffect;
import fr.leqg.social.voice.TransmissionTracker;
import fr.leqg.social.voice.VoiceBackend;
import fr.leqg.social.voice.VoiceConfig;
import fr.leqg.social.voice.VoiceContext;
import fr.leqg.social.voice.VoiceRouter;
import fr.leqg.social.voice.VoiceSnapshot;
import fr.leqg.social.voice.VolumeIcons;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Le cœur de l'intégration Simple Voice Chat : routage de chaque paquet micro (mute, écoute admin, radio),
 * effet talkie-walkie et envoi en paquets STATIQUES.
 *
 * <h2>Pourquoi des paquets statiques envoyés un par un ({@code sendStaticSoundPacketTo}) ?</h2>
 * <p>D'après le code de SVC 2.6.27, un {@code StaticAudioChannel} et {@code sendStaticSoundPacketTo} finissent
 * dans la même méthode d'envoi ; mais le canal de l'API garde une liste de destinataires MUTABLE (partagée,
 * à vider / remplir à chaque paquet) et appelle {@code Bukkit.getPlayer} pour chacun. Ici les destinataires
 * changent à chaque paquet (ils bougent, allument leur poste...) : on construit donc UN paquet par émetteur
 * (même identifiant de canal stable, même numéro de séquence) et on l'envoie directement à chaque connexion.
 * Aucun état partagé, aucun verrou côté SVC, et le contrôle total des numéros de séquence (fin de
 * transmission comprise). Le canal est distinct du canal de proximité de l'émetteur, pour que le client ne
 * mélange jamais les deux flux.</p>
 *
 * <h2>Fils d'exécution</h2>
 * <ul>
 *   <li>{@link #onMicrophone} tourne sur le thread réseau de SVC, qui achemine la voix de TOUT le serveur :
 *       il n'y fait que du rapide (routage sur l'instantané, relais brut de l'écoute, mise en file) ;</li>
 *   <li>le fil unique « LEQG-radio » décode, applique l'effet, ré-encode et envoie les trames radio, dans
 *       l'ordre (mesuré : ~1 ms par trame à chaud, mais 10 à 50 ms pendant les ~100 premières trames à froid —
 *       d'où ce fil séparé et un préchauffage au démarrage du serveur vocal) ;</li>
 *   <li>{@link #tick}, {@link #playerQuit}, {@link #linkInfo} sont appelés par le thread principal.</li>
 * </ul>
 *
 * <h2>Sons du talkie-walkie (début et fin)</h2>
 * <p>Chez ceux qui écoutent, sur le canal radio de l'émetteur, avec les numéros de séquence qui suivent : le son de
 * début ({@link RadioClips#opening} : un vrai déclic de talkie-walkie depuis la 2.2.1, ou l'ancien grésillement s'il
 * est remis) juste AVANT la première trame de voix d'une transmission, et le son de fin ({@link RadioClips#closing})
 * juste APRÈS la dernière, avant le paquet vide de fin de flux. Ses trames sont encodées sur le fil « LEQG-radio »,
 * dans l'ordre. La fin va aux auditeurs de la dernière trame de voix (donc jamais à qui entend déjà l'émetteur de
 * vive voix : « ignorer-si-proche ») qui écoutent encore ce canal.</p>
 */
final class SvcVoiceBackend implements VoiceBackend {

    /**
     * Catégories de volume (un curseur chacune dans le menu du mod). Limites de SVC 2.6.27 : identifiant
     * [a-z_] de 16 caractères au plus, NOM de 16 caractères au plus (sinon le paquet n'est jamais envoyé).
     */
    static final String CATEGORY_RADIO = "leqg_radio";
    static final String CATEGORY_SPY = "leqg_ecoute";
    static final String CATEGORY_RADIO_NAME = "Talkie-walkie";
    static final String CATEGORY_SPY_NAME = "Écoute admin";

    private static final long CODEC_IDLE_MS = 60_000;
    /** File du fil radio : ~4 s de parole pour un émetteur ; au-delà on jette les trames les plus anciennes. */
    private static final int QUEUE_CAPACITY = 200;
    private static final int WARMUP_FRAMES = 500;

    /**
     * Fil unique « LEQG-radio » : effet + envoi des trames radio, dans l'ordre exact d'arrivée (un seul fil
     * = l'ordre des numéros de séquence est respecté). Démon : n'empêche jamais l'arrêt de la JVM.
     */
    private final ThreadPoolExecutor worker;

    private final VoiceContext ctx;
    private final String version;
    private volatile boolean registered;
    private volatile boolean initialized;
    private volatile boolean running;
    private volatile VoicechatServerApi api;
    private volatile double voiceDistance = -1;
    private volatile double whisperDistance = -1;
    private final Map<UUID, RadioCodec> codecs = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> spyChannels = new ConcurrentHashMap<>();
    /** Canaux « au-delà » (un par mort du Loup-Garou qui parle), distincts de sa proximité et de l'écoute. */
    private final Map<UUID, UUID> ghostChannels = new ConcurrentHashMap<>();
    /** Auditeurs de la dernière trame radio de chaque émetteur (ceux qui reçoivent le son de fin). */
    private final Map<UUID, List<UUID>> lastReceivers = new ConcurrentHashMap<>();
    /** Canaux de /leqg voix test (un par admin qui teste), distincts de sa radio. */
    private final Map<UUID, RadioCodec> testCodecs = new ConcurrentHashMap<>();
    private final AtomicInteger effectVersion = new AtomicInteger();
    private long lastCleanup;
    private long lastGroupCheck;

    SvcVoiceBackend(VoiceContext ctx, String version) {
        this.ctx = ctx;
        this.version = version;
        this.worker = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUE_CAPACITY),
                runnable -> {
                    Thread t = new Thread(runnable, "LEQG-radio");
                    t.setDaemon(true);
                    return t;
                }, (task, executor) -> {
                    if (!executor.isShutdown()) {
                        executor.getQueue().poll(); // trop de retard : on sacrifie la trame la plus ancienne
                        executor.getQueue().offer(task);
                        ctx.stats().radioDropped.increment();
                    }
                });
    }

    void markRegistered() {
        registered = true;
    }

    // ════════════════════════════════════════════════════════════
    //  Événements Simple Voice Chat
    // ════════════════════════════════════════════════════════════

    void onInitialize(VoicechatApi voicechatApi) {
        initialized = true;
        ctx.logger().info("Simple Voice Chat a chargé l'extension « " + LeqgVoicechatPlugin.ID + " ».");
    }

    void onServerStarted(VoicechatServerStartedEvent event) {
        VoicechatServerApi a = event.getVoicechat();
        api = a;
        refreshDistances(a);
        try {
            a.registerVolumeCategory(a.volumeCategoryBuilder().setId(CATEGORY_RADIO).setName(CATEGORY_RADIO_NAME)
                    .setDescription("Les voix qui arrivent par ton talkie-walkie LEQG").setIcon(VolumeIcons.radio()).build());
            a.registerVolumeCategory(a.volumeCategoryBuilder().setId(CATEGORY_SPY).setName(CATEGORY_SPY_NAME)
                    .setDescription("Ce que les admins entendent en mode écoute (modération)").setIcon(VolumeIcons.spy()).build());
        } catch (RuntimeException e) {
            ctx.problem("categories", "Catégories de volume non enregistrées : " + e);
        }
        running = true;
        submit(() -> warmUp(a));
        ctx.logger().info(String.format(Locale.ROOT, "Serveur vocal prêt : talkie-walkie, écoute admin et mute vocal"
                + " opérationnels (voix %.0f blocs, chuchotement %.0f blocs).", voiceDistance, whisperDistance));
    }

    void onServerStopped(VoicechatServerStoppedEvent event) {
        running = false;
        closeAllCodecs();
    }

    void onPlayerDisconnected(PlayerDisconnectedEvent event) {
        UUID id = event.getPlayerUuid();
        if (id == null) {
            return;
        }
        endTransmission(id);
        closeCodec(id);
        ctx.speakers().stopped(id);
    }

    /**
     * Un joueur rejoint ou crée un groupe du vocal : refusé à un participant du Loup-Garou (§ 7.4). Les événements de
     * groupe de SVC 2.6.27 sont annulables ; au cas où l'un ne le serait pas, {@link #tick} sort aussi le joueur du
     * groupe.
     */
    void onGroup(GroupEvent event) {
        if (!ctx.isActive()) {
            return;
        }
        try {
            VoicechatConnection c = event.getConnection();
            ServerPlayer p = c == null ? null : c.getPlayer();
            if (p == null) {
                return;
            }
            VoiceSnapshot.PlayerVoiceState st = ctx.snapshot().get(p.getUuid());
            if (st != null && st.gameLocked()) {
                event.cancel();
                ctx.stats().groupsRefused.increment();
                ctx.post(new VoiceContext.GroupRefused(p.getUuid()));
            }
        } catch (Throwable t) {
            ctx.problem("groupe", "Contrôle d'un groupe vocal en erreur : " + t);
        }
    }

    /** Thread réseau de SVC : un paquet micro vient d'arriver. */
    void onMicrophone(MicrophonePacketEvent event) {
        if (!ctx.isActive()) {
            return; // module arrêté : SVC fait son routage normal, nous ne touchons à rien
        }
        try {
            handleMicrophone(event);
        } catch (Throwable t) {
            ctx.stats().error(t.getClass().getSimpleName() + ": " + t.getMessage(), System.currentTimeMillis());
            ctx.problem("micro", "Traitement d'un paquet micro en erreur : " + t);
        }
    }

    private void handleMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection senderConnection = event.getSenderConnection();
        ServerPlayer senderPlayer = senderConnection == null ? null : senderConnection.getPlayer();
        if (senderPlayer == null) {
            return;
        }
        UUID sender = senderPlayer.getUuid();
        long now = System.currentTimeMillis();
        ctx.stats().micPackets.increment();

        // a. émetteur muet : annulé, et rien d'autre (ni proximité, ni radio, ni écoute)
        if (ctx.mutes().isMuted(sender)) {
            event.cancel();
            ctx.stats().mutedPackets.increment();
            ctx.speakers().stopped(sender);
            endTransmission(sender);
            if (ctx.rateLimit("muet:" + sender, now, VoiceContext.MUTED_REMINDER_MS)) {
                ctx.post(new VoiceContext.MutedNotice(sender));
            }
            return;
        }

        MicrophonePacket packet = event.getPacket();
        byte[] data = packet.getOpusEncodedData();
        boolean endOfStream = data == null || data.length == 0;
        // d. qui parle en ce moment
        if (endOfStream) {
            ctx.speakers().stopped(sender);
        } else {
            ctx.speakers().spoke(sender, now);
        }

        VoicechatServerApi a = api != null ? api : event.getVoicechat();
        VoiceConfig cfg = ctx.config();
        SvcLinks links = new SvcLinks(a, sender, senderConnection);
        VoiceRouter.Route route = VoiceRouter.route(sender, false, packet.isWhispering(), ctx.snapshot(), links,
                ctx.spy(), cfg.routerSettings(distanceOr(voiceDistance, 48), distanceOr(whisperDistance, 24)));

        // a bis. mort du Loup-Garou : les vivants ne l'entendent plus, les autres morts le reçoivent tel quel
        if (route.cancel()) {
            event.cancel();
            ctx.stats().ghostPackets.increment();
            endTransmission(sender);
            if (!route.ghostReceivers().isEmpty()) {
                StaticSoundPacket ghost = packet.staticSoundPacketBuilder()
                        .channelId(ghostChannels.computeIfAbsent(sender, id -> RadioCodec.channelFor("leqg-lg-morts:", id)))
                        .build();
                for (UUID r : route.ghostReceivers()) {
                    if (send(a, links.connection(r), ghost)) {
                        ctx.stats().ghostPacketsSent.increment();
                    }
                }
            }
            // un parti (/lg quitter) : ceux qui ne jouent pas l'entendent de près, comme d'habitude
            if (!route.nearReceivers().isEmpty()) {
                EntitySoundPacket pres = packet.entitySoundPacketBuilder()
                        .channelId(sender)
                        .entityUuid(sender)
                        .whispering(packet.isWhispering())
                        .distance((float) (packet.isWhispering() ? distanceOr(whisperDistance, 24) : distanceOr(voiceDistance, 48)))
                        .build();
                for (UUID r : route.nearReceivers()) {
                    VoicechatConnection c = links.connection(r);
                    if (c != null) {
                        try {
                            a.sendEntitySoundPacketTo(c, pres);
                        } catch (RuntimeException e) {
                            ctx.stats().error("envoi : " + e, System.currentTimeMillis());
                        }
                    }
                }
            }
        }

        // b. écoute admin : le paquet brut (aucun calcul), sur un canal statique propre à l'émetteur
        if (!route.spyReceivers().isEmpty()) {
            StaticSoundPacket spyPacket = packet.staticSoundPacketBuilder()
                    .channelId(spyChannels.computeIfAbsent(sender, id -> RadioCodec.channelFor("leqg-ecoute:", id)))
                    .category(CATEGORY_SPY)
                    .build();
            for (UUID admin : route.spyReceivers()) {
                if (send(a, links.connection(admin), spyPacket)) {
                    ctx.stats().spyPacketsSent.increment();
                }
            }
        }

        // c. radio
        if (route.cancel()) {
            return;
        }
        if (route.isTransmitting()) {
            radio(a, sender, data, endOfStream, route, cfg, links, now);
        } else {
            endTransmission(sender); // il a lâché / éteint son poste en parlant
        }
    }

    private void radio(VoicechatServerApi a, UUID sender, byte[] data, boolean endOfStream,
                       VoiceRouter.Route route, VoiceConfig cfg, SvcLinks links, long now) {
        int frequency = route.radioFrequency();
        List<UUID> receivers = route.radioReceivers();
        if (endOfStream) {
            endTransmission(sender); // le client signale la fin de sa phrase : bip de fermeture tout de suite
            return;
        }
        TransmissionTracker.Update update = ctx.transmissions().onPacket(sender, frequency, receivers, now);
        if (update.previous() != null) { // changement de fréquence en pleine phrase
            finish(a, update.previous());
        }
        if (update.started()) {
            ctx.stats().transmissions.increment();
            ctx.debug(() -> "Transmission radio de " + sender + " sur le canal " + frequency + " (" + TextUtil.count(receivers.size(), "auditeur", "auditeurs") + ")");
        }
        if (update.started() || !update.newReceivers().isEmpty()) {
            ctx.post(new VoiceContext.OpenBeep(sender, frequency, update.newReceivers(), update.started()));
        }
        lastReceivers.put(sender, receivers);
        if (receivers.isEmpty()) {
            return; // personne à l'écoute : aucun calcul
        }
        RadioCodec codec = codecs.computeIfAbsent(sender, RadioCodec::new);
        codec.touch();
        // Tout ce qui dépend de l'ordre est fixé ICI, sur le thread de SVC : numéros de séquence et destinataires.
        List<VoicechatConnection> targets = new ArrayList<>(receivers.size());
        for (UUID r : receivers) {
            VoicechatConnection c = links.connection(r);
            if (c != null) {
                targets.add(c);
            }
        }
        RadioClips.Cue opening = update.started() && !targets.isEmpty() ? RadioClips.opening(cfg) : RadioClips.Cue.NONE;
        if (!opening.isEmpty()) {
            // le son de début : ses numéros de séquence passent avant ceux de la première trame de voix
            long first = codec.reserveSequences(opening.frames());
            long seed = ThreadLocalRandom.current().nextLong();
            List<VoicechatConnection> to = List.copyOf(targets);
            submit(() -> sendStatic(a, sender, codec, opening.render().apply(seed), first, to));
        }
        long sequence = codec.nextSequence();
        byte[] opus = data.clone();
        boolean effect = cfg.effectEnabled();
        RadioEffect.Settings settings = cfg.effect();
        int version = effectVersion.get();
        // Le décodage + effet + ré-encodage (~1 ms, bien plus à froid) part sur le fil « LEQG-radio » :
        // le thread de SVC, qui achemine la voix de TOUT le monde, n'attend jamais l'effet radio.
        submit(() -> transcodeAndSend(a, sender, codec, opus, effect, settings, version, sequence, targets));
    }

    /** Fil « LEQG-radio » : effet talkie-walkie puis envoi aux auditeurs, dans l'ordre d'arrivée. */
    private void transcodeAndSend(VoicechatServerApi a, UUID sender, RadioCodec codec, byte[] opus, boolean effect,
                                  RadioEffect.Settings settings, int version, long sequence, List<VoicechatConnection> targets) {
        byte[] out = opus;
        if (effect) {
            long t0 = System.nanoTime();
            try {
                byte[] processed = codec.transcode(a, opus, settings, version);
                if (processed != null) {
                    out = processed;
                    ctx.stats().radioFrames.increment();
                    ctx.stats().recordDsp(System.nanoTime() - t0);
                }
            } catch (RuntimeException e) {
                // mieux vaut la voix sans effet que pas de voix du tout
                ctx.stats().error("effet radio : " + e, System.currentTimeMillis());
                ctx.problem("effet", "Effet radio en erreur (voix envoyée sans effet) : " + e);
            }
        }
        StaticSoundPacket radioPacket = a.createPacket().staticSoundPacketBuilder()
                .channelId(codec.channelId())
                .sender(sender)
                .opusEncodedData(out)
                .sequenceNumber(sequence)
                .category(CATEGORY_RADIO)
                .build();
        for (VoicechatConnection c : targets) {
            if (send(a, c, radioPacket)) {
                ctx.stats().radioPacketsSent.increment();
            }
        }
    }

    /** Confie une tâche au fil radio (file bornée : si elle déborde, on jette la trame la plus ANCIENNE). */
    private void submit(Runnable task) {
        try {
            worker.execute(task);
        } catch (RejectedExecutionException e) {
            // fil arrêté (extinction du serveur) : rien à faire
        }
    }

    /**
     * Chauffe le compilateur JIT sur toute la chaîne radio (Opus Java + effet) dès le démarrage du serveur
     * vocal : sans cela, les ~100 premières trames de la première transmission coûtent 10 à 50 ms chacune.
     */
    private void warmUp(VoicechatServerApi a) {
        long t0 = System.nanoTime();
        OpusEncoder encoder = null;
        OpusDecoder decoder = null;
        try {
            encoder = a.createEncoder(OpusEncoderMode.VOIP);
            decoder = a.createDecoder();
            RadioEffect fx = new RadioEffect(ctx.config().effect(), 7);
            short[] pcm = new short[RadioCodec.FRAME];
            for (int f = 0; f < WARMUP_FRAMES && running; f++) {
                for (int i = 0; i < pcm.length; i++) {
                    double t = (f * pcm.length + i) / 48000.0;
                    pcm[i] = (short) (5000 * Math.sin(2 * Math.PI * 220 * t) + 2500 * Math.sin(2 * Math.PI * 1300 * t));
                }
                short[] decoded = decoder.decode(encoder.encode(pcm));
                fx.process(decoded);
                encoder.encode(decoded);
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            ctx.debug(() -> "Chaîne radio préchauffée en " + ms + " ms");
        } catch (RuntimeException e) {
            ctx.problem("prechauffage", "Préchauffage de la chaîne radio en erreur : " + e);
        } finally {
            if (encoder != null) {
                encoder.close();
            }
            if (decoder != null) {
                decoder.close();
            }
        }
    }

    /**
     * Stats du QG : un message radio de plus, sa durée et sa fréquence (jamais ce qui est dit). Pas pendant une partie
     * de Loup-Garou : la fréquence de la meute ne doit rien trahir.
     */
    private static void compterTransmission(TransmissionTracker.Ended ended) {
        try {
            fr.leqg.LeqgPlugin pl = fr.leqg.LeqgPlugin.get();
            if (pl != null && pl.calqueJeu().statut(ended.sender()) != fr.leqg.social.CalqueJeu.Statut.AUCUN) {
                return;
            }
            fr.leqg.core.stats.Compteurs.ajouter(ended.sender(), "radio.transmissions", 1);
            fr.leqg.core.stats.Compteurs.ajouter(ended.sender(), "radio.secondes", Math.round(ended.durationMs() / 1000.0));
            fr.leqg.core.stats.Compteurs.ajouter(ended.sender(), "radio.frequence." + ended.frequency(), 1);
        } catch (Throwable t) {
            // une stat ne doit jamais gêner la radio
        }
    }

    /** Termine la transmission en cours de {@code sender} (s'il y en a une). Tout thread. */
    private void endTransmission(UUID sender) {
        TransmissionTracker.Ended ended = ctx.transmissions().end(sender);
        if (ended != null) {
            finish(api, ended);
        }
    }

    /**
     * Fin de transmission : son de fin chez les auditeurs de la dernière trame, puis paquet vide de fin de flux (le
     * client vide sa mémoire tampon) chez tous ceux qui l'ont entendue ; clic de fin pour l'émetteur, et bips de
     * fermeture s'ils sont remis.
     */
    private void finish(VoicechatServerApi a, TransmissionTracker.Ended ended) {
        compterTransmission(ended);
        RadioCodec codec = codecs.get(ended.sender());
        List<UUID> last = lastReceivers.remove(ended.sender());
        if (a != null && codec != null && !ended.receivers().isEmpty()) {
            VoiceConfig cfg = ctx.config();
            RadioClips.Cue closing = RadioClips.closing(cfg);
            List<UUID> tail = closing.isEmpty() ? List.of() : stillListening(last, ended.frequency());
            int frames = tail.isEmpty() ? 0 : closing.frames();
            long firstNoise = codec.reserveSequences(frames);
            long sequence = codec.nextSequence();
            List<UUID> receivers = List.copyOf(ended.receivers());
            long seed = ThreadLocalRandom.current().nextLong();
            // par le fil radio : le son de fin et la fin de flux partent forcément APRÈS les dernières trames
            submit(() -> {
                if (frames > 0) {
                    List<VoicechatConnection> to = new ArrayList<>(tail.size());
                    for (UUID r : tail) {
                        VoicechatConnection c = a.getConnectionOf(r);
                        if (c != null) {
                            to.add(c);
                        }
                    }
                    sendStatic(a, ended.sender(), codec, closing.render().apply(seed), firstNoise, to);
                }
                StaticSoundPacket end = a.createPacket().staticSoundPacketBuilder()
                        .channelId(codec.channelId())
                        .sender(ended.sender())
                        .opusEncodedData(new byte[0])
                        .sequenceNumber(sequence)
                        .category(CATEGORY_RADIO)
                        .build();
                for (UUID r : receivers) {
                    send(a, a.getConnectionOf(r), end);
                }
            });
        }
        // toujours : le clic de fin de l'émetteur (bouton relâché), même si personne ne l'écoutait
        ctx.post(new VoiceContext.CloseBeep(ended.sender(), ended.frequency(), ended.receivers(), true));
    }

    /** Ceux de {@code receivers} qui écoutent encore {@code frequency} (instantané courant). */
    private List<UUID> stillListening(List<UUID> receivers, int frequency) {
        if (receivers == null || receivers.isEmpty()) {
            return List.of();
        }
        var snapshot = ctx.snapshot();
        List<UUID> out = new ArrayList<>(receivers.size());
        for (UUID r : receivers) {
            var s = snapshot.get(r);
            if (s != null && s.listening().contains(frequency)) {
                out.add(r);
            }
        }
        return out;
    }

    /**
     * Fil « LEQG-radio » : encode et envoie les trames d'un son de la radio (début, fin) sur le canal de
     * {@code codec}, numéros de séquence {@code firstSequence}, {@code firstSequence + 1}… (réservés dans l'ordre par
     * l'appelant).
     */
    private void sendStatic(VoicechatServerApi a, UUID sender, RadioCodec codec, short[][] frames, long firstSequence,
                            List<VoicechatConnection> targets) {
        if (targets.isEmpty()) {
            return;
        }
        for (int i = 0; i < frames.length; i++) {
            byte[] opus;
            try {
                opus = codec.encodeStatic(a, frames[i]);
            } catch (RuntimeException e) {
                ctx.stats().error("son de la radio : " + e, System.currentTimeMillis());
                ctx.problem("sons-radio", "Son de début ou de fin de la radio en erreur : " + e);
                return;
            }
            if (opus == null) {
                return;
            }
            StaticSoundPacket packet = a.createPacket().staticSoundPacketBuilder()
                    .channelId(codec.channelId())
                    .sender(sender)
                    .opusEncodedData(opus)
                    .sequenceNumber(firstSequence + i)
                    .category(CATEGORY_RADIO)
                    .build();
            for (VoicechatConnection c : targets) {
                if (send(a, c, packet)) {
                    ctx.stats().staticPacketsSent.increment();
                }
            }
        }
    }

    private boolean send(VoicechatServerApi a, VoicechatConnection connection, StaticSoundPacket packet) {
        if (a == null || connection == null) {
            return false;
        }
        try {
            a.sendStaticSoundPacketTo(connection, packet);
            return true;
        } catch (RuntimeException e) {
            ctx.stats().error("envoi : " + e, System.currentTimeMillis());
            ctx.problem("envoi", "Envoi d'un paquet vocal en erreur : " + e);
            return false;
        }
    }

    private static double distanceOr(double value, double fallback) {
        return value > 0 ? value : fallback;
    }

    private void refreshDistances(VoicechatServerApi a) {
        try {
            voiceDistance = a.getVoiceChatDistance();
            whisperDistance = a.getServerConfig().getDouble("whisper_distance", voiceDistance / 2);
        } catch (RuntimeException e) {
            ctx.problem("distances", "Distances vocales illisibles : " + e);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  VoiceBackend (thread principal)
    // ════════════════════════════════════════════════════════════

    @Override
    public boolean isRegistered() {
        return registered;
    }

    @Override
    public boolean isInitialized() {
        return initialized;
    }

    @Override
    public boolean isServerRunning() {
        return running && api != null;
    }

    @Override
    public String svcVersion() {
        return version;
    }

    @Override
    public double voiceDistance() {
        return voiceDistance;
    }

    @Override
    public double whisperDistance() {
        return whisperDistance;
    }

    @Override
    public LinkInfo linkInfo(UUID player) {
        VoicechatServerApi a = api;
        if (a == null || !running) {
            return LinkInfo.UNKNOWN;
        }
        VoicechatConnection c = a.getConnectionOf(player);
        if (c == null) {
            return LinkInfo.UNKNOWN;
        }
        Group g = c.getGroup();
        return new LinkInfo(true, c.isInstalled(), c.isConnected(), c.isDisabled(), g == null ? null : g.getName());
    }

    @Override
    public void tick(long nowMillis) {
        // fin des transmissions silencieuses (relâchement du push-to-talk)
        for (TransmissionTracker.Ended ended : ctx.transmissions().expire(nowMillis, ctx.config().endOfTransmissionMs())) {
            finish(api, ended);
        }
        // Loup-Garou : un participant déjà dans un groupe (avant le lancement, ou événement non annulé) en sort
        VoicechatServerApi a = api;
        if (a != null && running && nowMillis - lastGroupCheck > 1_000) {
            lastGroupCheck = nowMillis;
            for (VoiceSnapshot.PlayerVoiceState st : ctx.snapshot().all()) {
                if (!st.gameLocked()) {
                    continue;
                }
                VoicechatConnection c = a.getConnectionOf(st.id());
                if (c != null && c.isInGroup()) {
                    c.setGroup(null);
                    ctx.stats().groupsRefused.increment();
                    ctx.post(new VoiceContext.GroupRefused(st.id()));
                }
            }
        }
        if (nowMillis - lastCleanup > 5_000) {
            lastCleanup = nowMillis;
            codecs.entrySet().removeIf(e -> {
                if (e.getValue().idleMillis(nowMillis) > CODEC_IDLE_MS && !ctx.transmissions().isActive(e.getKey())) {
                    e.getValue().close();
                    return true;
                }
                return false;
            });
        }
    }

    @Override
    public void playerQuit(UUID player) {
        endTransmission(player);
        closeCodec(player);
        spyChannels.remove(player);
        ghostChannels.remove(player);
        lastReceivers.remove(player);
        RadioCodec test = testCodecs.remove(player);
        if (test != null) {
            test.close();
        }
    }

    @Override
    public boolean testCue(UUID player, boolean opening) {
        VoicechatServerApi a = api;
        RadioClips.Cue cue = opening ? RadioClips.opening(ctx.config()) : RadioClips.closing(ctx.config());
        if (a == null || !running || cue.isEmpty()) {
            return false;
        }
        VoicechatConnection c = a.getConnectionOf(player);
        if (c == null || !c.isConnected()) {
            return false;
        }
        RadioCodec codec = testCodecs.computeIfAbsent(player, id -> new RadioCodec(id, "leqg-radio-test:"));
        long seed = ThreadLocalRandom.current().nextLong();
        long first = codec.reserveSequences(cue.frames());
        long endSequence = codec.nextSequence();
        submit(() -> {
            sendStatic(a, player, codec, cue.render().apply(seed), first, List.of(c));
            send(a, c, a.createPacket().staticSoundPacketBuilder().channelId(codec.channelId()).sender(player)
                    .opusEncodedData(new byte[0]).sequenceNumber(endSequence).category(CATEGORY_RADIO).build());
        });
        return true;
    }

    @Override
    public void configChanged() {
        effectVersion.incrementAndGet(); // chaque codec recrée son effet au prochain paquet
        VoicechatServerApi a = api;
        if (a != null) {
            refreshDistances(a);
        }
    }

    @Override
    public int activeCodecs() {
        return codecs.size();
    }

    @Override
    public void shutdown() {
        running = false;
        worker.shutdownNow();
        try {
            worker.awaitTermination(500, TimeUnit.MILLISECONDS); // une trame en cours au plus (~1 ms)
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        closeAllCodecs();
        spyChannels.clear();
        lastReceivers.clear();
        testCodecs.values().forEach(RadioCodec::close);
        testCodecs.clear();
    }


    private void closeCodec(UUID player) {
        RadioCodec c = codecs.remove(player);
        if (c != null) {
            c.close();
        }
    }

    private void closeAllCodecs() {
        Collection<RadioCodec> all = List.copyOf(codecs.values());
        codecs.clear();
        all.forEach(RadioCodec::close);
    }
}
