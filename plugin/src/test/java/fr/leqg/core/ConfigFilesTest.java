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
        // la section « couts » d'un ancien config.yml (« La Brume ») n'est plus lue : aucun avertissement pour elle
        assertFalse(all.contains("couts"), all);
        assertEquals(2, seen.size(), all);
        assertTrue(seen.stream().allMatch(s -> s.startsWith("config.yml : ")), all);
    }

    /** Un config.yml de « La Brume » modifié par l'admin (gardé tel quel) : sa section « couts » est ignorée sans bruit. */
    @Test
    void ancienConfigDeLaBrumeSansAvertissement() throws Exception {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.loadFromString("""
                prefix: "<gold>LEQG</gold> » "
                sauvegarde-auto-secondes: 60
                couts:
                  multiplicateur: 1.0
                  auto-joueurs-actifs: true
                  fenetre-jours: 7
                  table:
                    1: 0.45
                    5: 1.0
                discord: "https://discord.gg/exemple"
                """);
        assertEquals(List.of(), ConfigFiles.validateCore(cfg, w -> { }));
    }

    @Test
    void configLivreSansLaBrume() throws Exception {
        String text = new String(ConfigFilesTest.class.getClassLoader().getResourceAsStream("config.yml").readAllBytes(),
                StandardCharsets.UTF_8);
        assertFalse(text.contains("couts") || text.contains("Brume") || text.contains("offrande") || text.contains("Cœur"),
                text);
        assertTrue(text.contains("survie.yml"), "config.yml présente les fichiers des modules");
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
    void redemarrageProgrammeMauvaisesValeurs() throws Exception {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.loadFromString("""
                redemarrage:
                  fin: bientot
                  annonces: [10m, plus tard, 30s]
                  son: oui
                  textes:
                    annonce: 12
                    barre: "ok"
                """);
        List<String> warns = ConfigFiles.validateCore(cfg, w -> { });
        assertEquals(4, warns.size(), warns.toString());
        assertTrue(warns.get(0).contains("« redemarrage.fin » = « bientot »") && warns.get(0).contains("« arret » utilisé"),
                warns.get(0));
        assertTrue(warns.get(1).contains("« plus tard » n'est pas une durée"), warns.get(1));
        assertTrue(warns.get(2).contains("« redemarrage.son » doit être true ou false"), warns.get(2));
        assertTrue(warns.get(3).contains("« redemarrage.textes.annonce » doit être un texte"), warns.get(3));
        cfg.loadFromString("redemarrage: 3\n");
        assertEquals(1, ConfigFiles.validateCore(cfg, w -> { }).size());
        cfg.loadFromString("redemarrage:\n  annonces: 10m\n");
        assertTrue(ConfigFiles.validateCore(cfg, w -> { }).getFirst().contains("doit être une liste"));
        cfg.loadFromString("redemarrage:\n  fin: redemarrage\n");
        assertTrue(ConfigFiles.validateCore(cfg, w -> { }).isEmpty());
    }

    @Test
    void encodageDetecte() {
        assertEquals("titre: « Été »", ConfigFiles.decode("titre: « Été »".getBytes(StandardCharsets.UTF_8)));
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a', ':', ' ', '1'};
        assertEquals("a: 1", ConfigFiles.decode(bom));
        // « é » enregistré par un éditeur Windows en ANSI (Windows-1252) : pas de l'UTF-8
        assertEquals(null, ConfigFiles.decode("nom: Élodie".getBytes(java.nio.charset.Charset.forName("windows-1252"))));
    }

    private static YamlConfiguration embeddedConfig() throws Exception {
        try (InputStream in = ConfigFilesTest.class.getClassLoader().getResourceAsStream("config.yml")) {
            YamlConfiguration y = new YamlConfiguration();
            y.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return y;
        }
    }
}
