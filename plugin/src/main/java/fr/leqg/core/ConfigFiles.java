package fr.leqg.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chargement robuste des fichiers YAML du plugin (config.yml et ceux des modules) + leur état pour /leqg diag.
 *
 * <ul>
 *   <li>Fichier absent → recréé depuis le jar (commenté), message dans la console.</li>
 *   <li>Erreur de syntaxe YAML → avertissement en français (fichier, ligne, colonne, cause probable) et le
 *       contenu EMBARQUÉ dans le jar est utilisé à la place (toutes les clés, listes et sections comprises) :
 *       le module tourne normalement avec ses valeurs par défaut jusqu'à la correction + {@code /leqg reload}.</li>
 *   <li>Fichier correct → les clés manquantes prennent la valeur du jar ({@code setDefaults}).</li>
 *   <li>Fichier correct que l'admin n'a jamais modifié, alors que le jar en apporte une nouvelle version →
 *       remplacé par cette version (l'ancien est gardé) ; un fichier modifié n'est jamais touché, mais
 *       {@code /leqg diag config} signale qu'une version plus récente existe ({@link ConfigUpdates}).</li>
 * </ul>
 */
public final class ConfigFiles {

    /** État du dernier chargement d'un fichier. */
    public enum Kind { OK, RECREATED, NOT_UTF8, SYNTAX_ERROR, READ_ERROR }

    public record Status(String file, Kind kind, String detail, String time) {
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final Pattern LINE_COL = Pattern.compile("line (\\d+), column (\\d+)");

    private final JavaPlugin plugin;
    private final Map<String, Status> statuses = Collections.synchronizedMap(new LinkedHashMap<>());
    /** Avertissements de valeurs (types, bornes) du noyau, par fichier. */
    private final Map<String, List<String>> valueWarnings = Collections.synchronizedMap(new LinkedHashMap<>());
    /** Mises à jour des fichiers que l'admin n'a jamais modifiés (suivi des versions du plugin). */
    private final ConfigUpdates updates;
    /** Ce que le suivi a constaté au dernier chargement de chaque fichier (absent : fichier en erreur...). */
    private final Map<String, ConfigUpdates.Result> updateResults = Collections.synchronizedMap(new LinkedHashMap<>());

    /** Le dossier du plugin tel que les messages le nomment (« plugins/LEQG »), comme les docs et {@link ConfigUpdates}. */
    private final String shownFolder;

    public ConfigFiles(JavaPlugin plugin) {
        this.plugin = plugin;
        this.shownFolder = "plugins/" + plugin.getDataFolder().getName();
        this.updates = new ConfigUpdates(plugin.getDataFolder(), plugin.getLogger(), shownFolder);
    }

    /** Ligne de la console quand un fichier absent vient d'être recréé depuis le jar. */
    static String recreatedLine(String fileName, String shownFolder) {
        return fileName + " absent : fichier par défaut (commenté) recréé dans " + shownFolder + "/.";
    }

    /**
     * Charge (et crée si absent) un fichier de configuration, par ex. "survie.yml". Ne lève jamais d'exception :
     * au pire, le contenu embarqué dans le jar (ou une configuration vide s'il n'y en a pas) est renvoyé.
     */
    public YamlConfiguration load(String fileName) {
        Logger log = plugin.getLogger();
        File file = new File(plugin.getDataFolder(), fileName);
        byte[] jarBytes = resourceBytes(fileName);
        YamlConfiguration embedded = parseEmbedded(fileName, jarBytes);
        boolean recreated = false;
        if (!file.exists() && embedded != null) {
            try {
                // en entier ou pas du tout (jamais de fichier à moitié écrit si le disque est plein)
                Files.createDirectories(plugin.getDataFolder().toPath());
                ConfigUpdates.writeAtomically(file, jarBytes);
                recreated = true;
                log.info(recreatedLine(fileName, shownFolder));
            } catch (IOException | RuntimeException e) {
                log.warning(fileName + " absent et impossible à recréer (" + e.getMessage() + ") : valeurs par défaut utilisées.");
            }
        }
        YamlConfiguration cfg = new YamlConfiguration();
        Status status;
        if (!file.exists()) {
            status = new Status(fileName, Kind.READ_ERROR, "fichier absent", now());
            updateResults.remove(fileName);
            if (embedded != null) {
                cfg = copyOf(embedded);
            }
        } else {
            try {
                byte[] bytes = Files.readAllBytes(file.toPath());
                String text = decode(bytes);
                boolean notUtf8 = text == null;
                if (notUtf8) {
                    // enregistré en « ANSI » (Windows-1252) par un éditeur Windows : on le lit quand même, accents compris
                    text = new String(bytes, Charset.forName("windows-1252"));
                    log.warning("⚠ " + fileName + " n'est pas enregistré en UTF-8 (lu en Windows-1252, accents gardés)."
                            + " Ré-enregistre-le en UTF-8 pour éviter les surprises.");
                }
                cfg.loadFromString(text);
                if (cfg.getKeys(false).isEmpty() && embedded != null && !embedded.getKeys(false).isEmpty()) {
                    log.warning("⚠ " + fileName + " est vide (aucune clé) : valeurs par défaut utilisées. Supprime-le pour"
                            + " le recréer, ou remets son contenu, puis /leqg reload.");
                    status = new Status(fileName, Kind.READ_ERROR, "fichier vide", now());
                    cfg = copyOf(embedded);
                } else if (notUtf8) {
                    status = new Status(fileName, Kind.NOT_UTF8, "lu en Windows-1252", now());
                } else {
                    status = new Status(fileName, recreated ? Kind.RECREATED : Kind.OK, recreated ? "recréé depuis le jar" : "", now());
                }
                ConfigUpdates.Result tracked = track(fileName, bytes, embedded != null ? jarBytes : null, recreated, status.kind());
                if (tracked != null && tracked.state() == ConfigUpdates.State.UPDATED) {
                    cfg = parseOr(jarBytes, embedded); // le fichier contient désormais la nouvelle version du plugin
                }
            } catch (InvalidConfigurationException e) {
                String detail = describe(e);
                log.warning("⚠ " + fileName + " : erreur de syntaxe YAML (" + detail + "). Le fichier est IGNORÉ et les valeurs"
                        + " par défaut sont utilisées. Corrige-le puis tape /leqg reload (voir /leqg diag).");
                status = new Status(fileName, Kind.SYNTAX_ERROR, detail, now());
                updateResults.remove(fileName); // jamais remplacé : c'est à l'admin de le corriger
                cfg = embedded != null ? copyOf(embedded) : new YamlConfiguration();
            } catch (IOException | RuntimeException e) {
                String detail = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " : " + e.getMessage());
                log.warning("⚠ " + fileName + " illisible (" + detail + ") : valeurs par défaut utilisées.");
                status = new Status(fileName, Kind.READ_ERROR, detail, now());
                updateResults.remove(fileName);
                cfg = embedded != null ? copyOf(embedded) : new YamlConfiguration();
            }
        }
        if (embedded != null) {
            cfg.setDefaults(embedded);
        }
        statuses.put(fileName, status);
        return cfg;
    }

    /**
     * Lit un fichier POUR INFORMATION (celui d'un autre module), sans rien écrire dans la console ni changer son état
     * dans /leqg diag : le fichier du serveur complété par celui du jar, ou celui du jar seul s'il est absent, vide ou
     * illisible (le module propriétaire signale déjà ses erreurs). Ne lève jamais d'exception.
     */
    public YamlConfiguration peek(String fileName) {
        YamlConfiguration embedded = embedded(fileName);
        File file = new File(plugin.getDataFolder(), fileName);
        if (file.isFile()) {
            try {
                byte[] bytes = Files.readAllBytes(file.toPath());
                String text = decode(bytes);
                YamlConfiguration cfg = new YamlConfiguration();
                cfg.loadFromString(text != null ? text : new String(bytes, Charset.forName("windows-1252")));
                if (!cfg.getKeys(false).isEmpty()) {
                    if (embedded != null) {
                        cfg.setDefaults(embedded);
                    }
                    return cfg;
                }
            } catch (IOException | InvalidConfigurationException | RuntimeException ignored) {
                // erreur de syntaxe : le module propriétaire utilise alors le contenu du jar, nous aussi
            }
        }
        return embedded != null ? embedded : new YamlConfiguration();
    }

    /** Mémorise les avertissements de valeurs d'un fichier (remplace les précédents), affichés par /leqg diag. */
    public void setValueWarnings(String fileName, List<String> warnings) {
        valueWarnings.put(fileName, List.copyOf(warnings));
    }

    public List<Status> statuses() {
        synchronized (statuses) {
            return new ArrayList<>(statuses.values());
        }
    }

    public List<String> valueWarnings(String fileName) {
        return valueWarnings.getOrDefault(fileName, List.of());
    }

    /**
     * Ce que le suivi des mises à jour a constaté au dernier chargement d'un fichier (à jour, mis à jour, modifié par
     * l'admin...), null s'il n'y a pas de suivi pour lui (fichier en erreur, absent du jar...).
     */
    public @Nullable ConfigUpdates.Result update(String fileName) {
        return updateResults.get(fileName);
    }

    /** Problème du fichier de suivi des mises à jour (illisible, abîmé), null si tout va bien. */
    public @Nullable String trackingProblem() {
        return updates.recordProblem();
    }

    /**
     * Suivi des mises à jour d'un fichier lu sans erreur (jamais d'un fichier vide, illisible ou en erreur de
     * syntaxe : c'est à l'admin de le corriger). Ne lève jamais d'exception : au pire, le fichier reste tel quel.
     */
    private ConfigUpdates.@Nullable Result track(String fileName, byte[] current, byte @Nullable [] jar, boolean recreated,
                                                 Kind kind) {
        if (jar == null || !(kind == Kind.OK || kind == Kind.RECREATED || kind == Kind.NOT_UTF8)) {
            updateResults.remove(fileName);
            return null;
        }
        try {
            ConfigUpdates.Result r = recreated ? updates.created(fileName, jar)
                    : updates.check(fileName, current, jar, kind == Kind.OK);
            updateResults.put(fileName, r);
            return r;
        } catch (RuntimeException e) {
            plugin.getLogger().warning("⚠ Suivi des mises à jour de " + fileName + " impossible (" + e
                    + ") : le fichier est gardé tel quel.");
            updateResults.remove(fileName);
            return null;
        }
    }

    /** Le fichier embarqué dans le jar, tel quel (null s'il n'existe pas ou ne peut pas être lu). */
    private byte @Nullable [] resourceBytes(String fileName) {
        // lu en mémoire au démarrage (JarEnMemoire) : le jar a pu être remplacé depuis par une nouvelle version
        byte[] kept = JarEnMemoire.ressource(fileName);
        if (kept != null || JarEnMemoire.charge()) {
            return kept;
        }
        try (InputStream in = plugin.getResource(fileName)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("Fichier embarqué " + fileName + " illisible : " + e.getMessage());
            return null;
        }
    }

    private @Nullable YamlConfiguration parseEmbedded(String fileName, byte @Nullable [] bytes) {
        if (bytes == null) {
            return null;
        }
        try {
            YamlConfiguration y = new YamlConfiguration();
            y.loadFromString(new String(bytes, StandardCharsets.UTF_8));
            return y;
        } catch (InvalidConfigurationException | RuntimeException e) {
            plugin.getLogger().warning("Fichier embarqué " + fileName + " illisible : " + e.getMessage());
            return null;
        }
    }

    private YamlConfiguration embedded(String fileName) {
        return parseEmbedded(fileName, resourceBytes(fileName));
    }

    /** Lit la version du plugin qui vient d'être installée (ou, au pire, sa copie déjà lue). */
    private static YamlConfiguration parseOr(byte[] bytes, YamlConfiguration fallback) {
        try {
            YamlConfiguration y = new YamlConfiguration();
            String text = decode(bytes);
            y.loadFromString(text != null ? text : new String(bytes, StandardCharsets.UTF_8));
            return y;
        } catch (InvalidConfigurationException | RuntimeException e) {
            return copyOf(fallback);
        }
    }

    /** Décode en UTF-8 strict (BOM retiré) ; null si les octets ne sont pas de l'UTF-8 valide. */
    static String decode(byte[] bytes) {
        int start = bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF ? 3 : 0;
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, start, bytes.length - start)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    private static YamlConfiguration copyOf(YamlConfiguration source) {
        YamlConfiguration y = new YamlConfiguration();
        try {
            y.loadFromString(source.saveToString());
        } catch (InvalidConfigurationException e) {
            // impossible : le texte vient d'être produit par la même bibliothèque
        }
        return y;
    }

    private static String now() {
        return LocalTime.now().format(TIME);
    }

    /**
     * Décrit une erreur YAML en français : « ligne 12, colonne 5 : tabulation interdite (utiliser des espaces) ».
     * Garde la cause d'origine (anglais) en dernier recours.
     */
    public static String describe(Throwable e) {
        String msg = e.getMessage() == null ? "" : e.getMessage();
        if (e.getCause() != null && e.getCause().getMessage() != null && !msg.contains("line ")) {
            msg = e.getCause().getMessage();
        }
        String where = "";
        Matcher m = LINE_COL.matcher(msg);
        String lastLine = null;
        String lastCol = null;
        while (m.find()) { // la DERNIÈRE position citée est celle de l'erreur
            lastLine = m.group(1);
            lastCol = m.group(2);
        }
        if (lastLine != null) {
            where = "ligne " + lastLine + ", colonne " + lastCol;
        }
        String cause = explain(msg);
        if (where.isEmpty()) {
            return cause;
        }
        return where + " : " + cause;
    }

    static String explain(String raw) {
        String m = raw.toLowerCase(Locale.ROOT);
        if (m.contains("(tab)") || m.contains("found character '\t'")) {
            return "tabulation interdite (utiliser des espaces pour indenter)";
        }
        if (m.contains("mapping values are not allowed")) {
            return "« : » inattendu (texte à mettre entre guillemets, ou indentation incorrecte)";
        }
        if (m.contains("could not find expected ':'")) {
            return "« : » manquant après une clé (ou guillemet mal fermé)";
        }
        if (m.contains("did not find expected key") || m.contains("expected <block end>")) {
            return "indentation incorrecte (aligner les clés avec des espaces)";
        }
        if (m.contains("found unexpected end of stream") || m.contains("while scanning a quoted scalar")) {
            return "guillemet ouvert mais jamais fermé";
        }
        if (m.contains("while parsing a flow") || m.contains("flow sequence") || m.contains("flow mapping")) {
            return "crochet [ ou accolade { ouvert mais jamais fermé (texte à mettre entre guillemets ?)";
        }
        if (m.contains("found duplicate key")) {
            return "clé présente deux fois";
        }
        if (m.contains("unknown escape character") || m.contains("found unknown escape")) {
            return "caractère « \\ » invalide entre guillemets doubles (utiliser des guillemets simples)";
        }
        if (m.contains("not a valid yaml") || m.contains("top level is not a map")) {
            return "le fichier doit commencer par des clés « nom: valeur »";
        }
        String first = raw.strip().split("\\R", 2)[0];
        return first.isEmpty() ? "YAML invalide" : "YAML invalide (" + first + ")";
    }

    // ════════════════════════════════════════════════════════════
    //  Vérification des valeurs de config.yml (logique pure, testée)
    // ════════════════════════════════════════════════════════════

    /**
     * Vérifie les types et bornes des clés du noyau dans config.yml. Chaque problème est signalé à {@code warn}
     * (en français, avec le nom de la clé) ; les lecteurs utilisent de toute façon des valeurs bornées.
     */
    public static List<String> validateCore(ConfigurationSection cfg, Consumer<String> warn) {
        List<String> out = new ArrayList<>();
        Consumer<String> add = s -> {
            out.add(s);
            warn.accept(s);
        };
        checkString(cfg, "prefix", add);
        checkInt(cfg, "sauvegarde-auto-secondes", 10, 3600, add);
        // (la section « couts » d'un config.yml de « La Brume » modifié par l'admin est simplement ignorée)
        checkString(cfg, "lien-guide", add);
        checkString(cfg, "discord", add);
        // l'au revoir de l'arrêt (LeqgPlugin.stopMessage) : un texte vide ou d'un autre type donne celui par défaut
        checkString(cfg, "message-arret", add);
        if (cfg.isSet("message-arret") && cfg.get("message-arret") instanceof String s && s.isBlank()) {
            add.accept("config.yml : « message-arret » est vide — l'au revoir par défaut est utilisé à l'arrêt du serveur");
        }
        ResourcePackSettings.load(cfg, add); // pack de ressources (talkie-walkie en 3D) : adresse, empreinte...
        validateRestart(cfg, add);
        if (cfg.isSet("maj") && !cfg.isConfigurationSection("maj")) {
            add.accept("config.yml : « maj » doit être une section (auto, url, verifier-toutes-les-heures, redemarrer,"
                    + " heure-nuit) — valeurs par défaut utilisées");
        } else {
            fr.leqg.core.maj.ReglagesMaj.lire(cfg.getConfigurationSection("maj"), add);
        }
        return out;
    }

    /** La section « redemarrage » (redémarrage programmé, {@link fr.leqg.core.admin.RestartCountdown}). */
    private static void validateRestart(ConfigurationSection cfg, Consumer<String> warn) {
        if (!cfg.isSet("redemarrage")) {
            return;
        }
        ConfigurationSection r = cfg.getConfigurationSection("redemarrage");
        if (r == null) {
            warn.accept("config.yml : « redemarrage » doit être une section (fin, annonces, son, textes) — valeurs par"
                    + " défaut utilisées");
            return;
        }
        if (r.isSet("fin")) {
            Object v = r.get("fin");
            String t = v instanceof String s ? s.strip().toLowerCase(java.util.Locale.ROOT).replace("é", "e") : "";
            if (!t.equals("arret") && !t.equals("redemarrage") && !t.equals("redemarrer") && !t.equals("relance")) {
                warn.accept("config.yml : « redemarrage.fin » = « " + v + " » : choisis « arret » ou « redemarrage » —"
                        + " « arret » utilisé");
            }
        }
        if (r.isSet("annonces")) {
            if (!r.isList("annonces")) {
                warn.accept("config.yml : « redemarrage.annonces » doit être une liste, par exemple [10m, 5m, 1m, 10s] —"
                        + " annonces par défaut utilisées");
            } else {
                fr.leqg.core.admin.RestartTime.parseSteps(r.getList("annonces"), warn);
            }
        }
        if (r.isSet("son") && !(r.get("son") instanceof Boolean)) {
            warn.accept("config.yml : « redemarrage.son » doit être true ou false — true utilisé");
        }
        ConfigurationSection textes = r.getConfigurationSection("textes");
        if (textes != null) {
            for (String key : textes.getKeys(false)) {
                if (!(textes.get(key) instanceof String)) {
                    warn.accept("config.yml : « redemarrage.textes." + key + " » doit être un texte (entre guillemets) —"
                            + " texte par défaut utilisé");
                }
            }
        }
    }

    private static void checkString(ConfigurationSection cfg, String key, Consumer<String> warn) {
        if (cfg.isSet(key) && !(cfg.get(key) instanceof String)) {
            warn.accept("config.yml : « " + key + " » doit être un texte (entre guillemets) — valeur par défaut utilisée");
        }
    }

    private static void checkInt(ConfigurationSection cfg, String key, int min, int max, Consumer<String> warn) {
        if (!cfg.isSet(key)) {
            return;
        }
        Object v = cfg.get(key);
        if (!(v instanceof Integer || v instanceof Long)) {
            warn.accept("config.yml : « " + key + " » doit être un nombre entier (« " + v + " » lu) — valeur par défaut utilisée");
        } else if (((Number) v).longValue() < min || ((Number) v).longValue() > max) {
            warn.accept("config.yml : « " + key + " » = " + v + " hors limites (" + min + " à " + max + ") — valeur ramenée dans les limites");
        }
    }

    /** Entier borné lu dans la config (valeur par défaut si absent ou mauvais type). */
    public static long boundedLong(ConfigurationSection cfg, String key, long def, long min, long max) {
        Object v = cfg.get(key);
        long n = v instanceof Number num ? num.longValue() : def;
        return Math.max(min, Math.min(max, n));
    }

    /**
     * Période de la sauvegarde automatique de data.yml (config.yml, « sauvegarde-auto-secondes ») : 60 s par défaut,
     * ramenée entre 10 et 3600 s ({@link #validateCore} prévient si la valeur est hors limites).
     */
    public static long autosaveSeconds(ConfigurationSection cfg) {
        return boundedLong(cfg, "sauvegarde-auto-secondes", 60, 10, 3600);
    }
}
