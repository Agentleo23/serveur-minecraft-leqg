package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.minijeux.monde.maquette.Maquette;
import org.jetbrains.annotations.Nullable;

/**
 * Un repère pour dessiner une pièce (maison, igloo, ruine) une seule fois et la poser tournée vers le centre de la
 * carte (logique pure) : {@code u} va vers la droite, {@code v} vers l'avant, {@code y} vers le haut ; l'origine est en
 * {@code (ox, oy, oz)}. Dans les états de blocs, {@code {avant}}, {@code {arriere}}, {@code {gauche}}, {@code {droite}}
 * deviennent les points cardinaux du monde, {@code {axeU}} et {@code {axeV}} les axes x ou z.
 *
 * @param rot vers où regarde l'avant : 0 nord (-z), 1 est (+x), 2 sud (+z), 3 ouest (-x)
 */
record Rep(Maquette m, int ox, int oy, int oz, int rot) {

    private static final String[] CARDINAUX = {"north", "east", "south", "west"};

    Rep {
        rot = Math.floorMod(rot, 4);
    }

    /** L'orientation dont l'avant regarde le plus vers ce point (dx, dz depuis l'origine). */
    static int vers(double dx, double dz) {
        if (Math.abs(dx) > Math.abs(dz)) {
            return dx > 0 ? 1 : 3;
        }
        return dz > 0 ? 2 : 0;
    }

    int x(int u, int v) {
        return switch (rot) {
            case 0 -> ox + u;
            case 1 -> ox + v;
            case 2 -> ox - u;
            default -> ox - v;
        };
    }

    int z(int u, int v) {
        return switch (rot) {
            case 0 -> oz - v;
            case 1 -> oz + u;
            case 2 -> oz + v;
            default -> oz - u;
        };
    }

    /** Le point cardinal d'une direction du repère (0 avant, 1 droite, 2 arrière, 3 gauche). */
    String cardinal(int dir) {
        return CARDINAUX[Math.floorMod(rot + dir, 4)];
    }

    String etat(String etat) {
        if (etat.indexOf('{') < 0) {
            return etat;
        }
        return etat.replace("{avant}", cardinal(0))
                .replace("{droite}", cardinal(1))
                .replace("{arriere}", cardinal(2))
                .replace("{gauche}", cardinal(3))
                .replace("{axeU}", rot % 2 == 0 ? "x" : "z")
                .replace("{axeV}", rot % 2 == 0 ? "z" : "x");
    }

    void poser(int u, int y, int v, @Nullable String etat) {
        m.poser(x(u, v), oy + y, z(u, v), etat == null ? null : etat(etat));
    }

    void poserSiVide(int u, int y, int v, String etat) {
        m.poserSiVide(x(u, v), oy + y, z(u, v), etat(etat));
    }

    @Nullable String lire(int u, int y, int v) {
        return m.id(x(u, v), oy + y, z(u, v));
    }

    boolean vide(int u, int y, int v) {
        return m.vide(x(u, v), oy + y, z(u, v));
    }

    void remplir(int u1, int y1, int v1, int u2, int y2, int v2, @Nullable String etat) {
        for (int u = Math.min(u1, u2); u <= Math.max(u1, u2); u++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int v = Math.min(v1, v2); v <= Math.max(v1, v2); v++) {
                    poser(u, y, v, etat);
                }
            }
        }
    }

    /**
     * Une fondation sous le pavé (u1..u2, v1..v2) : chaque colonne est remplie de {@code etat} depuis {@code y - 1}
     * vers le bas jusqu'au premier bloc (au plus {@code max} blocs) ; et au-dessus, jusqu'à {@code hauteur}, tout est
     * dégagé (les collines ne traversent pas les maisons).
     */
    void fonder(int u1, int v1, int u2, int v2, int y, int hauteur, String etat, int max) {
        for (int u = Math.min(u1, u2); u <= Math.max(u1, u2); u++) {
            for (int v = Math.min(v1, v2); v <= Math.max(v1, v2); v++) {
                for (int k = 1; k <= max; k++) {
                    if (!vide(u, y - k, v)) {
                        String id = lire(u, y - k, v);
                        if (id != null && Socle.plein(id)) {
                            break;
                        }
                    }
                    poser(u, y - k, v, etat);
                }
                for (int yy = y; yy <= y + hauteur; yy++) {
                    poser(u, yy, v, null);
                }
            }
        }
    }

    /** Coordonnées du monde d'un point du repère : {x, y, z}. */
    int[] monde(int u, int y, int v) {
        return new int[]{x(u, v), oy + y, z(u, v)};
    }
}
