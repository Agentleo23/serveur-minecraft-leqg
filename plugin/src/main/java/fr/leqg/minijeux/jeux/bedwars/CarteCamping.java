package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Repere;
import fr.leqg.minijeux.monde.Toile;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * La carte « Le Camping » du BedWars (logique pure, testée), de taille moyenne (1 à 4 bases) : les vacances entre
 * potes. Chaque base est un emplacement de camping : la cour en terre battue (le lit au centre, à découvert), et
 * derrière, la caravane de l'équipe à sa couleur, son auvent rayé, une table et des chaises pliantes, un feu de camp,
 * des sapins et une guirlande lumineuse à l'entrée. À côté de chaque base, l'îlot du pêcheur (les diamants), avec sa
 * petite tente. Au centre : le kiosque du camping (les émeraudes sous son toit), le grand feu de camp et ses bancs,
 * l'étang aux nénuphars et son ponton, le mirador, des tentes et des sapins.
 */
public final class CarteCamping {

    /** Distance des bases au centre, des îlots aux diamants au centre. */
    static final int RAYON_BASES = 44;
    static final int RAYON_DIAMANTS = 33;
    /** Rayon de l'île du centre et du plancher du kiosque. */
    static final double RAYON_CENTRE = 20.0;
    static final double KIOSQUE = 6.5;
    static final double RAYON_ILOT = 6.4;
    /** La caravane : de u -4 à 4, de v {@link #CARAVANE_FOND} à {@link #CARAVANE_AVANT}. */
    static final int CARAVANE_AVANT = Cour.DECOR_V - 1;
    static final int CARAVANE_FOND = CARAVANE_AVANT - 3;

    /** Les matériaux de la cour du camping : terre battue. */
    static final Cour.Style STYLE = new Cour.Style(CarteCamping::terre, "mud_bricks", "packed_mud", "spruce",
            "white_wool", "barrel[facing=up]", "enchanting_table");

    private CarteCamping() {
    }

    static String terre(SplittableRandom rnd) {
        int n = rnd.nextInt(20);
        return n < 9 ? "coarse_dirt" : n < 15 ? "packed_mud" : n < 18 ? "rooted_dirt" : "mud_bricks";
    }

    /** La carte pour {@code equipes} équipes (1 à 4). */
    public static CarteQG dessiner(int equipes, long graine) {
        if (equipes < 1 || equipes > CarteBedWars.CAMPING.basesMax()) {
            throw new IllegalArgumentException("équipes : " + equipes);
        }
        SplittableRandom rnd = new SplittableRandom(graine);
        Toile t = new Toile(CarteQG.SOL - 40, 112);
        List<CarteQG.Base> bases = new ArrayList<>();
        List<CarteQG.Gen> gens = new ArrayList<>();
        List<Terrain.Zone> zones = new ArrayList<>();
        int r = RAYON_BASES;
        double decalage = Math.min(Math.PI / equipes, Math.toRadians(36));
        List<Repere> reperesBases = new ArrayList<>();
        List<Repere> reperesIlots = new ArrayList<>();
        List<Centre.Allee> allees = new ArrayList<>();
        for (int i = 0; i < equipes; i++) {
            double a = Math.PI / 2 + 2 * Math.PI * i / equipes;
            int bx = (int) Math.round(Math.cos(a) * r);
            int bz = (int) Math.round(Math.sin(a) * r);
            Repere rep = new Repere(t, bx, CarteQG.SOL, bz, Repere.versLePoint(-bx, -bz));
            reperesBases.add(rep);
            allees.add(Centre.Allee.vers(rep.x(0, Cour.ALLEE_BOUT), rep.z(0, Cour.ALLEE_BOUT), Centre.ALLEE_BASE, true));
            double ad = a + decalage;
            int dx = (int) Math.round(Math.cos(ad) * RAYON_DIAMANTS);
            int dz = (int) Math.round(Math.sin(ad) * RAYON_DIAMANTS);
            reperesIlots.add(new Repere(t, dx, CarteQG.SOL, dz, Repere.versLePoint(-dx, -dz)));
            allees.add(Centre.Allee.vers(dx, dz, Centre.ALLEE_RELAIS, false));
        }
        centre(t, equipes, rnd.nextLong(), gens, zones, allees);
        for (int i = 0; i < equipes; i++) {
            bases.add(base(reperesBases.get(i), Equipe.values()[i], rnd.nextLong(), zones));
            gens.add(ilot(reperesIlots.get(i), rnd.nextLong(), zones));
        }
        CarteQG.degagerPoteaux(t);
        t.relier();
        double demi = r + 24;
        CarteQG.Point spect = new CarteQG.Point(0.5, CarteQG.SOL + 30, r + 14.5, 180f, 28f);
        return new CarteQG(CarteBedWars.CAMPING, "sous le kiosque du centre", t, bases, gens, spect, demi, zones, r);
    }

