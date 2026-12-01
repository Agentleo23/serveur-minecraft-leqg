package fr.leqg.minijeux.jeux.bedwars;

import fr.leqg.minijeux.jeu.PlanArene;
import fr.leqg.minijeux.monde.Toile;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les trois cartes du BedWars (QG, Camping, Festival) : le lit au centre de chaque base, à découvert ; des cartes
 * justes, jouables, faites de vrais blocs ; le choix de la carte et les équipes jusqu'à 16 joueurs.
 */
class CartesBedWarsTest {

    private static final int SOL = CarteQG.SOL;

    /** Chaque carte avec chaque nombre de bases qu'elle peut avoir. */
    private static List<CarteQG> toutes(long graine) {
        List<CarteQG> out = new ArrayList<>();
        for (CarteBedWars c : CarteBedWars.values()) {
            for (int n = 1; n <= c.basesMax(); n++) {
                out.add(c.dessiner(n, graine + n));
            }
        }
        return out;
    }

    private static String quoi(CarteQG c) {
        return c.type().nom() + " à " + c.bases().size() + " bases";
    }

    @Test
    void chaqueEtatEstUnVraiBlocDeMinecraft() {
        for (CarteQG c : toutes(42)) {
            for (String etat : c.toile().etats()) {
                Material m = Material.matchMaterial(Toile.id(etat));
                assertNotNull(m, quoi(c) + " : bloc inconnu : " + etat);
                for (Map.Entry<String, String> e : Toile.proprietes(etat).entrySet()) {
                    assertTrue(e.getKey().matches("[a-z_]+") && e.getValue().matches("[a-z0-9_]+"), etat);
                    assertFalse(e.getValue().startsWith("{"), "direction du repère oubliée : " + etat);
                }
            }
        }
    }

