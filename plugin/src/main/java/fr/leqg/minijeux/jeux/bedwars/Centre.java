package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Toile;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Le centre de la carte (logique pure) : le grand QG des LEQG. Une île ronde, une place pavée d'où part une allée vers
 * chaque base (et une plus fine vers chaque île aux diamants), et au milieu une tour carrée à contreforts : en bas,
 * une salle ouverte sur ses quatre côtés par de grandes arches, avec le ou les générateurs d'émeraudes ; au-dessus,
 * quatre écrans « ciel de nuit » (comme l'icône du serveur) encadrés d'un bandeau et d'une corniche, avec « QG » en
 * lettres lumineuses sous du verre, du bleu ciel au lilas comme le logo ; sur le toit, la salle radio aux fenêtres
 * éclairées et sa grande antenne. Autour : cerisiers en fleurs, lampadaires à l'entrée de chaque allée, bannières
 * bleu ciel et magenta.
 */
final class Centre {

    static final double RAYON = 20.0;
    /** Demi-côté de la tour (17 × 17), sans les contreforts qui débordent d'un bloc aux coins. */
    static final int TOUR = 8;
    /** Hauteur (au-dessus du sol) du plafond de la salle, du bas et du haut des écrans, du toit. */
    static final int PLAFOND = 7;
    static final int FACADE_BAS = 9;
    static final int FACADE_HAUT = 22;
    static final int TOIT = 23;
    /** Rangée du haut des lettres. */
    static final int LETTRES_HAUT = 19;
    /** Le mot des écrans. */
    static final String MOT = "QG";
    /** Demi-côté de la salle radio (9 × 9) et hauteur de son toit. */
    static final int RADIO = 4;
    static final int RADIO_TOIT = TOIT + 5;
    /** Rayon de la place pavée. */
    static final double PLACE = 14.5;
    /** Demi-largeur d'une allée vers une base, vers une île aux diamants. */
    static final double ALLEE_BASE = 1.6;
    static final double ALLEE_RELAIS = 0.9;

    /** Une allée : sa direction (unitaire) et sa demi-largeur. */
    record Allee(double dx, double dz, double demiLargeur, boolean versUneBase) {

        static Allee vers(double x, double z, double demiLargeur, boolean base) {
            double n = Math.max(1e-9, Math.hypot(x, z));
            return new Allee(x / n, z / n, demiLargeur, base);
        }

        double angle() {
            return Math.atan2(dz, dx);
        }

        /** Distance d'une colonne à l'axe de l'allée (négatif : derrière le centre). */
        double ecart(double x, double z) {
            return x * dx + z * dz < 0 ? Double.MAX_VALUE : Math.abs(-x * dz + z * dx);
        }
    }

    private Centre() {
    }

    static void dessiner(Toile t, int equipes, long graine, List<CarteQG.Gen> gens, List<Terrain.Zone> zones,
                         List<double[]> versBases, List<double[]> versRelais) {
        SplittableRandom rnd = new SplittableRandom(graine);
        Bruit b = new Bruit(graine);
        int s = CarteQG.SOL;
        List<Allee> allees = new ArrayList<>();
        for (double[] p : versBases) {
            allees.add(Allee.vers(p[0], p[1], ALLEE_BASE, true));
        }
        for (double[] p : versRelais) {
            allees.add(Allee.vers(p[0], p[1], ALLEE_RELAIS, false));
        }
        Ile ile = new Ile(0, 0, RAYON, graine);
        ile.dessiner(t, s, 16, Ile.Style.PRAIRIE, rnd.nextLong());
        place(t, ile, b, allees);
        tour(t, b);
        salle(t);
        salleRadio(t);
        antenne(t);
        // générateurs d'émeraudes : un au milieu (2-3 équipes), deux de part et d'autre (4 et plus)
        int[][] spots = equipes >= 4 ? new int[][]{{-3, 0}, {3, 0}} : new int[][]{{0, 0}};
        for (int[] g : spots) {
            t.poser(g[0], s, g[1], "emerald_block");
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                t.poser(g[0] + d[0], s, g[1] + d[1], "verdant_froglight");
            }
            gens.add(new CarteQG.Gen(Ressource.EMERAUDE, new CarteQG.Point(g[0] + 0.5, s + 1, g[1] + 0.5, 0f, 0f)));
            zones.add(new Terrain.Zone(g[0] + 0.5, g[1] + 0.5, 1.2, s + 1, s + 3));
        }
        // des lampadaires de part et d'autre de l'entrée de chaque allée vers une base
        for (Allee a : allees) {
            if (!a.versUneBase()) {
                continue;
            }
            for (int cote : new int[]{-1, 1}) {
                double r = PLACE - 0.6;
                int x = (int) Math.round(a.dx() * r - a.dz() * cote * 2.7);
                int z = (int) Math.round(a.dz() * r + a.dx() * cote * 2.7);
                if (ile.dedans(x, z) && surAucuneAllee(allees, x, z, 0.6) && t.vide(x, s + 1, z)) {
                    for (int y = 1; y <= 3; y++) {
                        t.poser(x, s + y, z, "dark_oak_fence");
                    }
                    t.poser(x, s + 4, z, "lantern");
                }
            }
        }
        // quatre cerisiers autour de la tour, loin des allées (ils encadrent la tour sans cacher ses écrans)
        for (int k = 0; k < 4; k++) {
            double a = angleLibre(allees, Math.toRadians(45 + 90 * k), Math.toRadians(25));
            int x = (int) Math.round(Math.cos(a) * 16.8);
            int z = (int) Math.round(Math.sin(a) * 16.8);
            if (ile.dedans(x, z) && "grass_block".equals(t.etat(x, s, z))) {
                CarteQG.cerisier(t, x, s, z, rnd.nextLong(), 2.8);
            }
        }
        // des massifs de fleurs bleues, mauves et blanches entre les allées, au bord de la place
        for (int x = -20; x <= 20; x++) {
            for (int z = -20; z <= 20; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > PLACE + 0.4 && d < 19 && ile.dedans(x, z) && "grass_block".equals(t.etat(x, s, z))
                        && t.vide(x, s + 1, z) && surAucuneAllee(allees, x, z, 1.2)
                        && b.lisse(x, z, 3.0) > 0.55 && b.hasard(x, 9, z) < 0.55) {
                    t.poser(x, s + 1, z, CarteQG.FLEURS.get((int) (b.hasard(z, 4, x) * CarteQG.FLEURS.size())));
                }
            }
        }
        ile.herbes(t, s, rnd.nextLong(), 0.25);
    }

    /** Aucune allée ne passe à moins de {@code marge} blocs (au-delà de sa demi-largeur) de cette colonne. */
    static boolean surAucuneAllee(List<Allee> allees, int x, int z, double marge) {
        for (Allee a : allees) {
            if (a.ecart(x, z) <= a.demiLargeur() + marge) {
                return false;
            }
        }
        return true;
    }

    /** L'angle le plus loin de toutes les allées, à moins de {@code ecartMax} de {@code a}. */
    static double angleLibre(List<Allee> allees, double a, double ecartMax) {
        double best = a;
        double bestEcart = -1;
        for (double d = -ecartMax; d <= ecartMax + 1e-9; d += Math.toRadians(1)) {
            double c = a + d;
            double ecart = Math.PI;
            for (Allee al : allees) {
                double e = Math.abs(Math.IEEEremainder(c - al.angle(), 2 * Math.PI));
                ecart = Math.min(ecart, e);
            }
            // à écart égal, rester près de la diagonale
            if (ecart > bestEcart + 1e-6 || (Math.abs(ecart - bestEcart) <= 1e-6 && Math.abs(d) < Math.abs(best - a))) {
                bestEcart = ecart;
                best = c;
            }
        }
        return best;
    }

    /**
     * La place autour de la tour : pavés (un peu de mousse par endroits), un anneau d'andésite polie au bord, et les
     * allées sombres, une par base et une plus fine par île aux diamants, de la tour jusqu'au bord de l'île.
     */
    private static void place(Toile t, Ile ile, Bruit b, List<Allee> allees) {
        int s = CarteQG.SOL;
        int m = (int) Math.ceil(RAYON + 2);
        for (int x = -m; x <= m; x++) {
            for (int z = -m; z <= m; z++) {
                if (!ile.dedans(x, z) || (Math.abs(x) <= TOUR && Math.abs(z) <= TOUR)) {
                    continue;
                }
                double d = Math.sqrt(x * x + z * z);
                String allee = null;
                for (Allee a : allees) {
                    double e = a.ecart(x, z);
                    if (e <= a.demiLargeur()) {
                        String c = a.versUneBase() && e > 0.6 ? "deepslate_tiles" : "polished_deepslate";
                        if (allee == null || c.equals("polished_deepslate")) {
                            allee = c;
                        }
                    }
                }
                if (allee != null) {
                    t.poser(x, s, z, allee);
                } else if (d <= PLACE) {
                    String p;
                    if (d > PLACE - 1.2) {
                        p = "polished_andesite";
                    } else if (b.lisse(x, z, 3.0) > 0.68) {
                        p = b.hasard(x, 1, z) < 0.6 ? "mossy_stone_bricks" : "stone_bricks";
                    } else {
                        p = b.hasard(x, 2, z) < 0.08 ? "cracked_stone_bricks" : "stone_bricks";
                    }
                    t.poser(x, s, z, p);
                }
            }
        }
    }

    /**
     * La tour du QG : contreforts aux quatre coins ; en bas la salle aux grandes arches ; un bandeau, puis les écrans
     * « ciel de nuit » avec « QG », éclairés par des projecteurs sous la corniche ; le toit et son parapet.
     */
    private static void tour(Toile t, Bruit b) {
        int s = CarteQG.SOL;
        int h = TOUR;
        // sol de la salle : damier sombre, et un liseré bleu ciel puis lilas (les couleurs du logo)
        for (int x = -h; x <= h; x++) {
            for (int z = -h; z <= h; z++) {
                String sol = (x + z) % 2 == 0 ? "polished_deepslate" : "deepslate_tiles";
                if (Math.max(Math.abs(x), Math.abs(z)) == h - 2) {
                    sol = x < -1 ? "light_blue_concrete" : x > 1 ? "purple_concrete"
                            : ((x + z) & 1) == 0 ? "light_blue_concrete" : "purple_concrete";
                }
                t.poser(x, s, z, sol);
            }
        }
        // les contreforts : 2 × 2 aux coins, d'un bloc en saillie, coiffés de murets et d'une lanterne
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                for (int y = 1; y <= TOIT; y++) {
                    for (int[] c : new int[][]{{h, h}, {h + 1, h}, {h, h + 1}, {h + 1, h + 1}}) {
                        boolean dehors = c[0] == h + 1 || c[1] == h + 1;
                        String bloc = dehors && (y == PLAFOND || y == FACADE_BAS - 1) ? "chiseled_deepslate"
                                : "polished_deepslate";
                        t.poser(sx * c[0], s + y, sz * c[1], bloc);
                    }
                }
                for (int[] c : new int[][]{{h, h}, {h + 1, h}, {h, h + 1}, {h + 1, h + 1}}) {
                    t.poser(sx * c[0], s + TOIT + 1, sz * c[1], "deepslate_brick_wall");
                }
                t.poser(sx * (h + 1), s + TOIT + 2, sz * (h + 1), "lantern");
            }
        }
        int[][] normales = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int[] n : normales) {
            // « droite » = la droite de qui regarde la façade de dehors
            int rx = n[1];
            int rz = -n[0];
            String versLeMur = cardinal(-n[0], -n[1]);
            for (int k = -h; k <= h; k++) {
                int x = n[0] * h + rx * k;
                int z = n[1] * h + rz * k;
                int ax = Math.abs(k);
                boolean coin = ax == h;
                // la salle : grande arche de 9 au milieu, piliers de part et d'autre
                for (int y = 1; y < PLAFOND; y++) {
                    String bloc;
                    if (coin) {
                        bloc = "polished_deepslate";
                    } else if (ax >= 5) {
                        bloc = y == 1 ? "polished_deepslate" : "deepslate_bricks";
                    } else if (y <= 4 || (y == 5 && ax <= 3)) {
                        bloc = null; // l'arche
                    } else if (y == 5) {
                        // l'arrondi de l'arche : escalier à l'envers, la marche contre le pilier
                        bloc = "deepslate_brick_stairs[facing=" + cardinal(rx * Integer.signum(k), rz * Integer.signum(k))
                                + ",half=top,shape=straight]";
                    } else {
                        bloc = k == 0 ? "chiseled_deepslate" : "deepslate_bricks"; // la clé de l'arche
                    }
                    t.poser(x, s + y, z, bloc);
                }
                t.poser(x, s + PLAFOND, z, "polished_deepslate");
                t.poser(x, s + FACADE_BAS - 1, z, "polished_deepslate");
                // bannières LEQG sur les piliers, dehors
                if (ax == 6) {
                    String coul = k < 0 ? "light_blue" : "magenta";
                    t.poser(x + n[0], s + 5, z + n[1], coul + "_wall_banner[facing=" + cardinal(n[0], n[1]) + "]");
                }
                if (coin) {
                    for (int y = FACADE_BAS; y <= TOIT; y++) {
                        t.poser(x, s + y, z, "polished_deepslate");
                    }
                    continue;
                }
                // le bandeau sous l'écran et la corniche au-dessus : l'écran est serti dans un cadre
                t.poser(x + n[0], s + FACADE_BAS - 1, z + n[1],
                        "deepslate_tile_stairs[facing=" + versLeMur + ",half=top,shape=straight]");
                t.poser(x + n[0], s + TOIT, z + n[1],
                        "deepslate_tile_stairs[facing=" + versLeMur + ",half=top,shape=straight]");
                // l'écran : le ciel de nuit, « QG » en lumière sous du verre teinté
                int col = k + largeurMot() / 2;
                for (int y = FACADE_BAS; y <= FACADE_HAUT; y++) {
                    int ligne = LETTRES_HAUT - y;
                    String bloc;
                    if (CarteQG.pleinDansLeMot(MOT, col, ligne)) {
                        bloc = lettreQG(col, ligne);
                        t.poser(x + n[0], s + y, z + n[1], degrade(col, largeurMot(), y));
                    } else {
                        bloc = ciel(b, k, y, col, ligne);
                    }
                    t.poser(x, s + y, z, bloc);
                }
                t.poser(x, s + TOIT, z, "polished_deepslate");
                // deux projecteurs sous la corniche
                if (ax == 4) {
                    t.poser(x + n[0], s + TOIT - 1, z + n[1], "end_rod[facing=down]");
                }
            }
        }
        // le toit et son parapet
        for (int x = -h + 1; x <= h - 1; x++) {
            for (int z = -h + 1; z <= h - 1; z++) {
                int m = Math.max(Math.abs(x), Math.abs(z));
                t.poser(x, s + TOIT, z, m == RADIO + 2 ? "deepslate_tiles" : "polished_deepslate");
            }
        }
        for (int k = -h + 1; k <= h - 1; k++) {
            for (int[] n : normales) {
                t.poser(n[0] * h + n[1] * k, s + TOIT + 1, n[1] * h - n[0] * k, "deepslate_tile_slab[type=bottom]");
            }
        }
        // l'intérieur de la tour au-dessus de la salle est vide (on ne le voit pas)
    }

    /** L'intérieur de la salle : plafond lumineux, lustre, lanternes sur potences, bannières LEQG. */
    private static void salle(Toile t) {
        int s = CarteQG.SOL;
        int h = TOUR;
        for (int x = -h + 1; x <= h - 1; x++) {
            for (int z = -h + 1; z <= h - 1; z++) {
                int ax = Math.abs(x);
                int az = Math.abs(z);
                boolean lumiere = (ax == 3 || ax == 0) && (az == 3 || az == 0) && !(ax == 0 && az == 0)
                        || (ax == 6 && az == 6);
                t.poser(x, s + PLAFOND, z, lumiere ? "pearlescent_froglight" : "polished_deepslate");
            }
        }
        // le lustre, au-dessus des têtes
        t.poser(0, s + PLAFOND - 1, 0, "iron_chain[axis=y]");
        t.poser(0, s + PLAFOND - 2, 0, "lantern[hanging=true]");
        int[][] normales = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int[] n : normales) {
            int rx = n[1];
            int rz = -n[0];
            for (int k : new int[]{-5, 5}) {
                // une lanterne pendue à une potence, de chaque côté de l'arche
                int x = n[0] * (h - 1) + rx * k;
                int z = n[1] * (h - 1) + rz * k;
                t.poser(x, s + 5, z, "dark_oak_fence");
                t.poser(x, s + 4, z, "lantern[hanging=true]");
            }
            for (int k : new int[]{-6, 6}) {
                // les bannières LEQG, dedans aussi
                int x = n[0] * (h - 1) + rx * k;
                int z = n[1] * (h - 1) + rz * k;
                t.poser(x, s + 5, z, (k < 0 ? "light_blue" : "magenta") + "_wall_banner[facing="
                        + cardinal(-n[0], -n[1]) + "]");
            }
        }
    }

    /**
     * La salle radio sur le toit : plus petite (9 × 9), ses fenêtres éclairées (vitres bleu ciel et lilas devant des
     * grenoglaces), une corniche, et la balise de l'antenne sur son toit.
     */
    private static void salleRadio(Toile t) {
        int s = CarteQG.SOL;
        int h = RADIO;
        int[][] normales = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int[] n : normales) {
            int rx = n[1];
            int rz = -n[0];
            for (int k = -h; k <= h; k++) {
                int x = n[0] * h + rx * k;
                int z = n[1] * h + rz * k;
                int ax = Math.abs(k);
                for (int y = TOIT + 1; y <= TOIT + 4; y++) {
                    String bloc;
                    if (ax == h || y == TOIT + 1 || y == TOIT + 4) {
                        bloc = "polished_deepslate";
                    } else if (ax == 1 || ax == 2) {
                        bloc = (k < 0 ? "light_blue" : "purple") + "_stained_glass_pane";
                        t.poser(n[0] * (h - 1) + rx * k, s + y, n[1] * (h - 1) + rz * k, "pearlescent_froglight");
                    } else {
                        bloc = "deepslate_bricks";
                    }
                    t.poser(x, s + y, z, bloc);
                }
                t.poser(x + n[0], s + RADIO_TOIT, z + n[1],
                        "deepslate_tile_stairs[facing=" + cardinal(-n[0], -n[1]) + ",half=top,shape=straight]");
            }
        }
        for (int x = -h; x <= h; x++) {
            for (int z = -h; z <= h; z++) {
                boolean pyramide = Math.abs(x) <= 1 && Math.abs(z) <= 1;
                t.poser(x, s + RADIO_TOIT, z, pyramide ? "iron_block" : "polished_deepslate");
                if (Math.max(Math.abs(x), Math.abs(z)) == h) {
                    t.poser(x, s + RADIO_TOIT + 1, z, Math.abs(x) == h && Math.abs(z) == h ? "deepslate_brick_wall"
                            : "deepslate_tile_slab[type=bottom]");
                }
            }
        }
        for (int[] c : new int[][]{{-h, -h}, {h, -h}, {h, h}, {-h, h}}) {
            t.poser(c[0], s + RADIO_TOIT + 2, c[1], "lantern");
        }
    }

    /** Largeur du mot des écrans. */
    static int largeurMot() {
        return CarteQG.largeur(MOT);
    }

    /**
     * Le ciel de nuit de l'écran, comme l'icône du serveur (et l'enseigne du Build Battle) : nuit profonde en haut
     * (obsidienne), bleu-violet, lavande en bas avec quelques nuages ; des étoiles (béton blanc, parfois une lanterne
     * marine) dans le ciel, jamais collées aux lettres. Les passages d'une couleur à l'autre sont tramés régulièrement.
     */
    static String ciel(Bruit b, int k, int y, int col, int ligne) {
        double t = (double) (y - FACADE_BAS) / (FACADE_HAUT - FACADE_BAS); // 0 en bas, 1 en haut
        boolean presDesLettres = false;
        for (int dc = -1; dc <= 1 && !presDesLettres; dc++) {
            for (int dl = -1; dl <= 1; dl++) {
                if (CarteQG.pleinDansLeMot(MOT, col + dc, ligne + dl)) {
                    presDesLettres = true;
                    break;
                }
            }
        }
        double h = b.hasard(k, y, 41);
        if (!presDesLettres && t > 0.42 && h < 0.13) {
            return h < 0.03 ? "sea_lantern" : "white_concrete";
        }
        int rangee = y - FACADE_BAS; // 0 en bas
        if (rangee == 0 || (rangee == 1 && !presDesLettres)) {
            double n = b.lisse(k * 1.0, y * 3.0, 2.5);
            if (rangee == 0 ? n > 0.5 : n > 0.72) {
                return n > 0.64 ? "white_wool" : "light_gray_wool";
            }
        }
        // du crépuscule (en bas) à la nuit : la lueur lavande ne monte pas derrière les lettres, qui ressortent sur la
        // nuit bleue puis noire ; les passages sont tramés (trame de Bayer 2 × 2), pas tirés au hasard
        int[] bayer = {0, 2, 3, 1};
        double seuil = (bayer[Math.floorMod(k, 2) + 2 * Math.floorMod(y, 2)] + 0.5) / 4.0;
        String[] bandes = {"light_blue_terracotta", "blue_terracotta", "obsidian"};
        double[] passage = {0, 0.33, 0.67, 1, 1, 1, 1, 1, 1.33, 1.67};
        double pos = rangee < passage.length ? passage[rangee] : 2;
        int i = (int) Math.floor(pos);
        if (i >= bandes.length - 1) {
            return bandes[bandes.length - 1];
        }
        return pos - i > seuil ? bandes[i + 1] : bandes[i];
    }

    /**
     * Le bloc lumineux d'une lettre de « QG » (colonne 0 à gauche, ligne 0 en haut) : lanternes marines pour le Q,
     * grenoglaces nacrées pour le G ; null hors des lettres.
     */
    static String lettreQG(int colonne, int ligne) {
        if (!CarteQG.pleinDansLeMot(MOT, colonne, ligne)) {
            return null;
        }
        return colonne < CarteQG.LETTRE_LARGEUR ? "sea_lantern" : "pearlescent_froglight";
    }

    /** Le verre devant une colonne des lettres : du bleu ciel (Q) au lilas (G), comme le dégradé du logo. */
    static String degrade(int col, int largeur, int y) {
        double t = (double) col / Math.max(1, largeur - 1);
        boolean pair = ((col + y) & 1) == 0;
        String c;
        if (t < 0.34) {
            c = "light_blue";
        } else if (t < 0.52) {
            c = pair ? "light_blue" : "purple";
        } else if (t < 0.8) {
            c = "purple";
        } else {
            c = pair ? "purple" : "magenta";
        }
        return c + "_stained_glass";
    }

    /**
     * La grande antenne de radio sur la salle radio, et son signal : une balise sous un verre bleu ciel ; plus haut dans
     * l'antenne, un verre magenta : le faisceau part bleu ciel et devient lilas (les couleurs du logo LEQG) en
     * traversant l'antenne vers le ciel.
     */
    private static void antenne(Toile t) {
        int s = CarteQG.SOL + RADIO_TOIT;
        // la balise (sa pyramide de fer est dans le toit) et son socle
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x != 0 || z != 0) {
                    t.remplir(x, s + 1, z, x, s + 2, z, "polished_blackstone_bricks");
                }
            }
        }
        t.poser(0, s + 1, 0, "beacon");
        t.poser(0, s + 2, 0, "light_blue_stained_glass");
        // le pylône : quatre montants, des anneaux
        for (int y = s + 3; y <= s + 12; y++) {
            boolean anneau = y == s + 5 || y == s + 8 || y == s + 12;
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
        t.poser(0, s + 12, 0, "magenta_stained_glass");
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            t.poser(c[0], s + 13, c[1], "end_rod[facing=up]");
        }
        for (int y = s + 13; y <= s + 21; y++) {
            t.poser(0, y, 0, "iron_bars");
        }
        // les bras de l'antenne et leurs feux
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            t.poser(d[0], s + 15, d[1], "iron_bars");
            t.poser(2 * d[0], s + 15, 2 * d[1], "end_rod[facing=" + cardinal(d[0], d[1]) + "]");
            t.poser(d[0], s + 18, d[1], "end_rod[facing=" + cardinal(d[0], d[1]) + "]");
        }
        t.poser(0, s + 22, 0, "lightning_rod[facing=up]");
        t.poser(0, s + 23, 0, "end_rod[facing=up]");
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
