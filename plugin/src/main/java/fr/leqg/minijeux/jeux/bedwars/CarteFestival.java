package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Repere;
import fr.leqg.minijeux.monde.Toile;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * La grande carte du BedWars, « Le Festival » (logique pure, testée) : jusqu'à huit bases (pour 10 à 16 joueurs, par
 * équipes de deux) autour de la grande scène du festival LEQG. Chaque base est un coin du camping du festival : la
 * cour (le lit au centre, à découvert), un grand chapiteau rayé à la couleur de l'équipe, des fanions, une enceinte et
 * des bottes de foin. Entre deux bases voisines, une petite île aux diamants (la régie lumière : un pylône de
 * projecteurs). À mi-chemin du centre, les buvettes du festival, chacune avec son générateur d'émeraudes ; au centre,
 * la scène ronde sous son portique de projecteurs, « LEQG » en grandes lettres lumineuses sur ses quatre côtés, la
 * boule à facettes, et deux générateurs d'émeraudes sur la scène.
 */
public final class CarteFestival {

    /** Distance des bases, des îles aux diamants, des buvettes au centre. */
    static final int RAYON_BASES = 68;
    static final int RAYON_DIAMANTS = 63;
    static final int RAYON_BUVETTES = 38;
    /** Rayon de l'île du centre, de la scène, des îles aux diamants et des buvettes. */
    static final double RAYON_CENTRE = 24.0;
    static final double SCENE = 9.5;
    static final double RAYON_REGIE = 6.4;
    static final double RAYON_BUVETTE = 6.5;
    /** Le portique de la scène : demi-côté et hauteur de la poutre. */
    static final int PORTIQUE = 14;
    static final int POUTRE = 12;
    /** Le mot sur le portique. */
    static final String MOT = "LEQG";
    /** Le chapiteau d'une base : sa largeur (impaire) et sa longueur. */
    static final int CHAPITEAU_LARGEUR = 11;
    static final int CHAPITEAU_LONGUEUR = 6;

    /** Les matériaux de la cour du festival : un plancher de bois et des dalles. */
    static final Cour.Style STYLE = new Cour.Style(CarteFestival::plancher, "stripped_birch_log[axis=y]", "smooth_stone",
            "birch", "yellow_wool", "barrel[facing=up]", "enchanting_table");

    private CarteFestival() {
    }

    static String plancher(SplittableRandom rnd) {
        int n = rnd.nextInt(20);
        return n < 10 ? "birch_planks" : n < 16 ? "stripped_birch_wood[axis=y]" : n < 19 ? "smooth_stone" : "spruce_planks";
    }

    /** Les buvettes : dans un creux sur deux quand les bases sont en nombre pair (4 et plus), sinon dans chaque creux. */
    static boolean buvette(int creux, int equipes) {
        return equipes % 2 != 0 || equipes < 4 || creux % 2 == 0;
    }

