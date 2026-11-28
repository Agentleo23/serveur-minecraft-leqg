package fr.leqg.monde;

import fr.leqg.monde.util.Amounts;
import fr.leqg.monde.util.BiomeWorlds;
import fr.leqg.monde.util.ChapterLines;
import fr.leqg.monde.util.Compass;
import fr.leqg.monde.util.DayPhase;
import fr.leqg.monde.util.ItemDef;
import fr.leqg.monde.util.PlacedBlocks;
import fr.leqg.monde.util.Weighted;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Utilitaires purs du module monde. */
class UtilTest {

    // ── Tirage pondéré ──

    @Test
    void weightedPickRespectsWeights() {
        Random rnd = new Random(42);
        Map<String, Integer> counts = new HashMap<>();
        List<String> items = List.of("rare", "commun", "jamais");
        Map<String, Double> w = Map.of("rare", 1.0, "commun", 9.0, "jamais", 0.0);
        for (int i = 0; i < 10_000; i++) {
            counts.merge(Weighted.pick(items, w::get, rnd), 1, Integer::sum);
        }
        assertFalse(counts.containsKey("jamais"), "un poids nul n'est jamais tiré");
        double ratio = counts.get("commun") / (double) counts.get("rare");
        assertTrue(ratio > 7 && ratio < 11.5, "ratio attendu ≈ 9, obtenu " + ratio);
    }

    @Test
    void weightedPickEmptyOrZeroGivesNull() {
        assertNull(Weighted.pick(List.<String>of(), s -> 1.0, new Random(1)));
        assertNull(Weighted.pick(List.of("a", "b"), s -> 0.0, new Random(1)));
        assertNull(Weighted.pick(List.of("a"), s -> Double.NaN, new Random(1)));
    }

    @Test
    void weightedPickDistinctHasNoDuplicates() {
        List<Integer> items = List.of(1, 2, 3, 4, 5, 6);
        for (int seed = 0; seed < 50; seed++) {
            List<Integer> out = Weighted.pickDistinct(items, i -> i, 4, new Random(seed));
            assertEquals(4, out.size());
            assertEquals(4, out.stream().distinct().count());
        }
        assertEquals(6, Weighted.pickDistinct(items, i -> 1.0, 99, new Random(3)).size(), "jamais plus que la liste");
    }

    // ── Jour / nuit ──

    @Test
    void dayPhaseBoundaries() {
        assertEquals(DayPhase.DAY, DayPhase.of(0));
        assertEquals(DayPhase.DAY, DayPhase.of(11999));
        assertEquals(DayPhase.DUSK, DayPhase.of(12000));
        assertEquals(DayPhase.NIGHT, DayPhase.of(13000));
        assertEquals(DayPhase.NIGHT, DayPhase.of(22999));
        assertEquals(DayPhase.DAWN, DayPhase.of(23000));
        assertEquals(DayPhase.DAY, DayPhase.of(24000 + 500), "le temps absolu est ramené à la journée");
        assertEquals(DayPhase.DAWN, DayPhase.of(-500), "temps négatif géré");
    }

