package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;

/**
 * « Les Îles volcaniques » (logique pure) : huit îles de roche noire au coucher du soleil, chacune avec sa cabane de
 * pierre noire au toit de bois sombre, un arbre calciné et des lanternes d'âme ; quatre îles d'obsidienne entre elles,
 * avec les restes d'un portail ; au centre, un volcan en terrasses dont le cratère est rempli de lave (une lave tenue de
 * tous les côtés : elle ne coule jamais).
 */
final class DessinVolcans {

    static final int SOL = 64;
    static final int DEPARTS = 8;
    static final double RAYON_DEPARTS = 46;
    static final double RAYON_MILIEUX = 27;
    static final int CENTRE = 12;

    /** Roche volcanique : basalte, pierre noire, tuf, veines de magma dans la roche du dessous. */
    static final Socle.Theme VOLCAN = new Socle.Theme() {
        @Override
        public String dessus(Bruit b, int x, int y, int z, double d) {
            double h = b.hasard(x, y + 5, z);
            double l = b.lisse(x, z, 5.0);
            if (d < 1.2 && h < 0.4) {
                return "blackstone";
            }
            if (l > 0.66) {
                // les anciennes plaques de terre : un mélange de basalte lisse et de pierre noire
                return h < 0.5 ? "smooth_basalt" : "blackstone";
            }
            if (h < 0.025 && d > 2.5) {
                return "crying_obsidian";
            }
            if (h < 0.07) {
                return "netherrack";
            }
            if (h < 0.09) {
                return "crimson_nylium";
            }
            if (h < 0.3) {
                return "tuff";
            }
            if (h < 0.45) {
                return "smooth_basalt";
            }
            return "blackstone";
        }

        @Override
        public String sousDessus(Bruit b, int x, int y, int z, int k) {
            return b.hasard(x, y, z) < 0.3 ? "tuff" : "blackstone";
        }

        @Override
        public String roche(Bruit b, int x, int y, int z, int k, int prof, double d) {
            double r = b.hasard(x, y, z);
            if (d < 1.5 && b.lisse(x + y, z - y, 4.0) > 0.7) {
                return "magma_block";
            }
            if (k >= prof - 1 && r < 0.35) {
                return "obsidian";
            }
            if (b.lisse(x * 0.7 + y, z * 0.7 - y, 6.0) > 0.7) {
                return "basalt[axis=y]";
            }
            if (r < 0.2) {
                return "deepslate";
            }
            if (r < 0.3) {
                return r < 0.205 ? "gilded_blackstone" : "cobbled_deepslate";
            }
            return "blackstone";
        }

        @Override
        public void pendant(Maquette m, Bruit b, int x, int y, int z, double d) {
            double h = b.hasard(x, y, z);
            if (d > 2.0 && h < 0.07) {
                int n = 1 + (int) (b.hasard(z, y, x) * 3);
                for (int k = 0; k < n; k++) {
                    m.poserSiVide(x, y - k, z, k == n - 1 ? "polished_basalt[axis=y]" : "basalt[axis=y]");
                }
            } else if (d < 4 && d > 0.5 && h < 0.08) {
                m.poserSiVide(x, y, z, "weeping_vines[age=25]");
            }
        }
    };

    private DessinVolcans() {
    }

    static PlanSkyWars dessiner(long graine) {
        Assemblage a = new Assemblage(graine ^ 0x564F4CL);
        centre(a);
        int milieux = DEPARTS / 2;
        for (int i = 0; i < milieux; i++) {
            double[] c = Assemblage.place(i, milieux, RAYON_MILIEUX, Math.PI / DEPARTS);
            obsidienne(a, (int) c[0], (int) c[1], SOL + (i % 2 == 0 ? 1 : 0));
        }
        for (int i = 0; i < DEPARTS; i++) {
            double[] c = Assemblage.place(i, DEPARTS, RAYON_DEPARTS, 0);
            depart(a, i, (int) c[0], (int) c[1]);
        }
        // des blocs de roche qui flottent, plus bas, avec un peu de magma
        for (int i = 0; i < DEPARTS; i++) {
            double[] c = Assemblage.place(i, DEPARTS, 37, Math.PI / DEPARTS + 0.18);
            a.rocher(VOLCAN, c[0], c[1], SOL - 13 - (i % 3) * 4, 2.0 + (i % 2) * 0.8);
        }
        for (int i = 0; i < 6; i++) {
            double[] c = Assemblage.place(i, 6, 62, 0.3);
            a.rocher(VOLCAN, c[0], c[1], SOL + 4 - (i % 3) * 9, 2.4 + (i % 3) * 0.6);
        }
        // la lumière dorée de la fin d'après-midi (plus le coucher de soleil, trop sombre)
        return a.fin(CarteSkyWars.VOLCANS, SOL, 12_050, CENTRE + 1, RAYON_DEPARTS);
    }

