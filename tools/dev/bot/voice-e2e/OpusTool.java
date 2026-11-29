import de.maxhenkel.voicechat.concentus.OpusApplication;
import de.maxhenkel.voicechat.concentus.OpusDecoder;
import de.maxhenkel.voicechat.concentus.OpusEncoder;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Outil de test du vocal (banc LEQG), basé sur le codec Opus « Concentus » embarqué dans le plugin
 * Simple Voice Chat (classpath : le jar voicechat-bukkit).
 *
 * <ul>
 *   <li>{@code gen <fichier> <trames>} : trames Opus de 20 ms d'un signal test 100 Hz + 1 kHz + 6 kHz ;</li>
 *   <li>{@code analyze <fichier>} : décode des trames reçues et mesure chaque raie (dBFS, Goertzel).</li>
 *   <li>{@code stats <fichier>} : décode des trames (les sons de début et de fin de la radio, la voix) sans en
 *       sauter aucune : nombre d'échantillons, niveau RMS de chaque trame et du tout, crête, part de l'énergie dans la
 *       bande 300–3 400 Hz, et la sonie (pondération K de l'UIT-R BS.1770) : celle de la tranche de 100 ms la plus
 *       forte ({@code sonie}) et la sonie intégrée de la norme ({@code integree}), comme MesureSonore dans les tests
 *       du plugin ;</li>
 *   <li>{@code voix <fichier> <secondes>} : trames Opus d'une voix artificielle (voyelles, consonnes, syllabes, la même
 *       recette que MesureSonore.voixArtificielle), niveau actif −20 dBFS : une voix normale dans le micro.</li>
 * </ul>
 * Format de fichier : int nombre, puis (int longueur, octets) par trame.
 */
public class OpusTool {

