package fr.leqg.core.event;

import fr.leqg.core.espace.Espace;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Un joueur vient de changer d'espace (survie ↔ mini-jeux), une fois le passage terminé : après un départ réussi,
 * après un retour réussi, ou après le retour en survie fait à la connexion. Le module survie s'en sert pour cacher ou
 * remettre son tableau et sa liste des joueurs. Thread principal.
 */
public final class EspaceChangeEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    /** Pourquoi le joueur a changé d'espace. */
    public enum Cause {
        /** Départ vers les mini-jeux. */
        DEPART,
        /** Retour en survie (commande, objet, admin, arrêt du serveur…). */
        RETOUR,
        /** Retour en survie fait à la connexion (après une déconnexion ou un plantage aux mini-jeux). */
        CONNEXION
    }

    private final Espace from;
    private final Espace to;
    private final Cause cause;

    public EspaceChangeEvent(@NotNull Player player, Espace from, Espace to, Cause cause) {
        super(player);
        this.from = from;
        this.to = to;
        this.cause = cause;
    }

    public Espace from() {
        return from;
    }

    public Espace to() {
        return to;
    }

    public Cause cause() {
        return cause;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
