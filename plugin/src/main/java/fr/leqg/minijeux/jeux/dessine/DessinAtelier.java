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
 * L'Atelier du QG (logique pure) : un atelier d'artiste en briques et en bois sous une grande verrière en pente. La
 * toile géante est posée sur un chevalet géant (pieds en biais, plateau à pinceaux) ; autour de la scène, des
 * chevalets avec leurs petites toiles, des étagères de pots de peinture et des taches de couleur au sol ; les
 * gradins en bois en arc de cercle, chaque rang avec un tapis d'une couleur de la palette.
 */
final class DessinAtelier {

    static final int DEMI = 26;
    static final int FOND = 34;
    /** Haut des murs ; la verrière monte au-dessus jusqu'au faîte. */
    static final int MURS = 92;
    static final int FAITE = 99;
    /** La traverse du chevalet géant ; l'enseigne est entre elle et le haut du cadre. */
    static final int TRAVERSE = Y1 + 7;

    private static final String[] TAPIS = {"red", "orange", "yellow", "lime", "light_blue", "magenta"};
    private static final String[] PEINTURES = {"red", "orange", "yellow", "lime", "cyan", "light_blue", "blue",
            "purple", "magenta", "pink"};

    private final Salle s;

    private DessinAtelier(long graine) {
        this.s = new Salle(graine, DEMI, FOND, MURS, true);
    }

    static PlanDessine dessiner(long graine) {
        DessinAtelier d = new DessinAtelier(graine);
        d.coque();
        d.verriere();
        d.s.tableau();
        d.chevaletGeant();
        d.enseigne();
        d.scene();
        d.gradins();
        d.decor();
        d.coinsDesGradins();
        d.ilots();
        d.murDuFond();
        d.lumieres();
        PlanArene.Point spect = new PlanArene.Point(0.5, 80, 29.5, 180f, 18f);
        return d.s.plan(CarteDessine.ATELIER, 6500, spect);
    }

    // ── la coque : briques, poutres, fenêtres ──

    private void coque() {
        s.coque("oak_planks", "bricks", "air");
        s.p.boite(s.xMin - 1, MURS, -2, s.xMax + 1, MURS, -1, "bricks");
        s.p.boite(s.xMin - 1, MURS, FOND, s.xMax + 1, MURS, FOND, "bricks");
        // parquet : chêne et sapin en bandes
        for (int x = s.xMin; x <= s.xMax; x++) {
            for (int z = 0; z < FOND; z++) {
                s.m.poser(x, SOL, z, Math.floorMod(x, 4) == 0 ? "spruce_planks" : "oak_planks");
            }
        }
        // des piliers de bois tous les 6 blocs le long des murs, une poutre en haut, des fenêtres entre eux
        for (int z = 2; z < FOND; z += 6) {
            for (int x : new int[]{s.xMin - 1, s.xMax + 1}) {
                s.p.colonne(x, z, SOL + 1, MURS, Etats.axe("stripped_spruce_log", 'y'));
            }
        }
        for (int z = 0; z < FOND; z++) {
            for (int x : new int[]{s.xMin - 1, s.xMax + 1}) {
                s.m.poser(x, SOL + 9, z, Etats.axe("stripped_spruce_log", 'z'));
                s.m.poser(x, MURS, z, Etats.axe("stripped_spruce_log", 'z'));
                if (Math.floorMod(z - 2, 6) != 0 && z > 2 && z < FOND - 1) {
                    for (int y = SOL + 11; y <= MURS - 3; y++) {
                        s.m.poser(x, y, z, "glass_pane");
                    }
                    s.m.poser(x, SOL + 10, z, "spruce_planks");
                }
            }
        }
        // le mur du fond : une grande fenêtre ronde au-dessus du couloir
        for (int x = -6; x <= 5; x++) {
            for (int y = 80; y <= 90; y++) {
                double d = Math.hypot(x + 0.5, y - 85);
                if (d <= 5.5) {
                    s.m.poser(x, y, FOND, d >= 4.6 ? Etats.axe("stripped_spruce_log", 'z')
                            : (Math.abs(x + 0.5) < 0.6 || y == 85) ? "spruce_planks" : "glass_pane");
                }
            }
        }
        // poutres en travers, à hauteur des murs
        for (int z = 2; z < FOND; z += 6) {
            for (int x = s.xMin; x <= s.xMax; x++) {
                s.m.poser(x, MURS, z, Etats.axe("stripped_spruce_log", 'x'));
            }
        }
    }

