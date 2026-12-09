package fr.leqg.minijeux.jeux.parkour;

/** Un pavé de l'espace (coordonnées réelles, bornes incluses). */
public record Zone(double x1, double y1, double z1, double x2, double y2, double z2) {

    public Zone {
        if (x2 < x1 || y2 < y1 || z2 < z1) {
            throw new IllegalArgumentException("zone à l'envers");
        }
    }

    public boolean dedans(double x, double y, double z) {
        return x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
    }

    /** Les pieds dans la zone, en tenant compte de la largeur du joueur (sa boîte touche la zone). */
    public boolean touche(double x, double y, double z) {
        double m = Physique.DEMI_LARGEUR;
        return x + m >= x1 && x - m <= x2 && z + m >= z1 && z - m <= z2 && y + 1.8 >= y1 && y <= y2;
    }
}
