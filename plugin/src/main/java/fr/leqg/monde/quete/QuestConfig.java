package fr.leqg.monde.quete;

import fr.leqg.monde.util.Amounts;
import fr.leqg.monde.util.ItemDef;
import fr.leqg.monde.util.Yaml;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Contenu de quetes.yml : réglages + définitions. Lecture tolérante : une quête invalide est
 * signalée (en français) et ignorée, les autres restent utilisables.
 */
public final class QuestConfig {

    /** Comment distribuer les objets de récompense. */
    public enum ItemRewardMode { TOUS, MEILLEUR }

    private final Map<String, QuestDef> quests;
    private final boolean adaptAmounts;
    private final double bonusLueursPerChapter;
    private final int repeatMemory;
    private final int newQuestDelaySeconds;
    private final ItemRewardMode itemRewardMode;
    private final int explorerSearchRadius;
    private final int explorerMaxChunks;
    private final List<String> ignoredSpawnReasons;
    private final int contributionPerUnit;

    private QuestConfig(Map<String, QuestDef> quests, boolean adaptAmounts, double bonusLueursPerChapter,
                        int repeatMemory, int newQuestDelaySeconds, ItemRewardMode itemRewardMode,
                        int explorerSearchRadius, int explorerMaxChunks, List<String> ignoredSpawnReasons,
                        int contributionPerUnit) {
        this.quests = quests;
        this.adaptAmounts = adaptAmounts;
        this.bonusLueursPerChapter = bonusLueursPerChapter;
        this.repeatMemory = repeatMemory;
        this.newQuestDelaySeconds = newQuestDelaySeconds;
        this.itemRewardMode = itemRewardMode;
        this.explorerSearchRadius = explorerSearchRadius;
        this.explorerMaxChunks = explorerMaxChunks;
        this.ignoredSpawnReasons = ignoredSpawnReasons;
        this.contributionPerUnit = contributionPerUnit;
    }

    public static QuestConfig parse(ConfigurationSection root, Consumer<String> warn) {
        Map<String, Object> settings = Yaml.map(root.getConfigurationSection("reglages"));
        Map<String, Object> explorer = Yaml.map(settings.get("explorer"));
        ItemRewardMode mode = ItemRewardMode.TOUS;
        String modeStr = Yaml.str(settings, "recompense-objets", "tous").trim().toUpperCase(Locale.ROOT);
        try {
            mode = ItemRewardMode.valueOf(modeStr);
        } catch (IllegalArgumentException e) {
            warn.accept("quetes.yml : « recompense-objets » doit valoir tous ou meilleur (" + modeStr + ")");
        }

        Map<String, QuestDef> out = new LinkedHashMap<>();
        ConfigurationSection qs = root.getConfigurationSection("quetes");
        if (qs == null) {
            warn.accept("quetes.yml : section « quetes » absente");
        } else {
            for (String id : qs.getKeys(false)) {
                try {
                    QuestDef def = parseQuest(id, qs.get(id));
                    out.put(id, def);
                } catch (IllegalArgumentException e) {
                    warn.accept("quetes.yml, quête « " + id + " » ignorée : " + e.getMessage());
                }
            }
        }
        return new QuestConfig(Collections.unmodifiableMap(out),
                Yaml.bool(settings, "adapter-quantites", true),
                Math.max(0, Yaml.dbl(settings, "bonus-lueurs-par-chapitre", 0.5)),
                Math.max(0, Yaml.integer(settings, "memoire-repetition", 4)),
                Math.max(0, Yaml.integer(settings, "delai-nouvelle-quete", 8)),
                mode,
                Math.max(64, Yaml.integer(explorer, "rayon-recherche", 1200)),
                Math.max(1, Yaml.integer(explorer, "distance-max-chunks", 6)),
                List.copyOf(Yaml.strList(settings, "ignorer-raisons-apparition")),
                Math.max(0, Yaml.integer(settings, "contribution-par-unite", 1)));
    }

