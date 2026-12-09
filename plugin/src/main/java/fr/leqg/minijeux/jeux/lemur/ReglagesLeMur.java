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

    /**
     * Durée maximale de toute la partie (un filet de sécurité : les vagues ont leur fin). Comptée vague par vague avec la
     * vitesse la plus lente possible (mur à sauter, sablier, deux murs à la suite) : même avec des murs très lents
     * ({@code vitesse-pourcent: 50}, {@code acceleration-pourcent: 0}), la partie n'est jamais coupée avant la fin.
     */
    public int dureeMaxSec() {
        double parManche = 0;
        for (int v = 1; v <= vagues; v++) {
            parManche += dureeVagueSec(Vagues.vitesse(this, v, true));
        }
        double multi = manches * (parManche + 20) + 60;
        // l'entraînement : chaque forme jusqu'à trois fois, à sa vitesse fixe
        double seul = Forme.CATALOGUE.size() * ESSAIS_ENTRAINEMENT
                * dureeVagueSec(Vagues.vitesse(this, 1, true, true)) + 60;
        return (int) Math.ceil(Math.max(multi, seul));
    }

    /** Le plus long que peut durer une vague à cette vitesse (secondes), sablier compris. */
    static double dureeVagueSec(double vitesse) {
        double v = Math.max(0.1, vitesse) * SABLIER_PIRE;
        // le chemin du mur : de sa porte jusqu'après l'autre bord du plus grand plateau, plus le second mur
        double chemin = Plateau.APPROCHE + 2 * Plateau.demiCote(JOUEURS_MAX) + 1 + Plateau.APRES
                + Vagues.ecartDouble(vitesse);
        return chemin / v + 4;
    }

    /** Le sablier ralentit les murs d'autant (un bonus au plus toutes les quatre vagues : jamais deux sur un mur). */
    static final double SABLIER_PIRE = 0.6;
}
