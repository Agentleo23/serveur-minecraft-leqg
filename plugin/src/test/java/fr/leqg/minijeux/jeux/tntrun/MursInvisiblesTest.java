package fr.leqg.minijeux.jeux.tntrun;

import fr.leqg.minijeux.monde.maquette.Maquette;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les murs invisibles du TNT Run (2.13.1) : les joueurs se cognaient à un mur de barrières collé au bord des étages
 * (en courant le long du bord, en sautant pour se laisser tomber). Le mur est maintenant loin des étages, lisse, d'un
 * seul tour, et l'air autour des étages est vide jusqu'à lui.
 */
class MursInvisiblesTest {

    /** Chaque carte, pour 2, 6, 10 et 15 joueurs, avec 2, 3 et 4 étages. */
    private static List<Arene> arenes() {
        List<Arene> out = new ArrayList<>();
        long g = 1;
        for (CarteTntRun c : CarteTntRun.values()) {
            for (int j : new int[]{2, 6, 10, 15}) {
                for (int n : new int[]{4, 3, 2}) {
                    out.add(c.dessiner(j, n, g++ * 7919));
                }
            }
        }
        return out;
    }

    private static final List<Arene> TOUTES = arenes();

    private static String quoi(Arene a) {
        return a.carte().nom() + " (" + a.etages().size() + " étages, rayon " + a.rayon() + ")";
    }

    /** Distance (de centre à centre) de cette colonne à la plus proche colonne d'un étage. */
    private static double distance(Masque union, int x, int z) {
        double best = Double.MAX_VALUE;
        int b = union.borne();
        for (int ux = -b; ux <= b; ux++) {
            for (int uz = -b; uz <= b; uz++) {
                if (union.contient(ux, uz)) {
                    best = Math.min(best, Math.hypot(x - ux, z - uz));
                }
            }
        }
        return best;
    }

    /** Écart de Tchebychev (le plus grand des deux écarts) de cette colonne à la plus proche colonne d'un étage. */
    private static int ecart(Masque union, int x, int z) {
        int best = Integer.MAX_VALUE;
        int b = union.borne();
        for (int ux = -b; ux <= b; ux++) {
            for (int uz = -b; uz <= b; uz++) {
                if (union.contient(ux, uz)) {
                    best = Math.min(best, Math.max(Math.abs(x - ux), Math.abs(z - uz)));
                }
            }
        }
        return best;
    }

    @Test
    void aucuneBarriereAMoinsDeQuatreBlocsDUnEtage() {
        assertTrue(Plateaux.ECART_MUR >= 4);
        for (Arene a : TOUTES) {
            Masque union = Plateaux.union(a.etages());
            Masque enceinte = Plateaux.enceinte(union);
            Masque mur = Plateaux.mur(union);
            int yb = Plateaux.bas(a.etages());
            int yh = Plateaux.haut(a.etages());
            int[] n = {0};
            a.maquette().pourChaque((x, y, z, s) -> {
                if (!Maquette.id(s).equals("minecraft:barrier")) {
                    return;
                }
                n[0]++;
                String ou = quoi(a) + " : barrière en " + x + "," + y + "," + z;
                assertTrue(mur.contient(x, z), ou + " hors du mur");
                assertFalse(enceinte.contient(x, z), ou + " dans l'enceinte (une poche au milieu des étages)");
                assertTrue(y >= yb && y <= yh, ou);
            });
            assertTrue(n[0] > 0, quoi(a) + " : il y a bien un mur");
            // chaque colonne du mur : au moins ECART_MUR blocs d'un étage, et au moins trois blocs d'air entre les deux
            mur.pourChaque((x, z) -> {
                assertTrue(distance(union, x, z) >= Plateaux.ECART_MUR, quoi(a) + " : mur trop près en " + x + "," + z);
                assertTrue(ecart(union, x, z) >= 4, quoi(a) + " : mur trop près en " + x + "," + z);
            });
        }
    }

    /** Une seule lisière : ni poche au milieu des étages, ni trou entre deux étages bouché par une barrière. */
    @Test
    void lEnceinteEstDUnSeulTenantEtContientTousLesEtages() {
        for (Arene a : TOUTES) {
            Masque union = Plateaux.union(a.etages());
            Masque enceinte = Plateaux.enceinte(union);
            union.pourChaque((x, z) -> assertTrue(enceinte.contient(x, z), quoi(a)));
            assertEquals(enceinte.nombre(), enceinte.seulTenant().nombre(), quoi(a));
            // pas de trou dans l'enceinte : tout ce qui n'est pas l'enceinte est joignable depuis le bord
            Masque mur = Plateaux.mur(union);
            int b = mur.borne();
            Masque reste = Masque.de(b, (x, z) -> !enceinte.contient(x, z));
            assertEquals(reste.nombre(), reste.seulTenant().nombre(), quoi(a) + " : une poche hors de l'enceinte");
        }
    }

