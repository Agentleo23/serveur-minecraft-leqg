package fr.leqg.monde.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/** Tirages aléatoires pondérés (logique pure, testée). Les poids ≤ 0 (ou NaN) ne sont jamais tirés. */
public final class Weighted {

    private Weighted() {
    }

    /**
     * Tire un élément selon son poids.
     *
     * @return l'élément tiré, ou null si aucun élément n'a un poids strictement positif
     */
    public static <T> T pick(Collection<T> items, ToDoubleFunction<? super T> weight, RandomGenerator rnd) {
        double total = 0;
        for (T it : items) {
            total += safe(weight.applyAsDouble(it));
        }
        if (total <= 0) {
            return null;
        }
        double r = rnd.nextDouble() * total;
        T last = null;
        for (T it : items) {
            double w = safe(weight.applyAsDouble(it));
            if (w <= 0) {
                continue;
            }
            last = it;
            r -= w;
            if (r < 0) {
                return it;
            }
        }
        return last; // erreurs d'arrondi : on renvoie le dernier élément tirable
    }

    /** Tire jusqu'à {@code n} éléments DISTINCTS (sans remise), dans l'ordre du tirage. */
    public static <T> List<T> pickDistinct(Collection<T> items, ToDoubleFunction<? super T> weight, int n,
                                           RandomGenerator rnd) {
        List<T> pool = new ArrayList<>(items);
        List<T> out = new ArrayList<>();
        while (out.size() < n && !pool.isEmpty()) {
            T chosen = pick(pool, weight, rnd);
            if (chosen == null) {
                break;
            }
            out.add(chosen);
            pool.remove(chosen);
        }
        return out;
    }

    private static double safe(double w) {
        return Double.isNaN(w) || w <= 0 ? 0 : w;
    }
}
