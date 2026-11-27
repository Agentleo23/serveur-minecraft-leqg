package fr.leqg.progression;

import fr.leqg.core.ItemSpec;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Offrande en cours au Cœur (état mutable, thread principal uniquement).
 * Une offrande = quelques lignes « objet × quantité », remplies en commun.
 */
public final class Offering {

    /** Une ligne de l'offrande. */
    public static final class Line {
        private final String spec;
        private final ItemSpec item;
        private final int required;
        private final int points;
        private int deposited;

        Line(String spec, ItemSpec item, int required, int points, int deposited) {
            this.spec = spec;
            this.item = item;
            this.required = Math.max(1, required);
            this.points = Math.max(0, points);
            this.deposited = Math.max(0, Math.min(this.required, deposited));
        }

        public String spec() {
            return spec;
        }

        public ItemSpec item() {
            return item;
        }

        public int required() {
            return required;
        }

        public int deposited() {
            return deposited;
        }

        public int points() {
            return points;
        }

        public int remaining() {
            return required - deposited;
        }

        public boolean complete() {
            return deposited >= required;
        }

        /** Ajoute des objets déposés (borné à la quantité demandée). @return quantité réellement comptée */
        int add(int n) {
            int counted = Math.max(0, Math.min(n, remaining()));
            deposited += counted;
            return counted;
        }
    }

    private final int chapter;
    private final boolean rite;
    private final List<Line> lines;
    private int rerolls;

    Offering(int chapter, boolean rite, List<Line> lines, int rerolls) {
        this.chapter = chapter;
        this.rite = rite;
        this.lines = new ArrayList<>(lines);
        this.rerolls = Math.max(0, rerolls);
    }

    public int chapter() {
        return chapter;
    }

    public boolean isRite() {
        return rite;
    }

    public List<Line> lines() {
        return Collections.unmodifiableList(lines);
    }

    public int rerolls() {
        return rerolls;
    }

    void incrementRerolls() {
        rerolls++;
    }

    /** Remplace les lignes non entamées par de nouvelles (relance). */
    void replaceUntouched(List<Line> replacements) {
        List<Line> kept = new ArrayList<>();
        for (Line l : lines) {
            if (l.deposited > 0) {
                kept.add(l);
            }
        }
        lines.clear();
        lines.addAll(kept);
        lines.addAll(replacements);
    }

    /** Nombre de lignes encore vierges (relançables). */
    public int untouchedCount() {
        int n = 0;
        for (Line l : lines) {
            if (l.deposited == 0) {
                n++;
            }
        }
        return n;
    }

    public boolean isComplete() {
        if (lines.isEmpty()) {
            return false;
        }
        for (Line l : lines) {
            if (!l.complete()) {
                return false;
            }
        }
        return true;
    }

    /** Progression 0..1 (moyenne des lignes). */
    public double progress() {
        int[] req = new int[lines.size()];
        int[] dep = new int[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            req[i] = lines.get(i).required;
            dep[i] = lines.get(i).deposited;
        }
        return OffrandeGenerator.progress(req, dep);
    }

    /** Toutes les lignes comme remplies (admin : /leqg requete skip). */
    void fillAll() {
        for (Line l : lines) {
            l.deposited = l.required;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Sauvegarde
    // ════════════════════════════════════════════════════════════

    void save(ConfigurationSection s) {
        s.set("chapitre", chapter);
        s.set("rite", rite);
        s.set("relances", rerolls);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Line l : lines) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("objet", l.spec);
            m.put("requis", l.required);
            m.put("depose", l.deposited);
            m.put("points", l.points);
            out.add(m);
        }
        s.set("lignes", out);
    }

    /** Relit une offrande sauvegardée ; null si absente ou inutilisable. */
    static @Nullable Offering load(@Nullable ConfigurationSection s, Logger log) {
        if (s == null || !s.contains("lignes")) {
            return null;
        }
        List<Line> lines = new ArrayList<>();
        for (Map<?, ?> m : s.getMapList("lignes")) {
            Object spec = m.get("objet");
            if (!(spec instanceof String str)) {
                continue;
            }
            ItemSpec item = ItemSpec.tryParse(str, log, "offrande sauvegardée");
            if (item == null) {
                return null; // objet devenu invalide : on régénérera l'offrande
            }
            lines.add(new Line(str, item, num(m.get("requis"), 1), num(m.get("points"), 1), num(m.get("depose"), 0)));
        }
        if (lines.isEmpty()) {
            return null;
        }
        return new Offering(s.getInt("chapitre", 1), s.getBoolean("rite", false), lines, s.getInt("relances", 0));
    }

    private static int num(Object o, int def) {
        return o instanceof Number n ? n.intValue() : def;
    }
}
