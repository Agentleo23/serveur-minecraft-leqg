package fr.leqg.minijeux.jeu;

/**
 * Les étapes d'une partie (logique pure, testée avec une horloge factice) :
 * <ol>
 *   <li>{@link Etat#PREPARATION} : l'arène est créée, ses chunks se chargent ;</li>
 *   <li>{@link Etat#ATTENTE} : les joueurs sont dans l'arène, immobiles, compte à rebours ;</li>
 *   <li>{@link Etat#EN_COURS} : le jeu ;</li>
 *   <li>{@link Etat#FIN} : titres, quelques secondes ;</li>
 *   <li>{@link Etat#NETTOYAGE} : retour au salon, l'arène est supprimée.</li>
 * </ol>
 * Une partie qui n'a plus assez de joueurs pendant l'attente est annulée (directement en fin).
 */
public final class Cycle {

    public enum Etat { PREPARATION, ATTENTE, EN_COURS, FIN, NETTOYAGE }

    /** Pourquoi la partie s'est terminée. */
    public enum Issue {
        /** Pas encore finie. */
        AUCUNE,
        /** Le jeu a désigné le ou les gagnants. */
        GAGNANT,
        /** Temps écoulé. */
        TEMPS,
        /** Plus personne (tout le monde est parti). */
        DESERTEE,
        /** Annulée avant de commencer (pas assez de joueurs, arène pas prête). */
        ANNULEE,
        /** Arrêtée par un admin ou l'arrêt du module. */
        ARRETEE
    }

    /** Temps maximal de préparation de l'arène. */
    static final long PREPARATION_MAX_MS = 30_000;

    private long preparationMaxMs = PREPARATION_MAX_MS;
    private final long attenteMs;
    private final long dureeMaxMs;
    private long finMs;
    private Etat etat = Etat.PREPARATION;
    private Issue issue = Issue.AUCUNE;
    private long depuis;
    private long debutJeu = -1;

    /**
     * @param attenteMs  compte à rebours dans l'arène avant le départ
     * @param dureeMaxMs durée maximale du jeu (0 = sans limite)
     * @param finMs      durée de l'écran de fin
     */
    public Cycle(long now, long attenteMs, long dureeMaxMs, long finMs) {
        this.depuis = now;
        this.attenteMs = attenteMs;
        this.dureeMaxMs = dureeMaxMs;
        this.finMs = finMs;
    }

    public Etat etat() {
        return etat;
    }

    public Issue issue() {
        return issue;
    }

    /** Fait comme si le jeu avait commencé {@code ms} plus tôt (banc de test : le temps limite). */
    public void decaler(long ms) {
        if (debutJeu >= 0) {
            debutJeu -= ms;
        }
    }

    /** ms depuis le début du jeu (0 avant). */
    public long tempsDeJeu(long now) {
        return debutJeu < 0 ? 0 : now - debutJeu;
    }

    /** Secondes restantes de l'étape en cours (arrondies au-dessus), -1 si elle n'a pas de fin fixe. */
    public long secondesRestantes(long now) {
        long end = switch (etat) {
            case ATTENTE -> depuis + attenteMs;
            case EN_COURS -> dureeMaxMs > 0 ? debutJeu + dureeMaxMs : -1;
            case FIN -> depuis + finMs;
            default -> -1;
        };
        return end < 0 ? -1 : Math.max(0, (end - now + 999) / 1000);
    }

    /** L'arène est prête : les joueurs y sont, le compte à rebours commence. */
    public void pret(long now) {
        if (etat == Etat.PREPARATION) {
            etat = Etat.ATTENTE;
            depuis = now;
        }
    }

    /** Une préparation plus longue (un monde complet à chercher et charger : le Manhunt). */
    public void preparationMax(long ms) {
        preparationMaxMs = Math.max(PREPARATION_MAX_MS, ms);
    }

    /** Raccourcit l'écran de fin (jamais plus long que prévu). */
    public void ecourterFin(long ms) {
        finMs = Math.max(0, Math.min(finMs, ms));
    }

    /** La durée de l'écran de fin, plus courte ou plus longue (un jeu qui a une belle fin à montrer). */
    public void changerFin(long ms) {
        finMs = Math.max(0, ms);
    }

    /** Fin immédiate (admin, arrêt du module, partie impossible). */
    public void arreter(long now, Issue why) {
        if (etat == Etat.FIN || etat == Etat.NETTOYAGE) {
            return;
        }
        issue = why;
        etat = Etat.FIN;
        depuis = now;
    }

    /**
     * Fait avancer la partie.
     *
     * @param presents joueurs encore dans la partie (en vie ou éliminés mais pas partis)
     * @param vivants  joueurs encore en vie
     * @param min      minimum de joueurs pour commencer
     * @param fini     le jeu a désigné son ou ses gagnants
     * @return true si l'étape a changé
     */
    public boolean tick(long now, int presents, int vivants, int min, boolean fini) {
        Etat before = etat;
        switch (etat) {
            case PREPARATION -> {
                if (now - depuis >= preparationMaxMs) {
                    arreter(now, Issue.ANNULEE);
                }
            }
            case ATTENTE -> {
                if (vivants < min) {
                    arreter(now, Issue.ANNULEE);
                } else if (now - depuis >= attenteMs) {
                    etat = Etat.EN_COURS;
                    depuis = now;
                    debutJeu = now;
                }
            }
            case EN_COURS -> {
                if (presents == 0) {
                    arreter(now, Issue.DESERTEE);
                } else if (fini) {
                    arreter(now, Issue.GAGNANT);
                } else if (dureeMaxMs > 0 && now - debutJeu >= dureeMaxMs) {
                    arreter(now, Issue.TEMPS);
                }
            }
            case FIN -> {
                if (now - depuis >= finMs) {
                    etat = Etat.NETTOYAGE;
                    depuis = now;
                }
            }
            case NETTOYAGE -> {
            }
        }
        return etat != before;
    }
}
