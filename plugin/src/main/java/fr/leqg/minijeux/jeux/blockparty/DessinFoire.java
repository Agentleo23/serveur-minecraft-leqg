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
 * « La Fête foraine » (logique pure, testée), à la tombée de la nuit : la piste est un parquet de bal au milieu d'une
 * place pavée, sous des guirlandes d'ampoules tendues entre de grands mâts ; dessous, une piscine à balles. Au nord, la
 * grande roue et ses nacelles de couleur ; à l'est, le manège de chevaux de bois sous son toit rayé ; à l'ouest, les
 * stands (pêche aux canards, chamboule-tout, barbe à papa…) ; au sud, le kiosque à musique. Au loin, le chapiteau du
 * cirque, la tour de chute libre, des arbres et des collines.
 */
final class DessinFoire {

    /** Rayon de la place pavée autour de la piste. */
    static final int PLACE = 27;

    private DessinFoire() {
    }

    static Arene dessiner(int joueurs, long graine) {
        int cote = Piste.cote(joueurs);
        Maquette m = new Maquette();
        Pinceau p = new Pinceau(m);
        Bruit b = new Bruit(graine);
        SplittableRandom r = new SplittableRandom(graine ^ 0xF0F0F0L);
        List<Arene.Lumiere> lum = new ArrayList<>();
        int s = Piste.SOL;

        terrain(m, b);
        fosse(m, cote, r);
        bord(m, cote, lum);
        grandeRoue(m, p, lum);
        manege(m, p, lum);
        stands(m, p, r);
        kiosque(m, p, lum);
        chapiteau(m, p);
        tour(m, p, lum);
        mats(m, lum);
        allees(m);
        animations(m, p, r);
        alentours(m, b, r);
        eclairage(m);

        Danse.Manche premiere = Danse.preparer(graine, 1, cote, joueurs, ReglagesBlockParty.defaut(), null);
        Piste.poser(m, cote, premiere, "spruce_planks");
        m.relier();

        PlanArene.Point spect = new PlanArene.Point(0.5, s + 19, 40.5, 180f, 26f);
        PlanArene.Point dj = new PlanArene.Point(0.5, s + 2, 29.5, 180f, 5f);
        PlanArene.Point podium = new PlanArene.Point(0.5, s + 2, 26.5, 180f, 5f);
        List<PlanArene.Point> foule = new ArrayList<>();
        // des visiteurs : devant les stands, à la file de la grande roue, autour du manège, des chariots, du camion
        int[][] visiteurs = {{-27, -11, -90}, {-27, 8, -90}, {-27, -21, -90}, {-26, 19, -90}, {22, 27, 135},
                {-6, -44, 180}, {5, -43, 180}, {25, -6, 90}, {27, 4, 90}, {-22, 27, 180}, {19, 26, 180},
                {25, 19, 90}, {-11, 32, 0}, {28, -21, 90}, {-32, -27, 135}, {30, 34, 45}, {-4, 36, -90},
                {3, -36, 0}};
        for (int[] v : visiteurs) {
            if (m.vide(v[0], s + 1, v[1]) && m.vide(v[0], s + 2, v[1]) && !m.vide(v[0], s, v[1])) {
                foule.add(new PlanArene.Point(v[0] + 0.5, s + 1, v[1] + 0.5, v[2], 0f));
            }
        }
        List<PlanArene.Point> feux = List.of(new PlanArene.Point(-22.5, s + 1, -22.5, 0, 0),
                new PlanArene.Point(22.5, s + 1, -22.5, 0, 0), new PlanArene.Point(-22.5, s + 1, 22.5, 0, 0),
                new PlanArene.Point(22.5, s + 1, 22.5, 0, 0));
        Arene.Boite limite = new Arene.Boite(-95, s - 14, -95, 95, s + 70, 95);
        return new Arene(CarteBlockParty.FOIRE, m, cote, lum, Piste.apparitions(cote, joueurs), spect, dj, podium,
                foule, feux, 96, 13000, limite, Arene.Effets.AUCUN);
    }

    // ════════════════════════════════════════════════════════════
    //  Le terrain, la place, la piscine à balles
    // ════════════════════════════════════════════════════════════

