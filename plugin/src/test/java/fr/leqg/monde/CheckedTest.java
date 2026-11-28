package fr.leqg.monde;

import fr.leqg.monde.util.Checked;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mauvaises valeurs des fichiers du module : même valeur qu'avant, mais un avertissement nomme le fichier et la clé. */
class CheckedTest {

    private final List<String> warnings = new ArrayList<>();
    private final Checked c = new Checked("pnj.yml", warnings::add);

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    @Test
    void validValuesAreReadSilently() {
        Map<String, Object> m = map("delai", 35, "distance", 6.5, "texte", "12", "ok", true, "oui", "oui", "pct", "50%");
        assertEquals(35, c.integer(m, "reglages.delai", 30, 5, 1200));
        assertEquals(12, c.integer(m, "reglages.texte", 30, 5, 1200));
        assertEquals(6.5, c.number(m, "reglages.distance", 6, 1, 64));
        assertEquals(0.5, c.number(m, "reglages.pct", 0.1, 0, 1));
        assertTrue(c.bool(m, "reglages.ok", false));
        assertTrue(c.bool(m, "reglages.oui", false));
        // absente : valeur par défaut, sans avertissement
        assertEquals(30, c.integer(m, "reglages.absente", 30, 5, 1200));
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    void outOfRangeIsClampedAndNamed() {
        assertEquals(5, c.integer(map("delai-repliques", 2), "reglages.delai-repliques", 30, 5, 1200));
        assertEquals("pnj.yml : reglages.delai-repliques = 2 hors limites (minimum 5) : 5 utilisé", warnings.get(0));
        assertEquals(1.0, c.number(map("chance", 1.5), "apparition.chance", 0.25, 0, 1));
        assertTrue(warnings.get(1).contains("apparition.chance = 1.5 hors limites (maximum 1) : 1 utilisé"), warnings.get(1));
        assertEquals(1200, c.integer(map("d", 99_999_999_999L), "reglages.d", 30, 5, 1200));
        assertEquals(3, warnings.size());
    }

    @Test
    void wrongTypesGiveTheDefaultAndAreNamed() {
        assertEquals(30, c.integer(map("delai-repliques", "vite"), "reglages.delai-repliques", 30, 5, 1200));
        assertEquals("pnj.yml : reglages.delai-repliques = « vite » n'est pas un nombre entier : valeur par défaut 30 utilisée",
                warnings.get(0));
        assertEquals(6.0, c.number(map("distance-regard", "loin"), "reglages.distance-regard", 6, 1, 64));
        assertTrue(warnings.get(1).contains("« loin » n'est pas un nombre : valeur par défaut 6 utilisée"), warnings.get(1));
        assertTrue(c.bool(map("regarder-joueurs", "peut-être"), "reglages.regarder-joueurs", true));
        assertTrue(warnings.get(2).contains("n'est ni true ni false"), warnings.get(2));
        assertEquals(2, c.integer(map("stock", 2.5), "offres.selle.stock", 4, 1, 100));
        assertTrue(warnings.get(3).contains("offres.selle.stock = 2.5 n'est pas un nombre entier : 2 utilisé"), warnings.get(3));
        for (String w : warnings) {
            assertTrue(w.startsWith("pnj.yml : "), w);
            assertFalse(w.contains("null"), w);
        }
    }
}
