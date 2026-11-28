package fr.leqg.progression;

import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Textes de la remise à zéro en attente (leqg diag, leqg requete info, Hall des Éveillés), de la victoire (héros gravés,
 * Hall) et du pourcentage de sommeil : justes, accordés, sans « (s) ».
 */
class RemiseEtVictoireTest {

    private static void noPluralMarks(String t) {
        assertFalse(t.contains("(s)") || t.contains("(e)") || t.contains("(S)"), t);
    }

    @Test
    void diagDuringAResetSaysWhatIsDropped() {
        String t = ProgressionModule.RESET_DIAG;
        assertTrue(t.startsWith("Partie remise à zéro : redémarre le serveur."), t);
        assertTrue(t.contains("repart du chapitre I"), t);
        assertTrue(t.contains("l'offrande en cours"), t);
        assertTrue(t.contains("les récompenses mises de côté"), t);
        assertTrue(t.contains("les compteurs d'offrandes"), t);
        assertTrue(t.contains("abandonnés"), t);
        // pas de conseil de commande : elles sont toutes refusées jusqu'au redémarrage
        assertFalse(t.contains("/leqg"), t);
        noPluralMarks(t);
        String info = Msg.plain(Msg.mm(ProgressionModule.RESET_OFFERING_INFO));
        assertTrue(info.contains("Partie remise à zéro : tout est figé jusqu'au redémarrage du serveur."), info);
        assertTrue(info.contains("chapitre I, sans l'offrande en cours"), info);
        noPluralMarks(info);
    }

    @Test
    void pendingRewardsAndHeroesAgree() {
        assertEquals("Récompenses de Rite mises de côté pour 1 joueur : remises à son retour",
                ProgressionModule.pendingRewardsLine(1));
        assertEquals("Récompenses de Rite mises de côté pour 3 joueurs : remises à leur retour",
                ProgressionModule.pendingRewardsLine(3));
        assertEquals("1 héros gravé au Sanctuaire", ProgressionModule.heroesEngraved(1));
        assertEquals("4 héros gravés au Sanctuaire", ProgressionModule.heroesEngraved(4));
        assertEquals("aucun héros gravé au Sanctuaire", ProgressionModule.heroesEngraved(0));
    }

    private static ProgressionModule.Present playing(String name) {
        return new ProgressionModule.Present(name, false);
    }

    private static ProgressionModule.Present spectator(String name) {
        return new ProgressionModule.Present(name, true);
    }

    /** « leqg victoire » (secours de l'admin si le combat contre le Dragon tourne mal) : qui est gravé au Hall. */
    @Test
    void forcedVictoryHeroes() {
        // ceux qui ont fait des offrandes, puis ceux qui sont dans l'End, sans doublon
        assertEquals(List.of("Lina", "Noé", "Sam", "Zoé"), ProgressionModule.victoryHeroes(List.of("Lina", "Noé", "Lina", "Sam"),
                List.of(playing("Zoé"), playing("Lina")), List.of(playing("Tom"))));
        // personne n'a rien offert ni n'est dans l'End : les joueurs connectés
        assertEquals(List.of("Heros", "Zoé"), ProgressionModule.victoryHeroes(List.of(), List.of(),
                List.of(playing("Heros"), playing("Zoé"))));
        // personne non plus en ligne : aucun nom (ni « — » ni ligne vide)
        assertTrue(ProgressionModule.victoryHeroes(List.of(), List.of(), List.of()).isEmpty());
        assertTrue(ProgressionModule.victoryHeroes(Arrays.asList(null, " "), Arrays.asList(playing(""), null),
                Arrays.asList(playing(null), null)).isEmpty());
    }

