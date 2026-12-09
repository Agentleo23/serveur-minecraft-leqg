package fr.leqg.minijeux.jeux.parkour;

import fr.leqg.minijeux.monde.maquette.Maquette;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * Peut-on finir ce puits sans rien toucher ? (logique pure, testée.) On fait tomber le joueur tick par tick comme
 * Minecraft (gravité 0,08, traînée 0,98) depuis le bord du plongeoir, devant le départ, en lui laissant bouger son centre de 0,08 bloc par tick
 * sur chaque axe au plus (bien moins que ce qu'un joueur fait au clavier en l'air : environ 0,2) ; on garde toutes les
 * places encore possibles, sans toucher un bloc ni sortir du puits. Le puits est faisable si l'une d'elles arrive dans
 * l'eau. Sa boîte compte 0,05 de plus de chaque côté (comme le jeu, qui compte une touche un peu avant le contact).
 */
public final class Trajectoire {

    /** Le pas de la grille des places, et ce qu'on bouge au plus par tick sur chaque axe. */
    public static final double PAS = 0.08;
    /** La marge de la boîte du joueur (la touche comptée un peu avant le contact). */
    public static final double MARGE = 0.05;

    private Trajectoire() {
    }

    /**
     * Le résultat.
     *
     * @param faisable un chemin arrive dans l'eau
     * @param chemin   un chemin possible (x, y, z des pieds à chaque tick), du plongeoir à l'eau ; vide sinon
     * @param ticks    la durée de la chute (ticks) jusqu'à l'eau, ou jusqu'à la dernière place possible
     * @param droit    on peut le finir en tombant tout droit depuis l'une des places du départ (sans rien diriger)
     */
    public record Resultat(boolean faisable, List<double[]> chemin, int ticks, boolean droit) {
    }

    /** Le bloc gêne-t-il (tout sauf l'air et l'eau) ? */
    static boolean obstacle(Maquette m, int x, int y, int z) {
        String id = m.id(x, y, z);
        return id != null && !id.equals("minecraft:water");
    }

    static boolean eau(Maquette m, int x, int y, int z) {
        String id = m.id(x, y, z);
        return id != null && id.equals("minecraft:water");
    }

    public static Resultat calculer(Maquette m, Niveau n) {
        Zone pz = n.puits();
        double ox = pz.x1();
        double oz = pz.z1();
        int nx = (int) Math.floor((pz.x2() - ox) / PAS) + 1;
        int nz = (int) Math.floor((pz.z2() - oz) / PAS) + 1;
        // le départ : le joueur fait un pas dans le vide devant lui (le rebord sud, en face du départ), à un bloc et
        // demi de chaque côté au plus ; il ne prend pas d'élan (pas de saut en courant vers le milieu)
        double dx = n.depart().x();
        double bordSud = pz.z2() - Physique.DEMI_LARGEUR - MARGE;
        BitSet places = new BitSet(nx * nz);
        for (int i = 0; i < nx; i++) {
            for (int k = 0; k < nz; k++) {
                double x = ox + i * PAS;
                double z = oz + k * PAS;
                if (Math.abs(x - dx) <= 1.5 && z <= bordSud && z >= bordSud - 1.0) {
                    places.set(i * nz + k);
                }
            }
        }
        BitSet droitPlaces = (BitSet) places.clone();
        List<BitSet> etapes = new ArrayList<>();
        List<Double> hauteurs = new ArrayList<>();
        etapes.add((BitSet) places.clone());
        hauteurs.add(n.haut());
        double y = n.haut();
        double vy = 0;
        for (int t = 0; t < 600; t++) {
            vy = (vy - Physique.GRAVITE) * Physique.TRAINEE;
            double y2 = y + vy;
            Masques mk = masques(m, ox, oz, nx, nz, y2, y + 1.8);
            // l'eau d'abord (le jeu la regarde avant les obstacles)
            BitSet libres = dilater(places, nx, nz);
            BitSet arrivees = (BitSet) libres.clone();
            arrivees.and(mk.eau);
            BitSet droitArr = (BitSet) droitPlaces.clone();
            droitArr.and(mk.eau);
            boolean droit = !droitArr.isEmpty();
            if (!arrivees.isEmpty()) {
                etapes.add(arrivees);
                hauteurs.add(y2);
                return new Resultat(true, chemin(etapes, hauteurs, nx, nz, ox, oz), t + 1, droit);
            }
            libres.andNot(mk.obstacle);
            droitPlaces.andNot(mk.obstacle);
            places = libres;
            y = y2;
            if (places.isEmpty() || y < pz.y1() - 2) {
                return new Resultat(false, List.of(), t + 1, false);
            }
            etapes.add((BitSet) places.clone());
            hauteurs.add(y);
        }
        return new Resultat(false, List.of(), 600, false);
    }

    private record Masques(BitSet obstacle, BitSet eau) {
    }

