package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

/**
 * La zone limite de la partie (§ 0 bis point 3), dans chaque monde : un cercle autour de la mairie dans son monde, et
 * le même cercle ramené à l'échelle du Nether (÷ 8, au moins {@link #RAYON_NETHER_MIN} blocs) quand la mairie est à la
 * surface. Sceptique 2.4.0, point 4 : un aller-retour au Nether ne fait plus sortir de la zone. Logique pure.
 */
public final class Zone {

    public static final int RAYON_NETHER_MIN = 16;
    /** Au-delà de la limite de cette marge (téléportation, portail, réapparition), le vivant est ramené chez lui. */
    public static final int MARGE_RETOUR = 3;

    /** Un cercle à plat. */
    public record Cercle(double x, double z, double rayon) {

        public double distance(double px, double pz) {
            return Math.hypot(px - x, pz - z);
        }

        public boolean dehors(double px, double pz, double marge) {
            return distance(px, pz) > rayon + marge;
        }
    }

    private Zone() {
    }

    /**
     * Le cercle de la zone dans ce monde, ou null (pas de limite ici : l'End, un autre monde).
     *
     * @param mairie        la mairie (son monde compris)
     * @param rayon         rayon de la zone autour de la mairie
     * @param monde         le monde où se trouve le joueur
     * @param mondeNether   ce monde est un Nether
     * @param mairieSurface le monde de la mairie est une surface (pas le Nether ni l'End)
     */
    public static @Nullable Cercle cercle(Point mairie, int rayon, String monde, boolean mondeNether, boolean mairieSurface) {
        if (monde.equals(mairie.monde())) {
            return new Cercle(mairie.x(), mairie.z(), rayon);
        }
        if (mondeNether && mairieSurface) {
            return new Cercle(mairie.x() / 8.0, mairie.z() / 8.0, Math.max(RAYON_NETHER_MIN, rayon / 8.0));
        }
        return null;
    }
}
