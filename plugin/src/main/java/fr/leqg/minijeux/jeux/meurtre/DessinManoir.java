package fr.leqg.minijeux.jeux.meurtre;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

import java.util.SplittableRandom;

/**
 * « Le Manoir du QG » (logique pure) : un grand manoir la nuit, au milieu d'un jardin entouré de haies et de bois. Quatre
 * niveaux reliés par trois escaliers et deux échelles (aucun cul-de-sac : chaque étage a au moins deux accès) :
 * <ul>
 *   <li>la <b>cave</b> (cave à vin, réserve, chaufferie), reliée à la bibliothèque et à la cuisine ;</li>
 *   <li>le <b>rez-de-chaussée</b> : grand hall et son escalier d'honneur, bibliothèque, salle à manger, salle de bal,
 *       cuisine (et son escalier de service) ;</li>
 *   <li>l'<b>étage</b> : chambre bleue, salle de bain, chambre lilas, bureau, salle de billard ;</li>
 *   <li>le <b>grenier</b> sous le toit, par deux échelles ;</li>
 *   <li>le <b>jardin</b> : fontaine, labyrinthe de haies, serre, kiosque, potager, cabane à bois.</li>
 * </ul>
 * Murs invisibles tout autour du jardin (au-dessus des haies) et au-dessus du toit.
 */
final class DessinManoir {

    // les hauteurs (bloc du sol ; les pieds sont un bloc plus haut)
    static final int Y_CAVE = 57;
    static final int Y_RDC = 64;
    static final int Y_ETAGE = 70;
    static final int Y_GRENIER = 75;
    static final int Y_JARDIN = 63;
    // la maison (murs extérieurs)
    static final int X1 = -20;
    static final int X2 = 20;
    static final int Z1 = -13;
    static final int Z2 = 13;
    // le jardin (haies)
    static final int GX = 32;
    static final int GZ = 30;
    static final int Y_PLAFOND = 96;
    /** Jusqu'où va le bois autour du jardin. */
    static final int BOIS = 64;

    private static final String MUR = "calcite";
    private static final String POTEAU = "dark_oak_log[axis=y]";
    private static final String SOCLE = "polished_deepslate";
    private static final String CLOISON = "dark_oak_planks";
    private static final String TUILE = "deepslate_tile_stairs";
    private static final String TUILE_PLEINE = "deepslate_tiles";

    private final Bati b = new Bati();
    private final SplittableRandom r;

    private DessinManoir(long graine) {
        this.r = new SplittableRandom(graine ^ 0x4D414E4F4952L);
    }

    static CarteDessinee dessiner(long graine) {
        DessinManoir d = new DessinManoir(graine);
        d.terrain();
        d.coque();
        d.cave();
        d.rezDeChaussee();
        d.etage();
        d.grenier();
        d.escaliers();
        d.toit();
        d.facades();
        d.jardin();
        d.points();
        d.b.enclos(-GX, Y_JARDIN + 1, -GZ, GX, Y_PLAFOND, GZ);
        d.b.m.relier();
        d.b.orienter(0, 0);
        PlanArene.Point spect = new PlanArene.Point(0.5, 104, 40.5, 180f, 40f);
        return new CarteDessinee(CarteMeurtre.MANOIR, d.b.m, d.b.departs, d.b.or, spect, 18000,
                new int[]{-GX + 1, Y_CAVE + 1, -GZ + 1, GX - 1, Y_PLAFOND - 1, GZ - 1}, d.b.ornements);
    }

    // ════════════════════════════════════════════════════════════
    //  Le terrain et la coque
    // ════════════════════════════════════════════════════════════

    private void terrain() {
        int R = BOIS;
        for (int x = -R; x <= R; x++) {
            for (int z = -R; z <= R; z++) {
                // dehors, le sol ondule doucement (le bois autour) et monte en talus vers le bord : depuis les fenêtres,
                // on voit une forêt qui ferme l'horizon, pas une île au milieu du vide ; dedans, il est plat
                boolean dedans = Math.abs(x) <= GX && Math.abs(z) <= GZ;
                int loin = Math.max(Math.abs(x), Math.abs(z));
                int h = dedans ? 0 : (int) Math.round(1.2 * Math.sin(x * 0.21) + 1.1 * Math.cos(z * 0.17)
                        + Math.max(0, loin - 40) / 3.5);
                int top = Y_JARDIN + Math.max(0, h);
                b.boite(x, Y_CAVE - 2, z, x, top - 1, z, "dirt");
                b.bloc(x, Y_CAVE - 3, z, "stone");
                b.bloc(x, top, z, "grass_block[snowy=false]");
            }
        }
    }

    /** Les fondations, les planchers et les murs extérieurs. */
    private void coque() {
        // fondations pleines (la cave est creusée dedans)
        b.boite(X1, Y_CAVE - 1, Z1, X2, Y_RDC - 1, Z2, "cobbled_deepslate");
        // planchers
        b.sol(X1 + 1, Z1 + 1, X2 - 1, Z2 - 1, Y_RDC, "dark_oak_planks");
        b.sol(X1 + 1, Z1 + 1, X2 - 1, Z2 - 1, Y_ETAGE, "spruce_planks");
        b.sol(X1 + 1, Z1 + 1, X2 - 1, Z2 - 1, Y_GRENIER, "spruce_planks");
        // murs extérieurs
        b.murs(X1, Y_RDC, Z1, X2, Y_GRENIER, Z2, MUR);
        b.p.cadre(X1, Z1, X2, Z2, Y_RDC, SOCLE);
        // poutres des étages
        for (int y : new int[]{Y_ETAGE, Y_GRENIER}) {
            for (int x = X1; x <= X2; x++) {
                b.bloc(x, y, Z1, "stripped_dark_oak_log[axis=x]");
                b.bloc(x, y, Z2, "stripped_dark_oak_log[axis=x]");
            }
            for (int z = Z1; z <= Z2; z++) {
                b.bloc(X1, y, z, "stripped_dark_oak_log[axis=z]");
                b.bloc(X2, y, z, "stripped_dark_oak_log[axis=z]");
            }
        }
        // poteaux
        for (int x : POTEAUX_X) {
            b.p.colonne(x, Z1, Y_RDC + 1, Y_GRENIER - 1, POTEAU);
            b.p.colonne(x, Z2, Y_RDC + 1, Y_GRENIER - 1, POTEAU);
        }
        for (int z : POTEAUX_Z) {
            b.p.colonne(X1, z, Y_RDC + 1, Y_GRENIER - 1, POTEAU);
            b.p.colonne(X2, z, Y_RDC + 1, Y_GRENIER - 1, POTEAU);
        }
        // fenêtres de chaque travée, aux deux étages
        for (int y : new int[]{Y_RDC + 2, Y_ETAGE + 2}) {
            for (int i = 0; i + 1 < POTEAUX_X.length; i++) {
                int[] f = fenetre(POTEAUX_X[i], POTEAUX_X[i + 1]);
                if (f == null) {
                    continue;
                }
                String v = (i == 2 || i == 3) && y == Y_ETAGE + 2 ? "light_blue_stained_glass_pane" : "glass_pane";
                b.boite(f[0], y, Z1, f[1], y + 1, Z1, v);
                b.boite(f[0], y, Z2, f[1], y + 1, Z2, v);
                // rebords
                for (int x = f[0]; x <= f[1]; x++) {
                    b.bloc(x, y - 1, Z1 - 1, Etats.escalier("dark_oak_stairs", "south", true));
                    b.bloc(x, y - 1, Z2 + 1, Etats.escalier("dark_oak_stairs", "north", true));
                }
            }
            for (int i = 0; i + 1 < POTEAUX_Z.length; i++) {
                int[] f = fenetre(POTEAUX_Z[i], POTEAUX_Z[i + 1]);
                if (f == null) {
                    continue;
                }
                b.boite(X1, y, f[0], X1, y + 1, f[1], "glass_pane");
                b.boite(X2, y, f[0], X2, y + 1, f[1], "glass_pane");
                for (int z = f[0]; z <= f[1]; z++) {
                    b.bloc(X1 - 1, y - 1, z, Etats.escalier("dark_oak_stairs", "east", true));
                    b.bloc(X2 + 1, y - 1, z, Etats.escalier("dark_oak_stairs", "west", true));
                }
            }
        }
        // la façade sud : les fenêtres du milieu encadrent l'entrée
        b.boite(-4, Y_RDC + 2, Z2, -3, Y_RDC + 3, Z2, "glass_pane");
        b.boite(3, Y_RDC + 2, Z2, 4, Y_RDC + 3, Z2, "glass_pane");
        b.boite(-4, Y_RDC + 2, Z1, -3, Y_RDC + 3, Z1, "glass_pane");
        b.boite(3, Y_RDC + 2, Z1, 4, Y_RDC + 3, Z1, "glass_pane");
    }

    static final int[] POTEAUX_X = {-20, -14, -7, 7, 14, 20};
    static final int[] POTEAUX_Z = {-13, -7, 0, 7, 13};

    /** La fenêtre au milieu d'une travée entre deux poteaux : {début, fin}, ou null (travée du milieu). */
    private static int[] fenetre(int a, int c) {
        int len = c - a - 1;
        if (len > 10) {
            return null;
        }
        int w = len >= 5 ? 3 : 2;
        int s = a + 1 + (len - w) / 2;
        return new int[]{s, s + w - 1};
    }

    // ════════════════════════════════════════════════════════════
    //  La cave
    // ════════════════════════════════════════════════════════════