    /** La verrière : deux pentes de verre sur des chevrons de bois, du haut des murs jusqu'au faîte. */
    private void verriere() {
        for (int x = s.xMin - 1; x <= s.xMax + 1; x++) {
            double dx = Math.abs(x + 0.5);
            int y = MURS + (int) Math.round((DEMI + 0.5 - dx) * (FAITE - MURS) / DEMI);
            for (int z = -2; z <= FOND; z++) {
                boolean chevron = Math.floorMod(z - 2, 6) == 0 || z == -2 || z == FOND;
                s.m.poser(x, y, z, chevron ? "spruce_planks" : Math.floorMod(x, 9) == 0 ? "spruce_planks" : "glass");
            }
            // pignons nord et sud fermés
            for (int yy = MURS + 1; yy < y; yy++) {
                s.m.poser(x, yy, -2, "bricks");
                s.m.poser(x, yy, FOND, "bricks");
                s.m.poser(x, yy, -1, "bricks");
            }
        }
        // le faîte
        for (int z = -2; z <= FOND; z++) {
            s.m.poser(-1, FAITE + 1, z, Etats.axe("stripped_spruce_log", 'z'));
            s.m.poser(0, FAITE + 1, z, Etats.axe("stripped_spruce_log", 'z'));
        }
    }

    // ── le chevalet géant qui porte la toile ──

    private void chevaletGeant() {
        String bois = "stripped_dark_oak_log";
        // le cadre de la toile, à fleur du tableau
        for (int x = X0 - 1; x <= X1 + 1; x++) {
            s.m.poser(x, Y0 - 1, Z, Etats.axe(bois, 'x'));
            s.m.poser(x, Y1 + 1, Z, Etats.axe(bois, 'x'));
        }
        for (int y = Y0 - 1; y <= Y1 + 1; y++) {
            s.m.poser(X0 - 1, y, Z, Etats.axe(bois, 'y'));
            s.m.poser(X1 + 1, y, Z, Etats.axe(bois, 'y'));
        }
        // la traverse du haut, au-dessus de l'enseigne (sous la première poutre : on la voit de partout)
        for (int x = X0 - 4; x <= X1 + 4; x++) {
            s.m.poser(x, TRAVERSE, Z, Etats.axe("dark_oak_log", 'x'));
        }
        // les deux pieds en biais : du haut de la traverse jusqu'au sol, trois blocs en avant
        for (int y = SOL + 1; y <= TRAVERSE; y++) {
            int dz = (int) Math.round((TRAVERSE - y) * 3.0 / (TRAVERSE - SOL - 1));
            for (int x : new int[]{X0 - 4, X1 + 4}) {
                s.m.poser(x, y, Z + dz, Etats.axe("dark_oak_log", 'y'));
            }
        }
        // des crochets qui tiennent la toile, sous le cadre
        for (int x : new int[]{X0 + 4, X1 - 4}) {
            s.m.poser(x, Y0 - 2, Z, Etats.axe("dark_oak_log", 'y'));
        }
        // le plateau à pinceaux, deux blocs sous le tableau (aucune ombre sur la ligne du bas)
        for (int x = X0 - 3; x <= X1 + 3; x++) {
            s.m.poser(x, Y0 - 3, Z, "dark_oak_planks");
            s.m.poser(x, Y0 - 3, Z + 1, Etats.dalle("dark_oak_slab", "top"));
            s.m.poser(x, Y0 - 3, Z + 2, Etats.trappe("dark_oak_trapdoor", "south", true, true));
        }
        // les pots et les pinceaux posés sur le plateau
        for (int x = X0 - 2; x <= X1 + 2; x += 3) {
            int i = Math.floorMod(x * 7, PEINTURES.length);
            String haut = switch (Math.floorMod(x, 4)) {
                case 0 -> Etats.bougies(PEINTURES[i] + "_candle", 3, false);
                case 1 -> "potted_" + (i % 2 == 0 ? "red_tulip" : "cornflower");
                case 2 -> Etats.bougies(PEINTURES[(i + 3) % PEINTURES.length] + "_candle", 2, false);
                default -> "decorated_pot[cracked=false,facing=south,waterlogged=false]";
            };
            s.m.poser(x, Y0 - 2, Z + 1, haut);
        }
        // sous le plateau, jusqu'au sol : un grand tissu taché de peinture tendu entre les pieds
        for (int x = X0 - 3; x <= X1 + 3; x++) {
            for (int y = SOL + 1; y <= Y0 - 4; y++) {
                double h = s.b.hasard(x, y, 3);
                s.m.poser(x, y, Z, h < 0.08 ? PEINTURES[(int) (h * 1000) % PEINTURES.length] + "_terracotta"
                        : "white_terracotta");
            }
        }
    }

