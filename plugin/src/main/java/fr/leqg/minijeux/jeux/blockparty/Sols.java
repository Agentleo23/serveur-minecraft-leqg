package fr.leqg.minijeux.jeux.blockparty;

import fr.leqg.minijeux.monde.maquette.Police;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Le dessin de la piste pour une manche (logique pure, testée) : la couleur de chaque bloc, en numéros dans la palette
 * de la manche ({@code sol[x][z]}, de 0 à {@code palette.size() - 1}). Rayures, damier, cible, spirale, vagues,
 * mosaïque, carrés au hasard, et des dessins en pixels (cœur, étoile, note de musique, sourire, logo du QG) posés au
 * milieu d'un fond de carrés, avec un liseré pour qu'on les lise bien.
 */
public final class Sols {

    /** Un grand cœur (« # » le cœur, « . » un reflet). */
    static final String[] COEUR = {
            "  ###   ###  ",
            " ##.## ##### ",
            "##.##########",
            "#############",
            "#############",
            " ########### ",
            "  #########  ",
            "   #######   ",
            "    #####    ",
            "     ###     ",
            "      #      "};

    /** Une étoile à cinq branches. */
    static final String[] ETOILE = {
            "       #       ",
            "      ###      ",
            "      ###      ",
            "     #####     ",
            "###############",
            " ############# ",
            "  ###########  ",
            "   #########   ",
            "   #########   ",
            "  ##### #####  ",
            "  ####   ####  ",
            " ###       ### ",
            " #           # "};

    /** Deux croches liées. */
    static final String[] NOTE = {
            "    ########",
            "    ########",
            "    #      #",
            "    #      #",
            "    #      #",
            "    #      #",
            "    #      #",
            "  ###    ###",
            " ####   ####",
            " ####   ####",
            "  ##     ## "};

    /** Un visage qui sourit (« o » les yeux et la bouche). */
    static final String[] SOURIRE = {
            "    #####    ",
            "  #########  ",
            " ########### ",
            " ##oo###oo## ",
            "###oo###oo###",
            "#############",
            "#############",
            "##o#######o##",
            " ##o#####o## ",
            " ###ooooo### ",
            "  #########  ",
            "    #####    "};

    private Sols() {
    }

