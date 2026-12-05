package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

import static fr.leqg.minijeux.jeux.dessine.Salle.SOL;
import static fr.leqg.minijeux.jeux.dessine.Salle.X0;
import static fr.leqg.minijeux.jeux.dessine.Salle.X1;
import static fr.leqg.minijeux.jeux.dessine.Salle.Y0;
import static fr.leqg.minijeux.jeux.dessine.Salle.Y1;
import static fr.leqg.minijeux.jeux.dessine.Salle.Z;

/**
 * Le Cinéma du QG (logique pure) : une salle sombre aux murs de velours rouge, un plafond noir semé d'étoiles, le grand
 * écran blanc (le tableau) entre deux rideaux rouges noués d'or, l'enseigne « CINEMA » qui brille au-dessus ; des
 * fauteuils rouges en rangs droits avec deux allées éclairées au ras des marches ; au fond, la cabine de projection et
 * le comptoir à pop-corn.
 */
final class DessinCinema {

    static final int DEMI = 25;
    static final int FOND = 34;
    /** Assez haut pour que l'enseigne se lise tout entière sous les caissons. */
    static final int PLAFOND = 101;

    private final Salle s;

    private DessinCinema(long graine) {
        this.s = new Salle(graine, DEMI, FOND, PLAFOND, false);
    }

    static PlanDessine dessiner(long graine) {
        DessinCinema d = new DessinCinema(graine);
        d.coque();
        d.s.tableau();
        d.ecran();
        d.rideaux();
        d.enseigne();
        d.scene();
        d.gradins();
        d.fond();
        d.affiches();
        d.lumieres();
        PlanArene.Point spect = new PlanArene.Point(0.5, 80, 29.5, 180f, 16f);
        return d.s.plan(CarteDessine.CINEMA, 18000, spect);
    }

    // ── murs de velours, plafond étoilé ──

    private void coque() {
        s.coque("black_concrete", "black_concrete", "black_concrete");
        // moquette rouge foncé partout au sol
        for (int x = s.xMin; x <= s.xMax; x++) {
            for (int z = 1; z < FOND; z++) {
                s.m.poser(x, SOL, z, Math.floorMod(x + z, 7) == 0 ? "red_terracotta" : "red_wool");
            }
        }
        // les murs des côtés : plinthe noire, panneaux de velours capitonnés, pilastres de bois sombre, frise dorée
        for (int z = 1; z < FOND; z++) {
            for (int x : new int[]{s.xMin - 1, s.xMax + 1}) {
                for (int y = SOL + 1; y < PLAFOND; y++) {
                    String b;
                    if (y <= SOL + 1) {
                        b = "polished_blackstone";
                    } else if (Math.floorMod(z - 2, 6) == 0) {
                        b = Etats.axe("dark_oak_log", 'y');
                    } else if (y == SOL + 12 || y == PLAFOND - 3) {
                        b = "gold_block";
                    } else if (y > PLAFOND - 3) {
                        b = "black_concrete";
                    } else {
                        b = Math.floorMod(y + z, 3) == 0 ? "red_concrete" : "red_wool";
                    }
                    s.m.poser(x, y, z, b);
                }
            }
        }
        // le mur du fond en velours aussi
        for (int x = s.xMin; x <= s.xMax; x++) {
            for (int y = SOL + 1; y < PLAFOND; y++) {
                String b = y <= SOL + 1 ? "polished_blackstone" : y == SOL + 12 ? "gold_block"
                        : Math.floorMod(x - 2, 6) == 0 ? Etats.axe("dark_oak_log", 'y')
                        : Math.floorMod(y + x, 3) == 0 ? "red_concrete" : "red_wool";
                s.m.poser(x, y, FOND, b);
            }
        }
        // le plafond : noir, semé de petites étoiles, avec des caissons
        for (int x = s.xMin; x <= s.xMax; x++) {
            for (int z = 1; z < FOND; z++) {
                double h = s.b.hasard(x, PLAFOND, z);
                s.m.poser(x, PLAFOND, z, h < 0.035 ? "pearlescent_froglight" : "black_concrete");
                if (Math.floorMod(x, 8) == 0 || Math.floorMod(z - 2, 8) == 0) {
                    s.m.poser(x, PLAFOND - 1, z, "polished_blackstone");
                }
            }
        }
    }

