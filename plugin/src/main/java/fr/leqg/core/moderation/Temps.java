package fr.leqg.core.moderation;

import fr.leqg.core.TextUtil;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Durées et dates de la modération (logique pure, testée) : lecture de « 30s », « 10m », « 2h », « 3j », « 1h30 »,
 * « definitif » ; temps restant en toutes lettres (« 2 jours et 3 heures ») ; date de fin à l'heure de Paris
 * (« demain à 14 h 30 »).
 */
public final class Temps {

    /** Valeur de {@link #parseSecondes} pour un texte qui n'est pas une durée. */
    public static final long INVALIDE = -1;
    /** Valeur de {@link #parseSecondes} pour « definitif », « indeterminee », « 0 »… (sans fin). */
    public static final long SANS_FIN = 0;
    /** Plafond : un an. */
    public static final long MAX_SECONDES = 365L * 24 * 3600;

    /** L'heure des joueurs (le QG est en France). */
    public static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private static final Pattern GROUPE = Pattern.compile(
            "(\\d{1,7})\\s*(jours?|j|days?|d|heures?|hours?|h|minutes?|mins?|mn|m|secondes?|secs?|s)?");

    private Temps() {
    }

    /**
     * Lit une durée : un nombre seul = minutes (comme /mute), « 30s », « 10m », « 2h », « 3j », « 1h30 », « 1j 12h ».
     * « definitif », « indeterminee », « perm », « 0 »… = {@link #SANS_FIN}.
     *
     * @return la durée en secondes, {@link #SANS_FIN}, ou {@link #INVALIDE}
     */
    public static long parseSecondes(String texte) {
        if (texte == null) {
            return INVALIDE;
        }
        String s = texte.strip().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) {
            return INVALIDE;
        }
        String sansAccents = s.replace('é', 'e').replace('è', 'e');
        switch (sansAccents) {
            case "definitif", "definitive", "def", "perm", "permanent", "toujours", "infini", "indetermine",
                 "indeterminee", "illimite", "illimitee", "sans-fin", "?" -> {
                return SANS_FIN;
            }
            default -> {
            }
        }
        Matcher m = GROUPE.matcher(s);
        int pos = 0;
        long total = 0;
        boolean un = false;
        while (pos < s.length()) {
            if (!m.find(pos) || m.start() != pos || m.end() == pos) {
                return INVALIDE;
            }
            long n = Long.parseLong(m.group(1));
            String unite = m.group(2);
            long facteur = 60;
            if (unite != null) {
                char u = unite.charAt(0);
                facteur = (u == 'j' || u == 'd') ? 86_400 : u == 'h' ? 3600 : u == 's' ? 1 : 60;
            } else if (un && total > 0) {
                // « 1h30 » : le nombre sans unité qui suit des heures compte en minutes (comme /mute)
                facteur = 60;
            }
            total = Math.min(MAX_SECONDES, total + n * facteur);
            un = true;
            pos = m.end();
            while (pos < s.length() && s.charAt(pos) == ' ') {
                pos++;
            }
        }
        return un ? total : INVALIDE;
    }

    /**
     * Une durée en toutes lettres, avec ses deux plus grandes unités : « 2 jours et 3 heures », « 1 heure et 5
     * minutes », « 45 minutes », « 30 secondes ». Les minutes sont arrondies à la minute supérieure au-delà d'une
     * minute (jamais « 0 minute » pour un ban qui court encore).
     */
    public static String enLettres(long secondes) {
        if (secondes <= 0) {
            return "moins d'une seconde";
        }
        if (secondes < 60) {
            return TextUtil.count(secondes, "seconde", "secondes");
        }
        long minutes = (secondes + 59) / 60;
        long j = minutes / 1440;
        long h = (minutes % 1440) / 60;
        long m = minutes % 60;
        if (j > 0) {
            // au-delà d'un jour, les minutes ne comptent plus : arrondi à l'heure supérieure
            if (m > 0) {
                h++;
                if (h == 24) {
                    j++;
                    h = 0;
                }
            }
            return deux(TextUtil.count(j, "jour", "jours"), h == 0 ? null : TextUtil.count(h, "heure", "heures"));
        }
        if (h > 0) {
            return deux(TextUtil.count(h, "heure", "heures"), m == 0 ? null : TextUtil.count(m, "minute", "minutes"));
        }
        return TextUtil.count(m, "minute", "minutes");
    }

    private static String deux(String a, String b) {
        return b == null ? a : a + " et " + b;
    }

    /** Le temps restant jusqu'à {@code finMillis} en toutes lettres (« moins d'une minute » à la fin). */
    public static String restant(long finMillis, long maintenantMillis) {
        long ms = finMillis - maintenantMillis;
        if (ms <= 0) {
            return "moins d'une minute";
        }
        return enLettres((ms + 999) / 1000);
    }

    /** « 14 h 30 », « 9 h 05 ». */
    static String heure(ZonedDateTime t) {
        return t.getHour() + " h " + String.format(Locale.ROOT, "%02d", t.getMinute());
    }

    /**
     * La date d'une fin, à l'heure de Paris : « aujourd'hui à 14 h 30 », « demain à 9 h 05 », « mardi 3 décembre à
     * 18 h 00 », avec l'année si elle n'est pas celle d'aujourd'hui.
     */
    public static String date(Instant quand, Instant maintenant) {
        ZonedDateTime t = quand.atZone(PARIS);
        LocalDate jour = t.toLocalDate();
        LocalDate auj = maintenant.atZone(PARIS).toLocalDate();
        String h = heure(t);
        if (jour.equals(auj)) {
            return "aujourd'hui à " + h;
        }
        if (jour.equals(auj.plusDays(1))) {
            return "demain à " + h;
        }
        String jourSemaine = t.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.FRENCH);
        String mois = t.getMonth().getDisplayName(TextStyle.FULL, Locale.FRENCH);
        int n = t.getDayOfMonth();
        String annee = jour.getYear() == auj.getYear() ? "" : " " + jour.getYear();
        return jourSemaine + " " + (n == 1 ? "1er" : String.valueOf(n)) + " " + mois + annee + " à " + h;
    }

    /** Date courte d'un journal : « 01/12/2026 14 h 30 » (heure de Paris). */
    public static String dateCourte(long millis) {
        ZonedDateTime t = Instant.ofEpochMilli(millis).atZone(PARIS);
        return String.format(Locale.ROOT, "%02d/%02d/%d %s", t.getDayOfMonth(), t.getMonthValue(), t.getYear(), heure(t));
    }
}
