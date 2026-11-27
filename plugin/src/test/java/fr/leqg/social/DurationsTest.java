package fr.leqg.social;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DurationsTest {

    @Test
    void lecture() {
        assertEquals(10, Durations.parseMinutes("10"));
        assertEquals(10, Durations.parseMinutes("10m"));
        assertEquals(10, Durations.parseMinutes("10min"));
        assertEquals(120, Durations.parseMinutes("2h"));
        assertEquals(1440, Durations.parseMinutes("1j"));
        assertEquals(2880, Durations.parseMinutes("2jours"));
        assertEquals(1440, Durations.parseMinutes("1d"));
        assertEquals(90, Durations.parseMinutes("1h30"));
        assertEquals(90, Durations.parseMinutes("1h30m"));
        assertEquals(1500, Durations.parseMinutes("1j1h"));
        assertEquals(0, Durations.parseMinutes("0"));
        assertEquals(0, Durations.parseMinutes("perm"));
        assertEquals(0, Durations.parseMinutes("Permanent"));
        assertEquals(Durations.MAX_MINUTES, Durations.parseMinutes("999999j"));
    }

    @Test
    void pasUneDuree() {
        assertEquals(Durations.INVALID, Durations.parseMinutes("spam"));
        assertEquals(Durations.INVALID, Durations.parseMinutes("insultes"));
        assertEquals(Durations.INVALID, Durations.parseMinutes("-5"));
        assertEquals(Durations.INVALID, Durations.parseMinutes("10x"));
        assertEquals(Durations.INVALID, Durations.parseMinutes(""));
        assertEquals(Durations.INVALID, Durations.parseMinutes(null));
        assertEquals(Durations.INVALID, Durations.parseMinutes("h"));
    }

    @Test
    void affichage() {
        assertEquals("permanent", Durations.formatMinutes(0));
        assertEquals("45 min", Durations.formatMinutes(45));
        assertEquals("2 h", Durations.formatMinutes(120));
        assertEquals("1 h 30 min", Durations.formatMinutes(90));
        assertEquals("3 j", Durations.formatMinutes(3 * 1440));
        assertEquals("1 j 4 h", Durations.formatMinutes(1440 + 4 * 60 + 12));
    }

    @Test
    void tempsRestant() {
        long now = 1_000_000L;
        assertEquals("permanent", Durations.formatRemaining(0, now));
        assertEquals("1 min", Durations.formatRemaining(now + 5_000, now));      // arrondi au-dessus
        assertEquals("7 min", Durations.formatRemaining(now + 6 * 60_000 + 1, now));
        assertEquals("1 min", Durations.formatRemaining(now - 10, now));         // déjà expiré : jamais « 0 min »
    }
}
