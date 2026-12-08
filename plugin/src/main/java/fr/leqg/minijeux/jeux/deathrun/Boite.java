package fr.leqg.minijeux.jeux.deathrun;

/** Un pavé de l'espace (coordonnées réelles, bornes incluses) : là où les coureurs, ou le piégeur, ont le droit d'être. */
public record Boite(double x1, double y1, double z1, double x2, double y2, double z2) {

    public boolean dedans(double x, double y, double z) {
        return x >= x1 && x <= x2 && y >= y1 && y <= y2 && z >= z1 && z <= z2;
    }
}
