package fr.leqg.core.admin;

import fr.leqg.core.TextUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le temps du redémarrage programmé (logique pure, testée) : lecture des durées tapées par l'admin
 * (« 10m », « 30s », « 1h30 »…), affichage en français, et moments des annonces du compte à rebours.
 */
public final class RestartTime {

    /** Valeur de {@link #parseSeconds(String)} pour un texte qui n'est pas une durée. */
    public static final long INVALID = -1;
    /** Le plus long compte à rebours accepté : 24 heures. */
    public static final long MAX_SECONDS = 24 * 3600;
    /** Annonces par défaut (temps restant, en secondes) : 15, 10, 5, 2 et 1 min, 30 s, 10 s, puis 5, 4, 3, 2, 1. */
    public static final List<Long> DEFAULT_STEPS = List.of(900L, 600L, 300L, 120L, 60L, 30L, 10L, 5L, 4L, 3L, 2L, 1L);
    /** Les dernières secondes s'affichent aussi en grand (titre), chaque seconde. */
    public static final long TITLE_SECONDS = 10;

    /** Un nombre et son unité facultative (les noms longs d'abord). */
    private static final Pattern GROUP = Pattern.compile(
            "(\\d{1,6})(heures?|h|minutes?|mins?|mn|m|secondes?|secs?|s)?");

    private RestartTime() {
    }

    /**
     * Durée en secondes : « 30s », « 10m » (ou « 10min », « 10mn »), « 1h », « 1h30 » (1 h 30 min), « 2m30 » ou
     * « 2m30s » (2 min 30 s), « 90 » (un nombre seul = des minutes). Un nombre sans unité après une unité prend
     * l'unité suivante (après les heures : des minutes ; après les minutes : des secondes).
     *
     * @return la durée (0 pour « 0 »), ou {@link #INVALID} si ce n'est pas une durée
     */
    public static long parseSeconds(String text) {
        if (text == null) {
            return INVALID;
        }
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) {
            return INVALID;
        }
        Matcher m = GROUP.matcher(s);
        int pos = 0;
        long total = 0;
        long previous = 0; // unité du groupe précédent (0 = aucun)
        while (pos < s.length()) {
            if (!m.find(pos) || m.start() != pos) {
                return INVALID;
            }
            long n = Long.parseLong(m.group(1));
            String unit = m.group(2);
            long factor;
            if (unit != null) {
                char u = unit.charAt(0);
                factor = u == 'h' ? 3600 : u == 's' ? 1 : 60;
            } else if (previous == 0) {
                factor = 60; // un nombre seul : des minutes
            } else if (previous == 3600) {
                factor = 60;
            } else if (previous == 60) {
                factor = 1;
            } else {
                return INVALID; // un nombre après des secondes
            }
            if (previous != 0 && factor >= previous) {
                return INVALID; // « 30s10m », « 1h2h » : les unités vont des heures aux secondes
            }
            total += n * factor;
            previous = factor;
            pos = m.end();
        }
        return total;
    }

    /** true pour un mot qui n'est qu'une unité (« min », « minutes », « s »…), quand l'admin a tapé « 10 minutes ». */
    public static boolean isUnitWord(String word) {
        if (word == null) {
            return false;
        }
        return word.toLowerCase(Locale.ROOT).matches("heures?|h|minutes?|mins?|mn|m|secondes?|secs?|s");
    }

    /** « 10 minutes », « 1 minute et 30 secondes », « 1 heure, 2 minutes et 5 secondes », « 0 seconde ». */
    public static String format(long seconds) {
        long s = Math.max(0, seconds);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        List<String> parts = new ArrayList<>();
        if (h > 0) {
            parts.add(TextUtil.count(h, "heure", "heures"));
        }
        if (m > 0) {
            parts.add(TextUtil.count(m, "minute", "minutes"));
        }
        if (sec > 0 || parts.isEmpty()) {
            parts.add(TextUtil.count(sec, "seconde", "secondes"));
        }
        if (parts.size() == 1) {
            return parts.getFirst();
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " et " + parts.getLast();
    }

    /** Chronomètre de la barre en haut de l'écran : « 4:32 », « 0:09 », « 1:02:03 ». */
    public static String clock(long seconds) {
        long s = Math.max(0, seconds);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
                : String.format(Locale.ROOT, "%d:%02d", m, sec);
    }

    /**
     * Moments des annonces lus dans config.yml (« 15m », « 30s », ou un nombre de secondes) : du plus lointain au
     * plus proche, sans double. Une valeur illisible est signalée à {@code warn} et ignorée ; liste absente =
     * {@link #DEFAULT_STEPS}.
     */
    public static List<Long> parseSteps(List<?> raw, Consumer<String> warn) {
        if (raw == null) {
            return DEFAULT_STEPS;
        }
        TreeSet<Long> out = new TreeSet<>();
        for (Object o : raw) {
            long v;
            if (o instanceof Number n) {
                v = n.longValue(); // un nombre seul dans la liste : des secondes
            } else {
                v = parseSeconds(String.valueOf(o));
            }
            if (v <= 0 || v > MAX_SECONDS) {
                warn.accept("config.yml : « redemarrage.annonces » : « " + o + " » n'est pas une durée (exemples : 10m,"
                        + " 30s) — ignorée");
                continue;
            }
            out.add(v);
        }
        return List.copyOf(out.descendingSet());
    }

    /**
     * Les annonces d'un compte à rebours de {@code total} secondes, après celle du départ : les étapes plus courtes
     * que la durée demandée, de la plus lointaine à la plus proche (« dans 10 minutes » n'a pas de sens pour un
     * compte à rebours de 7 minutes).
     */
    public static List<Long> schedule(long total, List<Long> steps) {
        return steps.stream().filter(s -> s > 0 && s < total).sorted((a, b) -> Long.compare(b, a)).distinct().toList();
    }

    /**
     * Temps restant arrondi à la seconde du dessus (« 1 » jusqu'au dernier instant, jamais « 0 » avant la fin).
     */
    public static long remaining(long endMillis, long nowMillis) {
        long ms = endMillis - nowMillis;
        return ms <= 0 ? 0 : (ms + 999) / 1000;
    }
}
