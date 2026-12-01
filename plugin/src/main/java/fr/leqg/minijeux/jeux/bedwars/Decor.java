package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Repere;
import fr.leqg.minijeux.monde.Toile;

import java.util.ArrayList;
import java.util.List;

/**
 * Petites pièces de décor communes aux cartes du Camping et du Festival (logique pure) : sapins, tentes, guirlandes,
 * lampadaires, feux de camp entourés, et le choix des endroits libres entre les allées.
 */
final class Decor {

    private Decor() {
    }

    /** Un sapin : un tronc et des étages de branches qui rétrécissent vers la pointe. */
    static void sapin(Toile t, int x, int y, int z, int hauteur, Bruit b) {
        String feuilles = "spruce_leaves[persistent=true,distance=1]";
        for (int k = 1; k <= hauteur; k++) {
            t.poser(x, y + k, z, "spruce_log[axis=y]");
        }
        int etage = 0;
        for (int k = hauteur + 1; k >= 3; k--) {
            int r = k > hauteur - 1 ? 0 : etage % 2 == 0 ? 1 : 2;
            if (k <= 4) {
                r = Math.min(r, 2);
            }
            etage++;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > r + (r == 2 ? 1 : 0)) {
                        continue;
                    }
                    if (r == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 1 && b.hasard(x + dx, y + k, z + dz) < 0.5) {
                        continue;
                    }
                    t.poserSiVide(x + dx, y + k, z + dz, feuilles);
                }
            }
        }
        t.poserSiVide(x, y + hauteur + 2, z, feuilles);
    }

    /**
     * Une tente « canadienne » en laine, posée dans un repère : sa porte vers l'avant ({@code v} croissant), de
     * {@code largeur} blocs (impaire : 5, 7 ou 9) et {@code longueur} blocs de long. Deux couleurs en rayures le long
     * de la toile ; un mât et un fanion au-dessus de l'entrée.
     *
     * @param v0 le fond de la tente (la porte est en {@code v0 + longueur - 1})
     */
    static void tente(Repere r, int u0, int v0, int largeur, int longueur, String laine1, String laine2,
                      String fanion) {
        int demi = largeur / 2;
        int haut = demi + 1;
        int vPorte = v0 + longueur - 1;
        // une grande tente (chapiteau) a une entrée plus large et plus haute
        int porteDemi = largeur >= 9 ? 2 : 1;
        int porteHaut = largeur >= 9 ? 3 : 2;
        for (int v = v0; v <= vPorte; v++) {
            String laine = Math.floorMod(vPorte - v, 2) == 0 ? laine1 : laine2; // l'entrée de la première couleur
            for (int y = 1; y <= haut; y++) {
                int du = demi + 1 - y; // la toile, de chaque côté
                boolean bout = v == v0 || v == vPorte;
                for (int u = -du; u <= du; u++) {
                    boolean toile = Math.abs(u) == du;
                    boolean porte = v == vPorte && Math.abs(u) <= porteDemi && y <= porteHaut;
                    if (toile && !bout) {
                        r.poser(u0 + u, y, v, laine);
                    } else if (bout && !porte) {
                        // les pignons rayés de haut en bas, comme la toile d'un chapiteau
                        r.poser(u0 + u, y, v, Math.floorMod(u, 2) == 0 ? laine1 : laine2);
                    }
                }
            }
        }
        // la porte ouverte, et un mât à fanion au faîte de l'entrée
        r.poser(u0, haut + 1, vPorte, "spruce_fence");
        r.poser(u0, haut + 2, vPorte, fanion + "_banner[rotation={banniere}]");
    }

    /**
     * Une guirlande lumineuse le long de {@code u} (de {@code u1} à {@code u2}) à la hauteur {@code y} : une chaîne
     * tendue entre deux poteaux, une lanterne suspendue tous les trois blocs.
     */
    static void guirlande(Repere r, int u1, int u2, int v, int y, String bois) {
        for (int k = 1; k < y; k++) {
            r.poser(u1, k, v, bois + "_fence");
            r.poser(u2, k, v, bois + "_fence");
        }
        r.poser(u1, y, v, bois + "_fence");
        r.poser(u2, y, v, bois + "_fence");
        for (int u = u1 + 1; u < u2; u++) {
            r.poser(u, y, v, "iron_chain[axis={axeU}]");
            if (Math.floorMod(u - u1, 3) == 0) {
                r.poser(u, y - 1, v, "lantern[hanging=true]");
            }
        }
    }

    /** Un feu de camp au fond d'une couronne de pierres, avec quatre bancs de rondins autour. */
    static void feuDeCamp(Toile t, int x, int y, int z, int[] bancs) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                t.poser(x + dx, y, z + dz, "cobblestone");
            }
        }
        t.poser(x, y + 1, z, "campfire[lit=true,signal_fire=false,facing=north]");
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            t.poser(x + d[0], y + 1, z + d[1], "cobblestone_wall");
        }
        // les bancs : un rondin couché de trois blocs de chaque côté, à deux blocs du feu
        int[][] cotes = {{0, -3, 1}, {3, 0, 0}, {0, 3, 1}, {-3, 0, 0}};
        for (int i = 0; i < cotes.length && i < bancs.length; i++) {
            if (bancs[i] == 0) {
                continue;
            }
            int[] c = cotes[i];
            for (int k = -1; k <= 1; k++) {
                int bx = x + c[0] + (c[2] == 1 ? k : 0);
                int bz = z + c[1] + (c[2] == 0 ? k : 0);
                t.poser(bx, y + 1, bz, "stripped_spruce_log[axis=" + (c[2] == 1 ? "x" : "z") + "]");
            }
        }
    }

    /** Un lampadaire de jardin posé à même la toile : poteau de clôture, lanterne au bout. */
    static void lampadaire(Toile t, int x, int y, int z, int hauteur, String bois) {
        for (int k = 1; k <= hauteur; k++) {
            t.poser(x, y + k, z, bois + "_fence");
        }
        t.poser(x, y + hauteur + 1, z, "lantern");
    }

    /**
     * Les directions les plus loin des allées, du plus grand creux au plus petit : le milieu de chaque creux entre deux
     * allées voisines (en radians), avec sa largeur angulaire.
     */
    static List<double[]> creux(List<Centre.Allee> allees) {
        List<Double> angles = new ArrayList<>();
        for (Centre.Allee a : allees) {
            angles.add(a.angle());
        }
        angles.sort(Double::compare);
        List<double[]> out = new ArrayList<>();
        if (angles.isEmpty()) {
            out.add(new double[]{Math.PI / 4, 2 * Math.PI});
            return out;
        }
        for (int i = 0; i < angles.size(); i++) {
            double a = angles.get(i);
            double b = i + 1 < angles.size() ? angles.get(i + 1) : angles.get(0) + 2 * Math.PI;
            out.add(new double[]{(a + b) / 2, b - a});
        }
        out.sort((p, q) -> Double.compare(q[1], p[1]));
        return out;
    }

    /**
     * Des places pour des décors entre les allées : chaque creux est partagé en parts d'au moins {@code part} radians
     * (un grand creux en donne plusieurs) ; les places les plus larges d'abord : {direction, largeur}.
     */
    static List<double[]> places(List<Centre.Allee> allees, double part) {
        List<double[]> out = new ArrayList<>();
        for (double[] c : creux(allees)) {
            int n = Math.max(1, (int) Math.floor(c[1] / part));
            double w = c[1] / n;
            double debut = c[0] - c[1] / 2;
            for (int i = 0; i < n; i++) {
                out.add(new double[]{debut + w * (i + 0.5), w});
            }
        }
        out.sort((p, q) -> Double.compare(q[1], p[1]));
        return out;
    }
}
