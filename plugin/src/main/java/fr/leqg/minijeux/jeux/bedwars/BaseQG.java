package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Repere;
import fr.leqg.minijeux.monde.Toile;

import java.util.List;
import java.util.SplittableRandom;

/**
 * La base d'une équipe sur la carte « QG » (logique pure) : une île ronde et sa cour ({@link Cour} : le lit au centre,
 * à découvert, l'apparition, la forge, le marchand et l'intendant), et derrière, le petit QG de l'équipe, maison à
 * colombages aux murs de sa couleur, au grand pignon tourné vers le centre, un cerisier et un mât radio. Dessinée dans
 * le repère de la base : {@code u} vers la droite, {@code v} vers le centre de la carte.
 */
final class BaseQG {

    static final double RAYON_ILE = Cour.RAYON_ILE;
    /** Le bout de l'allée, vers le centre (v) : c'est de là qu'on part en pont vers le QG du centre. */
    static final int ALLEE_BOUT = Cour.ALLEE_BOUT;
    /** La façade de la maison (v) : derrière la cour. */
    static final int FACADE_V = Cour.DECOR_V;
    /** Le fond de la maison (v). */
    static final int FOND_V = FACADE_V - 5;
    /** La cheminée, sur le faîte (v de son milieu). */
    static final int CHEMINEE_V = FOND_V + 1;

    /** Les matériaux de la cour du QG. */
    static final Cour.Style STYLE = new Cour.Style(Cour::paveQG, "polished_andesite", "polished_andesite", "spruce",
            "white_wool", "barrel[facing=up]", "enchanting_table");

    private BaseQG() {
    }

    static CarteQG.Base dessiner(Repere r, Equipe e, long graine, List<Terrain.Zone> zones) {
        Toile t = r.toile();
        SplittableRandom rnd = new SplittableRandom(graine);
        String coul = e.teinte();
        String beton = coul + "_concrete";
        String verre = coul + "_stained_glass";

        // l'île
        Ile ile = new Ile(r.ox(), r.oz(), RAYON_ILE, graine);
        ile.dessiner(t, r.oy(), 10, Ile.Style.PRAIRIE, rnd.nextLong());
        CarteQG.Base base = Cour.dessiner(r, e, ile, STYLE, rnd, zones);

        maison(r, e, beton, verre);
        // mâts à bannières de l'équipe, à l'avant, et lampadaires le long de l'allée
        for (int s : new int[]{-1, 1}) {
            for (int y = 1; y <= 4; y++) {
                r.poser(7 * s, y, Cour.COUR_AVANT + 1, "dark_oak_fence");
            }
            r.poser(7 * s, 5, Cour.COUR_AVANT + 1, coul + "_banner[rotation={banniere}]");
            CarteQG.lampadaire(r, 3 * s, Cour.COUR_AVANT + 3, 2, "dark_oak");
        }
        mat(r, 8, FOND_V + 2, coul);
        CarteQG.cerisier(t, r.x(-9, FOND_V + 2), r.oy(), r.z(-9, FOND_V + 2), rnd.nextLong(), 2.4);
        ile.herbes(t, r.oy(), rnd.nextLong(), 0.35);
        return base;
    }