    /** La carte pour {@code equipes} équipes (1 à 8). */
    public static CarteQG dessiner(int equipes, long graine) {
        if (equipes < 1 || equipes > CarteBedWars.GRANDE.basesMax()) {
            throw new IllegalArgumentException("équipes : " + equipes);
        }
        SplittableRandom rnd = new SplittableRandom(graine);
        Toile t = new Toile(CarteQG.SOL - 40, 112);
        List<CarteQG.Base> bases = new ArrayList<>();
        List<CarteQG.Gen> gens = new ArrayList<>();
        List<Terrain.Zone> zones = new ArrayList<>();
        int r = RAYON_BASES;
        double pas = 2 * Math.PI / equipes;
        List<Repere> reperesBases = new ArrayList<>();
        List<Repere> reperesRegies = new ArrayList<>();
        List<Repere> reperesBuvettes = new ArrayList<>();
        List<Centre.Allee> allees = new ArrayList<>();
        for (int i = 0; i < equipes; i++) {
            double a = Math.PI / 2 + pas * i;
            int bx = (int) Math.round(Math.cos(a) * r);
            int bz = (int) Math.round(Math.sin(a) * r);
            Repere rep = new Repere(t, bx, CarteQG.SOL, bz, Repere.versLePoint(-bx, -bz));
            reperesBases.add(rep);
            allees.add(Centre.Allee.vers(rep.x(0, Cour.ALLEE_BOUT), rep.z(0, Cour.ALLEE_BOUT), Centre.ALLEE_BASE, true));
            // entre cette base et la suivante : la régie (diamants ; à huit bases, pile entre deux bases voisines), et
            // parfois une buvette (émeraudes), au milieu du creux
            double am = a + pas / 2;
            double ad = a + Math.min(pas / 2, Math.PI / 8);
            int dx = (int) Math.round(Math.cos(ad) * RAYON_DIAMANTS);
            int dz = (int) Math.round(Math.sin(ad) * RAYON_DIAMANTS);
            reperesRegies.add(new Repere(t, dx, CarteQG.SOL, dz, Repere.versLePoint(-dx, -dz)));
            if (buvette(i, equipes)) {
                int vx = (int) Math.round(Math.cos(am) * RAYON_BUVETTES);
                int vz = (int) Math.round(Math.sin(am) * RAYON_BUVETTES);
                reperesBuvettes.add(new Repere(t, vx, CarteQG.SOL, vz, Repere.versLePoint(-vx, -vz)));
                allees.add(Centre.Allee.vers(vx, vz, Centre.ALLEE_RELAIS, false));
            }
        }
        centre(t, equipes, rnd.nextLong(), gens, zones, allees);
        for (int i = 0; i < equipes; i++) {
            bases.add(base(reperesBases.get(i), Equipe.values()[i], rnd.nextLong(), zones));
            gens.add(regie(reperesRegies.get(i), rnd.nextLong(), zones));
        }
        for (Repere b : reperesBuvettes) {
            gens.add(buvette(b, rnd.nextLong(), zones));
        }
        CarteQG.degagerPoteaux(t);
        t.relier();
        double demi = r + 24;
        CarteQG.Point spect = new CarteQG.Point(0.5, CarteQG.SOL + 42, 40.5, 180f, 38f);
        return new CarteQG(CarteBedWars.GRANDE, "sur la scène et aux buvettes", t, bases, gens, spect, demi, zones, r);
    }

    // ════════════════════════════════════════════════════════════
    //  Une base : la cour, le chapiteau, les fanions
    // ════════════════════════════════════════════════════════════

    static CarteQG.Base base(Repere r, Equipe e, long graine, List<Terrain.Zone> zones) {
        Toile t = r.toile();
        SplittableRandom rnd = new SplittableRandom(graine);
        Bruit b = new Bruit(graine);
        Ile ile = new Ile(r.ox(), r.oz(), Cour.RAYON_ILE, graine);
        ile.dessiner(t, r.oy(), 10, Ile.Style.PRAIRIE, rnd.nextLong());
        CarteQG.Base base = Cour.dessiner(r, e, ile, STYLE, rnd, zones);
        String coul = e.teinte();
        String autre = e == Equipe.BLANCHE ? "light_gray_wool" : "white_wool";
        // le chapiteau, derrière la cour, porte vers le lit
        Decor.tente(r, 0, Cour.DECOR_V - CHAPITEAU_LONGUEUR + 1, CHAPITEAU_LARGEUR, CHAPITEAU_LONGUEUR,
                coul + "_wool", autre, coul);
        // dedans : un plancher, un tapis de l'équipe de l'entrée au fond, des bottes de foin, une lumière ; devant,
        // deux bottes de foin et une enceinte de chaque côté
        int fond = Cour.DECOR_V - CHAPITEAU_LONGUEUR + 2;
        int demi = CHAPITEAU_LARGEUR / 2 - 1;
        for (int v = fond; v <= Cour.DECOR_V; v++) {
            for (int u = -demi; u <= demi; u++) {
                if (v < Cour.DECOR_V || Math.abs(u) <= 2) {
                    r.poser(u, 0, v, Math.abs(u) <= 1 ? coul + "_concrete" : "stripped_birch_wood[axis=y]");
                }
            }
        }
        for (int s : new int[]{-1, 1}) {
            r.poser(demi * s, 1, fond, "hay_block[axis=y]");
            r.poser((demi - 1) * s, 1, fond, "hay_block[axis={axeU}]");
            r.poser(demi * s, 2, fond, "lantern");
        }
        r.poser(0, 2, Cour.DECOR_V - 3, "light[level=13]");
        for (int s : new int[]{-1, 1}) {
            r.poser(7 * s, 1, Cour.DECOR_V, "hay_block[axis=y]");
            r.poser(7 * s, 1, Cour.DECOR_V + 1, "hay_block[axis={axeU}]");
            enceinte(r, 8 * s, Cour.DECOR_V - 2);
        }
        // des mâts à fanions à l'entrée, une guirlande entre eux
        Decor.guirlande(r, -8, 8, Cour.COUR_AVANT + 1, 5, "birch");
        r.poser(-8, 6, Cour.COUR_AVANT + 1, coul + "_banner[rotation={banniere}]");
        r.poser(8, 6, Cour.COUR_AVANT + 1, coul + "_banner[rotation={banniere}]");
        ile.herbes(t, r.oy(), rnd.nextLong(), 0.3);
        // quelques fleurs aux couleurs du festival
        String[] f = {"allium", "cornflower", "oxeye_daisy", "pink_tulip", "dandelion"};
        int m = (int) Math.ceil(ile.rayon + 2);
        for (int x = ile.cx - m; x <= ile.cx + m; x++) {
            for (int z = ile.cz - m; z <= ile.cz + m; z++) {
                if (ile.dedans(x, z) && "grass_block".equals(t.etat(x, r.oy(), z)) && t.vide(x, r.oy() + 1, z)
                        && b.lisse(x, z, 3.0) > 0.6 && b.hasard(x, 7, z) < 0.5) {
                    t.poser(x, r.oy() + 1, z, f[(int) (b.hasard(z, 5, x) * f.length)]);
                }
            }
        }
        return base;
    }

