package fr.leqg.core;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Messages d'erreur YAML en français et vérification des valeurs de config.yml. */
class ConfigFilesTest {

    private static String errorOf(String yaml) {
        try {
            new YamlConfiguration().loadFromString(yaml);
        } catch (InvalidConfigurationException e) {
            return ConfigFiles.describe(e);
        }
        fail("YAML accepté alors qu'il est invalide : " + yaml);
        return null;
    }

    @Test
    void tabulationDonneLigneEtExplication() {
        String d = errorOf("a: 1\nb:\n\tc: 2\n");
        assertTrue(d.startsWith("ligne 3"), d);
        assertTrue(d.contains("tabulation"), d);
    }

    @Test
    void deuxPointsInattendus() {
        String d = errorOf("prefix: <gold>LEQG</gold> : test: oui\n");
        assertTrue(d.contains("ligne 1"), d);
        assertTrue(d.contains("« : » inattendu"), d);
    }

    @Test
    void guillemetNonFerme() {
        String d = errorOf("a: \"pas fini\nb: 2\n");
        assertTrue(d.contains("guillemet"), d);
    }

    @Test
    void indentationIncorrecte() {
        String d = errorOf("a:\n  b: 1\n c: 2\n");
        assertTrue(d.contains("ligne 3"), d);
    }

    @Test
    void configParDefautSansAvertissement() throws Exception {
        YamlConfiguration cfg = embeddedConfig();
        List<String> warns = ConfigFiles.validateCore(cfg, w -> { });
        assertTrue(warns.isEmpty(), "config.yml embarqué doit être valide : " + warns);
    }

    @Test
    void mauvaisTypesEtBornesSignalesAvecLaCle() throws Exception {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.loadFromString("""
                prefix: 12
                sauvegarde-auto-secondes: "souvent"
                couts:
                  multiplicateur: -3
                  auto-joueurs-actifs: peut-etre
                  fenetre-jours: 0
                  table:
                    deux: 1.0
                    3: beaucoup
                    4: 0.9
                """);
        List<String> seen = new ArrayList<>();
        ConfigFiles.validateCore(cfg, seen::add);
        String all = String.join("\n", seen);
        assertTrue(all.contains("« prefix »"), all);
        assertTrue(all.contains("« sauvegarde-auto-secondes » doit être un nombre entier"), all);
        assertTrue(all.contains("« couts.multiplicateur » = -3 hors limites"), all);
        assertTrue(all.contains("« couts.auto-joueurs-actifs » doit valoir true ou false"), all);
        assertTrue(all.contains("« couts.fenetre-jours » = 0 hors limites"), all);
        assertTrue(all.contains("« couts.table.deux »"), all);
        assertTrue(all.contains("« couts.table.3 »"), all);
        assertFalse(all.contains("couts.table.4"), all);
        assertTrue(seen.stream().allMatch(s -> s.startsWith("config.yml : ")), all);
    }

    /** L'au revoir de l'arrêt : un mauvais type ou un texte vide donne celui par défaut, et l'admin en est prévenu. */
    @Test
    void messageArretVerifie() throws Exception {
        for (String bad : List.of("message-arret: [ \"<red>Au revoir\" ]\n", "message-arret: 42\n",
                "message-arret:\n  texte: oui\n")) {
            YamlConfiguration cfg = new YamlConfiguration();
            cfg.loadFromString(bad);
            List<String> seen = ConfigFiles.validateCore(cfg, w -> { });
            assertEquals(List.of("config.yml : « message-arret » doit être un texte (entre guillemets) — valeur par défaut utilisée"),
                    seen, bad);
        }
        for (String blank : List.of("message-arret: \"\"\n", "message-arret: \"   \"\n")) {
            YamlConfiguration cfg = new YamlConfiguration();
            cfg.loadFromString(blank);
            assertEquals(List.of("config.yml : « message-arret » est vide — l'au revoir par défaut est utilisé à l'arrêt du serveur"),
                    ConfigFiles.validateCore(cfg, w -> { }), blank);
        }
        YamlConfiguration ok = new YamlConfiguration();
        ok.loadFromString("message-arret: \"<yellow>Pause café, on revient vite !\"\n");
        assertTrue(ConfigFiles.validateCore(ok, w -> { }).isEmpty());
        // clé absente (fichier d'avant l'option) : rien à dire, le texte du jar s'applique
        YamlConfiguration absent = new YamlConfiguration();
        absent.setDefaults(embeddedConfig());
        assertTrue(ConfigFiles.validateCore(absent, w -> { }).isEmpty());
        // « message-arret: » sans rien derrière (ou « ~ ») : YAML le lit comme absent, donc pas d'avertissement non plus
        // (le commentaire de config.yml ne promet l'avertissement que pour un texte vide "", ou autre chose qu'un texte)
        for (String nothing : List.of("message-arret:\n", "message-arret: ~\n")) {
            YamlConfiguration cfg = new YamlConfiguration();
            cfg.loadFromString(nothing);
            cfg.setDefaults(embeddedConfig());
            assertFalse(cfg.isSet("message-arret"), nothing);
            assertTrue(ConfigFiles.validateCore(cfg, w -> { }).isEmpty(), nothing);
        }
    }

