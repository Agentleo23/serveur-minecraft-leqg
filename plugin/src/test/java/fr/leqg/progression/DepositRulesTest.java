package fr.leqg.progression;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DepositRulesTest {

    @Test
    void ordinaryItemsAreTaken() {
        assertFalse(DepositRules.keeps(Material.OAK_LOG, false, false, true));
        assertFalse(DepositRules.keeps(Material.BREAD, false, false, true));
        assertFalse(DepositRules.keeps(Material.IRON_PICKAXE, false, false, false));
    }

    @Test
    void enchantedOrRenamedItemsAreNeverTaken() {
        assertTrue(DepositRules.keeps(Material.IRON_PICKAXE, true, false, false));
        assertTrue(DepositRules.keeps(Material.SHIELD, false, true, false));
        assertTrue(DepositRules.keeps(Material.OAK_LOG, false, true, true));
    }

    @Test
    void preciousFoodIsKeptByGenericLinesOnly() {
        // « Nourriture (au choix) » ne doit pas avaler les pommes ni les carottes dorées…
        assertTrue(DepositRules.keeps(Material.GOLDEN_APPLE, false, false, true));
        assertTrue(DepositRules.keeps(Material.ENCHANTED_GOLDEN_APPLE, false, false, true));
        assertTrue(DepositRules.keeps(Material.GOLDEN_CARROT, false, false, true));
        // … mais une offrande qui réclame nommément une pomme dorée la reçoit.
        assertFalse(DepositRules.keeps(Material.GOLDEN_APPLE, false, false, false));
        assertFalse(DepositRules.keeps(Material.GOLDEN_CARROT, false, false, false));
    }

    @Test
    void verdictNamesTheReason() {
        assertEquals(DepositRules.Verdict.TAKE, DepositRules.verdict(Material.OAK_LOG, false, false, false, false, true));
        assertEquals(DepositRules.Verdict.WORN, DepositRules.verdict(Material.IRON_PICKAXE, false, true, false, false, false));
        assertEquals(DepositRules.Verdict.ENCHANTED, DepositRules.verdict(Material.IRON_PICKAXE, false, true, true, false, false));
        assertEquals(DepositRules.Verdict.RENAMED, DepositRules.verdict(Material.IRON_PICKAXE, false, true, true, true, false));
        assertEquals(DepositRules.Verdict.SPECIAL, DepositRules.verdict(Material.ECHO_SHARD, true, false, false, true, false));
        assertEquals(DepositRules.Verdict.PRECIOUS, DepositRules.verdict(Material.GOLDEN_APPLE, false, false, false, false, true));
    }

    @Test
    void tallyIsReadableFrench() {
        DepositRules.Tally t = new DepositRules.Tally();
        assertTrue(t.isEmpty());
        t.add(DepositRules.Verdict.WORN, 1);
        t.add(DepositRules.Verdict.WORN, 1);
        t.add(DepositRules.Verdict.ENCHANTED, 1);
        t.add(DepositRules.Verdict.TAKE, 5); // ignoré : ce qui est pris n'est pas « gardé »
        t.add(DepositRules.Verdict.PRECIOUS, 3);
        assertEquals(6, t.total());
        assertEquals("1 enchanté, 2 usés, 3 précieux", t.describe());
        DepositRules.Tally all = new DepositRules.Tally();
        all.addAll(t);
        all.add(DepositRules.Verdict.RENAMED, 2);
        assertEquals("2 renommés, 1 enchanté, 2 usés, 3 précieux", all.describe());
    }

    /**
     * Bouton « Déposer » : dans la main secondaire, il prend une pile de choses qu'on use (torches, nourriture,
     * flèches), jamais l'équipement qu'on y tient pour s'en servir. (Un clic sur la ligne de l'objet le prend.)
     */
    @Test
    void depositAllLeavesTheEquipmentHeldInTheOffHand() {
        // empilables, offerts depuis la main secondaire
        assertTrue(DepositRules.depositAllTakesOffHand(Material.TORCH, 64));
        assertTrue(DepositRules.depositAllTakesOffHand(Material.BREAD, 64));
        assertTrue(DepositRules.depositAllTakesOffHand(Material.ARROW, 64));
        assertTrue(DepositRules.depositAllTakesOffHand(Material.FIREWORK_ROCKET, 64));
        assertTrue(DepositRules.depositAllTakesOffHand(Material.EGG, 16));
        // une seule pièce : bouclier, totem, outils… jamais pris par « Déposer »
        assertFalse(DepositRules.depositAllTakesOffHand(Material.SHIELD, 1));
        assertFalse(DepositRules.depositAllTakesOffHand(Material.TOTEM_OF_UNDYING, 1));
        assertFalse(DepositRules.depositAllTakesOffHand(Material.IRON_PICKAXE, 1));
        assertFalse(DepositRules.depositAllTakesOffHand(Material.SPYGLASS, 1));
        // empilables, mais tenus pour s'en servir : boussole, horloge, carte
        assertFalse(DepositRules.depositAllTakesOffHand(Material.COMPASS, 64));
        assertFalse(DepositRules.depositAllTakesOffHand(Material.RECOVERY_COMPASS, 64));
        assertFalse(DepositRules.depositAllTakesOffHand(Material.CLOCK, 64));
        assertFalse(DepositRules.depositAllTakesOffHand(Material.FILLED_MAP, 64));
        assertFalse(DepositRules.depositAllTakesOffHand(Material.MAP, 64));
        // objet rendu non empilable par une donnée (taille maximale 1, comme le talkie) : une pièce d'équipement
        assertFalse(DepositRules.depositAllTakesOffHand(Material.TORCH, 1));
    }

    @Test
    void impossibleLinesAreDetected() {
        assertNull(DepositRules.impossibleReason(List.of(Material.OAK_LOG, Material.BIRCH_LOG), true));
        // un tag fait uniquement de trésors, sur une ligne « au choix » : jamais rempli
        assertNotNull(DepositRules.impossibleReason(List.of(Material.GOLDEN_APPLE, Material.ENCHANTED_GOLDEN_APPLE), true));
        // … mais demandé nommément, c'est possible
        assertNull(DepositRules.impossibleReason(List.of(Material.GOLDEN_APPLE), false));
        // le trident ne se trouve jamais neuf (lâché usé par les noyés)
        assertNotNull(DepositRules.impossibleReason(List.of(Material.TRIDENT), false));
        assertNotNull(DepositRules.impossibleReason(List.of(), true));
    }

    /**
     * Objets qui portent TOUJOURS des données en plus quand on les obtient (enchantements stockés, contenu de
     * potion, auteur, numéro de carte, motifs, vol, profil, instrument…) : aucune de ces données n'est un
     * enchantement, un nom donné à l'enclume ou de l'usure, donc un exemplaire neuf demandé nommément est pris.
     * (Le livre enchanté porte des enchantements STOCKÉS, pas des enchantements : il n'est pas « enchanté ».)
     */
    @Test
    void itemsThatAlwaysCarryDataAreAcceptedWhenAskedByName() {
        for (Material m : List.of(Material.ENCHANTED_BOOK, Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION,
                Material.TIPPED_ARROW, Material.SUSPICIOUS_STEW, Material.WRITTEN_BOOK, Material.FILLED_MAP,
                Material.WHITE_BANNER, Material.FIREWORK_ROCKET, Material.FIREWORK_STAR, Material.PLAYER_HEAD,
                Material.GOAT_HORN, Material.OMINOUS_BOTTLE, Material.CROSSBOW, Material.SHIELD)) {
            assertEquals(DepositRules.Verdict.TAKE, DepositRules.verdict(m, false, false, false, false, false), m.name());
            assertNull(DepositRules.impossibleReason(List.of(m), false), m.name());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Le chapitres.yml livré : chaque ligne doit accepter un objet NEUF
    // ════════════════════════════════════════════════════════════

    /** Un objet ordinaire de chaque tag utilisé dans chapitres.yml (tags vanilla de Minecraft 26.3). */
    private static final Map<String, Material> TAG_EXAMPLE = Map.ofEntries(
            Map.entry("logs", Material.OAK_LOG), Map.entry("planks", Material.OAK_PLANKS),
            Map.entry("wool", Material.WHITE_WOOL), Map.entry("beds", Material.RED_BED),
            Map.entry("saplings", Material.OAK_SAPLING), Map.entry("small_flowers", Material.POPPY),
            Map.entry("flowers", Material.POPPY), Map.entry("coals", Material.COAL),
            Map.entry("stone_tool_materials", Material.COBBLESTONE), Map.entry("meat", Material.BEEF),
            Map.entry("fishes", Material.COD), Map.entry("eggs", Material.EGG), Map.entry("lanterns", Material.LANTERN),
            Map.entry("rails", Material.RAIL), Map.entry("stone_bricks", Material.STONE_BRICKS),
            Map.entry("soul_fire_base_blocks", Material.SOUL_SAND), Map.entry("crimson_stems", Material.CRIMSON_STEM),
            Map.entry("warped_stems", Material.WARPED_STEM), Map.entry("glazed_terracotta", Material.WHITE_GLAZED_TERRACOTTA),
            Map.entry("concrete", Material.WHITE_CONCRETE), Map.entry("leaves", Material.OAK_LEAVES),
            Map.entry("wool_carpets", Material.WHITE_CARPET), Map.entry("terracotta", Material.TERRACOTTA),
            Map.entry("candles", Material.CANDLE), Map.entry("sand", Material.SAND), Map.entry("dirt", Material.DIRT));

    @Test
    void everyShippedPoolAndRiteEntryAcceptsAFreshVanillaItem() throws Exception {
        YamlConfiguration yml = new YamlConfiguration();
        try (var in = DepositRulesTest.class.getClassLoader().getResourceAsStream("chapitres.yml")) {
            assertNotNull(in, "chapitres.yml présent dans les ressources");
            yml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (int n = 1; n <= 5; n++) {
            List<Map<?, ?>> entries = new ArrayList<>(yml.getMapList("chapitres." + n + ".pool"));
            entries.addAll(yml.getMapList("chapitres." + n + ".rite.objets"));
            for (Map<?, ?> e : entries) {
                checked++;
                String spec = String.valueOf(e.get("objet")).split("\\|")[0].trim();
                String ctx = "chapitre " + n + " : " + spec;
                Material fresh;
                boolean generic;
                if (spec.startsWith("#")) {
                    fresh = TAG_EXAMPLE.get(spec.substring(1));
                    generic = true;
                    if (fresh == null) {
                        problems.add(ctx + " : tag sans exemple connu (ajouter un objet ordinaire du tag à TAG_EXAMPLE)");
                        continue;
                    }
                } else if (spec.startsWith("@")) {
                    fresh = Material.BREAD;
                    generic = true;
                } else {
                    fresh = Material.getMaterial(spec);
                    generic = false;
                    if (fresh == null) {
                        problems.add(ctx + " : matériau inconnu");
                        continue;
                    }
                }
                // objet neuf : ni spécial, ni usé, ni enchanté, ni renommé
                if (DepositRules.verdict(fresh, false, false, false, false, generic) != DepositRules.Verdict.TAKE) {
                    problems.add(ctx + " : un objet neuf (" + fresh + ") serait gardé par le joueur");
                }
                String why = DepositRules.impossibleReason(List.of(fresh), generic);
                if (why != null) {
                    problems.add(ctx + " : " + why);
                }
            }
        }
        assertTrue(checked > 100, "toutes les lignes lues (" + checked + ")");
        assertTrue(problems.isEmpty(), "lignes impossibles à remplir : " + problems);
    }
}
