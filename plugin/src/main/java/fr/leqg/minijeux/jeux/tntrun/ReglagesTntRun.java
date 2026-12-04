package fr.leqg.minijeux.jeux.tntrun;

import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du TNT Run (minijeux.yml, {@code jeux.tntrun}).
 *
 * @param visible        proposé dans le menu des jeux
 * @param joueursMin     joueurs pour lancer une partie (1 = on peut s'entraîner seul)
 * @param joueursMax     joueurs au plus dans une partie (les étages grandissent avec eux)
 * @param manches        manches par partie (la partie s'arrête plus tôt quand le premier ne peut plus être rattrapé)
 * @param dureeMancheSec durée maximale d'une manche ; ensuite, ceux encore debout la gagnent ensemble
 * @param etages         étages l'un au-dessus de l'autre (de 2 à 4)
 * @param delaiMs        temps entre le passage d'un joueur sur un bloc et la chute de ce bloc
 * @param graceSec       au début de chaque manche, le sol tient ce temps-là (pour s'écarter des autres)
 * @param doublesSauts   doubles sauts par manche (la plume dans la barre)
 * @param carte          la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote           les joueurs de la file votent pour la carte (en automatique seulement)
 */
public record ReglagesTntRun(boolean visible, int joueursMin, int joueursMax, int manches, int dureeMancheSec,
                             int etages, int delaiMs, int graceSec, int doublesSauts, @Nullable CarteTntRun carte,
                             boolean vote) {

    public static final int ETAGES_MIN = 2;
    public static final int ETAGES_MAX = 4;
    public static final int JOUEURS_MAX = 16;

    public static ReglagesTntRun defaut() {
        return new ReglagesTntRun(true, 2, 15, 3, 120, 4, 500, 3, 2, null, true);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Durée maximale de toute la partie (un filet de sécurité : chaque manche a la sienne). */
    public int dureeMaxSec() {
        return manches * (dureeMancheSec + graceSec + 15) + 30;
    }
}
