package fr.leqg.minijeux.monde.maquette;

import java.util.function.IntPredicate;

/**
 * Les gestes de base pour dessiner dans une {@link Maquette} (logique pure) : pavés pleins ou creux, disques,
 * cylindres, boules, lignes. Les bornes sont incluses.
 */
public final class Pinceau {

    private final Maquette m;

    public Pinceau(Maquette m) {
        this.m = m;
    }

    public Maquette maquette() {
        return m;
    }

    public void bloc(int x, int y, int z, String etat) {
        m.poser(x, y, z, etat);
    }

    /** Un pavé plein (bornes dans n'importe quel ordre). */
    public void boite(int x1, int y1, int z1, int x2, int y2, int z2, String etat) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    m.poser(x, y, z, etat);
                }
            }
        }
    }

    /** Un pavé plein, seulement là où il n'y a rien. */
    public void boiteSiVide(int x1, int y1, int z1, int x2, int y2, int z2, String etat) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    m.poserSiVide(x, y, z, etat);
                }
            }
        }
    }

    /** Les quatre murs d'un pavé (ni sol ni plafond). */
    public void murs(int x1, int y1, int z1, int x2, int y2, int z2, String etat) {
        int ax = Math.min(x1, x2);
        int bx = Math.max(x1, x2);
        int az = Math.min(z1, z2);
        int bz = Math.max(z1, z2);
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            for (int x = ax; x <= bx; x++) {
                m.poser(x, y, az, etat);
                m.poser(x, y, bz, etat);
            }
            for (int z = az; z <= bz; z++) {
                m.poser(ax, y, z, etat);
                m.poser(bx, y, z, etat);
            }
        }
    }

    /** Le tour d'un rectangle horizontal (un bloc de large). */
    public void cadre(int x1, int z1, int x2, int z2, int y, String etat) {
        murs(x1, y, z1, x2, y, z2, etat);
    }

    /** Un disque horizontal plein de rayon {@code r} (centre au milieu d'un bloc). */
    public void disque(int cx, int cz, int y, double r, String etat) {
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dz = -ri; dz <= ri; dz++) {
                if (dx * dx + dz * dz <= r * r) {
                    m.poser(cx + dx, y, cz + dz, etat);
                }
            }
        }
    }

    /** Un cylindre vertical plein. */
    public void cylindre(int cx, int cz, int y1, int y2, double r, String etat) {
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            disque(cx, cz, y, r, etat);
        }
    }

    /** Une boule (ellipsoïde de demi-axes rx, ry, rz) ; {@code siVide} pour ne rien écraser. */
    public void boule(int cx, int cy, int cz, double rx, double ry, double rz, String etat, boolean siVide) {
        int ix = (int) Math.ceil(rx);
        int iy = (int) Math.ceil(ry);
        int iz = (int) Math.ceil(rz);
        for (int dx = -ix; dx <= ix; dx++) {
            for (int dy = -iy; dy <= iy; dy++) {
                for (int dz = -iz; dz <= iz; dz++) {
                    double d = (dx * dx) / (rx * rx) + (dy * dy) / (ry * ry) + (dz * dz) / (rz * rz);
                    if (d <= 1.0) {
                        if (siVide) {
                            m.poserSiVide(cx + dx, cy + dy, cz + dz, etat);
                        } else {
                            m.poser(cx + dx, cy + dy, cz + dz, etat);
                        }
                    }
                }
            }
        }
    }

    /** Une ligne droite d'un point à l'autre (chaque pas ne bouge que d'un bloc). */
    public void ligne(int x1, int y1, int z1, int x2, int y2, int z2, String etat) {
        int n = Math.max(Math.abs(x2 - x1), Math.max(Math.abs(y2 - y1), Math.abs(z2 - z1)));
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : (double) i / n;
            m.poser((int) Math.round(x1 + (x2 - x1) * t), (int) Math.round(y1 + (y2 - y1) * t),
                    (int) Math.round(z1 + (z2 - z1) * t), etat);
        }
    }

    /** Une colonne verticale. */
    public void colonne(int x, int z, int y1, int y2, String etat) {
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            m.poser(x, y, z, etat);
        }
    }

    /** Remplit les positions d'un pavé qui vérifient le test (sur un index x * 31 + z, utile au hasard). */
    public void motif(int x1, int y, int z1, int x2, int z2, String etat, IntPredicate garder) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                if (garder.test(x * 31 + z)) {
                    m.poser(x, y, z, etat);
                }
            }
        }
    }
}
