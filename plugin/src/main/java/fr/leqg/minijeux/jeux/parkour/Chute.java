package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.List;

/**
 * Une carte du Dropper dessinée (logique pure, testée) : des puits à la suite, du plus facile au plus dur. On finit un
 * niveau en tombant dans l'eau du fond ; après le dernier, on est arrivé.
 */
public record Chute(CarteParkour carte, Maquette maquette, List<Niveau> niveaux, PlanArene.Point spectateurs,
                    long heure, double centreX, double centreZ, int decor) implements Carte {

    public Chute {
        niveaux = List.copyOf(niveaux);
        if (niveaux.isEmpty()) {
            throw new IllegalArgumentException("aucun puits");
        }
    }

    @Override
    public List<PlanArene.Point> apparitions() {
        return List.of(niveaux.getFirst().depart());
    }

    @Override
    public int etapes() {
        return niveaux.size();
    }

    @Override
    public double bordure() {
        return 2.0 * (decor + 48);
    }

    @Override
    public int yElimination() {
        double min = Double.MAX_VALUE;
        for (Niveau n : niveaux) {
            min = Math.min(min, n.puits().y1());
        }
        return (int) Math.floor(min) - 30;
    }

    @Override
    public int rayonChunks() {
        return (decor >> 4) + 1;
    }
}
