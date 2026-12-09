package fr.leqg.minijeux.jeux.lemur;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

import java.util.ArrayList;
import java.util.List;

/**
 * « Le Quai des Docks » du Mur (logique pure, testée), en fin d'après-midi : un ponton de bois au milieu du bassin
 * du port (on tombe à l'eau). Les murs sortent de quatre portiques de conteneurs (rouge, bleu, vert, orange) ; autour,
 * les quais de pierre avec leurs piles de conteneurs, deux grues jaunes, des entrepôts de brique, des bittes
 * d'amarrage, des réverbères et des bateaux de pêche ; au sud, la jetée et son phare, et un cargo au large.
 */
final class DessinDocks {

    /** Le dessus de l'eau. */
    static final int EAU = Plateau.SOL - 4;
    /** Le fond. */
    static final int FOND = EAU - 3;
    /** Le dessus des quais. */
    static final int QUAI = Plateau.SOL - 2;
    /** La mer s'étend jusque-là. */
    static final int MER = 112;

    /** Les couleurs des portiques, dans l'ordre des sens (nord, est, sud, ouest). */
    static final String[] PORTIQUES = {"red", "blue", "green", "orange"};
    private static final String[] COULEURS = {"red", "blue", "green", "orange", "cyan", "white", "gray", "purple",
            "brown", "light_gray"};

    private DessinDocks() {
    }

    /** Le bord intérieur des quais (le bassin est en dessous). */
    static int quai(int h) {
        return Plateau.porte(h) + 4;
    }

    static Arene dessiner(int joueurs, long graine) {
        int h = Plateau.demiCote(joueurs);
        Bruit b = new Bruit(graine ^ 0x444F434BL);
        Maquette m = new Maquette();
        Pinceau p = new Pinceau(m);
        int q = quai(h);
        List<Arene.Figurant> figurants = new ArrayList<>();
        mer(m, b);
        quais(m, p, b, h, q);
        jetee(m, p, b, q);
        conteneurs(m, b, q);
        // la grue du nord-ouest, reculée au fond du quai (de près, elle bouchait tout le ciel du nord-ouest)
        grue(m, p, -q - 20, -q - 16, 'z');
        grue(m, p, q - 3, -q - 10, 'x');
        entrepot(m, p, -16, -q - 17, 22, 10, "bricks", "red");
        entrepot(m, p, -q - 17, 6, 10, 18, "bricks", "blue");
        reverberes(m, q);
        bateaux(m, p, h, q);
        cargo(m, p);
        bouees(m, h);
        figurants.add(new Arene.Figurant(-8.5, QUAI + 1, -q - 1.5, 0f, "docker"));
        figurants.add(new Arene.Figurant(q + 1.5, QUAI + 1, -12.5, 90f, "docker"));
        figurants.add(new Arene.Figurant(-q - 1.5, QUAI + 1, -14.5, -90f, "docker"));
        Plateau.degager(m, h, MER);
        ponton(m, p, h);
        for (Sens s : Sens.values()) {
            portique(m, p, h, s);
        }
        m.relier();
        PlanArene.Point spect = new PlanArene.Point(h + 11.5, Plateau.SOL + 11, h + 11.5, 135f, 30f);
        return new Arene(CarteLeMur.DOCKS, m, h, Plateau.apparitions(h, joueurs), spect, MER + 2, 11800,
                figurants, null);
    }

    // ════════════════════════════════════════════════════════════
    //  La mer et les quais
    // ════════════════════════════════════════════════════════════

    private static void mer(Maquette m, Bruit b) {
        for (int x = -MER; x <= MER; x++) {
            for (int z = -MER; z <= MER; z++) {
                double n = b.lisse(x, z, 9.0);
                m.poser(x, FOND, z, n < 0.3 ? "gravel" : n > 0.72 ? "clay" : "sand");
                m.poser(x, FOND - 1, z, "sand");
                for (int y = FOND + 1; y <= EAU; y++) {
                    m.poser(x, y, z, "water[level=0]");
                }
                if (b.hasard(x, 7, z) < 0.06) {
                    m.poser(x, FOND + 1, z, "seagrass");
                }
            }
        }
    }

