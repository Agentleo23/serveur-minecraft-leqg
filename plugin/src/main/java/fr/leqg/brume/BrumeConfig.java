package fr.leqg.brume;

import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Color;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;

/**
 * Valeurs de brume.yml, lues et validées une fois (au démarrage et à chaque /leqg reload).
 * Toute valeur invalide est signalée en console (WARNING, en français) et remplacée par sa valeur par défaut.
 */
final class BrumeConfig {

    /** Son configurable (clé Minecraft, volume, hauteur). */
    record SoundSpec(Key key, float volume, float pitch) {
        Sound sound(Sound.Source source) {
            return Sound.sound(key, source, volume, pitch);
        }
    }

    // ── frontière ──
    final double margin;
    final double pushHorizontal;
    final double pushVertical;
    final int pushCooldownTicks;
    final int checkTicks;
    final long messageCooldownMs;
    final SoundSpec pushSound;

    // ── particules ──
    final boolean particles;
    final int particleInterval;
    final double particleRadius;
    final double particleBelow;
    final double particleAbove;
    final int particleMax;
    final double particleDensity;
    final List<Color> particleColors;
    final float particleSizeMin;
    final float particleSizeMax;
    final double ashShare;
    final double smokeShare;
    final boolean particlesInBypass;

    // ── approche ──
    final double approachDistance;
    final long approachCooldownMs;
    final long approachRepeatMs;

    // ── libération ──
    final boolean announceUnlocks;
    final double unlockEffectRadius;
    final SoundSpec unlockGlobalSound;
    final SoundSpec unlockNearSound;

    // ── carte ──
    final boolean mapConfirm;
    final long mapConfirmMs;
    final int mapStep;

    // ── /lueur ──
    final int lueurRange;
    final int highlightSeconds;
    final long lueurValidityMs;

    // ── nether ──
    final int netherChapter;
    final double netherMin;
    final double netherMargin;
    final double netherMax;
    final int netherSearchRadius;
    final double netherGrow;
    final int netherGrowSeconds;
    final boolean netherAnnounce;

    private final ConfigurationSection messages;
    private final Logger log;

    private BrumeConfig(ConfigurationSection yml, Logger log) {
        this.log = log;
        Reader r = new Reader(yml, log);

        margin = r.dbl("frontiere.marge", 0.3, 0.01, 2.0);
        pushHorizontal = r.dbl("frontiere.poussee-horizontale", 0.32, 0.0, 1.5);
        pushVertical = r.dbl("frontiere.poussee-verticale", 0.1, 0.0, 1.0);
        pushCooldownTicks = r.integer("frontiere.poussee-delai-ticks", 6, 0, 100);
        checkTicks = r.integer("frontiere.verification-ticks", 20, 5, 200);
        messageCooldownMs = (long) (r.dbl("frontiere.message-delai-secondes", 3, 0, 120) * 1000);
        pushSound = r.sound("frontiere.son", "minecraft:entity.breeze.idle_air",
                r.dbl("frontiere.son-volume", 0.6, 0, 4), r.dbl("frontiere.son-hauteur", 1.4, 0.5, 2.0));

        particles = yml.getBoolean("particules.actives", true);
        particleInterval = r.integer("particules.intervalle-ticks", 10, 5, 100);
        particleRadius = r.dbl("particules.rayon", 20, 4, 48);
        particleBelow = r.dbl("particules.hauteur-dessous", 2, 0, 16);
        particleAbove = r.dbl("particules.hauteur-dessus", 5, 0, 24);
        particleMax = r.integer("particules.max-par-joueur", 70, 0, 400);
        particleDensity = r.dbl("particules.densite", 0.9, 0.05, 10);
        particleColors = r.colors("particules.couleurs", List.of("#C3C7D1", "#DADDE5", "#EEF0F5"));
        float sMin = (float) r.dbl("particules.taille-min", 1.4, 0.2, 4.0);
        float sMax = (float) r.dbl("particules.taille-max", 2.6, 0.2, 4.0);
        particleSizeMin = Math.min(sMin, sMax);
        particleSizeMax = Math.max(sMin, sMax);
        ashShare = r.dbl("particules.part-cendres", 0.18, 0, 1);
        smokeShare = r.dbl("particules.part-fumee", 0.04, 0, 1);
        particlesInBypass = yml.getBoolean("particules.visibles-en-bypass", true);

        approachDistance = r.dbl("approche.distance", 3, 0, 16);
        approachCooldownMs = (long) (r.dbl("approche.delai-secondes", 2, 0.5, 60) * 1000);
        approachRepeatMs = Math.max(approachCooldownMs,
                (long) (r.dbl("approche.rappel-secondes", 20, 1, 3600) * 1000));

        announceUnlocks = yml.getBoolean("liberation.annonce", true);
        unlockEffectRadius = r.dbl("liberation.rayon-effet", 80, 0, 256);
        unlockGlobalSound = r.sound("liberation.son-global", "minecraft:block.amethyst_block.resonate", 0.7, 1.2);
        unlockNearSound = r.sound("liberation.son-proche", "minecraft:block.beacon.power_select", 1.0, 1.1);

        mapConfirm = yml.getBoolean("carte.confirmation", true);
        mapConfirmMs = (long) (r.dbl("carte.confirmation-secondes", 6, 1, 60) * 1000);
        mapStep = r.integer("carte.pas", 3, 1, 9);

        lueurRange = r.integer("lueur.portee-chunks", 6, 1, 16);
        highlightSeconds = r.integer("lueur.surbrillance-secondes", 5, 0, 30);
        lueurValidityMs = (long) (r.dbl("lueur.validite-secondes", 60, 5, 600) * 1000);

        netherChapter = r.integer("nether.chapitre-ouverture", 4, 1, 6);
        netherMin = r.dbl("nether.taille-min", 384, NetherMath.MIN_SIZE, 1_000_000);
        netherMargin = r.dbl("nether.marge-forteresse", 96, 0, 2048);
        double max = r.dbl("nether.taille-max", 4096, NetherMath.MIN_SIZE, 59_999_968);
        if (max < netherMin) {
            log.warning("[brume.yml] nether.taille-max (" + max + ") est plus petit que nether.taille-min ("
                    + netherMin + ") : on utilise taille-min.");
            max = netherMin;
        }
        netherMax = max;
        netherSearchRadius = r.integer("nether.rayon-recherche-chunks", 64, 4, 256);
        netherGrow = r.dbl("nether.agrandissement-par-offrande", 96, 0, 100_000);
        netherGrowSeconds = r.integer("nether.agrandissement-secondes", 10, 0, 600);
        netherAnnounce = yml.getBoolean("nether.annonces", true);

        ConfigurationSection m = yml.getConfigurationSection("messages");
        messages = m;
    }

