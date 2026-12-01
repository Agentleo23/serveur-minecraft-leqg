package fr.leqg.core.command;

import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Réponses du noyau : mode sécurité (save, info) et /leqg tapé par un joueur sans permission. */
class CommandesNoyauTest {

    private static String plain(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            sb.append(Msg.plain(Msg.mm(l))).append('\n');
        }
        return sb.toString();
    }

    @Test
    void sauvegardeRefuseeEnModeSecurite() {
        String text = plain(CoreSubcommands.safeModeRefusal());
        assertTrue(text.startsWith("Mode sécurité : rien n'a été sauvegardé."), text);
        assertFalse(text.contains("État du serveur sauvegardé"), text);
        assertTrue(text.contains("LEQG n'écrit rien"), text);
        assertTrue(text.contains("docs/ADMIN.md (partie « Sauvegardes »)"), text); // comment réparer
        assertFalse(text.contains("§"), text); // ni MiniMessage ni la console ne l'acceptent
        assertTrue(text.contains("arrête le serveur, renomme data.yml et data.yml.bak, puis redémarre"), text); // repartir de zéro
        assertTrue(text.contains("le monde n'est pas touché"), text);
        assertFalse(text.contains("Sanctuaire") || text.contains("Lueur") || text.contains("chapitre"), text);
        assertFalse(text.contains("(s)") || text.contains("(e)"), text);
    }

    @Test
    void infoEnModeSecurite() {
        String t = Msg.plain(Msg.mm(CoreSubcommands.SAFE_MODE_INFO_NOTE));
        assertEquals(" Mode sécurité : data.yml n'a pas été lu (valeurs par défaut ci-dessous, modules arrêtés, détail"
                + " dans leqg diag partie).", t);
    }

    @Test
    void joueursEnLigne() {
        assertEquals("0 en ligne / 20", CoreSubcommands.onlineText(0, 20));
        assertEquals("3 en ligne / 10", CoreSubcommands.onlineText(3, 10));
    }

    @Test
    void editionAfficheeParLeqgInfo() {
        assertEquals("LEQG — Survie", CoreSubcommands.EDITION);
    }

    /** /leqg aide : une sous-commande sans arguments n'a pas de double espace avant le tiret. */
    @Test
    void aideSansDoubleEspace() {
        var n = Msg.p("n", "info");
        var d = Msg.p("d", "État du serveur et des modules");
        assertEquals(" /leqg info — État du serveur et des modules",
                Msg.plain(Msg.mm(AdminCommand.helpLine(""), n, Msg.p("u", ""), d)));
        assertEquals(" /leqg info — État du serveur et des modules",
                Msg.plain(Msg.mm(AdminCommand.helpLine(null), n, d)));
        assertEquals(" /leqg diag [module|serveur] — Bilan de santé",
                Msg.plain(Msg.mm(AdminCommand.helpLine("[module|serveur]"), Msg.p("n", "diag"),
                        Msg.p("u", "[module|serveur]"), Msg.p("d", "Bilan de santé"))));
    }

    @Test
    void joueurSansPermissionOrienteVersSesCommandes() {
        assertEquals(List.of("/hud", "/couleur", "/g", "/radio", "/minijeux", "/lg"), AdminCommand.playerCommands(id -> true));
        assertEquals(List.of(), AdminCommand.playerCommands(id -> false)); // mode sécurité : aucun module démarré
        Set<String> sansVocal = Set.of("survie", "chat");
        assertEquals(List.of("/hud", "/couleur", "/g"), AdminCommand.playerCommands(sansVocal::contains));
        assertEquals(List.of("/radio"), AdminCommand.playerCommands("voice"::equals));
    }
}
