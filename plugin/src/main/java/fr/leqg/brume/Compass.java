package fr.leqg.brume;

/**
 * Points cardinaux en français (8 directions). Nord = -Z, Est = +X.
 */
public final class Compass {

    /** Dans l'ordre trigonométrique en partant de l'est (0°), pas de 45°. */
    private static final String[] NAMES = {
            "est", "nord-est", "nord", "nord-ouest", "ouest", "sud-ouest", "sud", "sud-est"
    };
    private static final String[] WITH_ARTICLE = {
            "l'est", "le nord-est", "le nord", "le nord-ouest", "l'ouest", "le sud-ouest", "le sud", "le sud-est"
    };
    private static final String[] LOCATIVE = {
            "à l'est", "au nord-est", "au nord", "au nord-ouest", "à l'ouest", "au sud-ouest", "au sud", "au sud-est"
    };

    private Compass() {
    }

    /** Index 0..7 de la direction (dx vers l'est, dz vers le sud), ou -1 si (0, 0). */
    public static int index(double dx, double dz) {
        if (dx == 0 && dz == 0) {
            return -1;
        }
        double deg = Math.toDegrees(Math.atan2(-dz, dx)); // 0 = est, 90 = nord
        int i = (int) Math.round(deg / 45.0);
        return Math.floorMod(i, 8);
    }

    /** « nord-est », « sud »… ; null si (0, 0). */
    public static String name(double dx, double dz) {
        int i = index(dx, dz);
        return i < 0 ? null : NAMES[i];
    }

    /** « le nord-est », « l'ouest »… ; null si (0, 0). */
    public static String withArticle(double dx, double dz) {
        int i = index(dx, dz);
        return i < 0 ? null : WITH_ARTICLE[i];
    }

    /** « au nord-est », « à l'ouest »… (pour « au nord-est du Sanctuaire ») ; null si (0, 0). */
    public static String locative(double dx, double dz) {
        int i = index(dx, dz);
        return i < 0 ? null : LOCATIVE[i];
    }
}
