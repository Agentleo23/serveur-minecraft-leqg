package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.meurtre.Ornement;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.List;

/**
 * Une carte du Cache-cache dessinée (logique pure, testée) : tous ses blocs, où l'on démarre, la salle d'attente des
 * chercheurs, d'où ils partent, les déguisements de la carte (des blocs qu'on y trouve partout), et l'heure.
 *
 * @param carte       laquelle
 * @param maquette    tous les blocs (murs invisibles compris)
 * @param departs     un point de départ par joueur (au moins 16), dispersés dans la carte
 * @param salle       la salle d'attente des chercheurs (fermée), pendant qu'on se cache
 * @param sorties     d'où partent les chercheurs à la fin du temps pour se cacher (et où revient un cacheur trouvé)
 * @param spectateurs au-dessus de la carte
 * @param heure       heure de Minecraft (ticks : 6000 midi, 18000 minuit)
 * @param jeu         le pavé où l'on joue (dans les murs invisibles) : {minX, minY, minZ, maxX, maxY, maxZ}
 * @param deguisements les déguisements proposés, dans l'ordre du menu
 * @param ornements   texte des pancartes, tableaux, cadres (posés par la partie)
 */
public record PlanCache(CarteCacheCache carte, Maquette maquette, List<PlanArene.Point> departs, PlanArene.Point salle,
                        List<PlanArene.Point> sorties, PlanArene.Point spectateurs, long heure, int[] jeu,
                        List<Deguisement> deguisements, List<Ornement> ornements) {

    public PlanCache {
        if (departs.isEmpty() || sorties.isEmpty() || deguisements.isEmpty()) {
            throw new IllegalArgumentException("au moins un départ, une sortie et un déguisement");
        }
        departs = List.copyOf(departs);
        sorties = List.copyOf(sorties);
        deguisements = List.copyOf(deguisements);
        ornements = List.copyOf(ornements);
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

    /** Le déguisement de cet identifiant (« tonneau »), ou null. */
    public @org.jetbrains.annotations.Nullable Deguisement deguisement(String id) {
        for (Deguisement d : deguisements) {
            if (d.id().equals(id)) {
                return d;
            }
        }
        return null;
    }
}
