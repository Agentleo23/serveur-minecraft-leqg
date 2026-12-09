package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.List;

/**
 * Un parcours dessiné (logique pure, testée) : les appuis dans l'ordre, dont les points de sauvegarde (le départ, un
 * entre chaque section, l'arrivée). Le joueur qui tombe sous le seuil de sa section, ou qui s'éloigne du parcours (posé
 * sur le décor), repart de son dernier point.
 *
 * @param appuis      les appuis dans l'ordre du parcours (le premier est le départ, le dernier l'arrivée)
 * @param points      les indices (dans {@code appuis}) des points de sauvegarde, du départ à l'arrivée
 * @param retours     où un joueur repart de chaque point (même ordre que {@code points})
 * @param decor       demi-taille de tout le décor (chunks à charger)
 * @param plafonds    les sauts faits sous un plafond (une branche, une poutre) : l'indice de l'appui où l'on se pose, et
 *                    la hauteur (y) du dessous du plafond
 */
public record Parcours(CarteParkour carte, Maquette maquette, List<Plateforme> appuis, List<Integer> points,
                       List<PlanArene.Point> retours, List<PlanArene.Point> apparitions, PlanArene.Point spectateurs,
                       long heure, double centreX, double centreZ, int decor,
                       java.util.Map<Integer, Double> plafonds) implements Carte {

    /** Combien de blocs sous l'appui le plus bas de sa section on compte une chute. */
    public static final double MARGE_CHUTE = 3.0;
    /** Plus loin que ça (horizontalement) de tout appui de sa section, on est sorti du parcours. */
    public static final double HORS_PARCOURS = 7.0;

    public Parcours {
        appuis = List.copyOf(appuis);
        points = List.copyOf(points);
        retours = List.copyOf(retours);
        apparitions = List.copyOf(apparitions);
        plafonds = java.util.Map.copyOf(plafonds);
        if (points.size() < 2 || points.getFirst() != 0 || points.getLast() != appuis.size() - 1
                || retours.size() != points.size() || apparitions.isEmpty()) {
            throw new IllegalArgumentException("parcours incomplet");
        }
    }

    @Override
    public int etapes() {
        return points.size() - 1;
    }

    /** Le point de sauvegarde (son numéro : 0 = départ, {@link #etapes()} = arrivée) sous ces pieds, ou -1. */
    public int pointSous(double x, double y, double z) {
        for (int k = 0; k < points.size(); k++) {
            if (appuis.get(points.get(k)).dessus(x, y, z, 1.6)) {
                return k;
            }
        }
        return -1;
    }

    /** Les appuis de la section qui part du point {@code k} (le point de départ et le point d'arrivée compris). */
    public List<Plateforme> section(int k) {
        int a = points.get(Math.max(0, Math.min(k, etapes() - 1)));
        int b = points.get(Math.max(1, Math.min(k + 1, etapes())));
        return appuis.subList(a, b + 1);
    }

    /** Sous cette hauteur, un joueur parti du point {@code k} est tombé. */
    public double seuil(int k) {
        double min = Double.MAX_VALUE;
        for (Plateforme p : section(k)) {
            min = Math.min(min, p.dessus());
        }
        return min - MARGE_CHUTE;
    }

    /** Un joueur parti du point {@code k} est-il tombé (trop bas) ou sorti du parcours (trop loin de ses appuis) ? */
    public boolean perdu(int k, double x, double y, double z) {
        if (y < seuil(k)) {
            return true;
        }
        double d = Double.MAX_VALUE;
        for (Plateforme p : section(k)) {
            d = Math.min(d, p.distance(x, z));
        }
        return d > HORS_PARCOURS;
    }

    /** Le premier appui (le départ). */
    public Plateforme depart() {
        return appuis.getFirst();
    }

    public Plateforme arrivee() {
        return appuis.getLast();
    }

    /** L'appui du point {@code k}. */
    public Plateforme point(int k) {
        return appuis.get(points.get(k));
    }

    /**
     * L'avancée d'un joueur parti du point {@code k} qui est en {@code x, z} : la part du parcours faite, de 0 à 1 (le
     * long des appuis, sans jamais reculer au-delà de son point).
     */
    public double avancee(int k, double x, double z) {
        int debut = points.get(Math.max(0, Math.min(k, etapes())));
        if (k >= etapes()) {
            return 1;
        }
        int fin = points.get(k + 1);
        int meilleur = debut;
        double d = Double.MAX_VALUE;
        for (int i = debut; i <= fin; i++) {
            double e = appuis.get(i).distance(x, z);
            if (e < d - 0.01) {
                d = e;
                meilleur = i;
            }
        }
        return Math.max(0, Math.min(1, meilleur / (double) (appuis.size() - 1)));
    }

    /** Le dessous du plafond au-dessus du saut qui mène à l'appui {@code i}, ou l'infini s'il n'y en a pas. */
    public double plafond(int i) {
        Double y = plafonds.get(i);
        return y == null ? Double.POSITIVE_INFINITY : y;
    }

    /** Les sauts (de chaque appui au suivant), sauf les montées à l'échelle. */
    public List<int[]> sauts() {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i + 1 < appuis.size(); i++) {
            if (!appuis.get(i + 1).echelle()) {
                out.add(new int[]{i, i + 1});
            }
        }
        return out;
    }

    @Override
    public double bordure() {
        return 2.0 * (decor + 48);
    }

    @Override
    public int yElimination() {
        double min = Double.MAX_VALUE;
        for (Plateforme p : appuis) {
            min = Math.min(min, p.dessus());
        }
        return (int) Math.floor(min) - 40;
    }

    @Override
    public int rayonChunks() {
        return (decor >> 4) + 1;
    }
}
