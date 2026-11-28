package fr.leqg.progression;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Génération des offrandes (logique pure, testée unitairement).
 *
 * <ul>
 *   <li>tirage pondéré SANS remise dans le pool du chapitre (jamais deux fois le même objet,
 *       ni deux objets du même {@link PoolEntry#group() groupe}) ;</li>
 *   <li>quantité = base × multiplicateur (joueurs actifs, réglage admin) × petite variation,
 *       arrondie « joliment » (multiples de 4 ou de 8 pour les grandes quantités), au moins 1,
 *       plafonnée.</li>
 * </ul>
 */
public final class OffrandeGenerator {

    /** Une ligne d'offrande générée : objet, quantité demandée, points par objet. */
    public record Line(String spec, int required, int points) {
    }

    private OffrandeGenerator() {
    }

    /**
     * Tire une offrande dans un pool.
     *
     * @param pool       entrées possibles
     * @param minItems   nombre minimal d'objets différents
     * @param maxItems   nombre maximal d'objets différents
     * @param multiplier multiplicateur de coût
     * @param variation  variation aléatoire relative (0.15 = ±15 %)
     * @param globalMax  plafond global d'une quantité
     */
    public static List<Line> draw(List<PoolEntry> pool, int minItems, int maxItems, double multiplier,
                                  double variation, int globalMax, RandomGenerator rnd) {
        int lo = Math.max(1, Math.min(minItems, maxItems));
        int hi = Math.max(lo, Math.max(minItems, maxItems));
        int count = lo + (hi > lo ? rnd.nextInt(hi - lo + 1) : 0);
        List<PoolEntry> picked = pickWeighted(pool, count, rnd);
        List<Line> lines = new ArrayList<>(picked.size());
        for (PoolEntry e : picked) {
            double factor = variation > 0 ? 1.0 + (rnd.nextDouble() * 2 - 1) * variation : 1.0;
            lines.add(new Line(e.spec(), quantity(e, multiplier, factor, globalMax), e.points()));
        }
        return lines;
    }

    /**
     * Entrées où tirer une offrande (ou sa relance) du chapitre {@code chapter}, quand {@code done} offrandes y sont
     * déjà remplies. Pour les {@code firstWithoutBiome} premières offrandes du chapitre 1, les objets marqués
     * « selon-biome » (verre, canne à sucre, fleurs, cuir…) sont écartés : la zone de départ n'en a pas toujours,
     * et il faut d'abord des Lueurs pour aller les chercher. Si rien d'autre ne pourrait être tiré, le pool est
     * gardé tel quel.
     */
    public static List<PoolEntry> poolFor(List<PoolEntry> pool, int chapter, int done, int firstWithoutBiome) {
        if (chapter != FIRST_CHAPTER || done >= firstWithoutBiome) {
            return pool;
        }
        List<PoolEntry> out = new ArrayList<>(pool.size());
        long weight = 0;
        for (PoolEntry e : pool) {
            if (!e.biomeDependent()) {
                out.add(e);
                weight += e.weight();
            }
        }
        return weight > 0 ? out : pool;
    }

    /** Le chapitre de départ (zone de 3 × 3 chunks, sans Lueur). */
    static final int FIRST_CHAPTER = 1;

    /** Liste fixe (rite) : chaque entrée, dans l'ordre, sans variation aléatoire. */
    public static List<Line> fixedList(List<PoolEntry> entries, double multiplier, int globalMax) {
        List<Line> lines = new ArrayList<>(entries.size());
        for (PoolEntry e : entries) {
            lines.add(new Line(e.spec(), quantity(e, multiplier, 1.0, globalMax), e.points()));
        }
        return lines;
    }

    /**
     * Quantité finale d'une entrée.
     *
     * @param factor variation déjà tirée (1.0 = aucune)
     */
    public static int quantity(PoolEntry e, double multiplier, double factor, int globalMax) {
        if (e.fixed()) {
            return e.base(); // quantité imposée par le rite (déjà ≥ 1)
        }
        int cap = e.max() > 0 ? e.max() : (globalMax > 0 ? globalMax : Integer.MAX_VALUE);
        double m = Double.isFinite(multiplier) && multiplier > 0 ? multiplier : 1.0;
        double f = Double.isFinite(factor) && factor > 0 ? factor : 1.0;
        int q = roundNice(e.base() * m * f);
        return Math.max(1, Math.min(cap, q));
    }

    /**
     * Arrondi « lisible » : unité sous 16, multiple de 4 jusqu'à 64, multiple de 8 au-delà.
     * Toujours au moins 1.
     */
    public static int roundNice(double q) {
        if (!Double.isFinite(q) || q <= 1) {
            return 1;
        }
        long r;
        if (q < 16) {
            r = Math.round(q);
        } else if (q < 64) {
            r = Math.round(q / 4.0) * 4;
        } else {
            r = Math.round(q / 8.0) * 8;
        }
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE, r));
    }

    /** Tirage pondéré sans remise, en respectant les groupes d'exclusion. */
    static List<PoolEntry> pickWeighted(List<PoolEntry> pool, int count, RandomGenerator rnd) {
        List<PoolEntry> result = new ArrayList<>();
        Set<String> usedSpecs = new HashSet<>();
        Set<String> usedGroups = new HashSet<>();
        for (int n = 0; n < count; n++) {
            long total = 0;
            for (PoolEntry e : pool) {
                if (eligible(e, usedSpecs, usedGroups)) {
                    total += e.weight();
                }
            }
            if (total <= 0) {
                break;
            }
            long roll = rnd.nextLong(total);
            for (PoolEntry e : pool) {
                if (!eligible(e, usedSpecs, usedGroups)) {
                    continue;
                }
                roll -= e.weight();
                if (roll < 0) {
                    result.add(e);
                    usedSpecs.add(normalize(e.spec()));
                    if (e.group() != null) {
                        usedGroups.add(e.group());
                    }
                    break;
                }
            }
        }
        return result;
    }

    private static boolean eligible(PoolEntry e, Set<String> usedSpecs, Set<String> usedGroups) {
        return e.weight() > 0 && !usedSpecs.contains(normalize(e.spec()))
                && (e.group() == null || !usedGroups.contains(e.group()));
    }

    /** Partie « objet » d'une spec, sans le nom affiché, en minuscules. */
    static String normalize(String spec) {
        int bar = spec.indexOf('|');
        String s = bar >= 0 ? spec.substring(0, bar) : spec;
        return s.trim().toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Progression d'une offrande entre 0 et 1 : moyenne des progressions de chaque ligne
     * (chaque objet compte autant, quelle que soit sa quantité).
     */
    public static double progress(int[] required, int[] deposited) {
        if (required.length == 0) {
            return 0;
        }
        double sum = 0;
        for (int i = 0; i < required.length; i++) {
            int r = Math.max(1, required[i]);
            int d = i < deposited.length ? Math.max(0, deposited[i]) : 0;
            sum += Math.min(1.0, d / (double) r);
        }
        return sum / required.length;
    }
}
