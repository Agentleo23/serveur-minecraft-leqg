package fr.leqg.monde;

import fr.leqg.monde.util.Narration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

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
}
