package fr.leqg.minijeux.jeux.lemur;

import java.util.SplittableRandom;

/**
 * Le rythme des vagues (logique pure, testée) : la vitesse des murs, le nombre de places dans les trous, d'où vient
 * le mur, et quand il en vient deux à la suite.
 */
public final class Vagues {

    /** Les murs viennent de côtés différents à partir de cette vague. */
    public static final int COTES_DES = 7;
    /** Des murs doubles à partir de cette vague. */
    public static final int DOUBLES_DES = 5;
    /** L'écart de base entre les deux murs d'une vague double (blocs), plus un bloc par bloc/s de vitesse. */
    public static final int ECART_DOUBLE = 7;

    private Vagues() {
    }

    /** La vitesse des murs de cette vague (blocs par seconde) ; à l'entraînement, toujours la même. */
    public static double vitesse(ReglagesLeMur r, int vague, boolean aSauter, boolean solo) {
        if (solo) {
            return Math.min(ReglagesLeMur.VITESSE_ENTRAINEMENT, ReglagesLeMur.VITESSE_SAUT);
        }
        return vitesse(r, vague, aSauter);
    }

    /** La vitesse des murs de cette vague (blocs par seconde). */
    public static double vitesse(ReglagesLeMur r, int vague, boolean aSauter) {
        double v = Math.min(r.vitesseMax(), r.vitesseDepart() + r.vitesseEnPlus() * Math.max(0, vague - 1));
        return aSauter ? Math.min(v, Math.max(r.vitesseDepart(), ReglagesLeMur.VITESSE_SAUT)) : v;
    }

    /**
     * Les places voulues dans un mur de cette vague : seul, une ; au début, une de plus que de joueurs ; à partir de la
     * vague {@code serreDes}, une vague sur deux une de moins (on se pousse !) et l'autre juste autant (personne n'est
     * de trop, mais il faut trouver sa place) : la partie ne s'arrête pas d'un coup. Jamais plus que le plateau n'a de
     * colonnes.
     */
    public static int places(int vague, int vivants, boolean solo, int serreDes, int colonnes) {
        if (solo) {
            return 1;
        }
        int p = vague < serreDes ? vivants + 1 : (vague - serreDes) % 2 == 0 ? vivants - 1 : vivants;
        return Math.max(1, Math.min(colonnes, p));
    }

    /** D'où vient le mur de cette vague (au début, toujours du même côté ; vers la fin, de partout). */
    public static Sens sens(SplittableRandom rng, int vague, Sens habituel, boolean solo) {
        if (solo || vague < COTES_DES) {
            return habituel;
        }
        int chances = vague < COTES_DES + 3 ? 40 : 60;
        if (rng.nextInt(100) >= chances) {
            return habituel;
        }
        Sens[] all = Sens.values();
        Sens s;
        do {
            s = all[rng.nextInt(all.length)];
        } while (s == habituel);
        return s;
    }

    /** Deux murs à la suite à cette vague ? */
    public static boolean double_(SplittableRandom rng, int vague, boolean solo) {
        if (solo || vague < DOUBLES_DES) {
            return false;
        }
        return rng.nextInt(100) < (vague < DOUBLES_DES + 4 ? 25 : 40);
    }

    /** L'écart entre les deux murs d'une vague double (blocs) : assez pour changer de trou. */
    public static int ecartDouble(double vitesse) {
        return ECART_DOUBLE + (int) Math.round(vitesse);
    }
}
