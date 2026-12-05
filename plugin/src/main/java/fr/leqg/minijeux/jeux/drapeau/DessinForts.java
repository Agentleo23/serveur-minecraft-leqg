package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.bedwars.Equipe;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * « Les Deux Forts » (logique pure) : deux châteaux de pierre face à face, séparés par une rivière. On passe de l'un à
 * l'autre par la grande route et son pont de pierre (le plus court, à découvert), par les sentiers de la forêt et leurs
 * ponts de bois au nord et au sud (plus long, à couvert), par la passerelle haute qui relie les deux portes de la
 * rivière (en hauteur, pour les archers) ou à la nage. Chaque fort : remparts crénelés, quatre tours, une porte
 * principale et deux poternes, le donjon où l'on réapparaît, le drapeau au milieu de la cour sur son estrade.
 * La moitié bleue est la moitié rouge tournée d'un demi-tour.
 */
final class DessinForts {

    static final int SOL = 64;
    static final int BAS = SOL - 8;
    static final int EAU = SOL - 1;
    static final PlanDrapeau.Zone LIMITE = new PlanDrapeau.Zone(-80, BAS - 4, -46, 79, 112, 45);
    /** Le fort rouge (ses remparts). */
    static final int FX1 = -76;
    static final int FX2 = -44;
    static final int FZ1 = -17;
    static final int FZ2 = 16;
    static final int COUR = SOL + 1;
    static final int REMPART = COUR + 7;

    private static final List<String> PLANTES = List.of("short_grass", "short_grass", "short_grass", "fern", "poppy",
            "dandelion", "cornflower", "oxeye_daisy", "azure_bluet", "short_grass");

    private DessinForts() {
    }

    static PlanDrapeau dessiner(long graine) {
        Maquette m = new Maquette();
        Bruit b = new Bruit(graine ^ 0x0F0127L);
        int[][] h = new int[80][92];
        for (int x = -80; x < 0; x++) {
            for (int z = -46; z <= 45; z++) {
                h[x + 80][z + 46] = hauteur(b, x, z);
            }
        }
        terrain(m, b, h);
        route(m, h);
        sentiers(m, h);
        falaises(m, b, h);
        fort(m, b);
        pont(m);
        foret(m, b, h);
        prairie(m, b, h);
        Paysage.murInvisible(m, LIMITE, LIMITE.y1(), LIMITE.y2());
        m = Paysage.finir(m);

        PlanDrapeau.Bloc socle = new PlanDrapeau.Bloc(-58, COUR + 3, -1);
        List<PlanArene.Point> app = new ArrayList<>();
        // en éventail devant les arches du donjon (personne ne bouche la vue de personne)
        for (int i = 0; i < 8; i++) {
            double z = -7.5 + i * 2;
            app.add(new PlanArene.Point(-69.5 - Math.round(Math.abs(z + 0.5) / 3.0), COUR + 1, z, -90f, 0f));
        }
        PlanDrapeau.Base rouge = new PlanDrapeau.Base(Equipe.ROUGE, socle, app,
                new PlanArene.Point(-62.5, COUR + 24, -0.5, -90f, 35f),
                new PlanDrapeau.Zone(-75, COUR, -9, -67, COUR + 6, 8), new PlanDrapeau.Bloc(-58, COUR, -1));
        List<PlanDrapeau.Bloc> chemins = List.of(new PlanDrapeau.Bloc(-30, SOL + 1, -1), new PlanDrapeau.Bloc(-5, SOL + 2, -31),
                new PlanDrapeau.Bloc(-5, SOL + 2, 30), new PlanDrapeau.Bloc(-6, SOL + 9, -1));
        return new PlanDrapeau(CarteDrapeau.FORTS, m, List.of(rouge, rouge.tournee(Equipe.BLEUE)),
                new PlanArene.Point(0.5, 100, -60.5, 0f, 38f), 1500, LIMITE, BAS, REMPART + 10, 40, chemins);
    }

    // ════════════════════════════════════════════════════════════
    //  Le relief
    // ════════════════════════════════════════════════════════════

    /** Distance au bord (nord, sud ou ouest) de la carte. */
    static int bord(int x, int z) {
        return Math.min(x - LIMITE.x1(), Math.min(z - LIMITE.z1(), LIMITE.z2() - z));
    }

    static boolean dansLeFort(int x, int z) {
        return x >= FX1 && x <= FX2 && z >= FZ1 && z <= FZ2;
    }

    /** La hauteur du sol (le bloc du dessus). */
    static int hauteur(Bruit b, int x, int z) {
        if (dansLeFort(x, z)) {
            return COUR;
        }
        double n = b.fractal(x, z, 24, 3);
        int base = SOL + (int) Math.round((n - 0.5) * 5);
        // autour du fort : la butte du château
        int dxf = Math.max(0, Math.max(FX1 - x, x - FX2));
        int dzf = Math.max(0, Math.max(FZ1 - z, z - FZ2));
        int df = Math.max(dxf, dzf);
        if (df < 6) {
            base = COUR - (df >= 4 ? 1 : 0);
        }
        // la rivière : un lit creusé le long du centre
        double rx = Math.abs(x + 0.5);
        if (rx < 9) {
            base = SOL;
        }
        // les collines rocheuses du bord
        int d = bord(x, z);
        if (d < 10) {
            double k = (10 - d);
            base = Math.max(base, SOL + (int) Math.round(Math.pow(k, 1.35) * 0.9 + b.lisse(x, z, 7) * 4));
        }
        return Math.max(BAS + 2, base);
    }