    @Test
    void dayTransitionsInOrder() {
        assertEquals(List.of(DayPhase.Transition.DUSK), DayPhase.transitions(DayPhase.DAY, DayPhase.DUSK));
        assertEquals(List.of(DayPhase.Transition.NIGHTFALL), DayPhase.transitions(DayPhase.DUSK, DayPhase.NIGHT));
        assertEquals(List.of(DayPhase.Transition.DAWN), DayPhase.transitions(DayPhase.NIGHT, DayPhase.DAWN));
        assertEquals(List.of(), DayPhase.transitions(DayPhase.DAWN, DayPhase.DAY));
        // saut direct du jour à la nuit (/time set night) : le marchand part, puis la nuit tombe
        assertEquals(List.of(DayPhase.Transition.DUSK, DayPhase.Transition.NIGHTFALL),
                DayPhase.transitions(DayPhase.DAY, DayPhase.NIGHT));
        // les joueurs dorment : de la nuit directement au jour = aube
        assertEquals(List.of(DayPhase.Transition.DAWN), DayPhase.transitions(DayPhase.NIGHT, DayPhase.DAY));
        assertEquals(List.of(), DayPhase.transitions(DayPhase.NIGHT, DayPhase.NIGHT));
        // saut par-dessus la nuit dans la même journée (/time add jusqu'à l'aube) : l'aube quand même, sans tombée de la nuit
        assertEquals(List.of(DayPhase.Transition.DAWN), DayPhase.transitions(DayPhase.DUSK, DayPhase.DAWN));
        assertEquals(List.of(DayPhase.Transition.DUSK, DayPhase.Transition.DAWN),
                DayPhase.transitions(DayPhase.DAY, DayPhase.DAWN));
    }

    @Test
    void trackerIgnoresFirstSample() {
        DayPhase.Tracker t = new DayPhase.Tracker();
        assertEquals(List.of(), t.update(15000), "pas d'événement au démarrage, même en pleine nuit");
        assertEquals(List.of(), t.update(16000));
        assertEquals(List.of(DayPhase.Transition.DAWN), t.update(100), "nuit sautée en dormant");
        assertEquals(List.of(DayPhase.Transition.DUSK), t.update(12100));
        assertEquals(List.of(DayPhase.Transition.NIGHTFALL), t.update(13100));
    }

    /** Le suivi reçoit le temps ABSOLU : une nuit sautée sans avoir été vue donne quand même l'aube. */
    private static List<DayPhase.Transition> twoSamples(long first, long second) {
        DayPhase.Tracker t = new DayPhase.Tracker();
        assertEquals(List.of(), t.update(first), "pas d'événement au premier relevé");
        return t.update(second);
    }

    @Test
    void trackerSeesNightSkippedBeforeNightfall() {
        // lit dès le crépuscule (≈ 12540 par temps clair) : réveil à 0 le lendemain
        assertEquals(List.of(DayPhase.Transition.DAWN), twoSamples(12600, 24020));
        // lit en plein jour sous l'orage : Orvin repart (crépuscule) avant la nouvelle aube
        assertEquals(List.of(DayPhase.Transition.DUSK, DayPhase.Transition.DAWN), twoSamples(7000, 24020));
        // lit en pleine nuit : comme avant, la sortie de la nuit est l'aube (une seule)
        assertEquals(List.of(DayPhase.Transition.DAWN), twoSamples(16000, 24020));
        // le relevé de l'aube a été vu, minuit passe normalement : pas de deuxième aube
        assertEquals(List.of(), twoSamples(23500, 24050));
        // plusieurs jours plus tard, au crépuscule : l'aube manquée, puis le crépuscule du jour
        assertEquals(List.of(DayPhase.Transition.DAWN, DayPhase.Transition.DUSK), twoSamples(12600, 3 * 24000 + 12100));
        // nuit sautée puis le temps avance jusqu'à la nuit suivante (/time add)
        assertEquals(List.of(DayPhase.Transition.DAWN, DayPhase.Transition.DUSK, DayPhase.Transition.NIGHTFALL),
                twoSamples(12600, 24000 + 13100));
        // /time add du crépuscule à l'aube du même jour : l'aube (fin d'une Nuit de Brume commencée au coucher)
        assertEquals(List.of(DayPhase.Transition.DAWN), twoSamples(5 * 24000 + 12750, 5 * 24000 + 23060));
        // /time add d'une nuit au crépuscule suivant : l'aube de cette nuit-là, puis le crépuscule
        assertEquals(List.of(DayPhase.Transition.DAWN, DayPhase.Transition.DUSK), twoSamples(4 * 24000 + 14000, 5 * 24000 + 12469));
    }