    private static void terrain(Maquette m, Bruit b) {
        int s = Piste.SOL;
        for (int x = -100; x <= 100; x++) {
            for (int z = -100; z <= 100; z++) {
                double d = Math.hypot(x + 0.5, z + 0.5);
                if (d > 100) {
                    continue;
                }
                // des collines douces au loin
                int h = 0;
                if (d > 70) {
                    h = (int) Math.round((d - 70) / 30.0 * 9 * b.fractal(x, z, 30, 3) + (d - 70) / 10.0);
                }
                int top = s + h;
                for (int y = s - 3; y < top; y++) {
                    m.poser(x, y, z, "dirt");
                }
                String dessus;
                if (d <= PLACE) {
                    // la place : une rosace de pavés (des cercles de pierre claire, seize rayons de briques), un
                    // liseré de briques
                    int rayon = Fete.part(x + 0.5, z + 0.5, 32);
                    double rd = Math.floorMod((int) Math.floor(d), 6);
                    dessus = Math.abs(d - PLACE) < 1 ? "bricks"
                            : rd == 0 ? "polished_diorite"
                            : rayon % 2 == 0 && d > 21 ? "bricks"
                            : rd == 3 ? "polished_granite"
                            : (Math.floorMod((int) Math.floor(d / 2), 2) == 0 ? "stone_bricks" : "polished_andesite");
                } else if ((Math.abs(x) <= 2 || Math.abs(z) <= 2) && d < 68) {
                    dessus = b.hasard(x, 5, z) < 0.2 ? "gravel" : "dirt_path";
                } else {
                    dessus = "grass_block";
                }
                m.poser(x, top, z, dessus);
            }
        }
    }

    /** La piscine à balles sous la piste : murs de planches rayés, des « balles » de toutes les couleurs au fond. */
    private static void fosse(Maquette m, int cote, SplittableRandom r) {
        int s = Piste.SOL;
        String[] balles = {"red_concrete", "yellow_concrete", "lime_concrete", "light_blue_concrete", "magenta_concrete",
                "orange_concrete", "white_concrete", "blue_concrete"};
        for (int x = -Piste.ZONE; x < Piste.ZONE; x++) {
            for (int z = -Piste.ZONE; z < Piste.ZONE; z++) {
                int d = Fete.distance(cote, x, z);
                for (int y = s - 13; y < s; y++) {
                    if (d == 0) {
                        if (y <= s - 10) {
                            m.poser(x, y, z, balles[r.nextInt(balles.length)]);
                        } else {
                            m.effacer(x, y, z);
                        }
                    } else {
                        String bois = Math.floorMod(y, 4) == 0 ? "red_wool" : (Math.floorMod(y, 4) == 2 ? "white_wool"
                                : "stripped_spruce_log[axis=y]");
                        m.poser(x, y, z, d <= 2 ? bois : "dirt");
                    }
                }
            }
        }
        // une lumière douce au fond de la piscine
        int a = -cote / 2;
        for (int x = a + 2; x < a + cote; x += 6) {
            for (int z = a + 2; z < a + cote; z += 6) {
                m.poser(x, s - 9, z, "light[level=12,waterlogged=false]");
            }
        }
    }

