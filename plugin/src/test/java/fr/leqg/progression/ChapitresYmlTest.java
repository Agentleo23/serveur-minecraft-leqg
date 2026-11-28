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
        assertEquals(33, yml.getInt("reglages.sanctuaire.pourcentage-sommeil"));
        assertEquals(6, yml.getInt("reglages.offrandes.distance-depot"));
        assertTrue(yml.getInt("reglages.offrandes.relances-par-offrande") >= 1);
        assertFalse(yml.getStringList("reglages.victoire.messages").isEmpty());
    }

    /**
     * Environ un tiers des joueurs doivent dormir. Formule de Paper 26.3 (SleepStatus.sleepersNeeded) :
     * max(1, ceil(joueurs × pourcentage / 100)) — avec 34 %, il en faudrait 3 sur 6.
     */
    @Test
    void aboutAThirdOfThePlayersMustSleep() {
        int pct = yml.getInt("reglages.sanctuaire.pourcentage-sommeil");
        int[] expected = {1, 1, 1, 2, 2, 2}; // 1 à 6 joueurs
        for (int players = 1; players <= expected.length; players++) {
            int needed = Math.max(1, (int) Math.ceil(players * pct / 100.0f));
            assertEquals(expected[players - 1], needed, "joueurs : " + players + ", pourcentage : " + pct);
        }
    }

    // ── Récit des grands moments : chapitres.yml (récit) + pnj.yml (réactions des Gardiens) ──

    /** Début de ligne d'un Gardien qui parle : « <#couleur><b>Nom</b></#couleur> ». */
    private static final java.util.regex.Pattern SPEAKER = java.util.regex.Pattern.compile("^<(#[0-9a-fA-F]{6})><b>([^<]+)</b>");

    private static YamlConfiguration pnj() throws Exception {
        try (var in = ChapitresYmlTest.class.getClassLoader().getResourceAsStream("pnj.yml")) {
            assertNotNull(in, "pnj.yml présent dans les ressources");
            YamlConfiguration p = new YamlConfiguration();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return p;
        }
    }

    /** Toutes les lignes de récit de chapitres.yml (intros, annonces des rites, victoire avec et sans héros). */
    private static List<String> narrationLines() {
        List<String> all = new java.util.ArrayList<>(yml.getStringList("reglages.victoire.messages"));
        all.addAll(yml.getStringList("reglages.victoire.messages-sans-heros"));
        for (int n = 1; n <= 5; n++) {
            all.addAll(yml.getStringList("chapitres." + n + ".intro"));
            all.addAll(yml.getStringList("chapitres." + n + ".rite.annonce"));
        }
        return all;
    }

    /** Gardien (id de pnj.yml) qui parle dans cette ligne de chapitres.yml, ou null (ligne de récit). */
    private static String speaker(String line, YamlConfiguration p) {
        var m = SPEAKER.matcher(line);
        if (!m.find()) {
            return null;
        }
        for (String id : p.getConfigurationSection("gardiens").getKeys(false)) {
            if (m.group(2).equals(p.getString("gardiens." + id + ".nom"))) {
                return id;
            }
        }
        return "inconnu:" + m.group(2);
    }

    @Test
    void gardiensSpeakWithTheirInGameNameAndColours() throws Exception {
        YamlConfiguration p = pnj();
        for (String line : narrationLines()) {
            boolean dialogue = line.contains("<dark_gray>»</dark_gray>");
            String id = speaker(line, p);
            assertEquals(dialogue, id != null, "réplique sans Gardien reconnu (ou Gardien sans « » ») : " + line);
            if (id == null) {
                continue;
            }
            assertFalse(id.startsWith("inconnu:"), "Gardien inconnu de pnj.yml : " + line);
            String g = "gardiens." + id + ".";
            String color = p.getString(g + "couleur").toLowerCase(Locale.ROOT);
            String text = p.getString(g + "couleur-texte").toLowerCase(Locale.ROOT);
            String expected = "<" + color + "><b>" + p.getString(g + "nom") + "</b></" + color + "> <dark_gray>»</dark_gray> <" + text + ">";
            assertTrue(line.toLowerCase(Locale.ROOT).startsWith(expected.toLowerCase(Locale.ROOT)),
                    "même nom et mêmes couleurs que dans le jeu (pnj.yml) : attendu « " + expected + "… » dans " + line);
            assertTrue(line.toLowerCase(Locale.ROOT).endsWith("</" + text + ">"), "texte à la couleur du Gardien : " + line);
        }
        // anciennes présentations (« Elya l'Oracle », autres couleurs) : plus jamais
        for (String line : narrationLines()) {
            for (String old : List.of("Elya l'Oracle</", "Bram le Forgeron</", "Sila l'Éclaireuse</", "#c9b6ff", "#f2a65a", "#ffb3c7", "#7fd1b9")) {
                assertFalse(line.contains(old), "ancienne présentation « " + old + " » : " + line);
            }
        }
    }

    /** Gardiens qui parlent dans une liste de réactions de pnj.yml. */
    private static List<String> reactionSpeakers(List<Map<?, ?>> reactions) {
        List<String> out = new java.util.ArrayList<>();
        for (Map<?, ?> r : reactions) {
            if (r.get("pnj") != null) {
                out.add(String.valueOf(r.get("pnj")));
            }
        }
        return out;
    }

    @Test
    void eachGardienSpeaksOncePerChapterChangeAndVictory() throws Exception {
        YamlConfiguration p = pnj();
        for (int n = 2; n <= 5; n++) {
            List<String> speakers = new java.util.ArrayList<>();
            for (String line : yml.getStringList("chapitres." + n + ".intro")) {
                String id = speaker(line, p);
                if (id != null) {
                    speakers.add(id);
                }
            }
            assertEquals(1, speakers.size(), "ch. " + n + " : Elya et elle seule raconte l'intro : " + speakers);
            speakers.addAll(reactionSpeakers(p.getMapList("reactions.chapitre." + n)));
            assertEquals(new HashSet<>(speakers).size(), speakers.size(), "ch. " + n + " : un Gardien parle deux fois : " + speakers);
            assertTrue(speakers.size() >= 2, "ch. " + n + " : au moins un Gardien réagit : " + speakers);
        }
        // le récit de la victoire, avec des héros gravés ou sans aucun nom (victoire simulée) : mêmes réactions ensuite
        for (String key : List.of("reglages.victoire.messages", "reglages.victoire.messages-sans-heros")) {
            List<String> victory = new java.util.ArrayList<>();
            for (String line : yml.getStringList(key)) {
                String id = speaker(line, p);
                if (id != null) {
                    victory.add(id);
                }
            }
            victory.addAll(reactionSpeakers(p.getMapList("reactions.victoire")));
            assertEquals(new HashSet<>(victory).size(), victory.size(), key + " : un Gardien parle deux fois : " + victory);
            assertTrue(victory.containsAll(List.of("oracle", "eclaireuse", "forgeron", "marchand")), key + " : tous les Gardiens : " + victory);
        }
    }

    /**
     * Sans aucun nom gravé (victoire simulée par l'admin sans offrande ni joueur en jeu), le récit ne parle pas de noms
     * gravés ; sinon c'est le même récit, ligne pour ligne (même durée : les Gardiens réagissent au même moment).
     */
    @Test
    void victoryStoryWithoutHeroesNeverMentionsEngravedNames() {
        List<String> usual = yml.getStringList("reglages.victoire.messages");
        List<String> noHero = yml.getStringList("reglages.victoire.messages-sans-heros");
        assertEquals(usual.size(), noHero.size());
        assertTrue(String.join("\n", usual).contains("Vos noms sont gravés au <gold>Hall des héros</gold>"));
        for (String line : noHero) {
            assertFalse(line.contains("gravé") || line.contains("noms") || line.contains("Hall"), line);
        }
        for (int i = 0; i < usual.size() - 1; i++) {
            assertEquals(usual.get(i), noHero.get(i), "seule la réplique d'Elya change : ligne " + (i + 1));
        }
    }
}