    /** Une enceinte de concert : une colonne noire, deux haut-parleurs (blocs musicaux), un juke-box dessus. */
    static void enceinte(Repere r, int u, int v) {
        r.poser(u, 1, v, "polished_blackstone");
        r.poser(u, 2, v, "note_block");
        r.poser(u, 3, v, "polished_blackstone");
        r.poser(u, 4, v, "note_block");
        r.poser(u, 5, v, "jukebox");
    }

    // ════════════════════════════════════════════════════════════
    //  La régie lumière (diamants) et les buvettes (émeraudes)
    // ════════════════════════════════════════════════════════════

    static CarteQG.Gen regie(Repere r, long graine, List<Terrain.Zone> zones) {
        Toile t = r.toile();
        SplittableRandom rnd = new SplittableRandom(graine);
        Ile ile = new Ile(r.ox(), r.oz(), RAYON_REGIE, graine);
        ile.dessiner(t, r.oy(), 8, Ile.Style.CRISTAL, rnd.nextLong());
        socle(r, "diamond_block", "smooth_quartz", "calcite");
        // le pylône de projecteurs, à l'arrière : un mât de barreaux, une rampe de lumières
        r.poser(0, 1, -4, "polished_blackstone");
        for (int y = 2; y <= 8; y++) {
            r.poser(0, y, -4, "iron_bars");
        }
        for (int u = -2; u <= 2; u++) {
            r.poser(u, 9, -4, u == 0 ? "polished_blackstone" : "iron_bars");
            if (u != 0) {
                r.poser(u, 8, -4, "end_rod[facing=down]");
            }
        }
        r.poser(0, 10, -4, "lightning_rod[facing=up]");
        ile.herbes(t, r.oy(), rnd.nextLong(), 0.3);
        double[] g = r.milieu(0, 1, 0);
        zones.add(new Terrain.Zone(g[0], g[2], 1.2, r.oy() + 1, r.oy() + 3));
        return new CarteQG.Gen(Ressource.DIAMANT, new CarteQG.Point(g[0], g[1], g[2], 0f, 0f));
    }

