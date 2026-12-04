package fr.leqg.minijeux.jeux.tntrun;

/**
 * Un étage du TNT Run (logique pure) : une couche de sable, de gravier ou de poudre de béton posée sur une couche de
 * TNT. Là où un joueur passe, le bloc et la TNT dessous tombent juste après.
 *
 * @param numero  0 pour l'étage du bas
 * @param y       hauteur du dessus (la TNT est juste dessous)
 * @param nom     sa couleur, en français (« bleu ciel », « sable rouge ») : on sait où l'on est
 * @param couleur la même couleur pour le tableau (« #8ec5fc »)
 * @param masque  ses colonnes
 */
public record Etage(int numero, int y, String nom, String couleur, Masque masque) {

    public boolean contient(int x, int z) {
        return masque.contient(x, z);
    }
}
