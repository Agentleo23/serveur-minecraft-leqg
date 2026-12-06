package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Ile;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

import java.util.ArrayList;
import java.util.List;

/**
 * La carte « La Mine » du TNT Run (logique pure, testée) : une immense caverne fermée, au fond de la terre, bien
 * éclairée. Les étages (sable, sable rouge, gravier, terre battue) ont des bords irréguliers, comme des éboulis ; six
 * poteaux de sapin les entourent, avec leurs lanternes et leurs braseros de lave, et une large fenêtre au sud pour les
 * spectateurs. Les parois mêlent pierre, ardoise des profondeurs et tuf, avec des filons de minerai, des géodes
 * d'améthyste aux cristaux lumineux, du lichen luisant, des fissures de lumière et des stalactites ; une voie de
 * wagonnets fait le tour sur une corniche, des lanternes pendent de la voûte ; au fond, un lac souterrain au lit
 * d'argile, où brillent des cornichons de mer. Sur la paroi du nord, « LEQG » en lettres de lumière dorée.
 */
final class DessinMine {

    /** Le fond de la caverne. */
    static final int FOND = 58;
    /** Le niveau du lac. */
    static final int LAC = 66;
    /** Épaisseur des parois. */
    static final double PAROI = 5.0;
    /** La paroi la plus proche du centre (le bruit la rapproche au plus de 12 %). */
    static final double PAROI_MIN = 0.88;
    /** Nombre de poteaux de l'échafaudage. */
    static final int POTEAUX = 6;
    /** Largeur de la fenêtre laissée au sud, entre deux poteaux, pour les spectateurs. */
    static final int FENETRE = 10;

    private static final String[][] SOLS = {
            // dessus, bord, nom, couleur, éclats
            {"sand", "sandstone", "sable", "#e7d9a6", "smooth_sandstone"},
            {"red_sand", "red_sandstone", "sable rouge", "#c8743a", "smooth_red_sandstone"},
            {"gravel", "andesite", "gravier", "#8c8c8c", "cobblestone"},
            {"brown_concrete_powder", "brown_concrete", "terre battue", "#7a5232", "coarse_dirt"},
    };

    private static final String[] MINERAIS = {
            "coal_ore", "iron_ore", "copper_ore", "gold_ore", "redstone_ore[lit=false]", "lapis_ore", "diamond_ore",
            "emerald_ore"};
    private static final String[] MINERAIS_PROFONDS = {
            "deepslate_coal_ore", "deepslate_iron_ore", "deepslate_copper_ore", "deepslate_gold_ore",
            "deepslate_redstone_ore[lit=false]", "deepslate_lapis_ore", "deepslate_diamond_ore",
            "deepslate_emerald_ore"};

    private DessinMine() {
    }

    /** La forme de la caverne (l'intérieur est vide, la paroi l'entoure). */
    record Caverne(Bruit b, double rh, int cy, double ry) {

        /** 1 sur la paroi intérieure, moins dedans, plus dans la roche. */
        double q(int x, int y, int z) {
            double dx = x + 0.5;
            double dy = y + 0.5 - cy;
            double dz = z + 0.5;
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double ux = len < 1e-9 ? 0 : dx / len;
            double uy = len < 1e-9 ? 0 : dy / len;
            double uz = len < 1e-9 ? 0 : dz / len;
            // la paroi bosselée : un bruit qui ne dépend que de la direction (pas de trous, pas de bulles)
            double n = b.lisse(ux * 22 + uy * 9 + 400, uz * 22 - uy * 13 + 200, 5.0) * 0.65
                    + b.lisse(ux * 60 + 900, uz * 60 + uy * 41, 6.0) * 0.35;
            double f = 1 + (n - 0.5) * 0.24;
            double h = rh * f;
            double v = ry * f;
            return Math.sqrt((dx * dx + dz * dz) / (h * h) + (dy * dy) / (v * v));
        }
    }

    static Arene dessiner(int joueurs, int nbEtages, long graine) {
        return dessiner(joueurs, nbEtages, graine, true);
    }

