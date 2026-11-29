package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Toile;

import java.util.SplittableRandom;

/**
 * Une île flottante (logique pure) : un contour irrégulier mais régulier d'une partie à l'autre pour une même graine,
 * le dessus plat à la hauteur du sol, et un dessous en pointe de roche, de terre et de racines, avec des lianes
 * lumineuses qui pendent (jolies au crépuscule).
 */
final class Ile {

    /** L'allure d'une île. */
    enum Style {
        /** Herbe, terre, pierre et racines. */
        PRAIRIE,
        /** Mousse et calcite, cristaux d'améthyste dessous (les îles aux diamants). */
        CRISTAL
    }

    /** Points du contour (le rayon varie doucement d'un point à l'autre). */
    private static final int ECHANTILLONS = 20;

    final int cx;
    final int cz;
    final double rayon;
    private final double[] rayons = new double[ECHANTILLONS];

    Ile(int cx, int cz, double rayon, long graine) {
        this.cx = cx;
        this.cz = cz;
        this.rayon = rayon;
        SplittableRandom r = new SplittableRandom(graine);
        double[] brut = new double[ECHANTILLONS];
        for (int i = 0; i < ECHANTILLONS; i++) {
            brut[i] = (r.nextDouble() - 0.5) * 2.4;
        }
        for (int i = 0; i < ECHANTILLONS; i++) {
            // lissé avec les voisins : des bosses douces, pas des pointes
            rayons[i] = rayon + (brut[Math.floorMod(i - 1, ECHANTILLONS)] + 2 * brut[i]
                    + brut[(i + 1) % ECHANTILLONS]) / 4;
        }
    }

    /** Le rayon du contour dans cette direction. */
    double rayonVers(double dx, double dz) {
        double a = Math.atan2(dz, dx);
        double t = (a + Math.PI) / (2 * Math.PI) * ECHANTILLONS;
        int i = (int) Math.floor(t);
        double f = t - i;
        double r0 = rayons[Math.floorMod(i, ECHANTILLONS)];
        double r1 = rayons[Math.floorMod(i + 1, ECHANTILLONS)];
        return r0 + (r1 - r0) * (f * f * (3 - 2 * f));
    }

    /** La colonne (x, z) est-elle sur l'île ? */
    boolean dedans(int x, int z) {
        double dx = x + 0.5 - (cx + 0.5);
        double dz = z + 0.5 - (cz + 0.5);
        double d = Math.sqrt(dx * dx + dz * dz);
        return d <= Math.max(1.5, rayonVers(dx, dz));
    }

    /** 0 au centre, 1 sur le bord. */
    double distanceRelative(int x, int z) {
        double dx = x - cx;
        double dz = z - cz;
        double d = Math.sqrt(dx * dx + dz * dz);
        return Math.min(1, d / Math.max(1, rayonVers(dx, dz)));
    }

    /**
     * Dessine l'île : le dessus à {@code sol}, sur {@code profondeur} blocs au centre.
     */
    void dessiner(Toile t, int sol, int profondeur, Style style, long graine) {
        SplittableRandom r = new SplittableRandom(graine ^ 0x5DEECE66DL);
        int max = (int) Math.ceil(rayon + 2);
        for (int x = cx - max; x <= cx + max; x++) {
            for (int z = cz - max; z <= cz + max; z++) {
                if (!dedans(x, z)) {
                    continue;
                }
                double d = distanceRelative(x, z);
                int creux = (int) Math.round(1 + (profondeur - 1) * (1 - Math.pow(d, 1.5))) + r.nextInt(2);
                creux = Math.max(1, creux);
                boolean bord = d > 0.82;
                // le dessus
                t.poser(x, sol, z, switch (style) {
                    case PRAIRIE -> "grass_block";
                    case CRISTAL -> r.nextInt(4) == 0 ? "grass_block" : "moss_block";
                });
                for (int k = 1; k <= creux; k++) {
                    int y = sol - k;
                    String b;
                    if (k <= 2) {
                        b = style == Style.CRISTAL && k == 2 ? "calcite"
                                : r.nextInt(6) == 0 ? "coarse_dirt" : k == 2 && r.nextInt(3) == 0 ? "rooted_dirt" : "dirt";
                    } else if (style == Style.CRISTAL) {
                        int n = r.nextInt(10);
                        b = n < 4 ? "calcite" : n < 7 ? "smooth_basalt" : n < 9 ? "tuff" : "amethyst_block";
                    } else {
                        int n = r.nextInt(20);
                        b = n < 9 ? "stone" : n < 13 ? "andesite" : n < 16 ? "tuff" : n < 18 ? "cobblestone"
                                : n < 19 ? "mossy_cobblestone" : "deepslate";
                    }
                    t.poser(x, y, z, b);
                }
                int dessous = sol - creux - 1;
                // ce qui pend sous l'île
                int n = r.nextInt(100);
                if (style == Style.CRISTAL) {
                    if (n < 18 && !bord) {
                        t.poser(x, dessous, z, "amethyst_cluster[facing=down]");
                    } else if (n < 26) {
                        lianes(t, x, dessous, z, 1 + r.nextInt(3));
                    }
                } else if (n < 10) {
                    lianes(t, x, dessous, z, 1 + r.nextInt(4));
                } else if (n < 22 && creux <= 3) {
                    t.poser(x, dessous, z, "hanging_roots");
                } else if (n < 26 && creux > 4) {
                    t.poser(x, dessous, z, "pointed_dripstone[thickness=tip,vertical_direction=down]");
                }
            }
        }
    }

    /** Des lianes à baies lumineuses qui pendent sous l'île. */
    static void lianes(Toile t, int x, int y, int z, int longueur) {
        for (int k = 0; k < longueur; k++) {
            boolean bout = k == longueur - 1;
            boolean baies = (k + x + z) % 2 == 0;
            t.poser(x, y - k, z, bout ? "cave_vines[age=25,berries=" + baies + "]"
                    : "cave_vines_plant[berries=" + baies + "]");
        }
    }

    /** Herbes hautes et fougères sur le dessus (jamais sur les dalles : seulement sur l'herbe libre). */
    void herbes(Toile t, int sol, long graine, double proportion) {
        SplittableRandom r = new SplittableRandom(graine ^ 0x9E3779B97F4A7C15L);
        int max = (int) Math.ceil(rayon + 2);
        for (int x = cx - max; x <= cx + max; x++) {
            for (int z = cz - max; z <= cz + max; z++) {
                if (!dedans(x, z) || r.nextDouble() > proportion) {
                    continue;
                }
                String dessus = t.etat(x, sol, z);
                if (dessus != null && (dessus.equals("grass_block") || dessus.equals("moss_block")) && t.vide(x, sol + 1, z)) {
                    // seulement des herbes qu'un bloc posé remplace (jamais un obstacle pour construire)
                    t.poser(x, sol + 1, z, r.nextInt(10) < 7 ? "short_grass" : "fern");
                }
            }
        }
    }
}
