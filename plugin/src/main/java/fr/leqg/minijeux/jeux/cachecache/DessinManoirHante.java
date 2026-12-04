package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

import static fr.leqg.minijeux.jeux.cachecache.Atelier.BIBLIOTHEQUE;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.CHAUDRON;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.CITROUILLE;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.CITROUILLE_LUMINEUSE;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.FOURNEAU;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.LANTERNE_AME;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.POT_CACTUS;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.POT_MORT;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.TONNEAU;

/**
 * « Le Manoir hanté » (logique pure) : un vieux manoir à la tombée de la nuit, éclairé de citrouilles et de lanternes
 * d'âme.
 * <ul>
 *   <li>le <b>manoir</b> au centre, sur trois niveaux et une cave : le hall et son grand escalier, la bibliothèque, la
 *       cuisine, la salle à manger, le salon ; à l'étage, les chambres, la galerie de lecture et la réserve ; le
 *       <b>grenier</b> sous le grand toit ; la <b>cave</b> aux tonneaux sous la cuisine ;</li>
 *   <li>le <b>champ de citrouilles</b> (sud-ouest) et son épouvantail ;</li>
 *   <li>le <b>cimetière</b> (sud-est), ses stèles et sa crypte ;</li>
 *   <li>la <b>serre</b> abandonnée (nord-ouest), pleine de plantes mortes ;</li>
 *   <li>le <b>bûcher</b> (nord-est) : des piles de bûches et des tonneaux ;</li>
 *   <li>le <b>kiosque</b> (ouest) et la <b>chapelle</b> (est).</li>
 * </ul>
 * La salle d'attente des chercheurs est loin sous la terre. Murs invisibles tout autour.
 */
final class DessinManoirHante {

    static final int Y = 64;
    static final int G = 42;
    static final int Y_PLAFOND = Y + 32;
    static final int COLLINES = 72;

    static final String STELE = "chiseled_stone_bricks";
    static final String BUCHE = "dark_oak_log[axis=x]";

    /** Les murs du manoir. */
    static final int X1 = -18;
    static final int X2 = 18;
    static final int Z1 = -14;
    static final int Z2 = 12;
    /** Les planchers : rez-de-chaussée, étage, grenier ; la cave. */
    static final int E1 = Y + 6;
    static final int E2 = Y + 12;
    static final int CAVE = Y - 6;

    /** Aucune case où l'on marche à l'abri n'est plus sombre que ça (des lanternes sont accrochées sinon). */
    static final int ECLAIRAGE = 7;

    private final Atelier a;

    private DessinManoirHante(long graine) {
        this.a = new Atelier(graine ^ 0x4D414E4F4952L);
    }

    static PlanCache dessiner(long graine) {
        DessinManoirHante d = new DessinManoirHante(graine);
        d.deguisements();
        d.terrain();
        d.allees();
        d.manoir();
        d.rezDeChaussee();
        d.cave();
        d.etage();
        d.grenier();
        d.facade();
        d.meubler();
        d.champ();
        d.cimetiere();
        d.serre();
        d.bucher();
        d.kiosque();
        d.chapelle();
        d.labyrinthe();
        d.cour();
        d.bords();
        d.zones();
        d.departs();
        d.a.salleAttente(0, Y - 24, 0, "deepslate_bricks", "dark_oak_planks", "cave");
        d.a.sortie(0, Y, 18, 0f);
        d.a.sortie(-8, Y, 20, 0f);
        d.a.sortie(8, Y, 20, 0f);
        d.a.sortie(0, Y, -18, 180f);
        d.a.eclairerLeNoir(new int[]{-G + 1, CAVE + 1, -G + 1, G - 1, Y_PLAFOND - 1, G - 1}, false, ECLAIRAGE, "lantern");
        d.a.degagerDeparts();
        d.a.b.enclos(-G, Y + 1, -G, G, Y_PLAFOND, G);
        d.a.m.relier();
        d.a.b.orienter(0, 24);
        PlanArene.Point spect = new PlanArene.Point(0.5, Y + 34, 54.5, 180f, 35f);
        return new PlanCache(CarteCacheCache.MANOIR, d.a.m, d.a.b.departs, d.a.salle, d.a.sorties, spect, 13200,
                new int[]{-G + 1, CAVE + 1, -G + 1, G - 1, Y_PLAFOND - 1, G - 1},
                java.util.List.copyOf(d.a.deguisements.values()), d.a.b.ornements, d.a.zones);
    }

    private void deguisements() {
        a.deguisement("bibliotheque", "une bibliothèque", BIBLIOTHEQUE);
        a.deguisement("citrouille_lumineuse", "une citrouille lumineuse", CITROUILLE_LUMINEUSE);
        a.deguisement("citrouille", "une citrouille", CITROUILLE);
        a.deguisement("tonneau", "un tonneau", TONNEAU);
        a.deguisement("chaudron", "un chaudron", CHAUDRON);
        a.deguisement("pot_mort", "une plante morte", POT_MORT);
        a.deguisement("cactus", "un cactus en pot", POT_CACTUS);
        a.deguisement("lanterne_ame", "une lanterne d'âme", LANTERNE_AME);
        a.deguisement("fourneau", "un fourneau", FOURNEAU);
        a.deguisement("stele", "une stèle", STELE);
        a.deguisement("buche", "une bûche", BUCHE);
    }

    // ════════════════════════════════════════════════════════════
    //  Le terrain : une lande sombre, des arbres morts
    // ════════════════════════════════════════════════════════════

    private void terrain() {
        for (int x = -COLLINES; x <= COLLINES; x++) {
            for (int z = -COLLINES; z <= COLLINES; z++) {
                int loin = Math.max(Math.abs(x), Math.abs(z));
                boolean dedans = loin <= G;
                int h = dedans ? 0 : (int) Math.round(1.2 * Math.sin(x * 0.21) + 1.4 * Math.cos(z * 0.17)
                        + Math.max(0, loin - G) / 2.2);
                int top = Y + Math.max(0, h);
                a.b.boite(x, Y - 4, z, x, top - 1, z, "dirt");
                a.bloc(x, Y - 5, z, "stone");
                double t = a.r.nextDouble();
                a.bloc(x, top, z, t < 0.62 ? "grass_block[snowy=false]" : t < 0.82 ? "podzol[snowy=false]"
                        : t < 0.94 ? "coarse_dirt" : "rooted_dirt");
                if (!dedans && loin > G + 3 && a.r.nextDouble() < 0.03) {
                    arbreMort(x, top, z, 5 + a.r.nextInt(4));
                } else if (!dedans && a.r.nextDouble() < 0.06) {
                    a.siVide(x, top + 1, z, a.r.nextBoolean() ? "dead_bush" : "short_grass");
                }
            }
        }
        for (int x = -G + 1; x < G; x++) {
            for (int z = -G + 1; z < G; z++) {
                if (a.r.nextDouble() < 0.05) {
                    a.siVide(x, Y + 1, z, a.r.nextDouble() < 0.6 ? "short_grass" : a.r.nextBoolean() ? "fern"
                            : "dead_bush");
                }
            }
        }
    }

