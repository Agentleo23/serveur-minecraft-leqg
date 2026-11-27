package fr.leqg.monde.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Quantités : lecture de « OBJET x8 » et mise à l'échelle selon le nombre de joueurs. Logique pure. */
public final class Amounts {

    private static final Pattern WITH_AMOUNT = Pattern.compile("^(.*?)\\s+[xX×]\\s*(\\d+)\\s*$");

    /** Une description d'objet (chaîne ItemSpec ou matériau) et une quantité. */
    public record Parsed(String spec, int amount) {
    }

    private Amounts() {
    }

    /**
     * « BREAD x8 » → (BREAD, 8) ; « #logs|Bûches x32 » → (#logs|Bûches, 32) ; « BREAD » → (BREAD, 1).
     *
     * @throws IllegalArgumentException si la chaîne est vide ou la quantité invalide
     */
    public static Parsed parse(String input) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("objet vide");
        }
        String s = input.trim();
        Matcher m = WITH_AMOUNT.matcher(s);
        if (m.matches()) {
            int n;
            try {
                n = Integer.parseInt(m.group(2));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("quantité invalide dans « " + input + " »");
            }
            if (n <= 0) {
                throw new IllegalArgumentException("quantité nulle dans « " + input + " »");
            }
            return new Parsed(m.group(1).trim(), n);
        }
        return new Parsed(s, 1);
    }

    /**
     * Quantité de base × multiplicateur, arrondie, bornée dans [min, max].
     * Un multiplicateur invalide (NaN, ≤ 0) vaut 1.
     */
    public static int scale(int base, double multiplier, int min, int max) {
        double m = Double.isNaN(multiplier) || multiplier <= 0 ? 1.0 : multiplier;
        long v = Math.round(base * m);
        return (int) Math.max(min, Math.min(max, v));
    }
}
