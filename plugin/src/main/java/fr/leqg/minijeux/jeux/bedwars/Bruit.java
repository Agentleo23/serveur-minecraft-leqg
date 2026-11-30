package fr.leqg.minijeux.jeux.bedwars;

/**
 * Un bruit lisse et reproductible (logique pure) pour donner un air naturel aux îles : des couches et des veines qui
 * ondulent doucement au lieu d'un mélange de blocs au hasard. La même graine donne toujours la même carte. (Même
 * méthode que le bruit des cartes du Build Battle : les deux jeux ont le même style d'îles.)
 */
final class Bruit {

    private final long graine;

    Bruit(long graine) {
        this.graine = graine;
    }

    /** Un nombre de 0 à 1 tiré de la position (sans lissage). */
    double hasard(int x, int y, int z) {
        long h = graine * 0x9E3779B97F4A7C15L;
        h ^= x * 0xC2B2AE3D27D4EB4FL;
        h = Long.rotateLeft(h, 27) * 0x165667B19E3779F9L;
        h ^= y * 0x27D4EB2F165667C5L;
        h = Long.rotateLeft(h, 31) * 0x9E3779B97F4A7C15L;
        h ^= z * 0x85EBCA77C2B2AE63L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h >>> 11) * 0x1.0p-53;
    }

    /** Bruit de valeur lissé, de 0 à 1, à l'échelle {@code taille} (blocs). */
    double lisse(double x, double z, double taille) {
        double fx = x / taille;
        double fz = z / taille;
        int x0 = (int) Math.floor(fx);
        int z0 = (int) Math.floor(fz);
        double tx = adoucir(fx - x0);
        double tz = adoucir(fz - z0);
        double a = hasard(x0, 0, z0);
        double b = hasard(x0 + 1, 0, z0);
        double c = hasard(x0, 0, z0 + 1);
        double d = hasard(x0 + 1, 0, z0 + 1);
        double ab = a + (b - a) * tx;
        double cd = c + (d - c) * tx;
        return ab + (cd - ab) * tz;
    }

    private static double adoucir(double t) {
        return t * t * (3 - 2 * t);
    }
}
