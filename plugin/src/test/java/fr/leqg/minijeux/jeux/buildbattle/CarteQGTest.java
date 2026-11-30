package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.maquette.Maquette;
import fr.leqg.minijeux.monde.maquette.Police;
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
        assertEquals("minecraft:white_concrete", m.id(-5, CarteQG.SOL + 2, -1), "2e place : béton blanc, pas de fer");
        assertEquals("minecraft:waxed_copper_block", m.id(5, CarteQG.SOL + 1, -1));
        assertEquals(0, m.compte().getOrDefault("minecraft:iron_block", 0), "plus de bloc de fer (on aurait dit un lit)");
        // le rang de chaque marche en points lumineux sur son bord avant : 1, 2 et 3
        int[] points = new int[3];
        for (int i = 0; i < 3; i++) {
            int xa = CarteQG.MARCHES[i][0];
            int y = CarteQG.SOL + CarteQG.MARCHES[i][1];
            for (int x = xa; x <= xa + 4; x++) {
                if ("minecraft:pearlescent_froglight".equals(m.id(x, y, CarteQG.PODIUM_Z2))) {
                    points[i]++;
                }
            }
        }
        assertEquals(List.of(1, 2, 3), List.of(points[0], points[1], points[2]));
        // deux lampadaires encadrent le podium
        for (int x : new int[]{-9, 9}) {
            assertEquals("minecraft:lantern", m.id(x, CarteQG.SOL + 5, CarteQG.PODIUM_Z2));
        }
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
        // le QG : toit lilas, fenêtres bleu ciel, porte, cheminée sans fumée (elle passerait devant les lettres)
        assertTrue(n.getOrDefault("minecraft:purpur_stairs", 0) > 100);
        assertTrue(n.getOrDefault("minecraft:light_blue_stained_glass_pane", 0) > 30);
        assertEquals(4, n.getOrDefault("minecraft:dark_oak_door", 0));
        assertEquals(0, n.getOrDefault("minecraft:campfire", 0), "pas de feu de camp, pas de fumée");
        assertEquals("minecraft:brick_wall", m.id(BatimentQG.CHEMINEE_X, BatimentQG.CHEMINEE_HAUT, BatimentQG.CHEMINEE_Z));
        // le pignon au-dessus de l'entrée : son faîtage lilas, son œil-de-bœuf ; le balcon fleuri
        assertEquals("minecraft:purpur_block", m.id(0, BatimentQG.LUCARNE_FAITE, CarteQG.QG_DEVANT + 1));
        assertEquals("minecraft:light_blue_stained_glass", m.id(0, CarteQG.SOL + 11, CarteQG.QG_DEVANT));
        assertEquals("minecraft:dark_oak_slab", m.id(0, CarteQG.SOL + 5, CarteQG.QG_DEVANT + 1));
        assertEquals("minecraft:dark_oak_fence", m.id(0, CarteQG.SOL + 6, CarteQG.QG_DEVANT + 2));
        // le mât de la radio, rayé rouge et blanc, son feu au sommet
        assertTrue(n.getOrDefault("minecraft:red_nether_brick_wall", 0) > 20);
        assertTrue(n.getOrDefault("minecraft:diorite_wall", 0) > 20);
        assertEquals("minecraft:waxed_lightning_rod", m.id(CarteQG.MAT_X, CarteQG.MAT_HAUT, CarteQG.MAT_Z));
        // des lanternes, des cerisiers, une mer de nuages
        assertTrue(n.getOrDefault("minecraft:lantern", 0) > 30);
        assertTrue(n.getOrDefault("minecraft:cherry_leaves", 0) > 200);
        assertTrue(n.getOrDefault("minecraft:white_wool", 0) > 2000);
        assertEquals(4, c.bannieres().size());
        // le talkie géant, celui des joueurs : écran vert rétroéclairé qui affiche « QG », voyant vert
        int pixels = 0;
        for (String l : RadioQG.ECRAN) {
            pixels += (int) l.chars().filter(ch -> ch == 'X').count();
        }
        assertEquals(pixels, n.getOrDefault("minecraft:lime_stained_glass", 0), "les pixels allumés de « QG »");
        assertEquals(7 * RadioQG.ECRAN.length - pixels, n.getOrDefault("minecraft:green_concrete", 0));
        assertEquals("minecraft:verdant_froglight", m.id(CarteQG.TALKIE_X, RadioQG.TALKIE_HAUT + 1, CarteQG.TALKIE_Z));
        assertEquals(0, n.getOrDefault("minecraft:gray_concrete", 0));
        // la parabole : un bol rond en trois gradins (le bord deux blocs devant le fond), la source au milieu
        int pz = CarteQG.MAT_Z + 4;
        assertEquals("minecraft:smooth_quartz", m.id(CarteQG.MAT_X, RadioQG.PARABOLE_Y, pz));
        assertNull(m.etat(CarteQG.MAT_X, RadioQG.PARABOLE_Y, pz + 1), "le fond est creux");
        assertEquals("minecraft:waxed_lightning_rod", m.id(CarteQG.MAT_X, RadioQG.PARABOLE_Y, pz + 2));
        assertEquals("minecraft:smooth_quartz", m.id(CarteQG.MAT_X + 3, RadioQG.PARABOLE_Y, pz + 2), "le bord");
        assertEquals("minecraft:smooth_quartz", m.id(CarteQG.MAT_X + 2, RadioQG.PARABOLE_Y, pz + 1), "l'anneau");
        assertNull(m.etat(CarteQG.MAT_X + 3, RadioQG.PARABOLE_Y + 3, pz + 2), "le bol est rond");
    }

    /** Le premier bloc visible sur le trajet de l'œil vers un point (l'air et la lumière invisible ne comptent pas). */
    private static String obstacle(Maquette m, double ox, double oy, double oz, double tx, double ty, double tz,
                                   int[] cible) {
        double d = Math.sqrt((tx - ox) * (tx - ox) + (ty - oy) * (ty - oy) + (tz - oz) * (tz - oz));
        int pas = (int) (d / 0.05);
        for (int i = 1; i < pas; i++) {
            double t = (double) i / pas;
            int x = (int) Math.floor(ox + (tx - ox) * t);
            int y = (int) Math.floor(oy + (ty - oy) * t);
            int z = (int) Math.floor(oz + (tz - oz) * t);
            if (x == cible[0] && y == cible[1] && z == cible[2]) {
                return null;
            }
            String e = m.etat(x, y, z);
            if (e != null && !Maquette.id(e).equals("minecraft:light")) {
                return e + " en " + x + "," + y + "," + z;
            }
        }
        return null;
    }

    @Test
    void rienNePasseDevantLesLettres() {
        // depuis la place (le public des résultats, debout) et depuis le point des spectateurs, chaque bloc des
        // lettres se voit en entier : ni cheminée, ni fumée, ni mât, ni talkie, ni passerelle devant
        for (int n : new int[]{1, 6, 8}) {
            CarteQG.Carte c = carte(n);
            Maquette m = c.maquette();
            List<PlanArene.Point> yeux = List.of(c.publicPt(), c.spectateurs());
            int lettres = 0;
            for (int x = -25; x <= 25; x++) {
                for (int y = CarteQG.ENSEIGNE_BAS; y <= CarteQG.ENSEIGNE_HAUT; y++) {
                    String id = m.id(x, y, CarteQG.ENSEIGNE_Z);
                    if (id == null || !id.endsWith("stained_glass")) {
                        continue;
                    }
                    lettres++;
                    for (PlanArene.Point o : yeux) {
                        for (double[] coin : new double[][]{{0.5, 0.5}, {0.15, 0.15}, {0.85, 0.85}, {0.15, 0.85},
                                {0.85, 0.15}}) {
                            String bloc = obstacle(m, o.x(), o.y() + 1.62, o.z(), x + coin[0], y + coin[1],
                                    CarteQG.ENSEIGNE_Z + 1.0, new int[]{x, y, CarteQG.ENSEIGNE_Z});
                            assertNull(bloc, "lettre en " + x + "," + y + " cachée depuis " + o + " par " + bloc);
                        }
                    }
                }
            }
            assertTrue(lettres > 120, lettres + " blocs de lettres");
        }
    }

    @Test
    void leCielDeLEnseigneEstCalme() {
        Maquette m = new Maquette();
        EnseigneQG e = new EnseigneQG(m, new fr.leqg.minijeux.monde.maquette.Pinceau(m),
                new fr.leqg.minijeux.monde.maquette.Bruit(12345L), new ArrayList<>());
        int etoiles = 0;
        for (int u = e.uMin; u <= e.uMax; u++) {
            for (int y = CarteQG.ENSEIGNE_BAS; y <= CarteQG.ENSEIGNE_HAUT; y++) {
                if (e.lettre(u, y)) {
                    continue;
                }
                String s = e.ciel(u, y);
                if (s.equals("white_concrete") || s.equals("sea_lantern")) {
                    etoiles++;
                    assertFalse(e.presDUneLettre(u, y), "une étoile collée à une lettre en " + u + "," + y);
                }
                if (s.endsWith("_wool")) {
                    assertFalse(e.presDUneLettre(u, y), "un nuage collé à une lettre en " + u + "," + y);
                }
            }
        }
        assertTrue(etoiles >= 6 && etoiles <= EnseigneQG.ETOILES_MAX, etoiles + " étoiles");
        // des nuages en bas, et une ombre portée sous les lettres
        int nuages = 0;
        int ombres = 0;
        for (int u = e.uMin; u <= e.uMax; u++) {
            nuages += e.ciel(u, CarteQG.ENSEIGNE_BAS).endsWith("_wool") ? 1 : 0;
            for (int y = CarteQG.ENSEIGNE_BAS; y <= CarteQG.ENSEIGNE_HAUT; y++) {
                ombres += !e.lettre(u, y) && e.ciel(u, y).equals("black_concrete") ? 1 : 0;
            }
        }
        assertTrue(nuages > (e.uMax - e.uMin) / 2, nuages + " colonnes de nuage en bas");
        assertTrue(ombres > 30, ombres + " blocs d'ombre");
        // la queue du Q descend sous la ligne de base et dépasse à droite de sa boucle
        int q0 = Police.largeur("LE") + Police.ESPACE;
        assertTrue(e.lettre(q0 + 6, e.yHautLettres - 8) && e.lettre(q0 + 6, e.yHautLettres - 9), "queue du Q");
        assertFalse(e.lettre(q0 + 6, e.yHautLettres - 3), "la boucle du Q n'a que 6 de large");
        // le panneau repose sur deux pylônes de chêne noir, une passerelle et ses projecteurs devant
        Maquette carte = carte(6).maquette();
        int xg = e.x0 + e.uMin - 1;
        int xd = e.x0 + e.uMax + 1;
        for (int x : new int[]{xg, xd}) {
            assertEquals("minecraft:stripped_dark_oak_log", carte.id(x - 1, CarteQG.SOL + 10, CarteQG.ENSEIGNE_Z - 3));
            assertEquals("minecraft:polished_andesite", carte.id(x, CarteQG.SOL, CarteQG.ENSEIGNE_Z - 2));
            assertNotNull(carte.etat(x, CarteQG.SOL - 1, CarteQG.ENSEIGNE_Z - 2), "le pylône est sur l'île");
        }
        assertEquals(5, e.projecteurs().size());
        for (int x : e.projecteurs()) {
            assertEquals("minecraft:end_rod", carte.id(x, CarteQG.ENSEIGNE_BAS + 1, CarteQG.ENSEIGNE_Z + 2));
        }
        // deux poutres relient le panneau au toit du QG
        for (int x : new int[]{-5, 5}) {
            assertEquals("minecraft:stripped_dark_oak_log", carte.id(x, CarteQG.SOL + 15, CarteQG.QG_FOND - 1));
        }
    }

    @Test
    void peuDeFleursDeSporesEtSeulementSousLeQG() {
        for (int n : new int[]{1, 6, 8}) {
            Maquette m = carte(n).maquette();
            int[] spores = {0};
            m.pourChaque((x, y, z, e) -> {
                if (Maquette.id(e).equals("minecraft:spore_blossom")) {
                    spores[0]++;
                    assertTrue(Math.abs(x) < 25 && Math.abs(z + 5) < 25, "sous l'île du QG : " + x + "," + z);
                    assertNotNull(m.etat(x, y + 1, z), "accrochée sous un bloc");
                }
            });
            assertTrue(spores[0] >= 1 && spores[0] <= CarteQG.SPORES, spores[0] + " fleurs de spores");
        }
    }

    @Test
    void lesIlesDesParcellesSontArrondiesEtLesNuagesEnBoules() {
        CarteQG.Carte c = carte(6);
        Maquette m = c.maquette();
        for (Parcelle p : c.parcelles()) {
            // les coins du côté du QG sont bien arrondis (pas de lobe vers le QG) : vide à 4 blocs en diagonale du
            // coin de la bordure
            double vx = -p.centreX();
            double vz = -p.centreZ();
            int vides = 0;
            for (int[] s : new int[][]{{-1, -1}, {-1, 1}, {1, -1}, {1, 1}}) {
                int x = s[0] < 0 ? p.minX() - 2 - 4 : p.maxX() + 2 + 4;
                int z = s[1] < 0 ? p.minZ() - 2 - 4 : p.maxZ() + 2 + 4;
                boolean versLeQG = s[0] * vx + s[1] * vz > 0;
                if (versLeQG && m.vide(x, p.sol(), z)) {
                    vides++;
                }
            }
            assertTrue(vides >= 1, "coins arrondis du côté du QG " + p);
            // une lèvre : le bord du dessus déborde, des lianes pendent le long des falaises
        }
        Map<String, Integer> n = m.compte();
        assertTrue(n.getOrDefault("minecraft:cave_vines", 0) > 200, n.get("minecraft:cave_vines") + " lianes");
        assertTrue(n.getOrDefault("minecraft:moss_carpet", 0) > 100, n.get("minecraft:moss_carpet") + " tapis de mousse");
        // les nuages : du gris clair dessous, de la neige dessus pour arrondir
        assertTrue(n.getOrDefault("minecraft:light_gray_wool", 0) > 1000);
        assertTrue(n.getOrDefault("minecraft:snow", 0) > 500);
        // plus de pas japonais : entre l'île du QG et chaque île de l'anneau, le vide
        for (int places : new int[]{6, 8}) {
            CarteQG.Carte cc = carte(places == 6 ? 6 : 8);
            for (int i = 0; i < cc.emplacements(); i++) {
                int[] ce = CarteQG.centre(i, cc.emplacements());
                double d = Math.hypot(ce[0], ce[1]);
                double t = (CarteQG.RAYON_QG + 4 + d - CarteQG.TAILLE / 2.0 - 7) / 2;
                int x = (int) Math.round(ce[0] / d * t);
                int z = (int) Math.round(ce[1] / d * t);
                for (int y = CarteQG.SOL - 4; y <= CarteQG.SOL + 1; y++) {
                    assertNull(cc.maquette().etat(x, y, z), "entre le QG et la place " + i + " : " + x + "," + y + "," + z);
                }
            }
        }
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
