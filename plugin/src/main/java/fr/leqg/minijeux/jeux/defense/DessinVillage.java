package fr.leqg.minijeux.jeux.defense;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

import java.util.List;

/**
 * « Le Village du QG » (logique pure), la nuit : la Mairie au milieu de la place (le cœur du QG sous la lanterne du
 * toit, le marchand ; un clocher avec sa cloche, son horloge et son drapeau), la Forge au nord, la Maison du guérisseur
 * à l'est et la Grange à l'ouest, toutes en murs blancs à colombages de chêne noir sous de grands toits. Autour : des
 * champs, des chaumières, des lampadaires ; les monstres sortent de huit grottes à la lisière d'arbres morts.
 */
final class DessinVillage {

    static final int SOL = Atelier.SOL;
    static final PlanDefense.Boite LIMITE = new PlanDefense.Boite(-42, SOL - 8, -42, 42, SOL + 26, 42);

    static final Atelier.Style STYLE = new Atelier.Style("spruce_planks", "dark_oak_planks", "calcite",
            "smooth_quartz", "cobblestone", "stripped_dark_oak_log[axis=y]", "spruce_planks", "oak_planks",
            "birch_planks", "stripped_spruce_log[axis=y]", "spruce_planks", "spruce_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]",
            "dirt_path", "coarse_dirt", Etats.lanterne("lantern", true), "oak_planks", "dark_oak_log", "dark_oak_log",
            true, "spruce_slab", "spruce_trapdoor");

    private static final List<String> PLANTES = List.of("short_grass", "short_grass", "fern", "short_grass",
            "poppy", "azure_bluet", "oxeye_daisy", "short_grass", "dandelion");

    private DessinVillage() {
    }

    static PlanDefense dessiner(long graine) {
        Atelier a = new Atelier(graine ^ 0x71A6EL, STYLE);
        a.solPlat(LIMITE.x1() - 2, LIMITE.z1() - 2, LIMITE.x2() + 2, LIMITE.z2() + 2, (x, z) -> {
            double h = a.b.hasard(x, 3, z);
            double r = a.b.fractal(x, z, 11, 2);
            return Math.abs(x) <= 12 && Math.abs(z) <= 12 ? (h < 0.5 ? "cobblestone" : h < 0.8 ? "andesite" : "gravel")
                    : r < 0.28 ? "podzol" : "grass_block";
        }, "dirt");
        a.collines(LIMITE, 30, 0.55, "grass_block", "stone", "dirt");

        int mairie = a.salle("la Mairie", 0, Boutique.Bonus.AUCUN, -7, -7, 7, 7, 8);
        int forge = a.salle("la Forge", 750, Boutique.Bonus.ARMURERIE, -6, -19, 6, -9, 5);
        int soin = a.salle("la Maison du guérisseur", 750, Boutique.Bonus.INFIRMERIE, 9, -5, 19, 5, 5);
        int grange = a.salle("la Grange", 500, Boutique.Bonus.RESERVE, -21, -6, -9, 6, 6);
        a.porte(forge, mairie, -1, -8, 'x');
        a.porte(soin, mairie, 8, -1, 'z');
        a.porte(grange, mairie, -8, -1, 'z');

        a.entree(mairie, "la Grand-Porte", "south", -1, 0, 36);
        a.entree(mairie, "la Fenêtre de la Place", "south", 4, 26, 36);
        a.entree(forge, "la Porte de la Forge", "north", -1, 0, -36);
        a.entree(forge, "la Fenêtre de la Forge", "west", -15, -30, -36);
        a.entree(soin, "la Porte du Guérisseur", "east", -1, 36, 0);
        a.entree(soin, "la Fenêtre du Guérisseur", "north", 14, 20, -36);
        a.entree(grange, "la Porte de la Grange", "west", -1, -36, 0);
        a.entree(grange, "le Trou de la Grange", "south", -16, -24, 36);
        for (Atelier.Ouverture o : List.copyOf(a.ouvertures)) {
            Atelier.Antre an = a.antre((int) Math.floor(o.apparition().x()), (int) Math.floor(o.apparition().z()),
                    DessinQG.dehors(o), "mossy_cobblestone", "cobblestone", "black_concrete", "podzol");
            lisiere(a, an);
        }

        PlanDefense.Bloc coeur = a.coeur(0, 0, SOL + 9);
        interieur(a, mairie, forge, soin, grange);
        a.toitDeuxPans(mairie, "dark_oak_stairs", "dark_oak_planks", "calcite", false);
        a.toitDeuxPans(forge, "spruce_stairs", "spruce_planks", "calcite", false);
        a.toitDeuxPans(soin, "spruce_stairs", "spruce_planks", "calcite", false);
        a.toitDeuxPans(grange, "dark_oak_stairs", "dark_oak_planks", "red_terracotta", false);
        // la lanterne du toit de la Mairie : le faisceau du cœur passe au travers
        for (int y = SOL + 10; y <= SOL + 30; y++) {
            if (!a.m.vide(0, y, 0)) {
                a.m.poser(0, y, 0, "glass");
            }
        }
        for (int s = 0; s < a.salles.size(); s++) {
            a.fenetres(s, "glass_pane", 4);
        }
        // la cheminée de la Forge
        for (int y = SOL + 1; y <= SOL + 13; y++) {
            a.m.poser(-5, y, -18, "bricks");
        }
        a.m.poser(-5, SOL + 14, -18, Etats.feuDeCamp(true, "north"));
        clocher(a);
        village(a);
        a.murInvisible(LIMITE, SOL + 26);

        List<PlanArene.Point> app = Atelier.cercle(0.5, 0.5, 3.6, 3.6);
        a.boutique(-6, 5, SOL + 6, 0.5, 0.5);
        a.enseignes.add(new PlanDefense.Enseigne(0.5, SOL + 7.0, 8.6, 0f,
                "<gold><b>Mairie du QG</b></gold>", 2.6f));
        return a.plan(CarteDefense.VILLAGE, coeur, new PlanArene.Point(-5.5, SOL + 1, 5.5, -135f, 0f), app,
                new PlanArene.Point(6.5, SOL + 7, -6.5, Atelier.yawVers(6.5, -6.5, 0.5, 0.5), 32f),
                new PlanArene.Point(0.5, SOL + 1, -4.5, 0f, 0f), 18000, LIMITE);
    }

