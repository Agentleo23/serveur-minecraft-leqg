package fr.leqg.core.stats;

import org.bukkit.Statistic;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les stats de Minecraft : lecture du fichier du jeu, noms des 86 statistiques, calculs. */
class StatsVanillaTest {

    private static String ressource(String nom) throws Exception {
        try (InputStream in = StatsVanillaTest.class.getClassLoader().getResourceAsStream(nom)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void lectureDuFichierDuJeu() throws Exception {
        Map<String, Long> m = StatsVanilla.lireJson(ressource("stats/exemple-joueur.json"));
        assertEquals(4L, m.get("custom/deaths"));
        assertEquals(97500L, m.get("custom/play_time"));
        assertEquals(3L, m.get("mined/diamond_ore"));
        assertEquals(2L, m.get("killed_by/creeper"));
        assertEquals(220L, m.get("used/cobblestone"));
        assertEquals(5L, m.get("monmod:bizarre/monmod:truc"), "une autre espace de noms est gardée");
        assertNull(m.get("custom/fly_one_cm"), "les zéros sont retirés");
        assertNull(m.get("broken/stone_pickaxe"), "une valeur abîmée est ignorée");
        assertFalse(m.containsKey("DataVersion"));
    }

    @Test
    void fichiersTolerants() throws Exception {
        assertEquals(Map.of(), StatsVanilla.lireJson("{\"DataVersion\": 1}"));
        assertEquals(Map.of(), StatsVanilla.lireJson("{\"stats\": {\"minecraft:custom\": 3}}"));
        assertThrows(IllegalArgumentException.class, () -> StatsVanilla.lireJson("{ pas du json"));
        assertThrows(IllegalArgumentException.class, () -> StatsVanilla.lireJson("[1,2]"));
        assertEquals(Map.of(), StatsVanilla.lireFichier(Path.of("n-existe-pas.json")));
    }

    @Test
    void les86StatistiquesDePaper263() throws Exception {
        // si cette liste change (nouvelle version de Paper), il faut traduire les nouvelles stats pour /stat
        assertEquals(86, Statistic.values().length);
        Map<String, String> attendu = new LinkedHashMap<>();
        for (String l : ressource("stats/cles-vanilla-26.3.txt").split("\n")) {
            if (!l.isBlank() && !l.startsWith("#")) {
                String[] p = l.trim().split("\\s+");
                attendu.put(p[0], p[1]);
            }
        }
        assertEquals(78, attendu.size());
        int sansSousType = 0;
        Set<String> cles = new HashSet<>();
        for (Statistic s : Statistic.values()) {
            if (s.getType() == Statistic.Type.UNTYPED) {
                sansSousType++;
                assertEquals("custom/" + attendu.get(s.name()), StatsVanilla.cle(s), s.name());
                assertTrue(cles.add(StatsVanilla.cle(s)), "clé en double : " + s);
            } else {
                assertTrue(StatsVanilla.categorie(s) != null, s.name());
            }
        }
        assertEquals(78, sansSousType);
        assertEquals("mined", StatsVanilla.cle(Statistic.MINE_BLOCK));
        assertEquals("killed_by", StatsVanilla.cle(Statistic.ENTITY_KILLED_BY));
        assertEquals("picked_up", StatsVanilla.cle(Statistic.PICKUP));
        assertEquals("dropped", StatsVanilla.cle(Statistic.DROP));
        assertEquals("custom/drop", StatsVanilla.cle(Statistic.DROP_COUNT));
    }

    @Test
    void calculs() {
        Map<String, Long> a = Map.of("x", 5L, "y", 2L, "z", 1L);
        Map<String, Long> b = Map.of("x", 3L, "y", 4L, "w", 9L);
        assertEquals(Map.of("x", 2L, "z", 1L), StatsVanilla.moins(a, b), "jamais négatif, zéros retirés");
        assertEquals(Map.of("x", 8L, "y", 6L, "z", 1L, "w", 9L), StatsVanilla.plus(a, b));
        assertEquals(Map.of("custom/jump", 1L), StatsVanilla.cumulees(Map.of("custom/jump", 1L,
                "custom/time_since_death", 4L, "custom/time_since_rest", 2L)));
    }
}
