package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Repere;
import fr.leqg.minijeux.monde.Toile;

import java.util.List;
import java.util.SplittableRandom;

/**
 * La base d'une équipe (logique pure) : une île ronde, une cour pavée, et au fond le petit QG de l'équipe, maison à
 * colombages aux murs de sa couleur, au grand pignon tourné vers le centre ; le lit est dans une alcôve au milieu de sa
 * façade (on ne l'attaque que par devant, on le protège en bouchant l'alcôve). Devant : le point d'apparition, la forge
 * à gauche, le marchand (boutique) et l'intendant (améliorations) sous leurs auvents, deux mâts à bannières, et un mât
 * radio sur le côté. Dessinée dans le repère de la base : {@code u} vers la droite, {@code v} vers le centre de la carte.
 */
final class BaseQG {

    static final double RAYON_ILE = 12.6;
    /** Le lit : pied et tête (u, v). */
    static final int LIT_U = 0;
    static final int LIT_PIED_V = -5;
    static final int LIT_TETE_V = -6;
    /** Le point d'apparition (u, v). */
    static final int APPARITION_V = 2;
    /** La forge (u, v). */
    static final int FORGE_U = -4;
    static final int FORGE_V = -1;
    /** Le marchand et l'intendant (u, v) : de part et d'autre de la cour. */
    static final int MARCHAND_U = 6;
    static final int INTENDANT_U = -6;
    static final int ETALS_V = 3;
    /** Le bout de l'allée, vers le centre (v) : c'est de là qu'on part en pont vers le QG du centre. */
    static final int ALLEE_BOUT = 14;
    /** La cheminée, sur le faîte (v de son milieu). */
    static final int CHEMINEE_V = -8;

    private BaseQG() {
    }

    static CarteQG.Base dessiner(Repere r, Equipe e, long graine, List<Terrain.Zone> zones) {
        Toile t = r.toile();
        SplittableRandom rnd = new SplittableRandom(graine);
        String coul = e.teinte();
        String beton = coul + "_concrete";
        String verre = coul + "_stained_glass";
        String laine = coul + "_wool";

        // l'île
        Ile ile = new Ile(r.ox(), r.oz(), RAYON_ILE, graine);
        ile.dessiner(t, r.oy(), 10, Ile.Style.PRAIRIE, rnd.nextLong());

        // la cour pavée et l'allée vers l'avant
        for (int u = -8; u <= 8; u++) {
            for (int v = -4; v <= 6; v++) {
                if (Math.abs(u) == 8 && (v == -4 || v == 6)) {
                    continue; // coins arrondis
                }
                if (ile.dedans(r.x(u, v), r.z(u, v))) {
                    r.poser(u, 0, v, pave(rnd));
                }
            }
        }
        for (int v = 7; v <= ALLEE_BOUT; v++) {
            for (int u = -1; u <= 1; u++) {
                if (ile.dedans(r.x(u, v), r.z(u, v))) {
                    r.poser(u, 0, v, u == 0 ? "polished_andesite" : pave(rnd));
                }
            }
        }
        // bordure de la cour : andésite polie
        for (int u = -8; u <= 8; u++) {
            if (ile.dedans(r.x(u, 7), r.z(u, 7)) && Math.abs(u) > 1) {
                r.poser(u, 0, 7, "polished_andesite");
            }
        }

        maison(r, e, beton, verre, rnd);
        apparition(r, beton);
        forge(r);
        // la boutique aux couleurs de l'équipe ; les améliorations en rayures neutres (aucune équipe ne s'y reconnaît)
        etal(r, MARCHAND_U, 1, laine, "white_wool", "barrel[facing=up]");
        etal(r, INTENDANT_U, -1, "white_wool", "light_gray_wool", "enchanting_table");
        // mâts à bannières de l'équipe, à l'avant, et lampadaires le long de l'allée
        for (int s : new int[]{-1, 1}) {
            for (int y = 1; y <= 4; y++) {
                r.poser(7 * s, y, 8, "dark_oak_fence");
            }
            r.poser(7 * s, 5, 8, coul + "_banner[rotation={banniere}]");
            CarteQG.lampadaire(r, 3 * s, 10, 2, "dark_oak");
        }
        mat(r, 8, -5, coul);
        CarteQG.cerisier(t, r.x(-10, -5), r.oy(), r.z(-10, -5), rnd.nextLong(), 2.4);
        ile.herbes(t, r.oy(), rnd.nextLong(), 0.35);

        // zones protégées : apparition, forge, marchand, intendant
        double[] ap = r.milieu(0, 1, APPARITION_V);
        zones.add(new Terrain.Zone(ap[0], ap[2], 2.6, r.oy() + 1, r.oy() + 4));
        double[] fo = r.milieu(FORGE_U, 1, FORGE_V);
        zones.add(new Terrain.Zone(fo[0], fo[2], 1.2, r.oy() + 1, r.oy() + 3));
        double[] ma = r.milieu(MARCHAND_U, 1, ETALS_V);
        zones.add(new Terrain.Zone(ma[0], ma[2], 1.6, r.oy() + 1, r.oy() + 3));
        double[] in = r.milieu(INTENDANT_U, 1, ETALS_V);
        zones.add(new Terrain.Zone(in[0], in[2], 1.6, r.oy() + 1, r.oy() + 3));

        float face = r.lacetAvant();
        CarteQG.Point apparition = new CarteQG.Point(ap[0], ap[1], ap[2], face, 0f);
        double[] at = r.milieu(0, 9, 13);
        CarteQG.Point attente = new CarteQG.Point(at[0], at[1], at[2], face + 180f, 30f);
        CarteQG.Point forge = new CarteQG.Point(fo[0], fo[1], fo[2], 0f, 0f);
        // le marchand regarde la cour (vers la gauche), l'intendant aussi (vers la droite)
        CarteQG.Point marchand = new CarteQG.Point(ma[0], ma[1], ma[2], face - 90f, 0f);
        CarteQG.Point intendant = new CarteQG.Point(in[0], in[1], in[2], face + 90f, 0f);
        double[] c = r.milieu(0, 1, 0);
        return new CarteQG.Base(e, apparition, attente,
                new CarteQG.Bloc(r.x(LIT_U, LIT_TETE_V), r.oy() + 1, r.z(LIT_U, LIT_TETE_V)),
                new CarteQG.Bloc(r.x(LIT_U, LIT_PIED_V), r.oy() + 1, r.z(LIT_U, LIT_PIED_V)),
                forge, marchand, intendant, new CarteQG.Point(c[0], c[1], c[2], 0f, 0f), RAYON_ILE);
    }

