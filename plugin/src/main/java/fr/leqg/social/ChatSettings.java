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
                    + " écouter les conversations. <white>Rien n’est enregistré.</white> <guide>",
            "<gray>💬 Ici, le chat est <white>de proximité</white> : seuls les joueurs à moins de <white><rayon> blocs</white>"
                    + " te lisent. Commence par <white><prefixe></white> (ou <white>/g</white>) pour parler à tout le monde.");

    /**
     * Lit les réglages. {@code warn} reçoit un message (français) pour chaque valeur invalide corrigée.
     */
    public static ChatSettings from(ConfigurationSection c, Consumer<String> warn) {
        double radius = DEFAULT_RADIUS;
        Object r = c.get("proximite.rayon");
        if (r instanceof Number n && n.doubleValue() > 0 && n.doubleValue() <= 10_000) {
            radius = n.doubleValue();
        } else if (r != null) {
            warn.accept("chat.yml : proximite.rayon invalide (" + r + "), " + (int) DEFAULT_RADIUS + " utilisé");
        }
        int hint = Math.max(0, integer(c, "proximite.rappel-personne-secondes", 20));
        String prefix = text(c, "global.prefixe", "!").strip();
        if (prefix.startsWith("/")) {
            warn.accept("chat.yml : global.prefixe ne peut pas commencer par « / » (réservé aux commandes) : préfixe désactivé");
            prefix = "";
        }
        Proximity proximity = new Proximity(bool(c, "proximite.active", true), radius, hint, prefix);

        Formats formats = new Formats(
                str(c, "format.proche", DEF_PROCHE),
                str(c, "format.global", DEF_GLOBAL),
                str(c, "format.ecoute", DEF_ECOUTE),
                str(c, "format.console-proche", DEF_CONSOLE_PROCHE),
                str(c, "format.console-global", DEF_CONSOLE_GLOBAL));

        Messages messages = new Messages(
                text(c, "messages.personne", DEF_NOBODY), // vide autorisé : pas de rappel
                str(c, "messages.muet", DEF_MUTED),
                text(c, "messages.raison", DEF_REASON),
                str(c, "messages.mute-recu", DEF_MUTE_RECEIVED),
                str(c, "messages.mute-fin", DEF_MUTE_ENDED));

        int period = integer(c, "ecoute.indicateur.periode-ticks", DEFAULT_INDICATOR_TICKS);
        if (period < 5 || period > 200) {
            warn.accept("chat.yml : ecoute.indicateur.periode-ticks doit être entre 5 et 200 (" + period + "), "
                    + DEFAULT_INDICATOR_TICKS + " utilisé");
            period = DEFAULT_INDICATOR_TICKS;
        }
        Spy spy = new Spy(
                bool(c, "ecoute.garder-a-la-reconnexion", false),
                bool(c, "ecoute.indicateur.actif", true),
                period,
                str(c, "ecoute.indicateur.tout", DEF_IND_ALL),
                str(c, "ecoute.indicateur.cible", DEF_IND_TARGET),
                str(c, "ecoute.indicateur.vocal", DEF_IND_VOICE),
                str(c, "ecoute.prive", DEF_PRIVATE),
                str(c, "ecoute.equipe", DEF_TEAM));

        PrivateCommands commands = new PrivateCommands(
                labels(c, "commandes-privees.avec-cible", List.of("msg", "tell", "w")),
                labels(c, "commandes-privees.sans-cible", List.of("teammsg", "tm")),
                labels(c, "commandes-privees.publiques", List.of("me")));

        String actionRaw = text(c, "filtre.action", "censurer");
        FilterAction action;
        switch (actionRaw.strip().toLowerCase(Locale.ROOT)) {
            case "censurer", "censure", "censor" -> action = FilterAction.CENSURER;
            case "bloquer", "bloque", "block" -> action = FilterAction.BLOQUER;
            default -> {
                warn.accept("chat.yml : filtre.action inconnue (« " + actionRaw + " ») : « censurer » utilisé");
                action = FilterAction.CENSURER;
            }
        }
        String replacement = text(c, "filtre.remplacement", "***");
        if (replacement.isEmpty()) {
            replacement = "***";
        }
        boolean filterOn = bool(c, "filtre.actif", true);
        List<String> words = strings(c, "filtre.mots");
        if (words.isEmpty() && filterOn) {
            warn.accept("chat.yml : filtre.mots est vide : le filtre ne bloquera rien");
        }
        Filter filter = new Filter(
                filterOn,
                action,
                replacement,
                bool(c, "filtre.alerter-moderateurs", true),
                bool(c, "filtre.messages-prives", true),
                str(c, "filtre.alerte", DEF_ALERT),
                str(c, "filtre.bloque", DEF_BLOCKED),
                words,
                strings(c, "filtre.mots-autorises"));

        List<String> lines = strings(c, "transparence.lignes");
        if (lines.isEmpty()) {
            warn.accept("chat.yml : transparence.lignes est vide : le message de transparence par défaut est utilisé"
                    + " (il est obligatoire)");
            lines = DEF_TRANSPARENCY;
        }
        Transparency transparency = new Transparency(
                Math.max(0, Math.min(400, integer(c, "transparence.delai-ticks", 40))), lines);

        Join join = new Join(
                bool(c, "connexion.active", true),
                text(c, "connexion.arrivee", ""),
                text(c, "connexion.premiere-arrivee", ""),
                text(c, "connexion.depart", ""));

        return new ChatSettings(proximity, formats, messages, spy, commands, filter, transparency, join);
    }

    // Les lectures passent par c.get(path), qui consulte aussi les valeurs par défaut du chat.yml embarqué
    // (contrairement à getString(path, def) de Bukkit) ; la constante Java n'est qu'un dernier recours.

    private static boolean bool(ConfigurationSection c, String path, boolean def) {
        return c.get(path) instanceof Boolean b ? b : def;
    }

    private static int integer(ConfigurationSection c, String path, int def) {
        return c.get(path) instanceof Number n ? n.intValue() : def;
    }

    /** Texte tel quel (vide autorisé), {@code def} si absent. */
    private static String text(ConfigurationSection c, String path, String def) {
        Object v = c.get(path);
        return v == null || v instanceof ConfigurationSection ? def : v.toString();
    }

    /** Texte non vide (sinon valeur par défaut). */
    private static String str(ConfigurationSection c, String path, String def) {
        String s = text(c, path, def);
        return s.isBlank() ? def : s;
    }

    private static List<String> strings(ConfigurationSection c, String path) {
        List<String> out = new ArrayList<>();
        for (String s : c.getStringList(path)) {
            if (s != null && !s.isBlank()) {
                out.add(s.strip());
            }
        }
        return List.copyOf(out);
    }

    private static Set<String> labels(ConfigurationSection c, String path, List<String> def) {
        List<String> raw = c.isList(path) ? c.getStringList(path) : def;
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
