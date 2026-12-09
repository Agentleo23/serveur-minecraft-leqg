package fr.leqg.minijeux.jeux.lemur;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

import java.util.ArrayList;
import java.util.List;

/**
 * « Le Plateau télé » du Mur (logique pure, testée) : le studio de l'émission du QG. Une grande salle noire aux bandes
 * de néon, le plateau blanc au milieu d'une piscine éclairée (on tombe dedans), quatre portes de néon (violette,
 * bleue, rouge, verte) d'où sortent les murs, des gradins pleins de public à l'est et à l'ouest, le bureau du
 * présentateur, des caméras, d'immenses écrans « LEQG » et une charpente de projecteurs au plafond.
 */
final class DessinStudio {

    /** Demi-côté de la salle (intérieur). */
    static final int SALLE = 41;
    /** Le sol de la salle (sous la zone dégagée : on n'y tombe jamais debout). */
    static final int SOL_SALLE = Plateau.SOL - 3;
    /** Le plafond. */
    static final int PLAFOND = Plateau.SOL + 26;
    /** Le dessus de l'eau de la piscine. */
    static final int EAU = Plateau.SOL - 4;

    /** Les couleurs des portes, dans l'ordre des sens (nord, est, sud, ouest). */
    static final String[] NEONS = {"purple", "blue", "red", "lime"};

    private DessinStudio() {
    }

    static Arene dessiner(int joueurs, long graine) {
        int h = Plateau.demiCote(joueurs);
        Bruit b = new Bruit(graine ^ 0x5354554449L);
        Maquette m = new Maquette();
        Pinceau p = new Pinceau(m);
        salle(m, p);
        piscine(m, p, h);
        List<Arene.Figurant> figurants = new ArrayList<>();
        gradins(m, p, b, h, figurants);
        presentateur(m, p, h, figurants);
        cameras(m, p, h, figurants);
        ecrans(m, p);
        charpente(m, p);
        for (Sens s : Sens.values()) {
            coulisse(m, p, h, s);
        }
        lumieres(m, h);
        Plateau.degager(m, h, SALLE);
        // le plateau et son socle, après le dégagement (le socle est en retrait du bord)
        plateau(m, p, h);
        for (Sens s : Sens.values()) {
            porte(m, p, h, s);
        }
        m.relier();
        PlanArene.Point spect = new PlanArene.Point(h + 11.5, Plateau.SOL + 12, h + 11.5, 135f, 32f);
        Arene.Limite lim = new Arene.Limite(-SALLE + 0.5, SOL_SALLE + 1, -SALLE + 0.5, SALLE + 0.5, PLAFOND - 0.5,
                SALLE + 0.5);
        return new Arene(CarteLeMur.STUDIO, m, h, Plateau.apparitions(h, joueurs), spect, SALLE + 2, 6000,
                figurants, lim);
    }

    // ════════════════════════════════════════════════════════════
    //  La salle
    // ════════════════════════════════════════════════════════════

    private static void salle(Maquette m, Pinceau p) {
        int r = SALLE + 1;
        // le sol : du noir mat avec un quadrillage gris foncé
        for (int x = -SALLE; x <= SALLE; x++) {
            for (int z = -SALLE; z <= SALLE; z++) {
                boolean ligne = Math.floorMod(x, 8) == 0 || Math.floorMod(z, 8) == 0;
                m.poser(x, SOL_SALLE, z, ligne ? "gray_concrete" : "black_concrete");
                m.poser(x, SOL_SALLE - 1, z, "black_concrete");
            }
        }
        // les murs : soubassement noir, panneaux acoustiques gris, bandes de néon violettes et bleues
        for (int y = SOL_SALLE; y <= PLAFOND; y++) {
            for (int t = -r; t <= r; t++) {
                for (int[] c : new int[][]{{t, -r}, {t, r}, {-r, t}, {r, t}}) {
                    int u = c[0] == -r || c[0] == r ? c[1] : c[0];
                    String bloc;
                    if (y <= SOL_SALLE + 3 || y >= PLAFOND - 2) {
                        bloc = "black_concrete";
                    } else if (Math.floorMod(u, 10) == 0) {
                        bloc = Math.floorMod(u, 20) == 0 ? "purple_concrete" : "light_blue_concrete";
                    } else if (y == SOL_SALLE + 4 || y == PLAFOND - 3) {
                        bloc = "magenta_concrete";
                    } else {
                        bloc = (Math.floorMod(u, 2) + Math.floorMod(y, 2)) % 2 == 0 ? "gray_wool" : "light_gray_wool";
                    }
                    m.poser(c[0], y, c[1], bloc);
                }
            }
        }
        // le plafond
        p.boite(-r, PLAFOND, -r, r, PLAFOND, r, "black_concrete");
    }

