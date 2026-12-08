package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

/**
 * Le décor commun des cartes du Death Run (logique pure) : le terrain de part et d'autre du parcours (collines qui
 * montent en s'éloignant), quelques arbres et les grandes lettres. Rien ne se pose sur le parcours, la cabine ou les
 * salles ({@link Parcours#structure}).
 */
final class Paysage {

    /** Ce que le terrain met en surface. */
    interface Surface {
        String bloc(int x, int z, int y);
    }

    /** Le relief : la hauteur du terrain à chaque colonne (ou {@link Integer#MIN_VALUE} sur le parcours). */
    static final class Relief {
        final int x1;
        final int z1;
        final int[][] h;

        Relief(int x1, int z1, int nx, int nz) {
            this.x1 = x1;
            this.z1 = z1;
            this.h = new int[nx][nz];
        }

        int hauteur(int x, int z) {
            int i = x - x1;
            int k = z - z1;
            if (i < 0 || k < 0 || i >= h.length || k >= h[0].length) {
                return Integer.MIN_VALUE;
            }
            return h[i][k];
        }
    }

    private Paysage() {
    }

    /** Distance (en z) au bord du parcours, de la cabine ou des salles. */
    static int ecart(Parcours pc, int x, int z) {
        int bas = x < 0 || x >= pc.xArrivee() - 1 ? -9 : Parcours.MUR_G;
        int haut = x < 0 ? Parcours.CAB_MUR : (x >= pc.xArrivee() - 1 ? 9 : Parcours.CAB_MUR);
        int dz = z < bas ? bas - z : (z > haut ? z - haut : 0);
        int dx = x < Parcours.HALL_X1 - 1 ? Parcours.HALL_X1 - 1 - x
                : (x > pc.xArrivee() + Parcours.HALL_ARRIVEE ? x - pc.xArrivee() - Parcours.HALL_ARRIVEE : 0);
        return Math.max(dz, dx);
    }

