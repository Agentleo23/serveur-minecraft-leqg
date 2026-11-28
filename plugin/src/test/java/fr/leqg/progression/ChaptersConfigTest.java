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

    @Test
    void biomeFlagIsReadTolerantly() throws Exception {
        YamlConfiguration yml = shipped();
        List<java.util.Map<?, ?>> pool = new ArrayList<>(yml.getMapList("chapitres.1.pool"));
        pool.add(java.util.Map.of("objet", "CACTUS", "quantite", 4, "selon-biome", "oui"));
        pool.add(java.util.Map.of("objet", "KELP", "quantite", 4, "selon-biome", true));
        pool.add(java.util.Map.of("objet", "VINE", "quantite", 4, "selon-biome", "NON"));
        pool.add(java.util.Map.of("objet", "SNOWBALL", "quantite", 4, "selon-biome", "peut-être"));
        yml.set("chapitres.1.pool", pool);
        List<java.util.Map<?, ?>> rite = new ArrayList<>(yml.getMapList("chapitres.1.rite.objets"));
        rite.add(java.util.Map.of("objet", "SAND", "quantite", 4, "selon-biome", "oui"));
        yml.set("chapitres.1.rite.objets", rite);
        List<String> warnings = new ArrayList<>();
        ChaptersConfig cfg = ChaptersConfig.load(yml, warnings::add, s -> true, m -> true);
        java.util.function.Function<String, PoolEntry> entry = spec -> cfg.chapter(1).pool().stream()
                .filter(e -> e.spec().equals(spec)).findFirst().orElseThrow();
        assertTrue(entry.apply("CACTUS").biomeDependent(), "« oui » compris");
        assertTrue(entry.apply("KELP").biomeDependent(), "true compris");
        assertFalse(entry.apply("VINE").biomeDependent(), "« NON » compris");
        assertFalse(entry.apply("SNOWBALL").biomeDependent(), "valeur inconnue : non");
        assertFalse(entry.apply("#logs|Bûches (toutes essences)").biomeDependent(), "absent : non");
        assertTrue(entry.apply("GLASS").biomeDependent(), "le verre (sable) est marqué dans le fichier livré");
        assertTrue(warnings.stream().anyMatch(w -> w.contains("SNOWBALL") && w.contains("selon-biome") && w.contains("oui ou non")),
                warnings.toString());
        PoolEntry sand = cfg.chapter(1).rite().items().stream().filter(e -> e.spec().equals("SAND")).findFirst().orElseThrow();
        assertFalse(sand.biomeDependent(), "sans effet dans un rite");
        assertTrue(warnings.stream().anyMatch(w -> w.contains("SAND") && w.contains("sans effet dans un rite")), warnings.toString());
        assertEquals(2, warnings.size(), "rien d'autre à signaler : " + warnings);
    }

    @Test
    void firstOfferingsWithoutBiomeSetting() throws Exception {
        List<String> warnings = new ArrayList<>();
        assertEquals(2, ChaptersConfig.load(shipped(), warnings::add, s -> true, m -> true).settings().firstOfferingsWithoutBiome());
        YamlConfiguration yml = shipped();
        yml.set("reglages.offrandes.premieres-sans-biome", null);
        yml.set("reglages.sanctuaire.pourcentage-sommeil", null);
        ChaptersConfig.Settings defaults = ChaptersConfig.load(yml, warnings::add, s -> true, m -> true).settings();
        assertEquals(2, defaults.firstOfferingsWithoutBiome(), "valeur par défaut = fichier livré");
        assertEquals(33, defaults.sleepPercentage(), "valeur par défaut = fichier livré");
        assertTrue(warnings.isEmpty(), warnings.toString());
        yml.set("reglages.offrandes.premieres-sans-biome", -1);
        assertEquals(0, ChaptersConfig.load(yml, warnings::add, s -> true, m -> true).settings().firstOfferingsWithoutBiome());
        assertWarned(warnings, "reglages.offrandes.premieres-sans-biome", "hors limites");
    }

    /**
     * Récit de la victoire sans aucun nom gravé (victoire simulée sans offrande ni joueur en jeu) :
     * « messages-sans-heros », et « messages » s'il est absent ou vide (chapitres.yml modifié avant son ajout).
     */
    @Test
    void victoryStoryWithoutHeroes() throws Exception {
        List<String> warnings = new ArrayList<>();
        ChaptersConfig.Settings s = ChaptersConfig.load(shipped(), warnings::add, sp -> true, m -> true).settings();
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals(3, s.victoryMessages().size());
        assertEquals(3, s.victoryMessagesNoHero().size());
        assertEquals(s.victoryMessages(), s.victoryStory(false), "avec des héros : le récit habituel");
        assertEquals(s.victoryMessagesNoHero(), s.victoryStory(true), "sans héros : l'autre récit");
        assertTrue(s.victoryStory(false).getLast().contains("Vos noms sont gravés"));
        assertFalse(String.join("\n", s.victoryStory(true)).contains("gravé"), "sans héros, Elya ne parle pas de noms gravés");

        // fichier modifié avant l'ajout de la clé : le récit habituel, sans avertissement
        YamlConfiguration old = shipped();
        old.set("reglages.victoire.messages-sans-heros", null);
        warnings.clear();
        ChaptersConfig.Settings o = ChaptersConfig.load(old, warnings::add, sp -> true, m -> true).settings();
        assertTrue(o.victoryMessagesNoHero().isEmpty());
        assertEquals(o.victoryMessages(), o.victoryStory(true));
        assertTrue(warnings.isEmpty(), warnings.toString());

        // liste vide : idem
        old.set("reglages.victoire.messages-sans-heros", List.of());
        assertEquals(o.victoryMessages(), ChaptersConfig.load(old, w -> { }, sp -> true, m -> true).settings().victoryStory(true));

        // une seule ligne au lieu d'une liste : gardée, avec un avertissement qui nomme la clé
        old.set("reglages.victoire.messages-sans-heros", "Valbrume respire.");
        warnings.clear();
        ChaptersConfig.Settings one = ChaptersConfig.load(old, warnings::add, sp -> true, m -> true).settings();
        assertEquals(List.of("Valbrume respire."), one.victoryStory(true));
        assertWarned(warnings, "reglages.victoire.messages-sans-heros", "liste");
        assertEquals(List.of("[chapitres.yml] reglages.victoire.messages-sans-heros : une liste est attendue (lignes"
                + " commençant par « - ») : ce texte est gardé comme une seule ligne."), warnings);

        // une section ou un nombre : ignoré (récit habituel), avec un avertissement
        old.set("reglages.victoire.messages-sans-heros", 12);
        warnings.clear();
        ChaptersConfig.Settings bad = ChaptersConfig.load(old, warnings::add, sp -> true, m -> true).settings();
        assertEquals(bad.victoryMessages(), bad.victoryStory(true));
        assertWarned(warnings, "reglages.victoire.messages-sans-heros", "liste");
        assertEquals(List.of("[chapitres.yml] reglages.victoire.messages-sans-heros : une liste est attendue (lignes"
                + " commençant par « - ») : valeur ignorée."), warnings);
    }

    /**
     * Une clé de liste (récit, journal, biomes…) qui n'est pas une liste : l'avertissement s'accorde avec ce qui est
     * fait (jamais « une liste … utilisé »), pour un texte comme pour un texte vide, un nombre ou une section.
     */
    @Test
    void listKeyThatIsNotAListGetsACorrectWarning() throws Exception {
        String start = "[chapitres.yml] chapitres.1.intro : une liste est attendue (lignes commençant par « - ») : ";
        YamlConfiguration yml = shipped();
        yml.set("chapitres.1.intro", "Bienvenue à Valbrume.");
        List<String> warnings = new ArrayList<>();
        ChaptersConfig cfg = ChaptersConfig.load(yml, warnings::add, sp -> true, m -> true);
        assertEquals(List.of("Bienvenue à Valbrume."), cfg.chapter(1).intro());
        assertEquals(List.of(start + "ce texte est gardé comme une seule ligne."), warnings);
        for (Object value : List.<Object>of("   ", 12, java.util.Map.of("a", "b"))) {
            yml.set("chapitres.1.intro", value);
            warnings.clear();
            cfg = ChaptersConfig.load(yml, warnings::add, sp -> true, m -> true);
            assertTrue(cfg.chapter(1).intro().isEmpty(), String.valueOf(value));
            assertEquals(List.of(start + "valeur ignorée."), warnings, String.valueOf(value));
        }
        for (String w : warnings) {
            assertFalse(w.contains("utilisé"), w);
        }
    }

    @Test
    void ritesAlreadyDoneDependOnTheChapterAndTheVictory() throws Exception {
        ChaptersConfig cfg = ChaptersConfig.load(shipped(), w -> { }, s -> true, m -> true);
        assertTrue(cfg.ritesBefore(1, false).isEmpty(), "chapitre I : aucun rite accompli");
        List<ChaptersConfig.RiteDef> ch3 = cfg.ritesBefore(3, false);
        assertEquals(List.of("Le Rite de l'Éveil", "Le Rite de la Forge"), ch3.stream().map(ChaptersConfig.RiteDef::name).toList());
        assertEquals(List.of("COOKED_BEEF 8", "IRON_INGOT 3", "TORCH 32", "GOLDEN_CARROT 6"),
                ch3.stream().flatMap(r -> r.rewards().stream()).toList());
        assertEquals(4, cfg.ritesBefore(5, false).size(), "chapitre V : les quatre rites");
        assertEquals(4, cfg.ritesBefore(5, true).size(), "après la victoire : les quatre rites");
        assertEquals(4, cfg.ritesBefore(2, true).size(), "victoire (simulée) au chapitre II : les quatre rites quand même");
        assertTrue(cfg.ritesBefore(-3, false).isEmpty());
        // un chapitre sans offrandes à remplir ne finit jamais par son rite : il ne compte pas
        YamlConfiguration yml = shipped();
        yml.set("chapitres.2.offrandes", 0);
        ChaptersConfig noForge = ChaptersConfig.load(yml, w -> { }, s -> true, m -> true);
        assertEquals(List.of("Le Rite de l'Éveil", "Le Rite des Profondeurs"),
                noForge.ritesBefore(4, false).stream().map(ChaptersConfig.RiteDef::name).toList());
    }

    private static void assertWarned(List<String> warnings, String key, String fragment) {
        assertTrue(warnings.stream().anyMatch(w -> w.contains(key) && w.contains(fragment)),
                "avertissement attendu pour " + key + " (« " + fragment + " ») : " + warnings);
    }
}
