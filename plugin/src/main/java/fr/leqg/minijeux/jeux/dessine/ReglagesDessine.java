package fr.leqg.minijeux.jeux.dessine;

import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du Dessine et devine (minijeux.yml, {@code jeux.dessine}).
 *
 * @param visible        proposé dans le menu des jeux
 * @param joueursMin     joueurs pour lancer une partie (1 = on peut dessiner seul, pour s'entraîner)
 * @param joueursMax     joueurs au plus (12 places sur les gradins de chaque carte)
 * @param tours          tours de dessin (chacun dessine ce nombre de fois) ; 0 : automatique (2 tours jusqu'à
 *                       {@link #PEU_DE_JOUEURS} joueurs, 1 au-delà)
 * @param dessinSec      temps pour dessiner un mot (secondes)
 * @param choixSec       temps pour choisir son mot parmi les trois (secondes) ; ensuite, le mot moyen
 * @param indices        des lettres du mot se dévoilent à partir de la moitié du temps
 * @param vocalDevineurs pendant le dessin, ceux qui cherchent encore s'entendent au micro (false : seul le dessinateur
 *                       et ceux qui ont trouvé ont la parole… entre eux)
 * @param carte          la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote           les joueurs de la file votent pour la carte (en automatique seulement)
 * @param mots           les mots à dessiner
 */
public record ReglagesDessine(boolean visible, int joueursMin, int joueursMax, int tours, int dessinSec, int choixSec,
                              boolean indices, boolean vocalDevineurs, @Nullable CarteDessine carte, boolean vote,
                              Mots mots) {

    /** Places sur les gradins de chaque carte. */
    public static final int JOUEURS_MAX = 12;
    /** Jusqu'à ce nombre de joueurs, deux tours en automatique. */
    public static final int PEU_DE_JOUEURS = 5;
    /** Durée d'un entraînement (seul : dessiner librement). */
    public static final int ENTRAINEMENT_MINUTES = 10;

    public static ReglagesDessine defaut() {
        return new ReglagesDessine(true, 3, 12, 0, 80, 15, true, true, null, true, Mots.defaut());
    }

    public int joueursMaxEffectif() {
        return Math.max(1, Math.min(joueursMax, JOUEURS_MAX));
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Tours de dessin pour une partie de {@code joueurs} joueurs. */
    public int toursPour(int joueurs) {
        return Points.tours(tours, joueurs, PEU_DE_JOUEURS);
    }
}
