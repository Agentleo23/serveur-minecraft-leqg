package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** La porte vers une partie de Parkour et Dropper depuis le reste du plugin : pour le banc de test. */
public final class PorteParkour {

    private PorteParkour() {
    }

    /** L'état d'une partie (et de ce joueur) ; null si ce n'est pas une partie de Parkour et Dropper. */
    public static @Nullable String etat(Partie partie, @Nullable Player p) {
        return partie.jeu() instanceof PartieParkour j ? j.etatBanc(p) : null;
    }

    /** Les points (Parkour) ou l'eau de chaque puits (Dropper) : « x,y,z;… » ; null si ce n'est pas ce jeu. */
    public static @Nullable String cibles(Partie partie) {
        return partie.jeu() instanceof PartieParkour j ? j.ciblesBanc() : null;
    }
}
