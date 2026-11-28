package fr.leqg.core.command;

import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Réponses du noyau : mode sécurité (save, reset) et /leqg tapé par un joueur sans permission. */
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
        String text = plain(CoreSubcommands.safeModeRefusal(false));
        assertTrue(text.startsWith("Mode sécurité : partie non sauvegardée."), text);
        assertFalse(text.contains("Partie sauvegardée"), text);
        assertTrue(text.contains("LEQG n'écrit rien"), text);
        assertTrue(text.contains("docs/ADMIN.md, partie 6"), text); // comment réparer
        assertFalse(text.contains("§"), text); // ni MiniMessage ni la console ne l'acceptent
        assertTrue(text.contains("arrête le serveur, renomme data.yml et data.yml.bak, puis redémarre"), text); // repartir de zéro
        assertTrue(text.contains("nouveau Sanctuaire"), text); // sans data.yml, l'ancien emplacement est perdu
    }

    @Test
    void remiseAZeroRefuseeEnModeSecurite() {
        String text = plain(CoreSubcommands.safeModeRefusal(true));
        assertTrue(text.startsWith("Mode sécurité : remise à zéro impossible."), text);
        assertFalse(text.contains("Redémarre le serveur maintenant"), text);
        assertTrue(text.contains("docs/ADMIN.md, partie 6"), text);
        assertTrue(text.contains("renomme data.yml et data.yml.bak"), text);
        assertFalse(text.contains("(s)") || text.contains("(e)"), text);
    }

    @Test
    void joueurSansPermissionOrienteVersSesCommandes() {
        assertEquals(List.of("/coeur", "/brume", "/quetes", "/journal", "/radio"), AdminCommand.playerCommands(id -> true));
        assertEquals(List.of(), AdminCommand.playerCommands(id -> false)); // mode sécurité : aucun module démarré
        Set<String> sansVocal = Set.of("progression", "brume", "monde", "chat");
        assertEquals(List.of("/coeur", "/brume", "/quetes", "/journal"), AdminCommand.playerCommands(sansVocal::contains));
        assertEquals(List.of("/brume"), AdminCommand.playerCommands("brume"::equals));
    }
}
