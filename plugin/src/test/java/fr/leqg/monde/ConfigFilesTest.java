package fr.leqg.monde;

import fr.leqg.monde.coffre.ChestConfig;
import fr.leqg.monde.coffre.LootTable;
import fr.leqg.monde.marchand.MerchantConfig;
import fr.leqg.monde.marchand.OfferDef;
import fr.leqg.monde.nuit.NightConfig;
import fr.leqg.monde.pnj.NpcConfig;
import fr.leqg.monde.quete.QuestConfig;
import fr.leqg.monde.quete.QuestDef;
import fr.leqg.monde.quete.QuestType;
import fr.leqg.monde.util.ItemDef;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.Context;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.ParsingException;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Valide les fichiers de configuration livrés dans le jar : lecture sans avertissement, contenu
 * suffisant et cohérent (objets, créatures, biomes, enchantements, potions existants), et MiniMessage
 * correct (aucune balise inconnue ou mal écrite).
 */
class ConfigFilesTest {

    /** Biomes de Paper 26.3 (org.bukkit.block.Biome). */
    private static final Set<String> BIOMES = Set.of("badlands", "bamboo_jungle", "basalt_deltas", "beach",
            "birch_forest", "cherry_grove", "cold_ocean", "crimson_forest", "dappled_forest", "dark_forest",
            "deep_cold_ocean", "deep_dark", "deep_frozen_ocean", "deep_lukewarm_ocean", "deep_ocean", "desert",
            "dripstone_caves", "end_barrens", "end_highlands", "end_midlands", "eroded_badlands", "flower_forest",
            "forest", "frozen_ocean", "frozen_peaks", "frozen_river", "grove", "ice_spikes", "jagged_peaks", "jungle",
            "lukewarm_ocean", "lush_caves", "mangrove_swamp", "meadow", "mushroom_fields", "nether_wastes", "ocean",
            "old_growth_birch_forest", "old_growth_pine_taiga", "old_growth_spruce_taiga", "pale_garden", "plains",
            "river", "savanna", "savanna_plateau", "small_end_islands", "snowy_beach", "snowy_plains", "snowy_slopes",
            "snowy_taiga", "soul_sand_valley", "sparse_jungle", "stony_peaks", "stony_shore", "sulfur_caves",
            "sunflower_plains", "swamp", "taiga", "the_end", "the_void", "warm_ocean", "warped_forest",
            "windswept_forest", "windswept_gravelly_hills", "windswept_hills", "windswept_savanna", "wooded_badlands");
    /** Structures (registre minecraft:worldgen/structure) utilisables dans « necessite.structures ». */
    private static final Set<String> STRUCTURES = Set.of("mineshaft", "mineshaft_mesa", "fortress", "swamp_hut",
            "pillager_outpost", "mansion", "monument", "stronghold", "village_plains", "village_desert",
            "village_savanna", "village_snowy", "village_taiga", "ancient_city", "trial_chambers");
    private static final Set<String> ITEM_TAGS = Set.of("coals", "small_flowers", "flowers", "wool", "logs", "planks",
            "saplings", "fishes", "arrows");
    private static final Set<String> BLOCK_TAGS = Set.of("coal_ores", "copper_ores", "diamond_ores", "emerald_ores",
            "gold_ores", "iron_ores", "lapis_ores", "redstone_ores", "logs");
    private static final Set<String> ENTITY_TAGS = Set.of("zombies", "skeletons", "raiders", "undead", "arthropod", "illager");
    private static final Set<String> ENCHANTS = Set.of("protection", "fire_protection", "feather_falling",
            "blast_protection", "projectile_protection", "respiration", "aqua_affinity", "thorns", "depth_strider",
            "sharpness", "smite", "bane_of_arthropods", "knockback", "fire_aspect", "looting", "efficiency",
            "silk_touch", "unbreaking", "fortune", "power", "punch", "flame", "infinity", "luck_of_the_sea", "lure",
            "mending", "multishot", "quick_charge", "piercing");
    private static final Set<String> POTIONS = Set.of("fire_resistance", "long_fire_resistance", "slow_falling",
            "long_slow_falling", "healing", "strong_healing", "regeneration", "strong_regeneration", "swiftness",
            "strength", "night_vision", "water_breathing");
    /** Remplacements (placeholders) utilisés par le code : tout le reste doit être une vraie balise MiniMessage. */
    private static final Set<String> PLACEHOLDERS = Set.of("joueur", "chapitre", "numero-chapitre", "lueurs", "pages",
            "pages-total", "pnj", "titre", "objectif", "n", "t", "s", "x", "z", "icone", "recompense", "participants",
            "objets", "marque", "barre", "indice", "direction", "distance", "total", "r", "d");

