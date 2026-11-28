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
 *   victoire:          # après la victoire, À LA PLACE de toutes les autres (la Brume est vaincue)
 *     - "réplique d'après la victoire"
 * </pre>
 *
 * Une simple liste (sans clés) est traitée comme « commun ». Logique pure, testée.
 */
public final class ChapterLines {

    public static final ChapterLines EMPTY = new ChapterLines(List.of(), new TreeMap<>(), List.of());

    private final List<List<String>> common;
    private final TreeMap<Integer, List<List<String>>> byChapter;
    private final List<List<String>> victory;

    private ChapterLines(List<List<String>> common, TreeMap<Integer, List<List<String>>> byChapter,
                         List<List<String>> victory) {
        this.common = common;
        this.byChapter = byChapter;
        this.victory = victory;
    }

    public static ChapterLines parse(Object node) {
        if (node == null) {
            return EMPTY;
        }
        if (node instanceof List<?> || node instanceof String) {
            return new ChapterLines(List.copyOf(Yaml.conversations(node)), new TreeMap<>(), List.of());
        }
        Map<String, Object> m = Yaml.map(node);
        List<List<String>> common = new ArrayList<>();
        TreeMap<Integer, List<List<String>>> by = new TreeMap<>();
        List<List<String>> victory = new ArrayList<>();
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
            if (k.equalsIgnoreCase("victoire")) {
                victory.addAll(convs);
                continue;
            }
            try {
                by.computeIfAbsent(Integer.parseInt(k), x -> new ArrayList<>()).addAll(convs);
            } catch (NumberFormatException ignored) {
                // clé inconnue : ignorée
            }
        }
        return new ChapterLines(List.copyOf(common), by, List.copyOf(victory));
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

    /**
     * Répliques du moment : après la victoire, celles de « victoire » à la place de toutes les autres (s'il y en a) ;
     * sinon comme {@link #pool(int)}.
     */
    public List<List<String>> pool(int chapter, boolean victoryWon) {
        return victoryWon && !victory.isEmpty() ? List.copyOf(victory) : pool(chapter);
    }

    /** Comme {@link #chapterOnly(int)}, mais après la victoire les répliques de « victoire » (s'il y en a). */
    public List<List<String>> chapterOnly(int chapter, boolean victoryWon) {
        return victoryWon && !victory.isEmpty() ? List.copyOf(victory) : chapterOnly(chapter);
    }

    /** Répliques d'après la victoire (vide si la rubrique n'en a pas). */
    public List<List<String>> victory() {
        return victory;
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
        return common.isEmpty() && byChapter.isEmpty() && victory.isEmpty();
    }

    /** Nombre total de conversations (pour les diagnostics). */
    public int size() {
        int n = common.size() + victory.size();
        for (List<List<String>> l : byChapter.values()) {
            n += l.size();
        }
        return n;
    }
}
