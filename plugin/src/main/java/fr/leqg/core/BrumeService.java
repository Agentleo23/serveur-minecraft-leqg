package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import fr.leqg.core.event.ChunkUnlockEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Set;

/**
 * Logique de base de la Brume : quels chunks de l'Overworld sont libérés.
 *
 * <p>Seul l'Overworld (premier monde du serveur) est concerné : le Nether et l'End ne sont
 * jamais "verrouillés" par ce service (le Nether a sa propre bordure, gérée par le module brume).
 * Quand la Brume est désactivée (victoire ou /leqg brume off), plus rien n'est verrouillé.</p>
 *
 * <p>L'application concrète (empêcher d'entrer, particules, carte...) est faite par
 * {@link fr.leqg.brume.BrumeModule}. Toutes les méthodes : thread principal uniquement.</p>
 */
public final class BrumeService {

    /** Prix d'un chunk en Lueurs. */
    public static final int LUEUR_COST_PER_CHUNK = 1;

    public enum UnlockResult { OK, ALREADY_UNLOCKED, NOT_ADJACENT, NOT_ENOUGH_LUEURS, BRUME_DISABLED, WRONG_WORLD }

    private final LeqgPlugin plugin;

    public BrumeService(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    /** Monde principal (Overworld), celui qui est couvert par la Brume. */
    public World overworld() {
        World w = overworldCache;
        if (w == null) {
            w = Bukkit.getWorlds().get(0);
            overworldCache = w;
        }
        return w;
    }

    /** Le monde principal ne change jamais pendant que le serveur tourne : on évite de copier la liste des mondes. */
    private volatile World overworldCache;

    public boolean isOverworld(World world) {
        return world != null && world.equals(overworld());
    }

    public boolean isEnabled() {
        return plugin.state().isBrumeEnabled() && !plugin.state().isVictory() && !plugin.state().isResetPending();
    }

    /** Active / désactive la Brume (désactivée = monde entier accessible). */
    public void setEnabled(boolean enabled) {
        plugin.state().setBrumeEnabledRaw(enabled);
    }

    public boolean isUnlocked(int chunkX, int chunkZ) {
        return plugin.state().unlockedChunksMutable().contains(ChunkKey.of(chunkX, chunkZ));
    }

    /** true si ce chunk est actuellement inaccessible (Brume active, Overworld, non libéré). */
    public boolean isLockedChunk(World world, int chunkX, int chunkZ) {
        return isEnabled() && isOverworld(world) && !isUnlocked(chunkX, chunkZ);
    }

    public boolean isLocked(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return false;
        }
        return isLockedChunk(loc.getWorld(), ChunkKey.blockToChunk(loc.getX()), ChunkKey.blockToChunk(loc.getZ()));
    }

    /** true si le chunk (non libéré) touche (N/S/E/O) au moins un chunk libéré. */
    public boolean isAdjacentToUnlocked(int chunkX, int chunkZ) {
        return isUnlocked(chunkX + 1, chunkZ) || isUnlocked(chunkX - 1, chunkZ)
                || isUnlocked(chunkX, chunkZ + 1) || isUnlocked(chunkX, chunkZ - 1);
    }

    /** Chunk verrouillé mais libérable tout de suite (adjacent au territoire). */
    public boolean isFrontier(int chunkX, int chunkZ) {
        return !isUnlocked(chunkX, chunkZ) && isAdjacentToUnlocked(chunkX, chunkZ);
    }

    /**
     * Libère un chunk sans rien payer (démarrage, admin, quêtes...). Déclenche {@link ChunkUnlockEvent}.
     *
     * @return false s'il était déjà libéré
     */
    public boolean unlock(int chunkX, int chunkZ, @Nullable Player by, ChunkUnlockEvent.Cause cause) {
        if (plugin.state().frozen("chunks libérés")) {
            return false; // partie remise à zéro : la nouvelle partie repartira de sa zone de départ
        }
        if (!plugin.state().unlockedChunksMutable().add(ChunkKey.of(chunkX, chunkZ))) {
            return false;
        }
        plugin.state().markDirty();
        Bukkit.getPluginManager().callEvent(new ChunkUnlockEvent(overworld(), chunkX, chunkZ, by, cause));
        return true;
    }

    /** Libère un carré de (2r+1)² chunks centré sur (cx, cz). @return nombre de chunks nouvellement libérés */
    public int unlockSquare(int centerX, int centerZ, int radius, @Nullable Player by, ChunkUnlockEvent.Cause cause) {
        int n = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (unlock(centerX + dx, centerZ + dz, by, cause)) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Remet un chunk dans la Brume (admin). */
    public boolean lock(int chunkX, int chunkZ) {
        if (plugin.state().frozen("chunks libérés")) {
            return false;
        }
        boolean removed = plugin.state().unlockedChunksMutable().remove(ChunkKey.of(chunkX, chunkZ));
        if (removed) {
            plugin.state().markDirty();
        }
        return removed;
    }

    /**
     * Dépense des Lueurs pour libérer un chunk adjacent au territoire. Ne fait AUCUN message :
     * l'appelant (module brume) affiche le résultat ; les effets sont joués via ChunkUnlockEvent.
     */
    public UnlockResult tryUnlockWithLueur(Player player, int chunkX, int chunkZ) {
        if (!isEnabled()) {
            return UnlockResult.BRUME_DISABLED;
        }
        if (isUnlocked(chunkX, chunkZ)) {
            return UnlockResult.ALREADY_UNLOCKED;
        }
        if (!isAdjacentToUnlocked(chunkX, chunkZ)) {
            return UnlockResult.NOT_ADJACENT;
        }
        if (!plugin.state().spendLueurs(LUEUR_COST_PER_CHUNK)) {
            return UnlockResult.NOT_ENOUGH_LUEURS;
        }
        unlock(chunkX, chunkZ, player, ChunkUnlockEvent.Cause.LUEUR);
        return UnlockResult.OK;
    }

    public int unlockedCount() {
        return plugin.state().unlockedChunksMutable().size();
    }

    /** Vue non modifiable des chunks libérés (clés {@link ChunkKey}). */
    public Set<Long> unlockedView() {
        return Collections.unmodifiableSet(plugin.state().unlockedChunksMutable());
    }
}
