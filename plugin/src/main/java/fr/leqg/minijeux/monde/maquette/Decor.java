package fr.leqg.minijeux.monde.maquette;

import java.util.List;

/**
 * Des pièces de décor réutilisables pour les cartes (logique pure) : cerisiers, buissons d'azalée, lampadaires,
 * bancs, fleurs. Chaque pièce se pose sur le bloc de dessus d'un sol ({@code y} = la hauteur du sol).
 */
public final class Decor {

    /** Les petites fleurs aux couleurs du QG (bleu ciel, lilas, blanc), et un peu de vert. */
    public static final List<String> FLEURS = List.of("blue_orchid", "allium", "azure_bluet", "cornflower",
            "lily_of_the_valley", "oxeye_daisy", "white_tulip", "pink_tulip");

    private Decor() {
    }

    /** Un cerisier : tronc, quelques branches, une grosse couronne rose, des pétales au pied. */
    public static void cerisier(Maquette m, Bruit b, int x, int y, int z, int taille) {
        Pinceau p = new Pinceau(m);
        int h = 4 + taille;
        p.colonne(x, z, y + 1, y + h, Etats.axe("cherry_log", 'y'));
        // deux branches qui partent en biais
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int d1 = (int) (b.hasard(x, y, z) * 4);
        int d2 = (d1 + 1 + (int) (b.hasard(z, y, x) * 2)) % 4;
        for (int d : new int[]{d1, d2}) {
            int bx = x + dirs[d][0] * 2;
            int bz = z + dirs[d][1] * 2;
            m.poser(x + dirs[d][0], y + h - 1, z + dirs[d][1], Etats.axe("cherry_log", dirs[d][0] != 0 ? 'x' : 'z'));
            m.poser(bx, y + h, bz, Etats.axe("cherry_log", 'y'));
            p.boule(bx, y + h + 2, bz, 2.6 + taille * 0.3, 1.7, 2.6 + taille * 0.3, Etats.feuilles("cherry_leaves"), true);
        }
        p.boule(x, y + h + 2, z, 3.2 + taille * 0.4, 2.1, 3.2 + taille * 0.4, Etats.feuilles("cherry_leaves"), true);
        // des feuilles qui pendent sous la couronne
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int yy = y + h;
                if (m.est(x + dx, yy + 1, z + dz, "cherry_leaves") && m.vide(x + dx, yy, z + dz)
                        && b.hasard(x + dx, yy, z + dz) < 0.35) {
                    m.poser(x + dx, yy, z + dz, Etats.feuilles("cherry_leaves"));
                }
            }
        }
        // des pétales au pied, sur l'herbe
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (dx * dx + dz * dz <= 16 && (dx != 0 || dz != 0) && b.hasard(x + dx, y + 1, z + dz) < 0.45
                        && m.est(x + dx, y, z + dz, "grass_block") && m.vide(x + dx, y + 1, z + dz)) {
                    String[] faces = {"north", "east", "south", "west"};
                    m.poser(x + dx, y + 1, z + dz, "pink_petals[facing=" + faces[Math.floorMod(dx * 3 + dz, 4)]
                            + ",flower_amount=" + (1 + Math.floorMod(dx + dz * 2, 4)) + "]");
                }
            }
        }
    }

    /** Un buisson d'azalée, fleuri ou non. */
    public static void buisson(Maquette m, Bruit b, int x, int y, int z, double r) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    double d = (dx * dx + dz * dz) / (r * r) + (dy * dy) / (r * r * 0.6);
                    if (d <= 1.0) {
                        String f = b.hasard(x + dx, y + dy, z + dz) < 0.4 ? "flowering_azalea_leaves" : "azalea_leaves";
                        m.poserSiVide(x + dx, y + 1 + dy, z + dz, Etats.feuilles(f));
                    }
                }
            }
        }
    }

    /** Un lampadaire : poteau de barrière (relié plus tard) et lanterne au bout. */
    public static void lampadaire(Maquette m, int x, int y, int z, int hauteur, String bois) {
        for (int i = 1; i <= hauteur; i++) {
            m.poser(x, y + i, z, bois + "_fence");
        }
        m.poser(x, y + hauteur + 1, z, Etats.lanterne("lantern", false));
    }

    /** Un lampadaire à potence : la lanterne pend au bout d'un bras tourné vers {@code face}. */
    public static void potence(Maquette m, int x, int y, int z, int hauteur, String bois, String face) {
        for (int i = 1; i <= hauteur; i++) {
            m.poser(x, y + i, z, bois + "_fence");
        }
        int bx = x + Etats.dx(face);
        int bz = z + Etats.dz(face);
        m.poser(bx, y + hauteur, bz, bois + "_fence");
        m.poser(bx, y + hauteur - 1, bz, Etats.lanterne("lantern", true));
    }

    /** Un banc de deux places (escaliers) tourné vers {@code face}, avec des accoudoirs en trappes. */
    public static void banc(Maquette m, int x, int y, int z, String face, String bois) {
        String dos = Etats.oppose(face);
        boolean axeX = face.equals("north") || face.equals("south");
        int ax = axeX ? 1 : 0;
        int az = axeX ? 0 : 1;
        m.poser(x, y + 1, z, Etats.escalier(bois + "_stairs", dos, false));
        m.poser(x + ax, y + 1, z + az, Etats.escalier(bois + "_stairs", dos, false));
        String c1 = axeX ? "west" : "north";
        String c2 = axeX ? "east" : "south";
        m.poser(x - ax, y + 1, z - az, Etats.trappe(bois + "_trapdoor", c1, false, true));
        m.poser(x + 2 * ax, y + 1, z + 2 * az, Etats.trappe(bois + "_trapdoor", c2, false, true));
    }

    /** Une fleur au hasard (ou une herbe) sur ce bloc d'herbe, si la place est libre. */
    public static void fleurir(Maquette m, Bruit b, int x, int y, int z, double fleurs, double herbes) {
        if (!m.est(x, y, z, "grass_block") || !m.vide(x, y + 1, z)) {
            return;
        }
        double h = b.hasard(x, y + 1, z);
        if (h < fleurs) {
            m.poser(x, y + 1, z, FLEURS.get((int) (b.hasard(z, y, x) * FLEURS.size())));
        } else if (h < fleurs + herbes) {
            m.poser(x, y + 1, z, b.hasard(x, 3, z) < 0.8 ? "short_grass" : "fern");
        }
    }

    /** Un lilas ou une pivoine (deux blocs de haut). */
    public static void fleurHaute(Maquette m, int x, int y, int z, String id) {
        if (m.est(x, y, z, "grass_block") && m.vide(x, y + 1, z) && m.vide(x, y + 2, z)) {
            m.poser(x, y + 1, z, Etats.fleurHaute(id, false));
            m.poser(x, y + 2, z, Etats.fleurHaute(id, true));
        }
    }
}
