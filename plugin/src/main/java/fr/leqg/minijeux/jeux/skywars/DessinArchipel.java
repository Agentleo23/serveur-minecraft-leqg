package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;

/**
 * « L'Archipel du QG », la grande carte (logique pure) : douze îles de prairie en cercle, chacune avec sa maisonnette
 * du QG (murs de bouleau, toit lilas en purpur, porte tournée vers le centre, un coffre dedans) et un petit chêne ;
 * six îles de ruines entre elles ; au centre, le petit QG fortifié : un rempart crénelé percé d'une porte vers chaque
 * île de ruines, une cour pavée et un donjon aux bannières bleu ciel et lilas. Midi, ciel bleu.
 */
final class DessinArchipel {

    static final int SOL = 64;
    static final int DEPARTS = 12;
    static final double RAYON_DEPARTS = 56;
    static final double RAYON_MILIEUX = 33;
    static final int CENTRE = 15;

    /** Prairie : herbe, terre, roche variée, racines et lianes lumineuses dessous. */
    static final Socle.Theme PRAIRIE = new Socle.Theme() {
        @Override
        public String dessus(Bruit b, int x, int y, int z, double d) {
            double h = b.hasard(x, y + 5, z);
            if (d < 1.2 && h < 0.15) {
                return "moss_block";
            }
            return "grass_block[snowy=false]";
        }

        /**
         * Sous l'herbe, une terre d'épaisseur variable (1 à 3 blocs, d'après un bruit lisse) qui se mêle à la roche :
         * pas une bande bien droite comme un gâteau à étages ; près du bord, de la mousse et de la pierre moussue.
         */
        @Override
        public String sousDessus(Bruit b, int x, int y, int z, int k) {
            double h = b.hasard(x, y, z);
            double epaisseur = 1 + b.lisse(x * 1.3 + 11, z * 1.3 - 7, 4.0) * 2.6; // 1 à 3,6 blocs
            if (k > epaisseur) {
                return h < 0.3 ? "mossy_cobblestone" : h < 0.45 ? "andesite" : "stone";
            }
            if (k >= 2 && h < 0.25) {
                return h < 0.12 ? "coarse_dirt" : "moss_block";
            }
            return h < 0.15 ? "rooted_dirt" : "dirt";
        }

        @Override
        public String roche(Bruit b, int x, int y, int z, int k, int prof, double d) {
            double r = b.hasard(x, y, z);
            if (d < 1.5 && k < 7 && b.lisse(x + y, z - y, 4.0) > 0.62) {
                return "moss_block";
            }
            if (k == 3 && b.lisse(x * 1.3 + 11, z * 1.3 - 7, 4.0) > 0.75 && r < 0.6) {
                return r < 0.3 ? "dirt" : "rooted_dirt"; // la terre qui descend un peu plus par endroits
            }
            if (k >= prof - 1 && r < 0.4) {
                return "tuff";
            }
            // de petites taches claires, mêlées d'andésite et de tuf (plus de grandes plaques blanches)
            if (b.lisse(x * 1.6 + y, z * 1.6 - y, 3.0) > 0.8) {
                return r < 0.35 ? "calcite" : r < 0.7 ? "andesite" : "tuff";
            }
            if (r < 0.18) {
                return "andesite";
            }
            if (r < 0.26) {
                return "cobblestone";
            }
            if (r < 0.30) {
                return "mossy_cobblestone";
            }
            return "stone";
        }

        @Override
        public void pendant(Maquette m, Bruit b, int x, int y, int z, double d) {
            double h = b.hasard(x, y, z);
            if (d > 2.5 && h < 0.05) {
                Ile.stalactite(m, x, y, z, 1 + (int) (b.hasard(z, y, x) * 3));
            } else if (d < 5 && d > 0.5 && h < 0.10) {
                Ile.liane(m, x, y, z, 2 + (int) (b.hasard(x, 3, z) * 4));
            } else if (d < 1.5 && h < 0.3) {
                m.poserSiVide(x, y, z, "hanging_roots[waterlogged=false]");
            }
        }
    };

    private DessinArchipel() {
    }

