package fr.leqg.minijeux.jeux.manhunt;

import java.util.ArrayList;
import java.util.List;

/**
 * Les points où l'on cherche un départ, du centre du monde vers l'extérieur, anneau carré par anneau carré (logique
 * pure, testée) : le premier qui convient est le plus proche de (0, 0).
 */
public final class Spirale {

    private Spirale() {
    }

    /**
     * @param pas   l'écart entre deux points (blocs)
     * @param rayon jusqu'où chercher (blocs, de chaque côté)
     * @return les points {x, z}, du centre vers l'extérieur
     */
    public static List<int[]> points(int pas, int rayon) {
        List<int[]> out = new ArrayList<>();
        out.add(new int[]{0, 0});
        int anneaux = Math.max(0, rayon / Math.max(1, pas));
        for (int k = 1; k <= anneaux; k++) {
            int d = k * pas;
            for (int i = -k; i < k; i++) {
                out.add(new int[]{i * pas, -d});
            }
            for (int i = -k; i < k; i++) {
                out.add(new int[]{d, i * pas});
            }
            for (int i = k; i > -k; i--) {
                out.add(new int[]{i * pas, d});
            }
            for (int i = k; i > -k; i--) {
                out.add(new int[]{-d, i * pas});
            }
        }
        return out;
    }
}
