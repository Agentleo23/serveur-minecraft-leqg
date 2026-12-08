package fr.leqg.minijeux.jeux.lemur;

/**
 * Une case du mur (1 bloc de large, 1 bloc de haut) : pleine, vide (le trou), ou à moitié pleine. Une case « bas »
 * garde une demi-dalle en bas (il faut sauter par-dessus quand le mur passe) ; une case « haut » garde une demi-dalle
 * en haut (il faut s'accroupir pour passer dessous).
 */
public enum Cellule {

    PLEIN(0.0, 1.0),
    VIDE(0.0, 0.0),
    BAS(0.0, 0.5),
    HAUT(0.5, 1.0);

    private final double bas;
    private final double haut;

    Cellule(double bas, double haut) {
        this.bas = bas;
        this.haut = haut;
    }

    /** Le bas de la partie pleine, dans la case (de 0 à 1). */
    public double bas() {
        return bas;
    }

    /** Le haut de la partie pleine, dans la case (de 0 à 1) ; égal au bas pour une case vide. */
    public double haut() {
        return haut;
    }

    public boolean vide() {
        return this == VIDE;
    }

    /** « o » vide, « b » demi-dalle en bas, « t » demi-dalle en haut, tout le reste plein. */
    static Cellule lire(char c) {
        return switch (c) {
            case 'o' -> VIDE;
            case 'b' -> BAS;
            case 't' -> HAUT;
            default -> PLEIN;
        };
    }
}
