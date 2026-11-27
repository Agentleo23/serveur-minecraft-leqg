package fr.leqg.social.voice;

import fr.leqg.social.voice.Frequencies.FrequencySet;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Instantané IMMUABLE des joueurs en ligne, construit sur le thread principal (toutes les ~4 ticks)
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
     */
    public record PlayerVoiceState(UUID id, String name, UUID world, double x, double y, double z,
                                   boolean radioCapable, int transmitFrequency, FrequencySet listening) {

        public PlayerVoiceState {
            listening = listening == null ? FrequencySet.EMPTY : listening;
            if (!Frequencies.isValid(transmitFrequency)) {
                transmitFrequency = 0;
            }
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
