package fr.leqg.social.voice;

/**
 * Grésillement de talkie-walkie, calculé en Java pur (PCM 48 kHz, mono, 16 bits, trames de 20 ms). C'était le son de
 * la radio en 2.1.0 et 2.2.0 ; depuis la 2.2.1, ce sont de vrais enregistrements ({@link RadioClips}) : ce
 * grésillement est désactivé par défaut (voix.yml, {@code radio.gresillement}) et sert de secours si un fichier son
 * manque. Deux bruits :
 * <ul>
 *   <li>le « kshh » bref d'OUVERTURE, juste avant la première trame de voix ;</li>
 *   <li>le « kshhhh » de FERMETURE (la « queue de squelch » : le souffle qui coupe quand l'émetteur lâche le
 *       bouton), juste après la dernière trame de voix.</li>
 * </ul>
 *
 * <p>Un bruit blanc passe dans la même bande que l'effet radio de la voix ({@link RadioEffect} : passe-haut et
 * passe-bas d'ordre 4, 300–3 400 Hz par défaut), puis une enveloppe : attaque de quelques millisecondes, court
 * plateau, décroissance exponentielle rapide et fondu final (aucun clic au début ni à la fin). Le niveau du plateau
 * est calibré en RMS ({@link #FULL_RMS} × volume) ; un limiteur doux et une marge sous le plein échelle garantissent
 * qu'aucun échantillon n'est écrêté, quel que soit le réglage.</p>
 *
 * <p>Logique pure et déterministe (même graine → mêmes échantillons), testée unitairement. Coût : ~10 000
 * échantillons pour une fermeture de 200 ms, négligeable devant l'encodage Opus.</p>
 */
public final class RadioStatic {

    /** Taille d'une trame Simple Voice Chat : 20 ms à 48 kHz. */
    public static final int FRAME = 960;
    /** Échantillons par milliseconde. */
    static final int PER_MS = RadioEffect.SAMPLE_RATE / 1000;
    /**
     * RMS du plateau pour un volume de 1 : −12 dBFS. Mesuré en sonie (RadioClipsTest), le volume 0,68 sonne comme une
     * voix normale reçue par la radio, 0,35 (le défaut de la 2.1.0) 6 dB plus bas, 0,12 (le défaut depuis la 2.2.1)
     * 15 dB plus bas, comme les sons enregistrés.
     */
    public static final double FULL_RMS = 0.25;
    /** Durées maximales (ms), aussi bornées dans voix.yml. */
    public static final int MAX_OPEN_MS = 200;
    public static final int MAX_CLOSE_MS = 500;
    private static final double BUTTER4_Q1 = 0.5411961;
    private static final double BUTTER4_Q2 = 1.3065630;
    /** Échantillons de bruit passés dans les filtres avant le début (leur régime transitoire n'est pas entendu). */
    private static final int PRE_ROLL = 480;

    /**
     * Réglages (voix.yml, {@code radio.gresillement}).
     *
     * @param enabled actif
     * @param openMs  durée du « kshh » d'ouverture (0 = aucun)
     * @param closeMs durée du « kshhhh » de fermeture (0 = aucun)
     * @param volume  0 (muet) à 1 (plateau à {@link #FULL_RMS} RMS)
     */
    public record Settings(boolean enabled, int openMs, int closeMs, double volume) {

        /** Réglages par défaut de voix.yml depuis la 2.2.1 : désactivé, et 0,12 s'il est remis (0,35 avant). */
        public static final Settings DEFAULT = new Settings(false, 80, 200, 0.12);
        public static final Settings OFF = new Settings(false, 0, 0, 0);

        public Settings {
            openMs = Math.max(0, Math.min(MAX_OPEN_MS, openMs));
            closeMs = Math.max(0, Math.min(MAX_CLOSE_MS, closeMs));
            volume = Double.isFinite(volume) ? Math.max(0, Math.min(1, volume)) : 0;
        }

        /** Un « kshh » d'ouverture est à envoyer. */
        public boolean opens() {
            return enabled && openMs > 0 && volume > 0;
        }

        /** Un « kshhhh » de fermeture est à envoyer. */
        public boolean closes() {
            return enabled && closeMs > 0 && volume > 0;
        }
    }

    private RadioStatic() {
    }

    /** Nombre de trames de 20 ms pour {@code ms} millisecondes (arrondi au-dessus ; 0 pour 0). */
    public static int frames(int ms) {
        return ms <= 0 ? 0 : (ms * PER_MS + FRAME - 1) / FRAME;
    }