    /** Le bord du parquet : un rang de planches, un anneau d'ampoules au sol, puis la place. */
    private static void bord(Maquette m, int cote, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        for (int x = -Piste.ZONE; x < Piste.ZONE; x++) {
            for (int z = -Piste.ZONE; z < Piste.ZONE; z++) {
                int d = Fete.distance(cote, x, z);
                if (d == 1) {
                    m.poser(x, s, z, "stripped_spruce_log[axis=y]");
                } else if (d == 2) {
                    m.poser(x, s - 1, z, "glowstone");
                    Fete.lumiere(m, lum, x, s, z, "stained_glass", Fete.part(x, z, 12));
                } else if (d == 3) {
                    m.poser(x, s, z, "spruce_planks");
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La grande roue
    // ════════════════════════════════════════════════════════════

    private static void grandeRoue(Maquette m, Pinceau p, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        int cz = -52;
        int cy = s + 26;
        int r = 19;
        // les pieds en A, de chaque côté de la roue
        for (int dz : new int[]{-3, 3}) {
            for (int sx : new int[]{-1, 1}) {
                p.ligne(0, cy, cz + dz, sx * 13, s + 1, cz + dz, "white_concrete");
                p.ligne(sx, cy, cz + dz, sx * 14, s + 1, cz + dz, "white_concrete");
            }
            p.boite(-15, s, cz + dz - 1, 15, s, cz + dz + 1, "polished_andesite");
        }
        // l'axe
        for (int dz = -3; dz <= 3; dz++) {
            m.poser(0, cy, cz + dz, "iron_block");
        }
        p.boite(-1, cy - 1, cz - 1, 1, cy + 1, cz + 1, "iron_block");
        m.poser(0, cy, cz + 2, "sea_lantern");
        // les rayons et la jante (deux cercles), des ampoules tout autour
        for (int k = 0; k < 16; k++) {
            double a = 2 * Math.PI * k / 16;
            p.ligne(0, cy, cz, (int) Math.round(Math.cos(a) * r), cy + (int) Math.round(Math.sin(a) * r), cz,
                    "light_gray_concrete");
        }
        int n = 0;
        for (int i = 0; i < 240; i++) {
            double a = 2 * Math.PI * i / 240;
            int x = (int) Math.round(Math.cos(a) * r);
            int y = cy + (int) Math.round(Math.sin(a) * r);
            int x2 = (int) Math.round(Math.cos(a) * (r - 3));
            int y2 = cy + (int) Math.round(Math.sin(a) * (r - 3));
            m.poser(x2, y2, cz, "white_concrete");
            if (m.est(x, y, cz, "white_concrete") || m.est(x, y, cz, "magenta_concrete")) {
                continue;
            }
            if (i % 6 == 0) {
                Fete.lumiere(m, lum, x, y, cz, "concrete", n++);
            } else if (m.vide(x, y, cz) || m.est(x, y, cz, "light_gray_concrete")) {
                m.poser(x, y, cz, "white_concrete");
            }
        }
        // les nacelles : une boîte de couleur qui pend sous la jante
        String[] couleurs = {"red", "yellow", "light_blue", "lime", "magenta", "orange"};
        for (int k = 0; k < 12; k++) {
            double a = 2 * Math.PI * k / 12 + Math.PI / 12;
            int x = (int) Math.round(Math.cos(a) * r);
            int y = cy + (int) Math.round(Math.sin(a) * r);
            String c = couleurs[k % couleurs.length];
            int top = y - 1;
            m.poser(x, top, cz - 1, Etats.chaine("iron_chain", 'y'));
            m.poser(x, top, cz + 1, Etats.chaine("iron_chain", 'y'));
            p.boite(x - 1, top - 1, cz - 1, x + 1, top - 1, cz + 1, c + "_concrete");
            for (int dx = -1; dx <= 1; dx += 2) {
                for (int dz = -1; dz <= 1; dz += 2) {
                    m.poser(x + dx, top - 2, cz + dz, "iron_bars");
                }
            }
            p.boite(x - 1, top - 3, cz - 1, x + 1, top - 3, cz + 1, c + "_concrete");
            m.poser(x, top - 2, cz, "light[level=10,waterlogged=false]");
        }
        // des lumières le long des rayons, qui changent de couleur
        int nr = 0;
        for (int k = 0; k < 16; k++) {
            double a = 2 * Math.PI * k / 16;
            for (int t = 4; t <= r - 4; t += 3) {
                int x = (int) Math.round(Math.cos(a) * t);
                int y = cy + (int) Math.round(Math.sin(a) * t);
                if (m.est(x, y, cz, "light_gray_concrete")) {
                    Fete.lumiere(m, lum, x, y, cz, "concrete", k + nr++);
                }
            }
        }
        // la file d'attente et la cabine du forain
        for (int x = -6; x <= 6; x++) {
            m.poser(x, s + 1, cz + 7, "spruce_fence");
        }
        p.boite(8, s + 1, cz + 5, 10, s + 3, cz + 7, "red_concrete");
        p.boite(8, s + 4, cz + 5, 10, s + 4, cz + 7, "white_concrete");
        m.poser(9, s + 2, cz + 7, "glass_pane");
    }

    // ════════════════════════════════════════════════════════════
    //  Le manège
    // ════════════════════════════════════════════════════════════

    private static void manege(Maquette m, Pinceau p, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        int cx = 38;
        int cz = -2;
        p.disque(cx, cz, s + 1, 8.5, "spruce_planks");
        for (int dx = -9; dx <= 9; dx++) {
            for (int dz = -9; dz <= 9; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 7.6 && d <= 8.6) {
                    m.poser(cx + dx, s + 1, cz + dz, "gold_block");
                }
                if (d > 8.6 && d <= 9.5) {
                    m.poser(cx + dx, s + 1, cz + dz, Etats.dalle("spruce_slab", "bottom"));
                }
            }
        }
        // le pilier du milieu : miroirs et lumières
        p.boite(cx - 1, s + 2, cz - 1, cx + 1, s + 8, cz + 1, "white_concrete");
        for (int y = s + 3; y <= s + 7; y += 2) {
            p.boite(cx - 1, y, cz - 1, cx + 1, y, cz + 1, "sea_lantern");
        }
        // le toit conique rayé rouge et blanc, une couronne d'ampoules dessous, un fanion au sommet
        for (int y = s + 9; y <= s + 14; y++) {
            double rr = 9.5 - (y - (s + 9)) * 1.7;
            for (int dx = -10; dx <= 10; dx++) {
                for (int dz = -10; dz <= 10; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d <= rr && d > rr - 2.2) {
                        int part = Fete.part(dx, dz, 12);
                        m.poser(cx + dx, y, cz + dz, part % 2 == 0 ? "red_wool" : "white_wool");
                    }
                }
            }
        }
        p.colonne(cx, cz, s + 15, s + 16, "spruce_fence");
        m.poser(cx, s + 17, cz, "red_banner[rotation=4]");
        int n = 0;
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 8.5 && d <= 9.5 && Math.floorMod(dx + dz, 2) == 0) {
                    Fete.lumiere(m, lum, cx + dx, s + 8, cz + dz, "stained_glass", Fete.part(dx, dz, 12));
                    n++;
                }
            }
        }
        // les chevaux de bois sur leurs barres dorées
        for (int k = 0; k < 8; k++) {
            double a = 2 * Math.PI * k / 8;
            int x = cx + (int) Math.round(Math.cos(a) * 5.5);
            int z = cz + (int) Math.round(Math.sin(a) * 5.5);
            p.colonne(x, z, s + 2, s + 8, Etats.tige("end_rod", "up"));
            int h = s + 3 + (k % 2);
            // le corps suit le tour du manège
            int tx = (int) Math.round(-Math.sin(a));
            int tz = (int) Math.round(Math.cos(a));
            String robe = k % 3 == 0 ? "white_wool" : k % 3 == 1 ? "brown_wool" : "light_gray_wool";
            m.poser(x, h, z, robe);
            m.poser(x - tx, h, z - tz, robe);
            m.poser(x + tx, h + 1, z + tz, robe);
            m.poser(x - tx, h - 1, z - tz, "spruce_fence");
            m.poser(x + tx, h - 1, z + tz, "spruce_fence");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les stands, le kiosque, le chapiteau, la tour
    // ════════════════════════════════════════════════════════════

    /** Un stand de 5 blocs de large, ouvert vers {@code face}, avec un auvent rayé et des lots sur le comptoir. */
    private static void stand(Maquette m, Pinceau p, int x, int z, String face, String couleur, String[] lots) {
        int s = Piste.SOL;
        int fx = Etats.dx(face);
        int fz = Etats.dz(face);
        int ax = fz != 0 ? 1 : 0;
        int az = fx != 0 ? 1 : 0;
        for (int i = -2; i <= 2; i++) {
            for (int k = 0; k <= 3; k++) {
                int bx = x + ax * i - fx * k;
                int bz = z + az * i - fz * k;
                m.poser(bx, s, bz, "spruce_planks");
                if (k == 3) {
                    p.colonne(bx, bz, s + 1, s + 4, "spruce_planks");
                }
                if ((i == -2 || i == 2) && k < 3) {
                    p.colonne(bx, bz, s + 1, s + 3, "spruce_fence");
                }
                // l'auvent rayé, qui descend vers l'avant
                String bande = Math.floorMod(i, 2) == 0 ? couleur + "_wool" : "white_wool";
                m.poser(bx, s + 4 + (k >= 2 ? 1 : 0), bz, bande);
            }
            int cx = x + ax * i;
            int cz = z + az * i;
            m.poser(cx, s + 1, cz, i == 0 ? Etats.tourne("barrel", face) : "spruce_planks");
            m.poser(cx, s + 2, cz, lots[Math.floorMod(i + 2, lots.length)]);
            m.poser(cx + fx, s + 4, cz + fz, Etats.escalier("spruce_stairs", Etats.oppose(face), true));
            m.poser(cx - fx * 2, s + 3, cz - fz * 2, Etats.lanterne("lantern", true));
        }
    }

    private static void stands(Maquette m, Pinceau p, SplittableRandom r) {
        String[][] lots = {
                {"cake", "pumpkin", "carved_pumpkin[facing=east]", "melon", "cake"},
                {"target", "hay_block[axis=y]", "target", "hay_block[axis=y]", "target"},
                {"pink_wool", "white_wool", "pink_wool", "magenta_wool", "pink_wool"},
                {"flower_pot", "potted_red_tulip", "potted_oxeye_daisy", "potted_blue_orchid", "potted_allium"},
                {"yellow_candle_cake[lit=true]", "cake", "red_candle_cake[lit=true]", "cake", "lime_candle_cake[lit=true]"}};
        String[] couleurs = {"red", "blue", "yellow", "lime", "magenta", "orange", "light_blue"};
        int k = 0;
        for (int z = -20; z <= 20; z += 10) {
            stand(m, p, -31, z, "east", couleurs[k % couleurs.length], lots[k % lots.length]);
            k++;
        }
        stand(m, p, -22, 31, "north", couleurs[k % couleurs.length], lots[k++ % lots.length]);
        stand(m, p, 20, 31, "north", couleurs[k % couleurs.length], lots[k++ % lots.length]);
        // des chariots : pop-corn et barbe à papa
        int s = Piste.SOL;
        for (int[] c : new int[][]{{26, 20}, {-12, 34}, {28, -22}}) {
            m.poser(c[0], s + 1, c[1], "red_concrete");
            m.poser(c[0] + 1, s + 1, c[1], "red_concrete");
            m.poser(c[0], s + 2, c[1], "white_stained_glass");
            m.poser(c[0] + 1, s + 2, c[1], "white_stained_glass");
            m.poser(c[0], s + 3, c[1], "yellow_wool");
            m.poser(c[0] + 1, s + 3, c[1], "white_wool");
            m.poser(c[0] - 1, s + 1, c[1], "spruce_fence");
            m.poser(c[0] + 2, s + 1, c[1], Etats.tourne("barrel", "up"));
            m.poser(c[0] + 2, s + 2, c[1], "pink_wool");
        }
    }

    /** Le kiosque à musique, au sud : octogone surélevé, colonnes blanches, toit vert, où joue le DJ. */
    private static void kiosque(Maquette m, Pinceau p, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        int cx = 0;
        int cz = 30;
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                if (Math.abs(dx) + Math.abs(dz) > 8) {
                    continue;
                }
                m.poser(cx + dx, s + 1, cz + dz, "smooth_quartz");
                boolean bord = Math.abs(dx) == 6 || Math.abs(dz) == 6 || Math.abs(dx) + Math.abs(dz) == 8;
                if (bord && (dx + dz) % 2 == 0) {
                    p.colonne(cx + dx, cz + dz, s + 2, s + 6, "quartz_pillar[axis=y]");
                } else if (bord && dz != -6) {
                    m.poser(cx + dx, s + 2, cz + dz, "diorite_wall");
                }
            }
        }
        for (int y = s + 7; y <= s + 11; y++) {
            int rr = 7 - (y - (s + 7)) * 2 + 1;
            for (int dx = -rr; dx <= rr; dx++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    int d = Math.abs(dx) + Math.abs(dz);
                    if (Math.abs(dx) <= rr && Math.abs(dz) <= rr && d <= rr + 2 && d >= rr - 1) {
                        m.poser(cx + dx, y, cz + dz, y == s + 7 ? "white_concrete" : "green_terracotta");
                    }
                }
            }
        }
        m.poser(cx, s + 12, cz, "gold_block");
        m.poser(cx, s + 13, cz, Etats.tige("lightning_rod", "up"));
        // le pupitre du DJ, des enceintes de chaque côté
        p.boite(cx - 2, s + 2, cz - 2, cx + 2, s + 2, cz - 2, "dark_oak_planks");
        m.poser(cx - 1, s + 3, cz - 2, "daylight_detector[inverted=false,power=0]");
        m.poser(cx + 1, s + 3, cz - 2, "daylight_detector[inverted=false,power=0]");
        m.poser(cx, s + 3, cz - 2, "note_block");
        Fete.enceinte(m, cx - 5, s + 1, cz - 3, 2, 3, "north");
        Fete.enceinte(m, cx + 4, s + 1, cz - 3, 2, 3, "north");
        for (int dx = -6; dx <= 6; dx++) {
            Fete.lumiere(m, lum, cx + dx, s + 7, cz - 7, "stained_glass", Math.floorMod(dx, 6));
        }
        m.poser(cx, s + 5, cz, "light[level=14,waterlogged=false]");
    }

    /** Le chapiteau du cirque, au nord-ouest : murs rayés rouge et blanc, toit pointu, fanion. */
    private static void chapiteau(Maquette m, Pinceau p) {
        int s = Piste.SOL;
        int cx = -46;
        int cz = -40;
        int rr = 13;
        for (int dx = -rr - 1; dx <= rr + 1; dx++) {
            for (int dz = -rr - 1; dz <= rr + 1; dz++) {
                double d = Math.hypot(dx, dz);
                int part = Fete.part(dx, dz, 24);
                String bande = part % 2 == 0 ? "red_wool" : "white_wool";
                if (d <= rr && d > rr - 1) {
                    boolean entree = dx > 6 && dz > 6 && Math.abs(dx - dz) <= 2;
                    for (int y = s + 1; y <= s + 6; y++) {
                        if (!(entree && y <= s + 4)) {
                            m.poser(cx + dx, y, cz + dz, bande);
                        }
                    }
                }
                // le toit : un cône qui monte jusqu'au mât
                if (d <= rr) {
                    int y = s + 7 + (int) Math.round((rr - d) * 0.9);
                    m.poser(cx + dx, y, cz + dz, bande);
                }
            }
        }
        p.colonne(cx, cz, s + 1, s + 22, "spruce_fence");
        m.poser(cx, s + 23, cz, "yellow_banner[rotation=4]");
        m.poser(cx, s + 4, cz, "light[level=15,waterlogged=false]");
    }

    /** La tour de chute libre, au nord-est : un mât blanc à bandes lumineuses, la couronne des sièges. */
    private static void tour(Maquette m, Pinceau p, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        int cx = 40;
        int cz = -40;
        p.boite(cx - 1, s + 1, cz - 1, cx + 1, s + 42, cz + 1, "white_concrete");
        for (int y = s + 6; y <= s + 42; y += 6) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        Fete.lumiere(m, lum, cx + dx, y, cz + dz, "concrete", y / 6);
                    }
                }
            }
        }
        p.disque(cx, cz, s + 43, 3.5, "red_concrete");
        m.poser(cx, s + 44, cz, "sea_lantern");
        // la couronne des sièges, à mi-hauteur
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 2 && d <= 4.2) {
                    m.poser(cx + dx, s + 18, cz + dz, "red_concrete");
                    if (d > 3.2) {
                        m.poser(cx + dx, s + 19, cz + dz, Etats.escalier("smooth_quartz_stairs", Etats.face(-dx, -dz), false));
                    }
                }
            }
        }
        p.disque(cx, cz, s + 1, 6.5, "polished_andesite");
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 6 && d <= 7) {
                    m.poser(cx + dx, s + 1, cz + dz, "iron_bars");
                }
            }
        }
    }

    /** Huit grands mâts autour de la piste, des guirlandes de l'un à l'autre et au-dessus de la piste. */
    private static void mats(Maquette m, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        int n = 8;
        int[][] pos = new int[n][2];
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n + Math.PI / 8;
            pos[i][0] = (int) Math.round(Math.cos(a) * 24);
            pos[i][1] = (int) Math.round(Math.sin(a) * 24);
            for (int y = s + 1; y <= s + 15; y++) {
                m.poser(pos[i][0], y, pos[i][1], y <= s + 2 ? "stone_brick_wall" : "spruce_fence");
            }
            m.poser(pos[i][0], s + 16, pos[i][1], Etats.lanterne("lantern", false));
            m.poser(pos[i][0], s + 1, pos[i][1], "stone_bricks");
        }
        for (int i = 0; i < n; i++) {
            int[] a = pos[i];
            int[] b = pos[(i + 1) % n];
            Fete.guirlande(m, lum, a[0], s + 14, a[1], b[0], s + 14, b[1], 2.5, 2, i * 3);
        }
        for (int i = 0; i < n / 2; i++) {
            int[] a = pos[i];
            int[] b = pos[i + n / 2];
            Fete.guirlande(m, lum, a[0], s + 15, a[1], b[0], s + 15, b[1], 3.0, 3, i * 5);
        }
    }

    /** Des allées bordées de barrières (une ouverture tous les dix blocs) qui partent de la place. */
    private static void allees(Maquette m) {
        int s = Piste.SOL;
        for (int t = PLACE + 3; t <= 64; t++) {
            if (t % 10 == 0) {
                continue;
            }
            for (int[] c : new int[][]{{3, t}, {-3, t}, {3, -t}, {-3, -t}, {t, 3}, {t, -3}, {-t, 3}, {-t, -3}}) {
                if (m.est(c[0], s, c[1], "grass_block") && m.vide(c[0], s + 1, c[1])) {
                    m.poser(c[0], s + 1, c[1], "spruce_fence");
                }
            }
        }
    }

    /** Des ballons, des bancs, des tables de pique-nique et le camion à frites. */
    private static void animations(Maquette m, Pinceau p, SplittableRandom r) {
        int s = Piste.SOL;
        String[] couleurs = {"red", "yellow", "light_blue", "lime", "magenta", "orange", "pink", "purple"};
        // des grappes de ballons (de la laine au bout d'une ficelle de barrière)
        int[][] grappes = {{-25, -26}, {-25, 25}, {26, 24}, {27, -27}, {-8, 25}, {8, 25}, {-30, 0}, {31, 9}};
        int k = 0;
        for (int[] g : grappes) {
            int[][] dec = {{0, 0}, {1, 0}, {0, 1}};
            for (int i = 0; i < dec.length; i++) {
                int x = g[0] + dec[i][0];
                int z = g[1] + dec[i][1];
                int h = 3 + i;
                if (!m.vide(x, s + 1, z) || !m.vide(x, s + h + 1, z)) {
                    continue;
                }
                p.colonne(x, z, s + 1, s + h, "spruce_fence");
                m.poser(x, s + h + 1, z, couleurs[k++ % couleurs.length] + "_wool");
            }
        }
        // des bancs le long des allées
        for (int t = 34; t <= 60; t += 13) {
            for (int[] c : new int[][]{{5, t, 0}, {-6, -t, 2}, {t, 5, 1}, {-t, -6, 3}}) {
                String face = switch (c[2]) {
                    case 0 -> "west";
                    case 1 -> "north";
                    case 2 -> "east";
                    default -> "south";
                };
                if (m.vide(c[0], s + 1, c[1]) && m.est(c[0], s, c[1], "grass_block")) {
                    fr.leqg.minijeux.monde.maquette.Decor.banc(m, c[0], s, c[1], face, "spruce");
                }
            }
        }
        // des tables de pique-nique (dalles sur des barrières, un banc de chaque côté)
        for (int[] t : new int[][]{{-40, 26}, {-46, 18}, {42, 26}, {48, 18}}) {
            int x = t[0];
            int z = t[1];
            for (int dx = 0; dx <= 2; dx++) {
                m.poser(x + dx, s + 1, z, dx == 1 ? "spruce_planks" : "spruce_fence");
                m.poser(x + dx, s + 2, z, Etats.dalle("spruce_slab", "bottom"));
                m.poser(x + dx, s + 1, z - 1, Etats.escalier("spruce_stairs", "north", false));
                m.poser(x + dx, s + 1, z + 1, Etats.escalier("spruce_stairs", "south", false));
            }
            m.poser(x + 1, s + 3, z, k++ % 2 == 0 ? "cake" : Etats.lanterne("lantern", false));
        }
        // le camion à frites, à l'est de la place
        camion(m, p, 34, 22);
    }

    /** Le camion à frites : caisse blanche et rouge, roues, auvent jaune, une trappe de service ouverte. */
    private static void camion(Maquette m, Pinceau p, int x, int z) {
        int s = Piste.SOL;
        // le châssis et les roues
        for (int dx : new int[]{1, 6}) {
            for (int dz : new int[]{0, 3}) {
                m.poser(x + dx, s + 1, z + dz, "black_concrete");
            }
        }
        p.boite(x, s + 2, z, x + 7, s + 2, z + 3, "red_concrete");
        p.boite(x, s + 3, z, x + 7, s + 5, z + 3, "white_concrete");
        p.boite(x + 1, s + 3, z + 1, x + 6, s + 5, z + 2, "air");
        p.boite(x, s + 6, z, x + 7, s + 6, z + 3, "light_gray_concrete");
        // la cabine du chauffeur, à l'est
        p.boite(x + 8, s + 2, z, x + 9, s + 4, z + 3, "red_concrete");
        m.poser(x + 9, s + 4, z + 1, "glass");
        m.poser(x + 9, s + 4, z + 2, "glass");
        m.poser(x + 10, s + 2, z + 1, "yellow_concrete");
        m.poser(x + 10, s + 2, z + 2, "yellow_concrete");
        for (int dx : new int[]{8}) {
            m.poser(x + dx, s + 1, z, "black_concrete");
            m.poser(x + dx, s + 1, z + 3, "black_concrete");
        }
        // la trappe de service (côté ouest, vers la place), l'auvent rayé, les cornets de frites sur le comptoir
        for (int dz = 0; dz <= 3; dz++) {
            m.effacer(x, s + 4, z + dz);
            m.poser(x, s + 3, z + dz, Etats.dalle("smooth_quartz_slab", "top"));
            m.poser(x, s + 4, z + dz, dz % 2 == 0 ? "potted_dandelion" : Etats.bougies("yellow_candle", 2, true));
            m.poser(x - 1, s + 5, z + dz, dz % 2 == 0 ? "yellow_wool" : "white_wool");
        }
        m.poser(x + 3, s + 4, z + 1, "light[level=14,waterlogged=false]");
        // l'enseigne : une grosse frite (du jaune sur du rouge) sur le toit
        for (int dz = 1; dz <= 2; dz++) {
            m.poser(x + 3, s + 7, z + dz, "red_concrete");
            m.poser(x + 4, s + 7, z + dz, "red_concrete");
            m.poser(x + 3, s + 8, z + dz, "yellow_concrete");
            m.poser(x + 4, s + 9, z + dz, "yellow_concrete");
        }
        // une table et deux tabourets devant
        m.poser(x - 3, s + 1, z + 1, "spruce_fence");
        m.poser(x - 3, s + 2, z + 1, Etats.dalle("spruce_slab", "bottom"));
        m.poser(x - 4, s + 1, z + 1, Etats.escalier("spruce_stairs", "west", false));
        m.poser(x - 2, s + 1, z + 1, Etats.escalier("spruce_stairs", "east", false));
    }

    /** Des arbres, des lampadaires, des bancs, des fleurs autour de la fête. */
    private static void alentours(Maquette m, Bruit b, SplittableRandom r) {
        int s = Piste.SOL;
        for (int k = 0; k < 70; k++) {
            double a = r.nextDouble() * 2 * Math.PI;
            double d = 56 + r.nextDouble() * 26;
            int x = (int) Math.round(Math.cos(a) * d);
            int z = (int) Math.round(Math.sin(a) * d);
            if (Math.abs(x) <= 3 || Math.abs(z) <= 3) {
                continue;
            }
            int y = sommet(m, x, z);
            if (y < 0 || !m.est(x, y, z, "grass_block")) {
                continue;
            }
            arbre(m, x, y, z, r);
        }
        // des lampadaires le long des allées et autour de la place
        for (int k = 0; k < 16; k++) {
            double a = 2 * Math.PI * k / 16;
            int x = (int) Math.round(Math.cos(a) * (PLACE + 2));
            int z = (int) Math.round(Math.sin(a) * (PLACE + 2));
            if (m.vide(x, s + 1, z) && m.vide(x, s + 2, z)) {
                Decor.lampadaire(m, x, s, z, 3, "dark_oak");
            }
        }
        for (int d = 32; d <= 64; d += 8) {
            for (int[] c : new int[][]{{3, d}, {-4, -d}, {d, 3}, {-d, -4}}) {
                if (m.vide(c[0], s + 1, c[1])) {
                    Decor.lampadaire(m, c[0], s, c[1], 3, "dark_oak");
                }
            }
        }
        for (int[] bc : new int[][]{{-8, 40, 0}, {8, 40, 0}, {40, 14, 1}, {-40, 12, 1}}) {
            if (m.vide(bc[0], s + 1, bc[1])) {
                Decor.banc(m, bc[0], s, bc[1], bc[2] == 0 ? "north" : "west", "dark_oak");
            }
        }
        for (int x = -90; x <= 90; x++) {
            for (int z = -90; z <= 90; z++) {
                int y = sommet(m, x, z);
                if (y >= 0) {
                    Decor.fleurir(m, b, x, y, z, 0.03, 0.18);
                }
            }
        }
    }

    private static void arbre(Maquette m, int x, int y, int z, SplittableRandom r) {
        Pinceau p = new Pinceau(m);
        boolean bouleau = r.nextBoolean();
        String tronc = bouleau ? "birch_log[axis=y]" : "oak_log[axis=y]";
        String feuilles = Etats.feuilles(bouleau ? "birch_leaves" : "oak_leaves");
        int h = 5 + r.nextInt(3);
        p.colonne(x, z, y + 1, y + h, tronc);
        p.boule(x, y + h, z, 2.8, 2.2, 2.8, feuilles, true);
    }

    /** La hauteur du bloc du dessus du terrain, ou -1. */
    private static int sommet(Maquette m, int x, int z) {
        for (int y = Piste.SOL + 12; y >= Piste.SOL - 2; y--) {
            String id = m.id(x, y, z);
            if (id != null && (id.endsWith("grass_block") || id.endsWith("dirt_path") || id.endsWith("gravel"))) {
                return y;
            }
            if (id != null) {
                return -1;
            }
        }
        return -1;
    }

    /** Des lumières invisibles sur la place et dans les allées (la nuit tombe). */
    private static void eclairage(Maquette m) {
        int s = Piste.SOL;
        for (int x = -60; x <= 60; x += 7) {
            for (int z = -60; z <= 60; z += 7) {
                if (Piste.zone(x, z) || Math.hypot(x, z) > 62) {
                    continue;
                }
                int y = s + 3;
                if (m.vide(x, y, z)) {
                    m.poser(x, y, z, "light[level=11,waterlogged=false]");
                }
            }
        }
    }
}
