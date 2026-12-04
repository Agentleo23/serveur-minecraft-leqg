package fr.leqg.minijeux.jeux.dessine;

import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.entity.Player;

/** La porte du chat des salons vers une partie de Dessine et devine (la partie elle-même reste dans son paquet). */
public final class PartieDessineChat {

    private PartieDessineChat() {
    }

    /** Si c'est une partie de Dessine et devine, le message lui est donné ; sinon rien. */
    public static boolean ecrire(Partie partie, Player p, String texte) {
        if (partie.jeu() instanceof PartieDessine d) {
            d.ecrire(p, texte);
            return true;
        }
        return false;
    }
}
