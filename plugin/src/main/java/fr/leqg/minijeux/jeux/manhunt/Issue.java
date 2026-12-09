package fr.leqg.minijeux.jeux.manhunt;

import org.jetbrains.annotations.Nullable;

/** Qui gagne le Manhunt (logique pure, testée). */
public enum Issue {
    /** Le dragon est mort : les coureurs gagnent. */
    COUREURS,
    /** Plus aucun coureur en course (ou le temps limite) : les chasseurs gagnent. */
    CHASSEURS,
    /** Tous les chasseurs sont partis : les coureurs gagnent par forfait. */
    FORFAIT_CHASSEURS,
    /** Seul, le coureur est mort : l'entraînement est fini. */
    ENTRAINEMENT_FINI;

    /**
     * @param dragonMort       le dragon de l'End de la partie est mort
     * @param coureursEnCourse coureurs encore en course (les déconnectés qui gardent leur place comptent)
     * @param chasseursLa      chasseurs encore dans la partie (pas partis)
     * @param seul             entraînement (un seul joueur, sans chasseur)
     * @return null tant que la partie continue
     */
    public static @Nullable Issue fin(boolean dragonMort, int coureursEnCourse, int chasseursLa, boolean seul) {
        if (dragonMort) {
            return COUREURS;
        }
        if (coureursEnCourse <= 0) {
            return seul ? ENTRAINEMENT_FINI : CHASSEURS;
        }
        if (!seul && chasseursLa <= 0) {
            return FORFAIT_CHASSEURS;
        }
        return null;
    }

    /** Les coureurs ont-ils gagné ? */
    public boolean coureursGagnent() {
        return this == COUREURS || this == FORFAIT_CHASSEURS;
    }
}