    @Test
    void trackerGivesExactlyOneDawnPerNaturalDay() {
        DayPhase.Tracker t = new DayPhase.Tracker();
        int dawns = 0;
        int dusks = 0;
        int nightfalls = 0;
        t.update(0);
        // relevé toutes les 100 ticks pendant 5 jours, comme la tâche du module
        for (long time = 100; time <= 5 * 24000; time += 100) {
            for (DayPhase.Transition tr : t.update(time)) {
                switch (tr) {
                    case DAWN -> dawns++;
                    case DUSK -> dusks++;
                    case NIGHTFALL -> nightfalls++;
                }
            }
        }
        assertEquals(5, dawns, "une aube par jour (une visite d'Orvin possible par aube, pas deux)");
        assertEquals(5, dusks);
        assertEquals(5, nightfalls);
    }

    @Test
    void trackerHandlesAdminTimeSetBackwards() {
        // /time set remet le compteur absolu au jour 0 : pas d'aube inventée en reculant depuis le crépuscule…
        assertEquals(List.of(), twoSamples(24000 + 12600, 1000));
        assertEquals(List.of(), twoSamples(5 * 24000 + 6000, 1000));
        // … mais quitter la nuit reste une aube, comme avant
        assertEquals(List.of(DayPhase.Transition.DAWN), twoSamples(24000 + 16000, 1000));
        // et la suite repart normalement depuis le nouveau temps
        DayPhase.Tracker t = new DayPhase.Tracker();
        t.update(2 * 24000 + 12600);
        assertEquals(List.of(), t.update(1000));
        assertEquals(List.of(DayPhase.Transition.DUSK), t.update(12100));
        assertEquals(List.of(DayPhase.Transition.DAWN), t.update(24010), "nuit sautée au crépuscule après le retour en arrière");
    }

    @Test
    void dayPhaseLabelsAndDayNumbers() {
        assertEquals("jour", DayPhase.DAY.label());
        assertEquals("crépuscule", DayPhase.DUSK.label());
        assertEquals("nuit", DayPhase.NIGHT.label());
        assertEquals("aube", DayPhase.DAWN.label());
        assertEquals(0, DayPhase.dayOf(0));
        assertEquals(0, DayPhase.dayOf(23999));
        assertEquals(1, DayPhase.dayOf(24000));
        assertEquals(-1, DayPhase.dayOf(-1));
    }

    // ── Boussole ──

    @Test
    void compassDirections() {
        assertEquals("nord", Compass.direction(0, -100));
        assertEquals("sud", Compass.direction(0, 100));
        assertEquals("est", Compass.direction(100, 0));
        assertEquals("ouest", Compass.direction(-100, 0));
        assertEquals("nord-est", Compass.direction(100, -100));
        assertEquals("sud-ouest", Compass.direction(-80, 90));
        assertEquals("ici", Compass.direction(0, 0));
        assertEquals("vers le nord", Compass.towards(0, -10));
        assertEquals("vers l'est", Compass.towards(10, 0));
        assertEquals("vers l'ouest", Compass.towards(-10, 0));
        assertEquals("vers le sud-ouest", Compass.towards(-10, 10));
        assertEquals("tout près", Compass.towards(0, 0));
        assertEquals(350, Compass.roundedDistance(240, 250));
        assertEquals(40, Compass.roundedDistance(30, 30));
        assertEquals(10, Compass.roundedDistance(1, 1));
    }

    // ── Blocs posés ──

    @Test
    void placedBlocksPackRoundTrip() {
        int[][] cases = {{0, 0, 0}, {15, 319, 15}, {-1, -64, -1}, {37, 70, -105}, {-2000, 2000, 123456}};
        for (int[] c : cases) {
            int p = PlacedBlocks.pack(c[0], c[1], c[2]);
            assertEquals(Math.floorMod(c[0], 16), PlacedBlocks.unpackX(p));
            assertEquals(c[1], PlacedBlocks.unpackY(p));
            assertEquals(Math.floorMod(c[2], 16), PlacedBlocks.unpackZ(p));
        }
        assertFalse(PlacedBlocks.pack(1, 64, 2) == PlacedBlocks.pack(2, 64, 1), "x et z ne se confondent pas");
    }

