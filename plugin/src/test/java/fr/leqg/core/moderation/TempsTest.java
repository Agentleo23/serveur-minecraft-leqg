package fr.leqg.core.moderation;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Durées et dates de la modération, en français. */
class TempsTest {

    @Test
    void lectureDesDurees() {
        assertEquals(30, Temps.parseSecondes("30s"));
        assertEquals(600, Temps.parseSecondes("10"), "un nombre seul compte en minutes, comme /mute");
        assertEquals(600, Temps.parseSecondes("10m"));
        assertEquals(7200, Temps.parseSecondes("2h"));
        assertEquals(3 * 86_400, Temps.parseSecondes("3j"));
        assertEquals(3 * 86_400, Temps.parseSecondes("3 jours"));
        assertEquals(5400, Temps.parseSecondes("1h30"));
        assertEquals(5400, Temps.parseSecondes("1h 30m"));
        assertEquals(86_400 + 12 * 3600, Temps.parseSecondes("1j12h"));
        assertEquals(Temps.SANS_FIN, Temps.parseSecondes("definitif"));
        assertEquals(Temps.SANS_FIN, Temps.parseSecondes("définitif"));
        assertEquals(Temps.SANS_FIN, Temps.parseSecondes("indeterminee"));
        assertEquals(Temps.SANS_FIN, Temps.parseSecondes("indéterminée"));
        assertEquals(Temps.SANS_FIN, Temps.parseSecondes("0"));
        assertEquals(Temps.INVALIDE, Temps.parseSecondes("triche"));
        assertEquals(Temps.INVALIDE, Temps.parseSecondes("mise"));
        assertEquals(Temps.INVALIDE, Temps.parseSecondes(""));
        assertEquals(Temps.INVALIDE, Temps.parseSecondes(null));
        assertEquals(Temps.MAX_SECONDES, Temps.parseSecondes("9999j"), "plafonné à un an");
    }

    @Test
    void dureesEnToutesLettresAvecLesBonsAccords() {
        assertEquals("1 seconde", Temps.enLettres(1));
        assertEquals("45 secondes", Temps.enLettres(45));
        assertEquals("1 minute", Temps.enLettres(60));
        assertEquals("2 minutes", Temps.enLettres(61), "arrondi à la minute supérieure");
        assertEquals("45 minutes", Temps.enLettres(45 * 60));
        assertEquals("1 heure", Temps.enLettres(3600));
        assertEquals("1 heure et 5 minutes", Temps.enLettres(3900));
        assertEquals("2 heures et 30 minutes", Temps.enLettres(9000));
        assertEquals("1 jour", Temps.enLettres(86_400));
        assertEquals("2 jours et 3 heures", Temps.enLettres(2 * 86_400 + 3 * 3600));
        assertEquals("2 jours et 4 heures", Temps.enLettres(2 * 86_400 + 3 * 3600 + 60), "arrondi à l'heure au-delà d'un jour");
        assertEquals("3 jours", Temps.enLettres(2 * 86_400 + 23 * 3600 + 1800), "23 h 30 arrondies : 3 jours, jamais « 24 heures »");
        assertEquals("7 jours", Temps.enLettres(7 * 86_400));
    }

    @Test
    void tempsRestant() {
        assertEquals("moins d'une minute", Temps.restant(1000, 2000));
        assertEquals("30 secondes", Temps.restant(30_000, 0));
        assertEquals("2 jours et 3 heures", Temps.restant((2 * 86_400 + 3 * 3600) * 1000L, 0));
    }

    @Test
    void dateDeFinALHeureDeParis() {
        Instant now = ZonedDateTime.of(2026, 12, 1, 10, 0, 0, 0, Temps.PARIS).toInstant();
        assertEquals("aujourd'hui à 14 h 30", Temps.date(ZonedDateTime.of(2026, 12, 1, 14, 30, 0, 0, Temps.PARIS).toInstant(), now));
        assertEquals("demain à 9 h 05", Temps.date(ZonedDateTime.of(2026, 12, 2, 9, 5, 0, 0, Temps.PARIS).toInstant(), now));
        assertEquals("vendredi 4 décembre à 18 h 00",
                Temps.date(ZonedDateTime.of(2026, 12, 4, 18, 0, 0, 0, Temps.PARIS).toInstant(), now));
        assertEquals("vendredi 1er janvier 2027 à 0 h 00",
                Temps.date(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, Temps.PARIS).toInstant(), now));
        // l'heure de Paris, pas celle du serveur (UTC sur Minestrator) : 13 h 30 UTC = 14 h 30 à Paris en hiver
        assertEquals("aujourd'hui à 14 h 30", Temps.date(Instant.parse("2026-12-01T13:30:00Z"), now));
        assertEquals("01/12/2026 14 h 30", Temps.dateCourte(Instant.parse("2026-12-01T13:30:00Z").toEpochMilli()));
    }
}
