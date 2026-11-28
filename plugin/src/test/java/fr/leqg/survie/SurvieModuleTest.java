package fr.leqg.survie;

import fr.leqg.core.Msg;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le reste du module survie : mondes de survie, /hud, liste des joueurs, sommeil, textes de leqg info. */
class SurvieModuleTest {

    @Test
    void mondesDeSurvieAutomatiques() {
        // Paper 26.3 : les trois dimensions du monde principal, d'après leur clé
        assertTrue(SurvivalWorlds.isAutomatic("minecraft:overworld", "world", "world"));
        assertTrue(SurvivalWorlds.isAutomatic("minecraft:the_nether", "world_nether", "world"));
        assertTrue(SurvivalWorlds.isAutomatic("minecraft:the_end", "world_the_end", "world"));
        // un monde principal au nom différent : ses dimensions suivent
        assertTrue(SurvivalWorlds.isAutomatic("minecraft:the_nether", "leqg_nether", "leqg"));
        assertTrue(SurvivalWorlds.isAutomatic("", "leqg_the_end", "leqg"));
        // un monde créé par un plugin (futur monde de mini-jeux) n'est jamais la survie
        assertFalse(SurvivalWorlds.isAutomatic("minecraft:minijeux", "minijeux", "world"));
        assertFalse(SurvivalWorlds.isAutomatic("leqg:minijeux", "world_minijeux", "world"));
        assertFalse(SurvivalWorlds.isAutomatic("", "autre", null));
    }

    @Test
    void mondesChoisisDansSurvieYml() {
        SurvivalWorlds w = new SurvivalWorlds(List.of("World", "world_nether"));
        assertFalse(w.automatic());
        assertFalse(w.contains(null)); // jamais d'exception
        assertTrue(new SurvivalWorlds(List.of()).automatic());
    }

    @Test
    void hudComprendOnOffEtLesMotsFrancais() {
        assertEquals(Boolean.TRUE, HudCommand.parse("on"));
        assertEquals(Boolean.TRUE, HudCommand.parse("AFFICHER"));
        assertEquals(Boolean.FALSE, HudCommand.parse("off"));
        assertEquals(Boolean.FALSE, HudCommand.parse("masquer"));
        assertNull(HudCommand.parse("peut-être"));
    }

    @Test
    void reponsesDeHud() {
        assertEquals("Tableau masqué. Retape /hud pour le revoir.", Msg.plain(Msg.mm(HudCommand.answer(false, true, true))));
        assertEquals("Tableau affiché. (/hud pour le masquer)", Msg.plain(Msg.mm(HudCommand.answer(true, true, true))));
        assertEquals("C'est noté : le tableau s'affichera dans les mondes de survie.",
                Msg.plain(Msg.mm(HudCommand.answer(true, true, false))));
        assertTrue(Msg.plain(Msg.mm(HudCommand.answer(true, false, true))).contains("désactivé sur ce serveur"));
        assertTrue(Msg.plain(Msg.mm(HudCommand.answer(false, false, true))).contains("restera masqué"));
    }

    @Test
    void listeDesJoueurs() {
        Component header = SurvieModule.tabText(SurvieSettings.DEF_HEADER, 3, 20);
        assertEquals("\nLEQG — le QG des potes\n", Msg.plain(header));
        Component footer = SurvieModule.tabText(SurvieSettings.DEF_FOOTER, 1, 20);
        assertEquals("\n1 joueur en ligne · survie entre potes\n/hud : tableau à droite · ! devant un message : tout le"
                + " monde te lit\n", Msg.plain(footer));
        assertEquals("3 joueurs en ligne", Msg.plain(SurvieModule.tabText(List.of("<joueurs> en ligne"), 3, 20)));
        assertEquals("2/10", Msg.plain(SurvieModule.tabText(List.of("<en-ligne>/<max>"), 2, 10)));
        assertEquals("", Msg.plain(SurvieModule.tabText(List.of(), 2, 10)));
    }

    @Test
    void ligneDuSommeilDansLaConsole() {
        assertEquals("Sommeil : 33 % des joueurs de world doivent dormir pour passer la nuit (gamerule"
                + " players_sleeping_percentage 100 → 33, réglage sommeil.pourcentage de survie.yml).",
                SurvieModule.sleepRuleLine("world", 100, 33));
        assertTrue(SurvieModule.sleepRuleLine("world", null, 50).contains("players_sleeping_percentage 50,"));
    }

    @Test
    void porteeDuChatPourLAccueil() {
        assertEquals("48", SurvieModule.radiusText(48));
        assertEquals("32,5", SurvieModule.radiusText(32.5));
    }

    @Test
    void tableauxDansLeqgInfo() {
        assertEquals("0 joueur le voit, 0 l'a masqué", SurvieModule.boardsText(true, 0, 0));
        assertEquals("1 joueur le voit, 1 l'a masqué", SurvieModule.boardsText(true, 1, 1));
        assertEquals("3 joueurs le voient, 2 l'ont masqué", SurvieModule.boardsText(true, 3, 2));
        assertEquals("désactivé (survie.yml)", SurvieModule.boardsText(false, 3, 2));
    }

    @Test
    void cleDuBiomeInconnu() {
        assertEquals("minecraft:inconnu", SurvieModule.biomeKey(null));
    }
}
