package fr.leqg.social.voice;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.LongFunction;

/**
 * Les sons d'un vrai talkie-walkie (depuis la 2.2.1), chez ceux qui écoutent une transmission : un son de DÉBUT juste
 * avant la première trame de voix et un son de FIN juste après la dernière (à la place du grésillement calculé de la
 * 2.1.0, {@link RadioStatic}, gardé en secours).
 *
 * <p>Ce sont de vrais enregistrements (Freesound, licence CC0 : voir {@code sons/PROVENANCE.txt} dans le jar),
 * préparés par {@code tools/ressources/sons_radio.py} : mono 48 kHz 16 bits, bande 300–3 400 Hz de l'effet radio,
 * fondus, et un niveau tel que leur tranche de 100 ms la plus forte sonne comme une voix normale reçue par la radio
 * (« volume 1 »). Le plugin les multiplie par {@code radio.sons.volume} (0,18 par défaut : 15 dB plus bas qu'une
 * voix) et les découpe en trames de 20 ms. Deux styles : {@link Style#CLIC} (le déclic d'un talkie ELBEX : « tchk »
 * au début, « tchk… tchk » à la fin) et {@link Style#BIP} (un talkie Cobra : bip court au début, « bip-bip-bip » à
 * la fin).</p>
 *
 * <p>Logique pure (aucune dépendance au serveur), testée unitairement. Les fichiers sont lus une seule fois, au
 * premier usage ; un fichier illisible (jar abîmé) est signalé par {@link Library#problems()} et remplacé par le
 * grésillement calculé, au même niveau discret.</p>
 */
public final class RadioClips {

    /** Taille d'une trame Simple Voice Chat : 20 ms à 48 kHz. */
    public static final int FRAME = RadioStatic.FRAME;
    /** Durées maximales d'un son de début et de fin (ms) : la voix n'est retardée que de la durée du début. */
    public static final int MAX_START_MS = 250;
    public static final int MAX_END_MS = 400;
    /**
     * Volume du grésillement calculé qui a la même sonie (tranche de 100 ms la plus forte, pondération K) qu'un son
     * enregistré au volume 1 : sert au secours, quand un fichier manque (mesuré par RadioClipsTest).
     */
    public static final double STATIC_PER_CLIP_VOLUME = 0.68;
    /**
     * Volume par défaut (voix.yml) : 0,18, soit 15 dB plus bas qu'une voix normale reçue par la radio
     * (20 × log10 0,18 ≈ −14,9 dB) — discret mais net, et 6 dB (début) à 9 dB (fin) plus bas que le grésillement de
     * la 2.1.0.
     */
    public static final double DEFAULT_VOLUME = 0.18;

    /** Style d'un son (voix.yml : {@code clic}, {@code bip} ou {@code aucun}). */
    public enum Style {
        CLIC("clic"), BIP("bip"), NONE("aucun");

        private final String yaml;

        Style(String yaml) {
            this.yaml = yaml;
        }

        public String yaml() {
            return yaml;
        }

        /** @return le style, ou null s'il est inconnu */
        public static Style parse(String raw) {
            String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
            return switch (s) {
                case "clic", "click", "declic", "déclic" -> CLIC;
                case "bip", "beep", "roger" -> BIP;
                case "aucun", "rien", "none", "non", "false" -> NONE;
                default -> null;
            };
        }
    }

    /**
     * Réglages (voix.yml, {@code radio.sons}).
     *
     * @param enabled actif
     * @param start   style du son de début
     * @param end     style du son de fin
     * @param volume  0 (muet) à 1 (aussi fort qu'une voix normale reçue par la radio)
     */
    public record Settings(boolean enabled, Style start, Style end, double volume) {

        public static final Settings DEFAULT = new Settings(true, Style.CLIC, Style.CLIC, DEFAULT_VOLUME);
        public static final Settings OFF = new Settings(false, Style.NONE, Style.NONE, 0);

