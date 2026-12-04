package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;

/**
 * « Le Royaume des glaces » (logique pure) : huit îles enneigées au petit matin, chacune avec son igloo (porte tournée
 * vers le centre, un coffre dedans) et ses sapins chargés de neige ; quatre îles de pics de glace entre elles ; au
 * centre, un château de glace bleue à quatre tours pointues. Seulement de la glace qui ne fond pas (compacte et bleue)
 * et des blocs de neige : rien ne fond, rien ne coule.
 */
final class DessinGlaces {

    static final int SOL = 64;
    static final int DEPARTS = 8;
    static final double RAYON_DEPARTS = 46;
    static final double RAYON_MILIEUX = 27;
    static final int CENTRE = 12;

    /** Neige et glace : neige dessus, glace compacte et bleue, pierre et calcite dessous, glaçons qui pendent. */
    static final Socle.Theme GLACE = new Socle.Theme() {
        @Override
        public String dessus(Bruit b, int x, int y, int z, double d) {
            double h = b.hasard(x, y + 5, z);
            if (d < 1.0 && h < 0.3) {
                return "packed_ice";
            }
            if (b.lisse(x, z, 6.0) > 0.72) {
                return h < 0.5 ? "packed_ice" : "snow_block";
            }
            return "snow_block";
        }

        @Override
        public String sousDessus(Bruit b, int x, int y, int z, int k) {
            return b.hasard(x, y, z) < 0.25 ? "packed_ice" : "snow_block";
        }

        @Override
        public String roche(Bruit b, int x, int y, int z, int k, int prof, double d) {
            double r = b.hasard(x, y, z);
            if (b.lisse(x * 0.7 + y, z * 0.7 - y, 5.0) > 0.68) {
                return "blue_ice";
            }
            if (k >= prof - 2 && r < 0.5) {
                return "packed_ice";
            }
            if (r < 0.15) {
                return "calcite";
            }
            if (r < 0.3) {
                return "diorite";
            }
            if (r < 0.38) {
                return "packed_ice";
            }
            return "stone";
        }

        @Override
        public void pendant(Maquette m, Bruit b, int x, int y, int z, double d) {
            double h = b.hasard(x, y, z);
            if (d > 1.5 && h < 0.12) {
                int n = 1 + (int) (b.hasard(z, y, x) * 4);
                for (int k = 0; k < n; k++) {
                    m.poserSiVide(x, y - k, z, k == n - 1 && n > 1 ? "blue_ice" : "packed_ice");
                }
            }
        }
    };

    private DessinGlaces() {
    }

    static PlanSkyWars dessiner(long graine) {
        Assemblage a = new Assemblage(graine ^ 0x474C41L);
        centre(a);
        int milieux = DEPARTS / 2;
        for (int i = 0; i < milieux; i++) {
            double[] c = Assemblage.place(i, milieux, RAYON_MILIEUX, Math.PI / DEPARTS);
            pics(a, (int) c[0], (int) c[1], SOL + (i % 2 == 0 ? 0 : 1));
        }
        for (int i = 0; i < DEPARTS; i++) {
            double[] c = Assemblage.place(i, DEPARTS, RAYON_DEPARTS, 0);
            depart(a, i, (int) c[0], (int) c[1]);
        }
        for (int i = 0; i < DEPARTS; i++) {
            double[] c = Assemblage.place(i, DEPARTS, 37, Math.PI / DEPARTS - 0.2);
            a.rocher(GLACE, c[0], c[1], SOL - 12 - (i % 3) * 4, 2.0 + (i % 2) * 0.7);
        }
        for (int i = 0; i < 6; i++) {
            double[] c = Assemblage.place(i, 6, 62, 0.5);
            a.rocher(GLACE, c[0], c[1], SOL + 5 - (i % 3) * 8, 2.4 + (i % 3) * 0.6);
        }
        return a.fin(CarteSkyWars.GLACES, SOL, 1000, CENTRE + 1, RAYON_DEPARTS);
    }

