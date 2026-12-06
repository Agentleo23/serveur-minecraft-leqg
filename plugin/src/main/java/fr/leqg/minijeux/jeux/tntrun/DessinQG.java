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
 * haut, avec « QG » écrit en blanc, puis jaune en fleur, rose aux coins arrondis et violet en bas), entre quatre tours
 * blanches aux toits lilas, cerclées à chaque étage de la couleur de cet étage. Dessous, loin sous l'étage du bas, le
 * jardin du QG flotte sur une île : allées, cerisiers, fontaine, lampadaires, le mât rayé de la radio. Au nord,
 * l'enseigne « LEQG » sur un panneau bleu nuit posé sur un nuage ; au sud, un panneau « QG » qu'on voit depuis chaque
 * étage. Au loin, des petites îles (une maison du QG, un ponton, une éolienne), une montgolfière et un dirigeable LEQG.
 */
final class DessinQG {

    /** Le jardin, sous l'arène. */
    static final int JARDIN = Plateaux.Y_BAS - 32;

    /** Les étages possibles, du haut vers le bas : couleur, nom, couleur du tableau, bordure. */
    private static final String[][] COULEURS = {
            // quatre couleurs bien franches (le lilas et le violet se confondaient)
            {"light_blue", "bleu ciel", "#8ec5fc"},
            {"yellow", "jaune", "#f4d35e"},
            {"pink", "rose", "#f4a6c8"},
            {"purple", "violet", "#9a5ccf"},
    };

    private DessinQG() {
    }

    static Arene dessiner(int joueurs, int nbEtages, long graine) {
        return dessiner(joueurs, nbEtages, graine, true);
    }

