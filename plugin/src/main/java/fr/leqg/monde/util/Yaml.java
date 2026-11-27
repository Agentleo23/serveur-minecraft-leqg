package fr.leqg.monde.util;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Petits outils de lecture tolérante des fichiers YAML : une valeur absente ou du mauvais type donne
 * la valeur par défaut (jamais d'exception). Gère indifféremment les sections Bukkit et les Map
 * (éléments de listes YAML).
 */
public final class Yaml {

    private Yaml() {
    }

    /** Convertit une section / Map en Map&lt;String, Object&gt; (vide si autre chose). */
    public static Map<String, Object> map(Object node) {
        if (node instanceof ConfigurationSection s) {
            return s.getValues(false);
        }
        if (node instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) {
                out.put(String.valueOf(e.getKey()), e.getValue());
            }
            return out;
        }
        return Collections.emptyMap();
    }

    public static String str(Map<String, Object> m, String key, String def) {
        Object o = m.get(key);
        if (o == null) {
            return def;
        }
        if (o instanceof List<?> l) {
            // texte multi-ligne écrit comme une liste : on recolle avec des espaces
            List<String> parts = new ArrayList<>();
            for (Object x : l) {
                parts.add(String.valueOf(x));
            }
            return String.join(" ", parts);
        }
        return String.valueOf(o);
    }

    public static int integer(Map<String, Object> m, String key, int def) {
        Object o = m.get(key);
        if (o instanceof Number n) {
            return n.intValue();
        }
        if (o instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    public static double dbl(Map<String, Object> m, String key, double def) {
        Object o = m.get(key);
        if (o instanceof Number n) {
            return n.doubleValue();
        }
        if (o instanceof String s) {
            String t = s.trim().replace(',', '.');
            try {
                if (t.endsWith("%")) {
                    return Double.parseDouble(t.substring(0, t.length() - 1).trim()) / 100.0;
                }
                return Double.parseDouble(t);
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    public static boolean bool(Map<String, Object> m, String key, boolean def) {
        Object o = m.get(key);
        if (o instanceof Boolean b) {
            return b;
        }
        if (o instanceof String s) {
            String t = s.trim().toLowerCase(Locale.ROOT);
            if (t.equals("true") || t.equals("oui") || t.equals("vrai")) {
                return true;
            }
            if (t.equals("false") || t.equals("non") || t.equals("faux")) {
                return false;
            }
        }
        return def;
    }

    /** Liste brute (vide si absente). Une valeur seule est vue comme une liste d'un élément. */
    public static List<Object> list(Map<String, Object> m, String key) {
        Object o = m.get(key);
        if (o == null) {
            return List.of();
        }
        if (o instanceof List<?> l) {
            return new ArrayList<>(l);
        }
        return List.of(o);
    }

    public static List<String> strList(Map<String, Object> m, String key) {
        List<String> out = new ArrayList<>();
        for (Object o : list(m, key)) {
            if (o != null) {
                out.add(String.valueOf(o));
            }
        }
        return out;
    }

    /**
     * Liste de répliques : accepte une chaîne seule, une liste de chaînes, ou une liste de listes
     * (chaque sous-liste = une conversation). Renvoie toujours une liste de conversations.
     */
    public static List<List<String>> conversations(Object node) {
        List<List<String>> out = new ArrayList<>();
        if (node == null) {
            return out;
        }
        if (node instanceof String s) {
            out.add(List.of(s));
            return out;
        }
        if (node instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof List<?> sub) {
                    List<String> lines = new ArrayList<>();
                    for (Object x : sub) {
                        if (x != null) {
                            lines.add(String.valueOf(x));
                        }
                    }
                    if (!lines.isEmpty()) {
                        out.add(lines);
                    }
                } else if (o != null) {
                    out.add(List.of(String.valueOf(o)));
                }
            }
        }
        return out;
    }
}
