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

    /** « leqg victoire » (secours de l'admin si le combat contre le Dragon tourne mal) : qui est gravé au Hall. */
    @Test
    void forcedVictoryHeroes() {
        // ceux qui ont fait des offrandes, puis ceux qui sont dans l'End, sans doublon
        assertEquals(List.of("Lina", "Noé", "Sam"),
                ProgressionModule.victoryHeroes(List.of("Lina", "Noé", "Lina", "Sam"), List.of("Zoé")));
        // personne n'a rien offert ni n'est dans l'End : les joueurs connectés (hors spectateurs, filtrés avant)
        assertEquals(List.of("Heros", "Zoé"), ProgressionModule.victoryHeroes(List.of(), List.of("Heros", "Zoé")));
        // personne non plus en ligne : aucun nom (ni « — » ni ligne vide)
        assertTrue(ProgressionModule.victoryHeroes(List.of(), List.of()).isEmpty());
        assertTrue(ProgressionModule.victoryHeroes(Arrays.asList(null, " "), Arrays.asList("", null)).isEmpty());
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
