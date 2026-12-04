package fr.leqg.minijeux.jeux.blockparty;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Les manches du Block Party (logique pure, testée) : le dessin de la piste, ses couleurs et sa matière, la couleur à
 * trouver, le temps de danse et le temps pour trouver la couleur (qui raccourcit à chaque manche), le bonus éventuel.
 * Même graine et même manche : même tirage.
 */
public final class Danse {

    /** Couleurs sur la piste à la première manche ; deux de plus toutes les trois manches, jusqu'aux seize. */
    static final int COULEURS_DEBUT = 6;
    /** Couleurs au plus pour une manche en terre cuite (ses teintes passées se ressemblent). */
    static final int COULEURS_TERRE_CUITE = 8;
    /** Les manches d'échauffement : grands carrés et au moins {@link #ECHAUFFEMENT_MS} pour trouver la couleur. */
    static final int ECHAUFFEMENT = 2;
    /** Le temps au moins pour trouver la couleur pendant l'échauffement (une partie à deux ne finit pas en 15 s). */
    static final long ECHAUFFEMENT_MS = 6_000;
    /** Les bonus n'apparaissent jamais à moins de ce nombre de blocs du bord de la piste. */
    static final int BONUS_BORD = 3;

    /**
     * Une manche préparée.
     *
     * @param numero   1 pour la première
     * @param motif    le dessin de la piste
     * @param matiere  béton, laine ou terre cuite
     * @param palette  les couleurs de la piste
     * @param sol      {@code sol[x][z]} : numéro dans la palette de chaque bloc de la piste
     * @param couleur  la couleur à trouver (dans la palette)
     * @param delaiMs  temps pour la trouver, une fois la musique arrêtée
     * @param danseMs  temps de musique avant l'arrêt
     * @param bonus    le bonus de cette manche (null : aucun)
     * @param bonusX   où il apparaît (colonne de la piste)
     * @param bonusZ   (ligne de la piste)
     */
    public record Manche(int numero, Motif motif, Matiere matiere, List<Couleur> palette, int[][] sol,
                         Couleur couleur, long delaiMs, long danseMs, @Nullable Bonus bonus, int bonusX, int bonusZ) {

        public Manche {
            palette = List.copyOf(palette);
        }

        /** La couleur du bloc (x, z) de la piste. */
        public Couleur a(int x, int z) {
            return palette.get(sol[x][z]);
        }

        /** Le numéro de la couleur à trouver dans la palette. */
        public int indexCouleur() {
            return palette.indexOf(couleur);
        }

        public int cote() {
            return sol.length;
        }
    }

    private Danse() {
    }

    static SplittableRandom hasard(long graine, int manche, long sel) {
        return new SplittableRandom(graine * 0x9E3779B97F4A7C15L + manche * 0xBF58476D1CE4E5B9L + sel);
    }

    /**
     * Le temps pour trouver la couleur à la manche {@code m} : de {@code debut} à la première manche jusqu'à {@code fin}
     * aux sept dixièmes de la partie, puis {@code fin}.
     */
    public static long delaiMs(int m, long debut, long fin, int manches) {
        long lo = Math.min(debut, fin);
        int n = Math.max(2, (int) Math.round(manches * 0.7));
        double t = Math.min(1.0, Math.max(0, m - 1) / (double) (n - 1));
        return Math.max(lo, Math.round(debut - (debut - fin) * t));
    }

    /** Couleurs sur la piste à la manche {@code m}. */
    public static int nbCouleurs(int m) {
        return Math.min(Couleur.values().length, COULEURS_DEBUT + 2 * (Math.max(1, m) - 1) / 3);
    }

    /** Le temps de danse : au hasard, et un peu plus court au fil de la partie (jamais sous le minimum). */
    static long danseMs(int m, int minSec, int maxSec, SplittableRandom r) {
        int lo = Math.max(1, Math.min(minSec, maxSec));
        int hi = Math.max(lo, Math.max(minSec, maxSec) - (Math.max(1, m) - 1) / 6);
        return lo * 1000L + (hi > lo ? r.nextLong((hi - lo) * 1000L + 1) : 0);
    }

    /** La matière de la manche : du béton au début, parfois de la laine, plus tard parfois de la terre cuite. */
    static Matiere matiere(int m, boolean terreCuite, SplittableRandom r) {
        if (m < 3) {
            return Matiere.BETON;
        }
        double x = r.nextDouble();
        if (terreCuite && m >= 10 && x < 0.15) {
            return Matiere.TERRE_CUITE;
        }
        return x > 0.75 ? Matiere.LAINE : Matiere.BETON;
    }

    /** Le dessin de la manche : des carrés, puis des rayures, puis au hasard (un dessin en pixels une fois sur trois). */
    static Motif motif(int m, @Nullable Motif avant, SplittableRandom r) {
        if (m <= 1) {
            return Motif.CASES;
        }
        if (m == 2) {
            return Motif.RAYURES;
        }
        boolean dessin = r.nextDouble() < 0.3;
        List<Motif> l = new ArrayList<>();
        for (Motif x : Motif.values()) {
            if (x.dessin() == dessin && x != avant) {
                l.add(x);
            }
        }
        return l.get(r.nextInt(l.size()));
    }