    /** « ATELIER QG » juste au-dessus de la toile, chaque lettre d'une couleur de la palette. */
    private void enseigne() {
        String texte = "ATELIER QG";
        int w = Lettres.largeur(texte);
        int x = -w / 2;
        String[] blocs = new String[texte.length()];
        for (int i = 0; i < blocs.length; i++) {
            blocs[i] = PEINTURES[(i * 3) % PEINTURES.length] + "_concrete";
        }
        // sur un panneau de bois clair entre le haut du cadre et la traverse : sous les poutres, lisible des gradins
        for (int xx = x - 2; xx <= x + w + 1; xx++) {
            for (int y = Y1 + 1; y < TRAVERSE; y++) {
                s.m.poser(xx, y, Z - 1, "birch_planks");
            }
        }
        Lettres.ecrire(s.m, texte, x, TRAVERSE - 1, Z, 1, 0, blocs);
    }

    // ── la scène ──

    private void scene() {
        // un grand tapis de protection sous le dessinateur, éclaboussé de peinture
        for (int x = X0 + 1; x <= X1 - 1; x++) {
            for (int z = 4; z <= 13; z++) {
                double h = s.b.hasard(x, 1, z);
                String c = h < 0.06 ? PEINTURES[(int) (h * 997) % PEINTURES.length] : "white";
                s.m.poser(x, SOL, z, c + "_concrete_powder".replace("_powder", h < 0.06 ? "" : "_powder"));
            }
        }
        // les bords de la scène en bois sombre
        for (int x = X0; x <= X1; x++) {
            s.m.poser(x, SOL, 3, "dark_oak_planks");
            s.m.poser(x, SOL, 14, "dark_oak_planks");
        }
        for (int z = 3; z <= 14; z++) {
            s.m.poser(X0, SOL, z, "dark_oak_planks");
            s.m.poser(X1, SOL, z, "dark_oak_planks");
        }
        // des taches de peinture partout sur le parquet
        for (int i = 0; i < 70; i++) {
            int x = s.xMin + 1 + (int) (s.b.hasard(i, 7, 1) * (2 * DEMI - 2));
            int z = 1 + (int) (s.b.hasard(i, 8, 2) * 13);
            if (x >= X0 && x <= X1 && z >= 3) {
                continue;
            }
            String c = PEINTURES[i % PEINTURES.length];
            s.m.poser(x, SOL, z, c + "_concrete");
            if (s.b.hasard(i, 9, 3) < 0.5) {
                s.m.poser(x + 1, SOL, z, c + "_terracotta");
            }
        }
        s.rambarde("spruce_fence");
        // un petit portillon de chaque côté de la rambarde, et des pots de fleurs aux bouts
        s.m.poser(s.xMin, SOL + 1, Salle.Z_RAMBARDE, "potted_red_tulip");
        s.m.poser(s.xMax, SOL + 1, Salle.Z_RAMBARDE, "potted_cornflower");
    }

    // ── les gradins ──

