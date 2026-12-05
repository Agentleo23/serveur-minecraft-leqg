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
 * La Salle de classe (logique pure) : un amphithéâtre d'école en plein jour ; parquet en chevrons, lambris de bouleau,
 * murs de calcite, de grandes fenêtres, deux tableaux noirs écrits à la craie (« ABC », « 1+1=2 »), le grand tableau
 * blanc au fond de l'estrade, le bureau du maître, une horloge, la carte du monde au mur du fond, des pupitres sur
 * chaque rang.
 */
final class DessinClasse {

    static final int DEMI = 24;
    static final int FOND = 33;
    static final int PLAFOND = 94;

    private final Salle s;

    private DessinClasse(long graine) {
        this.s = new Salle(graine, DEMI, FOND, PLAFOND, false);
    }

    static PlanDessine dessiner(long graine) {
        DessinClasse d = new DessinClasse(graine);
        d.coque();
        d.s.tableau();
        d.cadre();
        d.horloge();
        d.estrade();
        d.tableauxNoirs();
        d.fenetres();
        d.gradins();
        d.fond();
        d.lumieres();
        PlanArene.Point spect = new PlanArene.Point(0.5, 80, 28.5, 180f, 16f);
        return d.s.plan(CarteDessine.CLASSE, 6000, spect); // midi : le soleil entre par les fenêtres
    }

    // ── murs, sol, plafond ──

    private void coque() {
        s.coque("oak_planks", "calcite", "smooth_quartz");
        // parquet en chevrons (chêne et bouleau)
        for (int x = s.xMin; x <= s.xMax; x++) {
            for (int z = 1; z < FOND; z++) {
                int k = Math.floorMod(x + Math.floorDiv(z, 2) * 2, 4);
                s.m.poser(x, SOL, z, (k < 2) == (Math.floorMod(z, 2) == 0) ? "oak_planks" : "birch_planks");
            }
        }
        // lambris de bouleau en bas des murs, une cimaise de chêne, et un bandeau blanc sous le plafond
        for (int y = SOL + 1; y < PLAFOND; y++) {
            String b = y <= SOL + 3 ? "stripped_birch_wood" : y == SOL + 4 ? "stripped_oak_wood"
                    : y >= PLAFOND - 2 ? "white_concrete" : "calcite";
            for (int z = 1; z < FOND; z++) {
                s.m.poser(s.xMin - 1, y, z, b);
                s.m.poser(s.xMax + 1, y, z, b);
            }
            for (int x = s.xMin; x <= s.xMax; x++) {
                s.m.poser(x, y, FOND, b);
                if (x < X0 - 1 || x > X1 + 1 || y < Y0 - 1 || y > Y1 + 1) {
                    s.m.poser(x, y, -1, b);
                }
            }
        }
        // des poutres de chêne au plafond
        for (int z = 4; z < FOND; z += 7) {
            for (int x = s.xMin; x <= s.xMax; x++) {
                s.m.poser(x, PLAFOND - 1, z, Etats.axe("stripped_oak_log", 'x'));
            }
        }
    }

    /**
     * Le cadre du tableau : du chêne noir (le blanc du quartz se confondait avec le tableau), et le rebord à craies
     * en bouleau, bien en dessous du tableau (pas d'ombre sur les cases du bas), avec ses craies et son éponge.
     */
    private void cadre() {
        for (int x = X0 - 2; x <= X1 + 2; x++) {
            for (int y = Y0 - 2; y <= Y1 + 2; y++) {
                if (x < X0 || x > X1 || y < Y0 || y > Y1) {
                    boolean ext = x == X0 - 2 || x == X1 + 2 || y == Y0 - 2 || y == Y1 + 2;
                    s.m.poser(x, y, Z, ext ? "dark_oak_planks" : "stripped_dark_oak_wood");
                }
            }
        }
        for (int x = X0 - 1; x <= X1 + 1; x++) {
            s.m.poser(x, Y0 - 3, Z + 1, Etats.dalle("birch_slab", "top"));
            s.m.poser(x, Y0 - 3, Z + 2, Etats.dalle("birch_slab", "top"));
        }
        // les craies (bougies blanches, une jaune, une rose) et l'éponge, sur le rebord
        String[] craies = {"white_candle", "white_candle", "yellow_candle", "white_candle", "pink_candle",
                "white_candle"};
        for (int i = 0; i < craies.length; i++) {
            s.m.poser(X0 + 4 + i * 4, Y0 - 2, Z + 2, Etats.bougies(craies[i], 1 + i % 2, false));
        }
        s.m.poser(X1 - 3, Y0 - 2, Z + 2, "yellow_carpet"); // l'éponge
    }

