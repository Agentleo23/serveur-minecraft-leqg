package fr.leqg.monde.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Répliques classées par chapitre, lues dans pnj.yml :
 *
 * <pre>
 * parler:
 *   commun:            # valables à tous les chapitres
 *     - ["réplique 1", "réplique 2"]   # une conversation = une liste de répliques
 *   1:                 # spécifiques au chapitre 1 (et suivants tant qu'aucun chapitre plus récent n'en définit)
 *     - "réplique seule"
 * </pre>
 *
 * Une simple liste (sans clés) est traitée comme « commun ». Logique pure, testée.
 */
public final class ChapterLines {

    public static final ChapterLines EMPTY = new ChapterLines(List.of(), new TreeMap<>());

    private final List<List<String>> common;
    private final TreeMap<Integer, List<List<String>>> byChapter;

    private ChapterLines(List<List<String>> common, TreeMap<Integer, List<List<String>>> byChapter) {
        this.common = common;
        this.byChapter = byChapter;
    }

    public static ChapterLines parse(Object node) {
        if (node == null) {
            return EMPTY;
        }
        if (node instanceof List<?> || node instanceof String) {
            return new ChapterLines(List.copyOf(Yaml.conversations(node)), new TreeMap<>());
        }
        Map<String, Object> m = Yaml.map(node);
        List<List<String>> common = new ArrayList<>();
        TreeMap<Integer, List<List<String>>> by = new TreeMap<>();
        for (Map.Entry<String, Object> e : m.entrySet()) {
            String k = e.getKey().trim();
            List<List<String>> convs = Yaml.conversations(e.getValue());
            if (convs.isEmpty()) {
                continue;
            }
            if (k.equalsIgnoreCase("commun") || k.equalsIgnoreCase("tous")) {
                common.addAll(convs);
                continue;
            }
            try {
                by.computeIfAbsent(Integer.parseInt(k), x -> new ArrayList<>()).addAll(convs);
            } catch (NumberFormatException ignored) {
                // clé inconnue : ignorée
            }
        }
        return new ChapterLines(List.copyOf(common), by);
    }

    /**
     * Répliques utilisables au chapitre donné : les communes + celles du chapitre le plus récent
     * défini (≤ chapitre).
     */
    public List<List<String>> pool(int chapter) {
        List<List<String>> out = new ArrayList<>(common);
        Map.Entry<Integer, List<List<String>>> e = byChapter.floorEntry(chapter);
        if (e != null) {
            out.addAll(e.getValue());
        }
        return out;
    }

    /** Répliques spécifiques au chapitre le plus récent défini (≤ chapitre), sans les communes. */
    public List<List<String>> chapterOnly(int chapter) {
        Map.Entry<Integer, List<List<String>>> e = byChapter.floorEntry(chapter);
        return e == null ? List.of() : List.copyOf(e.getValue());
    }

    /** Répliques communes seules. */
    public List<List<String>> common() {
        return common;
    }

    /** Chapitres qui ont des répliques propres. */
    public java.util.Set<Integer> chapters() {
        return byChapter.keySet();
    }

    public boolean isEmpty() {
        return common.isEmpty() && byChapter.isEmpty();
    }

    /** Nombre total de conversations (pour les diagnostics). */
    public int size() {
        int n = common.size();
        for (List<List<String>> l : byChapter.values()) {
            n += l.size();
        }
        return n;
    }
}