    /**
     * Le terrain autour du parcours, de {@code marge} blocs de chaque côté : au ras du sol près des murs, des collines
     * de {@code collines} blocs au plus en s'éloignant.
     */
    static Relief terrain(Parcours pc, int marge, int collines, String sous, Surface surface) {
        Maquette m = pc.maquette();
        Bruit b = pc.bruit();
        int x1 = Parcours.HALL_X1 - marge;
        int x2 = pc.xArrivee() + Parcours.HALL_ARRIVEE + marge;
        int z1 = -marge - 9;
        int z2 = marge + 9;
        Relief r = new Relief(x1, z1, x2 - x1 + 1, z2 - z1 + 1);
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                if (pc.structure(x, z)) {
                    r.h[x - x1][z - z1] = Integer.MIN_VALUE;
                    continue;
                }
                int e = ecart(pc, x, z);
                double monte = Math.min(1.0, e / 20.0);
                monte = monte * monte * (3 - 2 * monte);
                int base = pc.sol(Math.max(Parcours.HALL_X1, Math.min(x, pc.xArrivee())));
                int g = base - 1 + (int) Math.round(monte * collines * (0.35 + 0.65 * b.fractal(x, z, 28, 3))
                        - (1 - monte) * 1.2 * b.lisse(x, z, 6));
                r.h[x - x1][z - z1] = g;
                for (int y = g - 6; y < g; y++) {
                    m.poser(x, y, z, sous);
                }
                m.poser(x, g, z, surface.bloc(x, z, g));
            }
        }
        return r;
    }

    /** Un arbre feuillu (tronc, couronne ronde) ; {@code lianes} : des lianes qui pendent. */
    static void arbre(Pinceau p, Bruit b, int x, int y, int z, int haut, String tronc, String feuilles,
                      double rayon, boolean lianes) {
        Maquette m = p.maquette();
        for (int i = 1; i <= haut; i++) {
            m.poser(x, y + i, z, Etats.axe(tronc, 'y'));
        }
        String f = Etats.feuilles(feuilles);
        p.boule(x, y + haut, z, rayon, rayon * 0.7, rayon, f, true);
        p.boule(x + 1, y + haut + 1, z - 1, rayon * 0.7, rayon * 0.5, rayon * 0.7, f, true);
        if (lianes) {
            int r = (int) Math.ceil(rayon);
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) == r && b.hasard(x + dx, z + dz) < 0.5) {
                        String face = dx > 0 ? "west" : dx < 0 ? "east" : dz > 0 ? "north" : "south";
                        int lon = 2 + (int) (b.hasard(x - dx, z - dz) * 4);
                        for (int k = 0; k < lon; k++) {
                            m.poserSiVide(x + dx, y + haut - 1 - k, z + dz, "vine[" + face + "=true]");
                        }
                    }
                }
            }
        }
    }

    /** Un sapin (couches de branches de plus en plus petites), couvert de neige si demandé. */
    static void sapin(Pinceau p, int x, int y, int z, int haut, boolean neige) {
        Maquette m = p.maquette();
        for (int i = 1; i <= haut; i++) {
            m.poser(x, y + i, z, Etats.axe("spruce_log", 'y'));
        }
        String f = Etats.feuilles("spruce_leaves");
        for (int i = 3; i <= haut + 1; i++) {
            double r = Math.max(0.6, (haut + 1 - i) * 0.45 + (i % 2 == 0 ? 0.6 : 0));
            int ri = (int) Math.ceil(r);
            for (int dx = -ri; dx <= ri; dx++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    if (dx * dx + dz * dz <= r * r + 0.3 && m.vide(x + dx, y + i, z + dz)) {
                        m.poser(x + dx, y + i, z + dz, f);
                        if (neige && m.vide(x + dx, y + i + 1, z + dz)) {
                            m.poser(x + dx, y + i + 1, z + dz, "snow[layers=1]");
                        }
                    }
                }
            }
        }
        m.poser(x, y + haut + 2, z, f);
    }

    /**
     * Un mot en grandes lettres, debout, lu depuis le côté des z négatifs (le côté des spectateurs) ou des x négatifs
     * ({@code leLongDeZ}).
     */
    static void mot(Maquette m, String mot, int x, int y, int z, boolean leLongDeZ, String bloc) {
        int lon = Police.largeur(mot);
        Police.pourChaqueBloc(mot, (c, l, i) -> {
            if (leLongDeZ) {
                m.poser(x, y + Police.HAUTEUR - 1 - l, z - lon / 2 + c, bloc);
            } else {
                m.poser(x - lon / 2 + c, y + Police.HAUTEUR - 1 - l, z, bloc);
            }
        });
    }

    /** Des banderoles colorées en travers de la salle d'arrivée et des bannières aux piliers : l'arrivée en fête. */
    static void fete(Parcours pc, String[] couleurs) {
        Maquette m = pc.maquette();
        int xa = pc.xArrivee();
        int s = pc.sArrivee();
        for (int k = 0; k < 4; k++) {
            int cx = xa + 2 + k * 4;
            for (int z = -8; z <= 8; z++) {
                int y = s + 10 - (int) Math.round(1.5 * Math.cos((z / 8.0) * Math.PI / 2));
                String c = couleurs[Math.floorMod(z + k, couleurs.length)];
                m.poser(cx, y, z, c + "_wool");
            }
        }
        for (int k = 0; k <= Parcours.HALL_ARRIVEE; k += 4) {
            String c = couleurs[(k / 4) % couleurs.length];
            m.poser(xa + k, s + 8, -8, Etats.banniereMurale(c, "south"));
            m.poser(xa + k, s + 8, 8, Etats.banniereMurale(c, "north"));
        }
        // un podium au fond de la salle
        int xp = xa + Parcours.HALL_ARRIVEE - 4;
        Pinceau p = pc.pinceau();
        p.boite(xp, s + 1, -1, xp + 2, s + 3, 1, "gold_block");
        p.boite(xp, s + 1, -4, xp + 2, s + 2, -2, "iron_block");
        p.boite(xp, s + 1, 2, xp + 2, s + 1, 4, "copper_block");
        mot(m, "QG", xa + Parcours.HALL_ARRIVEE, s + 2, 0, true, "gold_block");
    }
}