    /**
     * Le clocher de la Mairie, sur le toit : une tour blanche à colombages, une horloge au sud, la cloche sous un toit
     * en pointe, un drapeau jaune au sommet.
     */
    private static void clocher(Atelier a) {
        var m = a.m;
        for (int x = 4; x <= 6; x++) {
            for (int z = -1; z <= 1; z++) {
                boolean coin = (x == 4 || x == 6) && (z == -1 || z == 1);
                for (int y = SOL + 10; y <= SOL + 19; y++) {
                    m.poser(x, y, z, coin ? "stripped_dark_oak_log[axis=y]" : y == SOL + 14 ? "dark_oak_log[axis=x]"
                            : "calcite");
                }
                // le beffroi : les coins seulement, la cloche au milieu
                for (int y = SOL + 20; y <= SOL + 21; y++) {
                    if (coin) {
                        m.poser(x, y, z, "stripped_dark_oak_log[axis=y]");
                    } else {
                        m.effacer(x, y, z);
                    }
                }
                m.poser(x, SOL + 22, z, "dark_oak_planks");
            }
        }
        m.poser(5, SOL + 21, 0, "bell[attachment=ceiling,facing=south,powered=false]");
        // le toit en pointe
        for (int x = 3; x <= 7; x++) {
            for (int z = -2; z <= 2; z++) {
                if (x == 3 || x == 7 || z == -2 || z == 2) {
                    String face = x == 3 ? "east" : x == 7 ? "west" : z == -2 ? "south" : "north";
                    m.poser(x, SOL + 22, z, Etats.escalier("dark_oak_stairs", face, false));
                }
            }
        }
        m.poser(5, SOL + 23, 0, "dark_oak_planks");
        m.poser(5, SOL + 24, 0, "dark_oak_fence");
        m.poser(5, SOL + 25, 0, Etats.banniere("yellow", 8));
        // l'horloge, au sud
        for (int x = 4; x <= 6; x++) {
            for (int y = SOL + 16; y <= SOL + 18; y++) {
                m.poser(x, y, 1, x == 5 && y == SOL + 17 ? "black_concrete" : "white_concrete");
            }
        }
        a.enseignes.add(new PlanDefense.Enseigne(5.5, SOL + 16.35, 2.06, 0f, "<black><b>XII</b></black>", 1.1f));
    }