    static CarteQG.Gen buvette(Repere r, long graine, List<Terrain.Zone> zones) {
        Toile t = r.toile();
        SplittableRandom rnd = new SplittableRandom(graine);
        Ile ile = new Ile(r.ox(), r.oz(), RAYON_BUVETTE, graine);
        ile.dessiner(t, r.oy(), 8, Ile.Style.PRAIRIE, rnd.nextLong());
        socle(r, "emerald_block", "verdant_froglight", "birch_planks");
        // la buvette, à l'arrière : un comptoir, un toit rayé, des tonneaux, une enseigne lumineuse
        for (int u = -3; u <= 3; u++) {
            r.poser(u, 1, -4, Math.abs(u) == 3 ? "stripped_birch_log[axis=y]" : "birch_planks");
            r.poser(u, 2, -4, Math.abs(u) == 3 ? "stripped_birch_log[axis=y]" : "birch_slab[type=bottom]");
            r.poser(u, 1, -5, Math.abs(u) <= 1 ? "barrel[facing={avant}]" : null);
            for (int y = 3; y <= 4; y++) {
                if (Math.abs(u) == 3) {
                    r.poser(u, y, -4, "birch_fence");
                }
            }
            String rayure = Math.floorMod(u, 2) == 0 ? "lime_wool" : "white_wool";
            r.poser(u, 5, -4, rayure);
            r.poser(u, 5, -5, rayure);
            r.poser(u, 5, -3, rayure);
        }
        r.poser(0, 6, -5, "sea_lantern");
        r.poser(-1, 3, -5, "lantern");
        r.poser(1, 3, -5, "brewing_stand");
        for (int s : new int[]{-1, 1}) {
            r.poser(4 * s, 1, -2, "hay_block[axis=y]");
        }
        ile.herbes(t, r.oy(), rnd.nextLong(), 0.3);
        double[] g = r.milieu(0, 1, 0);
        zones.add(new Terrain.Zone(g[0], g[2], 1.2, r.oy() + 1, r.oy() + 3));
        return new CarteQG.Gen(Ressource.EMERAUDE, new CarteQG.Point(g[0], g[1], g[2], 0f, 0f));
    }