    /** {@code etagesPoses} faux : le décor seul, sans les étages ni le mur (pour les tests). */
    static Arene dessiner(int joueurs, int nbEtages, long graine, boolean etagesPoses) {
        int n = Math.max(ReglagesTntRun.ETAGES_MIN, Math.min(ReglagesTntRun.ETAGES_MAX, nbEtages));
        Bruit b = new Bruit(graine ^ 0x4D494E45L);
        int r = Plateaux.rayon(joueurs);
        Maquette m = new Maquette();
        List<Etage> etages = new ArrayList<>();
        List<Plateaux.Motif> motifs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int k = n - 1 - i; // 0 : le haut
            String[] s = SOLS[k];
            Masque mq = forme(new Bruit(graine + 31L * k), r, k);
            etages.add(new Etage(i, Plateaux.hauteur(i), s[2], s[3], mq));
            motifs.add(motif(b, s, mq, k));
        }
        int top = etages.getLast().y();
        int yHaut = top + 34;
        double ry = (yHaut - FOND) / 2.0;
        int cy = (int) Math.round((yHaut + FOND) / 2.0);
        Caverne c = new Caverne(b, r + 34, cy, ry);
        int decor = (int) Math.ceil((r + 34) * 1.13 + PAROI + 2);
        Masque union = Plateaux.union(etages);
        List<int[]> surface = parois(m, b, c, decor, yHaut);
        lac(m, b, c, decor);
        int[] panneau = enseigne(m, c, r, top);
        stalactites(m, b, c, union, decor, yHaut, panneau);
        echafaudage(m, b, r, etages);
        corniche(m, c, etages.get(Math.min(1, etages.size() - 1)).y());
        lanternesDeLaVoute(m, b, c, r, yHaut);
        habiller(m, b, c, surface);
        lumieres(m, c, union, decor, yHaut);
        if (etagesPoses) {
            Plateaux.poser(m, etages, motifs, true);
        }
        m.relier();
        List<PlanArene.Point> spawns = Plateaux.apparitions(etages.getLast(), joueurs, r);
        // les spectateurs : au sud, à hauteur des étages, devant la fenêtre de l'échafaudage ; l'enseigne dans l'axe
        // (à peine au-dessus de l'étage du haut : il ne cache ni l'enseigne ni les étages du dessous)
        PlanArene.Point spect = new PlanArene.Point(0.5, Math.max(Plateaux.Y_BAS + 6, top + 2), r + 21.5, 180f, 12f);
        // la limite des spectateurs : un peu en deçà de la paroi la plus proche (on ne passe plus à travers)
        Arene.Limite limite = new Arene.Limite(0.5, cy + 0.5, 0.5, c.rh() * PAROI_MIN - 2, c.ry() * PAROI_MIN - 2);
        return new Arene(CarteTntRun.MINE, m, etages, spawns, spect, r, decor, 18000, limite);
    }

    // ════════════════════════════════════════════════════════════
    //  Les étages
    // ════════════════════════════════════════════════════════════

    /** Un éboulis : un disque aux bords irréguliers, d'un seul tenant (on ne pose jamais d'îlot). */
    static Masque forme(Bruit b, int r, int k) {
        double rayon = r * (k == 3 ? 1.04 : k == 0 ? 0.92 : 0.97);
        Ile.Forme f = Ile.ronde(b, 0.5, 0.5, rayon, 2.2 + k * 0.4);
        int bo = r + 4;
        Masque m = Masque.de(bo, (x, z) -> f.dedans(x, z) >= 0 && Math.hypot(x + 0.5, z + 0.5) <= r + 2.5);
        return m.seulTenant();
    }

    static Plateaux.Motif motif(Bruit b, String[] s, Masque mq, int k) {
        return (x, z) -> {
            boolean auBord = !mq.contient(x + 1, z) || !mq.contient(x - 1, z) || !mq.contient(x, z + 1)
                    || !mq.contient(x, z - 1);
            if (auBord) {
                return s[1];
            }
            // des plaques plus sombres, comme du sable tassé
            double t = b.lisse(x + 300 * k, z - 200 * k, 3.0);
            return t > 0.78 ? s[4] : s[0];
        };
    }

    // ════════════════════════════════════════════════════════════
    //  La caverne
    // ════════════════════════════════════════════════════════════

    /** Les parois ; renvoie les blocs de leur surface intérieure (à habiller ensuite : lichen, cristaux, lumières). */
    static List<int[]> parois(Maquette m, Bruit b, Caverne c, int decor, int yHaut) {
        double ep = PAROI / c.rh();
        List<int[]> surface = new ArrayList<>();
        for (int x = -decor; x <= decor; x++) {
            for (int z = -decor; z <= decor; z++) {
                for (int y = FOND - 8; y <= yHaut + 10; y++) {
                    double q = c.q(x, y, z);
                    if (q < 1 || q > 1 + ep) {
                        continue;
                    }
                    boolean surf = q < 1 + ep * 0.3;
                    m.poser(x, y, z, roche(b, x, y, z, surf));
                    if (surf) {
                        surface.add(new int[]{x, y, z});
                    }
                }
            }
        }
        return surface;
    }

    /** Les six directions : décalage, et nom de la face (vue du bloc d'air vers la paroi). */
    private static final int[][] DIRS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final String[] FACES = {"east", "west", "up", "down", "south", "north"};

    /**
     * Habille la surface intérieure de la paroi, là où elle touche l'air de la caverne (jamais sous l'eau) : des
     * plaques de lichen luisant (environ 15 %), des fissures de lumière (shroomlight, grenouillère ocre), des cristaux
     * d'améthyste éclairés dans les géodes, et des lumières invisibles contre la paroi : elle n'est jamais noire.
     */
    static void habiller(Maquette m, Bruit b, Caverne c, List<int[]> surface) {
        for (int[] w : surface) {
            int x = w[0];
            int y = w[1];
            int z = w[2];
            String roche = m.id(x, y, z);
            if (roche == null) {
                continue;
            }
            boolean geode = roche.contains("amethyst");
            // une fissure de lumière : quelques blocs de la paroi
            if (!geode && b.hasard(x, y + 913, z) < 0.006) {
                String lum = b.hasard(z, y, x + 5) < 0.5 ? "shroomlight" : "ochre_froglight[axis=y]";
                for (int[] d : DIRS) {
                    if (b.hasard(x + d[0], y + d[1] + 17, z + d[2]) < 0.6 && m.id(x + d[0], y + d[1], z + d[2]) != null
                            && c.q(x + d[0], y + d[1], z + d[2]) >= 1) {
                        m.poser(x + d[0], y + d[1], z + d[2], lum);
                    }
                }
                m.poser(x, y, z, lum);
                continue;
            }
            for (int i = 0; i < DIRS.length; i++) {
                int ax = x + DIRS[i][0];
                int ay = y + DIRS[i][1];
                int az = z + DIRS[i][2];
                if (!m.vide(ax, ay, az) || ay <= LAC || c.q(ax, ay, az) >= 1) {
                    continue;
                }
                // la face de la paroi vue depuis le bloc d'air : l'opposé de la direction
                String face = FACES[i ^ 1];
                if (geode) {
                    if (b.hasard(ax, ay + 31, az) < 0.45) {
                        m.poser(ax, ay, az, "amethyst_cluster[facing=" + FACES[i] + ",waterlogged=false]");
                        int lx = ax + DIRS[i][0];
                        int ly = ay + DIRS[i][1];
                        int lz = az + DIRS[i][2];
                        if (m.vide(lx, ly, lz) && c.q(lx, ly, lz) < 1) {
                            m.poser(lx, ly, lz, "light[level=10]");
                        }
                    }
                } else if (b.lisse(x * 0.9 + y * 0.4 + 300, z * 0.9 - y * 0.5, 3.5) > 0.74) {
                    m.poser(ax, ay, az, "glow_lichen[down=" + face.equals("down") + ",east=" + face.equals("east")
                            + ",north=" + face.equals("north") + ",south=" + face.equals("south") + ",up="
                            + face.equals("up") + ",waterlogged=false,west=" + face.equals("west") + "]");
                } else if (b.hasard(ax, ay + 57, az) < 0.035) {
                    m.poser(ax, ay, az, "light[level=11]");
                }
                break; // une seule décoration par bloc de paroi
            }
        }
    }

    /** La roche de la paroi : ardoise en bas, pierre en haut, des bandes de tuf, des minerais et des géodes. */
    static String roche(Bruit b, int x, int y, int z, boolean surface) {
        double bande = b.lisse(x * 0.3 + y * 2.0, z * 0.3 - y * 1.3, 4.0);
        boolean profond = y + (b.hasard(x, y, z) - 0.5) * 6 < 96;
        if (surface) {
            double geode = b.lisse(x + 711, z * 0.8 + y * 0.9, 6.0);
            if (geode > 0.83) {
                return b.hasard(x, y + 7, z) < 0.2 ? "budding_amethyst" : "amethyst_block";
            }
            if (geode > 0.79) {
                return "calcite";
            }
            double h = b.hasard(x, y, z);
            if (h < 0.045) {
                String[] liste = profond ? MINERAIS_PROFONDS : MINERAIS;
                double t = b.hasard(z, y, x);
                // les minerais communs sont plus fréquents
                int i = t < 0.32 ? 0 : t < 0.55 ? 1 : t < 0.72 ? 2 : t < 0.82 ? 3 : t < 0.9 ? 4 : t < 0.95 ? 5
                        : t < 0.985 ? 6 : 7;
                return liste[i];
            }
        }
        if (bande > 0.72) {
            return "tuff";
        }
        if (bande < 0.16) {
            return profond ? "cobbled_deepslate" : "andesite";
        }
        return profond ? "deepslate[axis=y]" : "stone";
    }

    /** Le lac souterrain au fond, avec des îlots de roche qui en sortent. */
    static void lac(Maquette m, Bruit b, Caverne c, int decor) {
        for (int x = -decor; x <= decor; x++) {
            for (int z = -decor; z <= decor; z++) {
                for (int y = FOND - 6; y <= LAC; y++) {
                    if (c.q(x, y, z) < 1 && m.vide(x, y, z)) {
                        m.poser(x, y, z, "water[level=0]");
                    }
                }
            }
        }
        // le lit du lac : argile et gravier (plus de blocs pâles éparpillés), avec des cornichons de mer qui brillent
        for (int x = -decor; x <= decor; x++) {
            for (int z = -decor; z <= decor; z++) {
                for (int y = FOND - 6; y <= LAC; y++) {
                    if (!m.est(x, y, z, "water") || m.est(x, y - 1, z, "water") || m.vide(x, y - 1, z)) {
                        continue;
                    }
                    m.poser(x, y - 1, z, b.lisse(x + 51, z - 77, 4.0) > 0.55 ? "gravel" : "clay");
                    if (b.hasard(x, y + 71, z) < 0.025) {
                        m.poser(x, y, z, "sea_pickle[pickles=" + (3 + (int) (b.hasard(z, y, x) * 2))
                                + ",waterlogged=true]");
                    }
                    break;
                }
            }
        }
        // les îlots : des pitons de roche moussus
        Pinceau p = new Pinceau(m);
        for (int i = 0; i < 7; i++) {
            double a = 2 * Math.PI * i / 7 + b.hasard(i, 1, 9);
            double d = c.rh() * (0.35 + b.hasard(i, 2, 9) * 0.3);
            int x = (int) Math.round(Math.cos(a) * d);
            int z = (int) Math.round(Math.sin(a) * d);
            int h = 3 + (int) (b.hasard(i, 3, 9) * 7);
            for (int y = FOND; y <= LAC + h; y++) {
                double rr = 2.4 * (1 - (double) (y - FOND) / (LAC + h - FOND + 1)) + 0.6;
                p.disque(x, z, y, rr, y > LAC ? "mossy_cobblestone" : "cobbled_deepslate");
            }
            m.poser(x, LAC + h + 1, z, "moss_carpet");
            if (i % 2 == 0) {
                m.poser(x, LAC + h + 1, z, Etats.lanterne("lantern", false));
            }
        }
    }

    /** Des stalactites de spéléothème (dripstone) au plafond, hors de la colonne de jeu. */
    /**
     * @param panneau {x1, x2, z} de l'enseigne : aucune stalactite devant elle (elles cachaient les lettres)
     */
    static void stalactites(Maquette m, Bruit b, Caverne c, Masque union, int decor, int yHaut, int[] panneau) {
        for (int x = -decor; x <= decor; x += 3) {
            for (int z = -decor; z <= decor; z += 3) {
                int sx = x + (int) (b.hasard(x, 5, z) * 3);
                int sz = z + (int) (b.hasard(z, 5, x) * 3);
                if (b.hasard(sx, 6, sz) > 0.45 || Plateaux.pres(union, sx, sz, 3)) {
                    continue;
                }
                if (sx >= panneau[0] - 4 && sx <= panneau[1] + 4 && sz <= panneau[2] + 16) {
                    continue; // devant l'enseigne
                }
                // le plafond : le premier bloc vide en descendant depuis le haut
                int plafond = Integer.MIN_VALUE;
                for (int y = yHaut + 8; y > c.cy(); y--) {
                    if (c.q(sx, y, sz) < 1) {
                        plafond = y;
                        break;
                    }
                }
                if (plafond == Integer.MIN_VALUE || !m.est(sx, plafond + 1, sz, "stone")
                        && !m.est(sx, plafond + 1, sz, "tuff") && !m.est(sx, plafond + 1, sz, "andesite")) {
                    continue;
                }
                m.poser(sx, plafond + 1, sz, "dripstone_block");
                int len = 2 + (int) (b.hasard(sx, 7, sz) * 5);
                for (int i = 0; i < len; i++) {
                    String epais = i == len - 1 ? "tip" : i == len - 2 ? "frustum" : i == 0 ? "base" : "middle";
                    if (len == 2) {
                        epais = i == 0 ? "frustum" : "tip";
                    }
                    m.poser(sx, plafond - i, sz, "pointed_dripstone[thickness=" + epais
                            + ",vertical_direction=down,waterlogged=false]");
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  L'échafaudage de la mine
    // ════════════════════════════════════════════════════════════

    /**
     * L'échafaudage : six poteaux de sapin (posés sur des socles de roche qui sortent du lac), un anneau de poutres en
     * haut et un en bas, des braseros de lave et des lanternes aux poteaux à chaque étage. Entre les deux poteaux du
     * sud, ni poutre ni rien : une fenêtre d'au moins {@link #FENETRE} blocs, d'où les spectateurs voient tous les
     * étages.
     */
    static void echafaudage(Maquette m, Bruit b, int r, List<Etage> etages) {
        int rs = rayonEchafaudage(r);
        int top = etages.getLast().y();
        int[][] pts = poteaux(rs);
        Pinceau p = new Pinceau(m);
        for (int k = 0; k < POTEAUX; k++) {
            int x = pts[k][0];
            int z = pts[k][1];
            // le socle de roche qui sort du lac, puis le poteau
            for (int y = FOND; y <= LAC + 1; y++) {
                double rr = 2.2 - 1.0 * (y - FOND) / (LAC + 1 - FOND);
                p.disque(x, z, y, rr, y > LAC ? "mossy_cobblestone" : "cobbled_deepslate");
            }
            for (int y = LAC + 2; y <= top + 4; y++) {
                m.poser(x, y, z, Etats.axe("spruce_log", 'y'));
            }
            m.poser(x, top + 5, z, Etats.lanterne("lantern", false));
        }
        // deux anneaux de poutres (en haut, et sous l'étage du bas), sauf la fenêtre du sud ; en haut, rien non plus au
        // nord (la poutre passait devant l'enseigne)
        for (int y : new int[]{etages.getFirst().y() - 1, top + 4}) {
            for (int k = 0; k < POTEAUX; k++) {
                if (fenetre(k) || (y > top && k == 4)) {
                    continue;
                }
                int[] a = pts[k];
                int[] c = pts[(k + 1) % POTEAUX];
                poutre(m, a[0], a[1], c[0], c[1], y);
            }
        }
        for (Etage e : etages) {
            for (int k = 0; k < POTEAUX; k++) {
                int x = pts[k][0];
                int z = pts[k][1];
                // vers l'extérieur du poteau, pour ne pas toucher la colonne de jeu
                int ox = Integer.signum(x);
                int oz = Integer.signum(z);
                if (Math.abs(x) >= Math.abs(z)) {
                    oz = 0;
                } else {
                    ox = 0;
                }
                if (k % 2 == 0) {
                    m.poserSiVide(x + ox, e.y() - 1, z + oz, "lava_cauldron");
                } else {
                    Pieces.lanternePendue(m, x + ox, e.y() - 1, z + oz, 1, false);
                    m.poserSiVide(x + ox, e.y() - 1, z + oz, Etats.axe("stripped_spruce_log", ox != 0 ? 'x' : 'z'));
                }
            }
        }
    }

    /**
     * Le rayon du cercle des poteaux : les poutres (droites d'un poteau à l'autre) passent hors de l'enceinte, au-delà
     * du mur invisible (avant la 2.13.1, à r + 7 : elles traversaient l'air autour des étages).
     */
    static int rayonEchafaudage(int r) {
        return r + 15;
    }

    /** Les six poteaux en cercle ; le sud (z positif) tombe au milieu de deux poteaux. */
    static int[][] poteaux(int rs) {
        int[][] pts = new int[POTEAUX][];
        for (int k = 0; k < POTEAUX; k++) {
            double a = 2 * Math.PI * k / POTEAUX;
            pts[k] = new int[]{(int) Math.round(Math.cos(a) * rs), (int) Math.round(Math.sin(a) * rs)};
        }
        return pts;
    }

    /** Entre le poteau {@code k} et le suivant : la fenêtre du sud (pas de poutre). */
    static boolean fenetre(int k) {
        return k == 1; // de 60° à 120° : le sud (90°) au milieu
    }

    /** Une poutre droite en sapin entre deux poteaux. */
    static void poutre(Maquette m, int x1, int z1, int x2, int z2, int y) {
        int dx = x2 - x1;
        int dz = z2 - z1;
        int pas = Math.max(Math.abs(dx), Math.abs(dz));
        char axe = Math.abs(dx) >= Math.abs(dz) ? 'x' : 'z';
        for (int i = 1; i < pas; i++) {
            int x = (int) Math.round(x1 + dx * (double) i / pas);
            int z = (int) Math.round(z1 + dz * (double) i / pas);
            m.poserSiVide(x, y, z, Etats.axe("stripped_spruce_log", axe));
        }
    }

    // ════════════════════════════════════════════════════════════
    //  L'enseigne LEQG et les lumières
    // ════════════════════════════════════════════════════════════

    /** L'enseigne LEQG dans son alcôve ; renvoie {x1, x2, z} de son panneau. */
    static int[] enseigne(Maquette m, Caverne c, int r, int top) {
        int e = 2;
        String mot = "LEQG";
        int w = Pieces.largeur(mot, e);
        int x0 = -w / 2;
        int yBase = top; // au-dessus du plan de l'étage du haut : vu des spectateurs, l'étage ne cache pas les lettres
        int h = Police.HAUTEUR * e;
        // le panneau : devant la paroi du nord, en planches de sapin cerclées de rondins ; on remplit jusqu'à la roche
        int zp = -(int) Math.round(c.rh() * 0.70); // assez avant : en haut, la voûte se resserre
        int px1 = x0 - 3;
        int px2 = x0 + w + 2;
        int py1 = yBase - 3;
        int py2 = yBase + h + 2;
        for (int x = px1 - 1; x <= px2 + 1; x++) {
            for (int y = py1 - 1; y <= py2 + 1; y++) {
                boolean cadre = x == px1 - 1 || x == px2 + 1 || y == py1 - 1 || y == py2 + 1;
                m.poser(x, y, zp, cadre ? Etats.axe("spruce_log", x == px1 - 1 || x == px2 + 1 ? 'y' : 'x')
                        : "polished_blackstone");
                for (int z = zp - 1; z > zp - 30; z--) {
                    if (c.q(x, y, z) >= 1) {
                        break;
                    }
                    m.poser(x, y, z, "cobbled_deepslate");
                }
            }
        }
        // la paroi s'arrondit : là où elle passe devant le panneau (sur les côtés), on la creuse en alcôve
        for (int x = px1 - 1; x <= px2 + 1; x++) {
            for (int y = py1 - 1; y <= py2 + 5; y++) {
                for (int z = zp + 1; z <= zp + 10; z++) {
                    if (c.q(x, y, z) >= 1) {
                        m.effacer(x, y, z);
                    }
                }
            }
        }
        // l'alcôve ne s'ouvre jamais sur le vide : là où la roche est mince, on referme autour d'elle
        for (int x = px1 - 2; x <= px2 + 2; x++) {
            for (int y = py1 - 2; y <= py2 + 6; y++) {
                for (int z = zp - 1; z <= zp + 11; z++) {
                    boolean creuse = x >= px1 - 1 && x <= px2 + 1 && y >= py1 - 1 && y <= py2 + 5 && z >= zp + 1
                            && z <= zp + 10;
                    if (!creuse && z != zp && c.q(x, y, z) >= 1) {
                        m.poserSiVide(x, y, z, "cobbled_deepslate");
                    }
                }
            }
        }
        // deux couleurs franches : des lettres de lumière dorée sur un fond de pierre noire
        Pieces.mot(m, mot, x0, yBase, zp + 1, e, i -> "ochre_froglight[axis=y]");
        // deux lanternes pendues au-dessus du panneau
        Pieces.lanternePendue(m, px1 + 2, py2 + 4, zp + 1, 2, false);
        Pieces.lanternePendue(m, px2 - 2, py2 + 4, zp + 1, 2, false);
        m.poser(px1 + 2, py2 + 4, zp + 1, "spruce_planks");
        m.poser(px2 - 2, py2 + 4, zp + 1, "spruce_planks");
        for (int z = zp; z <= zp + 1; z++) {
            m.poser(px1 + 2, py2 + 4, z, "spruce_planks");
            m.poser(px2 - 2, py2 + 4, z, "spruce_planks");
        }
        return new int[]{px1 - 1, px2 + 1, zp};
    }

    // ════════════════════════════════════════════════════════════
    //  La voie de wagonnets et les lanternes de la voûte
    // ════════════════════════════════════════════════════════════

    /**
     * Une voie de wagonnets qui fait le tour de la caverne sur une corniche de pierre taillée, à la hauteur d'un étage,
     * avec une lanterne tous les six rails. La voie est un cercle (à trois blocs de la paroi la plus proche) ; la
     * corniche va de la voie jusqu'à la paroi.
     */
    static void corniche(Maquette m, Caverne c, int y) {
        double rho = c.rh() * PAROI_MIN - 3;
        List<int[]> voie = cercle(rho);
        int n = voie.size();
        for (int i = 0; i < n; i++) {
            int[] v = voie.get(i);
            double a = Math.atan2(v[1] + 0.5, v[0] + 0.5);
            // la corniche : de la voie jusqu'à la paroi
            for (double d = rho - 1.2; d <= rho + 14; d += 0.5) {
                int x = (int) Math.floor(Math.cos(a) * d);
                int z = (int) Math.floor(Math.sin(a) * d);
                if (c.q(x, y - 1, z) >= 1) {
                    break;
                }
                m.poserSiVide(x, y - 1, z, Math.floorMod(x * 3 + z * 5, 7) == 0 ? "mossy_stone_bricks" : "stone_bricks");
            }
            m.poser(v[0], y - 1, v[1], "stone_bricks");
            int[] prec = voie.get((i - 1 + n) % n);
            int[] suiv = voie.get((i + 1) % n);
            m.poser(v[0], y, v[1], "rail[shape=" + forme(v, prec, suiv) + ",waterlogged=false]");
            if (i % 6 == 0) {
                int lx = (int) Math.floor(Math.cos(a) * (rho + 1.5));
                int lz = (int) Math.floor(Math.sin(a) * (rho + 1.5));
                if (c.q(lx, y, lz) < 1 && m.vide(lx, y, lz) && m.id(lx, y - 1, lz) != null) {
                    m.poser(lx, y, lz, Etats.lanterne("lantern", false));
                }
            }
        }
    }

    /** Un cercle de cases reliées par leurs côtés (une voie ferrée continue), dans l'ordre. */
    static List<int[]> cercle(double rho) {
        List<int[]> out = new ArrayList<>();
        int pas = (int) Math.ceil(2 * Math.PI * rho * 4);
        for (int i = 0; i < pas; i++) {
            double a = 2 * Math.PI * i / pas;
            int x = (int) Math.floor(Math.cos(a) * rho);
            int z = (int) Math.floor(Math.sin(a) * rho);
            if (!out.isEmpty()) {
                int[] d = out.getLast();
                if (d[0] == x && d[1] == z) {
                    continue;
                }
                if (d[0] != x && d[1] != z) {
                    out.add(new int[]{x, d[1]}); // un coin : la voie ne va jamais en diagonale
                }
            }
            out.add(new int[]{x, z});
        }
        // refermer le cercle
        int[] f = out.getFirst();
        int[] l = out.getLast();
        if (l[0] == f[0] && l[1] == f[1]) {
            out.removeLast();
            l = out.getLast();
        }
        if (l[0] != f[0] && l[1] != f[1]) {
            out.add(new int[]{f[0], l[1]});
        }
        return out;
    }

    /** La forme d'un rail entre ses deux voisins. */
    static String forme(int[] v, int[] a, int[] b) {
        String da = Etats.face(a[0] - v[0], a[1] - v[1]);
        String db = Etats.face(b[0] - v[0], b[1] - v[1]);
        java.util.Set<String> s = java.util.Set.of(da, db);
        if (s.size() == 1 || s.equals(java.util.Set.of("east", "west"))) {
            return "east_west";
        }
        if (s.equals(java.util.Set.of("north", "south"))) {
            return "north_south";
        }
        String ns = s.contains("north") ? "north" : "south";
        String ew = s.contains("east") ? "east" : "west";
        return ns + "_" + ew;
    }

    /**
     * Sept lanternes pendues à de longues chaînes depuis la voûte, à mi-chemin entre l'échafaudage et la paroi (pas au
     * sud : elles passeraient devant les spectateurs).
     */
    static void lanternesDeLaVoute(Maquette m, Bruit b, Caverne c, int r, int yHaut) {
        double d = (rayonEchafaudage(r) + c.rh() * PAROI_MIN) / 2;
        for (int k = 0; k < 7; k++) {
            double a = Math.toRadians(135 + 270.0 * k / 6);
            int x = (int) Math.round(Math.cos(a) * d);
            int z = (int) Math.round(Math.sin(a) * d);
            int plafond = Integer.MIN_VALUE;
            for (int y = yHaut + 8; y > c.cy(); y--) {
                if (c.q(x, y, z) < 1) {
                    plafond = y;
                    break;
                }
            }
            if (plafond == Integer.MIN_VALUE || m.vide(x, plafond + 1, z)) {
                continue;
            }
            int longueur = 8 + (int) (b.hasard(k, 41, 3) * 8);
            Pieces.lanternePendue(m, x, plafond + 1, z, longueur, false);
            if (m.vide(x, plafond - longueur - 1, z)) {
                m.poser(x, plafond - longueur - 1, z, "light[level=14]"); // la lanterne éclaire loin autour d'elle
            }
        }
    }

    /** Des lumières invisibles dans toute la caverne (on y voit comme au crépuscule, partout). */
    static void lumieres(Maquette m, Caverne c, Masque union, int decor, int yHaut) {
        for (int x = -decor; x <= decor; x += 9) {
            for (int z = -decor; z <= decor; z += 9) {
                if (Plateaux.pres(union, x, z, 3)) {
                    continue;
                }
                for (int y = LAC + 4; y <= yHaut; y += 9) {
                    if (c.q(x, y, z) < 0.96 && m.vide(x, y, z)) {
                        m.poser(x, y, z, "light[level=13]");
                    }
                }
            }
        }
    }
}
