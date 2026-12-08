package fr.leqg.minijeux.jeux.defense;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

import java.util.List;

/**
 * « Le QG assiégé » (logique pure) : le QG, un petit fort de pierre au milieu d'une plaine, au coucher du soleil. Le
 * Hall (haut de plafond, sous une grande verrière, le cœur du QG au milieu, le marchand dans son comptoir) ; derrière
 * des portes à acheter, l'Armurerie à l'est, l'Infirmerie au sud et la Réserve à l'ouest, sous des toits d'ardoise ;
 * une tour à chaque coin, un portail à herse au nord. Les monstres sortent de huit cryptes creusées dans les tertres au
 * bord de la plaine et suivent leurs chemins de terre jusqu'aux barricades.
 */
final class DessinQG {

    static final int SOL = Atelier.SOL;
    static final PlanDefense.Boite LIMITE = new PlanDefense.Boite(-42, SOL - 8, -42, 42, SOL + 26, 42);

    static final Atelier.Style STYLE = new Atelier.Style("polished_andesite", "polished_deepslate", "stone_bricks",
            "cracked_stone_bricks", "cobbled_deepslate", "polished_deepslate", "spruce_planks", "oak_planks",
            "spruce_planks", "deepslate_bricks", "dark_oak_planks", "iron_bars", "coarse_dirt", "dirt_path",
            Etats.lanterne("lantern", true), "stone_bricks", "dark_oak_log", "deepslate_tiles", false, "spruce_slab",
            "spruce_trapdoor");

    private static final List<String> PLANTES = List.of("short_grass", "short_grass", "short_grass", "fern",
            "dead_bush", "poppy", "dandelion", "short_grass", "cornflower");

    private DessinQG() {
    }

    static PlanDefense dessiner(long graine) {
        Atelier a = new Atelier(graine ^ 0x5E6E0L, STYLE);
        a.solPlat(LIMITE.x1() - 2, LIMITE.z1() - 2, LIMITE.x2() + 2, LIMITE.z2() + 2, (x, z) -> {
            double r = a.b.fractal(x, z, 9, 2);
            double h = a.b.hasard(x, 3, z);
            return r < 0.32 ? (h < 0.5 ? "coarse_dirt" : "podzol") : r > 0.7 && h < 0.3 ? "moss_block" : "grass_block";
        }, "dirt");
        a.collines(LIMITE, 30, 0.75, "grass_block", "stone", "dirt");

        int hall = a.salle("le Hall", 0, Boutique.Bonus.AUCUN, -8, -8, 8, 8, 8);
        int arm = a.salle("l'Armurerie", 750, Boutique.Bonus.ARMURERIE, 10, -6, 20, 6, 5);
        int inf = a.salle("l'Infirmerie", 750, Boutique.Bonus.INFIRMERIE, -6, 10, 6, 20, 5);
        int res = a.salle("la Réserve", 500, Boutique.Bonus.RESERVE, -20, 4, -10, 14, 5);
        a.porte(arm, hall, 9, -1, 'z');
        a.porte(inf, hall, -1, 9, 'x');
        a.porte(res, hall, -9, 5, 'z');

        a.entree(hall, "la Porte du Nord", "north", -1, 0, -36);
        a.entree(hall, "la Fenêtre de l'Ouest", "west", -2, -36, -1);
        a.entree(arm, "la Brèche de l'Est", "east", -1, 36, 0);
        a.entree(arm, "la Fenêtre de l'Armurerie", "north", 15, 15, -36);
        a.entree(inf, "la Porte du Sud", "south", -1, 0, 36);
        a.entree(inf, "la Fenêtre de l'Infirmerie", "east", 15, 36, 15);
        a.entree(res, "la Fenêtre de la Réserve", "west", 9, -36, 9);
        a.entree(res, "la Porte de la Réserve", "south", -16, -16, 36);
        for (Atelier.Ouverture o : List.copyOf(a.ouvertures)) {
            Atelier.Antre an = a.antre((int) Math.floor(o.apparition().x()), (int) Math.floor(o.apparition().z()),
                    dehors(o), "mossy_stone_bricks", "cracked_stone_bricks", "black_concrete", "moss_block");
            crypte(a, an);
        }

        // le Hall sous sa verrière, les créneaux ; les ailes sous des toits d'ardoise
        a.verriere(hall, "glass");
        PlanDefense.Bloc coeur = a.coeur(0, 0, SOL + 9);
        interieur(a, hall, arm, inf, res);
        a.creneaux(hall, "stone_bricks");
        for (int s = 1; s < a.salles.size(); s++) {
            a.toitDeuxPans(s, "deepslate_tile_stairs", "deepslate_tile_slab", "stone_bricks", false, true);
        }
        for (int s = 0; s < a.salles.size(); s++) {
            a.fenetres(s, "glass_pane", 4);
        }
        tours(a);
        portail(a);
        nature(a);
        a.murInvisible(LIMITE, SOL + 26);

        List<PlanArene.Point> app = Atelier.cercle(0.5, 0.5, 3.6, 3.6);
        a.boutique(6, 6, SOL + 6, 0.5, 0.5);
        return a.plan(CarteDefense.QG, coeur, new PlanArene.Point(6.5, SOL + 1, 6.5, 135f, 0f), app,
                new PlanArene.Point(-7.5, SOL + 7, 7.5, Atelier.yawVers(-7.5, 7.5, 0.5, 0.5), 32f),
                new PlanArene.Point(0.5, SOL + 1, -4.5, 0f, 0f), 12600, LIMITE);
    }

