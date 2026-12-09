package fr.leqg.minijeux.jeux.parkour;

/** Petits calculs communs pour poser le décor autour d'un parcours (logique pure). */
final class Paysage {

    private Paysage() {
    }

    /** Les bornes de tous les appuis, élargies de {@code marge} : {minX, minZ, maxX, maxZ}. */
    static int[] bornes(Parcours pc, int marge) {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Plateforme p : pc.appuis()) {
            b[0] = Math.min(b[0], p.x1());
            b[1] = Math.min(b[1], p.z1());
            b[2] = Math.max(b[2], p.x2());
            b[3] = Math.max(b[3], p.z2());
        }
        b[0] -= marge;
        b[1] -= marge;
        b[2] += marge;
        b[3] += marge;
        return b;
    }

    /**
     * Le dessus le plus bas des appuis à moins de {@code r} blocs du rectangle (le décor doit rester bien en dessous) ;
     * l'infini si aucun.
     */
    static double plafond(Parcours pc, int ax, int az, int bx, int bz, int r) {
        double min = Double.POSITIVE_INFINITY;
        for (Plateforme p : pc.appuis()) {
            if (p.x2() >= ax - r && p.x1() <= bx + r && p.z2() >= az - r && p.z1() <= bz + r) {
                min = Math.min(min, p.dessus());
            }
        }
        return min;
    }

    /** La distance horizontale du point au plus proche appui. */
    static double distance(Parcours pc, double x, double z) {
        double d = Double.MAX_VALUE;
        for (Plateforme p : pc.appuis()) {
            d = Math.min(d, p.distance(x, z));
        }
        return d;
    }

    /**
     * Le plus bas des seuils de chute des sections dont un appui est à moins de {@code r} blocs du rectangle : le décor
     * doit rester dessous (sinon il servirait d'appui, ou serait dégagé) ; l'infini si aucun.
     */
    static double seuilPres(Parcours pc, int ax, int az, int bx, int bz, int r) {
        double min = Double.POSITIVE_INFINITY;
        for (int k = 0; k < pc.etapes(); k++) {
            for (Plateforme p : pc.section(k)) {
                if (p.x2() >= ax - r && p.x1() <= bx + r && p.z2() >= az - r && p.z1() <= bz + r) {
                    min = Math.min(min, pc.seuil(k));
                }
            }
        }
        return min;
    }

    /** Un grand appui (un toit, un point) : au moins 3 × 3. */
    static boolean grand(Plateforme p) {
        return p.largeur() >= 3 && p.profondeur() >= 3 && p.forme() == Plateforme.Forme.BLOC;
    }
}