    private static YamlConfiguration load(String name) {
        InputStream in = ConfigFilesTest.class.getResourceAsStream("/" + name);
        assertNotNull(in, name + " absent des ressources");
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    private static void assertNoWarnings(List<String> warnings, String file) {
        assertTrue(warnings.isEmpty(), file + " : " + String.join(" | ", warnings));
    }

    private static void assertMaterial(String name, String ctx) {
        Material m = Material.getMaterial(name.trim().toUpperCase(java.util.Locale.ROOT));
        assertNotNull(m, ctx + " : matériau inconnu " + name);
    }

    private static void assertItemDef(ItemDef d, String ctx) {
        assertMaterial(d.material(), ctx);
        for (String e : d.enchants().keySet()) {
            assertTrue(ENCHANTS.contains(e.replace("minecraft:", "")), ctx + " : enchantement inconnu " + e);
        }
        if (d.potion() != null) {
            assertTrue(POTIONS.contains(d.potion()), ctx + " : potion inconnue " + d.potion());
        }
    }

    /** ItemSpec : MATÉRIAU, #tag, @nourriture, avec « |Nom » facultatif. */
    private static void assertItemSpec(String spec, String ctx) {
        String s = spec.contains("|") ? spec.substring(0, spec.indexOf('|')).trim() : spec.trim();
        if (s.startsWith("@")) {
            assertEquals("@nourriture", s.toLowerCase(java.util.Locale.ROOT), ctx);
        } else if (s.startsWith("#")) {
            assertTrue(ITEM_TAGS.contains(s.substring(1)), ctx + " : tag d'objets inconnu " + s);
        } else {
            assertMaterial(s, ctx);
        }
    }

    // ════════════════════════════════════════════════════════════

    @Test
    void brokenChestFileFallsBackToOriginalPagesAndLoot() throws Exception {
        YamlConfiguration broken = new YamlConfiguration();
        broken.loadFromString("""
                apparition:
                  chance: 0.5
                pages:
                  liste: "aucune"
                butin: [1, 2, 3]
                """);
        YamlConfiguration original = load("coffres.yml");
        List<String> warnings = new ArrayList<>();
        ChestConfig cfg = ChestConfig.parse(broken, original, warnings::add);
        assertEquals(10, cfg.pages().size(), "les dix pages d'origine remplacent la liste cassée");
        assertNotNull(cfg.lootFor(1), "le butin d'origine remplace la section cassée");
        assertNotNull(cfg.lootFor(5));
        assertEquals(0.5, cfg.spawnChance(), 1e-9, "les réglages lisibles du fichier sont gardés");
        assertTrue(warnings.stream().anyMatch(w -> w.contains("pages d'origine")), String.valueOf(warnings));
        assertTrue(warnings.stream().anyMatch(w -> w.contains("butin d'origine")), String.valueOf(warnings));
        // sans valeurs d'origine (ou avec le fichier d'origine lui-même) : pas de repli
        ChestConfig raw = ChestConfig.parse(broken, null, x -> { });
        assertTrue(raw.lootFor(1) == null);
        List<String> none = new ArrayList<>();
        ChestConfig same = ChestConfig.parse(original, original, none::add);
        assertEquals(10, same.pages().size());
        assertTrue(none.isEmpty(), String.valueOf(none));
    }

    @Test
    void questRequirementsAreParsedAndNormalized() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("""
                quetes:
                  avec:
                    pnj: eclaireuse
                    type: chasser
                    titre: "Avec"
                    objectifs: [{ cibles: [CAVE_SPIDER], quantite: 3 }]
                    necessite: { biomes: [" Forest ", forest, plains], structures: [MineShaft, ""] }
                  sans:
                    pnj: oracle
                    type: livrer
                    titre: "Sans"
                    objectifs: [{ objet: TORCH, quantite: 4 }]
                  exploration:
                    pnj: eclaireuse
                    type: explorer
                    titre: "Explo"
                    objectifs: [{ biomes: [desert], nom: "un désert" }]
                """);
        List<String> warnings = new ArrayList<>();
        QuestConfig cfg = QuestConfig.parse(y, warnings::add);
        assertTrue(warnings.isEmpty(), String.valueOf(warnings));
        QuestDef avec = cfg.get("avec");
        assertEquals(List.of("forest", "plains"), avec.needBiomes(), "minuscules, sans doublon ni espace");
        assertEquals(List.of("mineshaft"), avec.needStructures(), "entrée vide ignorée");
        assertTrue(avec.needsLocation());
        assertFalse(cfg.get("sans").needsLocation(), "une livraison sans prérequis ne cherche rien");
        assertTrue(cfg.get("sans").needBiomes().isEmpty() && cfg.get("sans").needStructures().isEmpty());
        assertTrue(cfg.get("exploration").needsLocation(), "une exploration cherche toujours son biome");
    }