    /** Les places dont la boîte (pieds de {@code yBas} à la tête à {@code yHaut}) touche un obstacle, ou l'eau. */
    private static Masques masques(Maquette m, double ox, double oz, int nx, int nz, double yBas, double yHaut) {
        BitSet obs = new BitSet(nx * nz);
        BitSet eau = new BitSet(nx * nz);
        double r = Physique.DEMI_LARGEUR + MARGE;
        int bx1 = (int) Math.floor(ox - 1);
        int bx2 = (int) Math.floor(ox + nx * PAS + 1);
        int bz1 = (int) Math.floor(oz - 1);
        int bz2 = (int) Math.floor(oz + nz * PAS + 1);
        int by1 = (int) Math.floor(yBas - MARGE);
        int by2 = (int) Math.floor(yHaut);
        for (int bx = bx1; bx <= bx2; bx++) {
            for (int bz = bz1; bz <= bz2; bz++) {
                for (int by = by1; by <= by2; by++) {
                    boolean o = obstacle(m, bx, by, bz);
                    boolean w = !o && eau(m, bx, by, bz);
                    if (!o && !w) {
                        continue;
                    }
                    if (by + 1 <= yBas - MARGE && !w) {
                        continue;
                    }
                    // les centres dont la boîte (rayon r) touche le bloc [bx, bx+1] × [bz, bz+1]
                    int i1 = Math.max(0, (int) Math.ceil((bx - r - ox) / PAS));
                    int i2 = Math.min(nx - 1, (int) Math.floor((bx + 1 + r - ox) / PAS));
                    int k1 = Math.max(0, (int) Math.ceil((bz - r - oz) / PAS));
                    int k2 = Math.min(nz - 1, (int) Math.floor((bz + 1 + r - oz) / PAS));
                    if (i1 > i2 || k1 > k2) {
                        continue;
                    }
                    BitSet cible = o ? obs : eau;
                    for (int i = i1; i <= i2; i++) {
                        cible.set(i * nz + k1, i * nz + k2 + 1);
                    }
                }
            }
        }
        return new Masques(obs, eau);
    }

    /** Les places atteignables en un tick (une case de plus sur chaque axe, diagonales comprises). */
    private static BitSet dilater(BitSet a, int nx, int nz) {
        BitSet b = new BitSet(nx * nz);
        for (int c = a.nextSetBit(0); c >= 0; c = a.nextSetBit(c + 1)) {
            int i = c / nz;
            int k = c % nz;
            for (int di = -1; di <= 1; di++) {
                int ii = i + di;
                if (ii < 0 || ii >= nx) {
                    continue;
                }
                int k1 = Math.max(0, k - 1);
                int k2 = Math.min(nz - 1, k + 1);
                b.set(ii * nz + k1, ii * nz + k2 + 1);
            }
        }
        return b;
    }

    /** Un chemin, de la fin vers le début : à chaque tick, une place voisine (au plus une case) de la suivante. */
    private static List<double[]> chemin(List<BitSet> etapes, List<Double> hauteurs, int nx, int nz, double ox,
                                         double oz) {
        int n = etapes.size();
        int[] cases = new int[n];
        BitSet fin = etapes.get(n - 1);
        // la place d'arrivée la plus au milieu de l'eau
        cases[n - 1] = milieu(fin, nz);
        for (int t = n - 2; t >= 0; t--) {
            int c = cases[t + 1];
            int i = c / nz;
            int k = c % nz;
            int choix = -1;
            for (int di = -1; di <= 1 && choix < 0; di++) {
                for (int dk = -1; dk <= 1 && choix < 0; dk++) {
                    int ii = i + di;
                    int kk = k + dk;
                    if (ii >= 0 && ii < nx && kk >= 0 && kk < nz && etapes.get(t).get(ii * nz + kk)) {
                        choix = ii * nz + kk;
                    }
                }
            }
            if (choix < 0) {
                choix = c; // ne devrait pas arriver
            }
            cases[t] = choix;
        }
        List<double[]> out = new ArrayList<>();
        for (int t = 0; t < n; t++) {
            out.add(new double[]{ox + (cases[t] / nz) * PAS, hauteurs.get(t), oz + (cases[t] % nz) * PAS});
        }
        return out;
    }

    private static int milieu(BitSet s, int nz) {
        long si = 0;
        long sk = 0;
        int nb = 0;
        for (int c = s.nextSetBit(0); c >= 0; c = s.nextSetBit(c + 1)) {
            si += c / nz;
            sk += c % nz;
            nb++;
        }
        double mi = (double) si / nb;
        double mk = (double) sk / nb;
        int best = s.nextSetBit(0);
        double d = Double.MAX_VALUE;
        for (int c = s.nextSetBit(0); c >= 0; c = s.nextSetBit(c + 1)) {
            double e = Math.hypot(c / nz - mi, c % nz - mk);
            if (e < d) {
                d = e;
                best = c;
            }
        }
        return best;
    }
}
