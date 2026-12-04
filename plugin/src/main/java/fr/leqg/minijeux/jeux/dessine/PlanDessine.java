package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.List;

/**
 * Une salle du Dessine et devine dessinée (logique pure, testée). Le tableau est toujours au nord, debout, tourné vers
 * le sud : la case (u, v) est le bloc ({@code x0 + u}, {@code y0 + v}, {@code zTableau}) ; on le regarde depuis le sud
 * (z plus grand). Le dessinateur est sur la scène, devant le tableau ; les autres sur les gradins, derrière lui, plus
 * haut : ils voient tout le tableau par-dessus sa tête.
 *
 * @param carte        laquelle
 * @param maquette     tous les blocs
 * @param x0           x de la colonne de gauche du tableau (vu de face)
 * @param y0           y de la ligne du bas
 * @param zTableau     z des blocs du tableau (la face peinte est en {@code zTableau + 1})
 * @param dessinateur  où se tient le dessinateur, tourné vers le tableau
 * @param scene        où le dessinateur peut aller (il y revient s'il en sort)
 * @param places       les places des autres sur les gradins (dans l'ordre : les meilleures d'abord)
 * @param gradins      où les autres peuvent aller (ils reviennent à leur place s'ils en sortent)
 * @param spectateurs  où arrivent les spectateurs
 * @param salle        l'intérieur de la salle (les spectateurs n'en sortent pas)
 * @param heure        heure de Minecraft (la lumière des fenêtres)
 * @param podium       les trois marches du podium de la fin, sur la scène (1er, 2e, 3e), tournées vers les gradins
 */
public record PlanDessine(CarteDessine carte, Maquette maquette, int x0, int y0, int zTableau,
                          PlanArene.Point dessinateur, Boite scene, List<PlanArene.Point> places, Boite gradins,
                          PlanArene.Point spectateurs, Boite salle, long heure, List<PlanArene.Point> podium) {

    /** Le tableau : 32 cases de large, 18 de haut (le format d'un écran). */
    public static final int LARGEUR = 32;
    public static final int HAUTEUR = 18;

    public PlanDessine {
        if (places.isEmpty()) {
            throw new IllegalArgumentException("au moins une place");
        }
        places = List.copyOf(places);
        podium = List.copyOf(podium);
    }

    /** Une boîte de blocs (bornes comprises). */
    public record Boite(int x1, int y1, int z1, int x2, int y2, int z2) {

        public Boite {
            int a;
            if (x1 > x2) {
                a = x1;
                x1 = x2;
                x2 = a;
            }
            if (y1 > y2) {
                a = y1;
                y1 = y2;
                y2 = a;
            }
            if (z1 > z2) {
                a = z1;
                z1 = z2;
                z2 = a;
            }
        }

        /** Le point (pieds d'un joueur) est-il dans la boîte ? */
        public boolean contient(double x, double y, double z) {
            return x >= x1 && x < x2 + 1 && y >= y1 && y < y2 + 1 && z >= z1 && z < z2 + 1;
        }
    }

    /** Le point de la case visée : là où le rayon du regard traverse la face peinte du tableau, ou null. */
    public double[] vise(double ex, double ey, double ez, double dx, double dy, double dz) {
        double face = zTableau + 1;
        if (dz >= -1e-6 || ez <= face) {
            return null; // il ne regarde pas vers le tableau, ou il est derrière
        }
        double t = (face - ez) / dz;
        if (t <= 0 || t > 64) {
            return null;
        }
        double u = ex + dx * t - x0;
        double v = ey + dy * t - y0;
        if (u < -0.5 || v < -0.5 || u > LARGEUR + 0.5 || v > HAUTEUR + 0.5) {
            return null;
        }
        return new double[]{u, v};
    }

    /** Le côté de la bordure du monde (la salle et de la marge). */
    public double bordure() {
        int r = Math.max(Math.max(Math.abs(salle.x1()), Math.abs(salle.x2())),
                Math.max(Math.abs(salle.z1()), Math.abs(salle.z2())));
        return 2.0 * (r + 12);
    }

    public int rayonChunks() {
        int r = Math.max(Math.max(Math.abs(maquette.minX()), Math.abs(maquette.maxX())),
                Math.max(Math.abs(maquette.minZ()), Math.abs(maquette.maxZ())));
        return (r >> 4) + 1;
    }

    /** Sous cette hauteur, un joueur est tombé hors de la salle (ne devrait jamais arriver). */
    public int yElimination() {
        return maquette.minY() - 8;
    }

    /** La place du n-ième joueur (en boucle). */
    public PlanArene.Point place(int n) {
        return places.get(Math.floorMod(n, places.size()));
    }
}
