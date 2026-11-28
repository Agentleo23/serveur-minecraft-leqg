package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.Map;

/**
 * Géométrie du Sanctuaire (le spawn, au centre de la zone de départ).
 *
 * <p>Repère : (cx, floorY, cz) = bloc central du sol de la plateforme. Les joueurs se tiennent
 * à floorY+1. Nord = -Z, Est = +X. Toutes les positions ci-dessous sont des décalages
 * en blocs depuis ce bloc central.</p>
 *
 * <pre>
 *  Plateforme : x,z ∈ [-8, +8] au niveau floorY (17×17), fondations dessous, air au-dessus.
 *  Sceau      : x,z ∈ [-2, +2] (5×5). Au chapitre 5, les 12 cadres de portail de l'End
 *               apparaissent sur le pourtour (sans les coins), l'intérieur 3×3 se creuse.
 *  Cœur       : socle (0, +1, -6), bloc du Cœur (0, +2, -6) — clic droit = menu des offrandes.
 *  Affichages : texte flottant au-dessus du Cœur (0.5, +4.2, -5.5) ; Hall des héros (0.5, +3, +7.5).
 *  Piliers    : coins (±7, ±7), hauteur 4, lanterne au sommet.
 *  Spawn      : (0.5, +1, +5.5) regard vers le nord (yaw 180) — face au Cœur.
 *  PNJ        : voir {@link #NPC_ANCHORS}.
 * </pre>
 */
public final class Sanctuary {

    public static final int HALF_SIZE = 8;
    public static final int SEAL_HALF = 2;
    public static final int PROTECTION_MARGIN = 1;
    public static final int PROTECTION_BELOW = 6;
    public static final int PROTECTION_ABOVE = 16;

    /** Décalage du bloc du Cœur (bloc cliquable). */
    public static final int[] COEUR_BLOCK = {0, 2, -6};
    /** Décalage du socle sous le Cœur. */
    public static final int[] COEUR_PEDESTAL = {0, 1, -6};

    /**
     * Points d'apparition des PNJ : id -> {dx, dy, dz, yaw}. dy = 1 (debout sur la plateforme).
     * yaw Minecraft : 0 = regarde le sud (+Z), 90 = ouest, 180 = nord, -90 = est.
     */
    public static final Map<String, double[]> NPC_ANCHORS = Map.of(
            "oracle", new double[]{-3.5, 1, -5.5, 0},       // à gauche du Cœur, regarde le sud
            "forgeron", new double[]{6.5, 1, -1.5, 90},      // côté est, regarde l'ouest
            "eclaireuse", new double[]{-5.5, 1, -1.5, -90},  // côté ouest, regarde l'est
            "marchand", new double[]{5.5, 1, 4.5, 90}        // sud-est, regarde l'ouest
    );

    private final LeqgPlugin plugin;

    public Sanctuary(LeqgPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isBuilt() {
        return plugin.state().isSanctuaryBuilt() && world() != null;
    }

    /**
     * true si le Sanctuaire se dresse dans le monde : construit, ou, entre « leqg reset confirmer » et le
     * redémarrage, l'ancien Sanctuaire. Celui-ci est marqué « à reconstruire » ({@link #isBuilt()} est faux, et le
     * redémarrage le rebâtit à sa place) mais il est toujours là : il reste protégé (blocs, Cœur, Sceau, refuge) et
     * son Cœur ne laisse rien poser contre lui. Le reste du jeu, figé, le considère comme absent.
     */
    public boolean isStanding() {
        if (isBuilt()) {
            return true;
        }
        String name = plugin.state().getSanctuaryWorld();
        return plugin.state().isResetPending() && name != null && Bukkit.getWorld(name) != null;
    }

    public World world() {
        String name = plugin.state().getSanctuaryWorld();
        World w = name == null ? null : Bukkit.getWorld(name);
        return w != null ? w : Bukkit.getWorlds().get(0);
    }

    public int centerX() {
        return plugin.state().getSanctuaryX();
    }

    public int floorY() {
        return plugin.state().getSanctuaryY();
    }

    public int centerZ() {
        return plugin.state().getSanctuaryZ();
    }

    /** Bloc à (dx, dy, dz) du centre. */
    public Block block(int dx, int dy, int dz) {
        return world().getBlockAt(centerX() + dx, floorY() + dy, centerZ() + dz);
    }

    /** Position (centre de bloc pour .5) à (dx, dy, dz) du centre. */
    public Location at(double dx, double dy, double dz) {
        return new Location(world(), centerX() + dx, floorY() + dy, centerZ() + dz);
    }

    /** Point de spawn / retour (face au Cœur). Si le Sanctuaire n'existe pas : spawn du monde. */
    public Location spawn() {
        if (!isBuilt()) {
            return Bukkit.getWorlds().get(0).getSpawnLocation();
        }
        Location l = at(0.5, 1, 5.5);
        l.setYaw(180f);
        l.setPitch(0f);
        return l;
    }

    public Block coeurBlock() {
        return block(COEUR_BLOCK[0], COEUR_BLOCK[1], COEUR_BLOCK[2]);
    }

    /** true si ce bloc est le Cœur (aussi celui de l'ancien Sanctuaire jusqu'au redémarrage, voir {@link #isStanding()}). */
    public boolean isCoeur(Block b) {
        return isStanding() && b != null && b.equals(coeurBlock());
    }

    /** Position d'un PNJ (id de {@link #NPC_ANCHORS}), avec orientation. */
    public Location npcAnchor(String id) {
        double[] a = NPC_ANCHORS.get(id);
        if (a == null) {
            return spawn();
        }
        Location l = at(a[0], a[1], a[2]);
        l.setYaw((float) a[3]);
        return l;
    }

    /** true si la position est dans la zone protégée du Sanctuaire (voir {@link #isStanding()}). */
    public boolean isInside(Location loc) {
        if (!isStanding() || loc == null || loc.getWorld() == null || !loc.getWorld().equals(world())) {
            return false;
        }
        int r = HALF_SIZE + PROTECTION_MARGIN;
        int dx = loc.getBlockX() - centerX();
        int dz = loc.getBlockZ() - centerZ();
        int dy = loc.getBlockY() - floorY();
        return Math.abs(dx) <= r && Math.abs(dz) <= r && dy >= -PROTECTION_BELOW && dy <= PROTECTION_ABOVE;
    }

    public int centerChunkX() {
        return ChunkKey.blockToChunk(centerX());
    }

    public int centerChunkZ() {
        return ChunkKey.blockToChunk(centerZ());
    }
}
