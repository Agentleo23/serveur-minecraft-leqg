package fr.leqg.social.voice;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Configuration du module vocal (voix.yml), IMMUABLE : relue en bloc à chaque /leqg reload et publiée
 * dans un champ volatile (le thread réseau du vocal la lit sans verrou).
 *
 * <p>Toute valeur invalide est signalée (avertissement en français) et remplacée par une valeur sûre :
 * un fichier abîmé ne doit jamais faire planter le serveur. Les noms de matériaux sont gardés en texte
 * et vérifiés par le code Bukkit (pour que cette classe reste testable sans serveur).</p>
 *
 * <p>Un ingrédient de la recette est un objet ({@code STICK}, gardé en majuscules sans « minecraft: ») ou un tag
 * d'objets ({@code #minecraft:planks} : toutes les planches, gardé en minuscules avec son espace de noms) : voir
 * {@link #normalizeIngredient}.</p>
 */
public record VoiceConfig(
        boolean radioEnabled,
        int defaultFrequency,
        boolean crossDimension,
        double radioRange,
        boolean ignoreIfNearby,
        boolean offHandTransmits,
        long endOfTransmissionMs,
        List<Preset> presets,
        boolean effectEnabled,
        RadioEffect.Settings effect,
        RadioStatic.Settings radioStatic,
        RadioClips.Settings radioClips,
        boolean beepsEnabled,
        List<SoundCue> openBeep,
        List<SoundCue> closeBeep,
        List<SoundCue> senderBeep,
        List<SoundCue> senderEndBeep,
        String itemMaterial,
        Glint glint,
        boolean recipeEnabled,
        List<String> recipeShape,
        Map<Character, String> recipeIngredients,
        boolean spyEnabled,
        boolean mutedReminder,
        boolean modCheckEnabled,
        int modCheckDelaySeconds,
        String guideLink,
        String modMissingMessage,
        String modDisconnectedMessage) {

    /** Nombre maximal de préréglages (une rangée du menu). */
    public static final int MAX_PRESETS = 7;

    /** Recette par défaut : un bâton (l'antenne) au-dessus d'une planche de n'importe quel bois (le boîtier). */
    public static final List<String> DEFAULT_SHAPE = List.of("B", "P");
    public static final Map<Character, String> DEFAULT_INGREDIENTS = defaultIngredients();

    /** Tag d'objets bien écrit (après {@link #normalizeIngredient}) : « #espace:chemin », en minuscules. */
    private static final Pattern TAG = Pattern.compile("#[a-z0-9_.-]+:[a-z0-9_./-]+");

    public static final String DEFAULT_MOD_MISSING = "<gold>🎙</gold> <yellow>Tu n'as pas le mod <white>Simple Voice Chat</white> :"
            + " sans lui, tu n'entends pas les autres joueurs et ton talkie-walkie reste muet.</yellow> <lien>";
    public static final String DEFAULT_MOD_DISCONNECTED = "<gold>🎙</gold> <yellow>Ton mod vocal est bien là, mais il n'arrive pas"
            + " à se connecter au serveur vocal. Appuie sur <white>V</white> pour vérifier, ou préviens un admin.</yellow> <lien>";

    /**
     * Clic de l'émetteur quand il commence à parler (comme voix.yml) : un clic de bouton aigu, très discret (volume
     * 0,06 depuis la 2.2.1 ; 0,15 avant, 8 dB plus fort).
     */
    public static final List<SoundCue> DEFAULT_SENDER_CLICK = List.of(new SoundCue("minecraft:ui.button.click", 0.06f, 2.0f, 0));
    /** Clic de l'émetteur quand il a fini (bouton relâché, 2.2.1) : le même clic, un peu plus grave. */
    public static final List<SoundCue> DEFAULT_SENDER_RELEASE_CLICK = List.of(new SoundCue("minecraft:ui.button.click", 0.06f, 1.6f, 0));

    /** Lueur (reflet enchanté) de l'objet radio. */
    public enum Glint { ALWAYS, WHEN_ON, NEVER }

    /**
     * Préréglage du menu de fréquence.
     *
     * @param frequency fréquence 1–99
     * @param name      nom affiché
     * @param icon      matériau de l'icône (texte, vérifié côté Bukkit)
     */
    public record Preset(int frequency, String name, String icon) {
    }

    /** Nom du préréglage de cette fréquence, ou null. */
    public String presetName(int frequency) {
        for (Preset p : presets) {
            if (p.frequency() == frequency) {
                return p.name();
            }
        }
        return null;
    }

    /** Réglages du routeur (les distances viennent du serveur SVC). */
    public VoiceRouter.Settings routerSettings(double voiceDistance, double whisperDistance) {
        return new VoiceRouter.Settings(voiceDistance, whisperDistance, radioEnabled, crossDimension, radioRange,
                ignoreIfNearby, spyEnabled);
    }

    // ════════════════════════════════════════════════════════════
    //  Lecture
    // ════════════════════════════════════════════════════════════

    /**
     * Lit la configuration.
     *
     * @param cfg  racine de voix.yml (avec, en production, les valeurs par défaut du jar)
     * @param warn reçoit chaque avertissement (en français)
     */
    public static VoiceConfig load(ConfigurationSection cfg, Consumer<String> warn) {
        Reader r = new Reader(cfg, warn);
        boolean radio = r.bool("radio.active", true);
        int defFreq = r.integer("radio.frequence-defaut", 1, Frequencies.MIN, Frequencies.MAX);
        boolean cross = r.bool("radio.inter-dimension", false);
        double range = r.number("radio.portee", 0, 0, 1_000_000);
        boolean ignore = r.bool("radio.ignorer-si-proche", true);
        boolean offHand = r.bool("radio.main-secondaire", true);
        long endMs = r.integer("radio.fin-transmission-ms", 350, 150, 3000);
        List<Preset> presets = presets(cfg == null ? null : cfg.getList("radio.prereglages"), warn);

        boolean fx = r.bool("radio.effet.actif", true);
        RadioEffect.Settings d = RadioEffect.Settings.DEFAULT;
        double low = r.number("radio.effet.coupure-basse", d.lowCutHz(), 50, 2000);
        double high = r.number("radio.effet.coupure-haute", d.highCutHz(), 500, 12000);
        if (high < low * 1.5) {
            warn.accept("radio.effet : coupure-haute (" + high + " Hz) trop proche de coupure-basse (" + low
                    + " Hz) → valeurs par défaut 300 / 3400 Hz");
            low = d.lowCutHz();
            high = d.highCutHz();
        }
        RadioEffect.Settings effect = new RadioEffect.Settings(low, high,
                r.number("radio.effet.presence", d.presenceDb(), -12, 12),
                r.number("radio.effet.saturation", d.drive(), 0, 1),
                r.number("radio.effet.souffle", d.noise(), 0, 0.1),
                r.number("radio.effet.gain", d.outputGain(), 0, 4)).sanitized();

        // les sons d'un vrai talkie-walkie (2.2.1) ; l'ancien grésillement calculé (2.1.0) ne sert plus que si on
        // coupe ces sons et qu'on le remet (ou en secours, si un fichier son manque : voir RadioClips)
        RadioClips.Settings dc = RadioClips.Settings.DEFAULT;
        RadioClips.Settings clips = new RadioClips.Settings(r.bool("radio.sons.actif", dc.enabled()),
                style(r.string("radio.sons.debut", dc.start().yaml()), "radio.sons.debut", dc.start(), warn),
                style(r.string("radio.sons.fin", dc.end().yaml()), "radio.sons.fin", dc.end(), warn),
                r.number("radio.sons.volume", dc.volume(), 0, 1));
        RadioStatic.Settings ds = RadioStatic.Settings.DEFAULT;
        RadioStatic.Settings noise = new RadioStatic.Settings(r.bool("radio.gresillement.actif", ds.enabled()),
                r.integer("radio.gresillement.ouverture-ms", ds.openMs(), 0, RadioStatic.MAX_OPEN_MS),
                r.integer("radio.gresillement.fermeture-ms", ds.closeMs(), 0, RadioStatic.MAX_CLOSE_MS),
                r.number("radio.gresillement.volume", ds.volume(), 0, 1));

        // les anciens bips (sons du jeu) : désactivés par défaut depuis la 2.1.0 (remplacés par les sons de la radio)
        boolean beeps = r.bool("radio.bips.actif", false);
        List<SoundCue> open = SoundCue.parseList(cfg == null ? null : cfg.getList("radio.bips.ouverture"),
                "radio.bips.ouverture", warn);
        List<SoundCue> close = SoundCue.parseList(cfg == null ? null : cfg.getList("radio.bips.fermeture"),
                "radio.bips.fermeture", warn);
        // le petit clic de celui qui émet (avant la 2.1.0 : radio.bips.emetteur, qui n'est plus lu)
        List<SoundCue> sender = cfg == null || !cfg.contains("radio.clic-emetteur") ? DEFAULT_SENDER_CLICK
                : SoundCue.parseList(cfg.getList("radio.clic-emetteur"), "radio.clic-emetteur", warn);
        // et quand il a fini (2.2.1 ; un voix.yml plus ancien n'a pas cette clé : clic par défaut)
        List<SoundCue> senderEnd = cfg == null || !cfg.contains("radio.clic-emetteur-fin") ? DEFAULT_SENDER_RELEASE_CLICK
                : SoundCue.parseList(cfg.getList("radio.clic-emetteur-fin"), "radio.clic-emetteur-fin", warn);

        String material = r.string("radio.objet.materiau", "ECHO_SHARD").trim().toUpperCase(Locale.ROOT);
        if (material.isEmpty()) {
            material = "ECHO_SHARD";
        }
        Glint glint = glint(r.string("radio.objet.lueur", "allumee"), warn);

        boolean recipe = r.bool("radio.recette.active", true);
        List<String> shape = cfg == null ? null : cfg.getStringList("radio.recette.forme");
        Map<Character, String> ingredients = ingredients(cfg == null ? null : cfg.getConfigurationSection("radio.recette.ingredients"));
        String recipeError = validateRecipe(shape, ingredients);
        if (recipeError != null) {
            warn.accept("radio.recette : " + recipeError + " → recette par défaut utilisée");
            shape = DEFAULT_SHAPE;
            ingredients = DEFAULT_INGREDIENTS;
        }

        boolean spy = r.bool("ecoute.active", true);
        boolean reminder = r.bool("mute.rappel", true);
        boolean modCheck = r.bool("detection-mod.active", true);
        int delay = r.integer("detection-mod.delai-secondes", 15, 3, 120);
        String link = r.string("detection-mod.lien-guide", "").trim();
        String missing = r.string("detection-mod.message-absent", DEFAULT_MOD_MISSING);
        String disconnected = r.string("detection-mod.message-deconnecte", DEFAULT_MOD_DISCONNECTED);

        return new VoiceConfig(radio, defFreq, cross, range, ignore, offHand, endMs, presets, fx, effect, noise, clips, beeps,
                open, close, sender, senderEnd, material, glint, recipe, List.copyOf(shape), Map.copyOf(ingredients), spy, reminder,
                modCheck, delay, link, missing, disconnected);
    }

    /** Configuration par défaut (sans fichier). */
    public static VoiceConfig defaults() {
        return load(null, w -> {
        });
    }

    private static List<Preset> presets(List<?> raw, Consumer<String> warn) {
        if (raw == null) {
            return List.of();
        }
        List<Preset> out = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        int index = 0;
        for (Object o : raw) {
            index++;
            String ctx = "radio.prereglages #" + index;
            if (!(o instanceof Map<?, ?> map)) {
                warn.accept(ctx + " : il faut { frequence: ..., nom: ..., icone: ... } (ignoré)");
                continue;
            }
            Object f = map.get("frequence");
            int freq;
            try {
                freq = f instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(f).trim());
            } catch (NumberFormatException e) {
                warn.accept(ctx + " : fréquence invalide « " + f + " » (ignoré)");
                continue;
            }
            if (!Frequencies.isValid(freq)) {
                warn.accept(ctx + " : fréquence " + freq + " hors de 1–99 (ignoré)");
                continue;
            }
            if (!seen.add(freq)) {
                warn.accept(ctx + " : fréquence " + freq + " en double (ignoré)");
                continue;
            }
            if (out.size() >= MAX_PRESETS) {
                warn.accept(ctx + " : " + MAX_PRESETS + " préréglages au maximum (ignoré)");
                continue;
            }
            Object nameObj = map.get("nom");
            String name = nameObj == null ? "" : nameObj.toString().trim();
            if (name.length() > 32) {
                name = name.substring(0, 32);
            }
            Object iconObj = map.get("icone");
            String icon = iconObj == null ? "PAPER" : iconObj.toString().trim().toUpperCase(Locale.ROOT);
            out.add(new Preset(freq, name, icon.isEmpty() ? "PAPER" : icon));
        }
        return List.copyOf(out);
    }

    private static RadioClips.Style style(String raw, String path, RadioClips.Style def, Consumer<String> warn) {
        RadioClips.Style s = RadioClips.Style.parse(raw);
        if (s == null) {
            warn.accept(path + " : « " + raw + " » inconnu (clic, bip ou aucun) → " + def.yaml());
            return def;
        }
        return s;
    }

    private static Glint glint(String raw, Consumer<String> warn) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        return switch (s) {
            case "toujours", "always", "oui", "true" -> Glint.ALWAYS;
            case "allumee", "allumée", "on", "allume", "allumé" -> Glint.WHEN_ON;
            case "jamais", "never", "non", "false" -> Glint.NEVER;
            default -> {
                warn.accept("radio.objet.lueur : « " + raw + " » inconnu (toujours, allumee ou jamais) → allumee");
                yield Glint.WHEN_ON;
            }
        };
    }

    private static Map<Character, String> ingredients(ConfigurationSection section) {
        if (section == null) {
            return DEFAULT_INGREDIENTS;
        }
        Map<Character, String> out = new LinkedHashMap<>();
        for (String k : section.getKeys(false)) {
            if (k.length() != 1) {
                out.put('\0', k); // clé invalide : signalée par validateRecipe
                continue;
            }
            // une valeur vide (« P: ») ou mangée par YAML (« P: #minecraft:planks » sans guillemets : le # commence un
            // commentaire) donne "" : validateRecipe le signale pour cette lettre
            String v = section.getString(k);
            out.put(k.charAt(0), v == null ? "" : normalizeIngredient(v));
        }
        return out;
    }

    /**
     * Écriture unique d'un ingrédient, pour le comparer et le chercher : un tag ({@code #...}) en minuscules, avec
     * « minecraft: » s'il n'a pas d'espace de noms ({@code #Planks} → {@code #minecraft:planks}) ; un objet en
     * majuscules, sans « minecraft: » ({@code minecraft:stick} → {@code STICK}).
     */
    static String normalizeIngredient(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.startsWith("#")) {
            String key = s.substring(1).trim().toLowerCase(Locale.ROOT);
            if (!key.isEmpty() && key.indexOf(':') < 0) {
                key = "minecraft:" + key;
            }
            return "#" + key;
        }
        String up = s.toUpperCase(Locale.ROOT);
        return up.startsWith("MINECRAFT:") ? up.substring("MINECRAFT:".length()) : up;
    }

    /** true pour un tag d'objets ({@code #minecraft:planks}), false pour un objet ({@code STICK}). */
    public static boolean isTag(String ingredient) {
        return ingredient != null && ingredient.startsWith("#");
    }

    /** true si ce tag (déjà passé par {@link #normalizeIngredient}) est bien écrit : « #espace:chemin ». */
    public static boolean isValidTag(String ingredient) {
        return ingredient != null && TAG.matcher(ingredient).matches();
    }

    /** @return null si la recette est cohérente, sinon la raison (en français) */
    static String validateRecipe(List<String> shape, Map<Character, String> ingredients) {
        if (shape == null || shape.isEmpty() || shape.size() > 3) {
            return "la forme doit avoir 1 à 3 lignes";
        }
        int width = shape.get(0).length();
        if (width < 1 || width > 3) {
            return "chaque ligne de la forme doit faire 1 à 3 caractères";
        }
        Set<Character> used = new HashSet<>();
        for (String row : shape) {
            if (row.length() != width) {
                return "toutes les lignes de la forme doivent avoir la même longueur";
            }
            for (char c : row.toCharArray()) {
                if (c != ' ') {
                    used.add(c);
                }
            }
        }
        if (used.isEmpty()) {
            return "la forme est vide";
        }
        if (ingredients == null || ingredients.containsKey('\0')) {
            return "les clés des ingrédients doivent être une seule lettre";
        }
        for (char c : used) {
            String m = ingredients.get(c);
            if (m == null || m.isBlank()) {
                return "aucun ingrédient pour la lettre « " + c + " » (un tag comme \"#minecraft:planks\" s'écrit entre"
                        + " guillemets, sinon le # commence un commentaire)";
            }
            if (isTag(m) && !isValidTag(m)) {
                return "« " + m + " » (lettre « " + c + " ») n'est pas un nom de tag valide : par exemple"
                        + " \"#minecraft:planks\" (toutes les planches) ou \"#minecraft:logs\" (toutes les bûches)";
            }
        }
        return null;
    }

    private static Map<Character, String> defaultIngredients() {
        Map<Character, String> m = new LinkedHashMap<>();
        m.put('B', "STICK");             // l'antenne
        m.put('P', "#minecraft:planks"); // le boîtier : une planche de n'importe quel bois
        return java.util.Collections.unmodifiableMap(m);
    }

    /** Lecture tolérante avec avertissements. */
    private record Reader(ConfigurationSection cfg, Consumer<String> warn) {

        Object raw(String path) {
            return cfg == null ? null : cfg.get(path);
        }

        boolean bool(String path, boolean def) {
            Object v = raw(path);
            if (v == null) {
                return def;
            }
            if (v instanceof Boolean b) {
                return b;
            }
            String s = v.toString().trim().toLowerCase(Locale.ROOT);
            switch (s) {
                case "true", "oui", "on", "vrai" -> {
                    return true;
                }
                case "false", "non", "off", "faux" -> {
                    return false;
                }
                default -> {
                    warn.accept(path + " : « " + v + " » n'est pas true/false (" + def + " utilisé)");
                    return def;
                }
            }
        }

        double number(String path, double def, double min, double max) {
            Object v = raw(path);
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
                    warn.accept(path + " : nombre invalide « " + v + " » (" + fmt(def) + " utilisé)");
                    return def;
                }
            }
            if (!Double.isFinite(d)) {
                warn.accept(path + " : nombre invalide (" + fmt(def) + " utilisé)");
                return def;
            }
            if (d < min || d > max) {
                double c = Math.max(min, Math.min(max, d));
                warn.accept(path + " : " + fmt(d) + " hors limites [" + fmt(min) + " ; " + fmt(max) + "] → " + fmt(c));
                return c;
            }
            return d;
        }

        int integer(String path, int def, int min, int max) {
            return (int) Math.round(number(path, def, min, max));
        }

        String string(String path, String def) {
            Object v = raw(path);
            return v == null ? def : v.toString();
        }

    }

    /** 3.0 → "3", 0.35 → "0.35" (messages lisibles). */
    static String fmt(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
    }
}
