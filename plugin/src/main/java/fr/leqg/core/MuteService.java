package fr.leqg.core;

import fr.leqg.LeqgPlugin;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Joueurs rendus muets par la modération (chat écrit ET vocal). Persistant (data.yml, section "mutes").
 *
 * <p>THREAD-SAFE : {@link #isMuted(UUID)} est appelé depuis le thread de chat asynchrone
 * et depuis le thread réseau du vocal.</p>
 */
public final class MuteService {

    /** {@code until} = horodatage ms de fin, ou 0 pour un mute permanent. */
    public record Mute(long until, String reason, String by) {
        public boolean expired(long now) {
            return until > 0 && now >= until;
        }
    }

    private final LeqgPlugin plugin;
    private final Map<UUID, Mute> mutes = new ConcurrentHashMap<>();

    public MuteService(LeqgPlugin plugin) {
        this.plugin = plugin;
        loadFrom(plugin.state().mutesSection());
    }

    private void loadFrom(ConfigurationSection section) {
        mutes.clear();
        for (String key : section.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                ConfigurationSection s = section.getConfigurationSection(key);
                if (s != null) {
                    mutes.put(id, new Mute(s.getLong("jusqua", 0), s.getString("raison", ""), s.getString("par", "")));
                }
            } catch (IllegalArgumentException ignored) {
                // clé invalide
            }
        }
    }

    void saveInto(ConfigurationSection section) {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Mute> e : mutes.entrySet()) {
            if (e.getValue().expired(now)) {
                continue;
            }
            section.set(e.getKey() + ".jusqua", e.getValue().until());
            section.set(e.getKey() + ".raison", e.getValue().reason());
            section.set(e.getKey() + ".par", e.getValue().by());
        }
    }

    /**
     * @param minutes durée en minutes, 0 ou moins = permanent
     */
    public void mute(UUID player, long minutes, String reason, String by) {
        long until = minutes > 0 ? System.currentTimeMillis() + minutes * 60_000L : 0;
        mutes.put(player, new Mute(until, reason == null ? "" : reason, by == null ? "" : by));
        plugin.state().markDirty();
    }

    public boolean unmute(UUID player) {
        boolean removed = mutes.remove(player) != null;
        if (removed) {
            plugin.state().markDirty();
        }
        return removed;
    }

    public boolean isMuted(UUID player) {
        Mute m = mutes.get(player);
        if (m == null) {
            return false;
        }
        if (m.expired(System.currentTimeMillis())) {
            mutes.remove(player, m);
            return false;
        }
        return true;
    }

    /** Tous les mutes encore actifs, y compris ceux de joueurs hors ligne (copie). */
    public Map<UUID, Mute> all() {
        long now = System.currentTimeMillis();
        Map<UUID, Mute> out = new java.util.LinkedHashMap<>();
        for (Map.Entry<UUID, Mute> e : mutes.entrySet()) {
            if (!e.getValue().expired(now)) {
                out.put(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    public Optional<Mute> get(UUID player) {
        return isMuted(player) ? Optional.ofNullable(mutes.get(player)) : Optional.empty();
    }
}
