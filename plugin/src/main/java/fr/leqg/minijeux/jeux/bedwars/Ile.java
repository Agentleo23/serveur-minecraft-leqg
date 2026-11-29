package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.monde.Toile;

import java.util.SplittableRandom;

/**
 * Une île flottante (logique pure) : un contour irrégulier mais régulier d'une partie à l'autre pour une même graine,
 * le dessus plat à la hauteur du sol, et un dessous en pointe de roche en couches qui ondulent, avec des racines, des
 * stalactites et des lianes lumineuses qui pendent (jolies au crépuscule).
 */
final class Ile {

    /** L'allure d'une île. */
    enum Style {
        /** Herbe, terre, roche veinée de calcite, racines. */
        PRAIRIE,
        /** Mousse, calcite, tuf et basalte, poches d'améthyste dessous (les îles aux diamants). */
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
     * Dessine l'île : le dessus à {@code sol}, sur {@code profondeur} blocs au centre. Le dessous est fait de couches
     * qui ondulent (bruit lisse), pas de blocs tirés au hasard un par un : terre, puis roche veinée de calcite avec de
     * la mousse sur les flancs et une pointe de tuf (prairie) ; calcite, tuf puis basalte, et deux ou trois poches
     * d'améthyste d'où pendent les cristaux (îles aux diamants).
     */
    void dessiner(Toile t, int sol, int profondeur, Style style, long graine) {
        Bruit b = new Bruit(graine ^ 0x5DEECE66DL);
        int max = (int) Math.ceil(rayon + 2);
        // les poches d'améthyste (îles aux diamants) : deux ou trois, à mi-chemin du bord
        int poches = style == Style.CRISTAL ? 2 + (int) (b.hasard(cx, 1, cz) * 2) : 0;
        double[][] geodes = new double[poches][];
        for (int i = 0; i < poches; i++) {
            double a = 2 * Math.PI * (i + b.hasard(i, 2, 3) * 0.6) / poches;
            double r = rayon * (0.3 + 0.2 * b.hasard(i, 4, 5));
            geodes[i] = new double[]{cx + Math.cos(a) * r, cz + Math.sin(a) * r, 1.1 + b.hasard(i, 6, 7) * 0.5};
        }
        for (int x = cx - max; x <= cx + max; x++) {
            for (int z = cz - max; z <= cz + max; z++) {
                if (!dedans(x, z)) {
                    continue;
                }
                double d = distanceRelative(x, z);
                double n = b.lisse(x, z, 4.0);
                int creux = (int) Math.round(1 + (profondeur - 1) * (1 - Math.pow(d, 1.5)) + (n - 0.5) * 3);
                creux = Math.max(1, Math.min(profondeur + 1, creux));
                boolean bord = d > 0.8;
                double geode = 0;
                for (double[] g : geodes) {
                    geode = Math.max(geode, 1 - Math.hypot(x - g[0], z - g[1]) / g[2]);
                }
                // le dessus
                t.poser(x, sol, z, switch (style) {
                    case PRAIRIE -> "grass_block";
                    case CRISTAL -> b.hasard(x, sol, z) < 0.22 ? "grass_block" : "moss_block";
                });
                for (int k = 1; k <= creux; k++) {
                    int y = sol - k;
                    t.poser(x, y, z, style == Style.CRISTAL ? cristal(b, x, y, z, k, creux, geode)
                            : roche(b, x, y, z, k, creux, bord));
                }
                int dessous = sol - creux - 1;
                // ce qui pend sous l'île
                double h = b.hasard(x, dessous, z);
                if (style == Style.CRISTAL) {
                    if (geode > 0 && creux > 2) {
                        if (h < 0.75) {
                            t.poser(x, dessous, z, h < 0.45 ? "amethyst_cluster[facing=down]"
                                    : "large_amethyst_bud[facing=down]");
                        }
                    } else if (h < 0.08) {
                        lianes(t, x, dessous, z, 1 + (int) (b.hasard(z, 3, x) * 3));
                    } else if (h < 0.12 && creux > 3) {
                        stalactite(t, x, dessous, z, 1 + (int) (b.hasard(x, 5, z) * 2));
                    }
                } else if (h < 0.09) {
                    lianes(t, x, dessous, z, 1 + (int) (b.hasard(z, 3, x) * 4));
                } else if (h < 0.18 && creux <= 3) {
                    t.poser(x, dessous, z, "hanging_roots");
                } else if (h < 0.205 && creux > 4) {
                    stalactite(t, x, dessous, z, 1 + (int) (b.hasard(x, 5, z) * 3));
                } else if (h > 0.993 && creux > 3) {
                    t.poser(x, dessous, z, "spore_blossom");
                }
                // sous le rebord de la prairie : des racines qui pendent
                if (bord && style == Style.PRAIRIE && creux > 2 && b.hasard(x, 11, z) < 0.3) {
                    t.poserSiVide(x, sol - 3, z, "hanging_roots");
                }
            }
        }
    }