    /**
     * Le sol d'une manche.
     *
     * @param motif   le dessin
     * @param cote    côté de la piste (blocs)
     * @param palette les couleurs de la manche (au moins 2)
     * @param manche  le numéro de la manche (les carrés rapetissent au fil de la partie)
     * @param r       le hasard de la manche
     */
    public static int[][] dessiner(Motif motif, int cote, List<Couleur> palette, int manche, SplittableRandom r) {
        int nb = palette.size();
        if (nb < 2 || cote < 4) {
            throw new IllegalArgumentException("palette " + nb + ", côté " + cote);
        }
        double c = (cote - 1) / 2.0;
        int[][] out = new int[cote][cote];
        int[] seq = permutation(nb, r);
        switch (motif) {
            case CASES -> {
                int t = taille(manche, r);
                cases(out, cote, t, nb, r, null);
            }
            case RAYURES -> {
                int w = manche <= Danse.ECHAUFFEMENT ? 4 : 2 + r.nextInt(3);
                boolean surX = r.nextBoolean();
                for (int x = 0; x < cote; x++) {
                    for (int z = 0; z < cote; z++) {
                        out[x][z] = seq[((surX ? x : z) / w) % nb];
                    }
                }
            }
            case DIAGONALES -> {
                int w = 2 + r.nextInt(2);
                boolean sens = r.nextBoolean();
                for (int x = 0; x < cote; x++) {
                    for (int z = 0; z < cote; z++) {
                        int d = sens ? x + z : x - z + cote;
                        out[x][z] = seq[(d / w) % nb];
                    }
                }
            }
            case DAMIER -> {
                int t = 3 + r.nextInt(2);
                int b = nb >= 5 ? 2 : 1;
                for (int x = 0; x < cote; x++) {
                    for (int z = 0; z < cote; z++) {
                        out[x][z] = seq[Math.floorMod(x / t + b * (z / t), nb)];
                    }
                }
            }
            case CERCLES -> {
                double w = 2 + r.nextInt(2);
                for (int x = 0; x < cote; x++) {
                    for (int z = 0; z < cote; z++) {
                        out[x][z] = seq[(int) Math.floor(Math.hypot(x - c, z - c) / w) % nb];
                    }
                }
            }
            case SPIRALE -> {
                int bras = 2 + r.nextInt(3);
                double w = 4 + r.nextInt(3);
                boolean sens = r.nextBoolean();
                for (int x = 0; x < cote; x++) {
                    for (int z = 0; z < cote; z++) {
                        double a = Math.atan2(z - c, x - c) / (2 * Math.PI);
                        double v = (sens ? a : -a) * bras + Math.hypot(x - c, z - c) / w;
                        out[x][z] = seq[Math.floorMod((int) Math.floor(v), nb)];
                    }
                }
            }
            case LOSANGES -> {
                double w = 2 + r.nextInt(2);
                for (int x = 0; x < cote; x++) {
                    for (int z = 0; z < cote; z++) {
                        double d = Math.abs(x - c) + Math.abs(z - c);
                        out[x][z] = seq[(int) Math.floor(d / w) % nb];
                    }
                }
            }
            case SOLEIL -> {
                int parts = 8 + 2 * r.nextInt(5);
                double anneau = 5 + r.nextInt(3);
                for (int x = 0; x < cote; x++) {
                    for (int z = 0; z < cote; z++) {
                        double a = (Math.atan2(z - c, x - c) + Math.PI) / (2 * Math.PI);
                        int part = Math.min(parts - 1, (int) Math.floor(a * parts));
                        int ring = (int) Math.floor(Math.hypot(x - c, z - c) / anneau);
                        out[x][z] = seq[Math.floorMod(part + ring, nb)];
                    }
                }
            }
            case VAGUES -> {
                double periode = 8 + r.nextInt(6);
                double amp = 2 + r.nextInt(3);
                double w = 3;
                boolean surX = r.nextBoolean();
                for (int x = 0; x < cote; x++) {
                    for (int z = 0; z < cote; z++) {
                        int a = surX ? x : z;
                        int b = surX ? z : x;
                        double v = (b + amp * Math.sin(a * 2 * Math.PI / periode) + amp) / w;
                        out[x][z] = seq[Math.floorMod((int) Math.floor(v), nb)];
                    }
                }
            }
            case MOSAIQUE -> {
                int graines = Math.max(nb * 2, cote * cote / (7 + r.nextInt(6)));
                double[][] g = new double[graines][2];
                int[] col = new int[graines];
                for (int i = 0; i < graines; i++) {
                    g[i][0] = r.nextDouble() * cote;
                    g[i][1] = r.nextDouble() * cote;
                    col[i] = i < nb ? seq[i] : r.nextInt(nb); // chaque couleur au moins une tache
                }
                for (int x = 0; x < cote; x++) {
                    for (int z = 0; z < cote; z++) {
                        int best = 0;
                        double bd = Double.MAX_VALUE;
                        for (int i = 0; i < graines; i++) {
                            double dx = g[i][0] - x - 0.5;
                            double dz = g[i][1] - z - 0.5;
                            double d = dx * dx + dz * dz;
                            if (d < bd) {
                                bd = d;
                                best = i;
                            }
                        }
                        out[x][z] = col[best];
                    }
                }
            }
            case COEUR -> pixels(out, cote, COEUR, palette, r, Couleur.ROUGE, Couleur.BLANC);
            case ETOILE -> pixels(out, cote, ETOILE, palette, r, Couleur.JAUNE, Couleur.BLANC);
            case NOTE -> pixels(out, cote, NOTE, palette, r, Couleur.NOIR, Couleur.BLANC);
            case SOURIRE -> pixels(out, cote, SOURIRE, palette, r, Couleur.JAUNE, Couleur.NOIR);
            case LOGO -> pixels(out, cote, logo(cote), palette, r, Couleur.BLEU_CLAIR, Couleur.BLANC);
        }
        return out;
    }

    /** Taille des carrés au hasard : 3 au début, puis 2 ou 3, puis 1 ou 2 (de vrais pixels) en fin de partie. */
    static int taille(int manche, SplittableRandom r) {
        if (manche <= Danse.ECHAUFFEMENT) {
            return 4;
        }
        if (manche <= 4) {
            return 3;
        }
        if (manche <= 12) {
            return 2 + r.nextInt(2);
        }
        return 1 + r.nextInt(2);
    }

    /** « LEQG » quand la piste est assez large, sinon « QG » (police des enseignes du QG). */
    static String[] logo(int cote) {
        String mot = Police.largeur("LEQG") + 2 <= cote ? "LEQG" : "QG";
        int w = Police.largeur(mot);
        int h = Police.lignes(mot);
        char[][] g = new char[h][w];
        for (char[] l : g) {
            java.util.Arrays.fill(l, ' ');
        }
        Police.pourChaqueBloc(mot, (col, ligne, lettre) -> g[ligne][col] = '#');
        String[] out = new String[h];
        for (int i = 0; i < h; i++) {
            out[i] = new String(g[i]);
        }
        return out;
    }