    @Test
    void questsFileIsRichAndValid() {
        List<String> warnings = new ArrayList<>();
        QuestConfig cfg = QuestConfig.parse(load("quetes.yml"), warnings::add);
        assertNoWarnings(warnings, "quetes.yml");
        for (String giver : List.of("eclaireuse", "forgeron", "oracle")) {
            assertTrue(cfg.forGiver(giver).size() >= 8, giver + " : au moins 8 quêtes attendues");
        }
        // de la variété à chaque chapitre
        for (int ch = 1; ch <= 5; ch++) {
            for (String giver : List.of("eclaireuse", "forgeron", "oracle")) {
                if (giver.equals("forgeron") && ch < 2) {
                    continue;
                }
                int c = ch;
                long n = cfg.forGiver(giver).stream().filter(q -> q.availableAt(c)).count();
                assertTrue(n >= 3, giver + " : seulement " + n + " quête(s) au chapitre " + ch);
            }
        }
        for (QuestDef q : cfg.quests().values()) {
            String ctx = "quête " + q.id();
            assertTrue(q.giver().equals("eclaireuse") || q.giver().equals("forgeron") || q.giver().equals("oracle"), ctx);
            if (q.giver().equals("forgeron")) {
                assertTrue(q.chapterMin() >= 2, ctx + " : Bram n'arrive qu'au chapitre 2");
            }
            assertFalse(q.intro().isBlank(), ctx + " : intro manquante");
            assertFalse(q.completion().isBlank(), ctx + " : réplique de fin manquante");
            assertFalse(q.description().isBlank(), ctx + " : description manquante");
            assertTrue(q.reward().lueurs() >= 1, ctx + " : une quête doit rapporter au moins une Lueur");
            assertTrue(q.reward().lueurs() <= 8, ctx + " : récompense excessive");
            q.needBiomes().forEach(b -> assertTrue(BIOMES.contains(b), ctx + " : biome requis inconnu " + b));
            q.needStructures().forEach(s -> assertTrue(STRUCTURES.contains(s), ctx + " : structure requise inconnue " + s));
            // une créature qui ne naît que dans une structure (cages de mine…) : la quête doit l'exiger
            if (q.type() == QuestType.CHASSER && q.objectives().stream()
                    .anyMatch(o -> o.targets().size() == 1 && o.targets().get(0).equalsIgnoreCase("CAVE_SPIDER"))) {
                assertTrue(q.needStructures().contains("mineshaft"),
                        ctx + " : les araignées venimeuses ne naissent que dans les mines (necessite.structures)");
            }
            // pas de pommes sans chênes
            if (q.type() == QuestType.LIVRER && q.objectives().stream()
                    .anyMatch(o -> o.targets().get(0).equalsIgnoreCase("APPLE"))) {
                assertFalse(q.needBiomes().isEmpty(), ctx + " : des pommes exigent un biome à chênes (necessite.biomes)");
            }
            for (ItemDef d : q.reward().items()) {
                assertItemDef(d, ctx + " (récompense)");
            }
            for (QuestDef.Objective o : q.objectives()) {
                assertTrue(o.amount() >= 1 && o.amount() <= 64, ctx + " : quantité hors bornes " + o.amount());
                switch (q.type()) {
                    case LIVRER -> o.targets().forEach(t -> assertItemSpec(t, ctx));
                    case CHASSER -> o.targets().forEach(t -> {
                        if (t.startsWith("#")) {
                            assertTrue(ENTITY_TAGS.contains(t.substring(1)), ctx + " : tag de créatures inconnu " + t);
                        } else if (!t.equalsIgnoreCase("@monstre")) {
                            EntityType.valueOf(t.toUpperCase(java.util.Locale.ROOT)); // lève si inconnu
                        }
                    });
                    case MINER -> o.targets().forEach(t -> {
                        if (t.startsWith("#")) {
                            assertTrue(BLOCK_TAGS.contains(t.substring(1)), ctx + " : tag de blocs inconnu " + t);
                        } else {
                            assertMaterial(t, ctx);
                        }
                    });
                    case EXPLORER -> {
                        assertFalse(o.targets().isEmpty(), ctx);
                        o.targets().forEach(b -> assertTrue(BIOMES.contains(b), ctx + " : biome inconnu " + b));
                        assertNotNull(o.name(), ctx + " : un objectif d'exploration doit être nommé");
                    }
                    case PECHER -> o.targets().forEach(t -> assertItemSpec(t, ctx));
                    case COFFRES -> assertTrue(o.amount() <= 5, ctx + " : trop de coffres demandés");
                }
            }
        }
        long explorers = cfg.quests().values().stream().filter(q -> q.type() == QuestType.EXPLORER).count();
        assertTrue(explorers >= 6, "assez de quêtes d'exploration pour pousser à libérer la Brume");
        assertTrue(cfg.quests().values().stream().anyMatch(q -> q.type() == QuestType.COFFRES));
        assertTrue(cfg.quests().values().stream().anyMatch(q -> q.type() == QuestType.PECHER));
    }