        public Settings {
            start = start == null ? Style.CLIC : start;
            end = end == null ? Style.CLIC : end;
            volume = Double.isFinite(volume) ? Math.max(0, Math.min(1, volume)) : 0;
        }

        /** Un son de début est à jouer. */
        public boolean opens() {
            return enabled && start != Style.NONE && volume > 0;
        }

        /** Un son de fin est à jouer. */
        public boolean closes() {
            return enabled && end != Style.NONE && volume > 0;
        }

        /** Écart avec une voix normale, en dB (négatif : plus bas). */
        public double decibels() {
            return volume > 0 ? 20 * Math.log10(volume) : Double.NEGATIVE_INFINITY;
        }
    }

    /**
     * Un son de début ou de fin prêt à partir : son nombre de trames (pour réserver ses numéros de séquence sur le
     * thread de Simple Voice Chat) et le calcul de ses trames (sur le fil radio).
     *
     * @param frames nombre de trames de 20 ms (0 : rien à envoyer)
     * @param render calcul des trames (la graine ne sert qu'au grésillement)
     * @param label  description courte (journal, tests)
     */
    public record Cue(int frames, LongFunction<short[][]> render, String label) {

        public static final Cue NONE = new Cue(0, seed -> new short[0][], "aucun");

        public boolean isEmpty() {
            return frames <= 0;
        }
    }

    private RadioClips() {
    }

    // ════════════════════════════════════════════════════════════
    //  Ce qu'il faut jouer (son enregistré, grésillement de secours, ou rien)
    // ════════════════════════════════════════════════════════════

    /** Son de début d'une transmission, d'après voix.yml. */
    public static Cue opening(VoiceConfig cfg) {
        return cue(cfg, true, Library.shared());
    }

    /** Son de fin d'une transmission, d'après voix.yml. */
    public static Cue closing(VoiceConfig cfg) {
        return cue(cfg, false, Library.shared());
    }

    /**
     * Règle : avec {@code radio.sons} actif, le son enregistré (ou, s'il est illisible, le grésillement calculé au
     * même niveau) ; sinon l'ancien grésillement s'il est remis ({@code radio.gresillement.actif}) ; sinon rien.
     */
    static Cue cue(VoiceConfig cfg, boolean opening, Library library) {
        Settings clips = cfg.radioClips();
        RadioStatic.Settings noise = cfg.radioStatic();
        RadioEffect.Settings band = cfg.effect();
        if (clips.enabled()) {
            if (!(opening ? clips.opens() : clips.closes())) {
                return Cue.NONE;
            }
            Style style = opening ? clips.start() : clips.end();
            short[] pcm = library.clip(style, opening);
            if (pcm != null) {
                short[][] frames = frames(pcm, clips.volume());
                return new Cue(frames.length, seed -> frames, style.yaml() + (opening ? " (début)" : " (fin)"));
            }
            // fichier illisible : le grésillement calculé, au même niveau discret
            RadioStatic.Settings fallback = new RadioStatic.Settings(true,
                    noise.openMs() > 0 ? noise.openMs() : RadioStatic.Settings.DEFAULT.openMs(),
                    noise.closeMs() > 0 ? noise.closeMs() : RadioStatic.Settings.DEFAULT.closeMs(),
                    clips.volume() * STATIC_PER_CLIP_VOLUME);
            return staticCue(fallback, band, opening, "grésillement de secours");
        }
        if (opening ? noise.opens() : noise.closes()) {
            return staticCue(noise, band, opening, "grésillement");
        }
        return Cue.NONE;
    }

    private static Cue staticCue(RadioStatic.Settings noise, RadioEffect.Settings band, boolean opening, String label) {
        int frames = RadioStatic.frames(opening ? noise.openMs() : noise.closeMs());
        return new Cue(frames, seed -> opening ? RadioStatic.opening(noise, band, seed) : RadioStatic.closing(noise, band, seed),
                label + (opening ? " (début)" : " (fin)"));
    }