    /** L'écran : un cadre noir mat autour du tableau, un encadrement doré plus loin. */
    private void ecran() {
        for (int x = X0 - 2; x <= X1 + 2; x++) {
            for (int y = Y0 - 2; y <= Y1 + 2; y++) {
                if (x < X0 || x > X1 || y < Y0 || y > Y1) {
                    boolean or = x == X0 - 2 || x == X1 + 2 || y == Y0 - 2 || y == Y1 + 2;
                    s.m.poser(x, y, Z, or ? "gold_block" : "black_concrete");
                }
            }
        }
        // sous l'écran, jusqu'au sol : un soubassement noir
        s.p.boite(X0 - 2, SOL + 1, Z, X1 + 2, Y0 - 3, Z, "black_concrete");
        s.p.boite(X0 - 2, SOL + 1, Z - 1, X1 + 2, Y0 - 3, Z - 1, "black_concrete");
    }

    /** Les rideaux de velours rouge, plissés, noués d'or, et le lambrequin au-dessus de l'écran. */
    private void rideaux() {
        for (int[] c : new int[][]{{X0 - 8, X0 - 3}, {X1 + 3, X1 + 8}}) {
            for (int x = c[0]; x <= c[1]; x++) {
                int pli = Math.floorMod(x, 2);
                for (int y = SOL + 1; y <= Y1 + 4; y++) {
                    // le rideau s'écarte vers le bas (noué à hauteur de taille)
                    boolean noeud = y == SOL + 7;
                    s.m.poser(x, y, Z + 1 + pli, noeud ? "yellow_wool" : pli == 0 ? "red_wool" : "red_concrete");
                    if (pli == 1) {
                        s.m.poser(x, y, Z + 1, "red_wool");
                    }
                }
            }
        }
        // le lambrequin : une bande de velours festonnée, deux blocs au-dessus de l'écran
        for (int x = X0 - 8; x <= X1 + 8; x++) {
            for (int y = Y1 + 4; y <= Y1 + 6; y++) {
                s.m.poser(x, y, Z + 1, "red_wool");
                s.m.poser(x, y, Z + 2, y == Y1 + 6 ? "red_wool" : "air");
            }
            if (Math.floorMod(x, 4) != 0) {
                s.m.poser(x, Y1 + 3, Z + 1, x < X0 - 1 || x > X1 + 1 ? "red_wool" : "air");
            }
            s.m.poser(x, Y1 + 6, Z + 2, "gold_block");
        }
    }

    /** « CINEMA » en lettres lumineuses au-dessus du lambrequin, et deux petites étoiles. */
    private void enseigne() {
        String texte = "CINEMA QG";
        int w = Lettres.largeur(texte);
        int x = -w / 2;
        // un fond noir d'un bloc tout autour des lettres, dans un cadre d'or ; le bas du cadre derrière le lambrequin
        for (int xx = x - 2; xx <= x + w + 1; xx++) {
            for (int y = Y1 + 6; y <= Y1 + 14; y++) {
                boolean bord = xx == x - 2 || xx == x + w + 1 || y == Y1 + 6 || y == Y1 + 14;
                s.m.poser(xx, y, Z, bord ? "gold_block" : "black_concrete");
            }
        }
        Lettres.ecrire(s.m, texte, x, Y1 + 12, Z + 1, 1, 0, "ochre_froglight", "ochre_froglight", "ochre_froglight",
                "ochre_froglight", "ochre_froglight", "ochre_froglight", "pearlescent_froglight", "pearlescent_froglight");
    }

    // ── la scène : un plancher de bois sombre, des projecteurs aux bords ──

    private void scene() {
        for (int x = X0 - 1; x <= X1 + 1; x++) {
            for (int z = 1; z <= 13; z++) {
                s.m.poser(x, SOL, z, Math.floorMod(x, 3) == 0 ? "dark_oak_planks" : "spruce_planks");
            }
        }
        for (int x = X0 - 1; x <= X1 + 1; x++) {
            s.m.poser(x, SOL, 14, "polished_blackstone");
        }
        s.rambarde("polished_blackstone_wall");
        // la rampe d'avant-scène : une marche d'acacia sur le bord de la scène et sur ses côtés, des feux de rampe
        // (lumière ocre) encastrés à fleur tous les quatre blocs
        for (int x = X0 - 2; x <= X1 + 2; x++) {
            s.m.poser(x, SOL + 1, 14, Math.floorMod(x, 4) == 2 ? "ochre_froglight"
                    : Etats.escalier("acacia_stairs", "north", false));
        }
        for (int z = 3; z <= 13; z++) {
            for (int[] c : new int[][]{{X0 - 2, 1}, {X1 + 2, -1}}) {
                s.m.poser(c[0], SOL + 1, z, Math.floorMod(z, 4) == 1 ? "ochre_froglight"
                        : Etats.escalier("acacia_stairs", c[1] > 0 ? "west" : "east", false));
            }
        }
    }