    @Test
    void npcFileHasEveryVoice() {
        List<String> warnings = new ArrayList<>();
        NpcConfig cfg = NpcConfig.parse(load("pnj.yml"), warnings::add);
        assertNoWarnings(warnings, "pnj.yml");
        assertEquals("mannequin", cfg.entityType());
        for (String id : NpcConfig.IDS) {
            NpcConfig.NpcDef d = cfg.npc(id);
            assertNotNull(d, id);
            assertFalse(d.greetings().pool(5).isEmpty(), id + " : salutations");
            assertTrue(d.talk().size() >= 5, id + " : pas assez de conversations");
            assertFalse(d.story().isEmpty(), id + " : histoire");
            assertFalse(d.hitLines().isEmpty(), id + " : réaction aux coups");
            assertFalse(d.noQuest().isEmpty(), id + " : réplique sans quête");
            assertTrue(d.textColor().startsWith("#") && d.color().startsWith("#"), id + " : couleurs");
            assertFalse(d.equipment().isEmpty(), id + " : équipement");
            d.equipment().values().forEach(w -> assertMaterial(w.material(), id + " (équipement)"));
        }
        assertEquals(2, cfg.npc("forgeron").chapterMin());
        assertEquals(2, cfg.npc("marchand").chapterMin());
        NpcConfig.NpcDef elya = cfg.npc("oracle");
        for (int ch = 1; ch <= 5; ch++) {
            assertFalse(elya.story().chapterOnly(ch).isEmpty(), "Elya raconte le chapitre " + ch);
            assertTrue(elya.hints().chapterOnly(ch).size() >= 3, "Elya : indices du chapitre " + ch);
        }
        for (int ch = 2; ch <= 5; ch++) {
            assertFalse(cfg.chapterReactions(ch).isEmpty(), "réactions au chapitre " + ch);
        }
        assertTrue(cfg.victoryReactions().size() >= 3, "réactions à la victoire");
    }

