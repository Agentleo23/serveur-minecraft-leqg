package fr.leqg.social.voice;

/**
 * Icônes 16×16 (ARGB) des catégories de volume LEQG affichées dans le menu du mod Simple Voice Chat
 * (« Radio » et « Écoute »), dessinées par le code : des ondes qui partent d'un coin.
 *
 * <p>Les dessins sont symétriques par rapport à la diagonale et n'utilisent que des couleurs dont les
 * composantes rouge et bleue sont égales : l'icône reste juste même si le client lit le tableau en
 * [y][x] au lieu de [x][y], ou en ABGR au lieu de ARGB.</p>
 */
public final class VolumeIcons {

    public static final int SIZE = 16;

    private VolumeIcons() {
    }

    /** Icône « Radio » : antenne + ondes vertes. */
    public static int[][] radio() {
        return waves(0xFF6E6E6E, 0xFF4CFF4C, 0xFFB4FFB4);
    }

    /** Icône « Écoute » : ondes mauves (couleur de la modération). */
    public static int[][] spy() {
        return waves(0xFF6E6E6E, 0xFFE070E0, 0xFFF4C0F4);
    }

    private static int[][] waves(int dot, int strong, int light) {
        int[][] icon = new int[SIZE][SIZE];
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                double d = Math.sqrt(x * x + y * y);
                int color = 0; // transparent
                if (d < 3.2) {
                    color = dot;
                } else if (d >= 5.5 && d < 7.0) {
                    color = strong;
                } else if (d >= 9.0 && d < 10.5) {
                    color = light;
                } else if (d >= 12.5 && d < 14.0) {
                    color = strong;
                }
                icon[x][y] = color;
            }
        }
        return icon;
    }
}
