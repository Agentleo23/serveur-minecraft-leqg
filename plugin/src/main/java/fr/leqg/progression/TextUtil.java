package fr.leqg.progression;

import java.util.ArrayList;
import java.util.List;

/** Petits utilitaires de texte (logique pure, testés unitairement). */
public final class TextUtil {

    private TextUtil() {
    }

    /** Pourcentage entier (0–100) d'une fraction, tronqué (100 % seulement si complet). */
    public static int percent(double fraction) {
        if (!Double.isFinite(fraction) || fraction <= 0) {
            return 0;
        }
        if (fraction >= 1) {
            return 100;
        }
        return Math.min(99, (int) Math.floor(fraction * 100));
    }

    /**
     * Barre de progression MiniMessage, ex. {@code <green>▮▮▮▮</green><dark_gray>▯▯▯▯▯▯</dark_gray>}.
     *
     * @param fullColor  couleur MiniMessage des segments pleins (ex. "green", "#f5c542")
     */
    public static String bar(double fraction, int width, String fullColor) {
        int w = Math.max(1, width);
        double f = Double.isFinite(fraction) ? Math.max(0, Math.min(1, fraction)) : 0;
        int full = (int) Math.floor(f * w + 1e-9);
        if (f < 1 && full == w) {
            full = w - 1;
        }
        StringBuilder sb = new StringBuilder();
        if (full > 0) {
            // "<#abcdef>" se ferme par "</#abcdef>", "<green>" par "</green>"
            sb.append('<').append(fullColor).append('>').append("▮".repeat(full)).append("</").append(fullColor).append('>');
        }
        if (w - full > 0) {
            sb.append("<dark_gray>").append("▯".repeat(w - full)).append("</dark_gray>");
        }
        return sb.toString();
    }

    /** "1 Lueur" / "3 Lueurs" (accord du pluriel français, 0 et 1 au singulier). */
    public static String plural(int n, String singular, String pluralForm) {
        return Math.abs(n) >= 2 ? pluralForm : singular;
    }

    /** Le nombre suivi du nom accordé : « 1 chunk libéré », « 9 chunks libérés », « 0 bloc remodelé ». */
    public static String count(long n, String singular, String pluralForm) {
        return n + " " + (Math.abs(n) >= 2 ? pluralForm : singular);
    }

    /**
     * Relances d'une offrande, pour l'admin (leqg requete info, leqg diag) : « relances faites : 0 (2 restantes) »,
     * « relances faites : 2 (aucune restante) ».
     */
    public static String rerolls(int done, int max) {
        int left = Math.max(0, max - Math.max(0, done));
        return "relances faites : " + Math.max(0, done) + " ("
                + (left == 0 ? "aucune restante" : count(left, "restante", "restantes")) + ")";
    }

    /**
     * Répartit des noms en lignes d'au plus {@code maxChars} caractères, séparés par {@code sep}.
     */
    public static List<String> wrapNames(List<String> names, String sep, int maxChars) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String n : names) {
            if (n == null || n.isEmpty()) {
                continue;
            }
            if (cur.length() > 0 && cur.length() + sep.length() + n.length() > maxChars) {
                lines.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0) {
                cur.append(sep);
            }
            cur.append(n);
        }
        if (cur.length() > 0) {
            lines.add(cur.toString());
        }
        return lines;
    }

    /**
     * Cases du menu du Cœur où afficher {@code n} objets demandés (menu de 54 cases) :
     * jusqu'à 4 objets espacés sur la 3e rangée, jusqu'à 7 collés, au-delà sur deux rangées.
     */
    public static int[] lineSlots(int n) {
        return switch (Math.max(0, n)) {
            case 0 -> new int[0];
            case 1 -> new int[]{22};
            case 2 -> new int[]{20, 24};
            case 3 -> new int[]{20, 22, 24};
            case 4 -> new int[]{19, 21, 23, 25};
            case 5 -> new int[]{20, 21, 22, 23, 24};
            case 6 -> new int[]{19, 20, 21, 23, 24, 25};
            case 7 -> new int[]{19, 20, 21, 22, 23, 24, 25};
            default -> {
                int count = Math.min(n, 14);
                int[] slots = new int[count];
                for (int i = 0; i < count; i++) {
                    slots[i] = (i < 7 ? 19 : 28 - 7) + i;
                }
                yield slots;
            }
        };
    }
}
