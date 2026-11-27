package fr.leqg.social;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Durées des mutes (logique pure) : lecture « 10 », « 10m », « 2h », « 1j », « 1h30 » et affichage en français. */
public final class Durations {

    /** Valeur renvoyée par {@link #parseMinutes(String)} pour un texte qui n'est pas une durée. */
    public static final long INVALID = -1;
    /** Plafond : un an. */
    public static final long MAX_MINUTES = 365L * 24 * 60;

    /** Un nombre suivi d'une unité facultative (les plus longues d'abord). Sans unité = minutes. */
    private static final Pattern GROUP = Pattern.compile(
            "(\\d{1,6})\\s*(jours?|j|days?|d|heures?|hours?|h|minutes?|mins?|mn|m)?");

    private Durations() {
    }

    /**
     * @return durée en minutes (0 = permanent : « 0 », « perm », « permanent », « def »...),
     * ou {@link #INVALID} si le texte n'est pas une durée
     */
    public static long parseMinutes(String text) {
        if (text == null) {
            return INVALID;
        }
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) {
            return INVALID;
        }
        switch (s) {
            case "perm", "permanent", "definitif", "définitif", "def", "toujours", "infini" -> {
                return 0;
            }
            default -> {
            }
        }
        Matcher m = GROUP.matcher(s);
        int pos = 0;
        long total = 0;
        boolean any = false;
        while (pos < s.length()) {
            if (!m.find(pos) || m.start() != pos || m.end() == pos) {
                return INVALID;
            }
            long n = Long.parseLong(m.group(1));
            String unit = m.group(2);
            long factor = 1;
            if (unit != null) {
                char u = unit.charAt(0);
                factor = (u == 'j' || u == 'd') ? 24 * 60 : u == 'h' ? 60 : 1;
            }
            total += n * factor;
            if (total > MAX_MINUTES) {
                total = MAX_MINUTES;
            }
            any = true;
            pos = m.end();
            while (pos < s.length() && s.charAt(pos) == ' ') {
                pos++;
            }
        }
        return any ? total : INVALID;
    }

    /** « 45 min », « 2 h », « 1 h 30 min », « 3 j », « 1 j 4 h » ; 0 ou moins = « permanent ». */
    public static String formatMinutes(long minutes) {
        if (minutes <= 0) {
            return "permanent";
        }
        if (minutes < 60) {
            return minutes + " min";
        }
        if (minutes < 24 * 60) {
            long h = minutes / 60;
            long m = minutes % 60;
            return m == 0 ? h + " h" : h + " h " + m + " min";
        }
        long d = minutes / (24 * 60);
        long h = (minutes % (24 * 60)) / 60;
        return h == 0 ? d + " j" : d + " j " + h + " h";
    }

    /**
     * Temps restant d'un mute jusqu'à {@code untilMillis} (0 = permanent), arrondi à la minute supérieure.
     */
    public static String formatRemaining(long untilMillis, long nowMillis) {
        if (untilMillis <= 0) {
            return "permanent";
        }
        long ms = Math.max(0, untilMillis - nowMillis);
        long minutes = Math.max(1, (ms + 59_999) / 60_000);
        return formatMinutes(minutes);
    }
}