    /**
     * Ce qui est joué, en français, pour /leqg voix info et /leqg diag : par exemple « « clic » au début (60 ms) et
     * « clic » à la fin (285 ms), volume 0.18 (15 dB plus bas qu'une voix normale) ».
     */
    public static String describe(VoiceConfig cfg) {
        return describe(cfg, Library.shared());
    }

    static String describe(VoiceConfig cfg, Library library) {
        Settings clips = cfg.radioClips();
        RadioStatic.Settings noise = cfg.radioStatic();
        if (clips.enabled()) {
            if (!clips.opens() && !clips.closes()) {
                return clips.volume() > 0 ? "aucun son de début ni de fin (radio.sons : aucun)" : "volume 0 : aucun son";
            }
            String start = clips.opens() ? part(clips.start(), true, library) + " au début" : "rien au début";
            String end = clips.closes() ? part(clips.end(), false, library) + " à la fin" : "rien à la fin";
            return start + " et " + end + ", volume " + VoiceConfig.fmt(clips.volume()) + " (" + level(clips.decibels()) + ")";
        }
        if (noise.opens() || noise.closes()) {
            return "ancien grésillement : « kshh » " + (noise.opens() ? noise.openMs() + " ms" : "aucun") + " au début, « kshhhh » "
                    + (noise.closes() ? noise.closeMs() + " ms" : "aucun") + " à la fin, volume " + VoiceConfig.fmt(noise.volume());
        }
        return "aucun (radio.sons et radio.gresillement désactivés)";
    }

    private static String part(Style style, boolean opening, Library library) {
        int ms = library.durationMs(style, opening);
        return ms > 0 ? "« " + style.yaml() + " » (" + ms + " ms)" : "« " + style.yaml() + " » (fichier illisible : grésillement de secours)";
    }

    private static String level(double db) {
        long below = Math.round(-db);
        return below <= 0 ? "aussi fort qu'une voix normale" : below + " dB plus bas qu'une voix normale";
    }

