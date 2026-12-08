package fr.leqg.minijeux.jeux.deathrun;

import fr.leqg.minijeux.monde.maquette.Maquette;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les cartes du Death Run : de 12 à 20 pièges variés, un chemin du départ à l'arrivée quand les pièges dorment, des
 * zones de piège jamais collées, chaque bouton dans la cabine, et le plafond invisible toujours hors de portée.
 */
class CartesDeathRunTest {

    private static final List<Circuit> TOUTES = new ArrayList<>();

    static {
        for (CarteDeathRun c : CarteDeathRun.values()) {
            for (long g : new long[]{1, 77, 123456789}) {
                TOUTES.add(c.dessiner(g));
            }
        }
    }

    private static String quoi(Circuit c) {
        return c.carte().nom();
    }

    @Test
    void assezDePiegesVaries() {
        for (Circuit c : TOUTES) {
            int n = c.pieges().size();
            assertTrue(n >= 12 && n <= 20, quoi(c) + " : " + n + " pièges");
            Set<TypePiege.Mecanisme> m = EnumSet.noneOf(TypePiege.Mecanisme.class);
            Set<TypePiege> t = EnumSet.noneOf(TypePiege.class);
            for (Piege p : c.pieges()) {
                m.add(p.type().mecanisme());
                t.add(p.type());
            }
            assertTrue(t.size() >= 8, quoi(c) + " : " + t.size() + " sortes de pièges");
            assertTrue(m.size() >= 6, quoi(c) + " : " + m.size() + " mécanismes");
            for (int i = 0; i < n; i++) {
                assertEquals(i + 1, c.pieges().get(i).numero());
            }
        }
    }

    @Test
    void lesZonesNeSeTouchentPasEtOnPeutSArreterAvant() {
        for (Circuit c : TOUTES) {
            int avant = -1000;
            for (Piege p : c.pieges()) {
                assertTrue(p.x1() - avant >= 5, quoi(c) + " : " + p.nom() + " collé au précédent");
                assertTrue(p.x1() > c.xDepart() + 3 && p.x2() < c.xArrivee() - 2, quoi(c) + " : " + p.nom());
                avant = p.x2();
                // trois colonnes de sol plein juste avant
                Maquette m = c.maquette();
                for (int x = p.x1() - 3; x < p.x1(); x++) {
                    int s = c.solA(x);
                    for (int z = -1; z <= 1; z++) {
                        assertNotNull(m.etat(x, s, z), quoi(c) + " : pas de sol avant " + p.nom());
                    }
                }
            }
        }
    }

    @Test
    void chaqueBoutonEstDansLaCabineEtEnFaceDeSonPiege() {
        for (Circuit c : TOUTES) {
            for (Piege p : c.pieges()) {
                Bloc b = p.bouton();
                assertTrue(c.dansLaCabine(b.x() + 0.5, b.y(), b.z() + 0.5), quoi(c) + " : " + p.nom());
                assertTrue(b.x() >= p.x1() && b.x() <= p.x2());
                assertEquals(p, c.pieceDuBouton(b.x(), b.y(), b.z()));
                assertEquals(p, c.pieceDuBouton(b.x(), b.y() - 1, b.z()));
                assertEquals(p, c.piegeEnFace(b.x() + 0.5));
                assertTrue(c.maquette().etat(b.x(), b.y(), b.z()).contains("button"), quoi(c));
                // le piégeur a la place de se tenir derrière son pupitre
                assertNull(c.maquette().etat(b.x(), b.y(), b.z() + 1), quoi(c) + " : " + p.nom());
                assertNull(c.maquette().etat(b.x(), b.y() + 1, b.z() + 1), quoi(c) + " : " + p.nom());
            }
            for (var pt : c.piegeur()) {
                assertTrue(c.dansLaCabine(pt.x(), pt.y(), pt.z()), quoi(c));
                assertNull(c.maquette().etat((int) Math.floor(pt.x()), (int) pt.y(), (int) Math.floor(pt.z())));
            }
            for (var pt : c.apparitions()) {
                assertTrue(c.permisCoureur(pt.x(), pt.y(), pt.z(), false), quoi(c));
                assertTrue(pt.x() < c.xDepart());
            }
            assertTrue(c.permisCoureur(c.arrivee().x(), c.arrivee().y(), c.arrivee().z(), false));
            assertTrue(c.arrive(c.arrivee().x()));
        }
    }

