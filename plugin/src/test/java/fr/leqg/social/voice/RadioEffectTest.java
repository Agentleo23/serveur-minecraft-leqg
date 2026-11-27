package fr.leqg.social.voice;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Effet « talkie-walkie » : bande passante mesurée, aucune valeur non finie, jamais d'écrêtage dur,
 * souffle discret, déterminisme.
 */
class RadioEffectTest {

    private static final int FS = RadioEffect.SAMPLE_RATE;
    private static final int FRAME = 960; // 20 ms, comme Simple Voice Chat

    /** Réglages par défaut sans souffle : pour mesurer le filtre seul. */
    private static final RadioEffect.Settings CLEAN = new RadioEffect.Settings(300, 3400, 4, 0.4, 0, 1.0);

    /** RMS (normalisé) de la sortie pour une sinusoïde, en ignorant les 100 premières ms (régime transitoire). */
    private static double rmsOfSine(RadioEffect.Settings settings, double freq, double amplitude) {
        RadioEffect fx = new RadioEffect(settings, 42);
        int total = FS; // 1 s
        double sum = 0;
        int counted = 0;
        short[] frame = new short[FRAME];
        for (int start = 0; start < total; start += FRAME) {
            for (int i = 0; i < FRAME; i++) {
                double t = (start + i) / (double) FS;
                frame[i] = (short) Math.round(amplitude * 32767 * Math.sin(2 * Math.PI * freq * t));
            }
            fx.process(frame);
            for (int i = 0; i < FRAME; i++) {
                if (start + i >= FS / 10) {
                    double v = frame[i] / 32768.0;
                    sum += v * v;
                    counted++;
                }
            }
        }
        return Math.sqrt(sum / counted);
    }

    private static double db(double ratio) {
        return 20 * Math.log10(ratio);
    }

    @Test
    void filtrePasseBande_attenuationMesuree() {
        double r1k = rmsOfSine(CLEAN, 1000, 0.25);
        double r100 = rmsOfSine(CLEAN, 100, 0.25);
        double r8k = rmsOfSine(CLEAN, 8000, 0.25);
        double att100 = db(r1k / r100);
        double att8k = db(r1k / r8k);
        System.out.printf("Atténuation par rapport à 1 kHz : 100 Hz = %.1f dB, 8 kHz = %.1f dB (1 kHz : %.1f dBFS)%n",
                att100, att8k, db(r1k));
        assertTrue(r1k > 0.1, "1 kHz doit bien passer (" + r1k + ")");
        assertTrue(att100 >= 24, "100 Hz doit être atténué d'au moins 24 dB (mesuré " + att100 + ")");
        assertTrue(att8k >= 24, "8 kHz doit être atténué d'au moins 24 dB (mesuré " + att8k + ")");
    }

    @Test
    void filtrePasseBande_avecSouffleParDefaut() {
        double r1k = rmsOfSine(RadioEffect.Settings.DEFAULT, 1000, 0.25);
        double r100 = rmsOfSine(RadioEffect.Settings.DEFAULT, 100, 0.25);
        double r8k = rmsOfSine(RadioEffect.Settings.DEFAULT, 8000, 0.25);
        assertTrue(db(r1k / r100) >= 20, "100 Hz : " + db(r1k / r100) + " dB");
        assertTrue(db(r1k / r8k) >= 20, "8 kHz : " + db(r1k / r8k) + " dB");
    }

    @Test
    void reponseTheoriqueDesBiquads() {
        Biquad lp = Biquad.lowPass(FS, 3400, Math.sqrt(0.5));
        Biquad hp = Biquad.highPass(FS, 300, Math.sqrt(0.5));
        assertEquals(-3.01, db(lp.magnitudeAt(FS, 3400)), 0.05, "Butterworth : −3 dB à la coupure");
        assertEquals(-3.01, db(hp.magnitudeAt(FS, 300)), 0.05);
        assertEquals(0.0, db(lp.magnitudeAt(FS, 100)), 0.05);
        assertEquals(0.0, db(hp.magnitudeAt(FS, 5000)), 0.05);
        Biquad peak = Biquad.peaking(FS, 1800, 0.9, 4);
        assertEquals(4.0, db(peak.magnitudeAt(FS, 1800)), 0.05);
        Biquad band = Biquad.bandPass(FS, 1000, 0.6);
        assertEquals(0.0, db(band.magnitudeAt(FS, 1000)), 0.05);
    }

