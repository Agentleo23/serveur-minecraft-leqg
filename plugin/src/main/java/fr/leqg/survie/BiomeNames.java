package fr.leqg.survie;

import net.kyori.adventure.text.Component;

import java.util.Locale;

/**
 * Nom d'un biome pour le tableau : un texte TRADUISIBLE (« biome.minecraft.birch_forest »), que le jeu de chaque
 * joueur affiche dans sa langue (« Forêt de bouleaux » en français), avec un texte de repli pour les biomes d'un pack
 * de données (Terralith…), que le jeu ne connaît pas : « terralith:moonlight_grove » donne « Moonlight Grove »
 * (logique pure, testée).
 */
public final class BiomeNames {

    private BiomeNames() {
    }

    /** « minecraft:birch_forest » → « biome.minecraft.birch_forest » (comme Minecraft : « / » devient « . »). */
    static String translationKey(String key) {
        String k = normalize(key);
        int colon = k.indexOf(':');
        return "biome." + k.substring(0, colon) + "." + k.substring(colon + 1).replace('/', '.');
    }

    /**
     * Texte de repli lisible : le dernier morceau du chemin, mots séparés et capitalisés
     * (« terralith:cave/andesite_caves » → « Andesite Caves »).
     */
    static String fallback(String key) {
        String k = normalize(key);
        String path = k.substring(k.indexOf(':') + 1);
        int slash = path.lastIndexOf('/');
        if (slash >= 0) {
            path = path.substring(slash + 1);
        }
        StringBuilder sb = new StringBuilder();
        for (String word : path.split("[_\\-.]+")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return sb.isEmpty() ? "Biome inconnu" : sb.toString();
    }

    /** Le nom lisible (sans traduction du jeu), pour la fiche des admins (Discord). */
    public static String lisible(String key) {
        return fallback(key);
    }

    /** Le nom du biome, traduit par le jeu du joueur, ou le texte de repli s'il ne le connaît pas. */
    static Component component(String key) {
        return Component.translatable().key(translationKey(key)).fallback(fallback(key)).build();
    }

    /** Clé en minuscules avec son espace de noms (« plains » → « minecraft:plains », vide → « minecraft:inconnu »). */
    static String normalize(String key) {
        String k = key == null ? "" : key.strip().toLowerCase(Locale.ROOT);
        if (k.isEmpty()) {
            return "minecraft:inconnu";
        }
        if (k.indexOf(':') < 0) {
            return "minecraft:" + k;
        }
        if (k.startsWith(":")) {
            return "minecraft" + k;
        }
        return k;
    }
}