    /** L'admin qui regarde en spectateur n'est jamais gravé : ni dans l'End, ni parmi les connectés. */
    @Test
    void spectatorsAreNeverHeroes() {
        // l'admin regarde le combat depuis l'End : seuls les combattants sont gravés
        assertEquals(List.of("Lina", "Noé"), ProgressionModule.victoryHeroes(List.of("Lina"),
                List.of(spectator("Admin"), playing("Noé")), List.of(spectator("Admin"), playing("Noé"))));
        // seul un spectateur dans l'End, sans offrande : il n'est pas gravé, les joueurs en jeu le sont
        assertEquals(List.of("Sam"), ProgressionModule.victoryHeroes(List.of(),
                List.of(spectator("Admin")), List.of(spectator("Admin"), playing("Sam"))));
        // seulement des spectateurs (dans l'End ou ailleurs) : aucun nom
        assertTrue(ProgressionModule.victoryHeroes(List.of(), List.of(spectator("Admin")),
                List.of(spectator("Admin"), spectator("Modo"))).isEmpty());
        // celui qui a fait des offrandes reste un héros, même s'il regarde la fin en spectateur
        assertEquals(List.of("Admin"), ProgressionModule.victoryHeroes(List.of("Admin"),
                List.of(spectator("Admin")), List.of(spectator("Admin"))));
    }

    /** Sans aucun nom gravé : la même raison dans la réponse de « leqg victoire » et dans la console. */
    @Test
    void noHeroReasonSaysWhoCounts() {
        String t = ProgressionModule.NO_HERO_REASON;
        assertEquals("personne n'a fait d'offrande et aucun joueur n'est en jeu (les spectateurs ne comptent pas)", t);
        assertFalse(t.contains("personne n'est connecté"), t);
        noPluralMarks(t);
    }

    /** « Déposer » laisse ce que le joueur tient en main secondaire : une phrase juste pour un bouclier comme pour un lit. */
    @Test
    void offHandSentenceFitsEveryItem() {
        String bed = Msg.plain(Msg.mm(ProgressionModule.HELD_LEFT, Msg.p("item", "Lit rouge")));
        assertEquals("Ce que tu tiens en main secondaire (Lit rouge) reste à toi : pour l'offrir, clique sur sa ligne dans"
                + " le menu du Cœur.", bed);
        assertFalse(ProgressionModule.HELD_LEFT.contains("équipement"), ProgressionModule.HELD_LEFT);
        String odd = Msg.plain(Msg.mm(ProgressionModule.HELD_LEFT, Msg.p("item", "<red>Bouclier")));
        assertTrue(odd.contains("(<red>Bouclier)"), odd); // un nom d'objet n'est jamais lu comme du MiniMessage
    }

    /**
     * Le bouton « Déposer » dit ce qu'il prend dans la main secondaire : seulement ce qui s'empile (torches, pain…),
     * comme {@link DepositRules#depositAllTakesOffHand}. Il ne parle plus d'« équipement » : un lit, un wagonnet ou un
     * ragoût n'en sont pas, et « Déposer » les laisse quand même.
     */
    @Test
    void depositButtonSaysWhatItTakesFromTheOffHand() {
        StringBuilder sb = new StringBuilder();
        for (String line : CoeurMenu.DEPOSIT_LORE) {
            sb.append(Msg.plain(Msg.mm(line))).append('\n');
        }
        String lore = sb.toString();
        assertTrue(lore.startsWith("Offre au Cœur tout ce qui sert\ndans ton inventaire, et seulement\nce qui s'empile dans ta"
                + " main\nsecondaire (torches, pain…).\n"), lore);
        assertFalse(lore.contains("équipement"), lore);
        noPluralMarks(lore);
        for (String line : CoeurMenu.DEPOSIT_LORE) {
            assertTrue(Msg.plain(Msg.mm(line)).length() <= 38, "ligne courte dans l'infobulle : " + line);
        }
        // ce que le bouton annonce : ce qui s'empile peut partir, ce qui ne s'empile pas reste dans la main secondaire
        assertTrue(DepositRules.depositAllTakesOffHand(org.bukkit.Material.TORCH, 64));
        assertTrue(DepositRules.depositAllTakesOffHand(org.bukkit.Material.BREAD, 64));
        for (org.bukkit.Material m : List.of(org.bukkit.Material.RED_BED, org.bukkit.Material.MINECART,
                org.bukkit.Material.MUSHROOM_STEW, org.bukkit.Material.SHIELD)) {
            assertFalse(DepositRules.depositAllTakesOffHand(m, 1), m.name());
        }
    }