    /** Le lit de la rivière (le fond) à cette position, ou -1 hors de la rivière. */
    static int lit(int x, int z) {
        double rx = Math.abs(x + 0.5);
        if (rx > 5.5 || bord(x, z) < 7) {
            return -1;
        }
        return EAU - 3 + (int) (rx / 2.2);
    }

    private static void terrain(Maquette m, Bruit b, int[][] h) {
        for (int x = -80; x < 0; x++) {
            for (int z = -46; z <= 45; z++) {
                int top = h[x + 80][z + 46];
                int d = bord(x, z);
                int fond = lit(x, z);
                if (fond >= 0) {
                    String sable = b.hasard(x, 1, z) < 0.55 ? "sand" : b.hasard(z, 1, x) < 0.6 ? "gravel" : "clay";
                    Paysage.colonne(m, x, z, BAS, fond, sable, "sand", 1, "stone");
                    for (int y = fond + 1; y <= EAU; y++) {
                        m.poser(x, y, z, "water");
                    }
                    if (b.hasard(x, 9, z) < 0.25 && fond < EAU - 1) {
                        m.poser(x, fond + 1, z, "seagrass");
                    }
                    if (b.hasard(x, 13, z) < 0.05 && Math.abs(x + 0.5) > 2.5) {
                        m.poser(x, EAU + 1, z, "lily_pad");
                    }
                    continue;
                }
                if (d < 10 && top > SOL + 4) {
                    // la roche des collines : pierre, andésite, mousse sur le dessus
                    double r = b.hasard(x, top, z);
                    String dessus = r < 0.35 ? "moss_block" : r < 0.55 ? "grass_block" : r < 0.75 ? "stone" : "andesite";
                    Paysage.colonne(m, x, z, BAS, top, dessus, b.hasard(z, 4, x) < 0.5 ? "stone" : "andesite", 2,
                            b.hasard(x, 5, z) < 0.15 ? "tuff" : "stone");
                    continue;
                }
                double rx = Math.abs(x + 0.5);
                String dessus = rx < 7 ? (b.hasard(x, 2, z) < 0.5 ? "sand" : "gravel") : "grass_block";
                Paysage.colonne(m, x, z, BAS, top, dessus, "dirt", 3, "stone");
            }
        }
    }

    /**
     * Les faces extérieures de l'île (ce que voient les spectateurs) : une vraie falaise, en couches irrégulières de
     * pierre, d'andésite, de tuf et de pierre moussue, plus sombre vers le bas, de la mousse et de l'herbe vers le haut.
     */
    private static void falaises(Maquette m, Bruit b, int[][] h) {
        for (int x = -80; x < 0; x++) {
            for (int z = -46; z <= 45; z++) {
                if (bord(x, z) > 2 || lit(x, z) >= 0) {
                    continue;
                }
                int top = h[x + 80][z + 46];
                for (int y = BAS; y < top; y++) {
                    String e = m.etat(x, y, z);
                    if (e == null || e.contains("water")) {
                        continue;
                    }
                    m.poser(x, y, z, roche(b, x, y, z, top));
                }
            }
        }
    }

    /** Un bloc de la falaise à cette hauteur ({@code top} : le dessus de la colonne). */
    static String roche(Bruit b, int x, int y, int z, int top) {
        double r = b.hasard(x * 3 + 1, y, z * 3 - 2);
        int haut = top - y;
        if (haut <= 2) {
            return r < 0.45 ? "moss_block" : r < 0.7 ? "mossy_cobblestone" : r < 0.85 ? "dirt" : "stone";
        }
        if (y <= BAS + 1) {
            return r < 0.6 ? "deepslate" : "cobbled_deepslate";
        }
        // des couches un peu ondulées
        int couche = Math.floorMod(y + (int) Math.round(b.lisse(x + z * 0.7, z - x * 0.3, 9) * 4), 9);
        String base = switch (couche) {
            case 0, 1 -> "andesite";
            case 3 -> "tuff";
            case 5, 6 -> "stone";
            case 7 -> haut < 8 ? "stone" : "deepslate";
            default -> "stone";
        };
        if (r < 0.08) {
            return "cobblestone";
        }
        if (r < 0.14 && haut < 9) {
            return "mossy_cobblestone";
        }
        if (r < 0.18) {
            return "gravel".equals(base) ? "stone" : "diorite";
        }
        return base;
    }

    // ════════════════════════════════════════════════════════════
    //  La grande route, les sentiers
    // ════════════════════════════════════════════════════════════

    /** La grande route : de la porte du fort au pont, pavée et bordée. */
    private static void route(Maquette m, int[][] h) {
        for (int x = FX2 + 1; x <= -9; x++) {
            for (int z = -4; z <= 3; z++) {
                int y = x <= -40 ? COUR : SOL;
                for (int yy = y + 1; yy <= y + 6; yy++) {
                    m.effacer(x, yy, z);
                }
                for (int yy = y; yy >= y - 3; yy--) {
                    m.poser(x, yy, z, yy == y ? null : "dirt");
                }
                boolean bordure = z == -4 || z == 3;
                m.poser(x, y, z, bordure ? "coarse_dirt" : ((x * 7 + z * 3) & 7) == 0 ? "cobblestone"
                        : (((x + z) & 3) == 0) ? "gravel" : "dirt_path");
                h[x + 80][z + 46] = y;
            }
            // des bornes et des lanternes le long de la route
            if (x % 8 == 0 && x > FX2 + 3) {
                int y = x <= -40 ? COUR : SOL;
                Paysage.lampadaire(m, x, y, -5, 3, "spruce_fence");
                Paysage.lampadaire(m, x, y, 4, 3, "spruce_fence");
            }
        }
    }