    // ── les fauteuils ──

    private void gradins() {
        Salle.Habillage h = new Salle.Habillage() {
            @Override
            public String marche(int x, int y, int z, int rang) {
                return rang >= Salle.RANGS ? "red_wool" : "black_concrete";
            }

            @Override
            public String contremarche(int x, int y, int z, int rang) {
                return allee(x, z) && y == Salle.yMarche(rang) - 1 ? "ochre_froglight" : "black_concrete";
            }

            @Override
            public String siege(int x, int z, int rang) {
                // un fauteuil de velours rouge vif derrière chaque place, un accoudoir noir entre deux fauteuils
                if (allee(x - 1, z) || allee(x + 1, z) || x == s.xMin || x == s.xMax) {
                    return Etats.dalle("polished_blackstone_slab", "bottom");
                }
                return Math.floorMod(x - s.xMin, 2) == 0 ? "red_wool"
                        : Etats.dalle("polished_blackstone_slab", "bottom");
            }

            @Override
            public String avant(int x, int z, int rang) {
                return "red_carpet";
            }

            @Override
            public boolean allee(int x, int z) {
                return x == -13 || x == -12 || x == 12 || x == 13;
            }

            @Override
            public String dalleAllee(int rang) {
                return Etats.dalle("dark_oak_slab", "bottom");
            }
        };
        s.gradins(h);
        s.places(h);
    }

    // ── le fond : cabine de projection, comptoir à pop-corn, portes ──

    private void fond() {
        int y = Salle.yMarche(Salle.RANGS) + 1; // le sol du couloir du haut
        // la cabine de projection, au-dessus du couloir : une fenêtre et le projecteur qui brille
        for (int x = -4; x <= 3; x++) {
            for (int yy = y + 7; yy <= y + 11; yy++) {
                boolean bord = x == -4 || x == 3 || yy == y + 7 || yy == y + 11;
                s.m.poser(x, yy, FOND, bord ? "polished_blackstone" : "tinted_glass");
            }
        }
        s.m.poser(-1, y + 9, FOND, "pearlescent_froglight");
        s.m.poser(0, y + 9, FOND, "pearlescent_froglight");
        // les portes de sortie aux deux bouts du couloir, avec une lumière verte au-dessus
        for (int x : new int[]{s.xMin + 2, s.xMax - 3}) {
            s.m.poser(x, y, FOND, Etats.porte("dark_oak_door", "north", false, false, false));
            s.m.poser(x, y + 1, FOND, Etats.porte("dark_oak_door", "north", true, false, false));
            s.m.poser(x + 1, y, FOND, Etats.porte("dark_oak_door", "north", false, true, false));
            s.m.poser(x + 1, y + 1, FOND, Etats.porte("dark_oak_door", "north", true, true, false));
            // la petite lumière verte de sortie
            s.m.poser(x, y + 3, FOND, "lime_concrete");
            s.m.poser(x + 1, y + 3, FOND, "lime_concrete");
            s.m.poser(x, y + 3, FOND - 1, "verdant_froglight");
            s.m.poser(x + 1, y + 3, FOND - 1, "verdant_froglight");
        }
        // le comptoir à pop-corn (rayé rouge et blanc), contre le mur de gauche du couloir
        for (int z = FOND - 4; z <= FOND - 1; z++) {
            int x = s.xMin + 6;
            s.m.poser(x, y, z, Math.floorMod(z, 2) == 0 ? "red_wool" : "white_wool");
            s.m.poser(x, y + 1, z, Etats.dalle("smooth_quartz_slab", "bottom"));
        }
        for (int z = FOND - 4; z <= FOND - 2; z += 2) {
            int x = s.xMin + 4;
            // un cornet de pop-corn géant : rayé, et du blanc qui déborde
            s.m.poser(x, y, z, Math.floorMod(z, 4) == 0 ? "red_concrete" : "white_concrete");
            s.m.poser(x, y + 1, z, "white_concrete_powder");
            s.m.poser(x, y + 2, z, "snow[layers=3]");
        }
        s.m.poser(s.xMin + 1, y, FOND - 2, Etats.tourne("barrel", "up"));
        s.m.poser(s.xMin + 1, y + 1, FOND - 2, Etats.lanterne("lantern", false));
        // et de l'autre côté, un distributeur de boissons
        for (int yy = y; yy <= y + 2; yy++) {
            s.m.poser(s.xMax - 1, yy, FOND - 2, yy == y + 1 ? "light_blue_stained_glass" : "white_concrete");
        }
    }

