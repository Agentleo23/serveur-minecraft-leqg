package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.monde.maquette.Etats;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Le tracé des puits (logique pure, testée) : chaque puits a sa propre suite d'obstacles, tirée une fois pour toutes
 * d'une recette (un nombre fixe : la même carte a toujours les mêmes puits, ses records se comparent). On suit un « trou
 * sûr » qui descend : chaque obstacle laisse un passage que l'on peut atteindre depuis le précédent dans le temps de la
 * chute (calculé comme Minecraft, avec de la marge) ; le premier passage est toujours devant le départ, et aucun
 * obstacle n'est à moins de {@link Puits#PREMIER} blocs sous le rebord. Les passages des planchers sont bordés de
 * lumière : on vise ce qui brille. Les tests vérifient chaque puits avec {@link Trajectoire}.
 */
final class Chutes {

    private Chutes() {
    }

    /**
     * Les blocs des obstacles d'une carte.
     *
     * @param plancher les planchers, anneaux et entonnoirs
     * @param plancher2 une deuxième couleur (en alternance)
     * @param poutre   les poutres et les croix
     * @param cadre    le bord lumineux des passages
     * @param chicane  les murs des chicanes
     */
    record Obstacles(String plancher, String plancher2, String poutre, String cadre, String chicane) {
    }

    /** La « pièce » à thème d'une carte : le décor posé sur un plancher (au-dessus), hors du passage. */
    @FunctionalInterface
    interface Piece {
        /**
         * @param p      le puits
         * @param prof   la profondeur du plancher de la pièce
         * @param trou   le passage {u1, v1, u2, v2}
         * @param numero le numéro de la pièce dans la carte (pour varier)
         */
        void decorer(Puits p, int prof, int[] trou, int numero);
    }

    enum Sorte { PLANCHER, CROIX, ANNEAU, ESCALIER, ENTONNOIR, CHICANE, PIECE, GRILLE }

    /** Un obstacle posé : sa sorte, sa profondeur (le haut), sa hauteur, son passage. */
    record Obstacle(Sorte sorte, int profondeur, int hauteur, int[] trou) {
        int bas() {
            return profondeur + hauteur - 1;
        }
    }

    /** Un puits tracé : ses obstacles, et le bassin (null : tout le fond). */
    record Trace(List<Obstacle> obstacles, int[] eau) {
    }

    static final int R = Puits.R;

    /** La marge de chaque côté du passage (le joueur fait 0,6 de large, et la touche compte 0,05 avant). */
    static final double MARGE = 0.4;

    /**
     * Le tracé d'un puits.
     *
     * @param recette   la graine du tracé (fixe pour une carte)
     * @param numero    1 à 5 : la difficulté
     * @param sortes    les sortes permises dans ce puits (toujours une pièce)
     */
    static Trace tracer(long recette, int numero, List<Sorte> sortes) {
        SplittableRandom r = new SplittableRandom(recette * 0x9E3779B97F4A7C15L + numero);
        List<Obstacle> out = new ArrayList<>();
        // le passage d'avant : au départ, juste devant le joueur (il fait un pas dans le vide, côté sud)
        int[] avant = {-1, R - 1, 1, R};
        // où peut être le centre du joueur (u1, v1, u2, v2), en blocs depuis le coin du milieu : au départ, la bande
        // devant lui ; ensuite, ce qu'il a pu atteindre ET qui passe par le passage (pas tout le passage)
        double[] zone = {-1.0, R + 1 - 1.4, 2.0, R + 1 - 0.4};
        int prof = Puits.PREMIER + r.nextInt(3);
        int finDuPuits = Puits.PROFONDEUR - 10;
        boolean piece = false;
        Sorte derniere = null;
        int k = 0;
        while (true) {
            Sorte s;
            boolean dernierObstacle = false;
            // la pièce : vers le milieu du puits
            if (!piece && prof > Puits.PROFONDEUR * 0.4) {
                s = Sorte.PIECE;
                piece = true;
            } else {
                do {
                    s = sortes.get(r.nextInt(sortes.size()));
                } while (s == derniere || s == Sorte.PIECE);
            }
            int h = hauteur(s);
            if (prof + h - 1 > finDuPuits) {
                break;
            }
            // le passage : atteignable depuis le précédent dans le temps de chute
            int dispo = Puits.ticks(prof) - Puits.ticks(out.isEmpty() ? 0 : out.getLast().bas() + 1);
            double pas = dispo * Trajectoire.PAS * 0.7;
            int taille = taille(numero, s, r);
            int[] trou = choisir(r, zone, pas, taille, numero, k);
            zone = atteint(zone, pas, trou);
            out.add(new Obstacle(s, prof, h, trou));
            avant = trou;
            derniere = s;
            k++;
            prof += h + ecart(numero, r);
        }
        int[] eau = null;
        if (numero >= 3) {
            // un bassin sous le dernier passage (plus grand d'un bloc tout autour)
            eau = new int[]{Math.max(-R, avant[0] - 1), Math.max(-R, avant[1] - 1), Math.min(R, avant[2] + 1),
                    Math.min(R, avant[3] + 1)};
        }
        return new Trace(out, eau);
    }