    /** Une crypte : des crânes sur l'arche, une croix de pierre sur le tertre, des pierres tombales devant. */
    private static void crypte(Atelier a, Atelier.Antre an) {
        var m = a.m;
        for (int i : new int[]{-3, 3}) {
            int[] p = an.a(i, 0);
            m.poser(p[0], SOL + 7, p[1], "skeleton_skull[rotation=" + rotation(an.face()) + "]");
        }
        int[] c = an.a(0, 3);
        int y = a.dessus(c[0], c[1]);
        for (int k = 1; k <= 3; k++) {
            m.poser(c[0], y + k, c[1], "mossy_cobblestone_wall");
        }
        int[] g = an.a(-1, 3);
        int[] d = an.a(1, 3);
        m.poser(g[0], y + 2, g[1], "mossy_cobblestone_wall");
        m.poser(d[0], y + 2, d[1], "mossy_cobblestone_wall");
        for (int i : new int[]{-6, 6}) {
            int[] t = an.a(i, -1);
            if (m.vide(t[0], SOL + 1, t[1]) && !a.chemin(t[0], t[1])) {
                m.poser(t[0], SOL + 1, t[1], "mossy_cobblestone_wall");
                m.poser(t[0], SOL + 2, t[1], "skeleton_skull[rotation=" + rotation(an.face()) + "]");
            }
        }
    }

    /** La rotation (0 à 15) d'une tête posée au sol, tournée vers {@code face}. */
    static int rotation(String face) {
        return switch (face) {
            case "south" -> 0;
            case "west" -> 4;
            case "north" -> 8;
            default -> 12;
        };
    }

    /**
     * Le portail du nord : deux grosses piles de pierre de part et d'autre de la Porte du Nord, une arche haute, une
     * herse relevée (des barreaux au-dessus du passage), un fronton d'ardoise avec la grande enseigne « QG ».
     */
    private static void portail(Atelier a) {
        var m = a.m;
        for (int[] pile : new int[][]{{-4, -3}, {2, 3}}) {
            for (int x = pile[0]; x <= pile[1]; x++) {
                for (int z = -12; z <= -10; z++) {
                    for (int y = SOL; y <= SOL + 10; y++) {
                        m.poser(x, y, z, y == SOL + 1 ? "cobbled_deepslate" : a.b.hasard(x, y, z) < 0.2
                                ? "cracked_stone_bricks" : "stone_bricks");
                    }
                }
            }
        }
        // l'arche et le fronton
        for (int x = -5; x <= 4; x++) {
            for (int z = -12; z <= -10; z++) {
                for (int y = SOL + 7; y <= SOL + 13; y++) {
                    boolean passage = x >= -2 && x <= 1;
                    if (passage && y < SOL + 7) {
                        continue;
                    }
                    if (y >= SOL + 10 && (x == -5 || x == 4) && y == SOL + 13) {
                        continue;
                    }
                    m.poser(x, y, z, y >= SOL + 10 ? (z == -12 ? "deepslate_tiles" : "deepslate_bricks")
                            : "stone_bricks");
                }
            }
            m.poser(x, SOL + 14, -11, ((x & 1) == 0) ? "deepslate_tile_wall" : "deepslate_tile_slab[type=bottom,waterlogged=false]");
        }
        for (int x : new int[]{-5, 4}) {
            m.poser(x, SOL + 10, -13, "sea_lantern");
            m.poser(x, SOL + 13, -13, "sea_lantern");
        }
        // la herse relevée
        for (int x = -2; x <= 1; x++) {
            for (int y = SOL + 5; y <= SOL + 6; y++) {
                m.poser(x, y, -11, "iron_bars");
            }
        }
        // des bannières bleues sur les piles
        for (int x : new int[]{-4, 3}) {
            m.poser(x, SOL + 8, -13, Etats.banniereMurale("blue", "north"));
        }
        a.enseignes.add(new PlanDefense.Enseigne(0.0, SOL + 10.6, -12.56, 180f,
                "<gradient:#ffd166:#ef476f><b>QG</b></gradient>", 11f));
    }