    /** Les couleurs de la manche : tirées parmi les plus faciles au début, parmi toutes ensuite. */
    static List<Couleur> palette(int m, int nb, SplittableRandom r) {
        Couleur[] all = Couleur.values();
        int pool = m < 8 ? Math.max(nb, Couleur.FACILES) : all.length;
        List<Couleur> l = new ArrayList<>();
        for (int i = 0; i < Math.min(pool, all.length); i++) {
            l.add(all[i]);
        }
        List<Couleur> out = new ArrayList<>();
        while (out.size() < nb && !l.isEmpty()) {
            out.add(l.remove(r.nextInt(l.size())));
        }
        return out;
    }

    /** Blocs d'une couleur pour qu'elle puisse être tirée : de la place pour tout le monde. */
    public static int blocsMinimum(int joueurs) {
        return Math.max(8, 3 * Math.max(1, joueurs));
    }

    /**
     * La couleur à trouver : une couleur avec assez de blocs ({@link #blocsMinimum}) et présente dans au moins trois
     * quarts de la piste, si possible pas la même qu'à la manche d'avant ; à défaut, la plus présente.
     */
    static int choisir(int[][] sol, int nb, int joueurs, int eviter, SplittableRandom r) {
        int cote = sol.length;
        int[] n = Sols.compter(sol, nb);
        int[][] quarts = new int[nb][4];
        for (int x = 0; x < cote; x++) {
            for (int z = 0; z < cote; z++) {
                quarts[sol[x][z]][(x * 2 / cote) * 2 + (z * 2 / cote)]++;
            }
        }
        int min = blocsMinimum(joueurs);
        List<Integer> bons = new ArrayList<>();
        List<Integer> assez = new ArrayList<>();
        int best = 0;
        for (int c = 0; c < nb; c++) {
            if (n[c] > n[best]) {
                best = c;
            }
            if (n[c] < min) {
                continue;
            }
            int q = 0;
            for (int k = 0; k < 4; k++) {
                if (quarts[c][k] > 0) {
                    q++;
                }
            }
            assez.add(c);
            if (q >= 3) {
                bons.add(c);
            }
        }
        for (List<Integer> l : List.of(bons, assez)) {
            List<Integer> sans = new ArrayList<>(l);
            sans.remove(Integer.valueOf(eviter));
            if (!sans.isEmpty()) {
                return sans.get(r.nextInt(sans.size()));
            }
            if (!l.isEmpty()) {
                return l.get(r.nextInt(l.size()));
            }
        }
        return best;
    }

    /**
     * Prépare la manche {@code m}.
     *
     * @param joueurs  joueurs encore en jeu (pour la place sur la couleur tirée)
     * @param avant    la manche d'avant (null pour la première)
     */
    public static Manche preparer(long graine, int m, int cote, int joueurs, ReglagesBlockParty reglages,
                                  @Nullable Manche avant) {
        SplittableRandom r = hasard(graine, m, 1);
        Matiere mat = matiere(m, reglages.terreCuite(), r);
        int nb = nbCouleurs(m);
        if (mat == Matiere.TERRE_CUITE) {
            nb = Math.min(nb, COULEURS_TERRE_CUITE);
        }
        Motif motif = motif(m, avant == null ? null : avant.motif(), r);
        List<Couleur> palette = palette(m, nb, r);
        int[][] sol = Sols.dessiner(motif, cote, palette, m, hasard(graine, m, 2));
        int eviter = avant == null ? -1 : palette.indexOf(avant.couleur());
        int c = choisir(sol, palette.size(), joueurs, eviter, hasard(graine, m, 3));
        long delai = delaiMs(m, reglages.delaiDebutMs(), reglages.delaiFinMs(), reglages.manches());
        if (m <= ECHAUFFEMENT) {
            delai = Math.max(delai, ECHAUFFEMENT_MS);
        }
        long danse = danseMs(m, reglages.danseMinSec(), reglages.danseMaxSec(), r);
        Bonus bonus = null;
        int bx = 0;
        int bz = 0;
        SplittableRandom rb = hasard(graine, m, 4);
        if (reglages.bonus() && m >= reglages.bonusDes() && rb.nextInt(100) < reglages.bonusPourcent()
                && cote > 2 * BONUS_BORD) {
            Bonus[] all = Bonus.values();
            bonus = all[rb.nextInt(all.length)];
            bx = BONUS_BORD + rb.nextInt(cote - 2 * BONUS_BORD);
            bz = BONUS_BORD + rb.nextInt(cote - 2 * BONUS_BORD);
        }
        return new Manche(m, motif, mat, palette, sol, palette.get(c), delai, danse, bonus, bx, bz);
    }

    /** « 2,5 s ». */
    public static String secondes(long ms) {
        long dixiemes = Math.round(ms / 100.0);
        return (dixiemes / 10) + "," + (dixiemes % 10) + " s";
    }
}
