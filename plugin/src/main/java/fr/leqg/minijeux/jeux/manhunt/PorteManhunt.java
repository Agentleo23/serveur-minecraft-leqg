package fr.leqg.minijeux.jeux.manhunt;

import fr.leqg.minijeux.jeu.Partie;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** La porte vers une partie de Manhunt depuis le reste du plugin : pour le banc de test. */
public final class PorteManhunt {

    private PorteManhunt() {
    }

    /** L'état d'une partie (et de ce joueur) ; null si ce n'est pas une partie de Manhunt. */
    public static @Nullable String etat(Partie partie, @Nullable Player p) {
        return partie.jeu() instanceof PartieManhunt j ? j.etatBanc(p) : null;
    }

    /** Fait comme si le dragon venait de mourir (banc de test) ; false si ce n'est pas une partie de Manhunt. */
    public static boolean dragonTue(Partie partie, @Nullable Player tueur) {
        if (partie.jeu() instanceof PartieManhunt j) {
            j.dragonTue(tueur);
            return true;
        }
        return false;
    }

    /** Banc de test : fait comme si la partie avait commencé {@code sec} secondes plus tôt (le temps limite). */
    public static boolean avancer(Partie partie, int sec) {
        if (partie.jeu() instanceof PartieManhunt j) {
            partie.decalerLeTemps(sec * 1000L);
            j.decaler(sec * 1000L);
            return true;
        }
        return false;
    }
}
