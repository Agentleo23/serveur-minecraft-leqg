package fr.leqg.monde.pnj;

import fr.leqg.monde.util.ChapterLines;
import fr.leqg.monde.util.Checked;
import fr.leqg.monde.util.Yaml;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Contenu de pnj.yml : réglages, Gardiens (apparence, répliques) et réactions aux grands moments. */
public final class NpcConfig {

    /** Identifiants des Gardiens (= ancres de {@link fr.leqg.core.Sanctuary#NPC_ANCHORS}). */
    public static final String ORACLE = "oracle";
    public static final String ECLAIREUSE = "eclaireuse";
    public static final String FORGERON = "forgeron";
    public static final String MARCHAND = "marchand";
    public static final List<String> IDS = List.of(ORACLE, ECLAIREUSE, FORGERON, MARCHAND);

    /** Un objet porté par un PNJ. */
    public record Worn(String material, String color, String trimPattern, String trimMaterial, boolean glint) {
    }

    /** Apparence d'un Mannequin : texture vanilla (ex. "entity/player/slim/alex"), modèle, ou pseudo réel. */
    public record Appearance(String texture, String model, String playerName) {
    }

    /** Un Gardien. */
    public record NpcDef(String id, String name, String title, String color, String textColor, int chapterMin,
                         Appearance appearance, Map<String, Worn> equipment, String villagerProfession,
                         String villagerType, ChapterLines greetings, ChapterLines talk, ChapterLines story,
                         ChapterLines hints, ChapterLines hitLines, ChapterLines farewell,
                         ChapterLines noQuest, String sound) {
    }

    /** Une réplique de réaction (diffusée à tous). */
    public record Reaction(String npc, String text) {
    }

    private final String entityType;
    private final int lineDelayTicks;
    private final boolean lookAtPlayers;
    private final double lookDistance;
    private final double giveDistance;
    private final int optionMinutes;
    private final int reactionDelayTicks;
    private final Map<String, NpcDef> npcs;
    private final Map<Integer, List<Reaction>> chapterReactions;
    private final List<Reaction> victoryReactions;

    private NpcConfig(String entityType, int lineDelayTicks, boolean lookAtPlayers, double lookDistance,
                      double giveDistance, int optionMinutes, int reactionDelayTicks, Map<String, NpcDef> npcs,
                      Map<Integer, List<Reaction>> chapterReactions, List<Reaction> victoryReactions) {
        this.entityType = entityType;
        this.lineDelayTicks = lineDelayTicks;
        this.lookAtPlayers = lookAtPlayers;
        this.lookDistance = lookDistance;
        this.giveDistance = giveDistance;
        this.optionMinutes = optionMinutes;
        this.reactionDelayTicks = reactionDelayTicks;
        this.npcs = npcs;
        this.chapterReactions = chapterReactions;
        this.victoryReactions = victoryReactions;
    }

    public static NpcConfig parse(ConfigurationSection root, Consumer<String> warn) {
        return parse(root, null, warn);
    }

