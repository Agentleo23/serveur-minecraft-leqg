package fr.leqg.core.admin;

import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.World;

import java.util.Locale;

/** Textes du menu admin (logique pure, testée) : noms en français, TPS, mémoire, durée de fonctionnement. */
final class MenuTexts {

    private MenuTexts() {
    }

    /** « Survie », « Créatif », « Aventure », « Spectateur » (comme dans le jeu en français). */
    static String gameMode(GameMode mode) {
        return switch (mode) {
            case SURVIVAL -> "Survie";
            case CREATIVE -> "Créatif";
            case ADVENTURE -> "Aventure";
            case SPECTATOR -> "Spectateur";
        };
    }

    /** « Paisible », « Facile », « Normale », « Difficile » (la difficulté : au féminin, comme dans le jeu). */
    static String difficulty(Difficulty d) {
        return switch (d) {
            case PEACEFUL -> "Paisible";
            case EASY -> "Facile";
            case NORMAL -> "Normale";
            case HARD -> "Difficile";
        };
    }

    /** « Surface », « Nether », « End » (comme les tombes), sinon le nom du monde. */
    static String dimension(World.Environment env, String worldName) {
        return switch (env) {
            case NORMAL -> "Surface";
            case NETHER -> "Nether";
            case THE_END -> "End";
            default -> worldName;
        };
    }

    /** TPS à la française : « 20,0 » (20 au plus : Paper donne parfois 20,02). */
    static String tps(double value) {
        return String.format(Locale.FRANCE, "%.1f", Math.max(0, Math.min(20.0, value)));
    }

    /** Verdict en clair pour l'admin qui ne connaît pas les TPS : 19 et plus, 15 à 19, en dessous de 15. */
    static String tpsVerdict(double value) {
        return value >= 19 ? "le serveur tourne parfaitement" : value >= 15 ? "un peu chargé" : "le serveur rame";
    }

    /** « 512 Mo », « 1,2 Go ». */
    static String bytes(long b) {
        double mo = b / (1024.0 * 1024.0);
        if (mo < 1024) {
            return String.format(Locale.FRANCE, "%.0f Mo", mo);
        }
        return String.format(Locale.FRANCE, "%.1f Go", mo / 1024.0);
    }

    /** « 1,2 Go sur 3,0 Go (40 %) ». */
    static String memory(long used, long max) {
        long pct = max <= 0 ? 0 : Math.round(100.0 * used / max);
        return bytes(used) + " sur " + bytes(max) + " (" + pct + " %)";
    }

    /** Durée de fonctionnement : « moins d'une minute », « 5 min », « 2 h 15 min », « 3 j 4 h ». */
    static String uptime(long millis) {
        long minutes = Math.max(0, millis) / 60_000;
        if (minutes < 1) {
            return "moins d'une minute";
        }
        if (minutes < 60) {
            return minutes + " min";
        }
        long h = minutes / 60;
        long m = minutes % 60;
        if (h < 24) {
            return m == 0 ? h + " h" : h + " h " + m + " min";
        }
        long d = h / 24;
        long rh = h % 24;
        return rh == 0 ? d + " j" : d + " j " + rh + " h";
    }

    /** Ligne de la console pour une action du menu : « Admin Pseudo : … » (après « [LEQG] »). */
    static String logLine(String admin, String what) {
        return "Admin " + admin + " : " + what;
    }

    /** « jour » ou « nuit » pour l'heure du monde (en ticks, 0 à 23999 : la nuit de 13000 à 23000). */
    static String timeOfDay(long ticks) {
        long t = Math.floorMod(ticks, 24000L);
        return t >= 13000 && t < 23000 ? "nuit" : "jour";
    }
}