    /** On ne sort jamais de l'enceinte : le mur en fait le tour sans un seul passage, et il est assez haut. */
    @Test
    void leMurEstFermeEtAssezHaut() {
        for (Arene a : TOUTES) {
            Masque union = Plateaux.union(a.etages());
            Masque mur = Plateaux.mur(union);
            Masque enceinte = Plateaux.enceinte(union);
            int b = mur.borne();
            // en partant du milieu sans traverser le mur (même en diagonale), on reste dans l'enceinte
            Masque libre = Masque.de(b, (x, z) -> !mur.contient(x, z));
            Masque joint = joignable(libre, 0, 0);
            joint.pourChaque((x, z) -> assertTrue(enceinte.contient(x, z), quoi(a) + " : on sort en " + x + "," + z));
            assertTrue(joint.nombre() >= union.nombre(), quoi(a));
        }
        // un double saut (0,88 vers le haut) parti du plus haut permis : les pieds ne dépassent jamais le haut du mur
        double y = Arene.SAUT_PLAFOND + 1;
        double vy = 0.88;
        double max = y;
        for (int t = 0; t < 60; t++) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            max = Math.max(max, y);
        }
        assertTrue(max + 1.0 < Plateaux.MUR_AU_DESSUS + 1, "sommet " + max); // pieds au-dessus de l'étage du haut
    }

    /** Les colonnes joignables depuis (x, z) en passant d'une colonne libre à une voisine, même en diagonale. */
    private static Masque joignable(Masque libre, int x0, int z0) {
        int b = libre.borne();
        Masque out = new Masque(b);
        java.util.ArrayDeque<int[]> file = new java.util.ArrayDeque<>();
        file.add(new int[]{x0, z0});
        out.mettre(x0, z0, true);
        while (!file.isEmpty()) {
            int[] c = file.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int x = c[0] + dx;
                    int z = c[1] + dz;
                    if (Math.abs(x) <= b && Math.abs(z) <= b && libre.contient(x, z) && !out.contient(x, z)) {
                        out.mettre(x, z, true);
                        file.add(new int[]{x, z});
                    }
                }
            }
        }
        return out;
    }

    /** Le décor n'entre jamais dans l'enceinte : rien n'y est coupé, rien n'y est atteignable. */
    @Test
    void leDecorResteHorsDeLEnceinte() {
        for (CarteTntRun c : CarteTntRun.values()) {
            for (int j : new int[]{2, 6, 10, 15, 16}) {
                for (int n : new int[]{4, 3, 2}) {
                    Arene d = c.decorSeul(j, n, 31L * j + n);
                    Masque union = Plateaux.union(d.etages());
                    Masque enceinte = Plateaux.enceinte(union);
                    Masque mur = Plateaux.mur(union);
                    int yb = Plateaux.bas(d.etages());
                    int yh = Plateaux.haut(d.etages());
                    int b = mur.borne();
                    for (int x = -b; x <= b; x++) {
                        for (int z = -b; z <= b; z++) {
                            if (!enceinte.contient(x, z) && !mur.contient(x, z)) {
                                continue;
                            }
                            for (int y = yb; y <= yh; y++) {
                                String s = d.maquette().etat(x, y, z);
                                assertTrue(s == null || Maquette.id(s).equals("minecraft:light"),
                                        quoi(d) + " " + j + " joueurs : décor dans l'enceinte en " + x + "," + y + ","
                                                + z + " : " + s);
                            }
                        }
                    }
                }
            }
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Un joueur qui saute ou se laisse tomber par le bord
    // ════════════════════════════════════════════════════════════

    private enum Issue { ELIMINE, SUR_UN_ETAGE, SUR_AUTRE_CHOSE, EN_L_AIR }

    /** Ce qui arrive à un joueur parti du bord ; {@code heurt} : distance aux étages au premier heurt d'une barrière. */
    private record Chute(Issue issue, double heurt, String bloc) {
    }

    /** Un bloc qui arrête un joueur : tout sauf l'air et les lumières (le décor compte comme un bloc plein). */
    private static boolean plein(Maquette m, int x, int y, int z) {
        String s = m.etat(x, y, z);
        return s != null && !Maquette.id(s).equals("minecraft:light");
    }

    private static boolean touche(Maquette m, double x, double y, double z) {
        for (int bx = (int) Math.floor(x - 0.3); bx <= (int) Math.floor(x + 0.3 - 1e-7); bx++) {
            for (int by = (int) Math.floor(y); by <= (int) Math.floor(y + 1.8 - 1e-7); by++) {
                for (int bz = (int) Math.floor(z - 0.3); bz <= (int) Math.floor(z + 0.3 - 1e-7); bz++) {
                    if (plein(m, bx, by, bz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Une barrière dans la boîte du joueur (le heurt d'un bloc visible, le côté d'un étage plus bas, ne compte pas). */
    private static boolean barriere(Maquette m, double x, double y, double z) {
        for (int bx = (int) Math.floor(x - 0.3); bx <= (int) Math.floor(x + 0.3 - 1e-7); bx++) {
            for (int by = (int) Math.floor(y); by <= (int) Math.floor(y + 1.8 - 1e-7); by++) {
                for (int bz = (int) Math.floor(z - 0.3); bz <= (int) Math.floor(z + 0.3 - 1e-7); bz++) {
                    String s = m.etat(bx, by, bz);
                    if (s != null && Maquette.id(s).equals("minecraft:barrier")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static String sousLesPieds(Arene a, double x, double y, double z) {
        int by = (int) Math.floor(y - 0.01);
        StringBuilder sb = new StringBuilder();
        for (int bx = (int) Math.floor(x - 0.3); bx <= (int) Math.floor(x + 0.3 - 1e-7); bx++) {
            for (int bz = (int) Math.floor(z - 0.3); bz <= (int) Math.floor(z + 0.3 - 1e-7); bz++) {
                if (a.sol(bx, by, bz)) {
                    return null;
                }
                String s = a.maquette().etat(bx, by, bz);
                if (s != null) {
                    sb.append(s).append(' ');
                }
            }
        }
        return sb.toString();
    }

    /**
     * Le vol d'un joueur (physique de Minecraft, simplifiée) : départ au milieu d'une colonne du bord, vitesse
     * horizontale {@code v0} dans la direction (dx, dz), saut si {@code saut}, qui continue d'appuyer vers l'avant en
     * l'air (sprint).
     */
    private static Chute voler(Arene a, Masque union, double x, double y, double z, double dx, double dz, double v0,
                               boolean saut) {
        Maquette m = a.maquette();
        double vx = dx * v0;
        double vz = dz * v0;
        double vy = saut ? 0.42 : 0;
        double heurt = Double.NaN;
        String bloc = "";
        int yElim = a.yElimination();
        for (int t = 0; t < 400; t++) {
            // vertical d'abord, puis x, puis z (comme Minecraft)
            if (touche(m, x, y + vy, z)) {
                if (vy < 0) {
                    String dessous = sousLesPieds(a, x, Math.floor(y + vy) + 1, z);
                    return new Chute(dessous == null ? Issue.SUR_UN_ETAGE : Issue.SUR_AUTRE_CHOSE, heurt,
                            dessous == null ? "" : dessous);
                }
                vy = 0;
            } else {
                y += vy;
            }
            if (y < yElim) {
                return new Chute(Issue.ELIMINE, heurt, bloc);
            }
            for (int axe = 0; axe < 2; axe++) {
                double nx = axe == 0 ? x + vx : x;
                double nz = axe == 1 ? z + vz : z;
                if (touche(m, nx, y, nz)) {
                    if (Double.isNaN(heurt) && barriere(m, nx, y, nz)) {
                        heurt = Math.sqrt(distance2(union, x, z)); // du bord du joueur au bloc d'étage le plus proche
                        bloc = "heurt à " + (int) Math.floor(nx) + "," + (int) Math.floor(y) + "," + (int) Math.floor(nz);
                    }
                    if (axe == 0) {
                        vx = 0;
                    } else {
                        vz = 0;
                    }
                } else {
                    x = nx;
                    z = nz;
                }
            }
            vy = (vy - 0.08) * 0.98;
            vx = vx * 0.91 + dx * 0.026;
            vz = vz * 0.91 + dz * 0.026;
        }
        return new Chute(Issue.EN_L_AIR, heurt, bloc);
    }

    /** Carré de la distance d'un point au bloc le plus proche d'un étage. */
    private static double distance2(Masque union, double x, double z) {
        double best = Double.MAX_VALUE;
        int b = union.borne();
        int cx = (int) Math.floor(x);
        int cz = (int) Math.floor(z);
        for (int ux = Math.max(-b, cx - 12); ux <= Math.min(b, cx + 12); ux++) {
            for (int uz = Math.max(-b, cz - 12); uz <= Math.min(b, cz + 12); uz++) {
                if (union.contient(ux, uz)) {
                    double ex = Math.max(Math.max(ux - x, x - (ux + 1)), 0);
                    double ez = Math.max(Math.max(uz - z, z - (uz + 1)), 0);
                    best = Math.min(best, ex * ex + ez * ez);
                }
            }
        }
        return best;
    }

    /**
     * Depuis chaque colonne du bord de chaque étage, vers l'extérieur : en sautant (élan du sprint), en marchant, en
     * se laissant glisser : on tombe librement, jusqu'à un étage plus bas ou jusqu'à l'élimination ; on ne se pose
     * jamais sur autre chose qu'un étage, et on ne heurte jamais une barrière à moins de 2,5 blocs des étages (en pleine chute).
     */
    @Test
    void sauterDuBordFaitTomberLibrement() {
        int essais = 0;
        int heurts = 0;
        for (Arene a : TOUTES) {
            if (a.etages().size() != 4) {
                continue;
            }
            Masque union = Plateaux.union(a.etages());
            for (Etage e : a.etages()) {
                int[] k = {0};
                List<double[]> departs = new ArrayList<>();
                e.masque().pourChaque((x, z) -> {
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        if (!e.contient(x + d[0], z + d[1]) && k[0]++ % 2 == 0) {
                            departs.add(new double[]{x, z, d[0], d[1]});
                        }
                    }
                });
                for (double[] dep : departs) {
                    double cx = dep[0] + 0.5;
                    double cz = dep[1] + 0.5;
                    // vers le voisin vide, puis en biais vers l'extérieur
                    double rx = cx;
                    double rz = cz;
                    double rl = Math.hypot(rx, rz);
                    double[][] dirs = {{dep[2], dep[3]}, {rx / rl, rz / rl}};
                    for (double[] dir : dirs) {
                        for (double[] f : new double[][]{{0.48, 1}, {0.28, 0}, {0.1, 0}}) {
                            Chute c = voler(a, union, cx, e.y() + 1, cz, dir[0], dir[1], f[0], f[1] > 0);
                            essais++;
                            String ou = quoi(a) + " étage " + e.numero() + " depuis " + (int) dep[0] + ","
                                    + (int) dep[1] + " : " + c;
                            assertTrue(c.issue() == Issue.ELIMINE || c.issue() == Issue.SUR_UN_ETAGE, ou);
                            if (!Double.isNaN(c.heurt())) {
                                heurts++;
                                assertTrue(c.heurt() >= 2.5, ou); // déjà loin dans le vide, en pleine chute
                            }
                        }
                    }
                }
            }
        }
        assertTrue(essais > 5_000, "essais " + essais);
        System.out.println("TNT Run : " + essais + " sauts et chutes depuis le bord, " + heurts
                + " heurtent le mur (tous à plus de 2,5 blocs des étages, déjà en pleine chute)");
    }

    /** Pour le rapport : le relevé des murs de chaque carte (aucune barrière près d'un étage, aucune poche). */
    @Test
    void releve() {
        StringBuilder sb = new StringBuilder("TNT Run, murs invisibles (4 étages) :\n");
        for (Arene a : TOUTES) {
            if (a.etages().size() != 4) {
                continue;
            }
            Masque union = Plateaux.union(a.etages());
            Masque mur = Plateaux.mur(union);
            int[] pres = {0};
            double[] min = {Double.MAX_VALUE};
            mur.pourChaque((x, z) -> {
                double d = distance(union, x, z);
                min[0] = Math.min(min[0], d);
                if (ecart(union, x, z) <= 1) {
                    pres[0]++;
                }
            });
            int[] bord = {0};
            for (Etage e : a.etages()) {
                e.masque().pourChaque((x, z) -> {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (mur.contient(x + dx, z + dz)) {
                                bord[0]++;
                                return;
                            }
                        }
                    }
                });
            }
            sb.append(String.format("  %-10s rayon %2d : %3d colonnes de mur, la plus proche à %.1f blocs ; %d à 1 bloc"
                    + " ou moins ; %d colonnes d'étage collées au mur%n", a.carte().nom(), a.rayon(), mur.nombre(),
                    min[0], pres[0], bord[0]));
            assertEquals(0, pres[0]);
            assertEquals(0, bord[0]);
        }
        System.out.print(sb);
    }
}
