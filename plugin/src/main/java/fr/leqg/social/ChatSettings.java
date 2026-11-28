package fr.leqg.social;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Réglages du module chat, lus depuis chat.yml. IMMUABLE (publiés via un champ volatile, lus par le chat
 * asynchrone). Une valeur absente ou invalide est remplacée par une valeur par défaut sensée (+ avertissement).
 */
public record ChatSettings(Proximity proximity, Formats formats, Messages messages, Spy spy,
                           PrivateCommands commands, Filter filter, Transparency transparency, Join join) {

    public enum FilterAction { CENSURER, BLOQUER }

    /** Chat de proximité. {@code globalPrefix} vide = pas de préfixe global. */
    public record Proximity(boolean enabled, double radius, int nobodyHintSeconds, String globalPrefix) {
    }

    public record Formats(String proche, String global, String ecoute, String consoleProche, String consoleGlobal) {
    }

    public record Messages(String nobody, String muted, String reason, String muteReceived, String muteEnded) {
    }

    public record Spy(boolean keepOnReconnect, boolean indicator, int indicatorTicks, String indicatorAll,
                      String indicatorTarget, String indicatorVoice, String privateCopy, String teamCopy) {
    }

    public record PrivateCommands(Set<String> direct, Set<String> team, Set<String> pub) {
    }

    public record Filter(boolean enabled, FilterAction action, String replacement, boolean alertModerators,
                         boolean privateMessages, String alert, String blocked, List<String> words,
                         List<String> allowed) {
    }

    public record Transparency(int delayTicks, List<String> lines) {
    }

    public record Join(boolean enabled, String join, String firstJoin, String quit) {
    }

    // ── Valeurs par défaut (utilisées si chat.yml est absent/abîmé) ──

    public static final double DEFAULT_RADIUS = 48;
    /** Rafraîchissement par défaut de l'indicateur d'écoute quand rien ne change (ticks). */
    public static final int DEFAULT_INDICATOR_TICKS = 40;
    static final String DEF_PROCHE = "<gray>[Proche]</gray> <white><joueur></white><dark_gray> »</dark_gray> <white><message>";
    static final String DEF_GLOBAL = "<gold>[Global]</gold> <white><joueur></white><dark_gray> »</dark_gray> <white><message>";
    static final String DEF_ECOUTE = "<dark_aqua>👂 [Écoute]</dark_aqua> <dark_gray>(<distance>)</dark_gray> <gray><joueur> »</gray> <gray><message>";
    static final String DEF_CONSOLE_PROCHE = "[Proche → <auditeurs>] <joueur> » <message>";
    static final String DEF_CONSOLE_GLOBAL = "[Global] <joueur> » <message>";
    static final String DEF_NOBODY = "<gray><italic>Personne ne t’entend… (commence par <white>!</white> pour parler à tout le monde)";
    static final String DEF_MUTED = "<red>🔇 Tu es muet (chat et vocal)</red> <gray>— <white><duree></white>.<raison>";
    static final String DEF_REASON = " <gray>Raison : <white><texte></white>.";
    static final String DEF_MUTE_RECEIVED = "<red>🔇 <par> t’a rendu muet (chat et vocal) <duree>.</red><raison>";
    static final String DEF_MUTE_ENDED = "<green>🔊 Tu peux de nouveau parler (chat et vocal).";
    static final String DEF_IND_ALL = "<aqua>🎧 Écoute : tout le serveur</aqua>";
    static final String DEF_IND_TARGET = "<aqua>🎧 Écoute : <white><cible></white></aqua>";
    static final String DEF_IND_VOICE = " <dark_gray>|</dark_gray> <yellow>🎙 <noms></yellow>";
    static final String DEF_PRIVATE = "<dark_aqua>👂 [Privé]</dark_aqua> <gray><de> → <a> »</gray> <gray><message>";
    static final String DEF_TEAM = "<dark_aqua>👂 [Équipe]</dark_aqua> <gray><de> »</gray> <gray><message>";
    static final String DEF_ALERT = "<red>⚠ Filtre</red> <dark_gray>»</dark_gray> <white><joueur></white> <gray>: « <original> »</gray> <dark_gray>(<mots>)</dark_gray>";
    static final String DEF_BLOCKED = "<red>Ton message n’est pas parti : il contient un mot interdit.</red> <gray>On reste cool entre Éveillés 😉";
    /** Transparence : texte imposé si chat.yml n'en fournit pas (le message est obligatoire). */
    static final List<String> DEF_TRANSPARENCY = List.of(
            "<gray>🎙 <white>Vocal de proximité actif</white> (mod Simple Voice Chat). Pour la modération, le staff peut"
                    + " écouter le vocal et lire le chat. <white>Rien n’est enregistré</white> de ce qui se dit au micro ;"
                    + " le chat écrit reste dans le journal du serveur. <guide>",
            "<gray>💬 Ici, le chat est <white>de proximité</white> : seuls les joueurs à moins de <white><rayon> blocs</white>"
                    + " te lisent. Commence par <white><prefixe></white> (ou <white>/g</white>) pour parler à tout le monde.");

    /**
     * Lit les réglages. {@code warn} reçoit un message (français) pour chaque valeur invalide corrigée.
     */
    public static ChatSettings from(ConfigurationSection c, Consumer<String> warn) {
        Reader in = new Reader(c, warn);
        double radius = in.numberOrDefault("proximite.rayon", DEFAULT_RADIUS, Double.MIN_VALUE, 10_000);
        int hint = in.integer("proximite.rappel-personne-secondes", 20, 0, 3600);
        String prefix = in.text("global.prefixe", "!").strip();
        if (prefix.startsWith("/")) {
            warn.accept("chat.yml : global.prefixe ne peut pas commencer par « / » (réservé aux commandes) : préfixe désactivé");
            prefix = "";
        }
        Proximity proximity = new Proximity(in.bool("proximite.active", true), radius, hint, prefix);

        Formats formats = new Formats(
                in.str("format.proche", DEF_PROCHE),
                in.str("format.global", DEF_GLOBAL),
                in.str("format.ecoute", DEF_ECOUTE),
                in.str("format.console-proche", DEF_CONSOLE_PROCHE),
                in.str("format.console-global", DEF_CONSOLE_GLOBAL));

        Messages messages = new Messages(
                in.text("messages.personne", DEF_NOBODY), // vide autorisé : pas de rappel
                in.str("messages.muet", DEF_MUTED),
                in.text("messages.raison", DEF_REASON),
                in.str("messages.mute-recu", DEF_MUTE_RECEIVED),
                in.str("messages.mute-fin", DEF_MUTE_ENDED));

        int period = (int) Math.round(in.numberOrDefault("ecoute.indicateur.periode-ticks", DEFAULT_INDICATOR_TICKS, 5, 200));
        Spy spy = new Spy(
                in.bool("ecoute.garder-a-la-reconnexion", false),
                in.bool("ecoute.indicateur.actif", true),
                period,
                in.str("ecoute.indicateur.tout", DEF_IND_ALL),
                in.str("ecoute.indicateur.cible", DEF_IND_TARGET),
                in.str("ecoute.indicateur.vocal", DEF_IND_VOICE),
                in.str("ecoute.prive", DEF_PRIVATE),
                in.str("ecoute.equipe", DEF_TEAM));

        PrivateCommands commands = new PrivateCommands(
                in.labels("commandes-privees.avec-cible", List.of("msg", "tell", "w")),
                in.labels("commandes-privees.sans-cible", List.of("teammsg", "tm")),
                in.labels("commandes-privees.publiques", List.of("me")));

        String actionRaw = in.text("filtre.action", "censurer");
        FilterAction action;
        switch (actionRaw.strip().toLowerCase(Locale.ROOT)) {
            case "censurer", "censure", "censor" -> action = FilterAction.CENSURER;
            case "bloquer", "bloque", "block" -> action = FilterAction.BLOQUER;
            default -> {
                warn.accept("chat.yml : filtre.action inconnue (« " + actionRaw + " ») : « censurer » utilisé");
                action = FilterAction.CENSURER;
            }
        }
        String replacement = in.text("filtre.remplacement", "***");
        if (replacement.isEmpty()) {
            replacement = "***";
        }
        boolean filterOn = in.bool("filtre.actif", true);
        List<String> words = in.strings("filtre.mots");
        if (words.isEmpty() && filterOn) {
            warn.accept("chat.yml : filtre.mots est vide : le filtre ne bloquera rien");
        }
        Filter filter = new Filter(
                filterOn,
                action,
                replacement,
                in.bool("filtre.alerter-moderateurs", true),
                in.bool("filtre.messages-prives", true),
                in.str("filtre.alerte", DEF_ALERT),
                in.str("filtre.bloque", DEF_BLOCKED),
                words,
                in.strings("filtre.mots-autorises"));

        List<String> lines = in.strings("transparence.lignes");
        if (lines.isEmpty()) {
            warn.accept("chat.yml : transparence.lignes est vide : le message de transparence par défaut est utilisé"
                    + " (il est obligatoire)");
            lines = DEF_TRANSPARENCY;
        }
        Transparency transparency = new Transparency(in.integer("transparence.delai-ticks", 40, 0, 400), lines);

        Join join = new Join(
                in.bool("connexion.active", true),
                in.text("connexion.arrivee", ""),
                in.text("connexion.premiere-arrivee", ""),
                in.text("connexion.depart", ""));

        return new ChatSettings(proximity, formats, messages, spy, commands, filter, transparency, join);
    }

    // Les lectures passent par c.get(path), qui consulte aussi les valeurs par défaut du chat.yml embarqué
    // (contrairement à getString(path, def) de Bukkit) ; la constante Java n'est qu'un dernier recours.
    // Une valeur PRÉSENTE mais du mauvais type ou hors limites → avertissement (fichier + clé) et valeur sûre.

    /** Lecture tolérante de chat.yml : chaque valeur corrigée est signalée en français (fichier + clé). */
    record Reader(ConfigurationSection c, Consumer<String> warn) {

        private void problem(String path, String what) {
            warn.accept("chat.yml : " + path + " " + what);
        }

        boolean bool(String path, boolean def) {
            Object v = c.get(path);
            if (v == null || v instanceof Boolean) {
                return v == null ? def : (Boolean) v;
            }
            switch (v.toString().strip().toLowerCase(Locale.ROOT)) {
                case "true", "oui", "vrai", "on", "yes" -> {
                    return true;
                }
                case "false", "non", "faux", "off", "no" -> {
                    return false;
                }
                default -> {
                    problem(path, "doit valoir true ou false (« " + v + " ») : " + def + " utilisé");
                    return def;
                }
            }
        }

        /** Nombre dans [min ; max] : absent → {@code def} ; illisible → {@code def} ; hors limites → ramené dans les bornes. */
        double number(String path, double def, double min, double max) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            double d;
            if (v instanceof Number n) {
                d = n.doubleValue();
            } else {
                try {
                    d = Double.parseDouble(v.toString().strip().replace(',', '.'));
                } catch (NumberFormatException e) {
                    problem(path, "n'est pas un nombre (« " + v + " ») : " + fmt(def) + " utilisé");
                    return def;
                }
            }
            if (!Double.isFinite(d)) {
                problem(path, "n'est pas un nombre (« " + v + " ») : " + fmt(def) + " utilisé");
                return def;
            }
            if (d < min || d > max) {
                double fixed = Math.max(min, Math.min(max, d));
                problem(path, "doit être entre " + fmt(min) + " et " + fmt(max) + " (" + fmt(d) + ") : " + fmt(fixed) + " utilisé");
                return fixed;
            }
            return d;
        }

        int integer(String path, int def, int min, int max) {
            return (int) Math.round(number(path, def, min, max));
        }

        /** Comme {@link #number}, mais une valeur hors limites est remplacée par {@code def} (pas ramenée aux bornes). */
        double numberOrDefault(String path, double def, double min, double max) {
            double d = number(path, def, -Double.MAX_VALUE, Double.MAX_VALUE);
            if (d < min || d > max) {
                problem(path, "doit être entre " + fmt(Math.max(min, 1)) + " et " + fmt(max) + " (" + fmt(d) + ") : "
                        + fmt(def) + " utilisé");
                return def;
            }
            return d;
        }

        /** Texte tel quel (vide autorisé), {@code def} si absent ou si ce n'est pas un texte. */
        String text(String path, String def) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            if (v instanceof ConfigurationSection || v instanceof java.util.Collection<?> || v instanceof java.util.Map<?, ?>) {
                problem(path, "doit être un texte (entre guillemets), pas une liste ni une section : valeur par défaut utilisée");
                return def;
            }
            return v.toString();
        }

        /** Texte non vide (sinon valeur par défaut). */
        String str(String path, String def) {
            String s = text(path, def);
            return s.isBlank() ? def : s;
        }

        /** Liste de textes (vide si absente) ; une valeur qui n'est pas une liste est signalée et ignorée. */
        List<String> strings(String path) {
            Object v = c.get(path);
            if (v != null && !(v instanceof List<?>)) {
                problem(path, "doit être une liste (lignes commençant par « - ») : ignoré");
                return List.of();
            }
            List<String> out = new ArrayList<>();
            for (String s : c.getStringList(path)) {
                if (s != null && !s.isBlank()) {
                    out.add(s.strip());
                }
            }
            return List.copyOf(out);
        }

        Set<String> labels(String path, List<String> def) {
            Object v = c.get(path);
            List<String> raw = def;
            if (v instanceof List<?>) {
                raw = c.getStringList(path);
            } else if (v != null) {
                problem(path, "doit être une liste de commandes (lignes commençant par « - ») : " + def + " utilisé");
            }
            Set<String> out = new LinkedHashSet<>();
            for (String s : raw) {
                if (s == null) {
                    continue;
                }
                String l = s.strip().toLowerCase(Locale.ROOT);
                if (l.startsWith("/")) {
                    l = l.substring(1);
                }
                if (!l.isEmpty()) {
                    out.add(l);
                }
            }
            return Set.copyOf(out);
        }
    }

    /** 48.0 → "48", 2.5 → "2.5" (avertissements lisibles). */
    static String fmt(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
    }
}
