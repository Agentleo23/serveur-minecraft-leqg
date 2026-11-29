package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

import java.util.ArrayList;
import java.util.List;

/**
 * La carte du Build Battle, « le QG dans les nuages » (logique pure, testée) : au centre, une grande île avec le QG des
 * potes (une maison chaleureuse à colombages et au toit lilas, ses lanternes et ses bannières aux couleurs du QG), le
 * mât de la radio rayé rouge et blanc, l'enseigne « LEQG » en lettres lumineuses sur un ciel de nuit étoilé (comme
 * l'icône du serveur), le podium et la place où l'on se retrouve pour les résultats. Autour, sur un anneau, une île
 * par bâtisseur avec sa parcelle (un sol plat, bordé de blanc et de lilas, des lanternes aux coins) ; les places
 * libres de l'anneau sont des jardins suspendus (cerisiers, lilas, étang). Des pas japonais flottants relient le tout,
 * et une mer de nuages s'étend dessous. Au-dessus des parcelles : rien, pour que les constructions ressortent.
 */
public final class CarteQG {

    /** Hauteur du sol des parcelles et de la place. */
    public static final int SOL = 100;
    /** Côté d'une parcelle (impair : un bloc au milieu). */
    public static final int TAILLE = 23;
    /** Hauteur où l'on peut construire, au-dessus du sol. */
    public static final int HAUTEUR = 30;
    /** Rayon de l'île du QG, et son centre (un peu au nord : le QG et l'enseigne sont derrière la place). */
    static final int RAYON_QG = 28;
    static final double QG_CENTRE_Z = -4.5;
    /** Le QG : façade (côté place) et mur du fond. */
    static final int QG_DEVANT = -7;
    static final int QG_FOND = -17;
    static final int QG_DEMI = 7;
    /** L'enseigne LEQG : plan des lettres de devant, bas et haut du panneau. */
    static final int ENSEIGNE_Z = -20;
    static final int ENSEIGNE_BAS = SOL + 20;
    static final int ENSEIGNE_HAUT = SOL + 32;
    /** Le mât de la radio. */
    static final int MAT_X = -14;
    static final int MAT_Z = -12;
    static final int MAT_HAUT = SOL + 42;
    /** Le talkie-walkie géant (la radio du QG), de l'autre côté de la place. */
    static final int TALKIE_X = 15;
    static final int TALKIE_Z = -9;

    /** Demi-côté de la bordure du monde : plus loin que la distance d'affichage maximale (32 chunks). */
    static final int BORDURE_DEMI = 600;

    /** Une bannière à finir une fois l'arène chargée (les motifs ne se posent pas par le générateur). */
    public record Banniere(int x, int y, int z, List<String[]> motifs) {
    }

    /**
     * La carte d'une partie.
     *
     * @param parcelles un par joueur, dans l'ordre d'arrivée
     * @param jardins   emplacements de l'anneau sans parcelle
     * @param publicPt  où l'on regarde les résultats (devant le podium)
     * @param podium    les trois marches (1re, 2e, 3e place)
     */
    public record Carte(Maquette maquette, List<Parcelle> parcelles, List<Integer> jardins, PlanArene.Point publicPt,
                        List<PlanArene.Point> podium, PlanArene.Point spectateurs, double bordure, int rayonChunks,
                        int yElimination, List<Banniere> bannieres, int emplacements, int rayonAnneau) {
    }

    private final Maquette m = new Maquette();
    private final Pinceau p = new Pinceau(m);
    private final Bruit b;
    private final List<Banniere> bannieres = new ArrayList<>();

    private CarteQG(long graine) {
        this.b = new Bruit(graine);
    }

    // ════════════════════════════════════════════════════════════
    //  L'anneau des parcelles
    // ════════════════════════════════════════════════════════════

    /** Places sur l'anneau : 6 jusqu'à 6 joueurs, 8 au-delà. */
    static int emplacements(int joueurs) {
        return joueurs <= 6 ? 6 : 8;
    }

    /** Rayon de l'anneau (centre des parcelles). */
    static int rayonAnneau(int emplacements) {
        return emplacements <= 6 ? 58 : 64;
    }

    /** Centre de l'emplacement {@code i} de l'anneau (x, z). */
    static int[] centre(int i, int emplacements) {
        double a = 2 * Math.PI * i / emplacements;
        int r = rayonAnneau(emplacements);
        return new int[]{(int) Math.round(r * Math.cos(a)), (int) Math.round(r * Math.sin(a))};
    }

