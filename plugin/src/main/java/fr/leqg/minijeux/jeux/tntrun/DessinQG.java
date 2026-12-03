package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Decor;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Nuage;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * La carte « Le QG » du TNT Run (logique pure, testée), en plein jour : les étages aux couleurs du QG (bleu ciel en
 * haut, avec « QG » écrit en blanc, puis lilas en fleur, rose aux coins arrondis et violet en bas), suspendus par des
 * chaînes à quatre tours blanches aux toits lilas. Dessous, loin sous l'étage du bas, le jardin du QG flotte sur une
 * île : allées, cerisiers, fontaine, lampadaires, le mât rayé de la radio. Au nord, l'enseigne « LEQG » en lettres
 * géantes, du bleu ciel au violet, sur un panneau bleu nuit posé sur un nuage. Des nuages tout autour.
 */
final class DessinQG {

    /** Le jardin, sous l'arène. */
    static final int JARDIN = Plateaux.Y_BAS - 32;

    /** Les étages possibles, du haut vers le bas : couleur, nom, couleur du tableau, bordure. */
    private static final String[][] COULEURS = {
            {"light_blue", "bleu ciel", "#8ec5fc"},
            {"magenta", "lilas", "#d68ee8"},
            {"pink", "rose", "#f4a6c8"},
            {"purple", "violet", "#9a5ccf"},
    };

    private DessinQG() {
    }