    @Test
    void jamaisDeNaN_niDeValeurHorsBornes() {
        RadioEffect.Settings extreme = new RadioEffect.Settings(2000, 2500, 12, 1, 0.1, 4);
        RadioEffect.Settings weird = new RadioEffect.Settings(Double.NaN, Double.POSITIVE_INFINITY, Double.NaN, -3, 7, Double.NaN);
        Random random = new Random(7);
        for (RadioEffect.Settings s : new RadioEffect.Settings[]{RadioEffect.Settings.DEFAULT, CLEAN, extreme, weird}) {
            RadioEffect fx = new RadioEffect(s, 1);
            for (int i = 0; i < FS * 2; i++) {
                double x = switch ((i / 4800) % 5) {
                    case 0 -> random.nextDouble() * 2 - 1;                 // bruit plein échelle
                    case 1 -> (i / 24) % 2 == 0 ? 1.0 : -1.0;              // carré 1 kHz plein échelle
                    case 2 -> i % 4800 == 0 ? 1.0 : 0.0;                   // impulsions
                    case 3 -> 1.0;                                         // continu
                    default -> i % 2 == 0 ? Double.NaN : 1e300;            // entrées absurdes
                };
                double y = fx.processSample(x);
                assertTrue(Double.isFinite(y), "sortie non finie à l'échantillon " + i);
                assertTrue(Math.abs(y) < 1.0, "sortie hors (−1, 1) : " + y);
                if (i % FRAME == FRAME - 1) {
                    fx.endOfFrame();
                }
            }
        }
    }

    @Test
    void pasDEcretageDur_memePleinEchelleEtGainMax() {
        RadioEffect.Settings loud = new RadioEffect.Settings(300, 3400, 12, 1, 0.004, 4);
        for (RadioEffect.Settings s : new RadioEffect.Settings[]{RadioEffect.Settings.DEFAULT, loud}) {
            RadioEffect fx = new RadioEffect(s, 3);
            short[] frame = new short[FRAME];
            int max = 0;
            for (int start = 0; start < FS; start += FRAME) {
                for (int i = 0; i < FRAME; i++) {
                    double t = (start + i) / (double) FS;
                    // carré plein échelle : le pire cas pour un écrêtage
                    frame[i] = Math.sin(2 * Math.PI * 700 * t) >= 0 ? Short.MAX_VALUE : Short.MIN_VALUE;
                }
                fx.process(frame);
                for (short v : frame) {
                    max = Math.max(max, Math.abs((int) v));
                }
            }
            assertTrue(max < 32767, "un échantillon atteint la limite 16 bits : " + max);
            assertTrue(max <= Math.round(0.97 * 32767), "la marge de sécurité doit être respectée : " + max);
        }
        // le limiteur est transparent sous le seuil et n'atteint jamais 1
        assertEquals(0.5, RadioEffect.limit(0.5), 1e-12);
        assertTrue(RadioEffect.limit(1e9) < 1.0);
        assertTrue(RadioEffect.limit(-1e9) > -1.0);
        assertTrue(RadioEffect.limit(0.95) < RadioEffect.limit(0.99), "limiteur monotone");
    }

    @Test
    void souffleDiscret() {
        RadioEffect fx = new RadioEffect(RadioEffect.Settings.DEFAULT, 11);
        short[] frame = new short[FRAME];
        double sum = 0;
        int n = 0;
        for (int k = 0; k < 50; k++) {
            java.util.Arrays.fill(frame, (short) 0);
            fx.process(frame);
            for (short v : frame) {
                double d = v / 32768.0;
                sum += d * d;
                n++;
            }
        }
        double rmsDb = db(Math.sqrt(sum / n));
        System.out.printf("Souffle (silence en entrée) : %.1f dBFS RMS%n", rmsDb);
        assertTrue(rmsDb < -40, "souffle trop fort : " + rmsDb + " dBFS");
        assertTrue(rmsDb > -70, "souffle inaudible alors qu'il est activé : " + rmsDb + " dBFS");

        // sans souffle : le silence reste un silence parfait
        RadioEffect clean = new RadioEffect(CLEAN, 11);
        java.util.Arrays.fill(frame, (short) 0);
        clean.process(frame);
        for (short v : frame) {
            assertEquals(0, v);
        }
    }

    @Test
    void deterministeEtRemiseAZero() {
        Random random = new Random(99);
        short[] input = new short[FRAME];
        for (int i = 0; i < FRAME; i++) {
            input[i] = (short) (random.nextGaussian() * 6000);
        }
        RadioEffect fx = new RadioEffect(RadioEffect.Settings.DEFAULT, 5);
        short[] a = input.clone();
        fx.process(a);
        fx.reset();
        short[] b = input.clone();
        fx.process(b);
        assertArrayEquals(a, b, "après reset(), la même entrée donne la même sortie");
        short[] c = input.clone();
        new RadioEffect(RadioEffect.Settings.DEFAULT, 5).process(c);
        assertArrayEquals(a, c, "même graine → même résultat");
        fx.process(null); // ne plante pas
        fx.process(new short[0]);
        fx.process(new short[480]); // trame de 10 ms : accepté
    }

    @Test
    void reglagesAssainis() {
        RadioEffect.Settings s = new RadioEffect.Settings(Double.NaN, 100, 50, 3, -1, 99).sanitized();
        assertEquals(300, s.lowCutHz());
        assertTrue(s.highCutHz() >= s.lowCutHz() * 1.5);
        assertEquals(12, s.presenceDb());
        assertEquals(1, s.drive());
        assertEquals(0, s.noise());
        assertEquals(4, s.outputGain());
    }
}