    // ════════════════════════════════════════════════════════════
    //  Une île de départ : igloo, sapins
    // ════════════════════════════════════════════════════════════

    static void depart(Assemblage a, int n, int cx, int cz) {
        Maquette m = a.m;
        Rep r = a.repere(cx, SOL, cz);
        int[] c = r.monde(0, 0, -2);
        Socle.ile(m, a.b, GLACE, c[0] + 0.5, c[2] + 0.5, 8.0, 1.5, SOL, 4.6, 2.4, 18, 1.7);
        a.depart(n, r);
        igloo(a, r, n);
        // deux sapins à gauche, un petit à droite derrière
        r.fonder(-5, -1, -5, -1, 1, 0, "snow_block", 3);
        int[] t = r.monde(-5, 0, -1);
        m.poser(t[0], t[1], t[2], "snow_block");
        a.sapin(t[0], t[1], t[2], 6, true);
        r.fonder(5, -4, 5, -4, 1, 0, "snow_block", 3);
        int[] t2 = r.monde(5, 0, -4);
        m.poser(t2[0], t2[1], t2[2], "snow_block");
        a.sapin(t2[0], t2[1], t2[2], 4, true);
        // deux coffres dehors, et un bonhomme de neige
        r.poser(-3, 0, 2, "packed_ice");
        r.poser(-3, 1, 2, null);
        a.coffre(r, -3, 1, 2, 1, Butin.Sorte.ILE, n);
        r.poser(5, 0, 0, "packed_ice");
        r.remplir(5, 1, 0, 5, 3, 0, null);
        a.coffre(r, 5, 1, 0, 3, Butin.Sorte.ILE, n);
        r.poser(5, 0, 2, "snow_block");
        r.poser(5, 1, 2, "snow_block");
        r.poser(5, 2, 2, "snow_block");
        r.poser(5, 3, 2, "carved_pumpkin[facing={avant}]");
        // la place des cages : de la glace bleue polie, rien au-dessus
        for (int u = -1; u <= 4; u++) {
            for (int v = -1; v <= 1; v++) {
                r.poser(u, 0, v, (u + v) % 2 == 0 ? "packed_ice" : "blue_ice");
                r.remplir(u, 1, v, u, 1 + PlanSkyWars.HAUTEUR_CAGE, v, null);
            }
        }
    }

