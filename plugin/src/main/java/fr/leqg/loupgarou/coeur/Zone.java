package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

/**
 * La zone limite de la partie (§ 0 bis point 3) : un cercle autour de la mairie, dans son monde seulement. Au Nether et
 * à l'End, pas de limite (un joueur qui y arrive par un portail ne doit jamais s'y retrouver coincé) ; au retour dans
 * le monde de la mairie, un vivant loin dehors est ramené dans la zone (sceptique 2.4.0, point 4). Logique pure.
 */
public final class Zone {

    /** Au-delà de la limite de cette marge (portail, réapparition, téléportation), le vivant est ramené. */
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

    /** Le cercle de la zone dans ce monde, ou null (pas de limite ici : Nether, End, autre monde). */
    public static @Nullable Cercle cercle(Point mairie, int rayon, String monde) {
        return monde.equals(mairie.monde()) ? new Cercle(mairie.x(), mairie.z(), rayon) : null;
    }
}