    private void cave() {
        int y = Y_CAVE;
        b.vider(X1 + 1, y + 1, Z1 + 1, X2 - 1, y + 5, Z2 - 1);
        b.sol(X1 + 1, Z1 + 1, X2 - 1, Z2 - 1, y, "stone_bricks");
        b.sol(X1 + 1, Z1 + 1, X2 - 1, Z2 - 1, y + 6, "spruce_planks"); // le plafond (sous le plancher du rez-de-chaussée)
        // les murs de la cave
        b.murs(X1, y, Z1, X2, y + 6, Z2, "deepslate_bricks");
        // dalles usées au sol
        for (int x = X1 + 1; x < X2; x++) {
            for (int z = Z1 + 1; z < Z2; z++) {
                int k = r.nextInt(10);
                if (k == 0) {
                    b.bloc(x, y, z, "cracked_stone_bricks");
                } else if (k == 1) {
                    b.bloc(x, y, z, "mossy_stone_bricks");
                } else if (k == 2) {
                    b.bloc(x, y, z, "cobblestone");
                }
            }
        }
        // les cloisons, avec leurs passages
        b.mur(-7, Z1 + 1, -7, Z2 - 1, y + 1, y + 5, "deepslate_bricks");
        b.mur(7, Z1 + 1, 7, Z2 - 1, y + 1, y + 5, "deepslate_bricks");
        b.passage(-7, -1, -7, 0, y + 1, 3);
        b.passage(-7, 8, -7, 9, y + 1, 3);
        b.passage(7, -1, 7, 0, y + 1, 3);
        b.passage(7, -9, 7, -8, y + 1, 3);
        for (int[] a : new int[][]{{-7, -1}, {-7, 8}, {7, -1}, {7, -9}}) {
            b.bloc(a[0], y + 4, a[1], "stone_brick_slab[type=top,waterlogged=false]");
            b.bloc(a[0], y + 4, a[1] + 1, "stone_brick_slab[type=top,waterlogged=false]");
        }
        // voûtes : des arcs de pierre au plafond tous les quatre blocs
        for (int z = Z1 + 3; z < Z2; z += 4) {
            for (int x = X1 + 1; x < X2; x++) {
                if (x != -7 && x != 7) {
                    b.bloc(x, y + 5, z, "stone_bricks");
                }
            }
        }
        // ── la cave à vin (ouest) : des rangées de tonneaux couchés ──
        for (int z : new int[]{-7, -3, 1, 5, 9}) {
            for (int x = -18; x <= -13; x++) {
                b.bloc(x, y + 1, z, "barrel[facing=" + (z < 0 ? "south" : "north") + ",open=false]");
                b.bloc(x, y + 2, z, "barrel[facing=" + (z < 0 ? "south" : "north") + ",open=false]");
                if ((x & 1) == 0) {
                    b.bloc(x, y + 3, z, "spruce_slab[type=bottom,waterlogged=false]");
                }
            }
        }
        b.bloc(-19, y + 1, -10, "barrel[facing=up,open=false]");
        b.bloc(-19, y + 1, 11, "barrel[facing=up,open=false]");
        b.bloc(-18, y + 1, 11, "barrel[facing=up,open=false]");
        b.table(-11, y, 6, "spruce");
        b.bougies(-11, y + 3, 6, "white", 3);
        b.chaise(-12, y, 6, "spruce", "east");
        // ── la réserve (milieu) : piliers, caisses, vieux meubles ──
        for (int z = -9; z <= 9; z += 6) {
            b.p.colonne(-3, z, y + 1, y + 5, "stone_bricks");
            b.p.colonne(3, z, y + 1, y + 5, "stone_bricks");
        }
        caisses(-6, y, -11);
        caisses(4, y, 10);
        caisses(-6, y, 10);
        b.bloc(5, y + 1, -11, "white_wool");
        b.bloc(5, y + 2, -11, "white_carpet");
        b.bloc(6, y + 1, -11, "white_wool");
        b.bloc(-1, y + 1, 11, "jukebox[has_record=false]");
        b.bloc(0, y + 1, 11, "note_block[instrument=harp,note=0,powered=false]");
        // ── la chaufferie (est) : chaudière de cuivre, tuyaux, fours ──
        b.p.cylindre(14, -6, y + 1, y + 4, 2.2, "waxed_cut_copper");
        b.p.disque(14, -6, y + 5, 1.5, "waxed_copper_block");
        b.bloc(14, y + 1, -9, "iron_bars");
        b.bloc(14, y + 2, -9, "blast_furnace[facing=north,lit=true]");
        for (int x = 9; x <= 18; x++) {
            b.bloc(x, y + 5, -11, "waxed_copper_grate");
        }
        for (int z = -11; z <= -4; z++) {
            b.bloc(18, y + 4, z, "lightning_rod[facing=south,powered=false,waterlogged=false]");
        }
        b.bloc(19, y + 1, 2, "furnace[facing=west,lit=true]");
        b.bloc(19, y + 1, 3, "blast_furnace[facing=west,lit=true]");
        b.bloc(19, y + 1, 4, "furnace[facing=west,lit=true]");
        b.boite(17, y + 1, 6, 19, y + 1, 8, "coal_block");
        b.bloc(18, y + 2, 7, "coal_block");
        b.bloc(10, y + 1, 4, "anvil[facing=north]");
        b.bloc(10, y + 1, 7, "grindstone[face=floor,facing=north]");
        // lumières
        for (int[] l : new int[][]{{-15, -10}, {-15, 3}, {-10, -1}, {0, -6}, {0, 6}, {12, 1}, {16, -1}, {11, 10}}) {
            b.suspension(l[0], y + 6, l[1], 1, "lantern");
        }
    }

    private void caisses(int x, int y, int z) {
        b.bloc(x, y + 1, z, "spruce_planks");
        b.bloc(x + 1, y + 1, z, "barrel[facing=up,open=false]");
        b.bloc(x, y + 2, z, Etats.trappe("spruce_trapdoor", "north", false, false));
        b.bloc(x + 1, y + 2, z, "hay_block[axis=y]");
    }

    // ════════════════════════════════════════════════════════════
    //  Le rez-de-chaussée
    // ════════════════════════════════════════════════════════════

    private void rezDeChaussee() {
        int y = Y_RDC;
        int h = Y_ETAGE - 1;
        // cloisons
        b.mur(-7, Z1 + 1, -7, Z2 - 1, y + 1, h, CLOISON);
        b.mur(7, Z1 + 1, 7, Z2 - 1, y + 1, h, CLOISON);
        b.mur(X1 + 1, 0, -8, 0, y + 1, h, CLOISON);
        b.mur(8, -2, X2 - 1, -2, y + 1, h, CLOISON);
        // passages et portes
        b.passage(-7, -4, -7, -3, y + 1, 3);
        b.porteDouble(-7, y + 1, -4, "dark_oak", "west", false, true);
        b.passage(-7, 7, -7, 8, y + 1, 3);
        b.porteDouble(-7, y + 1, 7, "dark_oak", "west", false, true);
        b.passage(7, -8, 7, -6, y + 1, 3);
        b.passage(7, 6, 7, 7, y + 1, 3);
        b.porteDouble(7, y + 1, 6, "spruce", "east", false, true);
        b.passage(-14, 0, -13, 0, y + 1, 3);
        b.porteDouble(-14, y + 1, 0, "dark_oak", "south", true, true);
        b.passage(16, -2, 17, -2, y + 1, 3);
        // portes extérieures
        b.passage(-1, Z2, 1, Z2, y + 1, 3);
        b.passage(-1, Z1, 1, Z1, y + 1, 3);
        b.passage(X1, -5, X1, -4, y + 1, 3);
        b.porteDouble(X1, y + 1, -5, "dark_oak", "east", false, true);
        b.passage(-11, Z2, -10, Z2, y + 1, 3);
        b.porteDouble(-11, y + 1, Z2, "dark_oak", "north", true, true);
        b.passage(X2, 9, X2, 10, y + 1, 3);
        b.porteDouble(X2, y + 1, 9, "spruce", "west", false, true);
        b.passage(10, Z1, 11, Z1, y + 1, 3);
        b.passage(16, Z1, 17, Z1, y + 1, 3);
        b.porteDouble(10, y + 1, Z1, "birch", "south", true, true);
        b.porteDouble(16, y + 1, Z1, "birch", "south", true, true);
        hall(y);
        bibliotheque(y);
        salleAManger(y);
        salleDeBal(y);
        cuisine(y);
    }

    private void hall(int y) {
        // les murs du hall : du calcaire blanc et des poteaux de chêne noir, comme la façade (plus un couloir sombre)
        for (int x : new int[]{-7, 7}) {
            for (int z = Z1 + 1; z <= Z2 - 1; z++) {
                for (int yy = y + 1; yy <= Y_ETAGE - 1; yy++) {
                    if (b.m.est(x, yy, z, CLOISON)) {
                        boolean poteau = Math.floorMod(z, 4) == 0;
                        b.bloc(x, yy, z, yy == y + 1 ? SOCLE : yy == Y_ETAGE - 1 ? "stripped_dark_oak_log[axis=z]"
                                : poteau ? POTEAU : MUR);
                    }
                }
            }
        }
        // deux portraits de chaque côté de l'escalier
        b.tableau(-6, y + 3, 1, "east", "graham");
        b.tableau(-6, y + 3, 5, "east", "wanderer");
        b.tableau(6, y + 3, 1, "west", "kebab");
        b.tableau(6, y + 3, 5, "west", "alban");
        // sol en damier de pierre polie, tapis rouge de la porte à l'escalier
        b.damier(-6, Z1 + 1, 6, Z2 - 1, y, "polished_andesite", "polished_deepslate");
        for (int z = 7; z <= 12; z++) {
            b.bloc(-1, y + 1, z, "red_carpet");
            b.bloc(0, y + 1, z, "red_carpet");
            b.bloc(1, y + 1, z, "red_carpet");
        }
        for (int z = 1; z <= 6; z++) {
            int yy = y + 1 + (6 - z);
            b.bloc(-2, yy + 1, z, "dark_oak_fence");
            b.bloc(2, yy + 1, z, "dark_oak_fence");
        }
        b.bloc(-2, y + 1, 7, "dark_oak_fence");
        b.bloc(-2, y + 2, 7, Etats.lanterne("lantern", false));
        b.bloc(2, y + 1, 7, "dark_oak_fence");
        b.bloc(2, y + 2, 7, Etats.lanterne("lantern", false));
        // colonnes
        for (int[] c : new int[][]{{-5, 11}, {5, 11}, {-5, -3}, {5, -3}, {-5, -11}, {5, -11}}) {
            b.p.colonne(c[0], c[1], y + 1, Y_ETAGE - 1, "quartz_pillar[axis=y]");
        }
        b.lustre(0, Y_ETAGE, -7, 1, "dark_oak");
        b.lustre(0, Y_ETAGE, 10, 0, "dark_oak");
        // grand tableau du QG au mur du fond : une bannière bleue entre deux plantes
        b.bloc(0, y + 3, Z1 + 1, Etats.banniereMurale("light_blue", "south"));
        b.bloc(-2, y + 3, Z1 + 1, Etats.banniereMurale("purple", "south"));
        b.bloc(2, y + 3, Z1 + 1, Etats.banniereMurale("white", "south"));
        b.planteHaute(-6, y, 12);
        b.planteHaute(6, y, 12);
        b.planteHaute(-6, y, -12);
        b.planteHaute(6, y, -12);
        // banquettes contre les murs
        b.fauteuil(-6, y, 3, "dark_oak", "east", "spruce");
        b.fauteuil(6, y, 3, "dark_oak", "west", "spruce");
        b.table(-6, y, -7, "dark_oak");
        b.pot(-6, y + 3, -7, "red_tulip");
        b.table(6, y, -9, "dark_oak");
        b.pot(6, y + 3, -9, "blue_orchid");
    }

