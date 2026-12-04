package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.Locale;
import java.util.Map;

/**
 * Une petite police de 3 × 5 cases (logique pure, testée) : les enseignes des salles (« ATELIER QG ») et les mots
 * posés sur le tableau à la fin (« BRAVO »). Lettres capitales sans accents, chiffres, quelques signes.
 */
public final class Lettres {

    public static final int LARGEUR = 3;
    public static final int HAUTEUR = 5;

    private static final Map<Character, String[]> G = Map.ofEntries(
            Map.entry('A', new String[]{".X.", "X.X", "XXX", "X.X", "X.X"}),
            Map.entry('B', new String[]{"XX.", "X.X", "XX.", "X.X", "XX."}),
            Map.entry('C', new String[]{".XX", "X..", "X..", "X..", ".XX"}),
            Map.entry('D', new String[]{"XX.", "X.X", "X.X", "X.X", "XX."}),
            Map.entry('E', new String[]{"XXX", "X..", "XX.", "X..", "XXX"}),
            Map.entry('F', new String[]{"XXX", "X..", "XX.", "X..", "X.."}),
            Map.entry('G', new String[]{".XX", "X..", "X.X", "X.X", ".XX"}),
            Map.entry('H', new String[]{"X.X", "X.X", "XXX", "X.X", "X.X"}),
            Map.entry('I', new String[]{"XXX", ".X.", ".X.", ".X.", "XXX"}),
            Map.entry('J', new String[]{"..X", "..X", "..X", "X.X", ".X."}),
            Map.entry('K', new String[]{"X.X", "X.X", "XX.", "X.X", "X.X"}),
            Map.entry('L', new String[]{"X..", "X..", "X..", "X..", "XXX"}),
            Map.entry('M', new String[]{"X.X", "XXX", "XXX", "X.X", "X.X"}),
            Map.entry('N', new String[]{"XX.", "X.X", "X.X", "X.X", "X.X"}),
            Map.entry('O', new String[]{".X.", "X.X", "X.X", "X.X", ".X."}),
            Map.entry('P', new String[]{"XX.", "X.X", "XX.", "X..", "X.."}),
            Map.entry('Q', new String[]{".X.", "X.X", "X.X", "XX.", ".XX"}),
            Map.entry('R', new String[]{"XX.", "X.X", "XX.", "X.X", "X.X"}),
            Map.entry('S', new String[]{".XX", "X..", ".X.", "..X", "XX."}),
            Map.entry('T', new String[]{"XXX", ".X.", ".X.", ".X.", ".X."}),
            Map.entry('U', new String[]{"X.X", "X.X", "X.X", "X.X", "XXX"}),
            Map.entry('V', new String[]{"X.X", "X.X", "X.X", "X.X", ".X."}),
            Map.entry('W', new String[]{"X.X", "X.X", "XXX", "XXX", "X.X"}),
            Map.entry('X', new String[]{"X.X", "X.X", ".X.", "X.X", "X.X"}),
            Map.entry('Y', new String[]{"X.X", "X.X", ".X.", ".X.", ".X."}),
            Map.entry('Z', new String[]{"XXX", "..X", ".X.", "X..", "XXX"}),
            Map.entry('0', new String[]{"XXX", "X.X", "X.X", "X.X", "XXX"}),
            Map.entry('1', new String[]{".X.", "XX.", ".X.", ".X.", "XXX"}),
            Map.entry('2', new String[]{"XX.", "..X", ".X.", "X..", "XXX"}),
            Map.entry('3', new String[]{"XX.", "..X", ".X.", "..X", "XX."}),
            Map.entry('4', new String[]{"X.X", "X.X", "XXX", "..X", "..X"}),
            Map.entry('5', new String[]{"XXX", "X..", "XX.", "..X", "XX."}),
            Map.entry('6', new String[]{".XX", "X..", "XXX", "X.X", "XXX"}),
            Map.entry('7', new String[]{"XXX", "..X", ".X.", ".X.", ".X."}),
            Map.entry('8', new String[]{"XXX", "X.X", "XXX", "X.X", "XXX"}),
            Map.entry('9', new String[]{"XXX", "X.X", "XXX", "..X", "XX."}),
            Map.entry('!', new String[]{".X.", ".X.", ".X.", "...", ".X."}),
            Map.entry('?', new String[]{"XX.", "..X", ".X.", "...", ".X."}),
            Map.entry('+', new String[]{"...", ".X.", "XXX", ".X.", "..."}),
            Map.entry('=', new String[]{"...", "XXX", "...", "XXX", "..."}),
            Map.entry('-', new String[]{"...", "...", "XXX", "...", "..."}),
            Map.entry('\'', new String[]{".X.", ".X.", "...", "...", "..."}));

    private Lettres() {
    }

    public static boolean connait(char c) {
        return c == ' ' || G.containsKey(Character.toUpperCase(c));
    }

    /** Largeur d'un texte en cases (une case entre deux lettres, deux pour une espace). */
    public static int largeur(String texte) {
        int w = 0;
        for (int i = 0; i < texte.length(); i++) {
            w += (i > 0 ? 1 : 0) + (texte.charAt(i) == ' ' ? 1 : LARGEUR);
        }
        return w;
    }

    /** La case (x, y) (y = 0 en haut) de la lettre est-elle pleine ? */
    static boolean plein(char c, int x, int y) {
        String[] g = G.get(Character.toUpperCase(c));
        return g != null && g[y].charAt(x) == 'X';
    }

    /** Une case pleine d'un texte. */
    public interface Pose {
        /** @param x de gauche à droite ; @param y de 0 (haut) à 4 (bas) ; @param lettre le rang de la lettre */
        void bloc(int x, int y, int lettre);
    }

    public static void pourChaque(String texte, Pose pose) {
        String t = texte.toUpperCase(Locale.ROOT);
        int x0 = 0;
        int rang = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (i > 0) {
                x0++;
            }
            if (c == ' ') {
                x0 += 1;
                continue;
            }
            for (int y = 0; y < HAUTEUR; y++) {
                for (int x = 0; x < LARGEUR; x++) {
                    if (plein(c, x, y)) {
                        pose.bloc(x0 + x, y, rang);
                    }
                }
            }
            x0 += LARGEUR;
            rang++;
        }
    }

    /**
     * Écrit un texte debout dans la maquette : le haut de la première lettre en ({@code x}, {@code yHaut},
     * {@code z}), les lettres vers la droite du lecteur ({@code dx}, {@code dz}).
     *
     * @param blocs le bloc de chaque lettre (en boucle : une couleur par lettre)
     */
    public static void ecrire(Maquette m, String texte, int x, int yHaut, int z, int dx, int dz, String... blocs) {
        pourChaque(texte, (cx, cy, rang) -> m.poser(x + dx * cx, yHaut - cy, z + dz * cx, blocs[rang % blocs.length]));
    }

    /** Le texte en image pour le tableau (null = case vide), lignes du haut vers le bas. */
    public static Couleur[][] image(String texte, Couleur... couleurs) {
        Couleur[][] out = new Couleur[HAUTEUR][largeur(texte)];
        pourChaque(texte, (x, y, rang) -> out[y][x] = couleurs[rang % couleurs.length]);
        return out;
    }
}