    /** Le fichier recréé est nommé dans le même dossier que les autres messages et les docs : plugins/LEQG/. */
    @Test
    void fichierRecreeDansPluginsLeqg() {
        assertEquals("voix.yml absent : fichier par défaut (commenté) recréé dans plugins/LEQG/.",
                ConfigFiles.recreatedLine("voix.yml", "plugins/LEQG"));
    }

    @Test
    void entiersBornes() throws Exception {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.loadFromString("a: 0\nb: 99999\nc: abc\n");
        assertEquals(10, ConfigFiles.boundedLong(cfg, "a", 60, 10, 3600));
        assertEquals(3600, ConfigFiles.boundedLong(cfg, "b", 60, 10, 3600));
        assertEquals(60, ConfigFiles.boundedLong(cfg, "c", 60, 10, 3600));
        assertEquals(60, ConfigFiles.boundedLong(cfg, "absent", 60, 10, 3600));
    }

    @Test
    void periodeDeSauvegardeAutomatique() throws Exception {
        assertEquals(60, ConfigFiles.autosaveSeconds(embeddedConfig()), "valeur du config.yml embarqué");
        assertEquals(60, ConfigFiles.autosaveSeconds(new YamlConfiguration()), "absente : 60 s");
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.loadFromString("sauvegarde-auto-secondes: 30\n");
        assertEquals(30, ConfigFiles.autosaveSeconds(cfg));
        cfg.loadFromString("sauvegarde-auto-secondes: 5\n");
        assertEquals(10, ConfigFiles.autosaveSeconds(cfg), "ramenée à 10 s au minimum");
        cfg.loadFromString("sauvegarde-auto-secondes: 7200\n");
        assertEquals(3600, ConfigFiles.autosaveSeconds(cfg), "ramenée à 3600 s au maximum");
        cfg.loadFromString("sauvegarde-auto-secondes: \"souvent\"\n");
        assertEquals(60, ConfigFiles.autosaveSeconds(cfg), "pas un nombre : 60 s");
    }

    @Test
    void encodageDetecte() {
        assertEquals("brume: « épaisse »", ConfigFiles.decode("brume: « épaisse »".getBytes(StandardCharsets.UTF_8)));
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a', ':', ' ', '1'};
        assertEquals("a: 1", ConfigFiles.decode(bom));
        // « é » enregistré par un éditeur Windows en ANSI (Windows-1252) : pas de l'UTF-8
        assertEquals(null, ConfigFiles.decode("nom: Élya".getBytes(java.nio.charset.Charset.forName("windows-1252"))));
    }

    @Test
    void multiplicateurBorne() {
        assertEquals(0.05, GameState.clampMultiplier(-3));
        assertEquals(10.0, GameState.clampMultiplier(500));
        assertEquals(1.0, GameState.clampMultiplier(Double.NaN));
        assertEquals(1.0, GameState.clampMultiplier(Double.POSITIVE_INFINITY));
        assertEquals(0.75, GameState.clampMultiplier(0.75));
    }

    private static YamlConfiguration embeddedConfig() throws Exception {
        try (InputStream in = ConfigFilesTest.class.getClassLoader().getResourceAsStream("config.yml")) {
            YamlConfiguration y = new YamlConfiguration();
            y.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return y;
        }
    }
}
