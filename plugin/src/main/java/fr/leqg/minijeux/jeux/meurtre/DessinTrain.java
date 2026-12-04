package fr.leqg.minijeux.jeux.meurtre;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;

import java.util.SplittableRandom;

/**
 * « Le Train de nuit » (logique pure) : un train de luxe arrêté une nuit de neige dans la petite gare du QG. Neuf
 * voitures bout à bout (locomotive, fourgon, voiture-restaurant, bar, deux voitures-lits, première classe, salon de
 * jeux, voiture panoramique) reliées par des soufflets ; on passe aussi par les portes de côté :
 * <ul>
 *   <li>au <b>sud</b>, le <b>quai</b> couvert et la <b>gare</b> (salle des pas perdus, guichets, café, consigne, et le
 *       bureau du chef de gare à l'étage, par deux escaliers) ;</li>
 *   <li>au <b>nord</b>, la <b>plaine enneigée</b> en contrebas : sapins, poste d'aiguillage, château d'eau, vieux
 *       wagon de marchandises, feu des cheminots ;</li>
 *   <li>le <b>toit du train</b>, par trois échelles côté plaine : on y court d'un bout à l'autre.</li>
 * </ul>
 * Murs invisibles tout autour et au-dessus.
 */
final class DessinTrain {

    // les hauteurs (bloc du sol ; les pieds sont un bloc plus haut)
    static final int Y_PLAINE = 63;
    static final int Y_QUAI = 65;
    static final int Y_PLANCHER = 65;
    static final int Y_TOIT = 69;
    static final int Y_GARE_ETAGE = 71;
    static final int Y_PLAFOND = 84;
    // le train : neuf voitures de 13 blocs (x0 .. x0 + 12), un soufflet entre deux
    static final int VOITURES = 9;
    static final int X_TETE = -63;
    // la carte
    static final int AX1 = -70;
    static final int AX2 = 68;
    static final int AZ1 = -34;
    static final int AZ2 = 32;

    private static final String CAISSE = "blue_concrete";
    private static final String LISERE = "cut_sandstone";
    private static final String TOIT = "polished_deepslate";
    private static final String TOIT_PENTE = "polished_deepslate_stairs";

    /** L'or de la plaine (les sapins ne poussent pas dessus). */
    private static final int[][] OR_PLAINE = {{-60, -8}, {-50, -26}, {-33, -24}, {-31, -16}, {-18, -30}, {2, -20},
            {14, -8}, {26, -19}, {38, -30}, {52, -9}, {62, -25}, {-40, -6}, {30, -6}};

    /** Les départs de la plaine (les sapins n'y poussent pas non plus). */
    private static final int[][] DEPARTS_PLAINE = {{-45, -20}, {45, -22}, {12, -28}, {-15, -24}};

    private final Bati b = new Bati();
    private final SplittableRandom r;

    private DessinTrain(long graine) {
        this.r = new SplittableRandom(graine ^ 0x545241494EL);
    }

    static CarteDessinee dessiner(long graine) {
        DessinTrain d = new DessinTrain(graine);
        d.terrain();
        d.voies();
        for (int i = 0; i < VOITURES; i++) {
            d.voiture(i);
        }
        d.locomotive(x0(0));
        d.fourgon(x0(1));
        d.restaurant(x0(2));
        d.bar(x0(3));
        d.voitureLits(x0(4), "red", "blue", "red");
        d.voitureLits(x0(5), "green", "yellow", "blue");
        d.premiere(x0(6));
        d.jeux(x0(7));
        d.panoramique(x0(8));
        d.echelles();
        d.quai();
        d.gare();
        d.plaine();
        d.points();
        d.b.enclos(AX1, Y_PLAINE + 1, AZ1, AX2, Y_PLAFOND, AZ2);
        d.b.m.relier();
        d.b.orienter(0, 10);
        PlanArene.Point spect = new PlanArene.Point(0.5, 92, -46.5, 0f, 35f);
        return new CarteDessinee(CarteMeurtre.TRAIN, d.b.m, d.b.departs, d.b.or, spect, 18000,
                new int[]{AX1 + 1, Y_PLAINE + 1, AZ1 + 1, AX2 - 1, Y_PLAFOND - 1, AZ2 - 1}, d.b.ornements);
    }

    static int x0(int i) {
        return X_TETE + 14 * i;
    }

    // ════════════════════════════════════════════════════════════
    //  Le terrain et les voies
    // ════════════════════════════════════════════════════════════

    private void terrain() {
        for (int x = AX1 - 14; x <= AX2 + 14; x++) {
            for (int z = AZ1 - 14; z <= AZ2 + 14; z++) {
                // au sud des voies, la ville est au niveau du quai ; au nord, la plaine en contrebas
                int top = z >= 4 ? Y_QUAI : Y_PLAINE;
                boolean dehors = x < AX1 || x > AX2 || z < AZ1 || z > AZ2;
                if (dehors && z < 4) {
                    top += (int) Math.round(1.5 + 1.5 * Math.sin(x * 0.13) * Math.cos(z * 0.11));
                }
                b.boite(x, Y_PLAINE - 4, z, x, top - 1, z, "dirt");
                b.bloc(x, top, z, "snow_block");
                if (top == Y_PLAINE && z < -4 && r.nextInt(4) == 0) {
                    b.bloc(x, top, z, "grass_block[snowy=true]");
                    b.bloc(x, top + 1, z, "snow[layers=1]");
                }
            }
        }
    }

