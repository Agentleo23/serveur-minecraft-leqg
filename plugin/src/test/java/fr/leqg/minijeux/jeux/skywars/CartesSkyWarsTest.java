package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les cartes du Sky Wars : de vrais blocs, des cages qui tiennent dans le vide, trois coffres par île de départ qui
 * s'ouvrent, des îles qu'on peut relier avec les blocs d'un coffre, et aucune lave qui puisse couler.
 */
class CartesSkyWarsTest {

    static final List<PlanSkyWars> TOUTES = new ArrayList<>();

    static {
        // plusieurs graines : le relief et les détails changent d'une partie à l'autre
        for (long g : new long[]{7, 42, 1234, -99, 20261205}) {
            for (CarteSkyWars c : CarteSkyWars.values()) {
                TOUTES.add(c.dessiner(g));
            }
        }
    }

    private static int bloc(double v) {
        return (int) Math.floor(v);
    }

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (PlanSkyWars d : TOUTES) {
            for (String etat : d.maquette().palette()) {
                if (etat.isEmpty() || etat.equals("minecraft:air")) {
                    continue;
                }
                assertFalse(etat.contains("{"), d.carte().nom() + " : repère pas remplacé : " + etat);
                Material m = Material.matchMaterial(Maquette.id(etat));
                assertNotNull(m, d.carte().nom() + " : bloc inconnu : " + etat);
                assertFalse(etat.contains("[") && (m.data == org.bukkit.block.data.BlockData.class
                                || !org.bukkit.block.data.BlockData.class.isAssignableFrom(m.data)),
                        d.carte().nom() + " : propriétés sur un bloc qui n'en a pas : " + etat);
                // rien qui fond ou qui coule tout seul
                String id = Maquette.id(etat);
                assertFalse(id.equals("minecraft:ice") || id.equals("minecraft:water") || id.equals("minecraft:powder_snow")
                        || id.equals("minecraft:fire") || id.equals("minecraft:tnt"), d.carte().nom() + " : " + etat);
            }
        }
    }

    @Test
    void leNombreDIlesEstCeluiDeLaCarte() {
        for (PlanSkyWars d : TOUTES) {
            assertEquals(d.carte().iles(), d.iles().size(), d.carte().nom());
            for (int i = 0; i < d.iles().size(); i++) {
                assertEquals(i, d.iles().get(i).numero());
                assertEquals(2, d.iles().get(i).cages().size());
            }
        }
        assertEquals(ReglagesSkyWars.ILES_MAX, CarteSkyWars.plusGrande().iles());
    }

    @Test
    void lesCagesSontDansLeVideAuDessusDuSol() {
        for (PlanSkyWars d : TOUTES) {
            Maquette m = d.maquette();
            for (PlanSkyWars.IleDepart ile : d.iles()) {
                for (PlanArene.Point p : ile.cages()) {
                    int x = bloc(p.x());
                    int y = bloc(p.y());
                    int z = bloc(p.z());
                    String ou = d.carte().nom() + " île " + ile.numero() + " cage " + x + " " + y + " " + z;
                    assertEquals(d.sol() + 1 + PlanSkyWars.HAUTEUR_CAGE, y, ou);
                    // la cage (3 × 3, du plancher au toit) et tout ce qui est en dessous jusqu'au sol : vide
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            for (int yy = d.sol() + 1; yy <= y + 2; yy++) {
                                assertTrue(m.vide(x + dx, yy, z + dz), ou + " : occupé en " + (x + dx) + " " + yy + " "
                                        + (z + dz) + " par " + m.id(x + dx, yy, z + dz));
                            }
                        }
                    }
                    // on tombe sur du solide
                    String sol = m.id(x, d.sol(), z);
                    assertNotNull(sol, ou);
                    assertTrue(Socle.plein(sol), ou + " : sol " + sol);
                    // tourné vers le centre (à 50° près)
                    double vers = Math.toDegrees(Math.atan2(-(0.5 - p.x()), 0.5 - p.z()));
                    double ecart = Math.abs(((vers - p.yaw()) % 360 + 540) % 360 - 180);
                    assertTrue(ecart < 50, ou + " : regarde à " + ecart + "° du centre");
                }
            }
        }
    }

    private static int[] devant(String etat) {
        String f = etat.replaceAll(".*facing=([a-z]+).*", "$1");
        return switch (f) {
            case "north" -> new int[]{0, -1};
            case "south" -> new int[]{0, 1};
            case "east" -> new int[]{1, 0};
            default -> new int[]{-1, 0};
        };
    }

    @Test
    void lesCoffresSontLaEtSOuvrent() {
        for (PlanSkyWars d : TOUTES) {
            Maquette m = d.maquette();
            Set<String> places = new HashSet<>();
            for (PlanSkyWars.Coffre c : d.coffres()) {
                String ou = d.carte().nom() + " coffre " + c.sorte() + " " + c.x() + " " + c.y() + " " + c.z();
                assertTrue(places.add(c.x() + " " + c.y() + " " + c.z()), ou + " en double");
                String etat = m.etat(c.x(), c.y(), c.z());
                assertNotNull(etat, ou);
                assertEquals("minecraft:chest", Maquette.id(etat), ou + " : " + etat);
                // rien de plein au-dessus (sinon il ne s'ouvre pas), on peut s'approcher par devant
                String dessus = m.id(c.x(), c.y() + 1, c.z());
                assertTrue(dessus == null || !Socle.plein(dessus) || dessus.contains("carpet"), ou + " : dessus " + dessus);
                int[] f = devant(etat);
                assertTrue(m.vide(c.x() + f[0], c.y(), c.z() + f[1]) || !Socle.plein(m.id(c.x() + f[0], c.y(),
                        c.z() + f[1])), ou + " : devant " + m.id(c.x() + f[0], c.y(), c.z() + f[1]));
                // posé sur quelque chose
                assertFalse(m.vide(c.x(), c.y() - 1, c.z()), ou + " : dans le vide");
                // pas deux coffres côte à côte (ils se colleraient en un grand coffre)
                for (int[] v : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    assertFalse(m.est(c.x() + v[0], c.y(), c.z() + v[1], "chest"), ou + " : coffre collé");
                }
            }
            for (PlanSkyWars.IleDepart ile : d.iles()) {
                List<PlanSkyWars.Coffre> k = d.coffresDeLIle(ile.numero());
                assertEquals(3, k.size(), d.carte().nom() + " île " + ile.numero());
                for (PlanSkyWars.Coffre c : k) {
                    assertEquals(Butin.Sorte.ILE, c.sorte());
                    assertTrue(Math.hypot(c.x() + 0.5 - ile.x(), c.z() + 0.5 - ile.z()) < 10,
                            d.carte().nom() + " : coffre loin de son île");
                }
            }
            assertTrue(d.coffres(Butin.Sorte.MILIEU).size() >= d.iles().size() / 2 * 2, d.carte().nom());
            assertTrue(d.coffres(Butin.Sorte.CENTRE).size() >= 4, d.carte().nom());
            for (PlanSkyWars.Coffre c : d.coffres(Butin.Sorte.CENTRE)) {
                assertTrue(Math.hypot(c.x(), c.z()) <= d.centre() + 1, d.carte().nom() + " : coffre du centre loin");
                assertEquals(-1, c.ile());
            }
            assertEquals(d.coffres().size(), d.coffres(Butin.Sorte.ILE).size() + d.coffres(Butin.Sorte.MILIEU).size()
                    + d.coffres(Butin.Sorte.CENTRE).size());
        }
    }

    @Test
    void laLaveNeCouleJamais() {
        for (PlanSkyWars d : TOUTES) {
            Maquette m = d.maquette();
            int[] n = {0};
            m.pourChaque((x, y, z, e) -> {
                if (!Maquette.id(e).equals("minecraft:lava")) {
                    return;
                }
                n[0]++;
                assertTrue(e.contains("level=0"), e);
                for (int[] v : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}}) {
                    String a = m.id(x + v[0], y + v[1], z + v[2]);
                    assertNotNull(a, d.carte().nom() + " : la lave en " + x + " " + y + " " + z + " touche le vide");
                    assertTrue(a.equals("minecraft:lava") || Socle.plein(a), d.carte().nom() + " : lave contre " + a);
                }
                // jamais sur une île de départ
                for (PlanSkyWars.IleDepart ile : d.iles()) {
                    assertTrue(Math.hypot(x - ile.x(), z - ile.z()) > 14, d.carte().nom() + " : lave sur une île");
                }
            });
            if (d.carte() == CarteSkyWars.VOLCANS) {
                assertTrue(n[0] > 10, "le volcan a de la lave");
            } else {
                assertEquals(0, n[0], d.carte().nom());
            }
        }
    }

    static final int[] OU = new int[2];

    /**
     * Le plus long passage sans aucun bloc (entre sol - 6 et sol + 6) sur le segment de a à b, en blocs (distance à vol
     * d'oiseau : c'est à peu près le nombre de blocs à poser pour un pont).
     */
    private static int plusLongVide(PlanSkyWars d, double ax, double az, double bx, double bz) {
        Maquette m = d.maquette();
        double l = Math.hypot(bx - ax, bz - az);
        int pas = (int) Math.ceil(l * 4);
        double debut = -1;
        double max = 0;
        for (int i = 0; i <= pas; i++) {
            double t = (double) i / pas;
            int x = bloc(ax + (bx - ax) * t);
            int z = bloc(az + (bz - az) * t);
            boolean plein = false;
            for (int y = d.sol() - 6; y <= d.sol() + 6 && !plein; y++) {
                String id = m.id(x, y, z);
                plein = id != null && Socle.plein(id);
            }
            if (plein) {
                debut = -1;
            } else {
                if (debut < 0) {
                    debut = t;
                }
                if ((t - debut) * l + 1 > max) {
                    max = (t - debut) * l + 1;
                    OU[0] = x;
                    OU[1] = z;
                }
            }
        }
        return (int) Math.round(max);
    }

    @Test
    void onPeutRelierLesIlesAvecLesBlocsDUnCoffre() {
        // au plus 20 blocs de vide entre une île de départ et une île du milieu (le noyau en donne au moins 40)
        for (PlanSkyWars d : TOUTES) {
            List<double[]> milieux = new ArrayList<>();
            for (PlanSkyWars.Coffre c : d.coffres(Butin.Sorte.MILIEU)) {
                milieux.add(new double[]{c.x() + 0.5, c.z() + 0.5});
            }
            for (PlanSkyWars.IleDepart ile : d.iles()) {
                // l'île de ruines la plus proche
                double[] best = null;
                for (double[] q : milieux) {
                    if (best == null || Math.hypot(q[0] - ile.x(), q[1] - ile.z())
                            < Math.hypot(best[0] - ile.x(), best[1] - ile.z())) {
                        best = q;
                    }
                }
                assertNotNull(best);
                int v = plusLongVide(d, ile.x(), ile.z(), best[0], best[1]);
                assertTrue(v <= 20, d.carte().nom() + " île " + ile.numero() + " → milieu : " + v + " blocs de vide");
                assertTrue(v >= 4, d.carte().nom() + " île " + ile.numero() + " : trop près du milieu (" + v + ")");
                // et de là, vers le centre
                int c = plusLongVide(d, best[0], best[1], 0.5, 0.5);
                assertTrue(c <= 20, d.carte().nom() + " milieu → centre : " + c + " blocs de vide (jusqu en " + OU[0] + " " + OU[1] + ")");
            }
            // deux îles de départ voisines ne se touchent pas
            for (int i = 0; i < d.iles().size(); i++) {
                PlanSkyWars.IleDepart a = d.iles().get(i);
                PlanSkyWars.IleDepart b = d.iles().get((i + 1) % d.iles().size());
                assertTrue(plusLongVide(d, a.x(), a.z(), b.x(), b.z()) >= 6, d.carte().nom() + " îles " + i
                        + " et voisine trop proches");
            }
        }
    }

    @Test
    void laBordureLesSpectateursEtLeVide() {
        for (PlanSkyWars d : TOUTES) {
            Maquette m = d.maquette();
            double demi = d.bordureDepart() / 2;
            for (PlanSkyWars.IleDepart ile : d.iles()) {
                assertTrue(Math.abs(ile.x()) + 10 < demi && Math.abs(ile.z()) + 10 < demi, d.carte().nom());
            }
            assertTrue(d.bordureFin() < 2 * 22, d.carte().nom());
            assertTrue(d.bordureFin() > 2 * d.centre(), d.carte().nom());
            PlanArene.Point s = d.spectateurs();
            assertTrue(m.vide(bloc(s.x()), bloc(s.y()), bloc(s.z())) && m.vide(bloc(s.x()), bloc(s.y()) + 1, bloc(s.z())));
            assertTrue(d.yElimination() < m.minY(), d.carte().nom());
            assertTrue(d.yPoseMin() > d.yElimination(), d.carte().nom());
            assertTrue(d.rayonChunks() >= 4 && d.rayonChunks() <= 6, d.carte().nom() + " : " + d.rayonChunks());
            assertTrue(d.heure() >= 0 && d.heure() < 24000);
        }
    }

    @Test
    void lesCartesSontLesMemesAvecLaMemeGraine() {
        for (CarteSkyWars c : CarteSkyWars.values()) {
            PlanSkyWars a = c.dessiner(11);
            PlanSkyWars b = c.dessiner(11);
            assertEquals(a.maquette().blocs(), b.maquette().blocs());
            assertEquals(a.coffres(), b.coffres());
            assertEquals(a.iles(), b.iles());
        }
    }
}
