package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Nuage;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

import java.util.function.IntFunction;

/** Des pièces de décor des cartes du TNT Run (logique pure) : nuages, lettres géantes, lanternes, montgolfières. */
final class Pieces {

    private Pieces() {
    }

    /** Un amas de boules de nuage : une grosse au milieu, trois à cinq plus petites autour, à fond plat. */
    static Nuage amas(Bruit b, double cx, double cz, int base, double echelle, int sel) {
        Nuage n = new Nuage();
        double rx = (8 + b.hasard(sel, 1, 7) * 4) * echelle;
        double rz = (6.5 + b.hasard(sel, 2, 7) * 3.5) * echelle;
        n.ajouter(new Nuage.Boule(cx, cz, base, rx, rz, (4.5 + b.hasard(sel, 3, 7) * 2) * Math.sqrt(echelle)));
        int autour = 3 + (int) (b.hasard(sel, 4, 7) * 3);
        for (int k = 0; k < autour; k++) {
            double a = Math.PI * 2 * (k + b.hasard(sel, 5, k)) / autour;
            double d = 0.65 + b.hasard(sel, 6, k) * 0.3;
            double sx = cx + Math.cos(a) * rx * d;
            double sz = cz + Math.sin(a) * rz * d;
            double r = (4 + b.hasard(sel, 8, k) * 3) * echelle;
            n.ajouter(new Nuage.Boule(sx, sz, base, r, r * (0.8 + b.hasard(sel, 9, k) * 0.3),
                    (2.5 + b.hasard(sel, 10, k) * 2) * Math.sqrt(echelle)));
        }
        return n;
    }

    /**
     * Un mot en lettres géantes ({@link Police}) dans le plan vertical {@code z}, lisible depuis le sud (on le lit en
     * regardant vers le nord) ; chaque bloc de la police devient un carré de {@code echelle} blocs.
     *
     * @param x0      bord gauche (pour qui lit)
     * @param yBase   bas des lettres (ligne de base)
     * @param matiere le bloc de chaque lettre (selon son numéro dans le mot)
     */
    static void mot(Maquette m, String mot, int x0, int yBase, int z, int echelle, IntFunction<String> matiere) {
        Police.pourChaqueBloc(mot, (c, l, i) -> {
            for (int a = 0; a < echelle; a++) {
                for (int b = 0; b < echelle; b++) {
                    m.poser(x0 + c * echelle + a, yBase + (Police.HAUTEUR - 1 - l) * echelle + b, z, matiere.apply(i));
                }
            }
        });
    }

    /** Largeur d'un mot en lettres géantes. */
    static int largeur(String mot, int echelle) {
        return Police.largeur(mot) * echelle;
    }

    /** Une lanterne qui pend sous ce bloc au bout d'une chaîne de {@code longueur} maillons. */
    static void lanternePendue(Maquette m, int x, int ySous, int z, int longueur, boolean ame) {
        for (int i = 1; i <= longueur; i++) {
            m.poserSiVide(x, ySous - i, z, Etats.chaine("iron_chain", 'y'));
        }
        m.poserSiVide(x, ySous - longueur - 1, z, Etats.lanterne(ame ? "soul_lantern" : "lantern", true));
    }

    /**
     * Une montgolfière : un ballon rayé (laine aux couleurs données, de haut en bas en bandes verticales), une nacelle
     * en osier (planches de bambou et barils) suspendue par quatre cordes (clôtures), un brûleur qui rougeoie.
     *
     * @param y le fond de la nacelle
     */
    static void montgolfiere(Maquette m, int x, int y, int z, double r, String[] bandes) {
        Pinceau p = new Pinceau(m);
        int cy = y + 7 + (int) Math.round(r);
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dy = -ri - 3; dy <= ri; dy++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    // une poire : ronde en haut, qui se resserre en bas
                    double ry = dy >= 0 ? r : r + 3;
                    double rr = dy >= 0 ? r : r * (1 - 0.45 * (-dy / (r + 3)));
                    double d = (dx * dx + dz * dz) / (rr * rr) + (dy * dy) / (ry * ry);
                    if (d > 1.0 || d < 0.62) {
                        continue; // creux dedans
                    }
                    double a = Math.atan2(dz, dx);
                    int k = (int) Math.floor((a + Math.PI) / (2 * Math.PI) * bandes.length * 2);
                    m.poser(x + dx, cy + dy, z + dz, bandes[Math.floorMod(k, bandes.length)]);
                }
            }
        }
        // la nacelle et son brûleur
        p.boite(x - 1, y, z - 1, x + 1, y, z + 1, "stripped_bamboo_block[axis=y]");
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    m.poser(x + dx, y + 1, z + dz, Math.abs(dx) + Math.abs(dz) == 2 ? "bamboo_fence"
                            : "bamboo_trapdoor[facing=" + Etats.face(dx, dz) + ",half=bottom,open=true,powered=false,waterlogged=false]");
                }
            }
        }
        m.poser(x, y + 1, z, "barrel[facing=up,open=false]");
        for (int i = 2; i <= 6; i++) {
            m.poser(x - 1, y + i, z - 1, "bamboo_fence");
            m.poser(x + 1, y + i, z - 1, "bamboo_fence");
            m.poser(x - 1, y + i, z + 1, "bamboo_fence");
            m.poser(x + 1, y + i, z + 1, "bamboo_fence");
        }
        m.poser(x, y + 5, z, "magma_block");
        m.poser(x, y + 4, z, Etats.lanterne("lantern", true));
        m.poser(x, y + 6, z, "iron_chain[axis=y,waterlogged=false]");
    }
}
