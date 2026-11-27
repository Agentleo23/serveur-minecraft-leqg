package fr.leqg.social;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Priorité des barres d'action (logique pure, THREAD-SAFE).
 *
 * <p>Un joueur ne voit qu'UNE barre d'action à la fois : le dernier message envoyé remplace le précédent.
 * L'indicateur permanent de {@code /ecoute} (rafraîchi régulièrement) a donc la priorité LA PLUS BASSE :
 * tout message ponctuel (talkie-walkie allumé, canal changé, rappel de mute, avertissement de la Brume...)
 * « réserve » la barre de ce joueur pendant quelques secondes avec {@link #hold}, et l'indicateur attend la
 * fin de la réservation avant de se réafficher ({@link #isHeld}).</p>
 *
 * <p>Ordre conseillé : avertissements de jeu (Brume, protections) et modération ≈ 3 s ; retour d'une action
 * du joueur (radio, progression de quête) ≈ 2,5 s ; indicateur d'écoute : seulement quand la barre est libre.
 * Les autres modules réservent la barre par {@code plugin.chat().reserveActionBar(joueur, ms)}.</p>
 */
public final class ActionBarGate {

    /** Réservation par défaut d'un message ponctuel (la barre vanilla reste lisible ~3 s). */
    public static final long DEFAULT_HOLD_MS = 2500;
    /** Plafond d'une réservation (un module ne peut pas confisquer la barre). */
    public static final long MAX_HOLD_MS = 10_000;

    private static final ActionBarGate SHARED = new ActionBarGate();

    private final Map<UUID, Long> heldUntil = new ConcurrentHashMap<>();

    /** Instance commune aux modules chat et voice (et aux autres modules, via ChatModule). */
    public static ActionBarGate shared() {
        return SHARED;
    }

    /** Réserve la barre d'action de {@code player} pendant {@code durationMs} (la plus longue réservation gagne). */
    public void hold(UUID player, long nowMillis, long durationMs) {
        if (player == null || durationMs <= 0) {
            return;
        }
        long until = nowMillis + Math.min(durationMs, MAX_HOLD_MS);
        heldUntil.merge(player, until, Math::max);
    }

    /** true si un message plus important occupe encore la barre de {@code player}. */
    public boolean isHeld(UUID player, long nowMillis) {
        Long until = heldUntil.get(player);
        if (until == null) {
            return false;
        }
        if (nowMillis >= until) {
            heldUntil.remove(player, until);
            return false;
        }
        return true;
    }

    /** Fin de réservation anticipée (ex. un message effacé). */
    public void release(UUID player) {
        heldUntil.remove(player);
    }

    /** Déconnexion : rien ne doit traîner. */
    public void forget(UUID player) {
        heldUntil.remove(player);
    }

    public void clear() {
        heldUntil.clear();
    }

    int size() {
        return heldUntil.size();
    }

    /**
     * Faut-il (r)envoyer l'indicateur d'écoute à un admin ?
     *
     * @param lastKey     contenu du dernier indicateur envoyé (null = jamais envoyé ou effacé)
     * @param lastSentAt  heure du dernier envoi (ms)
     * @param key         contenu actuel de l'indicateur
     * @param nowMillis   maintenant
     * @param held        la barre est réservée par un message plus important
     * @param keepAliveMs rafraîchissement quand rien ne change (la barre vanilla s'efface après ~3 s)
     */
    public static boolean shouldSendIndicator(String lastKey, long lastSentAt, String key, long nowMillis,
                                              boolean held, long keepAliveMs) {
        if (held) {
            return false;
        }
        if (lastKey == null || !lastKey.equals(key)) {
            return true; // quelqu'un se met à parler / se tait : tout de suite
        }
        return nowMillis - lastSentAt >= keepAliveMs;
    }
}
