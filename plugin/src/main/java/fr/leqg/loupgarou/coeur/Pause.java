package fr.leqg.loupgarou.coeur;

/**
 * Une partie en pause n'attend pas indéfiniment (sceptique 2.4.0, point 6) : sans {@code /lg reprendre} ni
 * {@code /lg arreter}, elle est arrêtée après {@link #MAX_SECONDES} de pause, comptées seulement quand le serveur
 * tourne (un serveur arrêté toute la nuit ne compte pas). Avant, un rappel aux joueurs. Logique pure.
 */
public final class Pause {

    /** Durée maximale d'une pause, serveur allumé (2 h). */
    public static final long MAX_SECONDES = 2 * 3600;
    /** Le rappel tombe à ce nombre de secondes de la fin. */
    public static final long RAPPEL_AVANT = 10 * 60;

    private Pause() {
    }

    public static boolean expiree(long secondes) {
        return secondes >= MAX_SECONDES;
    }

    /** Le rappel « la partie sera arrêtée dans 10 min » tombe-t-il entre ces deux valeurs du compteur ? */
    public static boolean rappel(long avant, long apres) {
        long seuil = MAX_SECONDES - RAPPEL_AVANT;
        return avant < seuil && apres >= seuil;
    }
}
