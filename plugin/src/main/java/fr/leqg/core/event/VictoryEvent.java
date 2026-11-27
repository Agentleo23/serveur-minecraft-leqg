package fr.leqg.core.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Déclenché (thread principal) quand le Dragon de l'End est vaincu pour la première fois :
 * la Brume est déjà dissipée (GameState.isVictory() == true).
 */
public final class VictoryEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final List<String> heroes;

    public VictoryEvent(List<String> heroes) {
        this.heroes = List.copyOf(heroes);
    }

    /** Noms des héros (contributeurs + présents au combat). */
    public List<String> getHeroes() {
        return heroes;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
