package fr.leqg.social.voice;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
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

/** voix.yml : le fichier livré se lit sans avertissement, et un fichier abîmé ne casse rien. */
class VoiceConfigTest {

    private static YamlConfiguration embedded() throws Exception {
        try (InputStream in = VoiceConfigTest.class.getClassLoader().getResourceAsStream("voix.yml")) {
            assertNotNull(in, "voix.yml doit être dans les ressources");
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void fichierLivre_sansAvertissement() throws Exception {
        List<String> warnings = new ArrayList<>();
        VoiceConfig c = VoiceConfig.load(embedded(), warnings::add);
        assertTrue(warnings.isEmpty(), "avertissements inattendus : " + warnings);
        assertTrue(c.radioEnabled());
        assertEquals(1, c.defaultFrequency());
        assertFalse(c.crossDimension());
        assertTrue(c.ignoreIfNearby());
        assertEquals(350, c.endOfTransmissionMs());
        assertEquals(7, c.presets().size());
        assertEquals("Canal commun", c.presetName(1));
        assertEquals("Urgence", c.presetName(99));
        assertNull(c.presetName(50));
        assertEquals("CAMPFIRE", c.presets().get(4).icon());
        assertEquals("Le QG", c.presetName(7));
        assertTrue(c.effectEnabled());
        assertEquals(RadioEffect.Settings.DEFAULT, c.effect());
        assertEquals(1, c.openBeep().size());
        assertEquals(2, c.closeBeep().size());
        assertEquals(2, c.closeBeep().get(1).delayTicks());
        assertEquals("minecraft:block.note_block.bit", c.openBeep().get(0).namespacedKey());
        assertFalse(c.beepsEnabled());
        assertEquals(RadioStatic.Settings.DEFAULT, c.radioStatic());
        assertEquals(RadioClips.Settings.DEFAULT, c.radioClips());
        assertEquals("ECHO_SHARD", c.itemMaterial());
        assertEquals(VoiceConfig.Glint.WHEN_ON, c.glint());
        assertEquals(VoiceConfig.DEFAULT_SHAPE, c.recipeShape());
        assertEquals(List.of("B", "P"), c.recipeShape(), "un bâton au-dessus d'une planche");
        assertEquals(Map.of('B', "STICK", 'P', "#minecraft:planks"), c.recipeIngredients());
        assertEquals(VoiceConfig.DEFAULT_INGREDIENTS, c.recipeIngredients(), "le fichier livré = la recette de secours du code");
        assertTrue(c.spyEnabled());
        assertTrue(c.modCheckEnabled());
        assertEquals(15, c.modCheckDelaySeconds());
        assertEquals("", c.guideLink());
        assertTrue(c.modMissingMessage().contains("<lien>"));
    }

    @Test
    void fichierAbime_valeursSuresEtAvertissementsEnFrancais() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("radio.active", "peut-être");
        y.set("radio.frequence-defaut", 250);
        y.set("radio.portee", "loin");
        y.set("radio.fin-transmission-ms", 10);
        y.set("radio.prereglages", List.of(
                Map.of("frequence", 5, "nom", "Cinq", "icone", "gold_ingot"),
                Map.of("frequence", 5, "nom", "Doublon"),
                Map.of("frequence", 0, "nom", "Zéro"),
                Map.of("frequence", "abc"),
                "pas une map"));
        y.set("radio.effet.coupure-basse", 1500);
        y.set("radio.effet.coupure-haute", 1600);
        y.set("radio.effet.saturation", 9);
        y.set("radio.bips.ouverture", List.of(Map.of("son", "Pas Un Son!"), Map.of("son", "block.note_block.pling", "hauteur", 5)));
        y.set("radio.objet.lueur", "clignotante");
        y.set("radio.recette.forme", List.of("AB", "ABC"));
        y.set("detection-mod.delai-secondes", 0);
        List<String> warnings = new ArrayList<>();
        VoiceConfig c = VoiceConfig.load(y, warnings::add);

        assertTrue(c.radioEnabled(), "valeur illisible → défaut");
        assertEquals(99, c.defaultFrequency(), "250 → ramené à 99");
        assertEquals(0, c.radioRange());
        assertEquals(150, c.endOfTransmissionMs());
        assertEquals(1, c.presets().size(), "seul le préréglage valide est gardé");
        assertEquals("GOLD_INGOT", c.presets().get(0).icon());
        assertEquals(300, c.effect().lowCutHz(), "bande trop étroite → défaut");
        assertEquals(3400, c.effect().highCutHz());
        assertEquals(1, c.effect().drive());
        assertEquals(1, c.openBeep().size(), "son invalide ignoré");
        assertEquals("minecraft:block.note_block.pling", c.openBeep().get(0).namespacedKey());
        assertEquals(2.0f, c.openBeep().get(0).pitch());
        assertEquals(VoiceConfig.Glint.WHEN_ON, c.glint());
        assertEquals(VoiceConfig.DEFAULT_SHAPE, c.recipeShape(), "forme incohérente → recette par défaut");
        assertEquals(3, c.modCheckDelaySeconds());
        assertTrue(warnings.size() >= 10, "chaque problème est signalé : " + warnings);
        for (String w : warnings) {
            assertFalse(w.isBlank());
        }
    }

    @Test
    void sansFichier_valeursParDefaut() {
        VoiceConfig c = VoiceConfig.defaults();
        assertTrue(c.radioEnabled());
        assertEquals(VoiceConfig.DEFAULT_SHAPE, c.recipeShape());
        assertEquals(RadioEffect.Settings.DEFAULT, c.effect());
        assertTrue(c.presets().isEmpty());
        assertEquals(RadioStatic.Settings.DEFAULT, c.radioStatic());
        assertEquals(RadioClips.Settings.DEFAULT, c.radioClips());
        assertFalse(c.beepsEnabled());
        assertEquals(VoiceConfig.DEFAULT_SENDER_CLICK, c.senderBeep());
        assertEquals(VoiceConfig.DEFAULT_SENDER_RELEASE_CLICK, c.senderEndBeep());
    }

    @Test
    void sonsDeLaRadio_vraisSonsDeTalkieAuLieuDuGresillement() throws Exception {
        VoiceConfig c = VoiceConfig.load(embedded(), w -> {
        });
        // 2.2.1 : de vrais enregistrements, « clic » au début et à la fin, à 0,18 (15 dB sous une voix)
        assertEquals(RadioClips.Settings.DEFAULT, c.radioClips(), "fichier livré = réglages par défaut du code");
        assertEquals(new RadioClips.Settings(true, RadioClips.Style.CLIC, RadioClips.Style.CLIC, 0.18), c.radioClips());
        assertTrue(c.radioClips().opens() && c.radioClips().closes());
        assertEquals(-14.9, c.radioClips().decibels(), 0.05);
        // l'ancien grésillement : coupé, et plus discret s'il est remis
        assertEquals(RadioStatic.Settings.DEFAULT, c.radioStatic(), "fichier livré = réglages par défaut du code");
        assertFalse(c.radioStatic().opens() || c.radioStatic().closes());
        assertEquals(80, c.radioStatic().openMs());
        assertEquals(200, c.radioStatic().closeMs());
        assertEquals(0.12, c.radioStatic().volume(), 1e-9);
        assertFalse(c.beepsEnabled(), "les anciens bips « ding » sont coupés par défaut");
        // les clics de l'émetteur : au début et à la fin, bien plus discrets qu'en 2.2.0 (0,15)
        assertEquals(VoiceConfig.DEFAULT_SENDER_CLICK, c.senderBeep(), "fichier livré = clic par défaut du code");
        assertEquals(VoiceConfig.DEFAULT_SENDER_RELEASE_CLICK, c.senderEndBeep());
        assertTrue(c.senderBeep().get(0).volume() <= 0.06f && c.senderEndBeep().get(0).volume() <= 0.06f);
        assertEquals("minecraft:ui.button.click", c.senderEndBeep().get(0).namespacedKey());
        assertTrue(c.senderEndBeep().get(0).pitch() < c.senderBeep().get(0).pitch(), "le clic de fin, un peu plus grave");

        // réglages des sons abîmés : valeurs sûres, un avertissement chacun
        List<String> warnings = new ArrayList<>();
        c = fromYaml("""
                radio:
                  sons:
                    actif: oui
                    debut: tut-tut
                    fin: BIP
                    volume: 3
                  clic-emetteur-fin: []
                """, warnings);
        assertEquals(new RadioClips.Settings(true, RadioClips.Style.CLIC, RadioClips.Style.BIP, 1), c.radioClips());
        assertTrue(c.senderEndBeep().isEmpty(), "liste vide = aucun clic de fin");
        assertEquals(2, warnings.stream().filter(w -> w.startsWith("radio.sons.")).count(), warnings.toString());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("« tut-tut » inconnu (clic, bip ou aucun) → clic")), warnings.toString());
        warnings.clear();
        c = fromYaml("""
                radio:
                  sons:
                    debut: aucun
                    fin: false
                """, warnings);
        assertTrue(warnings.stream().noneMatch(w -> w.startsWith("radio.sons")), warnings.toString());
        assertFalse(c.radioClips().opens() || c.radioClips().closes(), "aucun son, ni au début ni à la fin");
        assertTrue(c.radioClips().enabled(), "l'ancien grésillement ne revient pas pour autant");

