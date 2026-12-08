package fr.leqg.minijeux.jeux.defense;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

import java.util.ArrayList;
import java.util.List;

/**
 * « La Base enneigée » (logique pure) : une base du QG au fond d'une vallée de montagne, en plein jour, sous la neige.
 * Le Poste de commandement (le cœur du QG, le marchand), l'Arsenal au sud, l'Infirmerie à l'est et le grand Hangar à
 * l'ouest. Autour : des sapins chargés de neige, des blocs de glace, des tentes, une antenne ; les monstres
 * descendent par huit vieilles galeries de mine creusées dans la montagne.
 */
final class DessinBase {

    static final int SOL = Atelier.SOL;
    static final PlanDefense.Boite LIMITE = new PlanDefense.Boite(-42, SOL - 8, -42, 42, SOL + 26, 42);

    static final Atelier.Style STYLE = new Atelier.Style("smooth_stone", "polished_andesite", "light_gray_concrete",
            "white_concrete", "polished_deepslate", "stripped_spruce_log[axis=y]", "spruce_planks", "spruce_planks",
            "stripped_spruce_wood[axis=y]", "deepslate_tiles", "iron_block", "iron_bars", "gravel", "coarse_dirt",
            Etats.lanterne("lantern", true));

    private DessinBase() {
    }

