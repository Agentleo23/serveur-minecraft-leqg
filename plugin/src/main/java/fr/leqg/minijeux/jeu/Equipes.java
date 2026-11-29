package fr.leqg.minijeux.jeu;

import java.util.ArrayList;
import java.util.List;

/** Répartition équilibrée des joueurs en équipes (logique pure, testée) : 5 joueurs en 2 équipes → 3 et 2. */
public final class Equipes {

    private Equipes() {
    }

    /**
     * Répartit les joueurs, dans l'ordre, une équipe après l'autre (aucune équipe n'a plus d'un joueur de plus qu'une
     * autre). Une liste vide par équipe en trop (moins de joueurs que d'équipes).
     */
    public static <T> List<List<T>> repartir(List<T> joueurs, int equipes) {
        if (equipes < 1) {
            throw new IllegalArgumentException("au moins une équipe");
        }
        List<List<T>> out = new ArrayList<>();
        for (int i = 0; i < equipes; i++) {
            out.add(new ArrayList<>());
        }
        for (int i = 0; i < joueurs.size(); i++) {
            out.get(i % equipes).add(joueurs.get(i));
        }
        List<List<T>> fixed = new ArrayList<>();
        for (List<T> l : out) {
            fixed.add(List.copyOf(l));
        }
        return List.copyOf(fixed);
    }
}