    /** Le dessous d'une île de prairie : terre, roche veinée de calcite, mousse sur les flancs, pointe de tuf. */
    static String roche(Bruit b, int x, int y, int z, int k, int creux, boolean bord) {
        double r = b.hasard(x, y, z);
        if (k <= 2) {
            return r < 0.1 ? "coarse_dirt" : k == 2 && r < 0.3 ? "rooted_dirt" : "dirt";
        }
        if (bord && k <= 6 && b.lisse(x + y * 0.7, z - y * 0.7, 3.5) > 0.6) {
            return "moss_block";
        }
        if (k >= 4 && k >= creux - 1) {
            return r < 0.7 ? "tuff" : "andesite";
        }
        if (b.lisse(x * 0.8 + y * 1.3, z * 0.8 - y * 1.3, 5.0) > 0.74) {
            return "calcite";
        }
        if (b.lisse(x - y * 0.5, z + y * 0.5, 3.0) < 0.24) {
            return "andesite";
        }
        if (r < 0.05) {
            return "cobblestone";
        }
        if (r < 0.08) {
            return "mossy_cobblestone";
        }
        return "stone";
    }

    /**
     * Le dessous d'une île aux diamants : terre puis calcite en haut, tuf au milieu, basalte lisse vers la pointe, en
     * bandes qui ondulent ; l'améthyste seulement dans les poches.
     */
    static String cristal(Bruit b, int x, int y, int z, int k, int creux, double geode) {
        if (k == 1) {
            return "dirt";
        }
        if (geode > 0 && (k == creux || (k == creux - 1 && geode > 0.45))) {
            return geode > 0.5 && b.hasard(x, y, z) < 0.3 ? "budding_amethyst" : "amethyst_block";
        }
        double pos = (double) k / Math.max(2, creux) + (b.lisse(x + y, z - y, 4.0) - 0.5) * 0.35;
        if (pos < 0.42) {
            return "calcite";
        }
        if (pos < 0.78) {
            return "tuff";
        }
        return "smooth_basalt";
    }

    /** Une stalactite de 1 à 3 blocs qui pend sous (x, y + 1, z). */
    static void stalactite(Toile t, int x, int y, int z, int longueur) {
        int n = Math.max(1, Math.min(3, longueur));
        String[] parties = switch (n) {
            case 1 -> new String[]{"tip"};
            case 2 -> new String[]{"frustum", "tip"};
            default -> new String[]{"base", "frustum", "tip"};
        };
        for (int i = 0; i < parties.length; i++) {
            t.poserSiVide(x, y - i, z, "pointed_dripstone[thickness=" + parties[i] + ",vertical_direction=down]");
        }
    }

    /** Des lianes à baies lumineuses qui pendent sous l'île. */
    static void lianes(Toile t, int x, int y, int z, int longueur) {
        for (int k = 0; k < longueur; k++) {
            boolean bout = k == longueur - 1;
            boolean baies = (k + x + z) % 2 == 0;
            t.poserSiVide(x, y - k, z, bout ? "cave_vines[age=25,berries=" + baies + "]"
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
