package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.monde.maquette.Bruit;
import fr.leqg.minijeux.monde.maquette.Etats;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Pinceau;
import fr.leqg.minijeux.monde.maquette.Police;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.ENSEIGNE_BAS;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.ENSEIGNE_HAUT;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.ENSEIGNE_Z;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.QG_FOND;
import static fr.leqg.minijeux.jeux.buildbattle.CarteQG.SOL;

/**
 * L'enseigne du QG (logique pure) : « LEQG » en lettres lumineuses (lanternes de mer derrière du verre teinté, du bleu
 * ciel au lilas, comme le dégradé du logo) sur un ciel de nuit, comme l'icône du serveur : une ombre portée sous les
 * lettres, une douzaine d'étoiles jamais collées à une lettre, et une bande de nuages arrondis en bas. Lisible des deux
 * côtés (derrière, le mot est tracé à l'envers pour se lire de l'autre côté). Le panneau repose sur deux pylônes en
 * treillis de chêne noir (construits comme le mât de la radio), porte une passerelle et ses projecteurs tournés vers
 * les lettres, et deux poutres le relient au toit du QG : la maison et l'enseigne ne font qu'un.
 */
final class EnseigneQG {

    static final String MOT = "LEQG";
    /** Rangs de ciel de nuit au-dessus des lettres. */
    static final int MARGE_HAUT = 3;
    /** Étoiles au plus, par face. */
    static final int ETOILES_MAX = 12;

    private final Maquette m;
    private final Pinceau p;
    private final Bruit b;
    private final List<CarteQG.Banniere> bannieres;

    /** Largeur du mot, première colonne des lettres (vue de devant), hauteur de la première ligne des lettres. */
    final int larg = Police.largeur(MOT);
    final int x0 = -larg / 2;
    final int yHautLettres = ENSEIGNE_HAUT - MARGE_HAUT;
    /** Le panneau, en colonnes « lues » (0 = première colonne du mot) : de uMin à uMax. */
    final int uMin = -2;
    final int uMax = larg + 1;
    /** Les blocs des lettres, en colonnes lues (u, y). */
    private final Set<Long> glyphes = new HashSet<>();
    /** Le ciel calculé une fois (le même devant et derrière, en colonnes lues). */
    private final String[][] ciel;

    EnseigneQG(Maquette m, Pinceau p, Bruit b, List<CarteQG.Banniere> bannieres) {
        this.m = m;
        this.p = p;
        this.b = b;
        this.bannieres = bannieres;
        Police.pourChaqueBloc(MOT, (col, ligne, lettre) -> glyphes.add(cle(col, yHautLettres - ligne)));
        this.ciel = new String[uMax - uMin + 1][ENSEIGNE_HAUT - ENSEIGNE_BAS + 1];
        calculerCiel();
    }

    static long cle(int u, int y) {
        return ((long) u << 32) ^ (y & 0xffffffffL);
    }

    boolean lettre(int u, int y) {
        return glyphes.contains(cle(u, y));
    }

