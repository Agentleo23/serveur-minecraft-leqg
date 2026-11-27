package fr.leqg.monde.quete;

import fr.leqg.monde.util.Yaml;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Avancement COMMUN d'une quête active (une par PNJ donneur). Logique pure, sérialisable en Map
 * pour data.yml.
 */
public final class QuestState {

    private final String questId;
    private final int[] targets;
    private final int[] progress;
    private final Map<UUID, Integer> contributors = new LinkedHashMap<>();
    private String hint;
    private final long startedAt;

    public QuestState(String questId, int[] targets, long startedAt) {
        this.questId = questId;
        this.targets = new int[targets.length];
        for (int i = 0; i < targets.length; i++) {
            this.targets[i] = Math.max(1, targets[i]);
        }
        this.progress = new int[targets.length];
        this.startedAt = startedAt;
    }

    public String questId() {
        return questId;
    }

    public int objectives() {
        return targets.length;
    }

    public int target(int i) {
        return targets[i];
    }

    public int progress(int i) {
        return progress[i];
    }

    public int remaining(int i) {
        return Math.max(0, targets[i] - progress[i]);
    }

    public boolean objectiveDone(int i) {
        return progress[i] >= targets[i];
    }

    /**
     * Ajoute de l'avancement à un objectif (plafonné à la cible) et crédite le participant.
     *
     * @return quantité réellement comptée (0 si l'objectif était déjà rempli)
     */
    public int add(int i, int amount, UUID who) {
        if (i < 0 || i >= targets.length || amount <= 0) {
            return 0;
        }
        int added = Math.min(amount, remaining(i));
        if (added <= 0) {
            return 0;
        }
        progress[i] += added;
        if (who != null) {
            contributors.merge(who, added, Integer::sum);
        }
        return added;
    }

    public boolean isComplete() {
        for (int i = 0; i < targets.length; i++) {
            if (!objectiveDone(i)) {
                return false;
            }
        }
        return true;
    }

    /** Avancement global entre 0 et 1. */
    public double fraction() {
        long total = 0;
        long done = 0;
        for (int i = 0; i < targets.length; i++) {
            total += targets[i];
            done += Math.min(progress[i], targets[i]);
        }
        return total == 0 ? 1.0 : (double) done / total;
    }

    /** Participants (UUID → unités apportées), du premier au dernier arrivé. */
    public Map<UUID, Integer> contributors() {
        return Collections.unmodifiableMap(contributors);
    }

    /** Meilleur participant (null si personne). */
    public UUID topContributor() {
        UUID best = null;
        int bestN = -1;
        for (Map.Entry<UUID, Integer> e : contributors.entrySet()) {
            if (e.getValue() > bestN) {
                best = e.getKey();
                bestN = e.getValue();
            }
        }
        return best;
    }

    /** Indice d'exploration (direction du biome recherché), ou null. */
    public String hint() {
        return hint;
    }

    public void setHint(String hint) {
        this.hint = hint;
    }

    public long startedAt() {
        return startedAt;
    }

    // ── Sérialisation ──

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", questId);
        List<Integer> t = new ArrayList<>();
        List<Integer> p = new ArrayList<>();
        for (int i = 0; i < targets.length; i++) {
            t.add(targets[i]);
            p.add(progress[i]);
        }
        m.put("cibles", t);
        m.put("progres", p);
        Map<String, Object> c = new LinkedHashMap<>();
        for (Map.Entry<UUID, Integer> e : contributors.entrySet()) {
            c.put(e.getKey().toString(), e.getValue());
        }
        m.put("participants", c);
        if (hint != null) {
            m.put("indice", hint);
        }
        m.put("debut", startedAt);
        return m;
    }

    /** @return l'état, ou null si les données sont inutilisables */
    public static QuestState fromMap(Object node) {
        Map<String, Object> m = Yaml.map(node);
        String id = Yaml.str(m, "id", null);
        List<Object> t = Yaml.list(m, "cibles");
        List<Object> p = Yaml.list(m, "progres");
        if (id == null || t.isEmpty()) {
            return null;
        }
        int[] targets = new int[t.size()];
        for (int i = 0; i < targets.length; i++) {
            targets[i] = t.get(i) instanceof Number n ? n.intValue() : 1;
        }
        long started = m.get("debut") instanceof Number n ? n.longValue() : 0L;
        QuestState s = new QuestState(id, targets, started);
        for (int i = 0; i < targets.length && i < p.size(); i++) {
            int v = p.get(i) instanceof Number n ? n.intValue() : 0;
            s.progress[i] = Math.max(0, Math.min(v, s.targets[i]));
        }
        for (Map.Entry<String, Object> e : Yaml.map(m.get("participants")).entrySet()) {
            try {
                int v = e.getValue() instanceof Number n ? n.intValue() : 0;
                if (v > 0) {
                    s.contributors.put(UUID.fromString(e.getKey()), v);
                }
            } catch (IllegalArgumentException ignored) {
                // UUID invalide : ignoré
            }
        }
        s.hint = Yaml.str(m, "indice", null);
        return s;
    }
}
