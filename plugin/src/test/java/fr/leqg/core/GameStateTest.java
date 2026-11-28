package fr.leqg.core;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** data.yml : reconnaître un fichier de l'ancienne édition « La Brume » (copié une fois avant d'être réécrit). */
class GameStateTest {

    private static YamlConfiguration yml(String text) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(text);
        return y;
    }

    @Test
    void ancienDataYmlDeLaBrume() throws Exception {
        assertTrue(GameState.isLegacy(yml("""
                version: 1
                chapitre: 3
                lueurs: 12
                brume:
                  active: true
                  chunks: ['0,0', '1,0']
                joueurs:
                  0b3f1a8e-0000-4000-8000-000000000001:
                    nom: Alex
                    vu: 1764000000000
                """)));
        assertTrue(GameState.isLegacy(yml("sanctuaire:\n  construit: true\n")), "sans version : format 1");
    }

    @Test
    void dataYmlDeLaSurvie() throws Exception {
        assertFalse(GameState.isLegacy(yml("version: 2\njoueurs: {}\nmutes: {}\nmodules:\n  survie: {}\n")));
        // même s'il reste une clé de l'ancienne édition, un fichier au format 2 n'est plus « ancien »
        assertFalse(GameState.isLegacy(yml("version: 2\nlueurs: 3\n")));
        // un fichier de format 1 sans aucune progression (rien à garder) n'est pas copié
        assertFalse(GameState.isLegacy(yml("version: 1\njoueurs: {}\nmutes: {}\n")));
        assertFalse(GameState.isLegacy(yml("")));
    }

    @Test
    void formatActuel() {
        assertEquals(2, GameState.FORMAT_VERSION);
        assertTrue(GameState.LEGACY_COPY_PREFIX.startsWith("data.yml."), "rangée à côté de data.yml");
    }
}
