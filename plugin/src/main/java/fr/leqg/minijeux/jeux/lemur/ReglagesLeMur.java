package fr.leqg.minijeux.jeux.lemur;

import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du Mur (minijeux.yml, {@code jeux.lemur}).
 *
 * @param visible          proposé dans le menu des jeux
 * @param joueursMin       joueurs pour lancer une partie (1 = on peut s'entraîner seul)
 * @param joueursMax       joueurs au plus (le plateau grandit avec eux)
 * @param manches          manches par partie (le dernier debout gagne la manche)
 * @param vagues           vagues au plus par manche ; ceux encore debout après la dernière gagnent ensemble
 * @param vitesseDepart    vitesse du premier mur (blocs par seconde)
 * @param vitesseEnPlus    ce que chaque vague ajoute à la vitesse
 * @param vitesseMax       vitesse la plus grande
 * @param serreDes         à partir de cette vague, il y a une vague sur deux moins de places dans les trous que de
 *                         joueurs (l'autre, juste autant)
 * @param apercu           la couleur des places au sol avant que le mur arrive (pour les débutants)
 * @param force            la force avec laquelle le mur pousse (1 : normale)
 * @param coups            les joueurs peuvent se pousser (coups sans dégâts)
 * @param bonus            des bonus apparaissent sur le plateau (super saut, sablier)
 * @param carte            la carte imposée (null : automatique)
 * @param vote             les joueurs de la file votent pour la carte (en automatique seulement)
 */
public record ReglagesLeMur(boolean visible, int joueursMin, int joueursMax, int manches, int vagues,
                            double vitesseDepart, double vitesseEnPlus, double vitesseMax, int serreDes,
                            boolean apercu, double force, boolean coups, boolean bonus, @Nullable CarteLeMur carte,
                            boolean vote) {

    public static final int JOUEURS_MAX = 16;
    public static final int MANCHES_MAX = 5;
    /**
     * Un mur qui demande de sauter ne va jamais plus vite que ça : au vrai client, à 4,5 blocs/s, le saut tombait juste
     * une fois sur quatre.
     */
    public static final double VITESSE_SAUT = 3.0;
    /** À l'entraînement, tous les murs vont à cette vitesse (on apprend les formes, pas la vitesse). */
    public static final double VITESSE_ENTRAINEMENT = 2.8;
    /** À l'entraînement, au bout de tant d'essais ratés, on passe à la forme suivante. */
    public static final int ESSAIS_ENTRAINEMENT = 3;

    public static ReglagesLeMur defaut() {
        return new ReglagesLeMur(true, 2, 15, 1, 20, 2.5, 0.3, 7.0, 6, true, 1.0, true, true, null, true);
    }

    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Durée maximale de toute la partie (un filet de sécurité : les vagues ont leur fin). */
    public int dureeMaxSec() {
        // au plus lent, une vague dure moins de 20 s ; l'entraînement : chaque forme jusqu'à trois fois
        return Math.max(manches * (vagues * 20 + 20) + 60, Forme.CATALOGUE.size() * ESSAIS_ENTRAINEMENT * 15 + 60);
    }
}
