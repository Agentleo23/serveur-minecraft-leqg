package fr.leqg.minijeux.jeux.blockparty;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.List;

/**
 * « La Boîte de nuit du QG » (logique pure, testée) : une grande salle fermée. Au milieu, la piste, cerclée d'un
 * anneau de dalles lumineuses ; dessous, une fosse noire aux néons. Au nord, la scène : la cabine du DJ (platines,
 * table de mixage), deux colonnes d'enceintes, et l'enseigne « LEQG » en néon qui change de couleur. À l'est et à
 * l'ouest, des gradins rouges et bleus ; au sud, le bar (comptoir, tabourets, étagères de bouteilles). Au plafond, des
 * poutres, une boule à facettes et des projecteurs colorés qui suivent la musique.
 */
final class DessinBoite {

    /** Bornes de l'intérieur de la salle. */
    static final int X1 = -36;
    static final int X2 = 35;
    static final int Z1 = -41;
    static final int Z2 = 33;
    /** Hauteur du plafond (le bloc). */
    static final int PLAFOND = Piste.SOL + 19;
    /** Le devant de la scène (z) et sa hauteur. */
    static final int SCENE_Z = -28;
    static final int SCENE_H = 3;

    private DessinBoite() {
    }

    static Arene dessiner(int joueurs, long graine) {
        int cote = Piste.cote(joueurs);
        Maquette m = new Maquette();
        Pinceau p = new Pinceau(m);
        Bruit b = new Bruit(graine);
        List<Arene.Lumiere> lum = new ArrayList<>();
        int s = Piste.SOL;

        salle(m, p);
        fosse(m, p, cote, lum);
        bord(m, cote, lum);
        scene(m, p, lum);
        gradins(m, p, b);
        bar(m, p);
        plafond(m, p, lum);
        eclairage(m);

        Danse.Manche premiere = Danse.preparer(graine, 1, cote, joueurs, ReglagesBlockParty.defaut(), null);
        Piste.poser(m, cote, premiere, "polished_blackstone");
        m.relier();

        PlanArene.Point spect = new PlanArene.Point(0.5, s + 13, 27.5, 180f, 32f);
        PlanArene.Point dj = new PlanArene.Point(0.5, s + SCENE_H + 1, -34.5, 0f, 10f);
        List<PlanArene.Point> foule = new ArrayList<>();
        // du public debout en haut des marches des gradins
        int[][] places = {{0, -14}, {1, -3}, {2, 6}, {0, 16}, {3, -19}, {1, 13}};
        for (int[] pl : places) {
            int k = pl[0];
            foule.add(new PlanArene.Point(26 + 2 * k + 0.5, s + k + 2, pl[1] + 0.5, 90f, 0f));
            foule.add(new PlanArene.Point(-27 - 2 * k + 0.5, s + k + 2, -pl[1] + 0.5, -90f, 0f));
        }
        foule.add(new PlanArene.Point(-6.5, s + 1, 29.5, 180f, 0f));
        List<PlanArene.Point> feux = List.of(new PlanArene.Point(-16.5, s + SCENE_H + 1, -29.5, 0, 0),
                new PlanArene.Point(16.5, s + SCENE_H + 1, -29.5, 0, 0), new PlanArene.Point(0.5, s + 1, -22.5, 0, 0));
        Arene.Boite limite = new Arene.Boite(X1 + 0.5, s - 14, Z1 + 0.5, X2 + 0.5, PLAFOND - 0.5, Z2 + 0.5);
        return new Arene(CarteBlockParty.BOITE, m, cote, lum, Piste.apparitions(cote, joueurs), spect, dj, foule,
                feux, 48, 18000, limite);
    }

    // ════════════════════════════════════════════════════════════
    //  La salle
    // ════════════════════════════════════════════════════════════

