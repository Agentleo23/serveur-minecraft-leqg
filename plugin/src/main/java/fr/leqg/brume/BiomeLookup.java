package fr.leqg.brume;

import fr.leqg.core.ChunkKey;
import net.kyori.adventure.text.Component;
import org.bukkit.World;
import org.bukkit.block.Biome;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Biome « de surface » d'un chunk, calculé par le générateur SANS charger ni générer le chunk
 * ({@link World#getComputedBiome}), mis en cache (les biomes ne changent pas).
 *
 * <p>On interroge le générateur bien au-dessus du relief : seuls les biomes de surface y existent
 * (pas de grottes luxuriantes ou de Deep Dark), ce qui donne le biome que les joueurs verront en arrivant.</p>
 */
final class BiomeLookup {

    /** Hauteur d'interrogation (au-dessus de tout relief naturel, sous la limite du monde). */
    private static final int PROBE_Y = 240;
    private static final int MAX_ENTRIES = 8192;

    private final Map<Long, Biome> cache = new LinkedHashMap<>(512, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Biome> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    Biome biome(World w, int chunkX, int chunkZ) {
        long key = ChunkKey.of(chunkX, chunkZ);
        Biome b = cache.get(key);
        if (b == null) {
            int y = Math.min(w.getMaxHeight() - 1, PROBE_Y);
            b = w.getComputedBiome(chunkX * 16 + 8, y, chunkZ * 16 + 8);
            cache.put(key, b);
        }
        return b;
    }

    void clear() {
        cache.clear();
    }

    /** Nom traduit par le client (« Forêt de bouleaux » pour un client en français). */
    static Component name(Biome b) {
        return Component.translatable(b.translationKey());
    }
}