    // ════════════════════════════════════════════════════════════
    //  Une île de départ : cabane de pierre noire, arbre calciné
    // ════════════════════════════════════════════════════════════

    static void depart(Assemblage a, int n, int cx, int cz) {
        Maquette m = a.m;
        Rep r = a.repere(cx, SOL, cz);
        int[] c = r.monde(0, 0, -2);
        Socle.ile(m, a.b, VOLCAN, c[0] + 0.5, c[2] + 0.5, 8.0, 1.5, SOL, 4.6, 2.0, 18, 1.7);
        a.depart(n, r);
        cabane(a, r, n);
        // l'« arbre » de basalte, à gauche, à l'écart des cages
        r.fonder(-6, -2, -6, -2, 1, 0, "blackstone", 3);
        arbreDeBasalte(a, r, -6, -2);
        // deux coffres dehors
        r.poser(-3, 0, 2, "blackstone");
        r.poser(-3, 1, 2, null);
        a.coffre(r, -3, 1, 2, 1, Butin.Sorte.ILE, n);
        r.poser(5, 0, 0, "polished_blackstone");
        r.remplir(5, 1, 0, 5, 3, 0, null);
        a.coffre(r, 5, 1, 0, 3, Butin.Sorte.ILE, n);
        // un lampadaire de pierre noire coiffé d'une grenouillère ocre, à l'écart des cages
        r.fonder(7, -2, 7, -2, 1, 0, "blackstone", 3);
        r.poser(7, 0, -2, "polished_blackstone");
        for (int y = 1; y <= 2; y++) {
            r.poser(7, y, -2, "polished_blackstone_wall");
        }
        r.poser(7, 3, -2, Etats.axe("ochre_froglight", 'y'));
        // de la pierre noire polie autour des cages, et rien qui dépasse dessous
        for (int u = -1; u <= 4; u++) {
            for (int v = -1; v <= 1; v++) {
                r.poser(u, 0, v, (u + v) % 2 == 0 ? "polished_blackstone" : "polished_blackstone_bricks");
                r.remplir(u, 1, v, u, 1 + PlanSkyWars.HAUTEUR_CAGE, v, null);
            }
        }
        // des herbes sèches et des champignons ici et là
        for (int x = cx - 12; x <= cx + 12; x++) {
            for (int z = cz - 12; z <= cz + 12; z++) {
                int y = Socle.dessus(m, x, z, SOL, SOL + 3);
                if (y < SOL || !m.vide(x, y + 1, z)) {
                    continue;
                }
                String id = m.id(x, y, z);
                double h = a.b.hasard(x, y + 9, z);
                if (id != null && id.endsWith("crimson_nylium") && h < 0.7) {
                    m.poser(x, y + 1, z, h < 0.45 ? "crimson_roots" : "crimson_fungus");
                }
            }
        }
        a.degager(r);
        // l'avant des cages reste libre
        for (int u = -1; u <= 4; u++) {
            for (int v = -1; v <= 1; v++) {
                r.remplir(u, 1, v, u, 1 + PlanSkyWars.HAUTEUR_CAGE, v, null);
            }
        }
    }

