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
    public static final double DEVANT = 0.6;
    public static final double DERRIERE = -0.2;
    /** Pour les demi-dalles du bas (à sauter), une fenêtre plus courte : le temps d'un saut suffit. */
    public static final double DEVANT_BAS = 0.3;
    public static final double DERRIERE_BAS = -0.05;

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
     * @param paroi   le mur
     * @param u       où est le joueur en travers du mur, en colonnes (la colonne {@code i} va de i à i + 1)
     * @param pieds   hauteur de ses pieds au-dessus du sol du plateau (blocs)
     * @param hauteur sa taille (1,8 debout, 1,5 accroupi)
     * @param ecart   où est le joueur par rapport au milieu du mur, dans le sens où le mur avance (positif : devant)
     */
    public static boolean touche(Paroi paroi, double u, double pieds, double hauteur, double ecart) {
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
                if (sb < haut && sh > bas) {
                    return true;
                }
            }
        }
        return false;
    }
}
