package fr.leqg.brume;

import java.util.HashMap;
import java.util.Map;

/**
 * Limite la fréquence des lignes du journal de débogage (/leqg debug brume on) : un joueur qui pousse contre
 * la Brume produit un refus à chaque déplacement (20 par seconde). On n'écrit qu'une ligne par clé et par
 * intervalle, en comptant celles qu'on a tues. Logique pure (testée par JUnit), thread principal uniquement.
 */
final class LogThrottle {

    private final Map<String, long[]> state = new HashMap<>();

    /**
     * @return -1 si la ligne doit être tue (moins de {@code everyMs} depuis la dernière écrite pour cette clé),
     * sinon le nombre de lignes tues depuis la dernière écrite (0 la première fois)
     */
    int pass(String key, long nowMs, long everyMs) {
        long[] s = state.get(key);
        if (s == null) {
            state.put(key, new long[]{nowMs, 0});
            return 0;
        }
        if (nowMs - s[0] < everyMs) {
            s[1]++;
            return -1;
        }
        int skipped = (int) Math.min(Integer.MAX_VALUE, s[1]);
        s[0] = nowMs;
        s[1] = 0;
        return skipped;
    }

    /** Oublie toutes les clés qui commencent par ce préfixe (joueur déconnecté). */
    void forget(String prefix) {
        state.keySet().removeIf(k -> k.startsWith(prefix));
    }

    void clear() {
        state.clear();
    }

    int size() {
        return state.size();
    }
}