        // réglages abîmés : ramenés dans les limites, avec un avertissement chacun
        warnings.clear();
        c = fromYaml("""
                radio:
                  gresillement:
                    actif: peut-etre
                    ouverture-ms: 900
                    fermeture-ms: -3
                    volume: fort
                  clic-emetteur: []
                  bips:
                    actif: true
                """, warnings);
        // « peut-etre » illisible → la valeur par défaut, désactivé depuis la 2.2.1
        assertEquals(new RadioStatic.Settings(false, 200, 0, 0.12), c.radioStatic());
        assertFalse(c.radioStatic().closes());
        assertTrue(c.senderBeep().isEmpty(), "liste vide = aucun clic");
        assertTrue(c.beepsEnabled(), "les bips se remettent");
        assertEquals(4, warnings.stream().filter(w -> w.startsWith("radio.gresillement.")).count(), warnings.toString());

        // un voix.yml d'avant la 2.1.0 modifié par l'admin : son « bips.emetteur » n'est plus lu (pas de double clic)
        warnings.clear();
        c = fromYaml("""
                radio:
                  bips:
                    actif: true
                    emetteur:
                      - { son: "minecraft:block.note_block.pling", volume: 0.5 }
                """, warnings);
        assertEquals(VoiceConfig.DEFAULT_SENDER_CLICK, c.senderBeep());
        assertTrue(warnings.stream().noneMatch(w -> w.contains("bips") || w.contains("clic")), warnings.toString());
    }

    @Test
    void validationDeRecette() {
        Map<Character, String> ing = VoiceConfig.DEFAULT_INGREDIENTS;
        assertNull(VoiceConfig.validateRecipe(VoiceConfig.DEFAULT_SHAPE, ing));
        assertNotNull(VoiceConfig.validateRecipe(List.of(), ing));
        assertNotNull(VoiceConfig.validateRecipe(List.of("PPPP"), ing));
        assertNotNull(VoiceConfig.validateRecipe(List.of("   "), ing));
        assertNotNull(VoiceConfig.validateRecipe(List.of("PX"), ing), "lettre X sans ingrédient");
        assertNull(VoiceConfig.validateRecipe(List.of("PB"), ing));
        assertNull(VoiceConfig.validateRecipe(List.of(" B ", " P "), ing), "colonnes vides autour : forme valide");
        // l'ancienne syntaxe (un objet par lettre) marche toujours
        assertNull(VoiceConfig.validateRecipe(List.of(" P ", "FRF", "FCF"),
                Map.of('P', "LIGHTNING_ROD", 'F', "IRON_INGOT", 'R', "REDSTONE", 'C', "COPPER_INGOT")));
    }

    @Test
    void ingredient_objetOuTag_ecritureUnique() {
        assertEquals("STICK", VoiceConfig.normalizeIngredient("STICK"));
        assertEquals("STICK", VoiceConfig.normalizeIngredient(" stick "));
        assertEquals("STICK", VoiceConfig.normalizeIngredient("minecraft:stick"));
        assertEquals("OAK_PLANKS", VoiceConfig.normalizeIngredient("Minecraft:Oak_Planks"));
        assertEquals("#minecraft:planks", VoiceConfig.normalizeIngredient("#minecraft:planks"));
        assertEquals("#minecraft:planks", VoiceConfig.normalizeIngredient(" #Minecraft:PLANKS "));
        assertEquals("#minecraft:planks", VoiceConfig.normalizeIngredient("#planks"), "espace de noms par défaut");
        assertEquals("#mon_pack:bois/clairs", VoiceConfig.normalizeIngredient("#mon_pack:bois/clairs"));
        assertEquals("", VoiceConfig.normalizeIngredient(null));

        assertTrue(VoiceConfig.isTag("#minecraft:planks"));
        assertFalse(VoiceConfig.isTag("STICK"));
        assertFalse(VoiceConfig.isTag(null));
        assertTrue(VoiceConfig.isValidTag("#minecraft:planks"));
        assertTrue(VoiceConfig.isValidTag("#mon_pack:bois/clairs"));
        assertFalse(VoiceConfig.isValidTag("#"));
        assertFalse(VoiceConfig.isValidTag("#minecraft:"));
        assertFalse(VoiceConfig.isValidTag("#minecraft:des planches"));
        assertFalse(VoiceConfig.isValidTag("#minecraft:planks!"));
        assertFalse(VoiceConfig.isValidTag("STICK"));
    }

    @Test
    void validationDeRecette_tags() {
        assertNull(VoiceConfig.validateRecipe(List.of("B", "P"), Map.of('B', "STICK", 'P', "#minecraft:planks")));
        String bad = VoiceConfig.validateRecipe(List.of("B", "P"), Map.of('B', "STICK", 'P', "#minecraft:des planches"));
        assertNotNull(bad);
        assertTrue(bad.contains("« #minecraft:des planches »") && bad.contains("lettre « P »")
                && bad.contains("\"#minecraft:planks\""), bad);
        String empty = VoiceConfig.validateRecipe(List.of("B", "P"), Map.of('B', "STICK", 'P', "#"));
        assertNotNull(empty);
        assertTrue(empty.contains("n'est pas un nom de tag valide"), empty);
    }

    /** voix.yml lu depuis un texte (comme le serveur le lit). */
    private static VoiceConfig fromYaml(String yaml, List<String> warnings) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(yaml);
        return VoiceConfig.load(y, warnings::add);
    }

    @Test
    void recette_tagEtObjetsDansLeFichier() throws Exception {
        List<String> warnings = new ArrayList<>();
        VoiceConfig c = fromYaml("""
                radio:
                  recette:
                    forme: ["S", "W"]
                    ingredients:
                      S: minecraft:stick
                      W: "#Planks"
                """, warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals(List.of("S", "W"), c.recipeShape());
        assertEquals(Map.of('S', "STICK", 'W', "#minecraft:planks"), c.recipeIngredients());

        // l'ancienne recette, telle qu'un admin l'aurait gardée : toujours lue
        warnings.clear();
        c = fromYaml("""
                radio:
                  recette:
                    forme: [" P ", "FRF", "FCF"]
                    ingredients: { P: LIGHTNING_ROD, F: iron_ingot, R: REDSTONE, C: COPPER_INGOT }
                """, warnings);
        assertTrue(warnings.isEmpty(), warnings.toString());
        assertEquals(List.of(" P ", "FRF", "FCF"), c.recipeShape());
        assertEquals("IRON_INGOT", c.recipeIngredients().get('F'));
    }

    @Test
    void recette_tagSansGuillemets_avertissementClair() throws Exception {
        // sans guillemets, YAML prend « #minecraft:planks » pour un commentaire : la lettre P n'a plus d'ingrédient
        List<String> warnings = new ArrayList<>();
        VoiceConfig c = fromYaml("""
                radio:
                  recette:
                    forme: ["B", "P"]
                    ingredients:
                      B: STICK
                      P: #minecraft:planks
                """, warnings);
        assertEquals(1, warnings.size(), warnings.toString());
        String w = warnings.getFirst();
        assertTrue(w.startsWith("radio.recette : aucun ingrédient pour la lettre « P »"), w);
        assertTrue(w.contains("entre guillemets") && w.endsWith("→ recette par défaut utilisée"), w);
        assertEquals(VoiceConfig.DEFAULT_SHAPE, c.recipeShape());
        assertEquals(VoiceConfig.DEFAULT_INGREDIENTS, c.recipeIngredients());
    }

    @Test
    void ingredientInconnu_avertissementEnFrancais() {
        // texte de la console et de /leqg diag quand le serveur ne connaît pas l'objet ou le tag (vérifié côté Bukkit)
        assertEquals("radio.recette : tag d'objets inconnu « #minecraft:plank » → recette par défaut (exemples de tags :"
                        + " \"#minecraft:planks\" pour toutes les planches, \"#minecraft:logs\" pour toutes les bûches)",
                VoiceModule.unknownIngredientText("#minecraft:plank"));
        assertEquals("radio.recette : ingrédient inconnu « BATON » → recette par défaut (il faut le nom anglais d'un objet,"
                        + " par exemple STICK ou IRON_INGOT, ou un tag d'objets comme \"#minecraft:planks\")",
                VoiceModule.unknownIngredientText("BATON"));
    }

    @Test
    void recette_tagMalEcrit_recetteParDefaut() throws Exception {
        List<String> warnings = new ArrayList<>();
        VoiceConfig c = fromYaml("""
                radio:
                  recette:
                    forme: ["B", "P"]
                    ingredients: { B: STICK, P: "#minecraft:toutes les planches" }
                """, warnings);
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.getFirst().contains("n'est pas un nom de tag valide"), warnings.toString());
        assertEquals(VoiceConfig.DEFAULT_INGREDIENTS, c.recipeIngredients());
    }

    @Test
    void sons_cleValide() {
        assertTrue(SoundCue.isValidKey("minecraft:block.note_block.bit"));
        assertTrue(SoundCue.isValidKey("ui.button.click"));
        assertFalse(SoundCue.isValidKey("Majuscules"));
        assertFalse(SoundCue.isValidKey("a b"));
        assertFalse(SoundCue.isValidKey(""));
        assertFalse(SoundCue.isValidKey(null));
    }

    @Test
    void icones16x16Symetriques() {
        for (int[][] icon : new int[][][]{VolumeIcons.radio(), VolumeIcons.spy()}) {
            assertEquals(16, icon.length);
            int opaque = 0;
            for (int x = 0; x < 16; x++) {
                assertEquals(16, icon[x].length);
                for (int y = 0; y < 16; y++) {
                    assertEquals(icon[x][y], icon[y][x], "symétrique : [x][y] ou [y][x] donne la même image");
                    int c = icon[x][y];
                    assertEquals((c >> 16) & 0xFF, c & 0xFF, "rouge = bleu : ARGB ou ABGR donne la même couleur");
                    if ((c >>> 24) != 0) {
                        opaque++;
                    }
                }
            }
            assertTrue(opaque > 30, "l'icône doit dessiner quelque chose");
        }
    }
}