    static final int FS = 48000;
    static final int FRAME = 960;
    static final double[] TONES = {100, 1000, 6000};

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "gen" -> gen(args[1], Integer.parseInt(args[2]));
            case "analyze" -> analyze(args[1]);
            case "stats" -> stats(args[1]);
            case "voix" -> voix(args[1], Integer.parseInt(args[2]));
            default -> throw new IllegalArgumentException(args[0]);
        }
    }

    static void gen(String file, int frames) throws Exception {
        OpusEncoder enc = new OpusEncoder(FS, 1, OpusApplication.OPUS_APPLICATION_VOIP);
        enc.setBitrate(64000); // assez de débit pour garder la bande complète (6 kHz intact)
        short[] pcm = new short[FRAME];
        byte[] out = new byte[1276];
        try (DataOutputStream dos = new DataOutputStream(new FileOutputStream(file))) {
            dos.writeInt(frames);
            for (int f = 0; f < frames; f++) {
                for (int i = 0; i < FRAME; i++) {
                    double t = (f * FRAME + i) / (double) FS;
                    double v = 0;
                    for (double tone : TONES) {
                        v += 0.2 * Math.sin(2 * Math.PI * tone * t);
                    }
                    pcm[i] = (short) Math.round(v * 32767);
                }
                int n = enc.encode(pcm, 0, FRAME, out, 0, out.length);
                dos.writeInt(n);
                dos.write(out, 0, n);
            }
        }
        System.out.println("OK " + frames + " trames écrites dans " + file);
    }

    static void analyze(String file) throws Exception {
        List<byte[]> packets = new ArrayList<>();
        try (DataInputStream dis = new DataInputStream(new FileInputStream(file))) {
            int count = dis.readInt();
            for (int i = 0; i < count; i++) {
                byte[] b = new byte[dis.readInt()];
                dis.readFully(b);
                packets.add(b);
            }
        } catch (IOException e) {
            System.out.println("ERREUR lecture : " + e);
            return;
        }
        OpusDecoder dec = new OpusDecoder(FS, 1);
        List<Short> all = new ArrayList<>();
        short[] buf = new short[FRAME * 6];
        int empty = 0;
        for (byte[] p : packets) {
            if (p.length == 0) {
                empty++;
                continue;
            }
            int n = dec.decode(p, 0, p.length, buf, 0, FRAME, false);
            for (int i = 0; i < n; i++) {
                all.add(buf[i]);
            }
        }
        // on ignore les 10 premières trames (démarrage des filtres et du codec)
        int skip = Math.min(all.size(), FRAME * 10);
        int len = all.size() - skip;
        double[] x = new double[len];
        for (int i = 0; i < len; i++) {
            x[i] = all.get(skip + i) / 32768.0;
        }
        StringBuilder sb = new StringBuilder("TRAMES " + packets.size() + " (vides " + empty + ")");
        for (double tone : TONES) {
            sb.append(String.format(Locale.ROOT, " | %.0fHz=%.1fdBFS", tone, goertzelDb(x, tone)));
        }
        System.out.println(sb);
    }

    static void stats(String file) throws Exception {
        List<byte[]> packets = new ArrayList<>();
        try (DataInputStream dis = new DataInputStream(new FileInputStream(file))) {
            int count = dis.readInt();
            for (int i = 0; i < count; i++) {
                byte[] b = new byte[dis.readInt()];
                dis.readFully(b);
                packets.add(b);
            }
        }
        OpusDecoder dec = new OpusDecoder(FS, 1);
        List<Double> all = new ArrayList<>();
        StringBuilder frames = new StringBuilder();
        short[] buf = new short[FRAME * 6];
        for (byte[] p : packets) {
            if (p.length == 0) {
                continue;
            }
            int n = dec.decode(p, 0, p.length, buf, 0, FRAME, false);
            double sum = 0;
            for (int i = 0; i < n; i++) {
                double v = buf[i] / 32768.0;
                all.add(v);
                sum += v * v;
            }
            frames.append(String.format(Locale.ROOT, " %.1f", 10 * Math.log10(Math.max(sum / Math.max(1, n), 1e-24))));
        }
        int len = all.size();
        double sum = 0;
        double peak = 0;
        for (double v : all) {
            sum += v * v;
            peak = Math.max(peak, Math.abs(v));
        }
        // part de l'énergie par bande (DFT par pas de 25 Hz)
        double in = 0;
        double low = 0;
        double high = 0;
        for (double f = 25; f < FS / 2.0; f += 25) {
            double w = 2 * Math.PI * f / FS;
            double re = 0;
            double im = 0;
            for (int i = 0; i < len; i++) {
                re += all.get(i) * Math.cos(w * i);
                im -= all.get(i) * Math.sin(w * i);
            }
            double pw = re * re + im * im;
            if (f < 300) {
                low += pw;
            } else if (f <= 3400) {
                in += pw;
            } else {
                high += pw;
            }
        }
        double total = Math.max(in + low + high, 1e-30);
        double[] x = new double[len];
        for (int i = 0; i < len; i++) {
            x[i] = all.get(i);
        }
        System.out.println(String.format(Locale.ROOT, "STATS echantillons=%d rms=%.1fdBFS crete=%.3f bande=%.1f%% bas=%.1f%% haut=%.1f%%"
                        + " trames=[%s ] sonie=%.1fLUFS integree=%.1fLUFS", len, 10 * Math.log10(Math.max(sum / Math.max(1, len), 1e-24)), peak,
                100 * in / total, 100 * low / total, 100 * high / total, frames, sonieMax(x), sonieIntegree(x)));
    }

    // ── sonie (UIT-R BS.1770-4 : pondération K, coefficients de la norme pour 48 kHz) ──

    static double[] ponderationK(double[] x) {
        double[] y = biquad(x, 1.53512485958697, -2.69169618940638, 1.19839281085285, -1.69065929318241, 0.73248077421585);
        return biquad(y, 1.0, -2.0, 1.0, -1.99004745483398, 0.99007225036621);
    }

    static double[] biquad(double[] x, double b0, double b1, double b2, double a1, double a2) {
        double[] y = new double[x.length];
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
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

    static double lufs(double meanSquare) {
        return -0.691 + 10 * Math.log10(Math.max(meanSquare, 1e-24));
    }

    static double meanSquare(double[] k, int from, int to) {
        double s = 0;
        for (int i = from; i < to; i++) {
            s += k[i] * k[i];
        }
        return s / Math.max(1, to - from);
    }

    /** Sonie de la tranche de 100 ms la plus forte (pas de 5 ms). */
    static double sonieMax(double[] x) {
        double[] k = ponderationK(x);
        int win = FS / 10;
        if (k.length <= win) {
            return lufs(meanSquare(k, 0, k.length) * k.length / win);
        }
        double best = -200;
        for (int start = 0; start + win <= k.length; start += FS / 200) {
            best = Math.max(best, lufs(meanSquare(k, start, start + win)));
        }
        return best;
    }

    /** Sonie intégrée : blocs de 400 ms tous les 100 ms, portes −70 puis −10 sous la moyenne (−200 : trop court). */
    static double sonieIntegree(double[] x) {
        double[] k = ponderationK(x);
        List<Double> blocks = new ArrayList<>();
        for (int start = 0; start + FS * 4 / 10 <= k.length; start += FS / 10) {
            blocks.add(meanSquare(k, start, start + FS * 4 / 10));
        }
        double sum = 0;
        int count = 0;
        for (double b : blocks) {
            if (lufs(b) > -70) {
                sum += b;
                count++;
            }
        }
        if (count == 0) {
            return -200;
        }
        double relative = lufs(sum / count) - 10;
        sum = 0;
        count = 0;
        for (double b : blocks) {
            if (lufs(b) > -70 && lufs(b) > relative) {
                sum += b;
                count++;
            }
        }
        return count == 0 ? -200 : lufs(sum / count);
    }

    // ── voix artificielle (même recette que MesureSonore.voixArtificielle, dans les tests du plugin) ──

    /** Passe-bande et passe-haut du « Audio EQ Cookbook » (comme Biquad.java du plugin), état compris. */
    static final class Filtre {
        final double b0, b1, b2, a1, a2;
        double z1, z2;

        Filtre(double b0, double b1, double b2, double a0, double a1, double a2) {
            this.b0 = b0 / a0;
            this.b1 = b1 / a0;
            this.b2 = b2 / a0;
            this.a1 = a1 / a0;
            this.a2 = a2 / a0;
        }

        static Filtre bande(double f, double q) {
            double w = 2 * Math.PI * f / FS, alpha = Math.sin(w) / (2 * q);
            return new Filtre(alpha, 0, -alpha, 1 + alpha, -2 * Math.cos(w), 1 - alpha);
        }

        static Filtre passeHaut(double f, double q) {
            double w = 2 * Math.PI * f / FS, cos = Math.cos(w), alpha = Math.sin(w) / (2 * q);
            return new Filtre((1 + cos) / 2, -(1 + cos), (1 + cos) / 2, 1 + alpha, -2 * cos, 1 - alpha);
        }

        double process(double x) {
            double y = b0 * x + z1;
            z1 = b1 * x - a1 * y + z2;
            z2 = b2 * x - a2 * y;
            return y;
        }
    }

    static void voix(String file, int seconds) throws Exception {
        int n = seconds * FS;
        double[] out = new double[n];
        boolean[] active = new boolean[n];
        Random rnd = new Random(7);
        double[][] voyelles = {{730, 1090, 2440}, {270, 2290, 3010}, {300, 870, 2240}, {530, 1840, 2480}, {570, 840, 2410}};
        int pos = FS / 20;
        int index = 0;
        double phase = 0;
        while (pos < n - FS / 4) {
            if (index % 3 == 1) {
                int len = FS * (60 + rnd.nextInt(41)) / 1000;
                Filtre hp = Filtre.passeHaut(3000 + rnd.nextInt(1500), 0.7071);
                for (int i = 0; i < len && pos + i < n; i++) {
                    out[pos + i] += 0.25 * Math.sin(Math.PI * i / len) * hp.process(rnd.nextDouble() * 2 - 1);
                    active[pos + i] = true;
                }
                pos += len;
            }
            int len = FS * (160 + rnd.nextInt(81)) / 1000;
            double[] f = voyelles[index % voyelles.length];
            Filtre f1 = Filtre.bande(f[0], 5), f2 = Filtre.bande(f[1], 8), f3 = Filtre.bande(f[2], 10);
            for (int i = 0; i < len && pos + i < n; i++) {
                double t = (pos + i) / (double) FS;
                double f0 = 125 + 18 * Math.sin(2 * Math.PI * 0.45 * t) + 6 * Math.sin(2 * Math.PI * 3.1 * t);
                phase += 2 * Math.PI * f0 / FS;
                double src = 0;
                int harmonics = (int) (4000 / f0);
                for (int k = 1; k <= harmonics; k++) {
                    src += Math.sin(k * phase) / k;
                }
                double env = Math.min(1, Math.min(i / (0.03 * FS), (len - i) / (0.05 * FS)));
                out[pos + i] += env * (f1.process(src) + 0.5 * f2.process(src) + 0.25 * f3.process(src));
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
        double scale = Math.pow(10, -20 / 20.0) / Math.sqrt(sum / Math.max(1, count));
        OpusEncoder enc = new OpusEncoder(FS, 1, OpusApplication.OPUS_APPLICATION_VOIP);
        enc.setBitrate(32000);
        short[] pcm = new short[FRAME];
        byte[] buf = new byte[1276];
        int frames = n / FRAME;
        try (DataOutputStream dos = new DataOutputStream(new FileOutputStream(file))) {
            dos.writeInt(frames);
            for (int fr = 0; fr < frames; fr++) {
                for (int i = 0; i < FRAME; i++) {
                    pcm[i] = (short) Math.max(-32768, Math.min(32767, Math.round(out[fr * FRAME + i] * scale * 32768)));
                }
                int len = enc.encode(pcm, 0, FRAME, buf, 0, buf.length);
                dos.writeInt(len);
                dos.write(buf, 0, len);
            }
        }
        System.out.println("OK " + frames + " trames de voix artificielle (−20 dBFS) écrites dans " + file);
    }

    /** Amplitude d'une raie en dBFS (fenêtre de Hann). */
    static double goertzelDb(double[] x, double f) {
        int n = x.length;
        if (n == 0) {
            return -999;
        }
        double w = 2 * Math.PI * f / FS;
        double coeff = 2 * Math.cos(w);
        double s1 = 0;
        double s2 = 0;
        double winSum = 0;
        for (int i = 0; i < n; i++) {
            double win = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (n - 1));
            winSum += win;
            double s = x[i] * win + coeff * s1 - s2;
            s2 = s1;
            s1 = s;
        }
        double power = s1 * s1 + s2 * s2 - coeff * s1 * s2;
        double amp = 2 * Math.sqrt(Math.max(power, 0)) / winSum;
        return 20 * Math.log10(Math.max(amp, 1e-12));
    }
}
