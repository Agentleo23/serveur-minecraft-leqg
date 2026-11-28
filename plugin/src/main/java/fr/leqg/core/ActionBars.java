package fr.leqg.core;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Priorité des barres d'action (logique pure, THREAD-SAFE).
 *
 * <p>Un joueur ne voit qu'UNE barre d'action à la fois : le dernier message envoyé remplace le précédent.
 * L'indicateur permanent de {@code /ecoute} (module chat, rafraîchi régulièrement) a donc la priorité LA PLUS
 * BASSE : tout message ponctuel « réserve » la barre de ce joueur pendant quelques secondes ({@link #hold}),
 * et l'indicateur attend la fin de la réservation avant de se réafficher ({@link #isHeld}).</p>
 *
 * <p><b>Rien à faire dans les modules</b> : {@link Msg#actionBar(org.bukkit.entity.Player, String,
 * net.kyori.adventure.text.minimessage.tag.resolver.TagResolver...)} réserve automatiquement la barre
 * {@link #DEFAULT_HOLD_MS} (avertissements de la Brume, quêtes, Nuit de Brume, coffres, protection du
 * Sanctuaire, radio...). Pour une autre durée : {@code msg.actionBar(joueur, millis, texte, ...)}.
 * Seul un affichage de fond (l'indicateur d'écoute) passe par {@code player.sendActionBar} sans réserver.</p>
 */
public final class ActionBars {

    /** Réservation d'un message ponctuel : la barre vanilla reste lisible ~3 s. */
    public static final long DEFAULT_HOLD_MS = 3000;
    /** Plafond d'une réservation (un module ne peut pas confisquer la barre). */
    public static final long MAX_HOLD_MS = 10_000;

    private static final ActionBars SHARED = new ActionBars();

    private final Map<UUID, Long> heldUntil = new ConcurrentHashMap<>();

    /** Instance commune à tout le plugin (utilisée par {@link Msg#actionBar} et par l'indicateur d'écoute). */
    public static ActionBars shared() {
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
        if (player == null) {
            return false;
        }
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

    /** Fin de réservation anticipée (ex. l'admin vient de taper /ecoute : son état passe avant le reste). */
    public void release(UUID player) {
        if (player != null) {
            heldUntil.remove(player);
        }
    }

    /** Déconnexion : rien ne doit traîner. */
    public void forget(UUID player) {
        release(player);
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
