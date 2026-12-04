package fr.leqg.minijeux.jeux.blockparty;

import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

import java.util.List;

/**
 * Les pièces de décor de fête communes aux cartes du Block Party (logique pure) : lumières qui changent de couleur,
 * enseignes en lettres du QG, guirlandes, enceintes.
 */
final class Fete {

    private Fete() {
    }

    /** Pose une lumière (dans sa première couleur) et la retient. */
    static void lumiere(Maquette m, List<Arene.Lumiere> l, int x, int y, int z, String famille, int groupe) {
        Arene.Lumiere lu = new Arene.Lumiere(x, y, z, famille, groupe);
        m.poser(x, y, z, lu.bloc(Couleur.LUMIERES.get(Math.floorMod(groupe, Couleur.LUMIERES.size()))));
        l.add(lu);
    }

    /** Une ampoule affichée (taille {@code t}), qui garde sa couleur qui tourne ; la maquette n'y pose rien. */
    static void ampoule(List<Arene.Lumiere> l, int x, int y, int z, String famille, int groupe, float t) {
        l.add(new Arene.Lumiere(x, y, z, famille, groupe, t));
    }

    /**
     * Une enseigne : le mot en lettres du QG, debout, lisible depuis {@code regard} (« south » : on la lit en regardant
     * vers le nord). {@code xc}/{@code zc} : le milieu du mot ; {@code yHaut} : la ligne du haut.
     *
     * @param lettre l'état des lettres (null : lumières de la famille donnée)
     */
    static void enseigne(Maquette m, List<Arene.Lumiere> l, String mot, int xc, int yHaut, int zc, String regard,
                         String lettre, String famille, int groupe) {
        int w = Police.largeur(mot);
        // la droite de celui qui lit
        int rx;
        int rz;
        switch (regard) {
            case "south" -> { rx = 1; rz = 0; }
            case "north" -> { rx = -1; rz = 0; }
            case "east" -> { rx = 0; rz = -1; }
            default -> { rx = 0; rz = 1; }
        }
        Police.pourChaqueBloc(mot, (col, ligne, i) -> {
            int d = col - w / 2;
            int x = xc + rx * d;
            int z = zc + rz * d;
            int y = yHaut - ligne;
            if (lettre != null) {
                m.poser(x, y, z, lettre);
            } else {
                lumiere(m, l, x, y, z, famille, groupe + i);
            }
        });
    }

    /**
     * Une guirlande d'ampoules entre deux points, qui pend un peu au milieu (une ampoule tous les {@code pas} blocs,
     * une chaîne entre elles).
     */
    static void guirlande(Maquette m, List<Arene.Lumiere> l, int x1, int y1, int z1, int x2, int y2, int z2,
                          double creux, int pas, int groupe) {
        int n = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        if (n == 0) {
            return;
        }
        for (int i = 1; i < n; i++) {
            double t = (double) i / n;
            int x = (int) Math.round(x1 + (x2 - x1) * t);
            int z = (int) Math.round(z1 + (z2 - z1) * t);
            int y = (int) Math.round(y1 + (y2 - y1) * t - creux * 4 * t * (1 - t));
            if (!m.vide(x, y, z)) {
                continue;
            }
            if (i % pas == 0) {
                // une ampoule qui brille (affichée autour de la chaîne), même la nuit
                ampoule(l, x, y, z, "stained_glass", groupe + i / pas, 0.45f);
                m.poser(x, y, z, Etats.chaine("iron_chain", 'y'));
            } else {
                m.poser(x, y, z, Math.abs(x2 - x1) >= Math.abs(z2 - z1) ? Etats.chaine("iron_chain", 'x')
                        : Etats.chaine("iron_chain", 'z'));
            }
        }
    }

    /**
     * Une grosse enceinte noire (largeur {@code w}, profondeur 2, hauteur {@code h}) dont la face regarde vers
     * {@code face} ; deux haut-parleurs (blocs musicaux entourés de pierre noire polie).
     */
    static void enceinte(Maquette m, int x, int y, int z, int w, int h, String face) {
        Pinceau p = new Pinceau(m);
        int fx = Etats.dx(face);
        int fz = Etats.dz(face);
        // la largeur suit l'axe perpendiculaire à la face
        int ax = fz != 0 ? 1 : 0;
        int az = fx != 0 ? 1 : 0;
        for (int i = 0; i < w; i++) {
            for (int k = 0; k < 2; k++) {
                int bx = x + ax * i - fx * k;
                int bz = z + az * i - fz * k;
                p.colonne(bx, bz, y + 1, y + h, "black_concrete");
            }
        }
        // la face : de gros haut-parleurs (juke-box) en bas, un petit (blocs musicaux) en haut, dans un cadre de pierre
        // noire polie ; une enceinte étroite n'a que des haut-parleurs
        for (int i = 0; i < w; i++) {
            for (int j = 1; j <= h; j++) {
                boolean bord = w > 2 && (i == 0 || i == w - 1) || j == 1 || j == h;
                boolean grave = !bord && j <= h - 3;
                boolean aigu = !bord && j == h - 1;
                m.poser(x + ax * i, y + j, z + az * i, grave ? "jukebox" : aigu ? "note_block" : "polished_blackstone");
            }
        }
        for (int i = 0; i < w; i++) {
            for (int k = 0; k < 2; k++) {
                m.poser(x + ax * i - fx * k, y + h + 1, z + az * i - fz * k, "black_carpet");
            }
        }
    }

    /** La distance (en blocs, de bord à bord) d'un bloc à la piste de ce côté (0 : sur la piste). */
    static int distance(int cote, int x, int z) {
        int a = -cote / 2;
        int b = a + cote - 1;
        int dx = x < a ? a - x : x > b ? x - b : 0;
        int dz = z < a ? a - z : z > b ? z - b : 0;
        return Math.max(dx, dz);
    }

    /** Le numéro de part (0 à {@code parts} - 1) d'un point autour du centre (pour faire tourner les couleurs). */
    static int part(double x, double z, int parts) {
        double a = (Math.atan2(z, x) + Math.PI) / (2 * Math.PI);
        return Math.min(parts - 1, (int) Math.floor(a * parts));
    }
}