    static BrumeConfig load(ConfigurationSection yml, Logger log) {
        return new BrumeConfig(yml, log);
    }

    /** Texte MiniMessage d'un message (section "messages"), chaîne vide si absent. */
    String message(String key) {
        String s = messages == null ? null : messages.getString(key);
        if (s == null) {
            log.warning("[brume.yml] message manquant : messages." + key);
            return "";
        }
        return s;
    }

    /** Lecture tolérante : toute valeur invalide → WARNING + valeur par défaut. */
    private record Reader(ConfigurationSection yml, Logger log) {

        double dbl(String path, double def, double min, double max) {
            Object o = yml.get(path);
            double v;
            if (o == null) {
                v = def;
            } else if (o instanceof Number n) {
                v = n.doubleValue();
            } else {
                try {
                    v = Double.parseDouble(String.valueOf(o).trim().replace(',', '.'));
                } catch (NumberFormatException e) {
                    log.warning("[brume.yml] " + path + " : « " + o + " » n'est pas un nombre, valeur par défaut "
                            + def + " utilisée.");
                    return def;
                }
            }
            if (Double.isNaN(v) || v < min || v > max) {
                double c = Double.isNaN(v) ? def : Math.max(min, Math.min(max, v));
                log.warning("[brume.yml] " + path + " = " + v + " hors limites [" + min + " ; " + max + "], "
                        + c + " utilisé.");
                return c;
            }
            return v;
        }

        int integer(String path, int def, int min, int max) {
            return (int) Math.round(dbl(path, def, min, max));
        }

        SoundSpec sound(String path, String def, double volume, double pitch) {
            String s = yml.getString(path, def);
            Key key;
            try {
                key = Key.key(s == null || s.isBlank() ? def : s.trim().toLowerCase(Locale.ROOT));
            } catch (InvalidKeyException e) {
                log.warning("[brume.yml] " + path + " : son invalide « " + s + " », « " + def + " » utilisé.");
                key = Key.key(def);
            }
            return new SoundSpec(key, (float) volume, (float) pitch);
        }

        List<Color> colors(String path, List<String> def) {
            List<String> raw = yml.getStringList(path);
            if (raw.isEmpty()) {
                raw = def;
            }
            List<Color> out = new ArrayList<>();
            for (String s : raw) {
                Color c = parseColor(s);
                if (c == null) {
                    log.warning("[brume.yml] " + path + " : couleur invalide « " + s + " » (format #RRGGBB), ignorée.");
                } else {
                    out.add(c);
                }
            }
            if (out.isEmpty()) {
                for (String s : def) {
                    out.add(parseColor(s));
                }
            }
            return List.copyOf(out);
        }
    }

    /** "#RRGGBB" ou "RRGGBB" → couleur ; null si invalide. */
    static Color parseColor(String s) {
        int rgb = parseRgb(s);
        return rgb < 0 ? null : Color.fromRGB(rgb);
    }

    /** "#RRGGBB" ou "RRGGBB" → entier 0xRRGGBB ; -1 si invalide. */
    static int parseRgb(String s) {
        if (s == null) {
            return -1;
        }
        String t = s.trim();
        if (t.startsWith("#")) {
            t = t.substring(1);
        }
        if (t.length() != 6) {
            return -1;
        }
        try {
            return Integer.parseInt(t, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