    private void gradins() {
        Salle.Habillage h = new Salle.Habillage() {
            @Override
            public String marche(int x, int y, int z, int rang) {
                return rang >= Salle.RANGS ? "spruce_planks" : "oak_planks";
            }

            @Override
            public String contremarche(int x, int y, int z, int rang) {
                return Math.floorMod(x, 6) == 0 ? Etats.axe("stripped_spruce_log", 'y') : "spruce_planks";
            }

            @Override
            public String siege(int x, int z, int rang) {
                return Etats.escalier("spruce_stairs", facing(x, z), false);
            }

            @Override
            public String avant(int x, int z, int rang) {
                // une toile écrue sur chaque rang, et un liseré de couleur (une par rang) au bord des allées
                boolean bord = allee(x - 1, z) || allee(x + 1, z) || x == s.xMin || x == s.xMax;
                return (bord ? TAPIS[rang % TAPIS.length] : "white") + "_carpet";
            }

            @Override
            public boolean allee(int x, int z) {
                double a = Math.toDegrees(Math.atan2(x + 0.5, z + 0.5 - Salle.CZ));
                return Math.abs(Math.abs(a) - 32) < 2.2 || Math.abs(x + 0.5) < 1.0;
            }

            @Override
            public String dalleAllee(int rang) {
                return Etats.dalle("spruce_slab", "bottom");
            }
        };
        s.gradins(h);
        s.places(h);
    }

    /** Le dos d'un siège tourné vers l'extérieur de l'arc (on regarde vers le tableau). */
    private static String facing(int x, int z) {
        double dx = x + 0.5 - Salle.CX;
        double dz = z + 0.5 - Salle.CZ;
        if (Math.abs(dx) > Math.abs(dz) * 1.2) {
            return dx > 0 ? "east" : "west";
        }
        return "south";
    }

    // ── le décor autour ──

    private void decor() {
        // des chevalets avec leurs petites toiles de chaque côté de la scène
        int n = 0;
        for (int x : new int[]{s.xMin + 2, s.xMin + 6, s.xMax - 6, s.xMax - 2}) {
            for (int z : new int[]{6, 11}) {
                chevalet(x, z, n++);
            }
        }
        // des étagères de pots de peinture le long des murs, sous les fenêtres
        for (int z = 3; z <= 13; z++) {
            if (Math.floorMod(z - 2, 6) == 0) {
                continue;
            }
            for (int[] c : new int[][]{{s.xMin, 1}, {s.xMax, -1}}) {
                int x = c[0];
                s.m.poser(x, SOL + 4, z, Etats.dalle("spruce_slab", "top"));
                s.m.poser(x, SOL + 7, z, Etats.dalle("spruce_slab", "top"));
                double h = s.b.hasard(x, 4, z);
                String coul = PEINTURES[(int) (h * 1000) % PEINTURES.length];
                s.m.poser(x, SOL + 5, z, h < 0.4 ? Etats.bougies(coul + "_candle", 1 + (int) (h * 10) % 4, false)
                        : h < 0.6 ? "flower_pot" : h < 0.8 ? "potted_" + (h < 0.7 ? "allium" : "blue_orchid")
                        : "decorated_pot[cracked=false,facing=" + (c[1] > 0 ? "east" : "west") + ",waterlogged=false]");
                s.m.poser(x, SOL + 8, z, s.b.hasard(x, 8, z) < 0.5 ? "bookshelf"
                        : Etats.tourne("barrel", c[1] > 0 ? "east" : "west"));
            }
        }
        // l'évier et les tonneaux près de l'entrée du couloir du haut
        for (int[] c : new int[][]{{s.xMin + 1, 30}, {s.xMax - 1, 30}}) {
            int y = Salle.yMarche(Salle.RANGS) + 1;
            s.m.poser(c[0], y, c[1], "water_cauldron[level=3]");
            s.m.poser(c[0], y, c[1] + 1, Etats.tourne("barrel", "up"));
            s.m.poser(c[0], y + 1, c[1] + 1, Etats.bougies("orange_candle", 4, true));
            s.m.poser(c[0], y, c[1] - 1, "crafting_table");
            s.m.poser(c[0], y + 1, c[1] - 1, "potted_fern");
        }
        // de grandes toiles finies accrochées aux murs du fond, au-dessus du couloir
        for (int x : new int[]{-20, 10}) {
            toileMurale(x, 78, FOND - 1, x < 0);
        }
        // des plantes vertes dans les coins de la scène
        for (int x : new int[]{s.xMin + 1, s.xMax - 1}) {
            s.m.poser(x, SOL + 1, 1, "moss_block");
            s.m.poser(x, SOL + 2, 1, Etats.feuilles("azalea_leaves"));
            s.m.poser(x, SOL + 3, 1, Etats.feuilles("flowering_azalea_leaves"));
        }
    }

