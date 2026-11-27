package fr.leqg.social.voice;

/**
 * Filtre biquadratique (formules du « Audio EQ Cookbook » de R. Bristow-Johnson), forme directe
 * transposée II, en double précision. Une instance = un état : NON thread-safe (un filtre par émetteur).
 */
public final class Biquad {

    /** En dessous, l'état est remis à zéro (évite les nombres « subnormaux », très lents sur certains CPU). */
    private static final double DENORMAL = 1e-20;

    private final double b0;
    private final double b1;
    private final double b2;
    private final double a1;
    private final double a2;
    private double z1;
    private double z2;

    private Biquad(double b0, double b1, double b2, double a0, double a1, double a2) {
        this.b0 = b0 / a0;
        this.b1 = b1 / a0;
        this.b2 = b2 / a0;
        this.a1 = a1 / a0;
        this.a2 = a2 / a0;
    }

    /** Passe-bas du second ordre (Q = 0,7071 → Butterworth). */
    public static Biquad lowPass(double sampleRate, double cutoff, double q) {
        double w0 = omega(sampleRate, cutoff);
        double cos = Math.cos(w0);
        double alpha = Math.sin(w0) / (2 * q);
        return new Biquad((1 - cos) / 2, 1 - cos, (1 - cos) / 2, 1 + alpha, -2 * cos, 1 - alpha);
    }

    /** Passe-haut du second ordre. */
    public static Biquad highPass(double sampleRate, double cutoff, double q) {
        double w0 = omega(sampleRate, cutoff);
        double cos = Math.cos(w0);
        double alpha = Math.sin(w0) / (2 * q);
        return new Biquad((1 + cos) / 2, -(1 + cos), (1 + cos) / 2, 1 + alpha, -2 * cos, 1 - alpha);
    }

    /** Passe-bande (gain de crête 0 dB). */
    public static Biquad bandPass(double sampleRate, double center, double q) {
        double w0 = omega(sampleRate, center);
        double cos = Math.cos(w0);
        double alpha = Math.sin(w0) / (2 * q);
        return new Biquad(alpha, 0, -alpha, 1 + alpha, -2 * cos, 1 - alpha);
    }

    /** Correcteur en cloche (« présence ») : +gainDb autour de {@code center}. */
    public static Biquad peaking(double sampleRate, double center, double q, double gainDb) {
        double w0 = omega(sampleRate, center);
        double cos = Math.cos(w0);
        double alpha = Math.sin(w0) / (2 * q);
        double a = Math.pow(10, gainDb / 40);
        return new Biquad(1 + alpha * a, -2 * cos, 1 - alpha * a, 1 + alpha / a, -2 * cos, 1 - alpha / a);
    }

    private static double omega(double sampleRate, double frequency) {
        if (!(sampleRate > 0) || !(frequency > 0) || frequency >= sampleRate / 2) {
            throw new IllegalArgumentException("fréquence de filtre invalide : " + frequency + " Hz à " + sampleRate + " Hz");
        }
        return 2 * Math.PI * frequency / sampleRate;
    }

    /** Filtre un échantillon. */
    public double process(double x) {
        double y = b0 * x + z1;
        z1 = b1 * x - a1 * y + z2;
        z2 = b2 * x - a2 * y;
        return y;
    }

    /** À appeler de temps en temps (ex. fin de trame) : purge les subnormaux et répare un état non fini. */
    public void sanitize() {
        if (!Double.isFinite(z1) || !Double.isFinite(z2)) {
            reset();
            return;
        }
        if (Math.abs(z1) < DENORMAL) {
            z1 = 0;
        }
        if (Math.abs(z2) < DENORMAL) {
            z2 = 0;
        }
    }

    public void reset() {
        z1 = 0;
        z2 = 0;
    }

    /** Gain théorique (amplitude) du filtre à la fréquence {@code f} — utile aux tests. */
    public double magnitudeAt(double sampleRate, double f) {
        double w = 2 * Math.PI * f / sampleRate;
        // H(e^jw) = (b0 + b1 e^-jw + b2 e^-2jw) / (1 + a1 e^-jw + a2 e^-2jw)
        double cr1 = Math.cos(w);
        double ci1 = -Math.sin(w);
        double cr2 = Math.cos(2 * w);
        double ci2 = -Math.sin(2 * w);
        double nr = b0 + b1 * cr1 + b2 * cr2;
        double ni = b1 * ci1 + b2 * ci2;
        double dr = 1 + a1 * cr1 + a2 * cr2;
        double di = a1 * ci1 + a2 * ci2;
        return Math.sqrt((nr * nr + ni * ni) / (dr * dr + di * di));
    }
}
