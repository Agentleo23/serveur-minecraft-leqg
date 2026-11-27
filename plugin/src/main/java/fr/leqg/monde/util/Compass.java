package fr.leqg.monde.util;

/** Directions cardinales en français (Minecraft : nord = −Z, est = +X). Logique pure. */
public final class Compass {

    private static final String[] NAMES = {
            "nord", "nord-est", "est", "sud-est", "sud", "sud-ouest", "ouest", "nord-ouest"
    };

    private Compass() {
    }

    /**
     * Direction approximative pour aller d'un point à un autre.
     *
     * @param dx déplacement en X (positif = est)
     * @param dz déplacement en Z (positif = sud)
     * @return "nord", "sud-est"… ou "ici" si le déplacement est nul
     */
    public static String direction(double dx, double dz) {
        if (Math.abs(dx) < 1e-9 && Math.abs(dz) < 1e-9) {
            return "ici";
        }
        // angle 0 = nord, 90 = est (sens horaire vu du dessus)
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        int sector = (int) Math.floorMod(Math.round(angle / 45.0), 8L);
        return NAMES[sector];
    }

    /** « vers le nord-est », « vers l'est », « vers l'ouest »… (avec l'élision française). */
    public static String towards(double dx, double dz) {
        String d = direction(dx, dz);
        if (d.equals("ici")) {
            return "tout près";
        }
        return d.startsWith("est") || d.startsWith("ouest") ? "vers l'" + d : "vers le " + d;
    }

    /** Distance arrondie « parlante » (à la dizaine sous 100, à la cinquantaine au-delà). */
    public static long roundedDistance(double dx, double dz) {
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d < 100) {
            return Math.max(10, Math.round(d / 10.0) * 10);
        }
        return Math.round(d / 50.0) * 50;
    }
}