    @Test
    void merchantFileIsUsefulAndValid() {
        List<String> warnings = new ArrayList<>();
        MerchantConfig cfg = MerchantConfig.parse(load("marchand.yml"), warnings::add);
        assertNoWarnings(warnings, "marchand.yml");
        assertEquals(2, cfg.minChapter());
        assertEquals(0.5, cfg.probability(), 1e-9);
        assertTrue(cfg.offers().size() >= 30, "assez de marchandises variées");
        for (int ch = 2; ch <= 5; ch++) {
            int c = ch;
            long n = cfg.offers().stream().filter(o -> o.availableAt(c)).count();
            assertTrue(n >= cfg.offerCount() + 3, "chapitre " + ch + " : pas assez d'offres pour varier les visites");
        }
        boolean sapling = false;
        boolean pearl4 = false;
        for (OfferDef o : cfg.offers()) {
            String ctx = "offre " + o.id();
            assertItemDef(o.result(), ctx);
            o.price().forEach(p -> assertItemDef(p, ctx + " (prix)"));
            o.sourceBiomes().forEach(b -> assertTrue(BIOMES.contains(b.replace("minecraft:", "")), ctx + " : biome inconnu " + b));
            sapling |= o.result().material().endsWith("_SAPLING");
            pearl4 |= o.result().material().equals("ENDER_PEARL") && o.chapterMin() == 4;
        }
        assertTrue(sapling, "Orvin vend des pousses");
        assertTrue(pearl4, "Orvin vend des perles de l'Ender (chères) dès le chapitre 4");
        assertTrue(cfg.offers().stream().anyMatch(o -> o.price().stream().anyMatch(p -> p.material().equals("EMERALD"))));
        assertTrue(cfg.offers().stream().anyMatch(o -> o.price().stream().noneMatch(p -> p.material().equals("EMERALD"))),
                "paiement aussi en objets courants");
    }

    @Test
    void chestFileHasTenPagesAndLoot() {
        List<String> warnings = new ArrayList<>();
        ChestConfig cfg = ChestConfig.parse(load("coffres.yml"), warnings::add);
        assertNoWarnings(warnings, "coffres.yml");
        assertEquals(0.25, cfg.spawnChance(), 1e-9);
        assertEquals(Set.of("LUEUR"), cfg.causes());
        assertEquals(10, cfg.pages().size(), "dix Pages perdues d'Aldric");
        int prev = 1;
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
        for (ChestConfig.PageDef p : cfg.pages()) {
            assertTrue(p.chapterMin() >= prev, "les pages suivent l'avancée des chapitres");
            prev = p.chapterMin();
            assertFalse(p.title().isBlank());
            assertFalse(p.bookPages().isEmpty());
            for (String bp : p.bookPages()) {
                String text = plain.serialize(MiniMessage.miniMessage().deserialize(bp));
                assertTrue(text.length() <= 260, "page « " + p.title() + " » trop longue pour une page de livre ("
                        + text.length() + " caractères)");
            }
        }
        assertEquals(1, cfg.pages().get(0).chapterMin());
        assertTrue(cfg.pages().get(9).chapterMin() >= 4, "la dernière page attend la fin de l'aventure");
        for (int ch = 1; ch <= 5; ch++) {
            LootTable t = cfg.lootFor(ch);
            assertNotNull(t, "butin du chapitre " + ch);
            assertTrue(t.entries().size() >= 10, "butin varié au chapitre " + ch);
            assertTrue(t.rollsMax() <= 8, "pas plus de 8 objets différents (une case reste libre pour la page)");
            for (LootTable.Entry e : t.entries()) {
                assertItemDef(e.item(), "butin ch." + ch);
                assertTrue(e.max() <= 64, "butin ch." + ch + " : quantité excessive " + e.item().material());
            }
        }
        assertTrue(cfg.finalLueurs() > 0);
    }

