package fr.leqg.progression;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextAndRewardTest {

    @Test
    void percentNeverShows100UntilComplete() {
        assertEquals(0, TextUtil.percent(0));
        assertEquals(0, TextUtil.percent(-1));
        assertEquals(45, TextUtil.percent(0.459));
        assertEquals(99, TextUtil.percent(0.9999));
        assertEquals(100, TextUtil.percent(1));
        assertEquals(0, TextUtil.percent(Double.NaN));
    }

    @Test
    void barHasFixedWidth() {
        assertEquals("<dark_gray>▯▯▯▯</dark_gray>", TextUtil.bar(0, 4, "green"));
        assertEquals("<green>▮▮</green><dark_gray>▯▯</dark_gray>", TextUtil.bar(0.5, 4, "green"));
        assertEquals("<green>▮▮▮</green><dark_gray>▯</dark_gray>", TextUtil.bar(0.99, 4, "green"), "jamais plein avant 100 %");
        assertEquals("<#f5c542>▮▮▮▮</#f5c542>", TextUtil.bar(1, 4, "#f5c542"));
    }

    @Test
    void plural() {
        assertEquals("Lueur", TextUtil.plural(0, "Lueur", "Lueurs"));
        assertEquals("Lueur", TextUtil.plural(1, "Lueur", "Lueurs"));
        assertEquals("Lueurs", TextUtil.plural(6, "Lueur", "Lueurs"));
    }

    @Test
    void countAgreesTheNoun() {
        assertEquals("0 bloc remodelé", TextUtil.count(0, "bloc remodelé", "blocs remodelés"));
        assertEquals("1 chunk libéré", TextUtil.count(1, "chunk libéré", "chunks libérés"));
        assertEquals("9 chunks libérés", TextUtil.count(9, "chunk libéré", "chunks libérés"));
        assertEquals("1 héros gravé", TextUtil.count(1, "héros gravé", "héros gravés"));
        assertEquals("2 héros gravés", TextUtil.count(2L, "héros gravé", "héros gravés"));
    }

    /** « leqg requete info » et « leqg diag » : relances faites et restantes, sans « (s) » ni ambiguïté. */
    @Test
    void rerollsAreLabelledClearly() {
        assertEquals("relances faites : 0 (2 restantes)", TextUtil.rerolls(0, 2));
        assertEquals("relances faites : 1 (1 restante)", TextUtil.rerolls(1, 2));
        assertEquals("relances faites : 2 (aucune restante)", TextUtil.rerolls(2, 2));
        assertEquals("relances faites : 0 (aucune restante)", TextUtil.rerolls(0, 0), "relances-par-offrande: 0");
        assertEquals("relances faites : 3 (aucune restante)", TextUtil.rerolls(3, 2), "réglage baissé depuis");
        assertEquals("relances faites : 0 (5 restantes)", TextUtil.rerolls(-1, 5));
    }

    @Test
    void wrapNames() {
        List<String> lines = TextUtil.wrapNames(List.of("Alice", "Bob", "Charlotte", "Dé"), " · ", 12);
        assertEquals(List.of("Alice · Bob", "Charlotte", "Dé"), lines);
        assertTrue(TextUtil.wrapNames(List.of(), " · ", 10).isEmpty());
    }

    @Test
    void lineSlotsAreDistinctAndInsideTheMenu() {
        for (int n = 0; n <= 16; n++) {
            int[] slots = TextUtil.lineSlots(n);
            assertEquals(Math.min(n, 14), slots.length, "n=" + n);
            Set<Integer> seen = new HashSet<>();
            for (int s : slots) {
                assertTrue(seen.add(s));
                assertTrue(s >= 18 && s <= 35, "rangées 3 et 4 du menu");
                assertTrue(s % 9 != 0 && s % 9 != 8, "pas sur les bords");
            }
        }
    }

    @Test
    void rewardSpecParsing() {
        RewardSpec bread = RewardSpec.parse("BREAD 8");
        assertEquals("BREAD", bread.material());
        assertEquals(8, bread.amount());
        assertNull(bread.potion());
        assertNull(bread.displayName());

        RewardSpec potion = RewardSpec.parse(" potion/Fire_Resistance 2 ");
        assertEquals("POTION", potion.material());
        assertEquals("fire_resistance", potion.potion());
        assertEquals(2, potion.amount());

        RewardSpec named = RewardSpec.parse("minecraft:golden_helmet|Casque de l'Éveillé");
        assertEquals("GOLDEN_HELMET", named.material());
        assertEquals(1, named.amount());
        assertEquals("Casque de l'Éveillé", named.displayName());

        assertThrows(IllegalArgumentException.class, () -> RewardSpec.parse(""));
        assertThrows(IllegalArgumentException.class, () -> RewardSpec.parse("BREAD huit"));
        assertThrows(IllegalArgumentException.class, () -> RewardSpec.parse("BREAD 0"));
        assertThrows(IllegalArgumentException.class, () -> RewardSpec.parse("BREAD 65"));
        assertThrows(IllegalArgumentException.class, () -> RewardSpec.parse("BREAD 2 3"));
        assertThrows(IllegalArgumentException.class, () -> RewardSpec.parse("POTION/ 1"));
        assertThrows(IllegalArgumentException.class, () -> RewardSpec.parse("pain-de-mie 1"));
    }
}