    /** Des carrés de {@code t} × {@code t} au hasard (seulement les couleurs permises, si {@code permises} n'est pas nul). */
    private static void cases(int[][] out, int cote, int t, int nb, SplittableRandom r, int[] permises) {
        int n = (cote + t - 1) / t;
        int[][] cell = new int[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                cell[i][j] = permises == null ? r.nextInt(nb) : permises[r.nextInt(permises.length)];
            }
        }
        for (int x = 0; x < cote; x++) {
            for (int z = 0; z < cote; z++) {
                out[x][z] = cell[x / t][z / t];
            }
        }
    }

    /**
     * Un dessin en pixels au milieu de la piste, agrandi autant que possible : « # » de sa couleur (celle voulue si
     * elle est dans la palette), « . » et « o » d'une deuxième couleur, un liseré d'une troisième tout autour ; le fond
     * en carrés de 2 × 2 des autres couleurs.
     */
    private static void pixels(int[][] out, int cote, String[] art, List<Couleur> palette, SplittableRandom r,
                               Couleur voulue, Couleur detail) {
        int nb = palette.size();
        int h = art.length;
        int w = art[0].length();
        int s = Math.max(1, Math.min((cote - 2) / w, (cote - 2) / h));
        int x0 = (cote - w * s) / 2;
        int z0 = (cote - h * s) / 2;
        int a = palette.indexOf(voulue) >= 0 ? palette.indexOf(voulue) : r.nextInt(nb);
        int b = palette.indexOf(detail) >= 0 && palette.indexOf(detail) != a ? palette.indexOf(detail)
                : autre(nb, r, a, -1);
        int o = nb >= 3 ? autre(nb, r, a, b) : b;
        List<Integer> fond = new ArrayList<>();
        for (int i = 0; i < nb; i++) {
            if (i != a && i != o) {
                fond.add(i);
            }
        }
        int[] permises = fond.stream().mapToInt(Integer::intValue).toArray();
        cases(out, cote, 2, nb, r, permises.length == 0 ? null : permises);
        // 0 : rien, 1 : le dessin, 2 : le détail
        int[][] calque = new int[cote][cote];
        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                char ch = px < art[py].length() ? art[py].charAt(px) : ' ';
                if (ch == ' ') {
                    continue;
                }
                for (int dx = 0; dx < s; dx++) {
                    for (int dz = 0; dz < s; dz++) {
                        int x = x0 + px * s + dx;
                        int z = z0 + py * s + dz;
                        if (x >= 0 && x < cote && z >= 0 && z < cote) {
                            calque[x][z] = ch == '#' ? 1 : 2;
                        }
                    }
                }
            }
        }
        for (int x = 0; x < cote; x++) {
            for (int z = 0; z < cote; z++) {
                if (calque[x][z] == 1) {
                    out[x][z] = a;
                } else if (calque[x][z] == 2) {
                    out[x][z] = b;
                } else if (pres(calque, x, z, cote)) {
                    out[x][z] = o;
                }
            }
        }
    }

    /** Une case vide collée au dessin (en diagonale aussi) : le liseré. */
    private static boolean pres(int[][] calque, int x, int z, int cote) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int nx = x + dx;
                int nz = z + dz;
                if (nx >= 0 && nx < cote && nz >= 0 && nz < cote && calque[nx][nz] != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int autre(int nb, SplittableRandom r, int pas1, int pas2) {
        for (int k = 0; k < 50; k++) {
            int i = r.nextInt(nb);
            if (i != pas1 && i != pas2) {
                return i;
            }
        }
        for (int i = 0; i < nb; i++) {
            if (i != pas1 && i != pas2) {
                return i;
            }
        }
        return pas1;
    }

    /** Les numéros 0 à n - 1 mélangés (bandes et anneaux : jamais deux fois la même couleur côte à côte). */
    static int[] permutation(int n, SplittableRandom r) {
        int[] p = new int[n];
        for (int i = 0; i < n; i++) {
            p[i] = i;
        }
        for (int i = n - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            int t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        return p;
    }

    /** Combien de blocs de chaque couleur de la palette. */
    public static int[] compter(int[][] sol, int nb) {
        int[] n = new int[nb];
        for (int[] l : sol) {
            for (int v : l) {
                n[v]++;
            }
        }
        return n;
    }
}
