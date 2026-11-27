package fr.leqg.brume;

/** Calculs de la bordure du Nether (purs, testés par JUnit). */
public final class NetherMath {

    /** Plus petite bordure acceptée (blocs de côté). */
    public static final double MIN_SIZE = 32;

    private NetherMath() {
    }

    /**
     * Taille initiale de la bordure (centrée en 0,0) : au moins {@code min}, assez grande pour englober
     * la forteresse (fx, fz) avec {@code margin} blocs tout autour, au plus {@code max}.
     *
     * @param fortress {x, z} de la forteresse la plus proche de (0, 0), ou null si aucune n'a été trouvée
     */
    public static double initialSize(double min, int[] fortress, double margin, double max) {
        double size = Math.max(MIN_SIZE, min);
        if (fortress != null && fortress.length >= 2) {
            double far = Math.max(Math.abs((double) fortress[0]), Math.abs((double) fortress[1]));
            size = Math.max(size, 2.0 * (far + Math.max(0, margin)));
        }
        return Math.min(size, Math.max(MIN_SIZE, max));
    }

    /** Nouvelle taille après un agrandissement (plafonnée). */
    public static double grow(double current, double step, double max) {
        return Math.min(Math.max(MIN_SIZE, max), Math.max(MIN_SIZE, current) + Math.max(0, step));
    }
}
