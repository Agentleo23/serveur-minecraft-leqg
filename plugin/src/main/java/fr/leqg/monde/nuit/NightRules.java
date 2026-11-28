package fr.leqg.monde.nuit;

import fr.leqg.monde.util.Amounts;
import fr.leqg.monde.util.DayPhase;

/** Règles de la Nuit de Brume (logique pure, testée). */
public final class NightRules {

    private NightRules() {
    }

    /**
     * Une Nuit de Brume commence-t-elle ce soir (tirage à la tombée de la nuit, ou au premier coucher avant) ?
     *
     * @param enabled           événement activé dans la config
     * @param chapter           chapitre courant
     * @param minChapter        chapitre minimal
     * @param previousWasBrume  la nuit précédente était déjà une Nuit de Brume (jamais deux de suite)
     * @param victory           la partie est gagnée : la Brume est vaincue, plus aucune Nuit de Brume
     * @param resetPending      « leqg reset confirmer » attend le redémarrage : la Brume est suspendue, aucune Nuit
     *                          de Brume (le chapitre est déjà revenu à 1, mais « chapitre-min: 1 » est permis)
     * @param probability       probabilité (0–1)
     * @param roll              tirage uniforme dans [0, 1)
     */
    public static boolean shouldStart(boolean enabled, int chapter, int minChapter, boolean previousWasBrume,
                                      boolean victory, boolean resetPending, double probability, double roll) {
        return enabled && !victory && !resetPending && chapter >= minChapter && !previousWasBrume && roll < probability;
    }

    /**
     * Le tirage de ce soir doit-il avoir lieu au moment où un Éveillé se couche ? Oui s'il n'a pas encore eu lieu
     * aujourd'hui et que la nuit n'est pas finie : sinon, un lit pris dès le crépuscule (ou de jour sous l'orage)
     * sauterait la nuit avant le tirage de la tombée de la nuit, et jamais aucune Nuit de Brume ne viendrait.
     *
     * @param day        numéro du jour en cours (temps absolu / 24000)
     * @param rolledDay  jour du dernier tirage (Long.MIN_VALUE : jamais)
     * @param dawn       l'aube est déjà là (23000–23999) : la nuit est finie
     */
    public static boolean rollAtBedtime(long day, long rolledDay, boolean dawn) {
        return !dawn && rolledDay != day;
    }

    /**
     * Une Nuit de Brume commencée le jour {@code startDay} (à la tombée de la nuit, au coucher dès le crépuscule ou
     * de jour sous l'orage) est-elle finie ? Elle s'arrête à l'aube de ce jour-là (23000). Une aube vue avant (saut
     * de temps qui passe d'une nuit au crépuscule suivant) ne l'arrête pas ; un retour en arrière du temps
     * (/time set) avant son début la termine.
     */
    public static boolean isOver(long fullTime, long startDay) {
        long start = startDay * DayPhase.DAY_LENGTH;
        return fullTime < start || fullTime >= start + DayPhase.DAWN_START;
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