    @Test
    void lesCoureursNePeuventPasEntrerDansLaCabine() {
        for (Circuit c : TOUTES) {
            for (int x = c.xDepart(); x < c.xArrivee(); x += 3) {
                int s = c.solA(x);
                assertTrue(c.permisCoureur(x + 0.5, s + 1, 0.5, false));
                assertTrue(c.dansLaCabine(x + 0.5, s + 5, 6.5) || x < -10, quoi(c) + " x=" + x);
                assertTrue(!c.permisCoureur(x + 0.5, s + 5, 6.5, false), quoi(c) + " x=" + x);
                // la vitre de la cabine : jamais de trou entre le couloir et la cabine
                for (int y = s + 1; y <= s + 7; y++) {
                    assertNotNull(c.maquette().etat(x, y, Parcours.MUR_D), quoi(c) + " x=" + x + " y=" + y);
                }
            }
        }
    }

    @Test
    void lePlafondInvisibleEstHorsDePortee() {
        for (Circuit c : TOUTES) {
            int[] n = {0};
            c.maquette().pourChaque((x, y, z, e) -> {
                if (e.startsWith("minecraft:barrier")) {
                    n[0]++;
                    assertTrue(y - c.solA(x) >= 9, quoi(c) + " : barrière à " + (y - c.solA(x)) + " du sol en " + x);
                    assertTrue(Math.abs(z) <= Parcours.LARGE, quoi(c) + " : barrière hors du couloir");
                }
            });
            assertTrue(n[0] > 0);
        }
    }

    /** Peut-on se tenir debout ici (dessus du bloc à y, deux blocs d'air au-dessus) ? */
    private static boolean debout(Maquette m, int x, int y, int z) {
        String sol = m.etat(x, y, z);
        if (sol == null || sol.contains("trapdoor") && sol.contains("open=true")) {
            return false;
        }
        return libre(m.etat(x, y + 1, z)) && libre(m.etat(x, y + 2, z));
    }

    private static boolean libre(String e) {
        return e == null || e.contains("torch") || e.contains("_button");
    }

    /** La hauteur où l'on se tient dans cette colonne, ou MIN_VALUE. */
    private static int hauteur(Circuit c, int x, int z) {
        int s = c.solA(x);
        Maquette m = c.maquette();
        if (m.etat(x, s + 1, z) != null && m.etat(x, s + 1, z).contains("stairs") && debout(m, x, s + 1, z)) {
            return s + 1;
        }
        return debout(m, x, s, z) ? s : Integer.MIN_VALUE;
    }

