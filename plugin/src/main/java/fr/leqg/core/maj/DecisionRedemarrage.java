package fr.leqg.core.maj;

/**
 * Logique pure (testée) : une nouvelle version attend dans plugins/update/ ; faut-il redémarrer maintenant ?
 * Jamais pendant qu'on joue, ni pendant une maintenance, un compte à rebours déjà lancé, une partie de mini-jeu ou de
 * Loup-Garou ; jamais sur un hébergeur qui ne relance pas tout seul ({@code redemarrage.fin: arret}).
 */
public final class DecisionRedemarrage {

    private DecisionRedemarrage() {
    }

    public enum Action {
        /** Rien n'attend. */
        RIEN,
        /** {@code maj.redemarrer: jamais} : on prévient seulement. */
        JAMAIS,
        /** {@code redemarrage.fin: arret} : l'hébergeur ne relancerait pas le serveur. */
        HEBERGEUR,
        /** Des joueurs sont là. */
        JOUEURS,
        /** Un compte à rebours (leqg redemarrer) est déjà en cours. */
        COMPTE_A_REBOURS,
        /** Maintenance en cours. */
        MAINTENANCE,
        /** Une partie de mini-jeu ou de Loup-Garou n'est pas finie. */
        PARTIE,
        /** {@code maj.redemarrer: nuit} : pas encore l'heure. */
        NUIT,
        /** Serveur vide depuis trop peu de temps (quelqu'un revient peut-être). */
        ATTENTE,
        /** On peut redémarrer. */
        REDEMARRER
    }

    /**
     * @param majPrete      une nouvelle version vérifiée est posée dans plugins/update/
     * @param joueurs       joueurs connectés (survie et mini-jeux)
     * @param videDepuisMs  depuis combien de temps le serveur est vide (-1 s'il ne l'est pas)
     * @param heure         heure actuelle (0 à 23, heure de Paris)
     */
    public record Situation(boolean majPrete, int joueurs, boolean compteARebours, boolean maintenance,
                            boolean partie, boolean finArret, ReglagesMaj.Mode mode, int heure, int heureNuit,
                            long videDepuisMs, long delaiMs) {
    }

    public static Action decider(Situation s) {
        if (!s.majPrete()) {
            return Action.RIEN;
        }
        if (s.mode() == ReglagesMaj.Mode.JAMAIS) {
            return Action.JAMAIS;
        }
        if (s.finArret()) {
            return Action.HEBERGEUR;
        }
        if (s.joueurs() > 0) {
            return Action.JOUEURS;
        }
        if (s.compteARebours()) {
            return Action.COMPTE_A_REBOURS;
        }
        if (s.maintenance()) {
            return Action.MAINTENANCE;
        }
        if (s.partie()) {
            return Action.PARTIE;
        }
        if (s.mode() == ReglagesMaj.Mode.NUIT && s.heure() != s.heureNuit()) {
            return Action.NUIT;
        }
        if (s.videDepuisMs() < s.delaiMs()) {
            return Action.ATTENTE;
        }
        return Action.REDEMARRER;
    }
}
