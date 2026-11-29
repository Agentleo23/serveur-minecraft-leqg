package fr.leqg.minijeux.monde.maquette;

import java.util.Map;

/**
 * Une police de lettres en blocs, grasse et lisible de loin (logique pure), dans l'esprit des lettres de l'icône du
 * serveur : 6 blocs de large, 8 de haut (jambages verticaux de 2 blocs), plus un bloc de queue sous le Q. Pour les
 * enseignes « LEQG » et « QG » des cartes.
 */
public final class Police {

    /** Largeur d'une lettre, hauteur des capitales, espace entre deux lettres. */
    public static final int LARGEUR = 6;
    public static final int HAUTEUR = 8;
    public static final int ESPACE = 2;

    /** Les lettres, ligne du haut en premier ; « X » = un bloc. La ligne 8 (facultative) est sous la ligne de base. */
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
                " XXXX ",
                "XXXXXX",
                "XX  XX",
                "XX  XX",
                "XX  XX",
                "XX XXX",
                "XXXXXX",
                " XXXX ",
                "    XX"},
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

    /** Largeur d'un mot (lettres et espaces). */
    public static int largeur(String mot) {
        return mot.length() * LARGEUR + Math.max(0, mot.length() - 1) * ESPACE;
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
        for (int i = 0; i < mot.length(); i++) {
            String[] g = LETTRES.get(Character.toUpperCase(mot.charAt(i)));
            if (g == null) {
                continue;
            }
            int x0 = i * (LARGEUR + ESPACE);
            for (int l = 0; l < g.length; l++) {
                for (int c = 0; c < g[l].length(); c++) {
                    if (g[l].charAt(c) == 'X') {
                        pose.bloc(x0 + c, l, i);
                    }
                }
            }
        }
    }

    /** La police connaît-elle cette lettre ? */
    public static boolean connait(char c) {
        return LETTRES.containsKey(Character.toUpperCase(c));
    }
}
