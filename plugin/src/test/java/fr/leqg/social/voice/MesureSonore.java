package fr.leqg.social.voice;

import java.util.Random;

/**
 * Mesures de niveau sonore pour les tests (48 kHz, mono, échantillons normalisés −1…1), et la « voix de référence » :
 * une voix artificielle (voyelles, consonnes, syllabes), passée dans l'effet radio, à laquelle on compare les sons
 * du talkie-walkie.
 *
 * <p>Le niveau perçu est mesuré comme le fait la norme de mesure de la sonie (UIT-R BS.1770) : filtre de
 * pondération « K » (les aigus vers 2 à 4 kHz comptent plus, les graves moins), puis puissance moyenne en dB. Pour
 * la voix, la sonie « intégrée » de la norme (blocs de 400 ms, portes absolue −70 et relative −10) ; pour un son
 * bref du talkie-walkie, sa tranche de 100 ms LA PLUS FORTE (mesure prudente : elle surestime un son bref plutôt que
 * de le sous-estimer).</p>
 */
final class MesureSonore {

    static final int FS = RadioEffect.SAMPLE_RATE;

    /** Niveau actif d'une voix normale dans le micro (avant l'effet radio) : −20 dBFS RMS pendant la parole. */
    static final double VOIX_NORMALE_DBFS = -20;

    private MesureSonore() {
    }

    // ── pondération K (UIT-R BS.1770-4, coefficients donnés par la norme pour 48 kHz) ──

    static double[] ponderationK(double[] x) {
        double[] y = biquad(x, 1.53512485958697, -2.69169618940638, 1.19839281085285, -1.69065929318241, 0.73248077421585);
        return biquad(y, 1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621);
    }