    /** « kshh » d'ouverture : attaque 2 ms, plateau, décroissance rapide (−30 dB à la fin). */
    public static short[][] opening(Settings s, RadioEffect.Settings band, long seed) {
        return s == null || !s.opens() ? new short[0][] : burst(s.openMs(), s.volume(), band, seed, 2.0, 0.35, 30);
    }

    /** « kshhhh » de fermeture (queue de squelch) : attaque 3 ms, court plateau, décroissance rapide (−40 dB). */
    public static short[][] closing(Settings s, RadioEffect.Settings band, long seed) {
        return s == null || !s.closes() ? new short[0][] : burst(s.closeMs(), s.volume(), band, seed, 3.0, 0.2, 40);
    }

    /**
     * Une bouffée de bruit filtré en bande, découpée en trames (la dernière complétée par du silence).
     *
     * @param ms        durée du son (le reste de la dernière trame est silencieux)
     * @param volume    0 à 1
     * @param band      bande de l'effet radio (coupures basse et haute)
     * @param seed      graine du bruit
     * @param attackMs  montée linéaire
     * @param hold      part de la durée au niveau plein (après l'attaque)
     * @param decayDb   atténuation atteinte à la fin de la décroissance exponentielle
     */
    static short[][] burst(int ms, double volume, RadioEffect.Settings band, long seed, double attackMs, double hold,
                           double decayDb) {
        int length = Math.max(0, ms) * PER_MS;
        int count = frames(ms);
        short[][] out = new short[count][FRAME];
        if (length == 0 || !(volume > 0)) {
            return out;
        }
        RadioEffect.Settings b = (band == null ? RadioEffect.Settings.DEFAULT : band).sanitized();
        double[] noise = bandNoise(length, b.lowCutHz(), b.highCutHz(), seed);
        double rms = rms(noise);
        double scale = rms > 0 ? volume * FULL_RMS / rms : 0;
        int attack = Math.max(1, (int) Math.round(attackMs * PER_MS));
        int plateauEnd = Math.min(length, attack + (int) Math.round(hold * length));
        int fade = Math.min(3 * PER_MS, length / 4); // 3 ms de fondu final : la fin tombe exactement à zéro
        double tau = Math.max(1, length - plateauEnd) / (decayDb / 20.0 * Math.log(10));
        for (int i = 0; i < length; i++) {
            double env;
            if (i < attack) {
                env = (i + 1) / (double) attack;
            } else if (i < plateauEnd) {
                env = 1;
            } else {
                env = Math.exp(-(i - plateauEnd) / tau);
            }
            int fromEnd = length - 1 - i;
            if (fromEnd < fade) {
                env *= fromEnd / (double) fade;
            }
            out[i / FRAME][i % FRAME] = RadioEffect.toShort(RadioEffect.limit(noise[i] * scale * env));
        }
        return out;
    }

    /**
     * Bruit blanc uniforme passé dans la chaîne de filtres de {@link RadioEffect} : passe-haut et passe-bas d'ordre 4
     * (Butterworth), puis le même passe-bas de lissage (coupure haute × 1,35).
     */
    static double[] bandNoise(int length, double lowHz, double highHz, long seed) {
        Biquad hp1 = Biquad.highPass(RadioEffect.SAMPLE_RATE, lowHz, BUTTER4_Q1);
        Biquad hp2 = Biquad.highPass(RadioEffect.SAMPLE_RATE, lowHz, BUTTER4_Q2);
        Biquad lp1 = Biquad.lowPass(RadioEffect.SAMPLE_RATE, highHz, BUTTER4_Q1);
        Biquad lp2 = Biquad.lowPass(RadioEffect.SAMPLE_RATE, highHz, BUTTER4_Q2);
        Biquad smooth = Biquad.lowPass(RadioEffect.SAMPLE_RATE, Math.min(RadioEffect.SAMPLE_RATE * 0.45, highHz * 1.35), 0.7071);
        long rng = seed == 0 ? 0x9E3779B97F4A7C15L : seed;
        double[] out = new double[length];
        for (int i = -PRE_ROLL; i < length; i++) {
            rng ^= rng >>> 12;
            rng ^= rng << 25;
            rng ^= rng >>> 27;
            double white = (((rng * 0x2545F4914F6CDD1DL) >>> 11) * 0x1.0p-53) * 2.0 - 1.0;
            double y = smooth.process(lp2.process(lp1.process(hp2.process(hp1.process(white)))));
            if (i >= 0) {
                out[i] = y;
            }
        }
        return out;
    }

    static double rms(double[] x) {
        double sum = 0;
        for (double v : x) {
            sum += v * v;
        }
        return x.length == 0 ? 0 : Math.sqrt(sum / x.length);
    }
}
