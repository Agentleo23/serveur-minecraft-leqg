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
            // de la neige partout où l'on marche (la glace fait glisser : seulement en petites mares enfoncées)
            return "snow_block";
        }

        @Override
        public String sousDessus(Bruit b, int x, int y, int z, int k) {
            return b.hasard(x, y, z) < 0.25 ? "packed_ice" : "snow_block";
        }

        @Override
        public String roche(Bruit b, int x, int y, int z, int k, int prof, double d) {
            // un dessous sombre (pierre, ardoise des abîmes, tuf) veiné de glace bleue : il tranche sur le ciel
            double r = b.hasard(x, y, z);
            if (b.lisse(x * 0.7 + y, z * 0.7 - y, 5.0) > 0.72) {
                return "blue_ice";
            }
            if (k >= prof - 2) {
                return r < 0.5 ? "deepslate[axis=y]" : r < 0.75 ? "cobbled_deepslate" : "blue_ice";
            }
            if (k >= 6 && r < 0.45) {
                return r < 0.25 ? "deepslate[axis=y]" : "cobbled_deepslate";
            }
            if (r < 0.2) {
                return "tuff";
            }
            if (r < 0.3) {
                return "andesite";
            }
            if (r < 0.36) {
                return "packed_ice";
            }
            return "stone";
        }

        @Override
        public void pendant(Maquette m, Bruit b, int x, int y, int z, double d) {
            double h = b.hasard(x, y, z);
            if (d > 1.5 && h < 0.12) {
                // des stalactites de glace bleue
                int n = 1 + (int) (b.hasard(z, y, x) * 4);
                for (int k = 0; k < n; k++) {
                    m.poserSiVide(x, y - k, z, k == 0 ? "packed_ice" : "blue_ice");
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
        // le crépuscule : un ciel bleu-violet sur lequel la neige se détache
        return a.fin(CarteSkyWars.GLACES, SOL, 12_750, CENTRE + 1, RAYON_DEPARTS);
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
        // deux sapins à gauche et derrière, à l'écart des cages
        r.fonder(-7, -1, -7, -1, 1, 0, "snow_block", 3);
        int[] t = r.monde(-7, 0, -1);
        m.poser(t[0], t[1], t[2], "snow_block");
        a.sapin(t[0], t[1], t[2], 5, true);
        r.fonder(6, -7, 6, -7, 1, 0, "snow_block", 3);
        int[] t2 = r.monde(6, 0, -7);
        m.poser(t2[0], t2[1], t2[2], "snow_block");
        a.sapin(t2[0], t2[1], t2[2], 4, true);
        // deux coffres dehors, sur un socle de diorite polie
        r.poser(-3, 0, 2, "polished_diorite");
        r.poser(-3, 1, 2, null);
        a.coffre(r, -3, 1, 2, 1, Butin.Sorte.ILE, n);
        r.poser(5, 0, 0, "polished_diorite");
        r.remplir(5, 1, 0, 5, 3, 0, null);
        a.coffre(r, 5, 1, 0, 3, Butin.Sorte.ILE, n);
        // le bonhomme de neige, à trois blocs des cages
        r.fonder(7, -3, 7, -3, 1, 0, "snow_block", 3);
        r.poser(7, 0, -3, "snow_block");
        r.poser(7, 1, -3, "snow_block");
        r.poser(7, 2, -3, "snow_block");
        r.poser(7, 3, -3, "carved_pumpkin[facing={avant}]");
        // un traîneau (dossier en escalier, siège en dalle, nez en trappe) et un tas de bûches
        r.fonder(-5, 0, -5, 2, 1, 0, "snow_block", 3);
        r.poser(-5, 1, 0, Etats.escalier("spruce_stairs", "{arriere}", false));
        r.poser(-5, 1, 1, Etats.dalle("spruce_slab", "bottom"));
        r.poser(-5, 1, 2, Etats.trappe("spruce_trapdoor", "{arriere}", false, true));
        r.fonder(-6, -6, -4, -6, 1, 0, "snow_block", 3);
        r.remplir(-6, 1, -6, -4, 1, -6, "spruce_log[axis={axeU}]");
        r.poser(-5, 2, -6, "spruce_log[axis={axeU}]");
        // une petite aiguille de glace près du tas de bûches
        r.fonder(-7, -4, -7, -4, 1, 0, "snow_block", 3);
        r.poser(-7, 1, -4, "packed_ice");
        r.poser(-7, 2, -4, "packed_ice");
        r.poser(-7, 3, -4, "blue_ice");
        // de la neige en couches (2 à 4) pour le relief, puis la place des cages
        for (int x = cx - 12; x <= cx + 12; x++) {
            for (int z = cz - 12; z <= cz + 12; z++) {
                int y = Socle.dessus(m, x, z, SOL, SOL + 4);
                if (y < SOL || !m.vide(x, y + 1, z) || !m.est(x, y, z, "snow_block")) {
                    continue;
                }
                double l = a.b.lisse(x * 1.4, z * 1.4, 3.0);
                if (l > 0.55) {
                    m.poser(x, y + 1, z, "snow[layers=" + (l > 0.8 ? 4 : l > 0.68 ? 3 : 2) + "]");
                }
            }
        }
        // deux petites mares de glace, enfoncées d'un bloc, loin du bord
        for (int[] mare : new int[][]{{-3, -3}, {3, -3}}) {
            for (int du = 0; du <= 1; du++) {
                for (int dv = 0; dv <= 1; dv++) {
                    if (du == 1 && dv == 0 && n % 2 == 0) {
                        continue; // pas un carré parfait
                    }
                    r.poser(mare[0] + du, 1, mare[1] + dv, null);
                    r.poser(mare[0] + du, 0, mare[1] + dv, null);
                    r.poser(mare[0] + du, -1, mare[1] + dv, "packed_ice");
                }
            }
        }
        a.degager(r);
        // la place des cages : neige tassée et diorite polie, rien au-dessus
        for (int u = -1; u <= 4; u++) {
            for (int v = -1; v <= 1; v++) {
                r.poser(u, 0, v, (u + v) % 2 == 0 ? "snow_block" : "polished_diorite");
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
            r.poser(0, 0, v, "polished_diorite");
        }
        // fenêtres de glace à la couleur de l'île, lumière douce dedans
        a.peindre(r, n, -3, 2, cv, "{c}_stained_glass", "light_blue");
        a.peindre(r, n, 3, 2, cv, "{c}_stained_glass", "light_blue");
        r.poser(0, 3, cv, Etats.lanterne("lantern", true));
        r.poser(0, 4, cv, "snow_block");
        for (int u = -1; u <= 1; u++) {
            for (int v = cv - 1; v <= cv + 1; v++) {
                a.peindre(r, n, u, 1, v, "{c}_carpet", "light_blue");
            }
        }
        // un fanion à la couleur de l'île sur le dôme, une lanterne d'âme sur l'entrée
        r.poser(0, 5, cv, "spruce_fence");
        r.poser(0, 6, cv, "spruce_fence");
        a.peindre(r, n, 1, 6, cv, "{c}_wool", "light_blue");
        a.peindre(r, n, 2, 6, cv, "{c}_wool", "light_blue");
        a.peindre(r, n, 1, 5, cv, "{c}_wool", "light_blue");
        r.poser(0, 4, cv + 5, Etats.lanterne("soul_lantern", false));
        a.coffre(r, 0, 1, cv - 2, 0, Butin.Sorte.ILE, n);
        r.poser(-1, 1, cv - 2, Etats.tourne("barrel", "up"));
        r.poser(1, 1, cv - 2, "spruce_planks");
        r.poser(1, 2, cv - 2, Etats.lanterne("lantern", false));
        // un sentier de diorite jusqu'aux cages
        for (int v = cv + 6; v <= -2; v++) {
            r.poser(0, 0, v, "polished_diorite");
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
                    r.poser(u, 0, v, b.hasard(cx + u, sol, cz + v) < 0.25 ? "calcite" : "snow_block");
                    r.remplir(u, 1, v, u, 6, v, null);
                }
            }
        }
        // trois pics de glace, derrière et sur les côtés, assez bas pour qu'on voie le château par-dessus
        pic(r, 0, -3, 6);
        pic(r, -3, -2, 4);
        pic(r, 3, -2, 4);
        r.poser(-3, 1, 2, "spruce_fence");
        r.poser(-3, 2, 2, Etats.lanterne("soul_lantern", false));
        a.coffre(r, -2, 1, 1, 1, Butin.Sorte.MILIEU, -1);
        a.coffre(r, 2, 1, 1, 3, Butin.Sorte.MILIEU, -1);
        r.poser(-1, 1, 1, null);
        r.poser(1, 1, 1, null);
    }

    /** Une statue de glace : socle de quartz ciselé, colonne de glace compacte, couronne de glace bleue. */
    static void statue(Maquette m, int x, int sol, int z) {
        m.poser(x, sol + 1, z, "chiseled_quartz_block");
        m.poser(x, sol + 2, z, "packed_ice");
        m.poser(x, sol + 3, z, "packed_ice");
        m.poser(x, sol + 4, z, "blue_ice");
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            m.poser(x + d[0], sol + 1, z + d[1], Etats.dalle("quartz_slab", "bottom"));
            m.poser(x + d[0], sol + 3, z + d[1], "blue_ice");
        }
        m.poser(x + 1, sol + 1, z + 1, Etats.lanterne("soul_lantern", false));
        m.poser(x - 1, sol + 1, z - 1, Etats.lanterne("soul_lantern", false));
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
        // la cour : des dalles de calcite et de diorite polie, de la neige sur les bords (rien qui fasse glisser)
        for (int x = -10; x <= 10; x++) {
            for (int z = -10; z <= 10; z++) {
                double d = Math.hypot(x, z);
                if (d <= 9.5) {
                    double h = b.hasard(x, sol + 3, z);
                    m.poser(x, sol, z, d > 8.2 && h < 0.6 ? "snow_block"
                            : (Math.floorMod(x, 3) == 0 || Math.floorMod(z, 3) == 0) && d < 6 ? "polished_diorite"
                            : h < 0.15 ? "snow_block" : "calcite");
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
                        m.poser(x, y, z, y == sol + 5 ? "polished_diorite" : null);
                        continue;
                    }
                    // des coins et des bordures de glace bleue autour de murs de glace compacte
                    boolean coin = Math.abs(x) == 4 && Math.abs(z) == 4;
                    boolean bande = y == sol + 1 || y == sol + 5 || y == sol + h;
                    m.poser(x, y, z, coin || bande ? "blue_ice" : "packed_ice");
                }
            }
        }
        for (int[] d : new int[][]{{0, -4}, {0, 4}, {-4, 0}, {4, 0}}) {
            m.poser(d[0], sol + 1, d[1], null);
            m.poser(d[0], sol + 2, d[1], null);
            // au-dessus de la porte, un linteau de quartz (plus le bloc vert qui ressemblait à une erreur)
            m.poser(d[0], sol + 3, d[1], Etats.escalier("quartz_stairs", Socle.face(-d[0], -d[1]), true));
            String vitre = "light_blue_stained_glass_pane[east=false,north=false,south=false,waterlogged=false,west=false]";
            m.poser(d[0], sol + 7, d[1], vitre);
            m.poser(d[0], sol + 8, d[1], vitre);
            int lx = d[0] == 0 ? 2 : d[0];
            int lz = d[1] == 0 ? 2 : d[1];
            for (int[] w : new int[][]{{lx, lz}, {-lx, -lz}}) {
                m.poser(w[0], sol + 7, w[1], vitre);
                m.poser(w[0], sol + 3, w[1], vitre);
            }
        }
        // un escalier de glace dans un coin pour monter à l'étage puis sur le toit
        for (int k = 0; k < 4; k++) {
            m.poser(-3 + k, sol + 1 + k, 3, Etats.escalier("quartz_stairs", "east", false));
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
        // quatre statues de glace dans la cour, sur un socle de quartz, une lanterne d'âme à leur pied
        for (int[] c : new int[][]{{-7, 0}, {7, 0}, {0, -7}, {0, 7}}) {
            statue(m, c[0], sol, c[1]);
        }
        // les coffres : un à l'étage du donjon, quatre dans la cour près des tours
        a.coffre(-2, sol + 6, -2, "south", Butin.Sorte.CENTRE, -1);
        // dedans : des lustres de lanternes d'âme, un tapis bleu, un trône de quartz face à la porte sud
        for (int[] c : new int[][]{{2, -2}, {-2, -2}, {2, 2}}) {
            m.poser(c[0], sol + 4, c[1], Etats.lanterne("soul_lantern", true));
        }
        for (int[] c : new int[][]{{2, 2}, {-2, 2}, {2, -1}}) {
            m.poser(c[0], sol + 8, c[1], Etats.lanterne("soul_lantern", true));
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = -2; z <= 1; z++) {
                m.poser(x, sol + 1, z, "light_blue_carpet");
            }
        }
        // le trône, dans le coin nord-ouest (les quatre portes restent libres)
        m.poser(-2, sol + 1, -3, Etats.escalier("quartz_stairs", "north", false));
        m.poser(-3, sol + 1, -3, "chiseled_quartz_block");
        m.poser(-1, sol + 1, -3, "chiseled_quartz_block");
        m.poser(-3, sol + 2, -3, Etats.lanterne("soul_lantern", false));
        m.poser(-1, sol + 2, -3, Etats.lanterne("soul_lantern", false));
        m.poser(-2, sol + 2, -3, "light_blue_wall_banner[facing=south]");
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                m.poser(x, sol + 6, z, "cyan_carpet");
            }
        }
        for (int[] c : new int[][]{{-5, -5}, {5, -5}, {-5, 5}, {5, 5}}) {
            a.coffre(c[0], sol + 1, c[1], Socle.face(-c[0], 0), Butin.Sorte.CENTRE, -1);
        }
        m.poser(0, sol + 4, 0, Etats.lanterne("lantern", true));
        m.poser(0, sol + 8, 0, Etats.lanterne("lantern", true));
    }
}
