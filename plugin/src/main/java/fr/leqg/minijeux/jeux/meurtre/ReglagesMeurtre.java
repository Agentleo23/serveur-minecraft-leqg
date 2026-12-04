package fr.leqg.minijeux.jeux.meurtre;

import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du Meurtre au QG (minijeux.yml, {@code jeux.meurtre}).
 *
 * @param visible              proposé dans le menu des jeux
 * @param joueursMin           joueurs pour lancer une partie (1 = on peut s'entraîner seul)
 * @param joueursMax           joueurs au plus dans une partie
 * @param dureeSec             durée de base d'une partie (secondes)
 * @param secondesParJoueur    secondes ajoutées par joueur (plus de monde, plus de temps)
 * @param armesApresSec        temps après le départ avant que le meurtrier ait son épée et le détective son arc
 * @param orPourArc            lingots d'or qu'il faut à un innocent pour gagner un arc
 * @param orIntervalleSec      un lingot apparaît sur la carte à cet intervalle (secondes)
 * @param lancerEpee           le meurtrier peut lancer son épée (clic droit)
 * @param retourEpeeSec        temps avant que l'épée lancée revienne dans la main du meurtrier
 * @param rechargeFlecheSec    temps avant que la flèche tirée revienne
 * @param boussoleSec          dans les dernières secondes, le meurtrier a une boussole vers le plus proche (0 : jamais)
 * @param deuxMeurtriers       deux meurtriers quand on est assez nombreux
 * @param deuxMeurtriersDes    à partir de combien de joueurs il y a deux meurtriers (si l'option est active)
 * @param carte                la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote                 les joueurs de la file votent pour la carte (en automatique seulement)
 */
public record ReglagesMeurtre(boolean visible, int joueursMin, int joueursMax, int dureeSec, int secondesParJoueur,
                              int armesApresSec, int orPourArc, int orIntervalleSec, boolean lancerEpee,
                              int retourEpeeSec, int rechargeFlecheSec, int boussoleSec, boolean deuxMeurtriers,
                              int deuxMeurtriersDes, @Nullable CarteMeurtre carte, boolean vote) {

    public static final int JOUEURS_MAX = 16;

    public static ReglagesMeurtre defaut() {
        return new ReglagesMeurtre(true, 3, 15, 300, 5, 10, 10, 3, true, 5, 4, 60, false, 12, null, true);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** La durée d'une partie à {@code joueurs} joueurs (secondes). */
    public int dureePartieSec(int joueurs) {
        return dureeSec + secondesParJoueur * Math.max(0, joueurs);
    }

    /**
     * Durée maximale de toute partie pour le cadre (un filet de sécurité : le jeu arrête lui-même la partie à la fin de
     * son temps, qui dépend du nombre de joueurs).
     */
    public int dureeMaxSec() {
        return dureePartieSec(JOUEURS_MAX) + armesApresSec + 30;
    }

    /** Y a-t-il deux meurtriers à {@code joueurs} joueurs ? */
    public boolean deuxMeurtriersA(int joueurs) {
        return deuxMeurtriers && joueurs >= Math.max(4, deuxMeurtriersDes);
    }
}
