package fr.leqg.minijeux.jeux.blockparty;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Les réglages du Block Party (minijeux.yml, {@code jeux.blockparty}).
 *
 * @param visible        proposé dans le menu des jeux
 * @param joueursMin     joueurs pour lancer une partie (1 = on peut s'entraîner seul)
 * @param joueursMax     joueurs au plus (la piste grandit avec eux)
 * @param manches        manches au plus ; ceux encore debout après la dernière gagnent ensemble
 * @param delaiDebutMs   temps pour trouver la couleur à la première manche
 * @param delaiFinMs     temps le plus court (il raccourcit à chaque manche jusque-là)
 * @param danseMinSec    la musique dure au moins ce temps avant de s'arrêter
 * @param danseMaxSec    et au plus ce temps (au hasard entre les deux : on ne sait jamais quand elle s'arrête)
 * @param bonus          des bonus apparaissent parfois sur la piste
 * @param bonusPourcent  chance qu'un bonus apparaisse à une manche
 * @param bonusDes       les bonus apparaissent à partir de cette manche
 * @param terreCuite     des manches en terre cuite (couleurs passées, plus dures) en fin de partie
 * @param musique        la musique de la danse
 * @param carte          la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote           les joueurs de la file votent pour la carte (en automatique seulement)
 */
public record ReglagesBlockParty(boolean visible, int joueursMin, int joueursMax, int manches, int delaiDebutMs,
                                 int delaiFinMs, int danseMinSec, int danseMaxSec, boolean bonus, int bonusPourcent,
                                 int bonusDes, boolean terreCuite, Musique musique, @Nullable CarteBlockParty carte,
                                 boolean vote) {

    public static final int JOUEURS_MAX = 16;

    /** La musique pendant la danse. */
    public enum Musique {
        /** Des airs joués aux blocs musicaux (avec basse et batterie). */
        NOTES("notes"),
        /** Les disques de Minecraft. */
        DISQUES("disques"),
        /** Pas de musique (seulement le tic-tac du compte à rebours). */
        AUCUNE("aucune");

        private final String id;

        Musique(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public static @Nullable Musique lire(@Nullable String s) {
            if (s == null) {
                return null;
            }
            String n = s.strip().toLowerCase(Locale.ROOT);
            for (Musique m : values()) {
                if (m.id.equals(n)) {
                    return m;
                }
            }
            return null;
        }
    }

    public static ReglagesBlockParty defaut() {
        return new ReglagesBlockParty(true, 2, 15, 25, 5000, 1500, 3, 7, true, 35, 2, true, Musique.NOTES, null, true);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Durée maximale de toute la partie (un filet de sécurité : chaque manche a la sienne). */
    public int dureeMaxSec() {
        return manches * (danseMaxSec + (delaiDebutMs + 999) / 1000 + 6) + 60;
    }
}
