package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Repere;
import fr.leqg.minijeux.monde.Toile;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * La carte « QG » du BedWars, dessinée par le code (logique pure, testée) : une base flottante par équipe, chacune un
 * petit QG à sa couleur (le lit dans une alcôve, la forge, le marchand, la table des améliorations, un mât radio), une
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

    private final Toile toile;
    private final List<Base> bases;
    private final List<Gen> generateurs;
    private final Point spectateurs;
    private final double demiCote;
    private final List<Terrain.Zone> zones;
    private final int rayonBases;

    private CarteQG(Toile toile, List<Base> bases, List<Gen> generateurs, Point spectateurs, double demiCote,
                    List<Terrain.Zone> zones, int rayonBases) {
        this.toile = toile;
        this.bases = List.copyOf(bases);
        this.generateurs = List.copyOf(generateurs);
        this.spectateurs = spectateurs;
        this.demiCote = demiCote;
        this.zones = List.copyOf(zones);
        this.rayonBases = rayonBases;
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
        return equipes >= 5 ? 48 : 44;
    }

    /** La carte pour {@code equipes} équipes (1 à 6). */
    public static CarteQG dessiner(int equipes, long graine) {
        if (equipes < 1 || equipes > Equipe.MAX) {
            throw new IllegalArgumentException("équipes : " + equipes);
        }
        SplittableRandom rnd = new SplittableRandom(graine);
        Toile t = new Toile(SOL - 40, 96);
        List<Base> bases = new ArrayList<>();
        List<Gen> gens = new ArrayList<>();
        List<Terrain.Zone> zones = new ArrayList<>();
        int r = rayonBases(equipes);
        double decalage = Math.min(Math.PI / equipes, Math.toRadians(36));
        int rayonDiamants = 32;

        Centre.dessiner(t, equipes, rnd.nextLong(), gens, zones);

        for (int i = 0; i < equipes; i++) {
            Equipe e = Equipe.values()[i];
            double a = Math.PI / 2 + 2 * Math.PI * i / equipes;
            int bx = (int) Math.round(Math.cos(a) * r);
            int bz = (int) Math.round(Math.sin(a) * r);
            Repere rep = new Repere(t, bx, SOL, bz, Repere.versLePoint(-bx, -bz));
            bases.add(BaseQG.dessiner(rep, e, rnd.nextLong(), zones));

            double ad = a + decalage;
            int dx = (int) Math.round(Math.cos(ad) * rayonDiamants);
            int dz = (int) Math.round(Math.sin(ad) * rayonDiamants);
            Repere rd = new Repere(t, dx, SOL, dz, Repere.versLePoint(-dx, -dz));
            gens.add(Relais.dessiner(rd, rnd.nextLong(), zones));
        }
        t.relier();
        double demi = r + 24;
        Point spect = new Point(0.5, SOL + 30, r + 14.5, 180f, 28f);
        return new CarteQG(t, bases, gens, spect, demi, zones, r);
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

    /** Un arbre en fleurs (cerisier) : tronc, houppier arrondi, pétales au pied. */
    static void cerisier(Toile t, int x, int y, int z, long graine) {
        cerisier(t, x, y, z, graine, 3.0);
    }

    /** Un cerisier dont le houppier a ce rayon. */
    static void cerisier(Toile t, int x, int y, int z, long graine, double rayon) {
        SplittableRandom r = new SplittableRandom(graine);
        int tronc = 4 + r.nextInt(2);
        for (int k = 1; k <= tronc; k++) {
            t.poser(x, y + k, z, "cherry_log[axis=y]");
        }
        int cy = y + tronc + 1;
        int m = (int) Math.ceil(rayon);
        for (int dx = -m; dx <= m; dx++) {
            for (int dz = -m; dz <= m; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    double d = (dx * dx + dz * dz) / (rayon * rayon) + (dy * dy) / 3.2;
                    if (d <= 1.0 && (d < 0.75 || r.nextInt(3) > 0)) {
                        t.poserSiVide(x + dx, cy + dy, z + dz, "cherry_leaves[persistent=true,distance=1]");
                    }
                }
            }
        }
        t.poser(x, cy - 1, z, "cherry_log[axis=y]");
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                String sol = t.etat(x + dx, y, z + dz);
                if ((dx != 0 || dz != 0) && "grass_block".equals(sol) && t.vide(x + dx, y + 1, z + dz) && r.nextInt(3) > 0) {
                    t.poser(x + dx, y + 1, z + dz, "pink_petals[facing=north,flower_amount=" + (1 + r.nextInt(4)) + "]");
                }
            }
        }
    }

    /** Un petit arbre d'azalée (vert sombre, fleurs roses). */
    static void azalee(Toile t, int x, int y, int z, long graine) {
        SplittableRandom r = new SplittableRandom(graine);
        int tronc = 3;
        for (int k = 1; k <= tronc; k++) {
            t.poser(x, y + k, z, "oak_log[axis=y]");
        }
        int cy = y + tronc + 1;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    int d = Math.abs(dx) + Math.abs(dz) + Math.abs(dy);
                    if (d <= 3 && !(Math.abs(dx) == 2 && Math.abs(dz) == 2)) {
                        t.poserSiVide(x + dx, cy + dy, z + dz, r.nextInt(3) == 0
                                ? "flowering_azalea_leaves[persistent=true,distance=1]"
                                : "azalea_leaves[persistent=true,distance=1]");
                    }
                }
            }
        }
    }

    /**
     * Lettres 5 × 7 pour les enseignes (une ligne de haut en bas, « # » plein). Le Q est un O de six rangées avec sa
     * queue en dessous, le G a la même hauteur : vus de loin, ils se lisent sans hésiter.
     */
    static String[] lettre(char c) {
        return switch (c) {
            case 'Q' -> new String[]{".###.", "#...#", "#...#", "#...#", "#..##", ".####", "....#"};
            case 'G' -> new String[]{".####", "#....", "#....", "#.###", "#...#", ".###.", "....."};
            case 'L' -> new String[]{"#....", "#....", "#....", "#....", "#....", "#....", "#####"};
            case 'E' -> new String[]{"#####", "#....", "#....", "####.", "#....", "#....", "#####"};
            default -> throw new IllegalArgumentException("lettre " + c);
        };
    }
}