    @Test
    void onPeutAllerDuDepartALArriveeQuandLesPiegesDorment() {
        for (Circuit c : TOUTES) {
            int xa = c.xArrivee();
            ArrayDeque<int[]> file = new ArrayDeque<>();
            Set<Long> vus = new HashSet<>();
            for (int z = -3; z <= 3; z++) {
                if (hauteur(c, 1, z) != Integer.MIN_VALUE) {
                    file.add(new int[]{1, z});
                    vus.add(1L * 100 + z);
                }
            }
            boolean arrive = false;
            int plusLoin = 0;
            while (!file.isEmpty()) {
                int[] a = file.poll();
                int ha = hauteur(c, a[0], a[1]);
                plusLoin = Math.max(plusLoin, a[0]);
                if (a[0] >= xa + 1) {
                    arrive = true;
                    break;
                }
                for (int dx = -1; dx <= 3; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dz == 0) {
                            continue;
                        }
                        int bx = a[0] + dx;
                        int bz = a[1] + dz;
                        if (bz < -3 || bz > 3 || bx < 1) {
                            continue;
                        }
                        int hb = hauteur(c, bx, bz);
                        if (hb == Integer.MIN_VALUE || hb - ha > 1) {
                            continue;
                        }
                        // un saut (plus d'un bloc) : pas en montant, au plus deux blocs de vide
                        if (Math.abs(dx) > 1 && hb > ha) {
                            continue;
                        }
                        long k = (long) bx * 100 + bz;
                        if (vus.add(k)) {
                            file.add(new int[]{bx, bz});
                        }
                    }
                }
            }
            assertTrue(arrive, quoi(c) + " : bloqué vers x = " + plusLoin + " (arrivée en " + xa + ")");
        }
    }

    @Test
    void sousLesPiegesEtLesSautsIlYALaFosse() {
        for (Circuit c : TOUTES) {
            for (Piege p : c.pieges()) {
                if (p.type().mecanisme() == TypePiege.Mecanisme.OUVERTURE) {
                    for (int z = -3; z <= 3; z++) {
                        final int zz = z;
                        boolean piege = p.blocs().stream().anyMatch(b -> b.x() == p.x1() && b.z() == zz);
                        if (!piege && p == c.pieges().getFirst() && z == -3) {
                            // la bande sûre du premier piège, le long du mur : un vrai sol dessous
                            assertNotNull(c.maquette().etat(p.x1(), p.sol() - 1, z), quoi(c) + " : " + p.nom());
                            continue;
                        }
                        assertNull(c.maquette().etat(p.x1(), p.sol() - 1, z), quoi(c) + " : " + p.nom());
                    }
                }
            }
            assertTrue(c.dansLaFosse(30.5, c.solA(30.5) - 1.5));
            assertTrue(!c.dansLaFosse(30.5, c.solA(30.5) + 1));
        }
    }

    @Test
    void lePremierPiegeLaisseUneBandeSureLeLongDuMur() {
        for (Circuit c : TOUTES) {
            Piege p = c.pieges().getFirst();
            assertTrue(p.type().mecanisme() == TypePiege.Mecanisme.OUVERTURE
                    || p.type().mecanisme() == TypePiege.Mecanisme.GLISSADE, quoi(c));
            for (int x = p.x1(); x <= p.x2(); x++) {
                final int xx = x;
                assertTrue(p.blocs().stream().noneMatch(b -> b.x() == xx && b.z() == -3), quoi(c) + " x=" + x);
            }
        }
    }

    @Test
    void lesLampesDuDepartSontEteintesAuDessin() {
        for (Circuit c : TOUTES) {
            for (Bloc b : Parcours.lampesDepart()) {
                assertEquals(Parcours.LAMPE_ETEINTE, c.maquette().etat(b.x(), b.y(), b.z()), quoi(c));
            }
        }
    }

    @Test
    void leDessinNeChangePasAvecLaMemeGraine() {
        Circuit a = CarteDeathRun.GLACE.dessiner(5);
        Circuit b = CarteDeathRun.GLACE.dessiner(5);
        assertEquals(a.maquette().blocs(), b.maquette().blocs());
        assertEquals(a.maquette().compte(), b.maquette().compte());
    }

    /**
     * Sceptique : un arrivé ne revient jamais dans le couloir (il tombait dans une fosse d'où rien ne le sortait : plus
     * éliminable, soigné sans fin) ; il reste dans la salle d'arrivée, et la cabine ne lui est ouverte que pour la
     * chasse.
     */
    @Test
    void unArriveNeRevientPasDansLeCouloir() {
        for (Circuit c : TOUTES) {
            for (int x = c.xDepart(); x < c.xArrivee() - 1; x += 2) {
                int s = c.solA(x);
                assertTrue(c.permisCoureur(x + 0.5, s + 1, 0.5, true), quoi(c) + " x=" + x);
                assertFalse(c.permisArrive(x + 0.5, s + 1, 0.5, true), quoi(c) + " couloir x=" + x);
                assertFalse(c.permisArrive(x + 0.5, s - 3, 0.5, true), quoi(c) + " fosse x=" + x);
                // la cabine, seulement pour la chasse
                assertTrue(c.permisArrive(x + 0.5, s + 5, 6.5, true) || !c.dansLaCabine(x + 0.5, s + 5, 6.5),
                        quoi(c) + " cabine x=" + x);
                assertFalse(c.permisArrive(x + 0.5, s + 5, 6.5, false), quoi(c) + " cabine fermée x=" + x);
            }
            assertTrue(c.permisArrive(c.arrivee().x(), c.arrivee().y(), c.arrivee().z(), false), quoi(c));
            assertTrue(c.permisArrive(c.xArrivee() + 0.2, c.solA(c.xArrivee()) + 1, 0.5, false), quoi(c));
        }
    }
}
