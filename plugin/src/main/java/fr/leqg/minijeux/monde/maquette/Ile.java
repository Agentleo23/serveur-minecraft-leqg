package fr.leqg.minijeux.monde.maquette;

/**
 * Une île flottante (logique pure) : un dessus plat à la hauteur {@code sol} dont la forme est donnée par
 * {@link Forme}, et un dessous en pointe, rocheux, qui s'enfonce d'autant plus qu'on s'éloigne du bord, avec de la
 * terre sous l'herbe, de la mousse sur les flancs, des racines, des stalactites et des lianes à baies lumineuses.
 * Le dessus est laissé à l'appelant (herbe, sol, chemins) : l'île ne pose que la terre et la roche dessous, et de
 * l'herbe en surface là où rien n'est encore posé.
 */
public final class Ile {

    /** La forme du dessus : de combien de blocs une colonne est à l'intérieur du bord (négatif : dehors). */
    @FunctionalInterface
    public interface Forme {
        double dedans(int x, int z);
    }

    private Ile() {
    }

    /**
     * Dessine l'île dans la boîte (x1, z1) – (x2, z2).
     *
     * @param profondeur profondeur maximale de la pointe
     * @param pente      blocs de profondeur gagnés par bloc vers l'intérieur
     */
    public static void dessiner(Maquette m, Bruit bruit, Forme forme, int x1, int z1, int x2, int z2, int sol,
                                int profondeur, double pente) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                double d = forme.dedans(x, z);
                if (d < 0) {
                    continue;
                }
                double n = bruit.lisse(x, z, 5.0);
                int prof = (int) Math.min(profondeur, 2 + d * pente + n * 4 + bruit.hasard(x, 7, z) * 1.5);
                // dessus : de l'herbe si l'appelant n'a rien posé
                m.poserSiVide(x, sol, z, "grass_block[snowy=false]");
                for (int k = 1; k <= prof; k++) {
                    int y = sol - k;
                    m.poser(x, y, z, roche(bruit, x, y, z, k, prof, d));
                }
                int bas = sol - prof - 1;
                // sous la pointe : stalactites, lianes à baies lumineuses, fleurs de spores
                double h = bruit.hasard(x, bas, z);
                if (d > 2 && h < 0.05) {
                    stalactite(m, x, bas, z, 1 + (int) (bruit.hasard(z, bas, x) * 3));
                } else if (d < 6 && d > 0.5 && h < 0.11) {
                    liane(m, x, bas, z, 2 + (int) (bruit.hasard(x, 3, z) * 4));
                } else if (h > 0.985) {
                    m.poserSiVide(x, bas, z, "spore_blossom");
                }
                // sous le rebord : des racines qui pendent
                if (d < 1.5 && bruit.hasard(x, 11, z) < 0.35) {
                    m.poserSiVide(x, sol - Math.min(prof, 2) - 1, z, "hanging_roots[waterlogged=false]");
                }
            }
        }
    }

    /** La matière du dessous, selon la profondeur : terre, puis roche variée, mousse sur les flancs. */
    static String roche(Bruit b, int x, int y, int z, int k, int prof, double d) {
        if (k <= 2) {
            return b.hasard(x, y, z) < 0.12 ? "rooted_dirt" : "dirt";
        }
        if (k == 3 && b.hasard(x, y, z) < 0.3) {
            return "coarse_dirt";
        }
        double r = b.hasard(x, y, z);
        if (d < 1.5 && k < 7 && b.lisse(x + y, z - y, 4.0) > 0.62) {
            return "moss_block";
        }
        if (k >= prof - 1 && r < 0.4) {
            return "tuff";
        }
        double veine = b.lisse(x * 0.7 + y, z * 0.7 - y, 6.0);
        if (veine > 0.72) {
            return "calcite";
        }
        if (r < 0.18) {
            return "andesite";
        }
        if (r < 0.26) {
            return "cobblestone";
        }
        if (r < 0.30) {
            return "mossy_cobblestone";
        }
        return "stone";
    }

    /** Une stalactite de 1 à 3 blocs qui pend sous (x, y + 1, z). */
    public static void stalactite(Maquette m, int x, int y, int z, int longueur) {
        int n = Math.max(1, Math.min(3, longueur));
        String[] parties = switch (n) {
            case 1 -> new String[]{"tip"};
            case 2 -> new String[]{"frustum", "tip"};
            default -> new String[]{"base", "frustum", "tip"};
        };
        for (int i = 0; i < parties.length; i++) {
            m.poserSiVide(x, y - i, z, "pointed_dripstone[thickness=" + parties[i]
                    + ",vertical_direction=down,waterlogged=false]");
        }
    }

    /** Une liane à baies lumineuses qui pend sous (x, y + 1, z). */
    public static void liane(Maquette m, int x, int y, int z, int longueur) {
        for (int i = 0; i < longueur; i++) {
            boolean bout = i == longueur - 1;
            boolean baies = (x + z + i) % 2 == 0;
            m.poserSiVide(x, y - i, z, bout ? "cave_vines[age=25,berries=" + baies + "]"
                    : "cave_vines_plant[berries=" + baies + "]");
        }
    }

    /** Une forme ronde de rayon {@code rayon} au bord irrégulier (bruit de {@code bosses} blocs au plus). */
    public static Forme ronde(Bruit b, double cx, double cz, double rayon, double bosses) {
        return (x, z) -> {
            double dx = x + 0.5 - cx;
            double dz = z + 0.5 - cz;
            double a = Math.atan2(dz, dx);
            double r = rayon + (b.lisse(Math.cos(a) * 9 + cx, Math.sin(a) * 9 + cz, 4.0) - 0.5) * 2 * bosses;
            return r - Math.sqrt(dx * dx + dz * dz);
        };
    }

    /**
     * Un carré aux coins arrondis (de {@code minX, minZ} à {@code maxX, maxZ}, inclus) entouré d'un rebord de
     * {@code rebord} blocs au bord irrégulier.
     */
    public static Forme carree(Bruit b, int minX, int minZ, int maxX, int maxZ, double rebord, double bosses) {
        return (x, z) -> {
            double ox = x < minX ? minX - x : x > maxX ? x - maxX : 0;
            double oz = z < minZ ? minZ - z : z > maxZ ? z - maxZ : 0;
            double dehors = Math.sqrt(ox * ox + oz * oz);
            double ix = Math.min(x - minX, maxX - x);
            double iz = Math.min(z - minZ, maxZ - z);
            double r = rebord + b.lisse(x, z, 4.0) * bosses;
            if (dehors > 0) {
                return r - dehors;
            }
            return r + Math.min(ix, iz);
        };
    }
}
