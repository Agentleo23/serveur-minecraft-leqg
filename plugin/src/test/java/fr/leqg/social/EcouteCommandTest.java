package fr.leqg.social;

import fr.leqg.core.Msg;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /ecoute ne promet le vocal qu'à un admin qui peut vraiment l'entendre. */
class EcouteCommandTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private static String all(ChatModule.SpyVoice v) {
        return PLAIN.serialize(Msg.mm(EcouteCommand.allText(v)));
    }

    private static String target(ChatModule.SpyVoice v) {
        return PLAIN.serialize(Msg.mm(EcouteCommand.targetText(v), Msg.p("n", "Bob")));
    }

    @Test
    void vocalEntendu() {
        assertEquals("🎧 Écoute activée : tout le serveur. Tu lis tout le chat (hors de portée : 👂 [Écoute], messages"
                + " privés compris) et tu entends tout le vocal. /ecoute pour revenir à la proximité.", all(ChatModule.SpyVoice.OK));
        assertEquals("🎧 Écoute ciblée : Bob. Tu lis ses messages et tu entends sa voix, où qu’il soit. /ecoute off pour arrêter.",
                target(ChatModule.SpyVoice.OK));
    }

    @Test
    void adminSansLeMod() {
        assertEquals("🎧 Écoute activée : tout le serveur. Tu lis tout le chat (hors de portée : 👂 [Écoute], messages"
                        + " privés compris). (Tu n’as pas le mod vocal : seul le chat écrit te parvient.) /ecoute pour revenir"
                        + " à la proximité.", all(ChatModule.SpyVoice.NO_MOD));
        assertEquals("🎧 Écoute ciblée : Bob. Tu lis ses messages, où qu’il soit. (Tu n’as pas le mod vocal : seul le chat"
                + " écrit te parvient.) /ecoute off pour arrêter.", target(ChatModule.SpyVoice.NO_MOD));
    }

    @Test
    void jamaisDePromesseDuVocalSansLui() {
        for (ChatModule.SpyVoice v : ChatModule.SpyVoice.values()) {
            boolean hears = v == ChatModule.SpyVoice.OK;
            assertEquals(hears, all(v).contains("tu entends tout le vocal"), v + " : " + all(v));
            assertEquals(hears, target(v).contains("tu entends sa voix"), v + " : " + target(v));
            assertEquals(hears, EcouteCommand.voiceNote(v).isEmpty(), v.name());
            assertFalse(all(v).contains("<") || target(v).contains("<"), "balise MiniMessage restée en clair : " + v);
        }
        assertTrue(all(ChatModule.SpyVoice.SERVER_OFF).contains("(Vocal indisponible pour l’instant : seul le chat écrit est concerné.)"));
        assertTrue(all(ChatModule.SpyVoice.NOT_CONNECTED).contains("(Ton mod vocal n’est pas connecté : seul le chat écrit te parvient"
                + " pour l’instant.)"));
    }
}
