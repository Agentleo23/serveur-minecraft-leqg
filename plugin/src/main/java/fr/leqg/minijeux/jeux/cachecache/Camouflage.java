package fr.leqg.minijeux.jeux.cachecache;

/**
 * Le camouflage d'un cacheur (logique pure, testée) : immobile assez longtemps à la même place, sur une case libre posée
 * sur un vrai sol, il devient un vrai bloc aligné sur la grille ; dès qu'il bouge, il redevient un bloc mobile qui le
 * suit. Tourner la tête ne compte pas. Thread principal (appelé à chaque tick).
 */
public final class Camouflage {

    /** Ce qui change à ce tick. */
    public enum Changement { RIEN, SOLIDE, MOBILE }

    /** Au-delà de cette distance (au carré, à l'horizontale) depuis le point d'arrêt, il a bougé. */
    static final double BOUGE2 = 0.12 * 0.12;
    /** Un saut ou une chute (en hauteur) compte aussi. */
    static final double BOUGE_Y = 0.2;

    private final long solideMs;
    private double ax;
    private double ay;
    private double az;
    private long depuis = -1;
    private boolean solide;
    private int bx;
    private int by;
    private int bz;
    private long solideDepuis;

    /** @param solideMs temps immobile avant de devenir un vrai bloc */
    public Camouflage(long solideMs) {
        this.solideMs = Math.max(0, solideMs);
    }

    /**
     * Le cacheur est à ({@code x}, {@code y}, {@code z}) (pieds) à ce tick.
     *
     * @param caseLibre la case de ses pieds peut accueillir un bloc (vide, sur un vrai sol, personne d'autre dedans)
     */
    public Changement position(double x, double y, double z, long now, boolean caseLibre) {
        boolean bouge = depuis < 0 || sq(x - ax) + sq(z - az) > BOUGE2 || Math.abs(y - ay) > BOUGE_Y;
        if (bouge) {
            ax = x;
            ay = y;
            az = z;
            depuis = now;
            if (solide) {
                solide = false;
                return Changement.MOBILE;
            }
            return Changement.RIEN;
        }
        if (!solide && caseLibre && now - depuis >= solideMs) {
            solide = true;
            bx = (int) Math.floor(x);
            by = (int) Math.floor(y + 0.01);
            bz = (int) Math.floor(z);
            solideDepuis = now;
            return Changement.SOLIDE;
        }
        return Changement.RIEN;
    }

    /** Il redevient mobile tout de suite (touché, trouvé…), et doit rester immobile de nouveau tout le temps voulu. */
    public boolean casser(long now) {
        depuis = now;
        if (solide) {
            solide = false;
            return true;
        }
        return false;
    }

    /** Remis à zéro (nouveau déguisement, téléporté…). */
    public void oublier() {
        depuis = -1;
        solide = false;
    }

    /**
     * Immobile depuis assez longtemps, mais sur une case où l'on ne peut pas devenir un bloc (un tapis, une dalle, une
     * case occupée…) : il faut le lui dire, sinon il croit être caché.
     */
    public boolean coince(long now, boolean caseLibre) {
        return !solide && !caseLibre && depuis >= 0 && now - depuis >= solideMs;
    }

    public boolean solide() {
        return solide;
    }

    /** La case du vrai bloc (quand il est solide). */
    public int x() {
        return bx;
    }

    public int y() {
        return by;
    }

    public int z() {
        return bz;
    }

    public long solideDepuis() {
        return solideDepuis;
    }

    /** La part du temps immobile déjà faite (0 à 1), pour la barre d'XP ; 1 quand il est solide. */
    public float progres(long now) {
        if (solide) {
            return 1f;
        }
        if (depuis < 0 || solideMs == 0) {
            return 0f;
        }
        return Math.clamp((now - depuis) / (float) solideMs, 0f, 1f);
    }

    private static double sq(double v) {
        return v * v;
    }

    // ════════════════════════════════════════════════════════════
    //  Le coup d'un chercheur : un rayon depuis ses yeux
    // ════════════════════════════════════════════════════════════

    /**
     * La distance le long d'un rayon (origine o, direction d unitaire) jusqu'au cube [x, x+t] × [y, y+h] × [z, z+t],
     * ou -1 s'il ne le touche pas avant {@code max}. Méthode des « tranches ».
     */
    public static double rayon(double ox, double oy, double oz, double dx, double dy, double dz, double max,
                               double x1, double y1, double z1, double x2, double y2, double z2) {
        double tmin = 0;
        double tmax = max;
        double[] o = {ox, oy, oz};
        double[] d = {dx, dy, dz};
        double[] lo = {x1, y1, z1};
        double[] hi = {x2, y2, z2};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1e-9) {
                if (o[i] < lo[i] || o[i] > hi[i]) {
                    return -1;
                }
            } else {
                double t1 = (lo[i] - o[i]) / d[i];
                double t2 = (hi[i] - o[i]) / d[i];
                if (t1 > t2) {
                    double t = t1;
                    t1 = t2;
                    t2 = t;
                }
                tmin = Math.max(tmin, t1);
                tmax = Math.min(tmax, t2);
                if (tmin > tmax) {
                    return -1;
                }
            }
        }
        return tmin;
    }
}
