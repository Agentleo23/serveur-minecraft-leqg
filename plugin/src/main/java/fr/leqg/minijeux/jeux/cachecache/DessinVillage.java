package fr.leqg.minijeux.jeux.cachecache;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;

import static fr.leqg.minijeux.jeux.cachecache.Atelier.BIBLIOTHEQUE;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.CHAUDRON;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.CITROUILLE;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.COMPOSTEUR;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.ENCLUME;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.ETABLI;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.FOIN;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.FOURNEAU;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.FUMOIR;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.LANTERNE;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.MELON;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.POT;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.POTIRON;
import static fr.leqg.minijeux.jeux.cachecache.Atelier.TONNEAU;

/**
 * « Le Village du QG » (logique pure) : un village en fête en fin d'après-midi, au milieu des collines.
 * <ul>
 *   <li>la <b>place du marché</b> au centre : un puits, quatre étals sous leurs auvents rayés, des tonneaux, des
 *       potirons, des melons et des pots de fleurs partout ;</li>
 *   <li>l'<b>auberge</b> (nord-ouest) sur deux étages : la salle et son comptoir de tonneaux, la cuisine, les chambres et
 *       la bibliothèque à l'étage ;</li>
 *   <li>la <b>grange</b> (nord-est) et son fenil, pleine de foin, et le champ de citrouilles ;</li>
 *   <li>la <b>forge</b> (sud-ouest) : enclumes, fourneaux, chaudrons ;</li>
 *   <li>le <b>moulin</b> (sud-est) : une tour de trois étages pleine de tonneaux et de sacs (composteurs) ;</li>
 *   <li>trois <b>maisons</b> (ouest, est, sud) avec leurs établis, bibliothèques et pots de fleurs.</li>
 * </ul>
 * La salle d'attente des chercheurs est sous la place. Murs invisibles tout autour.
 */
final class DessinVillage {

    static final int Y = 64;
    static final int G = 44;
    static final int Y_PLAFOND = Y + 26;
    static final int COLLINES = 76;

    /** Aucune case où l'on marche à l'abri n'est plus sombre que ça (des lanternes sont accrochées sinon). */
    static final int ECLAIRAGE = 7;

    private final Atelier a;

    private DessinVillage(long graine) {
        this.a = new Atelier(graine ^ 0x56494C4C41L);
    }

    static PlanCache dessiner(long graine) {
        DessinVillage d = new DessinVillage(graine);
        d.deguisements();
        d.terrain();
        d.chemins();
        d.place();
        d.auberge(-40, -40);
        d.grange(18, -40);
        d.champ();
        d.forge(-40, 18);
        d.moulin(22, 20);
        d.maison(-41, -8, -31, 4, "oak", "calcite", "red");
        d.maison(31, -6, 41, 6, "spruce", "light_gray_terracotta", "blue");
        d.maison(-6, 30, 6, 40, "birch", "smooth_sandstone", "green");
        d.banquet();
        d.potager();
        d.charpentier();
        d.mare();
        d.verger();
        d.bords();
        d.ruelles();
        d.zones();
        d.departs();
        d.a.salleAttente(0, Y - 14, 0, "stone_bricks", "spruce_planks", "grange");
        d.a.sortie(0, Y, -4, 180f);
        d.a.sortie(0, Y, 4, 0f);
        d.a.sortie(-4, Y, 0, 90f);
        d.a.sortie(4, Y, 0, -90f);
        d.a.eclairerLeNoir(new int[]{-G + 1, Y + 1, -G + 1, G - 1, Y_PLAFOND - 1, G - 1}, true, ECLAIRAGE, "lantern");
        d.a.degagerDeparts();
        d.a.b.enclos(-G, Y + 1, -G, G, Y_PLAFOND, G);
        d.a.m.relier();
        d.a.b.orienter(0, 0);
        PlanArene.Point spect = new PlanArene.Point(0.5, Y + 30, 52.5, 180f, 35f);
        return new PlanCache(CarteCacheCache.VILLAGE, d.a.m, d.a.b.departs, d.a.salle, d.a.sorties, spect, 11000,
                new int[]{-G + 1, Y + 1, -G + 1, G - 1, Y_PLAFOND - 1, G - 1},
                java.util.List.copyOf(d.a.deguisements.values()), d.a.b.ornements, d.a.zones);
    }

    /** Les coins du village (pour « bonnes cachettes : … » dans le menu). */
    private void zones() {
        a.zone("le marché", -13, -13, 13, 13);
        a.zone("l'auberge", -40, -40, -16, -20);
        a.zone("la grange", 18, -40, 40, -23);
        a.zone("le champ", 17, -21, 41, -9);
        a.zone("la forge", -40, 17, -14, 35);
        a.zone("le moulin", 21, 19, 37, 34);
        a.zone("le banquet", -11, -38, 11, -24);
        a.zone("le potager", -29, 5, -15, 15);
        a.zone("le charpentier", 7, 29, 21, 39);
        a.zone("la mare", -28, 33, -12, 43);
        a.zone("les maisons", -42, -9, -30, 5);
        a.zone("les maisons", 30, -7, 42, 7);
        a.zone("les maisons", -7, 29, 7, 41);
        a.zone("les ruelles", -G, -G, G, G);
    }

    private void deguisements() {
        a.deguisement("tonneau", "un tonneau", TONNEAU);
        a.deguisement("foin", "une botte de foin", FOIN);
        a.deguisement("citrouille", "une citrouille", CITROUILLE);
        a.deguisement("potiron", "un potiron", POTIRON);
        a.deguisement("melon", "un melon", MELON);
        a.deguisement("enclume", "une enclume", ENCLUME);
        a.deguisement("etabli", "un établi", ETABLI);
        a.deguisement("lanterne", "une lanterne", LANTERNE);
        a.deguisement("chaudron", "un chaudron", CHAUDRON);
        a.deguisement("pot", "un pot de fleurs", POT);
        a.deguisement("composteur", "un sac de grain", COMPOSTEUR);
        a.deguisement("bibliotheque", "une bibliothèque", BIBLIOTHEQUE);
        a.deguisement("fourneau", "un fourneau", FOURNEAU);
    }

    // ════════════════════════════════════════════════════════════
    //  Le terrain
    // ════════════════════════════════════════════════════════════

    private void terrain() {
        for (int x = -COLLINES; x <= COLLINES; x++) {
            for (int z = -COLLINES; z <= COLLINES; z++) {
                int loin = Math.max(Math.abs(x), Math.abs(z));
                boolean dedans = loin <= G;
                int h = dedans ? 0 : (int) Math.round(1.5 * Math.sin(x * 0.19) + 1.3 * Math.cos(z * 0.23)
                        + Math.max(0, loin - G) / 2.6);
                int top = Y + Math.max(0, h);
                a.b.boite(x, Y - 4, z, x, top - 1, z, "dirt");
                a.bloc(x, Y - 5, z, "stone");
                a.bloc(x, top, z, "grass_block[snowy=false]");
                if (!dedans && loin > G + 3 && a.r.nextDouble() < 0.035) {
                    if (a.r.nextBoolean()) {
                        a.arbre(x, top, z, 5 + a.r.nextInt(3), "oak_log", a.r.nextBoolean() ? "oak_leaves"
                                : "birch_leaves");
                    } else {
                        a.sapin(x, top, z, 7 + a.r.nextInt(4));
                    }
                } else if (!dedans && a.r.nextDouble() < 0.08) {
                    a.siVide(x, top + 1, z, a.r.nextBoolean() ? "short_grass" : "fern");
                }
            }
        }
        // des fleurs et de l'herbe dans le village
        for (int x = -G + 1; x < G; x++) {
            for (int z = -G + 1; z < G; z++) {
                if (a.r.nextDouble() < 0.06) {
                    a.siVide(x, Y + 1, z, a.r.nextDouble() < 0.7 ? "short_grass"
                            : Decor.FLEURS.get(a.r.nextInt(Decor.FLEURS.size())));
                }
            }
        }
    }