    private void bibliotheque(int y) {
        b.parquet(X1 + 1, Z1 + 1, -8, -1, y, "spruce_planks", "stripped_spruce_wood[axis=y]", true);
        // étagères le long des murs (sauf portes et fenêtres hautes)
        b.bibliotheque(X1 + 1, Z1 + 1, X1 + 1, -7, y, 3, "east");
        b.bibliotheque(X1 + 1, -3, X1 + 1, -2, y, 3, "east");
        b.bibliotheque(-18, Z1 + 1, -16, Z1 + 1, y, 4, "south");
        b.bibliotheque(-12, Z1 + 1, -11, Z1 + 1, y, 4, "south");
        // étagères au milieu, en îlots (on tourne autour)
        b.bibliotheque(-16, -9, -14, -9, y, 3, "south");
        b.bibliotheque(-16, -5, -14, -5, y, 3, "north");
        b.p.colonne(-17, -7, y + 1, y + 2, "spruce_planks");
        b.bloc(-17, y + 3, -7, Etats.lanterne("lantern", false));
        // coin lecture : tapis, fauteuils, cheminée
        b.tapis(-18, -4, -15, -2, y, "red", "brown");
        b.cheminee(-12, y, -2, "north", 4, "bricks");
        b.fauteuil(-13, y, -4, "spruce", "south", "spruce");
        b.fauteuil(-10, y, -4, "spruce", "south", "spruce");
        b.table(-17, y, -3, "spruce");
        b.bloc(-17, y + 3, -3, "lectern[facing=east,has_book=true,powered=false]");
        b.bloc(-12, y + 1, -11, "lectern[facing=south,has_book=true,powered=false]");
        // l'escalier de la cave : garde-corps
        for (int z = -8; z <= -6; z++) {
            b.bloc(-11, y + 1, z, "spruce_fence");
            b.bloc(-8, y + 1, z, "spruce_fence");
        }
        b.bloc(-10, y + 1, -9, "spruce_fence");
        b.bloc(-9, y + 1, -9, "spruce_fence");
        b.lustre(-14, Y_ETAGE, -7, 1, "spruce");
        b.suspension(-10, Y_ETAGE, -2, 1, "lantern");
    }

    private void salleAManger(int y) {
        b.parquet(X1 + 1, 1, -8, Z2 - 1, y, "dark_oak_planks", "stripped_dark_oak_wood[axis=y]", false);
        b.tapis(-17, 4, -10, 9, y, "red", "yellow");
        // la longue table et ses chaises
        b.longueTable(-16, 6, -11, 7, y, "dark_oak_slab");
        for (int x = -16; x <= -11; x++) {
            b.chaise(x, y, 5, "dark_oak", "south");
            b.chaise(x, y, 8, "dark_oak", "north");
            if ((x & 1) == 0) {
                b.bougies(x, y + 2, 6, "white", 2 + (x & 2) / 2);
            } else {
                b.bougies(x, y + 2, 7, "white", 1);
            }
        }
        b.chaise(-17, y, 6, "dark_oak", "east");
        b.chaise(-10, y, 7, "dark_oak", "west");
        b.lustre(-14, Y_ETAGE, 6, 1, "dark_oak");
        // buffets contre le mur ouest
        for (int z = 3; z <= 10; z++) {
            if (z == 6 || z == 7) {
                continue;
            }
            b.bloc(X1 + 1, y + 1, z, "barrel[facing=east,open=false]");
            b.bloc(X1 + 1, y + 2, z, Etats.dalle("dark_oak_slab", "bottom"));
        }
        b.pot(X1 + 1, y + 3, 4, "white_tulip");
        b.pot(X1 + 1, y + 3, 9, "allium");
        b.cheminee(X1 + 1, y, 6, "east", 4, "deepslate_bricks");
        b.planteHaute(-8, y, 12);
        b.planteHaute(-19, y, 12);
    }

    private void salleDeBal(int y) {
        b.damier(8, Z1 + 1, X2 - 1, -3, y, "smooth_quartz", "polished_blackstone");
        // colonnes et lustres
        for (int x = 10; x <= 17; x += 7) {
            for (int z = -10; z <= -5; z += 5) {
                b.p.colonne(x, z, y + 1, Y_ETAGE - 1, "quartz_pillar[axis=y]");
                b.bloc(x, Y_ETAGE - 1, z, "chiseled_quartz_block");
            }
        }
        b.lustre(11, Y_ETAGE, -8, 1, "birch");
        b.lustre(15, Y_ETAGE, -8, 1, "birch");
        // l'estrade (une marche, du chêne noir) et le piano à queue, noir, avec son clavier
        b.boite(18, y + 1, -9, X2 - 1, y + 1, -4, "dark_oak_planks");
        for (int z = -9; z <= -4; z++) {
            b.m.poserSiVide(17, y + 1, z, Etats.escalier("dark_oak_stairs", "east", false));
        }
        b.boite(19, y + 2, -8, 19, y + 2, -6, "black_concrete");
        b.bloc(19, y + 3, -8, "black_carpet");
        b.bloc(19, y + 3, -7, "white_carpet");
        b.bloc(19, y + 3, -6, "black_carpet");
        b.bloc(19, y + 2, -5, "note_block[instrument=harp,note=12,powered=false]");
        b.bloc(19, y + 3, -5, Etats.bougies("white_candle", 3, true));
        b.chaise(18, y + 1, -7, "dark_oak", "east");
        b.bloc(18, y + 2, -9, "potted_white_tulip");
        // des chaises dorées (bouleau) le long des murs
        for (int x = 9; x <= 15; x += 3) {
            b.chaise(x, y, -3, "birch", "north");
        }
        for (int x : new int[]{11, 12, 14, 15}) {
            b.chaise(x, y, Z1 + 1, "birch", "south");
        }
        // des tableaux au mur de la cuisine (pas de miroir dans Minecraft : une vitre ouvrirait sur la cuisine)
        b.tableau(11, y + 3, -3, "north", "baroque");
        b.tableau(14, y + 3, -3, "north", "humble");
        b.planteHaute(8, y, -12);
        b.planteHaute(X2 - 1, y, -3);
        b.bloc(8, y + 3, -3, Etats.lanterne("lantern", false));
        b.bloc(8, y + 2, -3, "birch_fence");
        b.bloc(8, y + 1, -3, "birch_fence");
    }

    private void cuisine(int y) {
        b.damier(8, -1, X2 - 1, Z2 - 1, y, "smooth_stone", "polished_diorite");
        // le plan de travail le long du mur ouest (cloison du hall) et du mur sud
        for (int z = 0; z <= 4; z++) {
            String s = switch (z) {
                case 0 -> "smoker[facing=east,lit=true]";
                case 1 -> "furnace[facing=east,lit=false]";
                case 2 -> "water_cauldron[level=3]";
                case 3 -> "crafting_table";
                default -> "barrel[facing=east,open=false]";
            };
            b.bloc(8, y + 1, z, s);
        }
        for (int x = 8; x <= 12; x++) {
            b.bloc(x, y + 1, Z2 - 1, x == 10 ? "water_cauldron[level=3]" : "barrel[facing=north,open=false]");
            b.bloc(x, y + 3, Z2 - 1, Etats.trappe("spruce_trapdoor", "north", true, false));
        }
        b.bloc(8, y + 3, 1, "iron_bars");
        b.bloc(8, y + 3, 0, "iron_bars");
        // îlot central
        b.boite(10, y + 1, 1, 11, y + 1, 3, "polished_andesite");
        b.bloc(10, y + 2, 2, "cake[bites=0]");
        b.bloc(11, y + 2, 1, "potted_fern");
        b.bloc(11, y + 2, 3, Etats.bougies("candle", 1, true));
        b.p.colonne(16, 1, y + 1, y + 2, "spruce_fence");
        // l'escalier de la cave : garde-corps
        for (int z = 6; z <= 8; z++) {
            b.bloc(12, y + 1, z, "spruce_fence");
            b.bloc(15, y + 1, z, "spruce_fence");
        }
        b.bloc(13, y + 1, 9, "spruce_fence");
        b.bloc(14, y + 1, 9, "spruce_fence");
        // jambons et herbes au plafond
        for (int x = 9; x <= 15; x += 3) {
            b.suspension(x, Y_ETAGE, 10, 1, "lantern");
        }
        b.suspension(12, Y_ETAGE, 0, 2, "lantern");
        b.bloc(16, y + 1, 11, "barrel[facing=up,open=false]");
        b.bloc(17, y + 1, 11, "hay_block[axis=y]");
        b.bloc(16, y + 2, 11, "melon");
        b.bloc(17, y + 2, 11, "carved_pumpkin[facing=north]");
    }

