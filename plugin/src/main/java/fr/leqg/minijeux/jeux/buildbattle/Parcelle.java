package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Etats;

/**
 * Une parcelle de Build Battle (logique pure, testée) : un carré de {@code taille} × {@code taille} blocs dont le sol
 * (à la hauteur {@code sol}) et l'air au-dessus, jusqu'à {@code haut}, appartiennent à son bâtisseur. Il ne peut poser
 * ou casser que là, et ne peut pas s'en éloigner de plus de {@link #MARGE} blocs. Pendant le vote, tout le monde
 * vole autour d'elle, un peu plus loin ({@link #MARGE_VOTE}).
 *
 * @param index  numéro de l'emplacement sur l'anneau de la carte
 * @param minX   premier bloc du carré (ouest)
 * @param minZ   premier bloc du carré (nord)
 * @param taille côté du carré
 * @param sol    hauteur du sol de la parcelle (il en fait partie : on peut le changer)
 * @param haut   dernière hauteur où l'on peut construire
 * @param devant côté tourné vers le QG (« north », « south », « east », « west ») : là où arrivent les votants
 */
public record Parcelle(int index, int minX, int minZ, int taille, int sol, int haut, String devant) {

    /** Jusqu'où le bâtisseur peut s'éloigner de sa parcelle (pour la voir de près, sans en sortir vraiment). */
    public static final int MARGE = 2;
    /** Jusqu'où les votants peuvent voler autour de la parcelle qu'ils notent. */
    public static final int MARGE_VOTE = 12;

    public int maxX() {
        return minX + taille - 1;
    }

    public int maxZ() {
        return minZ + taille - 1;
    }

    /** Centre (milieu du bloc central). */
    public double centreX() {
        return minX + taille / 2.0;
    }

    public double centreZ() {
        return minZ + taille / 2.0;
    }

    /** Ce bloc appartient-il à la parcelle (on peut l'y poser ou le casser) ? */
    public boolean contient(int x, int y, int z) {
        return x >= minX && x <= maxX() && z >= minZ && z <= maxZ() && y >= sol && y <= haut;
    }

    /** Ce bloc est-il dans le sol de la parcelle ? */
    public boolean dansLeSol(int x, int y, int z) {
        return y == sol && x >= minX && x <= maxX() && z >= minZ && z <= maxZ();
    }

    /**
     * Le joueur peut-il être là (pieds en {@code x, y, z}) avec cette marge autour de la parcelle ? Les pieds restent
     * au-dessus du sol (un bloc de moins si on a creusé le sol) et pas trop haut au-dessus du plafond.
     */
    public boolean dansLaZone(double x, double y, double z, int marge) {
        return x >= minX - marge && x < maxX() + 1 + marge && z >= minZ - marge && z < maxZ() + 1 + marge
                && y >= sol && y <= haut + 1 + marge;
    }

    /** Le point le plus proche dans la zone (pour ramener un joueur qui en sort, sans à-coup). */
    public double[] ramener(double x, double y, double z, int marge) {
        double eps = 0.001;
        double nx = Math.max(minX - marge + 0.3, Math.min(maxX() + 1 + marge - 0.3, x));
        double nz = Math.max(minZ - marge + 0.3, Math.min(maxZ() + 1 + marge - 0.3, z));
        double ny = Math.max(sol + eps, Math.min(haut + 1 + marge, y));
        return new double[]{nx, ny, nz};
    }

    /** Où le bâtisseur arrive : au milieu de sa parcelle, tourné vers le QG. */
    public PlanArene.Point arrivee() {
        return new PlanArene.Point(centreX(), sol + 1, centreZ(), lacet(devant), 0f);
    }

    /** Où arrivent les votants : devant la parcelle (côté QG), un peu en hauteur, tournés vers elle. */
    public PlanArene.Point vue() {
        double recul = taille / 2.0 + 9;
        double x = centreX() + dxDevant() * recul;
        double z = centreZ() + dzDevant() * recul;
        return new PlanArene.Point(x, sol + 9, z, lacet(Etats.oppose(devant)), 22f);
    }

    int dxDevant() {
        return switch (devant) {
            case "east" -> 1;
            case "west" -> -1;
            default -> 0;
        };
    }

    int dzDevant() {
        return switch (devant) {
            case "south" -> 1;
            case "north" -> -1;
            default -> 0;
        };
    }

    /** Le lacet Minecraft pour regarder vers une face (sud = 0, ouest = 90, nord = 180, est = -90). */
    static float lacet(String face) {
        return switch (face) {
            case "south" -> 0f;
            case "west" -> 90f;
            case "north" -> 180f;
            default -> -90f;
        };
    }
}
