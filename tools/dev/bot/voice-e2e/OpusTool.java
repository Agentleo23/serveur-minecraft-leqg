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

/**
 * Outil de test du vocal (banc LEQG), basé sur le codec Opus « Concentus » embarqué dans le plugin
 * Simple Voice Chat (classpath : le jar voicechat-bukkit).
 *
 * <ul>
 *   <li>{@code gen <fichier> <trames>} : trames Opus de 20 ms d'un signal test 100 Hz + 1 kHz + 6 kHz ;</li>
 *   <li>{@code analyze <fichier>} : décode des trames reçues et mesure chaque raie (dBFS, Goertzel).</li>
 *   <li>{@code stats <fichier>} : décode des trames (le grésillement de la radio) sans en sauter aucune : nombre
 *       d'échantillons, niveau RMS de chaque trame et du tout, crête, part de l'énergie dans la bande 300–3 400 Hz.</li>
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
        System.out.println(String.format(Locale.ROOT, "STATS echantillons=%d rms=%.1fdBFS crete=%.3f bande=%.1f%% bas=%.1f%% haut=%.1f%%"
                        + " trames=[%s ]", len, 10 * Math.log10(Math.max(sum / Math.max(1, len), 1e-24)), peak,
                100 * in / total, 100 * low / total, 100 * high / total, frames));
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
