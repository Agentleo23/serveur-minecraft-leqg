package fr.leqg.discord;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** discord.yml : le fichier livré (désactivé, rien de secret) et la lecture tolérante. */
class ReglagesDiscordTest {

    @Test
    void fichierLivre() throws Exception {
        YamlConfiguration y;
        String texte;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("discord.yml")) {
            assertNotNull(in, "discord.yml doit être dans les ressources du plugin");
            texte = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        y = YamlConfiguration.loadConfiguration(new java.io.StringReader(texte));
        List<String> w = new ArrayList<>();
        ReglagesDiscord r = ReglagesDiscord.lire(y, w::add);
        assertTrue(w.isEmpty(), w.toString());
        assertEquals(ReglagesDiscord.defauts(), r, "désactivé par défaut, port 0, aucune adresse, pas de carte");
        assertFalse(texte.contains("secret:"), "le secret n'est jamais dans discord.yml");
    }

    @Test
    void lectureTolerante() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("actif", "oui");
        y.set("api.port", 70000);
        y.set("api.adresses-autorisees", List.of("203.0.113.10", "vps.exemple.fr", "::ffff:198.51.100.7", "2001:db8::1"));
        y.set("carte.lien", "ftp://x");
        List<String> w = new ArrayList<>();
        ReglagesDiscord r = ReglagesDiscord.lire(y, w::add);
        assertFalse(r.actif());
        assertEquals(0, r.port());
        assertEquals(Set.of("203.0.113.10", "198.51.100.7", "2001:db8:0:0:0:0:0:1"), r.adresses());
        assertEquals("", r.carteLien());
        String tout = String.join("\n", w);
        assertTrue(tout.contains("discord.yml : actif doit valoir true ou false (« oui ») : false utilisé"), tout);
        assertTrue(tout.contains("discord.yml : api.port = 70000 hors limites"), tout);
        assertTrue(tout.contains("« vps.exemple.fr » n'est pas une adresse IP"), tout);
        assertTrue(tout.contains("carte.lien doit commencer par http://"), tout);
    }

    @Test
    void valeursCorrectes() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("actif", true);
        y.set("api.port", 26310);
        y.set("api.adresses-autorisees", "203.0.113.10");
        y.set("carte.lien", "http://203.0.113.20:8123");
        List<String> w = new ArrayList<>();
        ReglagesDiscord r = ReglagesDiscord.lire(y, w::add);
        assertTrue(w.isEmpty(), w.toString());
        assertEquals(new ReglagesDiscord(true, 26310, Set.of("203.0.113.10"), "http://203.0.113.20:8123"), r);
        assertEquals("203.0.113.10", r.adressesTexte());
    }

    @Test
    void normaliserSansJamaisResoudreUnNom() {
        assertEquals("127.0.0.1", ReglagesDiscord.normaliser("127.0.0.1"));
        assertNull(ReglagesDiscord.normaliser("localhost"));
        assertNull(ReglagesDiscord.normaliser("1.2.3"));
        assertNull(ReglagesDiscord.normaliser("999.1.1.1"));
        assertNull(ReglagesDiscord.normaliser(""));
    }

    @Test
    void reglagesDeLaLiaisonEtDesStats() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("liaison.duree-code", "15m");
        y.set("stats.compter-insultes", true);
        y.set("stats.instantanes-jours", 90);
        List<String> w = new ArrayList<>();
        ReglagesDiscord r = ReglagesDiscord.lire(y, w::add);
        assertTrue(w.isEmpty(), w.toString());
        assertEquals(15 * 60_000L, r.dureeCodeMs());
        assertTrue(r.compterInsultes());
        assertEquals(90, r.instantanesJours());
        y.set("liaison.duree-code", "3h");
        y.set("stats.compter-insultes", "oui");
        y.set("stats.instantanes-jours", 2);
        r = ReglagesDiscord.lire(y, w::add);
        assertEquals(3, w.size(), w.toString());
        assertEquals(ReglagesDiscord.DUREE_CODE_DEFAUT, r.dureeCodeMs());
        assertFalse(r.compterInsultes());
        assertEquals(60, r.instantanesJours());
    }
}
