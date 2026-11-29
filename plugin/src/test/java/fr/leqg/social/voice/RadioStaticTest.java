package fr.leqg.social.voice;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le grésillement calculé du talkie-walkie (le son de la radio en 2.1.0 et 2.2.0, désactivé par défaut depuis la
 * 2.2.1 et gardé en secours) : durée, niveau, bande 300–3 400 Hz, décroissance, jamais d'écrêtage.
 */
class RadioStaticTest {

    private static final RadioEffect.Settings BAND = RadioEffect.Settings.DEFAULT;
    /** Les réglages par défaut de la 2.1.0 et de la 2.2.0. */
    private static final RadioStatic.Settings ANCIEN = new RadioStatic.Settings(true, 80, 200, 0.35);

    /** Tous les échantillons à la suite, normalisés (−1…1). */
    private static double[] flat(short[][] frames) {
        double[] out = new double[frames.length * RadioStatic.FRAME];
        for (int f = 0; f < frames.length; f++) {
            assertEquals(RadioStatic.FRAME, frames[f].length, "trame de 20 ms");
            for (int i = 0; i < RadioStatic.FRAME; i++) {
                out[f * RadioStatic.FRAME + i] = frames[f][i] / 32768.0;
            }
        }
        return out;
    }

    private static double rms(double[] x, int from, int to) {
        double sum = 0;
        for (int i = from; i < to; i++) {
            sum += x[i] * x[i];
        }
        return Math.sqrt(sum / Math.max(1, to - from));
    }

    private static double db(double v) {
        return 20 * Math.log10(Math.max(v, 1e-12));
    }

