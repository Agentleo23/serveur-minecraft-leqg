package fr.leqg.core.event;

import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Déclenché (thread principal) APRÈS qu'un chunk de l'Overworld a été libéré de la Brume. */
public final class ChunkUnlockEvent extends Event {

    public enum Cause {
        /** Zone de départ, à la création du Sanctuaire. */
        START,
        /** Un joueur a dépensé une Lueur. */
        LUEUR,
        /** Commande admin. */
        ADMIN,
        /** Récompense (quête, rite...). */
        REWARD
    }

    private static final HandlerList HANDLERS = new HandlerList();

    private final World world;
    private final int chunkX;
    private final int chunkZ;
    private final @Nullable Player player;
    private final Cause cause;

    public ChunkUnlockEvent(World world, int chunkX, int chunkZ, @Nullable Player player, Cause cause) {
        this.world = world;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.player = player;
        this.cause = cause;
    }

    public World getWorld() {
        return world;
    }

    public int getChunkX() {
        return chunkX;
    }

    public int getChunkZ() {
        return chunkZ;
    }

    /** Joueur à l'origine (peut être null). */
    public @Nullable Player getPlayer() {
        return player;
    }

    public Cause getCause() {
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
