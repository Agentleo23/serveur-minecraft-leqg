package fr.leqg.survie;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * Nom des biomes : traduisible par le jeu (biomes de Minecraft, en français chez un joueur en français) avec un texte de
 * repli lisible pour les biomes d'un pack de données (Terralith), que le jeu ne connaît pas.
 */
class BiomeNamesTest {

    @Test
    void clesDeTraductionCommeMinecraft() {
        assertEquals("biome.minecraft.birch_forest", BiomeNames.translationKey("minecraft:birch_forest"));
        assertEquals("biome.minecraft.plains", BiomeNames.translationKey("plains"));
        assertEquals("biome.terralith.moonlight_grove", BiomeNames.translationKey("terralith:moonlight_grove"));
        // un chemin avec « / » : « . » comme dans Minecraft (Util.makeDescriptionId)
        assertEquals("biome.terralith.cave.andesite_caves", BiomeNames.translationKey("terralith:cave/andesite_caves"));
        assertEquals("biome.minecraft.plains", BiomeNames.translationKey("  Minecraft:PLAINS "));
    }

    @Test
    void texteDeRepliLisible() {
        assertEquals("Moonlight Grove", BiomeNames.fallback("terralith:moonlight_grove"));
        assertEquals("Andesite Caves", BiomeNames.fallback("terralith:cave/andesite_caves"));
        assertEquals("Birch Forest", BiomeNames.fallback("minecraft:birch_forest"));
        assertEquals("Skylands", BiomeNames.fallback("terralith:skylands"));
        assertEquals("Biome inconnu", BiomeNames.fallback("terralith:"));
        assertEquals("Inconnu", BiomeNames.fallback(null));
        assertEquals("Inconnu", BiomeNames.fallback(""));
    }

    @Test
    void composantTraduisibleAvecRepli() {
        Component c = BiomeNames.component("terralith:moonlight_grove");
        TranslatableComponent t = assertInstanceOf(TranslatableComponent.class, c);
        assertEquals("biome.terralith.moonlight_grove", t.key());
        assertEquals("Moonlight Grove", t.fallback());
        TranslatableComponent vanilla = assertInstanceOf(TranslatableComponent.class, BiomeNames.component("minecraft:dappled_forest"));
        assertEquals("biome.minecraft.dappled_forest", vanilla.key());
        assertEquals("Dappled Forest", vanilla.fallback()); // (le jeu en français affiche « Forêt ambrée »)
    }

    @Test
    void clesAbimees() {
        assertEquals("minecraft:inconnu", BiomeNames.normalize(null));
        assertEquals("minecraft:inconnu", BiomeNames.normalize("   "));
        assertEquals("minecraft:plains", BiomeNames.normalize(":plains"));
        assertEquals("terralith:x", BiomeNames.normalize("Terralith:X"));
    }
}