    private static double[] biquad(double[] x, double b0, double b1, double b2, double a1, double a2) {
        double[] y = new double[x.length];
        double x1 = 0;
        double x2 = 0;
        double y1 = 0;
        double y2 = 0;
        for (int i = 0; i < x.length; i++) {
            double v = b0 * x[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x[i];
            y2 = y1;
            y1 = v;
            y[i] = v;
        }
        return y;
    }

    private static double sonie(double meanSquare) {
        return -0.691 + 10 * Math.log10(Math.max(meanSquare, 1e-24));
    }

    private static double meanSquare(double[] x, int from, int to) {
        double s = 0;
        for (int i = from; i < to; i++) {
            s += x[i] * x[i];
        }
        return s / Math.max(1, to - from);
    }

    /** Sonie intégrée (BS.1770 : blocs de 400 ms tous les 100 ms, portes −70 puis −10 sous la moyenne). */
    static double sonieIntegree(double[] x) {
        double[] k = ponderationK(x);
        int block = FS * 400 / 1000;
        int step = FS * 100 / 1000;
        java.util.List<Double> blocks = new java.util.ArrayList<>();
        for (int start = 0; start + block <= k.length; start += step) {
            blocks.add(meanSquare(k, start, start + block));
        }
        double sum = 0;
        int count = 0;
        for (double b : blocks) {
            if (sonie(b) > -70) {
                sum += b;
                count++;
            }
        }
        if (count == 0) {
            return -200;
        }
        double relative = sonie(sum / count) - 10;
        sum = 0;
        count = 0;
        for (double b : blocks) {
            if (sonie(b) > -70 && sonie(b) > relative) {
                sum += b;
                count++;
            }
        }
        return count == 0 ? -200 : sonie(sum / count);
    }

    /** Sonie de la tranche de {@code ms} millisecondes la plus forte (pas de 5 ms), pondération K. */
    static double sonieMax(double[] x, int ms) {
        double[] k = ponderationK(x);
        int win = Math.max(1, FS * ms / 1000);
        int step = FS * 5 / 1000;
        double best = -200;
        if (k.length <= win) {
            return sonie(meanSquare(k, 0, k.length) * k.length / win);
        }
        for (int start = 0; start + win <= k.length; start += step) {
            best = Math.max(best, sonie(meanSquare(k, start, start + win)));
        }
        return best;
    }

    static double crete(double[] x) {
        double p = 0;
        for (double v : x) {
            p = Math.max(p, Math.abs(v));
        }
        return p;
    }

    static double db(double v) {
        return 20 * Math.log10(Math.max(v, 1e-12));
    }

    static double[] normalise(short[] pcm) {
        double[] out = new double[pcm.length];
        for (int i = 0; i < pcm.length; i++) {
            out[i] = pcm[i] / 32768.0;
        }
        return out;
    }

    static double[] aplatir(short[][] frames) {
        double[] out = new double[frames.length * RadioEffect.SAMPLE_RATE / 50];
        int o = 0;
        for (short[] f : frames) {
            for (short v : f) {
                out[o++] = v / 32768.0;
            }
        }
        return java.util.Arrays.copyOf(out, o);
    }

    // ── la voix de référence ──

    /**
     * Une voix artificielle de 4 s : syllabes de 160 à 240 ms (voyelles a, i, ou, é, o avec leurs trois formants,
     * fondamentale autour de 125 Hz), consonnes « s » et « ch » (souffle aigu), petites pauses ; niveau actif (pendant
     * la parole) de {@code activeDbfs} dBFS RMS. Déterministe.
     */
    static double[] voixArtificielle(double activeDbfs, long seed) {
        int n = 4 * FS;
        double[] out = new double[n];
        boolean[] active = new boolean[n];
        Random rnd = new Random(seed);
        double[][] voyelles = {{730, 1090, 2440}, {270, 2290, 3010}, {300, 870, 2240}, {530, 1840, 2480}, {570, 840, 2410}};
        int pos = FS / 20;
        int index = 0;
        double phase = 0;
        while (pos < n - FS / 4) {
            // consonne (une syllabe sur trois) : souffle aigu de 60 à 100 ms
            if (index % 3 == 1) {
                int len = FS * (60 + rnd.nextInt(41)) / 1000;
                Biquad hp = Biquad.highPass(FS, 3000 + rnd.nextInt(1500), 0.7071);
                for (int i = 0; i < len && pos + i < n; i++) {
                    double env = Math.sin(Math.PI * i / len);
                    out[pos + i] += 0.25 * env * hp.process(rnd.nextDouble() * 2 - 1);
                    active[pos + i] = true;
                }
                pos += len;
            }
            int len = FS * (160 + rnd.nextInt(81)) / 1000;
            double[] f = voyelles[index % voyelles.length];
            Biquad f1 = Biquad.bandPass(FS, f[0], 5);
            Biquad f2 = Biquad.bandPass(FS, f[1], 8);
            Biquad f3 = Biquad.bandPass(FS, f[2], 10);
            for (int i = 0; i < len && pos + i < n; i++) {
                double t = (pos + i) / (double) FS;
                double f0 = 125 + 18 * Math.sin(2 * Math.PI * 0.45 * t) + 6 * Math.sin(2 * Math.PI * 3.1 * t);
                phase += 2 * Math.PI * f0 / FS;
                // source glottale : harmoniques en 1/k jusqu'à 4 kHz
                double src = 0;
                int harmonics = (int) (4000 / f0);
                for (int k = 1; k <= harmonics; k++) {
                    src += Math.sin(k * phase) / k;
                }
                double env = Math.min(1, Math.min(i / (0.03 * FS), (len - i) / (0.05 * FS)));
                double v = f1.process(src) + 0.5 * f2.process(src) + 0.25 * f3.process(src);
                out[pos + i] += env * v;
                active[pos + i] = true;
            }
            pos += len + FS * (30 + rnd.nextInt(60)) / 1000;
            index++;
        }
        double sum = 0;
        int count = 0;
        for (int i = 0; i < n; i++) {
            if (active[i]) {
                sum += out[i] * out[i];
                count++;
            }
        }
        double scale = Math.pow(10, activeDbfs / 20) / Math.sqrt(sum / Math.max(1, count));
        for (int i = 0; i < n; i++) {
            out[i] *= scale;
        }
        return out;
    }

    /** {@code x} passé dans l'effet radio (réglages {@code s}), trame par trame comme sur le serveur. */
    static double[] effetRadio(double[] x, RadioEffect.Settings s) {
        RadioEffect fx = new RadioEffect(s, 12345);
        double[] out = new double[x.length];
        short[] frame = new short[RadioStatic.FRAME];
        for (int start = 0; start + RadioStatic.FRAME <= x.length; start += RadioStatic.FRAME) {
            for (int i = 0; i < RadioStatic.FRAME; i++) {
                frame[i] = (short) Math.max(-32768, Math.min(32767, Math.round(x[start + i] * 32768)));
            }
            fx.process(frame);
            for (int i = 0; i < RadioStatic.FRAME; i++) {
                out[start + i] = frame[i] / 32768.0;
            }
        }
        return out;
    }

    /** Sonie intégrée de la voix normale reçue par le talkie-walkie (effet radio par défaut) : la référence. */
    static double sonieVoixRadio() {
        return sonieIntegree(effetRadio(voixArtificielle(VOIX_NORMALE_DBFS, 7), RadioEffect.Settings.DEFAULT));
    }
}
