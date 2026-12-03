package fr.leqg.survie;

/**
 * Direction du regard d'un joueur en français, à partir de son lacet (« yaw ») Minecraft : 0 = sud (+Z),
 * 90 = ouest (−X), 180 ou −180 = nord (−Z), −90 ou 270 = est (+X). Huit directions de 45° (logique pure, testée).
 */
public final class Directions {

    /** Dans l'ordre des lacets croissants à partir du sud (0°), par pas de 45°. */
    private static final String[] NAMES = {"Sud", "Sud-ouest", "Ouest", "Nord-ouest", "Nord", "Nord-est", "Est", "Sud-est"};
    private static final String[] SHORT = {"S", "SO", "O", "NO", "N", "NE", "E", "SE"};

    private Directions() {
    }

    /** Indice de 0 à 7 (0 = sud, 2 = ouest, 4 = nord, 6 = est) ; un lacet non fini donne le sud. */
    static int index(float yaw) {
        if (!Float.isFinite(yaw)) {
            return 0;
        }
        double y = yaw % 360.0;
        if (y < 0) {
            y += 360.0;
        }
        return (int) Math.floor((y + 22.5) / 45.0) % 8;
    }

    /** La direction du regard en français (« Nord-est »), pour la fiche des admins (Discord). */
    public static String regard(float yaw) {
        return name(index(yaw));
    }

    /** « Nord », « Nord-est »… */
    static String name(int index) {
        return NAMES[Math.floorMod(index, 8)];
    }

    /** « N », « NE », « E », « SE », « S », « SO », « O », « NO ». */
    static String abbreviation(int index) {
        return SHORT[Math.floorMod(index, 8)];
    }
}
