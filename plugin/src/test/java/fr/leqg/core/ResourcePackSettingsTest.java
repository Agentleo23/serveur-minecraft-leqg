package fr.leqg.core;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** config.yml, section pack-de-ressources : le pack du talkie-walkie en 3D. */
class ResourcePackSettingsTest {

    private static YamlConfiguration shipped() throws Exception {
        try (InputStream in = ResourcePackSettingsTest.class.getClassLoader().getResourceAsStream("config.yml")) {
            assertNotNull(in);
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private static ResourcePackSettings read(String yaml, List<String> warnings) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(yaml);
        return ResourcePackSettings.load(y, warnings::add);
    }

    @Test
    void fichierLivre_lesValeursDuCode() throws Exception {
        List<String> warnings = new ArrayList<>();
        ResourcePackSettings s = ResourcePackSettings.load(shipped(), warnings::add);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertTrue(s.usable());
        assertFalse(s.required(), "facultatif par défaut");
        // config.yml et le code donnent le même pack (scripts/tests/test_ressources.py vérifie qu'il est publié)
        assertEquals(ResourcePackSettings.DEFAULT_URL, s.url());
        assertEquals(ResourcePackSettings.DEFAULT_SHA1, s.sha1());
        assertEquals(ResourcePackSettings.DEFAULT_PROMPT, s.prompt());
        assertEquals(ResourcePackSettings.defaults(), s);
        assertTrue(s.prompt().contains("Le pack LEQG ajoute le vrai talkie-walkie en 3D."));
        // l'adresse ne désigne qu'un seul contenu : le nom du fichier porte le début de l'empreinte
        assertTrue(s.url().startsWith("https://github.com/Agentleo23/serveur-minecraft-leqg/raw/HEAD/dist/ressources/"));
        assertTrue(s.url().endsWith("/leqg-ressources-" + s.sha1().substring(0, 12) + ".zip"), s.url());
        // validation de config.yml (console et /leqg diag config) : rien à redire
        assertTrue(ConfigFiles.validateCore(shipped(), w -> {
        }).isEmpty());
    }

    @Test
    void identifiantFixe() {
        assertEquals(UUID.nameUUIDFromBytes("leqg:pack-de-ressources".getBytes(StandardCharsets.UTF_8)),
                ResourcePackSettings.PACK_ID);
        assertEquals(3, ResourcePackSettings.PACK_ID.version(), "UUID déterministe (version 3) : le même partout");
    }

    @Test
    void adresseOuEmpreinteFausse_packNonPropose() throws Exception {
        List<String> warnings = new ArrayList<>();
        ResourcePackSettings s = read("""
                pack-de-ressources:
                  url: "ftp://exemple.fr/pack.zip"
                """, warnings);
        assertFalse(s.usable());
        assertNotNull(s.problem());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).startsWith("config.yml : « pack-de-ressources.url »"), warnings.get(0));

        warnings.clear();
        s = read("""
                pack-de-ressources:
                  sha1: "pas-une-empreinte"
                """, warnings);
        assertFalse(s.usable());
        assertTrue(s.problem().contains("40 caractères"), s.problem());
        assertEquals(1, warnings.size());

        // désactivé : pas d'avertissement pour une adresse fausse (le pack n'est de toute façon pas proposé)
        warnings.clear();
        s = read("""
                pack-de-ressources:
                  actif: false
                  url: "n'importe quoi"
                """, warnings);
        assertFalse(s.usable());
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    void autrePackBienEcrit_accepte() throws Exception {
        List<String> warnings = new ArrayList<>();
        ResourcePackSettings s = read("""
                pack-de-ressources:
                  url: " http://192.168.1.10:8080/mon-pack.zip "
                  sha1: "ABCDEF0123456789ABCDEF0123456789ABCDEF01"
                  obligatoire: true
                  message: "<green>Mon pack"
                """, warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertTrue(s.usable());
        assertTrue(s.required());
        assertEquals("http://192.168.1.10:8080/mon-pack.zip", s.url());
        assertEquals("abcdef0123456789abcdef0123456789abcdef01", s.sha1(), "empreinte en minuscules");
        assertEquals("<green>Mon pack", s.prompt());
        assertNull(s.problem());
    }

    @Test
    void mauvaisTypes_valeursParDefautEtAvertissements() throws Exception {
        List<String> warnings = new ArrayList<>();
        ResourcePackSettings s = read("""
                pack-de-ressources:
                  actif: "oui"
                  obligatoire: 1
                  message: 42
                """, warnings);
        assertTrue(s.enabled());
        assertFalse(s.required());
        assertEquals(ResourcePackSettings.DEFAULT_PROMPT, s.prompt());
        assertEquals(3, warnings.size(), warnings.toString());
        assertTrue(ResourcePackSettings.defaults().usable());
    }
}
