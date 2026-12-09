package fr.leqg.minijeux.jeux.parkour;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Le classement d'une course (logique pure, testée) : d'abord les arrivés, du plus rapide au plus lent ; puis les
 * autres, du plus avancé (point de sauvegarde ou niveau atteint) au moins avancé, et à égalité celui qui l'a atteint le
 * plus tôt.
 */
public final class Course {

    private Course() {
    }

    /**
     * Un joueur de la course.
     *
     * @param nom      son pseudo
     * @param temps    son temps d'arrivée (ms depuis son départ), ou -1 s'il n'est pas arrivé
     * @param etape    le point (ou le niveau) atteint : 0 au départ
     * @param atteint  quand il l'a atteint (ms depuis le début de la course)
     * @param ordre    l'ordre d'arrivée (1 = le premier arrivé), 0 s'il n'est pas arrivé
     */
    public record Coureur(String nom, long temps, int etape, long atteint, int ordre) {

        public boolean arrive() {
            return temps >= 0;
        }
    }

    /** Le classement (une copie triée). */
    public static List<Coureur> classer(List<Coureur> tous) {
        List<Coureur> l = new ArrayList<>(tous);
        l.sort(Comparator.comparing((Coureur c) -> !c.arrive())
                .thenComparingInt(c -> c.arrive() ? c.ordre() : 0)
                .thenComparingInt(c -> c.arrive() ? 0 : -c.etape())
                .thenComparingLong(c -> c.arrive() ? 0 : c.atteint()));
        return l;
    }

    /**
     * Le vainqueur : le premier arrivé ; si personne n'est arrivé, le plus avancé (s'il a passé au moins un point) ;
     * sinon personne.
     */
    public static @Nullable Coureur vainqueur(List<Coureur> tous) {
        List<Coureur> l = classer(tous);
        if (l.isEmpty()) {
            return null;
        }
        Coureur c = l.getFirst();
        return c.arrive() || c.etape() > 0 ? c : null;
    }

    /** Tout le monde est-il arrivé ? */
    public static boolean tousArrives(List<Coureur> tous) {
        return !tous.isEmpty() && tous.stream().allMatch(Coureur::arrive);
    }
}
