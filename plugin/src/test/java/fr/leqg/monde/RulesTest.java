package fr.leqg.monde;

import fr.leqg.monde.coffre.LootTable;
import fr.leqg.monde.coffre.PageRules;
import fr.leqg.monde.marchand.MerchantRules;
import fr.leqg.monde.marchand.OfferDef;
import fr.leqg.monde.nuit.NightRules;
import fr.leqg.monde.quete.QuestDef;
import fr.leqg.monde.quete.QuestRoller;
import fr.leqg.monde.quete.QuestState;
import fr.leqg.monde.quete.QuestType;
import fr.leqg.monde.util.ItemDef;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Règles de jeu du module monde : quêtes, marchand, coffres, pages, Nuit de Brume. */
class RulesTest {

    private static QuestDef quest(String id, QuestType type, int min, int max, double weight, int... amounts) {
        List<QuestDef.Objective> objs = new ArrayList<>();
        for (int a : amounts) {
            objs.add(new QuestDef.Objective(List.of("ZOMBIE"), a, null));
        }
        return new QuestDef(id, "eclaireuse", type, min, max, weight, "Titre " + id, "", "", "", objs,
                new QuestDef.Reward(2, 30, List.of(), 5), true, false);
    }

    // ── Avancement commun d'une quête ──

