package fr.leqg.monde;

import fr.leqg.monde.coffre.BrumeChestManager;
import fr.leqg.monde.coffre.BrumeChestManager.Opening;
import fr.leqg.monde.marchand.MerchantManager;
import fr.leqg.monde.nuit.NightManager;
import fr.leqg.monde.pnj.DialogueService;
import fr.leqg.monde.pnj.NpcConfig;
import fr.leqg.monde.pnj.NpcManager;
import fr.leqg.monde.quete.QuestConfig;
import fr.leqg.monde.quete.QuestDef;
import fr.leqg.monde.quete.QuestManager;
import fr.leqg.monde.quete.QuestRoller;
import fr.leqg.monde.quete.QuestType;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le module monde entre « leqg reset confirmer » et le redémarrage, et après la victoire : actions différées qui se
 * taisent si la partie a changé entre-temps (SPEC §3), Coffres de Brume ouverts pendant la remise à zéro, et ce que
 * disent les consultations (« leqg pnj liste », « leqg quete liste », « leqg marchand info », « leqg evenement info »).
 */
class RemiseAZeroTest {

    private static YamlConfiguration load(String name) {
        InputStream in = RemiseAZeroTest.class.getResourceAsStream("/" + name);
        assertNotNull(in, name + " absent des ressources");
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    /** Jamais de « (s) » ni de « (e) » dans ce que lisent l'admin et les joueurs. */
    private static void assertFrench(String text) {
        assertFalse(text.contains("(s)") || text.contains("(e)"), text);
    }

    // ── Actions différées ──

    @Test
    void aBrumeChestPlannedBeforeTheResetIsNeitherPlacedNorAnnounced() {
        assertTrue(BrumeChestManager.spawnStillWanted(false, false, false), "partie normale : le coffre est posé");
        assertFalse(BrumeChestManager.spawnStillWanted(true, false, false),
                "« leqg reset confirmer » pendant le chargement du chunk : ni coffre ni annonce");
        assertFalse(BrumeChestManager.spawnStillWanted(false, false, true),
                "la victoire pendant l'attente : la Brume vaincue n'abandonne plus de coffre");
        assertTrue(BrumeChestManager.spawnStillWanted(false, true, true),
                "chunk libéré après la victoire (cause ADMIN réglée dans coffres.yml) : comme avant");
    }

    @Test
    void theNextQuestIsAnnouncedOnlyIfNothingChangedMeanwhile() {
        assertTrue(QuestManager.announceNextQuest(false, false, false));
        assertFalse(QuestManager.announceNextQuest(true, false, false), "partie remise à zéro : tirée en silence");
        assertFalse(QuestManager.announceNextQuest(false, false, true), "victoire pendant l'attente : son récit a la parole");
        assertTrue(QuestManager.announceNextQuest(false, true, true), "quête finie après la victoire : annoncée");
    }

    @Test
    void aConversationStopsWhenTheResetOrTheVictoryComesInTheMiddle() {
        assertTrue(DialogueService.conversationGoesOn(false, false, false, false));
        assertFalse(DialogueService.conversationGoesOn(false, true, false, false),
                "remise à zéro pendant la conversation : la suite parlerait de l'ancienne partie");
        assertTrue(DialogueService.conversationGoesOn(true, true, false, false),
                "conversation commencée pendant la remise à zéro : elle va au bout");
        assertFalse(DialogueService.conversationGoesOn(false, false, false, true), "victoire pendant la conversation");
        assertTrue(DialogueService.conversationGoesOn(false, false, true, true), "conversation d'après la victoire");
        assertTrue(DialogueService.conversationGoesOn(false, false, true, false), "« leqg victoire annuler » ensuite");
    }

    // ── Coffres de Brume ouverts pendant la remise à zéro ──

    @Test
    void aChestOpenedDuringTheResetBecomesAnOrdinaryChest() {
        assertEquals(Opening.FIRST, BrumeChestManager.opening(false, false), "première ouverture : annonce, page, quête");
        assertEquals(Opening.ORDINARY, BrumeChestManager.opening(false, true),
                "remise à zéro : coffre ordinaire tout de suite (ni annonce, ni page, ni Lueur, ni quête)");
        assertEquals(Opening.NONE, BrumeChestManager.opening(true, false), "un spectateur ne fait que regarder");
        assertEquals(Opening.NONE, BrumeChestManager.opening(true, true));
    }

    // ── « leqg pnj liste » ──

    @Test
    void gardiensStayAtTheOldSanctuaryUntilTheRestart() {
        // remise à zéro : le Sanctuaire n'est plus « construit », mais l'ancien est debout avec ses Gardiens
        String old = NpcManager.unloadedState(true, false, false, true, false, 1, 1);
        assertEquals("à l'ancien Sanctuaire jusqu'au redémarrage (partie remise à zéro ; chunk non chargé)", old);
        assertEquals(old, NpcManager.unloadedState(true, false, false, true, false, 2, 1), "Bram, arrivé au chapitre 2");
        assertEquals(old, NpcManager.unloadedState(true, false, false, true, true, null, 1), "Orvin en visite");
        // remise à zéro, Gardien qui n'était pas là : ce qui vaudra pour la nouvelle partie
        assertEquals("absent (normal : arrive au chapitre 2)", NpcManager.unloadedState(true, false, false, false, false, 2, 1));
        assertEquals("absent (normal : pas de visite en cours)", NpcManager.unloadedState(true, false, false, false, true, null, 1));
        assertEquals("absent jusqu'au redémarrage (partie remise à zéro)",
                NpcManager.unloadedState(true, false, false, false, false, 1, 1));
        for (boolean tracked : new boolean[]{true, false}) {
            for (boolean merchant : new boolean[]{true, false}) {
                String s = NpcManager.unloadedState(true, false, false, tracked, merchant, 1, 1);
                assertFalse(s.contains("non construit"), "jamais « Sanctuaire non construit » pendant la remise à zéro : " + s);
                assertFrench(s);
            }
        }
        // partie normale : rien ne change
        assertEquals("absent (normal : Sanctuaire non construit)", NpcManager.unloadedState(false, false, false, false, false, 1, 1));
        assertEquals("absent (normal : Sanctuaire non construit)", NpcManager.unloadedState(false, false, false, true, false, 1, 1));
        assertEquals("absent (normal : pas de visite en cours)", NpcManager.unloadedState(false, true, false, false, true, null, 2));
        assertEquals("absent (normal : arrive au chapitre 2)", NpcManager.unloadedState(false, true, false, false, false, 2, 1));
        assertEquals("absent (normal : arrive au chapitre ?)", NpcManager.unloadedState(false, true, false, false, false, null, 1));
        assertEquals("chunk non chargé (dort au Sanctuaire)", NpcManager.unloadedState(false, true, true, true, false, 1, 1));
        assertEquals("pas encore apparu", NpcManager.unloadedState(false, true, true, false, false, 1, 1));
    }

    // ── « leqg quete liste » : la règle du tirage ──

    private static QuestDef quest(String id, int min, int max, double weight, boolean afterVictory) {
        return new QuestDef(id, NpcConfig.ECLAIREUSE, QuestType.CHASSER, min, max, weight, "Titre", "", "", "",
                List.of(new QuestDef.Objective(List.of("ZOMBIE"), 5, null)), new QuestDef.Reward(1, 10, List.of(), 1),
                true, false, List.of(), List.of(), afterVictory);
    }

    @Test
    void theQuestListMarksWhatTheDrawCanReallyOffer() {
        QuestDef normal = quest("normale", 1, 3, 10, true);
        QuestDef late = quest("tardive", 4, 99, 10, true);
        QuestDef before = quest("avant", 4, 5, 10, false);
        QuestDef zero = quest("zero", 1, 99, 0, true);
        assertEquals(" <green>✔", MondeCommands.availability(normal, 2, false));
        assertEquals("", MondeCommands.availability(normal, 4, false), "hors de ses chapitres");
        assertEquals(" <green>✔", MondeCommands.availability(before, 5, false), "avant la victoire : proposée");
        assertEquals(" <dark_gray>(avant la victoire seulement)", MondeCommands.availability(before, 5, true));
        assertEquals(" <dark_gray>(avant la victoire seulement)", MondeCommands.availability(before, 3, true));
        assertEquals(" <green>✔", MondeCommands.availability(late, 5, true), "proposée aussi après la victoire");
        assertEquals(" <dark_gray>(poids 0 : jamais tirée au sort)", MondeCommands.availability(zero, 2, false));
    }

    @Test
    void theQuestListAgreesWithTheDrawForEveryQuestOfQuetesYml() {
        QuestConfig cfg = QuestConfig.parse(load("quetes.yml"), w -> { });
        Random rnd = new Random(1);
        for (QuestDef d : cfg.quests().values()) {
            for (int ch = 1; ch <= 5; ch++) {
                for (boolean victory : new boolean[]{false, true}) {
                    // QuestManager.roll ne garde que availableAt(chapitre, victoire), puis QuestRoller.roll tire
                    boolean drawable = d.availableAt(ch, victory)
                            && QuestRoller.roll(List.of(d), ch, List.of(), 0, null, x -> true, rnd) == d;
                    String mark = MondeCommands.availability(d, ch, victory);
                    assertEquals(drawable, mark.contains("✔"), d.id() + " au chapitre " + ch + (victory ? " après la victoire" : ""));
                    if (victory && !d.afterVictory()) {
                        assertTrue(mark.contains("avant la victoire seulement"), d.id());
                    }
                }
            }
        }
        // le cas relevé en jeu : les quêtes de perles et le Pays de l'Ombre de Sila, une fois la partie gagnée
        for (String id : List.of("sila-foret-bleue", "sila-grandes-silhouettes", "sila-pays-de-l-ombre")) {
            assertEquals(" <dark_gray>(avant la victoire seulement)", MondeCommands.availability(cfg.get(id), 5, true), id);
        }
    }

    @Test
    void questConsultationsSayTheQuestsAreFrozen() {
        assertTrue(MondeCommands.QUESTS_FROZEN.contains("figées jusqu'au redémarrage"), MondeCommands.QUESTS_FROZEN);
        assertFrench(MondeCommands.QUESTS_FROZEN);
        // /quetes, le bouton [Quête] et la livraison disent tous la même chose que quetes.yml
        assertEquals(QuestManager.RESET_TEXT, load("quetes.yml").getString("textes.remise-a-zero"));
    }

    // ── « leqg marchand info » et « leqg evenement info » ──

    @Test
    void orvinDuringTheReset() {
        String away = MerchantManager.summary(false, -1, true, 12, true);
        assertEquals("Orvin : en voyage — partie remise à zéro : plus de visite avant le redémarrage", away);
        assertFalse(away.contains("promise"), "la première visite promise appartient à l'ancienne partie");
        String here = MerchantManager.summary(true, 14, false, 9, true);
        assertTrue(here.startsWith("Orvin : au Sanctuaire jusqu'au crépuscule ou au redémarrage (arrivé le jour 14)"), here);
        assertTrue(here.endsWith("plus de visite avant le redémarrage"), here);
        // partie normale : comme avant
        assertEquals("Orvin : en voyage — première visite promise — jamais venu", MerchantManager.summary(false, -1, true, Long.MIN_VALUE, false));
        assertEquals("Orvin : au Sanctuaire (arrivé le jour 14) — visite précédente : jour 9", MerchantManager.summary(true, 14, false, 9, false));
        assertEquals("Orvin : au Sanctuaire (arrivé le jour 3) — sa première visite", MerchantManager.summary(true, 3, false, Long.MIN_VALUE, false));
    }

    @Test
    void nightsOfBrumeDuringTheResetAndAfterTheVictory() {
        assertEquals(" — probabilité 15 % dès le chapitre 2", NightManager.outlook(false, false, 0.15, 2));
        assertEquals(" — aucune avant le redémarrage (partie remise à zéro)", NightManager.outlook(false, true, 0.15, 2));
        assertEquals(" — plus aucune depuis la victoire (la Brume est vaincue)", NightManager.outlook(true, false, 0.15, 2));
    }
}
