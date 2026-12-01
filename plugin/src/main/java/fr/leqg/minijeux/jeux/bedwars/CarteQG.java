package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Repere;
import fr.leqg.minijeux.monde.Toile;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Une carte du BedWars dessinée par le code (logique pure, testée) : ses bases, ses générateurs, ses zones protégées.
 * Cette classe dessine aussi la carte « QG » ({@link #dessiner}) ; les autres sont dans {@link CarteCamping} et
 * {@link CarteFestival}. Sur le QG : une base flottante par équipe, chacune une cour (le lit au centre, à découvert, la
 * forge, le marchand, la table des améliorations) devant un petit QG à sa couleur avec son mât radio, une
 * île aux diamants à côté de chaque base, et au centre le grand QG des LEQG : une tour au ciel de nuit avec « QG » en
 * lettres lumineuses (bleu ciel puis lilas, les couleurs du logo) sur ses quatre faces, une grande antenne de radio, et
 * les émeraudes dans la salle du bas. Les bases sont placées en cercle autour du centre, autant que d'équipes (1 à 6),
 * toutes à la même distance : la carte est juste pour tout le monde.
 */
public final class CarteQG {

    /** Hauteur du dessus des îles (on marche à SOL + 1). */
    public static final int SOL = 64;
    /** Sous cette hauteur, on est tombé dans le vide. */
    public static final int Y_VIDE = SOL - 26;
    /** Plus bas et plus haut blocs qu'un joueur peut poser. */
    public static final int Y_POSE_MIN = SOL - 12;
    public static final int Y_POSE_MAX = SOL + 24;
    /** Distance des îles aux diamants au centre. */
    static final int RAYON_DIAMANTS = 33;

    /** Une position de la carte (le milieu d'un bloc pour un point d'apparition). */
    public record Point(double x, double y, double z, float yaw, float pitch) {
    }

    /** Un bloc de la carte. */
    public record Bloc(int x, int y, int z) {
    }

    /**
     * La base d'une équipe.
     *
     * @param apparition   où ses joueurs apparaissent (face au centre)
     * @param attente      où un joueur mort attend sa réapparition (vue sur sa base)
     * @param tete         la tête du lit
     * @param pied         le pied du lit
     * @param forge        où tombent le fer, l'or (et les émeraudes de la forge)
     * @param marchand     où se tient le marchand (la boutique)
     * @param intendant    où se tient l'intendant (les améliorations)
     * @param centreIle    le milieu de l'île (pour la source de soins)
     */
    public record Base(Equipe equipe, Point apparition, Point attente, Bloc tete, Bloc pied, Point forge,
                       Point marchand, Point intendant, Point centreIle, double rayonIle) {
    }

    /** Un générateur d'une île (diamants) ou du centre (émeraudes). */
    public record Gen(Ressource ressource, Point point) {
    }

    private final CarteBedWars type;
    private final String emeraudes;
    private final Toile toile;
    private final List<Base> bases;
    private final List<Gen> generateurs;
    private final Point spectateurs;
    private final double demiCote;
    private final List<Terrain.Zone> zones;
    private final int rayonBases;

    /**
     * @param emeraudes où sont les émeraudes, pour les règles annoncées au départ (« au QG du centre »)
     */
    CarteQG(CarteBedWars type, String emeraudes, Toile toile, List<Base> bases, List<Gen> generateurs, Point spectateurs,
            double demiCote, List<Terrain.Zone> zones, int rayonBases) {
        this.type = type;
        this.emeraudes = emeraudes;
        this.toile = toile;
        this.bases = List.copyOf(bases);
        this.generateurs = List.copyOf(generateurs);
        this.spectateurs = spectateurs;
        this.demiCote = demiCote;
        this.zones = List.copyOf(zones);
        this.rayonBases = rayonBases;
    }

    /** Quelle carte c'est (QG, Camping, Festival). */
    public CarteBedWars type() {
        return type;
    }

    /** Où sont les émeraudes (« au QG du centre »), pour les règles annoncées au départ. */
    public String emeraudes() {
        return emeraudes;
    }

    public Toile toile() {
        return toile;
    }

    public List<Base> bases() {
        return bases;
    }

    public List<Gen> generateurs() {
        return generateurs;
    }

    public Point spectateurs() {
        return spectateurs;
    }

    /** Demi-côté de la bordure du monde (centrée sur 0, 0). */
    public double demiCote() {
        return demiCote;
    }

    public List<Terrain.Zone> zones() {
        return zones;
    }

    /** Distance des bases au centre. */
    public int rayonBases() {
        return rayonBases;
    }

    /** Les règles de pose de cette carte. */
    public Terrain terrain() {
        return new Terrain(Y_POSE_MIN, Y_POSE_MAX, 0.5, 0.5, demiCote, zones);
    }

    /** Distance des bases au centre selon le nombre d'équipes. */
    static int rayonBases(int equipes) {
        return equipes >= 5 ? 50 : 44;
    }

    /** La carte pour {@code equipes} équipes (1 à 6). */
    public static CarteQG dessiner(int equipes, long graine) {
        if (equipes < 1 || equipes > CarteBedWars.QG.basesMax()) {
            throw new IllegalArgumentException("équipes : " + equipes);
        }
        SplittableRandom rnd = new SplittableRandom(graine);
        Toile t = new Toile(SOL - 40, 112);
        List<Base> bases = new ArrayList<>();
        List<Gen> gens = new ArrayList<>();
        List<Terrain.Zone> zones = new ArrayList<>();
        int r = rayonBases(equipes);
        double decalage = Math.min(Math.PI / equipes, Math.toRadians(36));
        int rayonDiamants = RAYON_DIAMANTS;

        // où sont les bases et les îles aux diamants (le centre trace une allée vers chacune)
        List<Repere> reperesBases = new ArrayList<>();
        List<Repere> reperesRelais = new ArrayList<>();
        List<double[]> versBases = new ArrayList<>();
        List<double[]> versRelais = new ArrayList<>();
        for (int i = 0; i < equipes; i++) {
            double a = Math.PI / 2 + 2 * Math.PI * i / equipes;
            int bx = (int) Math.round(Math.cos(a) * r);
            int bz = (int) Math.round(Math.sin(a) * r);
            Repere rep = new Repere(t, bx, SOL, bz, Repere.versLePoint(-bx, -bz));
            reperesBases.add(rep);
            // l'allée du centre vise le bout de l'allée de la base : là où arrive le pont qu'on construit
            versBases.add(new double[]{rep.x(0, Cour.ALLEE_BOUT), rep.z(0, Cour.ALLEE_BOUT)});
            double ad = a + decalage;
            int dx = (int) Math.round(Math.cos(ad) * rayonDiamants);
            int dz = (int) Math.round(Math.sin(ad) * rayonDiamants);
            reperesRelais.add(new Repere(t, dx, SOL, dz, Repere.versLePoint(-dx, -dz)));
            versRelais.add(new double[]{dx, dz});
        }

        Centre.dessiner(t, equipes, rnd.nextLong(), gens, zones, versBases, versRelais);

        for (int i = 0; i < equipes; i++) {
            bases.add(BaseQG.dessiner(reperesBases.get(i), Equipe.values()[i], rnd.nextLong(), zones));
            gens.add(Relais.dessiner(reperesRelais.get(i), rnd.nextLong(), zones));
        }
        degagerPoteaux(t);
        t.relier();
        double demi = r + 24;
        Point spect = new Point(0.5, SOL + 30, r + 14.5, 180f, 28f);
        return new CarteQG(CarteBedWars.QG, "au QG du centre", t, bases, gens, spect, demi, zones, r);
    }

    // ════════════════════════════════════════════════════════════
    //  Petites pièces communes
    // ════════════════════════════════════════════════════════════

    /** Un lampadaire : poteau de clôture et lanterne. */
    static void lampadaire(Repere r, int u, int v, int hauteur, String bois) {
        for (int y = 1; y <= hauteur; y++) {
            r.poser(u, y, v, bois + "_fence");
        }
        r.poser(u, hauteur + 1, v, "lantern");
    }


    /**
     * Un cerisier (même allure que ceux du Build Battle) : un tronc, deux branches qui partent en biais, une couronne
     * rose en plusieurs boules, des feuilles qui pendent dessous et des pétales au pied.
     *
     * @param couronne rayon de la grande boule de la couronne (les branches portent des boules un peu plus petites)
     */
    static void cerisier(Toile t, int x, int y, int z, long graine, double couronne) {
        Bruit b = new Bruit(graine);
        int h = couronne >= 3 ? 5 : 4;
        for (int k = 1; k <= h; k++) {
            t.poser(x, y + k, z, "cherry_log[axis=y]");
        }
        String feuilles = "cherry_leaves[persistent=true,distance=1]";
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int d1 = (int) (b.hasard(x, y, z) * 4);
        int d2 = (d1 + 1 + (int) (b.hasard(z, y, x) * 2)) % 4;
        for (int d : new int[]{d1, d2}) {
            int bx = x + dirs[d][0] * 2;
            int bz = z + dirs[d][1] * 2;
            t.poser(x + dirs[d][0], y + h - 1, z + dirs[d][1], "cherry_log[axis=" + (dirs[d][0] != 0 ? "x" : "z") + "]");
            t.poser(bx, y + h, bz, "cherry_log[axis=y]");
            boule(t, bx, y + h + 2, bz, couronne * 0.8, 1.7, feuilles);
        }
        boule(t, x, y + h + 2, z, couronne, 2.1, feuilles);
        // des feuilles qui pendent sous la couronne
        int m = (int) Math.ceil(couronne) + 2;
        for (int dx = -m; dx <= m; dx++) {
            for (int dz = -m; dz <= m; dz++) {
                int yy = y + h;
                if (feuilles.equals(t.etat(x + dx, yy + 1, z + dz)) && t.vide(x + dx, yy, z + dz)
                        && b.hasard(x + dx, yy, z + dz) < 0.35) {
                    t.poser(x + dx, yy, z + dz, feuilles);
                }
            }
        }
        // des pétales au pied, sur l'herbe
        String[] faces = {"north", "east", "south", "west"};
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (dx * dx + dz * dz <= 16 && (dx != 0 || dz != 0) && b.hasard(x + dx, y + 1, z + dz) < 0.45
                        && "grass_block".equals(t.etat(x + dx, y, z + dz)) && t.vide(x + dx, y + 1, z + dz)) {
                    t.poser(x + dx, y + 1, z + dz, "pink_petals[facing=" + faces[Math.floorMod(dx * 3 + dz, 4)]
                            + ",flower_amount=" + (1 + Math.floorMod(dx + dz * 2, 4)) + "]");
                }
            }
        }
    }

    /** Une boule aplatie de feuilles (sans rien écraser). */
    private static void boule(Toile t, int cx, int cy, int cz, double r, double ry, String etat) {
        int ir = (int) Math.ceil(r);
        int iy = (int) Math.ceil(ry);
        for (int dx = -ir; dx <= ir; dx++) {
            for (int dy = -iy; dy <= iy; dy++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    if ((dx * dx + dz * dz) / (r * r) + (dy * dy) / (ry * ry) <= 1.0) {
                        t.poserSiVide(cx + dx, cy + dy, cz + dz, etat);
                    }
                }
            }
        }
    }

    /** Les plantes du sol qu'on écarte des poteaux (herbes, fougères, fleurs, pétales). */
    static boolean plante(String etat) {
        String id = Toile.id(etat);
        return id.equals("short_grass") || id.equals("fern") || id.equals("pink_petals") || id.endsWith("_tulip")
                || FLEURS.contains(id);
    }

    /** Les fleurs de la carte, aux couleurs du QG (bleu ciel, lilas, blanc). */
    static final List<String> FLEURS = List.of("blue_orchid", "allium", "azure_bluet", "cornflower",
            "lily_of_the_valley", "oxeye_daisy", "white_tulip", "pink_tulip");

    /**
     * Garde un bloc libre autour de chaque poteau (lampadaires, mâts à bannières) : ni herbe ni fleur ne s'y colle, et
     * le poteau reste droit et propre à hauteur des yeux.
     */
    static void degagerPoteaux(Toile t) {
        List<int[]> poteaux = new ArrayList<>();
        t.parcourir((x, y, z, etat) -> {
            if (Toile.id(etat).endsWith("_fence") && t.etat(x, y - 1, z) != null && !Toile.id(t.etat(x, y - 1, z)).endsWith("_fence")) {
                poteaux.add(new int[]{x, y, z});
            }
        });
        for (int[] p : poteaux) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    String s = t.etat(p[0] + dx, p[1], p[2] + dz);
                    if (s != null && plante(s)) {
                        t.poser(p[0] + dx, p[1], p[2] + dz, null);
                    }
                }
            }
        }
    }

    /** Largeur d'une lettre, hauteur des capitales, espace entre deux lettres (police des enseignes). */
    static final int LETTRE_LARGEUR = 6;
    static final int LETTRE_HAUTEUR = 8;
    static final int LETTRE_ESPACE = 1;

    /**
     * Les lettres des enseignes, 6 blocs de large et 8 de haut, jambages de 2 blocs (la même police que les enseignes
     * du Build Battle) : une ligne de haut en bas, « X » plein ; la neuvième ligne du Q est sa queue, sous la ligne.
     */
    static String[] lettre(char c) {
        return switch (c) {
            case 'Q' -> new String[]{
                " XXXX ",
                "XXXXXX",
                "XX  XX",
                "XX  XX",
                "XX  XX",
                "XX XXX",
                "XXXXXX",
                " XXXX ",
                "    XX"};
            case 'G' -> new String[]{
                " XXXXX",
                "XXXXXX",
                "XX    ",
                "XX XXX",
                "XX XXX",
                "XX  XX",
                "XXXXXX",
                " XXXX "};
            case 'L' -> new String[]{
                "XX    ",
                "XX    ",
                "XX    ",
                "XX    ",
                "XX    ",
                "XX    ",
                "XXXXXX",
                "XXXXXX"};
            case 'E' -> new String[]{
                "XXXXXX",
                "XXXXXX",
                "XX    ",
                "XXXXX ",
                "XXXXX ",
                "XX    ",
                "XXXXXX",
                "XXXXXX"};
            default -> throw new IllegalArgumentException("lettre " + c);
        };
    }

    /** Largeur d'un mot écrit avec {@link #lettre}. */
    static int largeur(String mot) {
        return mot.length() * LETTRE_LARGEUR + Math.max(0, mot.length() - 1) * LETTRE_ESPACE;
    }

    /** Le bloc d'un mot à cette colonne (0 à gauche) et cette ligne (0 en haut, 8 sous la ligne) : plein ou non. */
    static boolean pleinDansLeMot(String mot, int colonne, int ligne) {
        if (colonne < 0 || ligne < 0) {
            return false;
        }
        int i = colonne / (LETTRE_LARGEUR + LETTRE_ESPACE);
        int c = colonne % (LETTRE_LARGEUR + LETTRE_ESPACE);
        if (i >= mot.length() || c >= LETTRE_LARGEUR) {
            return false;
        }
        String[] g = lettre(mot.charAt(i));
        return ligne < g.length && g[ligne].charAt(c) == 'X';
    }
}