    // ════════════════════════════════════════════════════════════
    //  Une base : la cour, la caravane, les sapins
    // ════════════════════════════════════════════════════════════

    static CarteQG.Base base(Repere r, Equipe e, long graine, List<Terrain.Zone> zones) {
        Toile t = r.toile();
        SplittableRandom rnd = new SplittableRandom(graine);
        Bruit b = new Bruit(graine);
        Ile ile = new Ile(r.ox(), r.oz(), Cour.RAYON_ILE, graine);
        ile.dessiner(t, r.oy(), 10, Ile.Style.PRAIRIE, rnd.nextLong());
        CarteQG.Base base = Cour.dessiner(r, e, ile, STYLE, rnd, zones);
        caravane(r, e);
        // le coin repas sous l'auvent : une table et deux chaises pliantes, une glacière
        r.poser(-1, 1, Cour.DECOR_V, "spruce_fence");
        r.poser(-1, 2, Cour.DECOR_V, "spruce_slab[type=bottom]");
        r.poser(-2, 1, Cour.DECOR_V, "spruce_stairs[facing={droite},half=bottom,shape=straight]");
        r.poser(0, 1, Cour.DECOR_V, "spruce_stairs[facing={gauche},half=bottom,shape=straight]");
        r.poser(2, 1, Cour.DECOR_V, "barrel[facing=up]");
        r.poser(2, 2, Cour.DECOR_V, "potted_poppy");
        // le feu de camp de l'emplacement, à droite de la caravane
        Decor.feuDeCamp(t, r.x(8, Cour.DECOR_V), r.oy(), r.z(8, Cour.DECOR_V), new int[]{0, 0, 0, 0});
        // des sapins sur les côtés
        int[][] sapins = {{-10, Cour.DECOR_V}, {-11, -1}, {11, -1}};
        for (int[] s : sapins) {
            int x = r.x(s[0], s[1]);
            int z = r.z(s[0], s[1]);
            if (ile.dedans(x, z) && ile.distanceRelative(x, z) < 0.9) {
                Decor.sapin(t, x, r.oy(), z, 6 + rnd.nextInt(3), b);
            }
        }
        // la guirlande lumineuse à l'entrée de l'emplacement, et le fanion de l'équipe
        Decor.guirlande(r, -8, 8, Cour.COUR_AVANT + 1, 5, "spruce");
        r.poser(-8, 6, Cour.COUR_AVANT + 1, e.teinte() + "_banner[rotation={banniere}]");
        r.poser(8, 6, Cour.COUR_AVANT + 1, e.teinte() + "_banner[rotation={banniere}]");
        // des fleurs des champs sur l'herbe
        ile.herbes(t, r.oy(), rnd.nextLong(), 0.3);
        fleurs(t, ile, r.oy(), b);
        return base;
    }