    /**
     * La lisière d'une grotte : des arbres morts de part et d'autre (troncs noirs, branches nues) et deux
     * citrouilles-lanternes sur des piquets.
     */
    private static void lisiere(Atelier a, Atelier.Antre an) {
        var m = a.m;
        for (int[] t : new int[][]{{-8, 1, 6}, {8, 2, 5}, {-6, 5, 4}, {7, 5, 5}}) {
            int[] p = an.a(t[0], t[1]);
            if (a.chemin(p[0], p[1])) {
                continue;
            }
            int y0 = a.dessus(p[0], p[1]);
            for (int k = 1; k <= t[2]; k++) {
                m.poser(p[0], y0 + k, p[1], "dark_oak_log[axis=y]");
            }
            int[] b1 = an.a(t[0] + (t[0] < 0 ? -1 : 1), t[1]);
            m.poser(b1[0], y0 + t[2] - 1, b1[1], Atelier.couche("dark_oak_log", an.leLongDesX() ? 'x' : 'z'));
            m.poser(b1[0], y0 + t[2], b1[1], "dark_oak_fence");
            int[] b2 = an.a(t[0], t[1] + 1);
            m.poser(b2[0], y0 + t[2] - 2, b2[1], "dark_oak_fence");
            m.poser(p[0], y0 + t[2] + 1, p[1], "dark_oak_fence");
        }
        for (int i : new int[]{-6, 6}) {
            int[] p = an.a(i, -2);
            if (a.chemin(p[0], p[1]) || !m.vide(p[0], SOL + 1, p[1])) {
                continue;
            }
            m.poser(p[0], SOL + 1, p[1], "spruce_fence");
            m.poser(p[0], SOL + 2, p[1], "jack_o_lantern[facing=" + an.face() + "]");
        }
    }

