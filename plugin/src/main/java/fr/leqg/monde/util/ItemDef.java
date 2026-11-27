package fr.leqg.monde.util;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Description d'un objet À CRÉER (récompense, marchandise, butin) lue dans un YAML. Logique pure :
 * le matériau n'est résolu qu'au moment de fabriquer l'objet (voir {@code fr.leqg.monde.Items}).
 *
 * <p>Formes acceptées :</p>
 * <ul>
 *   <li>{@code "GOLDEN_APPLE x2"} ;</li>
 *   <li>{@code { objet: ENCHANTED_BOOK, quantite: 1, enchantements: { mending: 1 } }} ;</li>
 *   <li>{@code { objet: POTION, potion: fire_resistance }} ; {@code nom} (MiniMessage) facultatif.</li>
 * </ul>
 */
public record ItemDef(String material, int amount, Map<String, Integer> enchants, String potion, String name) {

    public ItemDef {
        material = material.trim().toUpperCase(Locale.ROOT);
        amount = Math.max(1, amount);
        enchants = Map.copyOf(enchants);
    }

    public static ItemDef of(String material, int amount) {
        return new ItemDef(material, amount, Map.of(), null, null);
    }

    /** @throws IllegalArgumentException si la description est inutilisable */
    public static ItemDef parse(Object node) {
        if (node instanceof String s) {
            Amounts.Parsed p = Amounts.parse(s);
            return of(p.spec(), p.amount());
        }
        Map<String, Object> m = Yaml.map(node);
        String mat = Yaml.str(m, "objet", null);
        if (mat == null || mat.isBlank()) {
            throw new IllegalArgumentException("« objet » manquant");
        }
        int amount = Yaml.integer(m, "quantite", 1);
        if (amount <= 0) {
            throw new IllegalArgumentException("quantité invalide pour " + mat);
        }
        Map<String, Integer> ench = new LinkedHashMap<>();
        Map<String, Object> e = Yaml.map(m.get("enchantements"));
        for (Map.Entry<String, Object> en : e.entrySet()) {
            int lvl = en.getValue() instanceof Number n ? n.intValue() : 1;
            ench.put(en.getKey().toLowerCase(Locale.ROOT), Math.max(1, lvl));
        }
        String potion = Yaml.str(m, "potion", null);
        String name = Yaml.str(m, "nom", null);
        return new ItemDef(mat, amount, ench, potion, name);
    }

    /** Lit une liste de descriptions ; les entrées invalides sont signalées et ignorées. */
    public static List<ItemDef> parseList(List<Object> raw, java.util.function.Consumer<String> warn, String context) {
        java.util.ArrayList<ItemDef> out = new java.util.ArrayList<>();
        for (Object o : raw) {
            try {
                out.add(parse(o));
            } catch (IllegalArgumentException ex) {
                warn.accept(context + " : " + ex.getMessage());
            }
        }
        return out;
    }
}