    static PlanDefense dessiner(long graine) {
        Atelier a = new Atelier(graine ^ 0xB45EL, STYLE);
        a.solPlat(LIMITE.x1() - 2, LIMITE.z1() - 2, LIMITE.x2() + 2, LIMITE.z2() + 2, (x, z) -> {
            double h = a.b.hasard(x, 3, z);
            double r = a.b.fractal(x, z, 10, 2);
            return r < 0.25 ? (h < 0.5 ? "packed_ice" : "snow_block") : h < 0.06 ? "stone" : "snow_block";
        }, "dirt");
        a.collines(LIMITE, 34, 1.35, "snow_block", "stone", "snow_block");

        int poste = a.salle("le Poste de commandement", 0, Boutique.Bonus.AUCUN, -8, -6, 8, 6, 5);
        int arsenal = a.salle("l'Arsenal", 750, Boutique.Bonus.ARMURERIE, -6, 8, 6, 18, 5);
        int inf = a.salle("l'Infirmerie", 750, Boutique.Bonus.INFIRMERIE, 10, -6, 20, 6, 5);
        int hangar = a.salle("le Hangar", 500, Boutique.Bonus.AUCUN, -22, -8, -10, 8, 6);
        a.porte(arsenal, poste, -1, 7, 'x');
        a.porte(inf, poste, 9, -1, 'z');
        a.porte(hangar, poste, -9, -1, 'z');

        a.entree(poste, "la Porte du Nord", "north", -1, 0, -36);
        a.entree(poste, "la Fenêtre du Poste", "north", 5, 16, -36);
        a.entree(arsenal, "la Porte de l'Arsenal", "south", -1, 0, 36);
        a.entree(arsenal, "la Fenêtre de l'Arsenal", "east", 13, 30, 36);
        a.entree(inf, "la Porte de l'Infirmerie", "east", -1, 36, 0);
        a.entree(hangar, "la Porte du Hangar", "west", -1, -36, 0);
        a.entree(hangar, "le Volet nord du Hangar", "north", -17, -24, -36);
        a.entree(hangar, "le Volet sud du Hangar", "south", -17, -24, 36);
        for (Atelier.Ouverture o : List.copyOf(a.ouvertures)) {
            a.antre((int) Math.floor(o.apparition().x()), (int) Math.floor(o.apparition().z()), DessinQG.dehors(o),
                    "stone", "andesite", "black_concrete");
            // la galerie de mine : un cadre de bois sous l'arche
            mine(a, o);
        }

        PlanDefense.Bloc coeur = a.coeur(0, 0, SOL + 6);
        interieur(a, poste, arsenal, inf, hangar);
        for (int s = 0; s < a.salles.size(); s++) {
            a.fenetres(s, "light_blue_stained_glass_pane", 4);
        }
        a.toitDeuxPans(hangar, "spruce_stairs", "spruce_planks", "light_gray_concrete", true);
        a.toitDeuxPans(inf, "spruce_stairs", "spruce_planks", "white_concrete", true);
        a.toitDeuxPans(arsenal, "spruce_stairs", "spruce_planks", "light_gray_concrete", true);
        // le toit plat du Poste : de la neige, la verrière, l'antenne
        Atelier.Chantier cp = a.salles.get(poste);
        for (int x = cp.x1 - 1; x <= cp.x2 + 1; x++) {
            for (int z = cp.z1 - 1; z <= cp.z2 + 1; z++) {
                if (a.m.vide(x, SOL + 7, z) && !a.m.est(x, SOL + 6, z, "glass") && a.b.hasard(x, 8, z) < 0.8) {
                    a.m.poser(x, SOL + 7, z, "snow[layers=1]");
                }
            }
        }
        for (int y = SOL + 7; y <= SOL + 18; y++) {
            a.m.poser(6, y, 4, y == SOL + 18 ? "lightning_rod[facing=up,powered=false,waterlogged=false]" : "iron_bars");
        }
        a.m.poser(6, SOL + 12, 4, "redstone_lamp[lit=true]");
        dehors(a);
        a.murInvisible(LIMITE, SOL + 26);

        List<PlanArene.Point> app = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            double ang = Math.PI * 2 * i / 8 + Math.PI / 8;
            double x = Math.round(Math.sin(ang) * 3.6) + 0.5;
            double z = Math.round(Math.cos(ang) * 3.0) + 0.5;
            app.add(new PlanArene.Point(x, SOL + 1, z, Atelier.yaw((int) Math.signum(x), (int) Math.signum(z)), 0f));
        }
        a.enseignes.add(new PlanDefense.Enseigne(0.5, SOL + 6.4, -7.6, 180f,
                "<aqua><b>BASE DU QG</b></aqua>", 1.8f));
        return a.plan(CarteDefense.BASE, coeur, new PlanArene.Point(6.5, SOL + 1, -4.5, 45f, 0f), app,
                new PlanArene.Point(0.5, SOL + 24, 26.5, 180f, 42f), new PlanArene.Point(-4.5, SOL + 1, 0.5, -90f, 0f),
                7000, LIMITE);
    }

    /** Les poutres d'une galerie de mine sous l'arche d'où sortent les monstres. */
    private static void mine(Atelier a, Atelier.Ouverture o) {
        String face = DessinQG.dehors(o);
        int dx = Etats.dx(face);
        int dz = Etats.dz(face);
        int bx = (int) Math.floor(o.apparition().x()) + dx * 2;
        int bz = (int) Math.floor(o.apparition().z()) + dz * 2;
        boolean leLongDesX = dz != 0;
        for (int i : new int[]{-2, 2}) {
            int px = leLongDesX ? bx + i : bx;
            int pz = leLongDesX ? bz : bz + i;
            for (int y = SOL + 1; y <= SOL + 4; y++) {
                a.m.poser(px, y, pz, "stripped_spruce_log[axis=y]");
            }
        }
        for (int i = -2; i <= 2; i++) {
            int px = leLongDesX ? bx + i : bx;
            int pz = leLongDesX ? bz : bz + i;
            a.m.poser(px, SOL + 5, pz, "stripped_spruce_log[axis=" + (leLongDesX ? "x" : "z") + "]");
        }
        a.m.poser(bx, SOL + 4, bz, Etats.lanterne("lantern", true));
    }

    private static void interieur(Atelier a, int poste, int arsenal, int inf, int hangar) {
        var m = a.m;
        // le Poste : la table des cartes, des écrans (lampes), le comptoir du marchand (coin nord-est)
        for (int x = 3; x <= 8; x++) {
            m.poser(x, SOL + 1, -2, Etats.escalier("spruce_stairs", "north", true));
        }
        m.effacer(5, SOL + 1, -2);
        m.poser(8, SOL + 1, -6, "barrel[facing=up,open=false]");
        m.poser(8, SOL + 2, -6, Etats.lanterne("lantern", false));
        m.poser(3, SOL + 1, -2, "barrel[facing=up,open=false]");
        a.contreMur(poste, 2, (x, z, r) -> switch (r % 4) {
            case 0 -> "cartography_table";
            case 1 -> "lectern[facing=" + a.versLInterieur(poste, x, z) + ",has_book=true,powered=false]";
            case 2 -> "redstone_lamp[lit=true]";
            default -> "loom[facing=" + a.versLInterieur(poste, x, z) + "]";
        });
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) >= 2 && m.vide(x, SOL + 1, z)) {
                    m.poser(x, SOL + 1, z, "light_blue_carpet");
                }
            }
        }
        // l'Arsenal : râteliers, enclumes, caisses de munitions (tonneaux), cibles
        a.contreMur(arsenal, 2, (x, z, r) -> switch (r % 5) {
            case 0 -> "anvil[facing=north]";
            case 1 -> "target[power=0]";
            case 2 -> "barrel[facing=up,open=false]";
            case 3 -> "smithing_table";
            default -> "iron_block";
        });
        // l'Infirmerie
        Atelier.Chantier ci = a.salles.get(inf);
        for (int x = ci.x1 + 2; x <= ci.x2 - 1; x += 3) {
            m.poser(x, SOL + 1, ci.z1, "white_bed[facing=north,occupied=false,part=head]");
            m.poser(x, SOL + 1, ci.z1 + 1, "white_bed[facing=north,occupied=false,part=foot]");
        }
        m.poser(ci.x2, SOL + 1, ci.z2, "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=true]");
        m.poser(ci.x2 - 2, SOL + 1, ci.z2, "water_cauldron[level=3]");
        ci.coin = new PlanArene.Point(ci.x1 + 5.5, SOL + 1, 3.5, 0f, 0f);
        for (int x = ci.x1 + 3; x <= ci.x1 + 7; x++) {
            for (int z = 2; z <= 5; z++) {
                if (m.vide(x, SOL + 1, z)) {
                    m.poser(x, SOL + 1, z, "white_carpet");
                }
            }
        }
        // le Hangar : une motoneige (décor), des caisses
        a.contreMur(hangar, 2, (x, z, r) -> switch (r % 3) {
            case 0 -> "barrel[facing=up,open=false]";
            case 1 -> "spruce_planks";
            default -> "chest[facing=" + a.versLInterieur(hangar, x, z) + ",type=single,waterlogged=false]";
        });
        Atelier.Chantier ch = a.salles.get(hangar);
        int mx = ch.x1 + 3;
        int mz = ch.z1 + 3;
        m.poser(mx, SOL + 1, mz, "red_concrete");
        m.poser(mx + 1, SOL + 1, mz, "red_concrete");
        m.poser(mx + 2, SOL + 1, mz, Etats.escalier("red_nether_brick_stairs", "west", false));
        m.poser(mx, SOL + 2, mz, Etats.dalle("polished_blackstone_slab", "bottom"));
    }

    /** Dehors : sapins enneigés, rochers de glace, tentes, lampadaires. */
    private static void dehors(Atelier a) {
        var m = a.m;
        var b = a.b;
        for (int[] t : new int[][]{{24, -22}, {-30, -18}, {26, 24}, {-12, 28}}) {
            if (a.libre(t[0], t[1], 3)) {
                tente(a, t[0], t[1]);
            }
        }
        for (int[] p : new int[][]{{-11, -9}, {11, -9}, {-8, 21}, {8, 21}, {23, -8}, {23, 8}, {-25, -11},
                {-25, 11}, {12, 12}}) {
            if (a.libre(p[0], p[1], 0)) {
                a.lampadaire(p[0], SOL, p[1], 3, "spruce_fence", "lantern");
            }
        }
        for (int x = LIMITE.x1() + 2; x <= LIMITE.x2() - 2; x++) {
            for (int z = LIMITE.z1() + 2; z <= LIMITE.z2() - 2; z++) {
                double r = b.hasard(x, 91, z);
                double d = Math.max(Math.abs(x), Math.abs(z));
                if (d > 20 && r < 0.016 && a.libre(x, z, 3)) {
                    a.sapin(x, SOL, z, 6 + (int) (b.hasard(x, 6, z) * 4), true);
                    a.occuper(x, z, 3);
                } else if (d > 16 && r > 0.994 && a.libre(x, z, 2)) {
                    a.rocher(x, SOL, z, 1.3 + b.hasard(x, 4, z), "packed_ice", "snow_block", "stone", "blue_ice");
                    a.occuper(x, z, 2);
                }
            }
        }
        for (int x = LIMITE.x1(); x <= LIMITE.x2(); x++) {
            for (int z = LIMITE.z1(); z <= LIMITE.z2(); z++) {
                if (!a.reserve(x, z) && m.est(x, SOL, z, "snow_block") && m.vide(x, SOL + 1, z)
                        && b.hasard(x, SOL + 11, z) < 0.03) {
                    m.poser(x, SOL + 1, z, b.hasard(z, 3, x) < 0.5 ? "sweet_berry_bush[age=1]" : "dead_bush");
                }
            }
        }
    }

    /** Une tente militaire (décor fermé) : toile verte, piquets. */
    private static void tente(Atelier a, int cx, int cz) {
        var m = a.m;
        for (int k = 0; k <= 2; k++) {
            for (int z = cz - 3; z <= cz + 3; z++) {
                m.poser(cx - 2 + k, SOL + 1 + k, z, "green_wool");
                m.poser(cx + 2 - k, SOL + 1 + k, z, "green_wool");
            }
        }
        for (int z = cz - 3; z <= cz + 3; z++) {
            m.poser(cx, SOL + 3, z, "green_wool");
            for (int y = SOL + 1; y <= SOL + 2; y++) {
                m.poser(cx - 1, y, z, "green_wool");
                m.poser(cx, y, z, "green_wool");
                m.poser(cx + 1, y, z, "green_wool");
            }
            if (m.vide(cx, SOL + 4, z)) {
                m.poser(cx, SOL + 4, z, "snow[layers=1]");
            }
        }
        m.effacer(cx, SOL + 1, cz + 3);
        m.effacer(cx, SOL + 2, cz + 3);
        a.occuper(cx, cz, 4);
    }
}
