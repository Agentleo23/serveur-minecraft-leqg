package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

/**
 * Un puits du Dropper (logique pure) : l'intérieur (carré de {@code 2R+1} blocs), les parois, le rebord tout autour du
 * haut d'où l'on se laisse tomber (de n'importe quel côté), l'eau au fond, et des obstacles dedans. Les coordonnées
 * des obstacles se donnent par rapport au centre ({@code -R..R}) et à la profondeur sous le rebord ; une rotation
 * (quart de tour) et un miroir permettent de réutiliser un dessin sans qu'il se ressemble.
 */
final class Puits {

    /** La demi-largeur de l'intérieur. */
    static final int R = 4;
    /** La hauteur des pieds sur le rebord. */
    static final int HAUT = 120;
    /** La profondeur du puits (du rebord à la surface de l'eau). */
    static final int PROFONDEUR = 52;

    /**
     * Les blocs d'un puits.
     *
     * @param murs     les parois (null : pas de parois, le puits est dans le ciel)
     */
    record Allure(String murs, String murs2, String lumiere, String rebord, String fond, String bordEau) {
    }

    final Maquette m;
    final Pinceau p;
    final int cx;
    final int cz;
    final int quart;
    final boolean miroir;
    final Allure a;

    Puits(Maquette m, int cx, int cz, int quart, boolean miroir, Allure a) {
        this.m = m;
        this.p = new Pinceau(m);
        this.cx = cx;
        this.cz = cz;
        this.quart = quart;
        this.miroir = miroir;
        this.a = a;
    }

    /** Surface de l'eau (dernier bloc d'eau). */
    static int eauY() {
        return HAUT - PROFONDEUR - 1;
    }

    /** (u, v) relatifs (−R..R) → x. */
    int x(int u, int v) {
        int uu = miroir ? -u : u;
        return cx + switch (quart & 3) {
            case 0 -> uu;
            case 1 -> -v;
            case 2 -> -uu;
            default -> v;
        };
    }

    int z(int u, int v) {
        int uu = miroir ? -u : u;
        return cz + switch (quart & 3) {
            case 0 -> v;
            case 1 -> uu;
            case 2 -> -v;
            default -> -uu;
        };
    }

    /** La hauteur d'une profondeur (1 : le bloc juste sous les pieds du rebord). */
    static int y(int profondeur) {
        return HAUT - profondeur;
    }

    /** Pose un bloc (relatif). */
    void bloc(int u, int profondeur, int v, String etat) {
        m.poser(x(u, v), y(profondeur), z(u, v), etat);
    }

    /** Une dalle pleine sur tout l'intérieur, sauf des trous rectangulaires (relatifs, inclus). */
    void plancher(int profondeur, String etat, int[]... trous) {
        for (int u = -R; u <= R; u++) {
            for (int v = -R; v <= R; v++) {
                boolean trou = false;
                for (int[] t : trous) {
                    if (u >= t[0] && u <= t[2] && v >= t[1] && v <= t[3]) {
                        trou = true;
                        break;
                    }
                }
                if (!trou) {
                    bloc(u, profondeur, v, etat);
                }
            }
        }
    }

    /** Une poutre d'un bord à l'autre, le long de u (à la colonne v donnée). */
    void poutreU(int profondeur, int v, String etat) {
        for (int u = -R; u <= R; u++) {
            bloc(u, profondeur, v, etat);
        }
    }

    /** Une poutre d'un bord à l'autre, le long de v (à la ligne u donnée). */
    void poutreV(int profondeur, int u, String etat) {
        for (int v = -R; v <= R; v++) {
            bloc(u, profondeur, v, etat);
        }
    }

    /** Un lustre : une chaîne qui pend de {@code de} à {@code a}, une lanterne au bout. */
    void lustre(int u, int v, int de, int a, String lampe) {
        for (int d = de; d < a; d++) {
            bloc(u, d, v, Etats.chaine("iron_chain", 'y'));
        }
        bloc(u, a, v, lampe);
    }

