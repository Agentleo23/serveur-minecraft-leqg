package fr.leqg.brume;

/**
 * Vue minimale du territoire libéré, en coordonnées de chunk.
 *
 * <p>Permet d'écrire la géométrie de la frontière ({@link BorderMath}) sans dépendre de Bukkit
 * (et donc de la tester avec JUnit).</p>
 */
@FunctionalInterface
public interface ChunkView {

    /** true si le chunk (cx, cz) est libre (on peut y aller). */
    boolean isFree(int chunkX, int chunkZ);

    /** true si le chunk est dans la Brume. */
    default boolean isLocked(int chunkX, int chunkZ) {
        return !isFree(chunkX, chunkZ);
    }

    /** true si le chunk est verrouillé mais touche (N/S/E/O) un chunk libre : il est libérable. */
    default boolean isFrontier(int chunkX, int chunkZ) {
        return !isFree(chunkX, chunkZ)
                && (isFree(chunkX + 1, chunkZ) || isFree(chunkX - 1, chunkZ)
                || isFree(chunkX, chunkZ + 1) || isFree(chunkX, chunkZ - 1));
    }
}
