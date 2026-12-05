package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.jeux.bedwars.Equipe;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * « La Ville du QG » (logique pure) : deux quartiers face à face au coucher du soleil. Chaque équipe a sa place, son
 * QG (la salle de réapparition) et son drapeau sur l'estrade au milieu de la place. Pour passer : la grande avenue
 * (droite et à découvert), les rues de côté et les ruelles entre les immeubles (on se cache, on contourne), les toits
 * reliés par des passerelles de planches (on monte par les échelles des immeubles) et le métro, sous l'avenue, dont la
 * station est sous la place de l'Horloge, au milieu. La moitié bleue est la moitié rouge tournée d'un demi-tour.
 */
final class DessinVille {

    static final int SOL = 64;
    static final int BAS = SOL - 12;
    static final int METRO = SOL - 6;
    static final PlanDrapeau.Zone LIMITE = new PlanDrapeau.Zone(-70, 44, -40, 69, 110, 39);
    static final int TOIT_BAS = SOL + 8;

    private static final List<String[]> FACADES = List.of(
            new String[]{"bricks", "stone_bricks", "spruce_planks", "stone_brick_slab"},
            new String[]{"white_terracotta", "stripped_dark_oak_log[axis=y]", "dark_oak_planks", "smooth_stone_slab"},
            new String[]{"polished_andesite", "polished_diorite", "oak_planks", "polished_andesite_slab"},
            new String[]{"terracotta", "smooth_sandstone", "birch_planks", "smooth_sandstone_slab"},
            new String[]{"mud_bricks", "stripped_spruce_log[axis=y]", "spruce_planks", "mud_brick_slab"},
            new String[]{"light_gray_terracotta", "polished_blackstone_bricks", "dark_oak_planks", "polished_blackstone_brick_slab"},
            new String[]{"cyan_terracotta", "white_concrete", "oak_planks", "smooth_quartz_slab"},
            new String[]{"stone_bricks", "polished_granite", "jungle_planks", "stone_brick_slab"},
            new String[]{"yellow_terracotta", "white_terracotta", "birch_planks", "smooth_stone_slab"});

    private DessinVille() {
    }

    static PlanDrapeau dessiner(long graine) {
        Maquette m = new Maquette();
        Bruit b = new Bruit(graine ^ 0x7111EL);
        sol(m);
        rues(m);
        quartiers(m, b);
        qg(m);
        place(m, b);
        horloge(m);
        toits(m);
        metro(m);
        bordure(m);
        lampadaires(m);
        Paysage.murInvisible(m, LIMITE, LIMITE.y1(), LIMITE.y2());
        m = Paysage.finir(m);

        PlanDrapeau.Bloc socle = new PlanDrapeau.Bloc(-50, SOL + 3, -1);
        List<PlanArene.Point> app = new ArrayList<>();
        // en éventail devant les arches du QG
        for (int i = 0; i < 8; i++) {
            double z = -7.5 + i * 2;
            app.add(new PlanArene.Point(-63.5 - Math.round(Math.abs(z + 0.5) / 3.0), SOL + 1, z, -90f, 0f));
        }
        PlanDrapeau.Base rouge = new PlanDrapeau.Base(Equipe.ROUGE, socle, app,
                new PlanArene.Point(-56.5, SOL + 22, -0.5, -90f, 35f),
                new PlanDrapeau.Zone(-68, SOL, -8, -62, SOL + 6, 7), new PlanDrapeau.Bloc(-50, SOL, -1));
        List<PlanDrapeau.Bloc> chemins = List.of(new PlanDrapeau.Bloc(-20, SOL + 1, -1),
                new PlanDrapeau.Bloc(-20, SOL + 1, -20), new PlanDrapeau.Bloc(-4, METRO + 1, 0),
                new PlanDrapeau.Bloc(-34, TOIT_BAS + 1, 0), new PlanDrapeau.Bloc(-25, TOIT_BAS + 1, -11));
        return new PlanDrapeau(CarteDrapeau.VILLE, m, List.of(rouge, rouge.tournee(Equipe.BLEUE)),
                new PlanArene.Point(0.5, 104, -52.5, 0f, 40f), 12300, LIMITE, METRO, SOL + 22, BAS + 2, chemins,
                enseignes());
    }

    // ════════════════════════════════════════════════════════════
    //  Le sol, les rues
    // ════════════════════════════════════════════════════════════

    private static void sol(Maquette m) {
        for (int x = LIMITE.x1(); x < 0; x++) {
            for (int z = LIMITE.z1(); z <= LIMITE.z2(); z++) {
                Paysage.colonne(m, x, z, BAS, SOL, "polished_andesite", "dirt", 2, "stone");
            }
        }
    }