    private static String pave(SplittableRandom rnd) {
        int n = rnd.nextInt(20);
        return n < 14 ? "stone_bricks" : n < 17 ? "mossy_stone_bricks" : n < 19 ? "cracked_stone_bricks" : "andesite";
    }

    /**
     * Le QG de l'équipe : murs u = -5 à 5, v = -9 (fond) à -4 (façade) ; toit à deux pans de -6 à 6, débordant de
     * v = -10 à -3 ; alcôve du lit au milieu de la façade.
     */
    private static void maison(Repere r, Equipe e, String beton, String verre, SplittableRandom rnd) {
        String poutreU = "stripped_dark_oak_log[axis={axeU}]";
        String poutreV = "stripped_dark_oak_log[axis={axeV}]";
        String poteau = "stripped_dark_oak_log[axis=y]";
        // plancher
        r.remplir(-5, 0, -9, 5, 0, -4, "dark_oak_planks");
        // murs
        for (int u = -5; u <= 5; u++) {
            for (int v = -9; v <= -4; v++) {
                boolean facade = v == -4;
                boolean fond = v == -9;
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
                        boolean fenetre = cote ? (v == -6 || v == -7) : Math.abs(u) == 3 || Math.abs(u) == 4;
                        b = fenetre ? verre : beton;
                    }
                    r.poser(u, y, v, b);
                }
            }
        }
        // l'alcôve du lit : ouverte sur la façade (u -1 à 1, y 1 et 2), linteau au-dessus
        for (int u = -1; u <= 1; u++) {
            r.poser(u, 1, -4, null);
            r.poser(u, 2, -4, null);
            r.poser(u, 3, -4, poutreU);
            r.poser(u, 4, -4, beton);
        }
        for (int v = -7; v <= -5; v++) {
            for (int y = 1; y <= 3; y++) {
                r.poser(-2, y, v, "dark_oak_planks");
                r.poser(2, y, v, "dark_oak_planks");
            }
        }
        for (int u = -1; u <= 1; u++) {
            for (int y = 1; y <= 3; y++) {
                r.poser(u, y, -7, y == 2 && u == 0 ? "chiseled_bookshelf[facing={avant}]" : "dark_oak_planks");
            }
            r.poser(u, 3, -5, "dark_oak_planks");
            r.poser(u, 3, -6, u == 0 ? "pearlescent_froglight" : "dark_oak_planks");
            r.poser(u, 0, -5, e.teinte() + "_concrete");
            r.poser(u, 0, -6, e.teinte() + "_concrete");
        }
        r.poser(LIT_U, 1, LIT_PIED_V, e.teinte() + "_bed[facing={arriere},part=foot,occupied=false]");
        r.poser(LIT_U, 1, LIT_TETE_V, e.teinte() + "_bed[facing={arriere},part=head,occupied=false]");
        // l'intérieur : lumière douce et quelques meubles (vus par les fenêtres)
        for (int s : new int[]{-1, 1}) {
            r.poser(4 * s, 1, -8, "barrel[facing=up]");
            r.poser(4 * s, 2, -8, "lantern");
            r.poser(3 * s, 1, -8, "bookshelf");
            r.poser(4 * s, 1, -5, "spruce_stairs[facing={arriere}]");
            r.poser(3 * s, 3, -6, "light[level=12]");
        }
        r.poser(-3, 1, -5, "note_block");
        r.poser(-3, 2, -5, "lightning_rod[facing=up]"); // le poste radio du QG
        r.poser(3, 1, -5, "crafting_table");
        // le toit : deux pans d'escaliers ; le faîte (à la couleur de l'équipe) coiffé d'une dalle sombre, et le bas des
        // pans à la couleur de l'équipe (on reconnaît les bases vues du ciel)
        for (int v = -10; v <= -3; v++) {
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
        for (int v : new int[]{-9, -4}) {
            int dehors = v == -4 ? -3 : -10;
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
            String face = v == -4 ? "{avant}" : "{arriere}";
            for (int y = 8; y <= 9; y++) {
                r.poser(-1, y, dehors, "dark_oak_trapdoor[facing=" + face + ",half=bottom,open=true]");
                r.poser(1, y, dehors, "dark_oak_trapdoor[facing=" + face + ",half=bottom,open=true]");
            }
        }
        // les combles éclairés : les fenêtres des pignons luisent au crépuscule
        r.poser(0, 8, -6, "light[level=11]");
        // bannières de l'équipe de part et d'autre de l'alcôve (accrochées aux poteaux)
        r.poser(-2, 3, -3, e.teinte() + "_wall_banner[facing={avant}]");
        r.poser(2, 3, -3, e.teinte() + "_wall_banner[facing={avant}]");
        // lanternes suspendues sous l'avancée du toit
        for (int s : new int[]{-1, 1}) {
            int y = 5 + (6 - 4) - 1;
            r.poser(4 * s, y, -3, "iron_chain[axis=y]");
            r.poser(4 * s, y - 1, -3, "lantern[hanging=true]");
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
        // à droite de l'alcôve : le coffre de l'équipe, un tonneau et un pot de fleurs
        r.poser(4, 1, -3, "chest[facing={avant},type=single]");
        r.poser(3, 1, -3, "barrel[facing=up]");
        r.poser(3, 2, -3, "potted_azure_bluet");
    }

    /** Le point d'apparition : une rose des vents à la couleur de l'équipe, lanterne marine au milieu. */
    private static void apparition(Repere r, String beton) {
        for (int du = -1; du <= 1; du++) {
            for (int dv = -1; dv <= 1; dv++) {
                String b = du == 0 && dv == 0 ? "sea_lantern" : (du == 0 || dv == 0) ? beton : "polished_andesite";
                r.poser(du, 0, APPARITION_V + dv, b);
            }
        }
        r.poser(0, 0, APPARITION_V - 2, "chiseled_stone_bricks");
        r.poser(0, 0, APPARITION_V + 2, "chiseled_stone_bricks");
        r.poser(-2, 0, APPARITION_V, "chiseled_stone_bricks");
        r.poser(2, 0, APPARITION_V, "chiseled_stone_bricks");
    }

    /** La forge : le fer et l'or tombent sur la dalle ciselée ; foyer, enclume et établi de forgeron contre le mur. */
    private static void forge(Repere r) {
        for (int du = -1; du <= 1; du++) {
            for (int dv = -1; dv <= 1; dv++) {
                r.poser(FORGE_U + du, 0, FORGE_V + dv, du == 0 && dv == 0 ? "chiseled_polished_blackstone"
                        : "polished_blackstone_bricks");
            }
        }
        r.poser(FORGE_U - 1, 1, -3, "blast_furnace[facing={avant},lit=false]");
        r.poser(FORGE_U, 1, -3, "smithing_table");
        r.poser(FORGE_U + 1, 1, -3, "anvil[facing={droite}]");
        r.poser(FORGE_U - 1, 2, -3, "iron_chain[axis=y]");
    }

    /**
     * Un étal : auvent rayé sur deux poteaux, le personnage se tient dessous (en {@code u}, v = ETALS_V), un comptoir
     * derrière lui.
     *
     * @param cote 1 à droite (marchand), -1 à gauche (intendant)
     */
    private static void etal(Repere r, int u, int cote, String rayure1, String rayure2, String comptoir) {
        int fond = u + cote;
        r.poser(fond, 1, ETALS_V - 1, "spruce_fence");
        r.poser(fond, 2, ETALS_V - 1, "spruce_fence");
        r.poser(fond, 1, ETALS_V + 1, "spruce_fence");
        r.poser(fond, 2, ETALS_V + 1, "spruce_fence");
        r.poser(fond, 1, ETALS_V, comptoir);
        for (int du = -1; du <= 1; du++) {
            for (int dv = -1; dv <= 1; dv++) {
                r.poser(u + du * cote, 3, ETALS_V + dv, (du + 1) % 2 == 0 ? rayure1 : rayure2);
            }
            r.poser(u + du * cote, 0, ETALS_V - 1, "spruce_planks");
            r.poser(u + du * cote, 0, ETALS_V, "spruce_planks");
            r.poser(u + du * cote, 0, ETALS_V + 1, "spruce_planks");
        }
        r.poser(u - cote, 2, ETALS_V - 1, "lantern[hanging=true]");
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