    /**
     * Lit pnj.yml ; un Gardien absent du fichier (ou dont la section est cassée) reprend sa définition d'origine
     * ({@code defaults}, le fichier du plugin) plutôt que des valeurs minimales sans dialogue.
     */
    public static NpcConfig parse(ConfigurationSection root, @org.jetbrains.annotations.Nullable ConfigurationSection defaults,
                                  Consumer<String> warn) {
        Map<String, Object> s = Yaml.map(root.getConfigurationSection("reglages"));
        String type = Yaml.str(s, "type-entite", "mannequin").trim().toLowerCase(Locale.ROOT);
        if (!type.equals("mannequin") && !type.equals("villager") && !type.equals("villageois")) {
            warn.accept("pnj.yml : type-entite « " + type + " » inconnu (mannequin ou villager) — mannequin utilisé");
            type = "mannequin";
        }
        if (type.equals("villageois")) {
            type = "villager";
        }

        Map<String, NpcDef> npcs = new LinkedHashMap<>();
        ConfigurationSection g = root.getConfigurationSection("gardiens");
        if (g == null) {
            warn.accept("pnj.yml : section « gardiens » absente");
        } else {
            for (String id : g.getKeys(false)) {
                String key = id.toLowerCase(Locale.ROOT);
                if (!IDS.contains(key)) {
                    warn.accept("pnj.yml : gardien « " + id + " » inconnu (attendus : " + String.join(", ", IDS) + ")");
                    continue;
                }
                npcs.put(key, parseNpc(key, Yaml.map(g.get(id)), new Checked("pnj.yml", warn)));
            }
        }
        ConfigurationSection dg = defaults == null || defaults == root ? null : defaults.getConfigurationSection("gardiens");
        for (String id : IDS) {
            if (!npcs.containsKey(id)) {
                Map<String, Object> original = dg == null ? Map.of() : Yaml.map(dg.get(id));
                warn.accept("pnj.yml : gardien « " + id + " » absent — "
                        + (original.isEmpty() ? "valeurs minimales utilisées" : "définition d'origine utilisée"));
                npcs.put(id, parseNpc(id, original, new Checked("pnj.yml", warn)));
            }
        }

        Map<Integer, List<Reaction>> chap = new TreeMap<>();
        List<Reaction> victory = new ArrayList<>();
        Map<String, Object> r = Yaml.map(root.getConfigurationSection("reactions"));
        for (Map.Entry<String, Object> e : Yaml.map(r.get("chapitre")).entrySet()) {
            try {
                chap.put(Integer.parseInt(e.getKey().trim()), parseReactions(e.getValue(), warn));
            } catch (NumberFormatException ex) {
                warn.accept("pnj.yml : réactions du chapitre « " + e.getKey() + " » ignorées (numéro attendu)");
            }
        }
        victory.addAll(parseReactions(r.get("victoire"), warn));

        Checked c = new Checked("pnj.yml", warn);
        return new NpcConfig(type,
                c.integer(s, "reglages.delai-repliques", 30, 5, 1200),
                c.bool(s, "reglages.regarder-joueurs", true),
                c.number(s, "reglages.distance-regard", 6.0, 1, 64),
                c.number(s, "reglages.distance-don", 6.0, 2, 64),
                c.integer(s, "reglages.duree-options-minutes", 10, 1, 1440),
                c.integer(s, "reglages.delai-reactions", 50, 0, 1200),
                Collections.unmodifiableMap(npcs), chap, List.copyOf(victory));
    }

    /** Couleur « #rrggbb » ; une couleur illisible est signalée et remplacée par {@code def}. */
    private static String color(Map<String, Object> m, String path, String def, Checked c) {
        String key = path.substring(path.lastIndexOf('.') + 1);
        String v = Yaml.str(m, key, def).trim();
        if (net.kyori.adventure.text.format.TextColor.fromHexString(v) == null) {
            c.warnValue(path, v, "n'est pas une couleur (format #rrggbb, ex. #c9a7ff) : " + def + " utilisée");
            return def;
        }
        return v;
    }

