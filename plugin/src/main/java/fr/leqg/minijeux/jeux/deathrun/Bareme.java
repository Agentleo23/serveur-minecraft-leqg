package fr.leqg.minijeux.jeux.deathrun;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Les points d'une manche et le vainqueur (logique pure, testée). Coureurs : 5 points pour le premier arrivé, 3 pour
 * le deuxième, 2 pour le troisième, 1 pour les suivants. Piégeur : 1 point par coureur piégé, et 3 de plus si personne
 * n'arrive. En une seule manche, le premier arrivé gagne (le piégeur, si personne n'arrive) ; en plusieurs manches,
 * le plus de points.
 */
public final class Bareme {

    public static final int BONUS_PIEGEUR = 3;

    private Bareme() {
    }

    /** Les points d'un coureur arrivé à ce rang (1 = premier). */
    public static int arrivee(int rang) {
        return switch (rang) {
            case 1 -> 5;
            case 2 -> 3;
            case 3 -> 2;
            default -> rang > 0 ? 1 : 0;
        };
    }

    /** Les points d'un piégeur pour une manche. */
    public static int piegeur(int piegesMortels, boolean personneArrive) {
        return Math.max(0, piegesMortels) + (personneArrive ? BONUS_PIEGEUR : 0);
    }

    /** Le résultat d'une manche : qui la gagne. */
    public record Manche(List<UUID> gagnants, boolean piegeurGagne) {
    }

    /**
     * Qui gagne la manche : le premier arrivé ; si personne n'arrive, le ou les piégeurs (s'il y en a encore).
     *
     * @param arrives  les coureurs arrivés, dans l'ordre
     * @param piegeurs les piégeurs de la manche encore là
     */
    public static Manche manche(List<UUID> arrives, List<UUID> piegeurs) {
        if (!arrives.isEmpty()) {
            return new Manche(List.of(arrives.getFirst()), false);
        }
        return new Manche(new ArrayList<>(piegeurs), !piegeurs.isEmpty());
    }

    /** « 1er », « 2e ». */
    public static String rang(int r) {
        return r == 1 ? "1er" : r + "e";
    }

    /** « 1:05.3 » (minutes, secondes, dixièmes). */
    public static String chrono(long ms) {
        long m = Math.max(0, ms);
        long s = m / 1000;
        return (s / 60) + ":" + String.format("%02d", s % 60) + "." + (m % 1000) / 100;
    }
}
