package fr.leqg.minijeux.jeux.dessine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.TreeSet;

/**
 * Les points, les indices et l'ordre des dessinateurs (logique pure, testée).
 * <ul>
 *   <li>Celui qui trouve : 10 points pour le premier, puis 8, 7, 6, 5, 4, et 3 pour les suivants ; plus le bonus de
 *   la difficulté (moyen +2, difficile +4).</li>
 *   <li>Le dessinateur : 2 points par joueur qui trouve, plus le bonus de la difficulté si au moins un a trouvé.</li>
 *   <li>Indices : dès la moitié du temps, quelques lettres se dévoilent une à une (jamais tout le mot).</li>
 * </ul>
 */
public final class Points {

    private static final int[] RANGS = {10, 8, 7, 6, 5, 4};
    /** Points des trouveurs après le sixième. */
    public static final int APRES = 3;
    /** Points du dessinateur par joueur qui trouve. */
    public static final int PAR_TROUVEUR = 2;

    private Points() {
    }

    /** Points de celui qui trouve en {@code rang}-ième (1 = le premier). */
    public static int trouveur(int rang, Mots.Difficulte d) {
        int base = rang >= 1 && rang <= RANGS.length ? RANGS[rang - 1] : APRES;
        return base + d.bonus();
    }

    /** Points du dessinateur quand {@code trouveurs} joueurs ont trouvé son mot. */
    public static int dessinateur(int trouveurs, Mots.Difficulte d) {
        return trouveurs <= 0 ? 0 : trouveurs * PAR_TROUVEUR + d.bonus();
    }

    /** Points du premier qui trouve (pour le menu du choix du mot). */
    public static int premier(Mots.Difficulte d) {
        return trouveur(1, d);
    }

    // ════════════════════════════════════════════════════════════
    //  Indices
    // ════════════════════════════════════════════════════════════

    /** Lettres qu'on finit par dévoiler pour un mot de {@code lettres} lettres (jamais toutes, au plus un tiers environ). */
    public static int indicesMax(int lettres) {
        if (lettres <= 2) {
            return 0;
        }
        return Math.max(1, Math.min(lettres - 2, (lettres + 1) / 3));
    }

    /** Début et fin des indices, en part du temps de dessin. */
    public static final double DEBUT_INDICES = 0.5;
    public static final double FIN_INDICES = 0.88;

    /**
     * Les positions (dans le mot) des lettres dévoilées quand {@code part} du temps est passée (0 à 1) : aucune avant la
     * moitié, puis une de plus à intervalles réguliers jusqu'à {@link #indicesMax}. Toujours les mêmes, dans le même
     * ordre, pour une même graine.
     */
    public static TreeSet<Integer> indices(String mot, long graine, double part) {
        TreeSet<Integer> out = new TreeSet<>();
        List<Integer> places = new ArrayList<>();
        for (int i = 0; i < mot.length(); i++) {
            if (Devinette.lettre(mot.charAt(i))) {
                places.add(i);
            }
        }
        int max = indicesMax(places.size());
        if (max == 0 || part < DEBUT_INDICES) {
            return out;
        }
        int n;
        if (max == 1) {
            n = 1;
        } else {
            double pas = (FIN_INDICES - DEBUT_INDICES) / (max - 1);
            n = Math.min(max, 1 + (int) Math.floor((part - DEBUT_INDICES) / pas + 1e-9));
        }
        SplittableRandom r = new SplittableRandom(graine ^ 0x9E3779B97F4A7C15L);
        for (int i = places.size() - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            Integer t = places.get(i);
            places.set(i, places.get(j));
            places.set(j, t);
        }
        for (int i = 0; i < n; i++) {
            out.add(places.get(i));
        }
        return out;
    }

    /** Le moment (part du temps) où la {@code k}-ième lettre (1 = la première) se dévoile. */
    public static double momentIndice(int k, int max) {
        if (max <= 1) {
            return DEBUT_INDICES;
        }
        return DEBUT_INDICES + (k - 1) * (FIN_INDICES - DEBUT_INDICES) / (max - 1);
    }

    // ════════════════════════════════════════════════════════════
    //  Tours et classement
    // ════════════════════════════════════════════════════════════

    /** Tours de dessin : « auto » (0) = 2 tours jusqu'à {@code peu} joueurs, 1 au-delà ; sinon le nombre demandé. */
    public static int tours(int reglage, int joueurs, int peu) {
        if (reglage > 0) {
            return reglage;
        }
        return joueurs <= peu ? 2 : 1;
    }

    /** Une ligne du classement. */
    public record Ligne(String nom, int points) {
    }

    /** Le classement : les plus de points d'abord (à égalité, l'ordre d'arrivée). */
    public static List<Ligne> classement(Map<String, Integer> points) {
        List<Ligne> out = new ArrayList<>();
        points.forEach((n, p) -> out.add(new Ligne(n, p)));
        out.sort(Comparator.comparingInt(Ligne::points).reversed());
        return out;
    }

    /** Les places de chacun (1, 2, 2, 4… : ex æquo à la même place). */
    public static int[] places(List<Ligne> classement) {
        int[] out = new int[classement.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = i > 0 && classement.get(i).points() == classement.get(i - 1).points() ? out[i - 1] : i + 1;
        }
        return out;
    }
}
