package fr.leqg.progression;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OffrandeGeneratorTest {

    private static final List<PoolEntry> POOL = List.of(
            new PoolEntry("#logs|Bûches", 48, 10, 1, 0, "bois", false),
            new PoolEntry("#planks|Planches", 64, 6, 1, 0, "bois", false),
            new PoolEntry("COBBLESTONE", 64, 8, 1, 0, null, false),
            new PoolEntry("#wool", 12, 6, 1, 0, null, false),
            new PoolEntry("LEATHER", 8, 5, 2, 0, null, false),
            new PoolEntry("BREAD", 16, 6, 1, 0, "pain", false),
            new PoolEntry("WHEAT", 24, 4, 1, 0, "pain", false),
            new PoolEntry("DIAMOND", 3, 2, 8, 4, null, false),
            new PoolEntry("BEDROCK", 1, 0, 1, 0, null, false) // poids 0 : jamais tiré
    );

    @RepeatedTest(50)
    void drawRespectsCountsDuplicatesAndGroups() {
        Random rnd = new Random();
        List<OffrandeGenerator.Line> lines = OffrandeGenerator.draw(POOL, 2, 4, 1.0, 0.15, 192, rnd);
        assertTrue(lines.size() >= 2 && lines.size() <= 4, "nombre d'objets entre 2 et 4");
        Set<String> specs = new HashSet<>();
        boolean bois = false;
        boolean pain = false;
        for (OffrandeGenerator.Line l : lines) {
            assertTrue(specs.add(l.spec()), "pas de doublon");
            assertFalse(l.spec().equals("BEDROCK"), "poids 0 jamais tiré");
            assertTrue(l.required() >= 1, "au moins 1");
            if (l.spec().startsWith("#logs") || l.spec().startsWith("#planks")) {
                assertFalse(bois, "un seul objet du groupe bois");
                bois = true;
            }
            if (l.spec().equals("BREAD") || l.spec().equals("WHEAT")) {
                assertFalse(pain, "un seul objet du groupe pain");
                pain = true;
            }
            if (l.spec().equals("DIAMOND")) {
                assertTrue(l.required() <= 4, "plafond propre à l'entrée");
            }
        }
    }

    @Test
    void drawIsDeterministicWithSeed() {
        List<OffrandeGenerator.Line> a = OffrandeGenerator.draw(POOL, 2, 3, 1.0, 0.15, 192, new Random(42));
        List<OffrandeGenerator.Line> b = OffrandeGenerator.draw(POOL, 2, 3, 1.0, 0.15, 192, new Random(42));
        assertEquals(a, b);
    }

    @Test
    void drawStopsWhenPoolExhausted() {
        List<PoolEntry> small = List.of(PoolEntry.of("STONE", 10), PoolEntry.of("DIRT", 10));
        List<OffrandeGenerator.Line> lines = OffrandeGenerator.draw(small, 4, 4, 1.0, 0, 192, new Random(1));
        assertEquals(2, lines.size());
    }

    @Test
    void sameItemWithDifferentDisplayNameIsADuplicate() {
        List<PoolEntry> pool = List.of(PoolEntry.of("#logs|Bûches", 10), PoolEntry.of("#logs|Rondins", 10));
        assertEquals(1, OffrandeGenerator.draw(pool, 2, 2, 1.0, 0, 192, new Random(3)).size());
    }

    @Test
    void quantityScalesAndRoundsNicely() {
        PoolEntry logs = PoolEntry.of("#logs", 48);
        assertEquals(48, OffrandeGenerator.quantity(logs, 1.0, 1.0, 192));
        assertEquals(20, OffrandeGenerator.quantity(logs, 0.45, 1.0, 192)); // 21.6 -> multiple de 4
        assertEquals(64, OffrandeGenerator.quantity(logs, 1.3, 1.0, 192)); // 62.4 -> 64
        assertEquals(192, OffrandeGenerator.quantity(PoolEntry.of("STONE", 300), 1.0, 1.0, 192), "plafond global");
        assertEquals(1, OffrandeGenerator.quantity(PoolEntry.of("DIAMOND", 1), 0.45, 1.0, 192), "jamais 0");
        assertEquals(7, OffrandeGenerator.quantity(PoolEntry.of("IRON_INGOT", 8), 0.85, 1.0, 192));
    }

    @Test
    void fixedEntriesIgnoreMultiplier() {
        PoolEntry obsidian = new PoolEntry("OBSIDIAN", 10, 1, 2, 0, null, true);
        assertEquals(10, OffrandeGenerator.quantity(obsidian, 0.45, 1.0, 192));
        assertEquals(10, OffrandeGenerator.quantity(obsidian, 3.0, 1.2, 192));
        List<OffrandeGenerator.Line> rite = OffrandeGenerator.fixedList(
                List.of(obsidian, PoolEntry.of("DIAMOND", 5)), 0.6, 192);
        assertEquals(2, rite.size());
        assertEquals("OBSIDIAN", rite.get(0).spec());
        assertEquals(10, rite.get(0).required());
        assertEquals(3, rite.get(1).required());
        assertEquals(2, rite.get(0).points());
    }

    @Test
    void invalidMultiplierFallsBackToOne() {
        PoolEntry e = PoolEntry.of("STONE", 12);
        assertEquals(12, OffrandeGenerator.quantity(e, Double.NaN, 1.0, 192));
        assertEquals(12, OffrandeGenerator.quantity(e, -2, 1.0, 192));
    }

    @Test
    void roundNice() {
        assertEquals(1, OffrandeGenerator.roundNice(0));
        assertEquals(1, OffrandeGenerator.roundNice(0.4));
        assertEquals(3, OffrandeGenerator.roundNice(2.6));
        assertEquals(15, OffrandeGenerator.roundNice(15.4));
        assertEquals(16, OffrandeGenerator.roundNice(17.9));
        assertEquals(20, OffrandeGenerator.roundNice(18.1));
        assertEquals(64, OffrandeGenerator.roundNice(63.0));
        assertEquals(72, OffrandeGenerator.roundNice(70));
        assertEquals(1, OffrandeGenerator.roundNice(Double.NaN));
    }

    @Test
    void weightsAreRespectedStatistically() {
        List<PoolEntry> pool = List.of(new PoolEntry("A", 1, 9, 1, 0, null, false),
                new PoolEntry("B", 1, 1, 1, 0, null, false));
        Random rnd = new Random(7);
        int a = 0;
        for (int i = 0; i < 10_000; i++) {
            if (OffrandeGenerator.pickWeighted(pool, 1, rnd).get(0).spec().equals("A")) {
                a++;
            }
        }
        assertTrue(a > 8_600 && a < 9_400, "≈90 % de A, obtenu " + a);
    }

    // ── premières offrandes du chapitre I : rien qui dépende du biome (« selon-biome: oui ») ──

    private static ChaptersConfig shipped() throws Exception {
        org.bukkit.configuration.file.YamlConfiguration yml = new org.bukkit.configuration.file.YamlConfiguration();
        try (var in = OffrandeGeneratorTest.class.getClassLoader().getResourceAsStream("chapitres.yml")) {
            yml.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        }
        return ChaptersConfig.load(yml, w -> { }, s -> true, m -> true);
    }

    @Test
    void firstOfferingsOfChapterOneNeverAskForBiomeDependentItems() throws Exception {
        ChaptersConfig cfg = shipped();
        ChaptersConfig.ChapterDef ch = cfg.chapter(1);
        int first = cfg.settings().firstOfferingsWithoutBiome();
        assertEquals(2, first, "chapitres.yml : les 2 premières offrandes");
        Set<String> flagged = new HashSet<>();
        ch.pool().stream().filter(PoolEntry::biomeDependent).forEach(e -> flagged.add(e.spec()));
        assertTrue(flagged.contains("GLASS") && flagged.contains("SUGAR_CANE") && flagged.size() >= 5, flagged.toString());
        Random rnd = new Random(2026);
        // les 2 premières offrandes (0 puis 1 déjà remplie), et chacune de leurs relances : jamais un tel objet
        for (int done = 0; done < first; done++) {
            List<PoolEntry> pool = OffrandeGenerator.poolFor(ch.pool(), 1, done, first);
            for (int i = 0; i < 3000; i++) {
                for (OffrandeGenerator.Line l : OffrandeGenerator.draw(pool, ch.minItems(), ch.maxItems(), 1.0, 0.15, 192, rnd)) {
                    assertFalse(flagged.contains(l.spec()), "offrande " + (done + 1) + " du chapitre I : « " + l.spec() + " »");
                }
            }
            assertTrue(pool.size() >= ch.maxItems() + 2, "assez d'objets pour tirer et relancer : " + pool.size());
        }
        // à partir de la 3e : le pool complet, ces objets peuvent revenir
        List<PoolEntry> later = OffrandeGenerator.poolFor(ch.pool(), 1, first, first);
        assertSame(ch.pool(), later);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 3000; i++) {
            for (OffrandeGenerator.Line l : OffrandeGenerator.draw(later, ch.minItems(), ch.maxItems(), 1.0, 0.15, 192, rnd)) {
                if (flagged.contains(l.spec())) {
                    seen.add(l.spec());
                }
            }
        }
        assertEquals(flagged, seen, "tous les objets « selon-biome » reviennent après les premières offrandes");
    }

    @Test
    void biomeRuleOnlyConcernsTheStartOfChapterOne() throws Exception {
        ChaptersConfig cfg = shipped();
        for (int n = 2; n <= 5; n++) {
            assertSame(cfg.chapter(n).pool(), OffrandeGenerator.poolFor(cfg.chapter(n).pool(), n, 0, 2), "chapitre " + n);
        }
        List<PoolEntry> ch1 = cfg.chapter(1).pool();
        assertSame(ch1, OffrandeGenerator.poolFor(ch1, 1, 0, 0), "réglage à 0 : aucune offrande concernée");
        assertNotSame(ch1, OffrandeGenerator.poolFor(ch1, 1, 4, 5), "réglage à 5 : la 5e offrande est encore concernée");
        // un pool fait uniquement d'objets « selon-biome » (ou d'autres objets de poids 0) est gardé tel quel
        List<PoolEntry> onlyBiome = List.of(new PoolEntry("GLASS", 16, 3, 1, 0, null, false, true),
                new PoolEntry("STONE", 16, 0, 1, 0, null, false, false));
        assertSame(onlyBiome, OffrandeGenerator.poolFor(onlyBiome, 1, 0, 2));
        assertEquals(1, OffrandeGenerator.draw(onlyBiome, 1, 1, 1.0, 0, 192, new Random(1)).size());
    }

    @Test
    void progressIsMeanOfLineFractions() {
        assertEquals(0.0, OffrandeGenerator.progress(new int[0], new int[0]));
        assertEquals(0.5, OffrandeGenerator.progress(new int[]{10, 10}, new int[]{10, 0}), 1e-9);
        assertEquals(1.0, OffrandeGenerator.progress(new int[]{4, 8}, new int[]{9, 8}), 1e-9, "plafonné à 100 % par ligne");
        assertEquals(0.25, OffrandeGenerator.progress(new int[]{4, 64}, new int[]{1, 16}), 1e-9);
    }
}
