package fr.leqg.social.voice;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les sons du talkie-walkie (2.2.1) : fichiers du jar bien formés et courts, niveau bien plus bas qu'une voix
 * (mesuré en sonie, comme une oreille), jamais d'écrêtage, fondus, règle « sons enregistrés / grésillement de
 * secours / rien », textes de /leqg voix info.
 */
class RadioClipsTest {

    private static final RadioClips.Library LIB = RadioClips.Library.shared();
    private static final RadioClips.Style[] STYLES = {RadioClips.Style.CLIC, RadioClips.Style.BIP};

    /** voix.yml de l'admin réduit à {@code yaml} (la recette, absente, n'est pas ce qu'on teste ici). */
    private static VoiceConfig config(String yaml) {
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.loadFromString(yaml);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        return VoiceConfig.load(y, w -> {
            if (!w.startsWith("radio.recette")) {
                throw new AssertionError("avertissement inattendu : " + w);
            }
        });
    }

    private static double[] clip(RadioClips.Style style, boolean opening, double volume) {
        short[] pcm = LIB.clip(style, opening);
        assertNotNull(pcm, RadioClips.resource(style, opening));
        return MesureSonore.aplatir(RadioClips.frames(pcm, volume));
    }

    // ── la référence : une voix normale reçue par le talkie-walkie ──

    @Test
    void referenceDeLaVoix() {
        double ref = MesureSonore.sonieVoixRadio();
        System.out.printf("Voix normale (−20 dBFS dans le micro) reçue par la radio : %.2f LUFS%n", ref);
        // la valeur que tools/ressources/sons_radio.py utilise pour le « volume 1 » (REFERENCE_LUFS = −16)
        assertEquals(-16.0, ref, 0.5, "si l'effet radio change, relancer tools/ressources/sons_radio.py");
        // l'effet radio rend la voix plus forte (saturation, présence) : la référence est bien celle de la SORTIE
        double input = MesureSonore.sonieIntegree(MesureSonore.voixArtificielle(MesureSonore.VOIX_NORMALE_DBFS, 7));
        assertTrue(ref > input + 3, "entrée " + input + ", sortie " + ref);
    }

    // ── les fichiers ──

    @Test
    void fichiersDuJar_lusEtCourts() {
        assertTrue(LIB.problems().isEmpty(), LIB.problems().toString());
        for (RadioClips.Style s : STYLES) {
            int start = LIB.durationMs(s, true);
            int end = LIB.durationMs(s, false);
            assertTrue(start >= 40 && start <= RadioClips.MAX_START_MS, s + " début : " + start + " ms");
            assertTrue(end >= 100 && end <= RadioClips.MAX_END_MS, s + " fin : " + end + " ms");
        }
        assertEquals(60, LIB.durationMs(RadioClips.Style.CLIC, true));
        assertEquals(285, LIB.durationMs(RadioClips.Style.CLIC, false));
        assertEquals(140, LIB.durationMs(RadioClips.Style.BIP, true));
        assertEquals(380, LIB.durationMs(RadioClips.Style.BIP, false));
        assertNull(LIB.clip(RadioClips.Style.NONE, true));
        // trames de 20 ms : 3, 15, 7 et 19 (la voix n'attend jamais plus que le son du début)
        assertEquals(3, RadioClips.frames(LIB.clip(RadioClips.Style.CLIC, true), 1).length);
        assertEquals(15, RadioClips.frames(LIB.clip(RadioClips.Style.CLIC, false), 1).length);
        assertEquals(7, RadioClips.frames(LIB.clip(RadioClips.Style.BIP, true), 1).length);
        assertEquals(19, RadioClips.frames(LIB.clip(RadioClips.Style.BIP, false), 1).length);
    }

