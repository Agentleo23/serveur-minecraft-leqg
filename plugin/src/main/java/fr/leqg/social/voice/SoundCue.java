package fr.leqg.social.voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Un son du jeu à jouer (bip de radio...), lu depuis voix.yml :
 * {@code { son: "minecraft:block.note_block.bit", volume: 0.35, hauteur: 1.6, delai: 2 }}.
 *
 * @param key        identifiant du son (« espace:chemin »)
 * @param volume     0 à 2
 * @param pitch      hauteur 0,5 à 2
 * @param delayTicks délai avant de le jouer (0 à 40 ticks)
 */
public record SoundCue(String key, float volume, float pitch, int delayTicks) {

    /** Identifiant de ressource Minecraft (même règle que net.kyori.adventure.key.Key). */
    private static final Pattern KEY = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_./-]+");

    public static boolean isValidKey(String key) {
        return key != null && KEY.matcher(key).matches();
    }

    /** Clé normalisée avec l'espace de noms (« minecraft: » par défaut). */
    public String namespacedKey() {
        return key.indexOf(':') >= 0 ? key : "minecraft:" + key;
    }

    /**
     * Lit une liste de sons ; les entrées invalides sont ignorées avec un avertissement.
     *
     * @param raw     valeur YAML (liste de maps), peut être null
     * @param context chemin, pour les messages
     */
    public static List<SoundCue> parseList(List<?> raw, String context, Consumer<String> warn) {
        if (raw == null) {
            return List.of();
        }
        List<SoundCue> out = new ArrayList<>();
        int index = 0;
        for (Object o : raw) {
            index++;
            if (!(o instanceof Map<?, ?> map)) {
                warn.accept(context + " #" + index + " : il faut { son: ..., volume: ..., hauteur: ... } (entrée ignorée)");
                continue;
            }
            Object sound = map.get("son");
            String key = sound == null ? "" : sound.toString().trim().toLowerCase(Locale.ROOT);
            if (!isValidKey(key)) {
                warn.accept(context + " #" + index + " : son invalide « " + sound + " » (entrée ignorée)");
                continue;
            }
            float volume = (float) number(map.get("volume"), 0.5, 0, 2, context + " #" + index + " volume", warn);
            float pitch = (float) number(map.get("hauteur"), 1.0, 0.5, 2, context + " #" + index + " hauteur", warn);
            int delay = (int) Math.round(number(map.get("delai"), 0, 0, 40, context + " #" + index + " delai", warn));
            out.add(new SoundCue(key, volume, pitch, delay));
        }
        return List.copyOf(out);
    }

    private static double number(Object v, double def, double min, double max, String what, Consumer<String> warn) {
        if (v == null) {
            return def;
        }
        double d;
        if (v instanceof Number n) {
            d = n.doubleValue();
        } else {
            try {
                d = Double.parseDouble(v.toString().trim().replace(',', '.'));
            } catch (NumberFormatException e) {
                warn.accept(what + " : nombre invalide « " + v + " » (" + VoiceConfig.fmt(def) + " utilisé)");
                return def;
            }
        }
        if (!Double.isFinite(d)) {
            warn.accept(what + " : nombre invalide (" + VoiceConfig.fmt(def) + " utilisé)");
            return def;
        }
        if (d < min || d > max) {
            double c = Math.max(min, Math.min(max, d));
            warn.accept(what + " : " + VoiceConfig.fmt(d) + " hors limites [" + VoiceConfig.fmt(min) + " ; " + VoiceConfig.fmt(max) + "] → " + VoiceConfig.fmt(c));
            return c;
        }
        return d;
    }
}
