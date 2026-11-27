package fr.leqg.monde;

import fr.leqg.monde.util.Amounts;
import fr.leqg.monde.util.BiomeWorlds;
import fr.leqg.monde.util.ChapterLines;
import fr.leqg.monde.util.Compass;
import fr.leqg.monde.util.DayPhase;
import fr.leqg.monde.util.ItemDef;
import fr.leqg.monde.util.PlacedBlocks;
import fr.leqg.monde.util.Weighted;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Utilitaires purs du module monde. */
class UtilTest {

    // ── Tirage pondéré ──

    @Test
    void weightedPickRespectsWeights() {
        Random rnd = new Random(42);
        Map<String, Integer> counts = new HashMap<>();
        List<String> items = List.of("rare", "commun", "jamais");
        Map<String, Double> w = Map.of("rare", 1.0, "commun", 9.0, "jamais", 0.0);
        for (int i = 0; i < 10_000; i++) {
            counts.merge(Weighted.pick(items, w::get, rnd), 1, Integer::sum);
        }
        assertFalse(counts.containsKey("jamais"), "un poids nul n'est jamais tiré");
        double ratio = counts.get("commun") / (double) counts.get("rare");
        assertTrue(ratio > 7 && ratio < 11.5, "ratio attendu ≈ 9, obtenu " + ratio);
    }

    @Test
    void weightedPickEmptyOrZeroGivesNull() {
        assertNull(Weighted.pick(List.<String>of(), s -> 1.0, new Random(1)));
        assertNull(Weighted.pick(List.of("a", "b"), s -> 0.0, new Random(1)));
        assertNull(Weighted.pick(List.of("a"), s -> Double.NaN, new Random(1)));
    }

    @Test
    void weightedPickDistinctHasNoDuplicates() {
        List<Integer> items = List.of(1, 2, 3, 4, 5, 6);
        for (int seed = 0; seed < 50; seed++) {
            List<Integer> out = Weighted.pickDistinct(items, i -> i, 4, new Random(seed));
            assertEquals(4, out.size());
            assertEquals(4, out.stream().distinct().count());
        }
        assertEquals(6, Weighted.pickDistinct(items, i -> 1.0, 99, new Random(3)).size(), "jamais plus que la liste");
    }

    // ── Jour / nuit ──

    @Test
    void dayPhaseBoundaries() {
        assertEquals(DayPhase.DAY, DayPhase.of(0));
        assertEquals(DayPhase.DAY, DayPhase.of(11999));
        assertEquals(DayPhase.DUSK, DayPhase.of(12000));
        assertEquals(DayPhase.NIGHT, DayPhase.of(13000));
        assertEquals(DayPhase.NIGHT, DayPhase.of(22999));
        assertEquals(DayPhase.DAWN, DayPhase.of(23000));
        assertEquals(DayPhase.DAY, DayPhase.of(24000 + 500), "le temps absolu est ramené à la journée");
        assertEquals(DayPhase.DAWN, DayPhase.of(-500), "temps négatif géré");
    }

    @Test
    void dayTransitionsInOrder() {
        assertEquals(List.of(DayPhase.Transition.DUSK), DayPhase.transitions(DayPhase.DAY, DayPhase.DUSK));
        assertEquals(List.of(DayPhase.Transition.NIGHTFALL), DayPhase.transitions(DayPhase.DUSK, DayPhase.NIGHT));
        assertEquals(List.of(DayPhase.Transition.DAWN), DayPhase.transitions(DayPhase.NIGHT, DayPhase.DAWN));
        assertEquals(List.of(), DayPhase.transitions(DayPhase.DAWN, DayPhase.DAY));
        // saut direct du jour à la nuit (/time set night) : le marchand part, puis la nuit tombe
        assertEquals(List.of(DayPhase.Transition.DUSK, DayPhase.Transition.NIGHTFALL),
                DayPhase.transitions(DayPhase.DAY, DayPhase.NIGHT));
        // les joueurs dorment : de la nuit directement au jour = aube
        assertEquals(List.of(DayPhase.Transition.DAWN), DayPhase.transitions(DayPhase.NIGHT, DayPhase.DAY));
        assertEquals(List.of(), DayPhase.transitions(DayPhase.NIGHT, DayPhase.NIGHT));
    }

    @Test
    void trackerIgnoresFirstSample() {
        DayPhase.Tracker t = new DayPhase.Tracker();
        assertEquals(List.of(), t.update(15000), "pas d'événement au démarrage, même en pleine nuit");
        assertEquals(List.of(), t.update(16000));
        assertEquals(List.of(DayPhase.Transition.DAWN), t.update(100), "nuit sautée en dormant");
        assertEquals(List.of(DayPhase.Transition.DUSK), t.update(12100));
        assertEquals(List.of(DayPhase.Transition.NIGHTFALL), t.update(13100));
    }

    // ── Boussole ──

    @Test
    void compassDirections() {
        assertEquals("nord", Compass.direction(0, -100));
        assertEquals("sud", Compass.direction(0, 100));
        assertEquals("est", Compass.direction(100, 0));
        assertEquals("ouest", Compass.direction(-100, 0));
        assertEquals("nord-est", Compass.direction(100, -100));
        assertEquals("sud-ouest", Compass.direction(-80, 90));
        assertEquals("ici", Compass.direction(0, 0));
        assertEquals("vers le nord", Compass.towards(0, -10));
        assertEquals("vers l'est", Compass.towards(10, 0));
        assertEquals("vers l'ouest", Compass.towards(-10, 0));
        assertEquals("vers le sud-ouest", Compass.towards(-10, 10));
        assertEquals("tout près", Compass.towards(0, 0));
        assertEquals(350, Compass.roundedDistance(240, 250));
        assertEquals(40, Compass.roundedDistance(30, 30));
        assertEquals(10, Compass.roundedDistance(1, 1));
    }