    // ════════════════════════════════════════════════════════════
    //  L'étage
    // ════════════════════════════════════════════════════════════

    private void etage() {
        int y = Y_ETAGE;
        int h = Y_GRENIER - 1;
        b.mur(-7, Z1 + 1, -7, Z2 - 1, y + 1, h, CLOISON);
        b.mur(7, Z1 + 1, 7, Z2 - 1, y + 1, h, CLOISON);
        b.mur(X1 + 1, -4, -8, -4, y + 1, h, "birch_planks");
        b.mur(X1 + 1, 3, -8, 3, y + 1, h, "birch_planks");
        b.mur(8, -5, X2 - 1, -5, y + 1, h, "birch_planks");
        // passages
        b.passage(-7, -9, -7, -8, y + 1, 3);
        b.passage(-7, -1, -7, 0, y + 1, 3);
        b.passage(-7, 7, -7, 8, y + 1, 3);
        b.passage(7, -9, 7, -8, y + 1, 3);
        b.passage(7, 0, 7, 1, y + 1, 3);
        b.passage(7, 9, 7, 10, y + 1, 3);
        b.passage(-12, -4, -11, -4, y + 1, 3);
        b.passage(-15, 3, -14, 3, y + 1, 3);
        b.passage(14, -5, 15, -5, y + 1, 3);
        b.porteDouble(-7, y + 1, -9, "birch", "west", false, true);
        b.porteDouble(-7, y + 1, 7, "birch", "west", false, true);
        b.porteDouble(7, y + 1, -9, "birch", "east", false, true);
        b.porte(-12, y + 1, -4, "birch", "north", true, false);
        b.porte(-11, y + 1, -4, "birch", "north", true, true);
        // les cloisons des chambres : un lambris de sapin en bas, du papier peint au-dessus (une couleur par pièce)
        lambris(X1 + 1, -4, -8, -4, y, "light_blue_terracotta");
        lambris(X1 + 1, 3, -8, 3, y, "purple_terracotta");
        lambris(8, -5, X2 - 1, -5, y, "green_terracotta");
        // le palier de l'escalier d'honneur : garde-corps autour du trou
        for (int z = 2; z <= 4; z++) {
            b.bloc(-2, y + 1, z, "dark_oak_fence");
            b.bloc(2, y + 1, z, "dark_oak_fence");
        }
        for (int x = -2; x <= 2; x++) {
            b.bloc(x, y + 1, 5, "dark_oak_fence");
        }
        // le palier de l'escalier de service (dans la salle de billard)
        for (int z = 3; z <= 7; z++) {
            b.bloc(16, y + 1, z, "spruce_fence");
            b.bloc(19, y + 1, z, "spruce_fence");
        }
        b.bloc(17, y + 1, 3, "spruce_fence");
        b.bloc(18, y + 1, 3, "spruce_fence");
        couloir(y);
        chambreBleue(y);
        salleDeBain(y);
        chambreLilas(y);
        bureau(y);
        billard(y);
        // les échelles du grenier (dans le couloir)
        b.echelle(-6, -7, y + 1, Y_GRENIER, "east");
        b.echelle(6, 7, y + 1, Y_GRENIER, "west");
    }

