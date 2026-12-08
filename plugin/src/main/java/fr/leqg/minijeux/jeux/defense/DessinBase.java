package fr.leqg.minijeux.jeux.defense;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

import java.util.List;

/**
 * « La Base enneigée » (logique pure) : une base du QG au fond d'une vallée de montagne, en plein jour, sous la neige.
 * Le Poste de commandement (le cœur du QG, le marchand, des casiers et des écrans), l'Arsenal au sud, l'Infirmerie à
 * l'est et le grand Hangar à l'ouest : des panneaux blancs sur un socle sombre, une bande grise, des grilles
 * d'aération. Autour : une antenne radar, des projecteurs, des sacs de sable, des sapins chargés de neige, des tentes ;
 * les monstres descendent par huit vieilles galeries de mine (rails et wagonnets) creusées dans la montagne.
 */
final class DessinBase {

    static final int SOL = Atelier.SOL;
    static final PlanDefense.Boite LIMITE = new PlanDefense.Boite(-42, SOL - 8, -42, 42, SOL + 26, 42);

    static final Atelier.Style STYLE = new Atelier.Style("smooth_stone", "gray_concrete", "white_concrete",
            "white_concrete", "polished_deepslate", "light_gray_concrete", "spruce_planks", "spruce_planks",
            "stripped_spruce_wood[axis=y]", "deepslate_tiles", "iron_block", "iron_bars", "gravel", "coarse_dirt",
            Etats.lanterne("lantern", true), "polished_andesite", "stripped_spruce_log", "light_gray_concrete", false,
            "spruce_slab", "iron_trapdoor");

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

