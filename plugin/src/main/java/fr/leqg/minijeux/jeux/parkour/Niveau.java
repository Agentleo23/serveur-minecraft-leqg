package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.jeu.PlanArene;

/**
 * Un puits du Dropper (logique pure) : le plongeoir d'où l'on se laisse tomber, le puits (là où l'on tombe), et l'eau
 * au fond. Toucher quoi que ce soit d'autre que l'eau (un obstacle, une paroi, le fond), ou sortir du puits, et l'on
 * recommence le niveau.
 *
 * @param numero    1, 2, 3…
 * @param nom       « La Bibliothèque »…
 * @param depart    où arrive le joueur (sur le plongeoir), et où il revient après une touche
 * @param plongeoir là où l'on attend de sauter (au-dessus du plongeoir)
 * @param puits     tout l'intérieur du puits, du fond au plongeoir
 * @param eau       les blocs d'eau du fond
 * @param haut      la hauteur des pieds sur le plongeoir
 */
public record Niveau(int numero, String nom, PlanArene.Point depart, Zone plongeoir, Zone puits, Zone eau,
                     double haut) {

    /**
     * On a quitté le plongeoir (on tombe) quand les pieds sont à cette distance sous lui : jusque-là, frôler la paroi en
     * se laissant glisser du rebord ne compte pas comme une touche.
     */
    public static final double SAUTE = 2.5;

    /** Les pieds sont-ils dans l'eau du fond (la boîte du joueur touche un bloc d'eau) ? */
    public boolean dansLEau(double x, double y, double z) {
        double m = Physique.DEMI_LARGEUR;
        return x + m > eau.x1() && x - m < eau.x2() && z + m > eau.z1() && z - m < eau.z2()
                && y < eau.y2() && y + 1.8 > eau.y1();
    }

    /** Le joueur est-il en train de tomber dans le puits (sous le plongeoir) ? */
    public boolean tombe(double y) {
        return y < haut - SAUTE;
    }

    /** Sorti du puits (par le côté, ou trop bas) ? */
    public boolean horsDuPuits(double x, double y, double z) {
        return !puits.dedans(x, y, z) && !plongeoir.dedans(x, y, z);
    }

    /** La part du niveau faite (0 en haut, 1 dans l'eau), d'après la hauteur des pieds. */
    public double avancee(double y) {
        double h = haut - eau.y2();
        return h <= 0 ? 0 : Math.max(0, Math.min(1, (haut - y) / h));
    }
}