    private static void salle(Maquette m, Pinceau p) {
        int s = Piste.SOL;
        // le sol : grandes dalles sombres en damier, avec un filet doré tous les huit blocs
        for (int x = X1 - 1; x <= X2 + 1; x++) {
            for (int z = Z1 - 1; z <= Z2 + 1; z++) {
                m.poser(x, s - 1, z, "deepslate");
                boolean filet = Math.floorMod(x, 8) == 0 || Math.floorMod(z, 8) == 0;
                String d = filet ? "polished_blackstone_bricks"
                        : (Math.floorMod(x >> 2, 2) == Math.floorMod(z >> 2, 2) ? "polished_deepslate" : "deepslate_tiles");
                m.poser(x, s, z, d);
            }
        }
        // les murs : panneaux noirs, colonnes de pierre polie, bas des murs en briques
        for (int y = s + 1; y <= PLAFOND; y++) {
            for (int x = X1 - 1; x <= X2 + 1; x++) {
                m.poser(x, y, Z1 - 1, mur(x, y));
                m.poser(x, y, Z2 + 1, mur(x, y));
            }
            for (int z = Z1 - 1; z <= Z2 + 1; z++) {
                m.poser(X1 - 1, y, z, mur(z, y));
                m.poser(X2 + 1, y, z, mur(z, y));
            }
        }
        // le plafond
        p.boite(X1 - 1, PLAFOND, Z1 - 1, X2 + 1, PLAFOND, Z2 + 1, "black_concrete");
        // un néon bleu ciel et violet tout le tour des murs, à mi-hauteur
        for (int x = X1; x <= X2; x++) {
            m.poser(x, s + 9, Z1 - 1, Math.floorMod(x, 2) == 0 ? "light_blue_concrete" : "purple_concrete");
            m.poser(x, s + 9, Z2 + 1, Math.floorMod(x, 2) == 0 ? "light_blue_concrete" : "purple_concrete");
        }
        for (int z = Z1; z <= Z2; z++) {
            m.poser(X1 - 1, s + 9, z, Math.floorMod(z, 2) == 0 ? "light_blue_concrete" : "purple_concrete");
            m.poser(X2 + 1, s + 9, z, Math.floorMod(z, 2) == 0 ? "light_blue_concrete" : "purple_concrete");
        }
        // des portes d'entrée au sud (avec un panneau lumineux vert au-dessus)
        for (int x : new int[]{-23, 22}) {
            p.boite(x - 1, s + 1, Z2 + 1, x + 1, s + 4, Z2 + 1, "polished_blackstone_bricks");
            m.poser(x, s + 1, Z2 + 1, Etats.porte("dark_oak_door", "north", false, false, false));
            m.poser(x, s + 2, Z2 + 1, Etats.porte("dark_oak_door", "north", true, false, false));
            m.poser(x, s + 4, Z2 + 1, "lime_concrete");
            m.poser(x, s + 4, Z2, "light[level=12,waterlogged=false]");
        }
    }

    /** Un bloc de mur : bas en briques, colonnes de pierre polie tous les sept blocs, panneaux de laine noire et grise. */
    private static String mur(int u, int y) {
        int s = Piste.SOL;
        if (y <= s + 2) {
            return "polished_blackstone_bricks";
        }
        if (Math.floorMod(u, 7) == 0) {
            return "polished_basalt[axis=y]";
        }
        if (y >= PLAFOND - 1) {
            return "black_concrete";
        }
        return Math.floorMod(u + y, 2) == 0 ? "black_wool" : "gray_wool";
    }

    /** La fosse sous la piste : murs noirs, deux rangées de néons, un fond de verre noir éclairé par-dessous. */
    private static void fosse(Maquette m, Pinceau p, int cote, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        for (int x = -Piste.ZONE; x < Piste.ZONE; x++) {
            for (int z = -Piste.ZONE; z < Piste.ZONE; z++) {
                int d = Fete.distance(cote, x, z);
                for (int y = s - 14; y < s; y++) {
                    if (d == 0 && y > s - 13) {
                        m.effacer(x, y, z);
                    } else if (d == 0 && y == s - 13) {
                        m.poser(x, y, z, "black_stained_glass");
                    } else {
                        m.poser(x, y, z, "black_concrete");
                    }
                }
                if (d == 0) {
                    m.poser(x, s - 14, z, Math.floorMod(x + z, 2) == 0 ? "sea_lantern" : "black_concrete");
                }
                if (d == 2) {
                    m.poser(x, s - 3, z, "magenta_concrete");
                }
                if (d == 1) {
                    m.poser(x, s - 9, z, "cyan_concrete");
                    m.poser(x, s - 11, z, "light_blue_concrete");
                }
            }
        }
    }

