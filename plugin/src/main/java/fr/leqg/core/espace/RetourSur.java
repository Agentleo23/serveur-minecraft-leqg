package fr.leqg.core.espace;

/**
 * Où remettre un joueur qui revient des mini-jeux (logique pure, testée sur de faux mondes) : exactement là où il
 * est parti, sauf si l'endroit est devenu bouché ou dangereux pendant son absence (quelqu'un a construit là, de la
 * lave a coulé, du feu, de la neige poudreuse, un cactus…) ou si le sol a disparu sous ses pieds (s'il ne volait pas).
 * Alors : le premier endroit sûr juste en dessous (8 blocs au plus, pour un sol creusé), puis juste à côté à peu près
 * à la même hauteur (4 blocs autour au plus), puis en montant, puis sur le bloc le plus haut de la colonne, et en
 * dernier recours le point d'apparition du monde.
 */
public final class RetourSur {

    /** Ce que la logique sait d'un bloc. */
    public enum Bloc {
        /** On peut s'y tenir (air, herbe haute, fleur, panneau…). */
        LIBRE,
        /** Un sol (on peut se tenir dessus). */
        SOLIDE,
        /** De l'eau : on y tient, mais ce n'est pas un sol. */
        EAU,
        /** Lave, feu, neige poudreuse, cactus, magma, baies, rose du Wither… : jamais à la tête ni aux pieds. */
        DANGER
    }

    /** Un monde vu par la logique. */
    public interface Monde {
        int minY();

        /** Hauteur maximale (exclue). */
        int maxY();

        Bloc bloc(int x, int y, int z);

        /** y du bloc solide le plus haut de la colonne, ou {@code minY() - 1} s'il n'y en a pas. */
        int plusHaut(int x, int z);

        /**
         * L'endroit exact est-il sûr ? Par défaut d'après les blocs entiers ; le vrai monde le vérifie avec la vraie
         * boîte du joueur (une dalle, un tapis ou de la neige sous les pieds ne sont pas un « bloc bouché »).
         */
        default boolean exactSur(double x, double y, double z, boolean besoinDuSol) {
            int bx = (int) Math.floor(x);
            int by = (int) Math.floor(y);
            int bz = (int) Math.floor(z);
            return by >= minY() && by + 1 < maxY() && peutSeTenir(this, bx, by, bz)
                    && (!besoinDuSol || porte(this, bx, by, bz));
        }
    }

    /** Le lieu choisi (les mêmes x/z, à une hauteur sûre), ou {@code spawn} si rien n'allait. */
    public record Choix(double x, double y, double z, Raison raison) {
    }

    public enum Raison {
        /** L'endroit exact du départ. */
        EXACT,
        /** Juste en dessous (le sol avait disparu). */
        EN_DESSOUS,
        /** Juste à côté, à peu près à la même hauteur. */
        PROCHE,
        /** Plus haut (l'endroit était bouché ou dangereux). */
        AU_DESSUS,
        /** Sur le bloc le plus haut de la colonne. */
        SOMMET,
        /** Rien de sûr dans la colonne : le point d'apparition du monde. */
        APPARITION
    }

    private static final int DESCENTE_MAX = 8;
    /** Distance (en blocs) des colonnes voisines essayées. */
    static final int RAYON_VOISINS = 4;
    /** Écart de hauteur permis dans une colonne voisine. */
    static final int HAUTEUR_VOISINS = 4;

    private RetourSur() {
    }

    /**
     * @param besoinDuSol le joueur ne volait pas (sans sol, il tomberait)
     * @param spawnX      point d'apparition du monde (dernier recours)
     */
    public static Choix choisir(Monde m, double x, double y, double z, boolean besoinDuSol,
                                double spawnX, double spawnY, double spawnZ) {
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        if (m.exactSur(x, y, z, besoinDuSol)) {
            return new Choix(x, y, z, Raison.EXACT);
        }
        // le sol a disparu (creusé) : le premier endroit sûr juste en dessous
        if (besoinDuSol && by >= m.minY() && by + 1 < m.maxY() && peutSeTenir(m, bx, by, bz)) {
            for (int dy = 1; dy <= DESCENTE_MAX && by - dy >= m.minY(); dy++) {
                int yy = by - dy;
                if (peutSeTenir(m, bx, yy, bz) && porte(m, bx, yy, bz)) {
                    return new Choix(x, yy, z, Raison.EN_DESSOUS);
                }
                if (!libreOuEau(m.bloc(bx, yy, bz))) {
                    break; // un bloc dangereux ou solide bouche la descente
                }
            }
        }
        // à côté, à peu près à la même hauteur (en tournant autour du point de départ, de plus en plus loin)
        for (int r = 1; r <= RAYON_VOISINS; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue; // seulement l'anneau de rayon r
                    }
                    for (int dy = 0; dy <= HAUTEUR_VOISINS; dy++) {
                        for (int yy : dy == 0 ? new int[]{by} : new int[]{by + dy, by - dy}) {
                            if (yy - 1 >= m.minY() && yy + 1 < m.maxY() && peutSeTenir(m, bx + dx, yy, bz + dz)
                                    && m.bloc(bx + dx, yy - 1, bz + dz) == Bloc.SOLIDE) {
                                return new Choix(x + dx, yy, z + dz, Raison.PROCHE);
                            }
                        }
                    }
                }
            }
        }
        // en montant : deux blocs libres au-dessus d'un sol
        for (int yy = Math.max(by + 1, m.minY() + 1); yy + 1 < m.maxY(); yy++) {
            if (peutSeTenir(m, bx, yy, bz) && m.bloc(bx, yy - 1, bz) == Bloc.SOLIDE) {
                return new Choix(x, yy, z, Raison.AU_DESSUS);
            }
        }
        int top = m.plusHaut(bx, bz);
        if (top >= m.minY() && top + 2 < m.maxY() && peutSeTenir(m, bx, top + 1, bz)) {
            return new Choix(x, top + 1, z, Raison.SOMMET);
        }
        return new Choix(spawnX, spawnY, spawnZ, Raison.APPARITION);
    }

    /** Pieds et tête libres (ou dans l'eau), rien de dangereux. */
    static boolean peutSeTenir(Monde m, int x, int y, int z) {
        return libreOuEau(m.bloc(x, y, z)) && libreOuEau(m.bloc(x, y + 1, z));
    }

    /** Quelque chose porte le joueur : un sol sous ses pieds, ou de l'eau. */
    static boolean porte(Monde m, int x, int y, int z) {
        Bloc pieds = m.bloc(x, y, z);
        if (pieds == Bloc.EAU) {
            return true;
        }
        return y - 1 >= m.minY() && m.bloc(x, y - 1, z) == Bloc.SOLIDE;
    }

    private static boolean libreOuEau(Bloc b) {
        return b == Bloc.LIBRE || b == Bloc.EAU;
    }
}
