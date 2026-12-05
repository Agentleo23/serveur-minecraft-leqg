package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.bedwars.Equipe;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * « Le Canyon » (logique pure) : deux villages de terre cuite perchés sur leurs mesas, de part et d'autre d'un canyon
 * au fond duquel coule une rivière. On passe par le pont de cordes du milieu (court, à découvert, au-dessus du vide),
 * par le fond du canyon (on y descend par des sentiers taillés dans la falaise, on traverse la rivière, on remonte en
 * face : long, mais à l'abri des regards) ou par les ponts suspendus tendus entre les cheminées de fée, tout en haut
 * (on y monte par les échelles : de là, on voit et on tire sur tout). Entre les mesas et le canyon, les terrasses sont
 * semées de buttes et de rochers derrière lesquels on se cache. La moitié bleue est la moitié rouge tournée d'un
 * demi-tour.
 */
final class DessinCanyon {

    static final int FOND = 50;
    static final int MILIEU = 64;
    static final int PLATEAU = 70;
    static final int HAUT = 82;
    static final int BAS = FOND - 8;
    static final PlanDrapeau.Zone LIMITE = new PlanDrapeau.Zone(-75, BAS, -42, 74, 118, 41);

    private static final String[] STRATES = {"orange_terracotta", "terracotta", "yellow_terracotta", "white_terracotta",
            "terracotta", "red_terracotta", "orange_terracotta", "brown_terracotta", "light_gray_terracotta",
            "terracotta", "orange_terracotta", "white_terracotta"};

    private DessinCanyon() {
    }

    static PlanDrapeau dessiner(long graine) {
        Maquette m = new Maquette();
        Bruit b = new Bruit(graine ^ 0xCA2701L);
        int[][] h = new int[75][84];
        for (int x = -75; x < 0; x++) {
            for (int z = -42; z <= 41; z++) {
                h[x + 75][z + 42] = hauteur(b, x, z);
            }
        }
        terrain(m, b, h);
        rampes(m, h);
        sentiers(m, h);
        pont(m);
        cheminees(m, b, h);
        village(m, b);
        decor(m, b, h);
        tranche(m, b);
        Paysage.murInvisible(m, LIMITE, LIMITE.y1(), LIMITE.y2());
        m = Paysage.finir(m);

        PlanDrapeau.Bloc socle = new PlanDrapeau.Bloc(-55, PLATEAU + 3, -1);
        List<PlanArene.Point> app = new ArrayList<>();
        // en éventail devant les arches de la grande maison
        for (int i = 0; i < 8; i++) {
            double z = -7.5 + i * 2;
            app.add(new PlanArene.Point(-67.5 - Math.round(Math.abs(z + 0.5) / 3.0), PLATEAU + 1, z, -90f, 0f));
        }
        PlanDrapeau.Base rouge = new PlanDrapeau.Base(Equipe.ROUGE, socle, app,
                new PlanArene.Point(-59.5, PLATEAU + 20, -0.5, -90f, 35f),
                new PlanDrapeau.Zone(-72, PLATEAU, -8, -66, PLATEAU + 6, 7), new PlanDrapeau.Bloc(-55, PLATEAU, -1));
        List<PlanDrapeau.Bloc> chemins = List.of(new PlanDrapeau.Bloc(-20, MILIEU + 1, -1),
                new PlanDrapeau.Bloc(-3, FOND + 1, -36), new PlanDrapeau.Bloc(-4, HAUT + 1, -16));
        return new PlanDrapeau(CarteDrapeau.CANYON, m, List.of(rouge, rouge.tournee(Equipe.BLEUE)),
                new PlanArene.Point(0.5, 108, -62.5, 0f, 38f), 11200, LIMITE, FOND - 2, HAUT + 4, BAS + 4, chemins);
    }

    // ════════════════════════════════════════════════════════════
    //  Le relief
    // ════════════════════════════════════════════════════════════

    static int bord(int x, int z) {
        return Math.min(x - LIMITE.x1(), Math.min(z - LIMITE.z1(), LIMITE.z2() - z));
    }

    /** Les couloirs où l'on ne met ni butte ni rocher : la grande route et les deux routes de côté. */
    static boolean couloir(int x, int z) {
        return Math.abs(z + 0.5) < 4.5 || Math.abs(z + 26) < 3 || Math.abs(z - 25) < 3;
    }

    static int hauteur(Bruit b, int x, int z) {
        double ax = Math.abs(x + 0.5);
        double bruit = b.fractal(x, z, 9, 2);
        int base;
        // le bord du canyon, un peu déchiqueté
        double bordCanyon = 7.5 + (b.lisse(z, x * 0.1, 5) - 0.5) * 2.4;
        if (ax < bordCanyon) {
            base = FOND + (ax > 5.5 ? 1 : 0);
        } else if (x > -40) {
            base = MILIEU;
            // des buttes sur les terrasses (pas sur les routes)
            double n = b.fractal(x + 300, z, 11, 2);
            if (n > 0.64 && !couloir(x, z) && ax > 12) {
                base = MILIEU + 3 + (int) ((n - 0.64) * 30);
            }
        } else if (x > -47) {
            base = MILIEU + (-40 - x);
        } else {
            base = PLATEAU;
        }
        // les falaises du bord de la carte
        int d = bord(x, z);
        if (d < (ax < bordCanyon + 2 ? 4 : 9)) {
            base = Math.max(base, PLATEAU + (int) Math.round((9 - d) * 1.6 + bruit * 3));
        }
        return base;
    }

    /**
     * La tranche de la carte, au nord et au sud (ce que voient les spectateurs) : une falaise pleine, sans trou de
     * sentier ni bout de rivière coupé net.
     */
    private static void tranche(Maquette m, Bruit b) {
        for (int x = -75; x < 0; x++) {
            for (int z : new int[]{LIMITE.z1() + 1, LIMITE.z2() - 1}) {
                int top = hauteur(b, x, z);
                for (int y = BAS; y <= top; y++) {
                    if (m.vide(x, y, z)) {
                        m.poser(x, y, z, y == top ? "red_sandstone" : strate(y, x, z));
                    }
                }
            }
        }
    }

    private static String strate(int y, int x, int z) {
        return STRATES[Math.floorMod(y + (int) Math.floor(Math.sin((x + z) / 23.0) * 1.5), STRATES.length)];
    }

    private static void terrain(Maquette m, Bruit b, int[][] h) {
        for (int x = -75; x < 0; x++) {
            for (int z = -42; z <= 41; z++) {
                int top = h[x + 75][z + 42];
                double ax = Math.abs(x + 0.5);
                for (int y = BAS; y <= top; y++) {
                    String e;
                    if (y < FOND - 3) {
                        e = "stone";
                    } else if (y == top) {
                        double r = b.hasard(x, y, z);
                        if (top == FOND || top == FOND + 1) {
                            e = r < 0.6 ? "red_sand" : r < 0.85 ? "coarse_dirt" : "gravel";
                        } else if (top >= PLATEAU + 2 && bord(x, z) < 9) {
                            e = r < 0.5 ? strate(y, x, z) : "red_sandstone";
                        } else {
                            e = r < 0.62 ? "red_sand" : r < 0.82 ? "coarse_dirt" : r < 0.93 ? "terracotta" : "packed_mud";
                        }
                    } else if (y >= top - 2 && top < PLATEAU + 2) {
                        e = "red_sandstone";
                    } else {
                        e = strate(y, x, z);
                    }
                    m.poser(x, y, z, e);
                }
                // la rivière
                // (plus large sous le pont de cordes : on peut y tomber sans se tuer ; fermée au bord de la carte)
                double large = Math.abs(z + 0.5) < 7 ? 5.2 : 3.2;
                if (ax < large && bord(x, z) >= 2) {
                    int fond = FOND - 2 - (ax < 1.5 ? 1 : 0);
                    for (int y = fond + 1; y <= FOND; y++) {
                        m.poser(x, y, z, "water");
                    }
                    m.poser(x, fond, z, b.hasard(x, 3, z) < 0.5 ? "sand" : "gravel");
                    h[x + 75][z + 42] = FOND;
                }
            }
        }
        // des gués de pierres plates dans la rivière (de quoi traverser à pied sec)
        for (int z : new int[]{-35, -34, 33, 34, -12, 11}) {
            for (int x = -3; x <= -1; x += 2) {
                m.poser(x, FOND, z, "smooth_red_sandstone");
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les rampes, les sentiers
    // ════════════════════════════════════════════════════════════

    /** Les rampes en escalier qui descendent du plateau vers les terrasses, sur les trois routes. */
    private static void rampes(Maquette m, int[][] h) {
        for (int[] r : new int[][]{{-3, 2}, {-28, -24}, {23, 27}}) {
            for (int x = -47; x <= -40; x++) {
                int y = MILIEU + (-40 - x);
                for (int z = r[0]; z <= r[1]; z++) {
                    boolean bord = z == r[0] || z == r[1];
                    for (int yy = y + 1; yy <= PLATEAU + 5; yy++) {
                        m.effacer(x, yy, z);
                    }
                    if (x < -46 || x == -40) {
                        m.poser(x, y, z, "smooth_red_sandstone");
                    } else {
                        m.poser(x, y, z, Etats.escalier(bord ? "red_sandstone_stairs" : "smooth_red_sandstone_stairs",
                                "west", false));
                        m.poser(x, y - 1, z, "red_sandstone");
                    }
                    h[x + 75][z + 42] = y;
                }
            }
            // des murets de part et d'autre
            for (int x = -46; x <= -41; x++) {
                int y = MILIEU + (-40 - x);
                for (int z : new int[]{r[0] - 1, r[1] + 1}) {
                    if (m.vide(x, y + 1, z)) {
                        m.poser(x, y + 1, z, "red_sandstone_wall");
                    }
                }
            }
        }
        // les routes elles-mêmes : de la terre battue
        for (int x = -46; x <= -10; x++) {
            for (int[] r : new int[][]{{-3, 2}, {-28, -24}, {23, 27}}) {
                for (int z = r[0]; z <= r[1]; z++) {
                    int y = h[x + 75][z + 42];
                    if (x > -40 && y == MILIEU && m.vide(x, y + 1, z)) {
                        m.poser(x, y, z, ((x * 3 + z) & 3) == 0 ? "coarse_dirt" : "dirt_path");
                    }
                }
            }
        }
    }

    /**
     * Les sentiers qui descendent au fond du canyon, taillés dans la falaise (au nord et au sud) : on part de la
     * terrasse, on longe la falaise en descendant d'un bloc à chaque pas.
     */
    private static void sentiers(Maquette m, int[][] h) {
        for (int sens : new int[]{-1, 1}) {
            int z0 = sens < 0 ? -21 : 20;
            for (int i = 0; i <= MILIEU - FOND; i++) {
                int z = z0 + sens * i;
                int y = MILIEU - i;
                for (int x = -11; x <= -8; x++) {
                    boolean garde = x == -8;
                    for (int yy = y + 1; yy <= MILIEU + 4; yy++) {
                        if (!(garde && yy == y + 1)) {
                            m.effacer(x, yy, z);
                        }
                    }
                    if (garde) {
                        m.poser(x, y + 1, z, "spruce_fence");
                        m.poser(x, y, z, "red_sandstone");
                    } else {
                        m.poser(x, y, z, Etats.escalier("smooth_red_sandstone_stairs", sens < 0 ? "south" : "north", false));
                    }
                    for (int yy = FOND; yy < y; yy++) {
                        if (m.vide(x, yy, z)) {
                            m.poser(x, yy, z, strate(yy, x, z));
                        }
                    }
                }
                if (i % 5 == 2) {
                    m.poser(-12, y + 2, z, Etats.torcheMurale("wall_torch", "east"));
                }
            }
            // le palier du bas : on rejoint le fond du canyon
            int zb = z0 + sens * (MILIEU - FOND + 1);
            for (int dz = 0; dz <= 3; dz++) {
                for (int x = -11; x <= -7; x++) {
                    int z = zb + sens * dz;
                    if (z < -41 || z > 40) {
                        continue;
                    }
                    m.poser(x, FOND, z, "coarse_dirt");
                    for (int yy = FOND + 1; yy <= FOND + 4; yy++) {
                        m.effacer(x, yy, z);
                    }
                }
            }
            // l'entrée du sentier depuis la terrasse : on dégage
            for (int dz = 0; dz <= 3; dz++) {
                for (int x = -14; x <= -8; x++) {
                    int z = z0 - sens * dz;
                    m.poser(x, MILIEU, z, "dirt_path");
                    for (int yy = MILIEU + 1; yy <= MILIEU + 5; yy++) {
                        m.effacer(x, yy, z);
                    }
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le pont de cordes du milieu
    // ════════════════════════════════════════════════════════════

    private static void pont(Maquette m) {
        int y = MILIEU;
        for (int x = -11; x <= -1; x++) {
            int ax = -1 - x;
            int pli = ax < 3 ? 1 : 0; // le pont s'affaisse un peu au milieu
            for (int z = -3; z <= 2; z++) {
                boolean bord = z == -3 || z == 2;
                for (int yy = y - 2; yy <= y + 4; yy++) {
                    if (x >= -9) {
                        m.effacer(x, yy, z);
                    }
                }
                if (bord) {
                    m.poser(x, y - pli + 1, z, "spruce_fence");
                    if (x >= -9) {
                        m.poser(x, y - pli, z, "stripped_spruce_log[axis=x]");
                    }
                } else {
                    m.poser(x, y - pli, z, pli == 1 ? "spruce_slab[type=top,waterlogged=false]" : "spruce_planks");
                }
            }
        }
        // les poteaux de la rive, et les cordes (chaînes) qui tombent dans le canyon
        for (int z : new int[]{-3, 2}) {
            for (int yy = y + 1; yy <= y + 4; yy++) {
                m.poser(-10, yy, z, Etats.axe("stripped_spruce_log", 'y'));
            }
            m.poser(-10, y + 5, z, Etats.lanterne("lantern", false));
            m.poser(-9, y + 3, z, "spruce_fence");
            for (int yy = FOND + 4; yy < y - 1; yy++) {
                m.poser(-6, yy, z, "iron_chain[axis=y,waterlogged=false]");
            }
        }
        for (int z = -2; z <= 1; z++) {
            m.poser(-1, y - 2, z, Etats.lanterne("lantern", true));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les cheminées de fée et les ponts suspendus du haut
    // ════════════════════════════════════════════════════════════

    private static void cheminee(Maquette m, Bruit b, int cx, int cz, int pied, int haut, double r) {
        for (int y = pied; y <= haut; y++) {
            double rr = r + (b.lisse(y * 0.7, cx + cz, 3) - 0.5) * 1.1 - (y > haut - 3 ? 0 : 0);
            int ri = (int) Math.ceil(rr + 1);
            for (int dx = -ri; dx <= ri; dx++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    if (dx * dx + dz * dz <= rr * rr + 0.4) {
                        m.poser(cx + dx, y, cz + dz, strate(y, cx + dx, cz + dz));
                    }
                }
            }
        }
        // le chapeau : une dalle de grès rouge plus large
        int rc = (int) Math.round(r + 1.2);
        for (int dx = -rc; dx <= rc; dx++) {
            for (int dz = -rc; dz <= rc; dz++) {
                if (dx * dx + dz * dz <= rc * rc + 0.5) {
                    m.poser(cx + dx, haut, cz + dz, Math.abs(dx) == rc || Math.abs(dz) == rc ? "red_sandstone"
                            : "smooth_red_sandstone");
                    for (int yy = haut + 1; yy <= haut + 3; yy++) {
                        m.effacer(cx + dx, yy, cz + dz);
                    }
                }
            }
        }
    }

    private static void cheminees(Maquette m, Bruit b, int[][] h) {
        for (int cz : new int[]{-16, 15}) {
            int cx = -13;
            cheminee(m, b, cx, cz, FOND - 2, HAUT, 2.6);
            // l'échelle, côté terrasse (ouest), de la terrasse jusqu'en haut
            for (int y = MILIEU + 1; y <= HAUT + 1; y++) {
                m.poser(cx - 4, y, cz, "ladder[facing=west,waterlogged=false]");
                m.poser(cx - 3, y, cz, strate(y, cx - 3, cz));
            }
            m.effacer(cx - 4, HAUT + 1, cz);
            m.poser(cx - 3, HAUT + 1, cz, null);
            m.poser(cx - 4, HAUT, cz, "ladder[facing=west,waterlogged=false]");
            m.poser(cx - 3, HAUT, cz, null);
            m.poser(cx - 3, HAUT, cz, "ladder[facing=west,waterlogged=false]");
            m.effacer(cx - 3, HAUT, cz);
            m.poser(cx - 4, MILIEU, cz, "red_sandstone");
            // le pont suspendu, du chapeau jusqu'au milieu (la symétrie tend l'autre moitié)
            for (int x = cx + 3; x <= -1; x++) {
                int ax = -1 - x;
                int pli = ax < 3 ? 1 : 0;
                for (int z = cz - 1; z <= cz + 1; z++) {
                    boolean bordure = z != cz;
                    m.poser(x, HAUT - pli, z, bordure ? "stripped_dark_oak_log[axis=x]" : "dark_oak_planks");
                    if (bordure) {
                        m.poser(x, HAUT - pli + 1, z, "dark_oak_fence");
                    }
                    for (int yy = HAUT - pli + (bordure ? 2 : 1); yy <= HAUT + 3; yy++) {
                        m.effacer(x, yy, z);
                    }
                }
            }
            m.poser(cx, HAUT + 1, cz, "dark_oak_fence");
            m.poser(cx, HAUT + 2, cz, Etats.lanterne("lantern", false));
            m.poser(cx - 1, HAUT + 1, cz + 1, Etats.banniere("{c}", 12));
            // les cordes du pont suspendu
            for (int x = cx + 4; x <= -2; x += 4) {
                for (int yy = HAUT + 2; yy <= HAUT + 3; yy++) {
                    m.poser(x, yy, cz - 1, "iron_chain[axis=y,waterlogged=false]");
                    m.poser(x, yy, cz + 1, "iron_chain[axis=y,waterlogged=false]");
                }
            }
        }
        // d'autres cheminées, plus petites, pour le décor et pour se cacher sur les terrasses
        int[][] petites = {{-30, -12, 7}, {-22, 9, 9}, {-34, 14, 6}, {-19, -33, 10}, {-27, 34, 8}, {-36, -36, 5}};
        for (int[] p : petites) {
            int y = h[p[0] + 75][p[1] + 42];
            if (!couloir(p[0], p[1])) {
                cheminee(m, b, p[0], p[1], MILIEU - 3, y + p[2], 1.4 + b.hasard(p[0], p[1]) * 0.8);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le village de l'équipe, sur sa mesa
    // ════════════════════════════════════════════════════════════

    /** Une maison de terre cuite : murs, toit plat avec ses poutres qui dépassent, porte, fenêtres. */
    private static void maison(Maquette m, int x1, int z1, int x2, int z2, int y, int haut, String mur, boolean echelle) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean bord = x == x1 || x == x2 || z == z1 || z == z2;
                for (int yy = y; yy <= y + haut; yy++) {
                    if (yy == y) {
                        m.poser(x, yy, z, "packed_mud");
                    } else if (yy == y + haut) {
                        m.poser(x, yy, z, bord ? mur : "mud_bricks");
                    } else if (bord) {
                        m.poser(x, yy, z, mur);
                    } else {
                        m.effacer(x, yy, z);
                    }
                }
                if (bord) {
                    m.poser(x, y + haut + 1, z, ((x + z) & 1) == 0 ? mur : null);
                }
            }
        }
        // les poutres qui dépassent
        for (int x = x1 + 1; x < x2; x += 2) {
            m.poser(x, y + haut - 1, z1 - 1, "stripped_spruce_log[axis=z]");
            m.poser(x, y + haut - 1, z2 + 1, "stripped_spruce_log[axis=z]");
        }
        // les portes : ouvertes sur les quatre côtés (on traverse)
        int mx = (x1 + x2) / 2;
        int mz = (z1 + z2) / 2;
        for (int yy = y + 1; yy <= y + 2; yy++) {
            m.effacer(mx, yy, z1);
            m.effacer(mx, yy, z2);
            m.effacer(x1, yy, mz);
            m.effacer(x2, yy, mz);
        }
        // les fenêtres
        for (int x = x1 + 1; x < x2; x++) {
            if (Math.abs(x - mx) == 2) {
                m.poser(x, y + 2, z1, "spruce_trapdoor[facing=north,half=top,open=true,powered=false,waterlogged=false]");
                m.poser(x, y + 2, z2, "spruce_trapdoor[facing=south,half=top,open=true,powered=false,waterlogged=false]");
                m.effacer(x, y + 2, z1);
                m.effacer(x, y + 2, z2);
            }
        }
        m.poser(mx, y + haut - 1, mz, Etats.lanterne("lantern", true));
        m.poser(x1 + 1, y + 1, z1 + 1, Etats.tourne("barrel", "up"));
        m.poser(x2 - 1, y + 1, z2 - 1, "decorated_pot");
        if (echelle) {
            for (int yy = y + 1; yy <= y + haut; yy++) {
                m.poser(x1 + 1, yy, z2 - 1, "ladder[facing=north,waterlogged=false]");
            }
            m.poser(x1 + 1, y + haut, z2 - 1, "ladder[facing=north,waterlogged=false]");
        }
    }

    private static void village(Maquette m, Bruit b) {
        int y = PLATEAU;
        // la grande maison de l'équipe (on y réapparaît) : deux étages en gradins, ouverte vers l'est
        int x1 = -74;
        int x2 = -64;
        int z1 = -10;
        int z2 = 9;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean bord = x == x1 || x == x2 || z == z1 || z == z2;
                for (int yy = y; yy <= y + 6; yy++) {
                    if (yy == y) {
                        m.poser(x, yy, z, ((x + z) & 1) == 0 ? "{c}_concrete" : "smooth_red_sandstone");
                    } else if (yy == y + 6) {
                        m.poser(x, yy, z, "mud_bricks");
                    } else if (bord) {
                        m.poser(x, yy, z, (z - z1) % 5 == 0 ? "stripped_spruce_log[axis=y]" : "orange_terracotta");
                    } else {
                        m.effacer(x, yy, z);
                    }
                }
            }
        }
        for (int z = z1 + 1; z <= z2 - 1; z++) {
            if ((z - z1) % 5 == 0) {
                continue;
            }
            for (int yy = y + 1; yy <= y + 4; yy++) {
                m.effacer(x2, yy, z);
            }
            m.poser(x2, y + 5, z, Etats.escalier("smooth_red_sandstone_stairs", "west", true));
        }
        for (int x = x1; x <= x2; x++) {
            m.poser(x, y + 5, z1 - 1, "stripped_spruce_log[axis=z]");
            m.poser(x, y + 5, z2 + 1, "stripped_spruce_log[axis=z]");
        }
        // le deuxième étage, en retrait
        maison(m, x1, -7, -69, 6, y + 6, 5, "white_terracotta", false);
        for (int z = -6; z <= 5; z++) {
            m.poser(-69, y + 12, z, "white_terracotta");
        }
        // des tapis et des lumières dans la grande salle
        for (int x = x1 + 2; x <= x2 - 2; x++) {
            for (int z = -2; z <= 1; z++) {
                m.poser(x, y + 1, z, "{c}_carpet");
            }
        }
        for (int z = z1 + 2; z <= z2 - 2; z += 4) {
            m.poser(-69, y + 5, z, Etats.lanterne("lantern", true));
        }
        for (int z : new int[]{-4, 3}) {
            m.poser(x2 + 1, y + 4, z, Etats.banniereMurale("{c}", "east"));
        }
        // l'échelle vers la terrasse du toit
        for (int yy = y + 1; yy <= y + 6; yy++) {
            m.poser(x1 + 1, yy, z2 - 1, "ladder[facing=east,waterlogged=false]");
        }
        // un mât sur le toit
        for (int yy = y + 13; yy <= y + 19; yy++) {
            m.poser(-71, yy, -1, "spruce_fence");
        }
        m.poser(-70, y + 18, -1, Etats.banniereMurale("{c}", "east"));
        // la place du drapeau
        for (int x = -63; x <= -46; x++) {
            for (int z = -13; z <= 12; z++) {
                double r = Math.hypot(x + 55, z + 0.5);
                if (r < 11) {
                    m.poser(x, y, z, r < 5 ? "smooth_red_sandstone" : ((int) r & 1) == 0 ? "cut_red_sandstone" : "red_sandstone");
                    for (int yy = y + 1; yy <= y + 8; yy++) {
                        m.effacer(x, yy, z);
                    }
                }
            }
        }
        Paysage.socle(m, -55, y + 1, -1, 12, "chiseled_red_sandstone", "smooth_red_sandstone_slab[type=bottom,waterlogged=false]");
        // les maisons autour de la place
        maison(m, -66, -24, -58, -16, y, 5, "orange_terracotta", true);
        maison(m, -66, 15, -58, 23, y, 5, "orange_terracotta", true);
        maison(m, -54, -24, -48, -18, y, 4, "white_terracotta", false);
        maison(m, -54, 17, -48, 23, y, 4, "white_terracotta", false);
        // le château d'eau
        int wx = -49;
        int wz = -14;
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            for (int yy = y + 1; yy <= y + 6; yy++) {
                m.poser(wx + c[0], yy, wz + c[1], "spruce_fence");
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                m.poser(wx + dx, y + 7, wz + dz, "spruce_planks");
                m.poser(wx + dx, y + 8, wz + dz, dx == 0 && dz == 0 ? "water" : "barrel[facing=up,open=false]");
            }
        }
        // des feux de camp, des pots, des cactus, des bannières le long de la place
        for (int[] p : new int[][]{{-60, -9}, {-60, 8}, {-50, -9}, {-50, 8}}) {
            m.poser(p[0], y + 1, p[1], "red_sandstone_wall");
            m.poser(p[0], y + 2, p[1], Etats.lanterne("lantern", false));
        }
        m.poser(-47, y + 1, -6, "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]");
        m.poser(-47, y + 1, 5, "campfire[facing=south,lit=true,signal_fire=false,waterlogged=false]");
        for (int z : new int[]{-12, 11}) {
            m.poser(-56, y + 1, z, "decorated_pot");
            m.poser(-54, y + 1, z, "flower_pot");
        }
        // un muret de terre cuite autour du village, avec des passages
        for (int z = -40; z <= 39; z++) {
            if (couloir(-45, z) || Math.abs(z + 0.5) > 38) {
                continue;
            }
            m.poser(-46, y + 1, z, ((z & 3) == 0) ? "{c}_terracotta" : "orange_terracotta");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le décor : cactus, buissons morts, os, rochers, la vieille mine
    // ════════════════════════════════════════════════════════════

    private static void decor(Maquette m, Bruit b, int[][] h) {
        for (int x = -73; x < 0; x++) {
            for (int z = -41; z <= 40; z++) {
                int y = h[x + 75][z + 42];
                if (!m.vide(x, y + 1, z) || m.vide(x, y, z)) {
                    continue;
                }
                String sol = m.id(x, y, z);
                if (sol == null || !(sol.endsWith("red_sand") || sol.endsWith("coarse_dirt") || sol.endsWith("terracotta"))) {
                    continue;
                }
                if (x < -46 && Math.abs(z + 0.5) < 26 && x > -74) {
                    continue; // le village
                }
                if (couloir(x, z) && x > -47) {
                    continue;
                }
                double r = b.hasard(x, 61, z);
                if (r < 0.012 && sol.endsWith("red_sand") && m.vide(x + 1, y + 1, z) && m.vide(x - 1, y + 1, z)
                        && m.vide(x, y + 1, z + 1) && m.vide(x, y + 1, z - 1)) {
                    int t = 2 + (int) (b.hasard(z, 62, x) * 2);
                    for (int i = 1; i <= t; i++) {
                        m.poser(x, y + i, z, "cactus");
                    }
                } else if (r < 0.05) {
                    m.poser(x, y + 1, z, "dead_bush");
                } else if (r < 0.06) {
                    m.poser(x, y + 1, z, "short_dry_grass");
                } else if (r < 0.064 && x > -40) {
                    Paysage.rocher(m, b, x, y + 1, z, 1.5, "terracotta", "orange_terracotta", "red_sandstone");
                }
            }
        }
        // des os d'une vieille bête, au fond du canyon
        int ox = -5;
        int oz = 26;
        for (int i = 0; i < 5; i++) {
            m.poser(ox, FOND + 1, oz + i, "bone_block[axis=z]");
            if ((i & 1) == 0) {
                m.poser(ox - 1, FOND + 2, oz + i, "bone_block[axis=x]");
                m.poser(ox + 1, FOND + 2, oz + i, "bone_block[axis=x]");
                m.poser(ox - 2, FOND + 1, oz + i, "bone_block[axis=y]");
                m.poser(ox + 2, FOND + 1, oz + i, "bone_block[axis=y]");
            }
        }
        // la vieille mine : une galerie étayée dans la falaise du bord, des rails, un wagonnet de minerai
        int mz = -38;
        for (int x = -36; x <= -28; x++) {
            for (int z = mz - 3; z <= mz + 1; z++) {
                for (int y = MILIEU + 1; y <= MILIEU + 4; y++) {
                    boolean bois = (x % 3 == 0) && (z == mz - 3 || z == mz + 1 || y == MILIEU + 4);
                    if (z == mz - 3 || z == mz + 1 || y == MILIEU + 4) {
                        if (z >= -41) {
                            m.poser(x, y, z, bois ? "stripped_spruce_log[axis=y]" : null);
                        }
                    } else {
                        m.effacer(x, y, z);
                    }
                }
                if (z >= -41) {
                    m.poser(x, MILIEU, z, "coarse_dirt");
                }
            }
            m.poser(x, MILIEU + 1, mz - 1, "rail[shape=east_west,waterlogged=false]");
            if (x % 3 == 0) {
                for (int z = mz - 2; z <= mz; z++) {
                    m.poser(x, MILIEU + 4, z, "spruce_planks");
                }
                m.poser(x, MILIEU + 3, mz - 1, Etats.lanterne("lantern", true));
            }
        }
        m.poser(-31, MILIEU + 1, mz, "raw_iron_block");
        m.poser(-30, MILIEU + 1, mz, "raw_gold_block");
        m.poser(-29, MILIEU + 1, mz, Etats.tourne("barrel", "up"));
    }
}
