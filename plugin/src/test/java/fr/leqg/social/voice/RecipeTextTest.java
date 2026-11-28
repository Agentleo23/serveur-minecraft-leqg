package fr.leqg.social.voice;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La recette du talkie-walkie en français (/radio, leqg diag, leqg voix info), et où la fabriquer. */
class RecipeTextTest {

    private static final Map<Character, String> OLD = Map.of('P', "LIGHTNING_ROD", 'F', "IRON_INGOT", 'R', "REDSTONE",
            'C', "COPPER_INGOT");

    @Test
    void recetteParDefaut_unBatonAuDessusDUnePlanche() {
        assertEquals("un bâton au-dessus d'une planche de n'importe quel bois",
                RecipeText.describe(VoiceConfig.DEFAULT_SHAPE, VoiceConfig.DEFAULT_INGREDIENTS));
        assertTrue(RecipeText.fitsInventory(VoiceConfig.DEFAULT_SHAPE), "2 cases : aussi dans l'inventaire");
        // la même, entourée de cases vides : Minecraft la compare sans elles
        assertEquals("un bâton au-dessus d'une planche de n'importe quel bois",
                RecipeText.describe(List.of(" B ", " P ", "   "), VoiceConfig.DEFAULT_INGREDIENTS));
        assertTrue(RecipeText.fitsInventory(List.of(" B ", " P ", "   ")));
        assertEquals("une planche de n'importe quel bois au-dessus d'un bâton",
                RecipeText.describe(List.of("P", "B"), VoiceConfig.DEFAULT_INGREDIENTS));
    }

    @Test
    void ancienneRecette_listeDesIngredients_etablisseulement() {
        assertEquals("un paratonnerre, 4 lingots de fer, une poudre de redstone et un lingot de cuivre",
                RecipeText.describe(List.of(" P ", "FRF", "FCF"), OLD));
        assertFalse(RecipeText.fitsInventory(List.of(" P ", "FRF", "FCF")), "3 × 3 : établi seulement");
    }

    @Test
    void autresFormes() {
        Map<Character, String> ing = Map.of('A', "IRON_INGOT", 'B', "STICK", 'C', "#minecraft:planks");
        assertEquals("de haut en bas : un lingot de fer, un bâton et une planche de n'importe quel bois",
                RecipeText.describe(List.of("A", "B", "C"), ing));
        assertFalse(RecipeText.fitsInventory(List.of("A", "B", "C")), "3 de haut");
        assertEquals("un bâton à côté d'une planche de n'importe quel bois", RecipeText.describe(List.of("BC"), ing));
        assertTrue(RecipeText.fitsInventory(List.of("BC")));
        assertEquals("côte à côte : un lingot de fer, un bâton et un lingot de fer", RecipeText.describe(List.of("ABA"), ing));
        assertEquals("un bâton", RecipeText.describe(List.of("B"), ing));
        assertEquals("2 bâtons et 2 planches de n'importe quel bois", RecipeText.describe(List.of("BC", "CB"), ing));
        assertTrue(RecipeText.fitsInventory(List.of("BC", "CB")));
        // une case vide au milieu d'une colonne : la liste, pas « au-dessus »
        assertEquals("2 bâtons", RecipeText.describe(List.of("B", " ", "B"), ing));
        assertEquals("", RecipeText.describe(List.of("   "), ing));
        assertFalse(RecipeText.fitsInventory(List.of("   ")));
    }

    @Test
    void nomsInconnus_montresTelsQuels() {
        Map<Character, String> ing = Map.of('G', "GOLD_BLOCK", 'P', "#minecraft:planks", 'W', "#mon_pack:bois");
        assertEquals("1 × GOLD_BLOCK au-dessus d'une planche de n'importe quel bois", RecipeText.describe(List.of("G", "P"), ing));
        assertEquals("une planche de n'importe quel bois au-dessus de 1 × GOLD_BLOCK", RecipeText.describe(List.of("P", "G"), ing));
        assertEquals("2 × GOLD_BLOCK et un objet du tag #mon_pack:bois", RecipeText.describe(List.of("GW", "G "), ing));
        assertEquals("2 objets du tag #mon_pack:bois", RecipeText.name("#mon_pack:bois").count(2));
    }

    @Test
    void nomsFrancais_accordsEtElisions() {
        assertEquals("un bâton", RecipeText.name("STICK").one());
        assertEquals("3 bâtons", RecipeText.name("STICK").count(3));
        assertEquals("une planche de sapin", RecipeText.name("SPRUCE_PLANKS").one());
        assertEquals("une planche d'acajou", RecipeText.name("JUNGLE_PLANKS").one());
        assertEquals("2 planches biscornues", RecipeText.name("WARPED_PLANKS").count(2));
        assertEquals("2 planches carmin", RecipeText.name("CRIMSON_PLANKS").count(2));
        assertEquals("une émeraude", RecipeText.name("EMERALD").one());
        assertEquals("d'un bâton", RecipeText.de("un bâton"));
        assertEquals("d'une planche", RecipeText.de("une planche"));
        assertEquals("de 1 × X", RecipeText.de("1 × X"));
        assertEquals("a", RecipeText.join(List.of("a")));
        assertEquals("a et b", RecipeText.join(List.of("a", "b")));
        assertEquals("a, b et c", RecipeText.join(List.of("a", "b", "c")));
        assertEquals("", RecipeText.join(List.of()));
        for (var e : RecipeText.NAMES.entrySet()) {
            RecipeText.Name n = e.getValue();
            assertFalse(n.symbolic(), e.getKey());
            assertFalse(n.singular().isBlank() || n.plural().isBlank(), e.getKey());
            assertFalse(n.singular().contains("(s)") || n.plural().contains("(s)"), e.getKey());
            assertTrue(e.getKey().equals(VoiceConfig.normalizeIngredient(e.getKey())),
                    "clé écrite comme voix.yml la normalise : " + e.getKey());
        }
    }

    @Test
    void formeTaillee() {
        assertEquals(List.of("P"), RecipeText.trim(List.of(" P ")));
        assertEquals(List.of("B", "P"), RecipeText.trim(List.of("   ", " B ", " P ")));
        assertEquals(List.of("P ", " B"), RecipeText.trim(List.of("P  ", " B ", "   ")));
        assertEquals(List.of(), RecipeText.trim(List.of("   ", "  ")));
        assertEquals(List.of(), RecipeText.trim(List.of()));
    }
}
