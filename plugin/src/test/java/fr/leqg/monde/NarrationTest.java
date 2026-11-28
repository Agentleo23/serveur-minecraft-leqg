package fr.leqg.monde;

import fr.leqg.monde.util.Narration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les Gardiens réagissent après le récit du module progression, jamais au milieu. */
class NarrationTest {

    @Test
    void chapterReactionsComeAfterTheIntroAndTheOffering() {
        // ProgressionModule#chapterCeremony : lignes à 50, 110, 170 ticks, offrande à 50 + 3 × 60 + 20
        assertEquals(250, Narration.chapterNarrationEnd(3, false));
        // après un rite, toute la mise en scène est décalée de 60 ticks
        assertEquals(310, Narration.chapterNarrationEnd(3, true));
        assertEquals(70, Narration.chapterNarrationEnd(0, false));
        assertEquals(70, Narration.chapterNarrationEnd(-2, false));
        long lastIntroLine = Narration.INTRO_FIRST + Narration.INTRO_STEP * 4;
        assertTrue(Narration.chapterNarrationEnd(5, false) > lastIntroLine);
    }

    @Test
    void victoryReactionsComeAfterTheHeroes() {
        // ProgressionModule#triggerVictory : messages à 60, 130, 200 ticks, héros à 60 + 3 × 70
        assertEquals(270, Narration.victoryNarrationEnd(3));
        assertEquals(60, Narration.victoryNarrationEnd(0));
    }

    @Test
    void linesAreCountedInChapitresYml() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        try (var in = NarrationTest.class.getClassLoader().getResourceAsStream("chapitres.yml")) {
            assertNotNull(in);
            y.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        for (int n = 1; n <= 5; n++) {
            assertEquals(y.getStringList("chapitres." + n + ".intro").size(), Narration.introLines(y, n));
            assertTrue(Narration.introLines(y, n) >= 3);
        }
        assertEquals(y.getStringList("reglages.victoire.messages").size(), Narration.victoryMessages(y));
        assertEquals(0, Narration.introLines(new YamlConfiguration(), 2));
        assertEquals(0, Narration.victoryMessages(new YamlConfiguration()));
    }

    /**
     * Sans aucun héros gravé, le module progression raconte « messages-sans-heros » (s'il en a), sinon « messages » :
     * les Gardiens attendent la fin de ce récit-là.
     */
    @Test
    void victoryWithoutHeroesCountsTheStoryReallyTold() throws Exception {
        YamlConfiguration shipped = new YamlConfiguration();
        try (var in = NarrationTest.class.getClassLoader().getResourceAsStream("chapitres.yml")) {
            assertNotNull(in);
            shipped.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        assertEquals(shipped.getStringList("reglages.victoire.messages-sans-heros").size(),
                Narration.victoryMessages(shipped, true));
        assertEquals(Narration.victoryMessages(shipped), Narration.victoryMessages(shipped, false));

        YamlConfiguration y = new YamlConfiguration();
        y.set("reglages.victoire.messages", List.of("a", "b", "c"));
        assertEquals(3, Narration.victoryMessages(y, true), "clé absente (fichier modifié avant son ajout) : « messages »");
        y.set("reglages.victoire.messages-sans-heros", List.of());
        assertEquals(3, Narration.victoryMessages(y, true), "liste vide : « messages »");
        y.set("reglages.victoire.messages-sans-heros", List.of("a", "b", "c", "d", "e"));
        assertEquals(5, Narration.victoryMessages(y, true));
        assertEquals(3, Narration.victoryMessages(y, false), "avec des héros : toujours « messages »");
        y.set("reglages.victoire.messages-sans-heros", "une seule ligne");
        assertEquals(1, Narration.victoryMessages(y, true), "une ligne seule, comme ChaptersConfig la raconte");
        y.set("reglages.victoire.messages-sans-heros", 12);
        assertEquals(3, Narration.victoryMessages(y, true), "ni liste ni texte : ignorée, comme ChaptersConfig");

        // valeur seulement dans les valeurs par défaut (le jar) : le fichier de l'admin ne l'a pas, on raconte « messages »
        YamlConfiguration admin = new YamlConfiguration();
        admin.set("reglages.victoire.messages", List.of("x"));
        admin.setDefaults(shipped);
        assertEquals(1, Narration.victoryMessages(admin, true));
    }
}
