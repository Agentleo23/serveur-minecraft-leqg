package fr.leqg.social.voice;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * La recette du talkie-walkie racontée en français, pour les joueurs ({@code /radio}) et pour l'admin
 * ({@code /leqg diag}, {@code /leqg voix info}) : « un bâton au-dessus d'une planche de n'importe quel bois », et si
 * elle tient dans la grille 2 × 2 de l'inventaire ou s'il faut un établi.
 *
 * <p>Logique pure (testée sans serveur). Les ingrédients arrivent écrits comme {@link VoiceConfig#normalizeIngredient}
 * les garde ({@code STICK}, {@code #minecraft:planks}). Les objets les plus probables ont leur nom français (celui du
 * jeu) ; un autre objet est montré tel qu'il est écrit dans voix.yml (« 2 × GOLD_BLOCK »), un autre tag par son nom
 * (« un objet du tag #minecraft:wool »).</p>
 */
final class RecipeText {

    private RecipeText() {
    }

    /**
     * Nom d'un ingrédient.
     *
     * @param symbolic nom inconnu, montré tel quel avec un multiplicateur (« 1 × GOLD_BLOCK »)
     */
    record Name(String singular, String plural, boolean feminine, boolean symbolic) {

        /** « un bâton », « une planche de n'importe quel bois », « 1 × GOLD_BLOCK ». */
        String one() {
            return symbolic ? "1 × " + singular : (feminine ? "une " : "un ") + singular;
        }

        /** {@code n} exemplaires : « un bâton », « 4 lingots de fer », « 2 × GOLD_BLOCK ». */
        String count(int n) {
            if (n == 1) {
                return one();
            }
            return symbolic ? n + " × " + singular : n + " " + plural;
        }
    }

    /** Noms français (ceux du jeu en français, au singulier) des ingrédients les plus probables. */
    static final Map<String, Name> NAMES = names();

    private static Map<String, Name> names() {
        Map<String, Name> m = new LinkedHashMap<>();
        // tags
        m.put("#minecraft:planks", f("planche de n'importe quel bois", "planches de n'importe quel bois"));
        m.put("#minecraft:logs", f("bûche de n'importe quel bois", "bûches de n'importe quel bois"));
        m.put("#minecraft:wool", h("bloc de laine de n'importe quelle couleur", "blocs de laine de n'importe quelle couleur"));
        // bois
        m.put("STICK", h("bâton", "bâtons"));
        for (String[] p : new String[][]{{"OAK", "de chêne"}, {"SPRUCE", "de sapin"}, {"BIRCH", "de bouleau"},
                {"JUNGLE", "d'acajou"}, {"ACACIA", "d'acacia"}, {"DARK_OAK", "de chêne noir"}, {"PALE_OAK", "de chêne pâle"},
                {"MANGROVE", "de palétuvier"}, {"CHERRY", "de cerisier"}, {"BAMBOO", "de bambou"}, {"POPLAR", "de peuplier"}}) {
            m.put(p[0] + "_PLANKS", f("planche " + p[1], "planches " + p[1]));
        }
        m.put("CRIMSON_PLANKS", f("planche carmin", "planches carmin"));
        m.put("WARPED_PLANKS", f("planche biscornue", "planches biscornues"));
        // métaux, redstone et autres (l'ancienne recette en faisait partie)
        m.put("LIGHTNING_ROD", h("paratonnerre", "paratonnerres"));
        m.put("IRON_INGOT", h("lingot de fer", "lingots de fer"));
        m.put("COPPER_INGOT", h("lingot de cuivre", "lingots de cuivre"));
        m.put("GOLD_INGOT", h("lingot d'or", "lingots d'or"));
        m.put("IRON_NUGGET", f("pépite de fer", "pépites de fer"));
        m.put("COPPER_NUGGET", f("pépite de cuivre", "pépites de cuivre"));
        m.put("GOLD_NUGGET", f("pépite d'or", "pépites d'or"));
        m.put("REDSTONE", f("poudre de redstone", "poudres de redstone"));
        m.put("REDSTONE_TORCH", f("torche de redstone", "torches de redstone"));
        m.put("STRING", f("ficelle", "ficelles"));
        m.put("DIAMOND", h("diamant", "diamants"));
        m.put("EMERALD", f("émeraude", "émeraudes"));
        m.put("AMETHYST_SHARD", h("éclat d'améthyste", "éclats d'améthyste"));
        m.put("ECHO_SHARD", h("éclat d'écho", "éclats d'écho"));
        m.put("COAL", h("charbon", "charbons"));
        m.put("CHARCOAL", h("charbon de bois", "charbons de bois"));
        m.put("LEATHER", h("cuir", "cuirs"));
        m.put("GLASS_PANE", f("vitre", "vitres"));
        m.put("NOTE_BLOCK", h("bloc musical", "blocs musicaux"));
        return java.util.Collections.unmodifiableMap(m);
    }

    private static Name h(String singular, String plural) {
        return new Name(singular, plural, false, false);
    }

    private static Name f(String singular, String plural) {
        return new Name(singular, plural, true, false);
    }

    /** Nom d'un ingrédient (voir la classe). */
    static Name name(String ingredient) {
        String s = ingredient == null ? "" : ingredient;
        Name known = NAMES.get(s);
        if (known != null) {
            return known;
        }
        if (VoiceConfig.isTag(s)) {
            return h("objet du tag " + s, "objets du tag " + s);
        }
        return new Name(s, s, false, true);
    }

    /**
     * La forme comme Minecraft la compare : sans les lignes ni les colonnes vides du bord (« " P " » devient « "P" »),
     * vide si la forme l'est. Une recette se pose ensuite n'importe où dans la grille, et aussi à l'envers (miroir).
     */
    static List<String> trim(List<String> shape) {
        if (shape == null || shape.isEmpty()) {
            return List.of();
        }
        int top = -1;
        int bottom = -1;
        int left = Integer.MAX_VALUE;
        int right = -1;
        for (int y = 0; y < shape.size(); y++) {
            String row = shape.get(y);
            for (int x = 0; x < row.length(); x++) {
                if (row.charAt(x) != ' ') {
                    if (top < 0) {
                        top = y;
                    }
                    bottom = y;
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                }
            }
        }
        if (top < 0) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (int y = top; y <= bottom; y++) {
            String row = shape.get(y);
            StringBuilder sb = new StringBuilder();
            for (int x = left; x <= right; x++) {
                sb.append(x < row.length() ? row.charAt(x) : ' ');
            }
            out.add(sb.toString());
        }
        return List.copyOf(out);
    }

    /** true si la recette tient dans la grille 2 × 2 de l'inventaire (sinon : établi seulement). */
    static boolean fitsInventory(List<String> shape) {
        List<String> t = trim(shape);
        return !t.isEmpty() && t.size() <= 2 && t.get(0).length() <= 2;
    }

    /**
     * La recette en une phrase : « un bâton au-dessus d'une planche de n'importe quel bois » (une colonne de deux
     * cases), « de haut en bas : … » (une colonne de trois), « un X à côté d'un Y » (une ligne de deux), sinon la
     * liste des ingrédients avec leur nombre, dans l'ordre de lecture (« un paratonnerre, 4 lingots de fer, une
     * poudre de redstone et un lingot de cuivre »). Vide si la forme l'est.
     */
    static String describe(List<String> shape, Map<Character, String> ingredients) {
        List<String> t = trim(shape);
        if (t.isEmpty()) {
            return "";
        }
        int height = t.size();
        int width = t.get(0).length();
        boolean full = String.join("", t).indexOf(' ') < 0;
        if (full && width == 1 && height >= 2) {
            List<String> cells = new ArrayList<>();
            for (String row : t) {
                cells.add(name(ingredients.get(row.charAt(0))).one());
            }
            return height == 2 ? cells.get(0) + " au-dessus " + de(cells.get(1)) : "de haut en bas : " + join(cells);
        }
        if (full && height == 1 && width >= 2) {
            List<String> cells = new ArrayList<>();
            for (char c : t.get(0).toCharArray()) {
                cells.add(name(ingredients.get(c)).one());
            }
            return width == 2 ? cells.get(0) + " à côté " + de(cells.get(1)) : "côte à côte : " + join(cells);
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String row : t) {
            for (char c : row.toCharArray()) {
                if (c != ' ') {
                    counts.merge(ingredients.getOrDefault(c, ""), 1, Integer::sum);
                }
            }
        }
        List<String> parts = new ArrayList<>();
        counts.forEach((ingredient, n) -> parts.add(name(ingredient).count(n)));
        return join(parts);
    }

    /** « de » devant un nom, avec l'élision : « d'un bâton », « d'une planche », « de 1 × GOLD_BLOCK ». */
    static String de(String noun) {
        return noun.startsWith("un ") || noun.startsWith("une ") ? "d'" + noun : "de " + noun;
    }

    /** « a », « a et b », « a, b et c ». */
    static String join(List<String> parts) {
        if (parts.isEmpty()) {
            return "";
        }
        if (parts.size() == 1) {
            return parts.getFirst();
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " et " + parts.getLast();
    }
}
