package fr.leqg.minijeux.jeux.drapeau;

import java.util.HashSet;
import java.util.Set;

/**
 * Ce qu'on peut poser et casser sur une carte de la Capture du drapeau (logique pure, testée) : seuls les blocs posés
 * par les joueurs se cassent (la carte, jamais) ; on ne pose ni hors de la zone de jeu, ni trop haut, ni trop bas, ni
 * autour des socles (on ne mure pas un drapeau), ni dans les zones de départ.
 */
public final class Chantier {

    /** La réponse à « puis-je poser un bloc ici ? ». */
    public enum Pose { OK, TROP_HAUT, TROP_BAS, BORD, SOCLE, DEPART }

    /** Rayon (horizontal) autour d'un socle où l'on ne pose rien. */
    public static final int RAYON_SOCLE = 3;

    private final PlanDrapeau plan;
    private final Set<Long> poses = new HashSet<>();

    public Chantier(PlanDrapeau plan) {
        this.plan = plan;
    }

    public Pose peutPoser(int x, int y, int z) {
        PlanDrapeau.Zone l = plan.limite();
        if (x <= l.x1() || x >= l.x2() || z <= l.z1() || z >= l.z2()) {
            return Pose.BORD;
        }
        if (y > plan.yPoseMax()) {
            return Pose.TROP_HAUT;
        }
        if (y < plan.yPoseMin()) {
            return Pose.TROP_BAS;
        }
        for (PlanDrapeau.Base b : plan.bases()) {
            PlanDrapeau.Bloc s = b.socle();
            // au-dessus aussi, jusqu'au ciel : un toit couperait le faisceau de la balise (on ne verrait plus si le
            // drapeau est chez lui) et ferait éclater les fusées des captures sur la tête des joueurs
            if (Math.abs(x - s.x()) <= RAYON_SOCLE && Math.abs(z - s.z()) <= RAYON_SOCLE && y >= s.y() - 2) {
                return Pose.SOCLE;
            }
            if (b.depart().contient(x, y, z)) {
                return Pose.DEPART;
            }
        }
        return Pose.OK;
    }

    /** Un joueur a posé un bloc ici. */
    public void pose(int x, int y, int z) {
        poses.add(cle(x, y, z));
    }

    /** Le bloc d'ici a été cassé : true si c'était un bloc posé. */
    public boolean retire(int x, int y, int z) {
        return poses.remove(cle(x, y, z));
    }

    public boolean posee(int x, int y, int z) {
        return poses.contains(cle(x, y, z));
    }

    public int nombre() {
        return poses.size();
    }

    static long cle(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }
}