    @Test
    void eventsFileIsValid() {
        List<String> warnings = new ArrayList<>();
        NightConfig cfg = NightConfig.parse(load("evenements.yml"), warnings::add);
        assertNoWarnings(warnings, "evenements.yml");
        assertTrue(cfg.enabled());
        assertEquals(2, cfg.minChapter());
        assertEquals(0.15, cfg.probability(), 1e-9);
        assertEquals(0.5, cfg.healthBonus(), 1e-9);
        assertEquals(2.0, cfg.lootMultiplier(), 1e-9);
        assertEquals(2.0, cfg.xpMultiplier(), 1e-9);
        assertEquals(2, cfg.rewardAt(2));
        assertEquals(4, cfg.rewardAt(5));
        assertTrue(cfg.preventSleep());
    }

    // ════════════════════════════════════════════════════════════
    //  Après la victoire : la Brume est vaincue, plus de combat à préparer
    // ════════════════════════════════════════════════════════════

    /** Morceaux de répliques qui contrediraient la victoire (Brume présente, combat final à venir). */
    private static final List<String> STALE_AFTER_VICTORY = List.of("m'appelle", "traverse la Brume",
            "Douze yeux pour ouvrir", "Il en faut douze", "affronter l'Ombre",
            "Le Sceau s'est ouvert", "botter les écailles", "Garde ta force pour l'Ombre", "Avant de partir",
            "la Brume sent", "Coffres de Brume", "Brisez-les d'abord", "allez affronter",
            // quêtes de Sila : les perles ne servent plus au Sceau (déjà ouvert) après la victoire
            "pas de Sceau", "Si on veut des Yeux de l'Ombre", "Il nous faut leurs perles");

    private static void assertNoStaleLine(List<List<String>> pool, String ctx) {
        assertFalse(pool.isEmpty(), ctx + " : aucune réplique après la victoire");
        for (List<String> conv : pool) {
            for (String line : conv) {
                for (String bad : STALE_AFTER_VICTORY) {
                    assertFalse(line.contains(bad), ctx + " : « " + line + " » contredit la victoire");
                }
            }
        }
    }

    @Test
    void gardiensDoNotTalkOfTheBrumeAfterTheVictory() {
        NpcConfig cfg = NpcConfig.parse(load("pnj.yml"), w -> { });
        for (String id : NpcConfig.IDS) {
            NpcConfig.NpcDef d = cfg.npc(id);
            assertNoStaleLine(d.greetings().pool(5, true), id + " salutations");
            assertNoStaleLine(d.talk().pool(5, true), id + " parler");
            assertNoStaleLine(NpcConfig.ORACLE.equals(id) ? d.story().chapterOnly(5, true) : d.story().pool(5, true),
                    id + " histoire");
            assertNoStaleLine(d.hitLines().pool(5, true), id + " coup");
            assertNoStaleLine(d.noQuest().pool(5, true), id + " sans quête");
            assertTrue(d.talk().pool(5, true).size() >= 4, id + " : assez de conversations après la victoire");
        }
        assertNoStaleLine(cfg.npc(NpcConfig.ORACLE).hints().pool(5, true), "indices d'Elya");
        // avant la victoire, rien ne change : Elya parle toujours du Sceau au chapitre 5
        assertTrue(cfg.npc(NpcConfig.ORACLE).hints().pool(5, false).stream().anyMatch(c -> c.get(0).contains("douze")));
    }