    @Test
    void questStateAddsAndCaps() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        QuestState st = new QuestState("q", new int[]{5, 2}, 0L);
        assertEquals(3, st.add(0, 3, a));
        assertEquals(2, st.add(0, 9, b), "plafonné au reste");
        assertEquals(0, st.add(0, 1, a), "objectif déjà rempli");
        assertTrue(st.objectiveDone(0));
        assertFalse(st.isComplete());
        assertEquals(0, st.add(5, 1, a), "index invalide ignoré");
        assertEquals(0, st.add(1, -3, a), "quantité négative ignorée");
        st.add(1, 2, b);
        assertTrue(st.isComplete());
        assertEquals(1.0, st.fraction(), 1e-9);
        assertEquals(Map.of(a, 3, b, 4), st.contributors());
        assertEquals(b, st.topContributor());
    }

    @Test
    void questStateSerializationRoundTrip() {
        UUID a = UUID.randomUUID();
        QuestState st = new QuestState("sila-test", new int[]{10, 4}, 1234L);
        st.add(0, 7, a);
        st.setHint("vers le nord-est, à environ 300 blocs du Sanctuaire");
        QuestState back = QuestState.fromMap(st.toMap());
        assertNotNull(back);
        assertEquals("sila-test", back.questId());
        assertEquals(7, back.progress(0));
        assertEquals(10, back.target(0));
        assertEquals(4, back.target(1));
        assertEquals(Map.of(a, 7), back.contributors());
        assertEquals(st.hint(), back.hint());
        assertEquals(1234L, back.startedAt());
        assertNull(QuestState.fromMap(Map.of("id", "x")), "données inutilisables → null");
        // progression corrompue (> cible) ramenée à la cible
        QuestState bad = QuestState.fromMap(Map.of("id", "x", "cibles", List.of(3), "progres", List.of(99)));
        assertNotNull(bad);
        assertEquals(3, bad.progress(0));
    }

    // ── Tirage des quêtes ──

    @Test
    void rollerFiltersByChapterAndAvoidsRecent() {
        List<QuestDef> pool = List.of(
                quest("ch1", QuestType.CHASSER, 1, 2, 10, 5),
                quest("ch3", QuestType.CHASSER, 3, 5, 10, 5),
                quest("recente", QuestType.CHASSER, 1, 5, 1000, 5),
                quest("zero", QuestType.CHASSER, 1, 5, 0, 5));
        Random rnd = new Random(7);
        for (int i = 0; i < 200; i++) {
            QuestDef q = QuestRoller.roll(pool, 1, List.of("recente"), 4, null, null, rnd);
            assertNotNull(q);
            assertEquals("ch1", q.id(), "seule quête fraîche et disponible au chapitre 1");
        }
        // si toutes les quêtes possibles sont récentes, on accepte une récente (sauf l'exclue)
        QuestDef q = QuestRoller.roll(pool, 4, List.of("ch3", "recente"), 4, "ch3", null, rnd);
        assertNotNull(q);
        assertEquals("recente", q.id());
        assertNull(QuestRoller.roll(pool, 9, List.of(), 4, null, null, rnd), "aucune quête n'existe au chapitre 9");
    }

    @Test
    void rollerSkipsInfeasibleCandidates() {
        List<QuestDef> pool = List.of(
                quest("explorer-impossible", QuestType.EXPLORER, 1, 5, 100, 1),
                quest("chasse", QuestType.CHASSER, 1, 5, 1, 5));
        Set<String> tested = new HashSet<>();
        QuestDef q = QuestRoller.roll(pool, 2, List.of(), 4, null, d -> {
            tested.add(d.id());
            return d.type() != QuestType.EXPLORER;
        }, new Random(1));
        assertNotNull(q);
        assertEquals("chasse", q.id());
        assertTrue(tested.contains("explorer-impossible"), "le candidat infaisable a bien été testé puis écarté");
        assertNull(QuestRoller.roll(pool, 2, List.of(), 4, null, d -> false, new Random(1)), "rien de faisable → null");
    }

    @Test
    void rollerTargetsScaleOnlyScalableTypes() {
        QuestDef hunt = quest("h", QuestType.CHASSER, 1, 5, 1, 10, 4);
        QuestDef explore = quest("e", QuestType.EXPLORER, 1, 5, 1, 1);
        QuestDef chests = quest("c", QuestType.COFFRES, 1, 5, 1, 2);
        assertEquals(List.of(5, 2), toList(QuestRoller.targetsFor(hunt, 0.45, true)));
        assertEquals(List.of(10, 4), toList(QuestRoller.targetsFor(hunt, 0.45, false)), "adaptation désactivée");
        assertEquals(List.of(1), toList(QuestRoller.targetsFor(explore, 3.0, true)));
        assertEquals(List.of(2), toList(QuestRoller.targetsFor(chests, 3.0, true)), "on ne multiplie pas les coffres");
        assertEquals(List.of(13, 5), toList(QuestRoller.targetsFor(hunt, 1.3, true)));
    }

    @Test
    void rollerRememberKeepsLast() {
        List<String> h = new ArrayList<>(List.of("a", "b", "c"));
        QuestRoller.remember(h, "a", 3);
        assertEquals(List.of("b", "c", "a"), h, "réinsérée en dernier, sans doublon");
        QuestRoller.remember(h, "d", 3);
        assertEquals(List.of("c", "a", "d"), h);
    }

    @Test
    void lueursGrowWithLateChapters() {
        QuestDef q = quest("x", QuestType.CHASSER, 1, 5, 1, 5); // récompense de base : 2 Lueurs
        assertEquals(2, q.lueursAt(1, 0.5));
        assertEquals(2, q.lueursAt(2, 0.5));
        assertEquals(3, q.lueursAt(3, 0.5));
        assertEquals(4, q.lueursAt(5, 0.5));
        assertEquals(2, q.lueursAt(5, 0.0));
    }

    private static List<Integer> toList(int[] a) {
        List<Integer> out = new ArrayList<>();
        for (int v : a) {
            out.add(v);
        }
        return out;
    }

    // ── Coffres et pages ──

    @Test
    void lootTableRollsDistinctWithinBounds() {
        LootTable t = new LootTable(3, 5, List.of(
                new LootTable.Entry(ItemDef.of("BREAD", 1), 2, 4, 10),
                new LootTable.Entry(ItemDef.of("IRON_INGOT", 1), 1, 3, 10),
                new LootTable.Entry(ItemDef.of("EMERALD", 1), 1, 1, 5),
                new LootTable.Entry(ItemDef.of("DIAMOND", 1), 1, 2, 1),
                new LootTable.Entry(ItemDef.of("TORCH", 1), 6, 12, 8),
                new LootTable.Entry(ItemDef.of("STONE", 1), 1, 1, 0)));
        Random rnd = new Random(99);
        for (int i = 0; i < 300; i++) {
            List<ItemDef> loot = t.roll(rnd);
            assertTrue(loot.size() >= 3 && loot.size() <= 5);
            assertEquals(loot.size(), loot.stream().map(ItemDef::material).distinct().count(), "pas deux fois le même objet");
            for (ItemDef d : loot) {
                assertNotEquals("STONE", d.material(), "poids nul jamais tiré");
                if (d.material().equals("BREAD")) {
                    assertTrue(d.amount() >= 2 && d.amount() <= 4);
                }
                if (d.material().equals("TORCH")) {
                    assertTrue(d.amount() >= 6 && d.amount() <= 12);
                }
            }
        }
    }

    @Test
    void pagesComeInOrderAndRespectChapters() {
        int[] min = {1, 1, 2, 2, 3, 3, 4, 4, 4, 5};
        assertEquals(1, PageRules.nextPage(0, 1, min));
        assertEquals(2, PageRules.nextPage(1, 1, min));
        assertEquals(0, PageRules.nextPage(2, 1, min), "page 3 réservée au chapitre 2");
        assertEquals(3, PageRules.nextPage(2, 2, min));
        assertEquals(10, PageRules.nextPage(9, 5, min));
        assertEquals(0, PageRules.nextPage(10, 5, min), "toutes trouvées");
        assertEquals(0, PageRules.nextPage(-1, 5, min));
    }

    @Test
    void pagePityGuarantees() {
        Random never = new Random() {
            @Override
            public double nextDouble() {
                return 0.999;
            }
        };
        assertFalse(PageRules.rollPage(0.35, 0, 4, never));
        assertFalse(PageRules.rollPage(0.35, 2, 4, never));
        assertTrue(PageRules.rollPage(0.35, 3, 4, never), "4e coffre sans page : garantie");
        assertFalse(PageRules.rollPage(0.35, 50, 0, never), "pitié désactivée");
        Random always = new Random() {
            @Override
            public double nextDouble() {
                return 0.0;
            }
        };
        assertTrue(PageRules.rollPage(0.35, 0, 4, always));
    }

    // ── Orvin ──

    private static OfferDef offer(String id, int min, double weight, boolean always, String... biomes) {
        return new OfferDef(id, min, 99, weight, 3, ItemDef.of("OAK_SAPLING", 4), List.of(ItemDef.of("WHEAT", 8)),
                List.of(biomes), always);
    }

    @Test
    void merchantVisitRules() {
        assertFalse(MerchantRules.shouldVisit(1, 2, true, 999, 3, 1.0, 0.0), "jamais avant le chapitre 2");
        assertTrue(MerchantRules.shouldVisit(2, 2, true, 0, 3, 0.0, 0.99), "première visite promise");
        assertTrue(MerchantRules.shouldVisit(2, 2, false, 3, 3, 0.0, 0.99), "garantie après 3 jours sans visite");
        assertFalse(MerchantRules.shouldVisit(2, 2, false, 2, 3, 0.5, 0.7));
        assertTrue(MerchantRules.shouldVisit(2, 2, false, 2, 3, 0.5, 0.2));
        assertFalse(MerchantRules.shouldVisit(3, 2, false, 50, 0, 0.0, 0.0), "garantie désactivée, probabilité nulle");
    }

    @Test
    void merchantPrefersMissingBiomes() {
        OfferDef jungle = offer("jungle", 2, 10, false, "minecraft:jungle", "bamboo_jungle");
        OfferDef sable = offer("sable", 2, 10, false, "desert");
        OfferDef neutre = offer("neutre", 2, 10, false);
        Set<String> present = Set.of("desert", "plains");
        assertEquals(25.0, MerchantRules.effectiveWeight(jungle, present, 2.5, 0.35), 1e-9);
        assertEquals(3.5, MerchantRules.effectiveWeight(sable, present, 2.5, 0.35), 1e-9);
        assertEquals(10.0, MerchantRules.effectiveWeight(neutre, present, 2.5, 0.35), 1e-9);
        Map<String, Integer> counts = new HashMap<>();
        Random rnd = new Random(5);
        for (int i = 0; i < 3000; i++) {
            for (OfferDef o : MerchantRules.drawOffers(List.of(jungle, sable, neutre), 2, 1, present, 2.5, 0.35, rnd)) {
                counts.merge(o.id(), 1, Integer::sum);
            }
        }
        assertTrue(counts.get("jungle") > counts.get("neutre"));
        assertTrue(counts.get("neutre") > counts.get("sable"), "le sable du désert déjà libéré est rarement proposé");
    }

    @Test
    void merchantDrawIncludesAlwaysAndRespectsChapter() {
        OfferDef always = offer("rachat", 2, 1, true);
        OfferDef late = offer("tardif", 4, 100, false);
        List<OfferDef> pool = new ArrayList<>(List.of(always, late));
        for (int i = 0; i < 10; i++) {
            pool.add(offer("o" + i, 2, 5, false));
        }
        List<OfferDef> drawn = MerchantRules.drawOffers(pool, 2, 5, Set.of(), 2.5, 0.35, new Random(11));
        assertEquals(5, drawn.size());
        assertTrue(drawn.contains(always));
        assertFalse(drawn.contains(late), "offre du chapitre 4 absente au chapitre 2");
        assertEquals(drawn.size(), new HashSet<>(drawn).size());
        assertEquals("jungle", MerchantRules.normalizeBiome("MINECRAFT:Jungle"));
    }

    // ── Nuit de Brume ──

    @Test
    void nightRules() {
        assertTrue(NightRules.shouldStart(true, 2, 2, false, false, false, 0.15, 0.1));
        assertFalse(NightRules.shouldStart(true, 2, 2, false, false, false, 0.15, 0.2));
        assertFalse(NightRules.shouldStart(true, 1, 2, false, false, false, 1.0, 0.0), "pas avant le chapitre 2");
        assertFalse(NightRules.shouldStart(true, 3, 2, true, false, false, 1.0, 0.0), "jamais deux nuits de suite");
        assertFalse(NightRules.shouldStart(false, 3, 2, false, false, false, 1.0, 0.0), "désactivée");
        assertFalse(NightRules.shouldStart(true, 5, 2, false, true, false, 1.0, 0.0), "plus aucune après la victoire");
        // remise à zéro en attente : le chapitre est revenu à 1, mais « chapitre-min: 1 » ne doit rien déclencher
        assertTrue(NightRules.shouldStart(true, 1, 1, false, false, false, 1.0, 0.0), "chapitre-min: 1, partie normale");
        assertFalse(NightRules.shouldStart(true, 1, 1, false, false, true, 1.0, 0.0), "aucune pendant une remise à zéro");
        assertEquals(9, NightRules.killGoal(20, 0.45, true));
        assertEquals(20, NightRules.killGoal(20, 0.45, false));
        assertEquals(1, NightRules.killGoal(1, 0.1, true));
        assertEquals(6, NightRules.multiply(3, 2.0));
        assertEquals(0, NightRules.multiply(0, 2.0));
        assertEquals(3, NightRules.multiply(3, Double.NaN));
    }

    @Test
    void nightIsRolledOncePerDayAtNightfallOrFirstBed() {
        long day = 7;
        // premier coucher du soir (crépuscule, orage, début de nuit) : le tirage a lieu maintenant
        assertTrue(NightRules.rollAtBedtime(day, Long.MIN_VALUE, false), "jamais tiré : tirage au coucher");
        assertTrue(NightRules.rollAtBedtime(day, day - 1, false), "tiré hier seulement : tirage au coucher");
        // déjà tiré ce soir (au coucher précédent ou à la tombée de la nuit) : pas de second tirage
        assertFalse(NightRules.rollAtBedtime(day, day, false));
        // à l'aube, la nuit est finie : rien à tirer
        assertFalse(NightRules.rollAtBedtime(day, day - 1, true));
    }

    @Test
    void nightOfBrumeEndsAtTheDawnOfItsDay() {
        long d = 3 * 24000L;
        // commencée au crépuscule (lit) ou en plein jour sous l'orage : continue toute la nuit
        assertFalse(NightRules.isOver(d + 12600, 3));
        assertFalse(NightRules.isOver(d + 7000, 3));
        assertFalse(NightRules.isOver(d + 22999, 3));
        // finie dès l'aube de ce jour-là, ou le lendemain (arrêt du serveur pendant l'aube, nuit sautée au lit)
        assertTrue(NightRules.isOver(d + 23000, 3));
        assertTrue(NightRules.isOver(d + 24000 + 100, 3));
        // l'aube de la nuit d'AVANT, vue après un saut de temps jusqu'au crépuscule : la Nuit de ce soir continue
        assertFalse(NightRules.isOver(d + 12549, 3));
        // /time set en arrière, avant le jour où elle a commencé : terminée à la prochaine aube
        assertTrue(NightRules.isOver(1000, 3));
    }

    // ── Quêtes d'avant la victoire ──

    @Test
    void preVictoryQuestsAreNotOfferedAfterTheVictory() {
        QuestDef always = quest("toujours", QuestType.CHASSER, 1, 99, 10, 5);
        QuestDef before = new QuestDef("avant", "oracle", QuestType.COFFRES, 1, 5, 10, "Titre", "", "", "",
                List.of(new QuestDef.Objective(List.of(), 2, null)), new QuestDef.Reward(1, 0, List.of(), 0), false, false,
                List.of(), List.of(), false);
        assertTrue(always.afterVictory(), "par défaut, une quête reste proposée après la victoire");
        assertTrue(always.availableAt(5, true));
        assertTrue(before.availableAt(5, false), "avant la victoire : proposée normalement");
        assertFalse(before.availableAt(5, true), "après la victoire : plus proposée");
        assertFalse(before.availableAt(6, false), "le chapitre compte toujours");
    }
}
