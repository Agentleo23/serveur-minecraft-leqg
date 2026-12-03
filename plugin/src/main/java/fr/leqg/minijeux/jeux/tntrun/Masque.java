package fr.leqg.minijeux.jeux.tntrun;

import java.util.function.BiPredicate;

/**
 * Les colonnes (x, z) d'un étage du TNT Run (logique pure) : un carré de {@code 2 * borne + 1} de côté autour du centre
 * de la carte, une case par colonne.
 */
public final class Masque {

    private final int borne;
    private final int cote;
    private final boolean[] cases;
    private int nombre;

    public Masque(int borne) {
        if (borne < 1 || borne > 200) {
            throw new IllegalArgumentException("borne " + borne);
        }
        this.borne = borne;
        this.cote = 2 * borne + 1;
        this.cases = new boolean[cote * cote];
    }

    /** Un masque rempli là où {@code dedans} est vrai. */
    public static Masque de(int borne, BiPredicate<Integer, Integer> dedans) {
        Masque m = new Masque(borne);
        for (int x = -borne; x <= borne; x++) {
            for (int z = -borne; z <= borne; z++) {
                if (dedans.test(x, z)) {
                    m.mettre(x, z, true);
                }
            }
        }
        return m;
    }

    public int borne() {
        return borne;
    }

    public void mettre(int x, int z, boolean oui) {
        if (Math.abs(x) > borne || Math.abs(z) > borne) {
            return;
        }
        int i = (x + borne) * cote + (z + borne);
        if (cases[i] != oui) {
            nombre += oui ? 1 : -1;
            cases[i] = oui;
        }
    }

    public boolean contient(int x, int z) {
        if (Math.abs(x) > borne || Math.abs(z) > borne) {
            return false;
        }
        return cases[(x + borne) * cote + (z + borne)];
    }

    /** Nombre de colonnes. */
    public int nombre() {
        return nombre;
    }

    /** Parcourt les colonnes. */
    public void pourChaque(Case c) {
        for (int x = -borne; x <= borne; x++) {
            for (int z = -borne; z <= borne; z++) {
                if (cases[(x + borne) * cote + (z + borne)]) {
                    c.colonne(x, z);
                }
            }
        }
    }

    /** Une colonne du masque. */
    @FunctionalInterface
    public interface Case {
        void colonne(int x, int z);
    }

    /** Ne garde que la plus grande zone d'un seul tenant (en passant d'une case à sa voisine directe). */
    public Masque seulTenant() {
        Masque best = new Masque(borne);
        boolean[] vu = new boolean[cases.length];
        int[] pile = new int[cases.length];
        for (int s = 0; s < cases.length; s++) {
            if (!cases[s] || vu[s]) {
                continue;
            }
            Masque zone = new Masque(borne);
            int n = 0;
            pile[n++] = s;
            vu[s] = true;
            while (n > 0) {
                int i = pile[--n];
                int x = i / cote;
                int z = i % cote;
                zone.mettre(x - borne, z - borne, true);
                int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int[] v : d) {
                    int nx = x + v[0];
                    int nz = z + v[1];
                    if (nx < 0 || nz < 0 || nx >= cote || nz >= cote) {
                        continue;
                    }
                    int j = nx * cote + nz;
                    if (cases[j] && !vu[j]) {
                        vu[j] = true;
                        pile[n++] = j;
                    }
                }
            }
            if (zone.nombre() > best.nombre()) {
                best = zone;
            }
        }
        return best;
    }
}