    /** La cabane de pierre noire au toit de bois sombre, un coffre au fond. */
    static void cabane(Assemblage a, Rep r, int n) {
        int v1 = -8;
        int v2 = -4;
        r.fonder(-3, v1 - 1, 3, v2 + 1, 1, 8, "polished_blackstone_bricks", 6);
        r.remplir(-2, 0, v1, 2, 0, v2, "dark_oak_planks");
        r.remplir(-3, 0, v1 - 1, 3, 0, v1 - 1, "polished_blackstone");
        r.remplir(-3, 0, v2 + 1, 3, 0, v2 + 1, "polished_blackstone");
        r.remplir(-3, 0, v1, -3, 0, v2, "polished_blackstone");
        r.remplir(3, 0, v1, 3, 0, v2, "polished_blackstone");
        for (int y = 1; y <= 3; y++) {
            for (int u = -2; u <= 2; u++) {
                for (int v = v1; v <= v2; v++) {
                    boolean bordU = u == -2 || u == 2;
                    boolean bordV = v == v1 || v == v2;
                    if (!bordU && !bordV) {
                        r.poser(u, y, v, null);
                        continue;
                    }
                    String e = bordU && bordV ? "basalt[axis=y]"
                            : (y == 1 ? "polished_blackstone_bricks"
                            : (a.b.hasard(r.x(u, v), y, r.z(u, v)) < 0.2 ? "cracked_polished_blackstone_bricks"
                            : "polished_blackstone_bricks"));
                    r.poser(u, y, v, e);
                }
            }
        }
        // vitres, bannières et tapis à la couleur de l'île (orange sur une île libre)
        a.peindre(r, n, -2, 2, -6, "{c}_stained_glass_pane", "orange");
        a.peindre(r, n, 2, 2, -6, "{c}_stained_glass_pane", "orange");
        a.peindre(r, n, 0, 2, v1, "{c}_stained_glass_pane", "orange");
        r.poser(0, 1, v2, Etats.porte("dark_oak_door", "{avant}", false, false, false));
        r.poser(0, 2, v2, Etats.porte("dark_oak_door", "{avant}", true, false, false));
        // toit plat à pans de bois sombre, rebord en dalles
        for (int k = 0; k <= 2; k++) {
            int y = 4 + k;
            int u = 3 - k;
            for (int v = v1 - 1; v <= v2 + 1; v++) {
                if (k < 2) {
                    r.poser(-u, y, v, Etats.escalier("dark_oak_stairs", "{droite}", false));
                    r.poser(u, y, v, Etats.escalier("dark_oak_stairs", "{gauche}", false));
                    for (int w = -u + 1; w <= u - 1; w++) {
                        if (v == v1 || v == v2) {
                            r.poser(w, y, v, "polished_blackstone_bricks");
                        }
                    }
                } else {
                    r.remplir(-1, y, v, 1, y, v, Etats.dalle("dark_oak_slab", "bottom"));
                }
            }
        }
        // une cheminée de pierre noire
        r.remplir(2, 4, v1 + 1, 2, 7, v1 + 1, "polished_blackstone_bricks");
        r.poser(2, 8, v1 + 1, Etats.dalle("polished_blackstone_brick_slab", "bottom"));
        a.peindre(r, n, 0, 4, v2 + 1, "{c}_stained_glass", "orange");
        a.peindre(r, n, -1, 2, v2 + 1, Etats.banniereMurale("{c}", "{avant}"), "orange");
        a.peindre(r, n, 1, 2, v2 + 1, Etats.banniereMurale("{c}", "{avant}"), "black");
        // de la lumière chaude sous le toit : champilampes dans le faîte
        r.poser(0, 5, -7, "shroomlight");
        r.poser(0, 5, -5, "shroomlight");
        r.poser(0, 4, -6, Etats.lanterne("lantern", true));
        a.coffre(r, 0, 1, v1 + 1, 0, Butin.Sorte.ILE, n);
        r.poser(-1, 1, v1 + 1, Etats.tourne("barrel", "up"));
        r.poser(1, 1, v1 + 1, Etats.tourne("blast_furnace", "{avant}"));
        for (int u = -1; u <= 1; u++) {
            for (int v = -6; v <= v2 - 1; v++) {
                a.peindre(r, n, u, 1, v, "{c}_carpet", "orange");
            }
        }
        for (int v = v2 + 1; v <= -2; v++) {
            r.poser(0, 0, v, "polished_blackstone_bricks");
            r.poser(0, 1, v, null);
        }
    }

