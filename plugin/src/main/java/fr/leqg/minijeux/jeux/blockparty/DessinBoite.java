package fr.leqg.minijeux.jeux.blockparty;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.List;

/**
 * « La Boîte de nuit du QG » (logique pure, testée) : une salle fermée, serrée autour de la piste. Au milieu, la piste,
 * cerclée d'un anneau de dalles lumineuses et d'une étoile de dalles claires dans le sol ; dessous, une fosse noire aux
 * néons. Au nord, la scène : la cabine du DJ sur une estrade (pupitre éclairé, platines), des lasers sur le devant,
 * deux colonnes d'enceintes, des enceintes à juke-box au pied, et l'enseigne « LEQG » en néon qui change de couleur. À
 * l'est et à l'ouest, des gradins rouges et bleus ; au sud, le bar. Des danseurs autour de la piste, des tables hautes.
 * Les murs de béton noir ont des bandes de lumière qui suivent la musique ; au plafond, des poutres, une boule à
 * facettes (qui scintille pendant la partie) et des projecteurs dont les faisceaux balaient la piste.
 */
final class DessinBoite {

    /** Bornes de l'intérieur de la salle. */
    static final int X1 = -30;
    static final int X2 = 29;
    static final int Z1 = -38;
    static final int Z2 = 30;
    /** Hauteur du plafond (le bloc). */
    static final int PLAFOND = Piste.SOL + 19;
    /** Le devant de la scène (z) et sa hauteur. */
    static final int SCENE_Z = -26;
    static final int SCENE_H = 3;
    /** La boule à facettes : au-dessus du sud de la piste (elle ne cache pas l'enseigne aux spectateurs). */
    static final int BOULE_Z = 6;
    static final int BOULE_Y = Piste.SOL + 15;
    /** Écart entre deux bandes de lumière des murs. */
    static final int BANDE = 7;

    private DessinBoite() {
    }

    static Arene dessiner(int joueurs, long graine) {
        int cote = Piste.cote(joueurs);
        Maquette m = new Maquette();
        Pinceau p = new Pinceau(m);
        Bruit b = new Bruit(graine);
        List<Arene.Lumiere> lum = new ArrayList<>();
        List<Arene.Lumiere> projecteurs = new ArrayList<>();
        int s = Piste.SOL;

        salle(m, p, lum);
        fosse(m, cote);
        bord(m, cote, lum);
        scene(m, p, lum);
        gradins(m, p, b);
        bar(m, p);
        tables(m);
        plafond(m, p, lum, projecteurs);
        eclairage(m);

        Danse.Manche premiere = Danse.preparer(graine, 1, cote, joueurs, ReglagesBlockParty.defaut(), null);
        Piste.poser(m, cote, premiere, "polished_blackstone");
        m.relier();

        int top = s + SCENE_H;
        // les spectateurs, au-dessus du bar : toute la piste, et l'enseigne en entier au fond
        PlanArene.Point spect = new PlanArene.Point(0.5, s + 9, 26.5, 180f, 25f);
        PlanArene.Point dj = new PlanArene.Point(0.5, top + 2, -31.5, 0f, 10f);
        PlanArene.Point podium = new PlanArene.Point(0.5, top + 1, -27.5, 0f, 5f);
        List<PlanArene.Point> foule = new ArrayList<>();
        // du public debout en haut des marches des gradins
        int[][] places = {{0, -14}, {1, -3}, {2, 4}, {0, 16}, {3, -18}, {1, 12}, {3, 10}};
        for (int[] pl : places) {
            int k = pl[0];
            foule.add(new PlanArene.Point(22 + 2 * k + 0.5, s + k + 2, pl[1] + 0.5, 90f, 0f));
            foule.add(new PlanArene.Point(-23 - 2 * k + 0.5, s + k + 2, -pl[1] + 0.5, -90f, 0f));
        }
        // le barman
        foule.add(new PlanArene.Point(-6.5, s + 1, 27.5, 180f, 0f));
        // des danseurs tout autour de la piste
        for (int x : new int[]{-13, -7, 6, 12}) {
            foule.add(new PlanArene.Point(x + 0.5, s + 1, -22.5, Piste.regard(x, -22, 0, 0), 0f));
        }
        for (int x : new int[]{-9, -3, 3, 9}) {
            foule.add(new PlanArene.Point(x + 0.5, s + 1, 20.5, Piste.regard(x, 20, 0, 0), 0f));
        }
        for (int z : new int[]{-12, 3, 14}) {
            foule.add(new PlanArene.Point(19.5, s + 1, z + 0.5, 90f, 0f));
            foule.add(new PlanArene.Point(-19.5, s + 1, -z + 0.5, -90f, 0f));
        }
        List<PlanArene.Point> feux = List.of(new PlanArene.Point(-16.5, top + 1, -27.5, 0, 0),
                new PlanArene.Point(16.5, top + 1, -27.5, 0, 0));
        Arene.Boite limite = new Arene.Boite(X1 + 0.5, s - 14, Z1 + 0.5, X2 + 0.5, PLAFOND - 0.5, Z2 + 0.5);
        Arene.Effets effets = new Arene.Effets(projecteurs, new PlanArene.Point(0.5, BOULE_Y + 0.5, BOULE_Z + 0.5, 0, 0),
                null);
        return new Arene(CarteBlockParty.BOITE, m, cote, lum, Piste.apparitions(cote, joueurs), spect, dj, podium,
                foule, feux, 48, 18000, limite, effets);
    }

