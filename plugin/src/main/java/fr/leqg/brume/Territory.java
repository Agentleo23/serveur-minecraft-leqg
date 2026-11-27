package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.BrumeService;
import fr.leqg.core.ChunkKey;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Accès rapide au territoire libéré pour les écouteurs très fréquents (déplacements, blocs).
 *
 * <p>S'appuie sur {@link BrumeService} (source de vérité) mais garde l'Overworld en cache pour éviter
 * de recopier la liste des mondes à chaque événement. La Brume n'est appliquée que si elle est active
 * ET qu'au moins un chunk est libéré (sinon, par sécurité, on ne piège personne : avertissement en console).</p>
 */
final class Territory implements ChunkView {

    private final LeqgPlugin plugin;
    private World overworld;

    Territory(LeqgPlugin plugin) {
        this.plugin = plugin;
        refreshWorld();
    }

    void refreshWorld() {
        this.overworld = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
    }

    World overworld() {
        return overworld;
    }

    BrumeService service() {
        return plugin.brume();
    }

    /** true si la Brume doit être appliquée en ce moment. */
    boolean active() {
        BrumeService b = plugin.brume();
        return overworld != null && b.isEnabled() && b.unlockedCount() > 0;
    }

    /** Chunk libéré (indépendamment de l'état actif de la Brume). */
    @Override
    public boolean isFree(int chunkX, int chunkZ) {
        return plugin.brume().isUnlocked(chunkX, chunkZ);
    }

    boolean isOverworld(World w) {
        return w != null && w == overworld;
    }

    /** true si ce chunk est infranchissable en ce moment (Brume active, Overworld, non libéré). */
    boolean lockedChunk(World w, int chunkX, int chunkZ) {
        return w == overworld && w != null && active() && !isFree(chunkX, chunkZ);
    }

    boolean locked(Location l) {
        return l != null && l.getWorld() != null
                && lockedChunk(l.getWorld(), ChunkKey.blockToChunk(l.getX()), ChunkKey.blockToChunk(l.getZ()));
    }

    boolean locked(Block b) {
        return b != null && lockedChunk(b.getWorld(), b.getX() >> 4, b.getZ() >> 4);
    }
}
