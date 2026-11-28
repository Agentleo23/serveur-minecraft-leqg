package fr.leqg.progression;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lecture de chapitres.yml : mauvaises valeurs signalées en français, en nommant la clé. */
class ChaptersConfigTest {

    private static YamlConfiguration shipped() throws Exception {
        YamlConfiguration yml = new YamlConfiguration();
        try (var in = ChaptersConfigTest.class.getClassLoader().getResourceAsStream("chapitres.yml")) {
            assertNotNull(in);
            yml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return yml;
    }

    @Test
    void shippedFileLoadsWithoutWarning() throws Exception {
        List<String> warnings = new ArrayList<>();
        ChaptersConfig cfg = ChaptersConfig.load(shipped(), warnings::add, s -> true, m -> true);
        assertTrue(warnings.isEmpty(), "aucun avertissement pour le fichier livré : " + warnings);
        assertEquals(1500, cfg.settings().searchRadius());
        assertTrue(cfg.settings().goodBiomes().contains("forest"));
        assertEquals(6, cfg.settings().depositDistance());
        assertEquals(8, cfg.chapter(1).quota());
    }

    @Test
    void fallbackStartBiomesAreWoodedAndMatchTheShippedFile() throws Exception {
        List<String> shippedBiomes = shipped().getStringList("reglages.sanctuaire.biomes-depart");
        assertEquals(shippedBiomes, ChaptersConfig.DEFAULT_START_BIOMES, "liste de secours = liste de chapitres.yml");
        for (String treeless : List.of("plains", "sunflower_plains", "meadow")) {
            assertFalse(ChaptersConfig.DEFAULT_START_BIOMES.contains(treeless), treeless);
        }
        YamlConfiguration yml = shipped();
        yml.set("reglages.sanctuaire.biomes-depart", List.of());
        List<String> warnings = new ArrayList<>();
        ChaptersConfig cfg = ChaptersConfig.load(yml, warnings::add, s -> true, m -> true);
        assertEquals(List.copyOf(cfg.settings().goodBiomes()), ChaptersConfig.DEFAULT_START_BIOMES);
        assertTrue(warnings.stream().anyMatch(w -> w.contains("biomes-depart")), warnings.toString());
    }

    @Test
    void treelessStartBiomesAreRefusedWithAWarning() throws Exception {
        YamlConfiguration yml = shipped();
        yml.set("reglages.sanctuaire.biomes-depart", List.of("plains", "minecraft:forest"));
        List<String> warnings = new ArrayList<>();
        ChaptersConfig cfg = ChaptersConfig.load(yml, warnings::add, s -> true, m -> true);
        assertEquals(List.of("forest"), List.copyOf(cfg.settings().goodBiomes()));
        assertTrue(warnings.stream().anyMatch(w -> w.contains("« plains »")), warnings.toString());
    }

    @Test
    void wrongTypesAndOutOfRangeValuesAreReportedByKey() throws Exception {
        YamlConfiguration yml = shipped();
        yml.set("reglages.sanctuaire.rayon-recherche", "loin");
        yml.set("reglages.sanctuaire.pourcentage-sommeil", 250);
        yml.set("reglages.offrandes.variation", 3.5);
        yml.set("reglages.offrandes.distance-depot", "6,5");
        yml.set("reglages.offrandes.annoncer-depots", "peut-être");
        yml.set("reglages.hud.barre-de-boss", "non");
        yml.set("reglages.victoire.feux-artifice", -3);
        yml.set("chapitres.2.lueurs-par-offrande", 2.5);
        yml.set("chapitres.3.objets-par-offrande.max", 1);
        yml.set("chapitres.1.intro", "une seule ligne");
        List<String> warnings = new ArrayList<>();
        ChaptersConfig cfg = ChaptersConfig.load(yml, warnings::add, s -> true, m -> true);
        ChaptersConfig.Settings s = cfg.settings();

        assertEquals(1500, s.searchRadius());
        assertWarned(warnings, "reglages.sanctuaire.rayon-recherche", "« loin »");
        assertEquals(101, s.sleepPercentage());
        assertWarned(warnings, "reglages.sanctuaire.pourcentage-sommeil", "hors limites");
        assertEquals(0.9, s.variation(), 1e-9);
        assertWarned(warnings, "reglages.offrandes.variation", "hors limites");
        assertEquals(6.5, s.depositDistance(), 1e-9, "virgule décimale acceptée");
        assertTrue(s.announceDeposits());
        assertWarned(warnings, "reglages.offrandes.annoncer-depots", "true ou false");
        assertFalse(s.hudBar(), "« non » compris");
        assertEquals(0, s.fireworks());
        assertWarned(warnings, "reglages.victoire.feux-artifice", "hors limites");
        assertEquals(3, cfg.chapter(2).lueursPerOffering());
        assertWarned(warnings, "chapitres.2.lueurs-par-offrande", "nombre entier");
        assertEquals(cfg.chapter(3).minItems(), cfg.chapter(3).maxItems());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("chapitre 3") && w.contains("objets-par-offrande")), warnings.toString());
        assertEquals(List.of("une seule ligne"), cfg.chapter(1).intro());
        assertWarned(warnings, "chapitres.1.intro", "liste");
        assertFalse(warnings.stream().anyMatch(w -> w.contains("distance-depot")), "6,5 n'est pas une erreur : " + warnings);
    }

    @Test
    void badPoolEntryValuesAreReported() throws Exception {
        YamlConfiguration yml = shipped();
        List<java.util.Map<?, ?>> pool = new ArrayList<>(yml.getMapList("chapitres.1.pool"));
        pool.add(java.util.Map.of("objet", "STICK", "quantite", "beaucoup", "poids", -2, "points", "deux"));
        yml.set("chapitres.1.pool", pool);
        List<String> warnings = new ArrayList<>();
        ChaptersConfig cfg = ChaptersConfig.load(yml, warnings::add, s -> true, m -> true);
        PoolEntry stick = cfg.chapter(1).pool().stream().filter(e -> e.spec().equals("STICK")).findFirst().orElseThrow();
        assertEquals(1, stick.base());
        assertEquals(0, stick.weight());
        assertEquals(1, stick.points());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("STICK") && w.contains("quantite")), warnings.toString());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("STICK") && w.contains("poids")), warnings.toString());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("STICK") && w.contains("points")), warnings.toString());
    }

    private static void assertWarned(List<String> warnings, String key, String fragment) {
        assertTrue(warnings.stream().anyMatch(w -> w.contains(key) && w.contains(fragment)),
                "avertissement attendu pour " + key + " (« " + fragment + " ») : " + warnings);
    }
}
