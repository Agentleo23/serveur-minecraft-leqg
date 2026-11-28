package fr.leqg.brume;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Équilibrage et « obtenabilité » de chapitres.yml, vus depuis la Brume : l'équipe n'a que ses chunks libérés
 * (3×3 au départ), Orvin (à partir du chapitre 2, visites au hasard), les coffres de Brume et le Nether borné
 * (à partir du chapitre 4). Un objet impossible à obtenir dans un RITE bloque toute la partie (un rite ne se
 * relance pas) : les rites ne demandent que des objets toujours obtenables.
 *
 * <p>Chaque objet des pools et des rites doit être classé ci-dessous : ajouter un objet sans réfléchir à sa
 * provenance fait échouer ce test.</p>
 */
class EquilibreChapitresTest {

    /**
     * Toujours obtenable dans l'Overworld, quel que soit le biome boisé de départ, sans village ni marchand :
     * arbres, roche, minerais, monstres de nuit, cultures (graines de l'herbe), artisanat.
     * (#wool : 4 ficelles = 1 laine ; flèches : butin des squelettes ; obsidienne : lave + eau.)
     */
    private static final Set<String> ALWAYS = Set.of("#logs", "#planks", "#stone_tool_materials", "STONE", "#wool",
            "BREAD", "TORCH", "#coals", "@nourriture", "#meat", "#saplings", "STRING", "BONE", "FLINT", "CHEST",
            "FURNACE", "#beds", "HAY_BLOCK", "CAMPFIRE", "LADDER", "IRON_INGOT", "COPPER_INGOT", "COPPER_BLOCK",
            "IRON_BLOCK", "IRON_PICKAXE", "SHIELD", "BUCKET", "SHEARS", "IRON_BARS", "#lanterns", "IRON_CHAIN",
            "#rails", "LIGHTNING_ROD", "BLAST_FURNACE", "FLINT_AND_STEEL", "COMPASS", "#stone_bricks", "SMOOTH_STONE",
            "IRON_CHESTPLATE", "CAULDRON", "MINECART", "HOPPER", "GOLD_INGOT", "REDSTONE", "LAPIS_LAZULI", "DIAMOND",
            "OBSIDIAN", "COBBLED_DEEPSLATE", "TUFF", "GUNPOWDER", "CLOCK", "PISTON", "POWERED_RAIL",
            "DIAMOND_PICKAXE", "ARROW", "REDSTONE_BLOCK", "LAPIS_BLOCK",
            // perles : endermen de l'Overworld la nuit (+ troc avec les Piglins, + forêt biscornue)
            "ENDER_PEARL");

    /** Toujours obtenable DANS LE NETHER borné (forteresse incluse dans la bordure) : à partir du chapitre 4. */
    private static final Set<String> NETHER = Set.of("BLAZE_ROD", "BLAZE_POWDER", "ENDER_EYE", "NETHER_WART", "QUARTZ",
            "GLOWSTONE_DUST", "GHAST_TEAR", "MAGMA_BLOCK", "MAGMA_CREAM", "NETHER_BRICKS", "BLACKSTONE",
            "CRYING_OBSIDIAN", "FIRE_CHARGE", "BREWING_STAND", "ANCIENT_DEBRIS");

    /**
     * Dépend d'un biome, d'une structure ou des visites d'Orvin : seulement dans les pools (relançables),
     * jamais dans un rite, et avec un poids total limité.
     */
    private static final Set<String> DEPENDENT = Set.of(
            "LEATHER", "FEATHER", "#eggs",            // vaches / poulets présents ou non dans la zone
            "#fishes", "SUGAR_CANE",                   // eau (Orvin vend la canne dès le chapitre 2)
            "#small_flowers",                          // quelques biomes boisés en ont très peu
            "GLASS", "TNT", "#concrete",               // sable (plages, rivières, désert ; Orvin)
            "BRICK", "#glazed_terracotta",             // argile / terre cuite (eau, badlands ; Orvin)
            "BOOKSHELF",                               // canne à sucre + cuir
            "GOLDEN_APPLE",                            // pommes : chênes seulement (coffres, pousses d'Orvin)
            "AMETHYST_SHARD", "SPYGLASS",              // géodes (coffres du chapitre 3)
            "POINTED_DRIPSTONE",                       // grottes de spéléothèmes uniquement
            "GLOW_BERRIES", "MOSS_BLOCK",              // grottes luxuriantes (Orvin, chapitre 3)
            "GLOW_INK_SAC",                            // poulpes luisants (eau souterraine ; Orvin)
            "GOLDEN_CARROT", "EMERALD",                // carottes / émeraudes : Orvin, coffres
            "#crimson_stems", "#warped_stems", "SHROOMLIGHT", "BASALT", "#soul_fire_base_blocks"); // biomes du Nether

    /** Biomes de départ acceptables : assez d'arbres dans 3×3 chunks pour l'établi, les outils et le bois. */
    private static final Set<String> WOODED = Set.of("forest", "flower_forest", "birch_forest", "old_growth_birch_forest",
            "dappled_forest", "cherry_grove", "taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga", "savanna",
            "dark_forest", "snowy_taiga", "windswept_forest", "jungle", "sparse_jungle");

    private static YamlConfiguration yml;