    /** Le côté d'où viennent les monstres d'une entrée (vers l'extérieur de la carte, depuis leur antre). */
    static String dehors(Atelier.Ouverture o) {
        double x = o.apparition().x();
        double z = o.apparition().z();
        return Math.abs(x) >= Math.abs(z) ? (x > 0 ? "east" : "west") : (z > 0 ? "south" : "north");
    }

    private static void interieur(Atelier a, int hall, int arm, int inf, int res) {
        var m = a.m;
        // le Hall : un tapis rouge des portes au cœur ; plus de piliers (on voit le cœur et le marchand de partout),
        // des îlots où s'abriter : des caisses au nord-ouest, une table au nord-est, un râtelier au sud-ouest
        for (int z = -8; z <= 8; z++) {
            if (Math.abs(z) > 2) {
                m.poser(0, SOL + 1, z, "red_carpet");
            }
        }
        for (int x = -8; x <= 8; x++) {
            if (Math.abs(x) > 2) {
                m.poser(x, SOL + 1, 0, "red_carpet");
            }
        }
        a.caisses(-6, -6, "barrel[facing=up,open=false]", "spruce_planks", "barrel[facing=up,open=false]",
                "stripped_spruce_wood");
        a.table(4, -6, "spruce_slab", "spruce_stairs");
        a.ratelier(-7, 2, "stripped_dark_oak_wood");
        // le comptoir du marchand (coin sud-est)
        for (int i = 3; i <= 8; i++) {
            m.poser(i, SOL + 1, 4, Etats.escalier("dark_oak_stairs", "south", true));
            m.poser(4, SOL + 1, i, Etats.escalier("dark_oak_stairs", "east", true));
        }
        m.effacer(4, SOL + 1, 4);
        m.poser(4, SOL + 1, 4, "barrel[facing=up,open=false]");
        m.effacer(4, SOL + 1, 6);
        m.poser(8, SOL + 1, 8, "barrel[facing=up,open=false]");
        m.poser(8, SOL + 2, 8, Etats.lanterne("lantern", false));
        m.poser(7, SOL + 1, 8, "chest[facing=north,type=single,waterlogged=false]");
        // l'entrée du comptoir (on y passe depuis le tapis)
        m.effacer(6, SOL + 1, 4);
        // les murs du Hall : bibliothèques et bannières bleues
        a.contreMur(hall, 3, (x, z, r) -> r % 3 == 0 ? "bookshelf" : null);
        for (int[] p : new int[][]{{-3, -8, 0}, {3, -8, 0}, {-8, -4, 1}, {-8, 4, 1}, {8, -4, 2}, {-3, 8, 3}, {3, 8, 3}}) {
            String face = switch (p[2]) {
                case 0 -> "south";
                case 1 -> "east";
                case 2 -> "west";
                default -> "north";
            };
            if (m.vide(p[0], SOL + 4, p[1])) {
                m.poser(p[0], SOL + 4, p[1], Etats.banniereMurale("blue", face));
            }
        }
        // l'Armurerie : enclumes, meules, tables de forge, tonneaux, râteliers
        a.contreMur(arm, 2, (x, z, r) -> switch (r % 6) {
            case 0 -> "anvil[facing=north]";
            case 1 -> "grindstone[face=floor,facing=north]";
            case 2 -> "smithing_table";
            case 3 -> "barrel[facing=up,open=false]";
            case 4 -> "blast_furnace[facing=" + a.versLInterieur(arm, x, z) + ",lit=false]";
            default -> "iron_block";
        });
        // l'Infirmerie : des lits blancs, des alambics, un chaudron
        Atelier.Chantier ci = a.salles.get(inf);
        for (int x = ci.x1 + 1; x <= ci.x2 - 1; x += 3) {
            if (Math.abs(x) <= 2) {
                continue;
            }
            m.poser(x, SOL + 1, ci.z2, "white_bed[facing=north,occupied=false,part=head]");
            m.poser(x, SOL + 1, ci.z2 - 1, "white_bed[facing=north,occupied=false,part=foot]");
        }
        m.poser(ci.x1, SOL + 1, ci.z1 + 2, "brewing_stand[has_bottle_0=true,has_bottle_1=false,has_bottle_2=true]");
        m.poser(ci.x2, SOL + 1, ci.z1 + 2, "water_cauldron[level=3]");
        m.poser(ci.x1, SOL + 1, ci.z1 + 5, "brewing_stand[has_bottle_0=false,has_bottle_1=true,has_bottle_2=false]");
        for (int x = ci.x1 + 1; x <= ci.x2 - 1; x++) {
            for (int z = ci.z1 + 3; z <= ci.z1 + 6; z++) {
                if (m.vide(x, SOL + 1, z)) {
                    m.poser(x, SOL + 1, z, "white_carpet");
                }
            }
        }
        ci.coin = new PlanArene.Point(0.5, SOL + 1, ci.z1 + 5.0, 0f, 0f);
        // l'Armurerie : un râtelier au milieu
        a.ratelier(13, 4, "stripped_dark_oak_wood");
        // la Réserve : tonneaux, bottes de foin, caisses ; au milieu, la caisse du ravitaillement
        a.contreMur(res, 2, (x, z, r) -> switch (r % 4) {
            case 0 -> "barrel[facing=up,open=false]";
            case 1 -> "hay_block[axis=y]";
            case 2 -> "spruce_planks";
            default -> "composter[level=0]";
        });
        a.caisses(-19, 13, "hay_block[axis=y]", "spruce_planks", "barrel[facing=up,open=false]", "hay_block[axis=y]");
        ravitaillement(a, res, -19, 5);
    }