    /** Le socle d'un générateur (5 × 5) : la ressource au milieu, un anneau, des lanternes marines aux coins. */
    private static void socle(Repere r, String milieu, String anneau, String bord) {
        for (int du = -2; du <= 2; du++) {
            for (int dv = -2; dv <= 2; dv++) {
                int m = Math.max(Math.abs(du), Math.abs(dv));
                String b = m == 0 ? milieu : m == 1 ? anneau : Math.abs(du) == 2 && Math.abs(dv) == 2 ? "sea_lantern" : bord;
                r.poser(du, 0, dv, b);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le centre : la scène, le portique « LEQG », la boule à facettes
    // ════════════════════════════════════════════════════════════

    static void centre(Toile t, int equipes, long graine, List<CarteQG.Gen> gens, List<Terrain.Zone> zones,
                       List<Centre.Allee> allees) {
        SplittableRandom rnd = new SplittableRandom(graine);
        Bruit b = new Bruit(graine);
        int s = CarteQG.SOL;
        Ile ile = new Ile(0, 0, RAYON_CENTRE, graine);
        ile.dessiner(t, s, 16, Ile.Style.PRAIRIE, rnd.nextLong());
        int m = (int) Math.ceil(RAYON_CENTRE + 2);
        // la fosse : un dallage autour de la scène ; les allées, de la scène au bord de l'île
        for (int x = -m; x <= m; x++) {
            for (int z = -m; z <= m; z++) {
                if (!ile.dedans(x, z)) {
                    continue;
                }
                double d = Math.hypot(x + 0.5, z + 0.5);
                String allee = null;
                for (Centre.Allee a : allees) {
                    if (a.ecart(x + 0.5, z + 0.5) <= a.demiLargeur()) {
                        allee = a.versUneBase() ? "smooth_stone" : "birch_planks";
                        break;
                    }
                }
                if (d <= SCENE) {
                    continue;
                }
                if (allee != null) {
                    t.poser(x, s, z, allee);
                } else if (d <= PORTIQUE + 3.5) {
                    t.poser(x, s, z, b.hasard(x, 2, z) < 0.2 ? "andesite" : "polished_andesite");
                }
            }
        }
        scene(t);
        portique(t, allees);
        boule(t);
        // les émeraudes sur la scène : deux (4 équipes et plus) ou une au milieu
        int[][] spots = equipes >= 4 ? new int[][]{{-3, 0}, {3, 0}} : new int[][]{{0, 0}};
        for (int[] g : spots) {
            t.poser(g[0], s + 1, g[1], "emerald_block");
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                t.poser(g[0] + d[0], s + 1, g[1] + d[1], "verdant_froglight");
            }
            gens.add(new CarteQG.Gen(Ressource.EMERAUDE, new CarteQG.Point(g[0] + 0.5, s + 2, g[1] + 0.5, 0f, 0f)));
            zones.add(new Terrain.Zone(g[0] + 0.5, g[1] + 0.5, 1.2, s + 2, s + 4));
        }
        // des enceintes et des lampadaires autour de la fosse, entre les allées
        for (double[] c : Decor.places(allees, Math.toRadians(30))) {
            if (c[1] < Math.toRadians(22)) {
                break;
            }
            int x = (int) Math.round(Math.cos(c[0]) * (PORTIQUE + 5.5));
            int z = (int) Math.round(Math.sin(c[0]) * (PORTIQUE + 5.5));
            if (ile.dedans(x, z) && t.vide(x, s + 1, z)) {
                Repere rp = new Repere(t, x, s, z, Repere.versLePoint(-x, -z));
                enceinte(rp, 0, 0);
                rp.poser(-1, 1, 0, "hay_block[axis=y]");
                rp.poser(1, 1, 0, "hay_block[axis=y]");
            }
        }
        for (Centre.Allee a : allees) {
            if (!a.versUneBase()) {
                continue;
            }
            for (int cote : new int[]{-1, 1}) {
                double rr = PORTIQUE + 4.5;
                int x = (int) Math.round(a.dx() * rr - a.dz() * cote * 2.7);
                int z = (int) Math.round(a.dz() * rr + a.dx() * cote * 2.7);
                if (ile.dedans(x, z) && Centre.surAucuneAllee(allees, x, z, 0.6) && t.vide(x, s + 1, z)) {
                    Decor.lampadaire(t, x, s, z, 3, "birch");
                }
            }
        }
        // des fleurs sur l'herbe au bord de l'île
        for (int x = -m; x <= m; x++) {
            for (int z = -m; z <= m; z++) {
                double d = Math.hypot(x, z);
                if (d > PORTIQUE + 4 && ile.dedans(x, z) && "grass_block".equals(t.etat(x, s, z)) && t.vide(x, s + 1, z)
                        && Centre.surAucuneAllee(allees, x, z, 1.2) && b.lisse(x, z, 3.0) > 0.58
                        && b.hasard(x, 9, z) < 0.5) {
                    t.poser(x, s + 1, z, CarteQG.FLEURS.get((int) (b.hasard(z, 4, x) * CarteQG.FLEURS.size())));
                }
            }
        }
        ile.herbes(t, s, rnd.nextLong(), 0.25);
    }

    /** La scène ronde, un bloc plus haut que la fosse : un plancher sombre, un liseré lumineux, des marches. */
    private static void scene(Toile t) {
        int s = CarteQG.SOL;
        int m = (int) Math.ceil(SCENE + 1);
        for (int x = -m; x <= m; x++) {
            for (int z = -m; z <= m; z++) {
                double d = Math.hypot(x + 0.5, z + 0.5);
                if (d > SCENE) {
                    continue;
                }
                t.poser(x, s, z, "polished_blackstone");
                String dessus;
                if (d > SCENE - 1) {
                    dessus = "polished_blackstone_bricks";
                } else if (d > SCENE - 2) {
                    dessus = ((int) Math.floor(Math.atan2(z + 0.5, x + 0.5) * 8 / Math.PI) & 1) == 0
                            ? "light_blue_concrete" : "purple_concrete";
                } else {
                    dessus = ((x + z) & 1) == 0 ? "black_concrete" : "gray_concrete";
                }
                t.poser(x, s + 1, z, dessus);
            }
        }
        // une marche tout autour (on monte sur la scène de partout)
        for (int x = -m - 1; x <= m + 1; x++) {
            for (int z = -m - 1; z <= m + 1; z++) {
                double d = Math.hypot(x + 0.5, z + 0.5);
                if (d > SCENE && d <= SCENE + 1 && t.vide(x, s + 1, z)) {
                    t.poser(x, s, z, "polished_blackstone");
                    t.poser(x, s + 1, z, "polished_blackstone_brick_slab[type=bottom]");
                }
            }
        }
    }

    /**
     * Le portique de projecteurs au-dessus de la scène : une poutre carrée en haut (des projecteurs y pendent), portée
     * par huit piliers (jamais sur une allée), et « LEQG » en grandes lettres lumineuses debout sur chacun des quatre
     * côtés, sur un panneau noir, lisible de toutes les bases.
     */
    private static void portique(Toile t, List<Centre.Allee> allees) {
        int s = CarteQG.SOL;
        int h = PORTIQUE;
        int[][] normales = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        int largeur = CarteQG.largeur(MOT);
        for (int[] n : normales) {
            // « droite » = la droite de qui regarde ce côté depuis dehors (les lettres se lisent de dehors)
            int rx = n[1];
            int rz = -n[0];
            for (int k = -h; k <= h; k++) {
                int x = n[0] * h + rx * k;
                int z = n[1] * h + rz * k;
                t.poser(x, s + POUTRE, z, "polished_blackstone_bricks");
                // des projecteurs qui pendent sous la poutre, tous les trois blocs
                if (Math.floorMod(k, 3) == 0 && Math.abs(k) < h - 1) {
                    t.poser(x, s + POUTRE - 1, z, "end_rod[facing=down]");
                }
                // les piliers, à trois blocs des coins
                if (Math.abs(k) == h - 3 && Centre.surAucuneAllee(allees, x, z, 0.4)) {
                    t.poser(x, s + 1, z, "chiseled_polished_blackstone");
                    for (int y = 2; y < POUTRE; y++) {
                        t.poser(x, s + y, z, y % 4 == 0 ? "polished_blackstone_bricks" : "polished_blackstone_brick_wall");
                    }
                }
                // derrière les lettres, un panneau sombre (un bloc vers l'intérieur) : les lettres s'allument sur du
                // noir, comme un écran géant, et on ne voit jamais celles des autres côtés à l'envers au travers ; les
                // quatre panneaux se rejoignent aux coins, une rangée de dalles les coiffe
                int ix = x - n[0];
                int iz = z - n[1];
                if (Math.abs(k) <= h - 1) {
                    for (int y = 1; y <= 9; y++) {
                        t.poser(ix, s + POUTRE + y, iz, "black_concrete");
                    }
                    t.poser(ix, s + POUTRE + 10, iz, "polished_blackstone_brick_slab[type=bottom]");
                }
                // « LEQG » debout sur la poutre
                int col = k + largeur / 2;
                for (int ligne = 0; ligne <= 8; ligne++) {
                    if (CarteQG.pleinDansLeMot(MOT, col, ligne)) {
                        int i = col / (CarteQG.LETTRE_LARGEUR + CarteQG.LETTRE_ESPACE);
                        t.poser(x, s + POUTRE + 9 - ligne, z, lettre(i));
                    }
                }
            }
        }
        for (int[] c : new int[][]{{-h, -h}, {h, -h}, {h, h}, {-h, h}}) {
            t.poser(c[0], s + POUTRE + 1, c[1], "lantern");
        }
    }

    /** La lumière d'une lettre de « LEQG » (0 pour le L) : lanternes marines puis grenoglaces nacrées, comme le logo. */
    static String lettre(int i) {
        return i < 2 ? "sea_lantern" : "pearlescent_froglight";
    }

    /** La boule à facettes, suspendue au milieu du portique par des chaînes. */
    private static void boule(Toile t) {
        int s = CarteQG.SOL;
        int cy = s + POUTRE - 3;
        for (int x = -2; x <= 2; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -2; z <= 2; z++) {
                    double d = Math.sqrt(x * x + y * y + z * z);
                    if (d <= 2.3) {
                        boolean surface = d > 1.3;
                        t.poser(x, cy + y, z, !surface ? "sea_lantern" : ((x + y + z) & 1) == 0 ? "light_gray_stained_glass"
                                : "white_stained_glass");
                    }
                }
            }
        }
        for (int y = cy + 3; y <= s + POUTRE + 1; y++) {
            t.poser(0, y, 0, "iron_chain[axis=y]");
        }
        // les chaînes de la poutre vers le crochet de la boule : une croix de barreaux sous le haut du portique
        for (int k = -PORTIQUE + 2; k <= PORTIQUE - 2; k++) {
            t.poser(k, s + POUTRE + 1, 0, "iron_chain[axis=x]");
            t.poser(0, s + POUTRE + 1, k, k == 0 ? "iron_chain[axis=y]" : "iron_chain[axis=z]");
        }
    }
}
