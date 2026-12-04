package fr.leqg.minijeux.monde.maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * Un nuage en boules (logique pure) : des demi-ellipsoïdes qui se chevauchent, à fond plat et au dessus arrondi, comme
 * un cumulus. Le fond est en laine gris clair (l'ombre sous le nuage), le reste en laine blanche, et le dessus est
 * adouci par des couches de neige (de 1 à 7 huitièmes de bloc) : pas de marches en courbes de niveau.
 */
public final class Nuage {

    /**
     * Une boule du nuage.
     *
     * @param x    centre (x)
     * @param z    centre (z)
     * @param base hauteur du fond plat (le premier bloc du nuage)
     * @param rx   demi-axe horizontal en x
     * @param rz   demi-axe horizontal en z
     * @param h    hauteur au centre, au-dessus de la base (en blocs, peut être fractionnaire)
     */
    public record Boule(double x, double z, int base, double rx, double rz, double h) {
    }

    private final List<Boule> boules = new ArrayList<>();

    public Nuage ajouter(Boule b) {
        boules.add(b);
        return this;
    }

    public List<Boule> boules() {
        return List.copyOf(boules);
    }

    /**
     * Le nuage dans cette colonne : {base, dessus} (le dessus est fractionnaire : hauteur du haut de la neige), ou
     * null s'il n'y a pas de nuage ici.
     */
    double[] colonne(int x, int z) {
        double cx = x + 0.5;
        double cz = z + 0.5;
        double bas = Double.MAX_VALUE;
        double haut = -Double.MAX_VALUE;
        for (Boule b : boules) {
            double dx = (cx - b.x()) / b.rx();
            double dz = (cz - b.z()) / b.rz();
            double q = 1 - dx * dx - dz * dz;
            if (q <= 0) {
                continue;
            }
            double t = b.base() + b.h() * Math.sqrt(q);
            bas = Math.min(bas, b.base());
            haut = Math.max(haut, t);
        }
        if (haut < 0 || haut - bas < 0.5) {
            return null;
        }
        return new double[]{bas, haut};
    }

    /**
     * Le nuage dans cette colonne, pour qui le pose lui-même avec ses propres blocs : {base, dessus}, ou null.
     */
    public double @org.jetbrains.annotations.Nullable [] hauteurs(int x, int z) {
        return colonne(x, z);
    }

    /** Les bornes horizontales du nuage, pour qui le pose lui-même : {x1, z1, x2, z2}. */
    public int[] bornes() {
        return boite();
    }

    /** Les bornes horizontales du nuage : {x1, z1, x2, z2}. */
    int[] boite() {
        double x1 = Double.MAX_VALUE;
        double z1 = Double.MAX_VALUE;
        double x2 = -Double.MAX_VALUE;
        double z2 = -Double.MAX_VALUE;
        for (Boule b : boules) {
            x1 = Math.min(x1, b.x() - b.rx());
            z1 = Math.min(z1, b.z() - b.rz());
            x2 = Math.max(x2, b.x() + b.rx());
            z2 = Math.max(z2, b.z() + b.rz());
        }
        return new int[]{(int) Math.floor(x1), (int) Math.floor(z1), (int) Math.ceil(x2), (int) Math.ceil(z2)};
    }

    /** Ce qui empêche de poser le nuage dans une colonne (sous une île, il serait tout noir). */
    @FunctionalInterface
    public interface Exclusion {
        boolean exclue(int x, int z);
    }

    /** La part (de 0 à 1) des colonnes du nuage que l'exclusion retire (pour ne pas laisser de nuage coupé). */
    public double partExclue(Exclusion exclusion) {
        if (boules.isEmpty()) {
            return 0;
        }
        int[] bt = boite();
        int n = 0;
        int ex = 0;
        for (int x = bt[0]; x <= bt[2]; x++) {
            for (int z = bt[1]; z <= bt[3]; z++) {
                if (colonne(x, z) != null) {
                    n++;
                    ex += exclusion.exclue(x, z) ? 1 : 0;
                }
            }
        }
        return n == 0 ? 0 : (double) ex / n;
    }

    /** Pose le nuage dans la maquette (seulement là où il n'y a rien) ; renvoie le nombre de blocs posés. */
    public int poser(Maquette m, Exclusion exclusion) {
        if (boules.isEmpty()) {
            return 0;
        }
        int[] bt = boite();
        int n = 0;
        for (int x = bt[0]; x <= bt[2]; x++) {
            for (int z = bt[1]; z <= bt[3]; z++) {
                double[] c = colonne(x, z);
                if (c == null || exclusion.exclue(x, z)) {
                    continue;
                }
                int bas = (int) c[0];
                double haut = c[1];
                int plein = (int) Math.floor(haut); // blocs pleins de bas à plein - 1
                int couches = (int) Math.round((haut - plein) * 8);
                if (couches >= 8) {
                    plein++;
                    couches = 0;
                }
                plein = Math.max(plein, bas + 1);
                // l'ombre du dessous, sauf au bord (une seule épaisseur : vu d'en haut, il reste blanc)
                boolean ombre = plein - bas >= 2;
                for (int y = bas; y < plein; y++) {
                    if (m.vide(x, y, z)) {
                        m.poser(x, y, z, y == bas && ombre ? "light_gray_wool" : "white_wool");
                        n++;
                    }
                }
                if (couches > 0 && m.vide(x, plein, z)) {
                    m.poser(x, plein, z, "snow[layers=" + couches + "]");
                    n++;
                }
            }
        }
        return n;
    }
}
