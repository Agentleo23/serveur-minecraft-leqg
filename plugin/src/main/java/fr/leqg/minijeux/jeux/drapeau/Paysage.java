package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * La boîte à outils des cartes de la Capture du drapeau (logique pure) : sol en couches, arbres (chêne, bouleau,
 * sapin, chêne noir, acacia), rochers, buissons, lampadaires, créneaux, toits en pointe, le socle du drapeau, et la
 * finition commune (symétrie, couleurs d'équipe, mur invisible). Dans les états, {@code {c}} est la couleur de
 * l'équipe : rouge sur la moitié rouge, bleue sur l'autre ({@link #peindre}).
 */
final class Paysage {

    private Paysage() {
    }

    // ════════════════════════════════════════════════════════════
    //  Sol
    // ════════════════════════════════════════════════════════════

    /**
     * Une colonne de terrain de {@code bas} à {@code haut} : {@code dessus} en haut, {@code sous} sur {@code epaisseur}
     * blocs, {@code roche} en dessous.
     */
    static void colonne(Maquette m, int x, int z, int bas, int haut, String dessus, String sous, int epaisseur,
                        String roche) {
        for (int y = bas; y <= haut; y++) {
            String e = y == haut ? dessus : y >= haut - epaisseur ? sous : roche;
            m.poser(x, y, z, e);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Végétation
    // ════════════════════════════════════════════════════════════

    /** Un chêne (sol à {@code y}) : tronc, couronne ronde un peu irrégulière. */
    static void chene(Maquette m, Bruit b, int x, int y, int z, int h) {
        for (int i = 1; i <= h; i++) {
            m.poser(x, y + i, z, Etats.axe("oak_log", 'y'));
        }
        double r = 2.4 + b.hasard(x, 7, z) * 0.8;
        couronne(m, b, x, y + h, z, r, 2.0, "oak_leaves");
        if (b.hasard(x, 3, z) < 0.5) {
            int d = b.hasard(z, 5, x) < 0.5 ? 1 : -1;
            m.poser(x + d, y + h - 1, z, Etats.axe("oak_log", 'x'));
            couronne(m, b, x + 2 * d, y + h - 1, z, 1.8, 1.4, "oak_leaves");
        }
    }

    /** Un bouleau : tronc fin et haut, couronne étroite. */
    static void bouleau(Maquette m, Bruit b, int x, int y, int z, int h) {
        for (int i = 1; i <= h; i++) {
            m.poser(x, y + i, z, Etats.axe("birch_log", 'y'));
        }
        couronne(m, b, x, y + h, z, 1.9, 2.4, "birch_leaves");
        m.poserSiVide(x, y + h + 2, z, Etats.feuilles("birch_leaves"));
    }

    /** Un sapin : couches de branches de plus en plus petites. */
    static void sapin(Maquette m, Bruit b, int x, int y, int z, int h) {
        for (int i = 1; i <= h; i++) {
            m.poser(x, y + i, z, Etats.axe("spruce_log", 'y'));
        }
        String f = Etats.feuilles("spruce_leaves");
        int base = y + 3;
        for (int yy = base; yy <= y + h + 1; yy++) {
            int k = y + h + 1 - yy;
            double r = (k % 2 == 0 ? 1.2 : 2.2) + k * 0.18;
            r = Math.min(r, 3.2);
            if (yy == y + h + 1) {
                r = 0.5;
            }
            int ri = (int) Math.ceil(r);
            for (int dx = -ri; dx <= ri; dx++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    if (dx * dx + dz * dz <= r * r + 0.3 && (dx != 0 || dz != 0 || yy > y + h)) {
                        m.poserSiVide(x + dx, yy, z + dz, f);
                    }
                }
            }
        }
        m.poserSiVide(x, y + h + 2, z, f);
    }

    /** Un chêne noir : tronc de 2 × 2, grosse couronne basse. */
    static void cheneNoir(Maquette m, Bruit b, int x, int y, int z, int h) {
        for (int i = 1; i <= h; i++) {
            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    m.poser(x + dx, y + i, z + dz, Etats.axe("dark_oak_log", 'y'));
                }
            }
        }
        couronne(m, b, x, y + h + 1, z, 3.6, 2.0, "dark_oak_leaves");
    }

    /** Un acacia : tronc penché, couronne plate. */
    static void acacia(Maquette m, Bruit b, int x, int y, int z, int h) {
        int dx = b.hasard(x, 1, z) < 0.5 ? 1 : -1;
        int dz = b.hasard(z, 2, x) < 0.5 ? 1 : -1;
        int cx = x;
        int cz = z;
        for (int i = 1; i <= h; i++) {
            if (i > h / 2) {
                cx = x + (i - h / 2) / 2 * dx;
                cz = z + (i - h / 2) / 3 * dz;
            }
            m.poser(cx, y + i, cz, Etats.axe("acacia_log", 'y'));
        }
        String f = Etats.feuilles("acacia_leaves");
        for (int ax = -3; ax <= 3; ax++) {
            for (int az = -3; az <= 3; az++) {
                double d = ax * ax + az * az;
                if (d <= 9.5 && b.hasard(cx + ax, y + h, cz + az) > 0.08) {
                    m.poserSiVide(cx + ax, y + h + 1, cz + az, f);
                }
                if (d <= 3.5) {
                    m.poserSiVide(cx + ax, y + h + 2, cz + az, f);
                }
            }
        }
    }

    /** Une boule de feuilles un peu cabossée. */
    static void couronne(Maquette m, Bruit b, int x, int y, int z, double r, double ry, String feuilles) {
        String f = Etats.feuilles(feuilles);
        int ri = (int) Math.ceil(r);
        int ryi = (int) Math.ceil(ry);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dy = -ryi; dy <= ryi; dy++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    double d = (dx * dx + dz * dz) / (r * r) + (dy * dy) / (ry * ry);
                    double bord = 0.75 + b.hasard(x + dx, y + dy, z + dz) * 0.4;
                    if (d <= bord) {
                        m.poserSiVide(x + dx, y + dy, z + dz, f);
                    }
                }
            }
        }
    }

    /** Un buisson bas de feuilles. */
    static void buisson(Maquette m, Bruit b, int x, int y, int z, String feuilles) {
        couronne(m, b, x, y + 1, z, 1.6, 1.0, feuilles);
    }

    /** Un rocher (boule cabossée de pierres mêlées) posé sur le sol {@code y}. */
    static void rocher(Maquette m, Bruit b, int x, int y, int z, double r, String... pierres) {
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dy = -1; dy <= ri; dy++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    double d = (dx * dx + dz * dz) / (r * r) + (dy * dy) / (r * r * 0.55);
                    if (d <= 0.8 + b.hasard(x + dx, y + dy, z + dz) * 0.35) {
                        String p = pierres[(int) (b.hasard(z + dz, y + dy, x + dx) * pierres.length)];
                        m.poser(x + dx, y + dy, z + dz, p);
                    }
                }
            }
        }
    }

    /** Une petite plante au hasard (herbe, fougère, fleur) sur ce bloc d'herbe, si la place est libre. */
    static void fleurir(Maquette m, Bruit b, int x, int y, int z, double densite, List<String> plantes) {
        if (!m.est(x, y, z, "grass_block") || !m.vide(x, y + 1, z)) {
            return;
        }
        double h = b.hasard(x, y + 11, z);
        if (h < densite) {
            m.poser(x, y + 1, z, plantes.get((int) (b.hasard(z, y + 3, x) * plantes.size())));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Architecture
    // ════════════════════════════════════════════════════════════

    /** Un lampadaire : poteau, lanterne au bout. */
    static void lampadaire(Maquette m, int x, int y, int z, int h, String poteau) {
        for (int i = 1; i <= h; i++) {
            m.poser(x, y + i, z, poteau);
        }
        m.poser(x, y + h + 1, z, Etats.lanterne("lantern", false));
    }

    /**
     * Un lampadaire à l'écart de tout (à poser une fois la carte construite) : le poteau est une barrière, qui se relie
     * à ses voisins ; posé contre un mur, il ferait une « arête de poisson ». On essaie ici, puis un bloc à côté ; rien
     * si aucune place n'est libre (sol plein dessous, rien sur la hauteur du poteau ni tout autour).
     *
     * @return true si le lampadaire est posé
     */
    static boolean lampadaireLibre(Maquette m, int x, int y, int z, int h, String poteau) {
        for (int[] d : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            int px = x + d[0];
            int pz = z + d[1];
            if (m.vide(px, y, pz) || !libre(m, px, y, pz, h)) {
                continue;
            }
            lampadaire(m, px, y, pz, h, poteau);
            return true;
        }
        return false;
    }

    private static boolean libre(Maquette m, int x, int y, int z, int h) {
        for (int yy = y + 1; yy <= y + h + 2; yy++) {
            if (!m.vide(x, yy, z)) {
                return false;
            }
            for (int[] v : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                if (!m.vide(x + v[0], yy, z + v[1])) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Des créneaux sur le dessus d'un mur (un bloc sur deux), le long d'une ligne de (x1, z1) à (x2, z2). */
    static void creneaux(Maquette m, int x1, int z1, int x2, int z2, int y, String pierre) {
        int n = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        for (int i = 0; i <= n; i++) {
            int x = x1 + Integer.signum(x2 - x1) * i;
            int z = z1 + Integer.signum(z2 - z1) * i;
            if (((x + z) & 1) == 0) {
                m.poser(x, y, z, pierre);
            }
        }
    }

    /**
     * Un toit en pointe sur un carré (x1..x2, z1..z2) dont le dessus des murs est à {@code y} : des escaliers qui
     * montent vers le centre, une flèche au sommet.
     */
    static void toitPointu(Maquette m, int x1, int z1, int x2, int z2, int y, String escalier, String plein) {
        int ax = Math.min(x1, x2) - 1;
        int bx = Math.max(x1, x2) + 1;
        int az = Math.min(z1, z2) - 1;
        int bz = Math.max(z1, z2) + 1;
        int k = 0;
        while (ax <= bx && az <= bz) {
            int yy = y + 1 + k;
            for (int x = ax; x <= bx; x++) {
                m.poser(x, yy, az, Etats.escalier(escalier, "south", false));
                m.poser(x, yy, bz, Etats.escalier(escalier, "north", false));
            }
            for (int z = az + 1; z < bz; z++) {
                m.poser(ax, yy, z, Etats.escalier(escalier, "east", false));
                m.poser(bx, yy, z, Etats.escalier(escalier, "west", false));
            }
            for (int x = ax + 1; x < bx; x++) {
                for (int z = az + 1; z < bz; z++) {
                    if (x == ax + 1 || x == bx - 1 || z == az + 1 || z == bz - 1) {
                        m.poser(x, yy, z, plein);
                    }
                }
            }
            ax++;
            bx--;
            az++;
            bz--;
            k++;
        }
        int cx = (Math.min(x1, x2) + Math.max(x1, x2)) / 2;
        int cz = (Math.min(z1, z2) + Math.max(z1, z2)) / 2;
        m.poser(cx, y + k + 1, cz, "lightning_rod[facing=up,powered=false,waterlogged=false]");
    }

    /**
     * Le socle du drapeau : une estrade de 5 × 5 en pierre taillée (un bloc au-dessus du sol), bordée d'un anneau de
     * dalles du bas posées sur le sol (on monte en marchant : un demi-bloc, puis un autre), la balise sur son lit de
     * fer (sous le sol), un bloc de verre teinté à la couleur de l'équipe dans l'estrade et un autre au-dessus, comme un
     * petit pilier (le faisceau passe au travers), et la bannière de l'équipe sur ce pilier ({@code banniere} :
     * rotation 0 à 15). {@code y} : le dessus de l'estrade (le sol est en {@code y - 1}, on marche sur l'estrade à
     * {@code y + 1}, la bannière est en {@code y + 2}).
     *
     * @return le bloc de la bannière
     */
    static PlanDrapeau.Bloc socle(Maquette m, int x, int y, int z, int banniere, String pierre, String bord) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int a = Math.max(Math.abs(dx), Math.abs(dz));
                for (int yy = y + 1; yy <= y + 7; yy++) {
                    m.effacer(x + dx, yy, z + dz);
                }
                if (a == 3) {
                    // l'anneau : une dalle du bas sur le sol (un demi-bloc, qui se monte en marchant)
                    m.poser(x + dx, y - 1, z + dz, "stone_bricks");
                    m.poser(x + dx, y, z + dz, bord);
                    continue;
                }
                m.poser(x + dx, y, z + dz, a == 2 ? "{c}_glazed_terracotta" : pierre);
                for (int yy = y - 1; yy >= y - 3; yy--) {
                    m.poser(x + dx, yy, z + dz, "stone_bricks");
                }
            }
        }
        // les quatre coins : de petits piliers à lanterne
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
            m.poser(x + c[0], y + 1, z + c[1], "andesite_wall");
            m.poser(x + c[0], y + 2, z + c[1], Etats.lanterne("lantern", false));
        }
        // la balise, sur un lit de fer de 3 × 3 (sous l'estrade)
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                m.poser(x + dx, y - 2, z + dz, "iron_block");
            }
        }
        m.poser(x, y - 1, z, "beacon");
        m.poser(x, y, z, "{c}_stained_glass");
        m.poser(x, y + 1, z, "{c}_stained_glass");
        m.poser(x, y + 2, z, Etats.banniere("{c}", banniere));
        return new PlanDrapeau.Bloc(x, y + 2, z);
    }

    // ════════════════════════════════════════════════════════════
    //  Finition commune
    // ════════════════════════════════════════════════════════════

    /** Les couleurs d'équipe : {@code {c}} devient « red » sur la moitié rouge (x &lt; 0), « blue » sur l'autre. */
    static void peindre(Maquette m) {
        List<int[]> pos = new ArrayList<>();
        List<String> etats = new ArrayList<>();
        m.pourChaque((x, y, z, e) -> {
            if (e.contains("{c}")) {
                pos.add(new int[]{x, y, z});
                etats.add(e);
            }
        });
        for (int i = 0; i < pos.size(); i++) {
            int[] p = pos.get(i);
            m.poser(p[0], p[1], p[2], etats.get(i).replace("{c}", p[0] < 0 ? "red" : "blue"));
        }
    }

    /**
     * Le mur invisible autour de la zone de jeu (sur la moitié rouge : la symétrie fait l'autre), du bas de la carte
     * jusqu'à {@code haut}.
     */
    static void murInvisible(Maquette m, PlanDrapeau.Zone l, int bas, int haut) {
        for (int y = bas; y <= haut; y++) {
            for (int x = l.x1(); x < 0; x++) {
                m.poser(x, y, l.z1(), "barrier");
                m.poser(x, y, l.z2(), "barrier");
            }
            for (int z = l.z1(); z <= l.z2(); z++) {
                m.poser(l.x1(), y, z, "barrier");
            }
        }
    }

    /**
     * Finit une carte : symétrie, couleurs, liaisons des barrières et vitres ; rend une maquette propre (sans les états
     * qui ne servent plus, comme ceux qui portaient encore {@code {c}}).
     */
    static Maquette finir(Maquette m) {
        Symetrie.completer(m);
        peindre(m);
        Maquette propre = new Maquette();
        m.pourChaque(propre::poser);
        propre.relier();
        return propre;
    }
}