    // ════════════════════════════════════════════════════════════
    //  La piscine (sous le plateau et sous les couloirs) et le plateau
    // ════════════════════════════════════════════════════════════

    /** La piscine est-elle là ? Sous le plateau, autour, et sous chaque couloir jusqu'à la porte. */
    static boolean piscine(int h, int x, int z) {
        int d = Math.max(Math.abs(x), Math.abs(z));
        if (d <= h + Plateau.DEGAGE + 2) {
            return true;
        }
        int porte = Plateau.porte(h);
        return (Math.abs(x) <= h + 3 && Math.abs(z) < porte) || (Math.abs(z) <= h + 3 && Math.abs(x) < porte);
    }

    private static void piscine(Maquette m, Pinceau p, int h) {
        int porte = Plateau.porte(h);
        for (int x = -porte; x <= porte; x++) {
            for (int z = -porte; z <= porte; z++) {
                if (!piscine(h, x, z)) {
                    continue;
                }
                boolean bord = !piscine(h, x + 1, z) || !piscine(h, x - 1, z) || !piscine(h, x, z + 1)
                        || !piscine(h, x, z - 1);
                if (bord) {
                    // le rebord : du quartz lisse, une dalle au ras du sol de la salle
                    for (int y = EAU - 3; y < SOL_SALLE; y++) {
                        m.poser(x, y, z, "smooth_quartz");
                    }
                    m.poser(x, SOL_SALLE, z, "smooth_quartz");
                    continue;
                }
                // le fond : des lanternes de mer (l'eau brille), un joint de prismarine sombre tous les 4 blocs
                boolean joint = Math.floorMod(x, 4) == 0 || Math.floorMod(z, 4) == 0;
                m.poser(x, EAU - 3, z, joint ? "dark_prismarine" : "sea_lantern");
                for (int y = EAU - 2; y <= EAU; y++) {
                    m.poser(x, y, z, "water[level=0]");
                }
                m.effacer(x, SOL_SALLE, z);
                m.effacer(x, SOL_SALLE - 1, z);
            }
        }
    }

