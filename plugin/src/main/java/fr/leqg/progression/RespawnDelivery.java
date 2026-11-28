package fr.leqg.progression;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Récompenses mises de côté qui attendent la réapparition d'un joueur (logique pure, testée) : à l'heure de la remise
 * prévue à sa connexion, il était sur l'écran de mort. Elles lui sont remises dès qu'il réapparaît, quel que soit le
 * temps passé sur cet écran, mais jamais avant cette heure-là (donc toujours après le message de transparence et
 * l'accueil).
 *
 * <p>Rien n'est sauvegardé ici : les récompenses elles-mêmes restent mises de côté (data.yml) tant qu'elles ne sont
 * pas remises. Un joueur qui part, ou un arrêt du serveur, ne perd donc rien : elles attendent sa prochaine connexion.
 * Et rien n'est remis deux fois : le module retire les récompenses de leur liste avant de les donner.</p>
 */
final class RespawnDelivery {

    /** Joueur → nombre de rites passés (pour le titre du message : retour d'un absent ou part d'un nouveau venu). */
    private final Map<UUID, Integer> waiting = new HashMap<>();

    /** Connexion : une réapparition ne remet rien avant l'heure de la remise prévue à cette connexion. */
    void joined(UUID id) {
        waiting.remove(id);
    }

    /** À l'heure de la remise, le joueur est sur l'écran de mort et des récompenses l'attendent. */
    void dead(UUID id, int pastRites) {
        waiting.put(id, Math.max(0, pastRites));
    }

    /**
     * Le joueur réapparaît.
     *
     * @return le nombre de rites passés si la remise attendait ce moment (elle se fait maintenant), sinon null
     */
    @Nullable Integer respawned(UUID id) {
        return waiting.remove(id);
    }

    /** Le joueur part, ou ses récompenses viennent de lui être remises : plus rien n'attend sa réapparition. */
    void forget(UUID id) {
        waiting.remove(id);
    }

    /** true si une remise attend la réapparition de ce joueur. */
    boolean isWaiting(UUID id) {
        return waiting.containsKey(id);
    }
}
