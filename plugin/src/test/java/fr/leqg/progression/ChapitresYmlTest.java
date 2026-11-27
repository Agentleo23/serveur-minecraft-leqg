package fr.leqg.progression;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Vérifie le contenu de chapitres.yml (structure, syntaxe des objets, équilibrage de base). */
class ChapitresYmlTest {

    /** Tags d'objets vanilla utilisés (vérifiés présents dans les données de Minecraft 26.3). */
    private static final Set<String> KNOWN_TAGS = Set.of("logs", "planks", "wool", "beds", "saplings", "small_flowers",
            "flowers", "coals", "stone_tool_materials", "meat", "fishes", "eggs", "lanterns", "rails", "stone_bricks",
            "soul_fire_base_blocks", "crimson_stems", "warped_stems", "glazed_terracotta", "concrete", "leaves",
            "wool_carpets", "terracotta", "candles", "sand", "dirt");

    /** Objets rares : jamais en grande quantité. */
    private static final Set<String> RARE = Set.of("DIAMOND", "BLAZE_ROD", "ENDER_PEARL", "GHAST_TEAR", "ANCIENT_DEBRIS",
            "DIAMOND_PICKAXE", "GOLDEN_APPLE", "OBSIDIAN", "ENDER_EYE", "EMERALD", "IRON_BLOCK", "GOLD_BLOCK");

    private static YamlConfiguration yml;

