package fr.leqg.minijeux.jeu;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Les manches d'un jeu où le dernier debout gagne la manche (Spleef, TNT Run ; logique pure, testée) : quand une
 * manche est finie, qui la gagne, et quand la partie est jouée (plus de manche à jouer, ou le premier ne peut plus
 * être rattrapé). Un point par manche gagnée.
 */
public final class Manches {

    private Manches() {
    }

    /**
     * La manche est finie : il ne reste qu'un joueur debout (ou plus personne), ou le temps est écoulé. Seul
     * (entraînement), la manche dure jusqu'à ce qu'on tombe tout en bas.
     */
    public static boolean finie(int vivants, boolean solo, boolean tempsEcoule) {
        if (tempsEcoule) {
            return true;
        }
        return solo ? vivants == 0 : vivants <= 1;
    }

    /**
     * Les gagnants d'une manche finie : le dernier debout ; au temps, tous ceux encore debout ; si les derniers sont
     * tombés ensemble (plus personne debout), ceux tombés en dernier. Les joueurs partis ne gagnent rien.
     */
    public static List<Participant> gagnants(Collection<Participant> all) {
        List<Participant> alive = all.stream().filter(Participant::enVie).toList();
        if (!alive.isEmpty()) {
            return alive;
        }
        int last = all.stream().filter(p -> p.statut() == Participant.Statut.ELIMINE)
                .mapToInt(Participant::rangElimination).max().orElse(0);
        if (last == 0) {
            return List.of();
        }
        return all.stream().filter(p -> p.statut() == Participant.Statut.ELIMINE && p.rangElimination() == last).toList();
    }

    /**
     * La partie est jouée : toutes les manches l'ont été, il n'y a plus d'adversaire, ou celui qui mène ne peut plus
     * être rattrapé (le deuxième, même en gagnant toutes les manches restantes, resterait derrière).
     *
     * @param points points des joueurs encore là
     * @param jouees manches déjà jouées
     * @param total  manches prévues
     */
    public static boolean jouee(List<Integer> points, int jouees, int total) {
        if (jouees >= total || points.size() < 2) {
            return true;
        }
        List<Integer> sorted = new ArrayList<>(points);
        sorted.sort(Comparator.reverseOrder());
        int restantes = total - jouees;
        return sorted.get(0) > sorted.get(1) + restantes;
    }
}