    static int hauteur(Sorte s) {
        return switch (s) {
            case ESCALIER -> 7;
            case ENTONNOIR -> 4;
            case CHICANE -> 6;
            case PIECE -> 4;
            case CROIX -> 2;
            default -> 1;
        };
    }

    private static int ecart(int numero, SplittableRandom r) {
        return switch (numero) {
            case 1 -> 13 + r.nextInt(4);
            case 2 -> 11 + r.nextInt(4);
            default -> 9 + r.nextInt(4);
        };
    }

    private static int taille(int numero, Sorte s, SplittableRandom r) {
        int t = switch (numero) {
            case 1 -> 4 + r.nextInt(2);
            case 2 -> 3 + r.nextInt(2);
            case 3 -> 3;
            default -> 2 + r.nextInt(2);
        };
        // la chicane est un couloir : un peu plus large
        return s == Sorte.CHICANE ? Math.max(3, t) : t;
    }

    /** Le plus petit morceau de passage qu'on garde à atteindre (en blocs, pour le centre du joueur). */
    static final double LARGEUR_MIN = 0.5;

    /** Les centres possibles dans un passage {u1, v1, u2, v2} : {u1, v1, u2, v2} en blocs. */
    static double[] centres(int[] t) {
        return new double[]{t[0] + MARGE, t[1] + MARGE, t[2] + 1 - MARGE, t[3] + 1 - MARGE};
    }

    /** Ce que le centre du joueur peut atteindre en bougeant de {@code pas} depuis {@code zone}, dans le passage. */
    static double[] atteint(double[] zone, double pas, int[] t) {
        double[] c = centres(t);
        return new double[]{Math.max(zone[0] - pas, c[0]), Math.max(zone[1] - pas, c[1]),
                Math.min(zone[2] + pas, c[2]), Math.min(zone[3] + pas, c[3])};
    }

