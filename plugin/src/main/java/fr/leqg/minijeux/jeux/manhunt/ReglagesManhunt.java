package fr.leqg.minijeux.jeux.manhunt;

import org.bukkit.Difficulty;
import org.jetbrains.annotations.Nullable;

/**
 * Les réglages du Manhunt (minijeux.yml, {@code jeux.manhunt}).
 *
 * @param visible        proposé dans le menu des jeux
 * @param joueursMin     joueurs pour lancer une partie (1 : entraînement seul, en coureur, sans chasseur)
 * @param joueursMax     joueurs au plus
 * @param coureurs       nombre de coureurs (0 : automatique, 1 puis 2 à partir de {@code deuxCoureursDes})
 * @param deuxCoureursDes en automatique, deux coureurs à partir de ce nombre de joueurs
 * @param volontaires    les joueurs de la file peuvent se proposer comme coureur (sinon, tirage au sort)
 * @param avanceSec      l'avance des coureurs (les chasseurs attendent dans leur cage, aveuglés)
 * @param tempsLimiteMin le temps limite (minutes) : le dragon encore en vie, les chasseurs gagnent
 * @param vies           les vies d'un coureur (1 : mort une fois, il regarde la fin)
 * @param absenceSec     un joueur déconnecté garde sa place ce temps-là (0 : jamais, c'est un abandon)
 * @param kitRapide      départ rapide : outils en pierre, pain et bois pour tout le monde
 * @param difficulte     la difficulté des trois mondes de la partie
 * @param partiesMax     parties de Manhunt en même temps (un monde entier chacune : 1 conseillé)
 * @param carte          la carte imposée (null : automatique, au hasard ou d'après le vote)
 * @param vote           les joueurs de la file votent pour la carte (en automatique seulement)
 */
public record ReglagesManhunt(boolean visible, int joueursMin, int joueursMax, int coureurs, int deuxCoureursDes,
                             boolean volontaires, int avanceSec, int tempsLimiteMin, int vies, int absenceSec,
                             boolean kitRapide, Difficulty difficulte, int partiesMax, @Nullable CarteManhunt carte,
                             boolean vote) {

    public static final int JOUEURS_MAX = 15;

    public static ReglagesManhunt defaut() {
        return new ReglagesManhunt(true, 2, 15, 0, 6, true, 25, 90, 1, 120, false, Difficulty.NORMAL, 1, null, true);
    }

    /** Le vote de la carte est-il ouvert (carte automatique, vote permis) ? */
    public boolean voteOuvert() {
        return vote && carte == null;
    }

    /** Durée maximale d'une partie (secondes) : l'avance puis le temps limite. */
    public int dureeMaxSec() {
        return avanceSec + tempsLimiteMin * 60;
    }

    /**
     * Combien de coureurs pour {@code joueurs} joueurs : seul, on est coureur (entraînement) ; sinon le nombre réglé,
     * ou 1 puis 2 à partir de {@code deuxCoureursDes} ; toujours au moins un chasseur.
     */
    public int nombreDeCoureurs(int joueurs) {
        if (joueurs <= 1) {
            return 1;
        }
        int n = coureurs > 0 ? coureurs : joueurs >= deuxCoureursDes ? 2 : 1;
        return Math.max(1, Math.min(n, joueurs - 1));
    }
}
