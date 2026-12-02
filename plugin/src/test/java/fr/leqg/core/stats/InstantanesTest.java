package fr.leqg.core.stats;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Instantanés quotidiens à 20 h (Paris) : créneaux, fichiers, purge, et la différence « de la semaine ». */
class InstantanesTest {

    @TempDir
    Path dir;

    private static long a(String s) {
        return ZonedDateTime.parse(s).toInstant().toEpochMilli();
    }

    @Test
    void creneauDe20hAParis() {
        assertEquals(LocalDate.of(2026, 12, 5), Instantanes.creneau(a("2026-12-06T19:59:59+01:00[Europe/Paris]")));
        assertEquals(LocalDate.of(2026, 12, 6), Instantanes.creneau(a("2026-12-06T20:00:00+01:00[Europe/Paris]")));
        assertEquals(LocalDate.of(2026, 12, 6), Instantanes.creneau(a("2026-12-07T03:00:00+01:00[Europe/Paris]")));
        // heure d'été (29 mars) : toujours 20 h à Paris
        assertEquals(LocalDate.of(2027, 3, 28), Instantanes.creneau(a("2027-03-29T19:30:00+02:00[Europe/Paris]")));
        assertEquals(a("2026-12-06T20:00:00+01:00[Europe/Paris]"), Instantanes.debutCreneau(LocalDate.of(2026, 12, 6)));
    }

    @Test
    void fichiersEtPurge() throws Exception {
        Instantanes i = new Instantanes(dir);
        long t = a("2026-12-06T20:01:00+01:00[Europe/Paris]");
        assertTrue(i.manque(t));
        for (LocalDate d = LocalDate.of(2026, 9, 1); !d.isAfter(LocalDate.of(2026, 12, 6)); d = d.plusDays(1)) {
            JsonObject o = new JsonObject();
            o.addProperty("date", d.toString());
            i.ecrire(d, o);
        }
        Files.writeString(dir.resolve("autre.json.gz"), "x");
        assertFalse(i.manque(t));
        assertEquals("2026-11-29", i.lire(LocalDate.of(2026, 11, 29)).get("date").getAsString());
        assertNull(i.lire(LocalDate.of(2027, 1, 1)));
        int purges = i.purger(t, 60);
        assertEquals(LocalDate.of(2026, 10, 7), i.dates().getFirst(), "60 jours gardés");
        assertTrue(purges > 30);
    }

    @Test
    void auPlusTard() {
        List<LocalDate> d = List.of(LocalDate.of(2026, 11, 28), LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6));
        assertEquals(LocalDate.of(2026, 11, 30), Instantanes.auPlusTard(d, LocalDate.of(2026, 11, 30)));
        assertEquals(LocalDate.of(2026, 11, 30), Instantanes.auPlusTard(d, LocalDate.of(2026, 12, 2)),
                "serveur éteint ce jour-là : le plus proche avant");
        assertNull(Instantanes.auPlusTard(d, LocalDate.of(2026, 11, 1)));
    }

    @Test
    void differenceDeLaSemaine() {
        JsonObject avant = bilan(Map.of("custom/deaths", 3L), Map.of("custom/jump", 5L),
                Map.of("chat.messages", 10L, "survie.y-min", -20L));
        JsonObject maintenant = bilan(Map.of("custom/deaths", 7L, "custom/time_since_death", 99L),
                Map.of("custom/jump", 5L), Map.of("chat.messages", 15L, "survie.y-min", -50L, "mj.spleef.victoires", 1L));
        JsonObject d = StatsService.difference(maintenant, avant, Set.of("survie.y-min"));
        assertEquals(StatsService.enJson(Map.of("custom/deaths", 4L)), d.get("survie"));
        assertEquals(new JsonObject(), d.get("minijeux"));
        assertEquals(StatsService.enJson(Map.of("chat.messages", 5L, "mj.spleef.victoires", 1L)), d.get("leqg"),
                "plus petite valeur vue : pas de différence");
        // sans instantané : depuis le début
        assertEquals(StatsService.enJson(Map.of("custom/deaths", 7L)), StatsService.difference(maintenant, null,
                Set.of()).get("survie"));
    }

    private static JsonObject bilan(Map<String, Long> s, Map<String, Long> m, Map<String, Long> l) {
        JsonObject o = new JsonObject();
        o.add("survie", StatsService.enJson(s));
        o.add("minijeux", StatsService.enJson(m));
        o.add("leqg", StatsService.enJson(l));
        return o;
    }

    @Test
    void causesDeMort() {
        assertEquals("chute", StatsService.traduireDegats("fall"));
        assertEquals("lave", StatsService.traduireDegats("lava"));
        assertEquals("noyade", StatsService.traduireDegats("drown"));
        assertEquals("feu", StatsService.traduireDegats("on_fire"));
        assertEquals("vide", StatsService.traduireDegats("out_of_world"));
        assertEquals("wither", StatsService.traduireDegats("wither"));
        assertEquals("xy", StatsService.traduireDegats("x<y>"), "jamais de caractère bizarre dans une clé");
    }
}
