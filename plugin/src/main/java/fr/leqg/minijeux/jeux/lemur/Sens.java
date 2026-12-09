package fr.leqg.minijeux.jeux.lemur;

/**
 * D'où vient le mur (logique pure, testée). Le plateau est un carré de blocs de -h à h (en x et en z) ; le mur avance
 * le long d'un axe et ses colonnes sont rangées de gauche à droite pour les joueurs qui le regardent arriver (les
 * lettres se lisent dans le bon sens).
 */
public enum Sens {

    /** Vient du nord (z négatif), avance vers le sud. */
    NORD(0, 1),
    /** Vient de l'est (x positif), avance vers l'ouest. */
    EST(-1, 0),
    /** Vient du sud, avance vers le nord. */
    SUD(0, -1),
    /** Vient de l'ouest, avance vers l'est. */
    OUEST(1, 0);

    private final int mx;
    private final int mz;

    Sens(int mx, int mz) {
        this.mx = mx;
        this.mz = mz;
    }

    /** Le pas du mur en x (−1, 0 ou 1). */
    public int mx() {
        return mx;
    }

    public int mz() {
        return mz;
    }

    /** Le mur avance le long de l'axe x ? (Sinon, le long de z.) */
    public boolean selonX() {
        return mx != 0;
    }

    /** Le signe de l'avance sur son axe. */
    public int signe() {
        return mx + mz;
    }

    /** Où il faut regarder pour voir le mur arriver (lacet Minecraft : 180 = vers le nord). */
    public float lacetFace() {
        return switch (this) {
            case NORD -> 180f;
            case SUD -> 0f;
            case EST -> -90f;
            case OUEST -> 90f;
        };
    }

    /**
     * La coordonnée de bloc (x pour un mur qui avance selon z, z sinon) de la colonne {@code i} d'un mur de
     * {@code h * 2 + 3} colonnes.
     */
    public int bloc(int i, int h) {
        return switch (this) {
            case NORD, EST -> i - h - 1;
            case SUD, OUEST -> h + 1 - i;
        };
    }

    /** Où est un point en travers du mur, en colonnes (la colonne i va de i à i + 1). */
    public double colonne(double x, double z, int h) {
        double t = selonX() ? z : x;
        return switch (this) {
            case NORD, EST -> t + h + 1;
            case SUD, OUEST -> h + 2 - t;
        };
    }

    /** La coordonnée d'un point le long de l'axe du mur. */
    public double le(double x, double z) {
        return selonX() ? x : z;
    }

    /** Le milieu du mur au départ : {@code approche} blocs avant le bord du plateau. */
    public double depart(int h, int approche) {
        return signe() > 0 ? -h - approche - 0.5 : h + 1 + approche + 0.5;
    }

    /** Le milieu du mur à la fin : {@code apres} blocs derrière l'autre bord du plateau. */
    public double arrivee(int h, int apres) {
        return signe() > 0 ? h + 1 + apres + 0.5 : -h - apres - 0.5;
    }

    /** Le milieu du mur arrive au bord du plateau (il va toucher la première rangée). */
    public double bordProche(int h) {
        return signe() > 0 ? -h - 0.5 : h + 1.5;
    }

    /** Le milieu du mur a passé l'autre bord du plateau. */
    public double bordLoin(int h) {
        return signe() > 0 ? h + 1.5 : -h - 0.5;
    }

    /** La distance parcourue depuis le départ jusqu'à ce point de l'axe. */
    public double parcouru(double depart, double ici) {
        return (ici - depart) * signe();
    }
}
