package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Toile;

import java.util.List;
import java.util.SplittableRandom;

/**
 * Le centre de la carte (logique pure) : le grand QG des LEQG. Une île ronde, une place pavée, et au milieu une tour
 * carrée : en bas, une salle ouverte sur les quatre côtés par de grandes arches, avec le ou les générateurs
 * d'émeraudes sous un lustre ; au-dessus, quatre façades « ciel de nuit » (comme l'icône du serveur) avec « QG » en
 * lettres lumineuses, le Q en lanternes marines (bleu ciel), le G en grenoglaces nacrées (lilas) ; au sommet, une grande
 * antenne de radio. Autour : cerisiers en fleurs, lampadaires, bannières bleu ciel et magenta.
 */
final class Centre {

    static final double RAYON = 17.3;
    /** Demi-côté de la tour (13 × 13). */
    static final int TOUR = 6;
    /** Hauteur (au-dessus du sol) du plafond de la salle, du bas et du haut des façades, du toit. */
    static final int PLAFOND = 6;
    static final int FACADE_BAS = 7;
    static final int FACADE_HAUT = 17;
    static final int TOIT = 18;
    /** Rangée du haut des lettres. */
    static final int LETTRES_HAUT = 15;

    private Centre() {
    }

    static void dessiner(Toile t, int equipes, long graine, List<CarteQG.Gen> gens, List<Terrain.Zone> zones) {
        SplittableRandom rnd = new SplittableRandom(graine);
        int s = CarteQG.SOL;
        Ile ile = new Ile(0, 0, RAYON, graine);
        ile.dessiner(t, s, 15, Ile.Style.PRAIRIE, rnd.nextLong());
        place(t, ile, rnd);
        tour(t, rnd);
        antenne(t);
        // générateurs d'émeraudes : un au milieu (2-3 équipes), deux de part et d'autre (4 et plus)
        int[][] spots = equipes >= 4 ? new int[][]{{-3, 0}, {3, 0}} : new int[][]{{0, 0}};
        for (int[] g : spots) {
            t.poser(g[0], s, g[1], "emerald_block");
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                t.poser(g[0] + d[0], s, g[1] + d[1], "polished_diorite");
            }
            gens.add(new CarteQG.Gen(Ressource.EMERAUDE, new CarteQG.Point(g[0] + 0.5, s + 1, g[1] + 0.5, 0f, 0f)));
            zones.add(new Terrain.Zone(g[0] + 0.5, g[1] + 0.5, 1.2, s + 1, s + 3));
        }
        // le lustre au-dessus de la salle (au-dessus des têtes)
        t.poser(0, s + PLAFOND - 1, 0, "iron_chain[axis=y]");
        t.poser(0, s + PLAFOND - 2, 0, "lantern[hanging=true]");
        // cerisiers aux quatre coins, lampadaires autour de la place
        double[] angles = {45, 135, 225, 315};
        for (double a : angles) {
            int x = (int) Math.round(Math.cos(Math.toRadians(a)) * 13.5);
            int z = (int) Math.round(Math.sin(Math.toRadians(a)) * 13.5);
            if (ile.dedans(x, z)) {
                CarteQG.cerisier(t, x, s, z, rnd.nextLong());
            }
        }
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(22.5 + 45 * k);
            int x = (int) Math.round(Math.cos(a) * 12.0);
            int z = (int) Math.round(Math.sin(a) * 12.0);
            for (int y = 1; y <= 3; y++) {
                t.poser(x, s + y, z, "dark_oak_fence");
            }
            t.poser(x, s + 4, z, "lantern");
        }
        // massifs de fleurs bleues et mauves sous les cerisiers et le long du bord de la place
        String[] fleurs = {"cornflower", "allium", "azure_bluet", "lily_of_the_valley", "blue_orchid"};
        for (int x = -16; x <= 16; x++) {
            for (int z = -16; z <= 16; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 12.8 && d < 15.5 && ile.dedans(x, z) && "grass_block".equals(t.etat(x, s, z))
                        && t.vide(x, s + 1, z) && rnd.nextInt(5) == 0 && Math.min(Math.abs(x), Math.abs(z)) > 2) {
                    t.poser(x, s + 1, z, fleurs[rnd.nextInt(fleurs.length)]);
                }
            }
        }
        ile.herbes(t, s, rnd.nextLong(), 0.3);
    }

    /** La place autour de la tour : pavés, un anneau d'andésite polie, quatre allées sombres vers les bords. */
    private static void place(Toile t, Ile ile, SplittableRandom rnd) {
        int s = CarteQG.SOL;
        for (int x = -13; x <= 13; x++) {
            for (int z = -13; z <= 13; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 11.6 || !ile.dedans(x, z)) {
                    continue;
                }
                String b;
                if (Math.abs(x) <= 1 || Math.abs(z) <= 1) {
                    b = Math.abs(x) == 0 || Math.abs(z) == 0 ? "polished_deepslate" : "deepslate_tiles";
                } else if (d > 10.4) {
                    b = "polished_andesite";
                } else {
                    int n = rnd.nextInt(20);
                    b = n < 15 ? "stone_bricks" : n < 18 ? "mossy_stone_bricks" : "cracked_stone_bricks";
                }
                t.poser(x, s, z, b);
            }
        }
        // les allées continuent jusqu'au bord de l'île
        for (int k = 11; k <= 18; k++) {
            for (int w = -1; w <= 1; w++) {
                for (int[] p : new int[][]{{k, w}, {-k, w}, {w, k}, {w, -k}}) {
                    if (ile.dedans(p[0], p[1])) {
                        t.poser(p[0], s, p[1], w == 0 ? "polished_deepslate" : "deepslate_tiles");
                    }
                }
            }
        }
    }

    /** La tour du QG : salle aux arches, façades « ciel de nuit » avec « QG », corniche et toit. */
    private static void tour(Toile t, SplittableRandom rnd) {
        int s = CarteQG.SOL;
        int h = TOUR;
        // sol de la salle : damier sombre
        for (int x = -h + 1; x <= h - 1; x++) {
            for (int z = -h + 1; z <= h - 1; z++) {
                t.poser(x, s, z, (x + z) % 2 == 0 ? "polished_deepslate" : "deepslate_tiles");
            }
        }
        // les quatre côtés (n = normale sortante ; « droite » = la droite de qui regarde la façade de dehors)
        int[][] normales = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int[] n : normales) {
            int rx = n[1];
            int rz = -n[0];
            for (int k = -h; k <= h; k++) {
                int x = n[0] * h + rx * k;
                int z = n[1] * h + rz * k;
                boolean coin = Math.abs(k) == h;
                // la salle : arche de 5 de large au milieu
                for (int y = 1; y <= PLAFOND - 1; y++) {
                    String b;
                    if (coin || Math.abs(k) >= 5) {
                        b = "polished_deepslate";
                    } else if (Math.abs(k) <= 2 && y <= 4) {
                        b = null; // l'arche
                        if (y == 4 && Math.abs(k) == 2) {
                            // arrondi de l'arche : escalier à l'envers tourné vers l'intérieur de l'arche
                            String vers = cardinal(rx * Integer.signum(k), rz * Integer.signum(k));
                            b = "deepslate_brick_stairs[facing=" + vers + ",half=top,shape=straight]";
                        }
                    } else {
                        b = y == 1 ? "polished_deepslate" : "deepslate_bricks";
                    }
                    t.poser(x, s + y, z, b);
                }
                t.poser(x, s + PLAFOND, z, "polished_deepslate");
                // bannières LEQG de part et d'autre de l'arche
                if (Math.abs(k) == 4) {
                    String coul = Integer.signum(k) < 0 ? "light_blue" : "magenta";
                    t.poser(x + n[0], s + 4, z + n[1], coul + "_wall_banner[facing=" + cardinal(n[0], n[1]) + "]");
                }
                // la façade
                for (int y = FACADE_BAS; y <= FACADE_HAUT; y++) {
                    String b = coin ? "polished_deepslate" : ciel(y, rnd);
                    if (!coin) {
                        String l = lettreQG(k + 5, LETTRES_HAUT - y);
                        if (l != null) {
                            b = l;
                        } else if (y >= LETTRES_HAUT + 1 && rnd.nextInt(9) == 0) {
                            // une étoile dans le ciel de nuit, au-dessus des lettres : une baguette de l'End
                            t.poser(x + n[0], s + y, z + n[1], "end_rod[facing=" + cardinal(n[0], n[1]) + "]");
                        }
                    }
                    t.poser(x, s + y, z, b);
                }
                // corniche (escaliers à l'envers qui débordent) et parapet
                t.poser(x + n[0], s + TOIT, z + n[1], coin ? null
                        : "deepslate_tile_stairs[facing=" + cardinal(-n[0], -n[1]) + ",half=top,shape=straight]");
                t.poser(x, s + TOIT, z, "polished_deepslate");
                t.poser(x, s + TOIT + 1, z, coin ? "polished_deepslate" : "deepslate_tile_slab[type=bottom]");
            }
        }
        // plafond de la salle avec ses lumières, et le toit
        for (int x = -h + 1; x <= h - 1; x++) {
            for (int z = -h + 1; z <= h - 1; z++) {
                boolean lumiere = (Math.abs(x) == 3 && Math.abs(z) == 3) || (Math.abs(x) == 3 && z == 0)
                        || (x == 0 && Math.abs(z) == 3);
                t.poser(x, s + PLAFOND, z, lumiere ? "pearlescent_froglight" : "polished_deepslate");
                t.poser(x, s + TOIT, z, "polished_deepslate");
            }
        }
        // l'intérieur de la tour au-dessus de la salle est vide (on ne le voit pas)
    }

    /** Le bloc du ciel de nuit à cette hauteur (plus sombre en haut, plus violet en bas). */
    static String ciel(int y, SplittableRandom rnd) {
        // un dégradé en bandes douces, à peine tramé : violet en bas, bleu nuit au milieu, noir en haut
        double h = (y - FACADE_BAS) / (double) (FACADE_HAUT - FACADE_BAS);
        double v = h * 3 + (rnd.nextDouble() - 0.5) * 0.7;
        if (v < 0.75) {
            return "purple_concrete";
        }
        if (v < 1.55) {
            return "blue_concrete";
        }
        if (v < 2.25) {
            return "blue_terracotta";
        }
        return "black_concrete";
    }

    /**
     * Le bloc de « QG » à cette colonne (0 à 10, de gauche à droite) et cette rangée (0 en haut à 6), ou null : le Q en
     * lanternes marines (bleu ciel), le G en grenoglaces nacrées (lilas).
     */
    static String lettreQG(int colonne, int rangee) {
        if (rangee < 0 || rangee > 6 || colonne < 0 || colonne > 10 || colonne == 5) {
            return null;
        }
        boolean q = colonne < 5;
        String[] l = CarteQG.lettre(q ? 'Q' : 'G');
        if (l[rangee].charAt(q ? colonne : colonne - 6) != '#') {
            return null;
        }
        return q ? "sea_lantern" : "pearlescent_froglight";
    }

    /**
     * La grande antenne de radio sur le toit, et son signal : une balise au pied de l'antenne, sous un verre bleu
     * ciel ; plus haut dans l'antenne, un verre magenta : le faisceau part bleu ciel et devient lilas (les couleurs du
     * logo LEQG) en traversant l'antenne vers le ciel.
     */
    private static void antenne(Toile t) {
        int s = CarteQG.SOL + TOIT;
        // les quatre clochetons du toit, avec leur lanterne
        for (int[] c : new int[][]{{-TOUR, -TOUR}, {TOUR, -TOUR}, {TOUR, TOUR}, {-TOUR, TOUR}}) {
            t.poser(c[0], s + 1, c[1], "polished_deepslate");
            t.poser(c[0], s + 2, c[1], "polished_deepslate_wall[up=true]");
            t.poser(c[0], s + 3, c[1], "lantern");
        }
        // le socle : la pyramide de fer de la balise (dans le toit), la balise et ses verres
        t.remplir(-1, s, -1, 1, s, 1, "iron_block");
        t.remplir(-1, s + 1, -1, 1, s + 2, 1, "polished_blackstone_bricks");
        t.poser(0, s + 1, 0, "beacon");
        t.poser(0, s + 2, 0, "light_blue_stained_glass");
        // le pylône : quatre montants, des anneaux, de plus en plus fin
        for (int y = s + 3; y <= s + 14; y++) {
            boolean anneau = y == s + 6 || y == s + 10 || y == s + 14;
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    boolean coin = Math.abs(x) == 1 && Math.abs(z) == 1;
                    boolean centre = x == 0 && z == 0;
                    if (coin || (anneau && !centre)) {
                        t.poser(x, y, z, "iron_bars");
                    }
                }
            }
        }
        t.poser(0, s + 14, 0, "magenta_stained_glass");
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            t.poser(c[0], s + 15, c[1], "end_rod[facing=up]");
        }
        for (int y = s + 15; y <= s + 24; y++) {
            t.poser(0, y, 0, "iron_bars");
        }
        // les bras de l'antenne et leurs feux
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            t.poser(d[0], s + 18, d[1], "iron_bars");
            t.poser(2 * d[0], s + 18, 2 * d[1], "end_rod[facing=" + cardinal(d[0], d[1]) + "]");
            t.poser(d[0], s + 21, d[1], "end_rod[facing=" + cardinal(d[0], d[1]) + "]");
        }
        t.poser(0, s + 25, 0, "lightning_rod[facing=up]");
        t.poser(0, s + 26, 0, "end_rod[facing=up]");
    }

    /** Le point cardinal d'une direction (dx, dz). */
    static String cardinal(int dx, int dz) {
        if (dx > 0) {
            return "east";
        }
        if (dx < 0) {
            return "west";
        }
        return dz > 0 ? "south" : "north";
    }
}
