package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/** Un point d'un monde (nom du monde et coordonnées). Logique pure. */
public record Point(String monde, double x, double y, double z) {

    /** Distance à plat (x, z), ou l'infini si les mondes diffèrent. */
    public double distance2D(Point o) {
        if (!monde.equals(o.monde)) {
            return Double.POSITIVE_INFINITY;
        }
        return Math.hypot(o.x - x, o.z - z);
    }

    /** « 120, 64, -35 ». */
    public String texte() {
        return Math.round(Math.floor(x)) + ", " + Math.round(Math.floor(y)) + ", " + Math.round(Math.floor(z));
    }

    public Map<String, Object> versMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("monde", monde);
        m.put("x", x);
        m.put("y", y);
        m.put("z", z);
        return m;
    }

    public static @Nullable Point depuisMap(@Nullable Map<?, ?> m) {
        if (m == null || !(m.get("monde") instanceof String w) || w.isBlank()) {
            return null;
        }
        if (!(m.get("x") instanceof Number x) || !(m.get("y") instanceof Number y) || !(m.get("z") instanceof Number z)) {
            return null;
        }
        return new Point(w, x.doubleValue(), y.doubleValue(), z.doubleValue());
    }
}