    /**
     * Les sentiers de la forêt : de chaque poterne, un chemin part vers la rivière et la traverse sur un pont de bois
     * (au nord et au sud : dessinés une fois chacun, la symétrie les relie à l'autre fort).
     */
    private static void sentiers(Maquette m, int[][] h) {
        for (int sens : new int[]{-1, 1}) {
            // de la poterne vers le large
            int zp = sens < 0 ? FZ1 : FZ2;
            for (int k = 1; k <= 12; k++) {
                int z = zp + sens * k;
                for (int x = -62; x <= -60; x++) {
                    chemin(m, h, x, z);
                }
            }
            int zs = sens < 0 ? -30 : 29;
            // puis vers l'est, en serpentant un peu
            for (int x = -62; x <= -6; x++) {
                int ondule = (int) Math.round(Math.sin(x / 7.0) * 2);
                for (int dz = -1; dz <= 1; dz++) {
                    chemin(m, h, x, zs + ondule + dz);
                }
                if (x <= -58) {
                    for (int z = Math.min(zp + sens * 12, zs); z <= Math.max(zp + sens * 12, zs); z++) {
                        chemin(m, h, x, z);
                    }
                }
            }
            // le pont de bois (moitié : la symétrie fait l'autre)
            int z0 = sens < 0 ? -32 : 28;
            for (int x = -8; x <= -1; x++) {
                for (int z = z0; z <= z0 + 3; z++) {
                    boolean rive = z == z0 || z == z0 + 3;
                    m.poser(x, SOL + 1, z, rive ? Etats.dalle("spruce_slab", "bottom") : "spruce_planks");
                    for (int yy = SOL + 2; yy <= SOL + 5; yy++) {
                        m.effacer(x, yy, z);
                    }
                    if (rive) {
                        m.poser(x, SOL + 1, z, "spruce_planks");
                        m.poser(x, SOL + 2, z, "spruce_fence");
                    }
                }
                if (x == -4 || x == -8) {
                    for (int y = EAU - 3; y <= SOL; y++) {
                        m.poser(x, y, z0, Etats.axe("stripped_spruce_log", 'y'));
                        m.poser(x, y, z0 + 3, Etats.axe("stripped_spruce_log", 'y'));
                    }
                    m.poser(x, SOL + 3, z0, Etats.lanterne("lantern", false));
                    m.poser(x, SOL + 3, z0 + 3, Etats.lanterne("lantern", false));
                }
            }
            // la descente vers le pont
            for (int x = -10; x <= -9; x++) {
                for (int z = z0; z <= z0 + 3; z++) {
                    m.poser(x, SOL + 1, z, Etats.dalle("spruce_slab", "bottom"));
                }
            }
        }
    }

    private static void chemin(Maquette m, int[][] h, int x, int z) {
        if (x >= 0 || z < -45 || z > 44 || lit(x, z) >= 0) {
            return;
        }
        int y = h[x + 80][z + 46];
        if (y > SOL + 2) {
            // à travers la colline : on creuse une tranchée
            for (int yy = SOL + 2; yy <= y + 4; yy++) {
                m.effacer(x, yy, z);
            }
            y = SOL + 1;
            h[x + 80][z + 46] = y;
        }
        for (int yy = y + 1; yy <= y + 4; yy++) {
            m.effacer(x, yy, z);
        }
        m.poser(x, y, z, ((x * 5 + z * 3) & 3) == 0 ? "coarse_dirt" : "dirt_path");
    }

    // ════════════════════════════════════════════════════════════
    //  Le fort
    // ════════════════════════════════════════════════════════════

    private static String pierre(int x, int y, int z) {
        int k = Math.floorMod(x * 73 + y * 37 + z * 11, 13);
        return k == 0 ? "cracked_stone_bricks" : k < 3 ? "mossy_stone_bricks" : "stone_bricks";
    }

