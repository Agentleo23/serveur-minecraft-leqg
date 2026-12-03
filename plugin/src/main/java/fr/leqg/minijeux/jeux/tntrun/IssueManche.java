package fr.leqg.minijeux.jeux.tntrun;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Qui gagne une manche du TNT Run (logique pure, testée). On départage au tick près : l'instant où chacun est passé
 * sous le dernier étage est noté à chaque tick (et non tous les 5 ticks), si bien que seuls deux joueurs tombés au même
 * tick finissent à égalité.
 * <ul>
 *   <li>encore debout à la fin (dernier debout, ou temps écoulé) : ceux-là gagnent ;</li>
 *   <li>plus personne debout : ceux tombés en dernier (au même tick) ;</li>
 *   <li>tout le monde est tombé au même tick (des joueurs qui n'ont pas bougé tombent ensemble) : manche nulle ;</li>
 *   <li>un joueur qui n'a fait tomber aucun bloc pendant la manche ne marque jamais de point.</li>
 * </ul>
 */
public final class IssueManche {

    /**
     * Un joueur de la manche (les joueurs partis n'en font pas partie).
     *
     * @param id    le joueur
     * @param debout encore debout à la fin de la manche
     * @param chute tick de sa chute (ignoré s'il est debout)
     * @param blocs blocs qu'il a fait tomber pendant cette manche
     */
    public record Coureur(UUID id, boolean debout, long chute, int blocs) {
    }

    /**
     * @param gagnants qui marque un point (vide : personne)
     * @param nulle    tout le monde est tombé au même instant, ou personne ne peut marquer : « manche nulle »
     * @param ordre    les joueurs tombés, du premier au dernier
     */
    public record Issue(List<UUID> gagnants, boolean nulle, List<UUID> ordre) {
        public Issue {
            gagnants = List.copyOf(gagnants);
            ordre = List.copyOf(ordre);
        }
    }

    private IssueManche() {
    }

    public static Issue juger(List<Coureur> coureurs) {
        List<Coureur> tombes = new ArrayList<>(coureurs.stream().filter(c -> !c.debout()).toList());
        tombes.sort(Comparator.comparingLong(Coureur::chute));
        List<UUID> ordre = tombes.stream().map(Coureur::id).toList();
        if (coureurs.isEmpty()) {
            return new Issue(List.of(), false, ordre);
        }
        List<Coureur> debout = coureurs.stream().filter(Coureur::debout).toList();
        List<Coureur> candidats;
        if (!debout.isEmpty()) {
            candidats = debout;
        } else {
            long premier = tombes.getFirst().chute();
            long dernier = tombes.getLast().chute();
            if (coureurs.size() > 1 && premier == dernier) {
                return new Issue(List.of(), true, ordre); // tous ensemble : personne ne tient
            }
            candidats = tombes.stream().filter(c -> c.chute() == dernier).toList();
        }
        List<UUID> gagnants = candidats.stream().filter(c -> c.blocs() > 0).map(Coureur::id).toList();
        return new Issue(gagnants, gagnants.isEmpty(), ordre);
    }
}