    @Test
    void leLitEstAuCentreDeLaBaseADecouvert() {
        for (CarteQG c : toutes(11)) {
            Toile t = c.toile();
            Terrain terrain = c.terrain();
            for (CarteQG.Base b : c.bases()) {
                String q = quoi(c) + ", base " + b.equipe();
                String tete = t.etat(b.tete().x(), b.tete().y(), b.tete().z());
                String pied = t.etat(b.pied().x(), b.pied().y(), b.pied().z());
                assertNotNull(tete, q);
                assertNotNull(pied, q);
                assertTrue(tete.startsWith(b.equipe().teinte() + "_bed[") && tete.contains("part=head"), tete);
                assertTrue(pied.startsWith(b.equipe().teinte() + "_bed[") && pied.contains("part=foot"), pied);
                int dx = b.tete().x() - b.pied().x();
                int dz = b.tete().z() - b.pied().z();
                assertEquals(1, Math.abs(dx) + Math.abs(dz));
                assertEquals(Toile.proprietes(tete).get("facing"), dx > 0 ? "east" : dx < 0 ? "west" : dz > 0 ? "south" : "north");
                assertEquals(SOL + 1, b.pied().y(), "posé à plat sur la cour");
                // au centre de l'île de la base
                double ecart = Math.hypot(b.pied().x() + 0.5 - b.centreIle().x(), b.pied().z() + 0.5 - b.centreIle().z());
                assertTrue(ecart < 1, q + " : le lit n'est pas au centre (" + ecart + ")");
                // posé sur du solide
                assertNotNull(t.etat(b.pied().x(), SOL, b.pied().z()));
                assertNotNull(t.etat(b.tete().x(), SOL, b.tete().z()));
                for (CarteQG.Bloc lit : List.of(b.tete(), b.pied())) {
                    // aucun bloc dans les 8 voisins, au niveau du lit et au-dessus ; rien au-dessus du lit
                    for (int ox = -1; ox <= 1; ox++) {
                        for (int oz = -1; oz <= 1; oz++) {
                            for (int y = lit.y(); y <= lit.y() + 30; y++) {
                                int x = lit.x() + ox;
                                int z = lit.z() + oz;
                                boolean litLuiMeme = (x == b.tete().x() && z == b.tete().z())
                                        || (x == b.pied().x() && z == b.pied().z());
                                if (litLuiMeme && y == lit.y()) {
                                    continue;
                                }
                                assertNull(t.etat(x, y, z), q + " : " + t.etat(x, y, z) + " autour du lit en " + x + ", "
                                        + y + ", " + z);
                            }
                        }
                    }
                }
                // trois blocs tout autour du lit : rien de posé, rien de protégé (on peut y bâtir trois couches)
                int minX = Math.min(b.tete().x(), b.pied().x()) - Cour.LIBRE;
                int maxX = Math.max(b.tete().x(), b.pied().x()) + Cour.LIBRE;
                int minZ = Math.min(b.tete().z(), b.pied().z()) - Cour.LIBRE;
                int maxZ = Math.max(b.tete().z(), b.pied().z()) + Cour.LIBRE;
                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        assertNotNull(t.etat(x, SOL, z), q + " : un trou dans la cour en " + x + ", " + z);
                        for (int y = SOL + 1; y <= SOL + 4; y++) {
                            boolean lit = y == SOL + 1 && ((x == b.tete().x() && z == b.tete().z())
                                    || (x == b.pied().x() && z == b.pied().z()));
                            if (!lit) {
                                assertNull(t.etat(x, y, z), q + " : " + t.etat(x, y, z) + " près du lit en " + x + ", " + y
                                        + ", " + z);
                                assertEquals(Terrain.Pose.OK, terrain.peutPoser(x, y, z), q + " : on ne peut pas protéger"
                                        + " le lit en " + x + ", " + y + ", " + z);
                            }
                        }
                    }
                }
                // l'apparition, la forge et les étals restent hors de cette zone, sur du solide
                for (CarteQG.Point p : List.of(b.apparition(), b.forge(), b.marchand(), b.intendant())) {
                    int x = (int) Math.floor(p.x());
                    int z = (int) Math.floor(p.z());
                    assertFalse(x >= minX && x <= maxX && z >= minZ && z <= maxZ, q + " : trop près du lit : " + p);
                    assertNotNull(t.etat(x, SOL, z), q + " : rien sous " + p);
                }
                assertNull(t.etat((int) Math.floor(b.apparition().x()), SOL + 1, (int) Math.floor(b.apparition().z())));
                assertNull(t.etat((int) Math.floor(b.apparition().x()), SOL + 2, (int) Math.floor(b.apparition().z())));
                assertNull(t.etat((int) Math.floor(b.forge().x()), SOL + 1, (int) Math.floor(b.forge().z())));
                assertEquals(Terrain.Pose.PROTEGE, terrain.peutPoser((int) Math.floor(b.apparition().x()), SOL + 1,
                        (int) Math.floor(b.apparition().z())), q + " : l'apparition se bouche");
                // on regarde vers le lit depuis l'apparition... non : vers le centre de la carte (le pont)
                double versCentre = Math.hypot(b.apparition().x(), b.apparition().z());
                assertTrue(versCentre < Math.hypot(b.pied().x(), b.pied().z()), q + " : l'apparition est devant le lit");
            }
        }
    }

    @Test
    void generateursPosesEtEnNombre() {
        for (CarteQG c : toutes(3)) {
            Toile t = c.toile();
            int n = c.bases().size();
            long diamants = c.generateurs().stream().filter(g -> g.ressource() == Ressource.DIAMANT).count();
            long emeraudes = c.generateurs().stream().filter(g -> g.ressource() == Ressource.EMERAUDE).count();
            assertEquals(n, diamants, quoi(c) + " : une île aux diamants par base");
            int centre = n >= 4 ? 2 : 1;
            int buvettes = 0;
            if (c.type() == CarteBedWars.GRANDE) {
                buvettes = (n % 2 == 0 && n >= 4) ? n / 2 : n;
            }
            assertEquals(centre + buvettes, emeraudes, quoi(c) + " : émeraudes");
            for (CarteQG.Gen g : c.generateurs()) {
                int x = (int) Math.floor(g.point().x());
                int z = (int) Math.floor(g.point().z());
                int y = (int) Math.floor(g.point().y());
                assertEquals(g.ressource() == Ressource.DIAMANT ? "diamond_block" : "emerald_block", t.etat(x, y - 1, z),
                        quoi(c));
                assertNull(t.etat(x, y, z), quoi(c) + " : générateur bouché");
                assertNull(t.etat(x, y + 1, z), quoi(c) + " : générateur bouché");
                assertEquals(Terrain.Pose.PROTEGE, c.terrain().peutPoser(x, y, z), quoi(c) + " : générateur protégé");
            }
            // juste : chaque base à la même distance du centre et de ses diamants les plus proches
            double d0 = -1;
            double diam0 = -1;
            for (CarteQG.Base b : c.bases()) {
                double d = Math.hypot(b.apparition().x() - 0.5, b.apparition().z() - 0.5);
                double diam = c.generateurs().stream().filter(g -> g.ressource() == Ressource.DIAMANT)
                        .mapToDouble(g -> Math.hypot(g.point().x() - b.centreIle().x(), g.point().z() - b.centreIle().z()))
                        .min().orElseThrow();
                if (d0 < 0) {
                    d0 = d;
                    diam0 = diam;
                }
                assertEquals(d0, d, 2.5, quoi(c) + " : bases à la même distance du centre");
                assertEquals(diam0, diam, 2.5, quoi(c) + " : bases aussi près de leurs diamants");
                assertTrue(diam > 12 && diam < 42, quoi(c) + " : les diamants se gagnent par un pont : " + diam);
            }
        }
    }

    @Test
    void laGrandeCarteAPlusieursDiamantsEtEmeraudesEntreLesBases() {
        CarteQG c = CarteBedWars.GRANDE.dessiner(8, 5);
        assertEquals(8, c.bases().size());
        List<CarteQG.Gen> diamants = c.generateurs().stream().filter(g -> g.ressource() == Ressource.DIAMANT).toList();
        List<CarteQG.Gen> emeraudes = c.generateurs().stream().filter(g -> g.ressource() == Ressource.EMERAUDE).toList();
        assertEquals(8, diamants.size());
        assertEquals(6, emeraudes.size(), "deux sur la scène, quatre aux buvettes");
        // chaque île aux diamants est entre deux bases voisines (à égale distance des deux)
        for (CarteQG.Gen g : diamants) {
            List<Double> d = new ArrayList<>();
            for (CarteQG.Base b : c.bases()) {
                d.add(Math.hypot(g.point().x() - b.centreIle().x(), g.point().z() - b.centreIle().z()));
            }
            d.sort(Double::compare);
            assertEquals(d.get(0), d.get(1), 2.0, "entre deux bases");
        }
        // les buvettes à mi-chemin : chaque base a une buvette aussi près que les autres
        double ref = -1;
        for (CarteQG.Base b : c.bases()) {
            double m = emeraudes.stream().filter(g -> Math.hypot(g.point().x(), g.point().z()) > 20)
                    .mapToDouble(g -> Math.hypot(g.point().x() - b.centreIle().x(), g.point().z() - b.centreIle().z()))
                    .min().orElseThrow();
            if (ref < 0) {
                ref = m;
            }
            assertEquals(ref, m, 2.5, "buvette la plus proche de " + b.equipe());
        }
        PlanArene plan = BedWars.plan(c, 16);
        // 16 joueurs : deux par base, chacun sur la base de son équipe
        Map<String, Integer> parBase = new HashMap<>();
        for (int i = 0; i < 16; i++) {
            PlanArene.Point a = plan.apparition(i);
            parBase.merge(a.x() + "/" + a.z(), 1, Integer::sum);
        }
        assertEquals(8, parBase.size());
        assertTrue(parBase.values().stream().allMatch(v -> v == 2));
        assertEquals(Equipe.BLANCHE, c.bases().get(7).equipe());
        assertTrue(c.terrain().peutPoser(0, SOL + 30, 0) == Terrain.Pose.TROP_HAUT);
    }

    @Test
    void lesIlesNeSeTouchentPasEtTiennentDansLaBordure() {
        for (CarteQG c : toutes(21)) {
            double rayonCentre = switch (c.type()) {
                case QG -> Centre.RAYON;
                case CAMPING -> CarteCamping.RAYON_CENTRE;
                case GRANDE -> CarteFestival.RAYON_CENTRE;
            };
            List<double[]> iles = new ArrayList<>();
            iles.add(new double[]{0.5, 0.5, rayonCentre + 1.3});
            for (CarteQG.Base b : c.bases()) {
                iles.add(new double[]{b.centreIle().x(), b.centreIle().z(), b.rayonIle() + 1.3});
            }
            for (CarteQG.Gen g : c.generateurs()) {
                if (Math.hypot(g.point().x(), g.point().z()) > rayonCentre) {
                    iles.add(new double[]{g.point().x(), g.point().z(), 6.5 + 1.3});
                }
            }
            for (int i = 0; i < iles.size(); i++) {
                for (int j = i + 1; j < iles.size(); j++) {
                    double[] a = iles.get(i);
                    double[] b = iles.get(j);
                    double ecart = Math.hypot(a[0] - b[0], a[1] - b[1]) - a[2] - b[2];
                    assertTrue(ecart >= 3, quoi(c) + " : deux îles à " + ecart + " blocs l'une de l'autre");
                }
            }
            Toile t = c.toile();
            assertTrue(t.minX() > -c.demiCote() + 4 && t.maxX() < c.demiCote() - 4, quoi(c) + " : x dans la bordure");
            assertTrue(t.minZ() > -c.demiCote() + 4 && t.maxZ() < c.demiCote() - 4, quoi(c) + " : z dans la bordure");
            assertTrue(t.minY() > CarteQG.Y_VIDE, quoi(c));
            PlanArene plan = BedWars.plan(c, Math.max(1, c.bases().size()));
            assertTrue(plan.bordure() / 2 - (c.demiCote() - 2) >= 128);
            int r = plan.rayonChunks();
            assertTrue((r + 1) * 16 > Math.max(Math.max(Math.abs(t.minX()), Math.abs(t.maxX())),
                    Math.max(Math.abs(t.minZ()), Math.abs(t.maxZ()))), quoi(c) + " : chunks chargés");
            assertTrue(plan.spectateurs().y() > SOL + 10);
        }
    }

    @Test
    void uneAlleeLibreMeneDuCentreVersChaqueBase() {
        for (CarteBedWars type : List.of(CarteBedWars.CAMPING, CarteBedWars.GRANDE)) {
            for (int n = 1; n <= type.basesMax(); n++) {
                CarteQG c = type.dessiner(n, 40 + n);
                Toile t = c.toile();
                double dedans = type == CarteBedWars.CAMPING ? CarteCamping.KIOSQUE + 1 : CarteFestival.SCENE + 1.5;
                double dehors = (type == CarteBedWars.CAMPING ? CarteCamping.RAYON_CENTRE : CarteFestival.RAYON_CENTRE) - 2.5;
                for (CarteQG.Base b : c.bases()) {
                    int bx = (int) Math.floor(b.centreIle().x());
                    int bz = (int) Math.floor(b.centreIle().z());
                    fr.leqg.minijeux.monde.Repere r = new fr.leqg.minijeux.monde.Repere(t, bx, SOL, bz,
                            fr.leqg.minijeux.monde.Repere.versLePoint(-bx, -bz));
                    double vx = r.x(0, Cour.ALLEE_BOUT) + 0.5;
                    double vz = r.z(0, Cour.ALLEE_BOUT) + 0.5;
                    double norme = Math.hypot(vx, vz);
                    for (double d = dedans; d <= dehors; d += 0.5) {
                        int x = (int) Math.floor(vx / norme * d);
                        int z = (int) Math.floor(vz / norme * d);
                        String q = quoi(c) + ", vers " + b.equipe() + " en " + x + ", " + z;
                        assertNotNull(t.etat(x, SOL, z), q + " : un trou");
                        for (int y = SOL + 1; y <= SOL + 3; y++) {
                            String s = t.etat(x, y, z);
                            assertTrue(s == null || CarteQG.plante(s) || (y == SOL + 1 && s.contains("_slab")),
                                    q + " : un obstacle : " + s);
                        }
                    }
                    // et de la base, l'allée de la cour mène tout droit au bord de son île
                    for (int v = Cour.COUR_AVANT; v <= Cour.ALLEE_BOUT - 2; v++) {
                        assertNotNull(t.etat(r.x(0, v), SOL, r.z(0, v)), quoi(c) + " : allée de la base");
                        assertNull(t.etat(r.x(0, v), SOL + 2, r.z(0, v)), quoi(c) + " : allée de la base");
                    }
                }
            }
        }
    }

    @Test
    void desDecorsPropresAChaqueCarte() {
        CarteQG camping = CarteBedWars.CAMPING.dessiner(4, 9);
        CarteQG festival = CarteBedWars.GRANDE.dessiner(8, 9);
        Map<String, Integer> nc = compter(camping.toile());
        Map<String, Integer> nf = compter(festival.toile());
        assertTrue(nc.getOrDefault("water", 0) > 10, "l'étang du camping");
        assertTrue(nc.getOrDefault("birch_door", 0) == 8, "une porte de caravane par base (deux moitiés)");
        assertTrue(nc.getOrDefault("campfire", 0) >= 5, "les feux de camp");
        assertTrue(nc.getOrDefault("spruce_leaves", 0) > 100, "des sapins");
        assertTrue(nf.getOrDefault("jukebox", 0) >= 16, "des enceintes");
        assertTrue(nf.getOrDefault("sea_lantern", 0) > 100, "« LEQG » en lettres lumineuses");
        assertTrue(nf.getOrDefault("pearlescent_froglight", 0) > 100);
        for (Equipe e : Equipe.values()) {
            assertTrue(nf.getOrDefault(e.teinte() + "_wool", 0) > 30, "le chapiteau " + e);
        }
        // « LEQG » allumé sur un panneau noir (quatre côtés de 27 × 9 blocs)
        assertTrue(nf.getOrDefault("black_concrete", 0) >= 4 * 27 * 9, "le panneau derrière « LEQG »");
        // le kiosque du camping : un plafond plein au-dessus de tout son plancher (pas de jour entre les marches)
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                if (Math.hypot(x + 0.5, z + 0.5) <= CarteCamping.KIOSQUE - 1) {
                    assertNotNull(camping.toile().etat(x, SOL + 6, z), "plafond du kiosque en " + x + ", " + z);
                }
            }
        }
        // une carte différente à chaque graine (les îles), la même pour une même graine
        assertEquals(compter(CarteBedWars.CAMPING.dessiner(3, 77).toile()), compter(CarteBedWars.CAMPING.dessiner(3, 77).toile()));
        assertNotEquals(compter(CarteBedWars.CAMPING.dessiner(3, 77).toile()), compter(CarteBedWars.CAMPING.dessiner(3, 78).toile()));
    }

    private static Map<String, Integer> compter(Toile t) {
        Map<String, Integer> n = new HashMap<>();
        t.parcourir((x, y, z, s) -> n.merge(Toile.id(s), 1, Integer::sum));
        return n;
    }

    @Test
    void laGrandeCarteSeDessineVite() {
        CarteBedWars.GRANDE.dessiner(8, 1); // (le premier dessin charge les classes)
        long t0 = System.nanoTime();
        CarteQG c = CarteBedWars.GRANDE.dessiner(8, 2);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(ms < 4000, "dessin de la grande carte : " + ms + " ms");
        assertTrue(c.toile().nombre() < 400_000, "blocs : " + c.toile().nombre());
        assertTrue(c.toile().chunksOccupes() <= 144, "chunks : " + c.toile().chunksOccupes());
    }

    @Test
    void basesHorsLimitesRefusees() {
        assertThrows(IllegalArgumentException.class, () -> CarteBedWars.CAMPING.dessiner(5, 1));
        assertThrows(IllegalArgumentException.class, () -> CarteBedWars.GRANDE.dessiner(9, 1));
        assertThrows(IllegalArgumentException.class, () -> CarteBedWars.QG.dessiner(0, 1));
    }

    // ── le choix de la carte ──

    @Test
    void choixDeLaCarte() {
        ReglagesBedWars auto = ReglagesBedWars.defaut();
        // seul ou peu : le QG ou le Camping, selon la graine (toujours la même pour une graine)
        int qg = 0;
        int camping = 0;
        for (long g = 0; g < 200; g++) {
            CarteBedWars c = auto.carte(3, null, g);
            assertNotEquals(CarteBedWars.GRANDE, c);
            assertEquals(c, auto.carte(3, null, g));
            if (c == CarteBedWars.QG) {
                qg++;
            } else {
                camping++;
            }
        }
        assertTrue(qg > 60 && camping > 60, "tiré au sort : " + qg + " / " + camping);
        // 5 ou 6 chacun pour soi : le Camping n'a que 4 bases, c'est le QG
        for (long g = 0; g < 50; g++) {
            assertEquals(CarteBedWars.QG, auto.carte(6, null, g));
        }
        // à partir de 7 : la grande carte
        assertEquals(CarteBedWars.GRANDE, auto.carte(7, null, 1));
        assertEquals(CarteBedWars.GRANDE, auto.carte(16, null, 1));
        // un vote ou un admin passe devant
        assertEquals(CarteBedWars.CAMPING, auto.carte(12, CarteBedWars.CAMPING, 1));
        // une carte imposée dans les réglages
        ReglagesBedWars impose = new ReglagesBedWars(true, 2, 16, 1, 0, 30, 20, 5, ReglagesBedWars.Ambiance.JOUR,
                CarteBedWars.GRANDE, 7, true);
        assertEquals(CarteBedWars.GRANDE, impose.carte(2, null, 1));
        assertFalse(impose.voteOuvert());
        // les équipes selon la carte : 16 joueurs, 8 bases de deux ; au Camping, 4 équipes de 4
        assertEquals(8, auto.nombreEquipes(16, CarteBedWars.GRANDE.basesMax()));
        assertEquals(4, auto.nombreEquipes(16, CarteBedWars.CAMPING.basesMax()));
        assertEquals(6, auto.nombreEquipes(12, CarteBedWars.QG.basesMax()));
        assertEquals(7, auto.nombreEquipes(7, CarteBedWars.GRANDE.basesMax()));
        // le nom dans les réglages
        assertEquals(CarteBedWars.QG, CarteBedWars.lire("QG"));
        assertEquals(CarteBedWars.CAMPING, CarteBedWars.lire("le camping"));
        assertEquals(CarteBedWars.GRANDE, CarteBedWars.lire("Le Festival"));
        assertEquals(CarteBedWars.GRANDE, CarteBedWars.lire("grande"));
        assertNull(CarteBedWars.lire("plage"));
    }

    @Test
    void depouillementDuVote() {
        Map<UUID, CarteBedWars> v = new HashMap<>();
        assertNull(CarteBedWars.depouiller(v, 1), "pas de vote");
        v.put(UUID.randomUUID(), CarteBedWars.CAMPING);
        v.put(UUID.randomUUID(), CarteBedWars.CAMPING);
        v.put(UUID.randomUUID(), CarteBedWars.GRANDE);
        assertEquals(CarteBedWars.CAMPING, CarteBedWars.depouiller(v, 1));
        v.put(UUID.randomUUID(), CarteBedWars.GRANDE);
        // égalité : tirée au sort entre les deux premières, toujours la même pour une graine
        boolean vuCamping = false;
        boolean vuGrande = false;
        for (long g = 0; g < 40; g++) {
            CarteBedWars c = CarteBedWars.depouiller(v, g);
            assertNotEquals(CarteBedWars.QG, c);
            assertEquals(c, CarteBedWars.depouiller(v, g));
            vuCamping |= c == CarteBedWars.CAMPING;
            vuGrande |= c == CarteBedWars.GRANDE;
        }
        assertTrue(vuCamping && vuGrande);
        // le vote passe par le jeu : la carte retenue est passée au dessin (rien n'est retenu par graine)
        BedWars jeu = new BedWars(ReglagesBedWars.defaut());
        Map<UUID, String> votes = new HashMap<>();
        votes.put(UUID.randomUUID(), "camping");
        String vote = jeu.preparerCarte(99, votes, null).id();
        assertEquals("camping", vote);
        assertEquals(CarteBedWars.CAMPING, jeu.dessiner(99, 2, vote).type());
        String admin = jeu.preparerCarte(98, Map.of(), "grande").id();
        assertEquals("grande", admin, "l'admin impose");
        assertEquals(CarteBedWars.GRANDE, jeu.dessiner(98, 2, admin).type());
        assertEquals(CarteBedWars.GRANDE, ((CarteQG) jeu.dessin(98, 2, admin)).type(), "par le jeu (dessin en arrière-plan)");
        assertNull(jeu.preparerCarte(97, Map.of(), null));
        assertEquals(CarteBedWars.GRANDE, jeu.dessiner(97, 9, null).type(), "sans vote : la grande à 9 joueurs");
        // deux lancements de l'admin avec la même graine pendant le même dessin : chacun garde sa carte
        String premiere = jeu.preparerCarte(42, Map.of(), "qg").id();
        String seconde = jeu.preparerCarte(42, Map.of(), "camping").id();
        assertEquals(CarteBedWars.QG, jeu.dessiner(42, 2, premiere).type(), "la première garde le QG");
        assertEquals(CarteBedWars.CAMPING, jeu.dessiner(42, 2, seconde).type(), "la seconde a le Camping");
        assertEquals(CarteBedWars.QG, jeu.dessiner(42, 2, premiere).type(), "et toujours le QG ensuite");
        // une carte imposée dans les réglages : le vote ne compte pas
        BedWars fixe = new BedWars(new ReglagesBedWars(true, 2, 16, 1, 0, 30, 20, 5, ReglagesBedWars.Ambiance.JOUR,
                CarteBedWars.QG, 7, true));
        assertNull(fixe.preparerCarte(96, votes, null));
        assertEquals(CarteBedWars.QG, fixe.dessiner(96, 12).type());
        assertEquals(6, fixe.dessiner(96, 12).bases().size(), "12 joueurs sur le QG : 6 équipes de deux");
    }
}