    // ── Blocs posés ──

    @Test
    void placedBlocksPackRoundTrip() {
        int[][] cases = {{0, 0, 0}, {15, 319, 15}, {-1, -64, -1}, {37, 70, -105}, {-2000, 2000, 123456}};
        for (int[] c : cases) {
            int p = PlacedBlocks.pack(c[0], c[1], c[2]);
            assertEquals(Math.floorMod(c[0], 16), PlacedBlocks.unpackX(p));
            assertEquals(c[1], PlacedBlocks.unpackY(p));
            assertEquals(Math.floorMod(c[2], 16), PlacedBlocks.unpackZ(p));
        }
        assertFalse(PlacedBlocks.pack(1, 64, 2) == PlacedBlocks.pack(2, 64, 1), "x et z ne se confondent pas");
    }

    @Test
    void placedBlocksAddRemoveBounded() {
        int[] a = PlacedBlocks.add(null, 5, 3);
        a = PlacedBlocks.add(a, 6, 3);
        assertSame(a, PlacedBlocks.add(a, 6, 3), "pas de doublon");
        a = PlacedBlocks.add(a, 7, 3);
        a = PlacedBlocks.add(a, 8, 3);
        assertEquals(3, a.length, "borné");
        assertFalse(PlacedBlocks.contains(a, 5), "le plus ancien est oublié");
        assertTrue(PlacedBlocks.contains(a, 8));
        a = PlacedBlocks.remove(a, 7);
        assertEquals(2, a.length);
        assertFalse(PlacedBlocks.contains(a, 7));
        assertSame(a, PlacedBlocks.remove(a, 99));
        assertEquals(0, PlacedBlocks.remove(null, 1).length);
    }

    // ── Quantités ──

    @Test
    void amountsParse() {
        assertEquals(new Amounts.Parsed("BREAD", 8), Amounts.parse("BREAD x8"));
        assertEquals(new Amounts.Parsed("#logs|Bûches", 32), Amounts.parse("  #logs|Bûches X 32 "));
        assertEquals(new Amounts.Parsed("SADDLE", 1), Amounts.parse("SADDLE"));
        assertEquals(new Amounts.Parsed("EMERALD", 3), Amounts.parse("EMERALD ×3"));
        assertThrows(IllegalArgumentException.class, () -> Amounts.parse(" "));
        assertThrows(IllegalArgumentException.class, () -> Amounts.parse("BREAD x0"));
    }

    @Test
    void amountsScale() {
        assertEquals(10, Amounts.scale(10, 1.0, 1, 256));
        assertEquals(5, Amounts.scale(10, 0.45, 1, 256), "arrondi à l'entier le plus proche");
        assertEquals(1, Amounts.scale(1, 0.45, 1, 256), "jamais moins de 1");
        assertEquals(256, Amounts.scale(500, 1.3, 1, 256), "plafonné");
        assertEquals(10, Amounts.scale(10, Double.NaN, 1, 256), "multiplicateur invalide = 1");
    }

    @Test
    void itemDefParse() {
        ItemDef a = ItemDef.parse("golden_apple x2");
        assertEquals("GOLDEN_APPLE", a.material());
        assertEquals(2, a.amount());
        ItemDef b = ItemDef.parse(Map.of("objet", "enchanted_book", "enchantements", Map.of("Mending", 1)));
        assertEquals(Map.of("mending", 1), b.enchants());
        ItemDef c = ItemDef.parse(Map.of("objet", "POTION", "potion", "fire_resistance", "nom", "<gold>Test"));
        assertEquals("fire_resistance", c.potion());
        assertEquals("<gold>Test", c.name());
        assertThrows(IllegalArgumentException.class, () -> ItemDef.parse(Map.of("quantite", 2)));
    }

    // ── Répliques par chapitre ──

    @Test
    void chapterLinesPool() {
        Map<String, Object> node = Map.of(
                "commun", List.of("salut"),
                "1", List.of(List.of("a1", "a2")),
                "3", List.of("c"));
        ChapterLines l = ChapterLines.parse(node);
        assertEquals(List.of(List.of("salut")), l.pool(0).subList(0, 1));
        assertEquals(2, l.pool(1).size());
        assertEquals(List.of(List.of("a1", "a2")), l.chapterOnly(2), "chapitre 2 hérite du chapitre 1");
        assertEquals(List.of(List.of("c")), l.chapterOnly(5), "puis du chapitre 3");
        assertEquals(1, l.pool(0).size(), "avant le chapitre 1 : seulement les communes");
        assertEquals(3, l.size());
        ChapterLines simple = ChapterLines.parse(List.of("x", List.of("y", "z")));
        assertEquals(List.of(List.of("x"), List.of("y", "z")), simple.pool(3));
        assertTrue(ChapterLines.parse(null).isEmpty());
    }

    @Test
    void biomeDimensions() {
        assertEquals(BiomeWorlds.Dimension.NETHER, BiomeWorlds.dimensionOf("minecraft:soul_sand_valley"));
        assertEquals(BiomeWorlds.Dimension.END, BiomeWorlds.dimensionOf("the_end"));
        assertEquals(BiomeWorlds.Dimension.OVERWORLD, BiomeWorlds.dimensionOf("cherry_grove"));
    }
}
