package fr.leqg.minijeux.jeux.lemur;

import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** La porte vers une partie du Mur depuis le reste du plugin : pour le banc de test, l'état des murs. */
public final class PorteLeMur {

    private PorteLeMur() {
    }

    /**
     * L'état d'une partie (banc de test) : phase, demi-côté du plateau, vague, et chaque mur (numéro, côté, milieu,
     * vitesse en blocs par tick, en route ou pas, écart au joueur) ; null si ce n'est pas une partie du Mur.
     */
    public static @Nullable String etat(Partie partie, @Nullable Player p) {
        return partie.jeu() instanceof PartieLeMur m ? m.etatBanc(p) : null;
    }
}