    /** Découpe en trames de 20 ms (la dernière finie par du silence), au volume demandé (0 à 1). */
    static short[][] frames(short[] pcm, double volume) {
        double v = Double.isFinite(volume) ? Math.max(0, Math.min(1, volume)) : 0;
        int count = (pcm.length + FRAME - 1) / FRAME;
        short[][] out = new short[count][FRAME];
        for (int i = 0; i < pcm.length; i++) {
            long s = Math.round(pcm[i] * v);
            out[i / FRAME][i % FRAME] = (short) Math.max(-32767, Math.min(32767, s));
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Les fichiers (sons/*.wav dans le jar)
    // ════════════════════════════════════════════════════════════

    /** Nom du fichier d'un son dans le jar. */
    static String resource(Style style, boolean opening) {
        return "sons/" + style.yaml() + (opening ? "-debut" : "-fin") + ".wav";
    }

    /** Les sons enregistrés, lus une fois. THREAD-SAFE (immuable après construction). */
    public static final class Library {

        private static volatile Library shared;

        private final Map<Style, short[]> starts = new EnumMap<>(Style.class);
        private final Map<Style, short[]> ends = new EnumMap<>(Style.class);
        private final List<String> problems;

        /** Lit les sons depuis le jar (ou les ressources de test). */
        public static Library shared() {
            Library l = shared;
            if (l == null) {
                synchronized (Library.class) {
                    l = shared;
                    if (l == null) {
                        l = load(RadioClips.class.getClassLoader());
                        shared = l;
                    }
                }
            }
            return l;
        }

        static Library load(ClassLoader loader) {
            return new Library(loader);
        }

        private Library(ClassLoader loader) {
            List<String> errors = new ArrayList<>();
            for (Style style : Style.values()) {
                if (style == Style.NONE) {
                    continue;
                }
                for (boolean opening : new boolean[]{true, false}) {
                    String name = resource(style, opening);
                    // lu en mémoire au démarrage (JarEnMemoire) : le jar a pu être remplacé depuis
                    byte[] kept = fr.leqg.core.JarEnMemoire.ressource(name);
                    try (InputStream in = kept != null || loader == null ? null : loader.getResourceAsStream(name)) {
                        byte[] bytes = kept != null ? kept : in == null ? null : in.readAllBytes();
                        if (bytes == null) {
                            errors.add(name + " absent du plugin");
                            continue;
                        }
                        short[] pcm = readWav(bytes);
                        int maxMs = opening ? MAX_START_MS : MAX_END_MS;
                        if (pcm.length > maxMs * (RadioEffect.SAMPLE_RATE / 1000)) {
                            errors.add(name + " dure plus de " + maxMs + " ms");
                            continue;
                        }
                        (opening ? starts : ends).put(style, pcm);
                    } catch (IOException | IllegalArgumentException e) {
                        errors.add(name + " illisible : " + e.getMessage());
                    }
                }
            }
            problems = List.copyOf(errors);
        }

        /** Échantillons du son (copie non nécessaire : jamais modifiés), ou null s'il est illisible. */
        short[] clip(Style style, boolean opening) {
            return style == null || style == Style.NONE ? null : (opening ? starts : ends).get(style);
        }

        /** Durée d'un son en millisecondes (0 s'il manque). */
        public int durationMs(Style style, boolean opening) {
            short[] pcm = clip(style, opening);
            return pcm == null ? 0 : pcm.length * 1000 / RadioEffect.SAMPLE_RATE;
        }

        /** Fichiers illisibles (vide : tout va bien), en français. */
        public List<String> problems() {
            return problems;
        }
    }

    /**
     * Lit un fichier WAV PCM 16 bits, mono, 48 kHz (en-tête RIFF/WAVE, morceaux « fmt » et « data », les autres
     * morceaux sont sautés). @throws IllegalArgumentException s'il n'a pas ce format
     */
    static short[] readWav(byte[] data) {
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (data.length < 12 || b.getInt(0) != 0x46464952 /* RIFF */ || b.getInt(8) != 0x45564157 /* WAVE */) {
            throw new IllegalArgumentException("ce n'est pas un fichier WAV");
        }
        int pos = 12;
        boolean format = false;
        while (pos + 8 <= data.length) {
            int id = b.getInt(pos);
            int size = b.getInt(pos + 4);
            int body = pos + 8;
            if (size < 0 || body + (long) size > data.length) {
                throw new IllegalArgumentException("fichier WAV tronqué");
            }
            if (id == 0x20746d66 /* "fmt " */) {
                if (size < 16) {
                    throw new IllegalArgumentException("en-tête « fmt » trop court");
                }
                int codec = b.getShort(body) & 0xFFFF;
                int channels = b.getShort(body + 2) & 0xFFFF;
                int rate = b.getInt(body + 4);
                int bits = b.getShort(body + 14) & 0xFFFF;
                if (codec != 1 || channels != 1 || rate != RadioEffect.SAMPLE_RATE || bits != 16) {
                    throw new IllegalArgumentException("il faut du PCM 16 bits mono 48 kHz (lu : codec " + codec + ", "
                            + channels + " canaux, " + rate + " Hz, " + bits + " bits)");
                }
                format = true;
            } else if (id == 0x61746164 /* "data" */) {
                if (!format) {
                    throw new IllegalArgumentException("morceau « data » avant « fmt »");
                }
                short[] out = new short[size / 2];
                for (int i = 0; i < out.length; i++) {
                    out[i] = b.getShort(body + 2 * i);
                }
                return out;
            }
            pos = body + size + (size & 1);
        }
        throw new IllegalArgumentException("aucun morceau « data »");
    }
}
