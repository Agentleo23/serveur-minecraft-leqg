package fr.leqg.monde.nuit;

import fr.leqg.monde.util.Yaml;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Contenu de evenements.yml (section nuit-de-brume). */
public record NightConfig(boolean enabled, int minChapter, double probability, double healthBonus,
                          double lootMultiplier, double xpMultiplier, int killGoal, boolean adaptGoal,
                          TreeMap<Integer, Integer> rewardByChapter, boolean preventSleep, boolean ambient) {

    public static NightConfig parse(ConfigurationSection root, Consumer<String> warn) {
        Map<String, Object> m = Yaml.map(root.getConfigurationSection("nuit-de-brume"));
        double p = Yaml.dbl(m, "probabilite", 0.15);
        if (p < 0 || p > 1) {
            warn.accept("evenements.yml : probabilite doit être entre 0 et 1 (" + p + ") — 0.15 utilisé");
            p = 0.15;
        }
        TreeMap<Integer, Integer> rewards = new TreeMap<>();
        Object r = m.get("recompense-lueurs");
        if (r instanceof Number n) {
            rewards.put(1, Math.max(0, n.intValue()));
        } else {
            for (Map.Entry<String, Object> e : Yaml.map(r).entrySet()) {
                try {
                    int v = e.getValue() instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(e.getValue()));
                    rewards.put(Integer.parseInt(e.getKey().trim()), Math.max(0, v));
                } catch (NumberFormatException ex) {
                    warn.accept("evenements.yml : recompense-lueurs « " + e.getKey() + " » ignorée");
                }
            }
        }
        if (rewards.isEmpty()) {
            rewards.put(1, 2);
        }
        return new NightConfig(Yaml.bool(m, "active", true),
                Math.max(1, Yaml.integer(m, "chapitre-min", 2)), p,
                Math.max(0, Yaml.dbl(m, "bonus-vie", 0.5)),
                Math.max(1, Yaml.dbl(m, "multiplicateur-butin", 2.0)),
                Math.max(1, Yaml.dbl(m, "multiplicateur-xp", 2.0)),
                Math.max(1, Yaml.integer(m, "objectif-monstres", 20)),
                Yaml.bool(m, "adapter-objectif", true),
                rewards,
                Yaml.bool(m, "empecher-sommeil", true),
                Yaml.bool(m, "ambiance", true));
    }

    /** Lueurs offertes à l'aube si l'objectif est atteint, selon le chapitre. */
    public int rewardAt(int chapter) {
        Map.Entry<Integer, Integer> e = rewardByChapter.floorEntry(chapter);
        if (e == null) {
            e = rewardByChapter.firstEntry();
        }
        return e == null ? 0 : e.getValue();
    }
}