        int poste = a.salle("le Poste de commandement", 0, Boutique.Bonus.AUCUN, -8, -6, 8, 6, 7);
        int arsenal = a.salle("l'Arsenal", 750, Boutique.Bonus.ARMURERIE, -6, 8, 6, 18, 5);
        int inf = a.salle("l'Infirmerie", 750, Boutique.Bonus.INFIRMERIE, 10, -6, 20, 6, 5);
        int hangar = a.salle("le Hangar", 500, Boutique.Bonus.RESERVE, -22, -8, -10, 8, 6);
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
            Atelier.Antre an = a.antre((int) Math.floor(o.apparition().x()), (int) Math.floor(o.apparition().z()),
                    DessinQG.dehors(o), "stone", "andesite", "black_concrete", "snow_block");
            // la galerie de mine : des étais de bois, des rails, un wagonnet
            mine(a, an);
        }

        PlanDefense.Bloc coeur = a.coeur(0, 0, SOL + 8);
        interieur(a, poste, arsenal, inf, hangar);
        for (int s = 0; s < a.salles.size(); s++) {
            a.fenetres(s, "light_blue_stained_glass_pane", 4);
        }
        ecrans(a);
        for (int s = 0; s < a.salles.size(); s++) {
            aerations(a, s);
        }
        a.toitDeuxPans(hangar, "spruce_stairs", "spruce_planks", "light_gray_concrete", true);
        a.toitDeuxPans(inf, "spruce_stairs", "spruce_planks", "white_concrete", true);
        a.toitDeuxPans(arsenal, "spruce_stairs", "spruce_planks", "light_gray_concrete", true);
        // le toit plat du Poste : de la neige, la verrière, l'antenne
        Atelier.Chantier cp = a.salles.get(poste);
        for (int x = cp.x1 - 1; x <= cp.x2 + 1; x++) {
            for (int z = cp.z1 - 1; z <= cp.z2 + 1; z++) {
                if (a.m.vide(x, SOL + 9, z) && !a.m.est(x, SOL + 8, z, "glass") && a.b.hasard(x, 8, z) < 0.8) {
                    a.m.poser(x, SOL + 9, z, "snow[layers=1]");
                }
            }
        }
        radar(a, 6, 4);
        dehors(a);
        a.murInvisible(LIMITE, SOL + 26);

        List<PlanArene.Point> app = Atelier.cercle(0.5, 0.5, 3.6, 3.0);
        a.boutique(6, 5, SOL + 6, 0.5, 0.5);
        // la grande enseigne, sur un bandeau bleu entre deux projecteurs, au-dessus des entrées du nord
        for (int x = -4; x <= 5; x++) {
            for (int y = SOL + 5; y <= SOL + 7; y++) {
                a.m.poser(x, y, -7, x == -4 || x == 5 ? "sea_lantern" : "blue_concrete");
            }
        }
        a.enseignes.add(new PlanDefense.Enseigne(0.5, SOL + 5.45, -7.06, 180f,
                "<#bff4ff><b>BASE DU QG</b></#bff4ff>", 4.2f));
        return a.plan(CarteDefense.BASE, coeur, new PlanArene.Point(6.5, SOL + 1, 5.5, 180f, 0f), app,
                new PlanArene.Point(-7.5, SOL + 6, -5.5, Atelier.yawVers(-7.5, -5.5, 0.5, 0.5), 30f),
                new PlanArene.Point(-4.5, SOL + 1, 0.5, -90f, 0f), 7000, LIMITE);
    }

    /**
     * Une galerie de mine sous l'arche : un cadre d'étais à l'entrée et au fond, des rails jusqu'au fond, un wagonnet
     * (posé par la partie) ; personne ne passe dedans (les monstres naissent devant l'arche).
     */
    private static void mine(Atelier a, Atelier.Antre an) {
        var m = a.m;
        String axe = an.leLongDesX() ? "x" : "z";
        for (int d : new int[]{0, 2}) {
            for (int i : new int[]{-2, 2}) {
                int[] p = an.a(i, d);
                for (int y = SOL + 1; y <= SOL + 4; y++) {
                    m.poser(p[0], y, p[1], "stripped_spruce_log[axis=y]");
                }
            }
            for (int i = -2; i <= 2; i++) {
                int[] p = an.a(i, d);
                m.poser(p[0], SOL + 5, p[1], "stripped_spruce_log[axis=" + axe + "]");
            }
        }
        int[] l = an.a(0, 0);
        m.poser(l[0], SOL + 4, l[1], Etats.lanterne("lantern", true));
        String forme = an.leLongDesX() ? "north_south" : "east_west";
        for (int d = 0; d <= 2; d++) {
            int[] p = an.a(0, d);
            m.poser(p[0], SOL + 1, p[1], "rail[shape=" + forme + ",waterlogged=false]");
        }
        int[] w = an.a(0, 1);
        a.wagonnets.add(new PlanArene.Point(w[0] + 0.5, SOL + 1, w[1] + 0.5, Atelier.yaw(an.dx(), an.dz()), 0f));
        // un tas de minerai devant, sur le côté
        int[] t = an.a(-4, -3);
        if (!a.chemin(t[0], t[1]) && m.vide(t[0], SOL + 1, t[1])) {
            m.poser(t[0], SOL + 1, t[1], "iron_ore");
            int[] t2 = an.a(-5, -3);
            if (!a.chemin(t2[0], t2[1]) && m.vide(t2[0], SOL + 1, t2[1])) {
                m.poser(t2[0], SOL + 1, t2[1], "coal_ore");
            }
        }
    }

    /** L'antenne radar sur le toit plat du Poste : un mât, une parabole, un feu rouge au sommet. */
    private static void radar(Atelier a, int x, int z) {
        var m = a.m;
        for (int y = SOL + 9; y <= SOL + 15; y++) {
            m.poser(x, y, z, "iron_bars");
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                m.poser(x + dx, SOL + 16, z + dz, dx == 0 && dz == 0 ? "redstone_lamp[lit=true]" : "smooth_quartz");
            }
        }
        for (String f : new String[]{"north", "south", "east", "west"}) {
            m.poser(x + 2 * Etats.dx(f), SOL + 16, z + 2 * Etats.dz(f), Etats.trappe("iron_trapdoor", f, false, true));
        }
        m.poser(x, SOL + 17, z, "lightning_rod[facing=up,powered=false,waterlogged=false]");
    }

    /** Les écrans du Poste : des dalles noires (verre teinté) sous une bande de lumière, sur le mur du nord. */
    private static void ecrans(Atelier a) {
        var m = a.m;
        for (int x = -7; x <= -3; x++) {
            m.poser(x, SOL + 3, -7, "black_stained_glass");
            m.poser(x, SOL + 4, -7, x == -5 ? "cyan_stained_glass" : "black_stained_glass");
            m.poser(x, SOL + 5, -7, "sea_lantern");
        }
    }

    /** Des grilles d'aération (trappes de fer) sur les murs extérieurs d'une salle, loin des entrées. */
    private static void aerations(Atelier a, int salle) {
        var m = a.m;
        Atelier.Chantier c = a.salles.get(salle);
        for (int x = c.x1; x <= c.x2; x++) {
            for (int z = c.z1; z <= c.z2; z++) {
                String face = null;
                int wx = x;
                int wz = z;
                if (z == c.z1) {
                    face = "north";
                    wz = z - 1;
                } else if (z == c.z2) {
                    face = "south";
                    wz = z + 1;
                } else if (x == c.x1) {
                    face = "west";
                    wx = x - 1;
                } else if (x == c.x2) {
                    face = "east";
                    wx = x + 1;
                }
                if (face == null || Math.floorMod(wx * 7 + wz * 3, 6) != 0) {
                    continue;
                }
                int ox = wx + Etats.dx(face);
                int oz = wz + Etats.dz(face);
                if (a.presDUnPassage(wx, wz, 3) || a.chemin(ox, oz) || !m.vide(ox, SOL + 2, oz)
                        || a.chezUneAutre(salle, ox, SOL + 2, oz) || !m.est(wx, SOL + 2, wz, "white_concrete")) {
                    continue;
                }
                m.poser(ox, SOL + 2, oz, Etats.trappe("iron_trapdoor", face, false, true));
            }
        }
    }

    private static void interieur(Atelier a, int poste, int arsenal, int inf, int hangar) {
        var m = a.m;
        // le Poste : la table des cartes, des écrans, des casiers, le comptoir du marchand (coin sud-est, loin des
        // entrées du nord)
        for (int x = 3; x <= 8; x++) {
            m.poser(x, SOL + 1, 3, Etats.escalier("spruce_stairs", "south", true));
        }
        m.effacer(5, SOL + 1, 3);
        m.poser(8, SOL + 1, 6, "barrel[facing=up,open=false]");
        m.poser(8, SOL + 2, 6, Etats.lanterne("lantern", false));
        m.poser(3, SOL + 1, 3, "barrel[facing=up,open=false]");
        for (int z = 3; z <= 4; z++) {
            for (int y = SOL + 1; y <= SOL + 2; y++) {
                m.poser(-6, y, z, "light_gray_shulker_box[facing=east]");
            }
        }
        a.caisses(-6, -4, "green_shulker_box[facing=up]", "spruce_planks", "barrel[facing=up,open=false]",
                "stripped_spruce_wood[axis=y]");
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
        DessinQG.ravitaillement(a, hangar, -20, 5);
    }

    /** Dehors : sapins enneigés, rochers de glace, tentes, lampadaires. */
    private static void dehors(Atelier a) {
        var m = a.m;
        var b = a.b;
        a.habillerCollines(0.05, 3, (x, y, z, r) -> a.sapin(x, y, z, 6 + (int) (r * 5), true),
                (x, y, z, r) -> a.rocher(x, y, z, 1.2 + r, "stone", "andesite", "packed_ice", "snow_block"));
        // des projecteurs sur des mâts, tournés vers les montagnes
        for (int[] p : new int[][]{{14, -11}, {-26, -12}, {-14, 22}, {14, 21}, {24, 10}}) {
            if (a.libre(p[0], p[1], 1)) {
                for (int y = SOL + 1; y <= SOL + 5; y++) {
                    m.poser(p[0], y, p[1], "iron_bars");
                }
                m.poser(p[0], SOL + 6, p[1], "redstone_lamp[lit=true]");
                m.poser(p[0], SOL + 7, p[1], "smooth_stone_slab[type=bottom,waterlogged=false]");
                a.occuper(p[0], p[1], 1);
            }
        }
        // des murets de sacs de sable
        for (int[] p : new int[][]{{-6, -15, 1}, {6, -16, 1}, {17, 13, 0}, {-15, 14, 1}, {16, -14, 0}, {-30, 4, 0}}) {
            for (int k = -2; k <= 2; k++) {
                int x = p[0] + (p[2] == 1 ? k : 0);
                int z = p[1] + (p[2] == 1 ? 0 : k);
                if (a.libre(x, z, 0) && m.vide(x, SOL + 1, z)) {
                    m.poser(x, SOL + 1, z, Math.abs(k) == 2 ? "smooth_sandstone_slab[type=bottom,waterlogged=false]"
                            : "smooth_sandstone");
                }
            }
        }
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