    /** Un lambris sur une cloison (selon x) : seulement là où il y a du mur (les portes restent). */
    private void lambris(int x1, int z1, int x2, int z2, int y, String papier) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                for (int yy = y + 1; yy <= Y_GRENIER - 1; yy++) {
                    if (b.m.est(x, yy, z, "birch_planks")) {
                        b.bloc(x, yy, z, yy == y + 1 ? "stripped_spruce_log[axis=" + (x1 == x2 ? "z" : "x") + "]"
                                : yy == Y_GRENIER - 1 ? "stripped_dark_oak_log[axis=" + (x1 == x2 ? "z" : "x") + "]"
                                : papier);
                    }
                }
            }
        }
    }

    /** Une lampe de chevet : une lanterne sur un pied de barrière. */
    private void lampe(int x, int y, int z) {
        b.bloc(x, y + 1, z, "spruce_fence");
        b.bloc(x, y + 2, z, Etats.lanterne("lantern", false));
    }

    /** Une commode de deux tiroirs (tonneaux tournés vers la pièce) et un pot dessus. */
    private void commode(int x, int y, int z, String face, String pot) {
        boolean leLongDeX = Etats.dx(face) == 0;
        b.bloc(x, y + 1, z, "barrel[facing=" + face + ",open=false]");
        b.bloc(x + (leLongDeX ? 1 : 0), y + 1, z + (leLongDeX ? 0 : 1), "barrel[facing=" + face + ",open=false]");
        b.bloc(x, y + 2, z, "potted_" + pot);
    }

    private void couloir(int y) {
        b.parquet(-6, Z1 + 1, 6, Z2 - 1, y, "oak_planks", "stripped_oak_wood[axis=y]", false);
        for (int z = -11; z <= 11; z++) {
            if (z >= 1 && z <= 5) {
                continue;
            }
            b.bloc(0, y + 1, z, "light_blue_carpet");
        }
        for (int z = -10; z <= 10; z += 5) {
            b.suspension(0, Y_GRENIER, z == 0 ? -1 : z, 1, "lantern");
        }
        b.planteHaute(-6, y, 12);
        b.planteHaute(6, y, -12);
        b.fauteuil(-6, y, -2, "birch", "east", "birch");
        b.table(6, y, -3, "birch");
        b.pot(6, y + 3, -3, "cornflower");
        // grande fenêtre sur la façade sud, au-dessus de l'entrée
        b.boite(-1, y + 1, Z2, 1, y + 3, Z2, "light_blue_stained_glass_pane");
        b.boite(-1, y + 1, Z1, 1, y + 3, Z1, "glass_pane");
    }

    private void chambreBleue(int y) {
        b.parquet(X1 + 1, Z1 + 1, -8, -5, y, "oak_planks", "stripped_oak_wood[axis=y]", true);
        b.tapis(-17, -11, -12, -7, y, "light_blue", "blue");
        b.lit(-18, y, -9, "light_blue", "west");
        b.lit(-18, y, -10, "light_blue", "west");
        b.bloc(X1 + 1, y + 1, -11, "chiseled_bookshelf[facing=east,slot_0_occupied=true,slot_1_occupied=true,"
                + "slot_2_occupied=false,slot_3_occupied=false,slot_4_occupied=true,slot_5_occupied=false]");
        b.bloc(X1 + 1, y + 2, -11, Etats.lanterne("lantern", false));
        b.bloc(X1 + 1, y + 1, -8, "barrel[facing=east,open=false]");
        b.bloc(X1 + 1, y + 2, -8, "potted_azure_bluet");
        // armoire
        b.boite(-12, y + 1, Z1 + 1, -10, y + 3, Z1 + 1, "spruce_planks");
        for (int x = -12; x <= -10; x++) {
            b.bloc(x, y + 1, Z1 + 2, Etats.trappe("spruce_trapdoor", "south", false, true));
            b.bloc(x, y + 2, Z1 + 2, Etats.trappe("spruce_trapdoor", "south", false, true));
        }
        b.fauteuil(-9, y, -6, "oak", "north", "oak");
        b.suspension(-14, Y_GRENIER, -8, 1, "lantern");
        lampe(X1 + 1, y, -7);
        commode(-16, y, -5, "north", "blue_orchid");
        b.tableau(-15, y + 3, -5, "north", "sea");
        b.tableau(-13, y + 3, -12, "south", "aztec");
    }

    private void salleDeBain(int y) {
        b.damier(X1 + 1, -3, -8, 2, y, "white_concrete", "light_blue_terracotta");
        // la baignoire (chaudrons pleins) et le lavabo
        b.bloc(X1 + 1, y + 1, -2, "water_cauldron[level=3]");
        b.bloc(X1 + 2, y + 1, -2, "water_cauldron[level=3]");
        b.bloc(X1 + 1, y + 1, -3, "smooth_quartz_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]");
        b.bloc(X1 + 1, y + 1, 2, "water_cauldron[level=3]");
        b.bloc(X1 + 1, y + 3, 2, "glass_pane");
        b.bloc(-14, y + 1, 2, "smooth_quartz_slab[type=top,waterlogged=false]");
        b.bloc(-13, y + 1, 2, "water_cauldron[level=3]");
        b.bloc(-12, y + 1, 2, "smooth_quartz_slab[type=top,waterlogged=false]");
        b.bloc(-13, y + 3, 2, "white_stained_glass_pane");
        b.bloc(-9, y + 1, -3, "potted_fern");
        b.bloc(-9, y + 1, 2, "potted_lily_of_the_valley");
        b.suspension(-13, Y_GRENIER, -1, 1, "lantern");
    }

    private void chambreLilas(int y) {
        b.parquet(X1 + 1, 4, -8, Z2 - 1, y, "birch_planks", "stripped_birch_wood[axis=y]", true);
        b.tapis(-17, 6, -11, 11, y, "purple", "magenta");
        b.lit(-18, y, 9, "purple", "west");
        b.lit(-18, y, 8, "purple", "west");
        b.bloc(X1 + 1, y + 1, 10, "barrel[facing=east,open=false]");
        b.bloc(X1 + 1, y + 2, 10, "potted_allium");
        b.bloc(X1 + 1, y + 1, 6, "barrel[facing=east,open=false]");
        b.bloc(X1 + 1, y + 2, 6, Etats.bougies("purple_candle", 3, true));
        // coiffeuse et miroir
        b.bloc(-12, y + 1, Z2 - 1, "birch_planks");
        b.bloc(-11, y + 1, Z2 - 1, "birch_planks");
        b.bloc(-12, y + 2, Z2 - 1, "potted_pink_tulip");
        b.bloc(-11, y + 3, Z2 - 1, "white_stained_glass_pane");
        b.bloc(-11, y + 1, Z2 - 2, Etats.escalier("birch_stairs", "south", false));
        b.fauteuil(-9, y, 5, "birch", "south", "birch");
        b.suspension(-14, Y_GRENIER, 8, 1, "lantern");
        lampe(X1 + 1, y, 11);
        commode(-12, y, 4, "south", "allium");
        b.tableau(-11, y + 3, 4, "south", "sunset");
    }

    private void bureau(int y) {
        b.parquet(8, Z1 + 1, X2 - 1, -6, y, "dark_oak_planks", "stripped_dark_oak_wood[axis=y]", true);
        b.tapis(10, -11, 16, -8, y, "green", "lime");
        // le grand bureau
        b.boite(12, y + 1, -10, 14, y + 1, -10, "dark_oak_planks");
        b.bloc(12, y + 2, -10, "lectern[facing=south,has_book=true,powered=false]");
        b.bloc(14, y + 2, -10, Etats.bougies("green_candle", 2, true));
        b.bloc(13, y + 2, -10, "potted_cactus");
        b.chaise(13, y, -11, "dark_oak", "south");
        b.bibliotheque(15, Z1 + 1, X2 - 1, Z1 + 1, y, 3, "south");
        b.bibliotheque(X2 - 1, -11, X2 - 1, -7, y, 3, "west");
        // la carte du QG au mur : des bannières
        b.bloc(9, y + 2, Z1 + 1, Etats.banniereMurale("light_blue", "south"));
        b.bloc(10, y + 2, Z1 + 1, Etats.banniereMurale("purple", "south"));
        b.bloc(8, y + 1, -6, "barrel[facing=up,open=false]");
        b.bloc(8, y + 2, -6, "potted_birch_sapling");
        b.suspension(12, Y_GRENIER, -8, 1, "lantern");
        lampe(17, y, -6);
        b.tableau(12, y + 3, -6, "north", "courbet");
    }

    private void billard(int y) {
        b.parquet(8, -4, X2 - 1, Z2 - 1, y, "spruce_planks", "stripped_spruce_wood[axis=y]", false);
        // la table de billard : un plateau de chêne noir sur quatre pieds, le tapis vert, les poches noires aux coins
        for (int x = 10; x <= 13; x++) {
            for (int z = -1; z <= 1; z++) {
                boolean coin = (x == 10 || x == 13) && z != 0;
                b.bloc(x, y + 1, z, coin ? "stripped_dark_oak_log[axis=y]" : "dark_oak_slab[type=top,waterlogged=false]");
                b.bloc(x, y + 2, z, coin ? "black_carpet" : "green_carpet");
            }
        }
        b.bloc(11, y + 2, 0, "white_carpet");
        b.bloc(12, y + 2, 0, "red_carpet");
        // le râtelier à queues (des bâtons dans des cadres) et deux tableaux
        for (int x = 10; x <= 13; x++) {
            b.cadre(x, y + 2, -4, "south", "stick");
        }
        b.tableau(17, y + 3, -4, "south", "plant");
        b.tableau(X2 - 1, y + 3, 6, "west", "bomb");
        lampe(X2 - 1, y, 6);
        // bar et tabourets
        for (int z = 8; z <= 11; z++) {
            b.bloc(X2 - 1, y + 1, z, "spruce_planks");
            b.bloc(X2 - 1, y + 2, z, z % 2 == 0 ? "potted_flowering_azalea_bush" : "brewing_stand[has_bottle_0=true,"
                    + "has_bottle_1=false,has_bottle_2=true]");
            b.chaise(X2 - 2, y, z, "spruce", "east");
        }
        b.fauteuil(9, y, 10, "spruce", "south", "spruce");
        b.fauteuil(12, y, 10, "spruce", "south", "spruce");
        b.table(10, y, 11, "spruce");
        b.tapis(9, 8, 13, 11, y, "brown", "orange");
        b.suspension(11, Y_GRENIER, 0, 1, "lantern");
        b.suspension(12, Y_GRENIER, 9, 1, "lantern");
        b.planteHaute(8, y, -4);
    }

    // ════════════════════════════════════════════════════════════
    //  Le grenier et le toit
    // ════════════════════════════════════════════════════════════

    /**
     * Les escaliers, une fois tous les planchers posés (sinon un plancher reboucherait leur trémie) : deux vers la cave
     * (bibliothèque, cuisine), l'escalier d'honneur du hall et l'escalier de service de la cuisine.
     */
    private void escaliers() {
        // bibliothèque → cave : on monte vers le sud, depuis z = -11
        b.escalier(-9, -11, Y_CAVE, "south", 2, 7, "stone_brick_stairs", "stone_bricks");
        // cuisine → cave : on monte vers le nord, depuis z = 11
        b.escalier(13, 11, Y_CAVE, "north", 2, 7, "stone_brick_stairs", "stone_bricks");
        // l'escalier d'honneur : on monte vers le nord
        b.escalier(-1, 6, Y_RDC, "north", 3, 6, "dark_oak_stairs", "dark_oak_planks");
        // l'escalier de service (cuisine → billard)
        b.escalier(18, 2, Y_RDC, "south", 2, 6, "spruce_stairs", "spruce_planks");
        // le grand lustre de l'escalier d'honneur, au-dessus de la trémie
        b.lustre(0, Y_GRENIER, 3, 1, "dark_oak");
    }

    private void grenier() {
        int y = Y_GRENIER;
        // un plancher de lames de sapin et de chêne noir alternées
        b.parquet(X1 + 1, Z1 + 1, X2 - 1, Z2 - 1, y, "spruce_planks", "dark_oak_planks", false);
        // murets sous la pente du toit
        b.mur(X1 + 1, -9, X2 - 1, -9, y + 1, y + 3, "spruce_planks");
        b.mur(X1 + 1, 9, X2 - 1, 9, y + 1, y + 3, "spruce_planks");
        // poutres
        for (int x = X1 + 3; x < X2; x += 5) {
            for (int z = -8; z <= 8; z++) {
                b.bloc(x, y + 6, z, "stripped_spruce_log[axis=z]");
            }
        }
        // les trous des échelles
        b.vider(-6, y, -7, -6, y, -7);
        b.vider(6, y, 7, 6, y, 7);
        // six lanternes pendues aux poutres : on voit d'un bout à l'autre, mais l'ombre reste sous les draps
        for (int[] l : new int[][]{{-17, -3}, {-12, 4}, {-7, -3}, {3, 4}, {8, -3}, {13, 4}}) {
            b.suspension(l[0], y + 6, l[1], 1, "lantern");
        }
        // vieux meubles sous des draps (tonneaux sous la laine blanche), malles couchées, foin
        for (int[] d : new int[][]{{-16, -6}, {-12, 6}, {10, -6}, {16, 5}, {2, -7}, {-3, 6}}) {
            b.bloc(d[0], y + 1, d[1], "barrel[facing=up,open=false]");
            b.bloc(d[0] + 1, y + 1, d[1], "white_wool");
            b.bloc(d[0], y + 2, d[1], "white_carpet");
            b.bloc(d[0] + 1, y + 2, d[1], "white_carpet");
        }
        for (int[] d : new int[][]{{-18, 0}, {18, -2}, {12, 8}, {-9, -8}}) {
            b.bloc(d[0], y + 1, d[1], "barrel[facing=east,open=false]");
            b.bloc(d[0], y + 1, d[1] + 1, "barrel[facing=east,open=false]");
            b.bloc(d[0], y + 2, d[1], Etats.trappe("spruce_trapdoor", "north", false, false));
        }
        b.boite(-19, y + 1, -8, -18, y + 2, -6, "hay_block[axis=y]");
        b.boite(18, y + 1, 6, 19, y + 1, 8, "hay_block[axis=y]");
        b.bloc(-8, y + 1, 1, "bookshelf");
        b.bloc(8, y + 1, -1, "bookshelf");
        b.bloc(8, y + 2, -1, Etats.bougies("candle", 2, true));
        // le cheval à bascule (deux marches de chêne dos à dos, une crinière de trappe)
        b.bloc(-1, y + 1, -3, Etats.escalier("oak_stairs", "east", false));
        b.bloc(0, y + 1, -3, Etats.escalier("oak_stairs", "west", false));
        b.bloc(-1, y + 2, -3, Etats.trappe("dark_oak_trapdoor", "west", false, true));
        // un vieux fauteuil et une lampe à pétrole
        b.bloc(0, y + 1, 2, Etats.escalier("oak_stairs", "north", false));
        b.bloc(1, y + 1, 3, "spruce_fence");
        b.bloc(1, y + 2, 3, Etats.lanterne("lantern", false));
        // le mannequin de couture de la grand-mère
        b.mannequin(5, y, -2, 200f, "white");
        b.mannequin(-14, y, 2, 30f, "purple");
        // des toiles d'araignée dans les coins, au-dessus des têtes
        for (int[] t : new int[][]{{X1 + 1, -8}, {X1 + 1, 8}, {X2 - 1, -8}, {X2 - 1, 8}, {-2, -8}, {13, 8}, {-17, 8}}) {
            b.m.poserSiVide(t[0], y + 4, t[1], "cobweb");
        }
        for (int x = X1 + 3; x < X2; x += 10) {
            b.m.poserSiVide(x, y + 5, -8, "cobweb");
            b.m.poserSiVide(x + 5, y + 5, 8, "cobweb");
        }
        b.bloc(-19, y + 1, 0, Etats.bougies("candle", 2, true));
        b.bloc(19, y + 1, 0, "redstone_wall_torch[facing=west,lit=true]");
    }

    private void toit() {
        // pignon : chaque rangée de tuiles monte d'un bloc vers le faîte (z = 0)
        for (int d = 0; d <= 14; d++) {
            int y = Y_GRENIER + d;
            for (int x = X1 - 1; x <= X2 + 1; x++) {
                if (d == 14) {
                    b.bloc(x, y, 0, "deepslate_tile_slab[type=bottom,waterlogged=false]");
                    b.bloc(x, y - 1, 0, TUILE_PLEINE);
                    continue;
                }
                int zn = -14 + d;
                int zs = 14 - d;
                b.bloc(x, y, zn, Etats.escalier(TUILE, "south", false));
                b.bloc(x, y, zs, Etats.escalier(TUILE, "north", false));
                if (d > 0) {
                    b.bloc(x, y - 1, zn, TUILE_PLEINE);
                    b.bloc(x, y - 1, zs, TUILE_PLEINE);
                }
            }
        }
        for (int z = Z1; z <= Z2; z++) {
            int d = 14 - Math.abs(z);
            for (int y = Y_GRENIER; y <= Y_GRENIER + d - 2; y++) {
                b.bloc(X1, y, z, MUR);
                b.bloc(X2, y, z, MUR);
            }
        }
        // deux lucarnes par pente (nord et sud) : le clair de lune entre dans le grenier
        for (int x : new int[]{-10, -9, 9, 10}) {
            for (int d : new int[]{6, 7}) {
                for (int zz : new int[]{-14 + d, 14 - d}) {
                    b.bloc(x, Y_GRENIER + d, zz, "glass");
                    b.bloc(x, Y_GRENIER + d - 1, zz, "glass");
                }
            }
        }
        // l'œil-de-bœuf des pignons
        for (int x : new int[]{X1, X2}) {
            b.boite(x, Y_GRENIER + 4, -1, x, Y_GRENIER + 6, 1, "light_blue_stained_glass_pane");
            b.bloc(x, Y_GRENIER + 7, 0, "dark_oak_planks");
            b.bloc(x, Y_GRENIER + 3, 0, "dark_oak_planks");
        }
        // les cheminées
        for (int[] c : new int[][]{{-12, -5}, {13, 5}}) {
            int d = 14 - Math.abs(c[1]);
            b.boite(c[0], Y_GRENIER + d - 1, c[1], c[0] + 1, Y_GRENIER + d + 4, c[1] + 1, "bricks");
            b.boite(c[0], Y_GRENIER + d + 5, c[1], c[0] + 1, Y_GRENIER + d + 5, c[1] + 1,
                    "brick_slab[type=bottom,waterlogged=false]");
            b.bloc(c[0], Y_GRENIER + d + 5, c[1], "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]");
        }
        // une petite tour lanterne au faîte, au-dessus de l'entrée
        b.boite(-1, Y_GRENIER + 14, -1, 1, Y_GRENIER + 15, 1, "dark_oak_planks");
        b.bloc(0, Y_GRENIER + 16, 0, Etats.lanterne("soul_lantern", false));
    }

    // ════════════════════════════════════════════════════════════
    //  Les façades (perron, terrasse)
    // ════════════════════════════════════════════════════════════

    private void facades() {
        int y = Y_RDC;
        // le perron (sud) : colonnes, marches, toit-balcon
        b.boite(-4, y, Z2 + 1, 4, y, Z2 + 4, "polished_deepslate");
        for (int x = -4; x <= 4; x++) {
            b.bloc(x, y, Z2 + 5, Etats.escalier("polished_deepslate_stairs", "north", false));
        }
        for (int x : new int[]{-4, 4}) {
            b.p.colonne(x, Z2 + 4, y + 1, Y_ETAGE - 1, "quartz_pillar[axis=y]");
            b.bloc(x, y + 1, Z2 + 1, "potted_blue_orchid");
        }
        b.boite(-5, Y_ETAGE, Z2 + 1, 5, Y_ETAGE, Z2 + 5, "dark_oak_slab[type=bottom,waterlogged=false]");
        for (int x = -5; x <= 5; x++) {
            b.bloc(x, Y_ETAGE + 1, Z2 + 5, "dark_oak_fence");
        }
        b.suspension(0, Y_ETAGE, Z2 + 3, 0, "lantern");
        b.bloc(-2, y + 3, Z2 + 1, Etats.torcheMurale("wall_torch", "south"));
        b.bloc(2, y + 3, Z2 + 1, Etats.torcheMurale("wall_torch", "south"));
        // l'enseigne : « QG » en bannières au-dessus de l'entrée
        b.bloc(0, Y_ETAGE - 1, Z2 + 1, Etats.banniereMurale("light_blue", "south"));
        // la terrasse (nord), devant la salle de bal
        b.boite(-16, y, Z1 - 5, 18, y, Z1 - 1, "stone_bricks");
        b.damier(-16, Z1 - 5, 18, Z1 - 1, y, "stone_bricks", "polished_andesite");
        for (int x = -16; x <= 18; x++) {
            if (Math.abs(x) <= 2 || (x >= 9 && x <= 11)) {
                b.bloc(x, y, Z1 - 6, Etats.escalier("stone_brick_stairs", "south", false));
                continue;
            }
            b.bloc(x, y + 1, Z1 - 5, "stone_brick_wall");
            if (x % 4 == 0) {
                b.bloc(x, y + 2, Z1 - 5, Etats.lanterne("lantern", false));
            }
        }
        for (int z = Z1 - 5; z <= Z1 - 1; z++) {
            b.bloc(-16, y + 1, z, "stone_brick_wall");
            b.bloc(18, y + 1, z, "stone_brick_wall");
        }
        b.bloc(-16, y + 2, Z1 - 3, Etats.lanterne("lantern", false));
        b.bloc(18, y + 2, Z1 - 3, Etats.lanterne("lantern", false));
        // tables de la terrasse
        for (int x : new int[]{-10, -4, 6, 14}) {
            b.table(x, y, Z1 - 3, "spruce");
            b.chaise(x - 1, y, Z1 - 3, "spruce", "east");
            b.chaise(x + 1, y, Z1 - 3, "spruce", "west");
            b.bloc(x, y + 3, Z1 - 3, Etats.bougies("light_blue_candle", 2, true));
        }
        // marches devant les autres portes
        b.bloc(-11, Y_JARDIN + 1, Z2 + 1, Etats.escalier("stone_brick_stairs", "north", false));
        b.bloc(-10, Y_JARDIN + 1, Z2 + 1, Etats.escalier("stone_brick_stairs", "north", false));
        b.bloc(X1 - 1, Y_JARDIN + 1, -5, Etats.escalier("stone_brick_stairs", "east", false));
        b.bloc(X1 - 1, Y_JARDIN + 1, -4, Etats.escalier("stone_brick_stairs", "east", false));
        b.bloc(X2 + 1, Y_JARDIN + 1, 9, Etats.escalier("stone_brick_stairs", "west", false));
        b.bloc(X2 + 1, Y_JARDIN + 1, 10, Etats.escalier("stone_brick_stairs", "west", false));
        // lierre sur les murs
        for (int i = 0; i < 60; i++) {
            int x = X1 + r.nextInt(X2 - X1 + 1);
            int yy = Y_RDC + 1 + r.nextInt(6);
            boolean nord = r.nextBoolean();
            int z = nord ? Z1 - 1 : Z2 + 1;
            if (Math.abs(x) <= 6) {
                continue;
            }
            if (b.m.vide(x, yy, z) && !b.m.vide(x, yy, nord ? Z1 : Z2) && b.m.est(x, yy, nord ? Z1 : Z2, MUR)) {
                b.bloc(x, yy, z, "vine[" + (nord ? "south" : "north") + "=true]");
            }
        }
        // appliques extérieures
        for (int x : new int[]{-17, -10, 10, 17}) {
            b.bloc(x, Y_RDC + 4, Z2 + 1, Etats.torcheMurale("wall_torch", "south"));
            b.bloc(x, Y_RDC + 4, Z1 - 1, Etats.torcheMurale("wall_torch", "north"));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le jardin
    // ════════════════════════════════════════════════════════════

    private void jardin() {
        int y = Y_JARDIN;
        // les haies tout autour (4 blocs), et le bois au-delà
        for (int x = -GX; x <= GX; x++) {
            for (int z = -GZ; z <= GZ; z++) {
                if (Math.abs(x) == GX || Math.abs(z) == GZ) {
                    b.boite(x, y + 1, z, x, y + 4, z, Etats.feuilles("spruce_leaves"));
                }
            }
        }
        // le portail (sud) : fermé, des piliers et des lanternes
        b.vider(-2, y + 1, GZ, 2, y + 4, GZ);
        for (int x = -2; x <= 2; x++) {
            b.bloc(x, y + 1, GZ, "iron_bars");
            b.bloc(x, y + 2, GZ, "iron_bars");
        }
        for (int x : new int[]{-3, 3}) {
            b.boite(x, y + 1, GZ, x, y + 4, GZ, "stone_bricks");
            b.bloc(x, y + 5, GZ, Etats.lanterne("lantern", false));
        }
        bois();
        // allées de gravier
        for (int z = Z2 + 6; z < GZ; z++) {
            for (int x = -1; x <= 1; x++) {
                b.bloc(x, y, z, "gravel");
            }
        }
        for (int x = -GX + 2; x <= GX - 2; x++) {
            for (int z : new int[]{Z2 + 9, Z2 + 10}) {
                if (Math.abs(x) > 4) {
                    b.bloc(x, y, z, "gravel");
                }
            }
        }
        for (int z = -GZ + 2; z <= GZ - 2; z++) {
            for (int x : new int[]{-26, -25, 25, 26}) {
                b.bloc(x, y, z, "gravel");
            }
        }
        for (int x = -GX + 2; x <= GX - 2; x++) {
            for (int z : new int[]{Z1 - 9, Z1 - 8}) {
                b.bloc(x, y, z, "gravel");
            }
        }
        fontaine(0, Z2 + 11);
        // massifs de fleurs aux couleurs du QG
        for (int[] m : new int[][]{{-14, 17}, {14, 17}, {-14, 22}, {14, 22}}) {
            massif(m[0], m[1]);
        }
        arbre(-21, 19, 6);
        arbre(21, 20, 7);
        arbre(-28, -17, 6);
        arbre(28, 8, 5);
        for (int[] l : new int[][]{{-3, 18}, {3, 18}, {-6, 28}, {6, 28}, {-24, 0}, {24, 0}, {-24, -12}, {24, -12},
                {-24, 12}, {24, 12}, {-8, -20}, {8, -20}, {-4, -28}, {4, -28}}) {
            lampadaire(l[0], l[1]);
        }
        for (int[] bc : new int[][]{{-7, 16, 0}, {7, 16, 0}}) {
            fr.leqg.minijeux.monde.maquette.Decor.banc(b.m, bc[0], y, bc[1], "north", "dark_oak");
        }
        jardinFrancais();
        serre(10, -29, 27, -24);
        bordsDuJardin();
        kiosque(0, -26);
        cabane(-29, -8);
        potager();
    }

    /**
     * Les bords du jardin la nuit : des lampadaires le long des haies, côté intérieur (là où il y a la place), et de
     * rares touffes de lichen lumineux sur les haies : personne ne se cache dans un noir total, mais ça reste la nuit.
     */
    private void bordsDuJardin() {
        int y = Y_JARDIN;
        int bx = GX - 2;
        int bz = GZ - 2;
        for (int k = -24; k <= 24; k += 8) {
            lampadaireSiLibre(-bx, k);
            lampadaireSiLibre(bx, k);
            if (Math.abs(k) > 4) {
                lampadaireSiLibre(k, -bz);
                lampadaireSiLibre(k, bz);
            }
        }
        for (int i = -GX + 2; i <= GX - 2; i += 3) {
            lichen(i, GZ - 1, "south", y);
            lichen(i, -GZ + 1, "north", y);
        }
        for (int i = -GZ + 2; i <= GZ - 2; i += 3) {
            lichen(GX - 1, i, "east", y);
            lichen(-GX + 1, i, "west", y);
        }
    }

    private void lampadaireSiLibre(int x, int z) {
        int y = Y_JARDIN;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int yy = y + 1; yy <= y + 5; yy++) {
                    if (!b.m.vide(x + dx, yy, z + dz)) {
                        return;
                    }
                }
                String sol = b.m.id(x + dx, y, z + dz);
                if (sol == null || sol.contains("water") || sol.contains("farmland")) {
                    return;
                }
            }
        }
        lampadaire(x, z);
    }

    /** Une touffe de lichen lumineux sur la haie voisine (côté {@code haie}), une fois sur deux. */
    private void lichen(int x, int z, String haie, int y) {
        if (r.nextInt(2) == 0) {
            return;
        }
        int yy = y + 2 + r.nextInt(2);
        if (b.m.vide(x, yy, z) && b.m.vide(x, y + 1, z) && !b.m.vide(x + Etats.dx(haie), yy, z + Etats.dz(haie))) {
            b.bloc(x, yy, z, "glow_lichen[" + haie + "=true,waterlogged=false]");
        }
    }

    private void bois() {
        for (int i = 0; i < 300; i++) {
            int x = r.nextInt(-BOIS + 2, BOIS - 1);
            int z = r.nextInt(-BOIS + 2, BOIS - 1);
            if (Math.abs(x) <= GX + 2 && Math.abs(z) <= GZ + 2) {
                continue;
            }
            int sol = Y_JARDIN;
            while (!b.m.vide(x, sol + 1, z)) {
                sol++;
            }
            if (r.nextInt(3) == 0) {
                arbre(x, z, 5 + r.nextInt(3), sol);
            } else {
                sapin(x, z, 7 + r.nextInt(5), sol);
            }
        }
    }

    private void arbre(int x, int z, int h) {
        arbre(x, z, h, Y_JARDIN);
    }

    private void arbre(int x, int z, int h, int sol) {
        b.p.colonne(x, z, sol + 1, sol + h, "dark_oak_log[axis=y]");
        b.p.boule(x, sol + h, z, 3.2, 2.4, 3.2, Etats.feuilles("dark_oak_leaves"), true);
        b.p.boule(x + 1, sol + h + 1, z - 1, 2.2, 1.8, 2.2, Etats.feuilles("oak_leaves"), true);
    }

    private void sapin(int x, int z, int h, int sol) {
        b.p.colonne(x, z, sol + 1, sol + h, "spruce_log[axis=y]");
        for (int i = 2; i <= h; i++) {
            double rr = Math.max(0.6, (h - i) * 0.45);
            if (i % 2 == 0 || i == h) {
                b.p.disque(x, z, sol + i, rr, Etats.feuilles("spruce_leaves"));
            }
        }
        b.bloc(x, sol + h + 1, z, Etats.feuilles("spruce_leaves"));
    }

    private void lampadaire(int x, int z) {
        fr.leqg.minijeux.monde.maquette.Decor.lampadaire(b.m, x, Y_JARDIN, z, 3, "dark_oak");
    }

    private void fontaine(int cx, int cz) {
        int y = Y_JARDIN;
        b.p.disque(cx, cz, y, 4.5, "polished_andesite");
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d <= 3.6 && d > 2.6) {
                    b.bloc(cx + dx, y + 1, cz + dz, "stone_brick_wall");
                } else if (d <= 2.6) {
                    b.bloc(cx + dx, y, cz + dz, "water[level=0]");
                    b.bloc(cx + dx, y - 1, cz + dz, "stone_bricks");
                }
            }
        }
        b.p.colonne(cx, cz, y, y + 2, "stone_bricks");
        b.bloc(cx, y + 3, cz, "chiseled_stone_bricks");
        b.bloc(cx, y + 4, cz, Etats.lanterne("soul_lantern", false));
        b.bloc(cx + 1, y + 1, cz, "sea_pickle[pickles=4,waterlogged=true]");
        b.bloc(cx - 1, y + 1, cz, "sea_pickle[pickles=3,waterlogged=true]");
        b.bloc(cx + 1, y, cz, "water[level=0]");
        b.bloc(cx - 1, y, cz, "water[level=0]");
    }

    private void massif(int cx, int cz) {
        String[] fleurs = {"allium", "cornflower", "azure_bluet", "blue_orchid", "white_tulip", "lily_of_the_valley"};
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                b.bloc(cx + dx, Y_JARDIN, cz + dz, "grass_block[snowy=false]");
                b.bloc(cx + dx, Y_JARDIN + 1, cz + dz, fleurs[r.nextInt(fleurs.length)]);
            }
        }
        for (int dx = -4; dx <= 4; dx++) {
            b.bloc(cx + dx, Y_JARDIN + 1, cz - 2, "dark_oak_trapdoor[facing=south,half=bottom,open=false,powered=false,"
                    + "waterlogged=false]");
            b.bloc(cx + dx, Y_JARDIN + 1, cz + 2, "dark_oak_trapdoor[facing=north,half=bottom,open=false,powered=false,"
                    + "waterlogged=false]");
        }
    }

    /**
     * Le jardin à la française (nord-ouest) : des bosquets de haies taillées en damier, séparés par des allées de deux
     * blocs. Toutes les allées se rejoignent : on tourne autour de chaque bosquet (aucun cul-de-sac).
     */
    private void jardinFrancais() {
        for (int x0 = -30; x0 <= -11; x0 += 5) {
            for (int z0 : new int[]{-28, -25}) {
                boolean fleuri = ((x0 / 5 + z0) & 1) == 0;
                b.boite(x0, Y_JARDIN + 1, z0, x0 + 2, Y_JARDIN + 2, z0 + 1, Etats.feuilles("azalea_leaves"));
                if (fleuri) {
                    b.bloc(x0 + 1, Y_JARDIN + 3, z0, Etats.feuilles("flowering_azalea_leaves"));
                }
            }
        }
        // une statue au centre (pierre et lanterne)
        b.bloc(-9, Y_JARDIN + 1, -26, "chiseled_stone_bricks");
        b.bloc(-9, Y_JARDIN + 2, -26, "stone_brick_wall");
        b.bloc(-9, Y_JARDIN + 3, -26, Etats.lanterne("soul_lantern", false));
        for (int x = -31; x <= -8; x++) {
            for (int z = -29; z <= -23; z++) {
                if (b.m.vide(x, Y_JARDIN + 1, z)) {
                    b.bloc(x, Y_JARDIN, z, "dirt_path");
                }
            }
        }
    }

    private void serre(int x1, int z1, int x2, int z2) {
        int y = Y_JARDIN;
        b.sol(x1, z1, x2, z2, y, "mud_bricks");
        b.murs(x1, y + 1, z1, x2, y + 4, z2, "glass");
        b.p.cadre(x1, z1, x2, z2, y + 1, "stripped_birch_log[axis=y]");
        for (int x = x1; x <= x2; x += 4) {
            b.p.colonne(x, z1, y + 1, y + 4, "white_concrete");
            b.p.colonne(x, z2, y + 1, y + 4, "white_concrete");
        }
        // toit de verre en pente douce
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                int dz = Math.min(z - z1, z2 - z);
                b.bloc(x, y + 5 + Math.min(dz, 2), z, "glass");
            }
        }
        b.vider(x1 + 1, y + 1, z1 + 1, x2 - 1, y + 6, z2 - 1);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                int dz = Math.min(z - z1, z2 - z);
                if (dz > 0 && x > x1 && x < x2) {
                    b.bloc(x, y + 5 + Math.min(dz, 2), z, "glass");
                }
            }
        }
        // portes aux deux bouts
        int zm = (z1 + z2) / 2;
        b.passage(x1, zm, x1, zm + 1, y + 1, 3);
        b.passage(x2, zm, x2, zm + 1, y + 1, 3);
        b.porteDouble(x1, y + 1, zm, "birch", "west", false, true);
        b.porteDouble(x2, y + 1, zm, "birch", "east", false, true);
        // bacs de plantes
        for (int x = x1 + 2; x <= x2 - 2; x += 1) {
            for (int z : new int[]{z1 + 1, z2 - 1}) {
                b.bloc(x, y + 1, z, "moss_block");
                String[] pl = {"fern", "flowering_azalea", "azalea", "lily_of_the_valley", "blue_orchid", "allium"};
                b.bloc(x, y + 2, z, pl[r.nextInt(pl.length)]);
            }
        }
        b.bloc((x1 + x2) / 2, y + 1, zm, "potted_red_mushroom");
        b.bloc((x1 + x2) / 2 - 3, y + 1, zm + 1, "decorated_pot[facing=north,cracked=false,waterlogged=false]");
        b.suspension((x1 + x2) / 2, y + 6, zm, 1, "lantern");
    }

    /**
     * Le kiosque du jardin : un pavillon ouvert sur quatre colonnes de chêne noir, un toit en pointe en tuiles d'ardoise
     * comme le manoir, une lanterne pendue, deux bancs tournés vers la table du milieu (on entre par le nord et le sud).
     */
    private void kiosque(int cx, int cz) {
        int y = Y_JARDIN;
        b.p.disque(cx, cz, y, 4.2, "polished_deepslate");
        b.p.disque(cx, cz, y, 2.2, "polished_andesite");
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
            b.p.colonne(cx + c[0], cz + c[1], y + 1, y + 3, "stripped_dark_oak_log[axis=y]");
        }
        // le toit en pointe : chaque anneau monte d'un bloc vers le centre
        for (int d = 4; d >= 1; d--) {
            int yy = y + 4 + (4 - d);
            for (int dx = -d; dx <= d; dx++) {
                for (int dz = -d; dz <= d; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != d) {
                        continue;
                    }
                    String face = Math.abs(dz) >= Math.abs(dx) ? (dz > 0 ? "north" : "south") : (dx > 0 ? "west" : "east");
                    b.bloc(cx + dx, yy, cz + dz, Etats.escalier(TUILE, face, false));
                    if (d < 4) {
                        b.bloc(cx + dx, yy - 1, cz + dz, TUILE_PLEINE);
                    }
                }
            }
        }
        b.bloc(cx, y + 8, cz, TUILE_PLEINE);
        b.bloc(cx, y + 9, cz, "lightning_rod[facing=up,powered=false,waterlogged=false]");
        b.suspension(cx, y + 8, cz, 3, "lantern");
        // les bancs face à face (ouest et est), la table au milieu
        for (int dz = -1; dz <= 1; dz++) {
            b.chaise(cx - 3, y, cz + dz, "dark_oak", "east");
            b.chaise(cx + 3, y, cz + dz, "dark_oak", "west");
        }
        b.table(cx, y, cz, "dark_oak");
        b.bloc(cx, y + 3, cz, Etats.bougies("light_blue_candle", 3, true));
    }

    private void cabane(int cx, int cz) {
        int y = Y_JARDIN;
        b.sol(cx - 2, cz - 3, cx + 2, cz + 3, y, "spruce_planks");
        b.murs(cx - 2, y + 1, cz - 3, cx + 2, y + 3, cz + 3, "spruce_planks");
        for (int z = cz - 4; z <= cz + 4; z++) {
            b.bloc(cx - 3, y + 4, z, Etats.escalier("spruce_stairs", "east", false));
            b.bloc(cx + 3, y + 4, z, Etats.escalier("spruce_stairs", "west", false));
            b.bloc(cx - 2, y + 5, z, Etats.escalier("spruce_stairs", "east", false));
            b.bloc(cx + 2, y + 5, z, Etats.escalier("spruce_stairs", "west", false));
            b.boite(cx - 1, y + 4, z, cx + 1, y + 4, z, "spruce_planks");
            b.bloc(cx - 1, y + 6, z, Etats.escalier("spruce_stairs", "east", false));
            b.bloc(cx + 1, y + 6, z, Etats.escalier("spruce_stairs", "west", false));
            b.bloc(cx, y + 6, z, "spruce_slab[type=bottom,waterlogged=false]");
        }
        // deux portes (on entre par un côté, on sort par l'autre)
        b.passage(cx, cz - 3, cx, cz - 3, y + 1, 2);
        b.passage(cx, cz + 3, cx, cz + 3, y + 1, 2);
        b.porte(cx, y + 1, cz - 3, "spruce", "north", true, false);
        b.porte(cx, y + 1, cz + 3, "spruce", "south", true, false);
        b.bloc(cx + 2, y + 2, cz, "glass_pane");
        b.bloc(cx - 2, y + 2, cz, "glass_pane");
        // le tas de bois et l'établi
        b.boite(cx - 1, y + 1, cz - 2, cx - 1, y + 2, cz - 1, "spruce_log[axis=z]");
        b.bloc(cx + 1, y + 1, cz + 2, "crafting_table");
        b.bloc(cx + 1, y + 1, cz + 1, "smithing_table");
        b.suspension(cx, y + 4, cz, 0, "lantern");
        // bûches dehors
        b.boite(cx + 3, y + 1, cz - 2, cx + 3, y + 2, cz + 2, "oak_log[axis=z]");
    }

    private void potager() {
        int y = Y_JARDIN;
        for (int x = 23; x <= 30; x++) {
            for (int z = 15; z <= 23; z++) {
                if (x == 25 || x == 26) {
                    continue;
                }
                if ((z & 1) == 0) {
                    b.bloc(x, y, z, "coarse_dirt");
                    b.bloc(x, y + 1, z, r.nextBoolean() ? "fern" : "short_grass");
                } else {
                    b.bloc(x, y, z, "rooted_dirt");
                }
            }
        }
        b.bloc(30, y + 1, 14, "composter[level=4]");
        b.bloc(29, y + 1, 14, "composter[level=7]");
        b.bloc(30, y + 1, 24, "hay_block[axis=y]");
        b.bloc(29, y + 1, 24, "hay_block[axis=x]");
        b.bloc(30, y + 2, 24, "carved_pumpkin[facing=west]");
        b.bloc(23, y + 1, 24, "pumpkin");
        b.bloc(24, y + 1, 24, "melon");
        // l'épouvantail
        b.p.colonne(27, 19, y + 1, y + 2, "oak_fence");
        b.bloc(27, y + 3, 19, "hay_block[axis=y]");
        b.bloc(27, y + 4, 19, "carved_pumpkin[facing=west]");
    }

    // ════════════════════════════════════════════════════════════
    //  Les points : départs et or
    // ════════════════════════════════════════════════════════════

    private void points() {
        // départs : un par coin de la carte, tous les étages
        b.depart(-4, Y_RDC, 10, 180);
        b.depart(4, Y_RDC, -8, 0);
        b.depart(-15, Y_RDC, -7, 0);
        b.depart(-13, Y_RDC, 10, 180);
        b.depart(13, Y_RDC, -6, 180);
        b.depart(11, Y_RDC, 9, 0);
        b.depart(-10, Y_CAVE, 3, 0);
        b.depart(11, Y_CAVE, -2, 90);
        b.depart(-14, Y_ETAGE, -7, 0);
        b.depart(-13, Y_ETAGE, 6, 180);
        b.depart(12, Y_ETAGE, -8, 0);
        b.depart(11, Y_ETAGE, 5, 90);
        b.depart(-12, Y_GRENIER, 0, -90);
        b.depart(12, Y_GRENIER, 2, 90);
        b.depart(-7, Y_JARDIN, 20, 0);
        b.depart(10, Y_JARDIN, -20, 180);
        b.depart(-25, Y_JARDIN, 5, -90);
        b.depart(25, Y_JARDIN, -4, 90);
        // l'or : partout, en privilégiant les recoins
        int[][] rdc = {{-3, 10}, {3, -10}, {-5, -1}, {5, 9}, {-18, -10}, {-13, -6}, {-9, -2}, {-18, 2}, {-9, 11},
                {-15, 11}, {10, -11}, {18, -11}, {15, -4}, {9, -7}, {14, 1}, {18, 11}, {9, 8}};
        for (int[] o : rdc) {
            b.or(o[0], Y_RDC, o[1]);
        }
        int[][] cave = {{-18, -11}, {-12, -9}, {-15, -1}, {-15, 7}, {-9, 11}, {-2, -9}, {2, 0}, {-1, 7}, {9, -11},
                {11, 4}, {17, 10}, {17, -3}};
        for (int[] o : cave) {
            b.or(o[0], Y_CAVE, o[1]);
        }
        int[][] etage = {{-4, -10}, {4, 10}, {0, 8}, {-17, -6}, {-9, -11}, {-15, 0}, {-10, -2}, {-17, 4}, {-9, 11},
                {10, -7}, {17, -9}, {9, 3}, {15, 11}, {10, -3}};
        for (int[] o : etage) {
            b.or(o[0], Y_ETAGE, o[1]);
        }
        int[][] grenier = {{-15, -3}, {-4, 4}, {6, -4}, {15, 1}, {-9, 7}};
        for (int[] o : grenier) {
            b.or(o[0], Y_GRENIER, o[1]);
        }
        int[][] jardin = {{-8, 20}, {8, 22}, {-20, 16}, {20, 24}, {-29, -2}, {29, 2}, {-22, -6}, {-26, -15},
                {-15, -22}, {18, -21}, {28, -16}, {27, 21}, {-29, 22}};
        for (int[] o : jardin) {
            b.or(o[0], Y_JARDIN, o[1]);
        }
        b.or(0, Y_RDC, -17); // sur la terrasse

    }
}