    /** Puissance moyenne à la fréquence f (Goertzel sur des blocs de 100 ms avec fenêtre de Hann). */
    private static double power(double[] x, double f) {
        int block = 4800;
        double total = 0;
        int blocks = 0;
        double coeff = 2 * Math.cos(2 * Math.PI * f / RadioEffect.SAMPLE_RATE);
        for (int start = 0; start + block <= x.length; start += block) {
            double s1 = 0;
            double s2 = 0;
            for (int i = 0; i < block; i++) {
                double w = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (block - 1));
                double s = x[start + i] * w + coeff * s1 - s2;
                s2 = s1;
                s1 = s;
            }
            total += s1 * s1 + s2 * s2 - coeff * s1 * s2;
            blocks++;
        }
        return total / Math.max(1, blocks);
    }

    @Test
    void dureesEnTramesDe20ms() {
        assertEquals(0, RadioStatic.frames(0));
        assertEquals(1, RadioStatic.frames(1));
        assertEquals(1, RadioStatic.frames(20));
        assertEquals(4, RadioStatic.frames(80));
        assertEquals(8, RadioStatic.frames(150), "150 ms → 8 trames, la dernière finie par du silence");
        assertEquals(10, RadioStatic.frames(200));
        assertEquals(13, RadioStatic.frames(250));
        RadioStatic.Settings s = ANCIEN;
        assertEquals(4, RadioStatic.opening(s, BAND, 1).length, "« kshh » de 80 ms");
        assertEquals(10, RadioStatic.closing(s, BAND, 1).length, "« kshhhh » de 200 ms");
        double[] x = flat(RadioStatic.closing(new RadioStatic.Settings(true, 80, 150, 0.35), BAND, 1));
        assertEquals(0, rms(x, 150 * 48, x.length), "après 150 ms : silence");
        assertTrue(rms(x, 0, 150 * 48) > 0.01);
    }

    @Test
    void niveauDuPlateauCalibre() {
        for (double volume : new double[]{0.1, 0.35, 0.7}) {
            double[] x = flat(RadioStatic.closing(new RadioStatic.Settings(true, 80, 250, volume), BAND, 42));
            // plateau de la fermeture : de 3 ms à 3 ms + 20 % de la durée
            double plateau = rms(x, 4 * 48, 50 * 48);
            double expected = volume * RadioStatic.FULL_RMS * 0.97; // marge sous le plein échelle (RadioEffect.toShort)
            assertEquals(expected, plateau, expected * 0.2, "volume " + volume + " : RMS du plateau");
        }
        double[] open = flat(RadioStatic.opening(ANCIEN, BAND, 42));
        double plateau = rms(open, 3 * 48, 28 * 48);
        assertEquals(0.35 * RadioStatic.FULL_RMS * 0.97, plateau, 0.35 * RadioStatic.FULL_RMS * 0.2,
                "ouverture : même niveau que la fermeture");
        assertTrue(db(plateau) < -18 && db(plateau) > -24, "volume 0,35 ≈ −21 dBFS, le niveau d'une voix : " + db(plateau));
    }

    @Test
    void decroissanceRapideEtAucunClic() {
        double[] x = flat(RadioStatic.closing(ANCIEN, BAND, 7));
        double first = rms(x, 0, 40 * 48);
        double last = rms(x, 180 * 48, 200 * 48);
        assertTrue(db(first) - db(last) > 25, "les 20 dernières ms sont bien plus faibles : " + (db(first) - db(last)) + " dB");
        // fenêtres de 20 ms après le plateau : le niveau ne fait que baisser
        double previous = Double.MAX_VALUE;
        for (int w = 2; w < 10; w++) {
            double r = rms(x, w * 960, (w + 1) * 960);
            assertTrue(r <= previous * 1.05, "décroissance, fenêtre " + w);
            previous = r;
        }
        assertTrue(Math.abs(x[0]) < 0.02, "attaque : pas de clic au premier échantillon");
        assertEquals(0, x[200 * 48 - 1], "fondu final : le dernier échantillon tombe à zéro");
    }

    @Test
    void bandeTelephonique300a3400Hz() {
        double[] x = flat(RadioStatic.closing(new RadioStatic.Settings(true, 0, 500, 0.35), BAND, 3));
        double in = power(x, 1000);
        assertTrue(10 * Math.log10(in / power(x, 100)) > 20, "100 Hz atténué de plus de 20 dB");
        assertTrue(10 * Math.log10(in / power(x, 8000)) > 20, "8 kHz atténué de plus de 20 dB");
        assertTrue(10 * Math.log10(in / power(x, 15000)) > 30, "15 kHz atténué de plus de 30 dB");
        assertTrue(Math.abs(10 * Math.log10(in / power(x, 2500))) < 6, "1 et 2,5 kHz : même niveau (bruit plat dans la bande)");
        // part de l'énergie (pas de 25 Hz, comme OpusTool stats sur le banc) : presque tout dans 300–3 400 Hz
        double[] y0 = java.util.Arrays.copyOf(x, 9600);
        double band = 0;
        double low = 0;
        double total = 0;
        for (double f = 25; f < RadioEffect.SAMPLE_RATE / 2.0; f += 25) {
            double re = 0;
            double im = 0;
            double w = 2 * Math.PI * f / RadioEffect.SAMPLE_RATE;
            for (int i = 0; i < y0.length; i++) {
                re += y0[i] * Math.cos(w * i);
                im -= y0[i] * Math.sin(w * i);
            }
            double p = re * re + im * im;
            total += p;
            if (f < 300) {
                low += p;
            } else if (f <= 3400) {
                band += p;
            }
        }
        assertTrue(band / total > 0.9, "plus de 90 % de l'énergie dans 300–3 400 Hz : " + band / total);
        assertTrue(low / total < 0.03, "moins de 3 % sous 300 Hz : " + low / total);
        // la bande suit les coupures de l'effet radio
        RadioEffect.Settings narrow = new RadioEffect.Settings(800, 2000, 0, 0, 0, 1);
        double[] y = flat(RadioStatic.closing(new RadioStatic.Settings(true, 0, 500, 0.35), narrow, 3));
        assertTrue(10 * Math.log10(power(y, 1300) / power(y, 300)) > 15, "coupure basse de l'effet suivie");
        assertTrue(10 * Math.log10(power(y, 1300) / power(y, 5000)) > 15, "coupure haute de l'effet suivie");
    }

    @Test
    void jamaisDEcretage() {
        RadioStatic.Settings loud = new RadioStatic.Settings(true, 200, 500, 1.0);
        for (long seed = 1; seed <= 20; seed++) {
            for (short[][] frames : new short[][][]{RadioStatic.opening(loud, BAND, seed), RadioStatic.closing(loud, BAND, seed)}) {
                for (short[] frame : frames) {
                    for (short v : frame) {
                        assertTrue(Math.abs(v) <= Math.round(0.97 * 32767), "échantillon " + v + " (graine " + seed + ")");
                    }
                }
            }
        }
    }

    @Test
    void deterministeEtVarie() {
        RadioStatic.Settings s = ANCIEN;
        short[][] a = RadioStatic.closing(s, BAND, 99);
        short[][] b = RadioStatic.closing(s, BAND, 99);
        for (int i = 0; i < a.length; i++) {
            assertArrayEquals(a[i], b[i], "même graine → mêmes échantillons");
        }
        assertFalse(java.util.Arrays.equals(a[1], RadioStatic.closing(s, BAND, 100)[1]), "autre graine → autre bruit");
    }

    @Test
    void depuisLa221_desactiveParDefautEtPlusDiscret() {
        RadioStatic.Settings d = RadioStatic.Settings.DEFAULT;
        assertFalse(d.opens() || d.closes(), "remplacé par les sons enregistrés (RadioClips)");
        assertEquals(80, d.openMs());
        assertEquals(200, d.closeMs());
        assertEquals(0.12, d.volume(), 1e-9, "s'il est remis : 15 dB sous une voix (0,35 avant)");
        assertEquals(0, RadioStatic.opening(d, BAND, 1).length);
    }

    @Test
    void desactiveOuNulRienAEnvoyer() {
        assertEquals(0, RadioStatic.opening(RadioStatic.Settings.OFF, BAND, 1).length);
        assertEquals(0, RadioStatic.closing(new RadioStatic.Settings(false, 80, 200, 0.35), BAND, 1).length);
        assertEquals(0, RadioStatic.closing(new RadioStatic.Settings(true, 80, 200, 0), BAND, 1).length, "volume 0");
        assertEquals(0, RadioStatic.opening(new RadioStatic.Settings(true, 0, 200, 0.35), BAND, 1).length, "0 ms");
        assertEquals(10, RadioStatic.closing(new RadioStatic.Settings(true, 0, 200, 0.35), BAND, 1).length);
        RadioStatic.Settings clamped = new RadioStatic.Settings(true, 9999, -5, Double.NaN);
        assertEquals(RadioStatic.MAX_OPEN_MS, clamped.openMs());
        assertEquals(0, clamped.closeMs());
        assertEquals(0, clamped.volume());
        assertEquals(1, new RadioStatic.Settings(true, 80, 200, 3).volume());
    }
}
