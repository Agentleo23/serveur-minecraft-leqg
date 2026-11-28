package fr.leqg.social;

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

/** chat.yml abîmé (types, bornes) : valeur sûre ET avertissement qui nomme le fichier et la clé. */
class ChatSettingsWarningsTest {

    private static YamlConfiguration shipped() throws Exception {
        try (InputStream in = ChatSettingsWarningsTest.class.getResourceAsStream("/chat.yml")) {
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private static boolean warned(List<String> w, String key) {
        return w.stream().anyMatch(s -> s.startsWith("chat.yml : " + key + " "));
    }

    @Test
    void mauvaisTypesEtValeursHorsLimitesSontSignales() throws Exception {
        YamlConfiguration y = shipped();
        y.set("proximite.active", "peut-être");
        y.set("proximite.rayon", -48);
        y.set("proximite.rappel-personne-secondes", "x");
        y.set("ecoute.indicateur.periode-ticks", 1000);
        y.set("ecoute.indicateur.actif", 3);
        y.set("transparence.delai-ticks", -40);
        y.set("filtre.alerter-moderateurs", "beaucoup");
        y.set("filtre.mots-autorises", "pas une liste");
        y.set("commandes-privees.avec-cible", "msg");
        y.set("connexion.arrivee", List.of("une", "liste"));
        List<String> w = new ArrayList<>();
        ChatSettings s = ChatSettings.from(y, w::add);

        assertTrue(s.proximity().enabled(), "booléen illisible → valeur par défaut");
        assertEquals(ChatSettings.DEFAULT_RADIUS, s.proximity().radius(), "rayon négatif → 48 (comme avant)");
        assertEquals(20, s.proximity().nobodyHintSeconds());
        assertEquals(ChatSettings.DEFAULT_INDICATOR_TICKS, s.spy().indicatorTicks(), "hors 5–200 → 40 (comme avant)");
        assertTrue(s.spy().indicator());
        assertEquals(0, s.transparency().delayTicks(), "délai négatif → 0 (comme avant)");
        assertTrue(s.filter().alertModerators());
        assertEquals(List.of(), s.filter().allowed());
        assertTrue(s.commands().direct().containsAll(List.of("msg", "tell", "w")), "pas une liste → défaut");
        assertEquals("", s.join().join());

        for (String key : List.of("proximite.active", "proximite.rayon", "proximite.rappel-personne-secondes",
                "ecoute.indicateur.periode-ticks", "ecoute.indicateur.actif", "transparence.delai-ticks",
                "filtre.alerter-moderateurs", "filtre.mots-autorises", "commandes-privees.avec-cible", "connexion.arrivee")) {
            assertTrue(warned(w, key), "avertissement attendu pour " + key + " : " + w);
        }
        assertEquals(10, w.size(), w.toString());
    }

    @Test
    void fichierValideAucunAvertissementEtMemesValeurs() throws Exception {
        YamlConfiguration y = shipped();
        y.set("proximite.rayon", 32.5);
        y.set("proximite.rappel-personne-secondes", 0);
        y.set("transparence.delai-ticks", 400);
        y.set("ecoute.indicateur.periode-ticks", 5);
        y.set("filtre.actif", false);
        List<String> w = new ArrayList<>();
        ChatSettings s = ChatSettings.from(y, w::add);
        assertEquals(List.of(), w);
        assertEquals(32.5, s.proximity().radius());
        assertEquals(0, s.proximity().nobodyHintSeconds());
        assertEquals(400, s.transparency().delayTicks());
        assertEquals(5, s.spy().indicatorTicks());
        assertFalse(s.filter().enabled());
    }

    @Test
    void nombresEtBooleensEcritsEnTexteSontToleres() throws Exception {
        YamlConfiguration y = shipped();
        y.set("proximite.rayon", "64");
        y.set("proximite.active", "non");
        List<String> w = new ArrayList<>();
        ChatSettings s = ChatSettings.from(y, w::add);
        assertEquals(List.of(), w);
        assertEquals(64.0, s.proximity().radius());
        assertFalse(s.proximity().enabled());
    }
}
