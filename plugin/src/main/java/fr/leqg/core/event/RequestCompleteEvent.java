package fr.leqg.core.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Déclenché (thread principal) quand une offrande (requête du Cœur) est entièrement remplie,
 * APRÈS l'attribution des Lueurs. {@code rite} = offrande finale du chapitre.
 */
public final class RequestCompleteEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int chapter;
    private final boolean rite;
    private final int lueursGranted;
    private final @Nullable Player completedBy;

    public RequestCompleteEvent(int chapter, boolean rite, int lueursGranted, @Nullable Player completedBy) {
        this.chapter = chapter;
        this.rite = rite;
        this.lueursGranted = lueursGranted;
        this.completedBy = completedBy;
    }

    /** Chapitre pendant lequel l'offrande a été remplie. */
    public int getChapter() {
        return chapter;
    }

    public boolean isRite() {
        return rite;
    }

    public int getLueursGranted() {
        return lueursGranted;
    }

    /** Joueur qui a déposé les derniers objets (peut être null). */
    public @Nullable Player getCompletedBy() {
        return completedBy;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
