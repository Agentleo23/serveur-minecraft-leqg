package fr.leqg.minijeux.jeux.spleef;

/**
 * Les réglages du Spleef (minijeux.yml, {@code jeux.spleef}).
 *
 * @param visible          proposé dans le menu des jeux
 * @param joueursMin       joueurs pour lancer une partie (1 = on peut s'entraîner seul)
 * @param joueursMax       joueurs au plus dans une partie (l'arène grandit avec eux)
 * @param manches          manches par partie
 * @param dureeMancheSec   durée maximale d'une manche ; ensuite, ceux encore debout la gagnent ensemble
 * @param etages           étages de neige
 * @param boulesDeNeige    on gagne des boules de neige en cassant la neige ; lancées, elles la cassent
 * @param blocsParBoule    une boule de neige tous les combien de blocs cassés
 */
public record ReglagesSpleef(boolean visible, int joueursMin, int joueursMax, int manches, int dureeMancheSec,
                             int etages, boolean boulesDeNeige, int blocsParBoule) {

    /** Boules de neige au plus dans l'inventaire. */
    public static final int BOULES_MAX = 16;

    public static ReglagesSpleef defaut() {
        return new ReglagesSpleef(true, 2, 6, 3, 150, 3, true, 2);
    }
}
