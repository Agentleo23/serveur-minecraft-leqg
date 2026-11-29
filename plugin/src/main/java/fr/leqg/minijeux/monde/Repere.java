package fr.leqg.minijeux.monde;

import org.jetbrains.annotations.Nullable;

/**
 * Un repère pour dessiner une pièce d'architecture une seule fois et la poser dans les quatre orientations (logique
 * pure, testée) : {@code u} va vers la droite, {@code v} vers l'avant, {@code y} vers le haut ; l'origine est en
 * {@code (ox, oy, oz)}. Dans les états de blocs, {@code {avant}}, {@code {arriere}}, {@code {gauche}},
 * {@code {droite}} deviennent les points cardinaux du monde, {@code {axeU}} et {@code {axeV}} les axes x ou z, et
 * {@code {banniere}} la rotation d'une bannière posée qui regarde vers l'avant.
 *
 * @param rot vers où regarde l'avant : 0 nord (-z), 1 est (+x), 2 sud (+z), 3 ouest (-x)
 */
public record Repere(Toile toile, int ox, int oy, int oz, int rot) {

    private static final String[] CARDINAUX = {"north", "east", "south", "west"};
    /** Rotation d'une bannière posée qui regarde vers le nord, l'est, le sud, l'ouest. */
    private static final int[] BANNIERE = {8, 12, 0, 4};

    public Repere {
        rot = Math.floorMod(rot, 4);
    }

    /** L'orientation dont l'avant regarde le plus vers ce point (dx, dz depuis l'origine). */
    public static int versLePoint(double dx, double dz) {
        if (Math.abs(dx) > Math.abs(dz)) {
            return dx > 0 ? 1 : 3;
        }
        return dz > 0 ? 2 : 0;
    }

    public int x(int u, int v) {
        return switch (rot) {
            case 0 -> ox + u;
            case 1 -> ox + v;
            case 2 -> ox - u;
            default -> ox - v;
        };
    }

    public int z(int u, int v) {
        return switch (rot) {
            case 0 -> oz - v;
            case 1 -> oz + u;
            case 2 -> oz + v;
            default -> oz - u;
        };
    }

    /** Le point cardinal du monde d'une direction du repère (0 avant, 1 droite, 2 arrière, 3 gauche). */
    public String cardinal(int dir) {
        return CARDINAUX[Math.floorMod(rot + dir, 4)];
    }

    /** L'état d'un bloc avec ses directions du repère remplacées par celles du monde. */
    public String etat(String etat) {
        if (etat.indexOf('{') < 0) {
            return etat;
        }
        return etat.replace("{avant}", cardinal(0))
                .replace("{droite}", cardinal(1))
                .replace("{arriere}", cardinal(2))
                .replace("{gauche}", cardinal(3))
                .replace("{axeU}", rot % 2 == 0 ? "x" : "z")
                .replace("{axeV}", rot % 2 == 0 ? "z" : "x")
                .replace("{banniere}", Integer.toString(BANNIERE[rot]));
    }

    public void poser(int u, int y, int v, @Nullable String etat) {
        toile.poser(x(u, v), oy + y, z(u, v), etat == null ? null : etat(etat));
    }

    public void poserSiVide(int u, int y, int v, String etat) {
        toile.poserSiVide(x(u, v), oy + y, z(u, v), etat(etat));
    }

    public @Nullable String lire(int u, int y, int v) {
        return toile.etat(x(u, v), oy + y, z(u, v));
    }

    /** Remplit une boîte du repère (bornes incluses). */
    public void remplir(int u1, int y1, int v1, int u2, int y2, int v2, @Nullable String etat) {
        for (int u = Math.min(u1, u2); u <= Math.max(u1, u2); u++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int v = Math.min(v1, v2); v <= Math.max(v1, v2); v++) {
                    poser(u, y, v, etat);
                }
            }
        }
    }

    /** Un point du repère dans le monde, au milieu du bloc : {x, y, z}. */
    public double[] milieu(int u, int y, int v) {
        return new double[]{x(u, v) + 0.5, oy + y, z(u, v) + 0.5};
    }

    /** Le lacet (yaw) de Minecraft d'un regard vers l'avant du repère. */
    public float lacetAvant() {
        return switch (rot) {
            case 0 -> 180f;
            case 1 -> -90f;
            case 2 -> 0f;
            default -> 90f;
        };
    }
}
