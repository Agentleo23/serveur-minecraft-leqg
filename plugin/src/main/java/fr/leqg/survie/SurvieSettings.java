package fr.leqg.survie;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Réglages du module survie (survie.yml), lus de façon tolérante : une valeur absente prend celle du survie.yml du
 * plugin (valeurs par défaut de {@link org.bukkit.configuration.file.YamlConfiguration#setDefaults}), puis celle du
 * code ; une valeur du mauvais type ou hors limites donne un avertissement en français (fichier + clé) et une valeur
 * sûre (logique pure, testée).
 *
 * @param worlds    noms des mondes de survie ; vide = automatique (le monde principal, son Nether et son End)
 * @param sleepPercentage pourcentage de dormeurs (gamerule players_sleeping_percentage), -1 = ne pas y toucher
 */
public record SurvieSettings(List<String> worlds, Sidebar sidebar, TabList tabList, Welcome welcome, int sleepPercentage) {

    /** Lignes au plus dans le tableau latéral (limite de Minecraft). */
    static final int MAX_LINES = 15;
    static final int DEFAULT_PERIOD = 5;
    static final int DEFAULT_SLEEP = 100;
    static final int DEFAULT_WELCOME_DELAY = 70;

    static final String DEF_TITLE = "<gradient:#8ec5fc:#e0c3fc><bold>LEQG</bold></gradient> <white>Survie";
    static final List<String> DEF_LINES = List.of(
            "",
            "<#8ec5fc>X</#8ec5fc> <white><x></white>  <#8ec5fc>Y</#8ec5fc> <white><y></white>  <#8ec5fc>Z</#8ec5fc>"
                    + " <white><z></white>",
            "<#8ec5fc>Direction :</#8ec5fc> <white><direction></white> <gray>(<dir>)</gray>",
            "<#8ec5fc>Biome :</#8ec5fc> <white><biome></white>",
            "",
            "<yellow>☀</yellow> <white>Jour <jour></white>",
            "<green>●</green> <white><joueurs> en ligne</white>",
            "",
            "<gray>/hud pour masquer");
    static final List<String> DEF_HEADER = List.of(
            "",
            "<gradient:#8ec5fc:#e0c3fc><bold>LEQG</bold></gradient> <gray>— le QG des potes</gray>",
            "");
    static final List<String> DEF_FOOTER = List.of(
            "",
            "<gray><joueurs> en ligne</gray> <dark_gray>·</dark_gray> <gray>survie entre potes</gray>",
            "<gray>/hud : tableau à droite · <prefixe> devant un message : tout le monde te lit</gray>",
            "");
    static final List<String> DEF_FIRST = List.of(
            "<gold>Bienvenue au QG, <white><joueur></white> !</gold> <gray>Ici, c’est une survie entre potes : explore,"
                    + " construis et entraidez-vous.",
            "<gray>💬 Pour parler : le chat est de proximité (les joueurs à moins de <white><rayon> blocs</white> te lisent) ;"
                    + " commence par <white><prefixe></white> pour que tout le monde te lise. Le <white>talkie-walkie</white>"
                    + " (un bâton au-dessus d’une planche, <white>/radio</white>) porte ta voix au loin ; accepte le pack"
                    + " LEQG pour le voir en 3D.",
            "<gray>Le tableau à droite (coordonnées, direction, biome) se masque avec <white>/hud</white>. Bonne aventure !");
    static final List<String> DEF_RETURN = List.of(
            "<gold>Bon retour au QG, <white><joueur></white> !</gold> <dark_gray>(/hud : tableau à droite)");

    /** Tableau latéral (à droite de l'écran). */
    public record Sidebar(boolean enabled, int periodTicks, String title, List<String> lines) {
    }

    /** En-tête et pied de la liste des joueurs (touche Tab). */
    public record TabList(boolean enabled, List<String> header, List<String> footer) {
    }

    /** Accueil à la connexion. */
    public record Welcome(boolean enabled, int delayTicks, List<String> firstTime, List<String> back) {
    }

    /** Réglages par défaut (survie.yml absent ou illisible). */
    static SurvieSettings defaults() {
        return new SurvieSettings(List.of(), new Sidebar(true, DEFAULT_PERIOD, DEF_TITLE, DEF_LINES),
                new TabList(true, DEF_HEADER, DEF_FOOTER),
                new Welcome(true, DEFAULT_WELCOME_DELAY, DEF_FIRST, DEF_RETURN), DEFAULT_SLEEP);
    }

    /** true si les mondes de survie sont choisis automatiquement (liste « mondes » vide). */
    public boolean automaticWorlds() {
        return worlds.isEmpty();
    }

    /** Lit survie.yml ; chaque valeur corrigée est signalée à {@code warn}. */
    static SurvieSettings from(ConfigurationSection c, Consumer<String> warn) {
        Reader in = new Reader(c, warn);
        List<String> worlds = new ArrayList<>();
        for (String w : in.strings("mondes", List.of())) {
            String name = w.strip();
            if (name.isEmpty()) {
                continue;
            }
            if (worlds.stream().anyMatch(x -> x.equalsIgnoreCase(name))) {
                warn.accept("survie.yml : mondes : « " + name + " » est en double (ignoré)");
                continue;
            }
            worlds.add(name);
        }
        List<String> lines = in.strings("tableau.lignes", DEF_LINES);
        if (lines.size() > MAX_LINES) {
            warn.accept("survie.yml : tableau.lignes : " + lines.size() + " lignes, Minecraft n'en affiche que " + MAX_LINES
                    + " (les suivantes sont ignorées)");
            lines = lines.subList(0, MAX_LINES);
        }
        Sidebar sidebar = new Sidebar(in.bool("tableau.actif", true),
                in.integer("tableau.periode-ticks", DEFAULT_PERIOD, 5, 100),
                in.str("tableau.titre", DEF_TITLE), List.copyOf(lines));
        TabList tab = new TabList(in.bool("liste-des-joueurs.actif", true),
                in.strings("liste-des-joueurs.entete", DEF_HEADER), in.strings("liste-des-joueurs.pied", DEF_FOOTER));
        Welcome welcome = new Welcome(in.bool("accueil.actif", true),
                in.integer("accueil.delai-ticks", DEFAULT_WELCOME_DELAY, 0, 1200),
                in.strings("accueil.premiere-venue", DEF_FIRST), in.strings("accueil.retour", DEF_RETURN));
        int sleep = in.integer("sommeil.pourcentage", DEFAULT_SLEEP, -1, 100);
        return new SurvieSettings(Collections.unmodifiableList(worlds), sidebar, tab, welcome, sleep);
    }

    /** Lecture tolérante (comme celle de chat.yml) : la valeur lue, ou une valeur sûre avec un avertissement. */
    record Reader(ConfigurationSection c, Consumer<String> warn) {

        private void problem(String path, String what) {
            warn.accept("survie.yml : " + path + " " + what);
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

        /** Nombre entier dans [min ; max] : absent → {@code def} ; illisible → {@code def} ; hors limites → ramené. */
        int integer(String path, int def, int min, int max) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            long n;
            if (v instanceof Integer || v instanceof Long || v instanceof Short) {
                n = ((Number) v).longValue();
            } else {
                try {
                    n = Long.parseLong(v.toString().strip());
                } catch (NumberFormatException e) {
                    problem(path, "doit être un nombre entier (« " + v + " ») : " + def + " utilisé");
                    return def;
                }
            }
            if (n < min || n > max) {
                long kept = Math.max(min, Math.min(max, n));
                problem(path, "= " + n + " hors limites (" + min + " à " + max + ") : " + kept + " utilisé");
                return (int) kept;
            }
            return (int) n;
        }

        /** Texte : absent → {@code def} ; une liste ou une section → {@code def} avec un avertissement. */
        String str(String path, String def) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            if (v instanceof String s) {
                return s;
            }
            if (v instanceof Number || v instanceof Boolean) {
                return v.toString();
            }
            problem(path, "doit être un texte (entre guillemets) : valeur par défaut utilisée");
            return def;
        }

        /**
         * Liste de textes : absente → {@code def} ; un texte seul compte pour une liste d'une ligne (avec un
         * avertissement) ; un élément qui n'est pas un texte est ignoré.
         */
        List<String> strings(String path, List<String> def) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            if (v instanceof String s) {
                problem(path, ": une liste est attendue (lignes commençant par « - ») : ce texte est gardé comme une"
                        + " seule ligne");
                return List.of(s);
            }
            if (!(v instanceof List<?> list)) {
                problem(path, ": une liste est attendue (lignes commençant par « - ») : valeur par défaut utilisée");
                return def;
            }
            List<String> out = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof String s) {
                    out.add(s);
                } else if (o instanceof Number || o instanceof Boolean) {
                    out.add(o.toString());
                } else if (o == null) {
                    out.add("");
                } else {
                    problem(path, ": élément ignoré (pas un texte) : « " + o + " »");
                }
            }
            return List.copyOf(out);
        }
    }
}