    /** Des affiches encadrées d'or sur les murs des côtés (une tête de creeper, un cochon, une fusée, un cœur). */
    private void affiches() {
        String[][] dessins = {
                // creeper
                {"lllll", "lkllk", "lkllk", "llkkl", "lkkkl", "lkllk", "lllll"},
                // cochon
                {"ppppp", "ppppp", "kpppk", "ppppp", "pPPPp", "pkPkp", "ppppp"},
                // fusée
                {"bbwbb", "bbwbb", "bwwwb", "bwrwb", "bwwwb", "wwwww", "boyob"},
                // cœur
                {"bbbbb", "rrbrr", "rrrrr", "rrrrr", "brrrb", "bbrbb", "bbbbb"}};
        int i = 0;
        for (int z : new int[]{8, 20}) {
            for (int[] c : new int[][]{{s.xMin - 1, 1}, {s.xMax + 1, -1}}) {
                affiche(c[0], SOL + 8, z, c[1], dessins[i++ % dessins.length]);
            }
        }
    }

    private void affiche(int x, int y, int z, int face, String[] d) {
        int h = d.length;
        int w = d[0].length();
        for (int dz = -1; dz <= w; dz++) {
            for (int dy = -1; dy <= h; dy++) {
                boolean bord = dz == -1 || dz == w || dy == -1 || dy == h;
                String b;
                if (bord) {
                    b = "gold_block";
                } else {
                    char ch = d[h - 1 - dy].charAt(face > 0 ? dz : w - 1 - dz);
                    b = switch (ch) {
                        case 'l' -> "lime_concrete";
                        case 'k' -> "black_concrete";
                        case 'p' -> "pink_concrete";
                        case 'P' -> "magenta_concrete";
                        case 'w' -> "white_concrete";
                        case 'r' -> "red_concrete";
                        case 'o' -> "orange_concrete";
                        case 'y' -> "yellow_concrete";
                        default -> "blue_concrete";
                    };
                }
                s.m.poser(x, y + dy, z + dz, b);
            }
        }
        // une petite lampe dorée au-dessus de l'affiche
        s.m.poser(x + face, y + h, z + w / 2, "polished_blackstone_slab[type=bottom,waterlogged=false]");
        s.m.poser(x + face, y + h + 1, z + w / 2, Etats.lanterne("lantern", false));
    }

    // ── la lumière : tamisée dans la salle, l'écran est éclairé à part ──

    private void lumieres() {
        // des appliques dorées le long des murs, entre les pilastres
        for (int z = 5; z < FOND; z += 6) {
            for (int[] c : new int[][]{{s.xMin, 1}, {s.xMax, -1}}) {
                s.m.poser(c[0], SOL + 13, z, "gold_block");
                s.m.poser(c[0], SOL + 14, z, Etats.lanterne("lantern", false));
            }
        }
        // des appliques sur chaque pilastre et entre deux pilastres, à hauteur d'homme au-dessus du sol (qui monte avec
        // les gradins)
        for (int z = 2; z < FOND - 1; z += 3) {
            int r = s.rang(0, z);
            int y = (r < 0 ? SOL + 1 : Salle.yMarche(r) + 1) + 3;
            for (int[] c : new int[][]{{s.xMin, 1}, {s.xMax, -1}}) {
                if (s.m.vide(c[0], y, z) && s.m.vide(c[0], y + 1, z)) {
                    s.m.poser(c[0], y, z, Etats.dalle("polished_blackstone_slab", "top"));
                    s.m.poser(c[0], y + 1, z, Etats.lanterne("lantern", false));
                }
            }
        }
        // une lumière tamisée régulière : la salle reste sombre, mais on voit les fauteuils
        s.lumiereAmbiante(11, 5, SOL + 10);
        s.lumiereAmbiante(10, 6, SOL + 3);
    }
}