    @Test
    void orvinAndChestsAfterTheVictory() {
        YamlConfiguration m = load("marchand.yml");
        List<String> farewells = m.getStringList("textes.apres-victoire.au-revoir");
        assertTrue(farewells.size() >= 3, "au revoir d'Orvin après la victoire");
        farewells.forEach(f -> assertNoStaleLine(List.of(List.of(f)), "au revoir d'Orvin"));
        String depart = m.getString("textes.apres-victoire.depart", "");
        assertFalse(depart.isBlank());
        assertFalse(depart.contains("dans la Brume"), depart);
        assertTrue(m.getStringList("textes.au-revoir").stream().anyMatch(f -> f.contains("Brume")),
                "avant la victoire, Orvin repart toujours dans la Brume");
        String chest = load("coffres.yml").getString("textes.casser-interdit-victoire", "");
        assertFalse(chest.isBlank());
        assertFalse(chest.contains("Brume"), chest);
    }

    @Test
    void questsOfferedAfterTheVictoryStillMakeSense() {
        QuestConfig cfg = QuestConfig.parse(load("quetes.yml"), w -> { });
        Set<String> before = Set.of("sila-pays-de-l-ombre", "sila-foret-bleue", "sila-grandes-silhouettes",
                "bram-fleches-pour-l-ombre", "bram-blindage", "elya-souvenirs-enfouis", "elya-murmures-d-aldric",
                "elya-derniere-veillee");
        for (String id : before) {
            assertFalse(cfg.get(id).afterVictory(), id + " : seulement avant la victoire");
        }
        for (String giver : List.of(NpcConfig.ECLAIREUSE, NpcConfig.FORGERON, NpcConfig.ORACLE)) {
            List<QuestDef> after = cfg.forGiver(giver).stream().filter(q -> q.availableAt(5, true)).toList();
            assertTrue(after.size() >= 4, giver + " : assez de quêtes après la victoire (" + after.size() + ")");
            for (QuestDef q : after) {
                assertNotEquals(QuestType.COFFRES, q.type(), q.id() + " : plus de Coffres de Brume après la victoire");
                assertNoStaleLine(List.of(List.of(q.title(), q.description(), q.intro(), q.completion())), "quête " + q.id());
            }
        }
        // les deux quêtes de perles de Sila (les Yeux de l'Ombre pour le Sceau) : avant la victoire seulement
        for (String id : List.of("sila-grandes-silhouettes", "sila-foret-bleue")) {
            assertTrue(cfg.get(id).availableAt(5, false), id + " : proposée au chapitre 5 avant la victoire");
            assertFalse(cfg.get(id).availableAt(5, true), id + " : plus proposée après la victoire");
        }
    }

    @Test
    void questRewardsNoLongerPromiseLueursAfterTheVictory() {
        // après la victoire, les Lueurs ne libèrent plus rien : ni données ni annoncées (« Récompense : 60 XP »)
        assertEquals(3, fr.leqg.monde.quete.QuestManager.lueursReward(3, false, false));
        assertEquals(0, fr.leqg.monde.quete.QuestManager.lueursReward(3, true, false));
        // partie remise à zéro en attente : elles ne seraient pas comptées, la récompense ne les annonce pas
        assertEquals(0, fr.leqg.monde.quete.QuestManager.lueursReward(3, false, true));
        assertEquals(0, fr.leqg.monde.quete.QuestManager.lueursReward(-2, false, false));
    }

    // ════════════════════════════════════════════════════════════
    //  Titres des fenêtres : lisibles sur le gris clair (#C6C6C6) des fenêtres vanilla
    // ════════════════════════════════════════════════════════════

