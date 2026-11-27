package fr.leqg.monde.quete;

import fr.leqg.monde.util.Amounts;
import fr.leqg.monde.util.Weighted;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/** Choix de la prochaine quête d'un PNJ et calcul des quantités. Logique pure, testée. */
public final class QuestRoller {

    /** Plafond des quantités demandées (jamais 500 zombies, même à 20 joueurs). */
    public static final int MAX_AMOUNT = 256;

    private QuestRoller() {
    }

    /**
     * Tire la prochaine quête.
     *
     * <p>Ordre de préférence : quêtes du chapitre pas faites récemment, puis (à défaut) les récentes,
     * jamais {@code exclude}. Le test {@code feasible} (potentiellement coûteux : recherche de biome…)
     * n'est appelé que sur le candidat tiré ; un candidat infaisable est écarté et on retire.</p>
     *
     * @param pool     quêtes du PNJ
     * @param chapter  chapitre courant
     * @param recent   identifiants des dernières quêtes faites (la plus récente à la fin)
     * @param memory   nombre de quêtes récentes à éviter
     * @param exclude  identifiant à exclure absolument (ou null)
     * @param feasible faisabilité (ex. un biome atteignable)
     * @return la quête tirée, ou null si aucune ne convient
     */
    public static QuestDef roll(List<QuestDef> pool, int chapter, List<String> recent, int memory, String exclude,
                                Predicate<QuestDef> feasible, RandomGenerator rnd) {
        Set<String> avoid = new HashSet<>();
        for (int i = Math.max(0, recent.size() - memory); i < recent.size(); i++) {
            avoid.add(recent.get(i));
        }
        List<QuestDef> fresh = new ArrayList<>();
        List<QuestDef> stale = new ArrayList<>();
        for (QuestDef q : pool) {
            if (!q.availableAt(chapter) || q.weight() <= 0 || q.id().equals(exclude)) {
                continue;
            }
            (avoid.contains(q.id()) ? stale : fresh).add(q);
        }
        QuestDef q = pickFeasible(fresh, feasible, rnd);
        return q != null ? q : pickFeasible(stale, feasible, rnd);
    }

    private static QuestDef pickFeasible(List<QuestDef> candidates, Predicate<QuestDef> feasible, RandomGenerator rnd) {
        List<QuestDef> pool = new ArrayList<>(candidates);
        while (!pool.isEmpty()) {
            QuestDef q = Weighted.pick(pool, QuestDef::weight, rnd);
            if (q == null) {
                return null;
            }
            if (feasible == null || feasible.test(q)) {
                return q;
            }
            pool.remove(q);
        }
        return null;
    }

    /** Quantités finales des objectifs (adaptées au multiplicateur si la quête le permet). */
    public static int[] targetsFor(QuestDef def, double multiplier, boolean adaptEnabled) {
        int[] out = new int[def.objectives().size()];
        boolean adapt = adaptEnabled && def.adapt() && def.type().scalable();
        for (int i = 0; i < out.length; i++) {
            int base = def.objectives().get(i).amount();
            out[i] = adapt ? Amounts.scale(base, multiplier, 1, MAX_AMOUNT) : Math.min(base, MAX_AMOUNT);
        }
        return out;
    }

    /** Ajoute une quête à l'historique en ne gardant que les {@code keep} dernières. */
    public static void remember(List<String> history, String id, int keep) {
        history.remove(id);
        history.add(id);
        while (history.size() > Math.max(1, keep)) {
            history.remove(0);
        }
    }
}
