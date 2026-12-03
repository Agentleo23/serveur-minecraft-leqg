package fr.leqg.social.voice;

import fr.leqg.social.voice.Frequencies.FrequencySet;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Instantané IMMUABLE des joueurs en ligne, construit sur le thread principal (tous les ~4 ticks)
 * et lu tel quel par le thread réseau de Simple Voice Chat. Aucun objet Bukkit ici : uniquement des
 * valeurs (UUID, coordonnées, fréquences), pour ne jamais toucher à l'API Bukkit hors du thread principal.
 *
 * @param createdAtMillis horodatage de construction
 * @param players         joueurs par UUID (ordre stable)
 */
public record VoiceSnapshot(long createdAtMillis, Map<UUID, PlayerVoiceState> players) {

    public static final VoiceSnapshot EMPTY = new VoiceSnapshot(0L, Map.of());

    public VoiceSnapshot {
        // copie immuable (ordre conservé) : personne ne peut modifier l'instantané après publication
        players = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(players));
    }

    /** Construit l'instantané à partir d'une liste d'états (un par joueur). */
    public static VoiceSnapshot of(long createdAtMillis, List<PlayerVoiceState> states) {
        Map<UUID, PlayerVoiceState> map = new LinkedHashMap<>();
        for (PlayerVoiceState s : states) {
            map.put(s.id(), s);
        }
        return new VoiceSnapshot(createdAtMillis, map);
    }

    public PlayerVoiceState get(UUID id) {
        return id == null ? null : players.get(id);
    }

    public Collection<PlayerVoiceState> all() {
        return players.values();
    }

    public int size() {
        return players.size();
    }

    /**
     * État vocal d'un joueur dans l'instantané.
     *
     * @param id                identifiant
     * @param name              pseudo (pour l'affichage admin uniquement)
     * @param world             UUID du monde
     * @param x                 position (pieds)
     * @param y                 position
     * @param z                 position
     * @param radioCapable      false pour un spectateur (pas d'inventaire utilisable)
     * @param transmitFrequency fréquence sur laquelle il ÉMET (radio allumée tenue en main), 0 sinon
     * @param listening         fréquences qu'il ÉCOUTE (radios allumées n'importe où dans l'inventaire)
     * @param gameLocked        il joue au Loup-Garou : groupes du vocal et écoute admin fermés, talkie normal ignoré
     *                          (vrai aussi dans un salon de mini-jeu)
     * @param ghost             mort dans le jeu : sa voix ne va qu'aux autres morts (§ 7.3)
     * @param free              parti du jeu ({@code /lg quitter}) : comme un mort pour la partie, mais ceux qui ne
     *                          jouent pas l'entendent en proximité, normalement
     * @param salle             salon d'un mini-jeu (Loup-Garou en rond, 2.6.0) : sa voix ne va qu'aux joueurs du même
     *                          salon (les loups la nuit, les morts…), et personne d'autre ne l'entend ; null : aucun
     */
    public record PlayerVoiceState(UUID id, String name, UUID world, double x, double y, double z,
                                   boolean radioCapable, int transmitFrequency, FrequencySet listening,
                                   boolean gameLocked, boolean ghost, boolean free, @org.jetbrains.annotations.Nullable String salle) {

        /** Sans salon de mini-jeu. */
        public PlayerVoiceState(UUID id, String name, UUID world, double x, double y, double z,
                                boolean radioCapable, int transmitFrequency, FrequencySet listening,
                                boolean gameLocked, boolean ghost, boolean free) {
            this(id, name, world, x, y, z, radioCapable, transmitFrequency, listening, gameLocked, ghost, free, null);
        }

        public PlayerVoiceState {
            listening = listening == null ? FrequencySet.EMPTY : listening;
            if (!Frequencies.isChannel(transmitFrequency)) {
                transmitFrequency = 0;
            }
            ghost = ghost || free;
            // un salon de mini-jeu (Loup-Garou en rond) ferme aussi les groupes du vocal : sinon un groupe ferait
            // entendre un dormeur, ou ferait parler un joueur resté en survie à l'oreille d'un vivant de la partie
            gameLocked = gameLocked || ghost || salle != null;
        }

        /** Participant (vivant ou mort) du jeu, sans « parti ». */
        public PlayerVoiceState(UUID id, String name, UUID world, double x, double y, double z,
                                boolean radioCapable, int transmitFrequency, FrequencySet listening,
                                boolean gameLocked, boolean ghost) {
            this(id, name, world, x, y, z, radioCapable, transmitFrequency, listening, gameLocked, ghost, false);
        }

        /** Joueur hors de tout jeu. */
        public PlayerVoiceState(UUID id, String name, UUID world, double x, double y, double z,
                                boolean radioCapable, int transmitFrequency, FrequencySet listening) {
            this(id, name, world, x, y, z, radioCapable, transmitFrequency, listening, false, false);
        }

        public boolean isTransmitting() {
            return transmitFrequency != 0;
        }

        public boolean sameWorld(PlayerVoiceState other) {
            return other != null && world != null && world.equals(other.world);
        }

        public double distanceSquared(PlayerVoiceState other) {
            double dx = x - other.x;
            double dy = y - other.y;
            double dz = z - other.z;
            return dx * dx + dy * dy + dz * dz;
        }
    }
}