    @BeforeAll
    static void load() throws Exception {
        try (var in = EquilibreChapitresTest.class.getClassLoader().getResourceAsStream("chapitres.yml")) {
            assertNotNull(in, "chapitres.yml présent dans les ressources");
            yml = new YamlConfiguration();
            yml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private static String spec(Map<?, ?> m) {
        return String.valueOf(m.get("objet")).split("\\|")[0].trim();
    }

    private static int netherChapter() throws Exception {
        try (var in = EquilibreChapitresTest.class.getClassLoader().getResourceAsStream("brume.yml")) {
            assertNotNull(in, "brume.yml présent");
            YamlConfiguration b = new YamlConfiguration();
            b.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return b.getInt("nether.chapitre-ouverture", 4);
        }
    }

    @Test
    void everyEntryIsClassified() {
        for (int n = 1; n <= 5; n++) {
            for (String where : List.of("pool", "rite.objets")) {
                for (Map<?, ?> m : yml.getMapList("chapitres." + n + "." + where)) {
                    String s = spec(m);
                    if (!ALWAYS.contains(s) && !NETHER.contains(s) && !DEPENDENT.contains(s)) {
                        fail("ch. " + n + " " + where + " : « " + s + " » n'est pas classé (toujours obtenable, Nether ou "
                                + "selon biome/structure/Orvin) : vérifier qu'on peut l'obtenir avec la Brume");
                    }
                }
            }
        }
    }

    /** « selon-biome: oui » (ou true) dans chapitres.yml : jamais demandé dans les premières offrandes du chapitre I. */
    private static boolean flagged(Map<?, ?> m) {
        Object v = m.get("selon-biome");
        return Boolean.TRUE.equals(v) || "oui".equalsIgnoreCase(String.valueOf(v)) || "vrai".equalsIgnoreCase(String.valueOf(v));
    }

    @Test
    void biomeDependentPoolEntriesCarryTheFlagAndOnlyThey() {
        int marked = 0;
        for (int n = 1; n <= 5; n++) {
            for (Map<?, ?> m : yml.getMapList("chapitres." + n + ".pool")) {
                String s = spec(m);
                if (DEPENDENT.contains(s)) {
                    assertTrue(flagged(m), "ch. " + n + " pool : « " + s + " » dépend d'un biome / d'Orvin : ajouter « selon-biome: oui »");
                    marked++;
                } else {
                    assertFalse(flagged(m), "ch. " + n + " pool : « " + s + " » est marqué « selon-biome » mais n'est pas dans "
                            + "DEPENDENT : le classer ici, ou retirer la marque");
                }
            }
            for (Map<?, ?> m : yml.getMapList("chapitres." + n + ".rite.objets")) {
                assertFalse(m.containsKey("selon-biome"), "ch. " + n + " rite : « " + spec(m) + " » (un rite ne demande que des "
                        + "objets toujours obtenables, la marque n'y a pas de sens)");
            }
        }
        assertTrue(marked >= 20, "entrées marquées : " + marked);
    }

    @Test
    void ritesOnlyAskForAlwaysObtainableItems() throws Exception {
        int nether = netherChapter();
        for (int n = 1; n <= 4; n++) {
            for (Map<?, ?> m : yml.getMapList("chapitres." + n + ".rite.objets")) {
                String s = spec(m);
                boolean ok = ALWAYS.contains(s) || (n >= nether && NETHER.contains(s));
                assertTrue(ok, "rite du chapitre " + n + " : « " + s + " » n'est pas toujours obtenable "
                        + "(un rite ne se relance pas : la partie serait bloquée)");
            }
        }
    }

    @Test
    void netherItemsOnlyOnceTheNetherIsOpen() throws Exception {
        int nether = netherChapter();
        for (int n = 1; n < nether; n++) {
            for (Map<?, ?> m : yml.getMapList("chapitres." + n + ".pool")) {
                assertFalse(NETHER.contains(spec(m)) || spec(m).startsWith("#crimson") || spec(m).startsWith("#warped"),
                        "ch. " + n + " : objet du Nether avant son ouverture (chapitre " + nether + ") : " + spec(m));
            }
        }
    }

    @Test
    void biomeDependentItemsStayRareInPools() {
        for (int n = 1; n <= 5; n++) {
            int total = 0;
            int dependent = 0;
            for (Map<?, ?> m : yml.getMapList("chapitres." + n + ".pool")) {
                int w = m.get("poids") instanceof Number p ? p.intValue() : 1;
                total += w;
                if (DEPENDENT.contains(spec(m))) {
                    dependent += w;
                }
            }
            assertTrue(total > 0);
            double share = dependent / (double) total;
            assertTrue(share <= 0.25, String.format("ch. %d : %.0f %% du poids du pool dépend d'un biome / d'Orvin (max 25 %%)",
                    n, share * 100));
        }
    }

    @Test
    void startBiomesAreWooded() {
        List<String> start = yml.getStringList("reglages.sanctuaire.biomes-depart");
        assertFalse(start.isEmpty());
        for (String b : start) {
            assertTrue(WOODED.contains(b), "biome de départ sans assez d'arbres pour démarrer : " + b);
        }
    }

    @Test
    void enderPearlsStayReasonable() {
        // le Sceau demande 12 yeux (12 perles) en plus du rite : le rite reste léger (≤ 7 perles à 6 joueurs, ×1,1)
        for (Map<?, ?> m : yml.getMapList("chapitres.4.rite.objets")) {
            if ("ENDER_PEARL".equals(spec(m))) {
                int q = ((Number) m.get("quantite")).intValue();
                assertTrue(Math.round(q * 1.1) <= 7, "rite IV : trop de perles de l'Ender (" + q + ")");
            }
        }
    }
}
