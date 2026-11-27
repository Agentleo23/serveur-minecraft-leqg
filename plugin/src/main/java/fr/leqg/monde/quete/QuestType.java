package fr.leqg.monde.quete;

import java.text.Normalizer;
import java.util.Locale;

/** Types de quêtes des Gardiens. */
public enum QuestType {
    /** Rapporter des objets au PNJ (ItemSpec). */
    LIVRER("livrer", true, "📦"),
    /** Tuer N créatures de types donnés. */
    CHASSER("chasser", true, "⚔"),
    /** Casser N blocs de types donnés (hors blocs posés par des joueurs). */
    MINER("miner", true, "⛏"),
    /** Un Éveillé entre dans un des biomes de la liste. */
    EXPLORER("explorer", false, "🧭"),
    /** Ouvrir N Coffres de Brume. */
    COFFRES("coffres", false, "🎁"),
    /** Pêcher N prises. */
    PECHER("pecher", true, "🎣");

    private final String key;
    private final boolean scalable;
    private final String icon;

    QuestType(String key, boolean scalable, String icon) {
        this.key = key;
        this.scalable = scalable;
        this.icon = icon;
    }

    /** Nom dans les fichiers YAML. */
    public String key() {
        return key;
    }

    /** true si les quantités s'adaptent au nombre de joueurs actifs. */
    public boolean scalable() {
        return scalable;
    }

    public String icon() {
        return icon;
    }

    /** Lit un type (« chasser », « Pêcher »…). @return null si inconnu */
    public static QuestType parse(String s) {
        if (s == null) {
            return null;
        }
        String n = Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        for (QuestType t : values()) {
            if (t.key.equals(n)) {
                return t;
            }
        }
        return switch (n) {
            case "livraison", "apporter" -> LIVRER;
            case "chasse", "tuer" -> CHASSER;
            case "minage", "casser" -> MINER;
            case "exploration", "explorer-biome" -> EXPLORER;
            case "coffre" -> COFFRES;
            case "peche" -> PECHER;
            default -> null;
        };
    }
}