    /**
     * La caravane de l'équipe, de profil face à la cour : le bas à la couleur de l'équipe, le haut blanc, des fenêtres,
     * une porte, les coins arrondis, quatre roues ; un auvent rayé devant, sur deux mâts.
     */
    static void caravane(Repere r, Equipe e) {
        String bas = e.teinte() + "_concrete";
        int av = CARAVANE_AVANT;
        int fd = CARAVANE_FOND;
        for (int u = -5; u <= 5; u++) {
            for (int v = fd; v <= av; v++) {
                for (int y = 2; y <= 5; y++) {
                    boolean bord = Math.abs(u) == 5 || v == fd || v == av;
                    boolean coin = Math.abs(u) == 5 && (y == 5 || y == 2) && (v == fd || v == av);
                    if (coin) {
                        continue; // les coins arrondis
                    }
                    String bloc;
                    if (!bord) {
                        bloc = y == 2 ? "spruce_planks" : null;
                    } else if (y == 4 && v == av && (Math.abs(u) == 2 || Math.abs(u) == 3)) {
                        bloc = "glass_pane";
                    } else if (y == 4 && Math.abs(u) == 5 && v == (fd + av) / 2) {
                        bloc = "glass_pane";
                    } else if (y == 3 && u != 0) {
                        bloc = "white_concrete"; // la bande blanche entre le bas coloré et le haut
                    } else {
                        bloc = y <= 3 ? bas : "white_concrete";
                    }
                    if (bloc != null) {
                        r.poser(u, y, v, bloc);
                    }
                }
                // le toit, et sa lucarne
                r.poser(u, 6, v, Math.abs(u) == 5 ? "smooth_quartz_slab[type=bottom]" : "smooth_quartz");
            }
        }
        r.poser(0, 2, av, "birch_door[facing={arriere},half=lower,hinge=left,open=false]");
        r.poser(0, 3, av, "birch_door[facing={arriere},half=upper,hinge=left,open=false]");
        r.poser(1, 7, (fd + av) / 2, "smooth_quartz_slab[type=bottom]");
        r.poser(0, 7, (fd + av) / 2, "glass");
        r.poser(-1, 7, (fd + av) / 2, "smooth_quartz_slab[type=bottom]");
        // dedans : une lumière douce derrière les fenêtres
        r.poser(0, 4, fd + 1, "light[level=12]");
        // les roues et le timon
        for (int u : new int[]{-3, 3}) {
            r.poser(u, 1, fd, "black_concrete");
            r.poser(u, 1, av, "black_concrete");
        }
        r.poser(-6, 1, (fd + av) / 2, "polished_blackstone_wall");
        r.poser(-7, 1, (fd + av) / 2, "polished_blackstone_wall");
        // l'auvent rayé, sur deux mâts, et une lanterne
        for (int u = -4; u <= 4; u++) {
            String rayure = Math.floorMod(u, 2) == 0 ? e.teinte() + "_wool" : "white_wool";
            r.poser(u, 5, av + 1, rayure);
            r.poser(u, 5, av + 2, rayure);
        }
        for (int u : new int[]{-4, 4}) {
            for (int y = 1; y <= 4; y++) {
                r.poser(u, y, av + 2, "spruce_fence");
            }
        }
        r.poser(2, 4, av + 2, "lantern[hanging=true]");
    }

