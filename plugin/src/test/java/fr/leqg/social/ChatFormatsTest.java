package fr.leqg.social;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mise en forme : les modèles du chat.yml livré donnent le bon texte, sans jamais interpréter le texte des joueurs. */
class ChatFormatsTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private static ChatSettings defaults() {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(ChatFormatsTest.class.getResourceAsStream("/chat.yml")), StandardCharsets.UTF_8));
        return ChatSettings.from(yml, w -> { });
    }

    @Test
    void formatsParDefaut() {
        ChatSettings s = defaults();
        Component name = ChatFormats.playerName("Léo", Component.text("Léo"));
        Component msg = Component.text("salut");
        assertEquals("[Proche] Léo » salut", PLAIN.serialize(ChatFormats.proche(s, name, msg)));
        assertEquals("[Global] Léo » salut", PLAIN.serialize(ChatFormats.global(s, name, msg)));
        assertEquals("👂 [Écoute] (123 m) Léo » salut", PLAIN.serialize(ChatFormats.ecoute(s, name, msg, "123 m")));
        assertEquals("[Proche → 2] Léo » salut", PLAIN.serialize(ChatFormats.consoleProche(s, name, msg, 2, 0)));
        assertEquals("[Proche → 0 +1 écoute] Léo » salut", PLAIN.serialize(ChatFormats.consoleProche(s, name, msg, 0, 1)));
        assertEquals("[Global] Léo » salut", PLAIN.serialize(ChatFormats.consoleGlobal(s, name, msg)));
    }

    @Test
    void texteDesJoueursJamaisInterprete() {
        ChatSettings s = defaults();
        Component evil = Component.text("<red>rouge</red> <click:run_command:'/op moi'>clic</click>");
        Component line = ChatFormats.proche(s, ChatFormats.playerName("<bold>X", Component.text("<bold>X")), evil);
        String plain = PLAIN.serialize(line);
        assertTrue(plain.contains("<red>rouge</red>"), plain);
        assertTrue(plain.contains("<bold>X"), plain);
        assertFalse(containsRunCommand(line), "un clic piégé a été interprété");
    }

    @Test
    void infobulleDuRayonEtPseudoCliquable() {
        ChatSettings s = defaults();
        Component line = ChatFormats.proche(s, ChatFormats.playerName("Léo", Component.text("Léo")), Component.text("yo"));
        List<Component> all = flatten(line);
        Component tag = all.stream().filter(c -> c.hoverEvent() != null && PLAIN.serialize(c).equals("[Proche]"))
                .findFirst().orElse(null);
        assertNotNull(tag, "l'étiquette [Proche] doit avoir une infobulle");
        @SuppressWarnings("unchecked")
        Component hover = ((HoverEvent<Component>) tag.hoverEvent()).value();
        assertTrue(PLAIN.serialize(hover).contains("48 blocs"), PLAIN.serialize(hover));
        Component nameComp = all.stream().filter(c -> c.clickEvent() != null).findFirst().orElse(null);
        assertNotNull(nameComp);
        assertEquals(ClickEvent.Action.SUGGEST_COMMAND, nameComp.clickEvent().action());
        assertEquals("/msg Léo ", ((ClickEvent.Payload.Text) nameComp.clickEvent().payload()).value());
    }

    @Test
    void rappelEnItalique() {
        ChatSettings s = defaults();
        Component c = fr.leqg.core.Msg.mm(s.messages().nobody());
        assertTrue(PLAIN.serialize(c).startsWith("Personne ne t’entend"));
        assertTrue(flatten(c).stream().anyMatch(x -> x.decoration(TextDecoration.ITALIC) == TextDecoration.State.TRUE));
    }

    @Test
    void reglagesParDefautSiFichierVide() {
        List<String> warnings = new ArrayList<>();
        ChatSettings s = ChatSettings.from(new MemoryConfiguration(), warnings::add);
        assertEquals(48.0, s.proximity().radius());
        assertEquals("!", s.proximity().globalPrefix());
        assertEquals(ChatSettings.DEF_TRANSPARENCY, s.transparency().lines()); // la transparence est obligatoire
        assertTrue(warnings.stream().anyMatch(w -> w.contains("transparence")));
        assertEquals("[Proche] A » b", PLAIN.serialize(ChatFormats.proche(s, Component.text("A"), Component.text("b"))));
    }

    @Test
    void valeursInvalidesCorrigees() {
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("proximite.rayon", -3);
        c.set("filtre.action", "exploser");
        c.set("global.prefixe", "/x");
        c.set("ecoute.indicateur.periode-ticks", 1);
        List<String> warnings = new ArrayList<>();
        ChatSettings s = ChatSettings.from(c, warnings::add);
        assertEquals(48.0, s.proximity().radius());
        assertEquals(ChatSettings.FilterAction.CENSURER, s.filter().action());
        assertEquals("", s.proximity().globalPrefix());
        assertEquals(ChatSettings.DEFAULT_INDICATOR_TICKS, s.spy().indicatorTicks());
        assertTrue(warnings.size() >= 4, warnings::toString);
    }

    private static boolean containsRunCommand(Component c) {
        for (Component x : flatten(c)) {
            if (x.clickEvent() != null && x.clickEvent().action() == ClickEvent.Action.RUN_COMMAND) {
                return true;
            }
        }
        return false;
    }

    private static List<Component> flatten(Component c) {
        List<Component> out = new ArrayList<>();
        out.add(c);
        for (Component child : c.children()) {
            out.addAll(flatten(child));
        }
        return out;
    }
}