    /**
     * Le puits lui-même : parois (avec lumières), rebord tout autour, fond plein, et l'eau (dans un rectangle relatif
     * {@code eau} ; null : tout le fond).
     */
    Niveau construire(int numero, String nom, int[] eau) {
        int fond = eauY() - 2;
        int x1 = cx - R;
        int x2 = cx + R;
        int z1 = cz - R;
        int z2 = cz + R;
        if (a.murs() != null) {
            for (int y = fond - 1; y < HAUT; y++) {
                for (int x = x1 - 1; x <= x2 + 1; x++) {
                    for (int z = z1 - 1; z <= z2 + 1; z++) {
                        if (x != x1 - 1 && x != x2 + 1 && z != z1 - 1 && z != z2 + 1) {
                            continue;
                        }
                        boolean coin = (x == x1 - 1 || x == x2 + 1) && (z == z1 - 1 || z == z2 + 1);
                        boolean bande = Math.floorMod(y - fond, 8) == 0;
                        boolean lampe = !coin && Math.floorMod(y - fond, 8) == 4 && Math.floorMod(x + z, 4) == 0;
                        m.poser(x, y, z, lampe ? a.lumiere() : bande || coin ? a.murs2() : a.murs());
                    }
                }
            }
        }
        // le rebord : un anneau de 3 blocs tout autour du haut
        for (int x = x1 - 3; x <= x2 + 3; x++) {
            for (int z = z1 - 3; z <= z2 + 3; z++) {
                if (x >= x1 && x <= x2 && z >= z1 && z <= z2) {
                    continue;
                }
                m.poser(x, HAUT - 1, z, a.rebord());
            }
        }
        // les coins du rebord : des lanternes
        for (int[] c : new int[][]{{x1 - 3, z1 - 3}, {x2 + 3, z1 - 3}, {x1 - 3, z2 + 3}, {x2 + 3, z2 + 3}}) {
            m.poser(c[0], HAUT, c[1], "lantern");
        }
        // le fond, l'eau
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                m.poser(x, fond - 1, z, a.fond());
                m.poser(x, fond, z, a.lumiere());
                for (int y = fond + 1; y <= eauY(); y++) {
                    m.poser(x, y, z, a.bordEau());
                }
            }
        }
        int ex1 = eau == null ? -R : eau[0];
        int ev1 = eau == null ? -R : eau[1];
        int ex2 = eau == null ? R : eau[2];
        int ev2 = eau == null ? R : eau[3];
        double wx1 = Double.MAX_VALUE;
        double wz1 = Double.MAX_VALUE;
        double wx2 = -Double.MAX_VALUE;
        double wz2 = -Double.MAX_VALUE;
        for (int u = ex1; u <= ex2; u++) {
            for (int v = ev1; v <= ev2; v++) {
                int x = x(u, v);
                int z = z(u, v);
                for (int y = fond + 1; y <= eauY(); y++) {
                    m.poser(x, y, z, "water");
                }
                m.poser(x, fond, z, a.lumiere());
                wx1 = Math.min(wx1, x);
                wz1 = Math.min(wz1, z);
                wx2 = Math.max(wx2, x + 1);
                wz2 = Math.max(wz2, z + 1);
            }
        }
        Zone zeau = new Zone(wx1, fond + 1, wz1, wx2, eauY() + 1, wz2);
        Zone puits = new Zone(x1, fond - 1, z1, x2 + 1, HAUT + 2, z2 + 1);
        Zone plongeoir = new Zone(x1 - 3, HAUT - 0.5, z1 - 3, x2 + 4, HAUT + 3, z2 + 4);
        // le départ : sur le rebord, au milieu du côté sud, face au puits
        PlanArene.Point depart = new PlanArene.Point(cx + 0.5, HAUT, z2 + 2.5, 180, 40);
        return new Niveau(numero, nom, depart, plongeoir, puits, zeau, HAUT);
    }
}