    /**
     * La caisse du ravitaillement d'une Réserve (le bonus de la salle) : un coffre sur un tapis, le point « coin » de
     * la salle (on y fait clic droit à chaque répit).
     */
    static void ravitaillement(Atelier a, int salle, int x, int z) {
        a.m.poser(x, Atelier.SOL + 1, z, "chest[facing=north,type=single,waterlogged=false]");
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && a.m.vide(x + dx, Atelier.SOL + 1, z + dz)) {
                    a.m.poser(x + dx, Atelier.SOL + 1, z + dz, "yellow_carpet");
                }
            }
        }
        a.salles.get(salle).coin = new PlanArene.Point(x + 0.5, Atelier.SOL + 1, z + 0.5, 0f, 0f);
    }

    /** Une tour carrée à chaque coin du fort, des créneaux et un drapeau bleu. */
    private static void tours(Atelier a) {
        var m = a.m;
        for (int[] t : new int[][]{{-11, -11}, {11, -11}, {11, 11}, {-11, 18}}) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    boolean mur = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    for (int y = SOL; y <= SOL + 12; y++) {
                        if (mur || y == SOL || y == SOL + 12) {
                            m.poser(t[0] + dx, y, t[1] + dz, mur && a.b.hasard(t[0] + dx, y, t[1] + dz) < 0.2
                                    ? "cracked_stone_bricks" : "stone_bricks");
                        }
                    }
                    if (mur && ((dx + dz) & 1) == 0) {
                        m.poser(t[0] + dx, SOL + 13, t[1] + dz, "stone_bricks");
                    }
                }
            }
            m.poser(t[0], SOL + 13, t[1], "dark_oak_fence");
            m.poser(t[0], SOL + 14, t[1], "dark_oak_fence");
            m.poser(t[0], SOL + 15, t[1], "dark_oak_fence");
            m.poser(t[0], SOL + 16, t[1], Etats.banniere("blue", 8));
            for (int y = SOL + 4; y <= SOL + 9; y += 5) {
                m.poser(t[0], y, t[1] - 2, "glass_pane");
                m.poser(t[0] - 2, y, t[1], "glass_pane");
                m.poser(t[0] + 2, y, t[1], "glass_pane");
            }
            a.reserver(t[0] - 3, t[1] - 3, t[0] + 3, t[1] + 3);
        }
    }

    private static void nature(Atelier a) {
        var m = a.m;
        var b = a.b;
        // des chênes et des rochers sur les pentes des collines
        a.habillerCollines(0.035, 3, (x, y, z, r) -> {
            if (r < 0.6) {
                a.chene(x, y, z, 4 + (int) (r * 5), "oak_log", "oak_leaves");
            } else {
                a.chene(x, y, z, 5 + (int) (r * 3), "dark_oak_log", "dark_oak_leaves");
            }
        }, (x, y, z, r) -> a.rocher(x, y, z, 1.3 + r, "andesite", "cobblestone", "mossy_cobblestone", "stone"));
        // des arbres et des rochers loin des chemins ; des herbes et des fleurs partout ailleurs
        for (int x = LIMITE.x1() + 2; x <= LIMITE.x2() - 2; x++) {
            for (int z = LIMITE.z1() + 2; z <= LIMITE.z2() - 2; z++) {
                double r = b.hasard(x, 91, z);
                double d = Math.max(Math.abs(x), Math.abs(z));
                if (d > 24 && r < 0.010 && a.libre(x, z, 3)) {
                    if (b.hasard(z, 5, x) < 0.55) {
                        a.chene(x, SOL, z, 4 + (int) (b.hasard(x, 6, z) * 3), "oak_log", "oak_leaves");
                    } else {
                        a.chene(x, SOL, z, 5 + (int) (b.hasard(x, 6, z) * 3), "dark_oak_log", "dark_oak_leaves");
                    }
                    a.occuper(x, z, 3);
                } else if (d > 16 && r > 0.995 && a.libre(x, z, 2)) {
                    a.rocher(x, SOL, z, 1.4 + b.hasard(x, 4, z), "andesite", "cobblestone", "mossy_cobblestone", "stone");
                    a.occuper(x, z, 2);
                } else if (d > 16 && r > 0.988 && r <= 0.995 && a.libre(x, z, 1)) {
                    tombe(a, x, z);
                    a.occuper(x, z, 1);
                }
            }
        }
        for (int x = LIMITE.x1(); x <= LIMITE.x2(); x++) {
            for (int z = LIMITE.z1(); z <= LIMITE.z2(); z++) {
                if (!a.reserve(x, z) && m.est(x, SOL, z, "grass_block") && m.vide(x, SOL + 1, z)
                        && b.hasard(x, SOL + 11, z) < 0.22) {
                    m.poser(x, SOL + 1, z, PLANTES.get((int) (b.hasard(z, 3, x) * PLANTES.size())));
                }
            }
        }
        // des lanternes sur poteaux le long des murs du fort
        for (int[] p : new int[][]{{-12, -4}, {-12, 3}, {4, -12}, {-4, -12}, {23, -9}, {23, 9}, {-9, 23}, {9, 23},
                {-23, 1}, {-23, 17}}) {
            if (a.libre(p[0], p[1], 0)) {
                a.lampadaire(p[0], SOL, p[1], 2, "dark_oak_fence", "lantern");
            }
        }
        // et des feux de camp du siège, éteints, au loin
        for (int[] p : new int[][]{{-28, -24}, {27, -26}, {28, 28}, {-28, 26}}) {
            if (a.libre(p[0], p[1], 1)) {
                m.poser(p[0], SOL + 1, p[1], Etats.feuDeCamp(true, "north"));
                m.poser(p[0] + 1, SOL + 1, p[1], "spruce_log[axis=z]");
                m.poser(p[0] - 1, SOL + 1, p[1], "spruce_log[axis=z]");
                a.occuper(p[0], p[1], 2);
            }
        }
    }

    /** Une vieille tombe : une dalle de pierre moussue et une croix de muret. */
    private static void tombe(Atelier a, int x, int z) {
        a.m.poser(x, SOL + 1, z, "mossy_cobblestone_wall");
        a.m.poser(x, SOL + 2, z, "mossy_cobblestone_wall");
        a.m.poser(x, SOL, z + 1, "coarse_dirt");
    }
}