    /** Les chemins de terre battue entre la place et chaque bâtiment. */
    private void chemins() {
        int[][] traces = {{0, 0, -28, -18}, {0, 0, 28, -18}, {0, 0, -28, 24}, {0, 0, 26, 24}, {0, 0, -34, -2},
                {0, 0, 34, 0}, {0, 0, 0, 30}};
        for (int[] t : traces) {
            int n = Math.max(Math.abs(t[2] - t[0]), Math.abs(t[3] - t[1]));
            for (int i = 0; i <= n; i++) {
                int x = t[0] + (t[2] - t[0]) * i / n;
                int z = t[1] + (t[3] - t[1]) * i / n;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (a.m.est(x + dx, Y, z + dz, "grass_block")) {
                            a.bloc(x + dx, Y, z + dz, a.r.nextDouble() < 0.8 ? "dirt_path" : "coarse_dirt");
                            a.m.effacer(x + dx, Y + 1, z + dz);
                        }
                    }
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La place du marché
    // ════════════════════════════════════════════════════════════

    private void place() {
        // le pavé, en rond
        for (int x = -13; x <= 13; x++) {
            for (int z = -13; z <= 13; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d <= 13.4) {
                    String pave = d > 12.4 ? "polished_andesite" : (x + z & 3) == 0 ? "mossy_cobblestone"
                            : a.r.nextDouble() < 0.25 ? "andesite" : "cobblestone";
                    a.bloc(x, Y, z, pave);
                    a.m.effacer(x, Y + 1, z);
                }
            }
        }
        // le puits
        a.b.p.cylindre(0, 0, Y - 6, Y, 2.3, "cobblestone");
        a.b.p.cylindre(0, 0, Y - 5, Y, 1.4, "water[level=0]");
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
            a.b.p.colonne(c[0], c[1], Y + 1, Y + 3, "oak_fence");
        }
        for (int x = -2; x <= 2; x++) {
            a.bloc(x, Y + 4, -2, Etats.escalier("spruce_stairs", "south", false));
            a.bloc(x, Y + 4, 2, Etats.escalier("spruce_stairs", "north", false));
            a.bloc(x, Y + 4, -1, "spruce_planks");
            a.bloc(x, Y + 4, 1, "spruce_planks");
            a.bloc(x, Y + 5, 0, Etats.dalle("spruce_slab", "bottom"));
            a.bloc(x, Y + 4, 0, "spruce_planks");
        }
        a.b.suspension(0, Y + 4, 0, 1, "lantern");
        // le rebord du puits : on ne tombe pas dedans (un muret)
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 1.9 && d <= 2.9) {
                    a.siVide(x, Y + 1, z, "cobblestone_wall");
                }
            }
        }
        // les quatre étals
        a.etal(-8, -7, Y, "south", "red_wool", "white_wool", POTIRON, MELON, TONNEAU, POTIRON);
        a.etal(8, -7, Y, "south", "yellow_wool", "white_wool", TONNEAU, FOIN, TONNEAU, POT);
        a.etal(-8, 8, Y, "north", "blue_wool", "white_wool", MELON, POT, LANTERNE, TONNEAU);
        a.etal(8, 8, Y, "north", "lime_wool", "white_wool", CITROUILLE, POTIRON, FOIN, COMPOSTEUR);
        // des tonneaux et des caisses entassés entre les étals
        int[][] tas = {{-12, -1}, {12, 1}, {-1, -12}, {1, 12}};
        for (int[] t : tas) {
            a.pile(t[0], Y, t[1], TONNEAU, 1);
            a.pile(t[0] + 1, Y, t[1], TONNEAU, 2);
            a.pile(t[0], Y, t[1] + 1, FOIN, 1);
        }
        a.semer(-11, -11, 11, 11, Y, 0.05, TONNEAU, POTIRON, MELON, POT, COMPOSTEUR, LANTERNE);
        // lampadaires autour de la place
        for (int i = 0; i < 8; i++) {
            double ang = Math.PI / 4 * i + Math.PI / 8;
            int x = (int) Math.round(Math.cos(ang) * 11.5);
            int z = (int) Math.round(Math.sin(ang) * 11.5);
            a.b.p.colonne(x, z, Y + 1, Y + 3, "spruce_fence");
            a.bloc(x, Y + 4, z, LANTERNE);
        }
        // des guirlandes de bannières au-dessus de la place
        for (int i = -10; i <= 10; i += 2) {
            a.bloc(i, Y + 6, -10, Etats.banniereMurale(i % 4 == 0 ? "red" : "yellow", "south"));
            a.bloc(i, Y + 6, 10, Etats.banniereMurale(i % 4 == 0 ? "blue" : "white", "north"));
        }
        for (int i = -10; i <= 10; i++) {
            a.bloc(i, Y + 7, -10, "oak_fence");
            a.bloc(i, Y + 7, 10, "oak_fence");
        }
        a.b.p.colonne(-11, -10, Y + 1, Y + 7, "stripped_oak_log[axis=y]");
        a.b.p.colonne(11, -10, Y + 1, Y + 7, "stripped_oak_log[axis=y]");
        a.b.p.colonne(-11, 10, Y + 1, Y + 7, "stripped_oak_log[axis=y]");
        a.b.p.colonne(11, 10, Y + 1, Y + 7, "stripped_oak_log[axis=y]");
        a.b.pancarte(-11, Y + 3, 9, "oak", "south", "gold", "<bold>Marché", "du QG", "", "Tout est frais !");
    }

    // ════════════════════════════════════════════════════════════
    //  L'auberge (deux étages)
    // ════════════════════════════════════════════════════════════

    private void auberge(int x0, int z0) {
        int x1 = x0;
        int z1 = z0;
        int x2 = x0 + 22;
        int z2 = z0 + 18;
        int y1 = Y;
        int y2 = Y + 5;
        a.b.boite(x1, Y - 1, z1, x2, Y, z2, "cobblestone");
        a.coque(x1, z1, x2, z2, y1, 10, "calcite", "dark_oak_log[axis=y]", "spruce_planks");
        a.b.parquet(x1 + 1, z1 + 1, x2 - 1, z2 - 1, y1, "spruce_planks", "stripped_spruce_log[axis=x]", true);
        // les colombages
        for (int x = x1; x <= x2; x += 4) {
            a.b.p.colonne(x, z1, y1 + 1, y1 + 10, "dark_oak_log[axis=y]");
            a.b.p.colonne(x, z2, y1 + 1, y1 + 10, "dark_oak_log[axis=y]");
        }
        for (int x = x1; x <= x2; x++) {
            a.bloc(x, y2, z1, "dark_oak_log[axis=x]");
            a.bloc(x, y2, z2, "dark_oak_log[axis=x]");
        }
        for (int z = z1; z <= z2; z++) {
            a.bloc(x1, y2, z, "dark_oak_log[axis=z]");
            a.bloc(x2, y2, z, "dark_oak_log[axis=z]");
        }
        // l'étage (plancher), avec la trémie de l'escalier
        a.b.sol(x1 + 1, z1 + 1, x2 - 1, z2 - 1, y2, "spruce_planks");
        // fenêtres
        for (int y : new int[]{y1 + 2, y2 + 2}) {
            a.fenetres(x1, z1, x2, z1, y, 4, "glass_pane");
            a.fenetres(x1, z2, x2, z2, y, 4, "glass_pane");
            a.fenetres(x1, z1, x1, z2, y, 4, "glass_pane");
            a.fenetres(x2, z1, x2, z2, y, 4, "glass_pane");
        }
        // portes (sud et est), ouvertes en grand
        a.b.passage(x0 + 10, z2, x0 + 12, z2, y1 + 1, 3);
        a.b.passage(x2, z0 + 8, x2, z0 + 10, y1 + 1, 3);
        a.cadrePorte(x0 + 10, z2, x0 + 12, z2, y1, 3, "dark_oak", 0, 1);
        a.cadrePorte(x2, z0 + 8, x2, z0 + 10, y1, 3, "dark_oak", 1, 0);
        a.enseigne(x0 + 6, y1 + 4, z2, "south", "dark_oak", "gold", "Auberge", "du QG", "Bières", "et lits");
        a.volets(x1, z2, x2, z2, y1 + 2, 0, 1, "dark_oak", true);
        a.volets(x1, z2, x2, z2, y2 + 2, 0, 1, "dark_oak", false);
        a.volets(x2, z1, x2, z2, y1 + 2, 1, 0, "dark_oak", true);
        // ── la salle ──
        // le comptoir : des tonneaux, avec un plateau
        for (int x = x1 + 2; x <= x1 + 9; x++) {
            a.bloc(x, y1 + 1, z1 + 4, TONNEAU);
        }
        for (int x = x1 + 1; x <= x1 + 9; x++) {
            a.bloc(x, y1 + 1, z1 + 1, TONNEAU);
            a.bloc(x, y1 + 2, z1 + 1, (x & 1) == 0 ? TONNEAU : null);
        }
        a.bloc(x1 + 1, y1 + 1, z1 + 4, TONNEAU);
        // tables et chaises
        for (int[] t : new int[][]{{x1 + 4, z1 + 9}, {x1 + 4, z1 + 14}, {x1 + 9, z1 + 12}, {x1 + 14, z1 + 14}}) {
            a.b.table(t[0], y1, t[1], "spruce");
            a.b.chaise(t[0] - 1, y1, t[1], "spruce", "east");
            a.b.chaise(t[0] + 1, y1, t[1], "spruce", "west");
            a.bloc(t[0], y1 + 3, t[1], null);
        }
        a.b.cheminee(x1 + 1, y1, z1 + 12, "east", 4, "bricks");
        // la cuisine (est de la salle)
        a.b.mur(x1 + 16, z1 + 1, x1 + 16, z1 + 7, y1 + 1, y1 + 4, "spruce_planks");
        a.b.passage(x1 + 16, z1 + 5, x1 + 16, z1 + 6, y1 + 1, 2);
        a.bloc(x1 + 17, y1 + 1, z1 + 1, FOURNEAU);
        a.bloc(x1 + 18, y1 + 1, z1 + 1, FOURNEAU);
        a.bloc(x1 + 19, y1 + 1, z1 + 1, CHAUDRON);
        a.bloc(x1 + 20, y1 + 1, z1 + 1, CHAUDRON);
        a.bloc(x1 + 21, y1 + 1, z1 + 1, TONNEAU);
        a.bloc(x1 + 21, y1 + 1, z1 + 3, TONNEAU);
        a.bloc(x1 + 21, y1 + 1, z1 + 4, ETABLI);
        a.bloc(x1 + 19, y1 + 1, z1 + 5, POTIRON);
        a.bloc(x1 + 18, y1 + 1, z1 + 6, MELON);
        a.b.suspension(x1 + 19, y2, z1 + 4, 1, "lantern");
        a.poutres(x1, z1 + 8, x1 + 15, z2, y2, "spruce", true, 3);
        // lustres de la salle
        a.b.lustre(x1 + 6, y2, z1 + 11, 1, "spruce");
        a.b.lustre(x1 + 13, y2, z1 + 12, 1, "spruce");
        a.semer(x1 + 1, z1 + 6, x2 - 1, z2 - 1, y1, 0.03, TONNEAU, POT, LANTERNE);
        // ── l'escalier ──
        a.b.vider(x1 + 18, y2, z1 + 9, x1 + 21, y2, z1 + 16);
        a.b.escalier(x1 + 21, z1 + 16, y1, "north", 2, 5, "spruce_stairs", "spruce_planks");
        for (int z = z1 + 9; z <= z1 + 16; z++) {
            a.siVide(x1 + 19, y2 + 1, z, "spruce_fence");
        }
        a.b.vider(x1 + 19, y2 + 1, z1 + 9, x1 + 19, y2 + 1, z1 + 10);
        a.b.sol(x1 + 18, z1 + 9, x1 + 21, z1 + 10, y2, "spruce_planks");
        // ── l'étage : un couloir, trois chambres, la bibliothèque ──
        a.b.mur(x1 + 1, z1 + 8, x1 + 17, z1 + 8, y2 + 1, y2 + 4, "calcite");
        for (int x : new int[]{x1 + 6, x1 + 12}) {
            a.b.mur(x, z1 + 1, x, z1 + 7, y2 + 1, y2 + 4, "calcite");
        }
        // les chambres et le couloir : un soubassement de bois, des poutres
        a.soubassement(x1, z1, x1 + 6, z1 + 8, y2, "calcite", "stripped_spruce_log[axis=y]");
        a.soubassement(x1 + 6, z1, x1 + 12, z1 + 8, y2, "calcite", "stripped_spruce_log[axis=y]");
        a.soubassement(x1 + 12, z1, x1 + 18, z1 + 8, y2, "calcite", "stripped_spruce_log[axis=y]");
        a.soubassement(x1, z1 + 8, x2, z2, y2, "calcite", "stripped_spruce_log[axis=y]");
        a.soubassement(x1, z1, x2, z2, y1, "calcite", "stripped_spruce_log[axis=y]");
        for (int x : new int[]{x1 + 3, x1 + 9, x1 + 15}) {
            a.b.porte(x, y2 + 1, z1 + 8, "spruce", "north", true, false);
        }
        String[] couleurs = {"red", "blue", "green"};
        for (int i = 0; i < 3; i++) {
            int cx = x1 + 1 + i * 6;
            a.b.lit(cx + 1, y2, z1 + 1, couleurs[i], "north");
            a.bloc(cx + 3, y2 + 1, z1 + 1, BIBLIOTHEQUE);
            a.bloc(cx + 4, y2 + 1, z1 + 1, BIBLIOTHEQUE);
            a.bloc(cx + 4, y2 + 2, z1 + 1, POT);
            a.bloc(cx + 4, y2 + 1, z1 + 5, TONNEAU);
            a.bloc(cx, y2 + 1, z1 + 6, ETABLI);
            a.b.tapis(cx + 1, z1 + 3, cx + 3, z1 + 5, y2, couleurs[i], "white");
            a.b.suspension(cx + 2, y2 + 5, z1 + 4, 1, "lantern");
            // une table de chevet, une malle au pied du lit
            a.b.table(cx + 3, y2, z1 + 3, "spruce");
            a.bloc(cx + 1, y2 + 1, z1 + 4, "chest[facing=south,type=single,waterlogged=false]");
        }
        // la bibliothèque (sud de l'étage)
        a.b.bibliotheque(x1 + 1, z2 - 1, x1 + 16, z2 - 1, y2, 3, "north");
        for (int x = x1 + 2; x <= x1 + 15; x += 3) {
            a.bloc(x, y2 + 1, z1 + 13, BIBLIOTHEQUE);
            a.bloc(x + 1, y2 + 1, z1 + 13, BIBLIOTHEQUE);
        }
        a.b.fauteuil(x1 + 4, y2, z1 + 11, "spruce", "south", "spruce");
        a.b.fauteuil(x1 + 11, y2, z1 + 11, "spruce", "south", "spruce");
        a.b.lustre(x1 + 8, y2 + 5, z1 + 13, 1, "spruce");
        a.b.suspension(x1 + 3, y2 + 5, z1 + 15, 1, "lantern");
        a.b.suspension(x1 + 14, y2 + 5, z1 + 15, 1, "lantern");
        a.semer(x1 + 1, z1 + 9, x1 + 17, z2 - 2, y2, 0.03, POT, LANTERNE, BIBLIOTHEQUE);
        // le toit
        a.toit(x1, z1, x2, z2, y1 + 11, "dark_oak_stairs", "dark_oak_planks", "calcite", true);
        // la terrasse devant l'auberge
        for (int x = x0 + 4; x <= x0 + 18; x += 7) {
            a.b.table(x, Y, z2 + 3, "oak");
            a.b.chaise(x - 1, Y, z2 + 3, "oak", "east");
            a.b.chaise(x + 1, Y, z2 + 3, "oak", "west");
        }
        a.pile(x2 + 1, Y, z2 - 2, TONNEAU, 2);
        a.pile(x2 + 1, Y, z2 - 3, TONNEAU, 1);
        a.pile(x2 + 2, Y, z2 - 2, TONNEAU, 1);
    }

    // ════════════════════════════════════════════════════════════
    //  La grange et le champ
    // ════════════════════════════════════════════════════════════

    private void grange(int x0, int z0) {
        int x1 = x0;
        int z1 = z0;
        int x2 = x0 + 22;
        int z2 = z0 + 16;
        int yf = Y + 6; // le fenil
        a.coque(x1, z1, x2, z2, Y, 9, "spruce_planks", "stripped_birch_log[axis=y]", "spruce_planks");
        // un sol de paille (bottes couchées) et de terre battue
        for (int x = x1 + 1; x <= x2 - 1; x++) {
            for (int z = z1 + 1; z <= z2 - 1; z++) {
                double t = a.r.nextDouble();
                a.bloc(x, Y, z, t < 0.45 ? "hay_block[axis=x]" : t < 0.8 ? "hay_block[axis=z]" : "coarse_dirt");
            }
        }
        for (int x = x1; x <= x2; x += 3) {
            a.b.p.colonne(x, z1, Y + 1, Y + 9, "stripped_spruce_log[axis=y]");
            a.b.p.colonne(x, z2, Y + 1, Y + 9, "stripped_spruce_log[axis=y]");
        }
        // murs rouges entre les poteaux
        for (int x = x1 + 1; x < x2; x++) {
            if (x % 3 != Math.floorMod(x1, 3)) {
                a.b.p.colonne(x, z1, Y + 1, Y + 9, "red_terracotta");
                a.b.p.colonne(x, z2, Y + 1, Y + 9, "red_terracotta");
            }
        }
        for (int z = z1 + 1; z < z2; z++) {
            a.b.p.colonne(x1, z, Y + 1, Y + 9, "red_terracotta");
            a.b.p.colonne(x2, z, Y + 1, Y + 9, "red_terracotta");
        }
        // les coins blancs
        for (int[] c : new int[][]{{x1, z1}, {x1, z2}, {x2, z1}, {x2, z2}}) {
            a.b.p.colonne(c[0], c[1], Y + 1, Y + 9, "stripped_birch_log[axis=y]");
        }
        // les grandes portes (sud), ouvertes en grand : 5 × 5, cadre blanc, et les deux battants rabattus contre la
        // façade (rouges à croisillons blancs)
        a.b.passage(x0 + 9, z2, x0 + 13, z2, Y + 1, 5);
        for (int x = x0 + 8; x <= x0 + 14; x++) {
            a.bloc(x, Y + 6, z2, "stripped_birch_log[axis=x]");
        }
        a.b.p.colonne(x0 + 8, z2, Y + 1, Y + 5, "stripped_birch_log[axis=y]");
        a.b.p.colonne(x0 + 14, z2, Y + 1, Y + 5, "stripped_birch_log[axis=y]");
        for (int s = -1; s <= 1; s += 2) {
            int bx = s < 0 ? x0 + 3 : x0 + 15;
            for (int i = 0; i < 5; i++) {
                for (int j = 0; j < 5; j++) {
                    boolean bord = i == 0 || i == 4 || j == 0 || j == 4;
                    boolean croix = i == j || i == 4 - j;
                    a.bloc(bx + i, Y + 1 + j, z2 + 1, bord || croix ? "birch_planks" : "red_terracotta");
                }
            }
        }
        a.b.passage(x1, z0 + 7, x1, z0 + 9, Y + 1, 3);
        // le fenil : un plancher sur la moitié nord, une échelle et un escalier
        a.b.sol(x1 + 1, z1 + 1, x2 - 1, z1 + 7, yf, "spruce_planks");
        for (int x = x1 + 1; x <= x2 - 1; x++) {
            a.siVide(x, yf + 1, z1 + 8, "spruce_fence");
        }
        a.b.vider(x1 + 3, yf + 1, z1 + 8, x1 + 3, yf + 2, z1 + 8);
        a.b.vider(x2 - 3, yf + 1, z1 + 8, x2 - 3, yf + 2, z1 + 8);
        a.b.escalier(x1 + 3, z1 + 14, Y, "north", 1, 6, "spruce_stairs", "spruce_planks");
        a.b.vider(x1 + 3, yf, z1 + 8, x1 + 3, yf, z1 + 8);
        a.b.sol(x1 + 3, z1 + 8, x1 + 3, z1 + 8, yf, "spruce_planks");
        a.b.echelle(x2 - 3, z1 + 9, Y + 1, yf + 1, "south");
        a.b.vider(x2 - 3, yf, z1 + 8, x2 - 3, yf, z1 + 8);
        // le foin : des tas dans le fenil et en bas
        a.tas(x1 + 6, z1 + 1, x1 + 11, z1 + 5, yf, 3, FOIN);
        a.tas(x1 + 14, z1 + 2, x1 + 19, z1 + 6, yf, 2, FOIN);
        a.semer(x1 + 1, z1 + 1, x2 - 1, z1 + 7, yf, 0.1, FOIN, TONNEAU, COMPOSTEUR);
        a.tas(x1 + 15, z1 + 10, x1 + 20, z1 + 14, Y, 2, FOIN);
        a.tas(x1 + 1, z1 + 1, x1 + 4, z1 + 5, Y, 2, FOIN);
        a.semer(x1 + 1, z1 + 1, x2 - 1, z2 - 1, Y, 0.06, FOIN, COMPOSTEUR, TONNEAU, POTIRON);
        // les stalles (sud-ouest)
        for (int x = x1 + 5; x <= x1 + 8; x++) {
            a.bloc(x, Y + 1, z1 + 10, "spruce_fence");
        }
        a.bloc(x1 + 6, Y + 1, z1 + 13, CHAUDRON);
        a.bloc(x1 + 7, Y + 1, z1 + 15, COMPOSTEUR);
        a.bloc(x1 + 8, Y + 1, z1 + 15, COMPOSTEUR);
        // lumières : des lanternes au bout de chaînes, en bas et au fenil
        for (int x = x1 + 4; x < x2; x += 5) {
            a.b.suspension(x, Y + 9, z1 + 11, 2, "lantern");
            a.b.suspension(x, Y + 9, z1 + 4, 0, "lantern");
        }
        // le toit brisé (deux pentes, comme une vraie grange) ; les pignons à l'ouest et à l'est
        a.toitBrise(x1, z1, x2, z2, Y + 10, "dark_oak_stairs", "dark_oak_planks", "red_terracotta", false);
        // la porte du fenil dans le pignon est, une poulie au-dessus (chaîne et lanterne), une rambarde
        int zp = (z1 + z2) / 2;
        a.b.vider(x2, Y + 11, zp - 1, x2, Y + 13, zp);
        for (int z = zp - 1; z <= zp; z++) {
            a.bloc(x2, Y + 11, z, "spruce_fence");
        }
        a.b.p.colonne(x2, zp - 2, Y + 11, Y + 13, "stripped_birch_log[axis=y]");
        a.b.p.colonne(x2, zp + 1, Y + 11, Y + 13, "stripped_birch_log[axis=y]");
        a.bloc(x2 + 1, Y + 14, zp, "stripped_spruce_log[axis=x]");
        a.bloc(x2 + 2, Y + 14, zp, "stripped_spruce_log[axis=x]");
        a.bloc(x2 + 2, Y + 13, zp, Etats.chaine("iron_chain", 'y'));
        a.bloc(x2 + 2, Y + 12, zp, Etats.chaine("iron_chain", 'y'));
        a.bloc(x2 + 2, Y + 11, zp, Etats.lanterne("lantern", true));
        // l'enseigne, bien lisible au-dessus des portes
        a.b.pancarte(x0 + 11, Y + 7, z2 + 1, "spruce", "south", "gold", "<bold>Grange", "", "Attention", "au foin !");
    }

    private void champ() {
        // le champ de citrouilles et de melons, devant la grange
        for (int x = 18; x <= 40; x++) {
            for (int z = -20; z <= -10; z++) {
                if (z == -15 || x == 29) {
                    a.bloc(x, Y, z, "dirt_path");
                    a.m.effacer(x, Y + 1, z);
                    continue;
                }
                a.bloc(x, Y, z, (x & 1) == 0 ? "rooted_dirt" : "coarse_dirt");
                a.m.effacer(x, Y + 1, z);
                double t = a.r.nextDouble();
                if (t < 0.22) {
                    a.bloc(x, Y + 1, z, POTIRON);
                } else if (t < 0.30) {
                    a.bloc(x, Y + 1, z, CITROUILLE);
                } else if (t < 0.40) {
                    a.bloc(x, Y + 1, z, MELON);
                } else if (t < 0.55) {
                    a.bloc(x, Y + 1, z, "short_grass");
                }
            }
        }
        // l'épouvantail
        a.b.p.colonne(34, -12, Y + 1, Y + 2, "oak_fence");
        a.bloc(34, Y + 3, -12, FOIN);
        a.bloc(34, Y + 4, -12, CITROUILLE);
        a.bloc(33, Y + 3, -12, "oak_fence");
        a.bloc(35, Y + 3, -12, "oak_fence");
        // la clôture du champ
        for (int x = 17; x <= 41; x++) {
            a.siVide(x, Y + 1, -21, "oak_fence");
            a.siVide(x, Y + 1, -9, x >= 27 && x <= 31 ? null : "oak_fence");
        }
        a.b.vider(28, Y + 1, -9, 30, Y + 1, -9);
    }

    // ════════════════════════════════════════════════════════════
    //  La forge
    // ════════════════════════════════════════════════════════════

    private void forge(int x0, int z0) {
        int x1 = x0;
        int z1 = z0;
        int x2 = x0 + 17;
        int z2 = z0 + 16;
        a.b.sol(x1, z1, x2, z2, Y, "stone_bricks");
        a.b.damier(x1 + 1, z1 + 1, x2 - 1, z2 - 1, Y, "polished_andesite", "stone_bricks");
        // poteaux et toit (ouverte sur deux côtés)
        for (int x = x1; x <= x2; x += 4) {
            for (int z : new int[]{z1, z2}) {
                a.b.p.colonne(x, z, Y + 1, Y + 5, "dark_oak_log[axis=y]");
            }
        }
        for (int z = z1; z <= z2; z += 4) {
            a.b.p.colonne(x1, z, Y + 1, Y + 5, "dark_oak_log[axis=y]");
        }
        // le mur du fond (ouest) et le mur nord, en pierre
        a.b.mur(x1, z1 + 1, x1, z2 - 1, Y + 1, Y + 5, "cobblestone");
        a.b.mur(x1 + 1, z1, x2 - 4, z1, Y + 1, Y + 5, "cobblestone");
        a.b.passage(x1, z0 + 7, x1, z0 + 8, Y + 1, 3);
        a.toit(x1, z1, x2, z2, Y + 6, "stone_brick_stairs", "stone_bricks", "cobblestone", false);
        // la cheminée et le grand foyer
        a.b.boite(x1 + 1, Y + 1, z1 + 1, x1 + 3, Y + 1, z1 + 3, "bricks");
        a.bloc(x1 + 2, Y + 1, z1 + 2, "magma_block");
        a.b.p.colonne(x1 + 1, z1 + 1, Y + 2, Y + 14, "bricks");
        a.b.p.colonne(x1 + 2, z1 + 1, Y + 2, Y + 14, "bricks");
        a.b.p.colonne(x1 + 1, z1 + 2, Y + 2, Y + 14, "bricks");
        a.bloc(x1 + 2, Y + 2, z1 + 2, "lava_cauldron");
        // enclumes, fourneaux, chaudrons, établis, tables de forgeron
        int[][] enclumes = {{x1 + 6, z1 + 4}, {x1 + 9, z1 + 4}, {x1 + 12, z1 + 4}, {x1 + 6, z1 + 9},
                {x1 + 10, z1 + 9}, {x1 + 14, z1 + 11}};
        for (int[] e : enclumes) {
            a.bloc(e[0], Y + 1, e[1], ENCLUME);
        }
        for (int z = z1 + 5; z <= z1 + 12; z += 2) {
            a.bloc(x1 + 1, Y + 1, z, FOURNEAU);
        }
        a.bloc(x1 + 1, Y + 1, z1 + 14, CHAUDRON);
        a.bloc(x1 + 2, Y + 1, z1 + 15, CHAUDRON);
        a.bloc(x1 + 4, Y + 1, z1 + 15, ETABLI);
        a.bloc(x1 + 5, Y + 1, z1 + 15, "smithing_table");
        a.bloc(x1 + 7, Y + 1, z1 + 15, TONNEAU);
        a.bloc(x1 + 8, Y + 1, z1 + 15, TONNEAU);
        a.bloc(x1 + 12, Y + 1, z1 + 1, "grindstone[face=floor,facing=south]");
        a.bloc(x1 + 4, Y + 1, z1 + 1, ENCLUME);
        a.bloc(x1 + 5, Y + 1, z1 + 1, ETABLI);
        a.semer(x1 + 3, z1 + 3, x2 - 1, z2 - 2, Y, 0.04, ENCLUME, CHAUDRON, TONNEAU, FOURNEAU);
        for (int x = x1 + 4; x < x2; x += 5) {
            a.b.suspension(x, Y + 6, z1 + 7, 1, "lantern");
        }
        a.b.pancarte(x2, Y + 4, z1 + 8, "dark_oak", "east", "gold", "<bold>Forge", "", "Fers à cheval", "et épées");
        // la cour de la forge : des enclumes à réparer, des chaudrons de trempe, des fourneaux
        for (int z = z1 + 2; z <= z2 - 2; z += 3) {
            a.siVide(x2 + 6, Y + 1, z, ENCLUME);
            a.siVide(x2 + 7, Y + 1, z + 1, z % 2 == 0 ? CHAUDRON : FOURNEAU);
        }
        a.bloc(x2 + 1, Y + 1, z2 - 1, CHAUDRON);
        a.bloc(x2 + 1, Y + 1, z2 - 2, ENCLUME);
        // la réserve de charbon et le tas de bois dehors
        a.tas(x2 + 2, z1 + 2, x2 + 4, z1 + 5, Y, 2, "oak_log[axis=x]");
    }

    // ════════════════════════════════════════════════════════════
    //  Le moulin (trois étages)
    // ════════════════════════════════════════════════════════════

    private void moulin(int x0, int z0) {
        int x1 = x0;
        int z1 = z0;
        int x2 = x0 + 12;
        int z2 = z0 + 12;
        int[] ys = {Y, Y + 5, Y + 10};
        a.coque(x1, z1, x2, z2, Y, 15, "stone_bricks", "polished_andesite", "spruce_planks");
        for (int y : new int[]{Y + 5, Y + 10}) {
            a.b.sol(x1 + 1, z1 + 1, x2 - 1, z2 - 1, y, "spruce_planks");
            for (int x = x1; x <= x2; x++) {
                a.bloc(x, y, z1, "stripped_spruce_log[axis=x]");
                a.bloc(x, y, z2, "stripped_spruce_log[axis=x]");
            }
        }
        for (int y : ys) {
            a.fenetres(x1, z1, x2, z1, y + 2, 4, "glass_pane");
            a.fenetres(x1, z2, x2, z2, y + 2, 4, "glass_pane");
            a.fenetres(x2, z1, x2, z2, y + 2, 4, "glass_pane");
        }
        a.b.passage(x0 + 5, z1, x0 + 7, z1, Y + 1, 3);
        a.b.passage(x1, z0 + 5, x1, z0 + 7, Y + 1, 3);
        // escaliers d'un étage à l'autre (le long du mur est, puis ouest)
        a.b.vider(x2 - 2, Y + 5, z1 + 2, x2 - 1, Y + 5, z1 + 6);
        a.b.escalier(x2 - 2, z1 + 6, Y, "north", 2, 5, "spruce_stairs", "spruce_planks");
        a.b.vider(x1 + 1, Y + 10, z2 - 6, x1 + 2, Y + 10, z2 - 2);
        a.b.escalier(x1 + 1, z2 - 6, Y + 5, "south", 2, 5, "spruce_stairs", "spruce_planks");
        // une échelle de secours (on ne reste jamais coincé en haut)
        a.b.echelle(x2 - 1, z2 - 1, Y + 1, Y + 11, "north");
        a.b.vider(x2 - 1, Y + 5, z2 - 1, x2 - 1, Y + 5, z2 - 1);
        a.b.vider(x2 - 1, Y + 10, z2 - 1, x2 - 1, Y + 10, z2 - 1);
        // les meules et les sacs de grain
        a.bloc(x1 + 6, Y + 1, z1 + 6, "grindstone[face=floor,facing=north]");
        a.b.p.colonne(x1 + 6, z1 + 6, Y + 2, Y + 4, "stripped_oak_log[axis=y]");
        for (int y : ys) {
            a.semer(x1 + 1, z1 + 1, x2 - 1, z2 - 1, y, 0.12, COMPOSTEUR, COMPOSTEUR, TONNEAU, FOIN);
            a.b.suspension(x1 + 4, y + 5, z1 + 9, 1, "lantern");
            a.b.suspension(x1 + 9, y + 5, z1 + 4, 1, "lantern");
        }
        // le toit pointu, en marches de sapin sombre
        a.toitPointu(x1, z1, x2, z2, Y + 16, "dark_oak_stairs", "dark_oak_planks");
        // les quatre grandes ailes en croix (treillis de barrières et toile blanche), sur un moyeu au milieu de la façade
        int cx = x0 + 6;
        int cy = Y + 10;
        int cz = z2 + 1;
        a.bloc(cx, cy, cz, "stripped_spruce_log[axis=z]");
        a.bloc(cx, cy, cz + 1, "spruce_planks");
        int[][] bras = {{1, 0, 0, 1}, {0, 1, -1, 0}, {-1, 0, 0, -1}, {0, -1, 1, 0}};
        for (int[] br : bras) {
            for (int i = 1; i <= 8; i++) {
                int bx = cx + br[0] * i;
                int by = cy + br[1] * i;
                if (by <= Y + 1) {
                    break;
                }
                a.bloc(bx, by, cz + 1, "spruce_fence");
                if (i < 2) {
                    continue;
                }
                // la toile de l'aile : deux de large, sur le côté (toutes tournent dans le même sens)
                for (int j = 1; j <= 2; j++) {
                    int tx = bx + br[2] * j;
                    int ty = by + br[3] * j;
                    if (ty <= Y + 2) {
                        continue;
                    }
                    boolean cadre = i == 8 || j == 2 && (i & 1) == 0;
                    a.bloc(tx, ty, cz + 1, cadre ? "spruce_fence" : "white_wool");
                }
            }
        }
        // dehors : la charrette et ses sacs
        a.pile(x2 + 2, Y, z1 + 2, FOIN, 1);
        a.pile(x2 + 2, Y, z1 + 3, COMPOSTEUR, 1);
        a.pile(x2 + 3, Y, z1 + 2, TONNEAU, 2);
        a.b.pancarte(x0 + 6, Y + 4, z1 - 1, "spruce", "north", "gold", "<bold>Moulin", "", "Farine du QG");
    }

    // ════════════════════════════════════════════════════════════
    //  Les maisons
    // ════════════════════════════════════════════════════════════

    private void maison(int x1, int z1, int x2, int z2, String bois, String mur, String couleur) {
        a.coque(x1, z1, x2, z2, Y, 5, mur, bois + "_log[axis=y]", bois + "_planks");
        boolean ouest = x2 < 0;
        boolean sud = z1 > 20;
        int cx = (x1 + x2) / 2;
        int cz = (z1 + z2) / 2;
        // porte face au village, et une porte de derrière
        if (sud) {
            a.b.passage(cx, z1, cx + 1, z1, Y + 1, 3);
            a.b.passage(x1, cz, x1, cz, Y + 1, 2);
        } else {
            int xp = ouest ? x2 : x1;
            a.b.passage(xp, cz, xp, cz + 1, Y + 1, 3);
            a.b.passage(cx, z1, cx, z1, Y + 1, 2);
        }
        a.fenetres(x1, z1, x2, z1, Y + 2, 3, "glass_pane");
        a.fenetres(x1, z2, x2, z2, Y + 2, 3, "glass_pane");
        a.fenetres(x1, z1, x1, z2, Y + 2, 4, "glass_pane");
        a.fenetres(x2, z1, x2, z2, Y + 2, 4, "glass_pane");
        // la façade : porte encadrée de bois, auvent et lanterne, volets et jardinières
        if (sud) {
            a.cadrePorte(cx, z1, cx + 1, z1, Y, 3, bois, 0, -1);
            a.volets(x1, z1, x2, z1, Y + 2, 0, -1, bois, true);
        } else {
            int xp = ouest ? x2 : x1;
            a.cadrePorte(xp, cz, xp, cz + 1, Y, 3, bois, ouest ? 1 : -1, 0);
            a.volets(xp, z1, xp, z2, Y + 2, ouest ? 1 : -1, 0, bois, true);
        }
        a.volets(x1, z2, x2, z2, Y + 2, 0, 1, bois, false);
        // dedans : un soubassement de bois, des poutres, une cheminée, une table et ses chaises
        a.soubassement(x1, z1, x2, z2, Y, mur, "stripped_" + bois + "_log[axis=y]");
        for (int z : new int[]{cz - 3, cz, cz + 3}) {
            for (int x = x1 + 1; x <= x2 - 1; x++) {
                if (a.m.vide(x, Y + 5, z)) {
                    a.bloc(x, Y + 5, z, "stripped_" + bois + "_log[axis=x]");
                }
            }
        }
        a.b.cheminee(x1 + 3, Y, z2 - 1, "north", 5, "bricks");
        a.b.p.colonne(x1 + 3, z2, Y + 6, Y + 10, "bricks");
        a.bloc(x1 + 3, Y + 11, z2, Etats.feuDeCamp(true, "north"));
        a.b.tapis(cx - 2, cz - 2, cx + 1, cz + 2, Y, couleur, "white");
        a.b.lit(x1 + 2, Y, z1 + 2, couleur, "north");
        a.bloc(x1 + 1, Y + 1, z1 + 1, BIBLIOTHEQUE);
        a.bloc(x1 + 1, Y + 2, z1 + 1, POT);
        a.bloc(x1 + 4, Y + 1, z1 + 1, BIBLIOTHEQUE);
        a.bloc(x1 + 5, Y + 1, z1 + 1, BIBLIOTHEQUE);
        a.bloc(x2 - 1, Y + 1, z2 - 1, ETABLI);
        a.bloc(x2 - 2, Y + 1, z2 - 1, FOURNEAU);
        a.bloc(x2 - 3, Y + 1, z2 - 1, CHAUDRON);
        a.bloc(x2 - 1, Y + 1, z1 + 1, TONNEAU);
        a.bloc(x2 - 1, Y + 1, z1 + 2, TONNEAU);
        a.bloc(x1 + 1, Y + 1, z2 - 1, POT);
        a.b.table(cx, Y, cz, bois);
        a.b.chaise(cx - 1, Y, cz, bois, "east");
        a.b.chaise(cx + 1, Y, cz, bois, "west");
        a.bloc(x2 - 4, Y + 1, z2 - 1, FUMOIR);
        a.b.suspension(cx, Y + 5, cz, 1, "lantern");
        a.toit(x1, z1, x2, z2, Y + 6, bois.equals("birch") ? "mud_brick_stairs" : "brick_stairs",
                bois.equals("birch") ? "mud_bricks" : "bricks", bois + "_planks", !sud);
        // devant : des pots, un banc, des tonneaux
        int fx = sud ? cx + 3 : ouest ? x2 + 1 : x1 - 1;
        int fz = sud ? z1 - 1 : cz + 3;
        a.siVide(fx, Y + 1, fz, POT);
        a.siVide(sud ? fx + 1 : fx, Y + 1, sud ? fz : fz + 1, TONNEAU);
        a.siVide(sud ? cx - 3 : fx, Y + 1, sud ? fz : cz - 3, POT);
    }


    // ════════════════════════════════════════════════════════════
    //  Le banquet, le potager, l'atelier du charpentier, la mare
    // ════════════════════════════════════════════════════════════

    /** Le banquet de la fête sous un grand chapiteau (entre l'auberge et la grange) : longues tables, cuisine. */
    private void banquet() {
        int x1 = -11;
        int x2 = 11;
        int z1 = -38;
        int z2 = -24;
        a.b.sol(x1, z1, x2, z2, Y, "spruce_planks");
        // les mâts et la toile rayée
        for (int x = x1; x <= x2; x += 5) {
            for (int z : new int[]{z1, z2}) {
                a.b.p.colonne(x, z, Y + 1, Y + 5, "stripped_spruce_log[axis=y]");
            }
        }
        a.b.p.colonne(0, (z1 + z2) / 2, Y + 1, Y + 8, "stripped_spruce_log[axis=y]");
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                int dz = Math.min(z - z1 + 1, z2 + 1 - z);
                int y = Y + 6 + Math.min(2, dz / 3);
                a.bloc(x, y, z, Math.floorMod(x, 4) < 2 ? "red_wool" : "white_wool");
            }
        }
        // deux longues tables et leurs bancs
        for (int z : new int[]{z1 + 4, z2 - 4}) {
            a.b.longueTable(x1 + 3, z, x2 - 3, z, Y, "spruce_slab");
            for (int x = x1 + 3; x <= x2 - 3; x++) {
                a.siVide(x, Y + 1, z - 1, Etats.escalier("spruce_stairs", "north", false));
                a.siVide(x, Y + 1, z + 1, Etats.escalier("spruce_stairs", "south", false));
                if ((x & 3) == 0) {
                    a.bloc(x, Y + 2, z, Etats.bougies("white_candle", 3, true));
                }
            }
        }
        // la cuisine du banquet (ouest) et la réserve de tonneaux (est)
        for (int z = z1 + 1; z <= z2 - 1; z += 2) {
            a.bloc(x1 + 1, Y + 1, z, (z & 2) == 0 ? FOURNEAU : CHAUDRON);
        }
        a.bloc(x1 + 2, Y + 1, z1 + 1, ETABLI);
        a.bloc(x1 + 2, Y + 1, z2 - 1, ETABLI);
        a.tas(x2 - 2, z1 + 1, x2 - 1, z2 - 1, Y, 2, TONNEAU);
        a.semer(x1 + 2, z1 + 1, x2 - 3, z2 - 1, Y, 0.04, TONNEAU, CHAUDRON, POT, LANTERNE);
        for (int x = x1 + 3; x <= x2 - 3; x += 6) {
            a.b.suspension(x, Y + 6, (z1 + z2) / 2, 2, "lantern");
        }
        a.b.pancarte(0, Y + 3, z2 + 1, "spruce", "south", "gold", "<bold>Banquet", "de la fête", "", "Servez-vous !");
    }

    /** Le potager (ouest de la place) : carrés de légumes, sacs de grain, melons et potirons. */
    private void potager() {
        int x1 = -28;
        int x2 = -16;
        int z1 = 6;
        int z2 = 14;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean allee = x == (x1 + x2) / 2 || z == z1 || z == z2 || x == x1 || x == x2;
                a.bloc(x, Y, z, allee ? "dirt_path" : "rooted_dirt");
                a.m.effacer(x, Y + 1, z);
                if (!allee) {
                    double t = a.r.nextDouble();
                    a.bloc(x, Y + 1, z, t < 0.25 ? MELON : t < 0.45 ? POTIRON : t < 0.6 ? COMPOSTEUR
                            : t < 0.8 ? "short_grass" : null);
                }
            }
        }
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            a.siVide(x, Y + 1, z1 - 1, x == (x1 + x2) / 2 ? null : "spruce_fence");
        }
        a.bloc(x1 - 1, Y + 1, z2 + 1, COMPOSTEUR);
        a.bloc(x1, Y + 1, z2 + 1, COMPOSTEUR);
        a.bloc(x1 + 1, Y + 1, z2 + 1, CHAUDRON);
        a.bloc(x2 + 1, Y + 1, z2 + 1, TONNEAU);
    }

    /** L'atelier du charpentier (sud-est de la place) : un appentis, des établis, des planches et du bois. */
    private void charpentier() {
        int x1 = 12;
        int x2 = 20;
        int z1 = 30;
        int z2 = 38;
        a.b.sol(x1, z1, x2, z2, Y, "oak_planks");
        for (int[] c : new int[][]{{x1, z1}, {x2, z1}, {x1, z2}, {x2, z2}}) {
            a.b.p.colonne(c[0], c[1], Y + 1, Y + 4, "oak_log[axis=y]");
        }
        a.b.mur(x1, z2, x2, z2, Y + 1, Y + 4, "oak_planks");
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                a.bloc(x, Y + 5 + (z2 + 1 - z) / 4, z, Etats.dalle("oak_slab", "bottom"));
            }
        }
        for (int x = x1 + 1; x < x2; x += 2) {
            a.bloc(x, Y + 1, z2 - 1, ETABLI);
        }
        a.bloc(x1 + 2, Y + 1, z1 + 3, ETABLI);
        a.bloc(x1 + 5, Y + 1, z1 + 3, ETABLI);
        a.bloc(x1 + 3, Y + 1, z1 + 5, ETABLI);
        a.bloc(x2 - 1, Y + 1, z1 + 1, ENCLUME);
        a.bloc(x2 - 1, Y + 1, z1 + 4, TONNEAU);
        a.tas(x1 - 4, z1 + 1, x1 - 2, z1 + 5, Y, 2, "spruce_log[axis=z]");
        a.b.suspension((x1 + x2) / 2, Y + 5, (z1 + z2) / 2, 1, "lantern");
        a.b.pancarte(x1 + 4, Y + 3, z2 - 1, "oak", "north", "gold", "<bold>Charpentier");
    }

    /** La mare (entre la forge et la maison du sud), ses roseaux et un ponton. */
    private void mare() {
        int cx = -20;
        int cz = 38;
        for (int x = cx - 6; x <= cx + 6; x++) {
            for (int z = cz - 4; z <= cz + 4; z++) {
                double d = Math.pow((x - cx) / 6.2, 2) + Math.pow((z - cz) / 4.2, 2);
                if (d <= 1) {
                    a.bloc(x, Y - 1, z, "mud");
                    a.bloc(x, Y, z, d < 0.75 ? "water[level=0]" : "sand");
                    a.m.effacer(x, Y + 1, z);
                    if (d >= 0.75) {
                        // le bord : une petite barrière (on ne marche pas dans la mare ; les roseaux, eux, se
                        // traversent), avec çà et là une lanterne posée dessus
                        a.bloc(x, Y + 1, z, "spruce_fence");
                        // (pas près du ponton : on grimperait de lanterne en lanterne jusqu'à l'eau)
                        if (a.r.nextDouble() < 0.12 && x > cx - 3) {
                            a.bloc(x, Y + 2, z, LANTERNE);
                        }
                    }
                }
            }
        }
        // le ponton (on ne tombe jamais dans l'eau : elle est peu profonde)
        for (int z = cz - 1; z <= cz + 1; z++) {
            a.bloc(cx - 7, Y, z, "spruce_planks");
            a.bloc(cx - 6, Y, z, "spruce_planks");
            a.bloc(cx - 5, Y, z, "spruce_planks");
        }
        for (int z = cz - 1; z <= cz + 1; z++) {
            a.bloc(cx - 4, Y + 1, z, "spruce_fence");
            a.m.effacer(cx - 7, Y + 1, z);
            a.m.effacer(cx - 6, Y + 1, z);
        }
        a.bloc(cx - 4, Y + 2, cz + 1, LANTERNE);
        // fermer tout le tour (même en diagonale) : personne n'entre dans l'eau
        for (int x = cx - 8; x <= cx + 8; x++) {
            for (int z = cz - 6; z <= cz + 6; z++) {
                boolean ponton = x >= cx - 7 && x <= cx - 5 && Math.abs(z - cz) <= 1;
                String dessus = a.m.id(x, Y + 1, z);
                boolean herbe = dessus != null && (dessus.endsWith("short_grass") || dessus.endsWith("fern")
                        || dessus.endsWith("tall_grass") || dessus.endsWith("dandelion") || dessus.endsWith("poppy"));
                if (ponton || a.m.est(x, Y, z, "water") || !herbe && !a.m.vide(x, Y + 1, z)) {
                    continue;
                }
                boolean bord = false;
                for (int dx = -1; dx <= 1 && !bord; dx++) {
                    for (int dz = -1; dz <= 1 && !bord; dz++) {
                        bord = a.m.est(x + dx, Y, z + dz, "water");
                    }
                }
                if (bord) {
                    if (herbe && a.m.est(x, Y + 2, z, "tall_grass")) {
                        a.m.effacer(x, Y + 2, z);
                    }
                    a.bloc(x, Y + 1, z, "spruce_fence");
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le verger et les bords
    // ════════════════════════════════════════════════════════════

    private void verger() {
        int[][] arbres = {{-16, 20}, {-14, 30}, {-31, 39}, {14, -28}, {-12, -30}, {12, 32}, {-36, 12}, {38, 14},
                {16, 12}, {-18, -12}, {20, -2}, {-4, -36}, {4, 22}};
        for (int[] t : arbres) {
            if (a.m.vide(t[0], Y + 1, t[1]) && a.m.vide(t[0], Y + 4, t[1])) {
                a.arbre(t[0], Y, t[1], 4 + a.r.nextInt(2), "oak_log", a.r.nextBoolean() ? "oak_leaves"
                        : "flowering_azalea_leaves");
            }
        }
        // des massifs de fleurs et des pots le long des chemins
        a.semer(-30, -16, 30, 30, Y, 0.012, POT, POTIRON, TONNEAU, FOIN);
    }

    private void bords() {
        // une haie tout autour, avec des lanternes
        for (int i = -G; i <= G; i++) {
            for (int[] p : new int[][]{{i, -G}, {i, G}, {-G, i}, {G, i}}) {
                a.b.p.colonne(p[0], p[1], Y + 1, Y + 2, Etats.feuilles("oak_leaves"));
            }
        }
        for (int i = -G + 4; i <= G - 4; i += 8) {
            for (int[] p : new int[][]{{i, -G}, {i, G}, {-G, i}, {G, i}}) {
                a.bloc(p[0], Y + 3, p[1], LANTERNE);
            }
        }
        // derrière la haie, une palissade de pieux (de hauteurs inégales)
        for (int i = -G - 1; i <= G + 1; i++) {
            int h = 3 + Math.floorMod(i * 7, 3) / 2;
            for (int[] p : new int[][]{{i, -G - 1}, {i, G + 1}, {-G - 1, i}, {G + 1, i}}) {
                a.b.p.colonne(p[0], p[1], Y + 1, Y + h, "stripped_spruce_log[axis=y]");
            }
        }
    }

    /**
     * Les ruelles de derrière (entre les bâtiments et la haie) : contre la haie, des tas de bûches, des caisses, des
     * sacs, des bottes de foin, des charrettes, des étendoirs à linge et des bacs à fleurs. Autant de cachettes, et
     * le passage reste libre à côté.
     */
    private void ruelles() {
        for (int cote = 0; cote < 4; cote++) {
            int i = -G + 3 + a.r.nextInt(4);
            while (i <= G - 4) {
                // la case contre la haie, et la direction vers l'intérieur
                int[] p = switch (cote) {
                    case 0 -> new int[]{i, -G + 1, 0, 1, 1, 0};
                    case 1 -> new int[]{i, G - 1, 0, -1, 1, 0};
                    case 2 -> new int[]{-G + 1, i, 1, 0, 0, 1};
                    default -> new int[]{G - 1, i, -1, 0, 0, 1};
                };
                int n = 2 + a.r.nextInt(3);
                if (bandeLibre(p, n)) {
                    tasDeRuelle(p, n);
                    i += n + 3 + a.r.nextInt(4);
                } else {
                    i += 2;
                }
            }
        }
    }

    /** {@code n} cases contre la haie, et les deux rangées devant elles, libres sur un sol d'herbe ou de terre. */
    private boolean bandeLibre(int[] p, int n) {
        for (int k = -1; k <= n; k++) {
            for (int d = 0; d <= 2; d++) {
                int x = p[0] + p[4] * k + p[2] * d;
                int z = p[1] + p[5] * k + p[3] * d;
                String sol = a.m.id(x, Y, z);
                if (!a.degagee(x, Y + 1, z) || !a.degagee(x, Y + 2, z) || !a.m.vide(x, Y + 3, z) || sol == null
                        || !(sol.endsWith("grass_block") || sol.endsWith("dirt"))) {
                    return false;
                }
            }
        }
        return true;
    }

    private void tasDeRuelle(int[] p, int n) {
        int genre = a.r.nextInt(7);
        String axe = p[4] != 0 ? "x" : "z";
        for (int k = 0; k < n; k++) {
            int x = p[0] + p[4] * k;
            int z = p[1] + p[5] * k;
            a.m.effacer(x, Y + 1, z);
            a.m.effacer(x, Y + 2, z);
            switch (genre) {
                case 0 -> a.pile(x, Y, z, "oak_log[axis=" + axe + "]", 1 + (k & 1)); // un tas de bûches
                case 1 -> a.pile(x, Y, z, TONNEAU, k == 1 ? 2 : 1); // des caisses
                case 2 -> a.bloc(x, Y + 1, z, k % 2 == 0 ? COMPOSTEUR : TONNEAU); // des sacs de grain
                case 3 -> a.pile(x, Y, z, FOIN, k == 0 ? 2 : 1); // des bottes de foin
                case 4 -> { // une charrette : la caisse chargée et le timon
                    if (k == n - 1) {
                        a.bloc(x, Y + 1, z, "spruce_fence");
                    } else {
                        a.bloc(x, Y + 1, z, k == 0 ? FOIN : TONNEAU);
                        a.bloc(x + p[2], Y + 1, z + p[3], Etats.trappe("dark_oak_trapdoor", p[2] > 0 ? "east"
                                : p[2] < 0 ? "west" : p[3] > 0 ? "south" : "north", false, true));
                    }
                }
                case 5 -> { // un étendoir à linge : deux poteaux, une barre, des draps
                    if (k == 0 || k == n - 1) {
                        a.b.p.colonne(x, z, Y + 1, Y + 3, "spruce_fence");
                    } else {
                        a.bloc(x, Y + 3, z, "spruce_fence");
                        a.bloc(x, Y + 2, z, (k & 1) == 0 ? "white_wool" : "light_blue_wool");
                    }
                }
                default -> { // des bacs à fleurs
                    a.bloc(x, Y + 1, z, "composter[level=7]");
                    a.bloc(x, Y + 2, z, (k & 1) == 0 ? "poppy" : "cornflower");
                }
            }
        }
        if (genre == 5 && n == 2) {
            a.bloc(p[0] + p[4], Y + 2, p[1] + p[5], null);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les départs (sur la place et autour)
    // ════════════════════════════════════════════════════════════

    private void departs() {
        int[][] d = {{-5, -5}, {5, -5}, {-5, 5}, {5, 5}, {0, -8}, {0, 8}, {-8, 0}, {8, 0}, {-10, -3}, {10, 3},
                {-3, 10}, {3, -10}, {-6, 11}, {6, -11}, {-11, 6}, {11, -6}, {-2, -5}, {2, 5}};
        for (int[] p : d) {
            a.b.departLibre(p[0], Y, p[1], 0);
        }
    }
}
