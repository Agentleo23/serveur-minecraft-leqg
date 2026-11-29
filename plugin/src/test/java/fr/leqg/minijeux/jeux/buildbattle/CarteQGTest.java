package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La carte « le QG dans les nuages » : parcelles libres au-dessus de leur sol, îles, QG, enseigne, podium. */
class CarteQGTest {

    private static final Map<Integer, CarteQG.Carte> CACHE = new java.util.HashMap<>();

    private static CarteQG.Carte carte(int joueurs) {
        return CACHE.computeIfAbsent(joueurs, j -> CarteQG.pour(12345L, j));
    }

    @Test
    void uneParcelleParJoueurSurLAnneau() {
        for (int n = 1; n <= 8; n++) {
            CarteQG.Carte c = carte(n);
            assertEquals(n, c.parcelles().size(), n + " joueurs");
            assertEquals(c.emplacements(), c.parcelles().size() + c.jardins().size(), "chaque place : parcelle ou jardin");
            assertEquals(n <= 6 ? 6 : 8, c.emplacements());
            Set<Integer> places = new HashSet<>();
            for (Parcelle p : c.parcelles()) {
                assertTrue(places.add(p.index()));
                assertEquals(CarteQG.TAILLE, p.taille());
                assertEquals(CarteQG.SOL, p.sol());
                assertEquals(CarteQG.SOL + CarteQG.HAUTEUR, p.haut());
            }
        }
    }

