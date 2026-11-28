package fr.leqg;

import fr.leqg.core.Msg;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Au revoir en français à l'arrêt du serveur (config.yml, « message-arret »), au lieu de « Server closed ». */
class ArretServeurTest {

    private static YamlConfiguration embeddedConfig() throws Exception {
        try (InputStream in = ArretServeurTest.class.getClassLoader().getResourceAsStream("config.yml")) {
            assertNotNull(in, "config.yml doit être dans les ressources");
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void fichierLivre_memeTexteQueLeCode() throws Exception {
        YamlConfiguration cfg = embeddedConfig();
        assertEquals(LeqgPlugin.DEFAULT_STOP_MESSAGE, cfg.getString("message-arret"));
        assertEquals(LeqgPlugin.DEFAULT_STOP_MESSAGE, LeqgPlugin.stopMessage(cfg));
    }

    @Test
    void texteParDefaut_francaisEtSansBalisesRestantes() {
        String plain = Msg.plain(Msg.mm(LeqgPlugin.DEFAULT_STOP_MESSAGE));
        assertEquals("Le serveur s'arrête pour le moment.\nTu pourras revenir dès que l'admin l'aura relancé. À bientôt !", plain);
        assertFalse(plain.contains("<") || plain.contains(">"), plain);
        assertFalse(plain.matches("(?s).*\\((e|s|x)\\).*"), "pas d'accord à l'ancienne : " + plain);
    }

    @Test
    void valeurAbsenteVideOuPasUnTexte_texteParDefaut() {
        YamlConfiguration cfg = new YamlConfiguration();
        assertEquals(LeqgPlugin.DEFAULT_STOP_MESSAGE, LeqgPlugin.stopMessage(cfg), "clé absente");
        assertEquals(LeqgPlugin.DEFAULT_STOP_MESSAGE, LeqgPlugin.stopMessage(null), "pas de config");
        cfg.set("message-arret", "   ");
        assertEquals(LeqgPlugin.DEFAULT_STOP_MESSAGE, LeqgPlugin.stopMessage(cfg), "texte vide");
        cfg.set("message-arret", 42);
        assertEquals(LeqgPlugin.DEFAULT_STOP_MESSAGE, LeqgPlugin.stopMessage(cfg), "nombre");
    }

    /** « message-arret: » sans rien derrière, ou « ~ » : comme une clé absente, l'au revoir par défaut. */
    @Test
    void valeurYamlVide_texteParDefaut() throws Exception {
        for (String nothing : new String[]{"message-arret:\n", "message-arret: ~\n"}) {
            YamlConfiguration cfg = new YamlConfiguration();
            cfg.loadFromString(nothing);
            assertEquals(LeqgPlugin.DEFAULT_STOP_MESSAGE, LeqgPlugin.stopMessage(cfg), nothing);
            cfg.setDefaults(embeddedConfig()); // comme getConfig() : le config.yml du jar en valeurs par défaut
            assertEquals(LeqgPlugin.DEFAULT_STOP_MESSAGE, LeqgPlugin.stopMessage(cfg), nothing);
        }
    }

    /** La dernière ligne du démarrage dans la console : la version, l'édition et les modules actifs. */
    @Test
    void ligneDeDemarrage() {
        assertEquals("LEQG 2.0.0 prêt (édition Survie) — modules actifs : survie, chat, voice.",
                LeqgPlugin.readyLine("2.0.0", java.util.List.of("survie", "chat", "voice")));
        assertEquals("LEQG 2.0.0 prêt (édition Survie) — module actif : chat.",
                LeqgPlugin.readyLine("2.0.0", java.util.List.of("chat")));
        assertEquals("LEQG 2.0.0 prêt (édition Survie) — aucun module actif.",
                LeqgPlugin.readyLine("2.0.0", java.util.List.of()));
        String safe = LeqgPlugin.safeModeReadyLine();
        assertTrue(safe.startsWith("LEQG prêt, en MODE SÉCURITÉ"), safe);
        assertFalse(safe.contains("Lueur") || safe.contains("chapitre") || safe.contains("chunk"), safe);
    }

    @Test
    void texteDeLAdmin_garde() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("message-arret", "<yellow>Pause café, on revient vite !");
        assertEquals("<yellow>Pause café, on revient vite !", LeqgPlugin.stopMessage(cfg));
        assertTrue(Msg.plain(Msg.mm(LeqgPlugin.stopMessage(cfg))).startsWith("Pause café"));
    }
}
