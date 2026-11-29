package fr.leqg.core.admin;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Redémarrage programmé : durées tapées par l'admin, affichage en français, moments des annonces. */
class RestartTimeTest {

    @Test
    void dureesComprises() {
        assertEquals(30, RestartTime.parseSeconds("30s"));
        assertEquals(30, RestartTime.parseSeconds("30sec"));
        assertEquals(30, RestartTime.parseSeconds("30secondes"));
        assertEquals(600, RestartTime.parseSeconds("10m"));
        assertEquals(600, RestartTime.parseSeconds("10min"));
        assertEquals(600, RestartTime.parseSeconds("10mn"));
        assertEquals(600, RestartTime.parseSeconds("10minutes"));
        assertEquals(600, RestartTime.parseSeconds("10"), "un nombre seul : des minutes");
        assertEquals(5400, RestartTime.parseSeconds("90"));
        assertEquals(3600, RestartTime.parseSeconds("1h"));
        assertEquals(7200, RestartTime.parseSeconds("2heures"));
        assertEquals(5400, RestartTime.parseSeconds("1h30"), "après les heures : des minutes");
        assertEquals(5400, RestartTime.parseSeconds("1h30m"));
        assertEquals(150, RestartTime.parseSeconds("2m30"), "après les minutes : des secondes");
        assertEquals(150, RestartTime.parseSeconds("2m30s"));
        assertEquals(3725, RestartTime.parseSeconds("1h2m5s"));
        assertEquals(600, RestartTime.parseSeconds(" 10M "));
        assertEquals(0, RestartTime.parseSeconds("0"));
        assertEquals(0, RestartTime.parseSeconds("0s"));
    }

    @Test
    void pasDesDurees() {
        for (String s : new String[]{null, "", "  ", "bientot", "dix", "-5", "10x", "m", "1,5h", "1.5h", "30s10m", "1h2h",
                "10s5", "10:00", "10 m"}) {
            assertEquals(RestartTime.INVALID, RestartTime.parseSeconds(s), String.valueOf(s));
        }
    }

    @Test
    void motsDUnite() {
        assertTrue(RestartTime.isUnitWord("minutes"));
        assertTrue(RestartTime.isUnitWord("min"));
        assertTrue(RestartTime.isUnitWord("Secondes"));
        assertTrue(RestartTime.isUnitWord("h"));
        assertFalse(RestartTime.isUnitWord("mise"));
        assertFalse(RestartTime.isUnitWord(null));
    }

    @Test
    void affichageEnFrancais() {
        assertEquals("10 minutes", RestartTime.format(600));
        assertEquals("1 minute", RestartTime.format(60));
        assertEquals("30 secondes", RestartTime.format(30));
        assertEquals("1 seconde", RestartTime.format(1));
        assertEquals("0 seconde", RestartTime.format(0));
        assertEquals("1 minute et 30 secondes", RestartTime.format(90));
        assertEquals("2 heures", RestartTime.format(7200));
        assertEquals("1 heure et 30 minutes", RestartTime.format(5400));
        assertEquals("1 heure, 2 minutes et 5 secondes", RestartTime.format(3725));
        assertEquals("24 heures", RestartTime.format(RestartTime.MAX_SECONDS));
    }

    @Test
    void chronometreDeLaBarre() {
        assertEquals("4:32", RestartTime.clock(272));
        assertEquals("0:09", RestartTime.clock(9));
        assertEquals("15:00", RestartTime.clock(900));
        assertEquals("1:02:03", RestartTime.clock(3723));
        assertEquals("0:00", RestartTime.clock(-3));
    }

    @Test
    void annoncesSeulementAvantLaFin() {
        List<Long> d = RestartTime.DEFAULT_STEPS;
        // 10 minutes (l'exemple du propriétaire) : annonce du départ, puis 5, 2 et 1 min, 30 s, 10 s, 5, 4, 3, 2, 1
        assertEquals(List.of(300L, 120L, 60L, 30L, 10L, 5L, 4L, 3L, 2L, 1L), RestartTime.schedule(600, d));
        // 7 minutes : rien de plus lointain que la durée demandée
        assertEquals(List.of(300L, 120L, 60L, 30L, 10L, 5L, 4L, 3L, 2L, 1L), RestartTime.schedule(420, d));
        // 1 heure : 15 et 10 minutes en plus
        assertEquals(d, RestartTime.schedule(3600, d));
        // 30 secondes : 10, 5, 4, 3, 2, 1
        assertEquals(List.of(10L, 5L, 4L, 3L, 2L, 1L), RestartTime.schedule(30, d));
        // 3 secondes : 2 et 1
        assertEquals(List.of(2L, 1L), RestartTime.schedule(3, d));
        assertEquals(List.of(), RestartTime.schedule(1, d));
    }

    @Test
    void etapesLuesDansLaConfig() {
        List<String> warns = new ArrayList<>();
        assertEquals(List.of(600L, 60L, 30L, 5L), RestartTime.parseSteps(List.of("1m", "10m", "30s", 5, "1m"), warns::add),
                "triées, sans double, un nombre seul = des secondes");
        assertTrue(warns.isEmpty(), warns.toString());
        assertEquals(List.of(60L), RestartTime.parseSteps(List.of("bientôt", "1m", "0s", "48h"), warns::add));
        assertEquals(3, warns.size(), warns.toString());
        assertTrue(warns.getFirst().startsWith("config.yml : « redemarrage.annonces » : « bientôt »"), warns.getFirst());
        assertEquals(RestartTime.DEFAULT_STEPS, RestartTime.parseSteps(null, warns::add));
        assertEquals(List.of(), RestartTime.parseSteps(List.of(), warns::add), "liste vide : seulement l'annonce du départ");
    }

    @Test
    void tempsRestantArrondiAuDessus() {
        long end = 100_000;
        assertEquals(10, RestartTime.remaining(end, end - 10_000));
        assertEquals(10, RestartTime.remaining(end, end - 9_001));
        assertEquals(1, RestartTime.remaining(end, end - 1), "jamais 0 avant la fin");
        assertEquals(0, RestartTime.remaining(end, end));
        assertEquals(0, RestartTime.remaining(end, end + 5_000));
    }
}