    /** {@code etagesPoses} faux : le décor seul, sans les étages ni le mur (pour les tests). */
    static Arene dessiner(int joueurs, int nbEtages, long graine, boolean etagesPoses) {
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
        int decor = r + 90;
        jardin(m, b, r, graine);
        tours(m, b, r, etages);
        enseigne(m, b, r, top);
        panneauSud(m, r);
        nuages(m, b, r, top);
        lointain(m, b, r, top);
        if (etagesPoses) {
            Plateaux.poser(m, etages, motifs, false);
        }
        m.relier();
        List<PlanArene.Point> spawns = Plateaux.apparitions(etages.getLast(), joueurs, r);
        PlanArene.Point spect = new PlanArene.Point(0.5, top + 12, r + 33.5, 180f, 14f);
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
                return "white_concrete_powder"; // le cœur de la fleur jaune
            }
            if (k == 3 && Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(z + 0.5, x + 0.5)) / 15.0), 4) == 0
                    && d(x, z) > 4) {
                return "white_concrete_powder"; // les rayons du violet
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
    //  Les quatre tours, avec une lanterne à chaque étage
    // ════════════════════════════════════════════════════════════

    static void tours(Maquette m, Bruit b, int r, List<Etage> etages) {
        Pinceau p = new Pinceau(m);
        int top = etages.getLast().y();
        int dist = r + 14; // les consoles et le balcon restent hors de l'enceinte, au-delà du mur invisible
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
            // à la hauteur de chaque étage, une bande de sa couleur autour de la tour : on voit à quel étage on est
            for (Etage e : etages) {
                String bande = couleurDe(e) + "_concrete";
                for (int y = e.y(); y <= e.y() + 1; y++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            if ((Math.abs(dx) == 2 || Math.abs(dz) == 2) && !(Math.abs(dx) == 2 && Math.abs(dz) == 2)) {
                                m.poser(tx + dx, y, tz + dz, bande);
                            }
                        }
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
            // à chaque étage, une console de quartz sur le flanc tourné vers l'arène, et une lanterne pendue dessous
            int sx = -Integer.signum(tx);
            int sz = -Integer.signum(tz);
            for (Etage e : etages) {
                int y = e.y() + 3;
                m.poser(tx + 2 * sx, y, tz + 2 * sz, "smooth_quartz");
                m.poser(tx + 3 * sx, y, tz + 3 * sz, Etats.dalle("smooth_quartz_slab", "top"));
                m.poser(tx + 2 * sx, y - 1, tz + 2 * sz, Etats.escalier("quartz_stairs", sx > 0 ? "west" : "east", true));
                Pieces.lanternePendue(m, tx + 3 * sx, y, tz + 3 * sz, 1, false);
            }
        }
    }

    /** Le bloc de couleur d'un étage (« light_blue », « yellow »…), d'après son nom. */
    static String couleurDe(Etage e) {
        for (String[] c : COULEURS) {
            if (c[1].equals(e.nom())) {
                return c[0];
            }
        }
        return "white";
    }

    // ════════════════════════════════════════════════════════════
    //  L'enseigne LEQG, au nord
    // ════════════════════════════════════════════════════════════

    static void enseigne(Maquette m, Bruit b, int r, int top) {
        // lettres d'échelle 2, plus près : toute l'enseigne arrive avec les premiers chunks (le L manquait au bout)
        int e = 2;
        String mot = "LEQG";
        int w = Pieces.largeur(mot, e);
        int z = -(r + 26);
        int x0 = -w / 2;
        int yBase = top + 11; // bien au-dessus des toits des tours du fond : aucune lettre n'est cachée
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
        // les lettres, du blanc au magenta, claires sur le bleu nuit, en relief devant le panneau
        String[] lettres = {"white_concrete", "light_blue_concrete", "pink_concrete", "magenta_concrete"};
        Pieces.mot(m, mot, x0, yBase, z, e, i -> lettres[Math.min(i, lettres.length - 1)]);
        Pieces.mot(m, mot, x0, yBase, z - 1, e, i -> "sea_lantern");
        // un nuage sous le panneau, et deux autres sur les côtés
        Nuage n = new Nuage();
        n.ajouter(new Nuage.Boule(0, z - 1, py1 - 4, w / 2.0 + 6, 7, 4.5));
        n.ajouter(new Nuage.Boule(-w / 2.0 - 4, z + 1, py1 - 3, 8, 6, 3.5));
        n.ajouter(new Nuage.Boule(w / 2.0 + 5, z - 2, py1 - 3, 7, 6, 3.8));
        Pieces.nuage(m, n, (x, zz) -> false, 3, true, false);
    }

    /**
     * Au sud, un panneau « QG » tourné vers l'arène, à la hauteur des étages : de chaque étage, on a un repère (la
     * grande enseigne du nord n'est lisible que depuis les spectateurs). Assez bas pour ne pas cacher les étages aux
     * spectateurs, qui sont plus haut et plus loin derrière lui.
     */
    static void panneauSud(Maquette m, int r) {
        int e = 3;
        String mot = "QG";
        int w = Pieces.largeur(mot, e);
        int z = r + 24;
        int x0 = -w / 2;
        int yBase = Plateaux.Y_BAS;
        int h = Police.HAUTEUR * e;
        Pinceau p = new Pinceau(m);
        int px1 = x0 - 3;
        int px2 = x0 + w + 2;
        int py1 = yBase - 2;
        int py2 = Math.min(yBase + h + 1, Plateaux.Y_BAS + 22);
        p.boite(px1, py1, z + 1, px2, py2, z + 2, "blue_concrete");
        for (int y = py1 - 1; y <= py2 + 1; y++) {
            m.poser(px1 - 1, y, z + 1, "quartz_pillar[axis=y]");
            m.poser(px2 + 1, y, z + 1, "quartz_pillar[axis=y]");
        }
        p.boite(px1 - 1, py2 + 1, z + 1, px2 + 1, py2 + 1, z + 2, "smooth_quartz");
        p.boite(px1 - 1, py1 - 1, z + 1, px2 + 1, py1 - 1, z + 2, "smooth_quartz");
        Pieces.motVersLeNord(m, mot, x0, yBase, z, e, i -> i == 0 ? "white_concrete" : "light_blue_concrete");
        Pieces.motVersLeNord(m, mot, x0, yBase, z + 1, e, i -> "sea_lantern");
        // posé sur un nuage, comme la grande enseigne
        Nuage n = new Nuage();
        n.ajouter(new Nuage.Boule(0, z + 2, py1 - 4, w / 2.0 + 5, 5, 3.5));
        Pieces.nuage(m, n, (x, zz) -> false, 3, true, false);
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
            boolean haut = i % 3 == 0;
            int base = haut ? top + 10 + (int) (b.hasard(i, 2, 5) * 12) : JARDIN - 4 + (int) (b.hasard(i, 3, 5) * 10);
            // les nuages hauts restent minces et éclairés dessous : vus d'en dessous, ils ne font plus orage
            Pieces.nuage(m, Pieces.amas(b, cx, cz, base, 0.9 + b.hasard(i, 4, 5) * 0.5, 7000 + k++), (x, z) -> false,
                    haut ? 2 : 0, haut, false);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Au loin : petites îles, montgolfière, dirigeable
    // ════════════════════════════════════════════════════════════

    static void lointain(Maquette m, Bruit b, int r, int top) {
        // quatre petites îles, loin autour (pas au nord, derrière l'enseigne, ni au sud, devant les spectateurs)
        double[] angles = {Math.toRadians(15), Math.toRadians(150), Math.toRadians(205), Math.toRadians(330)};
        int[] hauteurs = {62, 88, 74, 80};
        for (int i = 0; i < angles.length; i++) {
            double d = r + 52 + b.hasard(i, 21, 3) * 22;
            int cx = (int) Math.round(Math.cos(angles[i]) * d);
            int cz = (int) Math.round(Math.sin(angles[i]) * d);
            int sol = hauteurs[i];
            double ri = 6.5 + b.hasard(i, 22, 3) * 2;
            Ile.Forme f = Ile.ronde(b, cx + 0.5, cz + 0.5, ri, 1.5);
            int e = (int) Math.ceil(ri) + 3;
            Ile.dessiner(m, b, f, cx - e, cz - e, cx + e, cz + e, sol, 12, 0.85, true);
            switch (i) {
                case 0 -> maison(m, cx, sol, cz);
                case 1 -> eolienne(m, cx, sol, cz);
                case 2 -> ponton(m, cx, sol, cz, (int) Math.round(ri));
                default -> {
                    maison(m, cx - 1, sol, cz + 1);
                    Decor.cerisier(m, b, cx + 4, sol, cz - 3, 1);
                }
            }
            for (int x = cx - e; x <= cx + e; x++) {
                for (int z = cz - e; z <= cz + e; z++) {
                    Decor.fleurir(m, b, x, sol, z, 0.1, 0.3);
                }
            }
        }
        // une montgolfière aux couleurs du QG, à l'est
        Pieces.montgolfiere(m, r + 46, top - 10, 18, 5.5, new String[]{"light_blue_wool", "white_wool", "pink_wool"});
        // à l'ouest, assez haut et à l'écart de l'enseigne : vu des spectateurs, il ne la double pas
        dirigeable(m, -(r + 56), top + 22, 4);
    }

    /** Une petite maison du QG : murs blancs, toit lilas, porte, fenêtres, lanterne. */
    static void maison(Maquette m, int cx, int sol, int cz) {
        Pinceau p = new Pinceau(m);
        p.boite(cx - 3, sol, cz - 3, cx + 3, sol, cz + 3, "spruce_planks");
        p.murs(cx - 3, sol + 1, cz - 3, cx + 3, sol + 4, cz + 3, "white_concrete");
        for (int y = sol + 1; y <= sol + 4; y++) {
            for (int[] c : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
                m.poser(cx + c[0], y, cz + c[1], "quartz_pillar[axis=y]");
            }
        }
        // fenêtres et porte, côté sud
        m.poser(cx - 2, sol + 2, cz + 3, "light_blue_stained_glass");
        m.poser(cx + 2, sol + 2, cz + 3, "light_blue_stained_glass");
        m.poser(cx - 3, sol + 2, cz, "light_blue_stained_glass");
        m.poser(cx + 3, sol + 2, cz, "light_blue_stained_glass");
        m.poser(cx, sol + 1, cz + 3, Etats.porte("spruce_door", "south", false, false, false));
        m.poser(cx, sol + 2, cz + 3, Etats.porte("spruce_door", "south", true, false, false));
        m.poser(cx, sol + 3, cz + 4, Etats.lanterne("lantern", true));
        m.poser(cx, sol + 4, cz + 4, Etats.dalle("smooth_quartz_slab", "bottom"));
        // le toit lilas en pente
        for (int s = 0; s <= 3; s++) {
            int y = sol + 5 + s;
            int e = 4 - s;
            for (int dx = -e; dx <= e; dx++) {
                m.poser(cx + dx, y, cz - e, Etats.escalier("purpur_stairs", "south", false));
                m.poser(cx + dx, y, cz + e, Etats.escalier("purpur_stairs", "north", false));
            }
            for (int dz = -e + 1; dz <= e - 1; dz++) {
                m.poser(cx - e, y, cz + dz, Etats.escalier("purpur_stairs", "east", false));
                m.poser(cx + e, y, cz + dz, Etats.escalier("purpur_stairs", "west", false));
                for (int dx = -e + 1; dx <= e - 1; dx++) {
                    m.poser(cx + dx, y, cz + dz, "purpur_block");
                }
            }
        }
        m.poser(cx, sol + 9, cz, "end_rod[facing=up]");
    }

    /** Une éolienne blanche : un mât, une nacelle et trois pales tournées vers le centre de l'arène. */
    static void eolienne(Maquette m, int cx, int sol, int cz) {
        int haut = sol + 22;
        for (int y = sol + 1; y <= haut; y++) {
            m.poser(cx, y, cz, y % 6 == 0 ? "light_blue_concrete" : "white_concrete");
        }
        m.poser(cx, haut + 1, cz, "white_concrete");
        m.poser(cx, haut + 1, cz + 1, "white_concrete");
        m.poser(cx, haut + 1, cz - 1, "quartz_block");
        // les pales : dans le plan x-y (visibles du sud et du nord), autour du moyeu
        int hz = cz + 2;
        m.poser(cx, haut + 1, hz, "light_blue_concrete");
        for (int k = 0; k < 3; k++) {
            double a = Math.PI / 2 + 2 * Math.PI * k / 3;
            for (int i = 1; i <= 9; i++) {
                int x = cx + (int) Math.round(Math.cos(a) * i);
                int y = haut + 1 + (int) Math.round(Math.sin(a) * i);
                m.poser(x, y, hz, i == 9 ? "pink_concrete" : "white_concrete");
            }
        }
    }

    /** Un ponton de bois qui avance dans le vide, avec deux lanternes au bout. */
    static void ponton(Maquette m, int cx, int sol, int cz, int ri) {
        for (int i = ri - 2; i <= ri + 8; i++) {
            for (int dz = -1; dz <= 1; dz++) {
                m.poser(cx + i, sol, cz + dz, "spruce_planks");
            }
            m.poser(cx + i, sol - 1, cz, Etats.dalle("spruce_slab", "top"));
            if (i % 3 == 0) {
                m.poser(cx + i, sol + 1, cz - 1, "spruce_fence");
                m.poser(cx + i, sol + 1, cz + 1, "spruce_fence");
            }
        }
        m.poser(cx + ri + 8, sol + 1, cz - 1, "spruce_fence");
        m.poser(cx + ri + 8, sol + 1, cz + 1, "spruce_fence");
        m.poser(cx + ri + 8, sol + 2, cz - 1, Etats.lanterne("lantern", false));
        m.poser(cx + ri + 8, sol + 2, cz + 1, Etats.lanterne("lantern", false));
        m.poser(cx + ri + 7, sol + 1, cz, "barrel[facing=up,open=false]");
    }

    /**
     * Un dirigeable LEQG, immobile (des blocs, pas une entité) : une coque allongée bleu ciel et blanche, des ailerons,
     * une nacelle, et « LEQG » sur son flanc sud.
     */
    static void dirigeable(Maquette m, int cx, int cy, int cz) {
        double lx = 17;
        double ry = 6;
        for (int dx = (int) -lx; dx <= lx; dx++) {
            for (int dy = (int) -ry; dy <= ry; dy++) {
                for (int dz = (int) -ry; dz <= ry; dz++) {
                    double q = (dx * dx) / (lx * lx) + (dy * dy + dz * dz) / (ry * ry);
                    if (q > 1 || q < 0.55) {
                        continue;
                    }
                    String c = Math.floorMod(dx, 8) < 2 ? "white_concrete" : "light_blue_concrete";
                    m.poser(cx + dx, cy + dy, cz + dz, c);
                }
            }
        }
        // les ailerons à l'arrière (est)
        for (int i = 0; i < 5; i++) {
            for (int j = 1; j <= 4 - i / 2; j++) {
                m.poser(cx + (int) lx - 3 + i, cy + 4 + j, cz, "pink_concrete");
                m.poser(cx + (int) lx - 3 + i, cy - 4 - j, cz, "pink_concrete");
                m.poser(cx + (int) lx - 3 + i, cy, cz + 4 + j, "pink_concrete");
                m.poser(cx + (int) lx - 3 + i, cy, cz - 4 - j, "pink_concrete");
            }
        }
        // la nacelle
        Pinceau p = new Pinceau(m);
        p.boite(cx - 4, cy - 8, cz - 1, cx + 4, cy - 7, cz + 1, "white_concrete");
        for (int x = cx - 3; x <= cx + 3; x += 2) {
            m.poser(x, cy - 7, cz + 1, "light_blue_stained_glass");
            m.poser(x, cy - 7, cz - 1, "light_blue_stained_glass");
        }
        m.poser(cx - 3, cy - 6, cz, "iron_chain[axis=y,waterlogged=false]");
        m.poser(cx + 3, cy - 6, cz, "iron_chain[axis=y,waterlogged=false]");
        // « LEQG » sur le flanc sud, devant la coque
        int w = Pieces.largeur("LEQG", 1);
        p.boite(cx - w / 2 - 2, cy - 4, cz + (int) ry, cx - w / 2 + w + 1, cy + 5, cz + (int) ry, "blue_concrete");
        Pieces.mot(m, "LEQG", cx - w / 2, cy - 3, cz + (int) ry + 1, 1, i -> "white_concrete");
    }
}
