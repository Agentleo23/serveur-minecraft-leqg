package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Repere;
import fr.leqg.minijeux.monde.Toile;

import java.util.List;
import java.util.SplittableRandom;

/**
 * Une île aux diamants (logique pure) : un « relais radio » du QG, petite île de mousse et de calcite aux cristaux
 * d'améthyste, avec le générateur de diamants au milieu (un bloc de diamant au ras du sol, encadré de quartz et de
 * lanternes marines) et une petite antenne à l'arrière.
 */
final class Relais {

    static final double RAYON = 6.4;

    private Relais() {
    }

    static CarteQG.Gen dessiner(Repere r, long graine, List<Terrain.Zone> zones) {
        Toile t = r.toile();
        SplittableRandom rnd = new SplittableRandom(graine);
        Ile ile = new Ile(r.ox(), r.oz(), RAYON, graine);
        ile.dessiner(t, r.oy(), 8, Ile.Style.CRISTAL, rnd.nextLong());
        // le socle du générateur
        for (int du = -2; du <= 2; du++) {
            for (int dv = -2; dv <= 2; dv++) {
                int m = Math.max(Math.abs(du), Math.abs(dv));
                String b = m == 0 ? "diamond_block"
                        : m == 1 ? "smooth_quartz"
                        : Math.abs(du) == 2 && Math.abs(dv) == 2 ? "sea_lantern" : "calcite";
                r.poser(du, 0, dv, b);
            }
        }
        // l'antenne du relais, à l'arrière
        r.poser(0, 1, -4, "polished_deepslate");
        r.poser(0, 2, -4, "polished_deepslate_wall[up=true]");
        for (int y = 3; y <= 6; y++) {
            r.poser(0, y, -4, "iron_bars");
        }
        r.poser(-1, 5, -4, "iron_bars");
        r.poser(1, 5, -4, "iron_bars");
        r.poser(-2, 5, -4, "end_rod[facing={gauche}]");
        r.poser(2, 5, -4, "end_rod[facing={droite}]");
        r.poser(0, 7, -4, "lightning_rod[facing=up]");
        // des cristaux d'améthyste au bord (jamais sur le chemin du générateur)
        for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-4, 1}, {4, 1}}) {
            String sol = r.lire(c[0], 0, c[1]);
            if (sol != null && r.lire(c[0], 1, c[1]) == null) {
                r.poser(c[0], 1, c[1], rnd.nextBoolean() ? "amethyst_cluster[facing=up]" : "large_amethyst_bud[facing=up]");
            }
        }
        ile.herbes(t, r.oy(), rnd.nextLong(), 0.3);
        double[] g = r.milieu(0, 1, 0);
        zones.add(new Terrain.Zone(g[0], g[2], 1.2, r.oy() + 1, r.oy() + 3));
        return new CarteQG.Gen(Ressource.DIAMANT, new CarteQG.Point(g[0], g[1], g[2], 0f, 0f));
    }
}
