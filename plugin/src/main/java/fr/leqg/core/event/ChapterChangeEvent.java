package fr.leqg.core.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Déclenché (thread principal) APRÈS un changement de chapitre (le nouveau chapitre est déjà
 * enregistré dans GameState). {@code silent} = changement admin sans mise en scène.
 *
 * <p>Repères : chapitre 4 = le Nether s'ouvre ; chapitre 5 = le portail de l'End apparaît au Sanctuaire.</p>
 */
public final class ChapterChangeEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int oldChapter;
    private final int newChapter;
    private final boolean silent;

    public ChapterChangeEvent(int oldChapter, int newChapter, boolean silent) {
        this.oldChapter = oldChapter;
        this.newChapter = newChapter;
        this.silent = silent;
    }

    public int getOldChapter() {
        return oldChapter;
    }

    public int getNewChapter() {
        return newChapter;
    }

    public boolean isSilent() {
        return silent;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
