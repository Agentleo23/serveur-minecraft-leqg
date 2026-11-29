package fr.leqg.minijeux.jeux.bedwars;

/**
 * Comment les joueurs se répartissent en équipes (logique pure, testée) : autant d'équipes qu'il en faut pour que
 * chacune ait {@code parEquipe} joueurs (au moins deux équipes dès qu'on est deux, six au plus) ; les joueurs, dans
 * l'ordre de la file, vont à la Rouge, la Bleue, la Verte… puis on recommence (équipes équilibrées à un joueur près).
 * Seul, on s'entraîne : une seule équipe.
 */
public final class Repartition {

    private Repartition() {
    }

    public static int nombreEquipes(int joueurs, int parEquipe) {
        if (joueurs <= 1) {
            return 1;
        }
        int p = Math.max(1, parEquipe);
        int n = (joueurs + p - 1) / p;
        return Math.max(2, Math.min(Equipe.MAX, n));
    }

    /** L'équipe du joueur arrivé {@code numero}-ième (0 = le premier). */
    public static Equipe equipe(int numero, int equipes) {
        return Equipe.values()[Math.floorMod(numero, Math.max(1, Math.min(Equipe.MAX, equipes)))];
    }
}