    /** Un chevalet : deux pieds, une petite toile peinte de 3 × 3 tournée vers la scène. */
    private void chevalet(int x, int z, int n) {
        int face = x < 0 ? 1 : -1;
        s.m.poser(x, SOL + 1, z - 1, "dark_oak_fence");
        s.m.poser(x, SOL + 1, z + 1, "dark_oak_fence");
        s.m.poser(x, SOL + 2, z - 1, "dark_oak_fence");
        s.m.poser(x, SOL + 2, z + 1, "dark_oak_fence");
        s.m.poser(x, SOL + 2, z, Etats.dalle("dark_oak_slab", "top"));
        String[][] motifs = {
                {"light_blue", "light_blue", "yellow", "light_blue", "white", "light_blue", "lime", "lime", "lime"},
                {"white", "red", "white", "red", "red", "red", "white", "red", "white"},
                {"black", "black", "black", "lime", "black", "lime", "lime", "lime", "lime"},
                {"orange", "yellow", "orange", "yellow", "orange", "yellow", "blue", "blue", "blue"},
                {"pink", "pink", "pink", "pink", "white", "pink", "pink", "pink", "pink"},
                {"cyan", "white", "cyan", "white", "cyan", "white", "cyan", "white", "cyan"},
                {"purple", "magenta", "purple", "magenta", "yellow", "magenta", "purple", "magenta", "purple"},
                {"blue", "light_blue", "white", "blue", "light_blue", "white", "green", "green", "green"}};
        String[] mo = motifs[n % motifs.length];
        for (int i = 0; i < 9; i++) {
            int dz = i % 3 - 1;
            int dy = 2 - i / 3;
            s.m.poser(x, SOL + 3 + dy, z + dz * face, mo[i] + "_concrete");
        }
        s.m.poser(x - face, SOL + 1, z, Etats.escalier("oak_stairs", face > 0 ? "west" : "east", false));
    }

    /** Une grande toile finie (un paysage) accrochée au mur du fond, encadrée de bois. */
    private void toileMurale(int x, int y, int z, boolean coucher) {
        int w = 11;
        int h = 7;
        for (int dx = -1; dx <= w; dx++) {
            for (int dy = -1; dy <= h; dy++) {
                boolean bord = dx == -1 || dx == w || dy == -1 || dy == h;
                String c;
                if (bord) {
                    c = "stripped_dark_oak_wood";
                } else if (dy < 2) {
                    c = coucher ? "green" : "light_blue";
                } else if (dy < 3) {
                    c = coucher ? "lime" : "blue";
                } else if (coucher && Math.hypot(dx - 7, dy - 4) < 1.6) {
                    c = "yellow";
                } else if (!coucher && dx >= 3 && dx <= 7 && dy - 3 <= 3 - Math.abs(dx - 5)) {
                    c = dy == 6 - Math.abs(dx - 5) && dy >= 5 ? "white" : "gray";
                } else {
                    c = coucher ? (dy > 4 ? "purple" : "orange") : "light_blue";
                }
                s.m.poser(x + dx, y + dy, z, bord ? c : c + "_concrete");
            }
        }
    }

