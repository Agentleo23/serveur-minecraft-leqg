package fr.leqg.minijeux.jeux.meurtre;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.List;

/**
 * Une carte du Meurtre au QG dessinée (logique pure, testée) : tous ses blocs, les points de départ dispersés, les
 * points où l'or apparaît, où arrivent les spectateurs, et l'heure de l'arène.
 *
 * @param carte       laquelle
 * @param maquette    tous les blocs (murs invisibles compris)
 * @param departs     un point de départ par joueur (au moins 16), dispersés dans toute la carte
 * @param or          où l'or peut apparaître : {x, y des pieds, z}
 * @param spectateurs au-dessus de la carte
 * @param heure       heure de Minecraft (ticks : 18000 minuit)
 * @param jeu         le pavé où l'on joue (dans les murs invisibles) : {minX, minY, minZ, maxX, maxY, maxZ}
 * @param ornements   texte des pancartes, tableaux, cadres, mannequins (posés par la partie)
 */
public record CarteDessinee(CarteMeurtre carte, Maquette maquette, List<PlanArene.Point> departs, List<int[]> or,
                            PlanArene.Point spectateurs, long heure, int[] jeu, List<Ornement> ornements) {

    public CarteDessinee {
        if (departs.isEmpty()) {
            throw new IllegalArgumentException("au moins un point de départ");
        }
        departs = List.copyOf(departs);
        or = List.copyOf(or);
        ornements = List.copyOf(ornements);
    }

    public CarteDessinee(CarteMeurtre carte, Maquette maquette, List<PlanArene.Point> departs, List<int[]> or,
                         PlanArene.Point spectateurs, long heure, int[] jeu) {
        this(carte, maquette, departs, or, spectateurs, heure, jeu, List.of());
    }

    /** Le plus loin du centre où il y a du décor (blocs). */
    public int decor() {
        return Math.max(Math.max(Math.abs(maquette.minX()), Math.abs(maquette.maxX())),
                Math.max(Math.abs(maquette.minZ()), Math.abs(maquette.maxZ())));
    }

    /** Taille de la bordure du monde (loin du décor). */
    public double bordure() {
        return 2.0 * (decor() + 64);
    }

    public int rayonChunks() {
        return (decor() >> 4) + 1;
    }

    /** Sous cette hauteur, un joueur est tombé hors de la carte. */
    public int yElimination() {
        return maquette.minY() - 6;
    }

    /** Ce point (pieds) est-il dans le pavé du jeu ? */
    public boolean dansLeJeu(double x, double y, double z) {
        return x >= jeu[0] && x < jeu[3] + 1 && y >= jeu[1] && y < jeu[4] + 1 && z >= jeu[2] && z < jeu[5] + 1;
    }
}