    @Test
    void placedBlocksAddRemoveBounded() {
        int[] a = PlacedBlocks.add(null, 5, 3);
        a = PlacedBlocks.add(a, 6, 3);
        assertSame(a, PlacedBlocks.add(a, 6, 3), "pas de doublon");
        a = PlacedBlocks.add(a, 7, 3);
        a = PlacedBlocks.add(a, 8, 3);
        assertEquals(3, a.length, "borné");
        assertFalse(PlacedBlocks.contains(a, 5), "le plus ancien est oublié");
        assertTrue(PlacedBlocks.contains(a, 8));
        a = PlacedBlocks.remove(a, 7);
        assertEquals(2, a.length);
        assertFalse(PlacedBlocks.contains(a, 7));
        assertSame(a, PlacedBlocks.remove(a, 99));
        assertEquals(0, PlacedBlocks.remove(null, 1).length);
    }

    /** Listes des chunks simulées (clé PlacedBlocks.chunkOf) pour les déplacements par piston. */
    private static Map<Long, int[]> chunks(int[]... worldPositions) {
        Map<Long, int[]> m = new HashMap<>();
        for (int[] p : worldPositions) {
            long k = PlacedBlocks.chunkOf(p[0], p[2]);
            m.put(k, PlacedBlocks.add(m.get(k), PlacedBlocks.pack(p[0], p[1], p[2]), PlacedBlocks.MAX_PER_CHUNK));
        }
        return m;
    }

    private static boolean tracked(Map<Long, int[]> lists, Map<Long, int[]> changed, int x, int y, int z) {
        long k = PlacedBlocks.chunkOf(x, z);
        int[] arr = changed.containsKey(k) ? changed.get(k) : lists.get(k);
        return PlacedBlocks.contains(arr, PlacedBlocks.pack(x, y, z));
    }

