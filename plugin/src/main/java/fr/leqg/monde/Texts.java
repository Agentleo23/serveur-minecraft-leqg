package fr.leqg.monde;

import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Accès aux textes d'un fichier de config du module (avec repli sur les valeurs embarquées dans le jar,
 * puis sur un texte par défaut écrit dans le code). Un texte peut être une chaîne ou une liste de
 * variantes (une est alors tirée au hasard).
 */
public final class Texts {

    private final YamlConfiguration cfg;

    public Texts(YamlConfiguration cfg) {
        this.cfg = cfg;
    }

    public YamlConfiguration config() {
        return cfg;
    }

    /** Texte simple (si le chemin contient une liste : la première variante). */
    public String get(String path, String fallback) {
        if (cfg.isList(path)) {
            List<String> l = cfg.getStringList(path);
            return l.isEmpty() ? fallback : l.get(0);
        }
        String s = cfg.getString(path);
        return s != null ? s : fallback;
    }

    /** Une variante au hasard (chaîne seule ou liste). */
    public String pick(String path, String fallback, RandomGenerator rnd) {
        List<String> l = list(path);
        if (l.isEmpty()) {
            return fallback;
        }
        return l.get(rnd.nextInt(l.size()));
    }

    /** Toutes les variantes (liste vide si absent). */
    public List<String> list(String path) {
        if (cfg.isList(path)) {
            return new ArrayList<>(cfg.getStringList(path));
        }
        String s = cfg.getString(path);
        return s == null ? new ArrayList<>() : new ArrayList<>(List.of(s));
    }
}