    /**
     * Un passage de {@code taille} blocs de côté, dans le puits, dont le centre du joueur peut atteindre un bon
     * morceau ({@link #LARGEUR_MIN} au moins sur chaque axe) depuis {@code zone} en bougeant de {@code pas} blocs au
     * plus sur chaque axe ; on préfère un passage qui oblige à bouger (plus le puits est dur, plus il faut bouger).
     */
    static int[] choisir(SplittableRandom r, double[] zone, double pas, int taille, int numero, int k) {
        int[] meilleur = null;
        double note = -1e9;
        double voulu = Math.min(pas * 0.8, numero <= 1 ? 1.0 : 1.0 + numero * 0.6);
        for (int essai = 0; essai < 80; essai++) {
            int u1 = -R + r.nextInt(2 * R + 2 - taille);
            int v1 = -R + r.nextInt(2 * R + 2 - taille);
            int[] t = {u1, v1, u1 + taille - 1, v1 + taille - 1};
            double[] a = atteint(zone, pas, t);
            if (a[2] - a[0] < LARGEUR_MIN || a[3] - a[1] < LARGEUR_MIN) {
                continue;
            }
            // le premier passage reste devant le départ (le joueur le voit en bas en se penchant)
            if (k == 0 && (t[3] < R - 2 || t[0] > 2 || t[2] < -2)) {
                continue;
            }
            double[] c = centres(t);
            double du = Math.max(0, Math.max(c[0] - zone[2], zone[0] - c[2]));
            double dv = Math.max(0, Math.max(c[1] - zone[3], zone[1] - c[3]));
            double bouge = Math.max(du, dv);
            double n = -Math.abs(bouge - voulu) + r.nextDouble() * 0.3;
            if (n > note) {
                note = n;
                meilleur = t;
            }
        }
        if (meilleur == null) {
            // rien d'assez proche : un passage qui couvre ce qu'on peut atteindre
            int u1 = Math.max(-R, (int) Math.floor(zone[0] - MARGE));
            int v1 = Math.max(-R, (int) Math.floor(zone[1] - MARGE));
            meilleur = new int[]{u1, v1, Math.min(R, Math.max(u1, (int) Math.ceil(zone[2] + MARGE) - 1)),
                    Math.min(R, Math.max(v1, (int) Math.ceil(zone[3] + MARGE) - 1))};
        }
        return meilleur;
    }

    /** Les centres (x) des cinq puits d'une carte, d'ouest en est. */
    static final int[] CENTRES = {-52, -26, 0, 26, 52};

    /**
     * Les cinq puits d'une carte, du plus facile au plus dur, chacun avec son tracé.
     *
     * @param recette la graine des tracés de la carte (fixe)
     * @param noms    le nom de chaque puits
     */
    static List<Niveau> serie(fr.leqg.minijeux.monde.maquette.Maquette m, Puits.Allure a, Obstacles o, Piece piece,
                              List<Sorte> sortes, long recette, String[] noms) {
        List<Niveau> out = new ArrayList<>();
        for (int i = 0; i < CENTRES.length; i++) {
            Trace tr = tracer(recette, i + 1, sortes);
            out.add(construire(new Puits(m, CENTRES[i], 0, a), o, piece, tr, i + 1, noms[i], i));
        }
        return out;
    }

    // ════════════════════════════════════════════════════════════
    //  Poser les obstacles
    // ════════════════════════════════════════════════════════════

    static boolean dans(int u, int v, int[] t) {
        return u >= t[0] && u <= t[2] && v >= t[1] && v <= t[3];
    }

    /** Le bord du passage : les cases (8 voisines) qui touchent le passage. */
    static boolean bord(int u, int v, int[] t) {
        return !dans(u, v, t) && u >= t[0] - 1 && u <= t[2] + 1 && v >= t[1] - 1 && v <= t[3] + 1;
    }

    /** Pose le puits tracé et le construit. */
    static Niveau construire(Puits p, Obstacles o, Piece piece, Trace tr, int numero, String nom, int numeroPiece) {
        p.creuser();
        int i = 0;
        for (Obstacle ob : tr.obstacles()) {
            String plancher = i % 2 == 0 ? o.plancher() : o.plancher2();
            poser(p, o, piece, ob, plancher, numeroPiece);
            i++;
        }
        return p.construire(numero, nom, tr.eau());
    }

