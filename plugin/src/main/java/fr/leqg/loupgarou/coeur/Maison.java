package fr.leqg.loupgarou.coeur;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * La maison d'un joueur : le centre (déclaré avec /maison, dans la maison) et l'entrée (déclarée avec /entree, devant
 * la porte : c'est là que se dresse sa tombe s'il meurt et que les visiteurs « frappent »).
 */
public record Maison(Point centre, @Nullable Point entree) {

    public boolean complete() {
        return entree != null;
    }

    public Maison avecEntree(@Nullable Point e) {
        return new Maison(centre, e);
    }

    public Map<String, Object> versMap() {
        Map<String, Object> m = new LinkedHashMap<>(centre.versMap());
        if (entree != null) {
            m.put("entree", entree.versMap());
        }
        return m;
    }

    public static @Nullable Maison depuisMap(@Nullable Map<?, ?> m) {
        Point c = Point.depuisMap(m);
        if (c == null) {
            return null;
        }
        Point e = m.get("entree") instanceof Map<?, ?> em ? Point.depuisMap(em) : null;
        if (e != null && !e.monde().equals(c.monde())) {
            e = null;
        }
        return new Maison(c, e);
    }
}
