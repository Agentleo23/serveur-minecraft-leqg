package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Nuage;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * La carte du Build Battle, « le QG dans les nuages » (logique pure, testée) : au centre, une grande île avec le QG des
 * potes ({@link BatimentQG} : une maison chaleureuse à colombages et au toit lilas, son pignon et son balcon fleuri),
 * le mât de la radio rayé rouge et blanc et le talkie-walkie géant des joueurs ({@link RadioQG}), l'enseigne « LEQG »
 * sur un ciel de nuit, comme l'icône du serveur, portée par deux pylônes ({@link EnseigneQG}), le podium et la place où
 * l'on se retrouve pour les résultats. Autour, sur un anneau, une île par bâtisseur avec sa parcelle (un sol plat,
 * bordé de blanc et de lilas, des lanternes aux coins) ; les places libres de l'anneau sont des jardins suspendus
 * (cerisiers, lilas, étang). Une mer de nuages en boules s'étend dessous. Au-dessus des parcelles : rien, pour que les
 * constructions ressortent.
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
    static final int ENSEIGNE_HAUT = SOL + 35;
    /** Le mât de la radio. */
    static final int MAT_X = -17;
    static final int MAT_Z = -12;
    static final int MAT_HAUT = SOL + 42;
    /**
     * Le talkie-walkie géant (la radio du QG), de l'autre côté de la place, assez loin du QG pour ne pas le cacher et,
     * vu de la place, à droite de l'enseigne.
     */
    static final int TALKIE_X = 16;
    static final int TALKIE_Z = -6;
    /** Les fleurs de spores (leurs particules coûtent cher aux petits PC) : quelques-unes, sous l'île du QG seulement. */
    static final int SPORES = 6;
    /** Le podium : les trois marches (x de début, hauteur), de 5 blocs de large, de z = -2 à 0. */
    static final int[][] MARCHES = {{-2, 3}, {-7, 2}, {3, 1}};
    static final int PODIUM_Z1 = -2;
    static final int PODIUM_Z2 = 0;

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
                ileParcelle(pc, c);
            } else {
                jardins.add(i);
                jardin(i, c[0], c[1]);
            }
        }
        ileDuQG();
        nuages(r);
        m.relier();
        // la bordure du monde, bien au-delà de ce qu'on voit (sinon son mur bleuté se voit depuis les parcelles) ; les
        // joueurs sont gardés sur leur parcelle par le jeu, pas par elle
        double demi = BORDURE_DEMI;
        double carteDemi = r + TAILLE / 2.0 + Parcelle.MARGE_VOTE + 4;
        PlanArene.Point publicPt = new PlanArene.Point(0.5, SOL + 1, 11.5, 180f, -18f);
        List<PlanArene.Point> podium = new ArrayList<>();
        for (int[] mq : MARCHES) {
            podium.add(new PlanArene.Point(mq[0] + 2.5, SOL + mq[1] + 1, -0.5, 0f, 0f));
        }
        PlanArene.Point spectateurs = new PlanArene.Point(0.5, SOL + 9, 17.5, 180f, 18f);
        return new Carte(m, parcelles, jardins, publicPt, List.copyOf(podium), spectateurs, 2 * demi,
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
    /** Rayon des coins arrondis de l'île d'une parcelle, et ses grands lobes (vers l'extérieur de l'anneau). */
    static final double COIN = 7;
    static final double LOBES = 9;

    private void ileParcelle(Parcelle pc, int[] c) {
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
        // l'île : un carré aux coins bien arrondis, toujours plein jusqu'à REBORD blocs au-delà de la bordure (l'eau
        // posée au bord de la parcelle cherche une pente à 4 blocs au plus ; si le vide était si près, elle ne
        // coulerait que vers lui, et le jeu l'arrête au bord, au lieu de s'étaler dans la parcelle), et de grands
        // lobes vers l'extérieur de l'anneau (jamais vers le QG ni vers les voisins)
        double demi = TAILLE / 2.0 + 2 + REBORD + 0.5;
        double d = Math.hypot(c[0], c[1]);
        Ile.Forme forme = Ile.arrondie(b, pc.centreX(), pc.centreZ(), demi, COIN, 1.5, LOBES, c[0] / d, c[1] / d);
        int e = (int) Math.ceil(demi + LOBES + 2 - TAILLE / 2.0 - 2);
        Ile.dessiner(m, b, forme, x1 - e, z1 - e, x2 + e, z2 + e, SOL, 26, 1.3, true);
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
        Ile.dessiner(m, b, forme, cx - e, cz - e, cx + e, cz + e, SOL, 22, 1.2, true);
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
                    m.effacer(ex + dx, SOL + 1, ez + dz);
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
        EnseigneQG enseigne = new EnseigneQG(m, p, b, bannieres);
        // l'île ronde, et deux avancées à l'arrière sous les pylônes de l'enseigne
        int xg = enseigne.x0 + enseigne.uMin - 1;
        int xd = enseigne.x0 + enseigne.uMax + 1;
        Ile.Forme forme = Ile.union(Ile.ronde(b, 0.5, QG_CENTRE_Z, RAYON_QG, 2.5),
                Ile.ronde(b, xg + 0.5, ENSEIGNE_Z - 1.5, 6.5, 1.0), Ile.ronde(b, xd + 0.5, ENSEIGNE_Z - 1.5, 6.5, 1.0));
        int e = RAYON_QG + 5;
        int cz = (int) Math.floor(QG_CENTRE_Z);
        Ile.dessiner(m, b, forme, -e, cz - e, e, cz + e, SOL, 28, 1.0, true);
        chemins();
        new BatimentQG(m, p, b, bannieres).dessiner();
        new RadioQG(m, p).dessiner();
        enseigne.dessiner();
        podium();
        decorsDuQG();
        lanternesSousLIle(0.5, QG_CENTRE_Z, RAYON_QG - 3, 14);
        spores();
    }

    /** Des lanternes qui pendent sous le bord d'une île, au bout de chaînes. */
    private void lanternesSousLIle(double cx, double cz, double rayon, int nombre) {
        for (int k = 0; k < nombre; k++) {
            double a = Math.PI * 2 * k / nombre + 0.2;
            int x = (int) Math.floor(cx + Math.cos(a) * rayon);
            int z = (int) Math.floor(cz + Math.sin(a) * rayon);
            int y = dessousDeLIle(x, z);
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

    /** Le premier bloc vide sous la roche d'une île, dans cette colonne (SOL - 40 s'il n'y a pas d'île). */
    private int dessousDeLIle(int x, int z) {
        int y = SOL - 1;
        while (y > SOL - 40 && !m.vide(x, y, z)) {
            y--;
        }
        return y;
    }

    /** Quelques fleurs de spores sous l'île du QG, près du milieu (pas plus de {@link #SPORES}). */
    private void spores() {
        int n = 0;
        for (int k = 0; k < 12 && n < SPORES; k++) {
            double a = Math.PI * 2 * k / 12 + 0.5;
            double rr = 4 + (k % 3) * 3;
            int x = (int) Math.floor(0.5 + Math.cos(a) * rr);
            int z = (int) Math.floor(QG_CENTRE_Z + Math.sin(a) * rr);
            int y = dessousDeLIle(x, z);
            if (y > SOL - 40 && y < SOL - 1 && m.vide(x, y, z)) {
                m.poser(x, y, z, "spore_blossom");
                n++;
            }
        }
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

    /** Les motifs des bannières du QG : un dégradé bleu ciel → lilas, comme le logo, et un rond blanc. */
    static List<String[]> motifsQG() {
        return List.of(new String[]{"magenta", "gradient"}, new String[]{"white", "circle"},
                new String[]{"light_blue", "border"});
    }

    // ════════════════════════════════════════════════════════════
    //  Le podium
    // ════════════════════════════════════════════════════════════

    /** Le dessus de chaque marche : or, blanc, cuivre. */
    static final String[] DESSUS = {"gold_block", "white_concrete", "waxed_copper_block"};

    /**
     * Trois marches de 5 blocs : montants de quartz, cœur lilas (purpur), dessus d'or, de béton blanc et de cuivre ; sur
     * le bord avant de chaque dessus, son rang en points lumineux (1, 2, 3) ; devant, une marche d'escaliers de quartz
     * pour monter ; de part et d'autre, deux lampadaires de chêne noir.
     */
    private void podium() {
        for (int i = 0; i < MARCHES.length; i++) {
            marche(MARCHES[i][0], MARCHES[i][1], DESSUS[i], i + 1);
        }
        for (int x : new int[]{-9, 9}) {
            Decor.lampadaire(m, x, SOL, PODIUM_Z2, 4, "dark_oak");
        }
    }

    private void marche(int xa, int hauteur, String dessus, int rang) {
        int xb = xa + 4;
        for (int y = SOL + 1; y < SOL + hauteur; y++) {
            for (int x = xa; x <= xb; x++) {
                for (int z = PODIUM_Z1; z <= PODIUM_Z2; z++) {
                    boolean bord = x == xa || x == xb;
                    m.poser(x, y, z, bord ? "quartz_pillar[axis=y]" : "purpur_block");
                }
            }
        }
        p.boite(xa, SOL + hauteur, PODIUM_Z1, xb, SOL + hauteur, PODIUM_Z2, dessus);
        // le rang : 1, 2 ou 3 points lumineux sur le bord avant du dessus
        int[] pts = switch (rang) {
            case 1 -> new int[]{2};
            case 2 -> new int[]{1, 3};
            default -> new int[]{0, 2, 4};
        };
        for (int k : pts) {
            m.poser(xa + k, SOL + hauteur, PODIUM_Z2, Etats.axe("pearlescent_froglight", 'y'));
        }
        // une marche d'escaliers devant (sauf pour la plus basse : elle est déjà une marche)
        if (hauteur >= 2) {
            for (int x = xa; x <= xb; x++) {
                m.poser(x, SOL + 1, PODIUM_Z2 + 1, Etats.escalier("quartz_stairs", "north", false));
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Décors de l'île du QG
    // ════════════════════════════════════════════════════════════

    private void decorsDuQG() {
        // lampadaires autour de la place (pas trop près de ceux du podium)
        for (int k = 0; k < 10; k++) {
            double a = Math.PI * 2 * k / 10 + Math.PI / 10;
            int x = (int) Math.round(Math.cos(a) * 11.5);
            int z = 2 + (int) Math.round(Math.sin(a) * 11.5);
            if ((z < -6 && Math.abs(x) <= QG_DEMI + 1) || (z > 8 && Math.abs(x) <= 3)) {
                continue; // ni devant le QG, ni dans la vue du public sur le podium
            }
            if (Math.abs(Math.abs(x) - 9) + Math.abs(z - PODIUM_Z2) < 5) {
                continue; // les lampadaires du podium sont là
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
        // cerisiers et buissons sur les côtés de l'île (loin du talkie et des pylônes de l'enseigne)
        int[][] arbres = {{-19, 4}, {20, 3}, {-13, 16}, {14, 15}, {24, -15}, {-21, -4}};
        for (int i = 0; i < arbres.length; i++) {
            int[] a = arbres[i];
            if (m.est(a[0], SOL, a[1], "grass_block")) {
                Decor.cerisier(m, b, a[0], SOL, a[1], 1 + (i % 2));
            }
        }
        int[][] buissons = {{-16, 11}, {17, 9}, {-9, 20}, {9, 21}, {24, 1}, {-24, 2}};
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
    //  Les nuages
    // ════════════════════════════════════════════════════════════

    /** Hauteur du fond de la mer de nuages. */
    static final int NUAGES_Y = SOL - 38;

    /**
     * Une mer de nuages en boules sous les îles (jamais juste dessous : sans le ciel au-dessus, ils seraient tout
     * sombres), et quelques gros nuages plus haut, loin des parcelles. Moins de nuages, mais plus gros : chacun est un
     * amas de boules (une grosse au milieu, des plus petites autour).
     */
    private void nuages(int r) {
        Map<Long, Boolean> sousIle = new HashMap<>();
        Nuage.Exclusion exclusion = (x, z) -> sousIle.computeIfAbsent(((long) x << 32) ^ (z & 0xffffffffL),
                k -> sousUneIle(x, z, NUAGES_Y + 1));
        int e = r + 70;
        int pas = 30;
        for (int gx = -e; gx <= e; gx += pas) {
            for (int gz = -e; gz <= e; gz += pas) {
                if (b.hasard(gx, 501, gz) < 0.4) {
                    continue;
                }
                double cx = gx + (b.hasard(gx, 502, gz) - 0.5) * pas * 0.6;
                double cz = gz + (b.hasard(gx, 503, gz) - 0.5) * pas * 0.6;
                Nuage n = amas(cx, cz, NUAGES_Y, 1.0, gx * 31 + gz);
                // un nuage passé en bonne partie sous une île n'est pas posé (il resterait des bouts coupés)
                if (n.partExclue(exclusion) <= 0.1) {
                    n.poser(m, exclusion);
                }
            }
        }
        // nuages hauts, au-delà de l'anneau : deux ou trois boules empilées
        for (int k = 0; k < 7; k++) {
            double a = Math.PI * 2 * k / 7 + 0.4;
            double cx = Math.cos(a) * (r + 42);
            double cz = Math.sin(a) * (r + 42);
            int yy = SOL + 38 + (int) (b.hasard(k, 2, 3) * 14);
            Nuage n = new Nuage();
            n.ajouter(new Nuage.Boule(cx, cz, yy, 10, 7, 3.2));
            n.ajouter(new Nuage.Boule(cx + 4 + b.hasard(k, 4, 1) * 3, cz - 1, yy + 1, 6, 5, 3.4));
            if (b.hasard(k, 6, 1) < 0.6) {
                n.ajouter(new Nuage.Boule(cx - 5, cz + 1.5, yy, 5.5, 4.5, 2.4));
            }
            n.poser(m, (x, z) -> false);
        }
    }

    /** Un amas de boules : une grosse au milieu, trois à cinq plus petites autour, à fond plat. */
    private Nuage amas(double cx, double cz, int base, double echelle, int sel) {
        Nuage n = new Nuage();
        double rx = (8 + b.hasard(sel, 1, 7) * 4) * echelle;
        double rz = (6.5 + b.hasard(sel, 2, 7) * 3.5) * echelle;
        n.ajouter(new Nuage.Boule(cx, cz, base, rx, rz, 4.5 + b.hasard(sel, 3, 7) * 2));
        int autour = 3 + (int) (b.hasard(sel, 4, 7) * 3);
        for (int k = 0; k < autour; k++) {
            double a = Math.PI * 2 * (k + b.hasard(sel, 5, k)) / autour;
            double d = 0.65 + b.hasard(sel, 6, k) * 0.3;
            double sx = cx + Math.cos(a) * rx * d;
            double sz = cz + Math.sin(a) * rz * d;
            double r = (4 + b.hasard(sel, 8, k) * 3) * echelle;
            n.ajouter(new Nuage.Boule(sx, sz, base, r, r * (0.8 + b.hasard(sel, 9, k) * 0.3),
                    2.5 + b.hasard(sel, 10, k) * 2));
        }
        return n;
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