    private static void poser(Puits p, Obstacles o, Piece piece, Obstacle ob, String plancher, int numeroPiece) {
        int[] t = ob.trou();
        int d = ob.profondeur();
        switch (ob.sorte()) {
            case PLANCHER -> plancher(p, d, t, plancher, o.cadre(), 0);
            case GRILLE -> {
                // des barreaux tous les deux blocs, dans le sens le plus long du puits, sans toucher au passage
                boolean selonU = (t[0] + t[1]) % 2 == 0;
                for (int a = -R; a <= R; a++) {
                    for (int b = -R; b <= R; b++) {
                        int u = selonU ? b : a;
                        int v = selonU ? a : b;
                        if (Math.floorMod(a, 3) == 0 && !dans(u, v, t) && !bord(u, v, t)) {
                            p.bloc(u, d, v, o.poutre());
                        }
                    }
                }
                cadre(p, d, t, o.cadre());
            }
            case CROIX -> {
                // deux poutres de 2 blocs en croix, hors du passage, sur 2 blocs de haut
                int a = colonneLibre(t[0], t[2]);
                int b = colonneLibre(t[1], t[3]);
                for (int y = d; y <= d + 1; y++) {
                    for (int k = -R; k <= R; k++) {
                        for (int w = 0; w < 2; w++) {
                            if (a != Integer.MIN_VALUE && !dans(a + w, k, t)) {
                                p.bloc(a + w, y, k, o.poutre());
                            }
                            if (b != Integer.MIN_VALUE && !dans(k, b + w, t)) {
                                p.bloc(k, y, b + w, o.poutre());
                            }
                        }
                    }
                }
            }
            case ANNEAU -> {
                // un anneau de deux blocs autour du passage, le reste ouvert ; les coins brillent
                for (int u = t[0] - 2; u <= t[2] + 2; u++) {
                    for (int v = t[1] - 2; v <= t[3] + 2; v++) {
                        if (Math.abs(u) > R || Math.abs(v) > R || dans(u, v, t)) {
                            continue;
                        }
                        boolean coin = (u == t[0] - 1 || u == t[2] + 1) && (v == t[1] - 1 || v == t[3] + 1);
                        p.bloc(u, d, v, coin ? o.cadre() : plancher);
                    }
                }
            }
            case ESCALIER -> {
                // trois demi-planchers en escalier, d'un côté puis de l'autre du passage
                for (int k = 0; k < 3; k++) {
                    int y = d + k * 3;
                    for (int u = -R; u <= R; u++) {
                        for (int v = -R; v <= R; v++) {
                            boolean cote = switch (k) {
                                case 0 -> u < t[0];
                                case 1 -> u > t[2];
                                default -> v < t[1] || v > t[3];
                            };
                            if (cote && !dans(u, v, t)) {
                                p.bloc(u, y, v, bord(u, v, t) ? o.cadre() : k == 1 ? o.plancher2() : plancher);
                            }
                        }
                    }
                }
            }
            case ENTONNOIR -> {
                // un entonnoir : quatre étages, le passage de plus en plus étroit
                for (int k = 0; k < 4; k++) {
                    int e = 3 - k;
                    int[] tk = {t[0] - e, t[1] - e, t[2] + e, t[3] + e};
                    for (int u = -R; u <= R; u++) {
                        for (int v = -R; v <= R; v++) {
                            if (!dans(u, v, tk)) {
                                p.bloc(u, d + k, v, k == 3 && bord(u, v, t) ? o.cadre() : k % 2 == 0 ? plancher
                                        : o.plancher2());
                            }
                        }
                    }
                }
            }
            case CHICANE -> {
                // un couloir entre deux murs, puis un plancher au bout : on y entre bien aligné
                for (int y = d; y < d + 5; y++) {
                    for (int v = -R; v <= R; v++) {
                        if (t[0] - 1 >= -R) {
                            p.bloc(t[0] - 1, y, v, o.chicane());
                        }
                        if (t[2] + 1 <= R) {
                            p.bloc(t[2] + 1, y, v, o.chicane());
                        }
                    }
                }
                plancher(p, d + 5, t, plancher, o.cadre(), 0);
            }
            case PIECE -> {
                plancher(p, d + 3, t, plancher, o.cadre(), 0);
                piece.decorer(p, d + 3, t, numeroPiece);
            }
        }
    }

