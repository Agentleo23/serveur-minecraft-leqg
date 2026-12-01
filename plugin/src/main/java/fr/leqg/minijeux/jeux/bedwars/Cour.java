package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Repere;

import java.util.List;
import java.util.SplittableRandom;
import java.util.function.Function;

/**
 * La cour d'une base, la même sur toutes les cartes (logique pure, testée) : le lit AU CENTRE de la base, posé à plat
 * sur la cour, à découvert (ni murs, ni toit, ni rien autour : c'est aux joueurs de poser des blocs pour le protéger,
 * comme dans un BedWars normal) ; devant lui le point d'apparition, à gauche la forge, de part et d'autre les étals du
 * marchand (boutique) et de l'intendant (améliorations). Autour du lit, sur trois blocs, rien n'est protégé : on peut
 * l'entourer de trois couches de blocs. Dessinée dans le repère de la base : {@code u} vers la droite, {@code v} vers le
 * centre de la carte ; le décor de chaque carte (maison, caravane, tente…) se tient derrière, à partir de
 * {@link #DECOR_V}.
 */
final class Cour {

    /** Le lit : pied et tête (u, v) ; la tête vers l'arrière de la base. */
    static final int LIT_U = 0;
    static final int LIT_PIED_V = 0;
    static final int LIT_TETE_V = -1;
    /** Autour du lit, ce nombre de blocs reste libre et constructible (les couches de protection des joueurs). */
    static final int LIBRE = 3;
    /** Le point d'apparition (u, v), devant le lit. */
    static final int APPARITION_V = 5;
    /** La forge (u, v), à gauche du lit. */
    static final int FORGE_U = -5;
    static final int FORGE_V = -1;
    /** Le marchand et l'intendant (u, v) : de part et d'autre de la cour, à l'avant. */
    static final int MARCHAND_U = 7;
    static final int INTENDANT_U = -7;
    static final int ETALS_V = 4;
    /** La cour pavée : u de -9 à 9, v de -5 à 8. */
    static final int COUR_U = 9;
    static final int COUR_ARRIERE = -5;
    static final int COUR_AVANT = 8;
    /** Le décor de la carte commence derrière cette ligne (v plus petit). */
    static final int DECOR_V = -6;
    /** Le bout de l'allée, vers le centre (v) : c'est de là qu'on part en pont. */
    static final int ALLEE_BOUT = 14;
    /** Rayon de l'île d'une base. */
    static final double RAYON_ILE = 13.2;

    /** Les matériaux d'une cour. */
    record Style(Function<SplittableRandom, String> pave, String bordure, String allee, String bois, String rayure2,
                 String comptoirMarchand, String comptoirIntendant) {
    }

    private Cour() {
    }

