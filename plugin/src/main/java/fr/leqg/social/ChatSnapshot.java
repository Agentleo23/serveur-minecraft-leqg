package fr.leqg.social;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Instantané IMMUABLE des joueurs en ligne (position, monde, permissions), construit sur le thread principal
 * toutes les 5 ticks et lu par le chat asynchrone. Aucune API Bukkit ici.
 *
 * @param players  joueurs par UUID
 * @param takenAt  horodatage (ms) de la construction
 */
public record ChatSnapshot(Map<UUID, PlayerSnap> players, long takenAt) {

    public static final ChatSnapshot EMPTY = new ChatSnapshot(Map.of(), 0L);

    /**
     * @param world      nom du monde
     * @param worldLabel nom lisible du monde (« Surface », « Nether », « End »…)
     * @param canSpy     permission leqg.ecoute
     * @param moderator  permission leqg.moderation (reçoit les alertes du filtre)
     */
    public record PlayerSnap(UUID id, String name, String world, String worldLabel, double x, double y, double z,
                             boolean canSpy, boolean moderator) {

        public boolean sameWorld(PlayerSnap o) {
            return world.equals(o.world);
        }

        public double distanceSquared(PlayerSnap o) {
            double dx = x - o.x;
            double dy = y - o.y;
            double dz = z - o.z;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    public static ChatSnapshot of(Collection<PlayerSnap> list, long takenAt) {
        return new ChatSnapshot(Map.copyOf(list.stream().collect(Collectors.toMap(PlayerSnap::id, Function.identity(),
                (a, b) -> b))), takenAt);
    }

    public PlayerSnap get(UUID id) {
        return players.get(id);
    }

    public int size() {
        return players.size();
    }
}