    @Test
    void pistonMovesPlacedBlocksWithThem() {
        // un minerai posé en (5, 64, 5), poussé d'un cran vers l'est : suivi à sa nouvelle place, plus à l'ancienne
        Map<Long, int[]> lists = chunks(new int[]{5, 64, 5});
        Map<Long, int[]> changed = PlacedBlocks.shift(lists::get, List.of(new int[]{5, 64, 5}), List.of(), 1, 0, 0,
                PlacedBlocks.MAX_PER_CHUNK);
        assertTrue(tracked(lists, changed, 6, 64, 5), "nouvelle place suivie");
        assertFalse(tracked(lists, changed, 5, 64, 5), "ancienne place oubliée");

        // deux minerais posés l'un derrière l'autre, poussés ensemble : aucun ne se perd en route
        lists = chunks(new int[]{5, 64, 5}, new int[]{6, 64, 5});
        changed = PlacedBlocks.shift(lists::get, List.of(new int[]{5, 64, 5}, new int[]{6, 64, 5}), List.of(), 1, 0, 0,
                PlacedBlocks.MAX_PER_CHUNK);
        assertFalse(tracked(lists, changed, 5, 64, 5));
        assertTrue(tracked(lists, changed, 6, 64, 5), "le premier prend la place du second");
        assertTrue(tracked(lists, changed, 7, 64, 5));
        // même chose tirés dans l'autre sens (piston collant)
        lists = chunks(new int[]{6, 64, 5}, new int[]{7, 64, 5});
        changed = PlacedBlocks.shift(lists::get, List.of(new int[]{7, 64, 5}, new int[]{6, 64, 5}), List.of(), -1, 0, 0,
                PlacedBlocks.MAX_PER_CHUNK);
        assertTrue(tracked(lists, changed, 5, 64, 5));
        assertTrue(tracked(lists, changed, 6, 64, 5));
        assertFalse(tracked(lists, changed, 7, 64, 5));

        // au bord d'un chunk : le minerai passe dans le chunk voisin (x 15 → 16, et z -16 → -17 en négatif)
        lists = chunks(new int[]{15, 30, 3}, new int[]{2, -40, -16});
        changed = PlacedBlocks.shift(lists::get, List.of(new int[]{15, 30, 3}), List.of(), 1, 0, 0, PlacedBlocks.MAX_PER_CHUNK);
        assertTrue(tracked(lists, changed, 16, 30, 3), "suivi dans le chunk voisin");
        assertEquals(0, changed.get(PlacedBlocks.chunkOf(15, 3)).length, "chunk de départ vidé");
        changed = PlacedBlocks.shift(lists::get, List.of(new int[]{2, -40, -16}), List.of(), 0, 0, -1, PlacedBlocks.MAX_PER_CHUNK);
        assertTrue(tracked(lists, changed, 2, -40, -17));
        assertFalse(tracked(lists, changed, 2, -40, -16));

        // vers le haut, et un bloc suivi que le piston casse : simplement oublié
        lists = chunks(new int[]{1, 10, 1}, new int[]{1, 12, 1});
        changed = PlacedBlocks.shift(lists::get, List.of(new int[]{1, 10, 1}), List.of(new int[]{1, 12, 1}), 0, 1, 0,
                PlacedBlocks.MAX_PER_CHUNK);
        assertTrue(tracked(lists, changed, 1, 11, 1));
        assertFalse(tracked(lists, changed, 1, 10, 1));
        assertFalse(tracked(lists, changed, 1, 12, 1), "bloc cassé par le piston oublié");
        assertFalse(tracked(lists, changed, 1, 13, 1), "et pas déplacé");
        assertTrue(PlacedBlocks.shift(lists::get, List.of(), List.of(), 1, 0, 0, 8).isEmpty(), "rien à déplacer");
    }

    @Test
    void npcClickBlocksOnlyTheItemUseOfTheSameClick() {
        assertTrue(fr.leqg.monde.pnj.NpcManager.sameClick(1000, 1000), "même tick");
        assertTrue(fr.leqg.monde.pnj.NpcManager.sameClick(1000, 1001), "tick suivant (paquets à cheval sur deux ticks)");
        assertFalse(fr.leqg.monde.pnj.NpcManager.sameClick(1000, 1002), "un clic plus tard : l'objet marche normalement");
        assertFalse(fr.leqg.monde.pnj.NpcManager.sameClick(1000, 1040), "2 s plus tard");
        assertFalse(fr.leqg.monde.pnj.NpcManager.sameClick(1000, 999), "jamais avant le clic sur le Gardien");
    }

    // ── Quantités ──

    @Test
    void amountsParse() {
        assertEquals(new Amounts.Parsed("BREAD", 8), Amounts.parse("BREAD x8"));
        assertEquals(new Amounts.Parsed("#logs|Bûches", 32), Amounts.parse("  #logs|Bûches X 32 "));
        assertEquals(new Amounts.Parsed("SADDLE", 1), Amounts.parse("SADDLE"));
        assertEquals(new Amounts.Parsed("EMERALD", 3), Amounts.parse("EMERALD ×3"));
        assertThrows(IllegalArgumentException.class, () -> Amounts.parse(" "));
        assertThrows(IllegalArgumentException.class, () -> Amounts.parse("BREAD x0"));
    }

    @Test
    void amountsScale() {
        assertEquals(10, Amounts.scale(10, 1.0, 1, 256));
        assertEquals(5, Amounts.scale(10, 0.45, 1, 256), "arrondi à l'entier le plus proche");
        assertEquals(1, Amounts.scale(1, 0.45, 1, 256), "jamais moins de 1");
        assertEquals(256, Amounts.scale(500, 1.3, 1, 256), "plafonné");
        assertEquals(10, Amounts.scale(10, Double.NaN, 1, 256), "multiplicateur invalide = 1");
    }

