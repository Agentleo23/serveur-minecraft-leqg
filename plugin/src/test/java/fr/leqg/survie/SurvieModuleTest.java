package fr.leqg.survie;

import fr.leqg.core.Diagnostics;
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
        Component header = SurvieModule.tabText(SurvieSettings.DEF_HEADER, 3, 20, "!");
        assertEquals("\nLEQG — le QG des potes\n", Msg.plain(header));
        Component footer = SurvieModule.tabText(SurvieSettings.DEF_FOOTER, 1, 20, "!");
        assertEquals("\n1 joueur en ligne · survie entre potes\n/hud : tableau à droite · ! devant un message : tout le"
                + " monde te lit\n", Msg.plain(footer));
        assertEquals("3 joueurs en ligne", Msg.plain(SurvieModule.tabText(List.of("<joueurs> en ligne"), 3, 20, "!")));
        assertEquals("2/10", Msg.plain(SurvieModule.tabText(List.of("<en-ligne>/<max>"), 2, 10, "!")));
        assertEquals("", Msg.plain(SurvieModule.tabText(List.of(), 2, 10, "!")));
    }

    @Test
    void piedDeLaListeAvecLePrefixeDuChatGlobal() {
        // chat.yml « prefixe: "@" » : le pied le dit, comme l'accueil
        String footer = Msg.plain(SurvieModule.tabText(SurvieSettings.DEF_FOOTER, 2, 20, "@"));
        assertTrue(footer.contains("@ devant un message : tout le monde te lit"), footer);
        assertFalse(footer.contains("!"), footer);
        // sans préfixe dans chat.yml, on parle à tous avec /g
        assertEquals("/g", SurvieModule.prefixText(""));
        assertEquals("/g", SurvieModule.prefixText(null));
        assertEquals("!", SurvieModule.prefixText("!"));
        assertEquals("@", SurvieModule.prefixText("@"));
        String noPrefix = Msg.plain(SurvieModule.tabText(SurvieSettings.DEF_FOOTER, 2, 20, SurvieModule.prefixText("")));
        assertTrue(noPrefix.contains("/g devant un message"), noPrefix);
        // un préfixe à balise MiniMessage reste du texte
        assertEquals("<red> devant", Msg.plain(SurvieModule.tabText(List.of("<prefixe> devant"), 1, 20, "<red>")));
    }

    @Test
    void diagnosticAccordeLesTicks() {
        // « tick » est masculin : « tous les 5 ticks » ; 0 et 1 au singulier
        assertEquals("Tableau à droite : mis à jour tous les 5 ticks, 9 lignes — 1 joueur le voit, 0 l'a masqué (/hud)",
                SurvieModule.sidebarDiagText(5, 9, 1, 0));
        assertEquals("Tableau à droite : mis à jour tous les 100 ticks, 1 ligne — 3 joueurs le voient, 2 l'ont masqué"
                + " (/hud)", SurvieModule.sidebarDiagText(100, 1, 3, 2));
        assertEquals("Accueil : première venue (3 lignes) et retour (1 ligne), 70 ticks après la connexion",
                SurvieModule.welcomeDiagText(3, 1, 70));
        assertTrue(SurvieModule.welcomeDiagText(3, 1, 0).endsWith(", 0 tick après la connexion"));
        assertTrue(SurvieModule.welcomeDiagText(0, 2, 1).startsWith("Accueil : première venue (0 ligne) et retour (2 lignes), 1 tick "));
    }

    @Test
    void affichagesDuTableauPrincipalDansLeDiagnostic() {
        Diagnostics none = new Diagnostics();
        SurvieModule.displaysDiag(none, null, null, List.of());
        assertEquals(List.of(), none.lines(), "rien d'affiché par /scoreboard : rien à dire");

        Diagnostics list = new Diagnostics();
        SurvieModule.displaysDiag(list, "morts", null, List.of());
        assertEquals(List.of(new Diagnostics.Line(Diagnostics.Level.OK,
                "Affichages de /scoreboard recopiés dans les tableaux LEQG : liste des joueurs (« morts »)")), list.lines());

        Diagnostics all = new Diagnostics();
        SurvieModule.displaysDiag(all, "morts", "vie", List.of("kills"));
        assertEquals(2, all.lines().size());
        assertEquals("Affichages de /scoreboard recopiés dans les tableaux LEQG : liste des joueurs (« morts ») et sous"
                + " les pseudos (« vie »)", all.lines().get(0).text());
        assertEquals(Diagnostics.Level.INFO, all.lines().get(1).level(), "une information, pas un avertissement");
        assertEquals("Le tableau LEQG cache l'objectif « kills » affiché à droite par /scoreboard : un joueur le revoit en"
                + " masquant le tableau LEQG (/hud), tout le monde avec tableau.actif: false (survie.yml)",
                all.lines().get(1).text());

        Diagnostics two = new Diagnostics();
        SurvieModule.displaysDiag(two, null, null, List.of("kills", "rouges"));
        assertEquals("Le tableau LEQG cache les objectifs « kills », « rouges » affichés à droite par /scoreboard : un"
                + " joueur les revoit en masquant le tableau LEQG (/hud), tout le monde avec tableau.actif: false"
                + " (survie.yml)", two.lines().getFirst().text());
        for (Diagnostics.Line l : all.lines()) {
            assertFalse(l.text().contains("(s)") || l.text().contains("(e)"), l.text());
        }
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
