package fr.leqg.minijeux.jeux.parkour;

/**
 * Un appui du parcours (logique pure) : un ou plusieurs blocs côte à côte, à la même hauteur, d'une même forme. Ce qui
 * compte pour sauter : le dessus (hauteur réelle) et l'emprise réelle (une barrière n'est qu'un poteau étroit).
 *
 * @param x1      premier bloc (x)
 * @param z1      premier bloc (z)
 * @param x2      dernier bloc (x), inclus
 * @param z2      dernier bloc (z), inclus
 * @param y       hauteur des blocs
 * @param forme   la forme des blocs (bloc plein, dalle, barrière…)
 * @param section la section du parcours (0 : la première)
 * @param point   ce n'est pas un simple appui mais un point de sauvegarde (le départ, l'arrivée, ou entre deux sections)
 * @param echelle on y monte par une échelle (ou des lianes) depuis l'appui d'avant, pas en sautant
 */
public record Plateforme(int x1, int z1, int x2, int z2, int y, Forme forme, int section, boolean point,
                         boolean echelle) {

    public Plateforme {
        if (x2 < x1 || z2 < z1) {
            throw new IllegalArgumentException("plateforme à l'envers");
        }
    }

    /** Ce qu'on pose : sa hauteur réelle au-dessus de {@code y}, et le retrait de chaque côté de son emprise. */
    public enum Forme {
        BLOC(1.0, 0),
        DALLE(0.5, 0),
        TRAPPE(1.0, 0),
        BARRIERE(1.5, 0.375),
        MURET(1.5, 0.25);

        final double haut;
        final double retrait;

        Forme(double haut, double retrait) {
            this.haut = haut;
            this.retrait = retrait;
        }

        public double haut() {
            return haut;
        }
    }

    /** La hauteur réelle du dessus (où sont les pieds du joueur posé dessus). */
    public double dessus() {
        return y + forme.haut;
    }

    public double minX() {
        return x1 + forme.retrait;
    }

    public double maxX() {
        return x2 + 1 - forme.retrait;
    }

    public double minZ() {
        return z1 + forme.retrait;
    }

    public double maxZ() {
        return z2 + 1 - forme.retrait;
    }

    public double milieuX() {
        return (minX() + maxX()) / 2;
    }

    public double milieuZ() {
        return (minZ() + maxZ()) / 2;
    }

    /**
     * La distance horizontale que doit parcourir le centre du joueur pour passer de cet appui à l'autre : le centre
     * peut dépasser du bord de 0,3 (la moitié de sa largeur) au départ comme à l'arrivée.
     */
    public double ecart(Plateforme b) {
        double m = 2 * Physique.DEMI_LARGEUR;
        double dx = Math.max(0, Math.max(b.minX() - maxX(), minX() - b.maxX()) - m);
        double dz = Math.max(0, Math.max(b.minZ() - maxZ(), minZ() - b.maxZ()) - m);
        return Math.hypot(dx, dz);
    }

    /**
     * La longueur d'élan de cet appui dans la direction de l'appui {@code b} : la plus grande des deux longueurs
     * (x ou z) dans le sens du saut.
     */
    public double elan(Plateforme b) {
        double dirX = Math.abs(b.milieuX() - milieuX());
        double dirZ = Math.abs(b.milieuZ() - milieuZ());
        return dirX >= dirZ ? maxX() - minX() : maxZ() - minZ();
    }

    /** Le centre du joueur est-il au-dessus de cet appui (ses pieds entre le dessus et {@code haut} blocs plus haut) ? */
    public boolean dessus(double x, double y, double z, double haut) {
        double m = Physique.DEMI_LARGEUR;
        return x >= minX() - m && x <= maxX() + m && z >= minZ() - m && z <= maxZ() + m
                && y >= dessus() - 0.01 && y <= dessus() + haut;
    }

    /** Distance horizontale (au plus près) entre un point et l'emprise de cet appui. */
    public double distance(double x, double z) {
        double dx = Math.max(0, Math.max(minX() - x, x - maxX()));
        double dz = Math.max(0, Math.max(minZ() - z, z - maxZ()));
        return Math.hypot(dx, dz);
    }

    public int largeur() {
        return x2 - x1 + 1;
    }

    public int profondeur() {
        return z2 - z1 + 1;
    }
}