    /**
     * Un « arbre » de basalte : une colonne de basalte qui se tord, deux branches de basalte poli, un champignon
     * carmin et des racines sur une touffe de nylium au pied, des lianes pleureuses qui pendent.
     */
    static void arbreDeBasalte(Assemblage a, Rep r, int u, int v) {
        int h = 4;
        r.poser(u, 0, v, "crimson_nylium");
        for (int y = 1; y <= h; y++) {
            r.poser(u, y, v, y == h ? "polished_basalt[axis=y]" : "basalt[axis=y]");
        }
        r.poser(u + 1, h, v, "basalt[axis={axeU}]");
        r.poser(u + 1, h + 1, v, "basalt[axis=y]");
        r.poser(u + 1, h + 2, v, "shroomlight");
        r.poser(u, h + 1, v, "basalt[axis=y]");
        r.poser(u, h + 2, v - 1, "basalt[axis={axeV}]");
        r.poser(u, h + 2, v, "crimson_nylium"); // le champignon tient sur sa touffe de nylium
        r.poser(u, h + 3, v, "crimson_fungus");
        r.poser(u, h + 1, v - 1, "weeping_vines[age=25]");
        r.poser(u + 2, h + 2, v, "nether_wart_block");
        r.poser(u + 2, h + 1, v, "weeping_vines_plant");
        r.poser(u + 2, h, v, "weeping_vines[age=25]");
        for (int[] d : new int[][]{{-1, 0}, {0, 1}, {1, 1}}) {
            if (!r.vide(u + d[0], -1, v + d[1]) || !r.vide(u + d[0], 0, v + d[1])) {
                r.poser(u + d[0], 0, v + d[1], "crimson_nylium");
                r.poserSiVide(u + d[0], 1, v + d[1], d[0] == 0 ? "crimson_roots" : "warped_roots");
            }
        }
    }

