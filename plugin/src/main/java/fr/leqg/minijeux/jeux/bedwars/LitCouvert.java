package fr.leqg.minijeux.jeux.bedwars;

/**
 * Un lit entièrement couvert (chaque face de ses deux moitiés collée à un bloc plein) ne se casse pas : dans
 * Minecraft, on ne vise pas à travers les blocs, donc seul un client trafiqué pourrait le casser « à travers » la
 * laine. Le serveur ne le vérifie pas de lui-même, d'où ce contrôle (logique pure, testée).
 */
final class LitCouvert {

    /** Les six directions. */
    private static final int[][] DIRECTIONS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** Le monde vu par le contrôle. */
    @FunctionalInterface
    interface Monde {
        /**
         * Le bloc en (x, y, z) a-t-il une face pleine (entière, opaque ou en verre) tournée vers le lit, c'est-à-dire
         * dans la direction (dx, dy, dz) ?
         */
        boolean facePleine(int x, int y, int z, int dx, int dy, int dz);
    }

    private LitCouvert() {
    }

    /** Vrai si aucune face des deux moitiés du lit n'est visible (toutes touchent un bloc plein, sauf entre elles). */
    static boolean couvert(CarteQG.Bloc tete, CarteQG.Bloc pied, Monde monde) {
        return moitieCouverte(tete, pied, monde) && moitieCouverte(pied, tete, monde);
    }

    private static boolean moitieCouverte(CarteQG.Bloc m, CarteQG.Bloc autre, Monde monde) {
        for (int[] d : DIRECTIONS) {
            int x = m.x() + d[0];
            int y = m.y() + d[1];
            int z = m.z() + d[2];
            if (x == autre.x() && y == autre.y() && z == autre.z()) {
                continue;
            }
            if (!monde.facePleine(x, y, z, -d[0], -d[1], -d[2])) {
                return false;
            }
        }
        return true;
    }
}