    static Arene dessiner(int joueurs, int nbEtages, long graine) {
        int n = Math.max(ReglagesTntRun.ETAGES_MIN, Math.min(ReglagesTntRun.ETAGES_MAX, nbEtages));
        Bruit b = new Bruit(graine);
        int r = Plateaux.rayon(joueurs);
        Maquette m = new Maquette();
        List<Etage> etages = new ArrayList<>();
        List<Plateaux.Motif> motifs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            // l'étage du haut est toujours le bleu ciel ; on enlève ceux du bas quand il y en a moins de quatre
            String[] c = COULEURS[n - 1 - i];
            int forme = n - 1 - i; // 0 : le haut
            int y = Plateaux.hauteur(i);
            Masque mq = forme(forme, r);
            etages.add(new Etage(i, y, c[1], c[2], mq));
            motifs.add(motif(forme, c[0], mq));
        }
        int top = etages.getLast().y();
        int decor = r + 56;
        jardin(m, b, r, graine);
        tours(m, b, r, etages);
        enseigne(m, b, r, top);
        nuages(m, b, r, top);
        Plateaux.poser(m, etages, motifs, false);
        m.relier();
        List<PlanArene.Point> spawns = Plateaux.apparitions(etages.getLast(), joueurs, r);
        PlanArene.Point spect = new PlanArene.Point(0.5, top + 16, r + 15.5, 180f, 38f);
        return new Arene(CarteTntRun.QG, m, etages, spawns, spect, r, decor, 6000);
    }

    // ════════════════════════════════════════════════════════════
    //  Les étages
    // ════════════════════════════════════════════════════════════

    /** La forme d'un étage (0 : celui du haut). */
    static Masque forme(int k, int r) {
        int bo = r + 3;
        return switch (k) {
            case 0 -> Masque.de(bo, (x, z) -> d(x, z) <= r - 0.5);
            case 1 -> Masque.de(bo, (x, z) -> {
                // une fleur à six pétales
                double a = Math.atan2(z + 0.5, x + 0.5);
                return d(x, z) <= r * (0.88 + 0.14 * Math.cos(6 * a));
            });
            case 2 -> Masque.de(bo, (x, z) -> {
                // un carré aux coins bien arrondis (super-ellipse)
                double px = Math.abs(x + 0.5) / (r * 0.92);
                double pz = Math.abs(z + 0.5) / (r * 0.92);
                return Math.pow(px, 4) + Math.pow(pz, 4) <= 1.0;
            });
            default -> Masque.de(bo, (x, z) -> d(x, z) <= r + 1.5);
        };
    }

    private static double d(int x, int z) {
        return Math.hypot(x + 0.5, z + 0.5);
    }

    /**
     * Le dessus d'un étage : sa poudre de béton, le bord en béton de la même couleur (on voit où l'étage finit) ; en
     * haut, « QG » écrit en blanc au milieu ; dans la fleur, un cœur plus clair ; en bas, des rayons.
     */
    static Plateaux.Motif motif(int k, String couleur, Masque mq) {
        String poudre = couleur + "_concrete_powder";
        String bord = couleur + "_concrete";
        java.util.Set<Long> qg = new java.util.HashSet<>();
        if (k == 0) {
            int w = Police.largeur("QG");
            Police.pourChaqueBloc("QG", (c, l, i) -> qg.add(cle(c - w / 2, l - Police.HAUTEUR / 2)));
        }
        return (x, z) -> {
            boolean auBord = !mq.contient(x + 1, z) || !mq.contient(x - 1, z) || !mq.contient(x, z + 1)
                    || !mq.contient(x, z - 1);
            if (auBord) {
                return bord;
            }
            if (k == 0 && qg.contains(cle(x, z))) {
                return "white_concrete_powder";
            }
            if (k == 1 && d(x, z) < 3.2) {
                return "pink_concrete_powder";
            }
            if (k == 3 && Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(z + 0.5, x + 0.5)) / 15.0), 4) == 0
                    && d(x, z) > 4) {
                return "magenta_concrete_powder";
            }
            return poudre;
        };
    }

    private static long cle(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    // ════════════════════════════════════════════════════════════
    //  Le jardin du QG, sous l'arène
    // ════════════════════════════════════════════════════════════

    static void jardin(Maquette m, Bruit b, int r, long graine) {
        int ri = r + 24;
        Ile.Forme f = Ile.ronde(b, 0.5, 0.5, ri, 3);
        Pinceau p = new Pinceau(m);
        // les allées en croix et en rond
        for (int x = -ri - 4; x <= ri + 4; x++) {
            for (int z = -ri - 4; z <= ri + 4; z++) {
                if (f.dedans(x, z) < 1) {
                    continue;
                }
                double dd = Math.hypot(x + 0.5, z + 0.5);
                boolean allee = (Math.abs(x) <= 1 || Math.abs(z) <= 1) && dd > 7 || Math.abs(dd - (r + 8)) < 1.3;
                if (allee) {
                    m.poser(x, JARDIN, z, b.hasard(x, 3, z) < 0.25 ? "gravel" : "dirt_path");
                }
            }
        }
        Ile.dessiner(m, b, f, -ri - 5, -ri - 5, ri + 5, ri + 5, JARDIN, 22, 0.9, true);
        // la fontaine au centre (sous l'arène : on la voit en tombant)
        p.disque(0, 0, JARDIN, 6.5, "smooth_quartz");
        p.disque(0, 0, JARDIN, 5.5, "water[level=0]");
        p.disque(0, 0, JARDIN - 1, 5.5, "prismarine");
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                double dd = Math.hypot(dx + 0.5, dz + 0.5);
                if (dd > 5.5 && dd <= 6.6) {
                    m.poser(dx, JARDIN + 1, dz, Etats.dalle("smooth_quartz_slab", "bottom"));
                }
            }
        }
        p.colonne(0, 0, JARDIN, JARDIN + 3, "quartz_pillar[axis=y]");
        m.poser(0, JARDIN + 4, 0, "sea_lantern");
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            m.poser(d[0], JARDIN, d[1], "sea_lantern");
        }
        // cerisiers et buissons sur l'anneau, lampadaires le long des allées, fleurs partout
        SplittableRandom rnd = new SplittableRandom(graine ^ 0x51ED);
        int arbres = 10 + r / 3;
        for (int k = 0; k < arbres; k++) {
            double a = 2 * Math.PI * (k + 0.5) / arbres + rnd.nextDouble() * 0.2;
            double rr = r + 14 + rnd.nextDouble() * 6;
            int x = (int) Math.round(Math.cos(a) * rr);
            int z = (int) Math.round(Math.sin(a) * rr);
            if (Math.abs(x) <= 2 || Math.abs(z) <= 2 || f.dedans(x, z) < 4) {
                continue;
            }
            if (rnd.nextDouble() < 0.7) {
                Decor.cerisier(m, b, x, JARDIN, z, 1 + rnd.nextInt(3));
            } else {
                Decor.buisson(m, b, x, JARDIN, z, 2.2);
            }
        }
        for (int k = 0; k < 8; k++) {
            double a = Math.PI / 4 * k + Math.PI / 8;
            double rr = r + 8 + 2.2;
            int x = (int) Math.round(Math.cos(a) * rr);
            int z = (int) Math.round(Math.sin(a) * rr);
            Decor.lampadaire(m, x, JARDIN, z, 3, "dark_oak");
        }
        for (int x = -ri; x <= ri; x++) {
            for (int z = -ri; z <= ri; z++) {
                Decor.fleurir(m, b, x, JARDIN, z, 0.12, 0.25);
            }
        }
        // les bancs face à la fontaine
        Decor.banc(m, -1, JARDIN, 9, "north", "spruce");
        Decor.banc(m, -1, JARDIN, -10, "south", "spruce");
        // le mât de la radio, rayé rouge et blanc, avec sa lumière en haut
        int mx = ri - 7;
        for (int y = JARDIN + 1; y <= JARDIN + 46; y++) {
            String c = ((y - JARDIN) / 4) % 2 == 0 ? "red_concrete" : "white_concrete";
            m.poser(mx, y, 0, c);
            if ((y - JARDIN) % 8 == 0) {
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    m.poser(mx + d[0], y, d[1], "iron_bars");
                }
            }
        }
        m.poser(mx, JARDIN + 47, 0, "redstone_lamp[lit=true]");
        m.poser(mx, JARDIN + 48, 0, Etats.tige("lightning_rod", "up"));
    }

    // ════════════════════════════════════════════════════════════
    //  Les quatre tours et les chaînes qui portent les étages
    // ════════════════════════════════════════════════════════════

    static void tours(Maquette m, Bruit b, int r, List<Etage> etages) {
        Pinceau p = new Pinceau(m);
        int top = etages.getLast().y();
        int dist = r + 11;
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 4 + Math.PI / 2 * k;
            int tx = (int) Math.round(Math.cos(a) * dist);
            int tz = (int) Math.round(Math.sin(a) * dist);
            int bas = JARDIN - 6;
            int haut = top + 9;
            // le fût : quartz blanc, des bandes de verre bleu ciel
            for (int y = bas; y <= haut; y++) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        boolean coin = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                        if (coin) {
                            continue;
                        }
                        boolean bordFut = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        String c;
                        if (!bordFut) {
                            c = (y - bas) % 9 == 0 ? "sea_lantern" : "smooth_quartz";
                        } else if ((y - bas) % 9 >= 4 && (y - bas) % 9 <= 6 && (dx == 0 || dz == 0)) {
                            c = "light_blue_stained_glass";
                        } else {
                            c = Math.abs(dx) + Math.abs(dz) == 3 ? "quartz_pillar[axis=y]" : "smooth_quartz";
                        }
                        m.poser(tx + dx, y, tz + dz, c);
                    }
                }
            }
            // la base qui s'enfonce en pointe sous le jardin
            for (int i = 1; i <= 6; i++) {
                p.disque(tx, tz, bas - i, Math.max(0.5, 2.6 - i * 0.4), "smooth_quartz");
            }
            // un balcon au sommet, et le toit lilas en pyramide
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (Math.abs(dx) == 3 || Math.abs(dz) == 3) {
                        m.poser(tx + dx, haut, tz + dz, Etats.dalle("smooth_quartz_slab", "top"));
                        m.poser(tx + dx, haut + 1, tz + dz, "white_stained_glass_pane");
                    }
                }
            }
            for (int s = 0; s <= 4; s++) {
                int e = 3 - s;
                int y = haut + 2 + s;
                if (e < 0) {
                    m.poser(tx, y, tz, "end_rod[facing=up]");
                    break;
                }
                for (int dx = -e; dx <= e; dx++) {
                    for (int dz = -e; dz <= e; dz++) {
                        if (Math.abs(dx) == e || Math.abs(dz) == e) {
                            String face = Math.abs(dx) == e && Math.abs(dz) != e ? (dx > 0 ? "west" : "east")
                                    : Math.abs(dz) == e && Math.abs(dx) != e ? (dz > 0 ? "north" : "south") : null;
                            m.poser(tx + dx, y, tz + dz, face == null ? "purpur_block"
                                    : Etats.escalier("purpur_stairs", face, false));
                        } else {
                            m.poser(tx + dx, y, tz + dz, "purpur_block");
                        }
                    }
                }
            }
            m.poser(tx, haut + 1, tz, "lantern[hanging=false,waterlogged=false]");
            // les chaînes : de la tour vers chaque étage, jusqu'au bord de la colonne de jeu (en marches de un bloc :
            // une chaîne ne se pose pas en biais)
            for (Etage e : etages) {
                int x = tx;
                int z = tz;
                int sx = -Integer.signum(tx);
                int sz = -Integer.signum(tz);
                boolean tourX = true;
                int lx = 0;
                int lz = 0;
                boolean lanterne = false;
                while (Math.hypot(x + 0.5, z + 0.5) >= r + 3.5) {
                    if (tourX) {
                        x += sx;
                    } else {
                        z += sz;
                    }
                    if (Math.abs(x - tx) > 2 || Math.abs(z - tz) > 2) {
                        m.poserSiVide(x, e.y() + 2, z, Etats.chaine("iron_chain", tourX ? 'x' : 'z'));
                    }
                    tourX = !tourX;
                    if (!lanterne && Math.hypot(x + 0.5, z + 0.5) < r + 7) {
                        lanterne = true;
                        lx = x;
                        lz = z;
                    }
                }
                // une lanterne pendue au bout de la chaîne
                if (lanterne) {
                    Pieces.lanternePendue(m, lx, e.y() + 2, lz, 1, false);
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  L'enseigne LEQG, au nord
    // ════════════════════════════════════════════════════════════

    static void enseigne(Maquette m, Bruit b, int r, int top) {
        int e = 2;
        String mot = "LEQG";
        int w = Pieces.largeur(mot, e);
        int z = -(r + 30);
        int x0 = -w / 2;
        int yBase = top - 6;
        int hauteur = Police.HAUTEUR * e;
        Pinceau p = new Pinceau(m);
        // le panneau bleu nuit, bordé de quartz, avec des étoiles
        int px1 = x0 - 4;
        int px2 = x0 + w + 3;
        int py1 = yBase - 6;
        int py2 = yBase + hauteur + 3;
        p.boite(px1, py1, z - 1, px2, py2, z - 2, "blue_concrete");
        for (int x = px1; x <= px2; x++) {
            for (int y = py1; y <= py2; y++) {
                if (b.hasard(x, y, 91) < 0.025) {
                    m.poser(x, y, z - 1, "sea_lantern");
                }
            }
        }
        for (int y = py1 - 1; y <= py2 + 1; y++) {
            m.poser(px1 - 1, y, z - 1, "quartz_pillar[axis=y]");
            m.poser(px2 + 1, y, z - 1, "quartz_pillar[axis=y]");
        }
        p.boite(px1 - 1, py2 + 1, z - 1, px2 + 1, py2 + 1, z - 2, "smooth_quartz");
        p.boite(px1 - 1, py1 - 1, z - 1, px2 + 1, py1 - 1, z - 2, "smooth_quartz");
        // les lettres, du bleu ciel au violet (comme le dégradé de l'icône), en relief devant le panneau
        String[] lettres = {"light_blue_concrete", "cyan_terracotta", "magenta_concrete", "purple_concrete"};
        Pieces.mot(m, mot, x0, yBase, z, e, i -> lettres[Math.min(i, lettres.length - 1)]);
        Pieces.mot(m, mot, x0, yBase, z - 1, e, i -> "sea_lantern");
        // un nuage sous le panneau, et deux autres sur les côtés
        Nuage n = new Nuage();
        n.ajouter(new Nuage.Boule(0, z - 1, py1 - 4, w / 2.0 + 6, 7, 4.5));
        n.ajouter(new Nuage.Boule(-w / 2.0 - 4, z + 1, py1 - 3, 8, 6, 3.5));
        n.ajouter(new Nuage.Boule(w / 2.0 + 5, z - 2, py1 - 3, 7, 6, 3.8));
        n.poser(m, (x, zz) -> false);
    }

    // ════════════════════════════════════════════════════════════
    //  Les nuages autour
    // ════════════════════════════════════════════════════════════

    static void nuages(Maquette m, Bruit b, int r, int top) {
        int k = 0;
        for (int i = 0; i < 9; i++) {
            double a = 2 * Math.PI * i / 9 + 0.3;
            double dd = r + 38 + b.hasard(i, 1, 5) * 14;
            double cx = Math.cos(a) * dd;
            double cz = Math.sin(a) * dd;
            if (cz < -(r + 22) && Math.abs(cx) < 40) {
                continue; // devant l'enseigne
            }
            int base = (i % 3 == 0) ? top + 10 + (int) (b.hasard(i, 2, 5) * 12) : JARDIN - 4 + (int) (b.hasard(i, 3, 5) * 10);
            Pieces.amas(b, cx, cz, base, 0.9 + b.hasard(i, 4, 5) * 0.5, 7000 + k++).poser(m, (x, z) -> false);
        }
    }
}
