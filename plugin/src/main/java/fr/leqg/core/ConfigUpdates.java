package fr.leqg.core;

import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mise à jour automatique des fichiers de configuration (plugins/LEQG/*.yml) que l'admin n'a jamais modifiés.
 *
 * <p>Le fichier de suivi {@value #RECORD_FILE} garde, pour chaque fichier, l'empreinte SHA-256 de la version
 * du plugin dont il est issu : notée quand le plugin crée le fichier, ou quand il le trouve identique à sa propre
 * version. À chaque chargement ({@link ConfigFiles#load} : démarrage et {@code /leqg reload}) :</p>
 * <ul>
 *   <li>identique à la version du plugin → à jour ;</li>
 *   <li>identique à sa version notée, alors que le plugin en apporte une autre → jamais modifié : copie gardée dans
 *       {@value #OLD_DIR}/, remplacé par la nouvelle version, une ligne dans la console ;</li>
 *   <li>différent des deux → modifié par l'admin : JAMAIS touché. La version du plugin est posée à côté, dans
 *       {@value #MODEL_DIR}/, pour comparer, et {@code /leqg diag config} avertit si le plugin en apporte une plus
 *       récente que celle dont le fichier est parti ;</li>
 *   <li>sans suivi (fichier créé avant ce mécanisme) : identique à la version d'un pack déjà publié
 *       ({@link PublishedConfigs}) → jamais modifié, mis à jour comme plus haut ; sinon, avertissement plus doux.</li>
 * </ul>
 *
 * <p>Ne touche jamais à data.yml ni à un fichier d'état : seulement aux fichiers « *.yml » du jar que
 * {@link ConfigFiles} lui confie après une lecture sans erreur. Aucune commande du plugin n'écrit dans ces fichiers :
 * une différence vient toujours de l'admin. Ne lève jamais d'exception : en cas d'erreur (suivi illisible, écriture
 * impossible…), rien n'est remplacé et un avertissement l'explique.</p>
 */
public final class ConfigUpdates {

    /** Fichier de suivi, dans plugins/LEQG/ (archivé avec lui par les sauvegardes). */
    public static final String RECORD_FILE = "suivi-des-modeles.txt";
    /** Anciennes versions des fichiers remplacés par une mise à jour. */
    public static final String OLD_DIR = "anciens";
    /** Version du plugin de chaque fichier modifié par l'admin, pour comparer (réécrite par le plugin). */
    public static final String MODEL_DIR = "modeles";

    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final Pattern RECORD_LINE = Pattern.compile("^([A-Za-z0-9._-]+\\.yml)\\s*:\\s*([0-9A-Fa-f]{64})$");
    private static final Pattern CONFIG_NAME = Pattern.compile("^[a-z0-9][a-z0-9._-]*\\.yml$");
    private static final List<String> RECORD_HEADER = List.of(
            "# Suivi des fichiers de configuration de LEQG : géré par le plugin, ne pas modifier.",
            "# Pour chaque fichier, l'empreinte SHA-256 de la version du plugin dont il est issu.",
            "# Un fichier resté identique à cette version est mis à jour tout seul quand le plugin en apporte",
            "# une nouvelle (l'ancien est gardé dans anciens/) ; un fichier que tu as modifié n'est jamais touché.",
            "# Ne le supprime pas : sans lui, un fichier d'une version plus ancienne ne serait plus reconnu et",
            "# resterait tel quel (avec un avertissement dans leqg diag config).");

    /** Ce que le chargement a constaté (et fait) pour un fichier. */
    public enum State {
        /** Identique à la version du plugin. */
        UP_TO_DATE,
        /** Absent : créé à l'instant depuis le plugin. */
        CREATED,
        /** Jamais modifié : remplacé par la nouvelle version du plugin (ancienne copie dans anciens/). */
        UPDATED,
        /** Modifié par l'admin, à partir de la version actuelle du plugin : jamais touché. */
        EDITED,
        /** Modifié par l'admin, et le plugin apporte une version plus récente que celle dont il est parti. */
        EDITED_NEWER,
        /** Différent de la version du plugin, sans suivi (créé avant ce mécanisme) : peut-être en retard. */
        UNTRACKED,
        /** Jamais modifié, mais la nouvelle version n'a pas pu être installée (erreur d'écriture). */
        UPDATE_FAILED,
        /** Suivi illisible : aucune mise à jour (comme avant ce mécanisme). */
        NO_TRACKING
    }

    /**
     * @param path   chemin affiché de l'ancienne copie ({@link State#UPDATED}) ou du modèle (fichier modifié), sinon null
     * @param detail erreur éventuelle (modèle, mise à jour ou suivi non écrits), sinon null
     */
    public record Result(String file, State state, @Nullable String path, @Nullable String detail) {
    }

    /** Décision pure (testée) d'après les empreintes, avant toute écriture. */
    enum Decision { UP_TO_DATE, UPDATE, EDITED, EDITED_NEWER, UNTRACKED }

    /** Chemin affiché d'un fichier écrit, ou l'erreur qui l'en a empêché. */
    private record Written(@Nullable String path, @Nullable String error) {
    }

    private final File folder;
    private final Logger log;
    /** Dossier tel qu'il est affiché à l'admin, ex. « plugins/LEQG ». */
    private final String shownFolder;
    private final Map<String, Set<String>> published;
    private final Supplier<LocalDateTime> clock;
    /** Lignes de console déjà écrites (une seule fois par situation, pas à chaque /leqg reload). */
    private final Set<String> logged = new HashSet<>();
    private volatile String recordProblem;

    public ConfigUpdates(File folder, Logger log, String shownFolder) {
        this(folder, log, shownFolder, PublishedConfigs.HASHES, LocalDateTime::now);
    }

    ConfigUpdates(File folder, Logger log, String shownFolder, Map<String, Set<String>> published,
                  Supplier<LocalDateTime> clock) {
        this.folder = folder;
        this.log = log;
        this.shownFolder = shownFolder;
        this.published = published;
        this.clock = clock;
    }

    /**
     * Décide d'après les empreintes (SHA-256) : celle du fichier, celle de la version du plugin, celle notée dans le
     * suivi (null si aucune) et celles des versions déjà publiées de ce fichier.
     */
    static Decision decide(String fileHash, String jarHash, @Nullable String recorded, Set<String> publishedHashes) {
        if (fileHash.equals(jarHash)) {
            return Decision.UP_TO_DATE;
        }
        if (recorded != null) {
            if (fileHash.equals(recorded)) {
                return Decision.UPDATE; // jamais modifié, et le plugin en apporte une autre version
            }
            return recorded.equals(jarHash) ? Decision.EDITED : Decision.EDITED_NEWER;
        }
        return publishedHashes.contains(fileHash) ? Decision.UPDATE : Decision.UNTRACKED;
    }

    /** true pour un nom de fichier de configuration que ce mécanisme peut suivre (jamais data.yml ni plugin.yml). */
    static boolean isConfigName(String name) {
        return name != null && CONFIG_NAME.matcher(name).matches() && !name.equals("data.yml") && !name.equals("plugin.yml");
    }

    /** Problème du fichier de suivi au dernier chargement (illisible, abîmé), null si tout va bien. */
    public @Nullable String recordProblem() {
        return recordProblem;
    }

    /** Le fichier vient d'être créé avec la version du plugin {@code jar} : la note dans le suivi. */
    public synchronized Result created(String name, byte[] jar) {
        if (!isConfigName(name)) {
            return new Result(name, State.NO_TRACKING, null, null);
        }
        Map<String, String> record = readRecord();
        if (record == null) {
            return new Result(name, State.NO_TRACKING, null, recordProblem);
        }
        String problem = remember(record, name, sha256(jar));
        dropModel(name, jar);
        return new Result(name, State.CREATED, null, problem);
    }

    /**
     * Fichier lu sans erreur : le compare à la version du plugin et agit (voir la classe). Ne lève jamais d'exception.
     *
     * @param current    contenu actuel du fichier
     * @param jar        version du plugin (fichier embarqué dans le jar)
     * @param canReplace false si le fichier ne doit en aucun cas être remplacé (lu en Windows-1252...)
     */
    public synchronized Result check(String name, byte[] current, byte[] jar, boolean canReplace) {
        if (!isConfigName(name)) {
            return new Result(name, State.NO_TRACKING, null, null);
        }
        Map<String, String> record = readRecord();
        if (record == null) {
            return new Result(name, State.NO_TRACKING, null, recordProblem);
        }
        String jarHash = sha256(jar);
        Decision decision = decide(sha256(current), jarHash, record.get(name), published.getOrDefault(name, Set.of()));
        if (decision == Decision.UPDATE && !canReplace) {
            decision = Decision.UNTRACKED; // (impossible en pratique : une version du plugin est toujours en UTF-8)
        }
        if (decision == Decision.UP_TO_DATE) {
            String problem = remember(record, name, jarHash);
            dropModel(name, jar);
            return new Result(name, State.UP_TO_DATE, null, problem);
        }
        if (decision == Decision.UPDATE) {
            return update(record, name, current, jar, jarHash);
        }
        // modifié par l'admin (ou sans suivi) : on n'y touche pas, la version du plugin est posée à côté
        Written model = writeModel(name, jar);
        State state = switch (decision) {
            case EDITED -> State.EDITED;
            case EDITED_NEWER -> State.EDITED_NEWER;
            default -> State.UNTRACKED;
        };
        Result r = new Result(name, state, model.path(), model.error());
        if (state != State.EDITED && logged.add(state + ":" + name + ":" + jarHash)) {
            if (state == State.EDITED_NEWER) {
                log.warning("⚠ " + describe(r));
            } else {
                log.info(describe(r));
            }
        }
        return r;
    }

    private Result update(Map<String, String> record, String name, byte[] current, byte[] jar, String jarHash) {
        String oldCopy;
        try {
            oldCopy = keepOldCopy(name, current);
            writeAtomically(new File(folder, name), jar);
        } catch (IOException | RuntimeException e) {
            Result failed = new Result(name, State.UPDATE_FAILED, null, errorText(e));
            if (logged.add("echec:" + name + ":" + jarHash)) {
                log.warning("⚠ " + describe(failed));
            }
            return failed;
        }
        String problem = remember(record, name, jarHash);
        dropModel(name, jar);
        Result done = new Result(name, State.UPDATED, oldCopy, problem);
        log.info(describe(done));
        return done;
    }

    /**
     * Texte en français d'un résultat (console et {@code /leqg diag config}), null s'il n'y a rien à dire
     * (fichier à jour ou créé : la ligne d'état du fichier suffit).
     */
    public static @Nullable String describe(Result r) {
        String f = r.file();
        String model = r.path() != null ? "modèle : " + r.path()
                : "modèle non écrit" + (r.detail() != null ? " : " + r.detail() : "");
        String adopt = "Pour l'adopter : supprime " + f + " (ou remplace-le par le modèle), tape /leqg reload, puis refais"
                + " tes changements dans le nouveau fichier.";
        return switch (r.state()) {
            case UP_TO_DATE, CREATED, NO_TRACKING -> null;
            case UPDATED -> f + " mis à jour avec la nouvelle version du plugin (tu ne l'avais pas modifié) ; l'ancienne"
                    + " version est gardée dans " + r.path() + ".";
            case UPDATE_FAILED -> f + " : la nouvelle version du plugin n'a pas pu être installée (" + r.detail()
                    + ") ; le fichier reste tel quel. Pour l'installer : supprime " + f + " puis tape /leqg reload.";
            case EDITED -> f + " modifié par toi : le plugin n'y touche jamais"
                    + (r.path() != null ? " (sa version d'origine, pour comparer : " + r.path() + ")." : ".");
            case EDITED_NEWER -> f + " : tu l'as modifié, donc le plugin n'y touche pas, mais il en apporte une version"
                    + " plus récente (" + model + "). " + adopt;
            case UNTRACKED -> f + " diffère de la version de ce plugin : modifié par toi, ou installé par une version plus"
                    + " ancienne de LEQG (impossible de savoir s'il a les dernières corrections). Compare-le avec la"
                    + " version du plugin (" + model + "). " + adopt;
        };
    }

    /** Avertissement du suivi illisible (console et {@code /leqg diag config}). */
    public static String recordProblemText(String problem) {
        return RECORD_FILE + " illisible (" + problem + ") : les fichiers de configuration ne sont plus mis à jour tout"
                + " seuls. Supprime-le puis tape /leqg reload : il sera recréé.";
    }

    // ════════════════════════════════════════════════════════════
    //  Fichier de suivi
    // ════════════════════════════════════════════════════════════

    /** Lit le suivi (vide s'il n'existe pas encore) ; null s'il est illisible ou abîmé (avertissement donné). */
    private @Nullable Map<String, String> readRecord() {
        File f = new File(folder, RECORD_FILE);
        if (!f.exists()) {
            recordProblem = null;
            return new TreeMap<>();
        }
        try {
            if (!f.isFile()) {
                throw new IOException("ce n'est pas un fichier");
            }
            Map<String, String> m = parseRecord(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
            recordProblem = null;
            return m;
        } catch (IOException | RuntimeException e) {
            String problem = e instanceof IllegalArgumentException ? e.getMessage() : errorText(e);
            recordProblem = problem;
            if (logged.add("suivi:" + problem)) {
                log.warning("⚠ " + recordProblemText(problem));
            }
            return null;
        }
    }

    /**
     * Lignes « fichier.yml: empreinte » (commentaires « # » et lignes vides ignorés).
     *
     * @throws IllegalArgumentException si une ligne est abîmée (le suivi n'est alors pas utilisé)
     */
    static Map<String, String> parseRecord(List<String> lines) {
        Map<String, String> m = new TreeMap<>();
        int n = 0;
        for (String raw : lines) {
            n++;
            String line = (n == 1 && raw.startsWith("﻿") ? raw.substring(1) : raw).strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            Matcher mt = RECORD_LINE.matcher(line);
            if (!mt.matches()) {
                throw new IllegalArgumentException("ligne " + n + " abîmée");
            }
            m.put(mt.group(1), mt.group(2).toLowerCase(Locale.ROOT));
        }
        return m;
    }

    static String formatRecord(Map<String, String> hashes) {
        List<String> lines = new ArrayList<>(RECORD_HEADER);
        new TreeMap<>(hashes).forEach((k, v) -> lines.add(k + ": " + v));
        return String.join("\n", lines) + "\n";
    }

    /** Note l'empreinte d'un fichier dans le suivi (si elle a changé). @return l'erreur d'écriture, sinon null */
    private @Nullable String remember(Map<String, String> record, String name, String hash) {
        if (hash.equals(record.get(name))) {
            return null;
        }
        record.put(name, hash);
        try {
            writeAtomically(new File(folder, RECORD_FILE), formatRecord(record).getBytes(StandardCharsets.UTF_8));
            return null;
        } catch (IOException | RuntimeException e) {
            String detail = RECORD_FILE + " non écrit (" + errorText(e) + ")";
            if (logged.add("ecriture-suivi:" + detail)) {
                log.warning("⚠ " + detail + " : au prochain démarrage, les fichiers seront de nouveau comparés.");
            }
            return detail;
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Anciennes copies et modèles
    // ════════════════════════════════════════════════════════════

    private String keepOldCopy(String name, byte[] current) throws IOException {
        File dir = new File(folder, OLD_DIR);
        Files.createDirectories(dir.toPath());
        String base = name.substring(0, name.length() - ".yml".length()) + "-" + clock.get().format(FILE_TS);
        File out = new File(dir, base + ".yml");
        for (int i = 2; out.exists(); i++) {
            out = new File(dir, base + "-" + i + ".yml");
        }
        writeAtomically(out, current);
        return shownFolder + "/" + OLD_DIR + "/" + out.getName();
    }

    /** Pose (ou rafraîchit) la version du plugin dans modeles/. */
    private Written writeModel(String name, byte[] jar) {
        File out = new File(new File(folder, MODEL_DIR), name);
        try {
            if (!(out.isFile() && Arrays.equals(Files.readAllBytes(out.toPath()), jar))) {
                Files.createDirectories(out.getParentFile().toPath());
                writeAtomically(out, jar);
            }
            return new Written(shownFolder + "/" + MODEL_DIR + "/" + name, null);
        } catch (IOException | RuntimeException e) {
            return new Written(null, errorText(e));
        }
    }

    /** Le fichier est à jour : son modèle (identique) ne sert plus. Un modèle différent n'est pas touché. */
    private void dropModel(String name, byte[] jar) {
        File model = new File(new File(folder, MODEL_DIR), name);
        try {
            if (model.isFile() && Arrays.equals(Files.readAllBytes(model.toPath()), jar)) {
                Files.delete(model.toPath());
            }
        } catch (IOException | RuntimeException ignored) {
            // simple ménage, sans conséquence
        }
    }

    /** Écrit un fichier en entier ou pas du tout (fichier temporaire forcé sur le disque, puis renommage). */
    static void writeAtomically(File target, byte[] data) throws IOException {
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        try {
            Files.write(tmp.toPath(), data, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE, StandardOpenOption.SYNC);
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp.toPath());
        }
    }

    private static String errorText(Throwable e) {
        return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " : " + e.getMessage());
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // SHA-256 existe dans toute JVM
        }
    }
}
