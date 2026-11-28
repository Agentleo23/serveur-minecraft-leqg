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
    void lueursEtCoutRefusesPendantUneRemiseAZero() {
        // GameState.frozen() ignorerait le changement : on le dit, avec le texte des commandes des modules
        String refused = CoreSubcommands.changeRefusal(false, true);
        assertEquals(Msg.RESET_REFUSED, refused);
        assertEquals("Partie remise à zéro : redémarre d'abord le serveur. (Rien n'a été changé : la nouvelle partie"
                + " commencera au redémarrage.)", Msg.plain(Msg.mm(refused)));
        assertEquals("<red>Partie remise à zéro : redémarre d'abord le serveur.</red> "
                + "<gray>(Rien n'a été changé : la nouvelle partie commencera au redémarrage.)", refused); // couleurs comprises
        assertEquals(null, CoreSubcommands.changeRefusal(false, false), "partie normale : le changement passe");
    }

    @Test
    void lueursEtCoutRefusesEnModeSecurite() {
        // rien n'est sauvegardé en mode sécurité : le changement serait perdu au redémarrage
        for (boolean resetPending : new boolean[]{false, true}) {
            String text = Msg.plain(Msg.mm(CoreSubcommands.changeRefusal(true, resetPending)));
            assertTrue(text.startsWith("Mode sécurité : rien n'a été changé."), text);
            assertTrue(text.contains("leqg diag partie"), text);
            assertFalse(text.contains("(s)") || text.contains("§"), text);
        }
    }

    /**
     * « leqg lueurs » sans valeur : en mode sécurité, la valeur affichée est une valeur par défaut (la partie avait peut-être
     * des Lueurs) ; pendant une remise à zéro en attente, c'est déjà celle de la nouvelle partie. Les deux sont dits.
     */
    @Test
    void lueursAfficheesAvecLeurContexte() {
        String normal = Msg.plain(Msg.mm(CoreSubcommands.lueursAnswer(false, false), Msg.p("n", 4)));
        assertEquals("Lueurs : 4. Usage : /leqg lueurs <donner|retirer|definir> <nombre>", normal);
        String safe = Msg.plain(Msg.mm(CoreSubcommands.lueursAnswer(true, false), Msg.p("n", 0)));
        assertEquals("Lueurs : 0 (mode sécurité : valeur par défaut, data.yml n'a pas été lu — voir leqg diag partie)."
                + " Usage : /leqg lueurs <donner|retirer|definir> <nombre>", safe);
        assertEquals(safe, Msg.plain(Msg.mm(CoreSubcommands.lueursAnswer(true, true), Msg.p("n", 0))), "le mode sécurité d'abord");
        String reset = Msg.plain(Msg.mm(CoreSubcommands.lueursAnswer(false, true), Msg.p("n", 0)));
        assertEquals("Lueurs : 0 (partie remise à zéro : valeur de la nouvelle partie, qui commence au redémarrage du"
                + " serveur). Usage : /leqg lueurs <donner|retirer|definir> <nombre>", reset);
        for (String t : List.of(normal, safe, reset)) {
            assertTrue(t.matches("Lueurs : \\d+[ .].*"), "les bancs lisent « Lueurs : N » : " + t);
            assertFalse(t.contains("(s)") || t.contains("§"), t);
        }
    }

    @Test
    void coutAfficheAvecLeModeSecurite() {
        String normal = Msg.plain(Msg.mm(CoreSubcommands.costAnswer(false), Msg.p("m", "1.00"), Msg.p("e", "0.85")));
        assertEquals("Multiplicateur manuel : ×1.00 — effectif : ×0.85 (s'applique aux prochaines offrandes)", normal);
        String safe = Msg.plain(Msg.mm(CoreSubcommands.costAnswer(true), Msg.p("m", "1.00"), Msg.p("e", "0.45")));
        assertEquals("Multiplicateur manuel : ×1.00 — effectif : ×0.45 (mode sécurité : valeurs par défaut, data.yml n'a"
                + " pas été lu — voir leqg diag partie)", safe);
    }

    @Test
    void infoPendantUneRemiseAZero() {
        String t = Msg.plain(Msg.mm(CoreSubcommands.RESET_INFO_NOTE));
        assertEquals(" Partie remise à zéro : chapitre, Lueurs, chunks libérés et victoire ci-dessous sont déjà ceux de la"
                + " nouvelle partie, qui commence au redémarrage du serveur.", t);
        // les bancs lisent « Lueurs : N », « Chunks libérés : N » et « Chapitre : N » dans leqg info : pas de faux positif
        assertFalse(t.matches("(?s).*(Lueurs :|Chunks libérés :|Chapitre :).*"), t);
    }

    /** /leqg aide : une sous-commande sans arguments n'a pas de double espace avant le tiret. */
    @Test
    void aideSansDoubleEspace() {
        var n = Msg.p("n", "info");
        var d = Msg.p("d", "État de la partie et des modules");
        assertEquals(" /leqg info — État de la partie et des modules",
                Msg.plain(Msg.mm(AdminCommand.helpLine(""), n, Msg.p("u", ""), d)));
        assertEquals(" /leqg info — État de la partie et des modules",
                Msg.plain(Msg.mm(AdminCommand.helpLine(null), n, d)));
        assertEquals(" /leqg lueurs <donner|retirer|definir> <n> — Gérer les Lueurs de l'équipe",
                Msg.plain(Msg.mm(AdminCommand.helpLine("<donner|retirer|definir> <n>"), Msg.p("n", "lueurs"),
                        Msg.p("u", "<donner|retirer|definir> <n>"), Msg.p("d", "Gérer les Lueurs de l'équipe"))));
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