    private static NpcDef parseNpc(String id, Map<String, Object> m, Checked c) {
        Map<String, Object> app = Yaml.map(m.get("apparence"));
        Map<String, Worn> eq = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : Yaml.map(m.get("equipement")).entrySet()) {
            Worn w = parseWorn(e.getValue());
            if (w != null) {
                eq.put(e.getKey().toLowerCase(Locale.ROOT), w);
            }
        }
        Map<String, Object> villager = Yaml.map(m.get("repli-villageois"));
        return new NpcDef(id,
                Yaml.str(m, "nom", defaultName(id)),
                Yaml.str(m, "titre", ""),
                color(m, "gardiens." + id + ".couleur", "#ffffff", c),
                color(m, "gardiens." + id + ".couleur-texte", "#f2f2f2", c),
                c.integer(m, "gardiens." + id + ".chapitre-min", id.equals(FORGERON) || id.equals(MARCHAND) ? 2 : 1, 1, 99),
                new Appearance(Yaml.str(app, "texture", ""), Yaml.str(app, "modele", "wide"),
                        Yaml.str(app, "pseudo", "")),
                eq,
                Yaml.str(villager, "profession", "none"),
                Yaml.str(villager, "type", "plains"),
                ChapterLines.parse(m.get("salutations")),
                ChapterLines.parse(m.get("parler")),
                ChapterLines.parse(m.get("histoire")),
                ChapterLines.parse(m.get("indices")),
                ChapterLines.parse(m.get("coup")),
                ChapterLines.parse(m.get("au-revoir")),
                ChapterLines.parse(m.get("sans-quete")),
                Yaml.str(m, "son", ""));
    }

    private static Worn parseWorn(Object node) {
        if (node instanceof String s) {
            return s.isBlank() ? null : new Worn(s.trim().toUpperCase(Locale.ROOT), null, null, null, false);
        }
        Map<String, Object> m = Yaml.map(node);
        String mat = Yaml.str(m, "objet", null);
        if (mat == null || mat.isBlank()) {
            return null;
        }
        Map<String, Object> trim = Yaml.map(m.get("garniture"));
        return new Worn(mat.trim().toUpperCase(Locale.ROOT), Yaml.str(m, "couleur", null),
                Yaml.str(trim, "motif", null), Yaml.str(trim, "materiau", null), Yaml.bool(m, "brillant", false));
    }

    private static List<Reaction> parseReactions(Object node, Consumer<String> warn) {
        List<Reaction> out = new ArrayList<>();
        if (!(node instanceof List<?> l)) {
            return out;
        }
        for (Object o : l) {
            Map<String, Object> m = Yaml.map(o);
            String npc = Yaml.str(m, "pnj", "").toLowerCase(Locale.ROOT);
            String text = Yaml.str(m, "texte", "");
            if (text.isBlank()) {
                continue;
            }
            if (!npc.isEmpty() && !IDS.contains(npc)) {
                warn.accept("pnj.yml : réaction d'un gardien inconnu « " + npc + " » ignorée");
                continue;
            }
            out.add(new Reaction(npc.isEmpty() ? null : npc, text));
        }
        return out;
    }

    private static String defaultName(String id) {
        return switch (id) {
            case ORACLE -> "Elya";
            case ECLAIREUSE -> "Sila";
            case FORGERON -> "Bram";
            case MARCHAND -> "Orvin";
            default -> id;
        };
    }

    /** Identifiant canonique d'un Gardien à partir d'un nom tapé (« sila », « Bram », « oracle »…). */
    public static String resolveId(String input) {
        if (input == null) {
            return null;
        }
        String s = java.text.Normalizer.normalize(input.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return switch (s) {
            case "oracle", "elya" -> ORACLE;
            case "eclaireuse", "sila" -> ECLAIREUSE;
            case "forgeron", "bram" -> FORGERON;
            case "marchand", "orvin" -> MARCHAND;
            default -> null;
        };
    }

    public String entityType() {
        return entityType;
    }

    public int lineDelayTicks() {
        return lineDelayTicks;
    }

    public boolean lookAtPlayers() {
        return lookAtPlayers;
    }

    public double lookDistance() {
        return lookDistance;
    }

    public double giveDistance() {
        return giveDistance;
    }

    public int optionMinutes() {
        return optionMinutes;
    }

    public int reactionDelayTicks() {
        return reactionDelayTicks;
    }

    public Map<String, NpcDef> npcs() {
        return npcs;
    }

    public NpcDef npc(String id) {
        return npcs.get(id);
    }

    public List<Reaction> chapterReactions(int chapter) {
        return chapterReactions.getOrDefault(chapter, List.of());
    }

    public List<Reaction> victoryReactions() {
        return victoryReactions;
    }
}