    private static void fort(Maquette m, Bruit b) {
        // la cour : herbe et pavés
        for (int x = FX1; x <= FX2; x++) {
            for (int z = FZ1; z <= FZ2; z++) {
                for (int y = COUR + 1; y <= COUR + 16; y++) {
                    m.effacer(x, y, z);
                }
                boolean allee = Math.abs(z + 0.5) < 2.5 || Math.abs(x + 61) < 1.5;
                m.poser(x, COUR, z, allee ? (((x + z) & 3) == 0 ? "cobblestone" : "stone_bricks") : "grass_block");
                m.poser(x, COUR - 1, z, "dirt");
            }
        }
        // les remparts : deux blocs d'épaisseur, chemin de ronde dessus, créneaux à l'extérieur
        for (int y = COUR - 2; y <= REMPART; y++) {
            for (int x = FX1; x <= FX2; x++) {
                for (int z : new int[]{FZ1, FZ1 + 1, FZ2 - 1, FZ2}) {
                    m.poser(x, y, z, pierre(x, y, z));
                }
            }
            for (int z = FZ1; z <= FZ2; z++) {
                for (int x : new int[]{FX1, FX1 + 1, FX2 - 1, FX2}) {
                    m.poser(x, y, z, pierre(x, y, z));
                }
            }
        }
        Paysage.creneaux(m, FX1, FZ1, FX2, FZ1, REMPART + 1, "stone_bricks");
        Paysage.creneaux(m, FX1, FZ2, FX2, FZ2, REMPART + 1, "stone_bricks");
        Paysage.creneaux(m, FX1, FZ1, FX1, FZ2, REMPART + 1, "stone_bricks");
        Paysage.creneaux(m, FX2, FZ1, FX2, FZ2, REMPART + 1, "stone_bricks");
        // une frise au pied des murs
        for (int x = FX1; x <= FX2; x++) {
            m.poser(x, COUR + 1, FZ1 - 1, Etats.escalier("stone_brick_stairs", "south", false));
            m.poser(x, COUR + 1, FZ2 + 1, Etats.escalier("stone_brick_stairs", "north", false));
        }
        // la porte principale (vers l'ennemi) et son arc
        for (int z = -2; z <= 1; z++) {
            for (int y = COUR + 1; y <= COUR + 4; y++) {
                m.effacer(FX2, y, z);
                m.effacer(FX2 - 1, y, z);
            }
        }
        for (int x : new int[]{FX2, FX2 - 1}) {
            m.poser(x, COUR + 5, -2, Etats.escalier("stone_brick_stairs", "north", true));
            m.poser(x, COUR + 5, 1, Etats.escalier("stone_brick_stairs", "south", true));
        }
        // la loge au-dessus de la porte : deux tourelles et des bannières
        for (int z : new int[]{-5, 4}) {
            for (int y = REMPART + 1; y <= REMPART + 4; y++) {
                for (int x = FX2 - 1; x <= FX2; x++) {
                    m.poser(x, y, z, pierre(x, y, z));
                    m.poser(x, y, z + (z < 0 ? -1 : 1), pierre(x, y, z));
                }
            }
            m.poser(FX2, REMPART + 5, z, "stone_brick_wall");
            m.poser(FX2 - 1, REMPART + 5, z + (z < 0 ? -1 : 1), "stone_brick_wall");
            m.poser(FX2 - 1, REMPART + 5, z, Etats.lanterne("lantern", false));
        }
        for (int z : new int[]{-3, 2}) {
            m.poser(FX2 + 1, COUR + 5, z, Etats.banniereMurale("{c}", "east"));
            m.poser(FX2 + 1, COUR + 4, z, null);
        }
        for (int z : new int[]{-9, 8}) {
            m.poser(FX2 + 1, REMPART - 1, z, Etats.banniereMurale("{c}", "east"));
        }
        // les poternes (nord et sud)
        for (int x = -62; x <= -60; x++) {
            for (int y = COUR + 1; y <= COUR + 3; y++) {
                for (int z : new int[]{FZ1, FZ1 + 1, FZ2 - 1, FZ2}) {
                    m.effacer(x, y, z);
                }
            }
        }
        for (int z : new int[]{FZ1, FZ2}) {
            m.poser(-63, COUR + 2, z + (z < 0 ? -1 : 1), Etats.torcheMurale("wall_torch", z < 0 ? "north" : "south"));
            m.poser(-59, COUR + 2, z + (z < 0 ? -1 : 1), Etats.torcheMurale("wall_torch", z < 0 ? "north" : "south"));
        }
        // les quatre tours : les deux de devant à plate-forme crénelée, celles de derrière à toit pointu
        for (int[] c : new int[][]{{FX1, FZ1, 0}, {FX1, FZ2, 0}, {FX2, FZ1, 1}, {FX2, FZ2, 1}}) {
            tour(m, c[0], c[1], c[2] == 1);
        }
        // des escaliers pour monter sur le chemin de ronde (contre les murs nord et sud)
        for (int z : new int[]{FZ1 + 2, FZ2 - 2}) {
            for (int i = 0; i < REMPART - COUR; i++) {
                int x = -54 + i;
                String f = "east";
                m.poser(x, COUR + 1 + i, z, Etats.escalier("stone_brick_stairs", f, false));
                for (int y = COUR + 1; y < COUR + 1 + i; y++) {
                    m.poser(x, y, z, "stone_bricks");
                }
            }
        }
        donjon(m);
        // le socle du drapeau au milieu de la cour
        Paysage.socle(m, -58, COUR + 1, -1, 12, "chiseled_stone_bricks", Etats.dalle("stone_brick_slab", "bottom"));
        // une chicane entre la porte et le drapeau : un muret crénelé qui casse la ligne de tir de la porte au socle
        for (int z = -3; z <= 2; z++) {
            m.poser(-50, COUR + 1, z, (z & 1) == 0 ? "mossy_stone_bricks" : "stone_bricks");
            m.poser(-50, COUR + 2, z, "stone_bricks");
            if (((z + 3) & 1) == 0) {
                m.poser(-50, COUR + 3, z, Etats.dalle("stone_brick_slab", "bottom"));
            }
        }
        for (int z : new int[]{-4, 3}) {
            m.poser(-50, COUR + 1, z, "mossy_cobblestone_wall");
            m.poser(-50, COUR + 2, z, Etats.lanterne("lantern", false));
        }
        // le décor de la cour : baraquements, meules, tonneaux, cibles, un puits
        baraque(m, -66, FZ1 + 2, 2);
        baraque(m, -66, FZ2 - 2, 0);
        for (int[] p : new int[][]{{-50, -12}, {-49, -12}, {-50, -11}, {-50, 11}, {-49, 11}, {-50, 10}}) {
            m.poser(p[0], COUR + 1, p[1], Etats.axe("hay_block", 'y'));
        }
        m.poser(-50, COUR + 2, -12, Etats.axe("hay_block", 'x'));
        m.poser(-50, COUR + 2, 11, Etats.axe("hay_block", 'x'));
        for (int[] p : new int[][]{{-47, -14}, {-47, 13}, {-48, -14}, {-48, 13}}) {
            m.poser(p[0], COUR + 1, p[1], Etats.tourne("barrel", "up"));
        }
        for (int z : new int[]{-8, 7}) {
            m.poser(-46, COUR + 1, z, "target");
            m.poser(-46, COUR + 2, z, "hay_block[axis=y]");
            m.poser(-46, COUR + 3, z, "target");
        }
        puits(m, -52, 7);
        for (int[] p : new int[][]{{-68, -2}, {-68, 1}, {-53, -6}, {-53, 5}}) {
            Paysage.lampadaire(m, p[0], COUR, p[1], 2, "stone_brick_wall");
        }
    }