    /**
     * Dessine la cour sur l'île déjà posée, ajoute ses zones protégées et rend la base.
     *
     * @param ile l'île de la base (la cour s'arrête à son bord)
     */
    static CarteQG.Base dessiner(Repere r, Equipe e, Ile ile, Style style, SplittableRandom rnd, List<Terrain.Zone> zones) {
        String coul = e.teinte();
        // la cour pavée, aux coins arrondis
        for (int u = -COUR_U; u <= COUR_U; u++) {
            for (int v = COUR_ARRIERE; v <= COUR_AVANT; v++) {
                if (Math.abs(u) >= COUR_U - 1 && (v <= COUR_ARRIERE + 1 || v >= COUR_AVANT - 1)
                        && Math.abs(u) + Math.min(v - COUR_ARRIERE, COUR_AVANT - v) < COUR_U + 1) {
                    continue; // coins arrondis
                }
                if (ile.dedans(r.x(u, v), r.z(u, v))) {
                    r.poser(u, 0, v, style.pave().apply(rnd));
                }
            }
        }
        // l'allée vers l'avant, jusqu'au bord de l'île
        for (int v = COUR_AVANT + 1; v <= ALLEE_BOUT + 2; v++) {
            for (int u = -1; u <= 1; u++) {
                if (ile.dedans(r.x(u, v), r.z(u, v))) {
                    r.poser(u, 0, v, u == 0 ? style.allee() : style.pave().apply(rnd));
                }
            }
        }
        for (int u = -COUR_U + 2; u <= COUR_U - 2; u++) {
            if (Math.abs(u) > 1 && ile.dedans(r.x(u, COUR_AVANT + 1), r.z(u, COUR_AVANT + 1))) {
                r.poser(u, 0, COUR_AVANT + 1, style.bordure());
            }
        }
        lit(r, e);
        apparition(r, coul + "_concrete", style.bordure());
        forge(r);
        // l'auvent du marchand rayé de la couleur de l'équipe et d'une seconde couleur (blanc si c'est la même : le
        // marchand de l'équipe Jaune du Festival)
        String rayure2 = style.rayure2().equals(coul + "_wool") ? "white_wool" : style.rayure2();
        etal(r, MARCHAND_U, 1, coul + "_wool", rayure2, style.bois(), style.comptoirMarchand());
        etal(r, INTENDANT_U, -1, "white_wool", "light_gray_wool", style.bois(), style.comptoirIntendant());

        // zones protégées : apparition, forge, marchand, intendant (jamais à moins de LIBRE blocs du lit)
        double[] ap = r.milieu(0, 1, APPARITION_V);
        zones.add(new Terrain.Zone(ap[0], ap[2], 1.6, r.oy() + 1, r.oy() + 4));
        double[] fo = r.milieu(FORGE_U, 1, FORGE_V);
        zones.add(new Terrain.Zone(fo[0], fo[2], 1.2, r.oy() + 1, r.oy() + 3));
        double[] ma = r.milieu(MARCHAND_U, 1, ETALS_V);
        zones.add(new Terrain.Zone(ma[0], ma[2], 1.6, r.oy() + 1, r.oy() + 3));
        double[] in = r.milieu(INTENDANT_U, 1, ETALS_V);
        zones.add(new Terrain.Zone(in[0], in[2], 1.6, r.oy() + 1, r.oy() + 3));

        float face = r.lacetAvant();
        CarteQG.Point apparition = new CarteQG.Point(ap[0], ap[1], ap[2], face, 0f);
        double[] at = r.milieu(0, 9, ALLEE_BOUT - 1);
        CarteQG.Point attente = new CarteQG.Point(at[0], at[1], at[2], face + 180f, 30f);
        CarteQG.Point forge = new CarteQG.Point(fo[0], fo[1], fo[2], 0f, 0f);
        // le marchand regarde la cour (vers la gauche), l'intendant aussi (vers la droite)
        CarteQG.Point marchand = new CarteQG.Point(ma[0], ma[1], ma[2], face - 90f, 0f);
        CarteQG.Point intendant = new CarteQG.Point(in[0], in[1], in[2], face + 90f, 0f);
        double[] c = r.milieu(0, 1, 0);
        return new CarteQG.Base(e, apparition, attente,
                new CarteQG.Bloc(r.x(LIT_U, LIT_TETE_V), r.oy() + 1, r.z(LIT_U, LIT_TETE_V)),
                new CarteQG.Bloc(r.x(LIT_U, LIT_PIED_V), r.oy() + 1, r.z(LIT_U, LIT_PIED_V)),
                forge, marchand, intendant, new CarteQG.Point(c[0], c[1], c[2], 0f, 0f), ile.rayon);
    }

    /**
     * Le lit, à plat au milieu de la cour : dessous, un tapis de béton de la couleur de l'équipe bordé de quartz (au
     * ras du sol : on le voit de loin, rien ne dépasse). Au-dessus et autour, rien.
     */
    private static void lit(Repere r, Equipe e) {
        for (int u = -2; u <= 2; u++) {
            for (int v = LIT_TETE_V - 2; v <= LIT_PIED_V + 2; v++) {
                boolean bord = Math.abs(u) == 2 || v == LIT_TETE_V - 2 || v == LIT_PIED_V + 2;
                if (bord && Math.abs(u) == 2 && (v == LIT_TETE_V - 2 || v == LIT_PIED_V + 2)) {
                    r.poser(u, 0, v, "chiseled_quartz_block");
                } else {
                    r.poser(u, 0, v, bord ? "smooth_quartz" : e.teinte() + "_concrete");
                }
            }
        }
        r.poser(LIT_U, 1, LIT_PIED_V, e.teinte() + "_bed[facing={arriere},part=foot,occupied=false]");
        r.poser(LIT_U, 1, LIT_TETE_V, e.teinte() + "_bed[facing={arriere},part=head,occupied=false]");
    }

