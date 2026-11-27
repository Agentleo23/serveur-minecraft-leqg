package fr.leqg.social.voice;

/**
 * Effet « talkie-walkie » appliqué au son PCM (48 kHz, mono, 16 bits) d'un émetteur radio.
 *
 * <p>Chaîne de traitement, par échantillon :</p>
 * <ol>
 *   <li>passe-haut d'ordre 4 (2 biquads Butterworth) à ~300 Hz : plus de graves, la voix « s'amincit » ;</li>
 *   <li>passe-bas d'ordre 4 à ~3 400 Hz : la bande téléphonique classique ;</li>
 *   <li>légère bosse de « présence » vers 1,8 kHz : le timbre nasillard d'un haut-parleur de poste ;</li>
 *   <li>saturation douce (tangente hyperbolique approchée, normalisée) : grain et compression ;</li>
 *   <li>souffle discret (bruit blanc filtré en bande), présent seulement pendant la transmission ;</li>
 *   <li>passe-bas de lissage (~4,5 kHz) des harmoniques de la saturation ;</li>
 *   <li>gain de sortie puis limiteur doux : jamais d'écrêtage dur, quelle que soit l'entrée.</li>
 * </ol>
 *
 * <p>Coût mesuré : ~50 µs par trame de 20 ms (960 échantillons), négligeable devant le décodage +
 * ré-encodage Opus (~0,6 ms). Une instance par émetteur, NON thread-safe : l'appelant synchronise.</p>
 */
public final class RadioEffect {

    public static final int SAMPLE_RATE = 48_000;
    /** Marge sous le plein échelle après le limiteur (≈ −0,26 dBFS). */
    private static final double HEADROOM = 0.97;
    /** Seuil du limiteur doux : transparent en dessous. */
    private static final double KNEE = 0.85;
    /** Q d'un Butterworth d'ordre 4 découpé en deux biquads. */
    private static final double BUTTER4_Q1 = 0.5411961;
    private static final double BUTTER4_Q2 = 1.3065630;
    /** Largeur de bande du souffle. */
    private static final double NOISE_Q = 0.6;

    /**
     * Réglages (validés par {@link #sanitized()}).
     *
     * @param lowCutHz     coupure basse (Hz)
     * @param highCutHz    coupure haute (Hz)
     * @param presenceDb   bosse de présence (dB, 0 = aucune)
     * @param drive        saturation 0 (propre) … 1 (très saturé)
     * @param noise        souffle : niveau RMS relatif au plein échelle (0 = aucun, 0,004 ≈ discret)
     * @param outputGain   gain de sortie (1 = neutre)
     */
    public record Settings(double lowCutHz, double highCutHz, double presenceDb, double drive, double noise,
                           double outputGain) {

        public static final Settings DEFAULT = new Settings(300, 3400, 4, 0.4, 0.004, 1.0);

        /** Copie avec des valeurs ramenées dans des bornes sûres (jamais de NaN ni de filtre instable). */
        public Settings sanitized() {
            double low = finiteOr(lowCutHz, DEFAULT.lowCutHz);
            low = clamp(low, 50, 2000);
            double high = finiteOr(highCutHz, DEFAULT.highCutHz);
            high = clamp(high, low * 1.5, SAMPLE_RATE * 0.45);
            return new Settings(low, high, clamp(finiteOr(presenceDb, 0), -12, 12), clamp(finiteOr(drive, 0), 0, 1),
                    clamp(finiteOr(noise, 0), 0, 0.1), clamp(finiteOr(outputGain, 1), 0, 4));
        }

        private static double finiteOr(double v, double def) {
            return Double.isFinite(v) ? v : def;
        }

        private static double clamp(double v, double min, double max) {
            return Math.max(min, Math.min(max, v));
        }
    }

    private final Settings settings;
    private final Biquad hp1;
    private final Biquad hp2;
    private final Biquad lp1;
    private final Biquad lp2;
    private final Biquad presence;
    private final Biquad smooth;
    private final Biquad noiseBand;
    private final double driveFactor;
    private final double driveNorm;
    private final double noiseScale;
    private final long seed;
    private long rng;

    public RadioEffect(Settings settings) {
        this(settings, 0x9E3779B97F4A7C15L);
    }