    /** Une tour de 7 × 7 centrée sur un coin du fort. */
    private static void tour(Maquette m, int cx, int cz, boolean plate) {
        int haut = REMPART + 6;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean mur = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                if (Math.abs(dx) == 3 && Math.abs(dz) == 3) {
                    // coins arrondis
                    continue;
                }
                for (int y = COUR - 2; y <= haut; y++) {
                    int x = cx + dx;
                    int z = cz + dz;
                    if (mur) {
                        m.poser(x, y, z, pierre(x, y, z));
                    } else if (y == COUR || y == REMPART || y == haut) {
                        m.poser(x, y, z, y == COUR ? "cobblestone" : "spruce_planks");
                    } else {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        // meurtrières
        for (int y : new int[]{COUR + 3, REMPART + 3}) {
            for (int[] d : new int[][]{{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
                m.poser(cx + d[0], y, cz + d[1], "air");
                m.effacer(cx + d[0], y, cz + d[1]);
                m.poser(cx + d[0], y, cz + d[1], "iron_bars");
            }
        }
        // l'entrée depuis la cour, et depuis le chemin de ronde
        int ix = cx < -60 ? 1 : -1;
        int iz = cz < 0 ? 1 : -1;
        for (int y = COUR + 1; y <= COUR + 2; y++) {
            m.effacer(cx + 3 * ix, y, cz + iz);
            m.effacer(cx + 2 * ix, y, cz + iz);
        }
        for (int y = REMPART + 1; y <= REMPART + 2; y++) {
            m.effacer(cx, y, cz + 3 * iz);
            m.effacer(cx + 3 * ix, y, cz);
        }
        // une échelle jusqu'au sommet
        String face = ix > 0 ? "east" : "west";
        for (int y = COUR + 1; y <= haut + 1; y++) {
            m.poser(cx - 2 * ix, y, cz, "ladder[facing=" + face + ",waterlogged=false]");
        }
        m.effacer(cx - 2 * ix, REMPART, cz);
        m.effacer(cx - 2 * ix, haut, cz);
        m.poser(cx, COUR + 3, cz, Etats.lanterne("lantern", true));
        m.poser(cx, REMPART + 4, cz, Etats.lanterne("lantern", true));
        if (plate) {
            // plate-forme crénelée et sa bannière
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if ((Math.abs(dx) == 3 || Math.abs(dz) == 3) && !(Math.abs(dx) == 3 && Math.abs(dz) == 3)
                            && ((dx + dz) & 1) == 0) {
                        m.poser(cx + dx, haut + 1, cz + dz, "stone_bricks");
                    }
                }
            }
            m.poser(cx, haut + 1, cz + 2 * iz, "spruce_fence");
            m.poser(cx, haut + 2, cz + 2 * iz, "spruce_fence");
            m.poser(cx, haut + 3, cz + 2 * iz, "spruce_fence");
            m.poser(cx + 1, haut + 3, cz + 2 * iz, Etats.banniereMurale("{c}", "east"));
        } else {
            Paysage.toitPointu(m, cx - 2, cz - 2, cx + 2, cz + 2, haut, "dark_oak_stairs", "dark_oak_planks");
        }
    }

    /** Le donjon au fond de la cour : la salle de réapparition, ouverte sur la cour, et une terrasse sur le toit. */
    private static void donjon(Maquette m) {
        int x1 = -75;
        int x2 = -67;
        int z1 = -9;
        int z2 = 8;
        int haut = COUR + 12;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                for (int y = COUR; y <= haut; y++) {
                    boolean mur = x == x1 || x == x2 || z == z1 || z == z2;
                    boolean plancher = y == COUR || y == COUR + 6 || y == haut;
                    if (mur) {
                        m.poser(x, y, z, pierre(x, y, z));
                    } else if (plancher) {
                        m.poser(x, y, z, y == COUR ? "polished_andesite" : "spruce_planks");
                    } else {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        // de grandes arches vers la cour
        for (int z = z1 + 2; z <= z2 - 2; z++) {
            if (z == -1 || z == 0) {
                continue;
            }
            for (int y = COUR + 1; y <= COUR + 4; y++) {
                m.effacer(x2, y, z);
            }
            m.poser(x2, COUR + 5, z, Etats.dalle("stone_brick_slab", "top"));
        }
        // des colonnes au milieu, des tapis aux couleurs de l'équipe
        for (int z = z1 + 1; z <= z2 - 1; z++) {
            for (int x = x1 + 1; x <= x2 - 1; x++) {
                m.poser(x, COUR + 1, z, (x + z & 1) == 0 ? "{c}_carpet" : "white_carpet");
            }
        }
        for (int z : new int[]{-1, 0}) {
            for (int y = COUR + 1; y <= COUR + 5; y++) {
                m.poser(x2, y, z, y == COUR + 3 ? "chiseled_stone_bricks" : "stone_bricks");
            }
            m.poser(x2 + 1, COUR + 4, z, Etats.banniereMurale("{c}", "east"));
        }
        for (int z : new int[]{z1 + 1, z2 - 1}) {
            m.poser(x1 + 1, COUR + 4, z, Etats.lanterne("lantern", false));
        }
        for (int z = z1 + 2; z <= z2 - 2; z += 3) {
            m.poser(x1 + 3, COUR + 5, z, Etats.lanterne("lantern", true));
        }
        // escalier vers l'étage et la terrasse (une échelle au fond)
        for (int y = COUR + 1; y <= haut + 1; y++) {
            m.poser(x1 + 1, y, z2 - 1, "ladder[facing=east,waterlogged=false]");
        }
        m.effacer(x1 + 1, COUR + 6, z2 - 1);
        m.effacer(x1 + 1, haut, z2 - 1);
        // la terrasse crénelée, un grand mât et sa bannière
        Paysage.creneaux(m, x1, z1, x2, z1, haut + 1, "stone_bricks");
        Paysage.creneaux(m, x1, z2, x2, z2, haut + 1, "stone_bricks");
        Paysage.creneaux(m, x1, z1, x1, z2, haut + 1, "stone_bricks");
        Paysage.creneaux(m, x2, z1, x2, z2, haut + 1, "stone_bricks");
        for (int y = haut + 1; y <= haut + 7; y++) {
            m.poser(x1 + 2, y, -1, "spruce_fence");
        }
        m.poser(x1 + 3, haut + 6, -1, Etats.banniereMurale("{c}", "east"));
        m.poser(x1 + 2, haut + 8, -1, Etats.lanterne("lantern", false));
        // l'étage : des fenêtres
        for (int z = z1 + 2; z <= z2 - 2; z += 2) {
            m.poser(x2, COUR + 9, z, "glass_pane");
            m.poser(x2, COUR + 8, z, "glass_pane");
        }
    }

    /** Une baraque de bois contre un rempart ({@code rot} : vers où elle s'ouvre, 0 nord, 2 sud). */
    private static void baraque(Maquette m, int x, int z, int rot) {
        Rep r = new Rep(m, x, COUR, z, rot);
        // u : le long du mur, v : vers la cour
        r.remplir(-5, 1, 0, 5, 4, 3, null);
        for (int u = -5; u <= 5; u++) {
            for (int v = 0; v <= 3; v++) {
                boolean bord = u == -5 || u == 5;
                r.poser(u, 0, v, "spruce_planks");
                if (bord) {
                    r.remplir(u, 1, v, u, 3, v, Etats.axe("stripped_spruce_log", 'y'));
                }
            }
            r.poser(u, 4, 0, Etats.dalle("spruce_slab", "bottom"));
            r.poser(u, 4, 1, Etats.escalier("spruce_stairs", "{arriere}", false));
            r.poser(u, 3, 2, Etats.escalier("spruce_stairs", "{arriere}", false));
            r.poser(u, 3, 3, Etats.escalier("spruce_stairs", "{arriere}", true));
        }
        r.poser(-4, 1, 0, Etats.tourne("barrel", "up"));
        r.poser(-3, 1, 0, Etats.tourne("barrel", "up"));
        r.poser(-4, 2, 0, Etats.tourne("barrel", "up"));
        r.poser(4, 1, 0, "crafting_table");
        r.poser(3, 1, 0, "smithing_table");
        r.poser(0, 1, 0, "grindstone[face=floor,facing={avant}]");
        r.poser(1, 1, 0, "anvil[facing={droite}]");
        r.poser(-1, 2, 0, Etats.banniereMurale("{c}", "{avant}"));
        r.poser(2, 3, 1, Etats.lanterne("lantern", true));
        r.poser(-2, 3, 1, Etats.lanterne("lantern", true));
    }

    private static void puits(Maquette m, int x, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean bord = dx != 0 || dz != 0;
                m.poser(x + dx, COUR + 1, z + dz, bord ? "cobblestone" : "water");
                m.poser(x + dx, COUR, z + dz, bord ? "cobblestone" : "water");
                m.poser(x + dx, COUR - 1, z + dz, "cobblestone");
            }
        }
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            m.poser(x + c[0], COUR + 2, z + c[1], "spruce_fence");
            m.poser(x + c[0], COUR + 3, z + c[1], "spruce_fence");
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                m.poser(x + dx, COUR + 4, z + dz, Etats.dalle("spruce_slab", "bottom"));
            }
        }
        m.poser(x, COUR + 3, z, "iron_chain[axis=y,waterlogged=false]");
    }

