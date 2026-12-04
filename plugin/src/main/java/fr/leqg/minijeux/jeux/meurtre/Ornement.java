package fr.leqg.minijeux.jeux.meurtre;

import java.util.List;

/**
 * Ce qui ne s'écrit pas avec des blocs seuls (logique pure) : le texte d'une pancarte, un tableau, un cadre avec un
 * objet, un mannequin. Posé par la partie au début (thread principal), dans le monde jetable de l'arène : rien ne se
 * casse ni ne se ramasse (voir {@link EcouteurMeurtre}). Les faces : « north », « south », « east », « west » (le côté
 * vers lequel l'ornement regarde : celui d'où on le voit).
 */
public sealed interface Ornement {

    /** Au début d'une ligne de pancarte : la ligne est écrite en gras (le reste est du texte simple, jamais balisé). */
    String GRAS = "<bold>";

    int x();

    int y();

    int z();

    /**
     * Le texte d'une pancarte murale (le bloc est posé par la carte) : quatre lignes au plus (texte simple ; une
     * ligne qui commence par {@link #GRAS} est en gras), qui
     * brillent dans le noir si {@code lumineux}.
     */
    record Pancarte(int x, int y, int z, List<String> lignes, String couleur, boolean lumineux) implements Ornement {
        public Pancarte {
            lignes = List.copyOf(lignes);
            if (lignes.size() > 4) {
                throw new IllegalArgumentException("quatre lignes au plus");
            }
        }
    }

    /**
     * Un tableau accroché au mur derrière ({@code x}, {@code y}, {@code z}), qui regarde vers {@code face} ; {@code motif}
     * : le nom d'un tableau de Minecraft (« kebab », « wanderer »…), d'une seule case de large ou haut si possible.
     */
    record Tableau(int x, int y, int z, String face, String motif) implements Ornement {
    }

    /** Un cadre fixe accroché au mur derrière ({@code x}, {@code y}, {@code z}), avec un objet (« clock », « stick »…). */
    record Cadre(int x, int y, int z, String face, String objet) implements Ornement {
    }

    /** Un mannequin de couture : un support d'armure sans bras, avec une tunique, qui ne bouge pas. */
    record Mannequin(int x, int y, int z, float yaw, String tunique) implements Ornement {
    }
}
