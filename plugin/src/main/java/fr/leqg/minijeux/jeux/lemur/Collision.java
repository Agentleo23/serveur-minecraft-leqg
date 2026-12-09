package fr.leqg.minijeux.jeux.lemur;

/**
 * Le mur touche-t-il un joueur (logique pure, testée) ? Le mur n'a pas de vrais blocs (il est dessiné par des blocs
 * d'affichage) : c'est ici qu'on regarde si le corps du joueur passe dans un trou. Un peu d'indulgence partout (le
 * joueur est compté un peu plus mince, plus petit et moins épais qu'il ne l'est) : on ne se fait jamais pousser par un
 * coin qu'on ne voit pas.
 */
public final class Collision {

    /** Demi-largeur du joueur comptée (un vrai joueur fait 0,3). */
    public static final double DEMI_LARGEUR = 0.2;
    /** Marges en bas (pieds) et en haut (tête) du joueur. */
    public static final double MARGE_PIEDS = 0.08;
    public static final double MARGE_TETE = 0.1;
    /**
     * Le mur touche quand son milieu est entre {@link #DERRIERE} (le joueur est déjà un peu traversé) et {@link #DEVANT}
     * (le joueur est juste devant) : en blocs, « devant » = dans le sens où le mur avance.
     */
    public static final double DEVANT = 1.0;
    public static final double DERRIERE = -0.2;
    /**
     * Pour les demi-dalles du bas (à sauter), une fenêtre plus courte : le temps d'un saut suffit (le mur est poussé
     * plus tôt, à {@link #DEVANT}, pour que la caméra du joueur n'entre jamais dans le mur).
     */
    public static final double DEVANT_BAS = 0.15;
    public static final double DERRIERE_BAS = -0.05;
    /** En l'air (un saut), les pieds comptent plus haut au-dessus d'une demi-dalle du bas : un saut un peu tôt passe. */
    public static final double MARGE_SAUT = 0.3;

    /** Le milieu de la fenêtre des demi-dalles du bas (là où il faut être au plus haut du saut). */
    static final double CENTRE_BAS = (DEVANT_BAS + DERRIERE_BAS) / 2;
    /** Ticks entre l'appui sur Espace et le milieu du temps passé en l'air au-dessus d'une demi-dalle. */
    static final double MILIEU_DU_SAUT = 5.5;
    /** Le signal « Saute ! » part ce nombre de ticks avant le bon moment (le temps de réagir). */
    public static final double REACTION = 5.0;

    /**
     * Jusqu'où (en blocs, derrière le milieu du mur) on rattrape un joueur déjà poussé que le serveur voit encore dans
     * le mur : son jeu n'a pas suivi la poussée à temps (réseau lent). Sans ça, le mur le traverserait.
     */
    public static final double RATTRAPAGE = 3.0;

    private Collision() {
    }

    /**
     * Un joueur que ce mur a déjà poussé est-il resté dedans (le mur l'a dépassé alors qu'il est devant un bloc plein) ?
     * Il faut alors le remettre devant le mur, pas le laisser passer à travers.
     */
    public static boolean resteDansLeMur(boolean dejaPousse, Paroi paroi, double u, double pieds, double hauteur,
                                         double ecart) {
        return dejaPousse && ecart <= DERRIERE && ecart > -RATTRAPAGE && touche(paroi, u, pieds, hauteur, 0.0);
    }

    /**
     * L'écart (blocs) où il faut appuyer sur Espace pour passer une demi-dalle du bas, pour un mur qui avance de
     * {@code parTick} blocs par tick : au plus haut du saut quand la dalle passe sous les pieds.
     */
    public static double ecartDuSaut(double parTick) {
        return CENTRE_BAS + MILIEU_DU_SAUT * parTick;
    }

    /** L'écart où l'on affiche « Saute ! » : un peu avant le bon moment, le temps de réagir. */
    public static double ecartDuSignal(double parTick) {
        return ecartDuSaut(parTick) + REACTION * parTick;
    }

    /** Comme {@link #touche(Paroi, double, double, double, double, boolean)}, pour un joueur au sol. */
    public static boolean touche(Paroi paroi, double u, double pieds, double hauteur, double ecart) {
        return touche(paroi, u, pieds, hauteur, ecart, false);
    }

    /**
     * @param paroi   le mur
     * @param u       où est le joueur en travers du mur, en colonnes (la colonne {@code i} va de i à i + 1)
     * @param pieds   hauteur de ses pieds au-dessus du sol du plateau (blocs)
     * @param hauteur sa taille (1,8 debout, 1,5 accroupi)
     * @param ecart   où est le joueur par rapport au milieu du mur, dans le sens où le mur avance (positif : devant)
     * @param enLAir  il saute (pas les pieds au sol) : un peu plus d'indulgence au-dessus des demi-dalles du bas
     */
    public static boolean touche(Paroi paroi, double u, double pieds, double hauteur, double ecart, boolean enLAir) {
        if (ecart >= DEVANT || ecart <= DERRIERE) {
            return false;
        }
        boolean fenetreBas = ecart < DEVANT_BAS && ecart > DERRIERE_BAS;
        double bas = pieds + MARGE_PIEDS;
        double haut = pieds + hauteur - MARGE_TETE;
        int c1 = (int) Math.floor(u - DEMI_LARGEUR);
        int c2 = (int) Math.floor(u + DEMI_LARGEUR);
        int r1 = Math.max(0, (int) Math.floor(bas));
        int r2 = Math.min(Forme.RANGS - 1, (int) Math.floor(haut));
        for (int c = c1; c <= c2; c++) {
            for (int r = r1; r <= r2; r++) {
                Cellule cell = c < 0 || c >= paroi.largeur() ? Cellule.PLEIN : paroi.cellule(c, r);
                if (cell.vide()) {
                    continue;
                }
                if (cell == Cellule.BAS && !fenetreBas) {
                    continue;
                }
                double sb = r + cell.bas();
                double sh = r + cell.haut();
                double b = cell == Cellule.BAS && enLAir ? pieds + MARGE_SAUT : bas;
                if (sb < haut && sh > b) {
                    return true;
                }
            }
        }
        return false;
    }
}
