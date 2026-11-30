package fr.leqg.minijeux.monde.maquette;

import java.util.Map;

/**
 * Une police de lettres en blocs, grasse et lisible de loin (logique pure), dans l'esprit des lettres de l'icône du
 * serveur : 6 blocs de large (7 pour le Q), 8 de haut (jambages verticaux de 2 blocs). Le Q a une vraie queue en
 * biais qui entame le bas de sa boucle, dépasse d'un bloc à droite et descend de deux lignes sous la ligne de base :
 * de loin, il ne se confond ni avec un O ni avec un D. Pour les enseignes « LEQG » et « QG » des cartes.
 */
public final class Police {

    /** Largeur d'une lettre ordinaire, hauteur des capitales, espace entre deux lettres. */
    public static final int LARGEUR = 6;
    public static final int HAUTEUR = 8;
    public static final int ESPACE = 2;
    /** La lettre la plus large (le Q, avec sa queue). */
    public static final int LARGEUR_MAX = 7;

    /**
     * Les lettres, ligne du haut en premier ; « X » = un bloc. Les lignes 8 et plus (facultatives) sont sous la ligne
     * de base. Toutes les lignes d'une lettre ont la même longueur (sa largeur).
     */
    static final Map<Character, String[]> LETTRES = Map.of(
            'L', new String[]{
                "XX    ",
                "XX    ",
                "XX    ",
                "XX    ",
                "XX    ",
                "XX    ",
                "XXXXXX",
                "XXXXXX"},
            'E', new String[]{
                "XXXXXX",
                "XXXXXX",
                "XX    ",
                "XXXXX ",
                "XXXXX ",
                "XX    ",
                "XXXXXX",
                "XXXXXX"},
            'Q', new String[]{
                " XXXX  ",
                "XXXXXX ",
                "XX  XX ",
                "XX  XX ",
                "XX  XX ",
                "XX XXX ",
                "XXXXXX ",
                " XXXXX ",
                "    XXX",
                "     XX"},
            'G', new String[]{
                " XXXXX",
                "XXXXXX",
                "XX    ",
                "XX XXX",
                "XX XXX",
                "XX  XX",
                "XXXXXX",
                " XXXX "});

    private Police() {
    }

    /** Largeur d'une lettre (0 si la police ne la connaît pas). */
    public static int largeur(char c) {
        String[] g = LETTRES.get(Character.toUpperCase(c));
        return g == null ? 0 : g[0].length();
    }

    /** Largeur d'un mot (lettres et espaces). */
    public static int largeur(String mot) {
        int n = 0;
        for (int i = 0; i < mot.length(); i++) {
            n += largeur(mot.charAt(i));
        }
        return n + Math.max(0, mot.length() - 1) * ESPACE;
    }

    /** Nombre de lignes d'un mot (capitales et queues sous la ligne de base). */
    public static int lignes(String mot) {
        int n = 0;
        for (int i = 0; i < mot.length(); i++) {
            String[] g = LETTRES.get(Character.toUpperCase(mot.charAt(i)));
            n = Math.max(n, g == null ? 0 : g.length);
        }
        return n;
    }

    /** Ce qu'il faut savoir pour poser un bloc d'une lettre. */
    @FunctionalInterface
    public interface Pose {
        /**
         * @param colonne colonne dans le mot, de 0 (à gauche pour qui lit) à {@link #largeur} - 1
         * @param ligne   ligne depuis le haut (0) ; {@link #HAUTEUR} et plus : sous la ligne de base
         * @param lettre  numéro de la lettre dans le mot
         */
        void bloc(int colonne, int ligne, int lettre);
    }

    /** Parcourt les blocs d'un mot. */
    public static void pourChaqueBloc(String mot, Pose pose) {
        int x0 = 0;
        for (int i = 0; i < mot.length(); i++) {
            String[] g = LETTRES.get(Character.toUpperCase(mot.charAt(i)));
            if (g == null) {
                x0 += ESPACE; // comme largeur(mot) : une lettre inconnue ne prend que son espace
                continue;
            }
            for (int l = 0; l < g.length; l++) {
                for (int c = 0; c < g[l].length(); c++) {
                    if (g[l].charAt(c) == 'X') {
                        pose.bloc(x0 + c, l, i);
                    }
                }
            }
            x0 += g[0].length() + ESPACE;
        }
    }

    /** La police connaît-elle cette lettre ? */
    public static boolean connait(char c) {
        return LETTRES.containsKey(Character.toUpperCase(c));
    }
}