    /**
     * Les côtés du couloir du haut, derrière l'arc des gradins (un grand parquet nu) : des coins d'artiste. Contre les
     * murs, des toiles posées, des tonneaux et des tables à dessin ; un peu plus loin, des chevalets et des plantes. Un
     * passage de trois blocs reste libre le long du haut des gradins.
     */
    private void coinsDesGradins() {
        int y = Salle.yMarche(Salle.RANGS) + 1;
        for (int side : new int[]{-1, 1}) {
            int mur = side < 0 ? s.xMin : s.xMax;
            String face = side < 0 ? "east" : "west";
            for (int z = Salle.Z_GRADINS; z <= FOND - 1; z++) {
                if (!libreAuCouloir(mur, z, 3) || (z >= 29 && z <= 31)) {
                    continue; // l'évier et ses tonneaux
                }
                int k = Math.floorMod(z, 6);
                switch (k) {
                    case 0 -> { // une toile posée contre le mur : deux cases de laine dans un cadre de bois
                        s.m.poser(mur, y, z, "stripped_dark_oak_wood");
                        String c = PEINTURES[Math.floorMod(z * 3 + side, PEINTURES.length)];
                        s.m.poser(mur, y + 1, z, c + "_wool");
                        s.m.poser(mur, y + 2, z, PEINTURES[Math.floorMod(z * 5 + 1, PEINTURES.length)] + "_wool");
                        s.m.poser(mur, y + 3, z, Etats.dalle("dark_oak_slab", "bottom"));
                    }
                    case 1 -> { // un tonneau de pigments et des bougies-tubes
                        s.m.poser(mur, y, z, Etats.tourne("barrel", "up"));
                        s.m.poser(mur, y + 1, z, Etats.bougies(PEINTURES[Math.floorMod(z, PEINTURES.length)]
                                + "_candle", 3, false));
                    }
                    case 2 -> { // la table à dessin, un pot de pinceaux dessus
                        s.m.poser(mur, y, z, "cartography_table");
                        s.m.poser(mur, y + 1, z, "decorated_pot[cracked=false,facing=" + face
                                + ",waterlogged=false]");
                    }
                    case 3 -> { // une plante en pot
                        s.m.poser(mur, y, z, "moss_block");
                        s.m.poser(mur, y + 1, z, "potted_flowering_azalea_bush");
                    }
                    case 4 -> { // un établi et des pots de peinture
                        s.m.poser(mur, y, z, "crafting_table");
                        s.m.poser(mur, y + 1, z, "flower_pot");
                    }
                    default -> {
                    }
                }
                // un pas plus loin du mur : un chevalet de temps en temps, un tabouret
                int x2 = mur - side;
                if (libreAuCouloir(x2, z, 3) && Math.floorMod(z, 6) == 3) {
                    s.m.poser(x2, y, z, "dark_oak_fence");
                    s.m.poser(x2, y + 1, z, PEINTURES[Math.floorMod(z * 7, PEINTURES.length)] + "_concrete");
                } else if (libreAuCouloir(x2, z, 3) && Math.floorMod(z, 6) == 0) {
                    s.m.poser(x2, y, z, Etats.dalle("spruce_slab", "bottom"));
                }
            }
        }
    }

    /**
     * Un coin de travail au milieu de chaque grand côté libre : un tapis, deux tables d'artiste, un pot de pinceaux,
     * des bougies, un tabouret et un chevalet.
     */
    private void ilots() {
        int y = Salle.yMarche(Salle.RANGS) + 1;
        for (int side : new int[]{-1, 1}) {
            int mur = side < 0 ? s.xMin : s.xMax;
            int bx = 0;
            int bz = 0;
            double best = Double.MAX_VALUE;
            for (int x = s.xMin; x <= s.xMax; x++) {
                for (int z = Salle.Z_GRADINS; z < FOND - 2; z++) {
                    if (Integer.signum(x) != side || Math.abs(x - mur) < 3 || !libreAuCouloir(x, z, 4)
                            || !libreAuCouloir(x + 1, z, 4) || !libreAuCouloir(x, z + 1, 4)) {
                        continue;
                    }
                    double d = Math.hypot(x - side * (DEMI - 7), z - 26);
                    if (d < best) {
                        best = d;
                        bx = x;
                        bz = z;
                    }
                }
            }
            if (best == Double.MAX_VALUE) {
                continue;
            }
            for (int dx = -1; dx <= 2; dx++) {
                for (int dz = -1; dz <= 2; dz++) {
                    if (s.m.vide(bx + dx, y, bz + dz)) {
                        s.m.poser(bx + dx, y, bz + dz, (side < 0 ? "light_blue" : "orange") + "_carpet");
                    }
                }
            }
            s.m.poser(bx, y, bz, "fletching_table");
            s.m.poser(bx + 1, y, bz, "cartography_table");
            s.m.poser(bx, y + 1, bz, "decorated_pot[cracked=false,facing=south,waterlogged=false]");
            s.m.poser(bx + 1, y + 1, bz, Etats.bougies(side < 0 ? "magenta_candle" : "lime_candle", 3, false));
            s.m.poser(bx, y, bz + 1, Etats.dalle("spruce_slab", "bottom"));
            s.m.poser(bx + 1, y, bz + 1, Etats.escalier("oak_stairs", "south", false));
            s.m.poser(bx - 1, y, bz - 1, "dark_oak_fence");
            s.m.poser(bx - 1, y + 1, bz - 1, (side < 0 ? "pink" : "cyan") + "_concrete");
            s.m.poser(bx + 2, y, bz + 2, "potted_azalea_bush");
        }
    }