    @Test
    void itemDefParse() {
        ItemDef a = ItemDef.parse("golden_apple x2");
        assertEquals("GOLDEN_APPLE", a.material());
        assertEquals(2, a.amount());
        ItemDef b = ItemDef.parse(Map.of("objet", "enchanted_book", "enchantements", Map.of("Mending", 1)));
        assertEquals(Map.of("mending", 1), b.enchants());
        ItemDef c = ItemDef.parse(Map.of("objet", "POTION", "potion", "fire_resistance", "nom", "<gold>Test"));
        assertEquals("fire_resistance", c.potion());
        assertEquals("<gold>Test", c.name());
        assertThrows(IllegalArgumentException.class, () -> ItemDef.parse(Map.of("quantite", 2)));
    }

    // ── Répliques par chapitre ──

    @Test
    void chapterLinesPool() {
        Map<String, Object> node = Map.of(
                "commun", List.of("salut"),
                "1", List.of(List.of("a1", "a2")),
                "3", List.of("c"));
        ChapterLines l = ChapterLines.parse(node);
        assertEquals(List.of(List.of("salut")), l.pool(0).subList(0, 1));
        assertEquals(2, l.pool(1).size());
        assertEquals(List.of(List.of("a1", "a2")), l.chapterOnly(2), "chapitre 2 hérite du chapitre 1");
        assertEquals(List.of(List.of("c")), l.chapterOnly(5), "puis du chapitre 3");
        assertEquals(1, l.pool(0).size(), "avant le chapitre 1 : seulement les communes");
        assertEquals(3, l.size());
        ChapterLines simple = ChapterLines.parse(List.of("x", List.of("y", "z")));
        assertEquals(List.of(List.of("x"), List.of("y", "z")), simple.pool(3));
        assertTrue(ChapterLines.parse(null).isEmpty());
    }

    @Test
    void chapterLinesAfterVictory() {
        Map<String, Object> node = Map.of(
                "commun", List.of("la Brume m'appelle"),
                "5", List.of("le Sceau attend douze yeux"),
                "victoire", List.of(List.of("la Brume est partie", "pour de bon")));
        ChapterLines l = ChapterLines.parse(node);
        // avant la victoire : rien ne change
        assertEquals(2, l.pool(5, false).size());
        assertEquals(List.of(List.of("le Sceau attend douze yeux")), l.chapterOnly(5, false));
        // après : seulement les répliques « victoire », à la place de toutes les autres
        assertEquals(List.of(List.of("la Brume est partie", "pour de bon")), l.pool(5, true));
        assertEquals(List.of(List.of("la Brume est partie", "pour de bon")), l.chapterOnly(5, true));
        assertEquals(3, l.size());
        // une rubrique sans « victoire » ne change pas après la victoire
        ChapterLines plain = ChapterLines.parse(Map.of("commun", List.of("a"), "2", List.of("b")));
        assertEquals(plain.pool(5), plain.pool(5, true));
        assertEquals(plain.chapterOnly(5), plain.chapterOnly(5, true));
        assertTrue(plain.victory().isEmpty());
        assertFalse(ChapterLines.parse(Map.of("victoire", List.of("x"))).isEmpty());
    }

    @Test
    void biomeDimensions() {
        assertEquals(BiomeWorlds.Dimension.NETHER, BiomeWorlds.dimensionOf("minecraft:soul_sand_valley"));
        assertEquals(BiomeWorlds.Dimension.END, BiomeWorlds.dimensionOf("the_end"));
        assertEquals(BiomeWorlds.Dimension.OVERWORLD, BiomeWorlds.dimensionOf("cherry_grove"));
    }
}