    // ════════════════════════════════════════════════════════════
    //  Le pont de pierre, ses deux portes et la passerelle haute
    // ════════════════════════════════════════════════════════════

    private static void pont(Maquette m) {
        int deck = SOL + 1;
        for (int x = -10; x <= -1; x++) {
            for (int z = -3; z <= 2; z++) {
                for (int y = deck + 1; y <= deck + 6; y++) {
                    m.effacer(x, y, z);
                }
                boolean parapet = z == -3 || z == 2;
                m.poser(x, deck, z, parapet ? "stone_bricks" : (((x + z) & 3) == 0 ? "cracked_stone_bricks" : "stone_bricks"));
                if (parapet) {
                    m.poser(x, deck + 1, z, "stone_brick_wall");
                }
                // l'arche sous le tablier
                if (x >= -6) {
                    m.effacer(x, SOL, z);
                }
            }
            if (x == -10) {
                for (int z = -2; z <= 1; z++) {
                    m.poser(x, SOL, z, "stone_bricks");
                }
            }
        }
        for (int z = -3; z <= 2; z++) {
            m.poser(-6, SOL, z, Etats.escalier("stone_brick_stairs", "west", true));
            m.poser(-1, SOL, z, Etats.dalle("stone_brick_slab", "top"));
        }
        // la pile au milieu de chaque arche
        for (int z = -3; z <= 2; z++) {
            for (int y = EAU - 3; y < SOL; y++) {
                m.poser(-3, y, z, "stone_bricks");
            }
            m.poser(-3, SOL, z, "stone_bricks");
        }
        // la rampe d'accès depuis la route
        for (int z = -2; z <= 1; z++) {
            m.poser(-11, deck, z, Etats.escalier("stone_brick_stairs", "east", false));
            m.effacer(-11, deck + 1, z);
        }
        for (int x = -10; x <= -1; x += 3) {
            m.poser(x, deck + 2, -3, Etats.lanterne("lantern", false));
            m.poser(x, deck + 2, 2, Etats.lanterne("lantern", false));
        }
        // la porte de la rivière : une tour-porte au-dessus de la route, la passerelle part de son sommet
        int x1 = -17;
        int x2 = -13;
        int haut = SOL + 8;
        for (int x = x1; x <= x2; x++) {
            for (int z = -6; z <= 5; z++) {
                for (int y = SOL - 2; y <= haut; y++) {
                    boolean mur = x == x1 || x == x2 || z == -6 || z == 5;
                    boolean passage = z >= -3 && z <= 2 && y <= SOL + 5;
                    if (passage) {
                        if (y > SOL) {
                            m.effacer(x, y, z);
                        }
                        continue;
                    }
                    if (mur || y == haut || y <= SOL) {
                        m.poser(x, y, z, pierre(x, y, z));
                    } else {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        for (int x = x1; x <= x2; x++) {
            m.poser(x, SOL + 5, -3, Etats.escalier("stone_brick_stairs", "north", true));
            m.poser(x, SOL + 5, 2, Etats.escalier("stone_brick_stairs", "south", true));
        }
        Paysage.creneaux(m, x1, -6, x2, -6, haut + 1, "stone_bricks");
        Paysage.creneaux(m, x1, 5, x2, 5, haut + 1, "stone_bricks");
        Paysage.creneaux(m, x1, -6, x1, 5, haut + 1, "stone_bricks");
        // les échelles pour monter, dans les deux piliers de la porte
        for (int z : new int[]{-5, 4}) {
            for (int y = SOL + 1; y <= haut; y++) {
                m.poser(x1 + 2, y, z, "ladder[facing=" + (z < 0 ? "south" : "north") + ",waterlogged=false]");
            }
            for (int y = SOL + 1; y <= SOL + 2; y++) {
                m.effacer(x1 + 2, y, z < 0 ? -6 : 5);
            }
            m.effacer(x1 + 2, haut, z);
            m.poser(x1 + 2, SOL + 3, z < 0 ? -7 : 6, Etats.torcheMurale("wall_torch", z < 0 ? "north" : "south"));
        }
        m.poser(x2 + 1, SOL + 6, -5, Etats.banniereMurale("{c}", "east"));
        m.poser(x2 + 1, SOL + 6, 4, Etats.banniereMurale("{c}", "east"));
        // la passerelle haute, de la porte au milieu de la rivière (la symétrie la relie à l'autre porte)
        for (int x = x2 + 1; x <= -1; x++) {
            for (int z = -2; z <= 1; z++) {
                boolean bord = z == -2 || z == 1;
                m.poser(x, haut, z, bord ? "stripped_spruce_log[axis=x]" : "spruce_planks");
                if (bord) {
                    m.poser(x, haut + 1, z, "spruce_fence");
                }
            }
            if ((x & 3) == 0) {
                m.poser(x, haut - 1, -2, Etats.lanterne("lantern", true));
                m.poser(x, haut - 1, 1, Etats.lanterne("lantern", true));
            }
        }
        // des chaînes qui tiennent la passerelle aux parapets du pont
        for (int x : new int[]{-9, -5}) {
            for (int y = SOL + 3; y < haut; y++) {
                m.poser(x, y, -3, "iron_chain[axis=y,waterlogged=false]");
                m.poser(x, y, 2, "iron_chain[axis=y,waterlogged=false]");
            }
            m.poser(x, haut, -3, "stripped_spruce_log[axis=z]");
            m.poser(x, haut, 2, "stripped_spruce_log[axis=z]");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La forêt du milieu, la prairie devant le fort
    // ════════════════════════════════════════════════════════════

    private static boolean libre(int x, int z) {
        if (Math.abs(z + 0.5) < 7.5 && x > FX2) {
            return false; // la route
        }
        for (int zs : new int[]{-30, 29}) {
            int ondule = (int) Math.round(Math.sin(x / 7.0) * 2);
            if (Math.abs(z - (zs + ondule)) < 4) {
                return false; // les sentiers
            }
        }
        if (x >= -64 && x <= -58 && (z < FZ1 && z > -31 || z > FZ2 && z < 30)) {
            return false; // les chemins des poternes
        }
        return lit(x, z) < 0 && Math.abs(x + 0.5) > 8 && !(x >= -19 && x <= -11 && Math.abs(z + 0.5) < 9);
    }

    private static void foret(Maquette m, Bruit b, int[][] h) {
        for (int gx = -40; gx <= -10; gx += 4) {
            for (int gz = -44; gz <= 43; gz += 4) {
                int x = gx + (int) (b.hasard(gx, 21, gz) * 3);
                int z = gz + (int) (b.hasard(gz, 22, gx) * 3);
                if (z < -43 || z > 42 || !libre(x, z) || bord(x, z) < 4) {
                    continue;
                }
                // moins d'arbres près de la route : on y voit venir l'ennemi
                double dens = Math.abs(z + 0.5) < 14 ? 0.3 : 0.85;
                if (b.hasard(x, 23, z) > dens) {
                    continue;
                }
                int y = h[x + 80][z + 46];
                if (!m.est(x, y, z, "grass_block")) {
                    continue;
                }
                double r = b.hasard(x, 24, z);
                int t = 4 + (int) (b.hasard(z, 25, x) * 3);
                if (bord(x, z) < 12) {
                    Paysage.sapin(m, b, x, y, z, t + 3);
                } else if (r < 0.45) {
                    Paysage.chene(m, b, x, y, z, t);
                } else if (r < 0.75) {
                    Paysage.bouleau(m, b, x, y, z, t + 1);
                } else if (r < 0.9 && libre(x + 1, z + 1)) {
                    m.poser(x + 1, y, z, "grass_block");
                    m.poser(x, y, z + 1, "grass_block");
                    m.poser(x + 1, y, z + 1, "grass_block");
                    Paysage.cheneNoir(m, b, x, y, z, t);
                } else {
                    Paysage.buisson(m, b, x, y, z, "oak_leaves");
                }
            }
        }
        // des sapins sur les collines du bord, des rochers
        for (int x = -78; x <= -4; x += 3) {
            for (int z = -45; z <= 44; z += 3) {
                int xx = x + (int) (b.hasard(x, 31, z) * 2);
                int zz = z + (int) (b.hasard(z, 32, x) * 2);
                int d = bord(xx, zz);
                if (d < 2 || d > 9 || dansLeFort(xx, zz) || xx >= -1 || !libre(xx, zz)) {
                    continue;
                }
                int y = h[xx + 80][zz + 46];
                double r = b.hasard(xx, 33, zz);
                if (r < 0.35 && (m.est(xx, y, zz, "grass_block") || m.est(xx, y, zz, "moss_block"))) {
                    Paysage.sapin(m, b, xx, y, zz, 6 + (int) (b.hasard(zz, 34, xx) * 4));
                } else if (r < 0.45) {
                    Paysage.rocher(m, b, xx, y + 1, zz, 1.6, "stone", "andesite", "mossy_cobblestone", "cobblestone");
                }
            }
        }
        // plantes, fleurs, et la berge
        for (int x = -79; x < 0; x++) {
            for (int z = -45; z <= 44; z++) {
                int y = h[x + 80][z + 46];
                if (dansLeFort(x, z)) {
                    continue;
                }
                Paysage.fleurir(m, b, x, y, z, Math.abs(z + 0.5) < 6 ? 0.0 : 0.3, PLANTES);
                if (Math.abs(x + 0.5) > 5.5 && Math.abs(x + 0.5) < 7.5 && lit(x, z) < 0 && m.est(x, y, z, "sand")
                        && m.vide(x, y + 1, z) && b.hasard(x, 41, z) < 0.3 && libre(x, z)) {
                    m.poser(x, y + 1, z, "sugar_cane");
                }
            }
        }
    }

    /** Devant le fort : une prairie ouverte, des clôtures, des meules et un moulin à vent. */
    private static void prairie(Maquette m, Bruit b, int[][] h) {
        for (int z : new int[]{-12, 11}) {
            for (int x = -42; x <= -30; x++) {
                int y = h[x + 80][z + 46];
                if (m.est(x, y, z, "grass_block") && m.vide(x, y + 1, z)) {
                    m.poser(x, y + 1, z, "oak_fence");
                }
            }
        }
        for (int[] p : new int[][]{{-36, -18}, {-35, -18}, {-36, -17}, {-35, 16}}) {
            int y = h[p[0] + 80][p[1] + 46];
            m.poser(p[0], y + 1, p[1], Etats.axe("hay_block", 'y'));
        }
        // un petit moulin au nord (et son reflet au sud, par la symétrie)
        int mx = -34;
        int mz = -24;
        int y = h[mx + 80][mz + 46];
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int yy = y; yy <= y + 7; yy++) {
                    boolean mur = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    if (yy == y) {
                        m.poser(mx + dx, yy, mz + dz, "cobblestone");
                    } else if (mur) {
                        m.poser(mx + dx, yy, mz + dz, Math.abs(dx) == 2 && Math.abs(dz) == 2
                                ? Etats.axe("stripped_oak_log", 'y') : yy < y + 3 ? "cobblestone" : "white_terracotta");
                    } else {
                        m.effacer(mx + dx, yy, mz + dz);
                    }
                }
            }
        }
        Paysage.toitPointu(m, mx - 1, mz - 1, mx + 1, mz + 1, y + 7, "spruce_stairs", "spruce_planks");
        for (int i = -4; i <= 4; i++) {
            m.poser(mx + 3, y + 6 + i, mz, "oak_fence");
            m.poser(mx + 3, y + 6, mz + i, "oak_fence");
            if (Math.abs(i) >= 2) {
                m.poser(mx + 3, y + 6 + i, mz + (i > 0 ? 1 : -1), "white_wool");
                m.poser(mx + 3, y + 6 - (i > 0 ? 1 : -1), mz + i, "white_wool");
            }
        }
        for (int yy = y + 1; yy <= y + 2; yy++) {
            m.effacer(mx, yy, mz + 2);
        }
        m.poser(mx, y + 4, mz, Etats.lanterne("lantern", true));
    }
}
