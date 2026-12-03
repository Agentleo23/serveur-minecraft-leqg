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
 * La carte « La Mine » du TNT Run (logique pure, testée) : une immense caverne fermée, au fond de la terre. Les étages
 * (sable, sable rouge, gravier, terre battue) ont des bords irréguliers, comme des éboulis ; un échafaudage de mine en
 * sapin les entoure, avec ses lanternes et ses braseros de lave. Les parois mêlent pierre, ardoise des profondeurs et
 * tuf, avec des filons de minerai, des géodes d'améthyste et des stalactites ; au fond, un lac souterrain. Sur la paroi
 * du nord, « LEQG » brille en lettres de lumière.
 */
final class DessinMine {

    /** Le fond de la caverne. */
    static final int FOND = 58;
    /** Le niveau du lac. */
    static final int LAC = 66;
    /** Épaisseur des parois. */
    static final double PAROI = 5.0;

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
        parois(m, b, c, decor, yHaut);
        lac(m, b, c, decor);
        stalactites(m, b, c, union, decor, yHaut);
        echafaudage(m, b, r, etages);
        enseigne(m, c, r, top);
        lumieres(m, c, union, decor, yHaut);
        Plateaux.poser(m, etages, motifs, true);
        m.relier();
        List<PlanArene.Point> spawns = Plateaux.apparitions(etages.getLast(), joueurs, r);
        PlanArene.Point spect = new PlanArene.Point(0.5, top + 15, r + 14.5, 180f, 36f);
        return new Arene(CarteTntRun.MINE, m, etages, spawns, spect, r, decor, 18000);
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

    static void parois(Maquette m, Bruit b, Caverne c, int decor, int yHaut) {
        double ep = PAROI / c.rh();
        for (int x = -decor; x <= decor; x++) {
            for (int z = -decor; z <= decor; z++) {
                for (int y = FOND - 8; y <= yHaut + 10; y++) {
                    double q = c.q(x, y, z);
                    if (q < 1 || q > 1 + ep) {
                        continue;
                    }
                    m.poser(x, y, z, roche(b, x, y, z, q < 1 + ep * 0.3));
                }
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
                        m.poser(x, y, z, y < LAC - 3 && b.hasard(x, y, z) < 0.04 ? "sea_lantern"
                                : "water[level=0]");
                    }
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
    static void stalactites(Maquette m, Bruit b, Caverne c, Masque union, int decor, int yHaut) {
        for (int x = -decor; x <= decor; x += 3) {
            for (int z = -decor; z <= decor; z += 3) {
                int sx = x + (int) (b.hasard(x, 5, z) * 3);
                int sz = z + (int) (b.hasard(z, 5, x) * 3);
                if (b.hasard(sx, 6, sz) > 0.45 || Plateaux.pres(union, sx, sz, 3)) {
                    continue;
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

    static void echafaudage(Maquette m, Bruit b, int r, List<Etage> etages) {
        int rs = r + 7;
        int poteaux = 12 + r / 3 * 2;
        int top = etages.getLast().y();
        int[][] pts = new int[poteaux][];
        for (int k = 0; k < poteaux; k++) {
            double a = 2 * Math.PI * k / poteaux;
            pts[k] = new int[]{(int) Math.round(Math.cos(a) * rs), (int) Math.round(Math.sin(a) * rs)};
        }
        for (int k = 0; k < poteaux; k++) {
            int x = pts[k][0];
            int z = pts[k][1];
            for (int y = FOND; y <= top + 4; y++) {
                m.poser(x, y, z, Etats.axe("spruce_log", 'y'));
            }
            m.poser(x, top + 5, z, Etats.lanterne("lantern", false));
        }
        // les poutres : un anneau à chaque étage, et des lanternes ou des braseros sous chaque poteau
        List<Integer> niveaux = new ArrayList<>();
        for (Etage e : etages) {
            niveaux.add(e.y() - 1);
        }
        niveaux.add(top + 4);
        for (int y : niveaux) {
            for (int k = 0; k < poteaux; k++) {
                int[] a = pts[k];
                int[] c = pts[(k + 1) % poteaux];
                poutre(m, a[0], a[1], c[0], c[1], y);
            }
        }
        for (Etage e : etages) {
            for (int k = 0; k < poteaux; k++) {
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
                if (k % 3 == 0) {
                    m.poserSiVide(x + ox, e.y() - 1, z + oz, "lava_cauldron");
                } else {
                    Pieces.lanternePendue(m, x + ox, e.y() - 1, z + oz, 1, k % 3 == 2);
                    m.poserSiVide(x + ox, e.y() - 1, z + oz, Etats.axe("stripped_spruce_log", ox != 0 ? 'x' : 'z'));
                }
            }
        }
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

    static void enseigne(Maquette m, Caverne c, int r, int top) {
        int e = 2;
        String mot = "LEQG";
        int w = Pieces.largeur(mot, e);
        int x0 = -w / 2;
        int yBase = top - 4;
        int h = Police.HAUTEUR * e;
        // le panneau : devant la paroi du nord, en planches de sapin cerclées de rondins ; on remplit jusqu'à la roche
        int zp = -(int) Math.round(c.rh() * 0.78);
        int px1 = x0 - 3;
        int px2 = x0 + w + 2;
        int py1 = yBase - 3;
        int py2 = yBase + h + 2;
        for (int x = px1 - 1; x <= px2 + 1; x++) {
            for (int y = py1 - 1; y <= py2 + 1; y++) {
                boolean cadre = x == px1 - 1 || x == px2 + 1 || y == py1 - 1 || y == py2 + 1;
                m.poser(x, y, zp, cadre ? Etats.axe("spruce_log", x == px1 - 1 || x == px2 + 1 ? 'y' : 'x')
                        : "polished_deepslate");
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
        String[] lettres = {"pearlescent_froglight[axis=y]", "ochre_froglight[axis=y]",
                "pearlescent_froglight[axis=y]", "ochre_froglight[axis=y]"};
        Pieces.mot(m, mot, x0, yBase, zp + 1, e, i -> lettres[i % lettres.length]);
        // deux lanternes pendues au-dessus du panneau
        Pieces.lanternePendue(m, px1 + 2, py2 + 4, zp + 1, 2, false);
        Pieces.lanternePendue(m, px2 - 2, py2 + 4, zp + 1, 2, false);
        m.poser(px1 + 2, py2 + 4, zp + 1, "spruce_planks");
        m.poser(px2 - 2, py2 + 4, zp + 1, "spruce_planks");
        for (int z = zp; z <= zp + 1; z++) {
            m.poser(px1 + 2, py2 + 4, z, "spruce_planks");
            m.poser(px2 - 2, py2 + 4, z, "spruce_planks");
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