    /** Un arbre mort : un tronc tordu de chêne noir et quelques branches nues. */
    private void arbreMort(int x, int y, int z, int h) {
        a.b.p.colonne(x, z, y + 1, y + h, Etats.axe("dark_oak_log", 'y'));
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int i = 0; i < 3; i++) {
            int[] d = dirs[a.r.nextInt(4)];
            int by = y + h - 1 - i;
            a.bloc(x + d[0], by, z + d[1], Etats.axe("dark_oak_log", d[0] != 0 ? 'x' : 'z'));
            a.bloc(x + 2 * d[0], by + 1, z + 2 * d[1], "dark_oak_fence");
        }
    }

    private void allees() {
        // l'allée de la grille au perron, et le tour du manoir
        for (int z = Z2 + 1; z <= G - 1; z++) {
            for (int x = -2; x <= 2; x++) {
                a.bloc(x, Y, z, Math.abs(x) == 2 ? "mossy_cobblestone" : (x + z & 3) == 0 ? "cracked_stone_bricks"
                        : "stone_bricks");
                a.m.effacer(x, Y + 1, z);
            }
        }
        for (int x = X1 - 3; x <= X2 + 3; x++) {
            for (int z = Z1 - 3; z <= Z2 + 3; z++) {
                boolean tour = x < X1 || x > X2 || z < Z1 || z > Z2;
                if (tour && a.r.nextDouble() < 0.85) {
                    a.bloc(x, Y, z, a.r.nextDouble() < 0.6 ? "gravel" : "coarse_dirt");
                    a.m.effacer(x, Y + 1, z);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le manoir : la coque, les planchers, les escaliers
    // ════════════════════════════════════════════════════════════

    private void manoir() {
        a.b.boite(X1, CAVE - 1, Z1, X2, Y, Z2, "cobblestone");
        a.coque(X1, Z1, X2, Z2, Y, E2 - Y - 1, "stone_bricks", "dark_oak_log[axis=y]", "dark_oak_planks");
        // l'étage en planches sombres, avec ses colombages
        a.b.murs(X1, E1, Z1, X2, E2 - 1, Z2, "dark_oak_planks");
        for (int x = X1; x <= X2; x += 6) {
            a.b.p.colonne(x, Z1, Y + 1, E2 - 1, "dark_oak_log[axis=y]");
            a.b.p.colonne(x, Z2, Y + 1, E2 - 1, "dark_oak_log[axis=y]");
        }
        for (int z = Z1; z <= Z2; z += 6) {
            a.b.p.colonne(X1, z, Y + 1, E2 - 1, "dark_oak_log[axis=y]");
            a.b.p.colonne(X2, z, Y + 1, E2 - 1, "dark_oak_log[axis=y]");
        }
        for (int x = X1; x <= X2; x++) {
            a.bloc(x, E1, Z1, "stripped_dark_oak_log[axis=x]");
            a.bloc(x, E1, Z2, "stripped_dark_oak_log[axis=x]");
        }
        for (int z = Z1; z <= Z2; z++) {
            a.bloc(X1, E1, z, "stripped_dark_oak_log[axis=z]");
            a.bloc(X2, E1, z, "stripped_dark_oak_log[axis=z]");
        }
        // les planchers
        a.b.parquet(X1 + 1, Z1 + 1, X2 - 1, Z2 - 1, Y, "dark_oak_planks", "spruce_planks", true);
        a.b.sol(X1 + 1, Z1 + 1, X2 - 1, Z2 - 1, E1, "spruce_planks");
        a.b.sol(X1 + 1, Z1 + 1, X2 - 1, Z2 - 1, E2, "dark_oak_planks");
        // les fenêtres (vitres grises : on voit les lueurs du dedans)
        for (int y : new int[]{Y + 2, E1 + 2}) {
            a.fenetres(X1, Z1, X2, Z1, y, 4, "gray_stained_glass_pane");
            a.fenetres(X1, Z2, X2, Z2, y, 4, "gray_stained_glass_pane");
            a.fenetres(X1, Z1, X1, Z2, y, 4, "gray_stained_glass_pane");
            a.fenetres(X2, Z1, X2, Z2, y, 4, "gray_stained_glass_pane");
        }
        // le grand toit
        a.toit(X1, Z1, X2, Z2, E2, "deepslate_tile_stairs", "deepslate_tiles", "dark_oak_planks", true);
        // deux cheminées
        for (int x : new int[]{-12, 12}) {
            a.b.boite(x, E2 + 1, -2, x + 1, E2 + 15, -1, "bricks");
            a.bloc(x, E2 + 16, -2, Etats.feuDeCamp(true, "north"));
        }
        // le perron et la porte
        a.b.passage(-1, Z2, 1, Z2, Y + 1, 3);
        for (int x = -3; x <= 3; x++) {
            for (int z = Z2 + 1; z <= Z2 + 3; z++) {
                a.bloc(x, Y, z, "polished_andesite");
                // le porche porte un balcon (on y sort par la porte de la galerie de l'étage)
                a.bloc(x, Y + 5, z, "dark_oak_planks");
                a.bloc(x, E1, z, (x + z & 1) == 0 ? "polished_deepslate" : "deepslate_tiles");
            }
        }
        for (int x : new int[]{-3, 3}) {
            a.b.p.colonne(x, Z2 + 3, Y + 1, Y + 4, "stone_brick_wall");
        }
        a.bloc(-2, Y + 1, Z2 + 2, CITROUILLE_LUMINEUSE);
        a.bloc(2, Y + 1, Z2 + 2, CITROUILLE_LUMINEUSE);
        a.b.suspension(0, Y + 5, Z2 + 2, 1, "soul_lantern");
        a.b.pancarte(0, Y + 4, Z2 + 1, "dark_oak", "south", "light_purple", "<bold>Manoir", "du QG",
                "Entrez si", "vous l'osez");
        // le grand escalier du hall (rez → étage)
        a.b.escalier(-1, 5, Y, "north", 3, 6, "dark_oak_stairs", "dark_oak_planks");
        rambarde(-2, -1, 2, 6, E1, "north");
        // l'escalier du grenier (dans la réserve de l'étage)
        a.b.escalier(14, -3, E1, "north", 2, 6, "spruce_stairs", "spruce_planks");
        rambarde(13, -9, 16, -2, E2, "north");
        // l'escalier de la cave (dans la cuisine)
        a.b.boite(X1, CAVE - 1, Z1, -5, Y - 1, -1, "stone_bricks");
        a.b.vider(X1 + 1, CAVE + 1, Z1 + 1, -6, Y - 1, -2);
        a.b.escalier(-16, -3, CAVE, "north", 2, 6, "stone_brick_stairs", "stone_bricks");
        rambarde(-17, -9, -14, -2, Y, "north");
    }

    /**
     * Une rambarde (barrières) autour de la trémie d'un escalier, sur le plancher {@code y} : le tour du rectangle,
     * sauf le côté de l'arrivée ({@code ouvert}) où l'on sort de l'escalier.
     */
    private void rambarde(int x1, int z1, int x2, int z2, int y, String ouvert) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean bord = x == x1 || x == x2 || z == z1 || z == z2;
                if (!bord) {
                    continue;
                }
                boolean arrivee = switch (ouvert) {
                    case "north" -> z == z1 && x > x1 && x < x2;
                    case "south" -> z == z2 && x > x1 && x < x2;
                    case "west" -> x == x1 && z > z1 && z < z2;
                    default -> x == x2 && z > z1 && z < z2;
                };
                if (!arrivee && !a.m.vide(x, y, z) && a.m.vide(x, y + 1, z)) {
                    a.bloc(x, y + 1, z, "dark_oak_fence");
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le rez-de-chaussée
    // ════════════════════════════════════════════════════════════

    private void rezDeChaussee() {
        int y = Y;
        // les murs entre le hall et les ailes, et entre les pièces des ailes
        a.b.mur(-5, Z1 + 1, -5, Z2 - 1, y + 1, E1 - 1, "stone_bricks");
        a.b.mur(5, Z1 + 1, 5, Z2 - 1, y + 1, E1 - 1, "stone_bricks");
        a.b.mur(X1 + 1, -1, -6, -1, y + 1, E1 - 1, "mud_bricks");
        a.b.mur(6, -1, X2 - 1, -1, y + 1, E1 - 1, "crimson_planks");
        a.b.passage(-5, 6, -5, 8, y + 1, 3);
        a.b.passage(-5, -8, -5, -6, y + 1, 3);
        a.b.passage(5, 6, 5, 8, y + 1, 3);
        a.b.passage(5, -8, 5, -6, y + 1, 3);
        a.b.passage(-12, -1, -10, -1, y + 1, 3);
        a.b.passage(10, -1, 12, -1, y + 1, 3);

        // ── le hall ──
        a.b.tapis(-3, 7, 3, Z2 - 1, y, "red", "black");
        for (int z : new int[]{-12, -8, 8, 11}) {
            a.bloc(-4, y + 1, z, LANTERNE_AME);
            a.bloc(4, y + 1, z, LANTERNE_AME);
        }
        a.bloc(-4, y + 1, -10, POT_MORT);
        a.bloc(4, y + 1, -10, POT_MORT);
        a.bloc(-4, y + 1, 10, CITROUILLE_LUMINEUSE);
        a.bloc(4, y + 1, 10, CITROUILLE_LUMINEUSE);
        a.b.mannequin(-3, y, -12, 0f, "black");
        a.b.mannequin(3, y, -12, 0f, "black");
        a.bloc(0, y + 1, -13, TONNEAU);
        a.bloc(-1, y + 1, -13, CHAUDRON);
        a.bloc(1, y + 1, -13, CHAUDRON);
        a.b.lustre(0, E1, 9, 1, "dark_oak");
        a.b.tableau(0, y + 3, Z1, "south", "skull_and_roses");
        a.b.tableau(-5, y + 3, 1, "east", "graham");
        a.b.tableau(5, y + 3, 1, "west", "wither");

        // ── la bibliothèque (ouest, devant) ──
        a.b.bibliotheque(X1 + 1, 0, X1 + 1, Z2 - 1, y, 4, "east");
        a.b.bibliotheque(X1 + 1, Z2 - 1, -6, Z2 - 1, y, 4, "north");
        for (int z : new int[]{2, 5, 8}) {
            for (int x = -15; x <= -9; x++) {
                if (x == -12) {
                    continue; // le passage au milieu de la rangée
                }
                a.pile(x, y, z, BIBLIOTHEQUE, 3);
            }
        }
        a.b.fauteuil(-7, y, 3, "dark_oak", "west", "spruce");
        a.b.table(-7, y, 5, "dark_oak");
        a.b.bougies(-7, y + 3, 5, "white", 3);
        a.bloc(-7, y + 1, 1, LANTERNE_AME);
        a.bloc(-7, y + 1, 10, POT_MORT);
        a.b.suspension(-12, E1, 3, 1, "soul_lantern");
        a.b.suspension(-12, E1, 9, 1, "soul_lantern");
        a.b.pancarte(-6, y + 3, 0, "dark_oak", "south", "light_purple", "<bold>Bibliothèque", "", "Silence,",
                "on lit…");

        // ── la cuisine (ouest, derrière) ── (l'escalier de la cave est en x -16..-15)
        for (int x = -13; x <= -6; x++) {
            a.bloc(x, y + 1, Z1 + 1, switch (Math.floorMod(x, 3)) {
                case 0 -> FOURNEAU;
                case 1 -> CHAUDRON;
                default -> TONNEAU;
            });
        }
        a.bloc(-6, y + 1, -4, TONNEAU);
        a.bloc(-6, y + 1, -3, TONNEAU);
        a.bloc(-6, y + 1, -2, CITROUILLE);
        a.b.longueTable(-11, -8, -9, -6, y, "spruce_slab");
        a.bloc(-12, y + 1, -10, CITROUILLE);
        a.bloc(-8, y + 1, -4, FOURNEAU);
        a.bloc(-11, y + 1, -3, CHAUDRON);
        a.bloc(-9, y + 1, -2, FOURNEAU);
        a.bloc(-7, y + 1, -2, FOURNEAU);
        a.bloc(-13, y + 1, -5, FOURNEAU);
        a.b.suspension(-10, E1, -7, 1, "lantern");
        a.b.suspension(-10, E1, -11, 1, "soul_lantern");

        // ── la salle à manger (est, devant) ──
        a.b.longueTable(8, 4, 14, 6, y, "dark_oak_slab");
        for (int x = 8; x <= 14; x += 2) {
            a.b.chaise(x, y, 3, "dark_oak", "south");
            a.b.chaise(x, y, 7, "dark_oak", "north");
            a.b.bougies(x, y + 2, 5, "black", 1 + Math.floorMod(x, 3));
        }
        a.b.cheminee(X2 - 1, y, 5, "west", 5, "deepslate_bricks");
        a.bloc(X2 - 1, y + 1, 1, LANTERNE_AME);
        a.bloc(X2 - 1, y + 1, 9, LANTERNE_AME);
        a.bloc(6, y + 1, 1, POT_MORT);
        a.bloc(6, y + 1, Z2 - 1, POT_MORT);
        a.bloc(X2 - 1, y + 1, Z2 - 1, BUCHE);
        a.bloc(X2 - 2, y + 1, Z2 - 1, BUCHE);
        a.bloc(X2 - 1, y + 2, Z2 - 1, BUCHE);
        a.bloc(10, y + 1, Z2 - 1, FOURNEAU);
        a.bloc(11, y + 1, Z2 - 1, TONNEAU);
        a.b.lustre(11, E1, 5, 1, "dark_oak");
        a.b.tableau(X2, y + 3, 9, "west", "burning_skull");

        // ── le salon (est, derrière) ──
        a.b.tapis(8, -11, 15, -4, y, "purple", "black");
        a.b.fauteuil(11, y, -6, "dark_oak", "north", "dark_oak");
        a.b.fauteuil(13, y, -9, "dark_oak", "west", "dark_oak");
        a.b.table(11, y, -9, "dark_oak");
        a.b.bibliotheque(X2 - 1, Z1 + 1, X2 - 1, -3, y, 4, "west");
        a.b.bibliotheque(6, Z1 + 1, 14, Z1 + 1, y, 3, "south");
        a.bloc(6, y + 1, -3, CITROUILLE);
        a.bloc(6, y + 1, -4, POT_CACTUS);
        a.bloc(8, y + 1, -3, POT_MORT);
        a.bloc(16, y + 1, -2, LANTERNE_AME);
        a.b.suspension(11, E1, -8, 1, "soul_lantern");
    }

    // ════════════════════════════════════════════════════════════
    //  La cave aux tonneaux
    // ════════════════════════════════════════════════════════════

    private void cave() {
        int y = CAVE;
        a.b.damier(X1 + 1, Z1 + 1, -6, -2, y, "cobblestone", "mossy_cobblestone");
        // des rangées de tonneaux couchés en piles, avec des allées
        for (int z : new int[]{Z1 + 1, -9, -6}) {
            for (int x = -13; x <= -7; x++) {
                if (x == -10) {
                    continue;
                }
                a.pile(x, y, z, TONNEAU, z == Z1 + 1 ? 3 : 2);
            }
        }
        for (int z = -12; z <= -4; z += 2) {
            a.bloc(X1 + 1, y + 1, z, TONNEAU);
        }
        a.bloc(-8, y + 1, -3, CHAUDRON);
        a.bloc(-7, y + 1, -3, CHAUDRON);
        a.bloc(-12, y + 1, -3, CHAUDRON);
        a.bloc(-13, y + 1, -11, LANTERNE_AME);
        a.bloc(-7, y + 1, -11, LANTERNE_AME);
        a.bloc(-6 - 1, y + 1, -8, LANTERNE_AME);
        a.bloc(-17, y + 1, -3, CITROUILLE);
        for (int x = -16; x <= -7; x += 3) {
            a.siVide(x, Y - 1, -12, "cobweb");
        }
        a.b.suspension(-10, Y, -8, 1, "soul_lantern");
        a.b.suspension(-14, Y, -5, 1, "soul_lantern");
        a.b.pancarte(-10, y + 3, Z1 + 1, "spruce", "south", "gold", "<bold>Cave", "", "Grands crus", "du QG");
    }

    // ════════════════════════════════════════════════════════════
    //  L'étage
    // ════════════════════════════════════════════════════════════

    private void etage() {
        int y = E1;
        a.b.mur(-5, Z1 + 1, -5, Z2 - 1, y + 1, E2 - 1, "dark_oak_planks");
        a.b.mur(5, Z1 + 1, 5, Z2 - 1, y + 1, E2 - 1, "dark_oak_planks");
        a.b.mur(X1 + 1, -1, -6, -1, y + 1, E2 - 1, "dark_oak_planks");
        a.b.mur(6, -1, X2 - 1, -1, y + 1, E2 - 1, "dark_oak_planks");
        a.b.porte(-5, y + 1, 4, "dark_oak", "west", true, false);
        a.b.porte(-5, y + 1, -6, "dark_oak", "west", true, false);
        a.b.passage(5, 4, 5, 6, y + 1, 3);
        a.b.passage(5, -7, 5, -5, y + 1, 3);

        // ── la galerie du hall ──
        a.b.tapis(-3, -13, 3, -3, y, "black", "purple");
        a.bloc(-4, y + 1, -13, LANTERNE_AME);
        a.bloc(4, y + 1, -13, LANTERNE_AME);
        a.bloc(-4, y + 1, 11, POT_MORT);
        a.bloc(4, y + 1, 11, POT_MORT);
        a.bloc(0, y + 1, -13, CITROUILLE_LUMINEUSE);
        a.b.mannequin(-3, y, 10, 180f, "purple");
        a.b.lustre(0, E2, -8, 1, "dark_oak");

        // ── deux chambres (ouest) ──
        a.b.lit(-16, y, 4, "black", "north");
        a.b.lit(-14, y, 4, "purple", "north");
        a.bloc(-17, y + 1, 9, TONNEAU);
        a.bloc(-17, y + 1, 10, TONNEAU);
        a.bloc(-12, y + 1, 11, CITROUILLE);
        a.bloc(-7, y + 1, 11, POT_CACTUS);
        a.bloc(-7, y + 1, 1, LANTERNE_AME);
        a.b.bibliotheque(-11, 1, -9, 1, y, 3, "south");
        a.b.tapis(-16, 7, -10, 10, y, "gray", "black");
        a.b.suspension(-12, E2, 6, 1, "soul_lantern");

        a.b.lit(-16, y, -12, "red", "north");
        a.bloc(-17, y + 1, -8, BIBLIOTHEQUE);
        a.bloc(-17, y + 1, -7, BIBLIOTHEQUE);
        a.bloc(-17, y + 2, -7, BIBLIOTHEQUE);
        a.bloc(-10, y + 1, -13, CHAUDRON);
        a.bloc(-8, y + 1, -13, POT_MORT);
        a.bloc(-7, y + 1, -3, CITROUILLE);
        a.bloc(-12, y + 1, -2, TONNEAU);
        a.b.suspension(-12, E2, -8, 1, "lantern");

        // ── la galerie de lecture (est, devant) ──
        a.b.bibliotheque(X2 - 1, 0, X2 - 1, Z2 - 1, y, 4, "west");
        a.b.bibliotheque(6, Z2 - 1, 16, Z2 - 1, y, 4, "north");
        for (int x = 8; x <= 14; x += 3) {
            a.pile(x, y, 4, BIBLIOTHEQUE, 2);
            a.pile(x, y, 7, BIBLIOTHEQUE, 2);
        }
        a.bloc(7, y + 1, 1, LANTERNE_AME);
        a.bloc(16, y + 1, 1, POT_MORT);
        a.b.fauteuil(11, y, 9, "dark_oak", "north", "spruce");
        a.b.suspension(11, E2, 6, 1, "soul_lantern");

        // ── la réserve (est, derrière) ── (l'escalier du grenier est en x 14..15)
        for (int x = 6; x <= 11; x++) {
            a.pile(x, y, Z1 + 1, x % 2 == 0 ? TONNEAU : CITROUILLE, 1 + (x & 1));
        }
        a.bloc(6, y + 1, -9, TONNEAU);
        a.bloc(6, y + 1, -8, CHAUDRON);
        a.bloc(9, y + 1, -6, TONNEAU);
        a.bloc(10, y + 1, -6, CITROUILLE);
        a.bloc(9, y + 1, -3, POT_MORT);
        a.bloc(7, y + 1, -2, FOURNEAU);
        a.bloc(X2 - 1, y + 1, Z1 + 1, TONNEAU);
        a.bloc(12, y + 1, Z1 + 1, FOURNEAU);
        a.bloc(13, y + 1, Z1 + 1, FOURNEAU);
        a.b.suspension(9, E2, -9, 1, "lantern");
    }

    // ════════════════════════════════════════════════════════════
    //  Le grenier
    // ════════════════════════════════════════════════════════════

    private void grenier() {
        int y = E2;
        // les fermes du toit (poutres) : on passe dessous
        for (int x = X1 + 4; x <= X2 - 4; x += 8) {
            for (int z = -6; z <= 4; z++) {
                if (a.m.vide(x, y + 6, z)) {
                    a.bloc(x, y + 6, z, "dark_oak_log[axis=z]");
                }
            }
        }
        // des malles (tonneaux), des citrouilles, des chaudrons, des toiles
        for (int x = X1 + 2; x <= X2 - 2; x++) {
            for (int z = -8; z <= 6; z++) {
                if (!a.m.vide(x, y + 1, z) || !a.m.vide(x, y + 2, z) || a.r.nextDouble() > 0.035) {
                    continue;
                }
                if (x >= 12 && x <= 17 && z <= -1) {
                    continue; // l'arrivée de l'escalier
                }
                boolean ns = !a.m.vide(x, y + 1, z - 1) && !a.m.vide(x, y + 1, z + 1);
                boolean eo = !a.m.vide(x - 1, y + 1, z) && !a.m.vide(x + 1, y + 1, z);
                if (ns || eo) {
                    continue;
                }
                double t = a.r.nextDouble();
                a.bloc(x, y + 1, z, t < 0.35 ? TONNEAU : t < 0.55 ? CITROUILLE : t < 0.7 ? CHAUDRON : t < 0.82
                        ? LANTERNE_AME : t < 0.92 ? POT_MORT : BIBLIOTHEQUE);
            }
        }
        for (int x = X1 + 3; x <= X2 - 3; x += 5) {
            a.siVide(x, y + 4, -5, "cobweb");
            a.siVide(x + 2, y + 5, 3, "cobweb");
        }
        a.b.mannequin(-10, y, 0, 90f, "white");
        a.b.mannequin(10, y, 2, -90f, "white");
        a.bloc(-1, y + 1, -1, CITROUILLE_LUMINEUSE);
        a.bloc(1, y + 1, 1, CITROUILLE_LUMINEUSE);
        // les vieux poêles qu'on a montés là-haut
        for (int x : new int[]{-15, -8, 4, 9}) {
            a.bloc(x, y + 1, -4, FOURNEAU);
        }
        a.b.suspension(-6, y + 9, -1, 1, "soul_lantern");
        a.b.suspension(6, y + 9, -1, 1, "soul_lantern");
        // une lucarne ronde de chaque côté
        a.b.fenetre(X1, y + 3, -2, X1, y + 4, 0, "purple_stained_glass");
        a.b.fenetre(X2, y + 3, -2, X2, y + 4, 0, "purple_stained_glass");
    }

    // ════════════════════════════════════════════════════════════
    //  La silhouette : tourelles, balcon, fenêtres, lierre
    // ════════════════════════════════════════════════════════════

    private void facade() {
        // deux tourelles pointues aux coins de devant (pleines : on ne fait que les voir)
        for (int cx : new int[]{X1 - 2, X2 + 2}) {
            int cz = Z2 + 2;
            a.tourelle(cx, cz, Y, E2 - Y + 2, 2.0, "stone_bricks", "deepslate_tile_stairs", "deepslate_tiles");
            a.b.boite(cx - 1, Y + 1, cz, cx + 1, E2 + 2, cz, "stone_bricks");
            a.b.boite(cx, Y + 1, cz - 1, cx, E2 + 2, cz + 1, "stone_bricks");
            for (int yy : new int[]{Y + 3, E1 + 2, E2 + 1}) {
                // une fenêtre allumée (une lueur derrière une vitre jaune)
                a.bloc(cx, yy, cz + 1, "glowstone");
                a.bloc(cx, yy, cz + 2, "yellow_stained_glass_pane");
            }
            a.b.p.colonne(cx + (cx < 0 ? -2 : 2), cz, Y + 1, Y + 2, "mossy_stone_bricks");
        }
        // le balcon au-dessus du porche, sa porte, et son pignon pointu
        for (int x = -3; x <= 3; x++) {
            a.bloc(x, E1 + 1, Z2 + 3, "dark_oak_fence");
        }
        for (int z = Z2 + 1; z <= Z2 + 2; z++) {
            a.bloc(-3, E1 + 1, z, "dark_oak_fence");
            a.bloc(3, E1 + 1, z, "dark_oak_fence");
        }
        for (int x : new int[]{-3, 3}) {
            a.bloc(x, E1 + 2, Z2 + 3, "dark_oak_fence");
            a.bloc(x, E1 + 3, Z2 + 3, "dark_oak_fence");
        }
        a.b.porte(0, E1 + 1, Z2, "dark_oak", "south", true, false);
        a.toit(-3, Z2 + 2, 3, Z2 + 3, E1 + 4, "deepslate_tile_stairs", "deepslate_tiles", "dark_oak_planks", false);
        a.bloc(0, E1 + 6, Z2 + 3, "orange_stained_glass");
        a.bloc(0, E1 + 6, Z2 + 2, "glowstone");
        a.b.suspension(0, E1 + 5, Z2 + 2, 1, "soul_lantern");
        // des fenêtres qui racontent quelque chose : allumées, noires, cassées
        for (int y = Y + 1; y < E2; y++) {
            for (int i = X1; i <= X2; i++) {
                vieilleVitre(i, y, Z1);
                vieilleVitre(i, y, Z2);
            }
            for (int i = Z1; i <= Z2; i++) {
                vieilleVitre(X1, y, i);
                vieilleVitre(X2, y, i);
            }
        }
        // le lierre (assez haut : on ne grimpe pas dessus)
        a.lierre(X1, Z1, X2, Z1, Y + 4, E2 - 1, 0, -1, 0.25);
        a.lierre(X1, Z1, X1, Z2, Y + 4, E2 - 1, -1, 0, 0.25);
        a.lierre(X2, Z1, X2, Z2, Y + 4, E2 - 1, 1, 0, 0.25);
        a.lierre(X1, Z2, -6, Z2, Y + 4, E2 - 1, 0, 1, 0.3);
        a.lierre(6, Z2, X2, Z2, Y + 4, E2 - 1, 0, 1, 0.3);
    }

    /** Une fenêtre de la façade (prise par sa vitre du bas), tirée au sort : allumée, noire, cassée, ou grise. */
    private void vieilleVitre(int x, int y, int z) {
        String vitre = "gray_stained_glass_pane";
        if (!a.m.est(x, y, z, vitre) || a.m.est(x, y - 1, z, vitre) || !a.m.est(x, y + 1, z, vitre)) {
            return;
        }
        int t = Math.floorMod(x * 73 + z * 151 + y * 37, 20);
        if (t < 8) {
            a.bloc(x, y, z, "yellow_stained_glass_pane");
            a.bloc(x, y + 1, z, "yellow_stained_glass_pane");
        } else if (t < 11) {
            a.bloc(x, y, z, "black_stained_glass_pane");
            a.bloc(x, y + 1, z, "black_stained_glass_pane");
        } else if (t < 14) {
            a.m.effacer(x, y + 1, z); // un carreau cassé (en haut : on ne passe pas par là)
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les meubles : des pièces habitées, des déguisements en groupes
    // ════════════════════════════════════════════════════════════

    /** Une armoire : deux tonneaux couchés vers la pièce, une trappe sombre dessus. */
    private void armoire(int x, int y, int z, String face) {
        if (!a.placeLibre(x, y, z) || !a.m.vide(x, y + 3, z)) {
            return;
        }
        a.bloc(x, y + 1, z, "barrel[facing=" + face + ",open=false]");
        a.bloc(x, y + 2, z, "barrel[facing=" + face + ",open=false]");
        a.bloc(x, y + 3, z, "dark_oak_trapdoor[facing=" + face + ",half=bottom,open=false,powered=false,"
                + "waterlogged=false]");
    }

    /** Un meuble sous un drap blanc (laine et tapis blancs), d'un ou deux blocs de haut. */
    private void drap(int x, int y, int z, int h) {
        if (!a.placeLibre(x, y, z)) {
            return;
        }
        for (int i = 1; i <= h; i++) {
            a.bloc(x, y + i, z, "white_wool");
        }
        a.siVide(x, y + h + 1, z, "white_carpet");
    }

    /** Un coffre. */
    private void coffre(int x, int y, int z, String face) {
        if (a.placeLibre(x, y, z)) {
            a.bloc(x, y + 1, z, "chest[facing=" + face + ",type=single,waterlogged=false]");
        }
    }

    /** Une table de chevet (tonneau debout) avec ses bougies. */
    private void chevet(int x, int y, int z) {
        if (a.placeLibre(x, y, z)) {
            a.bloc(x, y + 1, z, TONNEAU);
            a.b.bougies(x, y + 2, z, "white", 2);
        }
    }

    /** Un groupe de 3 ou 4 objets pareils (un bon coin pour se fondre parmi eux). */
    private void groupe(int x, int y, int z, String etat, int n) {
        int[][] pas = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};
        for (int i = 0; i < n; i++) {
            a.siVide(x + pas[i][0], y + 1, z + pas[i][1], etat);
        }
    }

    private void meubler() {
        // des toiles d'araignée dans les coins hauts des pièces
        for (int[] c : new int[][]{{X1 + 1, Z1 + 1}, {X1 + 1, Z2 - 1}, {X2 - 1, Z1 + 1}, {X2 - 1, Z2 - 1}, {-6, -2},
                {6, -2}, {-6, 0}, {6, 0}, {-4, Z1 + 1}, {4, Z1 + 1}}) {
            a.siVide(c[0], E1 - 1, c[1], "cobweb");
            a.siVide(c[0], E2 - 1, c[1], "cobweb");
        }
        // ── rez : la bibliothèque (bougies sur un vrai plateau), la cuisine, le salon ──
        a.bloc(-7, Y + 2, 5, Etats.dalle("dark_oak_slab", "top"));
        a.b.tapis(-15, 9, -9, 10, Y, "brown", "black");
        coffre(-17, Y, -13, "east");
        groupe(-16, Y, -9, CITROUILLE, 3);
        a.b.chaise(-12, Y, -7, "spruce", "south");
        a.b.chaise(-12, Y, -10, "spruce", "north");
        armoire(16, Y, -12, "west");
        groupe(7, Y, -12, POT_MORT, 3);
        a.b.tableau(11, Y + 3, -1, "north", "skeleton");
        a.b.bougies(10, Y + 2, 4, "white", 2);
        // ── le hall : deux coffres de voyage ──
        coffre(-2, Y, -12, "south");
        coffre(2, Y, -12, "south");
        // ── étage : la chambre du nord-ouest ──
        int y = E1;
        coffre(-16, y, 5, "south");
        coffre(-14, y, 5, "south");
        chevet(-15, y, 3);
        chevet(-17, y, 3);
        armoire(-10, y, 11, "north");
        armoire(-9, y, 11, "north");
        a.b.tableau(-15, y + 3, 1, "south", "graham");
        a.b.table(-8, y, 8, "dark_oak");
        a.b.chaise(-8, y, 9, "dark_oak", "north");
        // ── étage : la chambre du sud-ouest ──
        coffre(-16, y, -11, "south");
        chevet(-15, y, -13);
        chevet(-17, y, -13);
        armoire(-17, y, -5, "east");
        armoire(-17, y, -4, "east");
        a.b.tapis(-15, -10, -11, -6, y, "red", "black");
        a.b.table(-9, y, -9, "dark_oak");
        a.b.chaise(-9, y, -8, "dark_oak", "north");
        a.b.chaise(-8, y, -9, "dark_oak", "west");
        groupe(-8, y, -6, TONNEAU, 3);
        a.b.tableau(-12, y + 3, -1, "north", "wither");
        // ── étage : la galerie de lecture et la réserve ──
        a.b.table(8, y, 1, "spruce");
        a.b.chaise(9, y, 1, "spruce", "west");
        a.b.bougies(8, y + 3, 1, "black", 1);
        drap(7, y, -5, 1);
        drap(8, y, -5, 2);
        drap(7, y, -4, 1);
        coffre(11, y, -9, "south");
        groupe(10, y, -12, CITROUILLE, 3);
        // ── le grenier : tout ce qu'on a monté là-haut, rangé sous les pentes du toit ──
        int yg = E2;
        for (int x = X1 + 2; x <= X2 - 2; x++) {
            for (boolean nord : new boolean[]{true, false}) {
                if (nord && x >= 11) {
                    continue; // l'arrivée de l'escalier
                }
                int sens = nord ? 1 : -1;
                int zBas = nord ? Z1 + 1 : Z2 - 1;
                int zHaut = zBas + sens;
                String face = nord ? "south" : "north";
                int k = Math.floorMod(x * 7 + (nord ? 3 : 0), 11);
                if (k < 3) {
                    a.siVide(x, yg + 1, zBas, "chest[facing=" + face + ",type=single,waterlogged=false]");
                } else if (k < 6) {
                    drap(x, yg, zHaut, 1);
                    if (k == 5) {
                        drap(x, yg, zHaut + sens, 2);
                    }
                } else if (k < 8) {
                    a.siVide(x, yg + 1, zHaut, k == 6 ? TONNEAU : BIBLIOTHEQUE);
                    a.siVide(x, yg + 1, zBas, k == 6 ? TONNEAU : CITROUILLE);
                } else if (k == 8) {
                    a.siVide(x, yg + 1, zBas, "white_carpet");
                }
            }
        }
        a.b.mannequin(-14, yg, Z2 - 3, 180f, "black");
        a.b.mannequin(4, yg, Z1 + 3, 0f, "purple");
    }

    // ════════════════════════════════════════════════════════════
    //  Les coins du manoir (pour dire où chaque déguisement se cache bien)
    // ════════════════════════════════════════════════════════════

    private void zones() {
        int h = Integer.MAX_VALUE;
        a.zone("la cave", X1, Z1, X2, Z2, Integer.MIN_VALUE, Y - 1);
        a.zone("le grenier", X1, Z1, X2, Z2, E2, h);
        a.zone("la bibliothèque", X1, 0, -5, Z2, Y, E1 - 1);
        a.zone("la cuisine", X1, Z1, -5, -1, Y, E1 - 1);
        a.zone("la salle à manger", 5, 0, X2, Z2, Y, E1 - 1);
        a.zone("le salon", 5, Z1, X2, -1, Y, E1 - 1);
        a.zone("le hall", -4, Z1, 4, Z2, Y, E1 - 1);
        a.zone("les chambres", X1, Z1, -5, Z2, E1, E2 - 1);
        a.zone("la galerie de lecture", 5, 0, X2, Z2, E1, E2 - 1);
        a.zone("la réserve", 5, Z1, X2, -1, E1, E2 - 1);
        a.zone("la galerie de l'étage", -4, Z1, 4, Z2, E1, E2 - 1);
        a.zone("le champ de citrouilles", -40, 16, -21, 39);
        a.zone("le cimetière", 20, 16, 40, 40);
        a.zone("la serre", -40, -40, -23, -24);
        a.zone("le bûcher", 22, -40, 40, -25);
        a.zone("le kiosque", -38, -11, -24, 3);
        a.zone("la chapelle", 24, -12, 38, 6);
        a.zone("le labyrinthe", -19, -39, 19, -19);
        a.zone("la cour", -20, 13, 20, 41);
        a.zone("le parc", -41, -41, 41, 41);
    }

    // ════════════════════════════════════════════════════════════
    //  Dehors
    // ════════════════════════════════════════════════════════════

    /** Le champ de citrouilles (sud-ouest). */
    private void champ() {
        int x1 = -39;
        int x2 = -22;
        int z1 = 17;
        int z2 = 38;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean rang = Math.floorMod(z - z1, 3) == 1;
                a.bloc(x, Y, z, rang ? "coarse_dirt" : "podzol[snowy=false]");
                a.m.effacer(x, Y + 1, z);
                if (rang && a.r.nextDouble() < 0.42) {
                    double t = a.r.nextDouble();
                    a.bloc(x, Y + 1, z, t < 0.6 ? CITROUILLE : t < 0.8 ? "pumpkin" : CITROUILLE_LUMINEUSE);
                }
            }
        }
        // la barrière
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            if (Math.abs(x - (x1 + x2) / 2) > 1) {
                a.siVide(x, Y + 1, z1 - 1, "spruce_fence");
            }
        }
        for (int z = z1 - 1; z <= z2; z++) {
            if (Math.abs(z - (z1 + z2) / 2) > 1) {
                a.siVide(x2 + 1, Y + 1, z, "spruce_fence");
            }
        }
        // l'épouvantail
        int ex = -30;
        int ez = 28;
        a.m.effacer(ex, Y + 1, ez);
        a.b.p.colonne(ex, ez, Y + 1, Y + 2, "spruce_fence");
        a.bloc(ex, Y + 3, ez, "hay_block[axis=y]");
        a.bloc(ex, Y + 4, ez, CITROUILLE_LUMINEUSE);
        a.bloc(ex - 1, Y + 3, ez, "spruce_fence");
        a.bloc(ex + 1, Y + 3, ez, "spruce_fence");
        // la charrette et la remise
        a.bloc(-24, Y + 1, 18, TONNEAU);
        a.bloc(-25, Y + 1, 18, TONNEAU);
        a.bloc(-24, Y + 2, 18, CITROUILLE);
        for (int z = 22; z <= 34; z += 6) {
            a.b.p.colonne(-21, z, Y + 1, Y + 2, "spruce_fence");
            a.bloc(-21, Y + 3, z, CITROUILLE_LUMINEUSE);
        }
    }

    /** Le cimetière (sud-est) : des stèles en rangs, des bougies, une crypte. */
    private void cimetiere() {
        int x1 = 21;
        int x2 = 39;
        int z1 = 17;
        int z2 = 39;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                a.bloc(x, Y, z, a.r.nextDouble() < 0.25 ? "podzol[snowy=false]" : "grass_block[snowy=false]");
                a.m.effacer(x, Y + 1, z);
            }
        }
        // la grille
        for (int x = x1 - 1; x <= x2; x++) {
            if (Math.abs(x - 30) > 1) {
                a.bloc(x, Y + 1, z1 - 1, "iron_bars");
            }
        }
        for (int z = z1 - 1; z <= z2; z++) {
            if (Math.abs(z - 28) > 1) {
                a.bloc(x1 - 1, Y + 1, z, "iron_bars");
            }
        }
        a.b.p.colonne(29, z1 - 1, Y + 1, Y + 3, "stone_brick_wall");
        a.b.p.colonne(31, z1 - 1, Y + 1, Y + 3, "stone_brick_wall");
        a.bloc(29, Y + 4, z1 - 1, LANTERNE_AME);
        a.bloc(31, Y + 4, z1 - 1, LANTERNE_AME);
        // les stèles, en rangs
        for (int x = x1 + 1; x <= x2 - 1; x += 3) {
            for (int z = z1 + 2; z <= 31; z += 3) {
                if (Math.abs(x - 30) <= 1) {
                    continue; // l'allée
                }
                a.bloc(x, Y + 1, z, STELE);
                double t = a.r.nextDouble();
                if (t < 0.3) {
                    a.b.bougies(x, Y + 2, z, "white", 1 + a.r.nextInt(3));
                } else if (t < 0.4) {
                    a.bloc(x, Y + 2, z, LANTERNE_AME);
                }
                if (a.r.nextDouble() < 0.4) {
                    a.siVide(x, Y + 1, z + 1, a.r.nextBoolean() ? "dead_bush" : "poppy");
                }
            }
        }
        for (int x = x1 + 1; x <= 39; x++) {
            if ((x & 1) == 0) {
                a.bloc(x, Y, 30 + 4, "coarse_dirt");
            }
        }
        // la crypte au fond
        int cx1 = 25;
        int cx2 = 35;
        int cz1 = 34;
        int cz2 = 39;
        a.coque(cx1, cz1, cx2, cz2, Y, 5, "mossy_stone_bricks", "chiseled_stone_bricks", "stone_bricks");
        a.toit(cx1, cz1, cx2, cz2, Y + 5, "stone_brick_stairs", "stone_bricks", "mossy_stone_bricks", true);
        a.b.passage(29, cz1, 31, cz1, Y + 1, 3);
        for (int x = cx1 + 1; x <= cx2 - 1; x += 2) {
            a.bloc(x, Y + 1, cz2 - 1, STELE);
            a.bloc(x, Y + 2, cz2 - 1, LANTERNE_AME);
        }
        a.bloc(cx1 + 1, Y + 1, cz1 + 2, CHAUDRON);
        a.bloc(cx2 - 1, Y + 1, cz1 + 2, CHAUDRON);
        a.bloc(cx1 + 1, Y + 1, cz1 + 1, POT_MORT);
        a.bloc(cx2 - 1, Y + 1, cz1 + 1, POT_MORT);
        a.b.pancarte(30, Y + 4, cz1 - 1, "dark_oak", "north", "gray", "<bold>Crypte", "", "Ne réveillez", "personne");
        a.b.suspension(30, Y + 5, 36, 1, "soul_lantern");
        // un arbre mort et un banc
        arbreMort(23, Y, 37, 6);
        arbreMort(37, Y, 19, 5);
    }

    /** La serre abandonnée (nord-ouest) : vitres, tables de rempotage, plantes mortes. */
    private void serre() {
        int x1 = -39;
        int x2 = -24;
        int z1 = -39;
        int z2 = -25;
        a.coque(x1, z1, x2, z2, Y, 5, "glass", "dark_oak_log[axis=y]", "mossy_cobblestone");
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                a.bloc(x, Y + 6, z, (x + z & 1) == 0 ? "glass" : "light_gray_stained_glass");
            }
        }
        a.b.passage(-32, z2, -31, z2, Y + 1, 3);
        a.b.passage(x2, -33, x2, -32, Y + 1, 3);
        // les tables (dalles) avec des pots dessus et dessous
        for (int z : new int[]{-37, -33, -29}) {
            for (int x = x1 + 2; x <= x2 - 3; x++) {
                if (x == -32 || x == -31) {
                    continue;
                }
                a.bloc(x, Y + 1, z, (x & 1) == 0 ? POT_MORT : POT_CACTUS);
                a.bloc(x, Y + 2, z, a.r.nextDouble() < 0.5 ? "spruce_slab[type=bottom,waterlogged=false]"
                        : (x & 1) == 0 ? "potted_dead_bush" : "potted_fern");
            }
        }
        for (int z = z1 + 1; z <= z2 - 1; z += 3) {
            a.siVide(x1 + 1, Y + 1, z, POT_CACTUS);
            a.siVide(x2 - 1, Y + 1, z, POT_MORT);
        }
        a.bloc(x1 + 1, Y + 1, z2 - 1, CHAUDRON);
        a.bloc(x1 + 2, Y + 1, z2 - 1, "composter[level=4]");
        a.bloc(x2 - 1, Y + 1, z1 + 1, TONNEAU);
        a.b.suspension(-31, Y + 6, -35, 1, "soul_lantern");
        a.b.suspension(-31, Y + 6, -29, 1, "soul_lantern");
        for (int x = x1; x <= x2; x += 5) {
            a.siVide(x + 1, Y + 5, z1 + 1, "cobweb");
        }
    }

    /** Le bûcher (nord-est) : des piles de bûches sous un auvent, des tonneaux, la hache dans le billot. */
    private void bucher() {
        int x1 = 23;
        int x2 = 39;
        int z1 = -39;
        int z2 = -26;
        // l'auvent sur poteaux
        for (int x = x1; x <= x2; x += 4) {
            for (int z : new int[]{z1, z2}) {
                a.b.p.colonne(x, z, Y + 1, Y + 4, "spruce_log[axis=y]");
            }
        }
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            for (int z = z1; z <= z2; z++) {
                a.bloc(x, Y + 5, z, z == z1 || z == z2 ? "spruce_slab[type=bottom,waterlogged=false]"
                        : "spruce_planks");
            }
        }
        // les piles de bûches, en tas avec des creux
        for (int z : new int[]{z1 + 1, z1 + 5, z1 + 9}) {
            for (int x = x1 + 1; x <= x2 - 1; x++) {
                if (Math.floorMod(x - x1, 5) == 0) {
                    continue; // les allées
                }
                int h = 1 + a.r.nextInt(3);
                for (int i = 1; i <= h; i++) {
                    a.bloc(x, Y + i, z, BUCHE);
                }
            }
        }
        for (int x = x1 + 2; x <= x2 - 2; x += 4) {
            a.bloc(x, Y + 1, z2 - 1, TONNEAU);
            a.bloc(x + 1, Y + 1, z2 - 1, BUCHE);
        }
        a.bloc(x2 - 1, Y + 1, z1 + 3, CHAUDRON);
        a.bloc(x1 + 1, Y + 1, z1 + 3, LANTERNE_AME);
        a.bloc(x2 - 1, Y + 1, z1 + 7, LANTERNE_AME);
        a.bloc(31, Y + 1, z1 + 12, "oak_log[axis=y]");
        a.b.suspension(27, Y + 5, z1 + 3, 1, "lantern");
        a.b.suspension(35, Y + 5, z1 + 7, 1, "lantern");
        // des bûches qui traînent dans l'herbe
        a.semer(x1, z2 + 2, x2, z2 + 6, Y, 0.08, BUCHE, TONNEAU);
    }

    /** Le kiosque (ouest) : un pavillon octogonal, des bancs et des citrouilles. */
    private void kiosque() {
        int cx = -31;
        int cz = -4;
        a.b.p.disque(cx, cz, Y, 6.4, "polished_andesite");
        a.b.p.disque(cx, cz, Y, 5.4, "smooth_stone");
        for (int x = cx - 6; x <= cx + 6; x++) {
            for (int z = cz - 6; z <= cz + 6; z++) {
                if ((x - cx) * (x - cx) + (z - cz) * (z - cz) <= 41) {
                    a.m.effacer(x, Y + 1, z);
                }
            }
        }
        for (int i = 0; i < 8; i++) {
            double ang = Math.PI / 4 * i;
            int x = cx + (int) Math.round(Math.cos(ang) * 4.6);
            int z = cz + (int) Math.round(Math.sin(ang) * 4.6);
            a.b.p.colonne(x, z, Y + 1, Y + 4, "dark_oak_fence");
            a.bloc(x, Y + 1, z, "stone_brick_wall");
        }
        a.b.p.disque(cx, cz, Y + 5, 5.2, "dark_oak_slab[type=bottom,waterlogged=false]");
        a.b.p.disque(cx, cz, Y + 5, 3.8, "deepslate_tiles");
        a.b.p.disque(cx, cz, Y + 6, 2.6, "deepslate_tile_slab[type=bottom,waterlogged=false]");
        a.b.suspension(cx, Y + 5, cz, 1, "soul_lantern");
        a.bloc(cx - 2, Y + 1, cz, CITROUILLE_LUMINEUSE);
        a.bloc(cx + 2, Y + 1, cz, CITROUILLE);
        a.bloc(cx, Y + 1, cz - 2, CITROUILLE);
        a.bloc(cx, Y + 1, cz + 2, POT_MORT);
        for (int z = cz - 3; z <= cz + 3; z += 3) {
            a.siVide(cx - 8, Y + 1, z, CITROUILLE_LUMINEUSE);
            a.siVide(cx + 8, Y + 1, z, CITROUILLE);
        }
    }

    /** La chapelle (est) : des bancs, des bougies, des lanternes d'âme, un orgue de bibliothèques. */
    private void chapelle() {
        int x1 = 25;
        int x2 = 37;
        int z1 = -11;
        int z2 = 5;
        a.coque(x1, z1, x2, z2, Y, 7, "polished_blackstone_bricks", "polished_blackstone", "polished_deepslate");
        a.toit(x1, z1, x2, z2, Y + 7, "blackstone_stairs", "blackstone", "polished_blackstone_bricks", false);
        a.b.passage(30, z2, 32, z2, Y + 1, 4);
        for (int z = z1 + 2; z <= z2 - 2; z += 3) {
            a.b.fenetre(x1, Y + 3, z, x1, Y + 5, z, "purple_stained_glass");
            a.b.fenetre(x2, Y + 3, z, x2, Y + 5, z, "purple_stained_glass");
        }
        // les bancs
        for (int z = -4; z <= 2; z += 2) {
            for (int x = x1 + 2; x <= x2 - 2; x++) {
                if (Math.abs(x - 31) <= 1) {
                    continue;
                }
                a.bloc(x, Y + 1, z, Etats.escalier("dark_oak_stairs", "south", false));
            }
        }
        // l'autel et l'orgue
        a.b.bibliotheque(x1 + 2, z1 + 1, x2 - 2, z1 + 1, Y, 5, "south");
        a.bloc(31, Y + 1, z1 + 3, "polished_blackstone_bricks");
        a.b.bougies(31, Y + 2, z1 + 3, "purple", 4);
        a.bloc(29, Y + 1, z1 + 3, CHAUDRON);
        a.bloc(33, Y + 1, z1 + 3, CHAUDRON);
        for (int z = z1 + 1; z <= z2 - 1; z += 2) {
            a.siVide(x1 + 1, Y + 1, z, LANTERNE_AME);
            a.siVide(x2 - 1, Y + 1, z, z % 4 == 0 ? POT_MORT : LANTERNE_AME);
        }
        a.b.suspension(31, Y + 7, -3, 2, "soul_lantern");
        a.b.suspension(31, Y + 7, 2, 2, "soul_lantern");
    }

    /** Le labyrinthe de haies (nord) : des allées étroites, des impasses avec une citrouille ou une stèle. */
    private void labyrinthe() {
        int x0 = -18;
        int z0 = -38;
        int nx = 18;
        int nz = 9;
        int x2 = x0 + 2 * nx;
        int z2 = z0 + 2 * nz;
        String haie = Etats.feuilles("dark_oak_leaves");
        for (int x = x0; x <= x2; x++) {
            for (int z = z0; z <= z2; z++) {
                a.bloc(x, Y, z, "podzol[snowy=false]");
                a.b.p.colonne(x, z, Y + 1, Y + 3, haie);
            }
        }
        boolean[][] vu = new boolean[nx][nz];
        java.util.ArrayDeque<int[]> pile = new java.util.ArrayDeque<>();
        pile.push(new int[]{nx / 2, nz - 1});
        vu[nx / 2][nz - 1] = true;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!pile.isEmpty()) {
            int[] c = pile.peek();
            java.util.List<int[]> libres = new java.util.ArrayList<>();
            for (int[] d : dirs) {
                int cx = c[0] + d[0];
                int cz = c[1] + d[1];
                if (cx >= 0 && cz >= 0 && cx < nx && cz < nz && !vu[cx][cz]) {
                    libres.add(d);
                }
            }
            int px = x0 + 1 + 2 * c[0];
            int pz = z0 + 1 + 2 * c[1];
            a.b.vider(px, Y + 1, pz, px, Y + 3, pz);
            if (libres.isEmpty()) {
                pile.pop();
                continue;
            }
            int[] d = libres.get(a.r.nextInt(libres.size()));
            a.b.vider(px + d[0], Y + 1, pz + d[1], px + d[0], Y + 3, pz + d[1]);
            vu[c[0] + d[0]][c[1] + d[1]] = true;
            pile.push(new int[]{c[0] + d[0], c[1] + d[1]});
        }
        // les entrées (sud et nord) et une clairière au milieu
        int mx = x0 + 1 + 2 * (nx / 2);
        a.b.vider(mx, Y + 1, z2, mx, Y + 3, z2);
        a.b.vider(mx, Y + 1, z0, mx, Y + 3, z0);
        a.b.vider(mx - 2, Y + 1, z0 + 7, mx + 2, Y + 3, z0 + 11);
        a.bloc(mx, Y + 1, z0 + 9, STELE);
        a.bloc(mx, Y + 2, z0 + 9, CITROUILLE_LUMINEUSE);
        // dans les impasses : une citrouille, une stèle, une lanterne d'âme
        String[] objets = {CITROUILLE, CITROUILLE_LUMINEUSE, STELE, LANTERNE_AME, POT_MORT};
        for (int cx = 0; cx < nx; cx++) {
            for (int cz = 0; cz < nz; cz++) {
                int px = x0 + 1 + 2 * cx;
                int pz = z0 + 1 + 2 * cz;
                int ouverts = 0;
                for (int[] d : dirs) {
                    if (a.m.vide(px + d[0], Y + 1, pz + d[1])) {
                        ouverts++;
                    }
                }
                if (ouverts == 1 && a.r.nextDouble() < 0.6) {
                    // l'objet au fond de l'impasse, contre la haie (la case reste traversable devant)
                    for (int[] d : dirs) {
                        if (!a.m.vide(px + d[0], Y + 1, pz + d[1]) && a.r.nextBoolean()) {
                            a.bloc(px + d[0], Y + 1, pz + d[1], objets[a.r.nextInt(objets.length)]);
                            break;
                        }
                    }
                }
            }
        }
        for (int x = x0; x <= x2; x += 6) {
            a.bloc(x, Y + 4, z2, LANTERNE_AME);
            a.bloc(x, Y + 4, z0, LANTERNE_AME);
        }
        a.b.pancarte(mx + 1, Y + 2, z2 + 1, "dark_oak", "south", "light_purple", "<bold>Labyrinthe", "",
                "On s'y perd…", "");
    }

    /** La cour devant le manoir : la fontaine, les lampadaires, les arbres morts. */
    private void cour() {
        int cz = 25;
        a.b.p.cylindre(0, cz, Y - 1, Y, 4.4, "stone_bricks");
        a.b.p.cylindre(0, cz, Y, Y, 3.4, "water[level=0]");
        for (int x = -5; x <= 5; x++) {
            for (int z = cz - 5; z <= cz + 5; z++) {
                double d = Math.sqrt(x * x + (z - cz) * (z - cz));
                if (d > 3.4 && d <= 4.4) {
                    a.bloc(x, Y + 1, z, "stone_brick_wall");
                } else if (d <= 3.4) {
                    a.m.effacer(x, Y + 1, z);
                }
            }
        }
        a.b.p.colonne(0, cz, Y + 1, Y + 3, "chiseled_stone_bricks");
        a.bloc(0, Y + 4, cz, CITROUILLE_LUMINEUSE);
        // les lampadaires le long de l'allée
        for (int z = 16; z <= 38; z += 6) {
            for (int x : new int[]{-4, 4}) {
                a.b.p.colonne(x, z, Y + 1, Y + 3, "dark_oak_fence");
                a.bloc(x, Y + 4, z, LANTERNE_AME);
            }
        }
        // des citrouilles et des pots le long des murs du manoir
        for (int x = X1 + 1; x <= X2 - 1; x += 3) {
            if (Math.abs(x) <= 3) {
                continue;
            }
            a.siVide(x, Y + 1, Z2 + 1, (x & 1) == 0 ? CITROUILLE : CITROUILLE_LUMINEUSE);
            a.siVide(x, Y + 1, Z1 - 1, (x & 1) == 0 ? TONNEAU : POT_MORT);
        }
        for (int z = Z1 + 1; z <= Z2 - 1; z += 3) {
            a.siVide(X1 - 1, Y + 1, z, (z & 1) == 0 ? CHAUDRON : CITROUILLE);
            a.siVide(X2 + 1, Y + 1, z, (z & 1) == 0 ? BUCHE : LANTERNE_AME);
        }
        int[][] arbres = {{-14, 22}, {14, 22}, {-12, 34}, {12, 34}, {-20, -24}, {20, -24}, {-36, 10}, {36, 12},
                {-24, -14}, {24, -16}};
        for (int[] t : arbres) {
            if (a.m.vide(t[0], Y + 1, t[1])) {
                arbreMort(t[0], Y, t[1], 5 + a.r.nextInt(3));
            }
        }
        a.semer(-40, -22, 40, -18, Y, 0.03, TONNEAU, CITROUILLE, BUCHE, POT_MORT);
        a.semer(-20, 14, 20, 40, Y, 0.01, CITROUILLE, CITROUILLE_LUMINEUSE, STELE);
    }

    private void bords() {
        // un vieux mur et sa grille tout autour, avec des lanternes d'âme
        for (int i = -G; i <= G; i++) {
            for (int[] p : new int[][]{{i, -G}, {i, G}, {-G, i}, {G, i}}) {
                a.bloc(p[0], Y + 1, p[1], (i & 3) == 0 ? "mossy_stone_bricks" : "stone_bricks");
                a.bloc(p[0], Y + 2, p[1], "iron_bars");
                a.bloc(p[0], Y + 3, p[1], "iron_bars");
            }
        }
        for (int i = -G; i <= G; i += 6) {
            for (int[] p : new int[][]{{i, -G}, {i, G}, {-G, i}, {G, i}}) {
                a.b.p.colonne(p[0], p[1], Y + 1, Y + 3, "stone_bricks");
                a.bloc(p[0], Y + 4, p[1], LANTERNE_AME);
            }
        }
        // la grille d'entrée (fermée : on est enfermé avec les fantômes)
        for (int x = -2; x <= 2; x++) {
            a.bloc(x, Y + 1, G, "iron_bars");
        }
    }

    private void departs() {
        int[][] d = {{-6, 16}, {6, 16}, {-8, 21}, {8, 21}, {-8, 29}, {8, 29}, {-6, 33}, {6, 33}, {-12, 18},
                {12, 18}, {-14, 28}, {14, 28}, {-3, 36}, {3, 36}, {-10, 38}, {10, 38}, {-17, 32}, {17, 32}};
        for (int[] p : d) {
            a.b.departLibre(p[0], Y, p[1], 180);
        }
    }
}