    private static void plateau(Maquette m, Pinceau p, int h) {
        // le socle : une colonne noire et brillante qui sort de l'eau, en retrait du bord
        int s = h - 2;
        for (int y = EAU - 3; y < Plateau.SOL; y++) {
            for (int x = -s; x <= s; x++) {
                for (int z = -s; z <= s; z++) {
                    boolean bord = Math.abs(x) == s || Math.abs(z) == s;
                    if (!bord && y < Plateau.SOL - 1) {
                        continue;
                    }
                    String bloc = y == EAU + 1 ? "sea_lantern" : (Math.abs(x) == s && Math.abs(z) == s
                            ? "polished_blackstone" : "polished_blackstone_bricks");
                    m.poser(x, y, z, bloc);
                }
            }
        }
        // un débord sous le bord du plateau (des marches inversées, en retrait d'un bloc)
        for (int x = -h + 1; x <= h - 1; x++) {
            for (int z = -h + 1; z <= h - 1; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) == h - 1) {
                    m.poser(x, Plateau.SOL - 1, z, "black_concrete");
                }
            }
        }
        // le sol : un damier blanc mat et brillant, liseré violet
        Plateau.sol(m, h, (x, z) -> {
            if (Math.max(Math.abs(x), Math.abs(z)) == h) {
                return "purple_concrete";
            }
            return Math.floorMod(x + z, 2) == 0 ? "white_concrete" : "smooth_quartz";
        });
    }

    // ════════════════════════════════════════════════════════════
    //  Les gradins (est et ouest), avec leur public
    // ════════════════════════════════════════════════════════════

    private static void gradins(Maquette m, Pinceau p, Bruit b, int h, List<Arene.Figurant> figurants) {
        int public_ = 0;
        for (int cote : new int[]{1, -1}) {
            String siege = cote > 0 ? "purpur_stairs" : "prismarine_brick_stairs";
            String dos = cote > 0 ? "east" : "west"; // le haut de la marche vers le mur : on regarde le plateau
            for (int moitie : new int[]{1, -1}) {
                int z1 = moitie * (h + 6);
                int z2 = moitie * 36;
                for (int k = 0; k <= 5; k++) {
                    int xs = cote * (27 + 2 * k);
                    int xd = cote * (28 + 2 * k);
                    int y = SOL_SALLE + 1 + k;
                    for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                        for (int yy = SOL_SALLE + 1; yy < y; yy++) {
                            m.poser(xs, yy, z, "black_concrete");
                            m.poser(xd, yy, z, "black_concrete");
                        }
                        m.poser(xs, y, z, Etats.escalier(siege, dos, false));
                        m.poser(xd, y, z, Math.floorMod(z, 4) == 0 ? "sea_lantern"
                                : k % 2 == 0 ? "gray_concrete" : "black_concrete");
                        // le public, un siège sur trois, plus serré au milieu
                        if (k >= 1 && Math.floorMod(z, 2) == 0 && public_ < 36
                                && b.hasard(xs, k, z) < (Math.abs(z) < 26 ? 0.42 : 0.22)) {
                            figurants.add(new Arene.Figurant(xs + 0.5, y + 0.5, z + 0.5, cote > 0 ? 90f : -90f,
                                    "public"));
                            public_++;
                        }
                    }
                }
                // le dossier du haut, une rambarde de verre aux deux bouts
                int xh = cote * 39;
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    for (int y = SOL_SALLE + 1; y <= SOL_SALLE + 8; y++) {
                        m.poser(xh, y, z, y == SOL_SALLE + 8 || (y == SOL_SALLE + 4 && Math.floorMod(z, 3) == 0)
                                ? "sea_lantern" : "black_concrete");
                    }
                }
                for (int x = Math.min(cote * 26, cote * 39); x <= Math.max(cote * 26, cote * 39); x++) {
                    int haut = SOL_SALLE + 2 + Math.max(0, (Math.abs(x) - 27) / 2);
                    for (int y = SOL_SALLE + 1; y <= haut; y++) {
                        String bloc = y == haut ? "black_stained_glass_pane" : "black_concrete";
                        m.poser(x, y, z1 - moitie, bloc);
                        m.poser(x, y, z2 + moitie, bloc);
                    }
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le bureau du présentateur (au nord-ouest), les caméras
    // ════════════════════════════════════════════════════════════

    private static void presentateur(Maquette m, Pinceau p, int h, List<Arene.Figurant> figurants) {
        int a = -(h + 15);
        int c = -(h + 8);
        // une estrade ronde à deux marches
        for (int x = a - 2; x <= c + 2; x++) {
            for (int z = a - 2; z <= c + 2; z++) {
                double d = Math.hypot(x - (a + c) / 2.0, z - (a + c) / 2.0);
                if (d <= 6.2) {
                    m.poser(x, SOL_SALLE + 1, z, d > 5.2 ? "light_blue_concrete" : "smooth_quartz");
                }
                if (d <= 5.0) {
                    m.poser(x, SOL_SALLE + 2, z, d > 4.2 ? "sea_lantern" : "white_concrete");
                }
            }
        }
        int mx = (a + c) / 2;
        int y = SOL_SALLE + 3;
        // le bureau en arc, tourné vers le plateau (au sud-est)
        int[][] bureau = {{mx + 2, mx - 1}, {mx + 2, mx}, {mx + 2, mx + 1}, {mx + 1, mx + 2}, {mx, mx + 2},
                {mx - 1, mx + 2}, {mx + 2, mx + 2}};
        for (int[] q : bureau) {
            m.poser(q[0], y, q[1], "light_blue_concrete");
            m.poser(q[0], y + 1, q[1], Etats.dalle("smooth_quartz_slab", "bottom"));
        }
        m.poser(mx + 2, y + 1, mx + 2, "sea_lantern");
        m.poser(mx + 1, y + 1, mx - 1, Etats.bougies("light_blue_candle", 2, true));
        figurants.add(new Arene.Figurant(mx + 0.5, y, mx + 0.5, -45f, "presentateur"));
        // un grand « QG » debout derrière lui, face au plateau (vers l'est)
        int largeur = Police.largeur("QG");
        int y0 = SOL_SALLE + 3;
        Police.pourChaqueBloc("QG", (col, ligne, lettre) -> {
            int z = mx - 2 + largeur / 2 - col;
            int yy = y0 + Police.HAUTEUR + 1 - ligne;
            m.poser(a - 3, yy, z, lettre == 0 ? "light_blue_concrete" : "white_concrete");
        });
        int z1 = mx - 4 - largeur / 2;
        int z2 = mx + 1 + largeur / 2;
        for (int z = z1; z <= z2; z++) {
            m.poser(a - 4, y0 - 1, z, "black_concrete");
            for (int yy = y0; yy <= y0 + Police.HAUTEUR + 3; yy++) {
                boolean bord = z == z1 || z == z2 || yy == y0 + Police.HAUTEUR + 3;
                m.poser(a - 4, yy, z, bord ? "pearlescent_froglight" : "purple_concrete");
            }
        }
        // des projecteurs au sol, tournés vers le bureau
        for (int[] q : new int[][]{{a - 3, z1 - 1}, {a - 3, z2 + 1}, {c + 2, c + 2}}) {
            m.poser(q[0], SOL_SALLE + 1, q[1], "verdant_froglight");
            m.poser(q[0], SOL_SALLE + 2, q[1], Etats.tige("end_rod", "up"));
        }
    }

    private static void cameras(Maquette m, Pinceau p, int h, List<Arene.Figurant> figurants) {
        int d = h + 9;
        int[][] coins = {{d, d}, {d, -d}, {-d, d}};
        for (int[] c : coins) {
            int x = c[0];
            int z = c[1];
            int y = SOL_SALLE + 1;
            // le pied (trois branches) et le mât
            m.poser(x, y, z, "iron_block");
            m.poser(x + Integer.signum(x), y, z, "iron_bars");
            m.poser(x, y, z + Integer.signum(z), "iron_bars");
            m.poser(x - Integer.signum(x), y, z - Integer.signum(z), "iron_bars");
            for (int i = 1; i <= 3; i++) {
                m.poser(x, y + i, z, "iron_bars");
            }
            // la caméra, tournée vers le milieu
            int ox = -Integer.signum(x);
            int oz = -Integer.signum(z);
            m.poser(x, y + 4, z, "black_concrete");
            m.poser(x + ox, y + 4, z, "black_concrete");
            m.poser(x, y + 4, z + oz, "black_concrete");
            m.poser(x + ox, y + 4, z + oz, "tinted_glass");
            m.poser(x, y + 5, z, "red_concrete");
            m.poser(x - ox, y + 4, z - oz, "gray_concrete");
            figurants.add(new Arene.Figurant(x - ox * 2 + 0.5, y, z - oz * 2 + 0.5,
                    (float) Math.toDegrees(Math.atan2(-(double) ox, oz)), "cameraman"));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les écrans et la charpente
    // ════════════════════════════════════════════════════════════

    private static void ecrans(Maquette m, Pinceau p) {
        int y0 = Plateau.SOL + 10;
        int haut = y0 + 13;
        int r = SALLE;
        for (int face = 0; face < 4; face++) {
            String mot = face % 2 == 0 ? "LEQG" : "QG";
            int largeur = Police.largeur(mot) + 6;
            int demi = largeur / 2;
            for (int t = -demi; t <= demi; t++) {
                for (int y = y0; y <= haut; y++) {
                    boolean cadre = Math.abs(t) == demi || y == y0 || y == haut;
                    String bloc = cadre ? "black_concrete" : (y < y0 + 3 ? "blue_concrete" : "light_blue_concrete");
                    poserSurMur(m, face, r, t, y, bloc);
                }
            }
            int x0 = -Police.largeur(mot) / 2;
            int f = face;
            Police.pourChaqueBloc(mot, (col, ligne, lettre) -> poserSurMur(m, f, r, x0 + col,
                    haut - 2 - ligne, "sea_lantern"));
            // la ligne du bas de l'écran : des points de couleur
            for (int t = -demi + 2; t <= demi - 2; t += 2) {
                poserSurMur(m, face, r, t, y0 + 1, Math.floorMod(t, 4) == 0 ? "magenta_concrete" : "white_concrete");
            }
        }
    }

    /**
     * Pose un bloc contre la face intérieure d'un mur de la salle (0 nord, 1 est, 2 sud, 3 ouest), {@code t} de gauche
     * à droite pour qui regarde le mur.
     */
    private static void poserSurMur(Maquette m, int face, int r, int t, int y, String bloc) {
        switch (face) {
            case 0 -> m.poser(t, y, -r, bloc);
            case 1 -> m.poser(r, y, t, bloc);
            case 2 -> m.poser(-t, y, r, bloc);
            default -> m.poser(-r, y, -t, bloc);
        }
    }

    private static void charpente(Maquette m, Pinceau p) {
        int y = PLAFOND - 2;
        for (int t = -SALLE + 1; t <= SALLE - 1; t++) {
            for (int g = -32; g <= 32; g += 16) {
                m.poser(t, y, g, "gray_concrete");
                m.poser(g, y, t, "gray_concrete");
            }
        }
        // des projecteurs suspendus aux croisements et entre eux, tournés vers le plateau
        for (int gx = -32; gx <= 32; gx += 8) {
            for (int gz = -32; gz <= 32; gz += 8) {
                boolean croisement = Math.floorMod(gx, 16) == 0 && Math.floorMod(gz, 16) == 0;
                if (!croisement && !(Math.floorMod(gx, 16) == 0 || Math.floorMod(gz, 16) == 0)) {
                    continue;
                }
                m.poser(gx, y - 1, gz, Etats.chaine("iron_chain", 'y'));
                m.poser(gx, y - 2, gz, croisement ? "pearlescent_froglight" : "sea_lantern");
                m.poser(gx, y - 3, gz, Etats.tige("end_rod", "down"));
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les portes de néon et leurs coulisses
    // ════════════════════════════════════════════════════════════

    /** Pose un bloc dans le repère d'une porte : {@code t} en travers, {@code l} le long (positif : vers le mur). */
    private static void poserPorte(Maquette m, Sens s, int t, int y, int l, String bloc) {
        // la porte d'où vient le mur est du côté opposé à son avance
        int signe = -s.signe();
        if (s.selonX()) {
            m.poser(signe * l, y, t, bloc);
        } else {
            m.poser(t, y, signe * l, bloc);
        }
    }

    private static void porte(Maquette m, Pinceau p, int h, Sens s) {
        String neon = NEONS[s.ordinal()];
        int l = Plateau.porte(h);
        int haut = Plateau.SOL + Forme.RANGS + 1;
        for (int y = EAU - 3; y <= haut + 1; y++) {
            for (int t : new int[]{h + 2, h + 3, -(h + 2), -(h + 3)}) {
                boolean bord = Math.abs(t) == h + 2;
                String bloc = bord && y > SOL_SALLE ? (Math.floorMod(y, 2) == 0 ? "sea_lantern" : neon + "_concrete")
                        : "black_concrete";
                poserPorte(m, s, t, y, l, bloc);
            }
        }
        for (int t = -(h + 3); t <= h + 3; t++) {
            poserPorte(m, s, t, haut, l, Math.floorMod(t, 2) == 0 ? "sea_lantern" : neon + "_concrete");
            poserPorte(m, s, t, haut + 1, l, "black_concrete");
            poserPorte(m, s, t, haut + 2, l, neon + "_concrete");
        }
        // deux flèches de néon, pointe en bas, au-dessus des montants : « le mur sort d'ici » (pas au milieu : de
        // loin, une flèche au milieu cachait l'écran du fond)
        for (int cote : new int[]{1, -1}) {
            int t0 = cote * (h + 2);
            for (int i = 0; i < 3; i++) {
                for (int t = -i; t <= i; t++) {
                    poserPorte(m, s, t0 + t, haut + 4 + i, l, i == 0 ? "sea_lantern" : neon + "_concrete");
                }
            }
        }
    }

    private static void coulisse(Maquette m, Pinceau p, int h, Sens s) {
        String neon = NEONS[s.ordinal()];
        int l0 = Plateau.porte(h) + 1;
        int haut = Plateau.SOL + Forme.RANGS + 1;
        for (int l = l0; l <= SALLE; l++) {
            for (int t = -(h + 3); t <= h + 3; t++) {
                boolean cote = Math.abs(t) == h + 3;
                for (int y = SOL_SALLE; y <= haut + 1; y++) {
                    if (cote || y == SOL_SALLE || y == haut + 1) {
                        String bloc = y == SOL_SALLE && Math.abs(t) <= h + 1 && Math.abs(t) % 4 == 1 ? neon
                                + "_concrete" : "black_concrete";
                        poserPorte(m, s, t, y, l, bloc);
                    } else {
                        poserPorte(m, s, t, y, l, null);
                    }
                }
                // une bande de lumière au plafond de la coulisse
                if (Math.abs(t) == h && Math.floorMod(l, 3) == 0) {
                    poserPorte(m, s, t, haut + 1, l, "sea_lantern");
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  La lumière (des blocs de lumière invisibles, partout dans la salle)
    // ════════════════════════════════════════════════════════════

    private static void lumieres(Maquette m, int h) {
        for (int x = -SALLE + 3; x <= SALLE - 3; x += 5) {
            for (int z = -SALLE + 3; z <= SALLE - 3; z += 5) {
                for (int y : new int[]{Plateau.SOL + 8, Plateau.SOL + 14, Plateau.SOL + 20}) {
                    m.poserSiVide(x, y, z, "light[level=15,waterlogged=false]");
                }
                for (int y : new int[]{SOL_SALLE + 2, SOL_SALLE + 6}) {
                    m.poserSiVide(x, y, z, "light[level=15,waterlogged=false]");
                }
            }
        }
    }
}