    @BeforeAll
    static void load() throws Exception {
        try (var in = ChapitresYmlTest.class.getClassLoader().getResourceAsStream("chapitres.yml")) {
            assertNotNull(in, "chapitres.yml présent dans les ressources");
            yml = new YamlConfiguration();
            yml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void fiveChaptersWithTexts() {
        for (int n = 1; n <= 5; n++) {
            ConfigurationSection c = yml.getConfigurationSection("chapitres." + n);
            assertNotNull(c, "chapitre " + n);
            assertFalse(c.getString("nom", "").isBlank());
            assertFalse(c.getString("sous-titre", "").isBlank());
            assertFalse(c.getString("titre", "").isBlank());
            assertTrue(c.getStringList("intro").size() >= 3, "intro du chapitre " + n);
            assertTrue(c.getStringList("journal").size() >= 3, "journal du chapitre " + n);
            for (String page : c.getStringList("journal")) {
                assertTrue(page.length() < 420, "page de journal trop longue (ch. " + n + ") : " + page.length());
            }
            assertTrue(c.getMapList("pool").size() >= 15, "pool assez varié (ch. " + n + ")");
            int min = c.getInt("objets-par-offrande.min");
            int max = c.getInt("objets-par-offrande.max");
            assertTrue(min >= 2 && max <= 4 && min <= max, "2 à 4 objets par offrande");
        }
        assertEquals("L'Éveil", yml.getString("chapitres.1.nom"));
        assertEquals("L'Œil", yml.getString("chapitres.5.nom"));
    }

    @Test
    void ritesAndRewards() {
        int lastLueurs = 0;
        for (int n = 1; n <= 4; n++) {
            ConfigurationSection c = yml.getConfigurationSection("chapitres." + n);
            assertTrue(c.getInt("offrandes") > 0, "quota du chapitre " + n);
            ConfigurationSection rite = c.getConfigurationSection("rite");
            assertNotNull(rite, "rite du chapitre " + n);
            assertFalse(rite.getMapList("objets").isEmpty());
            assertTrue(rite.getInt("recompense.lueurs") > 0);
            for (String r : rite.getStringList("recompense.objets")) {
                RewardSpec spec = assertDoesNotThrow(() -> RewardSpec.parse(r));
                assertNotNull(Material.getMaterial(spec.material()), "matériau de récompense inconnu : " + r);
            }
            int l = c.getInt("lueurs-par-offrande");
            assertTrue(l > lastLueurs, "plus on avance, plus une offrande rapporte");
            lastLueurs = l;
        }
        ConfigurationSection last = yml.getConfigurationSection("chapitres.5");
        assertEquals(0, last.getInt("offrandes"), "chapitre 5 : offrandes bonus illimitées");
        assertNull(last.getConfigurationSection("rite"), "chapitre 5 : pas de rite");
        assertEquals(6, last.getInt("lueurs-par-offrande"));
        assertTrue(last.getInt("lueurs-par-offrande") > lastLueurs);

        // rite du ch. 3 : de quoi faire un portail du Nether (10 obsidiennes fixes + briquet)
        boolean obsidian = false;
        boolean flint = false;
        for (Map<?, ?> m : yml.getMapList("chapitres.3.rite.objets")) {
            if ("OBSIDIAN".equals(m.get("objet"))) {
                obsidian = Boolean.TRUE.equals(m.get("fixe")) && ((Number) m.get("quantite")).intValue() >= 10;
            }
            if ("FLINT_AND_STEEL".equals(m.get("objet"))) {
                flint = true;
            }
        }
        assertTrue(obsidian && flint, "rite III : obsidienne ×10 (fixe) + briquet");
        // rite du ch. 4 : ce qu'il faut pour les yeux de l'Ender
        Set<String> rite4 = new HashSet<>();
        for (Map<?, ?> m : yml.getMapList("chapitres.4.rite.objets")) {
            rite4.add(String.valueOf(m.get("objet")));
        }
        assertTrue(rite4.containsAll(List.of("BLAZE_ROD", "ENDER_PEARL")), "rite IV : bâtons de blaze + perles");
    }

    @Test
    void everyEntryIsValidAndBalanced() {
        for (int n = 1; n <= 5; n++) {
            checkEntries(n, yml.getMapList("chapitres." + n + ".pool"), "pool");
            if (n <= 4) {
                checkEntries(n, yml.getMapList("chapitres." + n + ".rite.objets"), "rite");
            }
        }
    }

    private static void checkEntries(int chapter, List<Map<?, ?>> entries, String where) {
        Set<String> seen = new HashSet<>();
        for (Map<?, ?> m : entries) {
            String ctx = "ch. " + chapter + " " + where + " : " + m;
            Object objet = m.get("objet");
            assertTrue(objet instanceof String s && !s.isBlank(), ctx);
            String spec = ((String) objet).split("\\|")[0].trim();
            assertTrue(seen.add(spec.toLowerCase(Locale.ROOT)), "doublon " + ctx);
            if (spec.startsWith("#")) {
                assertTrue(KNOWN_TAGS.contains(spec.substring(1)), "tag inconnu " + ctx);
            } else if (spec.startsWith("@")) {
                assertEquals("@nourriture", spec, ctx);
            } else {
                Material mat = Material.getMaterial(spec);
                assertNotNull(mat, "matériau inconnu " + ctx);
            }
            assertTrue(m.get("quantite") instanceof Number q && q.intValue() >= 1 && q.intValue() <= 128, "quantité " + ctx);
            int q = ((Number) m.get("quantite")).intValue();
            if (RARE.contains(spec)) {
                assertTrue(q <= 12, "objet rare en trop grande quantité " + ctx);
            }
            if (m.containsKey("poids")) {
                assertTrue(((Number) m.get("poids")).intValue() >= 0, ctx);
            }
            if (m.containsKey("points")) {
                assertTrue(((Number) m.get("points")).intValue() >= 1, ctx);
            }
        }
    }

    @Test
    void settingsHaveSaneDefaults() {
        assertEquals(1500, yml.getInt("reglages.sanctuaire.rayon-recherche"));
        // départ en biome boisé : sans arbre dans les 3×3 chunks de départ, pas d'établi ni d'outils
        List<String> start = yml.getStringList("reglages.sanctuaire.biomes-depart");
        assertTrue(start.contains("forest"));
        for (String treeless : List.of("plains", "sunflower_plains", "meadow")) {
            assertFalse(start.contains(treeless), "biome de départ presque sans arbre : " + treeless);
        }
        assertEquals(34, yml.getInt("reglages.sanctuaire.pourcentage-sommeil"));
        assertEquals(6, yml.getInt("reglages.offrandes.distance-depot"));
        assertTrue(yml.getInt("reglages.offrandes.relances-par-offrande") >= 1);
        assertFalse(yml.getStringList("reglages.victoire.messages").isEmpty());
    }
}
