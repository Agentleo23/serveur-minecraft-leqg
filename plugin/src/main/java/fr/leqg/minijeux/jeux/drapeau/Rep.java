package fr.leqg.minijeux.jeux.drapeau;

import fr.leqg.minijeux.monde.maquette.Maquette;
import org.jetbrains.annotations.Nullable;

/**
 * Un repère pour dessiner une pièce (maison, tour, échoppe) une seule fois et la poser tournée (logique pure) :
 * {@code u} va vers la droite, {@code v} vers l'avant, {@code y} vers le haut ; l'origine est en {@code (ox, oy, oz)}.
 * Dans les états de blocs, {@code {avant}}, {@code {arriere}}, {@code {gauche}}, {@code {droite}} deviennent les points
 * cardinaux du monde, {@code {axeU}} et {@code {axeV}} les axes x ou z.
 *
 * @param rot vers où regarde l'avant : 0 nord (-z), 1 est (+x), 2 sud (+z), 3 ouest (-x)
 */
record Rep(Maquette m, int ox, int oy, int oz, int rot) {

    private static final String[] CARDINAUX = {"north", "east", "south", "west"};

    Rep {
        rot = Math.floorMod(rot, 4);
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
        if (etat.indexOf('{') < 0 || !etat.contains("{a") && !etat.contains("{d") && !etat.contains("{g")) {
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

    /** Les quatre murs d'un pavé. */
    void murs(int u1, int y1, int v1, int u2, int y2, int v2, String etat) {
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            for (int u = Math.min(u1, u2); u <= Math.max(u1, u2); u++) {
                poser(u, y, v1, etat);
                poser(u, y, v2, etat);
            }
            for (int v = Math.min(v1, v2); v <= Math.max(v1, v2); v++) {
                poser(u1, y, v, etat);
                poser(u2, y, v, etat);
            }
        }
    }
}
