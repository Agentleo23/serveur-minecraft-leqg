package fr.leqg.social.voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;

/**
 * Fréquences du talkie-walkie : de {@value #MIN} à {@value #MAX} (logique pure, sans Bukkit).
 */
public final class Frequencies {

    public static final int MIN = 1;
    public static final int MAX = 99;

    /**
     * Canaux réservés aux radios du Loup-Garou (§ 0 ter, point 8) : hors de portée de la molette du talkie normal
     * (1–99), donc impossibles à régler par un joueur. Le vocal les traite comme n'importe quelle fréquence.
     */
    public static final int CANAL_VILLAGE = 100;
    public static final int CANAL_MEUTE = 101;

    private Frequencies() {
    }

    /** true si {@code f} est une fréquence valide (1–99). */
    public static boolean isValid(int f) {
        return f >= MIN && f <= MAX;
    }

    /** true pour une fréquence du talkie (1–99) ou un canal réservé d'un jeu (100, 101). */
    public static boolean isChannel(int f) {
        return isValid(f) || f == CANAL_VILLAGE || f == CANAL_MEUTE;
    }

    /** Nom d'un canal pour l'admin : le numéro, ou « village » / « meute » pour les canaux du Loup-Garou. */
    public static String label(int f) {
        return switch (f) {
            case CANAL_VILLAGE -> "village";
            case CANAL_MEUTE -> "meute";
            default -> String.valueOf(f);
        };
    }

    /** Ramène dans [1, 99]. */
    public static int clamp(int f) {
        return Math.max(MIN, Math.min(MAX, f));
    }

    /**
     * Tourne la molette : avance de {@code delta} crans en bouclant (99 + 1 → 1, 1 − 1 → 99),
     * comme le bouton d'un vrai poste.
     */
    public static int step(int f, int delta) {
        int span = MAX - MIN + 1;
        int zeroBased = Math.floorMod(clamp(f) - MIN + delta, span);
        return zeroBased + MIN;
    }

    /** Lit une fréquence tapée par un joueur ("7", " 42 ", "canal 7" refusé). */
    public static OptionalInt parse(String text) {
        if (text == null) {
            return OptionalInt.empty();
        }
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty() || s.length() > 3) {
            return OptionalInt.empty();
        }
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return OptionalInt.empty();
            }
        }
        int v = Integer.parseInt(s);
        return isValid(v) ? OptionalInt.of(v) : OptionalInt.empty();
    }

    /**
     * Ensemble immuable de fréquences (1–99, plus les canaux réservés 100 et 101) codé sur 128 bits : idéal pour l'instantané lu
     * par le thread réseau du vocal (aucune allocation à la lecture).
     */
    public record FrequencySet(long low, long high) {

        public static final FrequencySet EMPTY = new FrequencySet(0L, 0L);

        public static FrequencySet of(int... frequencies) {
            FrequencySet s = EMPTY;
            for (int f : frequencies) {
                s = s.with(f);
            }
            return s;
        }

        /** Copie avec {@code f} en plus (ignoré si hors limites). */
        public FrequencySet with(int f) {
            if (!isChannel(f)) {
                return this;
            }
            return f < 64 ? new FrequencySet(low | (1L << f), high) : new FrequencySet(low, high | (1L << (f - 64)));
        }

        public boolean contains(int f) {
            if (!isChannel(f)) {
                return false;
            }
            return f < 64 ? (low & (1L << f)) != 0 : (high & (1L << (f - 64))) != 0;
        }

        /** Copie sans les canaux réservés (ce qu'un joueur peut régler lui-même). */
        public FrequencySet withoutReserved() {
            return new FrequencySet(low, high & ~((1L << (CANAL_VILLAGE - 64)) | (1L << (CANAL_MEUTE - 64))));
        }

        public boolean isEmpty() {
            return low == 0L && high == 0L;
        }

        public int size() {
            return Long.bitCount(low) + Long.bitCount(high);
        }

        /** Fréquences dans l'ordre croissant (canaux réservés compris, à la fin). */
        public List<Integer> toList() {
            List<Integer> out = new ArrayList<>(size());
            for (int f = MIN; f <= CANAL_MEUTE; f++) {
                if (contains(f)) {
                    out.add(f);
                }
            }
            return out;
        }
    }
}