    @Test
    void fichiersDuJar_identiquesAuxEmpreintesDeLaProvenance() throws Exception {
        String provenance;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("sons/PROVENANCE.txt")) {
            assertNotNull(in, "sons/PROVENANCE.txt dans le jar");
            provenance = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(provenance.contains("CC0 1.0"));
        for (RadioClips.Style s : STYLES) {
            for (boolean opening : new boolean[]{true, false}) {
                String name = RadioClips.resource(s, opening);
                try (InputStream in = getClass().getClassLoader().getResourceAsStream(name)) {
                    assertNotNull(in, name);
                    String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(in.readAllBytes()));
                    assertTrue(provenance.contains(sha + "  " + name.substring("sons/".length())), name + " : " + sha);
                }
            }
        }
    }

    // ── les niveaux ──

    @Test
    void auVolumeParDefaut_auMoins12dBSousUneVoix_maisAudibles() {
        double ref = MesureSonore.sonieVoixRadio();
        double volume = RadioClips.Settings.DEFAULT.volume();
        for (RadioClips.Style s : STYLES) {
            for (boolean opening : new boolean[]{true, false}) {
                double[] x = clip(s, opening, volume);
                double loud = MesureSonore.sonieMax(x, 100);
                String what = s + (opening ? " début" : " fin");
                System.out.printf("%s : %.1f LUFS (tranche de 100 ms la plus forte), %.1f dB sous la voix, crête %.1f dBFS%n",
                        what, loud, ref - loud, MesureSonore.db(MesureSonore.crete(x)));
                assertTrue(loud <= ref - 12, what + " : " + loud + " LUFS, voix " + ref);
                assertTrue(loud >= ref - 18, what + " : encore audible (" + loud + " LUFS)");
                assertTrue(MesureSonore.crete(x) < 0.15, what + " : crête " + MesureSonore.db(MesureSonore.crete(x)) + " dBFS");
            }
        }
    }

    @Test
    void auVolume1_niveauDUneVoixEtJamaisDEcretage() {
        double ref = MesureSonore.sonieVoixRadio();
        for (RadioClips.Style s : STYLES) {
            for (boolean opening : new boolean[]{true, false}) {
                double[] x = clip(s, opening, 1);
                String what = s + (opening ? " début" : " fin");
                assertEquals(ref, MesureSonore.sonieMax(x, 100), 1.0, what + " : « volume 1 = une voix normale »");
                assertTrue(MesureSonore.db(MesureSonore.crete(x)) < -1, what + " : crête sous −1 dBFS");
                // fondus : pas de clic de découpe au premier ni au dernier échantillon
                short[] pcm = LIB.clip(s, opening);
                assertTrue(Math.abs(pcm[0]) < 600, what + " : premier échantillon " + pcm[0]);
                assertEquals(0, pcm[pcm.length - 1], what + " : dernier échantillon");
            }
        }
    }

    @Test
    void bandeDeLaRadio() {
        // comme la voix qui passe par l'effet radio : presque rien sous 300 Hz ni au-dessus de 4 kHz
        for (RadioClips.Style s : STYLES) {
            for (boolean opening : new boolean[]{true, false}) {
                double[] x = clip(s, opening, 1);
                double total = 0;
                double outside = 0;
                for (double f = 25; f < 12000; f += 25) {
                    double re = 0;
                    double im = 0;
                    double w = 2 * Math.PI * f / RadioEffect.SAMPLE_RATE;
                    for (int i = 0; i < x.length; i++) {
                        re += x[i] * Math.cos(w * i);
                        im -= x[i] * Math.sin(w * i);
                    }
                    double p = re * re + im * im;
                    total += p;
                    if (f < 250 || f > 4200) {
                        outside += p;
                    }
                }
                assertTrue(outside / total < 0.05, s + (opening ? " début" : " fin") + " : " + outside / total);
            }
        }
    }

    @Test
    void volumeLineaireEtTramesCompletes() {
        short[] pcm = LIB.clip(RadioClips.Style.CLIC, false);
        short[][] full = RadioClips.frames(pcm, 1);
        short[][] half = RadioClips.frames(pcm, 0.5);
        short[][] none = RadioClips.frames(pcm, 0);
        assertEquals(full.length, half.length);
        for (int f = 0; f < full.length; f++) {
            assertEquals(RadioClips.FRAME, full[f].length);
            for (int i = 0; i < RadioClips.FRAME; i++) {
                assertTrue(Math.abs(half[f][i] - full[f][i] * 0.5) <= 1);
                assertEquals(0, none[f][i]);
            }
        }
        // la fin de la dernière trame : du silence
        int tail = full.length * RadioClips.FRAME - pcm.length;
        assertTrue(tail >= 0 && tail < RadioClips.FRAME);
        for (int i = RadioClips.FRAME - tail; i < RadioClips.FRAME; i++) {
            assertEquals(0, full[full.length - 1][i]);
        }
        assertEquals(0, RadioClips.frames(pcm, Double.NaN)[1][100], "volume illisible : muet");
    }

    // ── ce qui est joué ──

    @Test
    void parDefaut_lesSonsEnregistres() {
        VoiceConfig cfg = VoiceConfig.defaults();
        RadioClips.Cue open = RadioClips.cue(cfg, true, LIB);
        RadioClips.Cue close = RadioClips.cue(cfg, false, LIB);
        assertEquals(3, open.frames());
        assertEquals(15, close.frames());
        assertEquals("clic (début)", open.label());
        assertEquals("clic (fin)", close.label());
        assertEquals(open.frames(), open.render().apply(1).length, "autant de trames que de numéros réservés");
        assertEquals(close.frames(), close.render().apply(1).length);
        // bip au début, aucun son à la fin
        VoiceConfig bip = config("radio:\n  sons:\n    debut: bip\n    fin: aucun\n");
        assertEquals(7, RadioClips.cue(bip, true, LIB).frames());
        assertTrue(RadioClips.cue(bip, false, LIB).isEmpty());
        assertTrue(RadioClips.cue(config("radio:\n  sons:\n    volume: 0\n"), true, LIB).isEmpty(), "volume 0");
    }

    @Test
    void sonsCoupes_ancienGresillementSeulementSiRemis() {
        VoiceConfig off = config("radio:\n  sons:\n    actif: false\n");
        assertTrue(RadioClips.cue(off, true, LIB).isEmpty(), "grésillement coupé par défaut : rien");
        assertTrue(RadioClips.cue(off, false, LIB).isEmpty());
        VoiceConfig old = config("radio:\n  sons:\n    actif: false\n  gresillement:\n    actif: true\n");
        RadioClips.Cue open = RadioClips.cue(old, true, LIB);
        RadioClips.Cue close = RadioClips.cue(old, false, LIB);
        assertEquals("grésillement (début)", open.label());
        assertEquals(4, open.frames());
        assertEquals(10, close.frames());
        assertEquals(10, close.render().apply(5).length);
        // remis, il est lui aussi bien plus bas qu'une voix
        double ref = MesureSonore.sonieVoixRadio();
        assertTrue(MesureSonore.sonieMax(MesureSonore.aplatir(close.render().apply(5)), 100) <= ref - 12);
        // les deux actifs : les sons enregistrés gagnent
        VoiceConfig both = config("radio:\n  gresillement:\n    actif: true\n");
        assertEquals("clic (début)", RadioClips.cue(both, true, LIB).label());
    }

    @Test
    void fichierIllisible_grésillementDeSecoursAuMemeNiveau() {
        RadioClips.Library empty = RadioClips.Library.load(new ClassLoader(null) {
        });
        assertEquals(4, empty.problems().size(), empty.problems().toString());
        assertTrue(empty.problems().get(0).contains("absent du plugin"), empty.problems().toString());
        VoiceConfig cfg = VoiceConfig.defaults();
        RadioClips.Cue open = RadioClips.cue(cfg, true, empty);
        RadioClips.Cue close = RadioClips.cue(cfg, false, empty);
        assertEquals("grésillement de secours (début)", open.label());
        assertEquals(4, open.frames(), "80 ms");
        assertEquals(10, close.frames(), "200 ms");
        // même sonie que le son enregistré (STATIC_PER_CLIP_VOLUME), donc tout aussi discret
        double ref = MesureSonore.sonieVoixRadio();
        double fallback = MesureSonore.sonieMax(MesureSonore.aplatir(close.render().apply(9)), 100);
        double clip = MesureSonore.sonieMax(clip(RadioClips.Style.CLIC, false, cfg.radioClips().volume()), 100);
        System.out.printf("secours : %.1f LUFS, son enregistré %.1f LUFS%n", fallback, clip);
        assertEquals(clip, fallback, 1.5);
        assertTrue(fallback <= ref - 12);
        assertTrue(RadioClips.describe(cfg, empty).contains("fichier illisible : grésillement de secours"));
    }

    @Test
    void grésillementAuVolume068_sonneCommeUneVoix() {
        // la constante STATIC_PER_CLIP_VOLUME : le grésillement calculé au volume 0,68 a la sonie d'une voix normale
        double ref = MesureSonore.sonieVoixRadio();
        RadioStatic.Settings s = new RadioStatic.Settings(true, 80, 200, RadioClips.STATIC_PER_CLIP_VOLUME);
        double close = MesureSonore.sonieMax(MesureSonore.aplatir(RadioStatic.closing(s, RadioEffect.Settings.DEFAULT, 3)), 100);
        assertEquals(ref, close, 1.0);
        // et l'ancien réglage de la 2.1.0 (0,35) n'était que 6 dB plus bas qu'une voix : trop fort
        RadioStatic.Settings old = new RadioStatic.Settings(true, 80, 200, 0.35);
        double loud = MesureSonore.sonieMax(MesureSonore.aplatir(RadioStatic.closing(old, RadioEffect.Settings.DEFAULT, 3)), 100);
        assertTrue(ref - loud < 7, "2.1.0 : " + (ref - loud) + " dB sous la voix");
        double now = MesureSonore.sonieMax(clip(RadioClips.Style.CLIC, false, RadioClips.Settings.DEFAULT.volume()), 100);
        assertTrue(loud - now >= 8, "la fin de transmission est au moins 8 dB plus bas qu'en 2.2.0 : " + (loud - now));
    }

    @Test
    void textesDeVoixInfo() {
        assertEquals("« clic » (60 ms) au début et « clic » (285 ms) à la fin, volume 0.18 (15 dB plus bas qu'une voix normale)",
                RadioClips.describe(VoiceConfig.defaults(), LIB));
        assertEquals("« bip » (140 ms) au début et rien à la fin, volume 1 (aussi fort qu'une voix normale)",
                RadioClips.describe(config("radio:\n  sons:\n    debut: bip\n    fin: aucun\n    volume: 1\n"), LIB));
        assertEquals("ancien grésillement : « kshh » 80 ms au début, « kshhhh » 200 ms à la fin, volume 0.12",
                RadioClips.describe(config("radio:\n  sons:\n    actif: false\n  gresillement:\n    actif: true\n"), LIB));
        assertEquals("aucun (radio.sons et radio.gresillement désactivés)",
                RadioClips.describe(config("radio:\n  sons:\n    actif: false\n"), LIB));
        assertEquals("aucun son de début ni de fin (radio.sons : aucun)",
                RadioClips.describe(config("radio:\n  sons:\n    debut: aucun\n    fin: aucun\n"), LIB));
    }

    @Test
    void stylesEnFrancais() {
        assertEquals(RadioClips.Style.CLIC, RadioClips.Style.parse(" Clic "));
        assertEquals(RadioClips.Style.CLIC, RadioClips.Style.parse("déclic"));
        assertEquals(RadioClips.Style.BIP, RadioClips.Style.parse("BIP"));
        assertEquals(RadioClips.Style.NONE, RadioClips.Style.parse("aucun"));
        assertEquals(RadioClips.Style.NONE, RadioClips.Style.parse("false"));
        assertNull(RadioClips.Style.parse("tut"));
        assertNull(RadioClips.Style.parse(null));
        RadioClips.Settings clamped = new RadioClips.Settings(true, null, null, Double.NaN);
        assertEquals(RadioClips.Style.CLIC, clamped.start());
        assertEquals(0, clamped.volume());
        assertFalse(clamped.opens());
        assertEquals(1, new RadioClips.Settings(true, RadioClips.Style.BIP, RadioClips.Style.BIP, 7).volume());
    }

    // ── lecture des WAV ──

    private static byte[] wav(int codec, int channels, int rate, int bits, short... samples) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteBuffer b = ByteBuffer.allocate(44 + 10 + samples.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(36 + 10 + samples.length * 2).putInt(0x45564157);
        b.putInt(0x20746d66).putInt(16).putShort((short) codec).putShort((short) channels).putInt(rate)
                .putInt(rate * channels * bits / 8).putShort((short) (channels * bits / 8)).putShort((short) bits);
        b.putInt(0x5453494c).putInt(2).putShort((short) 0); // morceau « LIST » à sauter
        b.putInt(0x61746164).putInt(samples.length * 2);
        for (short s : samples) {
            b.putShort(s);
        }
        out.writeBytes(b.array());
        return out.toByteArray();
    }

    @Test
    void lectureDesWav() {
        short[] pcm = RadioClips.readWav(wav(1, 1, 48000, 16, (short) 1, (short) -2, (short) 32767));
        assertEquals(List.of((short) 1, (short) -2, (short) 32767), List.of(pcm[0], pcm[1], pcm[2]));
        assertThrows(IllegalArgumentException.class, () -> RadioClips.readWav(wav(1, 2, 48000, 16, (short) 1, (short) 2)));
        assertThrows(IllegalArgumentException.class, () -> RadioClips.readWav(wav(1, 1, 44100, 16, (short) 1)));
        assertThrows(IllegalArgumentException.class, () -> RadioClips.readWav(wav(3, 1, 48000, 32, (short) 1, (short) 1)));
        assertThrows(IllegalArgumentException.class, () -> RadioClips.readWav("pas un son".getBytes(StandardCharsets.UTF_8)));
        byte[] cut = wav(1, 1, 48000, 16, new short[100]);
        assertThrows(IllegalArgumentException.class, () -> RadioClips.readWav(java.util.Arrays.copyOf(cut, cut.length - 50)));
    }
}
