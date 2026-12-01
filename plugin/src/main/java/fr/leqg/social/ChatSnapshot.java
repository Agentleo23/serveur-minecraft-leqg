package fr.leqg.social;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Instantané IMMUABLE des joueurs en ligne (position, monde, permissions), construit sur le thread principal
 * tous les 5 ticks et lu par le chat asynchrone. Aucune API Bukkit ici.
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
     * @param jeu        où il en est dans un jeu posé sur la survie (Loup-Garou) : « ! » refusé à un participant,
     *                   un mort n'écrit qu'aux autres morts
     * @param meute      loup vivant : un message qui commence par {@link CalqueJeu#PREFIXE_MEUTE} va à la meute
     */
    public record PlayerSnap(UUID id, String name, String world, String worldLabel, double x, double y, double z,
                             boolean canSpy, boolean moderator, CalqueJeu.Statut jeu, boolean meute) {

        public PlayerSnap {
            jeu = jeu == null ? CalqueJeu.Statut.AUCUN : jeu;
        }

        public PlayerSnap(UUID id, String name, String world, String worldLabel, double x, double y, double z,
                          boolean canSpy, boolean moderator, CalqueJeu.Statut jeu) {
            this(id, name, world, worldLabel, x, y, z, canSpy, moderator, jeu, false);
        }

        /** Joueur hors de tout jeu. */
        public PlayerSnap(UUID id, String name, String world, String worldLabel, double x, double y, double z,
                          boolean canSpy, boolean moderator) {
            this(id, name, world, worldLabel, x, y, z, canSpy, moderator, CalqueJeu.Statut.AUCUN, false);
        }

        /** Mort ou parti du Loup-Garou : son chat ne va jamais aux vivants de la partie. */
        public boolean mortDuJeu() {
            return jeu.fantome();
        }

        /** Parti du Loup-Garou : ceux qui ne jouent pas le lisent normalement. */
        public boolean parti() {
            return jeu == CalqueJeu.Statut.PARTI;
        }

        public boolean joue() {
            return jeu != CalqueJeu.Statut.AUCUN;
        }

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