    /** Ce bloc (x, z) est-il sur un quai ? Au nord, à l'est et à l'ouest du bassin ; au sud, la mer. */
    static boolean terre(int q, int x, int z) {
        boolean nord = z <= -q && z >= -(q + 22) && Math.abs(x) <= q + 22;
        boolean cotes = Math.abs(x) >= q && Math.abs(x) <= q + 22 && z >= -(q + 22) && z <= q + 4;
        return nord || cotes;
    }

    private static void quais(Maquette m, Pinceau p, Bruit b, int h, int q) {
        for (int x = -(q + 24); x <= q + 24; x++) {
            for (int z = -(q + 24); z <= q + 6; z++) {
                if (!terre(q, x, z)) {
                    continue;
                }
                boolean bord = !terre(q, x + 1, z) || !terre(q, x - 1, z) || !terre(q, x, z + 1)
                        || !terre(q, x, z - 1);
                for (int y = FOND - 1; y < QUAI; y++) {
                    m.poser(x, y, z, bord ? (b.hasard(x, y, z) < 0.25 ? "mossy_stone_bricks" : "stone_bricks")
                            : "stone");
                }
                String dessus;
                if (bord) {
                    dessus = "polished_andesite";
                } else if (Math.floorMod(x, 9) == 0 || Math.floorMod(z, 9) == 0) {
                    dessus = "andesite";
                } else {
                    dessus = b.hasard(x, 3, z) < 0.08 ? "cracked_stone_bricks" : "stone_bricks";
                }
                m.poser(x, QUAI, z, dessus);
                // une bande jaune le long du bord (là où l'on marche), des bittes d'amarrage
                boolean presBord = !terre(q, x + 2, z) || !terre(q, x - 2, z) || !terre(q, x, z + 2)
                        || !terre(q, x, z - 2);
                if (!bord && presBord) {
                    m.poser(x, QUAI, z, "yellow_terracotta");
                }
                if (bord && Math.floorMod(x + z, 7) == 0) {
                    m.poser(x, QUAI + 1, z, "polished_blackstone_wall");
                    m.poser(x, QUAI + 2, z, Etats.dalle("polished_blackstone_slab", "bottom"));
                }
                // des pneus contre le quai, au ras de l'eau
                if (bord && Math.floorMod(x * 3 + z, 6) == 0) {
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        if (!terre(q, x + d[0], z + d[1])) {
                            m.poser(x + d[0], EAU, z + d[1], "black_concrete");
                            m.poser(x + d[0], EAU + 1, z + d[1], "black_concrete");
                        }
                    }
                }
            }
        }
    }

    private static void jetee(Maquette m, Pinceau p, Bruit b, int q) {
        int x1 = q;
        int x2 = q + 4;
        int z2 = q + 36;
        for (int x = x1; x <= x2; x++) {
            for (int z = q + 5; z <= z2; z++) {
                for (int y = FOND - 1; y <= QUAI - 1; y++) {
                    m.poser(x, y, z, "stone_bricks");
                }
                m.poser(x, QUAI, z, x == x1 || x == x2 ? "polished_andesite" : "smooth_stone");
            }
        }
        // des blocs de béton jetés le long de la jetée, côté large
        for (int z = q + 6; z <= z2 + 3; z += 2) {
            int x = x2 + 1 + (int) (b.hasard(z, 3, 1) * 2);
            p.boite(x, FOND, z, x + 1, EAU + (z % 4 == 0 ? 1 : 0), z + 1, b.hasard(z, 5, 2) < 0.5 ? "andesite"
                    : "cobblestone");
        }
        phare(m, p, (x1 + x2) / 2, z2 + 3);
    }

    /** Le phare : une tour ronde rouge et blanche, sa galerie, sa lanterne. */
    private static void phare(Maquette m, Pinceau p, int x, int z) {
        p.cylindre(x, z, FOND - 1, QUAI, 5.2, "stone_bricks");
        int haut = QUAI + 26;
        for (int y = QUAI + 1; y <= haut; y++) {
            double r = 3.4 - (y - QUAI) * 0.035;
            String bloc = ((y - QUAI - 1) / 4) % 2 == 0 ? "white_concrete" : "red_concrete";
            p.disque(x, z, y, r, bloc);
            p.disque(x, z, y, r - 1.2, "air");
        }
        p.disque(x, z, haut + 1, 4.2, "gray_concrete");
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 3.5 && d <= 4.4) {
                    m.poser(x + dx, haut + 2, z + dz, "iron_bars");
                }
            }
        }
        for (int y = haut + 2; y <= haut + 4; y++) {
            p.disque(x, z, y, 2.2, "glass");
        }
        m.poser(x, haut + 2, z, "sea_lantern");
        m.poser(x, haut + 3, z, "sea_lantern");
        p.disque(x, z, haut + 5, 2.6, "red_concrete");
        p.disque(x, z, haut + 6, 1.6, "red_concrete");
        m.poser(x, haut + 7, z, "red_concrete");
        m.poser(x, haut + 8, z, Etats.tige("lightning_rod", "up"));
    }

    // ════════════════════════════════════════════════════════════
    //  Conteneurs, grues, entrepôts
    // ════════════════════════════════════════════════════════════

    /**
     * Un conteneur de 6 × 3 × 3, posé à (x, y, z) et allongé selon {@code axe} : des côtés ondulés (deux teintes de la
     * même couleur), des portes grises au bout.
     */
    static void conteneur(Maquette m, int x, int y, int z, char axe, String couleur) {
        for (int i = 0; i < 6; i++) {
            for (int j = 0; j < 3; j++) {
                for (int k = 0; k < 3; k++) {
                    int bx = axe == 'x' ? x + i : x + j;
                    int bz = axe == 'x' ? z + j : z + i;
                    String bloc;
                    if (i == 5) {
                        bloc = j == 1 && k < 2 ? "gray_concrete" : couleur + "_terracotta";
                    } else if (k == 2) {
                        bloc = couleur + "_concrete";
                    } else {
                        bloc = i % 2 == 0 ? couleur + "_concrete" : couleur + "_terracotta";
                    }
                    m.poser(bx, y + k, bz, bloc);
                }
            }
        }
    }

    private static void conteneurs(Maquette m, Bruit b, int q) {
        // au nord : trois rangées de piles, de hauteurs variées
        int n = 0;
        for (int x = -q + 4; x <= q - 10; x += 7) {
            if (Math.abs(x + 3) < 6) {
                continue; // devant la porte de l'entrepôt
            }
            for (int r = 0; r < 2; r++) {
                int z = -q - 5 - r * 4;
                int pile = 1 + (int) (b.hasard(x, r, 1) * 3);
                for (int k = 0; k < pile; k++) {
                    conteneur(m, x, QUAI + 1 + 3 * k, z, 'x', COULEURS[Math.floorMod(n++ * 7 + k * 3, COULEURS.length)]);
                }
            }
        }
        // à l'est et à l'ouest : des piles en long
        for (int cote : new int[]{1, -1}) {
            for (int z = -q + 2; z <= q - 8; z += 7) {
                for (int r = 0; r < 2; r++) {
                    int x = cote > 0 ? q + 4 + r * 4 : -q - 7 - r * 4;
                    if (cote < 0 && z > 2 && z < 26) {
                        continue; // l'entrepôt bleu
                    }
                    int pile = 1 + (int) (b.hasard(z, r, cote + 5) * 3);
                    for (int k = 0; k < pile; k++) {
                        conteneur(m, x, QUAI + 1 + 3 * k, z, 'z', COULEURS[Math.floorMod(n++ * 5 + k, COULEURS.length)]);
                    }
                }
            }
        }
    }

    /**
     * Une grue de quai jaune : quatre pieds au-dessus du bord, une poutre, une cabine, et une flèche qui avance
     * au-dessus du bassin, avec son câble et son crochet. {@code (x, z)} : le coin du portique ; la flèche part vers
     * le bassin selon {@code axe} (z : vers le sud, x : vers l'ouest).
     */
    private static void grue(Maquette m, Pinceau p, int x, int z, char axe) {
        int haut = QUAI + 20;
        int[][] pieds = axe == 'z' ? new int[][]{{0, 0}, {6, 0}, {0, -8}, {6, -8}}
                : new int[][]{{0, 0}, {0, 6}, {8, 0}, {8, 6}};
        for (int[] pi : pieds) {
            for (int y = QUAI + 1; y <= haut; y++) {
                m.poser(x + pi[0], y, z + pi[1], y % 5 == 0 ? "black_concrete" : "yellow_concrete");
            }
        }
        int dx = axe == 'z' ? 6 : 8;
        int dz = axe == 'z' ? -8 : 6;
        p.boite(x, haut + 1, z, x + dx, haut + 2, z + dz, "yellow_concrete");
        // la flèche, au-dessus du bassin
        int lx = axe == 'z' ? 0 : -1;
        int lz = axe == 'z' ? 1 : 0;
        int bx0 = axe == 'z' ? x + 3 : x;
        int bz0 = axe == 'z' ? z : z + 3;
        for (int i = 0; i <= 16; i++) {
            int bx = bx0 + lx * i;
            int bz = bz0 + lz * i;
            m.poser(bx, haut + 2, bz, i % 4 == 0 ? "black_concrete" : "yellow_concrete");
            if (i % 2 == 0) {
                m.poser(bx, haut + 3, bz, "yellow_concrete");
            }
        }
        // la cabine, vitrée
        int cx = bx0 + lx * 2;
        int cz = bz0 + lz * 2;
        p.boite(cx - 1, haut - 2, cz - 1, cx + 1, haut, cz + 1, "light_gray_concrete");
        m.poser(cx + lx, haut - 1, cz + lz, "light_blue_stained_glass");
        // le câble et le crochet, au bout de la flèche
        int ex = bx0 + lx * 14;
        int ez = bz0 + lz * 14;
        for (int y = haut + 1; y >= QUAI + 9; y--) {
            m.poser(ex, y, ez, Etats.chaine("iron_chain", 'y'));
        }
        m.poser(ex, QUAI + 8, ez, "yellow_concrete");
        m.poser(ex, QUAI + 7, ez, "anvil[facing=north]");
    }

    /** Un entrepôt de brique : un toit à deux pentes, une grande porte, une enseigne. */
    private static void entrepot(Maquette m, Pinceau p, int x, int z, int lx, int lz, String mur, String couleur) {
        int y0 = QUAI + 1;
        int haut = y0 + 7;
        p.murs(x, y0, z, x + lx, haut, z + lz, mur);
        p.boite(x + 1, y0 - 1, z + 1, x + lx - 1, y0 - 1, z + lz - 1, "spruce_planks");
        // le toit : deux pentes de tuiles le long de x (ou de z si l'entrepôt est long en z)
        boolean selonX = lx >= lz;
        int demi = (selonX ? lz : lx) / 2 + 1;
        for (int i = 0; i <= demi; i++) {
            for (int t = -1; t <= (selonX ? lx : lz) + 1; t++) {
                int y = haut + 1 + i;
                if (selonX) {
                    m.poser(x + t, y, z - 1 + i, Etats.escalier("deepslate_tile_stairs", "south", false));
                    m.poser(x + t, y, z + lz + 1 - i, Etats.escalier("deepslate_tile_stairs", "north", false));
                } else {
                    m.poser(x - 1 + i, y, z + t, Etats.escalier("deepslate_tile_stairs", "east", false));
                    m.poser(x + lx + 1 - i, y, z + t, Etats.escalier("deepslate_tile_stairs", "west", false));
                }
            }
        }
        // les pignons
        for (int i = 0; i <= demi; i++) {
            for (int k = i; k <= (selonX ? lz : lx) - i; k++) {
                int y = haut + 1 + i;
                if (selonX) {
                    m.poserSiVide(x, y, z + k, mur);
                    m.poserSiVide(x + lx, y, z + k, mur);
                } else {
                    m.poserSiVide(x + k, y, z, mur);
                    m.poserSiVide(x + k, y, z + lz, mur);
                }
            }
        }
        // la grande porte et les fenêtres, du côté du bassin
        int porte = (selonX ? lx : lz) / 2;
        for (int t = porte - 2; t <= porte + 2; t++) {
            for (int y = y0; y <= y0 + 4; y++) {
                String bloc = y == y0 + 4 ? "dark_oak_planks" : (Math.floorMod(t, 2) == 0 ? "dark_oak_planks"
                        : "spruce_planks");
                if (selonX) {
                    m.poser(x + t, y, z + lz, bloc);
                } else {
                    m.poser(x + lx, y, z + t, bloc);
                }
            }
        }
        for (int t = 2; t <= (selonX ? lx : lz) - 2; t += 3) {
            if (Math.abs(t - porte) <= 3) {
                continue;
            }
            if (selonX) {
                m.poser(x + t, y0 + 2, z + lz, "glass_pane");
                m.poser(x + t, y0 + 3, z + lz, "glass_pane");
            } else {
                m.poser(x + lx, y0 + 2, z + t, "glass_pane");
                m.poser(x + lx, y0 + 3, z + t, "glass_pane");
            }
        }
        // une enseigne « QG » au-dessus de la porte
        int largeur = Police.largeur("QG");
        Police.pourChaqueBloc("QG", (col, ligne, lettre) -> {
            if (ligne >= Police.HAUTEUR) {
                return;
            }
            int t = porte - largeur / 2 + col;
            int y = haut + 8 - ligne;
            if (selonX) {
                m.poser(x + t, y, z + lz + 1, couleur + "_concrete");
            } else {
                m.poser(x + lx + 1, y, z + (selonX ? t : (lz - t)), couleur + "_concrete");
            }
        });
    }

    private static void reverberes(Maquette m, int q) {
        for (int t = -q + 2; t <= q - 2; t += 8) {
            Decor.potence(m, t, QUAI, -q, 5, "dark_oak", "south");
            Decor.potence(m, q, QUAI, t, 5, "dark_oak", "west");
            Decor.potence(m, -q, QUAI, t, 5, "dark_oak", "east");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les bateaux et le cargo
    // ════════════════════════════════════════════════════════════

    /** Un bateau de pêche amarré, coque selon x, à (x, z). */
    private static void bateau(Maquette m, Pinceau p, int x, int z, String coque) {
        for (int i = 0; i <= 8; i++) {
            int large = i == 0 || i == 8 ? 0 : (i == 1 || i == 7 ? 1 : 2);
            for (int j = -large; j <= large; j++) {
                m.poser(x + i, EAU, z + j, coque);
                if (Math.abs(j) == large) {
                    m.poser(x + i, EAU + 1, z + j, coque);
                } else {
                    m.poser(x + i, EAU, z + j, "spruce_planks");
                }
            }
        }
        m.poser(x, EAU + 1, z, coque);
        m.poser(x + 8, EAU + 1, z, coque);
        // la cabine et le mât
        p.boite(x + 5, EAU + 1, z - 1, x + 6, EAU + 2, z + 1, "white_concrete");
        m.poser(x + 5, EAU + 3, z, Etats.dalle("dark_oak_slab", "bottom"));
        m.poser(x + 6, EAU + 3, z, Etats.dalle("dark_oak_slab", "bottom"));
        for (int y = EAU + 1; y <= EAU + 7; y++) {
            m.poser(x + 3, y, z, "spruce_fence");
        }
        m.poser(x + 3, EAU + 8, z, Etats.lanterne("lantern", false));
    }

    private static void bateaux(Maquette m, Pinceau p, int h, int q) {
        int d = h + 10;
        bateau(m, p, -q + 3, d + 3, "blue_concrete");
        bateau(m, p, q - 12, -d - 4, "red_concrete");
        bateau(m, p, q - 12, d + 4, "white_concrete");
    }

    /** Un cargo au large, au sud : coque rouge sombre, château blanc à l'arrière, conteneurs sur le pont. */
    private static void cargo(Maquette m, Pinceau p) {
        int z0 = 78;
        int x1 = -34;
        int x2 = 30;
        int pont = EAU + 6;
        for (int x = x1; x <= x2; x++) {
            double bout = x > x2 - 8 ? (x2 - x) / 8.0 : 1.0;
            int large = (int) Math.round(6 * Math.max(0.15, bout));
            for (int z = z0 - large; z <= z0 + large; z++) {
                for (int y = FOND; y <= pont; y++) {
                    boolean cote = Math.abs(z - z0) == large || x == x1;
                    if (!cote && y < pont) {
                        continue;
                    }
                    String bloc = y <= EAU ? "black_concrete" : (y == EAU + 1 ? "red_concrete" : "red_nether_bricks");
                    m.poser(x, y, z, y == pont && !cote ? "gray_concrete" : bloc);
                }
            }
        }
        // le château à l'arrière
        p.boite(x1 + 1, pont + 1, z0 - 4, x1 + 7, pont + 9, z0 + 4, "white_concrete");
        for (int y = pont + 3; y <= pont + 9; y += 3) {
            for (int z = z0 - 3; z <= z0 + 3; z += 2) {
                m.poser(x1 + 7, y, z, "light_blue_stained_glass");
            }
        }
        p.boite(x1 + 2, pont + 10, z0 - 1, x1 + 3, pont + 13, z0, "red_concrete");
        m.poser(x1 + 2, pont + 14, z0, "black_concrete");
        // des conteneurs sur le pont
        int n = 0;
        for (int x = x1 + 10; x <= x2 - 12; x += 7) {
            for (int z = z0 - 4; z <= z0 + 2; z += 3) {
                int pile = 1 + Math.floorMod(x * 7 + z * 3, 3);
                for (int k = 0; k < pile; k++) {
                    conteneur(m, x, pont + 1 + 3 * k, z, 'x', COULEURS[Math.floorMod(n++ * 3 + k, COULEURS.length)]);
                }
            }
        }
    }

    /** Des bouées rouges et blanches le long des couloirs, au ras de l'eau (pas tout contre le ponton). */
    private static void bouees(Maquette m, int h) {
        int porte = Plateau.porte(h);
        for (int l = h + 7; l < porte; l += 3) {
            int i = 0;
            for (int t : new int[]{h + 3, -(h + 3)}) {
                for (int s : new int[]{1, -1}) {
                    String bloc = (l / 3 + i++) % 2 == 0 ? "red_concrete" : "white_concrete";
                    m.poser(t, EAU, s * l, bloc);
                    m.poser(s * l, EAU, t, bloc);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le ponton et les portiques
    // ════════════════════════════════════════════════════════════

    private static void ponton(Maquette m, Pinceau p, int h) {
        // des pieux tous les trois blocs, une poutre sous le bord (en retrait d'un bloc)
        for (int x = -h + 1; x <= h - 1; x++) {
            for (int z = -h + 1; z <= h - 1; z++) {
                boolean pieu = Math.floorMod(x - h + 1, 3) == 0 && Math.floorMod(z - h + 1, 3) == 0;
                if (pieu) {
                    for (int y = FOND; y < Plateau.SOL; y++) {
                        m.poser(x, y, z, Etats.axe("spruce_log", 'y'));
                    }
                }
                if (Math.max(Math.abs(x), Math.abs(z)) == h - 1) {
                    m.poser(x, Plateau.SOL - 1, z, Etats.axe("stripped_dark_oak_log", Math.abs(x) == h - 1 ? 'z'
                            : 'x'));
                }
            }
        }
        for (int[] c : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            m.poser(c[0] * (h - 1), Plateau.SOL - 2, c[1] * (h - 1), Etats.lanterne("lantern", true));
        }
        // le plancher : des lattes d'épicéa, un cadre de rondins
        Plateau.sol(m, h, (x, z) -> {
            if (Math.abs(x) == h && Math.abs(z) == h) {
                return "stripped_dark_oak_wood[axis=y]";
            }
            if (Math.abs(x) == h) {
                return "stripped_dark_oak_log[axis=z]";
            }
            if (Math.abs(z) == h) {
                return "stripped_dark_oak_log[axis=x]";
            }
            return Math.floorMod(z, 4) == 0 ? "stripped_spruce_wood[axis=x]" : "spruce_planks";
        });
    }

    /** Pose un bloc dans le repère d'un portique : {@code t} en travers, {@code l} le long (positif : vers le large). */
    private static void poserPortique(Maquette m, Sens s, int t, int y, int l, String bloc) {
        int signe = -s.signe();
        if (s.selonX()) {
            m.poser(signe * l, y, t, bloc);
        } else {
            m.poser(t, y, signe * l, bloc);
        }
    }

    /** Un portique : deux conteneurs debout et un couché par-dessus, sur des pieux. */
    private static void portique(Maquette m, Pinceau p, int h, Sens s) {
        String c = PORTIQUES[s.ordinal()];
        int l = Plateau.porte(h);
        int haut = Plateau.SOL + Forme.RANGS;
        for (int cote : new int[]{1, -1}) {
            for (int j = 0; j < 3; j++) {
                for (int k = 0; k < 3; k++) {
                    int t = cote * (h + 2 + j);
                    for (int y = FOND; y <= haut; y++) {
                        String bloc;
                        if (y <= Plateau.SOL - 1) {
                            bloc = j == 1 && k == 1 ? Etats.axe("spruce_log", 'y') : null;
                        } else if (j == 0 && k == 1) {
                            bloc = y % 2 == 0 ? c + "_concrete" : c + "_terracotta";
                        } else {
                            bloc = (y + j) % 2 == 0 ? c + "_concrete" : c + "_terracotta";
                        }
                        if (bloc != null) {
                            poserPortique(m, s, t, y, l + k, bloc);
                        }
                    }
                }
            }
            // le plancher sous le conteneur debout
            for (int j = -1; j < 4; j++) {
                for (int k = -1; k < 4; k++) {
                    poserPortique(m, s, cote * (h + 2 + j), Plateau.SOL - 1, l + k, "spruce_planks");
                }
            }
        }
        // le conteneur couché, en travers, par-dessus
        for (int t = -(h + 4); t <= h + 4; t++) {
            for (int y = haut + 1; y <= haut + 3; y++) {
                for (int k = 0; k < 3; k++) {
                    String bloc = y == haut + 3 ? c + "_concrete" : (Math.floorMod(t, 2) == 0 ? c + "_concrete"
                            : c + "_terracotta");
                    poserPortique(m, s, t, y, l + k, bloc);
                }
            }
        }
        // une bande jaune et noire sous le conteneur couché (attention, ça passe !)
        for (int t = -(h + 1); t <= h + 1; t++) {
            poserPortique(m, s, t, haut + 1, l, Math.floorMod(t, 2) == 0 ? "yellow_concrete" : "black_concrete");
        }
        // deux gyrophares
        poserPortique(m, s, h + 3, haut + 4, l, "redstone_lamp[lit=true]");
        poserPortique(m, s, -(h + 3), haut + 4, l, "redstone_lamp[lit=true]");
        poserPortique(m, s, h + 3, haut + 5, l, Etats.tige("lightning_rod", "up"));
        poserPortique(m, s, -(h + 3), haut + 5, l, Etats.tige("lightning_rod", "up"));
    }
}