    private static void fleurs(Toile t, Ile ile, int sol, Bruit b) {
        String[] f = {"dandelion", "poppy", "oxeye_daisy", "cornflower", "azure_bluet"};
        int m = (int) Math.ceil(ile.rayon + 2);
        for (int x = ile.cx - m; x <= ile.cx + m; x++) {
            for (int z = ile.cz - m; z <= ile.cz + m; z++) {
                if (ile.dedans(x, z) && "grass_block".equals(t.etat(x, sol, z)) && t.vide(x, sol + 1, z)
                        && b.lisse(x, z, 3.0) > 0.62 && b.hasard(x, 7, z) < 0.5) {
                    t.poser(x, sol + 1, z, f[(int) (b.hasard(z, 5, x) * f.length)]);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  L'îlot du pêcheur (les diamants)
    // ════════════════════════════════════════════════════════════

    static CarteQG.Gen ilot(Repere r, long graine, List<Terrain.Zone> zones) {
        Toile t = r.toile();
        SplittableRandom rnd = new SplittableRandom(graine);
        Ile ile = new Ile(r.ox(), r.oz(), RAYON_ILOT, graine);
        ile.dessiner(t, r.oy(), 8, Ile.Style.CRISTAL, rnd.nextLong());
        for (int du = -2; du <= 2; du++) {
            for (int dv = -2; dv <= 2; dv++) {
                int m = Math.max(Math.abs(du), Math.abs(dv));
                String bloc = m == 0 ? "diamond_block" : m == 1 ? "spruce_planks"
                        : Math.abs(du) == 2 && Math.abs(dv) == 2 ? "sea_lantern" : "stripped_spruce_log[axis={axeU}]";
                r.poser(du, 0, dv, bloc);
            }
        }
        // la petite tente du pêcheur, à l'arrière, et sa canne à pêche plantée (une barrière et un fil)
        Decor.tente(r, 0, -5, 5, 3, "green_wool", "white_wool", "lime");
        r.poser(3, 1, -3, "spruce_fence");
        r.poser(3, 2, -3, "spruce_fence");
        r.poser(3, 3, -3, "lantern");
        r.poser(-3, 1, -1, "barrel[facing=up]");
        r.poser(-3, 2, -1, "lantern");
        ile.herbes(t, r.oy(), rnd.nextLong(), 0.3);
        double[] g = r.milieu(0, 1, 0);
        zones.add(new Terrain.Zone(g[0], g[2], 1.2, r.oy() + 1, r.oy() + 3));
        return new CarteQG.Gen(Ressource.DIAMANT, new CarteQG.Point(g[0], g[1], g[2], 0f, 0f));
    }

    // ════════════════════════════════════════════════════════════
    //  Le centre : le kiosque, le feu, l'étang, le mirador
    // ════════════════════════════════════════════════════════════

    static void centre(Toile t, int equipes, long graine, List<CarteQG.Gen> gens, List<Terrain.Zone> zones,
                       List<Centre.Allee> allees) {
        SplittableRandom rnd = new SplittableRandom(graine);
        Bruit b = new Bruit(graine);
        int s = CarteQG.SOL;
        Ile ile = new Ile(0, 0, RAYON_CENTRE, graine);
        ile.dessiner(t, s, 16, Ile.Style.PRAIRIE, rnd.nextLong());
        // les allées de terre battue, du kiosque au bord de l'île
        int m = (int) Math.ceil(RAYON_CENTRE + 2);
        for (int x = -m; x <= m; x++) {
            for (int z = -m; z <= m; z++) {
                double d = Math.hypot(x + 0.5, z + 0.5);
                if (!ile.dedans(x, z) || d <= KIOSQUE) {
                    continue;
                }
                for (Centre.Allee a : allees) {
                    if (a.ecart(x + 0.5, z + 0.5) <= a.demiLargeur()) {
                        t.poser(x, s, z, a.versUneBase() ? (b.hasard(x, 1, z) < 0.7 ? "packed_mud" : "coarse_dirt")
                                : "coarse_dirt");
                        break;
                    }
                }
            }
        }
        kiosque(t, allees);
        // les émeraudes sous le kiosque : une au milieu (2-3 équipes), deux de part et d'autre (4)
        int[][] spots = equipes >= 4 ? new int[][]{{-2, 0}, {2, 0}} : new int[][]{{0, 0}};
        for (int[] g : spots) {
            t.poser(g[0], s, g[1], "emerald_block");
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                if (!"emerald_block".equals(t.etat(g[0] + d[0], s, g[1] + d[1]))) {
                    t.poser(g[0] + d[0], s, g[1] + d[1], "verdant_froglight");
                }
            }
            gens.add(new CarteQG.Gen(Ressource.EMERAUDE, new CarteQG.Point(g[0] + 0.5, s + 1, g[1] + 0.5, 0f, 0f)));
            zones.add(new Terrain.Zone(g[0] + 0.5, g[1] + 0.5, 1.2, s + 1, s + 3));
        }
        // dans les creux entre les allées : le feu de camp, l'étang, le mirador, puis des tentes
        List<double[]> creux = Decor.places(allees, Math.toRadians(50));
        int k = 0;
        for (double[] c : creux) {
            if (c[1] < Math.toRadians(48)) {
                break; // trop étroit entre deux allées
            }
            double a = c[0];
            int cx = (int) Math.round(Math.cos(a) * 13);
            int cz = (int) Math.round(Math.sin(a) * 13);
            switch (k++) {
                case 0 -> Decor.feuDeCamp(t, cx, s, cz, new int[]{1, 1, 1, 1});
                case 1 -> etang(t, ile, cx, cz, b, allees);
                case 2 -> mirador(t, (int) Math.round(Math.cos(a) * 14), (int) Math.round(Math.sin(a) * 14));
                default -> {
                    Repere rt = new Repere(t, (int) Math.round(Math.cos(a) * 14), s, (int) Math.round(Math.sin(a) * 14),
                            Repere.versLePoint(-Math.cos(a), -Math.sin(a)));
                    String[] couleurs = {"orange", "light_blue", "yellow", "magenta"};
                    String c1 = couleurs[k % couleurs.length];
                    Decor.tente(rt, 0, -2, 5, 3, c1 + "_wool", "white_wool", c1);
                }
            }
        }
        // des sapins au bord de l'île, loin des allées et des décors
        for (int i = 0; i < 14; i++) {
            double a = 2 * Math.PI * i / 14 + rnd.nextDouble() * 0.2;
            int x = (int) Math.round(Math.cos(a) * 17.5);
            int z = (int) Math.round(Math.sin(a) * 17.5);
            if (ile.dedans(x, z) && ile.distanceRelative(x, z) < 0.92 && Centre.surAucuneAllee(allees, x, z, 2.5)
                    && libreAutour(t, x, s, z, 2)) {
                Decor.sapin(t, x, s, z, 6 + rnd.nextInt(4), b);
            }
        }
        // des lampadaires à l'entrée de chaque allée vers une base
        for (Centre.Allee a : allees) {
            if (!a.versUneBase()) {
                continue;
            }
            for (int cote : new int[]{-1, 1}) {
                double rr = KIOSQUE + 2.5;
                int x = (int) Math.round(a.dx() * rr - a.dz() * cote * 2.7);
                int z = (int) Math.round(a.dz() * rr + a.dx() * cote * 2.7);
                if (ile.dedans(x, z) && Centre.surAucuneAllee(allees, x, z, 0.6) && t.vide(x, s + 1, z)) {
                    Decor.lampadaire(t, x, s, z, 3, "spruce");
                }
            }
        }
        ile.herbes(t, s, rnd.nextLong(), 0.3);
    }

    /** Rien de posé au-dessus du sol dans ce carré (un sapin n'y pousse pas sur un décor). */
    private static boolean libreAutour(Toile t, int x, int s, int z, int r) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int y = 1; y <= 4; y++) {
                    String e = t.etat(x + dx, s + y, z + dz);
                    if (e != null && !CarteQG.plante(e)) {
                        return false;
                    }
                }
                String sol = t.etat(x + dx, s, z + dz);
                if (sol == null || !sol.equals("grass_block")) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Le kiosque du camping : un plancher rond en sapin cerclé de rondins, huit poteaux (jamais sur une allée) et un
     * toit en cône (bardeaux de sapin en escalier, huit arêtes de chêne noir), une lanterne au sommet, un plafond plat
     * et des lanternes pendues dessous.
     */
    static void kiosque(Toile t, List<Centre.Allee> allees) {
        int s = CarteQG.SOL;
        int m = (int) Math.ceil(KIOSQUE + 1);
        for (int x = -m; x <= m; x++) {
            for (int z = -m; z <= m; z++) {
                double d = Math.hypot(x + 0.5, z + 0.5);
                if (d <= KIOSQUE) {
                    t.poser(x, s, z, d > KIOSQUE - 1 ? "stripped_spruce_log[axis=y]" : "spruce_planks");
                }
                // le toit en cône, débordant d'un bloc : des bardeaux de sapin, huit arêtes de chêne noir, chaque
                // marche du cône en escalier (il monte vers la pointe), le bord en dalles
                if (d <= KIOSQUE + 1) {
                    t.poser(x, s + hauteurToit(d), z, d > KIOSQUE ? "dark_oak_slab[type=bottom]" : toit(x, z));
                }
            }
        }
        // dessous, un plafond plat de planches à six blocs du plancher : rien ne laisse passer le jour entre les
        // marches du cône
        for (int x = -m; x <= m; x++) {
            for (int z = -m; z <= m; z++) {
                double d = Math.hypot(x + 0.5, z + 0.5);
                if (d <= KIOSQUE && hauteurToit(d) > 6) {
                    t.poser(x, s + 6, z, "spruce_planks");
                }
            }
        }
        // huit poteaux sur le bord, sauf sur les allées
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 8 + Math.PI / 4 * i;
            int x = (int) Math.floor(Math.cos(a) * (KIOSQUE - 1.2));
            int z = (int) Math.floor(Math.sin(a) * (KIOSQUE - 1.2));
            if (!Centre.surAucuneAllee(allees, x, z, 0.6)) {
                continue;
            }
            int top = 6;
            while (top < 14 && t.vide(x, s + top, z)) {
                top++;
            }
            for (int y = 1; y < top; y++) {
                t.poser(x, s + y, z, "stripped_spruce_log[axis=y]");
            }
        }
        // le lustre : une lanterne au milieu du plafond, quatre autour ; une lanterne au sommet du toit
        t.poser(0, s + hauteurToit(0.7) + 1, 0, "lantern");
        for (int[] d : new int[][]{{0, 0}, {3, 0}, {-4, 0}, {0, 3}, {0, -4}}) {
            t.poser(d[0], s + 5, d[1], "lantern[hanging=true]");
        }
    }

    /** La hauteur du toit du kiosque (au-dessus du sol) à cette distance de son axe. */
    static int hauteurToit(double d) {
        return 6 + (int) Math.floor((KIOSQUE + 1 - d) * 0.6);
    }

    /**
     * Le bloc du toit du kiosque en (x, z) (hors du bord) : une planche, ou un escalier qui monte vers la pointe quand le
     * voisin du côté du bord est plus bas ; en chêne noir sur les huit arêtes, en sapin entre elles.
     */
    static String toit(int x, int z) {
        double cx = x + 0.5;
        double cz = z + 0.5;
        double d = Math.hypot(cx, cz);
        double a = Math.atan2(cz, cx);
        double a0 = Math.round(a / (Math.PI / 4)) * (Math.PI / 4);
        String bois = d * Math.abs(Math.sin(a - a0)) <= 0.5 ? "dark_oak" : "spruce";
        if (d < 1.5) {
            return bois + "_planks"; // la pointe
        }
        // le voisin vers le bord, sur l'axe le plus proche de la pente
        int ox = Math.abs(cx) >= Math.abs(cz) ? (cx > 0 ? 1 : -1) : 0;
        int oz = ox == 0 ? (cz > 0 ? 1 : -1) : 0;
        double dn = Math.hypot(cx + ox, cz + oz);
        if (dn <= KIOSQUE && hauteurToit(dn) >= hauteurToit(d)) {
            return bois + "_planks";
        }
        String face = ox == 1 ? "west" : ox == -1 ? "east" : oz == 1 ? "north" : "south";
        return bois + "_stairs[facing=" + face + ",half=bottom,shape=straight]";
    }

    /** L'étang : de l'eau calme cerclée d'herbe, des nénuphars, et un petit ponton de planches. */
    static void etang(Toile t, Ile ile, int cx, int cz, Bruit b, List<Centre.Allee> allees) {
        int s = CarteQG.SOL;
        List<int[]> eau = new ArrayList<>();
        for (int x = cx - 5; x <= cx + 5; x++) {
            for (int z = cz - 5; z <= cz + 5; z++) {
                double d = Math.hypot(x - cx, z - cz) + (b.lisse(x, z, 2.5) - 0.5) * 1.6;
                if (d <= 3.6) {
                    eau.add(new int[]{x, z});
                }
            }
        }
        // l'eau ne touche jamais le bord de l'île, une allée ou le kiosque : sinon, on garde le sol
        List<int[]> ok = new ArrayList<>();
        for (int[] p : eau) {
            boolean sur = true;
            for (int dx = -1; dx <= 1 && sur; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int x = p[0] + dx;
                    int z = p[1] + dz;
                    if (!ile.dedans(x, z) || ile.distanceRelative(x, z) > 0.88 || !Centre.surAucuneAllee(allees, x, z, 0.5)
                            || Math.hypot(x + 0.5, z + 0.5) <= KIOSQUE + 1) {
                        sur = false;
                        break;
                    }
                }
            }
            if (sur) {
                ok.add(p);
            }
        }
        for (int[] p : ok) {
            t.poser(p[0], s, p[1], "water");
            t.poser(p[0], s - 1, p[1], b.hasard(p[0], 3, p[1]) < 0.5 ? "clay" : "sand");
            t.poser(p[0], s + 1, p[1], null);
        }
        for (int[] p : ok) {
            if (b.hasard(p[0], 9, p[1]) < 0.14) {
                t.poser(p[0], s + 1, p[1], "lily_pad");
            }
        }
        // le ponton : trois planches qui s'avancent du bord vers le milieu de l'étang
        int dx = Integer.signum(-cx);
        int dz = dx == 0 ? Integer.signum(-cz) : 0;
        for (int k = 1; k <= 3; k++) {
            int x = cx + dx * k;
            int z = cz + dz * k;
            if ("water".equals(t.etat(x, s, z)) || "grass_block".equals(t.etat(x, s, z))) {
                t.poser(x, s, z, "spruce_planks");
                t.poser(x, s + 1, z, null);
            }
        }
        // des roseaux (canne à sucre) sur la rive
        for (int[] p : ok) {
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = p[0] + d[0];
                int z = p[1] + d[1];
                if ("grass_block".equals(t.etat(x, s, z)) && t.vide(x, s + 1, z) && b.hasard(x, 12, z) < 0.12) {
                    t.poser(x, s + 1, z, "sugar_cane[age=0]");
                    t.poser(x, s + 2, z, "sugar_cane[age=0]");
                }
            }
        }
    }

    /** Le mirador : quatre pieds de rondins, une plateforme, un garde-fou et un petit toit (du décor). */
    static void mirador(Toile t, int cx, int cz) {
        int s = CarteQG.SOL;
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            for (int y = 1; y <= 13; y++) {
                t.poser(cx + c[0] * 2, s + y, cz + c[1] * 2, y <= 8 ? "spruce_log[axis=y]" : "spruce_fence");
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean bord = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                if (!(Math.abs(dx) == 2 && Math.abs(dz) == 2)) {
                    t.poser(cx + dx, s + 8, cz + dz, "spruce_planks");
                    if (bord) {
                        t.poser(cx + dx, s + 9, cz + dz, "spruce_fence");
                    }
                }
                t.poser(cx + dx, s + 14, cz + dz, Math.abs(dx) == 2 || Math.abs(dz) == 2 ? "spruce_slab[type=bottom]"
                        : "spruce_planks");
            }
        }
        t.poser(cx, s + 15, cz, "spruce_slab[type=bottom]");
        t.poser(cx, s + 13, cz, "lantern[hanging=true]");
        // des traverses entre les pieds, à mi-hauteur : une barrière tendue d'un pied à l'autre sur chaque côté
        for (int k = -1; k <= 1; k++) {
            t.poser(cx + k, s + 4, cz - 2, "spruce_fence");
            t.poser(cx + k, s + 4, cz + 2, "spruce_fence");
            t.poser(cx - 2, s + 4, cz + k, "spruce_fence");
            t.poser(cx + 2, s + 4, cz + k, "spruce_fence");
        }
    }
}