    /** Le point d'apparition : une rose des vents à la couleur de l'équipe, lanterne marine au milieu. */
    private static void apparition(Repere r, String beton, String bordure) {
        for (int du = -1; du <= 1; du++) {
            for (int dv = -1; dv <= 1; dv++) {
                String b = du == 0 && dv == 0 ? "sea_lantern" : (du == 0 || dv == 0) ? beton : bordure;
                r.poser(du, 0, APPARITION_V + dv, b);
            }
        }
        r.poser(0, 0, APPARITION_V - 2, "chiseled_stone_bricks");
        r.poser(0, 0, APPARITION_V + 2, "chiseled_stone_bricks");
        r.poser(-2, 0, APPARITION_V, "chiseled_stone_bricks");
        r.poser(2, 0, APPARITION_V, "chiseled_stone_bricks");
    }

    /** La forge : le fer et l'or tombent sur la dalle ciselée ; foyer, enclume et établi de forgeron derrière. */
    private static void forge(Repere r) {
        for (int du = -1; du <= 1; du++) {
            for (int dv = -1; dv <= 1; dv++) {
                r.poser(FORGE_U + du, 0, FORGE_V + dv, du == 0 && dv == 0 ? "chiseled_polished_blackstone"
                        : "polished_blackstone_bricks");
            }
        }
        r.poser(FORGE_U - 1, 1, FORGE_V - 2, "blast_furnace[facing={avant},lit=false]");
        r.poser(FORGE_U, 1, FORGE_V - 2, "smithing_table");
        r.poser(FORGE_U + 1, 1, FORGE_V - 2, "anvil[facing={droite}]");
        r.poser(FORGE_U - 1, 2, FORGE_V - 2, "iron_chain[axis=y]");
    }

    /**
     * Un étal : auvent rayé sur deux poteaux, le personnage se tient dessous (en {@code u}, v = ETALS_V), un comptoir
     * derrière lui.
     *
     * @param cote 1 à droite (marchand), -1 à gauche (intendant)
     */
    private static void etal(Repere r, int u, int cote, String rayure1, String rayure2, String bois, String comptoir) {
        int fond = u + cote;
        r.poser(fond, 1, ETALS_V - 1, bois + "_fence");
        r.poser(fond, 2, ETALS_V - 1, bois + "_fence");
        r.poser(fond, 1, ETALS_V + 1, bois + "_fence");
        r.poser(fond, 2, ETALS_V + 1, bois + "_fence");
        r.poser(fond, 1, ETALS_V, comptoir);
        for (int du = -1; du <= 1; du++) {
            for (int dv = -1; dv <= 1; dv++) {
                r.poser(u + du * cote, 3, ETALS_V + dv, (du + 1) % 2 == 0 ? rayure1 : rayure2);
            }
            r.poser(u + du * cote, 0, ETALS_V - 1, bois + "_planks");
            r.poser(u + du * cote, 0, ETALS_V, bois + "_planks");
            r.poser(u + du * cote, 0, ETALS_V + 1, bois + "_planks");
        }
        r.poser(u - cote, 2, ETALS_V - 1, "lantern[hanging=true]");
    }

    /** Des pavés de pierre (un peu de mousse, quelques fissures) : la cour du QG. */
    static String paveQG(SplittableRandom rnd) {
        int n = rnd.nextInt(20);
        return n < 14 ? "stone_bricks" : n < 17 ? "mossy_stone_bricks" : n < 19 ? "cracked_stone_bricks" : "andesite";
    }
}