    @Test
    void lesParcellesSontRepartiesAutourDuQG() {
        assertEquals(List.of(0, 3), CarteQG.places(2, 6), "face à face");
        assertEquals(List.of(0, 2, 4), CarteQG.places(3, 6), "en triangle");
        assertEquals(List.of(0, 1, 3, 4), CarteQG.places(4, 6));
        assertEquals(List.of(0, 1, 2, 3, 4, 5), CarteQG.places(6, 6));
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6), CarteQG.places(7, 8));
        assertEquals(List.of(0), CarteQG.places(1, 6));
    }

    @Test
    void auDessusDuSolDesParcellesIlNyARien() {
        for (int n : new int[]{1, 3, 6, 8}) {
            CarteQG.Carte c = carte(n);
            Maquette m = c.maquette();
            for (Parcelle p : c.parcelles()) {
                for (int x = p.minX(); x <= p.maxX(); x++) {
                    for (int z = p.minZ(); z <= p.maxZ(); z++) {
                        assertEquals("minecraft:grass_block", m.id(x, p.sol(), z), "sol plein " + x + "," + z);
                        for (int y = p.sol() + 1; y <= p.haut() + Parcelle.MARGE + 2; y++) {
                            assertNull(m.etat(x, y, z), "rien dans l'air de la parcelle : " + x + "," + y + "," + z
                                    + " = " + m.etat(x, y, z));
                        }
                    }
                }
                // la terre sous le sol : l'île
                assertNotNull(m.etat((int) p.centreX(), p.sol() - 1, (int) p.centreZ()));
            }
        }
    }

    @Test
    void autourDeLaParcelleLeSolEstPleinAssezLoinPourQueLEauSEtaleDedans() {
        // l'eau cherche une pente à 4 blocs au plus : à moins de 5 blocs du bord de la parcelle (en marchant), pas de
        // vide sous le niveau du sol, quelle que soit la graine de la partie (sinon l'eau posée au bord ne coule que
        // vers le vide, le jeu l'arrête au bord, et elle ne s'étale pas dans la parcelle)
        for (long graine : new long[]{1L, 12345L, 987654321L, -42L, 20261129L}) {
            CarteQG.Carte c = CarteQG.pour(graine, 6);
            Maquette m = c.maquette();
            for (Parcelle p : c.parcelles()) {
                for (int x = p.minX() - 5; x <= p.maxX() + 5; x++) {
                    for (int z = p.minZ() - 5; z <= p.maxZ() + 5; z++) {
                        int pas = Math.max(0, p.minX() - x) + Math.max(0, x - p.maxX())
                                + Math.max(0, p.minZ() - z) + Math.max(0, z - p.maxZ());
                        if (pas == 0 || pas > 5) {
                            continue;
                        }
                        assertNotNull(m.etat(x, p.sol(), z), "graine " + graine + " : vide au ras du sol en " + x + ","
                                + z + " (parcelle " + p.index() + ")");
                    }
                }
            }
        }
    }

    @Test
    void chaqueParcelleEstBordeeEtEclairee() {
        CarteQG.Carte c = carte(6);
        Maquette m = c.maquette();
        for (Parcelle p : c.parcelles()) {
            for (int x = p.minX() - 1; x <= p.maxX() + 1; x++) {
                String a = m.id(x, p.sol(), p.minZ() - 1);
                String b = m.id(x, p.sol(), p.maxZ() + 1);
                assertEquals("minecraft:" + CarteQG.BORD_INTERIEUR, a);
                assertEquals("minecraft:" + CarteQG.BORD_INTERIEUR, b);
            }
            int[][] coins = {{p.minX() - 2, p.minZ() - 2}, {p.maxX() + 2, p.maxZ() + 2}, {p.minX() - 2, p.maxZ() + 2},
                    {p.maxX() + 2, p.minZ() - 2}};
            for (int[] q : coins) {
                assertEquals("minecraft:purpur_pillar", m.id(q[0], p.sol() + 1, q[1]));
                assertEquals("minecraft:lantern", m.id(q[0], p.sol() + 3, q[1]));
            }
        }
    }

    @Test
    void lesParcellesNeSeTouchentPasEtTiennentDansLaBordure() {
        for (int n : new int[]{2, 6, 7, 8}) {
            CarteQG.Carte c = carte(n);
            double demi = c.bordure() / 2;
            List<Parcelle> ps = c.parcelles();
            for (int i = 0; i < ps.size(); i++) {
                Parcelle a = ps.get(i);
                // la zone de vote reste dans la bordure du monde
                assertTrue(a.minX() - Parcelle.MARGE_VOTE > -demi && a.maxX() + Parcelle.MARGE_VOTE < demi, "x " + a);
                assertTrue(a.minZ() - Parcelle.MARGE_VOTE > -demi && a.maxZ() + Parcelle.MARGE_VOTE < demi, "z " + a);
                for (int j = i + 1; j < ps.size(); j++) {
                    Parcelle b = ps.get(j);
                    int ecartX = Math.max(b.minX() - a.maxX(), a.minX() - b.maxX());
                    int ecartZ = Math.max(b.minZ() - a.maxZ(), a.minZ() - b.maxZ());
                    assertTrue(Math.max(ecartX, ecartZ) > 2 * Parcelle.MARGE + 10, "parcelles trop proches " + a + " " + b);
                }
                // loin de la place du QG
                assertFalse(Math.abs(a.centreX()) < 35 && Math.abs(a.centreZ()) < 35, "trop près du QG " + a);
            }
            double carte = c.rayonAnneau() + CarteQG.TAILLE / 2.0 + Parcelle.MARGE_VOTE;
            assertTrue(c.rayonChunks() * 16 >= carte, "les chunks de toute la carte sont préparés");
            assertTrue(demi > 512, "la bordure du monde est au-delà de toute distance d'affichage (invisible)");
        }
    }

    @Test
    void lesVotantsArriventDevantLaParcelleTournesVersElle() {
        for (Parcelle p : carte(6).parcelles()) {
            PlanArene.Point v = p.vue();
            assertTrue(p.dansLaZone(v.x(), v.y(), v.z(), Parcelle.MARGE_VOTE), "dans la zone de vote " + p);
            assertFalse(p.dansLaZone(v.x(), v.y(), v.z(), 0), "devant, pas dedans " + p);
            // regarder vers le centre de la parcelle
            double vx = -Math.sin(Math.toRadians(v.yaw()));
            double vz = Math.cos(Math.toRadians(v.yaw()));
            double tx = p.centreX() - v.x();
            double tz = p.centreZ() - v.z();
            assertTrue(vx * tx + vz * tz > 0.9 * Math.hypot(tx, tz), "regarde la parcelle " + p + " " + v);
            // et le devant est tourné vers le QG
            double dx = -p.centreX();
            double dz = -p.centreZ();
            assertTrue(p.dxDevant() * dx + p.dzDevant() * dz > 0, "devant vers le QG " + p);
            PlanArene.Point a = p.arrivee();
            assertTrue(p.contient((int) Math.floor(a.x()), (int) a.y(), (int) Math.floor(a.z())), "arrivée sur la parcelle");
        }
    }

    @Test
    void podiumEtPublicSontSurDesBlocsPleinsAvecDeLaPlace() {
        CarteQG.Carte c = carte(4);
        Maquette m = c.maquette();
        List<PlanArene.Point> pts = new ArrayList<>(c.podium());
        pts.add(c.publicPt());
        for (PlanArene.Point pt : pts) {
            int x = (int) Math.floor(pt.x());
            int y = (int) pt.y();
            int z = (int) Math.floor(pt.z());
            assertNotNull(m.etat(x, y - 1, z), "debout sur un bloc " + pt);
            assertNull(m.etat(x, y, z), "place pour les pieds " + pt + " : " + m.etat(x, y, z));
            assertNull(m.etat(x, y + 1, z), "place pour la tête " + pt + " : " + m.etat(x, y + 1, z));
            assertTrue(PartieBuildBattle.PLACE.dansLaZone(pt.x(), pt.y(), pt.z(), 0), "sur la place " + pt);
        }
        assertEquals("minecraft:gold_block", m.id(0, CarteQG.SOL + 3, -1));
        assertEquals("minecraft:iron_block", m.id(-3, CarteQG.SOL + 2, -1));
        assertEquals("minecraft:waxed_copper_block", m.id(3, CarteQG.SOL + 1, -1));
    }

    @Test
    void leQGLeMatEtLEnseigneSontLa() {
        CarteQG.Carte c = carte(6);
        Maquette m = c.maquette();
        Map<String, Integer> n = m.compte();
        // enseigne : lettres lumineuses des deux côtés (même nombre de blocs devant et derrière)
        int devant = 0;
        int derriere = 0;
        for (int x = -20; x <= 20; x++) {
            for (int y = CarteQG.ENSEIGNE_BAS; y <= CarteQG.ENSEIGNE_HAUT; y++) {
                if (m.id(x, y, CarteQG.ENSEIGNE_Z) != null && m.id(x, y, CarteQG.ENSEIGNE_Z).endsWith("stained_glass")) {
                    devant++;
                }
                if (m.id(x, y, CarteQG.ENSEIGNE_Z - 4) != null
                        && m.id(x, y, CarteQG.ENSEIGNE_Z - 4).endsWith("stained_glass")) {
                    derriere++;
                }
            }
        }
        assertTrue(devant > 120, "les lettres LEQG : " + devant);
        assertEquals(devant, derriere, "lisible des deux côtés");
        // le QG : toit lilas, fenêtres bleu ciel, porte, cheminée qui fume
        assertTrue(n.getOrDefault("minecraft:purpur_stairs", 0) > 100);
        assertTrue(n.getOrDefault("minecraft:light_blue_stained_glass_pane", 0) > 30);
        assertEquals(4, n.getOrDefault("minecraft:dark_oak_door", 0));
        assertEquals(1, n.getOrDefault("minecraft:campfire", 0));
        // le mât de la radio, rayé rouge et blanc, son feu au sommet
        assertTrue(n.getOrDefault("minecraft:red_nether_brick_wall", 0) > 20);
        assertTrue(n.getOrDefault("minecraft:diorite_wall", 0) > 20);
        assertEquals("minecraft:waxed_lightning_rod", m.id(CarteQG.MAT_X, CarteQG.MAT_HAUT, CarteQG.MAT_Z));
        // des lanternes, des cerisiers, une mer de nuages
        assertTrue(n.getOrDefault("minecraft:lantern", 0) > 30);
        assertTrue(n.getOrDefault("minecraft:cherry_leaves", 0) > 200);
        assertTrue(n.getOrDefault("minecraft:white_wool", 0) > 2000);
        assertEquals(4, c.bannieres().size());
    }

    @Test
    void tousLesBlocsExistent() {
        Set<String> inconnus = new HashSet<>();
        for (int j : new int[]{1, 6, 8}) {
            for (String e : carte(j).maquette().palette()) {
                String id = Maquette.id(e).substring("minecraft:".length());
                if (Material.matchMaterial(id) == null) {
                    inconnus.add(id);
                }
            }
        }
        assertEquals(Set.of(), inconnus);
    }

    @Test
    void laCarteSeDessineVite() {
        long t0 = System.nanoTime();
        CarteQG.Carte c = CarteQG.pour(99L, 6);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(ms < 3000, "carte dessinée en " + ms + " ms");
        assertTrue(c.maquette().blocs() > 50_000, c.maquette().blocs() + " blocs");
        // la même graine donne la même carte
        CarteQG.Carte d = CarteQG.pour(99L, 6);
        assertEquals(c.maquette().compte(), d.maquette().compte());
    }

    @Test
    void lesBarrieresEtVitresSontReliees() {
        Maquette m = carte(6).maquette();
        // une vitre de la façade du QG, entre deux vitres : reliée à l'est et à l'ouest
        String e = m.etat(-6, CarteQG.SOL + 6, CarteQG.QG_DEVANT);
        assertNotNull(e);
        assertTrue(e.contains("east=true") && e.contains("west=true"), e);
    }
}
