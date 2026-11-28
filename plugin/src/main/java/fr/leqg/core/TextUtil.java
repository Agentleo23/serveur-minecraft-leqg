package fr.leqg.core;

/** Petits utilitaires de texte partagés par les modules (logique pure, testés unitairement). */
public final class TextUtil {

    private TextUtil() {
    }

    /** « joueur » / « joueurs » : accord du pluriel français (0 et 1 au singulier). */
    public static String plural(long n, String singular, String pluralForm) {
        return Math.abs(n) >= 2 ? pluralForm : singular;
    }

    /** Le nombre suivi du nom accordé : « 1 joueur connecté », « 3 joueurs connectés », « 0 erreur ». */
    public static String count(long n, String singular, String pluralForm) {
        return n + " " + plural(n, singular, pluralForm);
    }
}
