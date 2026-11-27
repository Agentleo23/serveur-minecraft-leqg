package fr.leqg.monde.coffre;

import java.util.random.RandomGenerator;

/**
 * Règles de découverte des Pages perdues d'Aldric (logique pure, testée).
 *
 * <ul>
 *   <li>Les pages se découvrent dans l'ordre (1 → 10), quel que soit le coffre.</li>
 *   <li>Chaque page a un chapitre minimal : le récit d'Aldric suit l'avancée des Éveillés
 *       (pas de spoiler sur l'Ombre Ailée dès le premier coffre).</li>
 *   <li>« Pitié » : après {@code pity} coffres sans page alors qu'une page était disponible,
 *       le suivant en contient forcément une.</li>
 * </ul>
 */
public final class PageRules {

    private PageRules() {
    }

    /**
     * Prochaine page découvrable.
     *
     * @param found         pages déjà trouvées
     * @param chapter       chapitre courant
     * @param minChapter    chapitre minimal de chaque page (index 0 = page 1)
     * @return numéro de page (1-based), ou 0 si toutes trouvées / la suivante n'est pas encore accessible
     */
    public static int nextPage(int found, int chapter, int[] minChapter) {
        if (found < 0 || found >= minChapter.length) {
            return 0;
        }
        return chapter >= minChapter[found] ? found + 1 : 0;
    }

    /**
     * Ce coffre contient-il une page ?
     *
     * @param chance           probabilité de base (0–1)
     * @param chestsWithout    coffres ouverts depuis la dernière page (alors qu'une page était disponible)
     * @param pity             nombre de coffres « vides » avant une page garantie (≤ 0 = jamais garanti)
     */
    public static boolean rollPage(double chance, int chestsWithout, int pity, RandomGenerator rnd) {
        if (pity > 0 && chestsWithout + 1 >= pity) {
            return true;
        }
        return rnd.nextDouble() < chance;
    }
}
