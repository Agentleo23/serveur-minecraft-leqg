package fr.leqg.minijeux.jeux.drapeau;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * La répartition en deux équipes (logique pure, testée). Les joueurs arrivent dans l'ordre de la file : ils vont par
 * paires dans la même équipe (1-2 rouges, 3-4 bleus, 5-6 rouges…), pour que deux amis qui rejoignent la file l'un
 * après l'autre jouent ensemble ; un nombre impair donne une équipe d'un joueur de plus, jamais davantage. En cours de
 * partie, si un départ creuse un écart de deux joueurs ou plus, le dernier arrivé de la plus grosse équipe change de
 * camp.
 */
public final class Repartir {

    private Repartir() {
    }

    /** L'équipe (0 rouge, 1 bleue) du n-ième joueur de la file (0, 1, 2…) sur {@code total}. */
    public static int equipe(int n, int total) {
        if (total <= 1) {
            return 0;
        }
        int paire = n / 2;
        int e = paire % 2;
        // un nombre de joueurs de la forme 4k + 2 : la dernière paire est coupée (sinon 4 contre 2)
        if (total % 4 == 2 && n >= total - 2) {
            return (n - (total - 2)) % 2;
        }
        return e;
    }

    /** Les deux équipes d'une liste de joueurs dans l'ordre de la file. */
    public static <T> List<List<T>> paires(List<T> joueurs) {
        List<T> r = new ArrayList<>();
        List<T> b = new ArrayList<>();
        for (int i = 0; i < joueurs.size(); i++) {
            (equipe(i, joueurs.size()) == 0 ? r : b).add(joueurs.get(i));
        }
        return List.of(List.copyOf(r), List.copyOf(b));
    }

    /**
     * Qui doit changer d'équipe pour rééquilibrer (le dernier arrivé de la plus grosse équipe qui peut bouger), ou null
     * si l'écart est de moins de deux joueurs (ou si personne ne peut bouger).
     *
     * @param rouges les joueurs encore là de l'équipe Rouge, dans l'ordre d'arrivée
     * @param bleus  ceux de l'équipe Bleue
     * @param peut   un joueur peut-il changer de camp (pas le porteur d'un drapeau…) ?
     * @return {joueur, 0 s'il va chez les Rouges / 1 chez les Bleus}
     */
    public static <T> @Nullable Deplacement<T> reequilibrer(List<T> rouges, List<T> bleus, Predicate<T> peut) {
        int ecart = rouges.size() - bleus.size();
        if (Math.abs(ecart) < 2) {
            return null;
        }
        List<T> gros = ecart > 0 ? rouges : bleus;
        for (int i = gros.size() - 1; i >= 0; i--) {
            if (peut.test(gros.get(i))) {
                return new Deplacement<>(gros.get(i), ecart > 0 ? 1 : 0);
            }
        }
        return null;
    }

    /** Un joueur qui change d'équipe ({@code vers} : 0 Rouge, 1 Bleue). */
    public record Deplacement<T>(T joueur, int vers) {
    }
}
