package fr.leqg.monde.nuit;

import fr.leqg.monde.util.Amounts;

/** Règles de la Nuit de Brume (logique pure, testée). */
public final class NightRules {

    private NightRules() {
    }

    /**
     * Une Nuit de Brume commence-t-elle à cette tombée de la nuit ?
     *
     * @param enabled           événement activé dans la config
     * @param chapter           chapitre courant
     * @param minChapter        chapitre minimal
     * @param previousWasBrume  la nuit précédente était déjà une Nuit de Brume (jamais deux de suite)
     * @param probability       probabilité (0–1)
     * @param roll              tirage uniforme dans [0, 1)
     */
    public static boolean shouldStart(boolean enabled, int chapter, int minChapter, boolean previousWasBrume,
                                      double probability, double roll) {
        return enabled && chapter >= minChapter && !previousWasBrume && roll < probability;
    }

    /** Nombre de monstres à abattre pour la récompense de l'aube (adapté au nombre de joueurs actifs). */
    public static int killGoal(int base, double multiplier, boolean adapt) {
        return adapt ? Amounts.scale(base, multiplier, 1, 10_000) : Math.max(1, base);
    }

    /** Multiplie une quantité de butin en évitant les débordements. */
    public static int multiply(int amount, double factor) {
        if (amount <= 0) {
            return 0;
        }
        double f = Double.isNaN(factor) || factor < 0 ? 1 : factor;
        return (int) Math.min(Integer.MAX_VALUE / 2, Math.round(amount * f));
    }
}
