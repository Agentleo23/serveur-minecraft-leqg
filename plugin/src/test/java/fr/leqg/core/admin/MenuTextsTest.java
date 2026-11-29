package fr.leqg.core.admin;

import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Textes du menu admin : noms comme dans le jeu en français, chiffres à la française. */
class MenuTextsTest {

    @Test
    void nomsDuJeu() {
        assertEquals("Survie", MenuTexts.gameMode(GameMode.SURVIVAL));
        assertEquals("Créatif", MenuTexts.gameMode(GameMode.CREATIVE));
        assertEquals("Aventure", MenuTexts.gameMode(GameMode.ADVENTURE));
        assertEquals("Spectateur", MenuTexts.gameMode(GameMode.SPECTATOR));
        assertEquals("Paisible", MenuTexts.difficulty(Difficulty.PEACEFUL));
        assertEquals("Facile", MenuTexts.difficulty(Difficulty.EASY));
        assertEquals("Normale", MenuTexts.difficulty(Difficulty.NORMAL));
        assertEquals("Difficile", MenuTexts.difficulty(Difficulty.HARD));
        assertEquals("Surface", MenuTexts.dimension(World.Environment.NORMAL, "world"));
        assertEquals("Nether", MenuTexts.dimension(World.Environment.NETHER, "world_nether"));
        assertEquals("End", MenuTexts.dimension(World.Environment.THE_END, "world_the_end"));
        assertEquals("perso", MenuTexts.dimension(World.Environment.CUSTOM, "perso"));
    }

    @Test
    void tpsEtMemoire() {
        assertEquals("20,0", MenuTexts.tps(20.04));
        assertEquals("19,5", MenuTexts.tps(19.48));
        assertEquals("0,0", MenuTexts.tps(-1));
        assertEquals("le serveur tourne parfaitement", MenuTexts.tpsVerdict(19.9));
        assertEquals("un peu chargé", MenuTexts.tpsVerdict(17));
        assertEquals("le serveur rame", MenuTexts.tpsVerdict(9));
        long mo = 1024L * 1024L;
        assertEquals("512 Mo", MenuTexts.bytes(512 * mo));
        assertEquals("1,5 Go", MenuTexts.bytes(1536 * mo));
        assertEquals("1,2 Go sur 3,0 Go (40 %)", MenuTexts.memory(1229 * mo, 3072 * mo));
        assertEquals("0 Mo sur 0 Mo (0 %)", MenuTexts.memory(0, 0));
    }

    @Test
    void dureeDeFonctionnement() {
        assertEquals("moins d'une minute", MenuTexts.uptime(30_000));
        assertEquals("5 min", MenuTexts.uptime(5 * 60_000));
        assertEquals("2 h", MenuTexts.uptime(120 * 60_000));
        assertEquals("2 h 15 min", MenuTexts.uptime(135 * 60_000));
        assertEquals("3 j", MenuTexts.uptime(3L * 24 * 3600_000));
        assertEquals("1 j 4 h", MenuTexts.uptime((28 * 60 + 12) * 60_000L));
    }

    @Test
    void journalEtHeure() {
        assertEquals("Admin Leo : a expulsé Bob", MenuTexts.logLine("Leo", "a expulsé Bob"));
        assertEquals("jour", MenuTexts.timeOfDay(1000));
        assertEquals("nuit", MenuTexts.timeOfDay(13000));
        assertEquals("nuit", MenuTexts.timeOfDay(22999));
        assertEquals("jour", MenuTexts.timeOfDay(23000));
        assertEquals("nuit", MenuTexts.timeOfDay(24000 * 5 + 18000), "jours suivants");
    }
}
