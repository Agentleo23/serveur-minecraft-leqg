package fr.leqg.core.moderation;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Les petites règles de la modération (logique pure). */
class ModerationTest {

    @Test
    void raisonParDefautDeMinecraftCachee() {
        assertEquals("", Moderation.raisonVisible(null));
        assertEquals("", Moderation.raisonVisible("Banned by an operator."));
        assertEquals("Triche", Moderation.raisonVisible(" Triche "));
    }

    @Test
    void laConsoleDevientLAdmin() {
        assertEquals("l'admin", Moderation.parVisible("Server"));
        assertEquals("l'admin", Moderation.parVisible("la console"));
        assertEquals("l'admin", Moderation.parVisible(null));
        assertEquals("Leo", Moderation.parVisible("Leo"));
    }

    @Test
    void raisonDuKickDeMinecraft() {
        assertEquals("", Moderation.texteLibre(Component.translatable("multiplayer.disconnect.kicked")));
        assertEquals("", Moderation.texteLibre(Component.text("Kicked by an operator")));
        assertEquals("arrête le spam", Moderation.texteLibre(Component.text("arrête le spam")));
        assertEquals("", Moderation.texteLibre(null));
    }
}
