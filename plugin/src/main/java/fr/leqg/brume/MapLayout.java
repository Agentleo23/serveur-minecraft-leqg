package fr.leqg.brume;

/**
 * Disposition de la carte de la Brume (inventaire de 54 cases).
 *
 * <pre>
 *  Rangées 1 à 5 (cases 0..44) : grille 9 × 5 de chunks, nord en haut, est à droite,
 *                                 le chunk central (case 22) = centre de la carte.
 *  Rangée 6 (cases 45..53)     : Lueurs | · | ◀ Ouest | ▲ Nord | ⌖ Recentrer | ▼ Sud | ▶ Est | Légende | ✖ Fermer
 * </pre>
 */
public final class MapLayout {

    public static final int COLS = 9;
    public static final int ROWS = 5;
    public static final int SIZE = 54;
    public static final int GRID_SLOTS = COLS * ROWS;

    public static final int SLOT_LUEURS = 45;
    public static final int SLOT_FILLER = 46;
    public static final int SLOT_WEST = 47;
    public static final int SLOT_NORTH = 48;
    public static final int SLOT_CENTER = 49;
    public static final int SLOT_SOUTH = 50;
    public static final int SLOT_EAST = 51;
    public static final int SLOT_LEGEND = 52;
    public static final int SLOT_CLOSE = 53;

    private static final int HALF_COLS = COLS / 2;
    private static final int HALF_ROWS = ROWS / 2;

    private MapLayout() {
    }

    public static boolean isGrid(int slot) {
        return slot >= 0 && slot < GRID_SLOTS;
    }

    /** Décalage est-ouest (en chunks) de la case par rapport au centre de la carte. */
    public static int dx(int slot) {
        return slot % COLS - HALF_COLS;
    }

    /** Décalage nord-sud (en chunks, + = sud) de la case par rapport au centre de la carte. */
    public static int dz(int slot) {
        return slot / COLS - HALF_ROWS;
    }

    /** Case correspondant à un décalage, ou -1 s'il sort de la grille. */
    public static int slot(int dx, int dz) {
        int col = dx + HALF_COLS;
        int row = dz + HALF_ROWS;
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) {
            return -1;
        }
        return row * COLS + col;
    }
}