    /**
     * Entre « leqg reset confirmer » et le redémarrage, le chapitre, les Lueurs et les chunks sont déjà ceux de la
     * nouvelle partie (à zéro) : le tableau latéral, la liste des joueurs, le journal et /classement n'en montrent rien.
     */
    @Test
    void resetDisplaysShowNoNewGameNumbers() {
        StringBuilder sb = new StringBuilder();
        for (net.kyori.adventure.text.Component c : ProgressionModule.resetSidebarLines(3)) {
            sb.append(Msg.plain(c)).append('\n');
        }
        String side = sb.toString();
        assertEquals("\n❖ Partie remise à zéro\nNouvelle partie au redémarrage\n☺ En ligne : 3\n \n/coeur · /journal · /hud\n", side);
        String header = Msg.plain(ProgressionModule.resetTabHeader());
        assertEquals("\nLEQG — La Brume\nPartie remise à zéro\n", header);
        String footer = Msg.plain(ProgressionModule.resetTabFooter());
        assertEquals("\nUne toute nouvelle aventure commence au redémarrage du serveur\n"
                + "/journal · /coeur · /classement · /brume · /hud\n", footer);
        String journal = Msg.plain(Msg.mm(ProgressionModule.RESET_JOURNAL_PAGE));
        assertTrue(journal.contains("Partie remise à zéro."), journal);
        assertTrue(journal.contains("Une toute nouvelle aventure commence au redémarrage du serveur."), journal);
        String board = Msg.plain(Msg.mm(ProgressionModule.RESET_LEADERBOARD));
        assertEquals(" Partie remise à zéro : le classement repart de zéro avec la nouvelle partie, qui commence au"
                + " redémarrage du serveur.", board);
        for (String t : List.of(side, header, footer, journal, board)) {
            assertFalse(t.contains("Chapitre") || t.contains("Lueur") || t.contains("Chunk") || t.contains("chunk"), t);
            assertFalse(t.contains("À toi de jouer") || t.contains("offert"), t);
            noPluralMarks(t);
        }
    }

    @Test
    void hallAfterTheVictory() {
        String t = Msg.plain(ProgressionModule.hallVictoryText(List.of("Lina", "Noé"), "28/11/2026"));
        assertTrue(t.contains("Hall des héros"), t);
        assertTrue(t.contains("Ici sont gravés les noms des Éveillés"), t);
        assertTrue(t.contains("Lina · Noé"), t);
        assertTrue(t.contains("— le 28/11/2026 —"), t);
        // sans aucun nom : pas de « Ici sont gravés les noms » suivi de rien
        String none = Msg.plain(ProgressionModule.hallVictoryText(List.of(), "28/11/2026"));
        assertTrue(none.contains("Hall des héros"), none);
        assertTrue(none.contains("Valbrume est libérée de la Brume"), none);
        assertFalse(none.contains("Ici sont gravés"), none);
        assertTrue(none.contains("— le 28/11/2026 —"), none);
    }

    @Test
    void hallWhileAResetWaitsForTheRestart() {
        String t = Msg.plain(ProgressionModule.hallResetText(List.of()));
        assertTrue(t.contains("Hall des Éveillés"), t);
        assertTrue(t.contains("Une toute nouvelle aventure commence\nau redémarrage du serveur"), t);
        // plus d'invitation à offrir au Cœur qui sommeille
        assertFalse(t.contains("offert") || t.contains("soyez les premiers"), t);
        assertFalse(t.contains("Héros"), t);
        // l'ancienne partie était gagnée : ses héros restent jusqu'au redémarrage
        String won = Msg.plain(ProgressionModule.hallResetText(List.of("Lina", "Noé")));
        assertTrue(won.contains("Une toute nouvelle aventure commence"), won);
        assertTrue(won.contains("Héros de la partie précédente :\nLina · Noé"), won);
        // un pseudo n'est jamais lu comme du MiniMessage
        String odd = Msg.plain(ProgressionModule.hallResetText(List.of("<red>Max")));
        assertTrue(odd.contains("<red>Max"), odd);
    }

    @Test
    void sleepRuleLine() {
        String t = ProgressionModule.sleepRuleLine(34, 33);
        assertEquals("Sommeil : 33 % des joueurs du monde principal doivent dormir pour passer la nuit (gamerule"
                + " players_sleeping_percentage 34 → 33, réglage pourcentage-sommeil de chapitres.yml).", t);
        assertTrue(ProgressionModule.sleepRuleLine(null, 50).contains("players_sleeping_percentage 50,"));
        noPluralMarks(t);
    }
}
