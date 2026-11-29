package fr.leqg.minijeux.monde.maquette;

/**
 * Des états de blocs tout faits pour dessiner une carte (logique pure) : escaliers tournés, dalles du haut ou du bas,
 * bûches couchées, lanternes suspendues, feuilles qui ne tombent jamais, portes, trappes, bougies allumées…
 * Les faces : « north », « south », « east », « west » (et « up », « down »).
 */
public final class Etats {

    private Etats() {
    }

    /** La face opposée. */
    public static String oppose(String face) {
        return switch (face) {
            case "north" -> "south";
            case "south" -> "north";
            case "east" -> "west";
            case "west" -> "east";
            case "up" -> "down";
            default -> "up";
        };
    }

    /** La face vers laquelle on regarde en allant de (dx, dz) (un seul des deux non nul). */
    public static String face(int dx, int dz) {
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0 ? "east" : "west";
        }
        return dz >= 0 ? "south" : "north";
    }

    /** Décalage x d'une face. */
    public static int dx(String face) {
        return switch (face) {
            case "east" -> 1;
            case "west" -> -1;
            default -> 0;
        };
    }

    /** Décalage z d'une face. */
    public static int dz(String face) {
        return switch (face) {
            case "south" -> 1;
            case "north" -> -1;
            default -> 0;
        };
    }

    /** Un escalier (« purpur_stairs ») dont la marche haute est du côté {@code facing}. */
    public static String escalier(String id, String facing, boolean renverse) {
        return id + "[facing=" + facing + ",half=" + (renverse ? "top" : "bottom") + ",shape=straight,waterlogged=false]";
    }

    /** Une dalle : « bottom », « top » ou « double ». */
    public static String dalle(String id, String type) {
        return id + "[type=" + type + ",waterlogged=false]";
    }

    /** Une bûche ou un pilier selon un axe (« x », « y », « z »). */
    public static String axe(String id, char axe) {
        return id + "[axis=" + axe + "]";
    }

    public static String lanterne(String id, boolean suspendue) {
        return id + "[hanging=" + suspendue + ",waterlogged=false]";
    }

    /** Des feuilles qui ne tombent jamais. */
    public static String feuilles(String id) {
        return id + "[distance=1,persistent=true,waterlogged=false]";
    }

    public static String trappe(String id, String facing, boolean haut, boolean ouverte) {
        return id + "[facing=" + facing + ",half=" + (haut ? "top" : "bottom") + ",open=" + ouverte
                + ",powered=false,waterlogged=false]";
    }

    /** Une moitié de porte. */
    public static String porte(String id, String facing, boolean haut, boolean charniereDroite, boolean ouverte) {
        return id + "[facing=" + facing + ",half=" + (haut ? "upper" : "lower") + ",hinge="
                + (charniereDroite ? "right" : "left") + ",open=" + ouverte + ",powered=false]";
    }

    /** Une moitié de fleur haute (lilas, pivoine, rosier…) ou de grande herbe. */
    public static String fleurHaute(String id, boolean haut) {
        return id + "[half=" + (haut ? "upper" : "lower") + "]";
    }

    public static String bougies(String id, int n, boolean allumees) {
        return id + "[candles=" + Math.max(1, Math.min(4, n)) + ",lit=" + allumees + ",waterlogged=false]";
    }

    public static String feuDeCamp(boolean allume, String facing) {
        return "campfire[facing=" + facing + ",lit=" + allume + ",signal_fire=false,waterlogged=false]";
    }

    /** Une bannière posée au sol, tournée de 0 à 15 (0 : regarde vers le sud). */
    public static String banniere(String couleur, int rotation) {
        return couleur + "_banner[rotation=" + Math.floorMod(rotation, 16) + "]";
    }

    /** Une bannière accrochée à un mur, tournée vers {@code facing}. */
    public static String banniereMurale(String couleur, String facing) {
        return couleur + "_wall_banner[facing=" + facing + "]";
    }

    public static String torcheMurale(String id, String facing) {
        return id + "[facing=" + facing + "]";
    }

    /** Une tige (barre de l'End, paratonnerre) tournée vers {@code facing}. */
    public static String tige(String id, String facing) {
        return id + "[facing=" + facing + (id.contains("lightning_rod") ? ",powered=false,waterlogged=false" : "") + "]";
    }

    public static String chaine(String id, char axe) {
        return id + "[axis=" + axe + ",waterlogged=false]";
    }

    /** Un bloc qui regarde vers {@code facing} (fourneau, tonneau, tête…). */
    public static String tourne(String id, String facing) {
        return id + "[facing=" + facing + "]";
    }
}
