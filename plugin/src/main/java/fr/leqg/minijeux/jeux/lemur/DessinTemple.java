package fr.leqg.minijeux.jeux.lemur;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Nuage;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.List;

/**
 * « Le Temple dans les nuages » du Mur (logique pure, testée), au petit matin : un plateau de quartz posé sur la pointe
 * d'un temple renversé, au-dessus d'une mer de nuages (on tombe dans les nuages). Les murs sortent de quatre portes
 * à colonnes (du soleil, du ciel, de l'aube, de la mer), chacune sur son îlot ; aux quatre coins, des îles flottantes :
 * un petit temple rond, un jardin de cerisiers, des ruines, un clocher.
 */
final class DessinTemple {

    /** Le fond des nuages (bien plus bas que le plateau : de là-haut, des nuages, pas un sol). */
    static final int NUAGES = Plateau.SOL - 44;
    /** Le décor s'étend jusque-là. */
    static final int LOIN = 110;
    /** Les couleurs des portes, dans l'ordre des sens (nord, est, sud, ouest). */
    static final String[] PORTES = {"yellow", "light_blue", "pink", "blue"};

    private DessinTemple() {
    }

    static Arene dessiner(int joueurs, long graine) {
        int h = Plateau.demiCote(joueurs);
        Bruit b = new Bruit(graine ^ 0x54454D50L);
        Maquette m = new Maquette();
        Pinceau p = new Pinceau(m);
        merDeNuages(m, b);
        int d = h + 34;
        ile(m, p, b, -d, -d);
        templeRond(m, p, -d, Plateau.SOL + 2, -d);
        ile(m, p, b, d, -d);
        jardin(m, b, d, Plateau.SOL + 2, -d);
        ile(m, p, b, d, d);
        ruines(m, p, b, d, Plateau.SOL + 2, d);
        ile(m, p, b, -d, d);
        clocher(m, p, -d, Plateau.SOL + 2, d);
        petitesIles(m, b, h);
        Plateau.degager(m, h, LOIN);
        piedestal(m, p, h);
        dalles(m, h);
        for (Sens s : Sens.values()) {
            porte(m, p, h, s);
        }
        m.relier();
        PlanArene.Point spect = new PlanArene.Point(h + 11.5, Plateau.SOL + 11, h + 11.5, 135f, 30f);
        return new Arene(CarteLeMur.TEMPLE, m, h, Plateau.apparitions(h, joueurs), spect, LOIN + 2, 23400,
                List.of(), null);
    }

    // ════════════════════════════════════════════════════════════
    //  Les nuages
    // ════════════════════════════════════════════════════════════