    /** Le bord de la piste : un anneau de dalles de verre lumineuses (qui suivent la musique), puis des dalles noires. */
    private static void bord(Maquette m, int cote, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        for (int x = -Piste.ZONE; x < Piste.ZONE; x++) {
            for (int z = -Piste.ZONE; z < Piste.ZONE; z++) {
                int d = Fete.distance(cote, x, z);
                if (d == 1) {
                    m.poser(x, s, z, "polished_blackstone");
                } else if (d == 2) {
                    m.poser(x, s - 1, z, "sea_lantern");
                    Fete.lumiere(m, lum, x, s, z, "stained_glass", Fete.part(x, z, 16));
                } else if (d == 3) {
                    m.poser(x, s, z, "polished_blackstone_bricks");
                } else if (d > 3) {
                    m.poser(x, s, z, Math.floorMod(x + z, 2) == 0 ? "polished_deepslate" : "deepslate_tiles");
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La scène, le DJ, les enceintes, l'enseigne
    // ════════════════════════════════════════════════════════════

    private static void scene(Maquette m, Pinceau p, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        int top = s + SCENE_H;
        p.boite(-22, s + 1, Z1, 21, top - 1, SCENE_Z, "polished_blackstone");
        p.boite(-22, top, Z1, 21, top, SCENE_Z, "dark_oak_planks");
        // le devant de la scène : une bande de néon qui suit la musique, deux marches
        for (int x = -22; x <= 21; x++) {
            Fete.lumiere(m, lum, x, s + 2, SCENE_Z, "concrete", Math.floorMod(x, 8));
            m.poser(x, s + 1, SCENE_Z + 1, Etats.escalier("polished_blackstone_brick_stairs", "north", false));
            m.poser(x, top, SCENE_Z, Etats.dalle("dark_oak_slab", "top"));
        }
        // la cabine du DJ : un pupitre noir, les deux platines, la table de mixage, un ordinateur
        for (int x = -5; x <= 4; x++) {
            m.poser(x, top + 1, -33, "black_concrete");
            m.poser(x, top + 1, -32, x == -5 || x == 4 ? "polished_blackstone" : "light_blue_stained_glass");
            m.poser(x, top, -32, "sea_lantern");
        }
        m.poser(-4, top + 2, -33, "daylight_detector[inverted=false,power=0]");
        m.poser(-3, top + 2, -33, "daylight_detector[inverted=false,power=0]");
        m.poser(2, top + 2, -33, "daylight_detector[inverted=false,power=0]");
        m.poser(3, top + 2, -33, "daylight_detector[inverted=false,power=0]");
        m.poser(-1, top + 2, -33, "polished_blackstone_pressure_plate[powered=false]");
        m.poser(0, top + 2, -33, "heavy_weighted_pressure_plate[power=0]");
        m.poser(1, top + 2, -33, Etats.trappe("iron_trapdoor", "south", false, false));
        // des projecteurs au sol de la scène, tournés vers la salle
        for (int x : new int[]{-15, -9, 8, 14}) {
            m.poser(x, top + 1, SCENE_Z + 1 - 2, "pearlescent_froglight[axis=y]");
            m.poser(x, top + 2, SCENE_Z + 1 - 2, Etats.trappe("iron_trapdoor", "south", false, true));
        }
        // les colonnes d'enceintes, de chaque côté
        Fete.enceinte(m, -22, top, -31, 4, 10, "south");
        Fete.enceinte(m, 18, top, -31, 4, 10, "south");
        // de grosses enceintes au pied de la scène
        Fete.enceinte(m, -28, s, -29, 3, 5, "south");
        Fete.enceinte(m, 25, s, -29, 3, 5, "south");
        // l'enseigne LEQG en néon au fond, devant un panneau de lumières
        p.boite(-18, s + 7, Z1 - 1, 17, s + 18, Z1 - 1, "sea_lantern");
        p.boite(-19, s + 6, Z1, 18, s + 6, Z1, "polished_blackstone_bricks");
        p.boite(-19, s + 18, Z1, 18, s + 18, Z1, "polished_blackstone_bricks");
        p.boite(-19, s + 6, Z1, -19, s + 18, Z1, "polished_blackstone_bricks");
        p.boite(18, s + 6, Z1, 18, s + 18, Z1, "polished_blackstone_bricks");
        Fete.enseigne(m, lum, "LEQG", 0, s + 16, Z1, "south", null, "stained_glass", 0);
        // le fond de l'enseigne, hors des lettres : du verre noir devant les lumières
        for (int x = -18; x <= 17; x++) {
            for (int y = s + 7; y <= s + 17; y++) {
                m.poserSiVide(x, y, Z1, "black_stained_glass");
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les gradins et le bar
    // ════════════════════════════════════════════════════════════

    private static void gradins(Maquette m, Pinceau p, Bruit b) {
        int s = Piste.SOL;
        for (int cote = -1; cote <= 1; cote += 2) {
            String dos = cote > 0 ? "east" : "west";
            String face = Etats.oppose(dos);
            for (int k = 0; k < 5; k++) {
                int xa = cote > 0 ? 25 + 2 * k : -26 - 2 * k;
                int xb = xa + cote;
                for (int z = -22; z <= 22; z++) {
                    boolean allee = z == -9 || z == 9;
                    p.colonne(xa, z, s + 1, s + k, "polished_blackstone_bricks");
                    p.colonne(xb, z, s + 1, s + k + 1, "polished_blackstone_bricks");
                    if (allee) {
                        m.poser(xa, s + k + 1, z, Etats.escalier("polished_blackstone_brick_stairs", dos, false));
                        continue;
                    }
                    String siege = (k % 2 == 0) == (cote > 0) ? "crimson_stairs" : "warped_stairs";
                    m.poser(xa, s + k + 1, z, Etats.escalier(siege, dos, false));
                }
            }
            // derrière le dernier rang, un muret ; devant, une rambarde
            int xd = cote > 0 ? 35 : -36;
            for (int z = -22; z <= 22; z++) {
                p.colonne(xd, z, s + 1, s + 6, "polished_blackstone_bricks");
                int xr = cote > 0 ? 24 : -25;
                if (z != -9 && z != 9) {
                    m.poser(xr, s + 1, z, "iron_bars");
                }
            }
            for (int z : new int[]{-23, 23}) {
                for (int k = 0; k < 12; k++) {
                    int x = cote > 0 ? 24 + k : -25 - k;
                    p.colonne(x, z, s + 1, s + 1 + Math.min(5, k / 2), "polished_blackstone_bricks");
                }
            }
        }
    }

    private static void bar(Maquette m, Pinceau p) {
        int s = Piste.SOL;
        int zc = 26;
        // le comptoir : quartz, dessus en dalle, une bande lumineuse dessous
        for (int x = -12; x <= 11; x++) {
            m.poser(x, s + 1, zc, "quartz_bricks");
            m.poser(x, s + 2, zc, Etats.dalle("smooth_quartz_slab", "bottom"));
            m.poser(x, s, zc - 1, "sea_lantern");
            if (Math.floorMod(x, 3) == 0) {
                m.poser(x, s + 1, zc - 2, "dark_oak_fence");
                m.poser(x, s + 2, zc - 2, "red_carpet");
            }
        }
        for (int z = zc; z <= Z2; z++) {
            m.poser(-13, s + 1, z, "quartz_bricks");
            m.poser(-13, s + 2, z, Etats.dalle("smooth_quartz_slab", "bottom"));
            m.poser(12, s + 1, z, "quartz_bricks");
            m.poser(12, s + 2, z, Etats.dalle("smooth_quartz_slab", "bottom"));
        }
        // les étagères du fond : bouteilles (alambics), pots, bougies, tonneaux
        String[] objets = {"brewing_stand", "flower_pot", Etats.bougies("orange_candle", 3, true), "brewing_stand",
                "potted_cactus", Etats.bougies("light_blue_candle", 2, true), "decorated_pot"};
        for (int x = -12; x <= 11; x++) {
            p.colonne(x, Z2, s + 1, s + 6, "dark_oak_planks");
            for (int y : new int[]{s + 3, s + 5}) {
                m.poser(x, y, Z2 - 1, Etats.dalle("dark_oak_slab", "top"));
                m.poser(x, y + 1, Z2 - 1, objets[Math.floorMod(x * 3 + y, objets.length)]);
            }
            m.poser(x, s + 1, Z2 - 1, Etats.tourne("barrel", "north"));
            m.poser(x, s + 7, Z2, "sea_lantern");
        }
        // des tables hautes autour
        for (int[] t : new int[][]{{-20, 18}, {19, 18}, {-17, 25}, {17, 25}}) {
            m.poser(t[0], s + 1, t[1], "polished_blackstone_wall");
            m.poser(t[0], s + 2, t[1], Etats.dalle("smooth_quartz_slab", "bottom"));
            m.poser(t[0], s + 3, t[1], Etats.lanterne("soul_lantern", false));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le plafond : poutres, boule à facettes, projecteurs
    // ════════════════════════════════════════════════════════════

    private static void plafond(Maquette m, Pinceau p, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        int yp = PLAFOND - 2;
        for (int x = X1; x <= X2; x += 8) {
            p.boite(x, yp, Z1, x, yp, Z2, "polished_basalt[axis=z]");
        }
        for (int z = Z1 + 4; z <= Z2; z += 8) {
            p.boite(X1, yp, z, X2, yp, z, "polished_basalt[axis=x]");
        }
        // la boule à facettes, au-dessus du milieu de la piste
        int yb = s + Piste.MUR + 4;
        p.colonne(0, 0, yb + 2, PLAFOND - 1, Etats.chaine("iron_chain", 'y'));
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d <= 2.6 && d > 1.4) {
                        String f = switch (Math.floorMod(dx + 2 * dy + 3 * dz, 3)) {
                            case 0 -> "iron_block";
                            case 1 -> "white_stained_glass";
                            default -> "light_gray_concrete";
                        };
                        m.poser(dx, yb + dy, dz, f);
                    } else if (d <= 1.4) {
                        m.poser(dx, yb + dy, dz, "sea_lantern");
                    }
                }
            }
        }
        // les projecteurs : une lumière au plafond, un verre de couleur dessous, en cercle autour de la piste
        int n = 20;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            int x = (int) Math.round(Math.cos(a) * 22);
            int z = (int) Math.round(Math.sin(a) * 22) - 2;
            m.poser(x, yp, z, "sea_lantern");
            m.poser(x, yp - 1, z, "iron_bars");
            Fete.lumiere(m, lum, x, yp - 2, z, "stained_glass", i);
        }
        // des projecteurs au-dessus de la scène
        for (int x = -18; x <= 18; x += 6) {
            m.poser(x, yp, -34, "sea_lantern");
            Fete.lumiere(m, lum, x, yp - 1, -34, "stained_glass", x / 6 + 3);
        }
    }

    /** Des lumières invisibles un peu partout dans la salle (hors de la zone de la piste). */
    private static void eclairage(Maquette m) {
        int s = Piste.SOL;
        for (int x = X1 + 2; x <= X2; x += 6) {
            for (int z = Z1 + 2; z <= Z2; z += 6) {
                if (Piste.zone(x, z)) {
                    continue;
                }
                for (int y : new int[]{s + 5, s + 12}) {
                    if (m.vide(x, y, z)) {
                        m.poser(x, y, z, "light[level=13,waterlogged=false]");
                    }
                }
            }
        }
    }
}