    /** Une colonne de poutre de 2 blocs hors de l'intervalle [a, b] (et de son bord), ou MIN_VALUE. */
    static int colonneLibre(int a, int b) {
        if (a - 3 >= -R) {
            return a - 3;
        }
        if (b + 2 <= R - 1) {
            return b + 2;
        }
        return Integer.MIN_VALUE;
    }

    /** Un plancher plein sauf le passage, son bord en lumière. */
    static void plancher(Puits p, int d, int[] t, String plancher, String cadre, int marge) {
        for (int u = -R; u <= R; u++) {
            for (int v = -R; v <= R; v++) {
                if (dans(u, v, t)) {
                    continue;
                }
                p.bloc(u, d, v, bord(u, v, t) ? cadre : plancher);
            }
        }
    }

    /** Seulement le bord lumineux du passage. */
    static void cadre(Puits p, int d, int[] t, String cadre) {
        for (int u = -R; u <= R; u++) {
            for (int v = -R; v <= R; v++) {
                if (bord(u, v, t)) {
                    p.bloc(u, d, v, cadre);
                }
            }
        }
    }

    /** Des bibliothèques contre les parois, des lanternes (la pièce de la Tour du QG). */
    static void bibliotheque(Puits p, int prof, int[] t, int n) {
        for (int u = -R; u <= R; u++) {
            for (int v = -R; v <= R; v++) {
                boolean paroi = Math.abs(u) == R || Math.abs(v) == R;
                if (!paroi || dans(u, v, t) || bord(u, v, t) || Math.abs(u - (t[0] + t[2]) / 2) < 3
                        && Math.abs(v - (t[1] + t[3]) / 2) < 3) {
                    continue;
                }
                int haut = (u + v + n) % 3 == 0 ? 3 : 2;
                for (int k = 1; k <= haut; k++) {
                    p.bloc(u, prof - k, v, k == haut && (u * 7 + v) % 4 == 0 ? "lantern" : "bookshelf");
                }
            }
        }
    }

    /** Des étais, des rails et une lanterne (la pièce du Puits de la mine). */
    static void galerie(Puits p, int prof, int[] t, int n) {
        for (int u = -R; u <= R; u++) {
            for (int v = -R; v <= R; v++) {
                if (dans(u, v, t) || bord(u, v, t)) {
                    continue;
                }
                boolean coin = Math.abs(u) == R && Math.abs(v) == R;
                if (coin) {
                    for (int k = 1; k <= 2; k++) {
                        p.bloc(u, prof - k, v, "stripped_spruce_log");
                    }
                    p.bloc(u, prof - 3, v, Etats.lanterne("lantern", false));
                } else if (Math.abs(v) == R && Math.floorMod(u + n, 4) == 0) {
                    p.bloc(u, prof - 1, v, "barrel[facing=up]");
                } else if (Math.abs(u) == R - 1 && Math.abs(v) < R) {
                    p.bloc(u, prof - 1, v, "rail[shape=north_south]");
                }
            }
        }
    }

    /** Un îlot d'herbe fleuri (la pièce de la Chute dans le ciel). */
    static void ilot(Puits p, int prof, int[] t, int n) {
        String[] fleurs = {"pink_tulip", "allium", "oxeye_daisy", "cornflower", "dandelion"};
        for (int u = -R; u <= R; u++) {
            for (int v = -R; v <= R; v++) {
                if (dans(u, v, t) || bord(u, v, t)) {
                    continue;
                }
                p.bloc(u, prof, v, "dirt");
                p.bloc(u, prof - 1, v, "grass_block");
                int h = Math.floorMod(u * 31 + v * 17 + n * 7, 11);
                if (h < 3) {
                    p.bloc(u, prof - 2, v, fleurs[h + Math.floorMod(n, 3)]);
                } else if (h == 5 && Math.abs(u) == R) {
                    p.bloc(u, prof - 2, v, Etats.feuilles("flowering_azalea_leaves"));
                }
            }
        }
    }
}
