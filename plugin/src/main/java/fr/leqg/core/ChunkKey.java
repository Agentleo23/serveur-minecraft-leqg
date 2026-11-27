package fr.leqg.core;

/** Utilitaires pour identifier un chunk (x, z) par un long, comme le fait Minecraft. */
public final class ChunkKey {

    private ChunkKey() {
    }

    public static long of(int chunkX, int chunkZ) {
        return ((long) chunkX & 0xFFFFFFFFL) | (((long) chunkZ & 0xFFFFFFFFL) << 32);
    }

    public static int x(long key) {
        return (int) key;
    }

    public static int z(long key) {
        return (int) (key >>> 32);
    }

    /** Coordonnée de chunk d'une coordonnée de bloc (gère les négatifs). */
    public static int blockToChunk(int block) {
        return block >> 4;
    }

    public static int blockToChunk(double coord) {
        return ((int) Math.floor(coord)) >> 4;
    }

    /** "x,z" */
    public static String format(long key) {
        return x(key) + "," + z(key);
    }

    /** Parse "x,z" ; null si invalide. */
    public static Long parse(String s) {
        if (s == null) {
            return null;
        }
        String[] parts = s.split(",");
        if (parts.length != 2) {
            return null;
        }
        try {
            return of(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
