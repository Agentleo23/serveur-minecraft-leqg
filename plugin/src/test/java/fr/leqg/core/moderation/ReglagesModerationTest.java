package fr.leqg.core.moderation;

import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** moderation.yml : le fichier livré, ses valeurs par défaut dans le code, et la lecture tolérante. */
class ReglagesModerationTest {

    private static YamlConfiguration livre() throws Exception {
        try (InputStream in = ReglagesModerationTest.class.getClassLoader().getResourceAsStream("moderation.yml")) {
            assertNotNull(in, "moderation.yml doit être dans les ressources du plugin");
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void fichierLivreSansAvertissementEtIdentiqueAuxValeursDuCode() throws Exception {
        List<String> w = new ArrayList<>();
        ReglagesModeration r = ReglagesModeration.lire(livre(), w::add);
        assertEquals(List.of(), w);
        assertEquals(ReglagesModeration.defauts(), r, "les valeurs de secours du code doivent être celles de moderation.yml");
        assertEquals(10, r.compteARebours());
        assertFalse(r.seuilsActifs(), "seuils automatiques désactivés par défaut");
        assertTrue(r.annonceBan() && r.annonceExpulsion() && !r.annonceAvertissement());
        assertEquals(List.of(3600L, 86_400L, 259_200L, 604_800L, 0L), r.dureesBan());
        for (String cle : Ecran.ECRANS) {
            assertFalse(r.ecran(cle).isEmpty(), cle);
        }
    }

    @Test
    void fichierVideDonneLesValeursParDefaut() {
        List<String> w = new ArrayList<>();
        assertEquals(ReglagesModeration.defauts(), ReglagesModeration.lire(new MemoryConfiguration(), w::add));
        assertEquals(List.of(), w);
    }

    @Test
    void valeursFaussesSignaleesEnFrancais() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                maintenance:
                  compte-a-rebours: 9999
                  autorises: Bob
                  version-rouge: peut-etre
                sanctions:
                  durees-ban: [1h, toto, definitif]
                  seuils:
                    actif: true
                    expulsion: 6
                    ban: 3
                    duree-ban: longtemps
                ecrans:
                  expulsion: 12
                  ban-definitif: []
                """);
        List<String> w = new ArrayList<>();
        ReglagesModeration r = ReglagesModeration.lire(y, w::add);
        String tout = String.join("\n", w);
        assertEquals(300, r.compteARebours());
        assertTrue(tout.contains("moderation.yml : maintenance.compte-a-rebours = 9999 hors limites (0 à 300) : 300 utilisé"), tout);
        assertTrue(tout.contains("maintenance.autorises doit être une liste"), tout);
        assertTrue(tout.contains("maintenance.version-rouge doit valoir true ou false"), tout);
        assertTrue(tout.contains("« toto » n'est pas une durée"), tout);
        assertEquals(List.of(3600L, 0L), r.dureesBan());
        assertTrue(tout.contains("sanctions.seuils.duree-ban = « longtemps » n'est pas une durée"), tout);
        assertTrue(tout.contains("l'expulsion (6) devrait venir avant le ban (3)"), tout);
        assertTrue(tout.contains("ecrans.expulsion doit être une liste de lignes"), tout);
        assertTrue(tout.contains("ecrans.ban-definitif est vide"), tout);
        assertEquals(Ecran.DEFAUTS.get("expulsion"), r.ecran("expulsion"));
        assertFalse(tout.contains("(s)"), tout);
    }
}
