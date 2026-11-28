package fr.leqg.social.voice;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Tout ce dont dépend la recette du talkie-walkie dans voix.yml : marche ou pas, forme, ingrédients utilisés et objet
 * obtenu (matériau, canal par défaut et son nom de préréglage, lueur d'un poste éteint).
 *
 * <p>Pourquoi : dans Paper 26.3, ajouter ou retirer une recette relit DEPUIS LE DISQUE les progrès (advancements) de
 * chaque joueur connecté ({@code RecipeManager.finalizeRecipeLoading} → {@code PlayerList.reloadResources} →
 * {@code reloadAdvancementData}). Ceux gagnés depuis la dernière sauvegarde des joueurs seraient perdus, puis annoncés
 * de nouveau. {@code /leqg reload} ne touche donc à la recette que si cette description a changé ({@link #equals}).</p>
 *
 * <p>Logique pure (testée sans serveur) : les noms de matériaux restent du texte, vérifiés côté Bukkit.</p>
 */
record RecipeSpec(boolean enabled, List<String> shape, Map<Character, String> ingredients, String material,
                  int frequency, String presetName, boolean glint) {

    /** Recette désactivée (voix.yml : radio.recette.active: false) : le reste ne compte pas. */
    static final RecipeSpec DISABLED = new RecipeSpec(false, List.of(), Map.of(), "", 0, "", false);

    static RecipeSpec of(VoiceConfig cfg) {
        if (!cfg.recipeEnabled()) {
            return DISABLED;
        }
        // seules les lettres de la forme comptent (une lettre inutilisée ne change pas la recette)
        Map<Character, String> used = new TreeMap<>();
        for (String row : cfg.recipeShape()) {
            for (char c : row.toCharArray()) {
                if (c != ' ') {
                    used.put(c, cfg.recipeIngredients().getOrDefault(c, ""));
                }
            }
        }
        String preset = cfg.presetName(cfg.defaultFrequency());
        // l'objet obtenu est un poste éteint : il ne brille que si la lueur est « toujours »
        return new RecipeSpec(true, List.copyOf(cfg.recipeShape()), Map.copyOf(used), cfg.itemMaterial(),
                cfg.defaultFrequency(), preset == null ? "" : preset, cfg.glint() == VoiceConfig.Glint.ALWAYS);
    }
}
