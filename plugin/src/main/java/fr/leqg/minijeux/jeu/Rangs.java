package fr.leqg.minijeux.jeu;

/**
 * Les rangs d'élimination d'une partie (logique pure, testée) : 1 pour le premier éliminé, puis 2… Ceux éliminés au
 * même passage de la boucle de la partie (tous les 5 ticks) ont le même rang : deux joueurs qui tombent ensemble
 * finissent à égalité, au lieu que l'ordre de la boucle décide.
 */
final class Rangs {

    private int dernier;
    private long tourDernier = Long.MIN_VALUE;
    private int rangDuTour;

    /** Rang d'une élimination pendant ce passage de la boucle. */
    int elimination(long tour) {
        if (tour != tourDernier) {
            tourDernier = tour;
            rangDuTour = ++dernier;
        }
        return rangDuTour;
    }

    /** Rang d'un départ (abandon : il ne compte pas pour gagner). */
    int depart() {
        return ++dernier;
    }

    /**
     * Minimum de joueurs d'une partie : celui du jeu, ou moins si un admin l'a lancée avec moins de joueurs (pour
     * essayer seul), jamais moins d'un.
     */
    static int minimum(int duJeu, int joueurs) {
        return Math.max(1, Math.min(duJeu, joueurs));
    }
}
