package fr.leqg.minijeux.jeux.bedwars;

/**
 * Comment les joueurs se répartissent en équipes (logique pure, testée) : autant d'équipes qu'il en faut pour que
 * chacune ait {@code parEquipe} joueurs (au moins deux équipes dès qu'on est deux) ; s'il faudrait plus d'équipes que
 * la carte n'a de bases, les équipes grossissent (16 joueurs sur les 8 bases de la grande carte : 8 équipes de deux ;
 * 10 joueurs : 5 équipes de deux). Les joueurs, dans l'ordre de la file, vont à la Rouge, la Bleue, la Verte… puis on
 * recommence (équipes équilibrées à un joueur près). Seul, on s'entraîne : une seule équipe.
 */
public final class Repartition {

    private Repartition() {
    }

    /** Nombre d'équipes, sur une carte d'au plus {@link Equipe#MAX} bases. */
    public static int nombreEquipes(int joueurs, int parEquipe) {
        return nombreEquipes(joueurs, parEquipe, Equipe.MAX);
    }

    /** Nombre d'équipes sur une carte d'au plus {@code bases} bases. */
    public static int nombreEquipes(int joueurs, int parEquipe, int bases) {
        if (joueurs <= 1) {
            return 1;
        }
        int max = Math.max(2, Math.min(Equipe.MAX, bases));
        int p = Math.max(Math.max(1, parEquipe), (joueurs + max - 1) / max);
        int n = (joueurs + p - 1) / p;
        return Math.max(2, Math.min(max, n));
    }

    /** Joueurs par équipe (au plus) d'une partie de {@code joueurs} joueurs en {@code equipes} équipes. */
    public static int parEquipe(int joueurs, int equipes) {
        return Math.max(1, (joueurs + Math.max(1, equipes) - 1) / Math.max(1, equipes));
    }

    /** L'équipe du joueur arrivé {@code numero}-ième (0 = le premier). */
    public static Equipe equipe(int numero, int equipes) {
        return Equipe.values()[Math.floorMod(numero, Math.max(1, Math.min(Equipe.MAX, equipes)))];
    }
}