    /** Deux voies : celle du train (sous lui) et une voie de garage au nord. */
    private void voies() {
        for (int x = AX1 - 14; x <= AX2 + 14; x++) {
            for (int z = -3; z <= 3; z++) {
                b.bloc(x, Y_PLAINE, z, "gravel");
            }
            b.bloc(x, Y_PLAINE, -2, x % 2 == 0 ? "stripped_spruce_log[axis=z]" : "gravel");
            b.bloc(x, Y_PLAINE, 2, x % 2 == 0 ? "stripped_spruce_log[axis=z]" : "gravel");
            // la voie de garage
            for (int z = -14; z <= -10; z++) {
                b.bloc(x, Y_PLAINE, z, "gravel");
            }
            if (x % 2 == 0) {
                b.boite(x, Y_PLAINE, -13, x, Y_PLAINE, -11, "stripped_spruce_log[axis=z]");
            }
            b.bloc(x, Y_PLAINE + 1, -13, "rail[shape=east_west,waterlogged=false]");
            b.bloc(x, Y_PLAINE + 1, -11, "rail[shape=east_west,waterlogged=false]");
        }
        // le mur du quai côté voie (la bordure jaune)
        for (int x = AX1 - 14; x <= AX2 + 14; x++) {
            b.bloc(x, Y_QUAI - 1, 4, "stone_bricks");
            b.bloc(x, Y_QUAI, 4, "yellow_terracotta");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La coque des voitures
    // ════════════════════════════════════════════════════════════

    private void voiture(int i) {
        int x0 = x0(i);
        int x1 = x0 + 12;
        int y = Y_PLANCHER;
        // les bogies et les roues
        for (int bx : new int[]{x0 + 2, x0 + 9}) {
            b.boite(bx, y - 1, -2, bx + 1, y - 1, 2, "polished_blackstone");
            for (int z : new int[]{-3, 3}) {
                b.bloc(bx, y - 1, z, "black_concrete");
                b.bloc(bx + 1, y - 1, z, "black_concrete");
            }
        }
        // le plancher, les murs, le plafond
        b.boite(x0, y, -3, x1, y, 3, "polished_blackstone");
        b.sol(x0 + 1, -2, x1 - 1, 2, y, "dark_oak_planks");
        for (int x = x0; x <= x1; x++) {
            for (int z : new int[]{-3, 3}) {
                b.bloc(x, y + 1, z, CAISSE);
                boolean fenetre = x > x0 + 1 && x < x1 - 1 && (x - x0) % 2 == 0;
                b.bloc(x, y + 2, z, fenetre ? "black_stained_glass_pane" : CAISSE);
                b.bloc(x, y + 3, z, LISERE);
            }
        }
        b.mur(x0, -2, x0, 2, y + 1, y + 3, CAISSE);
        b.mur(x1, -2, x1, 2, y + 1, y + 3, CAISSE);
        b.boite(x0, Y_TOIT, -2, x1, Y_TOIT, 2, TOIT);
        // dedans, un plafond de sapin (c'est aussi la passerelle de bois sur le toit)
        b.boite(x0 + 1, Y_TOIT, -2, x1 - 1, Y_TOIT, 2, "spruce_planks");
        for (int x = x0; x <= x1; x++) {
            b.bloc(x, Y_TOIT, -3, Etats.escalier(TOIT_PENTE, "south", false));
            b.bloc(x, Y_TOIT, 3, Etats.escalier(TOIT_PENTE, "north", false));
        }
        // une bande crème au bas de la caisse aussi (le liseré du haut est déjà crème)
        for (int x = x0; x <= x1; x++) {
            b.bloc(x, y, -3, "smooth_sandstone");
            b.bloc(x, y, 3, "smooth_sandstone");
        }
        // les portes des bouts, ouvertes, et le soufflet vers la voiture suivante
        if (i > 0) {
            b.porte(x0, y + 1, 0, "spruce", "west", true, false);
        }
        if (i < VOITURES - 1) {
            b.porte(x1, y + 1, 0, "spruce", "east", true, false);
            int g = x1 + 1;
            b.boite(g, y, -3, g, y, 3, "black_concrete");
            b.boite(g, y + 1, -2, g, y + 3, -2, "black_wool");
            b.boite(g, y + 1, 2, g, y + 3, 2, "black_wool");
            b.boite(g, Y_TOIT, -2, g, Y_TOIT, 2, "black_concrete");
            b.bloc(g, y - 1, 0, "iron_block");
        }
        // les portes de côté : vers le quai (deux) et vers la plaine (une, avec un marchepied)
        if (i > 0) {
            b.porte(x0 + 2, y + 1, 3, "dark_oak", "south", false, false);
            b.porte(x1 - 2, y + 1, 3, "dark_oak", "south", false, true);
            b.porte(x0 + 6, y + 1, -3, "dark_oak", "north", false, false);
            b.bloc(x0 + 6, Y_PLAINE + 1, -4, Etats.escalier("polished_blackstone_stairs", "south", false));
            b.bloc(x0 + 6, y + 3, -3, LISERE);
        }
        // l'éclairage : deux lanternes au plafond, des bougies aux fenêtres
        if (i > 0) {
            b.suspension(x0 + 3, Y_TOIT, 0, 0, "lantern");
            b.suspension(x1 - 3, Y_TOIT, 0, 0, "lantern");
            // la plaque de la voiture, au-dessus des deux portes du bout : on sait toujours où l'on est
            b.pancarte(x0 + 1, y + 3, 0, "dark_oak", "east", "gold", "Voiture " + i, NOMS[i]);
            b.pancarte(x1 - 1, y + 3, 0, "dark_oak", "west", "gold", "Voiture " + i, NOMS[i]);
        }
    }

    /** Le nom de chaque voiture (plaques). */
    static final String[] NOMS = {"Locomotive", "Fourgon", "Restaurant", "Bar", "Voiture-lits", "Voiture-lits",
            "Première classe", "Salon de jeux", "Panoramique"};

    /** Des porte-bagages en haut des parois (trappes posées à plat sous le plafond) et des valises. */
    private void portebagages(int x0, int xa, int xb, int... cotes) {
        for (int z : cotes) {
            for (int x = x0 + xa; x <= x0 + xb; x++) {
                b.m.poserSiVide(x, Y_PLANCHER + 3, z, Etats.trappe("spruce_trapdoor", z < 0 ? "south" : "north", true,
                        false));
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les voitures
    // ════════════════════════════════════════════════════════════

    /** La locomotive à vapeur : la chaudière noire et rouge devant, la cabine du mécanicien derrière. */
    private void locomotive(int x0) {
        int y = Y_PLANCHER;
        int x1 = x0 + 12;
        // on refait l'avant : la chaudière n'est pas une voiture
        b.vider(x0, y + 1, -3, x0 + 7, Y_TOIT, 3);
        b.boite(x0, y, -3, x0 + 7, y, 3, "black_concrete");
        for (int x = x0 + 1; x <= x0 + 7; x++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    double d = Math.sqrt(dz * dz + dy * dy);
                    if (d <= 2.3) {
                        b.bloc(x, y + 3 + dy, dz, x % 3 == 0 ? "red_concrete" : "black_concrete");
                    }
                }
            }
        }
        // la face avant : le phare, la porte de la boîte à fumée, le chasse-neige
        b.boite(x0, y + 1, -2, x0, y + 5, 2, "polished_blackstone");
        // le phare : une lampe de mer sous une visière de fer
        b.bloc(x0 - 1, y + 3, 0, "sea_lantern");
        b.bloc(x0 - 1, y + 4, 0, Etats.trappe("iron_trapdoor", "west", false, false));
        b.bloc(x0 - 1, y + 3, -1, Etats.trappe("iron_trapdoor", "north", false, true));
        b.bloc(x0 - 1, y + 3, 1, Etats.trappe("iron_trapdoor", "south", false, true));
        b.bloc(x0 - 1, y + 5, -2, Etats.lanterne("lantern", false));
        b.bloc(x0 - 1, y + 5, 2, Etats.lanterne("lantern", false));
        for (int z = -3; z <= 3; z++) {
            b.bloc(x0 - 1, y, z, Etats.escalier("polished_blackstone_stairs", "east", false));
        }
        // la cheminée, le dôme, la cloche
        b.boite(x0 + 2, y + 6, 0, x0 + 2, y + 8, 0, "polished_blackstone");
        b.bloc(x0 + 2, y + 9, 0, "campfire[facing=north,lit=true,signal_fire=true,waterlogged=false]");
        b.bloc(x0 + 5, y + 6, 0, "waxed_copper_block");
        b.bloc(x0 + 5, y + 7, 0, "lightning_rod[facing=up,powered=false,waterlogged=false]");
        b.bloc(x0 + 6, y + 6, 0, "bell[attachment=floor,facing=north,powered=false]");
        // la cabine (x0 + 8 .. x1) : on la garde, avec ses commandes
        b.mur(x0 + 8, -2, x0 + 8, 2, y + 1, y + 3, "black_concrete");
        b.bloc(x0 + 8, y + 2, 0, "furnace[facing=east,lit=true]");
        b.bloc(x0 + 8, y + 1, 0, "blast_furnace[facing=east,lit=true]");
        b.bloc(x0 + 9, y + 1, -2, "lever[face=floor,facing=east,powered=false]");
        b.bloc(x0 + 9, y + 1, 2, "lever[face=floor,facing=east,powered=true]");
        b.bloc(x0 + 8, y + 3, -1, "tripwire_hook[attached=false,facing=east,powered=false]");
        b.bloc(x0 + 11, y + 1, -2, "coal_block");
        b.bloc(x0 + 11, y + 1, 2, "coal_block");
        b.bloc(x0 + 11, y + 2, -2, Etats.dalle("blackstone_slab", "bottom"));
        b.bloc(x0 + 10, y + 1, -2, "cauldron");
        b.bloc(x1, y + 2, -1, "black_stained_glass_pane");
        b.bloc(x1, y + 2, 1, "black_stained_glass_pane");
        b.suspension(x0 + 10, Y_TOIT, 0, 0, "lantern");
        // la cabine a deux portes de côté, sans marchepied côté quai
        b.porte(x0 + 10, y + 1, 3, "dark_oak", "south", false, false);
        b.porte(x0 + 10, y + 1, -3, "dark_oak", "north", false, true);
        b.bloc(x0 + 10, Y_PLAINE + 1, -4, Etats.escalier("polished_blackstone_stairs", "south", false));
        // un petit tas de charbon sur le toit de la cabine
        b.bloc(x0 + 10, Y_TOIT + 1, 0, "coal_block");
    }

    /** Le fourgon à bagages : malles, caisses, tonneaux, une cage à oiseaux, un vélo et les sacs postaux. */
    private void fourgon(int x0) {
        int y = Y_PLANCHER;
        b.sol(x0 + 1, -2, x0 + 11, 2, y, "spruce_planks");
        // les rayonnages des deux côtés, une allée au milieu
        for (int x = x0 + 1; x <= x0 + 11; x++) {
            if (x == x0 + 6 || x == x0 + 2 || x == x0 + 10) {
                continue;
            }
            b.bloc(x, y + 1, -2, x % 2 == 0 ? "barrel[facing=up,open=false]" : "spruce_planks");
            b.bloc(x, y + 2, -2, Etats.trappe("spruce_trapdoor", "south", false, false));
            if (x % 3 == 0) {
                b.bloc(x, y + 1, 2, "brown_wool");
                b.bloc(x, y + 2, 2, Etats.dalle("spruce_slab", "bottom"));
            } else {
                b.bloc(x, y + 1, 2, "barrel[facing=north,open=false]");
            }
        }
        b.bloc(x0 + 4, y + 1, -1, "hay_block[axis=y]");
        b.bloc(x0 + 8, y + 1, 1, "white_wool");
        b.bloc(x0 + 8, y + 2, 1, "white_carpet");
        b.bloc(x0 + 5, y + 2, -2, Etats.lanterne("lantern", false));
        b.bloc(x0 + 9, y + 2, 2, "flower_pot");
        b.bloc(x0 + 7, y + 1, -2, "iron_bars");
        b.bloc(x0 + 7, y + 2, -2, "iron_bars");
    }

    /** La voiture-restaurant : nappes blanches, bougies, et la cuisine au bout. */
    private void restaurant(int x0) {
        int y = Y_PLANCHER;
        b.parquet(x0 + 1, -2, x0 + 11, 2, y, "dark_oak_planks", "stripped_dark_oak_wood[axis=y]", true);
        b.tapis(x0 + 1, -1, x0 + 8, 1, y, "red", "red");
        // trois tables de deux de chaque côté
        for (int x = x0 + 1; x <= x0 + 7; x += 3) {
            for (int z : new int[]{-2, 2}) {
                b.chaise(x, y, z, "dark_oak", "east");
                b.bloc(x + 1, y + 1, z, "white_carpet");
                b.vider(x + 1, y + 1, z, x + 1, y + 1, z);
                b.bloc(x + 1, y + 1, z, Etats.dalle("smooth_quartz_slab", "top"));
                b.bloc(x + 1, y + 2, z, Etats.bougies("white_candle", 2, true));
                b.chaise(x + 2, y, z, "dark_oak", "west");
            }
        }
        // la cuisine
        b.mur(x0 + 9, -2, x0 + 9, -1, y + 1, y + 3, "white_terracotta");
        b.mur(x0 + 9, 1, x0 + 9, 2, y + 1, y + 3, "white_terracotta");
        b.sol(x0 + 10, -2, x0 + 11, 2, y, "white_concrete");
        b.bloc(x0 + 11, y + 1, -2, "smoker[facing=west,lit=true]");
        b.bloc(x0 + 10, y + 1, -2, "furnace[facing=south,lit=true]");
        b.bloc(x0 + 11, y + 1, 2, "water_cauldron[level=3]");
        b.bloc(x0 + 10, y + 1, 2, Etats.dalle("polished_andesite_slab", "top"));
        b.bloc(x0 + 10, y + 2, 2, "cake[bites=2]");
        b.bloc(x0 + 11, y + 3, -2, "iron_trapdoor[facing=west,half=top,open=false,powered=false,waterlogged=false]");
    }

    /** Le bar : un comptoir, des tabourets, un piano et un gramophone. */
    private void bar(int x0) {
        int y = Y_PLANCHER;
        b.damier(x0 + 1, -2, x0 + 11, 2, y, "black_concrete", "white_concrete");
        // le comptoir côté nord
        for (int x = x0 + 2; x <= x0 + 8; x++) {
            b.bloc(x, y + 1, -2, "stripped_dark_oak_wood[axis=x]");
            b.bloc(x, y + 2, -2, x % 2 == 0 ? Etats.bougies("orange_candle", 1, true) : null);
            b.bloc(x, y + 1, -1, x % 2 == 0 ? Etats.escalier("dark_oak_stairs", "south", false) : null);
        }
        b.bloc(x0 + 2, y + 2, -2, "brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=false]");
        b.bloc(x0 + 6, y + 2, -2, "decorated_pot[facing=south,cracked=false,waterlogged=false]");
        // le piano et le gramophone côté sud
        b.bloc(x0 + 9, y + 1, 2, "note_block[instrument=harp,note=0,powered=false]");
        b.bloc(x0 + 10, y + 1, 2, "note_block[instrument=harp,note=4,powered=false]");
        b.bloc(x0 + 9, y + 2, 2, Etats.dalle("dark_oak_slab", "bottom"));
        b.bloc(x0 + 10, y + 2, 2, Etats.dalle("dark_oak_slab", "bottom"));
        b.chaise(x0 + 9, y, 1, "dark_oak", "south");
        b.bloc(x0 + 11, y + 1, -2, "jukebox[has_record=false]");
        b.fauteuil(x0 + 4, y, 2, "crimson", "north", "crimson");
        b.fauteuil(x0 + 7, y, 2, "crimson", "north", "crimson");
        b.bloc(x0 + 2, y + 1, 2, "potted_bamboo");
    }

    /**
     * Une voiture-lits : le couloir côté quai (deux blocs de large : on s'y croise), trois cabines côté plaine, chacune
     * avec sa couchette, sa tablette et sa porte.
     */
    private void voitureLits(int x0, String c1, String c2, String couloir) {
        int y = Y_PLANCHER;
        b.tapis(x0 + 1, 1, x0 + 11, 2, y, couloir, couloir);
        b.tapis(x0 + 1, 0, x0 + 1, 0, y, couloir, couloir);
        b.tapis(x0 + 11, 0, x0 + 11, 0, y, couloir, couloir);
        // la cloison du couloir (z = 0), percée d'une porte par cabine ; aux deux bouts, un petit vestibule devant la
        // porte de la voiture suivante
        b.mur(x0 + 2, 0, x0 + 10, 0, y + 1, y + 3, "stripped_dark_oak_wood[axis=x]");
        b.mur(x0 + 1, -1, x0 + 1, -1, y + 1, y + 3, "stripped_dark_oak_wood[axis=x]");
        b.mur(x0 + 11, -1, x0 + 11, -1, y + 1, y + 3, "stripped_dark_oak_wood[axis=x]");
        // les cloisons entre cabines
        b.mur(x0 + 4, -2, x0 + 4, -1, y + 1, y + 3, "dark_oak_planks");
        b.mur(x0 + 8, -2, x0 + 8, -1, y + 1, y + 3, "dark_oak_planks");
        String[] draps = {c1, c2, c1};
        int k = 0;
        for (int cx : new int[]{x0 + 2, x0 + 6, x0 + 10}) {
            b.porte(cx, y + 1, 0, "spruce", "south", false, k == 1);
            if (k == 1) {
                // la cabine du milieu : la couchette dans la longueur (la porte de côté donne sur la plaine)
                b.lit(cx - 1, y, -1, draps[k], "north");
                b.bloc(cx + 1, y + 1, -1, Etats.dalle("spruce_slab", "top"));
                b.bloc(cx + 1, y + 2, -1, Etats.bougies("candle", 1, true));
            } else {
                int lx = k == 2 ? cx : cx - 1;
                b.lit(lx, y, -2, draps[k], "east");
                int tx = k == 2 ? cx - 1 : cx + 1;
                b.bloc(tx, y + 1, -2, Etats.dalle("spruce_slab", "top"));
                b.bloc(tx, y + 2, -2, Etats.bougies("candle", 1, true));
            }
            b.bloc(cx, y + 3, -2, Etats.trappe("spruce_trapdoor", "south", true, false));
            k++;
        }
        // le couloir s'éclaire par des appliques ; des porte-bagages au-dessus
        b.bloc(x0 + 4, y + 3, 2, Etats.lanterne("lantern", true));
        b.bloc(x0 + 8, y + 3, 2, Etats.lanterne("lantern", true));
        portebagages(x0, 1, 11, 2);
    }

    /** La première classe : des fauteuils face à face, une table entre eux, et une allée au milieu. */
    private void premiere(int x0) {
        int y = Y_PLANCHER;
        b.tapis(x0 + 1, -2, x0 + 11, 2, y, "green", "lime");
        for (int x = x0 + 1; x <= x0 + 9; x += 4) {
            for (int z : new int[]{-2, 2}) {
                b.chaise(x, y, z, "spruce", "east");
                b.table(x + 1, y, z, "spruce");
                b.bloc(x + 1, y + 2, z, "white_carpet");
                b.chaise(x + 2, y, z, "spruce", "west");
            }
        }
        b.bloc(x0 + 4, y + 1, -2, "potted_fern");
        b.bloc(x0 + 8, y + 1, 2, "potted_fern");
        b.bloc(x0 + 4, y + 1, 2, Etats.bougies("lime_candle", 3, true));
        portebagages(x0, 1, 11, -2, 2);
        b.bloc(x0 + 11, y + 1, 0, "barrel[facing=up,open=false]");
    }

    /** Le salon de jeux : la bibliothèque, la table de cartes, l'échiquier. */
    private void jeux(int x0) {
        int y = Y_PLANCHER;
        b.tapis(x0 + 1, -2, x0 + 11, 2, y, "purple", "magenta");
        b.bibliotheque(x0 + 1, -2, x0 + 3, -2, y, 2, "south");
        b.bibliotheque(x0 + 9, 2, x0 + 11, 2, y, 2, "north");
        // la table de cartes (laine verte) et ses chaises
        b.bloc(x0 + 6, y + 1, -1, "green_wool");
        b.bloc(x0 + 6, y + 2, -1, "green_carpet");
        b.chaise(x0 + 5, y, -1, "dark_oak", "east");
        b.chaise(x0 + 7, y, -1, "dark_oak", "west");
        b.chaise(x0 + 6, y, -2, "dark_oak", "south");
        // l'échiquier
        b.bloc(x0 + 4, y + 1, 2, Etats.dalle("quartz_slab", "bottom"));
        b.bloc(x0 + 5, y + 1, 2, Etats.dalle("blackstone_slab", "bottom"));
        b.bloc(x0 + 10, y + 1, -2, "lectern[facing=south,has_book=true,powered=false]");
        b.bloc(x0 + 11, y + 1, -2, Etats.bougies("purple_candle", 3, true));
        b.bloc(x0 + 1, y + 1, 2, "cartography_table");
        portebagages(x0, 4, 8, -2);
    }

    /** La voiture panoramique : un toit de verre, des canapés, des plantes, et le balcon arrière. */
    private void panoramique(int x0) {
        int y = Y_PLANCHER;
        int x1 = x0 + 12;
        b.boite(x0 + 1, Y_TOIT, -2, x1 - 1, Y_TOIT, 2, "glass");
        for (int x = x0 + 1; x < x1; x++) {
            b.bloc(x, y + 2, -3, "glass_pane");
            b.bloc(x, y + 2, 3, "glass_pane");
        }
        b.tapis(x0 + 1, -2, x0 + 10, 2, y, "light_blue", "white");
        for (int x = x0 + 2; x <= x0 + 9; x += 3) {
            b.fauteuil(x, y, -2, "birch", "south", "birch");
        }
        b.planteHaute(x0 + 1, y, 2);
        b.planteHaute(x0 + 11, y, -2);
        b.bloc(x0 + 6, y + 1, 2, "potted_flowering_azalea_bush");
        // le balcon arrière : une porte, une rambarde
        b.porte(x1, y + 1, 0, "spruce", "east", true, false);
        b.boite(x1 + 1, y, -3, x1 + 3, y, 3, "polished_blackstone");
        for (int z = -2; z <= 2; z++) {
            b.bloc(x1 + 3, y + 1, z, "iron_bars");
        }
        b.bloc(x1 + 1, y + 1, -2, "iron_bars");
        b.bloc(x1 + 2, y + 1, -2, "iron_bars");
        b.bloc(x1 + 1, y + 1, 2, "iron_bars");
        b.bloc(x1 + 2, y + 1, 2, "iron_bars");
        b.bloc(x1 + 3, y + 2, 0, Etats.lanterne("lantern", false));
        b.bloc(x1 + 3, y + 1, 0, "iron_bars");
        // une ouverture dans la rambarde vers le quai
        b.vider(x1 + 2, y + 1, 2, x1 + 2, y + 1, 2);
    }

    /** Trois échelles côté plaine pour monter sur le toit. */
    private void echelles() {
        for (int i : new int[]{1, 4, 7}) {
            int x = x0(i) + 11;
            b.echelle(x, -4, Y_PLAINE + 1, Y_TOIT, "north");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le quai et la gare
    // ════════════════════════════════════════════════════════════

    private void quai() {
        int y = Y_QUAI;
        for (int x = AX1 + 1; x < AX2; x++) {
            for (int z = 5; z <= 11; z++) {
                b.bloc(x, y, z, z == 5 ? "smooth_stone" : (x + z) % 2 == 0 ? "polished_andesite" : "andesite");
            }
        }
        // la marquise : des poteaux de fer et un toit de verre teinté
        for (int x = -60; x <= 60; x += 8) {
            b.p.colonne(x, 10, y + 1, y + 5, "iron_bars");
            b.bloc(x, y + 4, 10, Etats.lanterne("lantern", false));
            b.boite(x, y + 1, 10, x, y + 3, 10, "polished_deepslate_wall");
            Decor.potence(b.m, x, y + 3, 9, 1, "dark_oak", "north");
        }
        for (int x = -62; x <= 62; x++) {
            for (int z = 7; z <= 12; z++) {
                b.bloc(x, y + 6, z, z == 7 ? Etats.escalier("dark_oak_stairs", "south", false) : "dark_oak_planks");
            }
        }
        // bancs, horloge, panneaux
        for (int x = -56; x <= 56; x += 16) {
            Decor.banc(b.m, x, y, 11, "north", "spruce");
        }
        b.bloc(0, y + 5, 9, "polished_blackstone");
        b.bloc(0, y + 5, 8, "target");
        b.bloc(-30, y + 1, 9, "barrel[facing=up,open=false]");
        b.bloc(-31, y + 1, 9, "barrel[facing=up,open=false]");
        b.bloc(30, y + 1, 9, "chest[facing=north,type=single,waterlogged=false]");
        b.bloc(31, y + 1, 9, "spruce_planks");
        b.bloc(31, y + 2, 9, Etats.lanterne("lantern", false));
        b.bloc(45, y + 1, 9, "potted_spruce_sapling");
        b.bloc(-45, y + 1, 9, "potted_spruce_sapling");
        // les chariots à bagages
        for (int x : new int[]{-20, 22}) {
            b.bloc(x, y + 1, 7, "brown_wool");
            b.bloc(x + 1, y + 1, 7, "barrel[facing=east,open=false]");
            b.bloc(x, y + 2, 7, "white_carpet");
        }
    }

    private void gare() {
        int y = Y_QUAI;
        int gx1 = -30;
        int gx2 = 30;
        int gz1 = 13;
        int gz2 = 26;
        int h = Y_GARE_ETAGE;
        // les murs et le sol
        b.murs(gx1, y + 1, gz1, gx2, Y_GARE_ETAGE + 5, gz2, "stone_bricks");
        b.sol(gx1 + 1, gz1 + 1, gx2 - 1, gz2 - 1, y, "polished_andesite");
        b.damier(-9, gz1 + 1, 9, gz2 - 1, y, "white_terracotta", "light_gray_terracotta");
        // le soubassement et la corniche
        for (int x = gx1; x <= gx2; x++) {
            b.bloc(x, y + 1, gz1, "polished_deepslate");
            b.bloc(x, y + 1, gz2, "polished_deepslate");
            b.bloc(x, h, gz1, "smooth_stone");
        }
        // les cloisons : consigne (ouest), salle des pas perdus (milieu, sur deux hauteurs), café (est)
        b.mur(-10, gz1 + 1, -10, gz2 - 1, y + 1, Y_GARE_ETAGE + 4, "stone_bricks");
        b.mur(10, gz1 + 1, 10, gz2 - 1, y + 1, Y_GARE_ETAGE + 4, "stone_bricks");
        // l'étage au-dessus de la consigne et du café ; le hall monte jusqu'au toit
        b.sol(gx1 + 1, gz1 + 1, -11, gz2 - 1, h, "spruce_planks");
        b.sol(11, gz1 + 1, gx2 - 1, gz2 - 1, h, "spruce_planks");
        // le toit de la gare
        for (int d = 0; d <= 7; d++) {
            int yy = Y_GARE_ETAGE + 6 + d;
            for (int x = gx1 - 1; x <= gx2 + 1; x++) {
                b.bloc(x, yy, gz1 - 1 + d, Etats.escalier("dark_oak_stairs", "south", false));
                b.bloc(x, yy, gz2 + 1 - d, Etats.escalier("dark_oak_stairs", "north", false));
            }
            if (d < 7) {
                b.boite(gx1, yy, gz1 + d, gx1, yy, gz2 - d, "stone_bricks");
                b.boite(gx2, yy, gz1 + d, gx2, yy, gz2 - d, "stone_bricks");
            }
        }
        b.boite(gx1 - 1, Y_GARE_ETAGE + 13, gz1 + 7, gx2 + 1, Y_GARE_ETAGE + 13, gz1 + 7, "dark_oak_planks");
        // la grande horloge au-dessus de l'entrée
        b.bloc(0, Y_GARE_ETAGE + 3, gz1 - 1, "white_concrete");
        b.bloc(0, Y_GARE_ETAGE + 4, gz1 - 1, "white_concrete");
        b.bloc(-1, Y_GARE_ETAGE + 3, gz1 - 1, "white_concrete");
        b.bloc(1, Y_GARE_ETAGE + 3, gz1 - 1, "white_concrete");
        b.bloc(0, Y_GARE_ETAGE + 2, gz1 - 1, "white_concrete");
        b.bloc(0, Y_GARE_ETAGE + 3, gz1 - 2, "dark_oak_button[face=wall,facing=north,powered=false]");
        // les portes sur le quai et les fenêtres
        for (int x : new int[]{-20, -2, 1, 20}) {
            b.porte(x, y + 1, gz1, "spruce", "north", false, x == 1);
        }
        for (int x = gx1 + 2; x <= gx2 - 2; x += 3) {
            if (x == -20 || x == -2 || x == 1 || x == 20 || x == -10 || x == 10) {
                continue;
            }
            b.fenetre(x, y + 2, gz1, x, y + 3, gz1, "light_gray_stained_glass_pane");
            b.fenetre(x, y + 2, gz2, x, y + 3, gz2, "light_gray_stained_glass_pane");
            if (Math.abs(x) > 1) { // pas sous le cadran de l'horloge du hall
                b.fenetre(x, Y_GARE_ETAGE + 2, gz1, x, Y_GARE_ETAGE + 3, gz1, "light_gray_stained_glass_pane");
            }
        }
        // le hall : guichets, bancs, tableau des départs, lustres
        b.passage(-10, 17, -10, 18, y + 1, 2);
        b.passage(10, 17, 10, 18, y + 1, 2);
        for (int x = -7; x <= 7; x += 2) {
            b.bloc(x, y + 1, gz2 - 1, "stripped_spruce_wood[axis=x]");
            b.bloc(x, y + 2, gz2 - 1, "iron_bars");
            b.bloc(x + 1, y + 1, gz2 - 1, "stripped_spruce_wood[axis=x]");
            b.bloc(x + 1, y + 2, gz2 - 1, Etats.dalle("spruce_slab", "bottom"));
        }
        for (int x = -6; x <= 4; x += 5) {
            Decor.banc(b.m, x, y, 18, "south", "spruce");
            Decor.banc(b.m, x, y, 20, "north", "spruce");
        }
        b.boite(-4, y + 4, gz2 - 1, 4, y + 5, gz2 - 1, "black_concrete");
        for (int x = -3; x <= 3; x += 2) {
            b.bloc(x, y + 5, gz2 - 2, "redstone_lamp[lit=true]");
        }
        b.lustre(-4, Y_GARE_ETAGE + 5, 19, 2, "dark_oak");
        b.lustre(4, Y_GARE_ETAGE + 5, 19, 2, "dark_oak");
        b.planteHaute(-9, y, gz1 + 1);
        b.planteHaute(9, y, gz1 + 1);
        b.planteHaute(-9, y, gz2 - 3);
        b.planteHaute(9, y, gz2 - 3);
        // la grande horloge du hall, sur un cadran de pierre polie au-dessus des portes du quai, assez haut pour qu'on la
        // voie du hall par-dessus la passerelle de l'étage
        b.boite(-1, h + 3, gz1, 1, h + 5, gz1, "polished_andesite");
        b.cadre(0, h + 4, gz1 + 1, "south", "clock");
        b.bloc(0, h + 4, gz1 + 2, "light[level=12]"); // le cadran éclairé, sinon il se perd dans l'ombre du toit
        // le panneau des départs : des pancartes sur le tableau noir
        // (vu du hall, face au sud, l'est est à gauche : on lit « Départs » en premier)
        b.pancarte(2, y + 4, gz2 - 2, "dark_oak", "north", "yellow", "Départs", "Voie 1");
        b.pancarte(0, y + 4, gz2 - 2, "dark_oak", "north", "yellow", "QG-Express", "23 h 42", "Retardé");
        b.pancarte(-2, y + 4, gz2 - 2, "dark_oak", "north", "yellow", "Omnibus", "0 h 15", "Annulé");
        // la façade sur la rue : des pilastres de pierre polie et deux lanternes de part et d'autre du milieu
        for (int x = gx1 + 3; x <= gx2 - 3; x += 6) {
            for (int yy = y + 1; yy <= Y_GARE_ETAGE + 5; yy++) {
                if (b.m.est(x, yy, gz2, "stone_bricks") || b.m.est(x, yy, gz2, "polished_deepslate")) {
                    b.bloc(x, yy, gz2, yy == Y_GARE_ETAGE + 5 ? "chiseled_stone_bricks" : "polished_andesite");
                }
            }
        }
        for (int x : new int[]{-6, 6}) {
            b.bloc(x, y + 4, gz2 + 1, "dark_oak_fence");
            b.bloc(x, y + 3, gz2 + 1, Etats.lanterne("lantern", true));
        }
        // la consigne (ouest) : casiers, malles, comptoir
        b.bibliotheque(gx1 + 1, gz2 - 1, -11, gz2 - 1, y, 2, "north");
        for (int x = gx1 + 2; x <= -12; x += 2) {
            b.bloc(x, y + 1, gz2 - 1, "barrel[facing=north,open=false]");
        }
        b.boite(-18, y + 1, 18, -14, y + 1, 18, "stripped_spruce_wood[axis=x]");
        b.bloc(-16, y + 2, 18, "bell[attachment=floor,facing=north,powered=false]");
        b.suspension(-20, h, 19, 1, "lantern");
        // l'escalier ouest vers le bureau du chef de gare
        b.escalier(-28, gz1 + 2, y, "south", 2, h - y, "spruce_stairs", "spruce_planks");
        // le café (est) : tables rondes, comptoir, poêle
        for (int[] t : new int[][]{{14, 17}, {19, 17}, {14, 22}, {19, 22}}) {
            b.table(t[0], y, t[1], "dark_oak");
            b.chaise(t[0] - 1, y, t[1], "dark_oak", "east");
            b.chaise(t[0] + 1, y, t[1], "dark_oak", "west");
        }
        b.boite(24, y + 1, 15, 24, y + 1, 23, "stripped_dark_oak_wood[axis=z]");
        b.bloc(24, y + 2, 17, "brewing_stand[has_bottle_0=true,has_bottle_1=false,has_bottle_2=true]");
        b.bloc(24, y + 2, 20, Etats.bougies("red_candle", 3, true));
        b.cheminee(26, y, 24, "north", 4, "bricks");
        b.suspension(16, h, 19, 1, "lantern");
        b.suspension(21, h, 19, 1, "lantern");
        // l'escalier est vers l'étage
        b.escalier(28, gz2 - 2, y, "north", 2, h - y, "dark_oak_stairs", "dark_oak_planks");
        // l'étage : le bureau du chef de gare (ouest) et la salle du télégraphe (est), reliés par une passerelle au-dessus
        // du hall
        b.sol(-10, 15, 10, 16, h, "spruce_planks");
        for (int x = -9; x <= 9; x++) {
            b.bloc(x, h + 1, 17, "spruce_fence");
        }
        b.passage(-10, 15, -10, 16, h + 1, 2);
        b.passage(10, 15, 10, 16, h + 1, 2);
        // le bureau du chef de gare : son bureau, son pupitre, l'horloge, le tableau des horaires, le poêle, le casier
        for (int x = -21; x <= -19; x++) {
            b.bloc(x, h + 1, 22, Etats.escalier("spruce_stairs", "north", true));
        }
        b.bloc(-21, h + 2, 22, Etats.lanterne("lantern", false));
        b.bloc(-19, h + 2, 22, Etats.bougies("candle", 2, true));
        b.chaise(-20, h, 21, "spruce", "south");
        b.bloc(-18, h + 1, 24, "lectern[facing=north,has_book=true,powered=false]");
        b.bibliotheque(-26, gz2 - 1, -22, gz2 - 1, h, 3, "north");
        b.cadre(-24, h + 4, gz2 - 1, "north", "clock");
        b.bloc(-14, h + 1, 24, "red_bed[facing=east,occupied=false,part=foot]");
        b.bloc(-13, h + 1, 24, "red_bed[facing=east,occupied=false,part=head]");
        b.pancarte(-11, h + 2, 20, "dark_oak", "west", "white", "Horaires", "QG-Express", "départ 23 h 42");
        b.pancarte(-11, h + 2, 22, "dark_oak", "west", "white", "Chef de gare", "Ne pas déranger");
        b.bloc(-12, h + 1, 18, "blast_furnace[facing=west,lit=true]");
        for (int yy = h + 2; yy <= h + 4; yy++) {
            b.bloc(-12, yy, 18, Etats.chaine("iron_chain", 'y'));
        }
        b.bloc(-29, h + 1, 24, "chiseled_bookshelf[facing=east,slot_0_occupied=true,slot_1_occupied=false,"
                + "slot_2_occupied=true,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=false]");
        b.bloc(-29, h + 2, 24, "chiseled_bookshelf[facing=east,slot_0_occupied=false,slot_1_occupied=true,"
                + "slot_2_occupied=true,slot_3_occupied=false,slot_4_occupied=true,slot_5_occupied=true]");
        for (int[] l : new int[][]{{-24, 17}, {-24, 22}, {-15, 17}, {-15, 22}}) {
            b.suspension(l[0], h + 5, l[1], 1, "lantern");
        }
        b.boite(14, h + 1, 24, 18, h + 1, 24, "stripped_spruce_wood[axis=x]");
        b.bloc(15, h + 2, 24, "redstone_lamp[lit=true]");
        b.bloc(17, h + 2, 24, "observer[facing=north,powered=false]");
        b.bloc(20, h + 1, 16, "cartography_table");
        b.suspension(18, h + 5, 20, 1, "lantern");
        // le nom de la gare sur la façade : « LEQG » en lettres d'or (simplifié : une plaque)
        b.boite(-6, h + 1, gz1 - 1, 6, h + 1, gz1 - 1, "gold_block");
        b.boite(-5, h + 1, gz1 - 1, 5, h + 1, gz1 - 1, "yellow_terracotta");
    }

    // ════════════════════════════════════════════════════════════
    //  La plaine
    // ════════════════════════════════════════════════════════════

    private void plaine() {
        int y = Y_PLAINE;
        // des sapins enneigés tout autour, et au loin
        for (int i = 0; i < 90; i++) {
            int x = r.nextInt(AX1 - 12, AX2 + 13);
            int z = r.nextInt(AZ1 - 12, -5);
            boolean dedans = x > AX1 + 2 && x < AX2 - 2 && z > AZ1 + 2;
            if (dedans && (z > -17 && z < -7)) {
                continue; // la voie de garage
            }
            if (dedans && r.nextInt(3) != 0) {
                continue;
            }
            if (dedans && (Math.abs(x + 32) < 8 && Math.abs(z + 24) < 8 || Math.abs(x - 26) < 7
                    && Math.abs(z + 24) < 7 || Math.abs(x) < 8 && Math.abs(z + 24) < 6)) {
                continue;
            }
            boolean surLOr = false;
            for (int[] o : OR_PLAINE) {
                surLOr |= Math.abs(o[0] - x) <= 3 && Math.abs(o[1] - z) <= 3;
            }
            for (int[] o : DEPARTS_PLAINE) {
                surLOr |= Math.abs(o[0] - x) <= 4 && Math.abs(o[1] - z) <= 4;
            }
            if (surLOr) {
                continue;
            }
            int sol = y;
            while (!b.m.vide(x, sol + 1, z) && sol < y + 6) {
                sol++;
            }
            if (b.m.vide(x, sol + 1, z) && b.m.vide(x, sol + 3, z)) {
                sapin(x, z, 6 + r.nextInt(5), sol);
            }
        }
        // au sud de la gare, les toits de la ville (décor hors d'atteinte)
        for (int x = AX1 - 10; x <= AX2 + 10; x += 9) {
            maison(x, 3 + Math.floorMod(x * 7, 3), Math.floorMod(x, 2) == 0 ? "bricks" : "stone_bricks");
        }
        posteAiguillage(-32, -24);
        chateauDEau(26, -24);
        wagonDeMarchandises(-8, -12);
        feuDesCheminots(0, -24);
        // des lampadaires près du wagon, du château d'eau et du feu des cheminots (le point de rendez-vous)
        for (int[] l : new int[][]{{-15, -8}, {-1, -8}, {20, -24}, {32, -24}, {-6, -21}, {6, -21}, {-5, -27}}) {
            Decor.lampadaire(b.m, l[0], y, l[1], 3, "spruce");
        }
        // les lampadaires le long de la voie de garage
        for (int x = -60; x <= 60; x += 20) {
            Decor.lampadaire(b.m, x, y, -16, 3, "spruce");
        }
        // la rue derrière la gare (au niveau du quai)
        for (int x = AX1 + 2; x < AX2 - 1; x += 12) {
            Decor.lampadaire(b.m, x, Y_QUAI, 29, 3, "dark_oak");
        }
        for (int x = AX1 + 1; x < AX2; x++) {
            for (int z = 27; z < AZ2; z++) {
                if (b.m.est(x, Y_QUAI, z, "snow_block") && (x + z) % 5 != 0) {
                    b.bloc(x, Y_QUAI, z, z == 28 || z == 29 ? "cobblestone" : "snow_block");
                }
            }
        }
        // le chemin du quai à la plaine : un escalier à chaque bout du quai
        for (int x : new int[]{AX1 + 3, AX2 - 4}) {
            b.boite(x, Y_QUAI, 5, x + 1, Y_QUAI, 11, "polished_andesite");
        }
        // un escalier qui descend du quai vers la plaine, à l'ouest, par-dessus la voie (une passerelle)
        passerelle(-68);
        passerelle(66);
    }

    /**
     * Une maison de la ville derrière la gare (décor hors d'atteinte) : murs de briques, toit de sapin à deux pans sous
     * la neige, deux fenêtres éclairées sur la rue, une cheminée qui fume.
     */
    private void maison(int x, int etages, String mur) {
        int z1 = AZ2 + 3;
        int z2 = AZ2 + 8;
        int haut = Y_QUAI + etages + 2;
        b.boite(x, Y_QUAI + 1, z1, x + 6, haut, z2, mur);
        // le toit à deux pans (faîte selon x), les pignons pleins
        for (int d = 0; d <= 2; d++) {
            int yy = haut + 1 + d;
            for (int xx = x - 1; xx <= x + 7; xx++) {
                b.bloc(xx, yy, z1 + d, Etats.escalier("spruce_stairs", "south", false));
                b.bloc(xx, yy, z2 - d, Etats.escalier("spruce_stairs", "north", false));
                b.bloc(xx, yy + 1, z1 + d, "snow[layers=2]");
                b.bloc(xx, yy + 1, z2 - d, "snow[layers=2]");
            }
            b.boite(x, yy, z1 + d + 1, x, yy, z2 - d - 1, mur);
            b.boite(x + 6, yy, z1 + d + 1, x + 6, yy, z2 - d - 1, mur);
        }
        // deux fenêtres éclairées par étage sur la rue (vers la gare)
        for (int e = 0; e < etages; e++) {
            int yy = Y_QUAI + 2 + e * 2;
            if (yy >= haut) {
                break;
            }
            b.bloc(x + 2, yy, z1, "yellow_stained_glass");
            b.bloc(x + 4, yy, z1, "yellow_stained_glass");
            b.bloc(x + 2, yy, z1 + 1, "light[level=12]");
            b.bloc(x + 4, yy, z1 + 1, "light[level=12]");
        }
        b.bloc(x + 3, Y_QUAI + 1, z1, "spruce_door[facing=north,half=lower,hinge=left,open=false,powered=false]");
        b.bloc(x + 3, Y_QUAI + 2, z1, "spruce_door[facing=north,half=upper,hinge=left,open=false,powered=false]");
        // la cheminée qui fume
        b.boite(x + 1, haut + 1, z2 - 2, x + 1, haut + 4, z2 - 2, "bricks");
        b.bloc(x + 1, haut + 5, z2 - 2, "campfire[facing=north,lit=true,signal_fire=true,waterlogged=false]");
    }

    /** Une passerelle de bois au bout du train : du quai à la plaine, par-dessus la voie. */
    private void passerelle(int x) {
        int y = Y_QUAI;
        for (int z = -6; z <= 4; z++) {
            b.bloc(x, y, z, "spruce_planks");
            b.bloc(x + 1, y, z, "spruce_planks");
            b.bloc(x - 1, y + 1, z, z < -3 ? "air" : "spruce_fence");
        }
        // les marches vers la plaine
        b.bloc(x, y - 1, -7, Etats.escalier("spruce_stairs", "south", false));
        b.bloc(x + 1, y - 1, -7, Etats.escalier("spruce_stairs", "south", false));
        b.bloc(x, y - 2, -8, "spruce_planks");
        b.bloc(x + 1, y - 2, -8, "spruce_planks");
        for (int z = -6; z <= -4; z++) {
            b.boite(x, Y_PLAINE + 1, z, x + 1, y - 1, z, "spruce_planks");
        }
    }

    private void posteAiguillage(int cx, int cz) {
        int y = Y_PLAINE;
        // le rez-de-chaussée en briques, l'étage en bois avec de grandes fenêtres
        b.murs(cx - 4, y + 1, cz - 3, cx + 4, y + 4, cz + 3, "bricks");
        b.sol(cx - 3, cz - 2, cx + 3, cz + 2, y, "spruce_planks");
        b.sol(cx - 4, cz - 3, cx + 4, cz + 3, y + 5, "spruce_planks");
        b.murs(cx - 4, y + 6, cz - 3, cx + 4, y + 8, cz + 3, "stripped_spruce_wood[axis=y]");
        b.fenetre(cx - 3, y + 7, cz + 3, cx + 3, y + 7, cz + 3, "glass_pane");
        b.fenetre(cx - 3, y + 7, cz - 3, cx + 3, y + 7, cz - 3, "glass_pane");
        b.fenetre(cx + 4, y + 7, cz - 2, cx + 4, y + 7, cz + 2, "glass_pane");
        b.sol(cx - 5, cz - 4, cx + 5, cz + 4, y + 9, "spruce_planks");
        b.boite(cx - 5, y + 10, cz - 4, cx + 5, y + 10, cz + 4, "snow_block");
        // les portes
        b.porte(cx, y + 1, cz + 3, "spruce", "south", false, false);
        b.porte(cx - 4, y + 1, cz, "spruce", "west", false, false);
        // l'escalier intérieur jusqu'à l'étage
        b.escalier(cx + 3, cz - 2, y, "south", 1, 5, "spruce_stairs", "spruce_planks");
        // les leviers d'aiguillage
        for (int x = cx - 2; x <= cx + 1; x++) {
            b.bloc(x, y + 6, cz - 2, "spruce_planks");
            b.bloc(x, y + 7, cz - 2, "lever[face=floor,facing=north,powered=" + (x % 2 == 0) + "]");
        }
        b.chaise(cx - 2, y + 5, cz, "spruce", "north");
        b.bloc(cx - 3, y + 6, cz + 2, Etats.lanterne("lantern", false));
        b.suspension(cx, y + 9, cz, 0, "lantern");
        b.suspension(cx - 1, y + 5, cz, 0, "lantern");
        b.bloc(cx - 3, y + 1, cz - 2, "barrel[facing=up,open=false]");
        b.bloc(cx - 2, y + 1, cz - 2, "barrel[facing=up,open=false]");
        b.bloc(cx - 3, y + 2, cz - 2, "anvil[facing=north]");
        b.bloc(cx + 1, y + 1, cz - 2, "crafting_table");
    }

    private void chateauDEau(int cx, int cz) {
        int y = Y_PLAINE;
        for (int[] p : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
            b.p.colonne(cx + p[0], cz + p[1], y + 1, y + 8, "spruce_log[axis=y]");
        }
        b.p.cylindre(cx, cz, y + 9, y + 13, 3.4, "spruce_planks");
        b.p.cylindre(cx, cz, y + 10, y + 12, 2.4, "water[level=0]");
        b.p.disque(cx, cz, y + 14, 3.6, Etats.dalle("dark_oak_slab", "bottom"));
        b.p.disque(cx, cz, y + 15, 2.0, Etats.dalle("dark_oak_slab", "bottom"));
        // le bras de remplissage
        b.bloc(cx - 4, y + 10, cz, "iron_bars");
        b.bloc(cx - 5, y + 10, cz, "iron_bars");
        b.bloc(cx - 5, y + 9, cz, "iron_bars");
        b.bloc(cx, y + 1, cz, "barrel[facing=up,open=false]");
        b.bloc(cx + 1, y + 1, cz, "barrel[facing=up,open=false]");
        b.bloc(cx, y + 2, cz, Etats.lanterne("lantern", false));
    }

    /** Un vieux wagon de marchandises sur la voie de garage : on y entre par les deux grandes portes. */
    private void wagonDeMarchandises(int cx, int cz) {
        int y = Y_PLAINE + 1;
        int x1 = cx - 6;
        int x2 = cx + 6;
        b.boite(x1, y, cz - 2, x2, y, cz + 2, "spruce_planks");
        b.murs(x1, y + 1, cz - 2, x2, y + 3, cz + 2, "red_terracotta");
        b.boite(x1, y + 4, cz - 2, x2, y + 4, cz + 2, "dark_oak_planks");
        // les grandes portes ouvertes des deux côtés
        b.vider(cx - 1, y + 1, cz - 2, cx + 1, y + 2, cz - 2);
        b.vider(cx - 1, y + 1, cz + 2, cx + 1, y + 2, cz + 2);
        b.bloc(cx - 1, y, cz - 3, Etats.escalier("spruce_stairs", "south", false));
        b.bloc(cx, y, cz - 3, Etats.escalier("spruce_stairs", "south", false));
        b.bloc(cx + 1, y, cz - 3, Etats.escalier("spruce_stairs", "south", false));
        b.bloc(cx - 1, y, cz + 3, Etats.escalier("spruce_stairs", "north", false));
        b.bloc(cx, y, cz + 3, Etats.escalier("spruce_stairs", "north", false));
        b.bloc(cx + 1, y, cz + 3, Etats.escalier("spruce_stairs", "north", false));
        // le chargement : du foin, des caisses
        b.boite(x1 + 1, y + 1, cz - 1, x1 + 2, y + 2, cz + 1, "hay_block[axis=y]");
        b.boite(x2 - 2, y + 1, cz - 1, x2 - 1, y + 1, cz + 1, "barrel[facing=up,open=false]");
        b.bloc(x2 - 1, y + 2, cz, "barrel[facing=up,open=false]");
        b.bloc(cx + 3, y + 3, cz, Etats.lanterne("lantern", true));
    }

    private void feuDesCheminots(int cx, int cz) {
        int y = Y_PLAINE;
        b.bloc(cx, y + 1, cz, "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]");
        b.bloc(cx - 3, y + 1, cz, "spruce_log[axis=z]");
        b.bloc(cx + 3, y + 1, cz, "spruce_log[axis=z]");
        b.bloc(cx, y + 1, cz + 3, "spruce_log[axis=x]");
        b.bloc(cx - 4, y + 1, cz - 3, "barrel[facing=up,open=false]");
        b.bloc(cx + 4, y + 1, cz - 3, "white_wool");
        b.bloc(cx + 4, y + 2, cz - 3, "white_carpet");
        b.bloc(cx + 5, y + 1, cz - 2, "spruce_planks");
        b.bloc(cx + 5, y + 2, cz - 2, Etats.lanterne("lantern", false));
    }

    private void sapin(int x, int z, int h, int sol) {
        b.p.colonne(x, z, sol + 1, sol + h, "spruce_log[axis=y]");
        for (int i = 2; i <= h; i++) {
            double rr = Math.max(0.6, (h - i) * 0.45);
            if (i % 2 == 0 || i == h) {
                b.p.disque(x, z, sol + i, rr, Etats.feuilles("spruce_leaves"));
                if (rr >= 1) {
                    b.p.disque(x, z, sol + i + 1, rr - 0.8, "snow[layers=2]");
                }
            }
        }
        b.bloc(x, sol + h + 1, z, Etats.feuilles("spruce_leaves"));
        b.bloc(x, sol + h + 2, z, "snow[layers=3]");
    }

    // ════════════════════════════════════════════════════════════
    //  Les points
    // ════════════════════════════════════════════════════════════

    private void points() {
        int y = Y_PLANCHER;
        // un départ dans chaque voiture (sauf la locomotive), dans la gare, sur le quai et dans la plaine
        int[][] voitures = {{1, 5, 0}, {2, 4, 0}, {3, 3, 1}, {4, 7, 2}, {5, 3, 2}, {6, 7, 0}, {7, 3, 0}, {8, 8, 0}};
        for (int[] v : voitures) {
            b.depart(x0(v[0]) + v[1], y, v[2], v[0] % 2 == 0 ? 90 : -90);
        }
        b.depart(-60, Y_QUAI, 8, 0); // (la cabine de la locomotive est trop petite pour un départ)
        b.depart(-20, Y_QUAI, 20, 0);
        b.depart(18, Y_QUAI, 20, 180);
        b.depart(0, Y_QUAI, 22, 180);
        b.depart(-40, Y_QUAI, 8, 0);
        b.depart(40, Y_QUAI, 8, 0);
        b.depart(-20, Y_GARE_ETAGE, 20, 90);
        for (int[] p : DEPARTS_PLAINE) {
            b.depart(p[0], Y_PLAINE, p[1], 180);
        }
        // l'or : dans les voitures, sur le quai, dans la gare, dans la plaine, sur le toit
        for (int i = 1; i < VOITURES; i++) {
            b.or(x0(i) + 1, y, i == 4 || i == 5 ? 2 : i % 2 == 0 ? -1 : 1);
            b.or(x0(i) + 10, y, i % 2 == 0 ? 1 : -1);
        }
        b.or(x0(0) + 9, y, 1);
        int[][] quai = {{-60, 8}, {-35, 6}, {-12, 9}, {8, 6}, {27, 8}, {50, 6}, {63, 9}};
        for (int[] o : quai) {
            b.or(o[0], Y_QUAI, o[1]);
        }
        int[][] gare = {{-26, 16}, {-14, 23}, {-5, 15}, {6, 23}, {13, 15}, {22, 21}, {27, 16}};
        for (int[] o : gare) {
            b.or(o[0], Y_QUAI, o[1]);
        }
        int[][] etage = {{-25, 20}, {-12, 16}, {0, 16}, {13, 21}, {22, 15}};
        for (int[] o : etage) {
            b.or(o[0], Y_GARE_ETAGE, o[1]);
        }
        for (int[] o : OR_PLAINE) {
            b.or(o[0], Y_PLAINE, o[1]);
        }
        b.or(-8, Y_PLAINE + 1, -12); // dans le wagon de marchandises
        b.or(-32, Y_PLAINE + 5, -23); // à l'étage du poste d'aiguillage
        for (int x : new int[]{x0(2) + 6, x0(5) + 6, x0(8) + 4}) {
            b.or(x, Y_TOIT, 0);
        }
    }
}
