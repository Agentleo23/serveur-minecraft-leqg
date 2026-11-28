package fr.leqg.monde;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ce que le Cœur demande et qui dépend d'un biome (ou d'une géode) doit pouvoir s'obtenir autrement, dès le chapitre
 * où il est demandé : chez Orvin (à partir du chapitre 2) ou dans les Coffres de Brume. (Au chapitre 1, avant Orvin,
 * c'est la relance de l'offrande qui sert de secours.)
 */
class FallbackTest {

    /** Objet demandé → matières premières qui le débloquent (si on ne trouve pas son biome). */
    private static final Map<String, List<String>> BIOME_DEPENDENT = Map.ofEntries(
            Map.entry("SUGAR_CANE", List.of("SUGAR_CANE")),
            Map.entry("GLASS", List.of("SAND")),
            Map.entry("TNT", List.of("SAND")),
            Map.entry("#concrete", List.of("SAND")),
            Map.entry("BRICK", List.of("CLAY_BALL")),
            Map.entry("#glazed_terracotta", List.of("CLAY_BALL", "TERRACOTTA")),
            Map.entry("LEATHER", List.of("LEATHER")),
            Map.entry("BOOKSHELF", List.of("LEATHER")),
            Map.entry("AMETHYST_SHARD", List.of("AMETHYST_SHARD")),
            Map.entry("SPYGLASS", List.of("AMETHYST_SHARD")),
            Map.entry("POINTED_DRIPSTONE", List.of("POINTED_DRIPSTONE")),
            Map.entry("GLOW_BERRIES", List.of("GLOW_BERRIES")),
            Map.entry("MOSS_BLOCK", List.of("MOSS_BLOCK")),
            Map.entry("GLOW_INK_SAC", List.of("GLOW_INK_SAC")),
            Map.entry("#crimson_stems", List.of("CRIMSON_STEM")),
            Map.entry("#warped_stems", List.of("WARPED_STEM")),
            Map.entry("SHROOMLIGHT", List.of("SHROOMLIGHT")),
            Map.entry("BASALT", List.of("BASALT")));

    private static YamlConfiguration load(String name) throws Exception {
        try (var in = FallbackTest.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull(in, name);
            YamlConfiguration y = new YamlConfiguration();
            y.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return y;
        }
    }

    private static String material(Object give) {
        Object o = give instanceof Map<?, ?> m ? m.get("objet") : give;
        return String.valueOf(o).trim().split("[ |]")[0].toUpperCase(Locale.ROOT);
    }

    /** Ce qu'Orvin peut vendre au chapitre {@code ch}. */
    private static Set<String> orvin(YamlConfiguration marchand, int ch) {
        Set<String> out = new HashSet<>();
        ConfigurationSection offers = marchand.getConfigurationSection("offres");
        for (String id : offers.getKeys(false)) {
            ConfigurationSection o = offers.getConfigurationSection(id);
            if (ch >= o.getInt("chapitre-min", 2) && ch <= o.getInt("chapitre-max", 99)) {
                out.add(material(o.get("donne") instanceof ConfigurationSection s ? s.getValues(false) : o.get("donne")));
            }
        }
        return out;
    }

    /** Ce qu'un Coffre de Brume peut contenir au chapitre {@code ch} (table du chapitre le plus proche en dessous). */
    private static Set<String> chests(YamlConfiguration coffres, int ch) {
        Set<String> out = new HashSet<>();
        for (int n = ch; n >= 1; n--) {
            List<Map<?, ?>> items = coffres.getMapList("butin." + n + ".objets");
            if (!items.isEmpty()) {
                items.forEach(m -> out.add(material(m)));
                break;
            }
        }
        return out;
    }

    @Test
    void everyBiomeDependentRequestHasAFallback() throws Exception {
        YamlConfiguration chapitres = load("chapitres.yml");
        YamlConfiguration marchand = load("marchand.yml");
        YamlConfiguration coffres = load("coffres.yml");
        for (int ch = 2; ch <= 5; ch++) {
            Set<String> sources = new HashSet<>(orvin(marchand, ch));
            sources.addAll(chests(coffres, ch));
            for (Map<?, ?> e : chapitres.getMapList("chapitres." + ch + ".pool")) {
                String spec = String.valueOf(e.get("objet")).split("\\|")[0].trim();
                List<String> raw = BIOME_DEPENDENT.get(spec);
                if (raw == null) {
                    continue;
                }
                assertTrue(raw.stream().anyMatch(sources::contains),
                        "ch. " + ch + " : « " + spec + " » dépend d'un biome, sans Orvin ni coffre pour le remplacer (" + raw + ")");
            }
        }
    }

    @Test
    void orvinSellsWhatTheDepthsAsk() throws Exception {
        YamlConfiguration marchand = load("marchand.yml");
        Set<String> ch3 = orvin(marchand, 3);
        assertTrue(ch3.containsAll(List.of("POINTED_DRIPSTONE", "AMETHYST_SHARD", "LEATHER")), ch3.toString());
        assertTrue(orvin(marchand, 2).contains("LEATHER"));
    }
}
