package fr.leqg.minijeux;

import org.bukkit.configuration.ConfigurationSection;

import java.util.function.Consumer;

/**
 * Réglages du module mini-jeux (minijeux.yml), lus de façon tolérante : une valeur du mauvais type ou hors limites
 * donne un avertissement en français (fichier + clé) et une valeur sûre (logique pure, testée).
 *
 * @param ouvert              les joueurs peuvent partir aux mini-jeux (l'interrupteur de l'admin)
 * @param preparationSecondes secondes immobile avant le départ (0 à 30)
 * @param combatSecondes      secondes sans dégâts exigées avant le départ (0 à 60)
 * @param annonceConnexion    une ligne à la connexion pour faire connaître /minijeux
 * @param annonceTexte        cette ligne (MiniMessage)
 * @param annoncesSurvie      annoncer en survie le début des parties
 * @param fileDelaiSecondes   compte à rebours de la file quand le minimum est atteint (5 à 300)
 * @param fileCompletSecondes compte à rebours quand la file est pleine (3 à 120)
 * @param attenteSecondes     compte à rebours dans l'arène (3 à 30)
 * @param finSecondes         écran de fin (3 à 30)
 * @param essaiVisible        le jeu d'essai est proposé aux joueurs (sinon : admins seulement)
 * @param essaiDureeSecondes  durée maximale d'une partie d'essai (30 à 1800)
 */
public record MiniJeuxSettings(boolean ouvert, int preparationSecondes, int combatSecondes, boolean annonceConnexion,
                               String annonceTexte, boolean annoncesSurvie, int fileDelaiSecondes,
                               int fileCompletSecondes, int attenteSecondes, int finSecondes, boolean essaiVisible,
                               int essaiDureeSecondes) {

    static final String DEF_ANNONCE = "<dark_gray>🎮 Envie d'une pause ? <white>/minijeux</white> : des mini-jeux entre"
            + " potes (tes affaires de survie restent au chaud).";

    static MiniJeuxSettings defaults() {
        return new MiniJeuxSettings(true, 5, 10, true, DEF_ANNONCE, false, 30, 10, 10, 8, false, 120);
    }

    static MiniJeuxSettings from(ConfigurationSection c, Consumer<String> warn) {
        Reader r = new Reader(c, warn);
        MiniJeuxSettings d = defaults();
        return new MiniJeuxSettings(
                r.bool("ouvert", d.ouvert()),
                r.integer("preparation-secondes", d.preparationSecondes(), 0, 30),
                r.integer("combat-secondes", d.combatSecondes(), 0, 60),
                r.bool("annonce-connexion.actif", d.annonceConnexion()),
                r.str("annonce-connexion.texte", d.annonceTexte()),
                r.bool("annonces-en-survie", d.annoncesSurvie()),
                r.integer("file-attente.delai-secondes", d.fileDelaiSecondes(), 5, 300),
                r.integer("file-attente.delai-complet-secondes", d.fileCompletSecondes(), 3, 120),
                r.integer("partie.compte-a-rebours-secondes", d.attenteSecondes(), 3, 30),
                r.integer("partie.fin-secondes", d.finSecondes(), 3, 30),
                r.bool("jeux.essai.visible", d.essaiVisible()),
                r.integer("jeux.essai.duree-secondes", d.essaiDureeSecondes(), 30, 1800));
    }

    /** Lecture tolérante : la valeur lue, ou une valeur sûre avec un avertissement. */
    private record Reader(ConfigurationSection c, Consumer<String> warn) {

        boolean bool(String path, boolean def) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            if (v instanceof Boolean b) {
                return b;
            }
            warn.accept("minijeux.yml : " + path + " doit valoir true ou false (« " + v + " ») : " + def + " utilisé");
            return def;
        }

        int integer(String path, int def, int min, int max) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            if (!(v instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue())) {
                warn.accept("minijeux.yml : " + path + " doit être un nombre entier (« " + v + " ») : " + def + " utilisé");
                return def;
            }
            int i = n.intValue();
            if (i < min || i > max) {
                int clamped = Math.max(min, Math.min(max, i));
                warn.accept("minijeux.yml : " + path + " = " + i + " hors limites (" + min + " à " + max + ") : " + clamped
                        + " utilisé");
                return clamped;
            }
            return i;
        }

        String str(String path, String def) {
            Object v = c.get(path);
            if (v == null) {
                return def;
            }
            if (v instanceof String s) {
                return s;
            }
            warn.accept("minijeux.yml : " + path + " doit être un texte : texte par défaut utilisé");
            return def;
        }
    }
}