    /** Ce bloc du couloir du haut est-il à plus de {@code marge} blocs du haut des gradins (et hors des allées) ? */
    private boolean libreAuCouloir(int x, int z, int marge) {
        if (s.rang(x, z) != Salle.RANGS) {
            return false;
        }
        for (int dx = -marge; dx <= marge; dx++) {
            for (int dz = -marge; dz <= marge; dz++) {
                int r = s.rang(x + dx, z + dz);
                if (r >= 0 && r < Salle.RANGS) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Le grand mur du fond (le pignon sud) : deux toiles de plus au-dessus des grandes, des bibliothèques et des
     * lanternes murales au ras du couloir, de chaque côté de la rosace.
     */
    private void murDuFond() {
        int y = Salle.yMarche(Salle.RANGS) + 1;
        // des bibliothèques basses contre le mur, sous les toiles (le couloir reste libre devant)
        for (int x = s.xMin + 3; x <= s.xMax - 3; x++) {
            if (Math.abs(x + 0.5) < 8 || !s.m.vide(x, y, FOND - 1)) {
                continue; // la porte du milieu, sous la rosace
            }
            boolean ciselee = Math.floorMod(x, 5) == 0;
            s.m.poser(x, y, FOND - 1, ciselee ? "chiseled_bookshelf[facing=north,slot_0_occupied=true,"
                    + "slot_1_occupied=true,slot_2_occupied=false,slot_3_occupied=true,slot_4_occupied=false,"
                    + "slot_5_occupied=true]" : "bookshelf");
            s.m.poser(x, y + 1, FOND - 1, Math.floorMod(x, 4) == 1 ? Etats.bougies(
                    PEINTURES[Math.floorMod(x, PEINTURES.length)] + "_candle", 2, false) : null);
        }
        // deux petites toiles de plus, en hauteur, et des lanternes murales entre les toiles
        toilePetite(-17, 87, 0);
        toilePetite(13, 87, 1);
        for (int x : new int[]{-23, -7, 6, 22}) {
            s.m.poser(x, 77, FOND - 1, "dark_oak_fence");
            s.m.poser(x, 76, FOND - 1, Etats.lanterne("lantern", true));
        }
    }

    /** Une petite toile (5 × 4) : des fleurs ou une nature morte, dans un cadre de bois sombre. */
    private void toilePetite(int x, int y, int sorte) {
        String[] fleurs = {"lllll", "lrlyl", "glglg", "ggggg"};
        String[] fruits = {"bbbbb", "brobb", "royob", "wwwww"};
        String[] d = sorte == 0 ? fleurs : fruits;
        for (int dx = -1; dx <= 5; dx++) {
            for (int dy = -1; dy <= 4; dy++) {
                boolean bord = dx == -1 || dx == 5 || dy == -1 || dy == 4;
                String b;
                if (bord) {
                    b = "stripped_dark_oak_wood";
                } else {
                    b = switch (d[3 - dy].charAt(dx)) {
                        case 'l' -> "light_blue_concrete";
                        case 'r' -> "red_concrete";
                        case 'y' -> "yellow_concrete";
                        case 'g' -> "lime_concrete";
                        case 'o' -> "orange_concrete";
                        case 'w' -> "white_concrete";
                        default -> "blue_concrete";
                    };
                }
                s.m.poser(x + dx, y + dy, FOND - 1, b);
            }
        }
    }

    // ── la lumière ──

    private void lumieres() {
        // des lanternes qui pendent des poutres, au-dessus des gradins et de la scène
        for (int z = 8; z < FOND; z += 6) {
            for (int x = -18; x <= 18; x += 9) {
                int y = MURS - 1;
                s.m.poser(x, y, z, Etats.chaine("iron_chain", 'y'));
                s.m.poser(x, y - 1, z, Etats.chaine("iron_chain", 'y'));
                s.m.poser(x, y - 2, z, Etats.lanterne("lantern", true));
            }
        }
        // une lumière douce et régulière partout (la verrière éclaire déjà le jour)
        s.lumiereAmbiante(13, 5, SOL + 12);
        s.lumiereAmbiante(12, 5, SOL + 4);
    }
}
