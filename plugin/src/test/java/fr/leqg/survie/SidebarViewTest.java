package fr.leqg.survie;

import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lignes du tableau latéral et numéro du jour. */
class SidebarViewTest {

    private static final SidebarView.Snapshot AU_SPAWN =
            new SidebarView.Snapshot(123, 64, -456, Directions.index(-135), "minecraft:birch_forest", 12, 3);

    @Test
    void numeroDuJour() {
        assertEquals(1, SidebarView.dayNumber(0));
        assertEquals(1, SidebarView.dayNumber(23_999));
        assertEquals(2, SidebarView.dayNumber(24_000));
        assertEquals(12, SidebarView.dayNumber(11 * 24_000L + 6000));
        assertEquals(1, SidebarView.dayNumber(-5)); // jamais un jour 0 ou négatif
        assertEquals(416_667, SidebarView.dayNumber(10_000_000_000L));
    }

    /** Texte brut d'une ligne (sans couleurs). */
    private static String plain(Component c) {
        return Msg.plain(c);
    }

    @Test
    void lignesParDefaut() {
        List<Component> lines = SidebarView.lines(SurvieSettings.DEF_LINES, AU_SPAWN);
        assertEquals(SurvieSettings.DEF_LINES.size(), lines.size());
        List<String> text = new ArrayList<>();
        for (Component c : lines) {
            text.add(plain(c));
        }
        assertEquals(" ", text.get(0)); // une ligne vide reste visible (un espace)
        assertEquals("X 123  Y 64  Z -456", text.get(1));
        assertEquals("Direction : Nord-est (NE)", text.get(2));
        assertTrue(text.get(3).startsWith("Biome : "), text.get(3));
        assertEquals("☀ Jour 12", text.get(5));
        assertEquals("● 3 joueurs en ligne", text.get(6));
        assertEquals("/hud pour masquer", text.get(8));
        for (String t : text) {
            assertFalse(t.contains("<") || t.contains(">") || t.contains("(s)") || t.contains("§"), t);
        }
    }

    @Test
    void leBiomeEstTraduisibleParLeJeu() {
        Component biomeLine = SidebarView.lines(List.of("<gray>Biome :</gray> <white><biome></white>"), AU_SPAWN).getFirst();
        TranslatableComponent t = findTranslatable(biomeLine);
        assertEquals("biome.minecraft.birch_forest", t.key());
        assertEquals("Birch Forest", t.fallback());
        Component terralith = SidebarView.lines(List.of("<biome>"),
                new SidebarView.Snapshot(0, 70, 0, 0, "terralith:moonlight_grove", 1, 1)).getFirst();
        assertEquals("Moonlight Grove", findTranslatable(terralith).fallback());
    }

    private static TranslatableComponent findTranslatable(Component c) {
        if (c instanceof TranslatableComponent t) {
            return t;
        }
        for (Component child : c.children()) {
            TranslatableComponent t = findTranslatable(child);
            if (t != null) {
                return t;
            }
        }
        return null;
    }

    @Test
    void unSeulJoueurAuSingulier() {
        SidebarView.Snapshot seul = new SidebarView.Snapshot(0, 70, 0, 0, "minecraft:plains", 1, 1);
        assertEquals("● 1 joueur en ligne", plain(SidebarView.lines(SurvieSettings.DEF_LINES, seul).get(6)));
        assertEquals("1 / 1", plain(SidebarView.lines(List.of("<en-ligne> / <jour>"), seul).getFirst()));
    }

    @Test
    void pasPlusDeQuinzeLignes() {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            many.add("ligne " + i);
        }
        assertEquals(SurvieSettings.MAX_LINES, SidebarView.lines(many, AU_SPAWN).size());
        assertEquals(0, SidebarView.lines(List.of(), AU_SPAWN).size());
    }

    @Test
    void lesBalisesNeSontPasInterpreteesCommeDuMiniMessage() {
        // un biome au nom bizarre (pack de données) : jamais interprété comme des balises
        SidebarView.Snapshot odd = new SidebarView.Snapshot(1, 2, 3, 0, "pack:<red>rouge", 1, 1);
        Component c = SidebarView.lines(List.of("<biome>"), odd).getFirst();
        assertEquals("biome.pack.<red>rouge", findTranslatable(c).key());
    }

    @Test
    void lInstantaneSertAEviterLesEnvoisInutiles() {
        SidebarView.Snapshot same = new SidebarView.Snapshot(123, 64, -456, Directions.index(-135), "minecraft:birch_forest", 12, 3);
        assertEquals(AU_SPAWN, same);
        assertNotEquals(AU_SPAWN, new SidebarView.Snapshot(124, 64, -456, Directions.index(-135), "minecraft:birch_forest", 12, 3));
        // tourner un peu la tête sans changer de secteur : rien à renvoyer
        assertEquals(Directions.index(-135), Directions.index(-140));
    }
}