    private static double luminance(int rgb) {
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = ((rgb >> (16 - 8 * i)) & 0xFF) / 255.0;
            c[i] = v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    private static net.kyori.adventure.text.format.TextColor firstColor(Component c) {
        if (c.color() != null) {
            return c.color();
        }
        for (Component child : c.children()) {
            net.kyori.adventure.text.format.TextColor tc = firstColor(child);
            if (tc != null) {
                return tc;
            }
        }
        return null;
    }

    private static void assertReadableTitle(String mini, String ctx) {
        net.kyori.adventure.text.format.TextColor color = firstColor(MiniMessage.miniMessage().deserialize(mini));
        assertNotNull(color, ctx + " : couleur explicite attendue");
        double contrast = (luminance(0xC6C6C6) + 0.05) / (luminance(color.value()) + 0.05);
        assertTrue(contrast >= 4.5, ctx + " : « " + mini + " » illisible sur le fond des fenêtres (contraste "
                + String.format(java.util.Locale.ROOT, "%.1f", contrast) + ":1)");
    }

    @Test
    void containerTitlesAreReadable() {
        assertReadableTitle(load("coffres.yml").getString("apparition.nom"), "titre du Coffre de Brume");
        assertReadableTitle(load("marchand.yml").getString("textes.titre-menu"), "titre du bric-à-brac d'Orvin");
        // les anciennes couleurs, refusées par ce test : bleu-gris pâle (≈ 1,1:1) et vert vif (≈ 1,8:1)
        double pale = (luminance(0xC6C6C6) + 0.05) / (luminance(0xB8C6DB) + 0.05);
        assertTrue(pale < 1.5, "contrôle du calcul : " + pale);
    }

    // ════════════════════════════════════════════════════════════
    //  MiniMessage : aucune balise inconnue dans les textes
    // ════════════════════════════════════════════════════════════

    @Test
    void allTextsAreValidMiniMessage() {
        TagResolver placeholders = new TagResolver() {
            @Override
            public Tag resolve(String name, ArgumentQueue arguments, Context ctx) throws ParsingException {
                return PLACEHOLDERS.contains(name) ? Tag.preProcessParsed("X") : null;
            }

            @Override
            public boolean has(String name) {
                return PLACEHOLDERS.contains(name);
            }
        };
        MiniMessage mm = MiniMessage.miniMessage();
        List<String> errors = new ArrayList<>();
        for (String file : List.of("pnj.yml", "quetes.yml", "marchand.yml", "coffres.yml", "evenements.yml")) {
            walk(load(file), file, (path, text) -> {
                if (path.endsWith(".texture") || path.contains(".son") || path.contains("sons.")
                        || path.endsWith("son-debut") || path.contains("objet") || path.contains("cibles")
                        || path.contains("biomes") || path.contains("prix") || path.contains("donne")
                        || path.contains("potion") || path.contains(".type") || path.contains("modele")
                        || path.contains("profession") || path.contains("causes") || path.contains("motif")
                        || path.contains("materiau") || path.contains("couleur") || path.contains("ignorer")
                        || path.contains("recompense-objets")) {
                    return; // valeurs techniques
                }
                Component c = mm.deserialize(text, placeholders);
                String plainText = PlainTextComponentSerializer.plainText().serialize(c);
                if (plainText.contains("<") || plainText.contains(">")) {
                    errors.add(file + " → " + path + " : balise inconnue ou mal fermée dans « " + text + " »");
                }
            });
        }
        if (!errors.isEmpty()) {
            fail(String.join("\n", errors));
        }
    }

    private interface Visitor {
        void visit(String path, String text);
    }

    private static void walk(ConfigurationSection s, String prefix, Visitor v) {
        for (Map.Entry<String, Object> e : s.getValues(false).entrySet()) {
            walkValue(prefix + "." + e.getKey(), e.getValue(), v);
        }
    }

    private static void walkValue(String path, Object o, Visitor v) {
        if (o instanceof ConfigurationSection cs) {
            walk(cs, path, v);
        } else if (o instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) {
                walkValue(path + "." + e.getKey(), e.getValue(), v);
            }
        } else if (o instanceof List<?> l) {
            for (int i = 0; i < l.size(); i++) {
                walkValue(path + "[" + i + "]", l.get(i), v);
            }
        } else if (o instanceof String str) {
            v.visit(path, str);
        }
    }
}
