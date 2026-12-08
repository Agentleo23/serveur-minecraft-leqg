package fr.leqg.minijeux.jeux.deathrun;

import java.util.List;
import java.util.SplittableRandom;

/**
 * Le piégeur automatique (logique pure, testée) : seul sur le parcours, ou quand le piégeur est parti, les pièges se
 * déclenchent tout seuls, au hasard, quand un coureur arrive dessus. Jamais en avance : un coureur qui attend avant la
 * zone ne déclenche rien ; et pas à tous les coups (on peut passer du premier coup).
 */
public final class Robot {

    /** Chance qu'un piège prêt se déclenche, à chaque essai (toutes les demi-secondes), quand un coureur est dessus. */
    public static final double CHANCE = 0.35;

    private final SplittableRandom r;

    public Robot(long graine) {
        this.r = new SplittableRandom(graine ^ 0x6A09E667F3BCC909L);
    }

    /**
     * Le piège à déclencher maintenant (son rang dans la liste), ou -1.
     *
     * @param pieges   les pièges
     * @param prets    pour chacun : est-il prêt ?
     * @param coureurs la position (le long du parcours) de chaque coureur encore en course
     */
    public int choisir(List<Piege> pieges, boolean[] prets, List<Double> coureurs) {
        for (int i = 0; i < pieges.size(); i++) {
            if (!prets[i]) {
                continue;
            }
            Piege p = pieges.get(i);
            for (double x : coureurs) {
                if (surLePiege(p, x)) {
                    if (r.nextDouble() < CHANCE) {
                        return i;
                    }
                    break;
                }
            }
        }
        return -1;
    }

    /** Un coureur à cette place est-il sur la zone du piège (pas avant) ? */
    public static boolean surLePiege(Piege p, double x) {
        return x >= p.x1() + 0.5 && x < p.x2() + 1;
    }
}
