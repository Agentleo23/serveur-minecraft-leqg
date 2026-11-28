package fr.leqg.social.voice;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * /leqg reload ne touche à la recette du talkie-walkie que si elle a vraiment changé : chaque ajout ou retrait de
 * recette fait relire à Paper les progrès des joueurs connectés depuis le disque (perte des plus récents).
 */
class RecipeSpecTest {

    /** voix.yml livré, modifié par {@code edit}. */
    private static RecipeSpec spec(Consumer<YamlConfiguration> edit) throws Exception {
        YamlConfiguration y;
        try (InputStream in = RecipeSpecTest.class.getClassLoader().getResourceAsStream("voix.yml")) {
            assertNotNull(in, "voix.yml doit être dans les ressources");
            y = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        edit.accept(y);
        return RecipeSpec.of(VoiceConfig.load(y, w -> {
        }));
    }

    private static RecipeSpec livre() throws Exception {
        return spec(y -> {
        });
    }

    @Test
    void fichierLivre_recetteActiveEtDeterminee() throws Exception {
        RecipeSpec s = livre();
        assertTrue(s.enabled());
        assertEquals(VoiceConfig.DEFAULT_SHAPE, s.shape());
        assertEquals(Map.of('P', "LIGHTNING_ROD", 'F', "IRON_INGOT", 'R', "REDSTONE", 'C', "COPPER_INGOT"), s.ingredients());
        assertEquals("ECHO_SHARD", s.material());
        assertEquals(1, s.frequency());
        assertEquals("Canal commun", s.presetName());
        assertFalse(s.glint(), "un poste éteint ne brille pas avec « lueur: allumee »");
        assertEquals(s, livre(), "deux lectures du même fichier : même recette (rien à refaire)");
    }

    @Test
    void reglagesSansRapportAvecLaRecette_rienARefaire() throws Exception {
        RecipeSpec base = livre();
        assertEquals(base, spec(y -> y.set("radio.portee", 200)));
        assertEquals(base, spec(y -> y.set("radio.bips.actif", false)));
        assertEquals(base, spec(y -> y.set("radio.effet.saturation", 0.5)));
        assertEquals(base, spec(y -> y.set("ecoute.active", false)));
        assertEquals(base, spec(y -> y.set("detection-mod.message-absent", "<red>Installe le mod !")));
        // une lettre que la forme n'utilise pas
        assertEquals(base, spec(y -> y.set("radio.recette.ingredients.Z", "DIAMOND")));
        // l'objet obtenu est éteint : « allumee » et « jamais » donnent le même objet
        assertEquals(base, spec(y -> y.set("radio.objet.lueur", "jamais")));
        // le nom du préréglage d'un AUTRE canal que celui par défaut n'apparaît pas sur l'objet obtenu
        assertEquals(base, spec(y -> y.set("radio.prereglages", List.of(
                Map.of("frequence", 1, "nom", "Canal commun", "icone", "PAPER"),
                Map.of("frequence", 42, "nom", "Autre nom", "icone", "PAPER")))));
    }

    @Test
    void recetteChangee_aRefaire() throws Exception {
        RecipeSpec base = livre();
        assertNotEquals(base, spec(y -> y.set("radio.recette.forme", List.of("FRF", "FCF", " P "))), "forme");
        assertNotEquals(base, spec(y -> y.set("radio.recette.ingredients.C", "GOLD_INGOT")), "ingrédient utilisé");
        assertNotEquals(base, spec(y -> y.set("radio.objet.materiau", "AMETHYST_SHARD")), "matériau de l'objet");
        assertNotEquals(base, spec(y -> y.set("radio.objet.lueur", "toujours")), "lueur de l'objet obtenu");
        assertNotEquals(base, spec(y -> y.set("radio.frequence-defaut", 7)), "canal du poste obtenu");
        assertNotEquals(base, spec(y -> y.set("radio.prereglages", List.of(
                Map.of("frequence", 1, "nom", "Nouveau nom", "icone", "PAPER")))), "nom du canal par défaut (description)");
        assertNotEquals(base, spec(y -> y.set("radio.recette.active", false)), "recette coupée");
    }

    @Test
    void recetteCoupee_leResteNeComptePas() throws Exception {
        RecipeSpec off = spec(y -> y.set("radio.recette.active", false));
        assertSame(RecipeSpec.DISABLED, off);
        assertFalse(off.enabled());
        assertEquals(off, spec(y -> {
            y.set("radio.recette.active", false);
            y.set("radio.recette.forme", List.of("RR"));
            y.set("radio.objet.materiau", "AMETHYST_SHARD");
        }));
    }

    @Test
    void recetteAbimee_memeDescriptionQueLaRecetteParDefaut() throws Exception {
        // une forme invalide est remplacée par la recette par défaut (avertissement) : rien à refaire par rapport à elle
        assertEquals(livre(), spec(y -> y.set("radio.recette.forme", List.of("AB", "ABC"))));
    }
}