    /** Une colonne du cône posée à la hauteur {@code h} exactement (dessous rempli, dessus dégagé). */
    static void colonne(Maquette m, int x, int z, int sol, int h, String dessus) {
        for (int y = sol + 1; y < sol + h; y++) {
            if (m.vide(x, y, z)) {
                m.poser(x, y, z, "blackstone");
            }
        }
        m.poser(x, sol + h, z, dessus);
        for (int y = sol + h + 1; y <= sol + SOMMET + 1; y++) {
            m.poser(x, y, z, null);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les îles d'obsidienne : un vieux portail brisé
    // ════════════════════════════════════════════════════════════

    static void obsidienne(Assemblage a, int cx, int cz, int sol) {
        Maquette m = a.m;
        Bruit b = a.b;
        Socle.ile(m, b, VOLCAN, cx + 0.5, cz + 0.5, 6.4, 1.3, sol, 3.4, 1.4, 15, 1.6);
        Rep r = a.repere(cx, sol, cz);
        for (int u = -3; u <= 3; u++) {
            for (int v = -3; v <= 3; v++) {
                if (u * u + v * v <= 10) {
                    double h = b.hasard(cx + u, sol, cz + v);
                    r.poser(u, 0, v, h < 0.2 ? "crying_obsidian" : h < 0.5 ? "obsidian" : "polished_blackstone");
                    r.remplir(u, 1, v, u, 5, v, null);
                }
            }
        }
        // le portail brisé, à l'arrière : cadre d'obsidienne de 4 × 5, un coin cassé
        for (int y = 1; y <= 5; y++) {
            r.poser(-2, y, -3, y == 5 ? "crying_obsidian" : "obsidian");
            if (y <= 3) {
                r.poser(2, y, -3, "obsidian");
            }
        }
        r.poser(-1, 5, -3, "obsidian");
        r.poser(0, 5, -3, "crying_obsidian");
        r.poser(2, 4, -2, "obsidian"); // le morceau tombé
        r.poser(-2, 0, -3, "obsidian");
        r.poser(2, 0, -3, "obsidian");
        // des lanternes d'âme sur des murets, une de chaque côté
        for (int u : new int[]{-3, 3}) {
            r.poser(u, 1, 1, "polished_blackstone_wall");
            r.poser(u, 2, 1, Etats.lanterne("soul_lantern", false));
        }
        a.coffre(r, -2, 1, 0, 1, Butin.Sorte.MILIEU, -1);
        a.coffre(r, 2, 1, 0, 3, Butin.Sorte.MILIEU, -1);
        r.poser(-1, 1, 0, null);
        r.poser(1, 1, 0, null);
    }

    // ════════════════════════════════════════════════════════════
    //  Le centre : le volcan
    // ════════════════════════════════════════════════════════════

    /** Hauteur du cône au plus (au-dessus du plateau du centre) ; le bord du cratère monte encore au-dessus. */
    static final int SOMMET = 11;
    /** La surface du lac de lave, au-dessus du plateau du centre. */
    static final int LAVE = 9;

    static void centre(Assemblage a) {
        Maquette m = a.m;
        Bruit b = a.b;
        int sol = SOL + 2;
        Socle.ile(m, b, VOLCAN, 0.5, 0.5, CENTRE, 1.6, sol, 10, 0, 24, 1.6);
        // le cône : des terrasses qui montent de plus en plus raide vers le cratère (rayon 3), rempli de lave
        int[][] haut = new int[25][25];
        for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                haut[x + 12][z + 12] = -1;
                double r = Math.hypot(x, z);
                double d = r + (b.lisse(x, z, 3.0) - 0.5) * 1.2;
                if (d > 10.5) {
                    continue;
                }
                boolean cratere = r < 3.2;
                int h = cratere ? LAVE - 1 : (int) Math.min(SOMMET, Math.floor((10.5 - d) * 1.45));
                haut[x + 12][z + 12] = h;
                for (int y = sol + 1; y <= sol + h; y++) {
                    double hh = b.hasard(x, y, z);
                    // jamais de magma sur un dessus où l'on marche
                    String e = y == sol + h
                            ? (hh < 0.4 ? "basalt[axis=y]" : hh < 0.65 ? "blackstone" : hh < 0.85 ? "smooth_basalt" : "tuff")
                            : "blackstone";
                    m.poser(x, y, z, e);
                }
                if (cratere) {
                    m.poser(x, sol + LAVE - 1, z, "magma_block");
                    m.poser(x, sol + LAVE, z, "lava[level=0]");
                }
            }
        }
        // des fentes de magma sur les flancs (là où la paroi se voit, jamais sur un dessus) : la lueur se voit de loin
        for (int x = -11; x <= 11; x++) {
            for (int z = -11; z <= 11; z++) {
                int h = haut[x + 12][z + 12];
                if (h < 2 || Math.hypot(x, z) < 3.2) {
                    continue;
                }
                for (int y = 1; y < h; y++) {
                    boolean paroi = false;
                    for (int[] v : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int xx = x + v[0];
                        int zz = z + v[1];
                        int hv = Math.abs(xx) <= 12 && Math.abs(zz) <= 12 ? haut[xx + 12][zz + 12] : -1;
                        paroi |= hv < y;
                    }
                    if (paroi && b.lisse(x * 2.0 + y * 3, z * 2.0 - y * 3, 2.5) > 0.62) {
                        m.poser(x, sol + y, z, "magma_block");
                    }
                }
            }
        }
        // le bord du cratère : un anneau de colonnes de basalte, plus haut que la lave (personne n'y tombe d'un coup)
        double[] angles = {Math.PI / 2, Math.PI / 2 + 2 * Math.PI / 3, Math.PI / 2 + 4 * Math.PI / 3};
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                double r = Math.hypot(x, z);
                if (r < 3.2 || r >= 4.6) {
                    continue;
                }
                int base = Socle.dessus(m, x, z, sol, sol + SOMMET + 4);
                double hh = b.hasard(x, 91, z);
                int top = sol + LAVE + 2 + (hh < 0.4 ? 1 : 0) + (hh < 0.12 ? 1 : 0);
                for (int y = base + 1; y <= top; y++) {
                    m.poser(x, y, z, y == top ? "polished_basalt[axis=y]" : "basalt[axis=y]");
                }
            }
        }
        // trois feux de camp en feu de signal sur le bord, hors de portée : la fumée se voit de toutes les îles
        for (double ang : angles) {
            int x = (int) Math.round(Math.cos(ang) * 3.9);
            int z = (int) Math.round(Math.sin(ang) * 3.9);
            int y = Socle.dessus(m, x, z, sol, sol + SOMMET + 6);
            m.poser(x, y, z, Etats.axe("hay_block", 'y'));
            m.poser(x, y + 1, z, "campfire[facing=north,lit=true,signal_fire=true,waterlogged=false]");
        }
        // la lave est tenue de tous les côtés : un bloc de basalte partout où elle toucherait le vide
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                int y = sol + LAVE;
                if (!m.est(x, y, z, "lava")) {
                    continue;
                }
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    if (m.vide(x + d[0], y, z + d[1])) {
                        m.poser(x + d[0], y, z + d[1], "basalt[axis=y]");
                    }
                }
                if (m.vide(x, y - 1, z)) {
                    m.poser(x, y - 1, z, "magma_block");
                }
            }
        }
        // un sentier en escalier de pierre noire, au nord, jusqu'au replat du coffre d'en haut
        int replat = 6;
        for (int x = -1; x <= 1; x++) {
            for (int z = -7; z <= -6; z++) {
                colonne(m, x, z, sol, replat, "polished_blackstone");
            }
            for (int k = 1; k <= replat - 1; k++) {
                int z = -7 - k;
                int h = replat - k;
                if (Math.hypot(x, z) > CENTRE + 1.5) {
                    break;
                }
                colonne(m, x, z, sol, h, "polished_blackstone_bricks");
                m.poser(x, sol + h + 1, z, Etats.escalier("polished_blackstone_brick_stairs", "south", false));
                for (int y = sol + h + 2; y <= sol + h + 4; y++) {
                    m.poser(x, y, z, null);
                }
            }
        }
        a.coffre(0, sol + replat + 1, -6, "north", Butin.Sorte.CENTRE, -1);
        m.poser(-1, sol + replat + 1, -6, "polished_blackstone_wall");
        m.poser(-1, sol + replat + 2, -6, Etats.axe("ochre_froglight", 'y'));
        m.poser(1, sol + replat + 1, -6, "polished_blackstone_wall");
        m.poser(1, sol + replat + 2, -6, Etats.axe("ochre_froglight", 'y'));
        // quatre grottes au pied du volcan, chacune avec son coffre, et un coffre sur une terrasse en hauteur
        for (int i = 0; i < 4; i++) {
            double ang = Math.PI / 4 + i * Math.PI / 2;
            int x = (int) Math.round(Math.cos(ang) * 7);
            int z = (int) Math.round(Math.sin(ang) * 7);
            String face = Socle.face(x, z);
            int dx = Etats.dx(face);
            int dz = Etats.dz(face);
            // une niche creusée dans le flanc, ouverte vers l'extérieur
            for (int k = 0; k <= 3; k++) {
                for (int y = sol + 1; y <= sol + 2; y++) {
                    m.poser(x + dx * k, y, z + dz * k, null);
                }
            }
            m.poser(x, sol, z, "polished_blackstone_bricks");
            a.coffre(x, sol + 1, z, face, Butin.Sorte.CENTRE, -1);
            int lx = x + dx - dz;
            int lz = z + dz + dx;
            m.poser(lx, sol + 1, lz, "polished_blackstone_wall");
            m.poser(lx, sol + 2, lz, Etats.lanterne("soul_lantern", false));
        }
        // des braseros éteints et des colonnes de basalte autour
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4 + Math.PI / 8;
            int x = (int) Math.round(Math.cos(ang) * 11.2);
            int z = (int) Math.round(Math.sin(ang) * 11.2);
            int y = Socle.dessus(m, x, z, sol - 2, sol + 3);
            if (y < sol - 2) {
                continue;
            }
            int hh = 1 + (i % 3);
            for (int k = 1; k <= hh; k++) {
                m.poser(x, y + k, z, "basalt[axis=y]");
            }
            m.poser(x, y + hh + 1, z, Etats.lanterne("soul_lantern", false));
        }
    }
}
