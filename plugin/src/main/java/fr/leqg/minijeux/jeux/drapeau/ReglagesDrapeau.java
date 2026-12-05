package fr.leqg.minijeux.jeux.drapeau;

import org.jetbrains.annotations.Nullable;

/**
 * Les réglages de la Capture du drapeau (minijeux.yml, {@code jeux.drapeau}).
 *
 * @param visible            proposé dans le menu des jeux
 * @param joueursMin         joueurs pour lancer une partie (1 = on peut visiter la carte seul ; 2 = un duel)
 * @param joueursMax         joueurs au plus (deux équipes de 8 au plus)
 * @param dureeMin           durée du temps réglementaire (minutes)
 * @param captures           captures pour gagner
 * @param mortSubiteMin      la prolongation « mort subite » en cas d'égalité à la fin du temps (minutes ; 0 : égalité
 *                           tout de suite)
 * @param reapparitionSec    secondes avant de réapparaître
 * @param reapparitionPorteurSec secondes avant de réapparaître quand on portait le drapeau
 * @param retourAutoSec      un drapeau laissé au sol revient tout seul à sa base au bout de ce temps (secondes)
 * @param protectionSec      protection à la réapparition (secondes)
 * @param classes            on choisit sa classe (sinon : tout le monde a l'équipement du Guerrier)
 * @param carte              la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote               les joueurs de la file votent pour la carte (en automatique seulement)
 */
public record ReglagesDrapeau(boolean visible, int joueursMin, int joueursMax, int dureeMin, int captures,
                              int mortSubiteMin, int reapparitionSec, int reapparitionPorteurSec, int retourAutoSec,
                              int protectionSec, boolean classes, @Nullable CarteDrapeau carte, boolean vote) {

    /** Joueurs au plus que les réglages acceptent (deux équipes de huit). */
    public static final int JOUEURS_MAX = 16;

    public static ReglagesDrapeau defaut() {
        return new ReglagesDrapeau(true, 2, 16, 12, 3, 3, 5, 8, 25, 3, true, null, true);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Durée maximale d'une partie pour le cadre (le temps réglementaire, la mort subite et un peu de marge). */
    public int dureeMaxSec() {
        return dureeMin * 60 + mortSubiteMin * 60 + 2;
    }
}
