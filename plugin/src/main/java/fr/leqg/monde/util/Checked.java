package fr.leqg.monde.util;

import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Lecture des réglages d'un fichier du module avec avertissement en français : une valeur du mauvais type donne la
 * valeur par défaut, une valeur hors limites est ramenée dans les limites, et dans les deux cas l'avertissement nomme
 * le fichier et la clé (« pnj.yml : reglages.delai-repliques = 2 hors limites (minimum 5) : 5 utilisé »). Une valeur
 * absente donne la valeur par défaut sans rien dire ; une valeur correcte est lue telle quelle.
 */
public final class Checked {

    private final String file;
    private final Consumer<String> warn;

    public Checked(String file, Consumer<String> warn) {
        this.file = file;
        this.warn = warn;
    }

    /** Dernier élément d'un chemin « reglages.explorer.rayon-recherche » : la clé lue dans la map. */
    private static String keyOf(String path) {
        int i = path.lastIndexOf('.');
        return i < 0 ? path : path.substring(i + 1);
    }

    private void problem(String path, Object value, String why) {
        String shown = value instanceof String s ? "« " + s + " »" : String.valueOf(value);
        warn.accept(file + " : " + path + " = " + shown + " " + why);
    }

    /** Signale une autre valeur refusée (« pnj.yml : gardiens.oracle.couleur = « violet » n'est pas une couleur… »). */
    public void warnValue(String path, Object value, String why) {
        problem(path, value, why);
    }

    private static String num(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? String.valueOf((long) v) : String.valueOf(v).replace('.', ',');
    }

    /** Entier dans [min, max]. */
    public int integer(Map<String, Object> m, String path, int def, int min, int max) {
        Object o = m.get(keyOf(path));
        if (o == null) {
            return def;
        }
        long v;
        if (o instanceof Number n) {
            double d = n.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                problem(path, o, "n'est pas un nombre : valeur par défaut " + def + " utilisée");
                return def;
            }
            v = (long) d;
            if (d != Math.rint(d)) {
                problem(path, o, "n'est pas un nombre entier : " + clamp(v, min, max) + " utilisé");
                return clamp(v, min, max);
            }
        } else {
            try {
                v = Long.parseLong(String.valueOf(o).trim());
            } catch (NumberFormatException ex) {
                problem(path, o, "n'est pas un nombre entier : valeur par défaut " + def + " utilisée");
                return def;
            }
        }
        int c = clamp(v, min, max);
        if (c != v) {
            problem(path, o, "hors limites (" + (v < min ? "minimum " + min : "maximum " + max) + ") : " + c + " utilisé");
        }
        return c;
    }

    private static int clamp(long v, int min, int max) {
        return (int) Math.max(min, Math.min(max, v));
    }

    /** Nombre (décimal accepté : « 0,5 », « 50% ») dans [min, max]. */
    public double number(Map<String, Object> m, String path, double def, double min, double max) {
        Object o = m.get(keyOf(path));
        if (o == null) {
            return def;
        }
        double v = Yaml.dbl(Map.of("v", o), "v", Double.NaN);
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            problem(path, o, "n'est pas un nombre : valeur par défaut " + num(def) + " utilisée");
            return def;
        }
        double c = Math.max(min, Math.min(max, v));
        if (c != v) {
            problem(path, o, "hors limites (" + (v < min ? "minimum " + num(min) : "maximum " + num(max)) + ") : " + num(c) + " utilisé");
        }
        return c;
    }

    /** Oui / non (true, false, oui, non, vrai, faux). */
    public boolean bool(Map<String, Object> m, String path, boolean def) {
        Object o = m.get(keyOf(path));
        if (o == null) {
            return def;
        }
        if (o instanceof Boolean b) {
            return b;
        }
        String t = String.valueOf(o).trim().toLowerCase(Locale.ROOT);
        switch (t) {
            case "true", "oui", "vrai" -> {
                return true;
            }
            case "false", "non", "faux" -> {
                return false;
            }
            default -> {
                problem(path, o, "n'est ni true ni false : valeur par défaut " + def + " utilisée");
                return def;
            }
        }
    }
}