    static PlanSkyWars dessiner(long graine) {
        Assemblage a = new Assemblage(graine ^ 0x41524348L);
        Maquette m = a.m;
        // le centre : le petit QG fortifié
        centre(a);
        // les îles de ruines, entre deux îles de départ (chacune sert deux îles de départ, à la même distance)
        int milieux = DEPARTS / 2;
        for (int i = 0; i < milieux; i++) {
            double[] c = Assemblage.place(i, milieux, RAYON_MILIEUX, Math.PI / DEPARTS);
            ruine(a, (int) c[0], (int) c[1], SOL + (i % 2 == 0 ? 1 : -1));
        }
        // les îles de départ
        for (int i = 0; i < DEPARTS; i++) {
            double[] c = Assemblage.place(i, DEPARTS, RAYON_DEPARTS, 0);
            depart(a, i, (int) c[0], (int) c[1]);
        }
        // des rochers flottants de décor, plus bas, entre les cercles
        for (int i = 0; i < DEPARTS; i++) {
            double[] c = Assemblage.place(i, DEPARTS, 47, Math.PI / DEPARTS + 0.12);
            a.rocher(PRAIRIE, c[0], c[1], SOL - 14 - (i % 3) * 3, 2.2 + (i % 2));
        }
        for (int i = 0; i < 8; i++) {
            double[] c = Assemblage.place(i, 8, 74, 0.2);
            a.rocher(PRAIRIE, c[0], c[1], SOL + 6 - (i % 4) * 7, 2.5 + (i % 3) * 0.7);
        }
        return a.fin(CarteSkyWars.ARCHIPEL, SOL, 6000, CENTRE + 1, RAYON_DEPARTS);
    }

    // ════════════════════════════════════════════════════════════
    //  Une île de départ : maisonnette du QG, chêne, coffres
    // ════════════════════════════════════════════════════════════

    static void depart(Assemblage a, int n, int cx, int cz) {
        Maquette m = a.m;
        Rep r = a.repere(cx, SOL, cz);
        // l'île est un peu tirée vers l'arrière : la maisonnette tient dessus sans déborder
        int[] c = r.monde(0, 0, -3);
        Socle.ile(m, a.b, PRAIRIE, c[0] + 0.5, c[2] + 0.5, 8.6, 1.4, SOL, 5.0, 2.2, 18, 1.6);
        a.depart(n, r);
        maisonnette(a, r, n);
        // le chêne, sur le côté gauche, à l'écart des cages
        boolean cerisier = n % 3 == 1;
        r.fonder(-6, -2, -6, -2, 1, 0, "dirt", 3);
        r.poser(-6, 0, -2, "grass_block[snowy=false]");
        int[] t = r.monde(-6, 0, -2);
        if (cerisier) {
            a.chene(t[0], t[1], t[2], 4, "cherry", "cherry_leaves");
        } else {
            a.chene(t[0], t[1], t[2], 4, "oak", "oak_leaves");
        }
        // deux coffres dehors : sous le chêne et à droite, près d'un lampadaire et d'une meule de foin
        r.poser(-3, 0, 1, "grass_block[snowy=false]");
        r.poser(-3, 1, 1, null);
        a.coffre(r, -3, 1, 1, 1, Butin.Sorte.ILE, n);
        r.poser(6, 0, 0, "grass_block[snowy=false]");
        r.remplir(5, 1, 0, 6, 3, 0, null);
        r.poser(5, 0, 0, "grass_block[snowy=false]");
        a.coffre(r, 6, 1, 0, 3, Butin.Sorte.ILE, n);
        r.fonder(7, -3, 7, -3, 1, 0, "dirt", 3);
        r.poser(7, 0, -3, "grass_block[snowy=false]");
        r.poser(7, 1, -3, Etats.axe("hay_block", 'y'));
        r.fonder(7, 1, 7, 1, 1, 0, "dirt", 3);
        r.poser(7, 0, 1, "grass_block[snowy=false]");
        int[] l = r.monde(7, 0, 1);
        a.lampadaire(l[0], l[1], l[2], 2, "birch");
        // des fleurs partout où c'est libre (pas sur le plateau des cages)
        a.fleurir(cx - 13, cz - 13, cx + 13, cz + 13, SOL, SOL + 4, 0.09, 0.22);
        // rien de haut autour des cages ni dans le couloir vers le centre
        a.degager(r);
        // le dessous des cages reste dégagé
        for (int u = -1; u <= 4; u++) {
            for (int v = -1; v <= 1; v++) {
                r.remplir(u, 1, v, u, 2 + PlanSkyWars.HAUTEUR_CAGE, v, null);
            }
        }
    }