    private static void interieur(Atelier a, int mairie, int forge, int soin, int grange) {
        var m = a.m;
        // la Mairie : un grand tapis, des bancs, le comptoir du marchand (coin sud-ouest), des bannières jaunes
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) >= 2 && m.vide(x, SOL + 1, z)) {
                    m.poser(x, SOL + 1, z, Math.max(Math.abs(x), Math.abs(z)) == 3 ? "yellow_carpet" : "red_carpet");
                }
            }
        }
        for (int i = -7; i <= -3; i++) {
            m.poser(i, SOL + 1, 3, Etats.escalier("spruce_stairs", "north", true));
            m.poser(-3, SOL + 1, -i, Etats.escalier("spruce_stairs", "east", true));
        }
        m.effacer(-3, SOL + 1, 3);
        m.poser(-3, SOL + 1, 3, "barrel[facing=up,open=false]");
        m.effacer(-5, SOL + 1, 3);
        m.poser(-7, SOL + 1, 7, "barrel[facing=up,open=false]");
        m.poser(-7, SOL + 2, 7, Etats.lanterne("lantern", false));
        a.contreMur(mairie, 3, (x, z, r) -> r % 2 == 0 ? "bookshelf" : "barrel[facing=up,open=false]");
        // des îlots pour s'abriter : des caisses au nord-ouest, une table au nord-est
        a.caisses(-5, -5, "barrel[facing=up,open=false]", "spruce_planks", "hay_block[axis=y]", "spruce_planks");
        a.table(3, -5, "spruce_slab", "spruce_stairs");
        for (int[] p : new int[][]{{-4, -7, 0}, {4, -7, 0}, {7, 4, 2}, {7, -4, 2}}) {
            String face = p[2] == 0 ? "south" : "west";
            if (m.vide(p[0], SOL + 4, p[1])) {
                m.poser(p[0], SOL + 4, p[1], Etats.banniereMurale("yellow", face));
            }
        }
        // la Forge
        a.contreMur(forge, 2, (x, z, r) -> switch (r % 5) {
            case 0 -> "anvil[facing=east]";
            case 1 -> "smithing_table";
            case 2 -> "grindstone[face=floor,facing=east]";
            case 3 -> "blast_furnace[facing=" + a.versLInterieur(forge, x, z) + ",lit=true]";
            default -> "barrel[facing=up,open=false]";
        });
        // la Maison du guérisseur
        Atelier.Chantier cs = a.salles.get(soin);
        for (int z = cs.z1 + 1; z <= cs.z2 - 1; z += 3) {
            if (Math.abs(z) <= 2) {
                continue;
            }
            m.poser(cs.x2, SOL + 1, z, "light_blue_bed[facing=east,occupied=false,part=head]");
            m.poser(cs.x2 - 1, SOL + 1, z, "light_blue_bed[facing=east,occupied=false,part=foot]");
        }
        m.poser(cs.x1 + 3, SOL + 1, cs.z1, "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=false]");
        m.poser(cs.x1 + 5, SOL + 1, cs.z1, "water_cauldron[level=3]");
        m.poser(cs.x1 + 3, SOL + 1, cs.z2, "potted_red_tulip");
        m.poser(cs.x1 + 5, SOL + 1, cs.z2, "flowering_azalea");
        cs.coin = new PlanArene.Point(cs.x1 + 4.5, SOL + 1, 0.5, 0f, 0f);
        // la Grange
        a.contreMur(grange, 2, (x, z, r) -> switch (r % 3) {
            case 0 -> "hay_block[axis=y]";
            case 1 -> "hay_block[axis=x]";
            default -> "barrel[facing=up,open=false]";
        });
        a.caisses(-13, -5, "hay_block[axis=y]", "spruce_planks", "barrel[facing=up,open=false]", "hay_block[axis=x]");
        DessinQG.ravitaillement(a, grange, -19, 4);
    }

    /** Le village autour : chaumières (décor), champs, puits, lampadaires, arbres, fleurs. */
    private static void village(Atelier a) {
        var m = a.m;
        var b = a.b;
        // le puits, sur la place devant la Mairie
        int[][] chaumieres = {{-28, -14}, {28, -18}, {-30, 18}, {14, 24}, {-12, 26}, {27, 12}, {-24, -28}, {12, -27}};
        for (int[] c : chaumieres) {
            if (libreLarge(a, c[0], c[1], 4)) {
                chaumiere(a, c[0], c[1]);
            }
        }
        // les champs
        for (int[] c : new int[][]{{-30, 28}, {30, 28}, {-32, -24}, {32, -26}}) {
            for (int x = c[0] - 3; x <= c[0] + 3; x++) {
                for (int z = c[1] - 2; z <= c[1] + 2; z++) {
                    if (a.reserve(x, z) || !m.vide(x, SOL + 1, z)) {
                        continue;
                    }
                    if (z == c[1]) {
                        m.poser(x, SOL, z, "water");
                        continue;
                    }
                    m.poser(x, SOL, z, "farmland[moisture=7]");
                    m.poser(x, SOL + 1, z, b.hasard(x, 2, z) < 0.5 ? "wheat[age=7]" : "carrots[age=7]");
                }
            }
        }
        // les lampadaires
        for (int[] p : new int[][]{{-11, 10}, {11, 10}, {-11, -11}, {11, -11}, {4, -22}, {-4, -22}, {22, 8},
                {22, -8}, {-24, 9}, {-24, -9}, {-4, 20}, {4, 20}, {18, 20}, {-18, 20}}) {
            if (a.libre(p[0], p[1], 0)) {
                a.lampadaire(p[0], SOL, p[1], 3, "spruce_fence", "lantern");
            }
        }
        a.habillerCollines(0.04, 3, (x, y, z, r) -> {
            if (r < 0.5) {
                a.chene(x, y, z, 4 + (int) (r * 6), "oak_log", "oak_leaves");
            } else {
                a.chene(x, y, z, 5 + (int) (r * 3), "birch_log", "birch_leaves");
            }
        }, (x, y, z, r) -> a.rocher(x, y, z, 1.2 + r, "cobblestone", "mossy_cobblestone", "andesite"));
        for (int x = LIMITE.x1() + 2; x <= LIMITE.x2() - 2; x++) {
            for (int z = LIMITE.z1() + 2; z <= LIMITE.z2() - 2; z++) {
                double r = b.hasard(x, 91, z);
                double d = Math.max(Math.abs(x), Math.abs(z));
                if (d > 20 && r < 0.012 && a.libre(x, z, 3)) {
                    if (b.hasard(z, 5, x) < 0.5) {
                        a.chene(x, SOL, z, 4 + (int) (b.hasard(x, 6, z) * 3), "oak_log", "oak_leaves");
                    } else {
                        a.chene(x, SOL, z, 5 + (int) (b.hasard(x, 6, z) * 2), "birch_log", "birch_leaves");
                    }
                    a.occuper(x, z, 3);
                } else if (d > 16 && r > 0.994 && a.libre(x, z, 1)) {
                    m.poser(x, SOL + 1, z, "oak_leaves[distance=1,persistent=true,waterlogged=false]");
                    a.occuper(x, z, 1);
                }
            }
        }
        for (int x = LIMITE.x1(); x <= LIMITE.x2(); x++) {
            for (int z = LIMITE.z1(); z <= LIMITE.z2(); z++) {
                if (!a.reserve(x, z) && m.est(x, SOL, z, "grass_block") && m.vide(x, SOL + 1, z)
                        && b.hasard(x, SOL + 11, z) < 0.25) {
                    m.poser(x, SOL + 1, z, PLANTES.get((int) (b.hasard(z, 3, x) * PLANTES.size())));
                }
            }
        }
    }

    private static boolean libreLarge(Atelier a, int x, int z, int r) {
        return a.libre(x, z, r);
    }

    /** Une chaumière (décor, fermée) : murs blancs à colombages, toit de paille, fenêtres éclairées. */
    private static void chaumiere(Atelier a, int cx, int cz) {
        var m = a.m;
        for (int x = cx - 3; x <= cx + 3; x++) {
            for (int z = cz - 3; z <= cz + 3; z++) {
                boolean mur = Math.abs(x - cx) == 3 || Math.abs(z - cz) == 3;
                boolean coin = Math.abs(x - cx) == 3 && Math.abs(z - cz) == 3;
                m.poser(x, SOL, z, "cobblestone");
                for (int y = SOL + 1; y <= SOL + 4; y++) {
                    if (mur) {
                        m.poser(x, y, z, coin ? "stripped_dark_oak_log[axis=y]" : y == SOL + 1 ? "cobblestone"
                                : (y == SOL + 2 && ((x + z) & 1) == 0) ? "glass_pane" : y == SOL + 3 ? "dark_oak_log[axis=" + (Math.abs(x - cx) == 3 ? "z" : "x") + "]" : "calcite");
                    } else {
                        m.poser(x, y, z, y == SOL + 1 ? "spruce_planks" : "glowstone");
                    }
                }
            }
        }
        // le toit de paille, en pyramide
        for (int k = 0; k <= 4; k++) {
            for (int x = cx - 4 + k; x <= cx + 4 - k; x++) {
                for (int z = cz - 4 + k; z <= cz + 4 - k; z++) {
                    if (Math.max(Math.abs(x - cx), Math.abs(z - cz)) == 4 - k) {
                        m.poser(x, SOL + 5 + k, z, "hay_block[axis=y]");
                    }
                }
            }
        }
        m.poser(cx, SOL + 1, cz + 3, Etats.porte("spruce_door", "south", false, false, false));
        m.poser(cx, SOL + 2, cz + 3, Etats.porte("spruce_door", "south", true, false, false));
        m.poser(cx + 1, SOL + 3, cz + 4, Etats.torcheMurale("wall_torch", "south"));
        a.occuper(cx, cz, 5);
    }
}