    /**
     * Des nuages blancs séparés, à des hauteurs un peu différentes, avec du ciel entre eux : chacun est un petit amas
     * de trois ou quatre boules, et deux amas ne se touchent jamais.
     */
    private static void merDeNuages(Maquette m, Bruit b) {
        List<double[]> centres = new ArrayList<>();
        for (int i = 0; i < 400 && centres.size() < 34; i++) {
            double a = b.hasard(i, 1, 3) * Math.PI * 2;
            double r = 10 + b.hasard(i, 2, 5) * (LOIN - 20);
            double cx = Math.cos(a) * r;
            double cz = Math.sin(a) * r;
            double taille = 6 + b.hasard(i, 3, 7) * 6;
            boolean libre = true;
            for (double[] c : centres) {
                if (Math.hypot(c[0] - cx, c[1] - cz) < c[2] + taille + 8) {
                    libre = false;
                    break;
                }
            }
            if (!libre) {
                continue;
            }
            centres.add(new double[]{cx, cz, taille});
            int base = NUAGES + (int) Math.round((b.hasard(i, 4, 9) - 0.5) * 10);
            Nuage n = new Nuage();
            int boules = 3 + (int) (b.hasard(i, 5, 1) * 2);
            for (int k = 0; k < boules; k++) {
                double ak = b.hasard(i, 10 + k, 2) * Math.PI * 2;
                double dk = taille * 0.45 * b.hasard(i, 20 + k, 4);
                double rk = taille * (0.45 + 0.3 * b.hasard(i, 30 + k, 6));
                n.ajouter(new Nuage.Boule(cx + Math.cos(ak) * dk, cz + Math.sin(ak) * dk, base, rk,
                        rk * (0.7 + 0.4 * b.hasard(i, 40 + k, 8)), 2 + b.hasard(i, 50 + k, 1) * 3));
            }
            n.poser(m, (x, z) -> Math.max(Math.abs(x), Math.abs(z)) > LOIN);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le plateau et son temple renversé
    // ════════════════════════════════════════════════════════════

    private static void piedestal(Maquette m, Pinceau p, int h) {
        // un cône renversé de quartz sous le plateau, en retrait du bord, avec des bandes d'or
        int fond = Plateau.SOL - 18;
        for (int y = Plateau.SOL - 1; y >= fond; y--) {
            double t = (Plateau.SOL - 1 - y) / (double) (Plateau.SOL - 1 - fond);
            double r = (h - 0.5) * (1 - t) + 0.8 * t;
            String bloc = (Plateau.SOL - y) % 6 == 3 ? "gold_block" : (y % 2 == 0 ? "quartz_bricks" : "smooth_quartz");
            for (int x = -h + 1; x <= h - 1; x++) {
                for (int z = -h + 1; z <= h - 1; z++) {
                    double dd = Math.hypot(x, z);
                    if (dd <= r && dd > r - 2.2) {
                        m.poser(x, y, z, bloc);
                    }
                }
            }
        }
        m.poser(0, fond - 1, 0, "gold_block");
        m.poser(0, fond - 2, 0, Etats.tige("end_rod", "down"));
        // des lanternes qui pendent des coins
        for (int[] c : new int[][]{{1, 1}, {1, -1}, {-1, 1}, {-1, -1}}) {
            int x = c[0] * (h - 1);
            int z = c[1] * (h - 1);
            for (int y = Plateau.SOL - 1; y >= Plateau.SOL - 4; y--) {
                m.poser(x, y, z, Etats.chaine("iron_chain", 'y'));
            }
            m.poser(x, Plateau.SOL - 5, z, Etats.lanterne("lantern", true));
        }
    }

    private static void dalles(Maquette m, int h) {
        Plateau.sol(m, h, (x, z) -> {
            int d = Math.max(Math.abs(x), Math.abs(z));
            if (d == h) {
                return "gold_block";
            }
            if (d == h - 1) {
                return "chiseled_quartz_block";
            }
            if (x == 0 && z == 0) {
                return "glowstone";
            }
            if (Math.abs(x) == Math.abs(z) && d <= 2) {
                return "gold_block";
            }
            return Math.floorMod(x + z, 2) == 0 ? "smooth_quartz" : "quartz_bricks";
        });
    }

    // ════════════════════════════════════════════════════════════
    //  Les portes
    // ════════════════════════════════════════════════════════════

    /** Pose un bloc dans le repère d'une porte : {@code t} en travers, {@code l} le long (positif : vers le large). */
    private static void poserPorte(Maquette m, Sens s, int t, int y, int l, String bloc) {
        int signe = -s.signe();
        if (s.selonX()) {
            m.poser(signe * l, y, t, bloc);
        } else {
            m.poser(t, y, signe * l, bloc);
        }
    }

    /** Une porte à colonnes, sur son îlot de nuage et de pierre : deux colonnes, un linteau, un fronton, des bannières. */
    private static void porte(Maquette m, Pinceau p, int h, Sens s) {
        String c = PORTES[s.ordinal()];
        int l = Plateau.porte(h);
        int sol = Plateau.SOL;
        int haut = sol + Forme.RANGS;
        // l'îlot, derrière et sous la porte (jamais dans le couloir : il est sous le sol du couloir)
        for (int t = -(h + 6); t <= h + 6; t++) {
            for (int k = -1; k <= 4; k++) {
                int bord = Math.max(Math.abs(t) - (h + 3), k - 2);
                int prof = 4 - Math.max(0, bord) * 2;
                for (int y = sol - Math.max(1, prof); y <= sol - 1; y++) {
                    poserPorte(m, s, t, y, l + k, y == sol - 1 ? "smooth_quartz" : "sandstone");
                }
            }
        }
        for (int cote : new int[]{1, -1}) {
            int t0 = cote * (h + 3);
            // la base, la colonne cannelée, le chapiteau
            for (int dt = -1; dt <= 1; dt++) {
                for (int dl = -1; dl <= 1; dl++) {
                    poserPorte(m, s, t0 + dt, sol, l + 1 + dl, "chiseled_quartz_block");
                    poserPorte(m, s, t0 + dt, haut, l + 1 + dl, "chiseled_quartz_block");
                }
            }
            for (int y = sol + 1; y < haut; y++) {
                poserPorte(m, s, t0, y, l + 1, Etats.axe("quartz_pillar", 'y'));
                // une bande de laine sur la face du côté du plateau
                if (y >= sol + 2 && y <= sol + 4) {
                    poserPorte(m, s, t0, y, l, c + "_wool");
                }
            }
            poserPorte(m, s, t0 - cote, sol + 1, l + 1, "chiseled_quartz_block");
        }
        // le linteau et le fronton en triangle
        for (int t = -(h + 4); t <= h + 4; t++) {
            for (int dl = 0; dl <= 2; dl++) {
                poserPorte(m, s, t, haut + 1, l + dl, "smooth_quartz");
                poserPorte(m, s, t, haut + 2, l + dl, Math.floorMod(t, 2) == 0 ? "quartz_bricks" : c + "_glazed_terracotta");
            }
        }
        // le fronton : un arc en demi-ellipse, plein, épais de trois blocs, au bord de quartz lisse (de côté, une
        // courbe et pas un escalier)
        double rt = h + 4.5;
        double ry = 5.5;
        for (int t = -(h + 4); t <= h + 4; t++) {
            double q = 1 - (t / rt) * (t / rt);
            int dessus = haut + 3 + (int) Math.floor(ry * Math.sqrt(Math.max(0, q)));
            double qv = 1 - ((Math.abs(t) + 1) / rt) * ((Math.abs(t) + 1) / rt);
            int voisin = haut + 3 + (int) Math.floor(ry * Math.sqrt(Math.max(0, qv)));
            for (int y = haut + 3; y <= dessus; y++) {
                boolean bord = y >= dessus - 1 || y > voisin;
                for (int dl = 0; dl <= 2; dl++) {
                    poserPorte(m, s, t, y, l + dl, bord ? "smooth_quartz" : (dl == 0 && y == haut + 3
                            ? c + "_glazed_terracotta" : "quartz_bricks"));
                }
            }
        }
        // un soleil (ou un astre) de la couleur de la porte au milieu du fronton
        poserPorte(m, s, 0, haut + 4, l - 1, c + "_concrete");
        poserPorte(m, s, 0, haut + 5, l - 1, "glowstone");
        poserPorte(m, s, 1, haut + 4, l - 1, c + "_concrete");
        poserPorte(m, s, -1, haut + 4, l - 1, c + "_concrete");
        // des braseros devant les colonnes
        for (int cote : new int[]{1, -1}) {
            poserPorte(m, s, cote * (h + 5), sol, l - 1, "chiseled_quartz_block");
            poserPorte(m, s, cote * (h + 5), sol + 1, l - 1, "campfire[lit=true,signal_fire=false]");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les îles des coins
    // ════════════════════════════════════════════════════════════

    private static void ile(Maquette m, Pinceau p, Bruit b, int cx, int cz) {
        Ile.dessiner(m, b, Ile.ronde(b, cx + 0.5, cz + 0.5, 12, 2.5), cx - 16, cz - 16, cx + 16, cz + 16,
                Plateau.SOL + 1, 16, 1.4, true);
        // un chemin de dalles du centre de l'île vers le plateau
        int sx = -Integer.signum(cx);
        int sz = -Integer.signum(cz);
        for (int i = 0; i <= 10; i++) {
            m.poser(cx + sx * i, Plateau.SOL + 1, cz + sz * i, "smooth_sandstone");
        }
    }

    /** Un petit temple rond : huit colonnes, une coupole d'or, une statue de lumière. */
    private static void templeRond(Maquette m, Pinceau p, int x, int y, int z) {
        p.disque(x, z, y - 1, 6.5, "smooth_quartz");
        p.disque(x, z, y - 1, 4.5, "quartz_bricks");
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int cx = x + (int) Math.round(Math.cos(a) * 5);
            int cz = z + (int) Math.round(Math.sin(a) * 5);
            for (int yy = y; yy <= y + 6; yy++) {
                m.poser(cx, yy, cz, Etats.axe("quartz_pillar", 'y'));
            }
        }
        p.disque(x, z, y + 7, 6.2, "smooth_quartz");
        for (int k = 0; k <= 4; k++) {
            p.disque(x, z, y + 8 + k, 5.5 - k * 1.2, "gold_block");
        }
        m.poser(x, y, z, "chiseled_quartz_block");
        m.poser(x, y + 1, z, "quartz_pillar[axis=y]");
        m.poser(x, y + 2, z, "sea_lantern");
        m.poser(x, y + 3, z, Etats.tige("end_rod", "up"));
    }

    /** Un jardin de cerisiers et de fleurs, un bassin, des bancs. */
    private static void jardin(Maquette m, Bruit b, int x, int y, int z) {
        Decor.cerisier(m, b, x - 4, y - 1, z - 3, 2);
        Decor.cerisier(m, b, x + 4, y - 1, z + 2, 1);
        Decor.cerisier(m, b, x - 2, y - 1, z + 6, 0);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean bord = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                m.poser(x + 3 + dx, y - 1, z - 4 + dz, bord ? "smooth_quartz" : "water[level=0]");
                if (!bord) {
                    m.poser(x + 3 + dx, y - 2, z - 4 + dz, "prismarine");
                }
            }
        }
        m.poser(x + 3, y - 1, z - 4, "sea_lantern");
        Decor.fleurir(m, b, x, y - 1, z, 0.25, 0.2);
        Decor.banc(m, x - 1, y, z - 6, "south", "cherry");
        Decor.lampadaire(m, x + 6, y, z - 1, 3, "cherry");
    }

    /** Des ruines : des colonnes brisées, un arc encore debout, des blocs tombés. */
    private static void ruines(Maquette m, Pinceau p, Bruit b, int x, int y, int z) {
        int[][] cols = {{-5, -5, 6}, {-5, 0, 3}, {-5, 5, 5}, {5, -5, 2}, {5, 0, 6}, {5, 5, 4}};
        for (int[] c : cols) {
            for (int yy = y; yy < y + c[2]; yy++) {
                m.poser(x + c[0], yy, z + c[1], b.hasard(c[0], yy, c[1]) < 0.3 ? "cracked_stone_bricks"
                        : Etats.axe("quartz_pillar", 'y'));
            }
        }
        // l'arc entre deux colonnes debout
        for (int i = -5; i <= 5; i++) {
            m.poser(x + i, y + 6, z - 5, i == 0 ? "chiseled_quartz_block" : "smooth_quartz");
        }
        for (int yy = y; yy < y + 6; yy++) {
            m.poser(x + 5, yy, z - 5, Etats.axe("quartz_pillar", 'y'));
        }
        // des tambours de colonne tombés dans l'herbe, de la mousse
        p.ligne(x - 2, y, z + 2, x + 2, y, z + 3, Etats.axe("quartz_pillar", 'x'));
        m.poser(x + 1, y, z - 2, "chiseled_quartz_block");
        Decor.fleurir(m, b, x, y - 1, z, 0.1, 0.4);
    }

    /** Un clocher : une tour de pierre, une cloche, un toit pointu. */
    private static void clocher(Maquette m, Pinceau p, int x, int y, int z) {
        p.murs(x - 2, y, z - 2, x + 2, y + 10, z + 2, "smooth_sandstone");
        for (int yy = y + 1; yy <= y + 9; yy += 4) {
            m.poser(x, yy, z - 2, "glass_pane");
            m.poser(x, yy, z + 2, "glass_pane");
            m.poser(x - 2, yy, z, "glass_pane");
            m.poser(x + 2, yy, z, "glass_pane");
        }
        m.poser(x + 2, y, z, "air");
        m.poser(x + 2, y + 1, z, "air");
        p.boite(x - 2, y + 11, z - 2, x + 2, y + 11, z + 2, "cut_sandstone");
        for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
            for (int yy = y + 12; yy <= y + 14; yy++) {
                m.poser(x + c[0], yy, z + c[1], "quartz_pillar[axis=y]");
            }
        }
        m.poser(x, y + 14, z, "bell[attachment=ceiling,facing=north]");
        for (int k = 0; k <= 3; k++) {
            p.boite(x - 2 + k, y + 15 + k, z - 2 + k, x + 2 - k, y + 15 + k, z + 2 - k, "blue_terracotta");
        }
        m.poser(x, y + 19, z, "gold_block");
        m.poser(x, y + 20, z, Etats.tige("lightning_rod", "up"));
    }

    /** De petites îles qui flottent plus bas, entre les portes, pour la profondeur. */
    private static void petitesIles(Maquette m, Bruit b, int h) {
        int d = h + 24;
        int[][] centres = {{d, 0}, {-d, 0}, {0, d}, {0, -d}};
        int i = 0;
        for (int[] c : centres) {
            // décalées en travers pour ne jamais toucher le couloir, et bien plus bas que le plateau
            int x = c[0] == 0 ? (i % 2 == 0 ? h + 14 : -(h + 14)) : c[0];
            int z = c[1] == 0 ? (i % 2 == 0 ? -(h + 14) : h + 14) : c[1];
            int sol = Plateau.SOL - 12 - (i * 3) % 7;
            Ile.dessiner(m, b, Ile.ronde(b, x + 0.5, z + 0.5, 5, 1.5), x - 8, z - 8, x + 8, z + 8, sol, 8, 1.2,
                    true);
            Decor.cerisier(m, b, x, sol, z, 0);
            i++;
        }
    }
}
