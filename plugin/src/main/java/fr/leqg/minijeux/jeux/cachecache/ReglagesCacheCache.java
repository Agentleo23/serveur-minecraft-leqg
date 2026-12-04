package fr.leqg.minijeux.jeux.cachecache;

import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du Cache-cache déguisé (minijeux.yml, {@code jeux.cachecache}).
 *
 * @param visible             proposé dans le menu des jeux
 * @param joueursMin          joueurs pour lancer une partie (1 = on peut visiter la carte seul)
 * @param joueursMax          joueurs au plus dans une partie
 * @param cachetteSec         temps pour se cacher pendant que les chercheurs attendent, aveuglés
 * @param dureeSec            durée de la chasse (après le temps pour se cacher)
 * @param deuxChercheursDes   à partir de combien de joueurs il y a deux chercheurs au départ
 * @param solideSec           secondes immobile sur un bloc avant de devenir un vrai bloc
 * @param coupsPourTrouver    coups d'épée d'un chercheur pour trouver un cacheur (sa vie est partagée en autant de coups)
 * @param defense             les cacheurs ont une épée en bois pour se défendre (faiblement)
 * @param provocationSec      dans la seconde moitié de la chasse, chaque cacheur fait un bruit toutes les … secondes
 *                            (0 : jamais)
 * @param trouveDevientChercheur un cacheur trouvé devient chercheur (sinon, il regarde la fin de la partie)
 * @param carte               la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote                les joueurs de la file votent pour la carte (en automatique seulement)
 */
public record ReglagesCacheCache(boolean visible, int joueursMin, int joueursMax, int cachetteSec, int dureeSec,
                                 int deuxChercheursDes, int solideSec, int coupsPourTrouver, boolean defense,
                                 int provocationSec, boolean trouveDevientChercheur, @Nullable CarteCacheCache carte,
                                 boolean vote) {

    public static final int JOUEURS_MAX = 16;

    public static ReglagesCacheCache defaut() {
        return new ReglagesCacheCache(true, 4, 15, 40, 360, 9, 4, 4, true, 20, true, null, true);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Combien de chercheurs au départ, pour {@code joueurs} joueurs (jamais tous : il reste au moins un cacheur). */
    public int chercheurs(int joueurs) {
        if (joueurs <= 1) {
            return 0; // seul : une visite de la carte, sans chercheur
        }
        return joueurs >= Math.max(3, deuxChercheursDes) ? 2 : 1;
    }

    /** Les dégâts d'un coup de chercheur (la vie d'un cacheur, 20, partagée en {@link #coupsPourTrouver} coups). */
    public double degatsChercheur() {
        return 20.0 / Math.max(1, coupsPourTrouver) + 0.01;
    }

    /**
     * Durée maximale de toute partie pour le cadre (un filet de sécurité : le jeu arrête lui-même la partie à la fin
     * de la chasse).
     */
    public int dureeMaxSec() {
        return cachetteSec + dureeSec + 30;
    }
}