    /** @param seed graine du générateur de souffle (déterminisme pour les tests) */
    public RadioEffect(Settings settings, long seed) {
        this.settings = (settings == null ? Settings.DEFAULT : settings).sanitized();
        Settings s = this.settings;
        this.hp1 = Biquad.highPass(SAMPLE_RATE, s.lowCutHz(), BUTTER4_Q1);
        this.hp2 = Biquad.highPass(SAMPLE_RATE, s.lowCutHz(), BUTTER4_Q2);
        this.lp1 = Biquad.lowPass(SAMPLE_RATE, s.highCutHz(), BUTTER4_Q1);
        this.lp2 = Biquad.lowPass(SAMPLE_RATE, s.highCutHz(), BUTTER4_Q2);
        double presenceHz = Math.sqrt(s.lowCutHz() * s.highCutHz()) * 1.8; // ≈ 1,8 kHz pour 300–3400 Hz
        presenceHz = Math.min(presenceHz, s.highCutHz() * 0.9);
        this.presence = Biquad.peaking(SAMPLE_RATE, presenceHz, 0.9, s.presenceDb());
        this.smooth = Biquad.lowPass(SAMPLE_RATE, Math.min(SAMPLE_RATE * 0.45, s.highCutHz() * 1.35), 0.7071);
        double noiseCenter = Math.sqrt(s.lowCutHz() * s.highCutHz());
        this.noiseBand = Biquad.bandPass(SAMPLE_RATE, noiseCenter, NOISE_Q);
        this.driveFactor = 1.0 + 4.0 * s.drive();
        this.driveNorm = 1.0 / softTanh(driveFactor);
        // bruit uniforme [-1,1) : RMS 1/√3, puis passe-bande : RMS × √(Σh²) (énergie de la réponse impulsionnelle).
        // On calibre pour que le souffle final ait exactement le niveau RMS demandé.
        double bandRms = Math.sqrt(1.0 / 3.0) * Math.sqrt(impulseEnergy(Biquad.bandPass(SAMPLE_RATE, noiseCenter, NOISE_Q)));
        this.noiseScale = s.noise() > 0 && bandRms > 0 ? s.noise() / bandRms : 0;
        this.seed = seed == 0 ? 1 : seed;
        this.rng = this.seed;
    }

    public Settings settings() {
        return settings;
    }

    /** Traite une trame EN PLACE. */
    public void process(short[] pcm) {
        if (pcm == null) {
            return;
        }
        for (int i = 0; i < pcm.length; i++) {
            double y = processSample(pcm[i] / 32768.0);
            pcm[i] = toShort(y);
        }
        endOfFrame();
    }

    /**
     * Traite un échantillon normalisé (−1…1) et renvoie la sortie normalisée, garantie finie et
     * strictement dans (−1, 1). Exposé pour les tests.
     */
    public double processSample(double x) {
        if (!Double.isFinite(x)) {
            x = 0;
        } else if (x > 4) {
            x = 4; // une entrée PCM est dans [−1, 1) : au-delà, c'est une erreur d'appel → on borne
        } else if (x < -4) {
            x = -4;
        }
        double y = hp2.process(hp1.process(x));
        y = lp2.process(lp1.process(y));
        y = presence.process(y);
        y = softTanh(driveFactor * y) * driveNorm;
        if (noiseScale > 0) {
            y += noiseBand.process(nextNoise()) * noiseScale;
        }
        y = smooth.process(y);
        y = limit(y * settings.outputGain());
        return Double.isFinite(y) ? y : 0;
    }

    /** Purge des états (à appeler à chaque fin de trame). */
    public void endOfFrame() {
        hp1.sanitize();
        hp2.sanitize();
        lp1.sanitize();
        lp2.sanitize();
        presence.sanitize();
        smooth.sanitize();
        noiseBand.sanitize();
    }

    /** Remise à zéro (début d'une nouvelle transmission). */
    public void reset() {
        hp1.reset();
        hp2.reset();
        lp1.reset();
        lp2.reset();
        presence.reset();
        smooth.reset();
        noiseBand.reset();
        rng = seed;
    }

    /** Conversion en 16 bits avec la marge : |sortie| ≤ 0,97 × 32767, donc jamais ±32767/−32768. */
    static short toShort(double y) {
        long v = Math.round(y * HEADROOM * 32767.0);
        if (v > 32766) {
            v = 32766;
        } else if (v < -32766) {
            v = -32766;
        }
        return (short) v;
    }

    /** Limiteur doux : identité sous {@link #KNEE}, puis courbe qui tend vers 1 sans jamais l'atteindre. */
    static double limit(double v) {
        double a = Math.abs(v);
        if (a <= KNEE) {
            return v;
        }
        double over = (a - KNEE) / (1 - KNEE);
        double out = KNEE + (1 - KNEE) * softTanh(over) * 0.999;
        return Math.copySign(out, v);
    }

    /**
     * Approximation rationnelle de tanh (monotone, dérivée nulle et valeur 1 en |x| = 3, puis plafond) :
     * bien plus rapide que {@link Math#tanh} et suffisante pour de la saturation.
     */
    static double softTanh(double x) {
        if (x >= 3) {
            return 1;
        }
        if (x <= -3) {
            return -1;
        }
        double x2 = x * x;
        return x * (27 + x2) / (27 + 9 * x2);
    }

    /** Σ h[n]² de la réponse impulsionnelle (gain en puissance pour un bruit blanc). */
    private static double impulseEnergy(Biquad filter) {
        double sum = 0;
        for (int n = 0; n < 8192; n++) {
            double h = filter.process(n == 0 ? 1.0 : 0.0);
            sum += h * h;
        }
        return sum;
    }

    /** xorshift64* → bruit uniforme dans [−1, 1). */
    private double nextNoise() {
        long x = rng;
        x ^= x >>> 12;
        x ^= x << 25;
        x ^= x >>> 27;
        rng = x;
        long r = x * 0x2545F4914F6CDD1DL;
        return ((r >>> 11) * 0x1.0p-53) * 2.0 - 1.0;
    }
}
