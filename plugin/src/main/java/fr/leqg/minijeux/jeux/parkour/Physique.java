package fr.leqg.minijeux.jeux.parkour;

/**
 * Les sauts d'un joueur au clavier, calculés comme Minecraft les calcule (logique pure, testée) : on s'en sert pour
 * vérifier que chaque saut des parcours est faisable, avec de la marge, par un vrai joueur. Les valeurs sont celles du
 * jeu (par tick) : gravité 0,08, traînée verticale 0,98, impulsion du saut 0,42, frottement du sol 0,6 × 0,91, de l'air
 * 0,91, accélération au sol en sprint 0,13, en l'air 0,026, et l'élan de 0,2 donné par un saut en sprint.
 */
public final class Physique {

    static final double GRAVITE = 0.08;
    static final double TRAINEE = 0.98;
    static final double IMPULSION = 0.42;
    static final double FROTTEMENT_SOL = 0.6 * 0.91;
    static final double FROTTEMENT_AIR = 0.91;
    static final double ACCEL_SOL = 0.13;
    static final double ACCEL_AIR = 0.026;
    static final double ELAN_SAUT = 0.2;
    /** La moitié de la largeur du joueur (sa boîte fait 0,6 × 1,8). */
    public static final double DEMI_LARGEUR = 0.3;
    /** La hauteur du joueur. */
    public static final double HAUTEUR_JOUEUR = 1.8;
    /** La plus grande hauteur d'un saut (au-dessus du bloc de départ). */
    public static final double HAUTEUR_MAX;
    /** Vitesse au sol en pleine course (après le frottement d'un tick), pour un départ lancé. */
    public static final double VITESSE_LANCEE = ACCEL_SOL * FROTTEMENT_SOL / (1 - FROTTEMENT_SOL);

    static {
        double y = 0;
        double vy = IMPULSION;
        double max = 0;
        for (int i = 0; i < 40; i++) {
            y += vy;
            vy = (vy - GRAVITE) * TRAINEE;
            max = Math.max(max, y);
        }
        HAUTEUR_MAX = max;
    }

    private Physique() {
    }

    /** L'élan au moment de sauter : lancé (on court depuis deux blocs au moins) ou arrêté (petit bloc). */
    public enum Elan {
        LANCE(VITESSE_LANCEE),
        ARRETE(0);

        final double vitesse;

        Elan(double vitesse) {
            this.vitesse = vitesse;
        }
    }

    /**
     * La plus grande distance horizontale que parcourt le centre du joueur pendant un saut en sprint, pour se poser
     * {@code dy} blocs plus haut (négatif : plus bas) ; -1 si cette hauteur est hors d'atteinte.
     */
    public static double portee(double dy, Elan elan) {
        return portee(dy, elan, Double.POSITIVE_INFINITY);
    }

    /**
     * La même chose sous un plafond : le dessous du plafond est {@code plafond} blocs au-dessus des pieds au départ ;
     * la tête (1,8 au-dessus des pieds) s'y cogne et le joueur retombe tout de suite (comme dans le jeu, où la vitesse
     * verticale tombe à zéro).
     */
    public static double portee(double dy, Elan elan, double plafond) {
        double haut = Math.min(HAUTEUR_MAX, plafond - HAUTEUR_JOUEUR);
        if (dy > haut) {
            return -1;
        }
        // le tick du saut : encore au sol (accélération et frottement du sol), plus l'élan du saut en sprint
        double v = elan.vitesse;
        double x = v + ELAN_SAUT + ACCEL_SOL;
        v = x * FROTTEMENT_SOL;
        double y = IMPULSION;
        double vy = (IMPULSION - GRAVITE) * TRAINEE;
        if (y + HAUTEUR_JOUEUR > plafond) {
            y = plafond - HAUTEUR_JOUEUR;
            vy = 0;
        }
        for (int i = 0; i < 400; i++) {
            double pas = v + ACCEL_AIR;
            if (vy < 0 && y + vy < dy) {
                // il se pose pendant ce tick : le mouvement horizontal de ce tick compte encore
                return x + pas;
            }
            y += vy;
            if (y + HAUTEUR_JOUEUR > plafond) {
                y = plafond - HAUTEUR_JOUEUR;
                vy = 0;
            }
            x += pas;
            v = pas * FROTTEMENT_AIR;
            vy = (vy - GRAVITE) * TRAINEE;
        }
        return x;
    }

    /**
     * Le temps de chute (en ticks) depuis l'arrêt jusqu'à {@code hauteur} blocs plus bas, et la vitesse verticale à
     * chaque tick : {@code vitesses(n)[i]} est la descente pendant le tick i.
     */
    public static double[] descente(double hauteur) {
        java.util.List<Double> out = new java.util.ArrayList<>();
        double y = 0;
        double vy = 0;
        while (y > -hauteur && out.size() < 2000) {
            vy = (vy - GRAVITE) * TRAINEE;
            out.add(-vy);
            y += vy;
        }
        double[] r = new double[out.size()];
        for (int i = 0; i < r.length; i++) {
            r[i] = out.get(i);
        }
        return r;
    }

    /** La vitesse de chute la plus grande (blocs par tick). */
    public static double vitesseLimite() {
        return GRAVITE * TRAINEE / (1 - TRAINEE);
    }
}
