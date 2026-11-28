package fr.leqg.monde.util;

import org.bukkit.configuration.ConfigurationSection;

/**
 * Rythme du récit des grands moments. Le module progression raconte d'abord (titre, lignes d'intro de
 * chapitres.yml, puis annonce de l'offrande ; à la victoire : messages puis liste des héros) ; les Gardiens
 * (réactions de pnj.yml) parlent ENSUITE, jamais au milieu de ce récit.
 *
 * <p>Les délais reprennent ceux de la mise en scène de {@code ProgressionModule} (chapterCeremony,
 * completeCurrent, triggerVictory). Le nombre de lignes est lu dans chapitres.yml.</p>
 */
public final class Narration {

    /** Après un rite accompli, la mise en scène du chapitre suivant attend 3 s (le temps de lire « Rite accompli »). */
    public static final long RITE_CEREMONY_DELAY = 60;
    /** Intro d'un chapitre : première ligne à 2,5 s, puis une ligne toutes les 3 s... */
    public static final long INTRO_FIRST = 50;
    public static final long INTRO_STEP = 60;
    /** ... et l'offrande est annoncée 1 s après la dernière. */
    public static final long INTRO_ANNOUNCE_AFTER = 20;
    /** Victoire : premier message à 3 s, puis un toutes les 3,5 s ; la liste des héros vient après le dernier. */
    public static final long VICTORY_FIRST = 60;
    public static final long VICTORY_STEP = 70;
    /** Petite respiration entre la fin du récit et la première réaction d'un Gardien. */
    public static final long PAUSE = 50;

    private Narration() {
    }

    /**
     * Moment (en ticks après {@code ChapterChangeEvent}) où le récit d'un nouveau chapitre est terminé, annonce
     * de l'offrande comprise.
     *
     * @param introLines nombre de lignes d'intro du chapitre (chapitres.yml)
     * @param afterRite  true si le chapitre s'ouvre parce qu'un rite vient d'être accompli
     */
    public static long chapterNarrationEnd(int introLines, boolean afterRite) {
        return (afterRite ? RITE_CEREMONY_DELAY : 0) + INTRO_FIRST + INTRO_STEP * Math.max(0, introLines) + INTRO_ANNOUNCE_AFTER;
    }

    /** Moment (en ticks après {@code VictoryEvent}) où le récit de victoire est terminé, liste des héros comprise. */
    public static long victoryNarrationEnd(int messages) {
        return VICTORY_FIRST + VICTORY_STEP * Math.max(0, messages);
    }

    /** Nombre de lignes d'intro du chapitre dans chapitres.yml (0 si absent). */
    public static int introLines(ConfigurationSection chapitres, int chapter) {
        return chapitres.getStringList("chapitres." + chapter + ".intro").size();
    }

    /** Nombre de messages du récit de victoire dans chapitres.yml (0 si absent). */
    public static int victoryMessages(ConfigurationSection chapitres) {
        return chapitres.getStringList("reglages.victoire.messages").size();
    }

    /**
     * Idem, pour le récit que raconte vraiment le module progression : sans aucun héros gravé, celui de
     * « messages-sans-heros » s'il en a dans le fichier (lu comme {@code ChaptersConfig} : une ligne seule compte pour
     * une), sinon celui de « messages ».
     */
    public static int victoryMessages(ConfigurationSection chapitres, boolean noHero) {
        String key = "reglages.victoire.messages-sans-heros";
        if (noHero && chapitres.isSet(key)) {
            int n = chapitres.isList(key) ? chapitres.getStringList(key).size()
                    : chapitres.get(key) instanceof String s && !s.isBlank() ? 1 : 0;
            if (n > 0) {
                return n;
            }
        }
        return victoryMessages(chapitres);
    }
}
