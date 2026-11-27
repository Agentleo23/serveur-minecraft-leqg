package fr.leqg.brume;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.ChunkKey;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.Nullable;

/**
 * Endroits sûrs où renvoyer un joueur (toujours dans un chunk libéré de l'Overworld).
 */
final class SafeSpots {

    private final LeqgPlugin plugin;
    private final Territory territory;

    SafeSpots(LeqgPlugin plugin, Territory territory) {
        this.plugin = plugin;
        this.territory = territory;
    }

    /**
     * Retour au Sanctuaire (point d'apparition face au Cœur). Si le Sanctuaire n'existe pas ou que son chunk
     * est (exceptionnellement) dans la Brume : surface du chunk libéré le plus proche.
     */
    Location sanctuaryReturn() {
        Location s = plugin.sanctuary().spawn();
        if (s != null && s.getWorld() != null && !territory.locked(s)) {
            return s;
        }
        Location f = nearestFree(s);
        return f != null ? f : s;
    }

    /**
     * Surface du chunk libéré dont le centre est le plus proche de {@code near} (charge ce chunk si besoin :
     * à n'utiliser que pour des cas rares). null si aucun chunk n'est libéré.
     */
    @Nullable Location nearestFree(@Nullable Location near) {
        World w = territory.overworld();
        if (w == null) {
            return null;
        }
        Location ref = near != null && near.getWorld() == w ? near : w.getSpawnLocation();
        double nx = ref.getX();
        double nz = ref.getZ();
        long best = 0;
        double bestD = Double.POSITIVE_INFINITY;
        for (long key : territory.service().unlockedView()) {
            double cx = ChunkKey.x(key) * 16.0 + 8;
            double cz = ChunkKey.z(key) * 16.0 + 8;
            double d = (cx - nx) * (cx - nx) + (cz - nz) * (cz - nz);
            if (d < bestD) {
                bestD = d;
                best = key;
            }
        }
        if (bestD == Double.POSITIVE_INFINITY) {
            return null;
        }
        int bx = ChunkKey.x(best) * 16 + 8;
        int bz = ChunkKey.z(best) * 16 + 8;
        int y = w.getHighestBlockYAt(bx, bz, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
        return new Location(w, bx + 0.5, y, bz + 0.5);
    }
}
