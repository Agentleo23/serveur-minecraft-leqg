package fr.leqg.core;

import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * Le pack serveur installé, d'après {@value #FILE} : scripts/build-pack.sh l'écrit dans le pack, et l'image Docker le
 * dépose dans le dossier du serveur (/data) avec le reste du pack. Sa ligne « Pack construit le … » dit quand et
 * depuis quel commit le pack a été fabriqué (rien de tout cela n'est dans le jar). Sur un serveur monté à la main
 * (banc de test), le fichier n'existe pas.
 */
public final class PackInfo {

    public static final String FILE = "leqg-pack.txt";
    /** Début de la ligne écrite par scripts/build-pack.sh (la CI la met de côté pour comparer deux packs). */
    static final String BUILD_PREFIX = "Pack construit le ";

    private PackInfo() {
    }

    /** Le pack installé sur ce serveur : {@value #FILE} du dossier du serveur (celui qui contient plugins/). */
    public static String describe(JavaPlugin plugin) {
        File plugins = plugin.getDataFolder().getAbsoluteFile().getParentFile();
        File server = plugins != null && plugins.getParentFile() != null ? plugins.getParentFile() : new File(".");
        return describe(server, new File("").getAbsoluteFile());
    }

    /**
     * Description courte du pack installé, pour {@code leqg diag} et {@code leqg info} : « construit le … depuis le
     * commit … », ou pourquoi on ne le sait pas. Lit le fichier à chaque appel (quelques Ko) ; ne lève jamais d'exception.
     *
     * @param serverDirs dossiers où le chercher, dans l'ordre (dossier du serveur, dossier de travail)
     */
    public static String describe(File... serverDirs) {
        for (File dir : serverDirs) {
            File f = new File(dir, FILE);
            if (f.isFile()) {
                try {
                    return describe(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
                } catch (IOException | RuntimeException e) {
                    return FILE + " illisible (" + e.getClass().getSimpleName() + ")";
                }
            }
        }
        return describe((List<String>) null);
    }

    /** Logique pure (testée) : les lignes de leqg-pack.txt, null si le fichier est absent. */
    static String describe(@Nullable List<String> lines) {
        if (lines == null) {
            return "inconnu : pas de " + FILE + " dans le dossier du serveur (plugin installé à la main ?)";
        }
        for (String raw : lines) {
            String line = raw.startsWith("﻿") ? raw.substring(1) : raw;
            if (line.startsWith(BUILD_PREFIX) && line.length() > BUILD_PREFIX.length()) {
                return "construit le " + line.substring(BUILD_PREFIX.length()).strip();
            }
        }
        return "date de construction inconnue (" + FILE + " d'un pack plus ancien)";
    }
}