    /** L'igloo, à l'arrière de l'île : un dôme de neige, une entrée en tunnel vers le centre, un coffre au fond. */
    static void igloo(Assemblage a, Rep r, int n) {
        int cv = -7;
        double rx = 3.6;
        double ry = 3.4;
        r.fonder(-4, cv - 4, 4, cv + 4, 1, 5, "snow_block", 6);
        for (int u = -4; u <= 4; u++) {
            for (int v = -4; v <= 4; v++) {
                double d = Math.hypot(u, v);
                if (d <= rx + 0.3) {
                    r.poser(u, 0, cv + v, "snow_block");
                }
                for (int y = 1; y <= 4; y++) {
                    double e = (u * u) / (rx * rx) + (v * v) / (rx * rx) + (y * y) / (ry * ry);
                    if (e <= 1.0 && e > 0.7) {
                        r.poser(u, y, cv + v, "snow_block");
                    } else if (e <= 0.7) {
                        r.poser(u, y, cv + v, null);
                    }
                }
            }
        }
        // l'entrée en tunnel, vers l'avant (le centre)
        for (int v = cv + 3; v <= cv + 5; v++) {
            r.poser(-1, 1, v, "snow_block");
            r.poser(1, 1, v, "snow_block");
            r.poser(-1, 2, v, "snow_block");
            r.poser(1, 2, v, "snow_block");
            r.poser(0, 3, v, "snow_block");
            r.poser(0, 1, v, null);
            r.poser(0, 2, v, null);
            r.poser(0, 0, v, "packed_ice");
        }
        // fenêtres de glace, lumière douce dedans
        r.poser(-3, 2, cv, "light_blue_stained_glass");
        r.poser(3, 2, cv, "light_blue_stained_glass");
        r.poser(0, 3, cv, Etats.lanterne("lantern", true));
        r.poser(0, 4, cv, "snow_block");
        r.remplir(-1, 1, cv - 1, 1, 1, cv + 1, "light_blue_carpet");
        a.coffre(r, 0, 1, cv - 2, 0, Butin.Sorte.ILE, n);
        r.poser(-1, 1, cv - 2, Etats.tourne("barrel", "up"));
        r.poser(1, 1, cv - 2, "spruce_planks");
        r.poser(1, 2, cv - 2, Etats.lanterne("lantern", false));
        // un sentier de glace jusqu'aux cages
        for (int v = cv + 6; v <= -2; v++) {
            r.poser(0, 0, v, "packed_ice");
            r.poser(0, 1, v, null);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les îles de pics de glace
    // ════════════════════════════════════════════════════════════

    static void pics(Assemblage a, int cx, int cz, int sol) {
        Maquette m = a.m;
        Bruit b = a.b;
        Socle.ile(m, b, GLACE, cx + 0.5, cz + 0.5, 6.4, 1.3, sol, 3.6, 1.4, 15, 1.6);
        Rep r = a.repere(cx, sol, cz);
        for (int u = -3; u <= 3; u++) {
            for (int v = -3; v <= 3; v++) {
                if (u * u + v * v <= 10) {
                    r.poser(u, 0, v, b.hasard(cx + u, sol, cz + v) < 0.4 ? "packed_ice" : "snow_block");
                    r.remplir(u, 1, v, u, 6, v, null);
                }
            }
        }
        // trois pics de glace, derrière et sur les côtés
        pic(r, 0, -3, 9);
        pic(r, -3, -1, 6);
        pic(r, 3, -2, 5);
        a.coffre(r, -2, 1, 1, 1, Butin.Sorte.MILIEU, -1);
        a.coffre(r, 2, 1, 1, 3, Butin.Sorte.MILIEU, -1);
        r.poser(-1, 1, 1, null);
        r.poser(1, 1, 1, null);
    }

    /** Un pic de glace compacte (une croix qui s'affine), pointe en glace bleue. */
    static void pic(Rep r, int u, int v, int h) {
        for (int y = 1; y <= h; y++) {
            r.poser(u, y, v, y == h ? "blue_ice" : "packed_ice");
            if (y <= h / 2) {
                r.poser(u + 1, y, v, "packed_ice");
                r.poser(u - 1, y, v, "packed_ice");
                r.poser(u, y, v + 1, "packed_ice");
                r.poser(u, y, v - 1, "packed_ice");
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le centre : le château de glace
    // ════════════════════════════════════════════════════════════

    static void centre(Assemblage a) {
        Maquette m = a.m;
        Bruit b = a.b;
        int sol = SOL + 3;
        Socle.ile(m, b, GLACE, 0.5, 0.5, CENTRE, 1.6, sol, 10, 0, 24, 1.6);
        // la cour de neige tassée et de glace
        for (int x = -10; x <= 10; x++) {
            for (int z = -10; z <= 10; z++) {
                double d = Math.hypot(x, z);
                if (d <= 9.5) {
                    m.poser(x, sol, z, (Math.floorMod(x, 3) == 0 || Math.floorMod(z, 3) == 0) && d < 6
                            ? "blue_ice" : "packed_ice");
                }
            }
        }
        // le donjon : 9 × 9 de glace bleue et compacte, deux étages, entrée de chaque côté
        int h = 9;
        for (int y = sol + 1; y <= sol + h; y++) {
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) {
                    boolean bord = Math.abs(x) == 4 || Math.abs(z) == 4;
                    if (!bord) {
                        m.poser(x, y, z, y == sol + 5 ? "packed_ice" : null);
                        continue;
                    }
                    boolean coin = Math.abs(x) == 4 && Math.abs(z) == 4;
                    m.poser(x, y, z, coin ? "blue_ice" : (y - sol) % 4 == 0 ? "blue_ice" : "packed_ice");
                }
            }
        }
        for (int[] d : new int[][]{{0, -4}, {0, 4}, {-4, 0}, {4, 0}}) {
            m.poser(d[0], sol + 1, d[1], null);
            m.poser(d[0], sol + 2, d[1], null);
            m.poser(d[0], sol + 3, d[1], Etats.escalier("prismarine_brick_stairs",
                    Socle.face(-d[0], -d[1]), true));
            m.poser(d[0], sol + 7, d[1], "light_blue_stained_glass");
            int lx = d[0] == 0 ? 2 : d[0];
            int lz = d[1] == 0 ? 2 : d[1];
            m.poser(lx, sol + 7, lz, "light_blue_stained_glass");
            m.poser(-lx, sol + 7, -lz, "light_blue_stained_glass");
        }
        // un escalier de glace dans un coin pour monter à l'étage puis sur le toit
        for (int k = 0; k < 4; k++) {
            m.poser(-3 + k, sol + 1 + k, 3, Etats.escalier("prismarine_brick_stairs", "east", false));
            m.poser(-3 + k, sol + 1 + k, 2, null);
        }
        m.poser(0, sol + 5, 3, null);
        m.poser(1, sol + 5, 3, null);
        for (int y = sol + 6; y <= sol + h; y++) {
            m.poser(3, y, -3, "ladder[facing=north,waterlogged=false]");
        }
        m.poser(3, sol + 5, -3, "packed_ice");
        // créneaux du toit
        a.p.boite(-3, sol + h, -3, 3, sol + h, 3, "packed_ice");
        m.poser(3, sol + h, -3, "ladder[facing=north,waterlogged=false]");
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                if ((Math.abs(x) == 4 || Math.abs(z) == 4) && Math.floorMod(x + z, 2) == 0) {
                    m.poser(x, sol + h + 1, z, "blue_ice");
                }
            }
        }
        // quatre tours pointues aux coins
        for (int[] c : new int[][]{{-7, -7}, {7, -7}, {-7, 7}, {7, 7}}) {
            a.p.cylindre(c[0], c[1], sol + 1, sol + 7, 1.8, "packed_ice");
            a.p.cylindre(c[0], c[1], sol + 4, sol + 4, 1.0, "blue_ice");
            for (int k = 0; k < 5; k++) {
                a.p.disque(c[0], c[1], sol + 8 + k, Math.max(0.3, 2.2 - k * 0.5), "blue_ice");
            }
            m.poser(c[0], sol + 13, c[1], "light_blue_stained_glass");
            m.poser(c[0], sol + 14, c[1], "end_rod[facing=up]");
        }
        // un sapin décoré dans la cour, et des lanternes
        for (int[] c : new int[][]{{-7, 0}, {7, 0}, {0, -7}, {0, 7}}) {
            m.poser(c[0], sol + 1, c[1], "snow_block");
            m.poser(c[0], sol + 2, c[1], Etats.lanterne("soul_lantern", false));
        }
        // les coffres : deux en bas dans le donjon, un à l'étage, quatre dans la cour près des tours
        a.coffre(-2, sol + 1, -2, "south", Butin.Sorte.CENTRE, -1);
        a.coffre(2, sol + 1, 2, "north", Butin.Sorte.CENTRE, -1);
        a.coffre(-2, sol + 6, -2, "south", Butin.Sorte.CENTRE, -1);
        for (int[] c : new int[][]{{-5, -5}, {5, -5}, {-5, 5}, {5, 5}}) {
            a.coffre(c[0], sol + 1, c[1], Socle.face(-c[0], 0), Butin.Sorte.CENTRE, -1);
        }
        m.poser(0, sol + 4, 0, Etats.lanterne("lantern", true));
        m.poser(0, sol + 8, 0, Etats.lanterne("lantern", true));
    }
}
