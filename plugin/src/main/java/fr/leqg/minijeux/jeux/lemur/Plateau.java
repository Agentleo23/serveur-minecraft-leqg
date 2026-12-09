package fr.leqg.minijeux.jeux.lemur;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ce que les trois cartes du Mur ont en commun (logique pure, testée) : la taille du plateau, la hauteur du sol, les
 * couloirs par où arrivent les murs, la zone dégagée autour du plateau (rien où se cogner en jouant normalement : on
 * tombe librement), les points de départ.
 */
public final class Plateau {

    /** La hauteur du bloc du sol du plateau. */
    public static final int SOL = 100;
    /** Le mur apparaît à cette distance du bord du plateau. */
    public static final int APPROCHE = 16;
    /** Le mur disparaît à cette distance derrière l'autre bord. */
    public static final int APRES = 4;
    /** Autour du plateau, rien du tout sur ces blocs-là (de SOL - 2 à SOL + 9) : on y tombe librement. */
    public static final int DEGAGE = 5;
    /** Hauteur de la zone dégagée au-dessus du plateau. */
    public static final int DEGAGE_HAUT = 9;

    private Plateau() {
    }

    /** Le demi-côté du plateau selon le nombre de joueurs (11 à 17 blocs de côté). */
    public static int demiCote(int joueurs) {
        if (joueurs <= 4) {
            return 5;
        }
        if (joueurs <= 8) {
            return 6;
        }
        if (joueurs <= 12) {
            return 7;
        }
        return 8;
    }

    /** La coordonnée (le long de son axe, en valeur absolue) du cadre de la porte d'où sortent les murs. */
    public static int porte(int h) {
        return h + APPROCHE + 1;
    }

    /** Le plan de la porte, côté négatif (−) ou positif (+) : {@code ±porte(h)}. */
    public static int porte(int h, boolean positif) {
        return positif ? porte(h) : -porte(h);
    }

    /** Le dessus d'un bloc du plateau : le motif de la carte. */
    @FunctionalInterface
    public interface Motif {
        String bloc(int x, int z);
    }

    /** Pose le sol du plateau (un bloc d'épaisseur). */
    public static void sol(Maquette m, int h, Motif motif) {
        for (int x = -h; x <= h; x++) {
            for (int z = -h; z <= h; z++) {
                m.poser(x, SOL, z, motif.bloc(x, z));
            }
        }
    }

    /** Ce bloc est-il dans un couloir (là où passent les murs, de la porte jusqu'au plateau et au-delà) ? */
    public static boolean couloir(int h, int x, int y, int z) {
        if (y < SOL + 1 || y > SOL + Forme.RANGS) {
            return false;
        }
        int p = porte(h);
        boolean selonZ = Math.abs(x) <= h + 1 && Math.abs(z) <= p;
        boolean selonX = Math.abs(z) <= h + 1 && Math.abs(x) <= p;
        return selonZ || selonX;
    }

    /** Ce bloc est-il dans la zone dégagée autour du plateau (hors du plateau et de ses supports) ? */
    public static boolean degage(int h, int x, int y, int z) {
        if (y < SOL - 2 || y > SOL + DEGAGE_HAUT) {
            return false;
        }
        int d = Math.max(Math.abs(x), Math.abs(z));
        if (d > h + DEGAGE) {
            return false;
        }
        if (y == SOL && d <= h) {
            return false; // le plateau
        }
        return !(y < SOL && d <= h - 1); // sous le plateau, en retrait du bord : ses supports
    }

    /**
     * Ce point (x, z) est-il au-delà de la zone dégagée autour du plateau, là où il n'y a que le décor ? Un joueur en jeu
     * n'y est jamais debout honnêtement : il n'y arrive qu'en vol (poussé : il va tomber) ou en sautant sur le décor
     * (le super saut et quelques pas en l'air) pour ne plus jamais être touché par un mur.
     */
    public static boolean horsDeLaZone(int h, double x, double z) {
        double bas = -h - DEGAGE;
        double haut = h + 1 + DEGAGE;
        return x < bas || x >= haut || z < bas || z >= haut;
    }

    /** Vide le couloir et la zone dégagée (à faire en dernier, avant les portes) : jamais de bloc où se cogner. */
    public static void degager(Maquette m, int h, int decor) {
        int p = porte(h);
        for (int x = -decor; x <= decor; x++) {
            for (int z = -decor; z <= decor; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) > h + DEGAGE && Math.abs(x) > h + 1 && Math.abs(z) > h + 1) {
                    continue;
                }
                for (int y = SOL - 2; y <= SOL + DEGAGE_HAUT; y++) {
                    if ((couloir(h, x, y, z) && Math.max(Math.abs(x), Math.abs(z)) <= p) || degage(h, x, y, z)) {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
    }

    /** Les points de départ : une grille d'un bloc sur deux, du milieu vers les bords, face au mur du nord. */
    public static List<PlanArene.Point> apparitions(int h, int joueurs) {
        List<int[]> cases = new ArrayList<>();
        int bord = h - 1;
        for (int x = -bord; x <= bord; x += 2) {
            for (int z = -bord; z <= bord; z += 2) {
                cases.add(new int[]{x, z});
            }
        }
        cases.sort(Comparator.comparingDouble((int[] c) -> c[0] * c[0] + c[1] * c[1] * 1.01)
                .thenComparingInt(c -> c[0]).thenComparingInt(c -> c[1]));
        List<PlanArene.Point> out = new ArrayList<>();
        int n = Math.max(1, Math.min(cases.size(), Math.max(joueurs, 1)));
        for (int i = 0; i < Math.max(n, ReglagesLeMur.JOUEURS_MAX) && i < cases.size(); i++) {
            int[] c = cases.get(i);
            out.add(new PlanArene.Point(c[0] + 0.5, SOL + 1, c[1] + 0.5, Sens.NORD.lacetFace(), 0f));
        }
        return out;
    }
}
