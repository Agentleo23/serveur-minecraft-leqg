package fr.leqg.core;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Contournement des règles de la Brume / du Sanctuaire pour les admins.
 * Un joueur contourne si : mode créatif ou spectateur, OU s'il a activé /leqg bypass.
 * (Les admins en survie jouent donc normalement, à égalité avec les autres.)
 */
public final class Bypass {

    private final Set<UUID> toggled = ConcurrentHashMap.newKeySet();

    public boolean isBypassing(Player player) {
        if (player == null) {
            return false;
        }
        GameMode gm = player.getGameMode();
        return gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR || toggled.contains(player.getUniqueId());
    }

    /** @return le nouvel état */
    public boolean toggle(UUID id) {
        if (!toggled.remove(id)) {
            toggled.add(id);
            return true;
        }
        return false;
    }

    public void clear(UUID id) {
        toggled.remove(id);
    }
}