    static QuestDef parseQuest(String id, Object node) {
        Map<String, Object> m = Yaml.map(node);
        if (m.isEmpty()) {
            throw new IllegalArgumentException("définition vide");
        }
        String giver = Yaml.str(m, "pnj", "").trim().toLowerCase(Locale.ROOT);
        if (giver.isEmpty()) {
            throw new IllegalArgumentException("« pnj » manquant");
        }
        QuestType type = QuestType.parse(Yaml.str(m, "type", null));
        if (type == null) {
            throw new IllegalArgumentException("type inconnu « " + Yaml.str(m, "type", "") + " »");
        }
        int min = Math.max(1, Yaml.integer(m, "chapitre-min", 1));
        int max = Math.min(99, Yaml.integer(m, "chapitre-max", 99));
        if (max < min) {
            throw new IllegalArgumentException("chapitre-max < chapitre-min");
        }
        String title = Yaml.str(m, "titre", null);
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("« titre » manquant");
        }
        List<QuestDef.Objective> objectives = new ArrayList<>();
        for (Object o : Yaml.list(m, "objectifs")) {
            objectives.add(parseObjective(type, o));
        }
        if (objectives.isEmpty()) {
            throw new IllegalArgumentException("aucun objectif");
        }
        Map<String, Object> r = Yaml.map(m.get("recompense"));
        List<String> problems = new ArrayList<>();
        List<ItemDef> items = ItemDef.parseList(Yaml.list(r, "objets"), problems::add, "récompense");
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join(" ; ", problems));
        }
        QuestDef.Reward reward = new QuestDef.Reward(Yaml.integer(r, "lueurs", 0), Yaml.integer(r, "xp", 0), items,
                Yaml.integer(r, "contribution", 0));
        Map<String, Object> need = Yaml.map(m.get("necessite"));
        return new QuestDef(id, giver, type, min, max, Math.max(0, Yaml.dbl(m, "poids", 10)),
                title, Yaml.str(m, "description", ""), Yaml.str(m, "intro", ""), Yaml.str(m, "fin", ""),
                objectives, reward, Yaml.bool(m, "adapter", type.scalable()), Yaml.bool(m, "dans-territoire", false),
                keys(Yaml.strList(need, "biomes")), keys(Yaml.strList(need, "structures")));
    }

    /** Clés de registre normalisées (minuscules, sans espaces, vides retirées). */
    private static List<String> keys(List<String> raw) {
        List<String> out = new ArrayList<>();
        for (String s : raw) {
            String k = s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
            if (!k.isEmpty() && !out.contains(k)) {
                out.add(k);
            }
        }
        return out;
    }

    static QuestDef.Objective parseObjective(QuestType type, Object node) {
        if (node instanceof String s) {
            // forme courte : « #logs x32 » (livrer), « ZOMBIE x8 » (chasser/miner)
            Amounts.Parsed p = Amounts.parse(s);
            if (type == QuestType.EXPLORER) {
                return new QuestDef.Objective(List.of(p.spec()), 1, null);
            }
            if (type == QuestType.COFFRES || type == QuestType.PECHER) {
                return new QuestDef.Objective(List.of(), p.amount(), null);
            }
            return new QuestDef.Objective(List.of(p.spec()), p.amount(), null);
        }
        Map<String, Object> m = Yaml.map(node);
        String name = Yaml.str(m, "nom", null);
        int amount = Yaml.integer(m, "quantite", 1);
        if (amount <= 0) {
            throw new IllegalArgumentException("quantité invalide");
        }
        return switch (type) {
            case LIVRER -> {
                String obj = Yaml.str(m, "objet", null);
                if (obj == null || obj.isBlank()) {
                    throw new IllegalArgumentException("objectif sans « objet »");
                }
                yield new QuestDef.Objective(List.of(obj.trim()), amount, name);
            }
            case CHASSER, MINER -> {
                List<String> targets = Yaml.strList(m, "cibles");
                if (targets.isEmpty()) {
                    throw new IllegalArgumentException("objectif sans « cibles »");
                }
                yield new QuestDef.Objective(targets, amount, name);
            }
            case EXPLORER -> {
                List<String> biomes = Yaml.strList(m, "biomes");
                if (biomes.isEmpty()) {
                    throw new IllegalArgumentException("objectif sans « biomes »");
                }
                yield new QuestDef.Objective(biomes, 1, name);
            }
            case COFFRES -> new QuestDef.Objective(List.of(), amount, name);
            case PECHER -> new QuestDef.Objective(Yaml.strList(m, "cibles"), amount, name);
        };
    }

    public Map<String, QuestDef> quests() {
        return quests;
    }

    public QuestDef get(String id) {
        return id == null ? null : quests.get(id);
    }

    public List<QuestDef> forGiver(String giver) {
        List<QuestDef> out = new ArrayList<>();
        for (QuestDef q : quests.values()) {
            if (q.giver().equals(giver)) {
                out.add(q);
            }
        }
        return out;
    }

    public boolean adaptAmounts() {
        return adaptAmounts;
    }

    public double bonusLueursPerChapter() {
        return bonusLueursPerChapter;
    }

    public int repeatMemory() {
        return repeatMemory;
    }

    public int newQuestDelaySeconds() {
        return newQuestDelaySeconds;
    }

    public ItemRewardMode itemRewardMode() {
        return itemRewardMode;
    }

    public int explorerSearchRadius() {
        return explorerSearchRadius;
    }

    public int explorerMaxChunks() {
        return explorerMaxChunks;
    }

    public List<String> ignoredSpawnReasons() {
        return ignoredSpawnReasons;
    }

    public int contributionPerUnit() {
        return contributionPerUnit;
    }
}