    /** L'horloge au-dessus du tableau : un disque blanc cerclé de noir, deux aiguilles. */
    private void horloge() {
        int cy = Y1 + 6;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                double d = Math.hypot(dx, dy);
                if (d <= 3.3) {
                    s.m.poser(dx, cy + dy, Z, d > 2.4 ? "black_concrete" : "white_concrete");
                }
            }
        }
        s.m.poser(0, cy, Z, "black_concrete");
        s.m.poser(0, cy + 1, Z, "black_concrete");
        s.m.poser(0, cy + 2, Z, "black_concrete");
        s.m.poser(1, cy, Z, "red_concrete");
        s.m.poser(2, cy, Z, "red_concrete");
    }

    // ── l'estrade : le bureau du maître, les placards ──

    private void estrade() {
        for (int x = s.xMin; x <= s.xMax; x++) {
            for (int z = 1; z <= 13; z++) {
                s.m.poser(x, SOL, z, Math.floorMod(z, 2) == 0 ? "spruce_planks" : "dark_oak_planks");
            }
            s.m.poser(x, SOL, 14, "stripped_spruce_wood");
        }
        s.rambarde("spruce_fence");
        // le bureau du maître, à droite de l'estrade (vu des élèves : à gauche)
        int bx = X1 + 3;
        for (int x = bx; x <= bx + 3; x++) {
            for (int z = 6; z <= 8; z++) {
                boolean pied = (x == bx || x == bx + 3) && (z == 6 || z == 8);
                s.m.poser(x, SOL + 1, z, pied ? Etats.axe("dark_oak_log", 'y') : z == 8
                        ? Etats.trappe("dark_oak_trapdoor", "south", false, true) : null);
                s.m.poser(x, SOL + 2, z, Etats.dalle("dark_oak_slab", "bottom"));
            }
        }
        s.m.poser(bx + 1, SOL + 3, 7, "lantern[hanging=false,waterlogged=false]");
        s.m.poser(bx + 2, SOL + 3, 6, "lectern[facing=south,has_book=true,powered=false]");
        s.m.poser(bx + 3, SOL + 3, 7, "potted_azalea_bush");
        s.m.poser(bx + 1, SOL + 1, 10, Etats.escalier("dark_oak_stairs", "north", false)); // la chaise
        // un globe sur une colonne, de l'autre côté
        s.m.poser(X0 - 5, SOL + 1, 7, "spruce_fence");
        s.m.poser(X0 - 5, SOL + 2, 7, "light_blue_concrete");
        s.m.poser(X0 - 5, SOL + 3, 7, "lime_concrete");
        // des placards bas et des étagères le long des murs de l'estrade
        for (int z = 2; z <= 12; z++) {
            String placard = z % 3 == 0 ? "chiseled_bookshelf[facing=east,slot_0_occupied=true,slot_1_occupied=false,"
                    + "slot_2_occupied=true,slot_3_occupied=true,slot_4_occupied=true,slot_5_occupied=false]"
                    : "bookshelf";
            s.m.poser(s.xMin, SOL + 1, z, placard);
            s.m.poser(s.xMin, SOL + 2, z, z % 4 == 0 ? Etats.tourne("barrel", "east") : "bookshelf");
            s.m.poser(s.xMin, SOL + 3, z, Etats.dalle("spruce_slab", "bottom"));
            if (z % 4 == 2) {
                s.m.poser(s.xMin, SOL + 4, z, "potted_fern");
            }
            s.m.poser(s.xMax, SOL + 1, z, Etats.tourne("barrel", "west"));
            s.m.poser(s.xMax, SOL + 2, z, Etats.dalle("spruce_slab", "bottom"));
        }
    }

    /** Les tableaux noirs des murs des côtés, écrits à la craie. */
    private void tableauxNoirs() {
        // mur de gauche (vu des élèves) : ouest, x = xMin - 1 ; on le lit en regardant l'ouest (la droite = le nord)
        ardoise(s.xMin - 1, 2, 14);
        Lettres.ecrire(s.m, "ABC", s.xMin - 1, SOL + 16, 13, 0, -1, "white_concrete");
        Lettres.ecrire(s.m, "QG", s.xMin - 1, SOL + 10, 11, 0, -1, "yellow_concrete");
        // mur de droite : est, x = xMax + 1 ; on le lit en regardant l'est (la droite = le sud)
        ardoise(s.xMax + 1, 1, 21);
        Lettres.ecrire(s.m, "1+1=2", s.xMax + 1, SOL + 16, 2, 0, 1, "white_concrete");
        Lettres.ecrire(s.m, "2+2=4", s.xMax + 1, SOL + 10, 2, 0, 1, "white_concrete");
    }

    private void ardoise(int x, int z1, int z2) {
        for (int z = z1; z <= z2; z++) {
            for (int y = SOL + 5; y <= SOL + 17; y++) {
                boolean bord = z == z1 || z == z2 || y == SOL + 5 || y == SOL + 17;
                s.m.poser(x, y, z, bord ? "stripped_oak_wood" : "green_terracotta");
            }
        }
    }

    /** De grandes fenêtres sur les deux côtés, au-dessus des gradins. */
    private void fenetres() {
        for (int z = 18; z <= FOND - 3; z += 5) {
            for (int x : new int[]{s.xMin - 1, s.xMax + 1}) {
                for (int dz = 0; dz <= 2; dz++) {
                    for (int y = SOL + 9; y <= SOL + 20; y++) {
                        s.m.poser(x, y, z + dz, y == SOL + 14 ? "stripped_birch_wood" : "glass");
                    }
                }
                for (int dz = 0; dz <= 2; dz++) {
                    s.m.poser(x, SOL + 8, z + dz, "stripped_birch_wood");
                    s.m.poser(x, SOL + 21, z + dz, "stripped_birch_wood");
                }
            }
        }
        // de l'autre côté des fenêtres : de la pelouse et des arbres (le décor du dehors)
        for (int z = 14; z <= FOND + 1; z++) {
            for (int side : new int[]{-1, 1}) {
                int xw = side < 0 ? s.xMin - 2 : s.xMax + 2;
                for (int i = 0; i < 8; i++) {
                    int x = xw + side * i;
                    s.m.poser(x, SOL + 7, z, "grass_block");
                    if (i == 5 && Math.floorMod(z, 6) == 2) {
                        for (int y = SOL + 8; y <= SOL + 13; y++) {
                            s.m.poser(x, y, z, Etats.axe("birch_log", 'y'));
                        }
                        for (int dx = -2; dx <= 2; dx++) {
                            for (int dz = -2; dz <= 2; dz++) {
                                for (int y = SOL + 12; y <= SOL + 16; y++) {
                                    if (Math.abs(dx) + Math.abs(dz) + Math.abs(y - SOL - 14) <= 3
                                            && !(dx == 0 && dz == 0 && y <= SOL + 13)) {
                                        s.m.poserSiVide(x + dx, y, z + dz, Etats.feuilles("birch_leaves"));
                                    }
                                }
                            }
                        }
                    } else if (s.b.hasard(x, 1, z) < 0.12) {
                        s.m.poser(x, SOL + 8, z, s.b.hasard(x, 2, z) < 0.5 ? "short_grass" : "dandelion");
                    }
                }
            }
        }
    }

    // ── les pupitres ──

    private void gradins() {
        Salle.Habillage h = new Salle.Habillage() {
            @Override
            public String marche(int x, int y, int z, int rang) {
                return rang >= Salle.RANGS ? "spruce_planks" : "oak_planks";
            }

            @Override
            public String contremarche(int x, int y, int z, int rang) {
                return "stripped_birch_wood";
            }

            @Override
            public String siege(int x, int z, int rang) {
                // la chaise : une assise de chêne, un ton plus sombre que les pupitres
                return Etats.dalle("oak_slab", "bottom");
            }

            @Override
            public String avant(int x, int z, int rang) {
                // le pupitre : un plateau de bouleau clair, à hauteur de table
                return Etats.trappe("birch_trapdoor", "north", true, false);
            }

            @Override
            public boolean allee(int x, int z) {
                return x == -14 || x == -13 || x == 12 || x == 13;
            }

            @Override
            public String dalleAllee(int rang) {
                return Etats.dalle("oak_slab", "bottom");
            }

            @Override
            public boolean placeSurSiege() {
                return true;
            }
        };
        s.gradins(h);
        s.places(h);
        surLesPupitres(h);
    }

    /** De temps en temps, sur un pupitre : un livre, un crayon (une bougie de couleur), une pomme, une plante. */
    private void surLesPupitres(Salle.Habillage h) {
        String[] crayons = {"red_candle", "blue_candle", "green_candle", "yellow_candle", "orange_candle"};
        for (int x = s.xMin; x <= s.xMax; x++) {
            for (int z = Salle.Z_GRADINS; z < FOND; z++) {
                int r = s.rang(x, z);
                if (r < 0 || r >= Salle.RANGS || s.arriere(x, z) || h.allee(x, z)) {
                    continue;
                }
                int y = Salle.yMarche(r) + 2;
                double k = s.b.hasard(x, r, z);
                String b = k < 0.05 ? Etats.bougies(crayons[(int) (k * 1000) % crayons.length], 1, false)
                        : k < 0.08 ? "potted_red_tulip" : k < 0.10 ? "potted_cactus" : null;
                if (b != null && s.m.vide(x, y, z) && !cacheLeTableau(x, y, z)) {
                    s.m.poser(x, y, z, b);
                }
            }
        }
    }

    /** Un objet dans ce bloc cacherait-il un bout du tableau à l'une des places (coins, milieux des bords, centre) ? */
    private boolean cacheLeTableau(int bx, int by, int bz) {
        for (fr.leqg.minijeux.jeu.PlanArene.Point p : s.places) {
            double ex = p.x();
            double ey = p.y() + 1.62;
            double ez = p.z();
            for (double u : new double[]{0.5, PlanDessine.LARGEUR / 2.0, PlanDessine.LARGEUR - 0.5}) {
                for (double v : new double[]{0.5, PlanDessine.HAUTEUR / 2.0, PlanDessine.HAUTEUR - 0.5}) {
                    if (traverse(ex, ey, ez, X0 + u, Y0 + v, Z + 1.02, bx, by, bz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Le segment de (a) à (b) passe-t-il dans le bloc (marge de 0,1) ? */
    static boolean traverse(double ax, double ay, double az, double bx, double by, double bz, int x, int y, int z) {
        double t0 = 0;
        double t1 = 1;
        double[] a = {ax, ay, az};
        double[] d = {bx - ax, by - ay, bz - az};
        double[] lo = {x - 0.1, y - 0.1, z - 0.1};
        double[] hi = {x + 1.1, y + 1.1, z + 1.1};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1e-9) {
                if (a[i] < lo[i] || a[i] > hi[i]) {
                    return false;
                }
                continue;
            }
            double ta = (lo[i] - a[i]) / d[i];
            double tb = (hi[i] - a[i]) / d[i];
            t0 = Math.max(t0, Math.min(ta, tb));
            t1 = Math.min(t1, Math.max(ta, tb));
            if (t0 > t1) {
                return false;
            }
        }
        return true;
    }

    // ── le fond : la carte du monde, l'enseigne, les casiers ──

    private void fond() {
        int y0 = Salle.yMarche(Salle.RANGS) + 1;
        // la carte du monde : océans et continents tirés d'un bruit, dans un cadre de sapin
        int x1 = -13;
        int x2 = 12;
        int ya = y0 + 3;
        int yb = y0 + 12;
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            for (int y = ya - 1; y <= yb + 1; y++) {
                String b;
                if (x < x1 || x > x2 || y < ya || y > yb) {
                    b = "stripped_spruce_wood";
                } else {
                    double n = s.b.hasard(x / 4, y / 3, 7) * 0.6 + s.b.hasard(x / 2, y / 2, 9) * 0.4;
                    b = n > 0.62 ? "lime_terracotta" : n > 0.55 ? "yellow_terracotta" : "light_blue_concrete";
                    if (y == yb && n <= 0.55 || y == ya && n <= 0.55) {
                        b = "white_concrete"; // la banquise
                    }
                }
                s.m.poser(x, y, FOND, b);
            }
        }
        // l'enseigne « ECOLE DU QG » tout en haut (on la lit en regardant le sud : la droite = l'ouest)
        String texte = "ECOLE QG";
        int w = Lettres.largeur(texte);
        Lettres.ecrire(s.m, texte, w / 2, PLAFOND - 4, FOND, -1, 0,
                "blue_concrete", "red_concrete", "yellow_concrete", "lime_concrete", "orange_concrete",
                "blue_concrete", "red_concrete");
        // des casiers de part et d'autre de la carte
        for (int x = s.xMin; x <= s.xMax; x++) {
            if (x >= x1 - 2 && x <= x2 + 2) {
                continue;
            }
            int teinte = Math.floorMod(x, 3);
            String c = teinte == 0 ? "light_blue_concrete" : teinte == 1 ? "cyan_concrete" : "blue_concrete";
            s.m.poser(x, y0, FOND - 1, c);
            s.m.poser(x, y0 + 1, FOND - 1, Etats.trappe("iron_trapdoor", "north", false, true));
            s.m.poser(x, y0 + 1, FOND, c);
            s.m.poser(x, y0 + 2, FOND - 1, Etats.dalle("smooth_stone_slab", "bottom"));
        }
        // un portemanteau et des cartables
        s.m.poser(s.xMin + 1, y0, FOND - 2, "spruce_fence");
        s.m.poser(s.xMin + 1, y0 + 1, FOND - 2, "spruce_fence");
        s.m.poser(s.xMin + 2, y0, FOND - 2, "red_wool");
        s.m.poser(s.xMin + 3, y0, FOND - 2, "blue_wool");
    }

    // ── la lumière : du jour par les fenêtres, des dalles lumineuses au plafond ──

    private void lumieres() {
        // des néons : de longues lignes de lumière perlée dans le plafond, entre les poutres
        for (int x = s.xMin + 2; x <= s.xMax - 2; x += 6) {
            for (int z = 1; z < FOND; z++) {
                if (Math.floorMod(z - 4, 7) == 0 || Math.floorMod(z - 4, 7) == 6 || Math.floorMod(z - 4, 7) == 1) {
                    continue; // près des poutres
                }
                s.m.poser(x, PLAFOND, z, "pearlescent_froglight");
                s.m.poser(x + 1, PLAFOND, z, "pearlescent_froglight");
            }
        }
        // des lumières invisibles le long des murs, à deux hauteurs (plus de coins sombres)
        for (int z = 2; z < FOND; z += 4) {
            for (int x : new int[]{s.xMin + 1, s.xMax - 1}) {
                for (int y : new int[]{SOL + 9, SOL + 18}) {
                    int r = s.rang(x, z);
                    int yy = Math.max(y, (r < 0 ? SOL + 1 : Salle.yMarche(r) + 1) + 3);
                    if (s.m.vide(x, yy, z)) {
                        s.m.poser(x, yy, z, Salle.lumiere(15));
                    }
                }
            }
        }
        for (int x = s.xMin + 2; x <= s.xMax - 2; x += 4) {
            for (int y : new int[]{SOL + 10, PLAFOND - 3}) {
                if (s.m.vide(x, y, FOND - 1)) {
                    s.m.poser(x, y, FOND - 1, Salle.lumiere(15));
                }
            }
        }
        s.lumiereAmbiante(15, 5, SOL + 12);
        s.lumiereAmbiante(14, 6, SOL + 4);
    }
}
