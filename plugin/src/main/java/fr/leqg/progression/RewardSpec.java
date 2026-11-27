package fr.leqg.progression;

import java.util.Locale;

/**
 * Description d'un objet de récompense (rites), lue dans chapitres.yml. Logique pure.
 *
 * <p>Syntaxe : {@code "MATERIAU[/potion] [quantité][|Nom spécial]"}, par exemple :</p>
 * <ul>
 *   <li>{@code "BREAD 8"} — 8 pains ;</li>
 *   <li>{@code "POTION/fire_resistance 1"} — une potion de résistance au feu ;</li>
 *   <li>{@code "GOLDEN_HELMET|Casque de l'Éveillé"} — un objet nommé (marqué « spécial LEQG »).</li>
 * </ul>
 *
 * @param material    nom du matériau (en majuscules)
 * @param potion      type de potion (minuscules) ou null
 * @param amount      quantité (1 à 64)
 * @param displayName nom spécial ou null
 */
public record RewardSpec(String material, String potion, int amount, String displayName) {

    /** @throws IllegalArgumentException si la description est vide ou mal formée (message en français) */
    public static RewardSpec parse(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("récompense vide");
        }
        String s = input.trim();
        String name = null;
        int bar = s.indexOf('|');
        if (bar >= 0) {
            name = s.substring(bar + 1).trim();
            s = s.substring(0, bar).trim();
            if (name.isEmpty()) {
                name = null;
            }
        }
        String[] parts = s.split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty() || parts.length > 2) {
            throw new IllegalArgumentException("récompense mal formée : " + input);
        }
        int amount = 1;
        if (parts.length == 2) {
            try {
                amount = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("quantité invalide : " + input);
            }
        }
        if (amount < 1 || amount > 64) {
            throw new IllegalArgumentException("quantité hors limites (1 à 64) : " + input);
        }
        String mat = parts[0];
        String potion = null;
        int slash = mat.indexOf('/');
        if (slash >= 0) {
            potion = mat.substring(slash + 1).trim().toLowerCase(Locale.ROOT);
            mat = mat.substring(0, slash);
            if (potion.isEmpty()) {
                throw new IllegalArgumentException("type de potion manquant : " + input);
            }
        }
        mat = mat.trim().toUpperCase(Locale.ROOT);
        if (mat.startsWith("MINECRAFT:")) {
            mat = mat.substring("MINECRAFT:".length());
        }
        if (mat.isEmpty() || !mat.matches("[A-Z0-9_]+")) {
            throw new IllegalArgumentException("matériau invalide : " + input);
        }
        return new RewardSpec(mat, potion, amount, name);
    }
}
