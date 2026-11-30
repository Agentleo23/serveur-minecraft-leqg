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
     * Dessine l'île dans la boîte (x1, z1) – (x2, z2), sans lèvre (voir l'autre {@code dessiner}).
     *
     * @param profondeur profondeur maximale de la pointe
     * @param pente      blocs de profondeur gagnés par bloc vers l'intérieur
     */
    public static void dessiner(Maquette m, Bruit bruit, Forme forme, int x1, int z1, int x2, int z2, int sol,
                                int profondeur, double pente) {
        dessiner(m, bruit, forme, x1, z1, x2, z2, sol, profondeur, pente, false);
    }

    /**
     * Dessine l'île dans la boîte (x1, z1) – (x2, z2). Aucune fleur de spores (leurs particules coûtent cher aux
     * petits PC) : l'appelant en pose quelques-unes s'il en veut.
     *
     * @param profondeur profondeur maximale de la pointe
     * @param pente      blocs de profondeur gagnés par bloc vers l'intérieur
     * @param levre      le bord du dessus déborde d'un bloc (de l'herbe sans rien dessous, un peu de mousse au ras
     *                   du bord) et des rideaux de lianes pendent le long des falaises
     */
    public static void dessiner(Maquette m, Bruit bruit, Forme forme, int x1, int z1, int x2, int z2, int sol,
                                int profondeur, double pente, boolean levre) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                double d = forme.dedans(x, z);
                if (d < 0) {
                    continue;
                }
                // dessus : de l'herbe si l'appelant n'a rien posé
                m.poserSiVide(x, sol, z, "grass_block[snowy=false]");
                if (levre && d < 1) {
                    // la lèvre : rien dessous, un rideau de lianes le long de la falaise, de la mousse au bord
                    double h = bruit.hasard(x, 13, z);
                    if (h < 0.55) {
                        liane(m, x, sol - 1, z, 2 + (int) (bruit.hasard(z, 17, x) * 5), 4);
                    }
                    if (bruit.hasard(x, 19, z) < 0.4 && m.est(x, sol, z, "grass_block") && m.vide(x, sol + 1, z)) {
                        m.poser(x, sol + 1, z, "moss_carpet");
                    }
                    continue;
                }
                double dd = levre ? d - 1 : d;
                double n = bruit.lisse(x, z, 5.0);
                int prof = (int) Math.min(profondeur, 2 + dd * pente + n * 4 + bruit.hasard(x, 7, z) * 1.5);
                for (int k = 1; k <= prof; k++) {
                    int y = sol - k;
                    m.poser(x, y, z, roche(bruit, x, y, z, k, prof, dd));
                }
                int bas = sol - prof - 1;
                // sous la pointe : stalactites, lianes à baies lumineuses
                double h = bruit.hasard(x, bas, z);
                if (dd > 2 && h < 0.05) {
                    stalactite(m, x, bas, z, 1 + (int) (bruit.hasard(z, bas, x) * 3));
                } else if (dd < 6 && dd > 0.5 && h < 0.11) {
                    liane(m, x, bas, z, 2 + (int) (bruit.hasard(x, 3, z) * 4));
                }
                // sous le rebord : des racines qui pendent
                if (dd < 1.5 && bruit.hasard(x, 11, z) < 0.35) {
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

    /** Une liane à baies lumineuses (un bloc sur deux) qui pend sous (x, y + 1, z). */
    public static void liane(Maquette m, int x, int y, int z, int longueur) {
        liane(m, x, y, z, longueur, 2);
    }

    /** Une liane qui pend sous (x, y + 1, z), avec des baies lumineuses un bloc sur {@code baiesTous}. */
    public static void liane(Maquette m, int x, int y, int z, int longueur, int baiesTous) {
        for (int i = 0; i < longueur; i++) {
            boolean bout = i == longueur - 1;
            boolean baies = Math.floorMod(x + z + i, Math.max(1, baiesTous)) == 0;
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
     * Un carré aux coins bien arrondis, au bord organique (logique pure) : le carré de demi-côté {@code demi} autour de
     * (cx, cz), aux coins de rayon {@code coin}, est toujours plein (le bruit ne fait qu'ajouter) ; un petit bruit
     * ({@code bosses} blocs au plus) le rend irrégulier, et de grands lobes (bruit à l'échelle de 10 blocs,
     * {@code lobes} blocs au plus) le prolongent, seulement du côté (ux, uz) : ni vers le centre de la carte, ni vers
     * les voisins.
     */
    public static Forme arrondie(Bruit b, double cx, double cz, double demi, double coin, double bosses, double lobes,
                                 double ux, double uz) {
        return (x, z) -> {
            double px = x + 0.5 - cx;
            double pz = z + 0.5 - cz;
            double qx = Math.abs(px) - (demi - coin);
            double qz = Math.abs(pz) - (demi - coin);
            double dehors = Math.hypot(Math.max(qx, 0), Math.max(qz, 0)) + Math.min(Math.max(qx, qz), 0) - coin;
            double r = b.lisse(x, z, 4.0) * bosses;
            double len = Math.hypot(px, pz);
            double w = len < 1e-9 ? 0 : Math.max(0, (px * ux + pz * uz) / len);
            // le bruit des lobes ne dépend que de la direction depuis le centre : chaque lobe part du bord, jamais un
            // îlot détaché plus loin
            double a = Math.atan2(pz, px);
            double n = b.lisse(Math.cos(a) * 24 + 913, Math.sin(a) * 24 - 377, 10.0);
            double lobe = lobes * Math.pow(w, 1.5) * Math.max(0, Math.min(1, (n - 0.3) / 0.45));
            return r + lobe - dehors;
        };
    }

    /** Plusieurs formes réunies (une colonne est dedans si elle est dans l'une d'elles). */
    public static Forme union(Forme... formes) {
        return (x, z) -> {
            double d = Double.NEGATIVE_INFINITY;
            for (Forme f : formes) {
                d = Math.max(d, f.dedans(x, z));
            }
            return d;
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