    // ════════════════════════════════════════════════════════════
    //  La salle
    // ════════════════════════════════════════════════════════════

    private static void salle(Maquette m, Pinceau p, List<Arene.Lumiere> lum) {
        int s = Piste.SOL;
        // le sol : grandes dalles sombres, un filet doré tous les huit blocs ; une étoile de dalles claires autour de
        // la piste (ses branches partent du milieu)
        for (int x = X1 - 2; x <= X2 + 2; x++) {
            for (int z = Z1 - 2; z <= Z2 + 2; z++) {
                m.poser(x, s - 1, z, "deepslate");
                boolean filet = Math.floorMod(x, 8) == 0 || Math.floorMod(z, 8) == 0;
                boolean etoile = Math.abs(Math.abs(x + 0.5) - Math.abs(z + 0.5)) < 1 || Math.abs(x + 0.5) < 1
                        || Math.abs(z + 0.5) < 1;
                String d = etoile ? "pearlescent_froglight[axis=y]" : filet ? "polished_blackstone_bricks"
                        : (Math.floorMod(x >> 2, 2) == Math.floorMod(z >> 2, 2) ? "polished_deepslate" : "deepslate_tiles");
                m.poser(x, s, z, d);
            }
        }
        // les murs, sur deux épaisseurs : du béton noir, et une bande de lumière tous les sept blocs (du verre de
        // couleur devant une lanterne de mer) qui suit la musique
        for (int y = s + 1; y <= PLAFOND; y++) {
            for (int x = X1 - 2; x <= X2 + 2; x++) {
                mur(m, lum, x, y, Z1 - 1, x, 0, -1);
                mur(m, lum, x, y, Z2 + 1, x, 0, 1);
            }
            for (int z = Z1 - 1; z <= Z2 + 1; z++) {
                mur(m, lum, X1 - 1, y, z, z, -1, 0);
                mur(m, lum, X2 + 1, y, z, z, 1, 0);
            }
        }
        // le plafond
        p.boite(X1 - 2, PLAFOND, Z1 - 2, X2 + 2, PLAFOND, Z2 + 2, "black_concrete");
        // des portes d'entrée au sud (avec un panneau lumineux vert au-dessus)
        for (int x : new int[]{-23, 22}) {
            p.boite(x - 1, s + 1, Z2 + 1, x + 1, s + 4, Z2 + 1, "polished_blackstone_bricks");
            m.poser(x, s + 1, Z2 + 1, Etats.porte("dark_oak_door", "north", false, false, false));
            m.poser(x, s + 2, Z2 + 1, Etats.porte("dark_oak_door", "north", true, false, false));
            m.poser(x, s + 4, Z2 + 1, "lime_concrete");
            m.poser(x, s + 4, Z2, "light[level=12,waterlogged=false]");
        }
    }

    /**
     * Un bloc de mur en (x, y, z) et derrière lui (dx, dz : vers l'extérieur) : bas en briques, béton noir, une bande
     * de lumière tous les {@link #BANDE} blocs (pas derrière l'enseigne ni au-dessus des portes).
     */
    private static void mur(Maquette m, List<Arene.Lumiere> lum, int x, int y, int z, int u, int dx, int dz) {
        int s = Piste.SOL;
        boolean enseigne = dz < 0 && x >= -19 && x <= 18 && y >= s + 6;
        boolean bande = Math.floorMod(u, BANDE) == 0 && y >= s + 5 && y <= s + 16 && !enseigne;
        if (enseigne && m.etat(x, y, z) != null) {
            return;
        }
        m.poser(x + dx, y, z + dz, bande ? "sea_lantern" : "black_concrete");
        if (bande) {
            Fete.lumiere(m, lum, x, y, z, "stained_glass", Math.floorDiv(u, BANDE) * 2 + (y - s) / 3);
        } else {
            m.poser(x, y, z, y <= s + 2 ? "polished_blackstone_bricks" : y == s + 3 || y == s + 17
                    ? "polished_blackstone" : "black_concrete");
        }
    }