    /**
     * Quels emplacements reçoivent une parcelle, répartis le plus régulièrement possible autour du QG (logique pure) :
     * 2 joueurs face à face, 3 en triangle…
     */
    static List<Integer> places(int joueurs, int emplacements) {
        int n = Math.max(1, Math.min(joueurs, emplacements));
        List<Integer> out = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            int i = (int) Math.floor((double) k * emplacements / n + 1e-9);
            out.add(i);
        }
        return out;
    }

    /** Le côté d'une parcelle tourné vers le QG. */
    static String devant(int cx, int cz) {
        if (Math.abs(cx) >= Math.abs(cz)) {
            return cx > 0 ? "west" : "east";
        }
        return cz > 0 ? "north" : "south";
    }

    // ════════════════════════════════════════════════════════════
    //  La carte
    // ════════════════════════════════════════════════════════════

    /** La carte d'une partie de {@code joueurs} joueurs (la même graine donne la même carte). */
    public static Carte pour(long graine, int joueurs) {
        return new CarteQG(graine).dessiner(Math.max(1, joueurs));
    }

    private Carte dessiner(int joueurs) {
        int n = emplacements(joueurs);
        int r = rayonAnneau(n);
        List<Integer> places = places(joueurs, n);
        List<Parcelle> parcelles = new ArrayList<>();
        List<Integer> jardins = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int[] c = centre(i, n);
            if (places.contains(i)) {
                Parcelle pc = new Parcelle(i, c[0] - TAILLE / 2, c[1] - TAILLE / 2, TAILLE, SOL, SOL + HAUTEUR,
                        devant(c[0], c[1]));
                parcelles.add(pc);
                ileParcelle(pc);
            } else {
                jardins.add(i);
                jardin(i, c[0], c[1]);
            }
        }
        ileDuQG();
        for (int i = 0; i < n; i++) {
            pasJaponais(centre(i, n));
        }
        nuages(r);
        m.relier();
        // la bordure du monde, bien au-delà de ce qu'on voit (sinon son mur bleuté se voit depuis les parcelles) ; les
        // joueurs sont gardés sur leur parcelle par le jeu, pas par elle
        double demi = BORDURE_DEMI;
        double carteDemi = r + TAILLE / 2.0 + Parcelle.MARGE_VOTE + 4;
        PlanArene.Point publicPt = new PlanArene.Point(0.5, SOL + 1, 11.5, 180f, -18f);
        List<PlanArene.Point> podium = List.of(
                new PlanArene.Point(0.5, SOL + 4, -0.5, 0f, 0f),
                new PlanArene.Point(-2.5, SOL + 3, -0.5, 0f, 0f),
                new PlanArene.Point(3.5, SOL + 2, -0.5, 0f, 0f));
        PlanArene.Point spectateurs = new PlanArene.Point(0.5, SOL + 9, 17.5, 180f, 18f);
        return new Carte(m, parcelles, jardins, publicPt, podium, spectateurs, 2 * demi,
                ((int) Math.ceil(carteDemi) >> 4) + 1, SOL - 40, List.copyOf(bannieres), n, r);
    }

    // ════════════════════════════════════════════════════════════
    //  Les îles des parcelles
    // ════════════════════════════════════════════════════════════

    /** Bordure de la parcelle : blanc contre le sol, lilas grisé autour (la palette du QG, calme). */
    static final String BORD_INTERIEUR = "calcite";
    static final String BORD_EXTERIEUR = "light_blue_terracotta";
    static final String SOL_PARCELLE = "grass_block[snowy=false]";
    /** Le rebord d'herbe plein autour de la bordure (en blocs, au moins). */
    static final int REBORD = 3;

    private void ileParcelle(Parcelle pc) {
        int x1 = pc.minX() - 2;
        int z1 = pc.minZ() - 2;
        int x2 = pc.maxX() + 2;
        int z2 = pc.maxZ() + 2;
        // le sol de la parcelle et sa bordure d'abord (l'île les garde)
        p.boite(pc.minX(), SOL, pc.minZ(), pc.maxX(), SOL, pc.maxZ(), SOL_PARCELLE);
        p.cadre(x1 + 1, z1 + 1, x2 - 1, z2 - 1, SOL, BORD_INTERIEUR);
        p.cadre(x1, z1, x2, z2, SOL, BORD_EXTERIEUR);
        // une lumière douce au milieu de chaque côté (froglight nacrée, lilas)
        int mx = (pc.minX() + pc.maxX()) / 2;
        int mz = (pc.minZ() + pc.maxZ()) / 2;
        for (int[] q : new int[][]{{mx, z1}, {mx, z2}, {x1, mz}, {x2, mz}}) {
            m.poser(q[0], SOL, q[1], Etats.axe("pearlescent_froglight", 'y'));
        }
        // aux quatre coins : un pilier de purpur et sa lanterne
        for (int[] q : new int[][]{{x1, z1}, {x1, z2}, {x2, z1}, {x2, z2}}) {
            p.colonne(q[0], q[1], SOL + 1, SOL + 2, Etats.axe("purpur_pillar", 'y'));
            m.poser(q[0], SOL + 3, q[1], Etats.lanterne("lantern", false));
        }
        // un rebord d'herbe d'au moins REBORD blocs autour de la bordure : l'eau posée au bord de la parcelle cherche
        // une pente à 4 blocs au plus ; si le vide était si près, elle ne coulerait que vers lui (et le jeu l'arrête
        // au bord), au lieu de s'étaler dans la parcelle
        Ile.Forme forme = Ile.carree(b, x1, z1, x2, z2, REBORD, 3.2);
        int e = REBORD + 5;
        Ile.dessiner(m, b, forme, x1 - e, z1 - e, x2 + e, z2 + e, SOL, 21, 1.05);
        // le rebord d'herbe : des fleurs basses (rien de haut près de la parcelle)
        for (int x = x1 - e; x <= x2 + e; x++) {
            for (int z = z1 - e; z <= z2 + e; z++) {
                if (x >= x1 && x <= x2 && z >= z1 && z <= z2) {
                    continue;
                }
                Decor.fleurir(m, b, x, SOL, z, 0.16, 0.30);
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les jardins suspendus (places libres de l'anneau)
    // ════════════════════════════════════════════════════════════

    private void jardin(int i, int cx, int cz) {
        double rayon = 11.5 + b.hasard(i, 5, 9) * 2;
        Ile.Forme forme = Ile.ronde(b, cx + 0.5, cz + 0.5, rayon, 2.2);
        int e = (int) rayon + 4;
        Ile.dessiner(m, b, forme, cx - e, cz - e, cx + e, cz + e, SOL, 17, 1.0);
        // un étang
        int ex = cx + (int) Math.round((b.hasard(i, 1, 2) - 0.5) * 6);
        int ez = cz + (int) Math.round((b.hasard(i, 3, 4) - 0.5) * 6);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz * 1.4);
                if (d <= 2.6) {
                    m.poser(ex + dx, SOL, ez + dz, "water[level=0]");
                    m.poser(ex + dx, SOL - 1, ez + dz, d < 1.5 ? "clay" : "sand");
                    if (b.hasard(ex + dx, SOL + 1, ez + dz) < 0.2) {
                        m.poser(ex + dx, SOL + 1, ez + dz, "lily_pad");
                    }
                } else if (d <= 3.3 && m.est(ex + dx, SOL, ez + dz, "grass_block")) {
                    m.poser(ex + dx, SOL, ez + dz, b.hasard(dx, i, dz) < 0.5 ? "moss_block" : "mossy_cobblestone");
                }
            }
        }
        // un ou deux cerisiers, loin de l'étang
        double a = b.hasard(i, 9, 9) * Math.PI * 2;
        int tx = cx + (int) Math.round(Math.cos(a) * 5);
        int tz = cz + (int) Math.round(Math.sin(a) * 5);
        if (Math.abs(tx - ex) + Math.abs(tz - ez) < 5) {
            tx = cx - (ex - cx);
            tz = cz - (ez - cz);
        }
        Decor.cerisier(m, b, tx, SOL, tz, 2);
        Decor.buisson(m, b, cx - (tx - cx) / 2 + 3, SOL, cz - (tz - cz) / 2 - 2, 1.8);
        // un banc tourné vers l'étang, un lampadaire
        Decor.banc(m, ex + 4, SOL, ez - 1, "west", "cherry");
        Decor.potence(m, cx - 6, SOL, cz + 5, 3, "cherry", "east");
        lanternesSousLIle(cx + 0.5, cz + 0.5, rayon - 2.5, 5);
        // un tapis de fleurs : lilas, alliums, orchidées bleues
        for (int x = cx - e; x <= cx + e; x++) {
            for (int z = cz - e; z <= cz + e; z++) {
                double h = b.hasard(x, 77, z);
                if (h < 0.06) {
                    Decor.fleurHaute(m, x, SOL, z, "lilac");
                } else {
                    Decor.fleurir(m, b, x, SOL, z, 0.22, 0.25);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  L'île du QG
    // ════════════════════════════════════════════════════════════

    private void ileDuQG() {
        // la place (dallée) avant l'île, que l'île garde
        place();
        Ile.Forme forme = Ile.ronde(b, 0.5, QG_CENTRE_Z, RAYON_QG, 2.5);
        int e = RAYON_QG + 5;
        int cz = (int) Math.floor(QG_CENTRE_Z);
        Ile.dessiner(m, b, forme, -e, cz - e, e, cz + e, SOL, 27, 0.95);
        chemins();
        batiment();
        mat();
        talkie();
        enseigne();
        podium();
        decorsDuQG();
        lanternesSousLIle(0.5, QG_CENTRE_Z, RAYON_QG - 3, 14);
    }

    /** Des lanternes qui pendent sous le bord d'une île, au bout de chaînes. */
    private void lanternesSousLIle(double cx, double cz, double rayon, int nombre) {
        for (int k = 0; k < nombre; k++) {
            double a = Math.PI * 2 * k / nombre + 0.2;
            int x = (int) Math.floor(cx + Math.cos(a) * rayon);
            int z = (int) Math.floor(cz + Math.sin(a) * rayon);
            int y = SOL - 1;
            while (y > SOL - 40 && !m.vide(x, y, z)) {
                y--;
            }
            if (y <= SOL - 40 || y >= SOL - 1) {
                continue;
            }
            int chaine = 1 + (int) (b.hasard(x, 5, z) * 3);
            for (int i = 0; i < chaine; i++) {
                m.poserSiVide(x, y - i, z, Etats.chaine("iron_chain", 'y'));
            }
            m.poserSiVide(x, y - chaine, z, Etats.lanterne("lantern", true));
        }
    }

    /** Un talkie-walkie géant, la radio des potes du QG : boîtier sombre, écran bleu ciel lumineux, antenne. */
    private void talkie() {
        int x0 = TALKIE_X;
        int z0 = TALKIE_Z;
        int y0 = SOL + 1;
        p.boite(x0 - 3, y0, z0 - 2, x0 + 3, y0, z0 + 2, "polished_deepslate");
        p.boite(x0 - 4, SOL, z0 - 3, x0 + 4, SOL, z0 + 3, "polished_andesite");
        int yb = y0 + 1;
        int yh = y0 + 10;
        p.boite(x0 - 2, yb, z0 - 1, x0 + 2, yh, z0 + 1, "gray_concrete");
        for (int[] c : new int[][]{{-2, -1}, {-2, 1}, {2, -1}, {2, 1}}) {
            p.colonne(x0 + c[0], z0 + c[1], yb, yh, "polished_blackstone");
        }
        // dessus arrondi
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean coin = Math.abs(dx) == 2 && dz != 0;
                if (!coin) {
                    m.poser(x0 + dx, yh + 1, z0 + dz, Etats.dalle("polished_blackstone_slab", "bottom"));
                }
            }
        }
        // l'écran, lumineux (verre bleu ciel devant une lanterne de mer), avec son cadre
        for (int dx = -1; dx <= 1; dx++) {
            for (int y = yh - 3; y <= yh - 1; y++) {
                m.poser(x0 + dx, y, z0 + 1, "light_blue_stained_glass");
                m.poser(x0 + dx, y, z0, "sea_lantern");
            }
        }
        // le haut-parleur : des fentes sombres
        for (int y = yb + 1; y <= yb + 5; y += 2) {
            for (int dx = -1; dx <= 1; dx++) {
                m.poser(x0 + dx, y, z0 + 1, "black_concrete");
            }
        }
        // les boutons : un rouge sur le côté (pour parler), deux petits sous l'écran, une diode
        m.poser(x0 - 3, yh - 4, z0, "red_concrete");
        m.poser(x0 - 3, yh - 5, z0, "red_concrete");
        m.poser(x0 - 1, yh - 5, z0 + 2, "polished_blackstone_button[face=wall,facing=south,powered=false]");
        m.poser(x0 + 1, yh - 5, z0 + 2, "polished_blackstone_button[face=wall,facing=south,powered=false]");
        m.poser(x0, yh, z0 + 2, "redstone_wall_torch[facing=south,lit=true]");
        // l'antenne et la molette
        p.colonne(x0 - 1, z0, yh + 1, yh + 7, "polished_blackstone_wall");
        m.poser(x0 - 1, yh + 8, z0, Etats.tige("end_rod", "up"));
        m.poser(x0 + 1, yh + 1, z0, "polished_blackstone_wall");
        m.poser(x0 + 1, yh + 2, z0, Etats.dalle("polished_blackstone_slab", "bottom"));
        // une lumière douce devant l'écran la nuit
        m.poserSiVide(x0, y0 + 4, z0 + 3, "light[level=10,waterlogged=false]");
    }

    /** La place devant le QG : un grand cercle dallé de pierre polie, une rose des vents aux couleurs du QG. */
    private void place() {
        int cx = 0;
        int cz = 2;
        for (int dx = -11; dx <= 11; dx++) {
            for (int dz = -11; dz <= 11; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > 10.6) {
                    continue;
                }
                String s;
                if (d > 9.6) {
                    s = "stone_bricks";
                } else if (d > 8.8) {
                    s = BORD_INTERIEUR;
                } else if ((Math.abs(dx) == Math.abs(dz) || dx == 0 || dz == 0) && d < 7.5 && d > 1.5) {
                    s = (dx == 0 || dz == 0) ? "purpur_block" : BORD_EXTERIEUR;
                } else if (d <= 1.5) {
                    s = Etats.axe("pearlescent_froglight", 'y');
                } else {
                    double h = b.hasard(dx, 1, dz);
                    s = h < 0.55 ? "polished_diorite" : h < 0.85 ? "calcite" : "smooth_quartz";
                }
                m.poser(cx + dx, SOL, cz + dz, s);
            }
        }
    }

    /** Des chemins de terre battue vers chaque côté de l'île. */
    private void chemins() {
        for (int k = 0; k < 8; k++) {
            double a = Math.PI / 4 * k;
            for (double t = 10.5; t < RAYON_QG + 2; t += 0.5) {
                for (double w = -0.8; w <= 0.8; w += 0.8) {
                    int x = (int) Math.floor(Math.cos(a) * t - Math.sin(a) * w + 0.5);
                    int z = (int) Math.floor(Math.sin(a) * t + Math.cos(a) * w + 2.5);
                    if (m.est(x, SOL, z, "grass_block") && m.vide(x, SOL + 1, z)) {
                        m.poser(x, SOL, z, "dirt_path");
                    }
                }
            }
        }
    }

    /** Le QG : une maison à colombages de deux étages, toit lilas, fenêtres bleu ciel, lanternes et bannières. */
    private void batiment() {
        int xa = -QG_DEMI;
        int xb = QG_DEMI;
        int zf = QG_DEVANT;
        int zb = QG_FOND;
        String poteau = Etats.axe("stripped_dark_oak_log", 'y');
        String mur = "calcite";
        // sol et plafond
        p.boite(xa, SOL, zb, xb, SOL, zf, "spruce_planks");
        p.boite(xa, SOL + 5, zb, xb, SOL + 5, zf, "spruce_planks");
        // socle en pierre
        for (int x = xa; x <= xb; x++) {
            for (int z = zb; z <= zf; z++) {
                if (x == xa || x == xb || z == zb || z == zf) {
                    m.poser(x, SOL + 1, z, b.hasard(x, 3, z) < 0.3 ? "mossy_stone_bricks" : "stone_bricks");
                }
            }
        }
        // murs des deux étages
        p.murs(xa, SOL + 2, zb, xb, SOL + 4, zf, mur);
        p.murs(xa, SOL + 6, zb, xb, SOL + 8, zf, mur);
        // poutres : plancher de l'étage et haut des murs
        for (int y : new int[]{SOL + 5, SOL + 9}) {
            for (int x = xa; x <= xb; x++) {
                m.poser(x, y, zf, Etats.axe("stripped_dark_oak_log", 'x'));
                m.poser(x, y, zb, Etats.axe("stripped_dark_oak_log", 'x'));
            }
            for (int z = zb; z <= zf; z++) {
                m.poser(xa, y, z, Etats.axe("stripped_dark_oak_log", 'z'));
                m.poser(xb, y, z, Etats.axe("stripped_dark_oak_log", 'z'));
            }
        }
        // poteaux
        for (int x : new int[]{xa, -4, 4, xb}) {
            p.colonne(x, zf, SOL + 1, SOL + 8, poteau);
            p.colonne(x, zb, SOL + 1, SOL + 8, poteau);
        }
        for (int z : new int[]{zf, -12, zb}) {
            p.colonne(xa, z, SOL + 1, SOL + 8, poteau);
            p.colonne(xb, z, SOL + 1, SOL + 8, poteau);
        }
        // fenêtres (vitres bleu ciel reliées plus tard)
        String vitre = "light_blue_stained_glass_pane";
        for (int y : new int[]{SOL + 2, SOL + 6}) {
            for (int x : new int[]{-6, -5, -2, -1, 1, 2, 5, 6}) {
                if (y == SOL + 2 && Math.abs(x) <= 2) {
                    continue; // l'entrée, en bas
                }
                p.colonne(x, zf, y, y + 1, vitre);
            }
            for (int x : new int[]{-6, -5, -2, -1, 0, 1, 2, 5, 6}) {
                p.colonne(x, zb, y, y + 1, vitre);
            }
            for (int z : new int[]{-10, -9, -15, -14}) {
                p.colonne(xa, z, y, y + 1, vitre);
                p.colonne(xb, z, y, y + 1, vitre);
            }
        }
        // entrée : porte double, vitres de part et d'autre
        m.poser(-1, SOL + 1, zf, Etats.porte("dark_oak_door", "north", false, false, false));
        m.poser(-1, SOL + 2, zf, Etats.porte("dark_oak_door", "north", true, false, false));
        m.poser(0, SOL + 1, zf, Etats.porte("dark_oak_door", "north", false, true, false));
        m.poser(0, SOL + 2, zf, Etats.porte("dark_oak_door", "north", true, true, false));
        m.poser(1, SOL + 1, zf, poteau);
        m.poser(1, SOL + 2, zf, poteau);
        m.poser(-2, SOL + 1, zf, poteau);
        m.poser(-2, SOL + 2, zf, poteau);
        p.boite(-2, SOL + 3, zf, 1, SOL + 3, zf, Etats.axe("stripped_dark_oak_log", 'x'));
        p.boite(-2, SOL + 4, zf, 1, SOL + 4, zf, vitre);
        // auvent au-dessus de la porte, deux lanternes
        p.boite(-3, SOL + 4, zf + 1, 2, SOL + 4, zf + 2, Etats.dalle("dark_oak_slab", "top"));
        m.poser(-3, SOL + 1, zf + 2, "dark_oak_fence");
        m.poser(-3, SOL + 2, zf + 2, "dark_oak_fence");
        m.poser(-3, SOL + 3, zf + 2, "dark_oak_fence");
        m.poser(2, SOL + 1, zf + 2, "dark_oak_fence");
        m.poser(2, SOL + 2, zf + 2, "dark_oak_fence");
        m.poser(2, SOL + 3, zf + 2, "dark_oak_fence");
        m.poser(-2, SOL + 3, zf + 1, Etats.lanterne("lantern", true));
        m.poser(1, SOL + 3, zf + 1, Etats.lanterne("lantern", true));
        // jardinières sous les fenêtres de devant, aux deux étages
        for (int x : new int[]{-6, -5, 5, 6}) {
            m.poser(x, SOL + 1, zf + 1, Etats.trappe("spruce_trapdoor", "south", true, false));
            m.poser(x, SOL + 2, zf + 1, (x % 2 == 0) ? "potted_blue_orchid" : "potted_allium");
            m.poser(x, SOL + 5, zf + 1, Etats.trappe("spruce_trapdoor", "south", true, false));
            m.poser(x, SOL + 6, zf + 1, (x % 2 == 0) ? "potted_allium" : "potted_azure_bluet");
        }
        // des lanternes sous les débords du toit, aux quatre coins
        for (int x : new int[]{xa - 1, xb + 1}) {
            m.poser(x, SOL + 8, zf + 1, Etats.lanterne("lantern", true));
            m.poser(x, SOL + 8, zb - 1, Etats.lanterne("lantern", true));
        }
        // bannières de la façade (motifs posés une fois l'arène chargée)
        for (int x : new int[]{-3, 3}) {
            m.poser(x, SOL + 7, zf + 1, Etats.banniereMurale("light_blue", "south"));
            bannieres.add(new Banniere(x, SOL + 7, zf + 1, motifsQG()));
        }
        toit(xa, xb, zf, zb);
        cheminee(4, -14);
        interieur(xa, xb, zf, zb);
    }

    /** Les motifs des bannières du QG : un dégradé bleu ciel → lilas, comme le logo, et un rond blanc. */
    static List<String[]> motifsQG() {
        return List.of(new String[]{"magenta", "gradient"}, new String[]{"white", "circle"},
                new String[]{"light_blue", "border"});
    }

    /** Toit à deux pans, en purpur (lilas), pignons en bois sombre avec un œil-de-bœuf bleu ciel. */
    private void toit(int xa, int xb, int zf, int zb) {
        int y0 = SOL + 10;
        int etages = (zf - zb) / 2 + 1; // 6
        for (int i = 0; i < etages; i++) {
            for (int x = xa - 1; x <= xb + 1; x++) {
                m.poser(x, y0 + i, zf + 1 - i, Etats.escalier("purpur_stairs", "north", false));
                m.poser(x, y0 + i, zb - 1 + i, Etats.escalier("purpur_stairs", "south", false));
            }
        }
        int zr = (zf + zb) / 2;
        for (int x = xa - 1; x <= xb + 1; x++) {
            m.poser(x, y0 + etages - 1, zr, "purpur_block");
            m.poser(x, y0 + etages, zr, Etats.dalle("purpur_slab", "bottom"));
        }
        // sous-faces des débords : des escaliers renversés en bois sombre
        for (int x = xa - 1; x <= xb + 1; x++) {
            m.poserSiVide(x, y0 - 1, zf + 1, Etats.escalier("dark_oak_stairs", "south", true));
            m.poserSiVide(x, y0 - 1, zb - 1, Etats.escalier("dark_oak_stairs", "north", true));
        }
        // pignons
        for (int i = 0; i < etages; i++) {
            int y = y0 + i;
            for (int z = zb + i; z <= zf - i; z++) {
                for (int x : new int[]{xa, xb}) {
                    m.poser(x, y, z, "dark_oak_planks");
                }
            }
        }
        for (int x : new int[]{xa, xb}) {
            for (int[] q : new int[][]{{zr, y0 + 2}, {zr - 1, y0 + 2}, {zr + 1, y0 + 2}, {zr, y0 + 1}, {zr, y0 + 3}}) {
                m.poser(x, q[1], q[0], "light_blue_stained_glass");
            }
        }
        // l'intérieur du toit (combles) : vide, sauf une lumière
        m.poser(0, y0 + 2, zr, "light[level=12,waterlogged=false]");
    }

    private void cheminee(int x, int z) {
        p.colonne(x, z, SOL + 1, SOL + 18, "bricks");
        m.poser(x, SOL + 19, z, Etats.feuDeCamp(true, "north"));
    }

    /** Un peu de vie derrière les fenêtres : lumières chaudes, bibliothèques, la table de la radio. */
    private void interieur(int xa, int xb, int zf, int zb) {
        for (int x = xa + 1; x <= xb - 1; x++) {
            for (int z = zb + 1; z <= zf - 1; z++) {
                if (b.hasard(x, 1, z) < 0.5 && Math.abs(x) < 5 && z > zb + 2 && z < zf - 2) {
                    m.poser(x, SOL + 1, z, "light_blue_carpet");
                }
            }
        }
        for (int x = xa + 1; x <= xb - 1; x++) {
            if (Math.abs(x) > 2) {
                m.poser(x, SOL + 1, zb + 1, "bookshelf");
                m.poser(x, SOL + 2, zb + 1, x % 2 == 0 ? "bookshelf" : "chiseled_bookshelf");
            }
        }
        // la table de la radio : tonneaux et un pupitre
        m.poser(-5, SOL + 1, -9, Etats.tourne("barrel", "up"));
        m.poser(-5, SOL + 1, -10, "note_block");
        m.poser(-5, SOL + 2, -9, "lantern[hanging=false,waterlogged=false]");
        m.poser(5, SOL + 1, -9, "crafting_table");
        m.poser(5, SOL + 1, -10, Etats.tourne("barrel", "up"));
        for (int[] q : new int[][]{{-3, -10}, {3, -10}, {-3, -14}, {3, -14}, {0, -12}}) {
            m.poser(q[0], SOL + 4, q[1], Etats.lanterne("lantern", true));
            m.poser(q[0], SOL + 8, q[1], Etats.lanterne("lantern", true));
        }
        // une lumière franche dans chaque pièce : les fenêtres s'allument au crépuscule
        for (int[] q : new int[][]{{-5, -9}, {5, -9}, {-5, -15}, {5, -15}, {0, -9}, {0, -15}}) {
            m.poserSiVide(q[0], SOL + 3, q[1], "light[level=15,waterlogged=false]");
            m.poserSiVide(q[0], SOL + 7, q[1], "light[level=15,waterlogged=false]");
        }
        // à l'étage : un lit, un bureau, des fleurs
        m.poser(-5, SOL + 6, -14, "light_blue_bed[facing=north,occupied=false,part=head]");
        m.poser(-5, SOL + 6, -13, "light_blue_bed[facing=north,occupied=false,part=foot]");
        m.poser(5, SOL + 6, -15, "bookshelf");
        m.poser(4, SOL + 6, -15, "bookshelf");
        m.poser(5, SOL + 6, -9, "potted_cherry_sapling");
    }

    // ════════════════════════════════════════════════════════════
    //  Le mât de la radio
    // ════════════════════════════════════════════════════════════

    /** Un mât en treillis rayé rouge et blanc (comme les antennes de radio), une parabole, un feu au sommet. */
    private void mat() {
        int x0 = MAT_X;
        int z0 = MAT_Z;
        // socle
        p.boite(x0 - 2, SOL, z0 - 2, x0 + 2, SOL, z0 + 2, "polished_andesite");
        p.boite(x0 - 1, SOL + 1, z0 - 1, x0 + 1, SOL + 1, z0 + 1, "polished_andesite");
        int haut = MAT_HAUT - 8;
        for (int y = SOL + 2; y <= haut; y++) {
            boolean rouge = ((y - SOL - 2) / 4) % 2 == 0;
            String coin = rouge ? "red_nether_brick_wall" : "diorite_wall";
            for (int[] c : new int[][]{{-1, -1}, {-1, 1}, {1, -1}, {1, 1}}) {
                m.poser(x0 + c[0], y, z0 + c[1], coin);
            }
            // entretoises tous les 4 blocs
            if ((y - SOL - 2) % 4 == 3) {
                for (int[] c : new int[][]{{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) {
                    m.poser(x0 + c[0], y, z0 + c[1], "iron_bars");
                }
            }
        }
        // plateforme, puis l'antenne (barres de l'End, lumineuses) et le feu
        p.boite(x0 - 1, haut + 1, z0 - 1, x0 + 1, haut + 1, z0 + 1, Etats.dalle("polished_andesite_slab", "bottom"));
        m.poser(x0, haut + 1, z0, "polished_andesite");
        for (int y = haut + 2; y <= MAT_HAUT - 2; y++) {
            m.poser(x0, y, z0, ((y - haut) % 3 == 0) ? "red_nether_brick_wall" : "diorite_wall");
        }
        m.poser(x0, MAT_HAUT - 1, z0, "redstone_lamp[lit=true]");
        m.poser(x0, MAT_HAUT, z0, Etats.tige("waxed_lightning_rod", "up"));
        for (String f : new String[]{"north", "south", "east", "west"}) {
            m.poser(x0 + Etats.dx(f), haut + 2, z0 + Etats.dz(f), Etats.tige("end_rod", f));
        }
        // la parabole, tournée vers la place
        int py = SOL + 22;
        int pz = z0 + 3;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (Math.abs(dx) + Math.abs(dy) < 2) {
                    m.poser(x0 + dx, py + dy, pz, "smooth_quartz");
                } else {
                    m.poser(x0 + dx, py + dy, pz, Etats.dalle("smooth_quartz_slab", "bottom"));
                }
            }
        }
        m.poser(x0, py, pz - 1, "iron_bars");
        m.poser(x0, py, pz - 2, "iron_bars");
        m.poser(x0, py, pz + 1, Etats.tige("end_rod", "south"));
    }

    // ════════════════════════════════════════════════════════════
    //  L'enseigne LEQG
    // ════════════════════════════════════════════════════════════

    /**
     * L'enseigne : « LEQG » en lettres lumineuses (lanternes de mer derrière du verre teinté, du bleu ciel au lilas,
     * comme le dégradé du logo) sur un ciel de nuit étoilé qui s'éclaircit vers des nuages, comme l'icône du serveur.
     * Lisible des deux côtés : derrière, les lettres sont tracées à l'envers pour se lire de l'autre côté.
     */
    private void enseigne() {
        String mot = "LEQG";
        int larg = Police.largeur(mot);
        int x0 = -larg / 2; // première colonne (à gauche pour qui regarde vers le nord)
        int xa = x0 - 2;
        int xb = x0 + larg + 1;
        int yHautLettres = ENSEIGNE_HAUT - 2;
        int z = ENSEIGNE_Z;
        // le panneau : trois épaisseurs (ciel devant, cœur sombre, ciel derrière)
        for (int x = xa; x <= xb; x++) {
            for (int y = ENSEIGNE_BAS; y <= ENSEIGNE_HAUT; y++) {
                m.poser(x, y, z - 1, ciel(x, y));
                m.poser(x, y, z - 2, "black_concrete");
                m.poser(x, y, z - 3, ciel(-x, y));
            }
        }
        // cadre en bois sombre et deux grands poteaux
        for (int x = xa - 1; x <= xb + 1; x++) {
            for (int dz = 1; dz <= 3; dz++) {
                m.poser(x, ENSEIGNE_BAS - 1, z - dz, Etats.axe("stripped_dark_oak_log", 'x'));
                m.poser(x, ENSEIGNE_HAUT + 1, z - dz, Etats.axe("stripped_dark_oak_log", 'x'));
            }
        }
        for (int y = ENSEIGNE_BAS - 1; y <= ENSEIGNE_HAUT + 1; y++) {
            for (int dz = 1; dz <= 3; dz++) {
                m.poser(xa - 1, y, z - dz, Etats.axe("stripped_dark_oak_log", 'y'));
                m.poser(xb + 1, y, z - dz, Etats.axe("stripped_dark_oak_log", 'y'));
            }
        }
        for (int x : new int[]{xa - 1, xb + 1}) {
            p.colonne(x, z - 2, SOL + 1, ENSEIGNE_BAS - 2, Etats.axe("stripped_dark_oak_log", 'y'));
            m.poser(x, SOL + 1, z - 1, Etats.escalier("dark_oak_stairs", "north", false));
            m.poser(x, SOL + 1, z - 3, Etats.escalier("dark_oak_stairs", "south", false));
            m.poser(x, ENSEIGNE_HAUT + 2, z - 2, Etats.lanterne("lantern", false));
        }
        // les lettres : devant (lisibles du sud) et derrière (lisibles du nord)
        Police.pourChaqueBloc(mot, (col, ligne, lettre) -> {
            int y = yHautLettres - ligne;
            String verre = degrade(col, larg, y);
            m.poser(x0 + col, y, z - 1, "sea_lantern");
            m.poser(x0 + col, y, z, verre);
            int xd = x0 + larg - 1 - col; // derrière : à l'envers
            m.poser(xd, y, z - 3, "sea_lantern");
            m.poser(xd, y, z - 4, verre);
        });
    }

    /** Le verre d'une colonne des lettres : du bleu ciel (L) au lilas (G). */
    static String degrade(int col, int largeur, int y) {
        double t = (double) col / Math.max(1, largeur - 1);
        boolean pair = ((col + y) & 1) == 0;
        String c;
        if (t < 0.34) {
            c = "light_blue";
        } else if (t < 0.52) {
            c = pair ? "light_blue" : "purple";
        } else if (t < 0.8) {
            c = "purple";
        } else {
            c = pair ? "purple" : "magenta";
        }
        return c + "_stained_glass";
    }

    /**
     * Le ciel de nuit du panneau, comme l'icône du serveur : nuit profonde en haut (obsidienne), bleu-violet du
     * crépuscule, lavande, des nuages en bas, quelques étoiles. Les passages d'une couleur à l'autre sont tramés
     * régulièrement (pas de bruit au hasard).
     */
    private String ciel(int x, int y) {
        int ligne = y - ENSEIGNE_BAS; // 0 en bas
        int h = ENSEIGNE_HAUT - ENSEIGNE_BAS;
        double t = (double) ligne / h; // 0 en bas, 1 en haut
        double s = b.hasard(x, y, 41);
        if (t > 0.42 && s < 0.05) {
            return s < 0.012 ? "sea_lantern" : "white_concrete";
        }
        if (ligne <= 1) {
            double n = b.lisse(x * 1.0, y * 3.0, 2.5);
            if (ligne == 0 ? n > 0.25 : n > 0.55) {
                return n > 0.6 ? "white_wool" : "light_gray_wool";
            }
        }
        // trame de Bayer 2 × 2 pour passer d'une couleur à l'autre
        int[] bayer = {0, 2, 3, 1};
        double seuil = (bayer[(Math.floorMod(x, 2)) + 2 * (Math.floorMod(y, 2))] + 0.5) / 4.0;
        String[] bandes = {"light_blue_terracotta", "blue_terracotta", "obsidian"};
        double pos = t * (bandes.length - 1) * 1.15; // un peu plus de nuit que de crépuscule
        int i = (int) Math.floor(pos);
        if (i >= bandes.length - 1) {
            return bandes[bandes.length - 1];
        }
        double f = pos - i;
        // seulement la fin de chaque bande est tramée (des aplats francs, des passages doux)
        double fond = Math.max(0, (f - 0.55) / 0.45);
        return fond > seuil ? bandes[i + 1] : bandes[i];
    }

    // ════════════════════════════════════════════════════════════
    //  Le podium
    // ════════════════════════════════════════════════════════════

    /** Trois marches de quartz et de purpur, coiffées d'or, de fer et de cuivre. */
    private void podium() {
        int z1 = -2;
        int z2 = 0;
        marche(-1, 1, z1, z2, 3, "gold_block");
        marche(-4, -2, z1, z2, 2, "iron_block");
        marche(2, 4, z1, z2, 1, "waxed_copper_block");
        // des bannières de chaque côté
        for (int x : new int[]{-6, 6}) {
            m.poser(x, SOL + 1, z2, "polished_andesite");
            m.poser(x, SOL + 2, z2, Etats.banniere("light_blue", 0));
            bannieres.add(new Banniere(x, SOL + 2, z2, motifsQG()));
        }
    }

    private void marche(int xa, int xb, int z1, int z2, int hauteur, String dessus) {
        for (int y = SOL + 1; y < SOL + hauteur; y++) {
            for (int x = xa; x <= xb; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean bord = x == xa || x == xb;
                    m.poser(x, y, z, bord ? "quartz_pillar[axis=y]" : "purpur_block");
                }
            }
        }
        p.boite(xa, SOL + hauteur, z1, xb, SOL + hauteur, z2, dessus);
    }

    // ════════════════════════════════════════════════════════════
    //  Décors de l'île du QG
    // ════════════════════════════════════════════════════════════

    private void decorsDuQG() {
        // lampadaires autour de la place
        for (int k = 0; k < 10; k++) {
            double a = Math.PI * 2 * k / 10 + Math.PI / 10;
            int x = (int) Math.round(Math.cos(a) * 11.5);
            int z = 2 + (int) Math.round(Math.sin(a) * 11.5);
            if ((z < -6 && Math.abs(x) <= QG_DEMI + 1) || (z > 8 && Math.abs(x) <= 3)) {
                continue; // ni devant le QG, ni dans la vue du public sur le podium
            }
            if (m.vide(x, SOL + 1, z)) {
                Decor.lampadaire(m, x, SOL, z, 3, "dark_oak");
            }
        }
        // des massifs de fleurs le long de la façade
        for (int x = -QG_DEMI; x <= QG_DEMI; x++) {
            if (Math.abs(x) <= 3) {
                continue;
            }
            int z = QG_DEVANT + 2;
            if (m.est(x, SOL, z, "grass_block")) {
                if (x % 3 == 0) {
                    Decor.fleurHaute(m, x, SOL, z, "lilac");
                } else {
                    m.poserSiVide(x, SOL + 1, z, x % 2 == 0 ? "allium" : "blue_orchid");
                }
            }
        }
        // cerisiers et buissons sur les côtés de l'île
        int[][] arbres = {{-19, 4}, {20, 3}, {-13, 16}, {14, 15}, {22, -18}, {-21, -4}};
        for (int i = 0; i < arbres.length; i++) {
            int[] a = arbres[i];
            if (m.est(a[0], SOL, a[1], "grass_block")) {
                Decor.cerisier(m, b, a[0], SOL, a[1], 1 + (i % 2));
            }
        }
        int[][] buissons = {{-16, 11}, {17, 9}, {-9, 20}, {9, 21}, {22, -7}, {-24, 2}};
        for (int[] q : buissons) {
            if (m.est(q[0], SOL, q[1], "grass_block")) {
                Decor.buisson(m, b, q[0], SOL, q[1], 1.6);
            }
        }
        // bancs tournés vers la place
        Decor.banc(m, -6, SOL, 14, "north", "dark_oak");
        Decor.banc(m, 5, SOL, 14, "north", "dark_oak");
        // de l'herbe et des fleurs partout ailleurs
        for (int x = -RAYON_QG - 4; x <= RAYON_QG + 4; x++) {
            for (int z = -RAYON_QG - 9; z <= RAYON_QG + 1; z++) {
                Decor.fleurir(m, b, x, SOL, z, 0.10, 0.22);
            }
        }
        // de la lumière la nuit sur la place (invisible)
        for (int[] q : new int[][]{{-6, 2}, {6, 2}, {0, 8}, {-9, -3}, {9, -3}}) {
            m.poserSiVide(q[0], SOL + 4, q[1], "light[level=13,waterlogged=false]");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Pas japonais et nuages
    // ════════════════════════════════════════════════════════════

    /** Quelques îlots moussus flottants (pas japonais) entre l'île du QG et une île de l'anneau. */
    private void pasJaponais(int[] c) {
        double d = Math.sqrt((double) c[0] * c[0] + (double) c[1] * c[1]);
        double ux = c[0] / d;
        double uz = c[1] / d;
        int k = 0;
        for (double t = RAYON_QG + 5; t < d - 20; t += 6) {
            int x = (int) Math.round(ux * t);
            int z = (int) Math.round(uz * t) - 1;
            int y = SOL - 1 + (k % 2 == 0 ? 0 : -1);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    double dd = dx * dx + dz * dz;
                    if (dd > 4.6 || !m.vide(x + dx, y, z + dz)) {
                        continue;
                    }
                    m.poser(x + dx, y, z + dz, dd <= 1 || b.hasard(x + dx, y, z + dz) < 0.5 ? "moss_block" : "mossy_cobblestone");
                    if (dd <= 2) {
                        m.poser(x + dx, y - 1, z + dz, dd == 0 ? "tuff" : "cobblestone");
                    }
                    if (dd == 0) {
                        m.poser(x + dx, y - 2, z + dz, "tuff");
                        Ile.stalactite(m, x + dx, y - 3, z + dz, 2);
                    }
                    if (dd > 1 && b.hasard(x + dx, y - 1, z + dz) < 0.4) {
                        m.poserSiVide(x + dx, y - 1, z + dz, "hanging_roots[waterlogged=false]");
                    }
                }
            }
            if (k++ % 2 == 1) {
                Decor.lampadaire(m, x, y, z, 1, "dark_oak");
            } else {
                m.poserSiVide(x, y + 1, z, b.hasard(x, y, z) < 0.5 ? "moss_carpet" : "blue_orchid");
            }
        }
    }

    /**
     * Une mer de nuages sous les îles (jamais juste dessous : sans le ciel au-dessus, ils seraient tout sombres), et
     * quelques nuages plus haut, loin des parcelles.
     */
    private void nuages(int r) {
        int e = r + 70;
        int y = SOL - 32;
        for (int x = -e; x <= e; x++) {
            for (int z = -e; z <= e; z++) {
                double n = b.fractal(x, z, 30, 3);
                if (n <= 0.555 || sousUneIle(x, z, y + 3)) {
                    continue;
                }
                m.poser(x, y, z, n > 0.62 ? "white_wool" : "white_concrete_powder");
                if (n > 0.625) {
                    m.poser(x, y + 1, z, "white_wool");
                }
                if (n > 0.68) {
                    m.poser(x, y + 2, z, "white_wool");
                }
                if (n > 0.74) {
                    m.poser(x, y + 3, z, "white_wool");
                }
            }
        }
        // nuages hauts, au-delà de l'anneau
        for (int k = 0; k < 7; k++) {
            double a = Math.PI * 2 * k / 7 + 0.4;
            int cx = (int) Math.round(Math.cos(a) * (r + 34));
            int cz = (int) Math.round(Math.sin(a) * (r + 34));
            int yy = SOL + 38 + (int) (b.hasard(k, 2, 3) * 14);
            for (int dx = -9; dx <= 9; dx++) {
                for (int dz = -6; dz <= 6; dz++) {
                    double n = b.lisse(cx + dx, cz + dz, 4.0);
                    double dd = (dx * dx) / 81.0 + (dz * dz) / 36.0;
                    if (dd < 0.9 && n > 0.35) {
                        m.poser(cx + dx, yy, cz + dz, "white_wool");
                        if (dd < 0.4) {
                            m.poser(cx + dx, yy + 1, cz + dz, "white_wool");
                        }
                    }
                }
            }
        }
    }

    /** Y a-t-il une île au-dessus de cette colonne (entre {@code y} et le sol des îles) ? */
    private boolean sousUneIle(int x, int z, int y) {
        if (Math.abs(x) > 110 || Math.abs(z) > 110) {
            return false;
        }
        for (int yy = SOL + 1; yy >= y; yy--) {
            if (!m.vide(x, yy, z)) {
                return true;
            }
        }
        return false;
    }
}
