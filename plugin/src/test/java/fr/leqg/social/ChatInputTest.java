package fr.leqg.social;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Préfixe global et choix « message signé » / « ligne du serveur » : un message n'est laissé signé que s'il
 * arrive mot pour mot comme le joueur l'a tapé (sinon l'original fuiterait en chat signé).
 */
class ChatInputTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final InsultFilter FILTER = InsultFilter.of(List.of("connard", "fils de pute"), List.of("cône"));

    /** Ce que fait ChatListener.onChat : préfixe, filtre (censure), puis choix de l'envoi. */
    private static boolean staysSigned(String typed, String prefix, boolean proximity) {
        ChatInput in = ChatInput.parse(typed, prefix, proximity);
        String delivered = FILTER.censor(in.text(), "***");
        return ChatInput.canStaySigned(typed, delivered);
    }

    @Test
    void prefixeGlobal() {
        assertEquals(new ChatInput(false, "salut"), ChatInput.parse("salut", "!", true));
        assertEquals(new ChatInput(true, "salut tout le monde"), ChatInput.parse("!salut tout le monde", "!", true));
        assertEquals(new ChatInput(true, "salut"), ChatInput.parse("! salut", "!", true), "espaces après le préfixe retirés");
        assertEquals(new ChatInput(false, "!"), ChatInput.parse("!", "!", true), "« ! » tout seul reste un message de proximité");
        assertEquals(new ChatInput(false, "!salut"), ChatInput.parse("!salut", "", true), "préfixe vide : pas de global");
        assertEquals(new ChatInput(false, "salut !"), ChatInput.parse("salut !", "!", true), "seulement au début");
        assertEquals(new ChatInput(true, "coucou"), ChatInput.parse(">>coucou", ">>", true), "préfixe de plusieurs caractères");
    }

    @Test
    void chatClassiqueToutEstGlobal() {
        assertEquals(new ChatInput(true, "salut"), ChatInput.parse("salut", "!", false));
        assertEquals(new ChatInput(true, "salut"), ChatInput.parse("!salut", "!", false));
    }

    @Test
    void signeSeulementSiLivreTelQuel() {
        assertTrue(ChatInput.canStaySigned("bonjour", "bonjour"));
        assertFalse(ChatInput.canStaySigned("t'es un connard", "t'es un ***"));
        assertFalse(ChatInput.canStaySigned("!salut", "salut"));
        assertFalse(ChatInput.canStaySigned("Salut", "salut"), "la moindre différence compte");
    }

    @Test
    void messageOrdinaireResteSigne() {
        assertTrue(staysSigned("bonjour les proches", "!", true));
        assertTrue(staysSigned("je suis contre ce conseil, un cône", "!", true), "rien de censuré");
        assertTrue(staysSigned("!", "!", true), "« ! » seul : livré tel quel");
        assertTrue(staysSigned("salut", "!", false), "chat classique sans préfixe : livré tel quel");
        assertTrue(staysSigned("!salut", "", true), "préfixe désactivé : livré tel quel");
    }

    /**
     * Le jeu ne marque pas « modifié » un message signé si la ligne affichée CONTIENT le texte signé
     * (ChatTrustLevel du client 26.3) : c'est le cas de nos lignes pour un message laissé signé, et ce ne serait
     * pas le cas d'un « !message » (d'où la ligne du serveur).
     */
    @Test
    void ligneAfficheeContientLeTexteSigne() {
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(ChatInputTest.class.getResourceAsStream("/chat.yml")), StandardCharsets.UTF_8));
        ChatSettings s = ChatSettings.from(yml, w -> { });
        Component name = ChatFormats.playerName("Alice", Component.text("Alice"));
        String typed = "on se retrouve au Sanctuaire ?";
        Component msg = Component.text(typed);
        for (Component line : List.of(ChatFormats.proche(s, name, msg), ChatFormats.global(s, name, msg),
                ChatFormats.ecoute(s, name, msg, "120 m"))) {
            assertTrue(PLAIN.serialize(line).contains(typed), PLAIN.serialize(line));
        }
        ChatInput bang = ChatInput.parse("!" + typed, "!", true);
        String shown = PLAIN.serialize(ChatFormats.global(s, name, Component.text(bang.text())));
        assertFalse(shown.contains("!" + typed), shown);
        assertFalse(ChatInput.canStaySigned("!" + typed, bang.text()));
    }

    @Test
    void censureOuPrefixeRetireDonneUneLigneDuServeur() {
        assertFalse(staysSigned("t'es un connard", "!", true), "censuré (proximité)");
        assertFalse(staysSigned("C0NN4RD et fils de pute", "!", true), "censuré (leetspeak, expression)");
        assertFalse(staysSigned("!salut tout le monde", "!", true), "« ! » retiré");
        assertFalse(staysSigned("!t'es un connard", "!", true), "global et censuré");
        assertFalse(staysSigned("! salut", "!", true), "« ! » et espace retirés");
        assertFalse(staysSigned("!salut", "!", false), "chat classique : « ! » retiré quand même");
    }
}
