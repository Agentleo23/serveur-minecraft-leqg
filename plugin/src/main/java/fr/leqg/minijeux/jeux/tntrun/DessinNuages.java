package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;

import java.util.ArrayList;
import java.util.List;

/**
 * La carte « Les Nuages » du TNT Run (logique pure, testée), au coucher du soleil : des étages en forme de nuages
 * gonflés (blanc, jaune, orange, rose, comme le ciel du soir), au-dessus d'une mer de nuages. Autour, des îles qui
 * flottent avec leurs cerisiers et leurs lampadaires, trois montgolfières aux couleurs du QG, et un arc-en-ciel au
 * nord.
 */
final class DessinNuages {

    /** Le dessus de la mer de nuages. */
    static final int MER = Plateaux.Y_BAS - 24;

    private static final String[][] COULEURS = {
            {"white", "blanc", "#f4f4f4", "light_gray"},
            {"yellow", "jaune", "#f9c74f", "orange"},
            {"orange", "orange", "#f8961e", "red"},
            {"pink", "rose", "#f4a6c8", "magenta"},
    };

    private DessinNuages() {
    }

    static Arene dessiner(int joueurs, int nbEtages, long graine) {
        int n = Math.max(ReglagesTntRun.ETAGES_MIN, Math.min(ReglagesTntRun.ETAGES_MAX, nbEtages));
        Bruit b = new Bruit(graine ^ 0x4E554147L);
        int r = Plateaux.rayon(joueurs);
        Maquette m = new Maquette();
        List<Etage> etages = new ArrayList<>();
        List<Plateaux.Motif> motifs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int k = n - 1 - i;
            String[] c = COULEURS[k];
            Masque mq = forme(b, r, k);
            etages.add(new Etage(i, Plateaux.hauteur(i), c[1], c[2], mq));
            motifs.add(motif(b, c, mq, k));
        }
        int top = etages.getLast().y();
        int decor = r + 62;
        Masque union = Plateaux.union(etages);
        mer(m, b, r, decor);
        iles(m, b, r, top);
        montgolfieres(m, r, top);
        arcEnCiel(m, r);
        nuagesHauts(m, b, r, top, union);
        Plateaux.poser(m, etages, motifs, false);
        m.relier();
        List<PlanArene.Point> spawns = Plateaux.apparitions(etages.getLast(), joueurs, r);
        PlanArene.Point spect = new PlanArene.Point(0.5, top + 11, r + 37.5, 180f, 14f);
        return new Arene(CarteTntRun.NUAGES, m, etages, spawns, spect, r, decor, 12300);
    }

    // ════════════════════════════════════════════════════════════
    //  Les étages en nuages
    // ════════════════════════════════════════════════════════════

    /**
     * Un nuage vu de dessus : un grand rond au milieu et six à sept boules autour qui le gonflent, tournées autrement
     * à chaque étage.
     */
    static Masque forme(Bruit b, int r, int k) {
        int boules = 6 + (k % 2);
        double tour = k * 0.7 + 0.2;
        double[][] c = new double[boules + 1][];
        c[0] = new double[]{0.5, 0.5, r * 0.72};
        for (int i = 0; i < boules; i++) {
            double a = tour + 2 * Math.PI * i / boules;
            double d = r * (0.56 + b.hasard(k, i, 3) * 0.08);
            c[i + 1] = new double[]{0.5 + Math.cos(a) * d, 0.5 + Math.sin(a) * d, r * (0.34 + b.hasard(k, i, 4) * 0.08)};
        }
        int bo = r + 4;
        Masque m = Masque.de(bo, (x, z) -> {
            if (Math.hypot(x + 0.5, z + 0.5) > r + 2.5) {
                return false;
            }
            for (double[] o : c) {
                if (Math.hypot(x + 0.5 - o[0], z + 0.5 - o[1]) <= o[2]) {
                    return true;
                }
            }
            return false;
        });
        return m.seulTenant();
    }

    /** Le dessus d'un étage : sa couleur, avec un liseré plus foncé au bord et quelques reflets. */
    static Plateaux.Motif motif(Bruit b, String[] c, Masque mq, int k) {
        return (x, z) -> {
            boolean auBord = !mq.contient(x + 1, z) || !mq.contient(x - 1, z) || !mq.contient(x, z + 1)
                    || !mq.contient(x, z - 1);
            if (auBord) {
                return c[0] + "_concrete";
            }
            if (b.lisse(x + 97 * k, z - 53 * k, 3.5) > 0.8) {
                return k == 0 ? "white_concrete" : "white_concrete_powder";
            }
            return c[0] + "_concrete_powder";
        };
    }

    // ════════════════════════════════════════════════════════════
    //  Le décor
    // ════════════════════════════════════════════════════════════

    /** La mer de nuages, loin sous l'étage du bas : des amas serrés, à fond plat, sur tout le décor. */
    static void mer(Maquette m, Bruit b, int r, int decor) {
        int k = 0;
        for (int x = -decor; x <= decor; x += 13) {
            for (int z = -decor; z <= decor; z += 13) {
                double cx = x + (b.hasard(x, 1, z) - 0.5) * 8;
                double cz = z + (b.hasard(x, 2, z) - 0.5) * 8;
                if (Math.hypot(cx, cz) > decor - 6) {
                    continue;
                }
                int base = MER - 6 + (int) (b.hasard(x, 3, z) * 4);
                Pieces.amas(b, cx, cz, base, 0.85 + b.hasard(x, 4, z) * 0.4, 9100 + k++).poser(m, (xx, zz) -> false);
            }
        }
    }

    /** Trois îles qui flottent autour de l'arène, avec un cerisier, des fleurs et des lampadaires. */
    static void iles(Maquette m, Bruit b, int r, int top) {
        double[] angles = {Math.toRadians(25), Math.toRadians(155), Math.toRadians(270)};
        int[] hauteurs = {top - 6, Plateaux.Y_BAS - 3, top + 3};
        for (int i = 0; i < angles.length; i++) {
            double d = r + 27;
            int cx = (int) Math.round(Math.cos(angles[i]) * d);
            int cz = (int) Math.round(Math.sin(angles[i]) * d);
            int sol = hauteurs[i];
            double ri = 7.5 + i;
            Ile.Forme f = Ile.ronde(b, cx + 0.5, cz + 0.5, ri, 1.6);
            int e = (int) Math.ceil(ri) + 3;
            Ile.dessiner(m, b, f, cx - e, cz - e, cx + e, cz + e, sol, 14, 0.85, true);
            Decor.cerisier(m, b, cx, sol, cz, 2);
            Decor.lampadaire(m, cx + 3, sol, cz - 3, 3, "cherry");
            Decor.lampadaire(m, cx - 3, sol, cz + 3, 3, "cherry");
            for (int x = cx - e; x <= cx + e; x++) {
                for (int z = cz - e; z <= cz + e; z++) {
                    Decor.fleurir(m, b, x, sol, z, 0.16, 0.25);
                }
            }
            Decor.fleurHaute(m, cx + 2, sol, cz + 4, "lilac");
            Decor.fleurHaute(m, cx - 4, sol, cz - 1, "peony");
        }
    }

    /** Trois montgolfières aux couleurs du QG. */
    static void montgolfieres(Maquette m, int r, int top) {
        String[][] bandes = {
                {"light_blue_wool", "white_wool"},
                {"magenta_wool", "pink_wool", "white_wool"},
                {"purple_wool", "yellow_wool"},
        };
        double[] angles = {Math.toRadians(65), Math.toRadians(205), Math.toRadians(320)};
        int[] hauteurs = {top - 2, top + 4, Plateaux.Y_BAS - 6};
        for (int i = 0; i < 3; i++) {
            double d = r + 19 + i * 3;
            int x = (int) Math.round(Math.cos(angles[i]) * d);
            int z = (int) Math.round(Math.sin(angles[i]) * d);
            Pieces.montgolfiere(m, x, hauteurs[i], z, 5.5 - i * 0.5, bandes[i]);
        }
    }

    /** Un arc-en-ciel au nord, derrière l'arène (on le voit depuis l'étage du haut et en tombant). */
    static void arcEnCiel(Maquette m, int r) {
        String[] couleurs = {"red", "orange", "yellow", "lime", "light_blue", "blue", "purple"};
        int z = -(r + 44);
        int cy = MER;
        double rayon = r + 34;
        for (int x = -(int) rayon - 8; x <= rayon + 8; x++) {
            for (int y = cy; y <= cy + rayon + 8; y++) {
                double d = Math.hypot(x + 0.5, y + 0.5 - cy);
                int bande = (int) Math.floor(rayon + couleurs.length - d);
                if (bande >= 0 && bande < couleurs.length) {
                    String c = couleurs[bande] + "_stained_glass";
                    m.poser(x, y, z, c);
                    m.poser(x, y, z - 1, couleurs[bande] + "_concrete");
                }
            }
        }
        // ses deux pieds se perdent dans de gros nuages
        Pinceau p = new Pinceau(m);
        for (int s : new int[]{-1, 1}) {
            double fx = s * (rayon + 3.5);
            Pieces.amas(new Bruit(s * 77L), fx, z, cy - 4, 1.2, 4400 + s).poser(m, (xx, zz) -> false);
            p.boule((int) fx, cy + 2, z, 6, 4, 4, "white_wool", true);
        }
    }

    /** Quelques nuages au-dessus et autour, à distance des étages. */
    static void nuagesHauts(Maquette m, Bruit b, int r, int top, Masque union) {
        for (int i = 0; i < 7; i++) {
            double a = 2 * Math.PI * i / 7 + 0.5;
            double d = r + 36 + b.hasard(i, 8, 1) * 16;
            double cx = Math.cos(a) * d;
            double cz = Math.sin(a) * d;
            if (cz < -(r + 30) && Math.abs(cx) < r + 40) {
                continue; // devant l'arc-en-ciel
            }
            // pas trop haut : vus de côté, éclairés ; vus d'en dessous, ils paraîtraient gris d'orage
            int base = top - 3 + (int) (b.hasard(i, 9, 1) * 10);
            Pieces.amas(b, cx, cz, base, 0.8 + b.hasard(i, 10, 1) * 0.4, 5200 + i)
                    .poser(m, (x, z) -> Plateaux.pres(union, x, z, 3));
        }
    }
}
