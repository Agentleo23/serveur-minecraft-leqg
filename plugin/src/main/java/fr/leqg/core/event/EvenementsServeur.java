package fr.leqg.core.event;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Les événements du serveur (arrêt prévu, maintenance, sanction…) que le noyau signale à qui veut les noter.
 *
 * <p>Le noyau ne dépend d'aucun module : il appelle {@link #signaler} et, si personne n'est branché (module Discord
 * désactivé, le cas par défaut), il ne se passe rien. Le module Discord se branche à son démarrage
 * ({@link #brancher}) et note chaque événement dans son journal ({@code plugins/LEQG/discord/evenements.jsonl}).
 * Un récepteur qui plante n'empêche jamais l'action qui a signalé l'événement.</p>
 *
 * <p>Sûr entre threads (le récepteur est un {@code volatile} ; c'est à lui d'être sûr).</p>
 */
public final class EvenementsServeur {

    private static volatile @Nullable BiConsumer<String, Map<String, Object>> recepteur;

    private EvenementsServeur() {
    }

    /** Branche le récepteur (remplace l'ancien). */
    public static void brancher(BiConsumer<String, Map<String, Object>> r) {
        recepteur = r;
    }

    /** Débranche le récepteur s'il est toujours celui-là. */
    public static void debrancher(BiConsumer<String, Map<String, Object>> r) {
        if (recepteur == r) {
            recepteur = null;
        }
    }

    /** Quelqu'un écoute-t-il ? */
    public static boolean branche() {
        return recepteur != null;
    }

    /**
     * Signale un événement {@code type} (ex. « arret-prevu ») avec ses données, données par paires clé, valeur
     * (une valeur null est omise). Ne lève jamais d'exception.
     */
    public static void signaler(String type, Object... clesValeurs) {
        BiConsumer<String, Map<String, Object>> r = recepteur;
        if (r == null) {
            return;
        }
        try {
            Map<String, Object> donnees = new LinkedHashMap<>();
            for (int i = 0; i + 1 < clesValeurs.length; i += 2) {
                if (clesValeurs[i + 1] != null) {
                    donnees.put(String.valueOf(clesValeurs[i]), clesValeurs[i + 1]);
                }
            }
            r.accept(type, donnees);
        } catch (Throwable t) {
            // un journal qui plante ne doit jamais empêcher un redémarrage, une maintenance ou une sanction
        }
    }
}