    /** Une lettre à moins d'un bloc (les huit voisins) ? */
    boolean presDUneLettre(int u, int y) {
        for (int du = -1; du <= 1; du++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (lettre(u + du, y + dy)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** x d'une colonne lue, devant (lu depuis le sud) et derrière (lu depuis le nord). */
    int xDevant(int u) {
        return x0 + u;
    }

    int xDerriere(int u) {
        return x0 + larg - 1 - u;
    }

    /** Le bloc du ciel en (u, y), colonnes lues (null : une lettre). */
    String ciel(int u, int y) {
        return ciel[u - uMin][y - ENSEIGNE_BAS];
    }

    void dessiner() {
        int z = ENSEIGNE_Z;
        int xa = x0 + uMin;
        int xb = x0 + uMax;
        // le panneau : trois épaisseurs (ciel devant, cœur sombre, ciel derrière)
        for (int u = uMin; u <= uMax; u++) {
            for (int y = ENSEIGNE_BAS; y <= ENSEIGNE_HAUT; y++) {
                m.poser(xDevant(u), y, z - 2, "black_concrete");
                if (lettre(u, y)) {
                    String verre = degrade(u, larg, y);
                    m.poser(xDevant(u), y, z - 1, "sea_lantern");
                    m.poser(xDevant(u), y, z, verre);
                    m.poser(xDerriere(u), y, z - 3, "sea_lantern");
                    m.poser(xDerriere(u), y, z - 4, verre);
                } else {
                    m.poser(xDevant(u), y, z - 1, ciel(u, y));
                    m.poser(xDerriere(u), y, z - 3, ciel(u, y));
                }
            }
        }
        cadre(xa, xb, z);
        int xg = xa - 1;
        int xd = xb + 1;
        pylone(xg, z - 2);
        pylone(xd, z - 2);
        passerelle(xg, xd, z);
        // deux poutres de chêne noir posées sur le bas du toit (derrière le faîtage : cachées depuis la place)
        for (int x : new int[]{-5, 5}) {
            p.colonne(x, QG_FOND - 1, SOL + 11, ENSEIGNE_BAS - 2, Etats.axe("stripped_dark_oak_log", 'y'));
        }
    }

    /** Le cadre en bois sombre ; la poutre du bas, plus large, repose sur les pylônes. */
    private void cadre(int xa, int xb, int z) {
        String bx = Etats.axe("stripped_dark_oak_log", 'x');
        String by = Etats.axe("stripped_dark_oak_log", 'y');
        for (int x = xa - 2; x <= xb + 2; x++) {
            for (int dz = 1; dz <= 3; dz++) {
                m.poser(x, ENSEIGNE_BAS - 1, z - dz, bx);
            }
        }
        for (int x = xa - 1; x <= xb + 1; x++) {
            for (int dz = 1; dz <= 3; dz++) {
                m.poser(x, ENSEIGNE_HAUT + 1, z - dz, bx);
            }
        }
        for (int y = ENSEIGNE_BAS; y <= ENSEIGNE_HAUT + 1; y++) {
            for (int dz = 1; dz <= 3; dz++) {
                m.poser(xa - 1, y, z - dz, by);
                m.poser(xb + 1, y, z - dz, by);
            }
        }
        for (int x : new int[]{xa - 1, xb + 1}) {
            m.poser(x, ENSEIGNE_HAUT + 2, z - 2, Etats.lanterne("lantern", false));
        }
    }

    /**
     * Un pylône en treillis de 3 × 3 sous un bout du panneau, construit comme le mât de la radio (montants aux coins,
     * entretoises tous les quatre blocs, socle de pierre polie) mais en chêne noir, comme le cadre du panneau et les
     * colombages du QG : le mât reste le seul repère rayé rouge et blanc. Une plaque à mi-hauteur porte une bannière
     * du QG tournée vers la place.
     */
    private void pylone(int xc, int zc) {
        p.boite(xc - 2, SOL, zc - 2, xc + 2, SOL, zc + 2, "polished_andesite");
        p.boite(xc - 1, SOL + 1, zc - 1, xc + 1, SOL + 1, zc + 1, "polished_andesite");
        int haut = ENSEIGNE_BAS - 2;
        for (int y = SOL + 2; y <= haut; y++) {
            for (int[] c : new int[][]{{-1, -1}, {-1, 1}, {1, -1}, {1, 1}}) {
                m.poser(xc + c[0], y, zc + c[1], Etats.axe("stripped_dark_oak_log", 'y'));
            }
            if ((y - SOL - 2) % 4 == 3) {
                for (int[] c : new int[][]{{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) {
                    m.poser(xc + c[0], y, zc + c[1], "dark_oak_fence");
                }
            } else if ((y - SOL - 2) % 4 == 1) {
                for (int[] c : new int[][]{{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) {
                    m.poser(xc + c[0], y, zc + c[1], "iron_bars");
                }
            }
        }
        // la plaque et sa bannière (motifs posés une fois l'arène chargée)
        int yb = SOL + 11;
        m.poser(xc, yb, zc + 1, "polished_andesite");
        m.poser(xc, yb + 1, zc + 1, "polished_andesite");
        m.poser(xc, yb + 1, zc + 2, Etats.banniereMurale("light_blue", "south"));
        bannieres.add(new CarteQG.Banniere(xc, yb + 1, zc + 2, CarteQG.motifsQG()));
    }

    /**
     * La passerelle sous le panneau, côté place : un plancher de dalles de chêne noir dans le prolongement de la poutre
     * du bas, un garde-corps en barreaux, et cinq projecteurs (une barre de l'End sur un petit poteau, tournée vers
     * les lettres) dans les espaces entre les lettres, pour que rien ne passe devant elles.
     */
    private void passerelle(int xg, int xd, int z) {
        int y = ENSEIGNE_BAS - 1;
        for (int x = xg; x <= xd; x++) {
            for (int dz = 0; dz <= 2; dz++) {
                m.poser(x, y, z + dz, Etats.dalle("dark_oak_slab", "top"));
            }
            m.poser(x, y + 1, z + 2, "iron_bars");
        }
        for (int dz = 0; dz <= 1; dz++) {
            m.poser(xg, y + 1, z + dz, "iron_bars");
            m.poser(xd, y + 1, z + dz, "iron_bars");
        }
        for (int x : projecteurs()) {
            m.poser(x, y + 1, z + 2, "polished_blackstone_wall");
            m.poser(x, y + 2, z + 2, Etats.tige("end_rod", "north"));
        }
    }

    /** Les x des projecteurs : les deux bouts, et le milieu de chaque espace entre deux lettres. */
    List<Integer> projecteurs() {
        List<Integer> xs = new ArrayList<>();
        xs.add(x0 + uMin);
        for (int u = 1; u < larg - 1; u++) {
            boolean vide = true;
            for (int y = ENSEIGNE_BAS; y <= ENSEIGNE_HAUT; y++) {
                if (lettre(u, y)) {
                    vide = false;
                    break;
                }
            }
            boolean videAvant = true;
            for (int y = ENSEIGNE_BAS; y <= ENSEIGNE_HAUT; y++) {
                if (lettre(u - 1, y)) {
                    videAvant = false;
                    break;
                }
            }
            if (vide && !videAvant) {
                xs.add(xDevant(u) + (Police.ESPACE - 1) / 2);
            }
        }
        xs.add(x0 + uMax);
        return xs;
    }

    /** Le verre d'une colonne des lettres : du bleu ciel (L) au lilas (G). */
    static String degrade(int col, int largeur, int y) {
        double t = (double) col / Math.max(1, largeur - 1);
        boolean pair = ((col + y) & 1) == 0;
        String c;
        if (t < 0.34) {
            c = "light_blue";
        } else if (t < 0.52) {
            c = pair ? "light_blue" : "purple";
        } else if (t < 0.8) {
            c = "purple";
        } else {
            c = pair ? "purple" : "magenta";
        }
        return c + "_stained_glass";
    }

    /**
     * Le ciel du panneau, comme l'icône du serveur : nuit profonde en haut (obsidienne), bleu-violet du crépuscule,
     * lavande, et une bande de nuages arrondis en bas (laine blanche sur laine gris clair). Les passages d'une couleur à
     * l'autre sont tramés régulièrement. Sous chaque lettre, en bas à droite, une ombre portée (comme sur l'icône) ;
     * autour des lettres, un bloc sans étoile ni nuage, pour qu'elles se lisent nettement. Une douzaine d'étoiles au
     * plus, jamais côte à côte.
     */
    private void calculerCiel() {
        int h = ENSEIGNE_HAUT - ENSEIGNE_BAS;
        // le fond : bandes tramées
        for (int u = uMin; u <= uMax; u++) {
            for (int y = ENSEIGNE_BAS; y <= ENSEIGNE_HAUT; y++) {
                ciel[u - uMin][y - ENSEIGNE_BAS] = fond(u, y, (double) (y - ENSEIGNE_BAS) / h);
            }
        }
        // les nuages en bas : des bosses rondes qui se chevauchent (un dessus festonné), blanc sur gris clair
        List<double[]> bosses = new ArrayList<>();
        for (double u = uMin + 1 + b.hasard(1, 2, 3) * 3; u <= uMax + 2; u += 5.5 + b.hasard((int) u, 4, 5) * 2.5) {
            bosses.add(new double[]{u, 2.2 + b.hasard((int) u, 6, 7) * 1.6, -0.2 + b.hasard((int) u, 8, 9) * 0.9});
        }
        for (int u = uMin; u <= uMax; u++) {
            double dessus = 1.2; // en rangs au-dessus du bas du panneau
            for (double[] bo : bosses) {
                double dx = u + 0.5 - bo[0];
                if (Math.abs(dx) < bo[1]) {
                    dessus = Math.max(dessus, bo[2] + Math.sqrt(bo[1] * bo[1] - dx * dx));
                }
            }
            for (int y = ENSEIGNE_BAS; y <= ENSEIGNE_HAUT; y++) {
                double l = y - ENSEIGNE_BAS + 0.5;
                if (l > dessus || presDUneLettre(u, y)) {
                    continue;
                }
                ciel[u - uMin][y - ENSEIGNE_BAS] = (l > dessus - 1.6 && y > ENSEIGNE_BAS) ? "white_wool" : "light_gray_wool";
            }
        }
        // l'ombre portée des lettres (un bloc à droite, un bloc plus bas)
        for (int u = uMin; u <= uMax; u++) {
            for (int y = ENSEIGNE_BAS; y <= ENSEIGNE_HAUT; y++) {
                if (!lettre(u, y) && lettre(u - 1, y + 1)) {
                    ciel[u - uMin][y - ENSEIGNE_BAS] = "black_concrete";
                }
            }
        }
        // les étoiles : dans le haut du ciel, loin des lettres et des nuages, jamais côte à côte
        List<long[]> candidates = new ArrayList<>();
        for (int u = uMin; u <= uMax; u++) {
            for (int y = ENSEIGNE_BAS; y <= ENSEIGNE_HAUT; y++) {
                double t = (double) (y - ENSEIGNE_BAS) / h;
                String c = ciel[u - uMin][y - ENSEIGNE_BAS];
                if (t < 0.45 || presDUneLettre(u, y) || lettre(u, y) || !(c.equals("obsidian")
                        || c.equals("blue_terracotta"))) {
                    continue;
                }
                candidates.add(new long[]{u, y, (long) (b.hasard(u, y, 41) * 1_000_000)});
            }
        }
        candidates.sort((a, c) -> Long.compare(a[2], c[2]));
        List<int[]> etoiles = new ArrayList<>();
        for (long[] c : candidates) {
            if (etoiles.size() >= ETOILES_MAX) {
                break;
            }
            int u = (int) c[0];
            int y = (int) c[1];
            boolean seule = true;
            for (int[] e : etoiles) {
                if (Math.abs(e[0] - u) <= 3 && Math.abs(e[1] - y) <= 2) {
                    seule = false;
                    break;
                }
            }
            if (seule) {
                etoiles.add(new int[]{u, y});
                ciel[u - uMin][y - ENSEIGNE_BAS] = etoiles.size() % 4 == 0 ? "sea_lantern" : "white_concrete";
            }
        }
    }

    /** Les étoiles posées (pour les tests) : nombre de blocs d'étoile sur une face. */
    int etoiles() {
        int n = 0;
        for (String[] col : ciel) {
            for (String s : col) {
                if (s.equals("white_concrete") || s.equals("sea_lantern")) {
                    n++;
                }
            }
        }
        return n;
    }

    /** Le fond tramé : trame de Bayer 2 × 2, seulement à la fin de chaque bande (des aplats francs, des passages doux). */
    private static String fond(int u, int y, double t) {
        int[] bayer = {0, 2, 3, 1};
        double seuil = (bayer[(Math.floorMod(u, 2)) + 2 * (Math.floorMod(y, 2))] + 0.5) / 4.0;
        String[] bandes = {"light_blue_terracotta", "blue_terracotta", "obsidian"};
        double pos = t * (bandes.length - 1) * 1.15; // un peu plus de nuit que de crépuscule
        int i = (int) Math.floor(pos);
        if (i >= bandes.length - 1) {
            return bandes[bandes.length - 1];
        }
        double f = pos - i;
        double fond = Math.max(0, (f - 0.55) / 0.45);
        return fond > seuil ? bandes[i + 1] : bandes[i];
    }
}
