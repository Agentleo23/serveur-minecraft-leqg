package fr.leqg.monde;

import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.logging.Logger;

/** Sons joués par clé (« minecraft:entity.player.levelup ») : aucune dépendance aux constantes dépréciées. */
public final class Sounds {

    private Sounds() {
    }

    public static @Nullable Sound of(String key, Sound.Source source, float volume, float pitch) {
        if (key == null || key.isBlank()) {
            return null;
        }
        try {
            return Sound.sound(Key.key(key.trim()), source, volume, pitch);
        } catch (InvalidKeyException e) {
            Logger.getLogger("LEQG").warning("[monde] son invalide « " + key + " »");
            return null;
        }
    }

    public static void play(Player p, String key, Sound.Source source, float volume, float pitch) {
        Sound s = of(key, source, volume, pitch);
        if (s != null) {
            p.playSound(s);
        }
    }

    public static void playAt(Location l, String key, Sound.Source source, float volume, float pitch) {
        Sound s = of(key, source, volume, pitch);
        if (s != null && l.getWorld() != null) {
            l.getWorld().playSound(s, l.getX(), l.getY(), l.getZ());
        }
    }

    public static void playAll(String key, Sound.Source source, float volume, float pitch) {
        Sound s = of(key, source, volume, pitch);
        if (s != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.playSound(s);
            }
        }
    }
}