    /**
     * Le QG de l'équipe, derrière la cour : murs u = -5 à 5, v = {@link #FOND_V} (fond) à {@link #FACADE_V} (façade,
     * une porte au milieu) ; toit à deux pans de -6 à 6, débordant d'un bloc devant et derrière. Le lit n'y est plus :
     * il est dans la cour, à découvert.
     */
    private static void maison(Repere r, Equipe e, String beton, String verre) {
        final int fa = FACADE_V;
        final int fo = FOND_V;
        String poutreU = "stripped_dark_oak_log[axis={axeU}]";
        String poutreV = "stripped_dark_oak_log[axis={axeV}]";
        String poteau = "stripped_dark_oak_log[axis=y]";
        // plancher
        r.remplir(-5, 0, fo, 5, 0, fa, "dark_oak_planks");
        // murs
        for (int u = -5; u <= 5; u++) {
            for (int v = fo; v <= fa; v++) {
                boolean facade = v == fa;
                boolean fond = v == fo;
                boolean cote = Math.abs(u) == 5;
                if (!facade && !fond && !cote) {
                    continue;
                }
                boolean coin = (facade || fond) && cote;
                boolean poteauFacade = (facade || fond) && Math.abs(u) == 2;
                for (int y = 1; y <= 4; y++) {
                    String b;
                    if (coin || poteauFacade) {
                        b = poteau;
                    } else if (y == 4) {
                        b = cote ? poutreV : poutreU;
                    } else if (y == 1) {
                        b = "stone_bricks";
                    } else {
                        boolean fenetre = cote ? (v == fo + 2 || v == fo + 3) : Math.abs(u) == 3 || Math.abs(u) == 4;
                        b = fenetre ? verre : beton;
                    }
                    r.poser(u, y, v, b);
                }
            }
        }
        // la porte d'entrée, au milieu de la façade, sous un linteau
        r.poser(0, 1, fa, "dark_oak_door[facing={arriere},half=lower,hinge=left,open=false]");
        r.poser(0, 2, fa, "dark_oak_door[facing={arriere},half=upper,hinge=left,open=false]");
        r.poser(0, 3, fa, poutreU);
        r.poser(0, 0, fa + 1, "polished_andesite");
        // l'intérieur : lumière douce et quelques meubles (vus par les fenêtres)
        for (int s : new int[]{-1, 1}) {
            r.poser(4 * s, 1, fo + 1, "barrel[facing=up]");
            r.poser(4 * s, 2, fo + 1, "lantern");
            r.poser(3 * s, 1, fo + 1, "bookshelf");
            r.poser(4 * s, 1, fa - 1, "spruce_stairs[facing={arriere}]");
            r.poser(3 * s, 3, fa - 2, "light[level=12]");
        }
        r.poser(-3, 1, fa - 1, "note_block");
        r.poser(-3, 2, fa - 1, "lightning_rod[facing=up]"); // le poste radio du QG
        r.poser(3, 1, fa - 1, "crafting_table");
        r.poser(0, 1, fo + 1, "chiseled_bookshelf[facing={avant}]");
        for (int u = -1; u <= 1; u++) {
            for (int v = fo + 2; v <= fo + 3; v++) {
                r.poser(u, 1, v, e.teinte() + "_carpet");
            }
        }
        // le toit : deux pans d'escaliers ; le faîte (à la couleur de l'équipe) coiffé d'une dalle sombre, et le bas des
        // pans à la couleur de l'équipe (on reconnaît les bases vues du ciel)
        for (int v = fo - 1; v <= fa + 1; v++) {
            for (int u = -6; u <= 6; u++) {
                int y = 11 - Math.abs(u);
                if (u == 0) {
                    r.poser(0, 10, v, beton);
                    r.poser(0, 11, v, "dark_oak_slab[type=bottom]");
                } else if (Math.abs(u) == 6) {
                    r.poser(u, y, v, beton);
                } else {
                    r.poser(u, y, v, "dark_oak_stairs[facing=" + (u < 0 ? "{droite}" : "{gauche}") + ",half=bottom,shape=straight]");
                }
            }
        }
        // les pignons : colombages (un entrait et deux jambes de force en bois sombre), le bas mêlé de terre cuite de
        // la couleur de l'équipe, une fenêtre et ses volets
        String terre = e.teinte() + "_terracotta";
        for (int v : new int[]{fo, fa}) {
            int dehors = v == fa ? fa + 1 : fo - 1;
            for (int y = 5; y <= 9; y++) {
                for (int u = -(10 - y); u <= 10 - y; u++) {
                    String b;
                    if (y == 7) {
                        b = poutreU; // l'entrait
                    } else if (y <= 6 && Math.abs(u) == 9 - y) {
                        b = poteau; // les jambes de force, du coin du mur au bout de l'entrait
                    } else if (u == 0 && y >= 8) {
                        b = "glass";
                    } else if (y <= 6 && Math.floorMod(u * 7 + y * 3 + v, 4) == 0) {
                        b = terre;
                    } else {
                        b = beton;
                    }
                    r.poser(u, y, v, b);
                }
            }
            String face = v == fa ? "{avant}" : "{arriere}";
            for (int y = 8; y <= 9; y++) {
                r.poser(-1, y, dehors, "dark_oak_trapdoor[facing=" + face + ",half=bottom,open=true]");
                r.poser(1, y, dehors, "dark_oak_trapdoor[facing=" + face + ",half=bottom,open=true]");
            }
        }
        // les combles éclairés : les fenêtres des pignons luisent au crépuscule
        r.poser(0, 8, fa - 2, "light[level=11]");
        // bannières de l'équipe de part et d'autre de la porte (accrochées aux poteaux)
        r.poser(-2, 3, fa + 1, e.teinte() + "_wall_banner[facing={avant}]");
        r.poser(2, 3, fa + 1, e.teinte() + "_wall_banner[facing={avant}]");
        // lanternes suspendues sous l'avancée du toit
        for (int s : new int[]{-1, 1}) {
            r.poser(4 * s, 6, fa + 1, "iron_chain[axis=y]");
            r.poser(4 * s, 5, fa + 1, "lantern[hanging=true]");
        }
        // la cheminée qui fume doucement, à cheval sur le faîte, à l'arrière : un bloc de briques bas et trapu, le feu
        // au fond d'une couronne de murets (on ne marche pas dessus en passant sur le toit)
        for (int u = -1; u <= 1; u++) {
            for (int v = CHEMINEE_V - 1; v <= CHEMINEE_V + 1; v++) {
                boolean milieu = u == 0 && v == CHEMINEE_V;
                r.poser(u, 10, v, milieu ? "campfire[lit=true,signal_fire=false,facing={avant}]" : "bricks");
                r.poser(u, 11, v, milieu ? null : "brick_wall");
            }
        }
        // devant la façade, à droite : le coffre de l'équipe, un tonneau et un pot de fleurs
        r.poser(4, 1, fa + 1, "chest[facing={avant},type=single]");
        r.poser(3, 1, fa + 1, "barrel[facing=up]");
        r.poser(3, 2, fa + 1, "potted_azure_bluet");
    }

    /**
     * Le mât radio de la base : une balise à son pied (sur une plaque de fer), sous un verre de la couleur de l'équipe,
     * envoie un faisceau de sa couleur tout le long du pylône vers le ciel ; deux bras avec des feux au bout, un
     * paratonnerre en cuivre au sommet.
     */
    static void mat(Repere r, int u, int v, String teinte) {
        r.remplir(u - 1, 0, v - 1, u + 1, 0, v + 1, "iron_block");
        r.poser(u, 1, v, "beacon");
        r.poser(u, 2, v, teinte + "_stained_glass");
        for (int y = 3; y <= 14; y++) {
            r.poser(u, y, v, "iron_bars");
        }
        for (int y : new int[]{8, 12}) {
            r.poser(u - 1, y, v, "iron_bars");
            r.poser(u + 1, y, v, "iron_bars");
            r.poser(u - 2, y, v, "end_rod[facing={gauche}]");
            r.poser(u + 2, y, v, "end_rod[facing={droite}]");
        }
        r.poser(u, 15, v, "lightning_rod[facing=up]");
        r.poser(u, 16, v, "end_rod[facing=up]");
    }
}
