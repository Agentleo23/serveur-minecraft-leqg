package fr.leqg.minijeux.jeux.parkour;

import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du Parkour et Dropper (minijeux.yml, {@code jeux.parkour}).
 *
 * @param visible           proposé dans le menu des jeux
 * @param joueursMin        joueurs pour lancer une partie (1 : on peut jouer seul, contre ses records)
 * @param joueursMax        joueurs au plus
 * @param tempsParkourSec   le temps limite d'une course de parkour
 * @param tempsDropperSec   le temps limite d'une partie de Dropper
 * @param finApresPremier   quand le premier est arrivé, le temps laissé aux autres (0 : jusqu'au temps limite)
 * @param mode              le mode tiré au sort quand personne ne vote (null : les deux)
 * @param carte             la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote              les joueurs de la file votent pour la carte (en automatique seulement)
 * @param caches            au départ, les autres joueurs sont cachés (sinon transparents) ; chacun peut changer
 */
public record ReglagesParkour(boolean visible, int joueursMin, int joueursMax, int tempsParkourSec,
                              int tempsDropperSec, int finApresPremier, @Nullable Mode mode,
                              @Nullable CarteParkour carte, boolean vote, boolean caches) {

    public static final int JOUEURS_MAX = 15;

    public static ReglagesParkour defaut() {
        return new ReglagesParkour(true, 1, 15, 300, 240, 60, null, null, true, false);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Le temps limite d'une partie de ce mode (secondes). */
    public int tempsLimite(Mode m) {
        return m == Mode.DROPPER ? tempsDropperSec : tempsParkourSec;
    }

    /** Durée maximale de toute partie (un filet de sécurité : le jeu finit lui-même au temps limite). */
    public int dureeMaxSec() {
        return Math.max(tempsParkourSec, tempsDropperSec) + 60;
    }
}