    /** La fosse sous la piste : murs noirs, deux rangées de néons, un fond de verre noir éclairé par-dessous. */
    private static void fosse(Maquette m, int cote) {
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
        // le devant de la scène : une bande de néon qui suit la musique, une marche, des lasers
        for (int x = -22; x <= 21; x++) {
            Fete.lumiere(m, lum, x, s + 2, SCENE_Z, "concrete", Math.floorMod(x, 8));
            m.poser(x, s + 1, SCENE_Z + 1, Etats.escalier("polished_blackstone_brick_stairs", "north", false));
            m.poser(x, top, SCENE_Z, Etats.dalle("dark_oak_slab", "top"));
            if (Math.floorMod(x, 4) == 1 && Math.abs(x) > 3) {
                m.poser(x, top + 1, SCENE_Z, Etats.tige("end_rod", "up"));
            }
        }
        // la cabine du DJ : une estrade d'un bloc, le pupitre éclairé par-dessous (une bande de lumière de couleur),
        // les platines, la table de mixage, un ordinateur
        p.boite(-6, top + 1, -33, 5, top + 1, -29, "polished_blackstone");
        for (int x = -6; x <= 5; x++) {
            m.poser(x, top + 1, -30, "sea_lantern");
            Fete.lumiere(m, lum, x, top + 1, -29, "stained_glass", Math.floorMod(x, 6));
        }
        for (int x = -5; x <= 4; x++) {
            m.poser(x, top + 2, -30, x == -5 || x == 4 ? "polished_blackstone" : "black_concrete");
        }
        m.poser(-4, top + 3, -30, "daylight_detector[inverted=false,power=0]");
        m.poser(-3, top + 3, -30, "daylight_detector[inverted=false,power=0]");
        m.poser(2, top + 3, -30, "daylight_detector[inverted=false,power=0]");
        m.poser(3, top + 3, -30, "daylight_detector[inverted=false,power=0]");
        m.poser(-1, top + 3, -30, "polished_blackstone_pressure_plate[powered=false]");
        m.poser(0, top + 3, -30, "heavy_weighted_pressure_plate[power=0]");
        m.poser(1, top + 3, -30, Etats.trappe("iron_trapdoor", "south", false, false));
        m.poser(0, top + 5, -31, "light[level=15,waterlogged=false]");
        // les colonnes d'enceintes, de chaque côté
        Fete.enceinte(m, -22, top, -29, 4, 10, "south");
        Fete.enceinte(m, 18, top, -29, 4, 10, "south");
        // de grosses enceintes au pied de la scène, éclairées
        Fete.enceinte(m, -28, s, -27, 3, 5, "south");
        Fete.enceinte(m, 25, s, -27, 3, 5, "south");
        m.poser(-27, s + 3, -24, "light[level=12,waterlogged=false]");
        m.poser(26, s + 3, -24, "light[level=12,waterlogged=false]");
        m.poser(-20, top + 6, -26, "light[level=12,waterlogged=false]");
        m.poser(19, top + 6, -26, "light[level=12,waterlogged=false]");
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
    //  Les gradins, le bar, les tables
    // ════════════════════════════════════════════════════════════

    private static void gradins(Maquette m, Pinceau p, Bruit b) {
        int s = Piste.SOL;
        for (int cote = -1; cote <= 1; cote += 2) {
            String dos = cote > 0 ? "east" : "west";
            for (int k = 0; k < 4; k++) {
                int xa = cote > 0 ? 21 + 2 * k : -22 - 2 * k;
                int xb = xa + cote;
                for (int z = -20; z <= 20; z++) {
                    boolean allee = z == -7 || z == 7;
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
            // devant, une rambarde ; aux deux bouts, un muret qui suit les marches
            int xr = cote > 0 ? 20 : -21;
            for (int z = -20; z <= 20; z++) {
                if (z != -7 && z != 7) {
                    m.poser(xr, s + 1, z, "iron_bars");
                }
            }
            for (int z : new int[]{-21, 21}) {
                for (int k = 0; k < 9; k++) {
                    int x = cote > 0 ? 20 + k : -21 - k;
                    p.colonne(x, z, s + 1, s + 1 + Math.min(4, k / 2), "polished_blackstone_bricks");
                }
            }
        }
    }

    private static void bar(Maquette m, Pinceau p) {
        int s = Piste.SOL;
        int zc = 24;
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
    }

    /** Des tables hautes autour de la piste, chacune sa petite lampe. */
    private static void tables(Maquette m) {
        int s = Piste.SOL;
        for (int[] t : new int[][]{{-25, -23}, {24, -23}, {-17, 21}, {16, 21}, {-24, 23}, {23, 23}, {-17, -23},
                {16, -23}}) {
            m.poser(t[0], s + 1, t[1], "polished_blackstone_wall");
            m.poser(t[0], s + 2, t[1], Etats.dalle("smooth_quartz_slab", "bottom"));
            m.poser(t[0], s + 3, t[1], Etats.lanterne("soul_lantern", false));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le plafond : poutres, boule à facettes, projecteurs
    // ════════════════════════════════════════════════════════════

    private static void plafond(Maquette m, Pinceau p, List<Arene.Lumiere> lum, List<Arene.Lumiere> projecteurs) {
        int yp = PLAFOND - 2;
        for (int x = X1; x <= X2; x += 8) {
            p.boite(x, yp, Z1, x, yp, Z2, "polished_basalt[axis=z]");
        }
        for (int z = Z1 + 4; z <= Z2; z += 8) {
            p.boite(X1, yp, z, X2, yp, z, "polished_basalt[axis=x]");
        }
        // la boule à facettes : une sphère de fer et de verre en damier, une lanterne de mer au cœur
        p.colonne(0, BOULE_Z, BOULE_Y + 3, PLAFOND - 1, Etats.chaine("iron_chain", 'y'));
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d <= 2.45 && d > 1.2) {
                        boolean fer = Math.floorMod(dx + dy + dz, 2) == 0;
                        m.poser(dx, BOULE_Y + dy, BOULE_Z + dz, fer ? "iron_block" : "white_stained_glass");
                    } else if (d <= 1.2) {
                        m.poser(dx, BOULE_Y + dy, BOULE_Z + dz, "sea_lantern");
                    }
                }
            }
        }
        // des lumières invisibles tout autour : la boule brille au lieu d'être une masse grise dans le noir
        int[][] autour = {{3, 0, 0}, {-3, 0, 0}, {0, 0, 3}, {0, 0, -3}, {0, -3, 0},
                {2, 2, 2}, {-2, 2, 2}, {2, 2, -2}, {-2, 2, -2}, {2, -2, 2}, {-2, -2, 2}, {2, -2, -2}, {-2, -2, -2}};
        for (int[] a : autour) {
            m.poser(a[0], BOULE_Y + a[1], BOULE_Z + a[2], "light[level=15,waterlogged=false]");
        }
        // les projecteurs : une lanterne au plafond, une ampoule de couleur dessous (d'où partent les faisceaux), en
        // cercle autour de la piste
        int n = 20;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            int x = (int) Math.round(Math.cos(a) * 22);
            int z = (int) Math.round(Math.sin(a) * 21) - 3;
            m.poser(x, yp, z, "sea_lantern");
            m.poser(x, yp - 1, z, "iron_bars");
            projecteur(lum, projecteurs, x, yp - 2, z, i);
        }
        // des projecteurs au-dessus de la scène
        for (int x = -18; x <= 18; x += 6) {
            // accrochés au plafond, sans tige (rien devant l'enseigne)
            m.poser(x, yp, -34, "sea_lantern");
            projecteur(lum, projecteurs, x, yp - 1, -34, x / 6 + 3);
        }
    }

    private static void projecteur(List<Arene.Lumiere> lum, List<Arene.Lumiere> projecteurs, int x, int y, int z,
                                   int groupe) {
        Arene.Lumiere l = new Arene.Lumiere(x, y, z, "stained_glass", groupe, 0.8f);
        lum.add(l);
        projecteurs.add(l);
    }

    /** Des lumières invisibles un peu partout dans la salle (hors de la zone de la piste). */
    private static void eclairage(Maquette m) {
        int s = Piste.SOL;
        for (int x = X1 + 2; x <= X2; x += 5) {
            for (int z = Z1 + 2; z <= Z2; z += 5) {
                if (Piste.zone(x, z)) {
                    continue;
                }
                for (int y : new int[]{s + 3, s + 7, s + 12}) {
                    if (m.vide(x, y, z) && m.vide(x, y - 1, z)) {
                        m.poser(x, y, z, "light[level=" + (y == s + 3 ? 11 : 13) + ",waterlogged=false]");
                    }
                }
            }
        }
    }
}