    /** Une bande de rue de (x1, z1) à (x2, z2), {@code long} : le sens de la rue (x ou z). */
    private static void rue(Maquette m, int x1, int z1, int x2, int z2, char sens) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                if (x >= 0) {
                    continue;
                }
                int travers = sens == 'x' ? z - z1 : x - x1;
                int largeur = sens == 'x' ? z2 - z1 : x2 - x1;
                int le = sens == 'x' ? x : z;
                String e;
                if (travers == 0 || travers == largeur) {
                    e = "stone_bricks"; // la bordure du trottoir
                } else if (largeur >= 4 && travers * 2 == largeur && Math.floorMod(le, 6) < 3) {
                    e = "white_concrete"; // la ligne du milieu
                } else {
                    e = "gray_concrete";
                }
                m.poser(x, SOL, z, e);
            }
        }
    }

    private static void rues(Maquette m) {
        rue(m, -44, -3, -1, 2, 'x');            // l'avenue
        rue(m, -60, -22, -1, -18, 'x');         // la rue du nord
        rue(m, -60, 17, -1, 21, 'x');           // la rue du sud
        rue(m, -43, -37, -40, 36, 'z');         // première rue en travers
        rue(m, -27, -37, -24, 36, 'z');         // deuxième rue en travers
        rue(m, -11, -22, -11, 21, 'z');         // le bord de la place de l'Horloge
    }

    /**
     * Les lampadaires des rues, de la place et du bord, posés une fois tout construit : à l'écart des murs (sinon le
     * poteau se relie aux façades).
     */
    private static void lampadaires(Maquette m) {
        for (int x = -58; x <= -2; x += 7) {
            for (int z : new int[]{-23, -17, 16, 22}) {
                if (m.est(x, SOL, z, "polished_andesite")) {
                    Paysage.lampadaireLibre(m, x, SOL, z, 3, "dark_oak_fence");
                }
            }
        }
        for (int z = -34; z <= 34; z += 8) {
            for (int x : new int[]{-44, -39, -28, -23}) {
                if (m.est(x, SOL, z, "polished_andesite")) {
                    Paysage.lampadaireLibre(m, x, SOL, z, 3, "dark_oak_fence");
                }
            }
        }
        for (int[] p : new int[][]{{-59, -14}, {-59, 13}, {-46, 13}, {-46, -5}, {-46, 4}}) {
            Paysage.lampadaireLibre(m, p[0], SOL, p[1], 3, "dark_oak_fence");
        }
        for (int x = LIMITE.x1() + 4; x < -2; x += 9) {
            for (int z : new int[]{LIMITE.z1() + 2, LIMITE.z2() - 2}) {
                Paysage.lampadaireLibre(m, x, SOL, z, 3, "dark_oak_fence");
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les immeubles
    // ════════════════════════════════════════════════════════════

    /** Les pâtés de maisons : coupés en immeubles avec des ruelles entre eux. */
    private static void quartiers(Maquette m, Bruit b) {
        int[][] colonnes = {{-60, -45}, {-38, -29}, {-22, -12}};
        int[][] rangs = {{-37, -24}, {-16, -5}, {4, 15}, {23, 36}};
        for (int c = 0; c < colonnes.length; c++) {
            for (int r = 0; r < rangs.length; r++) {
                boolean interieur = r == 1 || r == 2;
                if (c == 0 && interieur) {
                    continue; // la place
                }
                pate(m, b, colonnes[c][0], rangs[r][0], colonnes[c][1], rangs[r][1], interieur, c * 4 + r);
            }
        }
        // les pâtés du bord de la place de l'Horloge (au nord et au sud)
        pate(m, b, -9, -37, -1, -24, false, 20);
        pate(m, b, -9, 23, -1, 36, false, 21);
        // derrière le QG
        pate(m, b, -69, -37, -62, -24, false, 22);
        pate(m, b, -69, 23, -62, 36, false, 23);
        pate(m, b, -69, -16, -62, -11, false, 24);
        pate(m, b, -69, 10, -62, 15, false, 25);
    }

    private static void pate(Maquette m, Bruit b, int x1, int z1, int x2, int z2, boolean interieur, int n) {
        // on coupe le pâté le long de x en deux ou trois immeubles, séparés par une ruelle de 2 blocs
        int largeur = x2 - x1 + 1;
        int morceaux = largeur >= 14 ? 2 : 1;
        if (largeur >= 15 && b.hasard(n, 77) < 0.4) {
            morceaux = 3;
        }
        int ruelle = 2;
        int utile = largeur - ruelle * (morceaux - 1);
        int x = x1;
        for (int i = 0; i < morceaux; i++) {
            int w = i == morceaux - 1 ? x2 - x + 1 : utile / morceaux;
            int etages;
            if (interieur) {
                etages = 2; // les toits du milieu sont à la même hauteur : on passe de l'un à l'autre
            } else {
                etages = 3 + (int) (b.hasard(n * 7 + i, 78) * 3);
            }
            boolean echelle = interieur && i == 0;
            immeuble(m, b, x, z1, x + w - 1, z2, etages, n * 5 + i, echelle);
            if (i < morceaux - 1) {
                ruelle(m, b, x + w, z1, x + w + ruelle - 1, z2);
            }
            x += w + ruelle;
        }
    }

    private static void ruelle(Maquette m, Bruit b, int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                m.poser(x, SOL, z, ((x + z) & 3) == 0 ? "cobblestone" : "andesite");
            }
        }
        // des caisses, des tonneaux, du linge : de quoi se cacher
        for (int z = z1 + 2; z <= z2 - 2; z += 3) {
            double h = b.hasard(x1, 51, z);
            if (h < 0.35) {
                m.poser(x1, SOL + 1, z, Etats.tourne("barrel", "up"));
            } else if (h < 0.55) {
                m.poser(x2, SOL + 1, z, "composter");
            } else if (h < 0.7) {
                m.poser(x1, SOL + 1, z, "spruce_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]");
            }
        }
        for (int z = z1 + 3; z <= z2 - 3; z += 5) {
            m.poser(x1, SOL + 5, z, "white_wool");
            m.poser(x2, SOL + 5, z, "light_blue_wool");
        }
    }

    /** Un immeuble creux, avec ses étages, ses fenêtres, ses portes ouvertes en bas et son toit. */
    private static void immeuble(Maquette m, Bruit b, int x1, int z1, int x2, int z2, int etages, int n, boolean echelle) {
        String[] f = FACADES.get(Math.floorMod((int) (b.hasard(n, 91) * 1000), FACADES.size()));
        String mur = f[0];
        String angle = f[1];
        String plancher = f[2];
        String dalle = f[3] + "[type=bottom,waterlogged=false]";
        int haut = SOL + etages * 4;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean bordX = x == x1 || x == x2;
                boolean bordZ = z == z1 || z == z2;
                for (int y = SOL; y <= haut; y++) {
                    if (bordX && bordZ) {
                        m.poser(x, y, z, angle);
                    } else if (bordX || bordZ) {
                        m.poser(x, y, z, (y - SOL) % 4 == 0 && y > SOL ? angle.contains("log") ? plancher : angle : mur);
                    } else if ((y - SOL) % 4 == 0) {
                        m.poser(x, y, z, y == SOL ? "polished_andesite" : plancher);
                    } else {
                        m.effacer(x, y, z);
                    }
                }
                // le toit : un rebord
                if (bordX || bordZ) {
                    m.poser(x, haut + 1, z, dalle);
                }
            }
        }
        // les fenêtres des étages
        for (int k = 1; k < etages; k++) {
            int y = SOL + k * 4 + 2;
            for (int x = x1 + 2; x <= x2 - 2; x += 3) {
                for (int z : new int[]{z1, z2}) {
                    m.poser(x, y, z, "glass_pane");
                    m.poser(x, y + 1, z, "glass_pane");
                }
            }
            for (int z = z1 + 2; z <= z2 - 2; z += 3) {
                for (int x : new int[]{x1, x2}) {
                    m.poser(x, y, z, "glass_pane");
                    m.poser(x, y + 1, z, "glass_pane");
                }
            }
            // une lumière dans chaque étage
            m.poser((x1 + x2) / 2, SOL + k * 4 + 3, (z1 + z2) / 2, Etats.lanterne("lantern", true));
        }
        // le rez-de-chaussée : grandes vitrines et portes ouvertes de chaque côté
        int mx = (x1 + x2) / 2;
        int mz = (z1 + z2) / 2;
        for (int y = SOL + 1; y <= SOL + 2; y++) {
            for (int d = 0; d <= 1; d++) {
                m.effacer(mx + d, y, z1);
                m.effacer(mx + d, y, z2);
                m.effacer(x1, y, mz + d);
                m.effacer(x2, y, mz + d);
            }
        }
        for (int x = x1 + 1; x <= x2 - 1; x++) {
            for (int z : new int[]{z1, z2}) {
                if (Math.abs(x - mx - 0.5) > 2 && Math.abs(x - mx - 0.5) < (x2 - x1) / 2.0 - 1) {
                    m.poser(x, SOL + 2, z, "glass_pane");
                }
            }
        }
        // des auvents de toile au-dessus des portes
        String toile = AUVENTS[Math.floorMod(n, AUVENTS.length)];
        for (int d = -1; d <= 2; d++) {
            m.poser(mx + d, SOL + 4, z1 - 1, toile);
            m.poser(mx + d, SOL + 4, z2 + 1, toile);
        }
        // quelques meubles au rez-de-chaussée (on s'y cache)
        if (x2 - x1 >= 5 && z2 - z1 >= 5) {
            m.poser(x1 + 1, SOL + 1, z1 + 1, Etats.tourne("barrel", "up"));
            m.poser(x2 - 1, SOL + 1, z2 - 1, "bookshelf");
            m.poser(x2 - 1, SOL + 2, z2 - 1, "bookshelf");
            m.poser(x2 - 1, SOL + 1, z1 + 1, "crafting_table");
            m.poser(x1 + 1, SOL + 1, z2 - 1, Etats.escalier("oak_stairs", "east", false));
            for (int x = x1 + 2; x <= x2 - 2; x++) {
                if (Math.abs(x - mx - 0.5) > 1.5) {
                    m.poser(x, SOL + 1, mz - 2, Etats.dalle("spruce_slab", "top"));
                }
            }
            m.poser(mx, SOL + 3, mz, Etats.lanterne("lantern", true));
        }
        // l'échelle jusqu'au toit (un trou dans chaque plancher)
        if (echelle) {
            int lx = x1 + 1;
            int lz = z1 + 1;
            m.poser(lx, SOL + 1, lz, null);
            for (int y = SOL + 1; y <= haut + 1; y++) {
                m.poser(lx, y, lz, "ladder[facing=east,waterlogged=false]");
            }
            m.effacer(lx, haut + 1, lz);
            m.poser(lx, haut + 1, lz, "ladder[facing=east,waterlogged=false]");
            m.poser(lx + 1, haut + 1, lz, null);
            m.poser(lx, haut + 1, lz - 1, null);
            m.poser(lx - 1, haut + 1, lz, null);
            m.effacer(lx - 1, haut + 1, lz);
            // l'échelle posée contre le mur ouest : le trou du toit
            for (int y = SOL + 4; y <= haut; y += 4) {
                m.poser(lx, y, lz, "ladder[facing=east,waterlogged=false]");
            }
        }
        // sur le toit : cheminée, réservoir, antenne
        double h = b.hasard(n, 92);
        if (x2 - x1 >= 5) {
            if (h < 0.4) {
                m.poser(x2 - 2, haut + 1, z2 - 2, "bricks");
                m.poser(x2 - 2, haut + 2, z2 - 2, "bricks");
                m.poser(x2 - 2, haut + 3, z2 - 2, "campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]");
            } else if (h < 0.7) {
                for (int dx = 0; dx <= 1; dx++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        m.poser(x2 - 3 + dx, haut + 1, z2 - 3 + dz, "spruce_fence");
                        m.poser(x2 - 3 + dx, haut + 2, z2 - 3 + dz, Etats.tourne("barrel", "up"));
                    }
                }
            } else {
                for (int y = haut + 1; y <= haut + 4; y++) {
                    m.poser(x2 - 2, y, z1 + 2, "iron_bars");
                }
                m.poser(x2 - 2, haut + 5, z1 + 2, "lightning_rod[facing=up,powered=false,waterlogged=false]");
            }
        }
    }

    private static final String[] AUVENTS = {"lime_wool", "green_wool", "yellow_wool", "white_wool", "orange_wool",
            "light_blue_wool"};

    // ════════════════════════════════════════════════════════════
    //  Le QG de l'équipe et sa place
    // ════════════════════════════════════════════════════════════

    private static void qg(Maquette m) {
        int x1 = -69;
        int x2 = -61;
        int z1 = -9;
        int z2 = 8;
        int haut = SOL + 13;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean mur = x == x1 || x == x2 || z == z1 || z == z2;
                for (int y = SOL; y <= haut; y++) {
                    boolean plancher = y == SOL || y == SOL + 7 || y == haut;
                    if (mur) {
                        boolean pilier = (z - z1) % 4 == 0;
                        m.poser(x, y, z, pilier ? "quartz_pillar[axis=y]" : y < SOL + 7 ? "{c}_terracotta" : "white_terracotta");
                    } else if (plancher) {
                        m.poser(x, y, z, y == SOL ? (((x + z) & 1) == 0 ? "{c}_concrete" : "white_concrete") : "dark_oak_planks");
                    } else {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        // la façade ouverte sur la place : de grandes arches
        for (int z = z1 + 1; z <= z2 - 1; z++) {
            if ((z - z1) % 4 == 0) {
                continue;
            }
            for (int y = SOL + 1; y <= SOL + 5; y++) {
                m.effacer(x2, y, z);
            }
            m.poser(x2, SOL + 6, z, Etats.escalier("quartz_stairs", "west", true));
        }
        // le grand nom : des bannières, une enseigne de laine à la couleur de l'équipe
        for (int z = z1 + 1; z <= z2 - 1; z++) {
            m.poser(x2 + 1, SOL + 8, z, (z & 1) == 0 ? "{c}_wool" : "white_wool");
        }
        for (int z : new int[]{-6, -2, 1, 5}) {
            m.poser(x2 + 1, SOL + 11, z, Etats.banniereMurale("{c}", "east"));
        }
        // dedans : des lumières, des bancs, l'armurerie
        for (int z = z1 + 2; z <= z2 - 2; z += 3) {
            m.poser(x1 + 4, SOL + 6, z, Etats.lanterne("lantern", true));
        }
        for (int z = z1 + 1; z <= z2 - 1; z++) {
            if (z % 3 != 0) {
                m.poser(x1 + 1, SOL + 1, z, Etats.escalier("dark_oak_stairs", "west", false));
            }
        }
        m.poser(x1 + 1, SOL + 2, -1, "{c}_banner[rotation=12]");
        // le toit : une terrasse crénelée et un mât
        Paysage.creneaux(m, x1, z1, x2, z1, haut + 1, "quartz_block");
        Paysage.creneaux(m, x1, z2, x2, z2, haut + 1, "quartz_block");
        Paysage.creneaux(m, x1, z1, x1, z2, haut + 1, "quartz_block");
        Paysage.creneaux(m, x2, z1, x2, z2, haut + 1, "quartz_block");
        for (int y = haut + 1; y <= haut + 8; y++) {
            m.poser(-65, y, -1, "iron_bars");
        }
        m.poser(-64, haut + 7, -1, Etats.banniereMurale("{c}", "east"));
        m.poser(-65, haut + 9, -1, Etats.lanterne("lantern", false));
    }

    private static void place(Maquette m, Bruit b) {
        int x1 = -60;
        int x2 = -45;
        int z1 = -15;
        int z2 = 14;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                double r = Math.hypot(x + 50, z + 0.5);
                String e;
                if (r < 6.5) {
                    e = ((int) r & 1) == 0 ? "polished_andesite" : "smooth_stone";
                } else {
                    e = ((x + z) & 1) == 0 ? "stone_bricks" : "polished_andesite";
                }
                m.poser(x, SOL, z, e);
            }
        }
        // le chemin vers le QG
        for (int x = -60; x >= -61; x--) {
            for (int z = -8; z <= 7; z++) {
                m.poser(x, SOL, z, "{c}_concrete");
            }
        }
        Paysage.socle(m, -50, SOL + 1, -1, 12, "chiseled_stone_bricks", "polished_andesite_slab[type=bottom,waterlogged=false]");
        // des parterres et des arbres aux quatre coins
        for (int[] c : new int[][]{{-57, -12}, {-57, 11}, {-48, -12}, {-48, 11}}) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    boolean bord = dx != 0 || dz != 0;
                    m.poser(c[0] + dx, SOL, c[1] + dz, bord ? "grass_block" : "dirt");
                    m.poser(c[0] + dx, SOL + 1, c[1] + dz, bord ? (((dx + dz) & 1) == 0 ? "red_tulip" : "white_tulip") : null);
                }
            }
            Paysage.chene(m, b, c[0], SOL, c[1], 4);
        }
        // des bancs face au drapeau
        for (int x = -53; x <= -47; x++) {
            if (x == -50) {
                continue;
            }
            m.poser(x, SOL + 1, -8, Etats.escalier("spruce_stairs", "north", false));
            m.poser(x, SOL + 1, 7, Etats.escalier("spruce_stairs", "south", false));
        }
        // des fanions aux couleurs de l'équipe, bien au-dessus de l'entrée de la place (ils ne cachent pas le drapeau)
        for (int z = -3; z <= 2; z++) {
            m.poser(-45, SOL + 9, z, (z & 1) == 0 ? "{c}_wool" : "white_wool");
        }
        for (int y = SOL + 1; y <= SOL + 9; y++) {
            m.poser(-45, y, -4, "dark_oak_fence");
            m.poser(-45, y, 3, "dark_oak_fence");
        }
        m.poser(-45, SOL + 10, -4, Etats.lanterne("lantern", false));
        m.poser(-45, SOL + 10, 3, Etats.lanterne("lantern", false));
    }

    // ════════════════════════════════════════════════════════════
    //  La place de l'Horloge, au milieu
    // ════════════════════════════════════════════════════════════

    private static void horloge(Maquette m) {
        // le dallage de la place
        for (int x = -10; x <= -1; x++) {
            for (int z = -17; z <= 16; z++) {
                double r = Math.hypot(x + 0.5, z + 0.5);
                m.poser(x, SOL, z, ((int) (r / 2) & 1) == 0 ? "smooth_stone" : "polished_andesite");
            }
        }
        // l'horloge : une tour de 4 × 4 (x de -2 à 1, z de -2 à 1 : la symétrie fait l'autre moitié)
        int haut = SOL + 18;
        for (int x = -2; x <= -1; x++) {
            for (int z = -2; z <= 1; z++) {
                boolean mur = x == -2 || z == -2 || z == 1;
                for (int y = SOL + 1; y <= haut; y++) {
                    if (mur) {
                        boolean coin = x == -2 && (z == -2 || z == 1);
                        m.poser(x, y, z, coin ? "polished_deepslate" : y > SOL + 12 ? "deepslate_tiles" : "polished_blackstone_bricks");
                    } else {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        // le cadran (de chaque côté, en haut) : un rond de quartz et d'aiguilles
        for (int z = -1; z <= 0; z++) {
            m.poser(-3, haut - 3, z, "quartz_block");
            m.poser(-3, haut - 2, z, "quartz_block");
        }
        m.poser(-3, haut - 3, -2, "quartz_block");
        m.poser(-3, haut - 2, 1, "quartz_block");
        m.poser(-4, haut - 2, 0, "lever[face=wall,facing=west,powered=false]");
        m.poser(-4, haut - 3, -1, "lever[face=wall,facing=west,powered=true]");
        for (int x = -2; x <= -1; x++) {
            m.poser(x, haut - 3, -3, "quartz_block");
            m.poser(x, haut - 2, -3, "quartz_block");
        }
        m.poser(-1, haut - 2, -4, "lever[face=wall,facing=north,powered=false]");
        // le toit en pointe et la cloche
        for (int x = -3; x <= -1; x++) {
            for (int z = -3; z <= 2; z++) {
                m.poser(x, haut + 1, z, x == -3 || z == -3 || z == 2 ? Etats.escalier("deepslate_tile_stairs",
                        x == -3 ? "east" : z == -3 ? "south" : "north", false) : "deepslate_tiles");
            }
        }
        for (int x = -2; x <= -1; x++) {
            for (int z = -2; z <= 1; z++) {
                m.poser(x, haut + 2, z, x == -2 || z == -2 || z == 1 ? Etats.escalier("deepslate_tile_stairs",
                        x == -2 ? "east" : z == -2 ? "south" : "north", false) : "deepslate_tiles");
            }
        }
        m.poser(-1, haut + 3, -1, "lightning_rod[facing=up,powered=false,waterlogged=false]");
        m.poser(-1, haut - 5, -1, "bell[attachment=ceiling,facing=north,powered=false]");
        m.poser(-1, haut - 4, -1, "dark_oak_planks");
        for (int y = haut - 6; y <= haut - 4; y++) {
            m.effacer(-2, y, -1);
            m.effacer(-2, y, 0);
        }
        // des lanternes au pied, des bancs, des arbres en bac
        for (int[] p : new int[][]{{-3, -3}, {-3, 2}}) {
            m.poser(p[0], SOL + 1, p[1], "polished_blackstone_wall");
            m.poser(p[0], SOL + 2, p[1], Etats.lanterne("lantern", false));
        }
        for (int[] c : new int[][]{{-7, -14}, {-7, 13}}) {
            m.poser(c[0], SOL, c[1], "dirt");
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        m.poser(c[0] + dx, SOL + 1, c[1] + dz, "spruce_trapdoor[facing="
                                + (dx < 0 ? "west" : dx > 0 ? "east" : dz < 0 ? "north" : "south")
                                + ",half=top,open=true,powered=false,waterlogged=false]");
                    }
                }
            }
            m.poser(c[0], SOL + 1, c[1], "grass_block");
            Paysage.bouleau(m, new Bruit(c[1]), c[0], SOL + 1, c[1], 5);
        }
        for (int z : new int[]{-12, 11}) {
            for (int x = -4; x <= -2; x++) {
                m.poser(x, SOL + 1, z, Etats.escalier("spruce_stairs", z < 0 ? "north" : "south", false));
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les passerelles entre les toits
    // ════════════════════════════════════════════════════════════

    /** Une passerelle de planches à la hauteur des toits du milieu, d'un toit à l'autre. */
    private static void passerelle(Maquette m, int x1, int z1, int x2, int z2) {
        int y = TOIT_BAS;
        boolean sensX = Math.abs(x2 - x1) >= Math.abs(z2 - z1);
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                boolean bord = sensX ? (z == Math.min(z1, z2) || z == Math.max(z1, z2))
                        : (x == Math.min(x1, x2) || x == Math.max(x1, x2));
                m.poser(x, y, z, "spruce_planks");
                m.poser(x, y + 1, z, bord ? "spruce_fence" : null);
                m.effacer(x, y + 2, z);
            }
        }
        // les bouts : on enlève le rebord du toit pour passer
        if (sensX) {
            for (int z = Math.min(z1, z2) + 1; z < Math.max(z1, z2); z++) {
                m.effacer(Math.min(x1, x2) - 1, y + 1, z);
                m.effacer(Math.max(x1, x2) + 1, y + 1, z);
            }
        } else {
            for (int x = Math.min(x1, x2) + 1; x < Math.max(x1, x2); x++) {
                m.effacer(x, y + 1, Math.min(z1, z2) - 1);
                m.effacer(x, y + 1, Math.max(z1, z2) + 1);
            }
        }
        // des lanternes accrochées dessous
        int mx = (x1 + x2) / 2;
        int mz = (z1 + z2) / 2;
        m.poser(mx, y - 1, mz, Etats.lanterne("lantern", true));
    }

    private static void toits(Maquette m) {
        // par-dessus la rue en travers, au nord et au sud de l'avenue
        passerelle(m, -28, -12, -23, -10);
        passerelle(m, -28, 9, -23, 11);
        // par-dessus l'avenue
        passerelle(m, -35, -4, -33, 3);
        passerelle(m, -18, -4, -16, 3);
        // par-dessus la ruelle des pâtés du milieu
        for (int[] r : new int[][]{{-16, -5}, {4, 15}}) {
            for (int x = -38; x <= -12; x++) {
                if (m.vide(x, TOIT_BAS, (r[0] + r[1]) / 2) && x != -24 && x != -25 && x != -26 && x != -27) {
                    int z = (r[0] + r[1]) / 2;
                    if (m.est(x - 1, TOIT_BAS, z, "air") || true) {
                        // la ruelle entre deux immeubles : une planche pour sauter
                        if (!m.vide(x - 1, TOIT_BAS, z) || !m.vide(x + 1, TOIT_BAS, z)) {
                            for (int dz = -1; dz <= 1; dz++) {
                                m.poser(x, TOIT_BAS, z + dz, "spruce_planks");
                                m.effacer(x, TOIT_BAS + 1, z + dz);
                                m.effacer(x - 1, TOIT_BAS + 1, z + dz);
                                m.effacer(x + 1, TOIT_BAS + 1, z + dz);
                            }
                        }
                    }
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le métro
    // ════════════════════════════════════════════════════════════

    private static void metro(Maquette m) {
        int sol = METRO;
        // l'escalier qui descend depuis le coin nord-est de la place (vers l'est), entre z -13 et -11 : à une dizaine
        // de blocs du drapeau, face à la défense (on remonte en vue de tous)
        for (int i = 0; i <= 6; i++) {
            int x = -51 + i;
            int y = SOL - i;
            for (int z = -14; z <= -10; z++) {
                boolean mur = z == -14 || z == -10;
                for (int yy = y; yy <= SOL + 3; yy++) {
                    if (yy <= SOL - 1 || !mur) {
                        m.effacer(x, yy, z);
                    }
                }
                if (mur) {
                    for (int yy = sol - 1; yy <= SOL - 1; yy++) {
                        if (yy <= y + 3) {
                            m.poser(x, yy, z, "stone_bricks");
                        }
                    }
                    m.poser(x, SOL, z, "stone_bricks");
                    m.poser(x, SOL + 1, z, "iron_bars");
                } else {
                    m.poser(x, y - 1, z, i == 6 ? "polished_andesite" : Etats.escalier("stone_brick_stairs", "west", false));
                    if (i < 6) {
                        m.poser(x, y - 2, z, "stone_bricks");
                    }
                }
            }
        }
        // en bas des marches, le palier est couvert : on rebouche au-dessus et on met une rambarde au bout de la trémie
        for (int z = -13; z <= -11; z++) {
            for (int y = sol + 4; y < SOL; y++) {
                m.poser(-45, y, z, y == sol + 4 ? "smooth_stone" : "dirt");
            }
            m.poser(-45, SOL, z, "polished_andesite");
            m.poser(-45, SOL + 1, z, "iron_bars");
        }
        // l'entrée : deux lampadaires de métro (barreaux et lanternes) de part et d'autre
        for (int z : new int[]{-14, -10}) {
            m.poser(-52, SOL + 1, z, "iron_bars");
            m.poser(-52, SOL + 2, z, "iron_bars");
            m.poser(-52, SOL + 3, z, Etats.lanterne("lantern", false));
        }
        // le palier du bas (une petite salle), puis le couloir jusqu'à la station
        for (int x = -41; x <= -7; x++) {
            couloir(m, x, -9, -7, sol);
        }
        salle(m, -45, -13, -42, -7, sol, false);
        for (int y = sol; y <= sol + 3; y++) {
            for (int z = -13; z <= -11; z++) {
                m.effacer(-46, y, z); // l'arrivée des marches
            }
            for (int z = -9; z <= -7; z++) {
                m.effacer(-41, y, z); // le départ du couloir
            }
        }
        for (int z = -13; z <= -11; z++) {
            m.poser(-46, sol, z, Etats.escalier("stone_brick_stairs", "west", false));
        }
        // à mi-chemin, sous la rue en travers : une salle avec ses colonnes et ses bancs (on s'y croise, on s'y bat)
        salle(m, -28, -12, -24, -4, sol, true);
        for (int y = sol; y <= sol + 3; y++) {
            for (int z = -9; z <= -7; z++) {
                m.effacer(-29, y, z);
                m.effacer(-23, y, z);
            }
        }
        // la station, sous la place de l'Horloge
        for (int x = -7; x <= -1; x++) {
            for (int z = -10; z <= 9; z++) {
                boolean mur = z == -10 || z == 9 || x == -7 && (z < -9 || z > -7);
                for (int y = sol - 1; y <= sol + 5; y++) {
                    if (y == sol - 1 || y == sol + 5) {
                        m.poser(x, y, z, y == sol - 1 ? (((x + z) & 1) == 0 ? "white_concrete" : "light_gray_concrete")
                                : "smooth_stone");
                    } else if (mur) {
                        m.poser(x, y, z, y == sol ? "smooth_quartz" : y == sol + 3 ? "{c}_glazed_terracotta"
                                : "white_concrete");
                    } else {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        for (int z = -8; z <= 7; z += 3) {
            m.poser(-4, sol + 5, z, "sea_lantern");
            m.poser(-1, sol + 5, z, "sea_lantern");
        }
        // le bord du quai (une ligne jaune), la voie dans sa fosse d'un bloc, avec de vrais rails
        for (int z = -9; z <= 8; z++) {
            m.poser(-2, sol - 1, z, "yellow_concrete");
            m.poser(-1, sol - 1, z, "rail[shape=north_south,waterlogged=false]");
            m.poser(-1, sol - 2, z, "gravel");
            m.poser(-1, sol - 3, z, "stone");
        }
        // une rame à quai (décor, au milieu : on passe la voie devant ou derrière elle)
        for (int z = -4; z <= 3; z++) {
            boolean bout = z == -4 || z == 3;
            m.poser(-1, sol - 1, z, "polished_blackstone");
            m.poser(-1, sol, z, "light_gray_concrete");
            m.poser(-1, sol + 1, z, bout ? "light_gray_concrete" : "glass");
            m.poser(-1, sol + 2, z, "{c}_concrete");
            m.poser(-1, sol + 3, z, Etats.dalle("smooth_stone_slab", "bottom"));
        }
        // des bancs sur le quai, le dos au mur
        for (int z = 2; z <= 4; z++) {
            m.poser(-6, sol, z, Etats.escalier("spruce_stairs", "west", false));
        }
        // l'escalier qui remonte sur la place de l'Horloge (vers l'ouest, le long de z -6..-5)
        for (int i = 0; i <= 6; i++) {
            int x = -3 - i;
            int y = sol + i;
            for (int z = -6; z <= -5; z++) {
                for (int yy = y; yy <= Math.max(y + 3, sol + 4); yy++) {
                    m.effacer(x, yy, z);
                }
                m.poser(x, y - 1, z, i == 0 ? "polished_andesite" : Etats.escalier("stone_brick_stairs", "west", false));
                if (i > 0) {
                    m.poser(x, y - 2, z, "stone_bricks");
                }
            }
        }
        for (int x = -9; x <= -3; x++) {
            for (int z = -6; z <= -5; z++) {
                for (int y = SOL; y <= SOL + 3; y++) {
                    if (y >= sol + (-3 - x) + 4 || y >= SOL) {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        // la rambarde autour de la trémie
        for (int x = -9; x <= -3; x++) {
            m.poser(x, SOL + 1, -7, "iron_bars");
            m.poser(x, SOL + 1, -4, "iron_bars");
        }
        m.poser(-3, SOL + 1, -6, "iron_bars");
        m.poser(-3, SOL + 1, -5, "iron_bars");
        for (int x = -9; x <= -3; x++) {
            for (int z = -6; z <= -5; z++) {
                if (m.est(x, SOL, z, "polished_andesite") || m.est(x, SOL, z, "smooth_stone")) {
                    m.effacer(x, SOL, z);
                }
            }
        }
        m.poser(-10, SOL + 1, -6, "iron_bars");
        m.poser(-10, SOL + 1, -5, "iron_bars");
        // (on entre dans la trémie par l'ouest : on enlève la rambarde du haut des marches)
        m.effacer(-10, SOL + 1, -6);
        m.effacer(-10, SOL + 1, -5);
    }

    /** Les panneaux du métro (côté rouge ; la symétrie fait l'autre côté). */
    static List<PlanDrapeau.Enseigne> enseignes() {
        return PlanDrapeau.desDeuxCotes(List.of(
                // au-dessus de l'entrée, côté place (on la lit en venant du drapeau)
                new PlanDrapeau.Enseigne(-52.5, SOL + 3.4, -11.5, 90f, "<white><bold><gold>M</gold> Métro</bold>\n<gray>Station de l'Horloge", 1.2f),
                // sur le mur du fond de la station, face aux quais
                new PlanDrapeau.Enseigne(-5.95, METRO + 1.6, -0.5, -90f, "<white><bold><gold>M</gold> Station de l'Horloge</bold>\n<gray>Ligne du QG", 1.4f),
                // dans la salle du milieu
                new PlanDrapeau.Enseigne(-25.5, METRO + 2.2, -11.95, 0f, "<white><bold><gold>M</gold> Correspondance</bold>\n<gray>← QG · Horloge →", 1.0f)));
    }

    /**
     * Une salle souterraine (intérieur de x1..x2, z1..z2) : sol en damier, murs blancs avec une frise aux couleurs de
     * l'équipe, plafond lumineux ; avec {@code colonnes} : des colonnes et des bancs le long des murs du nord et du sud.
     */
    private static void salle(Maquette m, int x1, int z1, int x2, int z2, int sol, boolean colonnes) {
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                boolean mur = x == x1 - 1 || x == x2 + 1 || z == z1 - 1 || z == z2 + 1;
                for (int y = sol - 1; y <= sol + 4; y++) {
                    if (y == sol - 1) {
                        m.poser(x, y, z, ((x + z) & 1) == 0 ? "white_concrete" : "light_gray_concrete");
                    } else if (y == sol + 4) {
                        m.poser(x, y, z, !mur && Math.floorMod(x - x1, 2) == 0 && Math.floorMod(z - z1, 3) == 1
                                ? "sea_lantern" : "smooth_stone");
                    } else if (mur) {
                        m.poser(x, y, z, y == sol ? "smooth_quartz" : y == sol + 2 ? "{c}_glazed_terracotta"
                                : "white_concrete");
                    } else {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        if (!colonnes) {
            return;
        }
        for (int x : new int[]{x1 + 1, x2 - 1}) {
            for (int z : new int[]{z1 + 1, z2 - 1}) {
                for (int y = sol; y <= sol + 3; y++) {
                    m.poser(x, y, z, "quartz_pillar[axis=y]");
                }
            }
        }
        for (int x = x1 + 2; x <= x2 - 2; x++) {
            m.poser(x, sol, z1, Etats.escalier("spruce_stairs", "north", false));
            m.poser(x, sol, z2, Etats.escalier("spruce_stairs", "south", false));
        }
    }

    /** Un bout du couloir du métro : murs blancs, frise aux couleurs de l'équipe, un néon tous les 4 blocs. */
    private static void couloir(Maquette m, int x, int z1, int z2, int sol) {
        for (int z = z1 - 1; z <= z2 + 1; z++) {
            boolean mur = z == z1 - 1 || z == z2 + 1;
            for (int y = sol - 1; y <= sol + 4; y++) {
                if (y == sol - 1) {
                    m.poser(x, y, z, z == (z1 + z2) / 2 ? "light_gray_concrete" : "polished_andesite");
                } else if (y == sol + 4) {
                    m.poser(x, y, z, !mur && z == (z1 + z2) / 2 && Math.floorMod(x, 4) == 0 ? "sea_lantern" : "smooth_stone");
                } else if (mur) {
                    m.poser(x, y, z, y == sol ? "polished_andesite" : y == sol + 2 ? "{c}_glazed_terracotta" : "white_concrete");
                } else {
                    m.effacer(x, y, z);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le bord de la ville
    // ════════════════════════════════════════════════════════════

    private static void bordure(Maquette m) {
        // le long des bords : un trottoir, un muret et des arbres
        for (int x = LIMITE.x1() + 1; x < 0; x++) {
            for (int z : new int[]{LIMITE.z1() + 1, LIMITE.z2() - 1}) {
                m.poser(x, SOL + 1, z, "stone_brick_wall");
            }
            for (int z : new int[]{LIMITE.z1() + 2, LIMITE.z2() - 2}) {
                m.poser(x, SOL, z, "polished_andesite");
            }
        }
        for (int z = LIMITE.z1() + 1; z <= LIMITE.z2() - 1; z++) {
            m.poser(LIMITE.x1() + 1, SOL + 1, z, "stone_brick_wall");
        }
    }
}
