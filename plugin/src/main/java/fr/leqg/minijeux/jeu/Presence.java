package fr.leqg.minijeux.jeu;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Qui une partie a le droit de toucher (logique pure, testée). Une partie ne vide un inventaire, ne change un mode de
 * jeu, n'élimine ou ne téléporte que les joueurs qui sont vraiment là : dans son arène, aux mini-jeux, avec leur
 * coffre de survie (marqueur posé, pas en quarantaine) et pas en plein passage d'un espace à l'autre. Un joueur de la
 * partie qui est ailleurs (rentré en survie, déconnecté…) compte comme un abandon : il n'est plus jamais touché.
 */
public final class Presence {

    /** Où est un joueur pour une partie. */
    public enum Ou {
        /** Dans le monde attendu, aux mini-jeux, avec son coffre : la partie peut agir sur lui. */
        ICI,
        /** En plein passage (départ ou retour en survie) : on n'y touche pas, on attend. */
        EN_PASSAGE,
        /** Ailleurs (survie, autre monde, hors ligne, sans coffre, en quarantaine) : jamais touché, abandon. */
        AILLEURS
    }

    /** Une partie vue par le module : nettoyée ou non, et le joueur en fait-il encore partie. */
    public interface Inscrite {
        boolean nettoyee();

        /** En jeu, éliminé ou venu regarder : oui ; parti (abandon) ou inconnu : non. */
        boolean actif(UUID id);
    }

    private Presence() {
    }

    /**
     * @param enLigne     le joueur est connecté
     * @param dansCeMonde il est dans le monde attendu (l'arène, ou le salon au moment d'entrer dans l'arène)
     * @param auxMiniJeux son monde est dans l'espace des mini-jeux
     * @param marque      son coffre de survie tient sa survie (marqueur de session posé)
     * @param quarantaine son coffre attend un admin
     * @param enPassage   il part ou revient en ce moment
     */
    public static Ou ou(boolean enLigne, boolean dansCeMonde, boolean auxMiniJeux, boolean marque, boolean quarantaine,
                        boolean enPassage) {
        if (!enLigne) {
            return Ou.AILLEURS;
        }
        if (enPassage) {
            return Ou.EN_PASSAGE;
        }
        if (!dansCeMonde || !auxMiniJeux || !marque || quarantaine) {
            return Ou.AILLEURS;
        }
        return Ou.ICI;
    }

    /** Le joueur fait-il encore partie de la partie : venu regarder, ou participant qui ne l'a pas quittée. */
    public static boolean actif(@Nullable Participant participant, boolean visiteur) {
        return visiteur || (participant != null && participant.statut() != Participant.Statut.PARTI);
    }

    /** La partie (pas encore nettoyée) dont ce joueur fait encore partie, jamais une partie qu'il a quittée. */
    public static <T extends Inscrite> @Nullable T partieDe(Collection<T> parties, UUID id) {
        for (T p : parties) {
            if (!p.nettoyee() && p.actif(id)) {
                return p;
            }
        }
        return null;
    }

    /** Toutes les parties (pas encore nettoyées) dont ce joueur fait encore partie : on les quitte toutes. */
    public static <T extends Inscrite> List<T> partiesDe(Collection<T> parties, UUID id) {
        List<T> out = new ArrayList<>();
        for (T p : parties) {
            if (!p.nettoyee() && p.actif(id)) {
                out.add(p);
            }
        }
        return out;
    }
}