    /** La maisonnette du QG, à l'arrière de l'île, sa porte tournée vers le centre ; un coffre au fond. */
    static void maisonnette(Assemblage a, Rep r, int n) {
        int v1 = -8;
        int v2 = -4;
        r.fonder(-3, v1 - 1, 3, v2 + 1, 1, 8, "stone_bricks", 6);
        // plancher
        r.remplir(-2, 0, v1, 2, 0, v2, "spruce_planks");
        r.remplir(-3, 0, v1 - 1, 3, 0, v1 - 1, "cobblestone");
        r.remplir(-3, 0, v2 + 1, 3, 0, v2 + 1, "cobblestone");
        r.remplir(-3, 0, v1, -3, 0, v2, "cobblestone");
        r.remplir(3, 0, v1, 3, 0, v2, "cobblestone");
        // murs : coins en bouleau écorcé, murs en bouleau, fenêtres
        for (int y = 1; y <= 3; y++) {
            for (int u = -2; u <= 2; u++) {
                for (int v = v1; v <= v2; v++) {
                    boolean bordU = u == -2 || u == 2;
                    boolean bordV = v == v1 || v == v2;
                    if (!bordU && !bordV) {
                        r.poser(u, y, v, null);
                        continue;
                    }
                    String e = bordU && bordV ? "stripped_birch_log[axis=y]" : "birch_planks";
                    r.poser(u, y, v, e);
                }
            }
        }
        // fenêtres sur les côtés, au fond
        r.poser(-2, 2, -6, "light_blue_stained_glass_pane");
        r.poser(2, 2, -6, "light_blue_stained_glass_pane");
        r.poser(0, 2, v1, "light_blue_stained_glass_pane");
        // porte vers le centre
        r.poser(0, 1, v2, Etats.porte("birch_door", "{avant}", false, false, false));
        r.poser(0, 2, v2, Etats.porte("birch_door", "{avant}", true, false, false));
        // toit lilas à deux pentes, faîte le long de v
        for (int k = 0; k <= 3; k++) {
            int y = 4 + k;
            int u = 3 - k;
            for (int v = v1 - 1; v <= v2 + 1; v++) {
                if (k < 3) {
                    r.poser(-u, y, v, Etats.escalier("purpur_stairs", "{droite}", false));
                    r.poser(u, y, v, Etats.escalier("purpur_stairs", "{gauche}", false));
                } else {
                    r.poser(0, y, v, Etats.dalle("purpur_slab", "bottom"));
                }
            }
            // pignons en planches ; la rangée du bas à la couleur de l'île (on parle de « l'île des Rouges »)
            for (int w = -u + 1; w <= u - 1; w++) {
                if (k == 0) {
                    a.peindre(r, n, w, y, v1, "{c}_wool", "light_blue");
                    a.peindre(r, n, w, y, v2, "{c}_wool", "light_blue");
                } else if (k < 3) {
                    r.poser(w, y, v1, "birch_planks");
                    r.poser(w, y, v2, "birch_planks");
                }
            }
        }
        // une lucarne ronde bleu ciel au pignon avant, une bannière lilas
        a.peindre(r, n, 0, 5, v2, "{c}_stained_glass", "light_blue");
        a.peindre(r, n, -1, 2, v2 + 1, Etats.banniereMurale("{c}", "{avant}"), "light_blue");
        a.peindre(r, n, 1, 2, v2 + 1, Etats.banniereMurale("{c}", "{avant}"), "magenta");
        // dedans : lanterne, coffre au fond, établi décoratif, tapis
        r.poser(0, 3, -6, Etats.lanterne("lantern", true));
        a.coffre(r, 0, 1, v1 + 1, 0, Butin.Sorte.ILE, n);
        r.poser(-1, 1, v1 + 1, Etats.tourne("barrel", "up"));
        r.poser(1, 1, v1 + 1, "flower_pot");
        r.poser(1, 2, v1 + 1, null);
        for (int u = -1; u <= 1; u++) {
            for (int v = -6; v <= v2 - 1; v++) {
                a.peindre(r, n, u, 1, v, "{c}_carpet", "light_blue");
            }
        }
        // un chemin de gravier jusqu'au milieu de l'île
        for (int v = v2 + 1; v <= -1; v++) {
            r.poser(0, 0, v, "dirt_path");
            r.poser(0, 1, v, null);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les îles de ruines (entre les îles de départ)
    // ════════════════════════════════════════════════════════════

    static void ruine(Assemblage a, int cx, int cz, int sol) {
        Maquette m = a.m;
        Bruit b = a.b;
        Socle.ile(m, b, PRAIRIE, cx + 0.5, cz + 0.5, 6.4, 1.3, sol, 3.4, 2.6, 14, 1.6);
        Rep r = a.repere(cx, sol, cz);
        // un cercle de piliers brisés autour d'un vieux dallage que l'herbe et la mousse reprennent
        for (int u = -3; u <= 3; u++) {
            for (int v = -3; v <= 3; v++) {
                if (u * u + v * v <= 10) {
                    double h = b.hasard(cx + u, sol, cz + v);
                    boolean dalle = u * u + v * v <= 4 || h < 0.45;
                    r.poser(u, 0, v, !dalle ? (h < 0.7 ? "grass_block[snowy=false]" : "moss_block")
                            : b.hasard(cx + v, sol + 1, cz + u) < 0.35 ? "mossy_stone_bricks"
                            : b.hasard(cx + v, sol, cz + u) < 0.2 ? "cracked_stone_bricks" : "stone_bricks");
                    r.remplir(u, 1, v, u, 4, v, null);
                }
            }
        }
        int[][] piliers = {{-3, -2}, {3, -2}, {-3, 2}, {3, 2}, {0, -4}};
        for (int i = 0; i < piliers.length; i++) {
            int[] q = piliers[i];
            int h = 2 + (int) (b.hasard(cx + i, sol, cz) * 3);
            for (int y = 1; y <= h; y++) {
                r.poser(q[0], y, q[1], y == h ? "chiseled_stone_bricks" : (y % 2 == 0 ? "mossy_stone_bricks" : "stone_bricks"));
            }
            if (h >= 3) {
                r.poserSiVide(q[0], h + 1, q[1], Etats.dalle("mossy_stone_brick_slab", "bottom"));
            }
            r.poserSiVide(q[0], 0, q[1] + (q[1] > 0 ? 1 : -1), "moss_block");
        }
        // une arche à l'arrière
        r.remplir(-2, 1, -4, -2, 3, -4, "stone_bricks");
        r.remplir(2, 1, -4, 2, 3, -4, "stone_bricks");
        r.poser(-1, 4, -4, Etats.escalier("stone_brick_stairs", "{droite}", true));
        r.poser(1, 4, -4, Etats.escalier("stone_brick_stairs", "{gauche}", true));
        r.poser(0, 4, -4, "chiseled_stone_bricks");
        r.poser(-2, 4, -4, "mossy_stone_bricks");
        r.poser(2, 4, -4, Etats.dalle("stone_brick_slab", "bottom"));
        r.poser(0, 3, -4, Etats.lanterne("lantern", true));
        r.poser(0, 4, -3, null);
        // deux coffres, de part et d'autre
        a.coffre(r, -2, 1, 0, 1, Butin.Sorte.MILIEU, -1);
        a.coffre(r, 2, 1, 0, 3, Butin.Sorte.MILIEU, -1);
        // du lierre et des fleurs
        for (int[] q : piliers) {
            for (int y = 1; y <= 4; y++) {
                if (b.hasard(q[0] * 7 + cx, y, q[1] + cz) < 0.35) {
                    int[] w = r.monde(q[0] + (q[0] > 0 ? 1 : -1), y, q[1]);
                    if (m.vide(w[0], w[1], w[2])) {
                        String face = q[0] > 0 ? r.cardinal(3) : r.cardinal(1);
                        m.poser(w[0], w[1], w[2], "vine[" + vigne(face) + "]");
                    }
                }
            }
        }
        // un azalée en fleur et un buisson de mousse, à l'arrière
        r.poserSiVide(-3, 1, -3, "flowering_azalea");
        r.poserSiVide(3, 1, -3, "azalea");
        r.poserSiVide(3, 1, 3, "moss_carpet");
        a.fleurir(cx - 9, cz - 9, cx + 9, cz + 9, sol, sol + 5, 0.10, 0.25);
        // l'avant (vers le centre) et les côtés restent praticables : rien au ras du sol devant les coffres
        r.poser(-1, 1, 0, null);
        r.poser(1, 1, 0, null);
    }

    /** L'état d'une liane accrochée au bloc qui est du côté {@code face}. */
    static String vigne(String face) {
        return "east=" + face.equals("east") + ",north=" + face.equals("north") + ",south=" + face.equals("south")
                + ",up=false,west=" + face.equals("west");
    }

    // ════════════════════════════════════════════════════════════
    //  Le centre : le petit QG fortifié
    // ════════════════════════════════════════════════════════════

    static void centre(Assemblage a) {
        Maquette m = a.m;
        Bruit b = a.b;
        int sol = SOL + 3;
        Socle.ile(m, b, PRAIRIE, 0.5, 0.5, CENTRE, 1.8, sol, 12, 0, 26, 1.5);
        // la cour pavée
        for (int x = -11; x <= 11; x++) {
            for (int z = -11; z <= 11; z++) {
                double d = Math.hypot(x, z);
                if (d <= 10.5) {
                    double h = b.hasard(x, sol, z);
                    m.poser(x, sol, z, d < 4.5 ? "polished_andesite" : h < 0.2 ? "mossy_cobblestone"
                            : h < 0.55 ? "cobblestone" : h < 0.8 ? "stone_bricks" : "gravel");
                }
            }
        }
        // le rempart : un anneau de 2 blocs de haut, créneaux au-dessus, une porte vers chaque île de ruines
        int milieux = DEPARTS / 2;
        double[] portes = new double[milieux];
        for (int i = 0; i < milieux; i++) {
            portes[i] = Assemblage.place(i, milieux, 1, Math.PI / DEPARTS)[2];
        }
        for (int x = -13; x <= 13; x++) {
            for (int z = -13; z <= 13; z++) {
                double d = Math.hypot(x, z);
                if (d < 10.5 || d >= 12.0) {
                    continue;
                }
                double ang = Math.atan2(z, x);
                boolean porte = false;
                for (double p : portes) {
                    double diff = Math.abs(Math.atan2(Math.sin(ang - p), Math.cos(ang - p)));
                    if (diff * 11 < 2.2) {
                        porte = true;
                    }
                }
                m.poser(x, sol, z, "stone_bricks");
                if (porte) {
                    continue;
                }
                m.poser(x, sol + 1, z, b.hasard(x, 1, z) < 0.25 ? "mossy_stone_bricks" : "stone_bricks");
                m.poser(x, sol + 2, z, b.hasard(x, 2, z) < 0.2 ? "cracked_stone_bricks" : "stone_bricks");
                if (Math.floorMod(x + z, 2) == 0) {
                    m.poser(x, sol + 3, z, "stone_brick_wall");
                }
            }
        }
        // des tours rondes au milieu de chaque pan de rempart (entre deux portes)
        for (int i = 0; i < milieux; i++) {
            double ang = portes[i] + Math.PI / milieux;
            int tx = (int) Math.round(Math.cos(ang) * 11.5);
            int tz = (int) Math.round(Math.sin(ang) * 11.5);
            a.p.cylindre(tx, tz, sol + 1, sol + 5, 1.6, "stone_bricks");
            a.p.cylindre(tx, tz, sol + 6, sol + 6, 2.2, "stone_brick_slab[type=bottom,waterlogged=false]");
            m.poser(tx, sol + 6, tz, "chiseled_stone_bricks");
            m.poser(tx, sol + 7, tz, Etats.lanterne("lantern", false));
            m.poser(tx, sol + 4, tz, "sea_lantern");
        }
        // le donjon du QG : 7 × 7, trois étages, créneaux, bannières, porte de chaque côté
        int h = 11;
        for (int y = sol + 1; y <= sol + h; y++) {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    boolean bord = Math.abs(x) == 3 || Math.abs(z) == 3;
                    boolean coin = Math.abs(x) == 3 && Math.abs(z) == 3;
                    if (!bord) {
                        m.poser(x, y, z, (y - sol) % 5 == 0 && y < sol + h ? "spruce_planks" : null);
                        continue;
                    }
                    String e = coin ? "polished_andesite" : (y - sol) % 5 == 0 ? "chiseled_stone_bricks"
                            : b.hasard(x, y, z) < 0.15 ? "mossy_stone_bricks" : "stone_bricks";
                    m.poser(x, y, z, e);
                }
            }
        }
        // portes et fenêtres
        for (int[] d : new int[][]{{0, -3}, {0, 3}, {-3, 0}, {3, 0}}) {
            m.poser(d[0], sol + 1, d[1], null);
            m.poser(d[0], sol + 2, d[1], null);
            m.poser(d[0], sol + 3, d[1], Etats.escalier("stone_brick_stairs", Socle.face(-d[0], -d[1]), true));
            m.poser(d[0], sol + 7, d[1], "light_blue_stained_glass");
            m.poser(d[0], sol + 8, d[1], "light_blue_stained_glass");
        }
        // une échelle jusqu'au sommet et une trappe dans chaque plancher
        for (int y = sol + 1; y <= sol + h; y++) {
            m.poser(-2, y, -2, "ladder[facing=south,waterlogged=false]");
        }
        m.poser(-2, sol + 5, -2, "ladder[facing=south,waterlogged=false]");
        m.poser(-2, sol + 10, -2, "ladder[facing=south,waterlogged=false]");
        // créneaux et toit
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                boolean bord = Math.abs(x) == 4 || Math.abs(z) == 4;
                if (bord) {
                    m.poser(x, sol + h, z, "stone_bricks");
                    if (Math.floorMod(x + z, 2) == 0) {
                        m.poser(x, sol + h + 1, z, "stone_brick_wall");
                    }
                }
            }
        }
        a.p.boite(-3, sol + h, -3, 3, sol + h, 3, "stone_bricks");
        m.poser(-2, sol + h, -2, "ladder[facing=south,waterlogged=false]");
        // le mât et ses bannières bleu ciel et lilas
        for (int y = sol + h + 1; y <= sol + h + 6; y++) {
            m.poser(0, y, 0, "stripped_birch_log[axis=y]");
        }
        m.poser(0, sol + h + 7, 0, "lightning_rod[facing=up,powered=false,waterlogged=false]");
        // un vrai drapeau du QG en haut du mât : bleu ciel et lilas, en bandes
        for (int x = 1; x <= 4; x++) {
            for (int y = sol + h + 4; y <= sol + h + 6; y++) {
                boolean bord = x == 4 && y != sol + h + 5; // le bout flotte un peu
                if (bord) {
                    continue;
                }
                m.poser(x, y, 0, y == sol + h + 5 ? "white_wool" : (x % 2 == 0 ? "magenta_wool" : "light_blue_wool"));
            }
        }
        for (int[] c : new int[][]{{3, 3}, {-3, 3}, {3, -3}, {-3, -3}}) {
            m.poser(c[0] + Integer.signum(c[0]), sol + h + 1, c[1] + Integer.signum(c[1]), Etats.lanterne("lantern", false));
        }
        // lumière dedans : des lanternes sous chaque plancher, aux quatre coins
        for (int[] c : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            m.poser(c[0], sol + 4, c[1], Etats.lanterne("lantern", true));
            m.poser(c[0], sol + 9, c[1], Etats.lanterne("lantern", true));
        }
        // les bannières du QG sur les murs de la salle du bas, un tapis bleu ciel, un tapis lilas à l'étage
        for (int s2 : new int[]{-1, 1}) {
            m.poser(2, sol + 3, s2, "light_blue_wall_banner[facing=west]");
            m.poser(-2, sol + 3, s2, "magenta_wall_banner[facing=east]");
            m.poser(s2, sol + 3, 2, "magenta_wall_banner[facing=north]");
            m.poser(s2, sol + 3, -2, "light_blue_wall_banner[facing=south]");
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                m.poser(x, sol + 1, z, x == 0 && z == 0 ? "magenta_carpet" : "light_blue_carpet");
                if (!(x == -1 && z == -1)) {
                    m.poser(x, sol + 6, z, "magenta_carpet");
                }
            }
        }
        // les coffres : un en hauteur dans le donjon (au premier étage), quatre dans la cour
        a.coffre(2, sol + 6, 2, "west", Butin.Sorte.CENTRE, -1);
        for (int i = 0; i < 4; i++) {
            double ang = Math.PI / 4 + i * Math.PI / 2;
            int x = (int) Math.round(Math.cos(ang) * 7);
            int z = (int) Math.round(Math.sin(ang) * 7);
            a.coffre(x, sol + 1, z, Socle.face(-x, -z), Butin.Sorte.CENTRE, -1);
            int lx = (int) Math.round(Math.cos(ang + 0.25) * 7.5);
            int lz = (int) Math.round(Math.sin(ang + 0.25) * 7.5);
            a.lampadaire(lx, sol, lz, 2, "dark_oak");
        }
        // des massifs de fleurs bleues et lilas au pied du donjon
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                double d = Math.max(Math.abs(x), Math.abs(z));
                if (d == 4 && Math.abs(x) != Math.abs(z) && Math.abs(x) != 0 && Math.abs(z) != 0
                        && Math.abs(x) != 1 && Math.abs(z) != 1) {
                    m.poser(x, sol, z, "grass_block[snowy=false]");
                    m.poser(x, sol + 1, z, b.hasard(x, 9, z) < 0.5 ? "cornflower" : "allium");
                }
            }
        }
    }
}
