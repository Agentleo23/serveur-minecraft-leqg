package fr.leqg.monde.util;

import java.util.Locale;
import java.util.Set;

/** Dimension d'un biome vanilla (pour savoir où le chercher). Logique pure. */
public final class BiomeWorlds {

    public enum Dimension { OVERWORLD, NETHER, END }

    private static final Set<String> NETHER = Set.of(
            "nether_wastes", "soul_sand_valley", "crimson_forest", "warped_forest", "basalt_deltas");
    private static final Set<String> END = Set.of(
            "the_end", "end_highlands", "end_midlands", "small_end_islands", "end_barrens");

    private BiomeWorlds() {
    }

    /** @param key clé du biome, avec ou sans « minecraft: » */
    public static Dimension dimensionOf(String key) {
        String k = key.trim().toLowerCase(Locale.ROOT);
        int colon = k.indexOf(':');
        if (colon >= 0) {
            k = k.substring(colon + 1);
        }
        if (NETHER.contains(k)) {
            return Dimension.NETHER;
        }
        if (END.contains(k)) {
            return Dimension.END;
        }
        return Dimension.OVERWORLD;
    }
}
