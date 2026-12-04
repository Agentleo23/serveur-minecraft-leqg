package fr.leqg.minijeux.jeux.blockparty;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * « La Plage au coucher du soleil » (logique pure, testée) : la piste est posée sur un grand ponton de bois au-dessus
 * de la mer (on tombe à l'eau : éliminé). Un ponton bordé de lampions, une scène pour le DJ au bout de la passerelle,
 * une plage de sable au sud avec ses palmiers, son bar de paillote, ses parasols et ses transats ; à l'ouest, un phare
 * sur son rocher ; au large, un voilier.
 */
final class DessinPlage {

    /** Hauteur de la mer (le dessus de l'eau). */
    static final int MER = Piste.SOL - 8;
    /** Demi-côté du ponton (son garde-corps est juste au-delà). */
    static final int PONTON = 21;
    /** Rayon de la mer. */
    static final int LARGE = 124;

    private DessinPlage() {
    }

    static Arene dessiner(int joueurs, long graine) {
        int cote = Piste.cote(joueurs);
        Maquette m = new Maquette();
        Pinceau p = new Pinceau(m);
        Bruit b = new Bruit(graine);
        SplittableRandom r = new SplittableRandom(graine ^ 0x5EA5EAL);
        List<Arene.Lumiere> lum = new ArrayList<>();
        int s = Piste.SOL;

        mer(m, b);
        ponton(m, p, cote, lum);
        scene(m, p, lum);
        passerelle(m, b, lum);
        bar(m, p, b, lum);
        phare(m, p, b, lum);
        voilier(m, p);
        plage(m, b, r);

        Danse.Manche premiere = Danse.preparer(graine, 1, cote, joueurs, ReglagesBlockParty.defaut(), null);
        Piste.poser(m, cote, premiere, "stripped_birch_log[axis=y]");
        m.relier();

        PlanArene.Point spect = new PlanArene.Point(30.5, s + 14, 30.5, 135f, 24f);
        PlanArene.Point dj = new PlanArene.Point(0.5, s + 2, 26.5, 180f, 5f);
        List<PlanArene.Point> foule = new ArrayList<>();
        int yb = fond(b, 0, BAR_Z) + 1;
        foule.add(new PlanArene.Point(-1.5, yb, BAR_Z - 5.5, 0f, 0f));
        foule.add(new PlanArene.Point(2.5, yb, BAR_Z - 5.5, 0f, 0f));
        foule.add(new PlanArene.Point(0.5, yb, BAR_Z + 0.5, 180f, 0f));
        for (int[] c : new int[][]{{-26, 54}, {24, 52}, {-40, 57}, {38, 50}}) {
            int y = sommet(m, c[0], c[1]);
            if (y > MER && m.vide(c[0], y + 1, c[1]) && m.vide(c[0], y + 2, c[1])) {
                foule.add(new PlanArene.Point(c[0] + 0.5, y + 1, c[1] + 0.5, 180f, 0f));
            }
        }
        foule.add(new PlanArene.Point(-5.5, s + 2, 24.5, 180f, 0f));
        foule.add(new PlanArene.Point(6.5, s + 2, 24.5, 180f, 0f));
        List<PlanArene.Point> feux = List.of(new PlanArene.Point(-PONTON + 0.5, s + 1, -PONTON + 0.5, 0, 0),
                new PlanArene.Point(PONTON - 0.5, s + 1, -PONTON + 0.5, 0, 0),
                new PlanArene.Point(-PONTON + 0.5, s + 1, PONTON - 0.5, 0, 0),
                new PlanArene.Point(PONTON - 0.5, s + 1, PONTON - 0.5, 0, 0));
        Arene.Boite limite = new Arene.Boite(-110, MER - 4, -110, 110, s + 70, 110);
        return new Arene(CarteBlockParty.PLAGE, m, cote, lum, Piste.apparitions(cote, joueurs), spect, dj, foule,
                feux, LARGE, 12300, limite);
    }

    // ════════════════════════════════════════════════════════════
    //  La mer et la plage
    // ════════════════════════════════════════════════════════════

    /** Le relief : la plage monte au sud, le fond de la mer descend vers le large. */
    static int fond(Bruit b, int x, int z) {
        // la côte : une courbe douce au sud
        double cote = 44 + 6 * Math.sin(x / 23.0) + 3 * b.lisse(x, 0, 18);
        double t = z - cote;
        if (t >= 0) {
            // la plage, puis les dunes
            return MER + 1 + (int) Math.round(Math.min(7, t / 5.0) + 2 * b.fractal(x, z, 14, 2) * Math.min(1, t / 20));
        }
        double prof = Math.min(14, 3 + (-t) / 6.0);
        return MER - (int) Math.round(prof + 2 * b.lisse(x, z, 12));
    }

    private static void mer(Maquette m, Bruit b) {
        for (int x = -LARGE; x <= LARGE; x++) {
            for (int z = -LARGE; z <= LARGE; z++) {
                if (Math.hypot(x, z) > LARGE) {
                    continue;
                }
                int f = fond(b, x, z);
                int bas = Math.min(f, MER) - 3;
                for (int y = bas; y <= f; y++) {
                    String id;
                    if (f > MER) {
                        boolean dune = f > MER + 4;
                        id = y == f && dune && b.hasard(x, 7, z) < 0.25 ? "grass_block"
                                : y >= f - 2 ? "sand" : "sandstone";
                    } else {
                        id = y == f && b.hasard(x, 3, z) < 0.15 ? "gravel" : "sand";
                    }
                    m.poser(x, y, z, id);
                }
                for (int y = f + 1; y <= MER; y++) {
                    m.poser(x, y, z, "water");
                }
                // des herbes de mer et des coraux de-ci de-là
                if (f < MER - 2 && b.hasard(x, 11, z) < 0.05) {
                    m.poser(x, f + 1, z, "seagrass");
                } else if (f < MER - 5 && b.hasard(x, 13, z) < 0.012) {
                    String[] coraux = {"tube_coral_block", "brain_coral_block", "fire_coral_block", "horn_coral_block"};
                    m.poser(x, f, z, coraux[(int) (b.hasard(z, 2, x) * coraux.length)]);
                }
            }
        }
    }

    private static void plage(Maquette m, Bruit b, SplittableRandom r) {
        // des palmiers
        int n = 0;
        for (int k = 0; k < 400 && n < 26; k++) {
            int x = r.nextInt(-90, 91);
            int z = r.nextInt(48, 100);
            if (Math.hypot(x, z) > LARGE - 6 || Math.abs(x) <= 14 && z < 72) {
                continue;
            }
            int y = sommet(m, x, z);
            if (y <= MER + 1) {
                continue;
            }
            palmier(m, x, y, z, r);
            n++;
        }
        // des parasols et des transats
        String[] toiles = {"red", "yellow", "light_blue", "lime", "orange", "white", "pink"};
        int i = 0;
        for (int x = -60; x <= 60; x += 13) {
            if (Math.abs(x) <= 12) {
                continue;
            }
            int z = (int) Math.round(50 + 6 * Math.sin(x / 23.0) + 3);
            int y = sommet(m, x, z);
            if (y <= MER) {
                continue;
            }
            parasol(m, x, y, z, toiles[i++ % toiles.length]);
        }
        // des herbes des dunes
        for (int x = -LARGE; x <= LARGE; x++) {
            for (int z = 50; z <= LARGE; z++) {
                int y = sommet(m, x, z);
                if (y < 0 || !m.vide(x, y + 1, z)) {
                    continue;
                }
                if (m.est(x, y, z, "grass_block")) {
                    Decor.fleurir(m, b, x, y, z, 0.02, 0.4);
                } else if (m.est(x, y, z, "sand") && y > MER + 3 && b.hasard(x, 17, z) < 0.03) {
                    m.poser(x, y + 1, z, b.hasard(z, 17, x) < 0.5 ? "dead_bush" : "short_dry_grass");
                }
            }
        }
    }

    private static void palmier(Maquette m, int x, int y, int z, SplittableRandom r) {
        int h = 6 + r.nextInt(4);
        int dx = r.nextInt(-1, 2);
        int dz = r.nextInt(-1, 2);
        int tx = x;
        int tz = z;
        for (int i = 1; i <= h; i++) {
            if (i == h / 2) {
                tx += dx;
                tz += dz;
            }
            m.poser(tx, y + i, tz, "jungle_log[axis=y]");
        }
        int ty = y + h;
        String f = Etats.feuilles("jungle_leaves");
        m.poser(tx, ty + 1, tz, f);
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            for (int k = 1; k <= 3; k++) {
                m.poserSiVide(tx + d[0] * k, ty + (k == 3 ? -1 : 0), tz + d[1] * k, f);
            }
        }
        for (int[] d : new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
            m.poserSiVide(tx + d[0], ty, tz + d[1], f);
            m.poserSiVide(tx + d[0] * 2, ty - 1, tz + d[1] * 2, f);
        }
        m.poserSiVide(tx + 1, ty - 1, tz, "cocoa[age=2,facing=west]");
    }

    private static void parasol(Maquette m, int x, int y, int z, String toile) {
        for (int i = 1; i <= 3; i++) {
            m.poser(x, y + i, z, "birch_fence");
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) + Math.abs(dz) > 3) {
                    continue;
                }
                boolean bord = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                String c = (dx + dz) % 2 == 0 ? toile + "_wool" : "white_wool";
                m.poser(x + dx, y + (bord ? 3 : 4), z + dz, bord ? toile + "_carpet" : c);
            }
        }
        // deux transats tournés vers la mer, une serviette
        m.poser(x - 2, y + 1, z + 1, Etats.escalier("birch_stairs", "south", false));
        m.poser(x - 2, y + 1, z + 2, Etats.dalle("birch_slab", "bottom"));
        m.poser(x + 2, y + 1, z + 1, Etats.escalier("birch_stairs", "south", false));
        m.poser(x + 2, y + 1, z + 2, Etats.dalle("birch_slab", "bottom"));
        m.poserSiVide(x, y + 1, z - 2, toile + "_carpet");
        m.poserSiVide(x, y + 1, z - 3, toile + "_carpet");
    }

    /** La hauteur du sable ou de l'herbe du dessus, ou -1 si c'est de l'eau. */
    private static int sommet(Maquette m, int x, int z) {
        for (int y = MER + 12; y >= MER - 20; y--) {
            String id = m.id(x, y, z);
            if (id == null) {
                continue;
            }
            return id.endsWith("water") ? -1 : y;
        }
        return -1;
    }

    // ════════════════════════════════════════════════════════════
    //  Le ponton, la scène, la passerelle
    // ════════════════════════════════════════════════════════════

    private static void ponton(Maquette m, Pinceau p, int cote, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        for (int x = -PONTON; x < PONTON; x++) {
            for (int z = -PONTON; z < PONTON; z++) {
                int d = Fete.distance(cote, x, z);
                if (Piste.dedans(cote, x, z)) {
                    continue;
                }
                String planche = d == 1 ? "stripped_birch_log[axis=y]"
                        : Math.floorMod(x + z, 2) == 0 ? "birch_planks" : "stripped_birch_wood[axis=y]";
                if (d == 2) {
                    // un anneau de lampions au ras du sol
                    m.poser(x, s - 1, z, "glowstone");
                    Fete.lumiere(m, lum, x, s, z, "stained_glass", Fete.part(x, z, 12));
                } else {
                    m.poser(x, s, z, planche);
                }
                // les poutres sous le plancher
                if (Math.floorMod(x, 4) == 0) {
                    m.poser(x, s - 1, z, "spruce_log[axis=z]");
                }
            }
        }
        // les pilotis jusqu'au fond
        for (int x = -PONTON; x < PONTON; x += 4) {
            for (int z = -PONTON; z < PONTON; z += 4) {
                if (Fete.distance(cote, x, z) == 0 && Fete.distance(cote, x, z) < 2) {
                    continue;
                }
                for (int y = s - 2; y >= MER - 16; y--) {
                    if (m.est(x, y, z, "sand") || m.est(x, y, z, "sandstone") || m.est(x, y, z, "gravel")) {
                        break;
                    }
                    m.poser(x, y, z, "spruce_log[axis=y]");
                }
            }
        }
        // le garde-corps, des poteaux à lampions tous les six blocs (ouvert au sud vers la scène)
        int g = PONTON;
        for (int i = -g - 1; i <= g; i++) {
            for (int[] c : new int[][]{{i, -g - 1}, {i, g}, {-g - 1, i}, {g, i}}) {
                if (c[1] == g && Math.abs(c[0]) <= 3) {
                    continue;
                }
                m.poser(c[0], s, c[1], "stripped_spruce_wood[axis=y]");
                boolean poteau = Math.floorMod(c[0], 6) == 0 && Math.floorMod(c[1], 6) == 0
                        || Math.abs(c[0]) == g + 1 && Math.abs(c[1]) == g + 1
                        || (c[0] == -g - 1 || c[0] == g) && (c[1] == -g - 1 || c[1] == g);
                boolean coin = (c[0] == -g - 1 || c[0] == g) && (c[1] == -g - 1 || c[1] == g);
                if (coin) {
                    continue;
                }
                if (poteau || Math.floorMod(c[0] + c[1], 6) == 0) {
                    m.poser(c[0], s + 1, c[1], "spruce_fence");
                    m.poser(c[0], s + 2, c[1], "spruce_fence");
                    Fete.lumiere(m, lum, c[0], s + 3, c[1], "stained_glass", Fete.part(c[0], c[1], 12));
                } else {
                    m.poser(c[0], s + 1, c[1], "spruce_fence");
                }
            }
        }
        // quatre grands mâts aux coins, des guirlandes en croix au-dessus de la piste
        int k = g;
        int[][] mats = {{-k - 1, -k - 1}, {k, -k - 1}, {k, k}, {-k - 1, k}};
        for (int[] c : mats) {
            p.colonne(c[0], c[1], s + 1, s + 14, "spruce_fence");
            m.poser(c[0], s + 15, c[1], Etats.lanterne("lantern", false));
        }
        for (int i = 0; i < 4; i++) {
            int[] a = mats[i];
            int[] c = mats[(i + 1) % 4];
            Fete.guirlande(m, lum, a[0], s + 13, a[1], c[0], s + 13, c[1], 2.0, 3, i * 4);
        }
        Fete.guirlande(m, lum, mats[0][0], s + 14, mats[0][1], mats[2][0], s + 14, mats[2][1], 2.5, 3, 1);
        Fete.guirlande(m, lum, mats[1][0], s + 14, mats[1][1], mats[3][0], s + 14, mats[3][1], 2.5, 3, 7);
        // des bouées et des cordages accrochés au garde-corps
        for (int[] c : new int[][]{{-g - 2, -10}, {g + 1, 8}, {-12, -g - 2}, {13, -g - 2}}) {
            m.poser(c[0], s, c[1], "red_concrete");
            m.poser(c[0], s - 1, c[1], "white_concrete");
            m.poser(c[0], s + 1, c[1], "white_concrete");
        }
    }

    /** La scène du DJ, au sud du ponton, avec un fond de lumières en forme de soleil couchant. */
    private static void scene(Maquette m, Pinceau p, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        int z1 = PONTON + 1;
        int z2 = PONTON + 8;
        p.boite(-9, s, z1, 9, s, z2, "dark_oak_planks");
        p.boite(-9, s + 1, z1 + 2, 9, s + 1, z2, "dark_oak_planks");
        for (int x = -9; x <= 9; x++) {
            m.poser(x, s + 1, z1 + 1, Etats.escalier("dark_oak_stairs", "south", false));
        }
        for (int x = -9; x <= 9; x += 3) {
            for (int z = z1; z <= z2; z += 3) {
                for (int y = s - 1; y >= MER - 16; y--) {
                    if (!m.vide(x, y, z) && !m.est(x, y, z, "water")) {
                        break;
                    }
                    m.poser(x, y, z, "spruce_log[axis=y]");
                }
            }
        }
        // le pupitre
        p.boite(-3, s + 2, z1 + 3, 3, s + 2, z1 + 3, "black_concrete");
        m.poser(-2, s + 3, z1 + 3, "daylight_detector[inverted=false,power=0]");
        m.poser(2, s + 3, z1 + 3, "daylight_detector[inverted=false,power=0]");
        m.poser(0, s + 3, z1 + 3, "note_block");
        // le fond : un demi-soleil de lumières, des rayons
        int cz = z2;
        int cy = s + 2;
        for (int x = -9; x <= 9; x++) {
            for (int y = cy; y <= cy + 10; y++) {
                double d = Math.hypot(x, (y - cy) * 1.0);
                if (d <= 9.5) {
                    if (d <= 6) {
                        m.poser(x, y, cz, d <= 3 ? "shroomlight" : "orange_stained_glass");
                        if (d > 3) {
                            Fete.lumiere(m, lum, x, y, cz, "stained_glass", (int) d);
                        }
                    } else if (Fete.part(x, y - cy, 16) % 2 == 0) {
                        Fete.lumiere(m, lum, x, y, cz, "concrete", Fete.part(x, y - cy, 16));
                    } else {
                        m.poser(x, y, cz, "black_concrete");
                    }
                }
            }
            m.poser(x, s + 1, cz + 1, "black_concrete");
        }
        for (int x = -9; x <= 9; x++) {
            for (int y = cy; y <= cy + 10; y++) {
                if (!m.vide(x, y, cz)) {
                    m.poser(x, y, cz + 1, "black_concrete");
                }
            }
        }
        Fete.enceinte(m, -9, s + 1, z1 + 3, 2, 4, "north");
        Fete.enceinte(m, 8, s + 1, z1 + 3, 2, 4, "north");
        Fete.enseigne(m, lum, "LEQG", 0, s + 21, cz, "north", null, "concrete", 0);
        for (int x = -16; x <= 16; x++) {
            for (int y = s + 13; y <= s + 22; y++) {
                if (m.vide(x, y, cz)) {
                    m.poser(x, y, cz + 1, "black_concrete");
                }
            }
        }
        p.colonne(-17, cz, s + 1, s + 23, "dark_oak_log[axis=y]");
        p.colonne(17, cz, s + 1, s + 23, "dark_oak_log[axis=y]");
        p.boite(-17, s + 23, cz, 17, s + 23, cz + 1, "dark_oak_planks");
        m.poser(0, s + 6, z1 + 2, "light[level=15,waterlogged=false]");
    }

    /** La passerelle du ponton à la plage, avec ses lampadaires. */
    private static void passerelle(Maquette m, Bruit b, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        // de chaque côté de la scène, une passerelle qui descend vers la plage
        for (int sx : new int[]{-1, 1}) {
            int x0 = sx * 12;
            int y = s;
            for (int z = PONTON; z <= 70; z++) {
                int sol = fond(b, x0, z);
                if (z > PONTON + 10 && (z - PONTON) % 2 == 0 && y > sol + 1) {
                    y--;
                }
                if (y <= sol) {
                    break;
                }
                for (int dx = -1; dx <= 1; dx++) {
                    m.poser(x0 + dx, y, z, "spruce_planks");
                }
                m.poser(x0 - 2, y + 1, z, "spruce_fence");
                m.poser(x0 + 2, y + 1, z, "spruce_fence");
                if (z % 4 == 0) {
                    for (int yy = y - 1; yy >= MER - 16; yy--) {
                        if (!m.vide(x0, yy, z) && !m.est(x0, yy, z, "water")) {
                            break;
                        }
                        m.poser(x0 - 1, yy, z, "spruce_log[axis=y]");
                        m.poser(x0 + 1, yy, z, "spruce_log[axis=y]");
                    }
                }
                if (z % 6 == 0) {
                    m.poser(x0 - 2, y + 2, z, "spruce_fence");
                    Fete.lumiere(m, lum, x0 - 2, y + 3, z, "stained_glass", z / 6);
                    m.poser(x0 + 2, y + 2, z, "spruce_fence");
                    Fete.lumiere(m, lum, x0 + 2, y + 3, z, "stained_glass", z / 6 + 3);
                }
            }
        }
    }

    /** La paillote : un bar en bambou sous un toit de paille, au milieu de la plage. */
    /** Où est la paillote. */
    static final int BAR_Z = 60;

    private static void bar(Maquette m, Pinceau p, Bruit b, List<Arene.Lumiere> lum) {
        int cx = 0;
        int cz = BAR_Z;
        int y = fond(b, cx, cz);
        p.boite(-7, y, cz - 6, 7, y, cz + 6, "stripped_bamboo_block[axis=x]");
        for (int x = -7; x <= 7; x++) {
            for (int z = cz - 6; z <= cz + 6; z++) {
                for (int yy = y - 1; yy >= y - 4; yy--) {
                    if (m.vide(x, yy, z)) {
                        m.poser(x, yy, z, "sand");
                    }
                }
                for (int yy = y + 1; yy <= y + 7; yy++) {
                    m.effacer(x, yy, z);
                }
            }
        }
        // le comptoir en U
        for (int x = -4; x <= 4; x++) {
            m.poser(x, y + 1, cz - 3, "bamboo_block[axis=x]");
            m.poser(x, y + 2, cz - 3, Etats.dalle("bamboo_mosaic_slab", "bottom"));
        }
        for (int z = cz - 3; z <= cz + 2; z++) {
            m.poser(-4, y + 1, z, "bamboo_block[axis=z]");
            m.poser(4, y + 1, z, "bamboo_block[axis=z]");
            m.poser(-4, y + 2, z, Etats.dalle("bamboo_mosaic_slab", "bottom"));
            m.poser(4, y + 2, z, Etats.dalle("bamboo_mosaic_slab", "bottom"));
        }
        // les verres et les fruits
        m.poser(-2, y + 3, cz - 3, "potted_cactus");
        m.poser(0, y + 3, cz - 3, "brewing_stand");
        m.poser(2, y + 3, cz - 3, "lime_candle[candles=3,lit=true,waterlogged=false]");
        m.poser(-4, y + 3, cz, "melon");
        m.poser(4, y + 3, cz, "pumpkin");
        // les tabourets
        for (int x = -3; x <= 3; x += 2) {
            m.poser(x, y + 1, cz - 5, "bamboo_fence");
            m.poser(x, y + 2, cz - 5, "yellow_carpet");
        }
        // le fond : tonneaux, étagères
        for (int x = -3; x <= 3; x++) {
            m.poser(x, y + 1, cz + 4, Etats.tourne("barrel", "north"));
            m.poser(x, y + 2, cz + 4, x % 2 == 0 ? "bookshelf" : Etats.tourne("barrel", "up"));
        }
        // les poteaux et le toit de paille
        for (int[] c : new int[][]{{-6, cz - 5}, {6, cz - 5}, {-6, cz + 5}, {6, cz + 5}}) {
            p.colonne(c[0], c[1], y + 1, y + 4, "bamboo_block[axis=y]");
        }
        for (int dy = 0; dy <= 3; dy++) {
            int rx = 8 - dy * 2;
            int rz = 7 - dy * 2;
            for (int x = -rx; x <= rx; x++) {
                for (int z = cz - rz; z <= cz + rz; z++) {
                    boolean bord = Math.abs(x) == rx || Math.abs(z - cz) == rz;
                    if (bord || dy == 3) {
                        m.poser(x, y + 5 + dy, z, "hay_block[axis=y]");
                    }
                }
            }
        }
        // les lampions sous le toit
        for (int x = -7; x <= 7; x += 2) {
            Fete.lumiere(m, lum, x, y + 4, cz - 7, "stained_glass", Math.floorMod(x, 7));
        }
        m.poser(0, y + 4, cz, "light[level=14,waterlogged=false]");
        // l'enseigne « QG » sur le toit
        Fete.enseigne(m, lum, "QG", 0, y + 16, cz - 1, "north", null, "concrete", 4);
        for (int x = -7; x <= 7; x++) {
            for (int yy = y + 9; yy <= y + 16; yy++) {
                if (m.vide(x, yy, cz - 1)) {
                    m.poser(x, yy, cz, "bamboo_planks");
                }
            }
        }
    }

    /** Le phare, sur son rocher à l'ouest : rayé rouge et blanc, sa lanterne allumée. */
    private static void phare(Maquette m, Pinceau p, Bruit b, List<Arene.Lumiere> lum) {
        int cx = -62;
        int cz = -26;
        // le rocher
        for (int dx = -11; dx <= 11; dx++) {
            for (int dz = -11; dz <= 11; dz++) {
                double d = Math.hypot(dx, dz) + 2.5 * b.lisse(cx + dx, cz + dz, 4);
                if (d > 10) {
                    continue;
                }
                int top = MER + (int) Math.round((10 - d) * 0.8);
                for (int y = MER - 14; y <= top; y++) {
                    if (y < MER - 14) {
                        continue;
                    }
                    String id = y == top && b.hasard(cx + dx, y, cz + dz) < 0.3 ? "mossy_cobblestone"
                            : b.hasard(cx + dx, y, cz + dz) < 0.5 ? "stone" : "andesite";
                    m.poser(cx + dx, y, cz + dz, id);
                }
            }
        }
        int base = MER + 8;
        p.cylindre(cx, cz, MER, base, 4.5, "stone_bricks");
        // la tour rayée
        for (int y = base + 1; y <= base + 26; y++) {
            double rr = 3.6 - (y - base) * 0.03;
            String c = Math.floorMod((y - base - 1) / 4, 2) == 0 ? "red_concrete" : "white_concrete";
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d <= rr && d > rr - 1.2) {
                        m.poser(cx + dx, y, cz + dz, c);
                    }
                }
            }
        }
        int top = base + 27;
        p.disque(cx, cz, top, 4.6, "polished_andesite");
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 4 && d <= 5) {
                    m.poser(cx + dx, top + 1, cz + dz, "iron_bars");
                }
            }
        }
        p.cylindre(cx, cz, top + 1, top + 3, 2.5, "glass");
        p.cylindre(cx, cz, top + 1, top + 3, 1.2, "sea_lantern");
        p.disque(cx, cz, top + 4, 3, "red_concrete");
        p.disque(cx, cz, top + 5, 2, "red_concrete");
        m.poser(cx, top + 6, cz, Etats.tige("lightning_rod", "up"));
        Fete.lumiere(m, lum, cx, top + 1, cz + 2, "stained_glass", 3);
        Fete.lumiere(m, lum, cx, top + 1, cz - 2, "stained_glass", 3);
        // la maison du gardien au pied
        p.boite(cx + 5, base + 1, cz + 2, cx + 9, base + 4, cz + 6, "white_concrete");
        p.boite(cx + 6, base + 1, cz + 3, cx + 8, base + 3, cz + 5, "air");
        p.boite(cx + 5, base + 5, cz + 2, cx + 9, base + 5, cz + 6, "red_concrete");
        m.poser(cx + 7, base + 2, cz + 2, "glass_pane");
        m.poser(cx + 9, base + 2, cz + 4, "glass_pane");
    }

    /** Un voilier au mouillage, au nord-est. */
    private static void voilier(Maquette m, Pinceau p) {
        int cx = 48;
        int cz = -44;
        int y = MER;
        for (int dz = -7; dz <= 7; dz++) {
            int w = dz < -4 ? 1 : dz > 5 ? 2 : 3;
            if (dz == -7) {
                w = 0;
            }
            for (int dx = -w; dx <= w; dx++) {
                m.poser(cx + dx, y, cz + dz, "spruce_planks");
                m.poser(cx + dx, y - 1, cz + dz, Math.abs(dx) == w ? "spruce_planks" : "dark_oak_planks");
                if (Math.abs(dx) == w || dz == 7) {
                    m.poser(cx + dx, y + 1, cz + dz, "spruce_planks");
                }
            }
        }
        p.colonne(cx, cz - 1, y + 1, y + 18, "spruce_fence");
        // la grand-voile et le foc
        for (int k = 0; k < 15; k++) {
            int yy = y + 3 + k;
            int larg = Math.max(0, 6 - k * 6 / 15);
            for (int dz = 0; dz <= larg; dz++) {
                m.poser(cx, yy, cz + dz, "white_wool");
            }
            int foc = Math.max(0, 4 - k * 4 / 12);
            for (int dz = 1; dz <= foc && k < 12; dz++) {
                m.poser(cx, yy, cz - 1 - dz, "white_wool");
            }
        }
        m.poser(cx, y + 19, cz - 1, "red_banner[rotation=4]");
        m.poser(cx, y + 2, cz + 6, Etats.lanterne("lantern", false));
    }
}
