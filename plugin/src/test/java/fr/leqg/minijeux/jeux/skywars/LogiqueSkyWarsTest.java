package fr.leqg.minijeux.jeux.skywars;

import fr.leqg.minijeux.jeu.PlanArene;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique pure du Sky Wars : le butin des coffres (équitable), le calendrier, les équipes, les cartes, les réglages. */
class LogiqueSkyWarsTest {

    // ════════════════════════════════════════════════════════════
    //  Le butin
    // ════════════════════════════════════════════════════════════

    private static int blocs(List<Butin.Objet> objets) {
        int n = 0;
        for (Butin.Objet o : objets) {
            if (o.categorie() == Butin.Categorie.BLOCS) {
                n += o.nombre();
            }
        }
        return n;
    }

    @Test
    void leNoyauDonneDeQuoiPartirATousLesCoups() {
        for (long g = 0; g < 3000; g++) {
            List<Butin.Objet> n = Butin.noyau(new SplittableRandom(g));
            assertTrue(blocs(n) >= 40, "graine " + g + " : " + blocs(n) + " blocs");
            assertEquals(1, n.stream().filter(o -> o.categorie() == Butin.Categorie.ARME).count(), "arme " + g);
            List<String> pieces = n.stream().filter(o -> o.categorie() == Butin.Categorie.ARMURE)
                    .map(Butin.Objet::emplacement).toList();
            assertEquals(2, pieces.size(), "armure " + g);
            assertEquals(2, new HashSet<>(pieces).size(), "deux pièces différentes " + g + " " + pieces);
            assertTrue(n.stream().anyMatch(o -> o.categorie() == Butin.Categorie.NOURRITURE), "nourriture " + g);
        }
    }

    @Test
    void chaqueIleDeDepartRecoitLeMemeNoyau() {
        for (long g = 0; g < 300; g++) {
            SplittableRandom r = new SplittableRandom(g);
            List<Butin.Objet> noyau = Butin.noyau(r);
            for (int joueurs = 1; joueurs <= 2; joueurs++) {
                for (int coffres = 1; coffres <= 4; coffres++) {
                    List<List<Butin.Objet>> c = Butin.ile(r, noyau, coffres, joueurs);
                    assertEquals(coffres, c.size());
                    Map<String, Integer> vu = new HashMap<>();
                    for (List<Butin.Objet> k : c) {
                        assertTrue(k.size() <= Butin.CASES, "trop d'objets : " + k.size());
                        for (Butin.Objet o : k) {
                            vu.merge(o.id(), o.nombre(), Integer::sum);
                        }
                    }
                    Map<String, Integer> attendu = new HashMap<>();
                    for (Butin.Objet o : noyau) {
                        attendu.merge(o.id(), o.nombre() * joueurs, Integer::sum);
                    }
                    attendu.forEach((id, n) -> assertTrue(vu.getOrDefault(id, 0) >= n, "noyau incomplet : " + id));
                }
            }
        }
    }

    /** Les règles d'un coffre lisible, pour tous les coffres (îles seul et par deux sur 3 coffres, milieu, centre). */
    @Test
    void lesCoffresSontLisibles() {
        for (long g = 0; g < 2000; g++) {
            SplittableRandom r = new SplittableRandom(g);
            List<Butin.Objet> noyau = Butin.noyau(r);
            List<List<List<Butin.Objet>>> iles = List.of(Butin.ile(r, noyau, 3, 1), Butin.ile(r, noyau, 3, 2),
                    Butin.remplissage(Butin.Sorte.ILE, r, 3));
            for (List<List<Butin.Objet>> ile : iles) {
                int lancers = 0;
                boolean arc = false;
                int fleches = 0;
                for (List<Butin.Objet> c : ile) {
                    lisible(c, "île " + g);
                    for (Butin.Objet o : c) {
                        if (o.categorie() == Butin.Categorie.LANCER) {
                            lancers += o.nombre();
                        }
                        arc |= o.id().equals("bow");
                        fleches += o.id().equals("arrow") ? o.nombre() : 0;
                        assertFalse(o.id().startsWith("golden_") && o.categorie() == Butin.Categorie.ARMURE,
                                "pas d'armure en or : " + o);
                    }
                    // seul : le noyau (7 objets en 3 coffres) et 3 bonus ; par deux : 2 bonus seulement
                    assertTrue(c.size() <= 9, "coffre trop rempli (" + c.size() + ") : " + c);
                }
                assertTrue(lancers <= Butin.LANCERS_MAX, "trop d'objets à lancer sur une île : " + lancers);
                assertTrue(fleches == 0 || arc, "des flèches sans arc sur une île : " + ile);
            }
            for (List<Butin.Objet> c : Butin.milieu(r, 2)) {
                lisible(c, "milieu " + g);
            }
            for (List<Butin.Objet> c : Butin.centre(r, 5)) {
                lisible(c, "centre " + g);
                assertTrue(c.size() >= 4 && c.size() <= 5, "centre : " + c.size() + " piles " + c);
                int pommes = c.stream().filter(o -> o.id().equals("golden_apple")).mapToInt(Butin.Objet::nombre).sum();
                assertTrue(pommes <= 2, "trop de pommes d'or au centre : " + pommes);
            }
        }
    }

    private static void lisible(List<Butin.Objet> c, String ou) {
        Set<String> emplacements = new HashSet<>();
        Set<String> uniques = new HashSet<>();
        Set<String> piles = new HashSet<>();
        int armes = 0;
        for (Butin.Objet o : c) {
            if (o.categorie() == Butin.Categorie.ARME) {
                armes++;
            }
            if (o.categorie() == Butin.Categorie.ARMURE) {
                assertTrue(emplacements.add(o.emplacement()), ou + " : deux fois " + o.emplacement() + " " + c);
            }
            if (Butin.pile(o.id()) == 1) {
                assertTrue(uniques.add(o.id() + "/" + o.potion()), ou + " : deux fois " + o.id() + " " + c);
            } else if (o.nombre() < Butin.pile(o.id())) {
                // une pile pas pleine : la seule de son espèce dans le coffre
                assertTrue(piles.add(o.id() + o.enchantements()), ou + " : piles pas regroupées " + c);
            }
        }
        assertTrue(armes <= 1, ou + " : deux armes " + c);
    }

    @Test
    void lesCoffresDuMilieuEtDuCentreSontMeilleurs() {
        for (long g = 0; g < 1000; g++) {
            SplittableRandom r = new SplittableRandom(g);
            for (List<Butin.Objet> c : Butin.milieu(r, 2)) {
                assertTrue(c.size() >= 4 && c.size() <= Butin.CASES);
                assertTrue(c.stream().anyMatch(o -> switch (o.categorie()) {
                    case ARME, ARMURE, ARC, SOIN, MOBILITE -> true;
                    default -> false;
                }), "milieu sans rien de bon : " + c);
            }
            for (List<Butin.Objet> c : Butin.centre(r, 5)) {
                assertTrue(c.size() >= 4 && c.size() <= Butin.CASES);
                assertTrue(c.stream().anyMatch(o -> o.id().startsWith("diamond_")), "centre sans diamant : " + c);
            }
        }
        // et en moyenne : plus de diamant au centre qu'au milieu, rien en diamant sur les îles
        Map<String, Double> ile = Butin.chances(Butin.Sorte.ILE, 20000, 1);
        Map<String, Double> milieu = Butin.chances(Butin.Sorte.MILIEU, 20000, 1);
        Map<String, Double> centre = Butin.chances(Butin.Sorte.CENTRE, 20000, 1);
        assertEquals(0.0, diamant(ile), 1e-9);
        assertTrue(diamant(centre) > 2 * diamant(milieu), diamant(centre) + " / " + diamant(milieu));
        assertTrue(centre.getOrDefault("golden_apple", 0.0) > ile.getOrDefault("golden_apple", 0.0));
        // sur une île de départ, une flèche vient toujours avec son arc
        assertEquals(ile.getOrDefault("bow", 0.0), ile.getOrDefault("arrow", 0.0), 1e-9);
    }

    private static double diamant(Map<String, Double> m) {
        return m.entrySet().stream().filter(e -> e.getKey().startsWith("diamond_")).mapToDouble(Map.Entry::getValue).sum();
    }

    @Test
    void toutLeButinExisteDansMinecraft() {
        Set<String> enchantements = Set.of("sharpness", "protection", "power", "punch", "efficiency", "knockback",
                "feather_falling", "unbreaking", "fire_aspect", "flame", "sweeping_edge");
        Set<String> potions = Set.of("swiftness", "healing", "strength", "regeneration");
        for (Butin.Sorte s : Butin.Sorte.values()) {
            SplittableRandom r = new SplittableRandom(5);
            for (int i = 0; i < 20000; i++) {
                for (Butin.Objet o : Butin.tirer(Butin.table(s), r)) {
                Material m = Material.matchMaterial(o.id());
                assertNotNull(m, o.id());
                assertTrue(o.nombre() <= pile(o), o + " : au plus " + pile(o));
                for (String e : o.enchantements()) {
                    String[] p = e.split(":");
                    assertEquals(2, p.length, e);
                    assertTrue(enchantements.contains(p[0]), e);
                    int niveau = Integer.parseInt(p[1]);
                    assertTrue(niveau >= 1 && niveau <= 3, e);
                }
                if (o.potion() != null) {
                    assertTrue(potions.contains(o.potion()), o.potion());
                    assertTrue(o.id().endsWith("potion"), o.id());
                }
                if (o.categorie() == Butin.Categorie.ARMURE) {
                    assertNotNull(o.emplacement(), o.id());
                }
                assertEquals(pile(o), Butin.pile(o.id()), o.id());
                }
            }
        }
        for (long g = 0; g < 200; g++) {
            for (Butin.Objet o : Butin.noyau(new SplittableRandom(g))) {
                assertNotNull(Material.matchMaterial(o.id()), o.id());
            }
        }
    }

    /** La taille d'une pile dans Minecraft (sans le registre du serveur). */
    private static int pile(Butin.Objet o) {
        String id = o.id();
        if (id.endsWith("_sword") || id.endsWith("_axe") || id.endsWith("_pickaxe") || id.endsWith("_shovel")
                || id.equals("bow") || id.equals("fishing_rod") || id.endsWith("potion") || id.endsWith("_bucket")
                || o.categorie() == Butin.Categorie.ARMURE) {
            return 1;
        }
        if (id.equals("ender_pearl") || id.equals("snowball") || id.equals("egg")) {
            return 16;
        }
        return 64;
    }

    @Test
    void leRemplissageDesIlesDonneDesBlocsPasUnNouveauNoyau() {
        for (long g = 0; g < 300; g++) {
            SplittableRandom r = new SplittableRandom(g);
            for (List<Butin.Objet> c : Butin.remplissage(Butin.Sorte.ILE, r, 3)) {
                assertTrue(blocs(c) >= 16, "blocs " + c);
                assertTrue(c.stream().noneMatch(o -> o.categorie() == Butin.Categorie.ARME
                        && o.id().startsWith("diamond_")));
            }
            assertTrue(Butin.remplissage(Butin.Sorte.CENTRE, r, 4).stream()
                    .allMatch(c -> c.stream().anyMatch(o -> o.id().startsWith("diamond_"))));
        }
    }

    @Test
    void rangerNeMetJamaisDeuxObjetsSurLaMemeCase() {
        SplittableRandom r = new SplittableRandom(3);
        List<Butin.Objet> objets = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            objets.add(Butin.Objet.de("stone", 1 + i, Butin.Categorie.BLOCS));
        }
        Map<Integer, Butin.Objet> cases = Butin.ranger(objets, r);
        assertEquals(Butin.CASES, cases.size());
        for (int k : cases.keySet()) {
            assertTrue(k >= 0 && k < Butin.CASES);
        }
        assertEquals(3, Butin.ranger(objets.subList(0, 3), r).size());
        // même graine, même rangement
        assertEquals(Butin.ranger(objets, new SplittableRandom(9)), Butin.ranger(objets, new SplittableRandom(9)));
    }

    // ════════════════════════════════════════════════════════════
    //  Le calendrier
    // ════════════════════════════════════════════════════════════

    @Test
    void leCalendrierParDefaut() {
        Calendrier c = ReglagesSkyWars.defaut().calendrier();
        assertEquals(600_000, c.dureeMs());
        assertEquals(3, c.etapes().size());
        assertEquals(Calendrier.Sorte.REMPLISSAGE, c.prochaine(0).sorte());
        assertEquals(210_000, c.prochaine(0).aMs());
        assertEquals(Calendrier.Sorte.BORDURE, c.prochaine(210_000).sorte());
        assertEquals(Calendrier.Sorte.FIN, c.prochaine(400_000).sorte());
        assertNull(c.prochaine(600_000));
        assertNull(c.precedente(1000));
        assertEquals(Calendrier.Sorte.REMPLISSAGE, c.precedente(211_000).sorte());
        assertEquals(510_000, c.bordureFinMs());
        assertFalse(c.bordureEnMouvement(359_000));
        assertTrue(c.bordureEnMouvement(400_000));
        assertFalse(c.bordureEnMouvement(510_000));
        assertEquals(200, c.tailleBordure(0, 200, 32), 1e-9);
        assertEquals(200, c.tailleBordure(360_000, 200, 32), 1e-9);
        assertEquals(116, c.tailleBordure(435_000, 200, 32), 1e-9);
        assertEquals(32, c.tailleBordure(550_000, 200, 32), 1e-9);
        assertEquals("1:05", Calendrier.minutes(65_000));
        assertEquals("0:01", Calendrier.minutes(1));
        assertEquals("10:00", Calendrier.minutes(600_000));
    }

    @Test
    void leCalendrierSeDebrouilleAvecDesReglagesBizarres() {
        // rien : seulement la fin
        Calendrier rien = new Calendrier(0, 0, 0, 300_000);
        assertEquals(1, rien.etapes().size());
        assertEquals(Calendrier.Sorte.FIN, rien.etapes().getFirst().sorte());
        assertFalse(rien.bordureEnMouvement(100_000));
        assertEquals(50, rien.tailleBordure(299_000, 50, 10), 1e-9);
        // des événements après la fin : ignorés
        Calendrier tard = new Calendrier(700_000, 800_000, 100_000, 300_000);
        assertEquals(1, tard.etapes().size());
        // une bordure trop longue : elle a fini avant la fin
        Calendrier longue = new Calendrier(60_000, 120_000, 900_000, 300_000);
        assertTrue(longue.bordureFinMs() <= 300_000);
        assertTrue(longue.bordureFinMs() > 120_000);
        // durée trop courte : au moins une minute
        assertEquals(60_000, new Calendrier(0, 0, 0, 5).dureeMs());
        // les étapes sont dans l'ordre, même si la bordure vient avant le remplissage
        Calendrier inverse = new Calendrier(300_000, 120_000, 60_000, 600_000);
        assertEquals(Calendrier.Sorte.BORDURE, inverse.etapes().getFirst().sorte());
    }

    // ════════════════════════════════════════════════════════════
    //  Les équipes
    // ════════════════════════════════════════════════════════════

    @Test
    void lesGroupesSontRepartisAutourDuCercle() {
        assertEquals(4, Groupes.nombre(4, 1));
        assertEquals(2, Groupes.nombre(4, 2));
        assertEquals(3, Groupes.nombre(5, 2));
        assertEquals(1, Groupes.nombre(0, 2));
        assertEquals(0, Groupes.groupe(1, 2));
        assertEquals(1, Groupes.groupe(2, 2));
        assertEquals(3, Groupes.groupe(3, 1));
        // deux groupes sur 8 îles : face à face
        assertEquals(0, Groupes.ile(0, 2, 8));
        assertEquals(4, Groupes.ile(1, 2, 8));
        // 4 sur 12 : une île sur trois
        assertEquals(List.of(0, 3, 6, 9), List.of(Groupes.ile(0, 4, 12), Groupes.ile(1, 4, 12), Groupes.ile(2, 4, 12),
                Groupes.ile(3, 4, 12)));
        // autant de groupes que d'îles (ou plus) : toutes différentes
        for (int iles : new int[]{8, 12}) {
            for (int g = 1; g <= iles; g++) {
                Set<Integer> vues = new HashSet<>();
                for (int k = 0; k < g; k++) {
                    int i = Groupes.ile(k, g, iles);
                    assertTrue(i >= 0 && i < iles);
                    assertTrue(vues.add(i), g + " groupes sur " + iles + " îles : île " + i + " en double");
                }
            }
        }
    }

    @Test
    void lesGroupesEnVieEtLeursMembres() {
        Map<String, Integer> g = new HashMap<>();
        g.put("a", 0);
        g.put("b", 0);
        g.put("c", 1);
        g.put("d", 1);
        assertEquals(Set.of(0, 1), Groupes.enVie(g, List.of("a", "c", "d")));
        assertEquals(Set.of(1), Groupes.enVie(g, List.of("d", "x")));
        assertEquals(List.of(), List.copyOf(Groupes.enVie(g, List.of())));
        assertEquals(Set.of("a", "b"), new HashSet<>(Groupes.membres(g, 0)));
        assertEquals(12, Groupes.Couleur.values().length);
        assertEquals("<aqua>Bleue</aqua>", Groupes.Couleur.de(0).enCouleur());
        assertEquals(Groupes.Couleur.BLEUE, Groupes.Couleur.de(12));
        for (Groupes.Couleur c : Groupes.Couleur.values()) {
            assertNotNull(Material.matchMaterial(c.verre() + "_stained_glass"), c.verre());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Les cartes et les réglages
    // ════════════════════════════════════════════════════════════

    @Test
    void lireUneCarte() {
        assertEquals(CarteSkyWars.ARCHIPEL, CarteSkyWars.lire("archipel"));
        assertEquals(CarteSkyWars.ARCHIPEL, CarteSkyWars.lire("L'Archipel du QG"));
        assertEquals(CarteSkyWars.VOLCANS, CarteSkyWars.lire("Les Îles volcaniques"));
        assertEquals(CarteSkyWars.VOLCANS, CarteSkyWars.lire(" volcans "));
        assertEquals(CarteSkyWars.GLACES, CarteSkyWars.lire("glace"));
        assertEquals(CarteSkyWars.GLACES, CarteSkyWars.lire("Le Royaume des glaces"));
        assertNull(CarteSkyWars.lire("auto"));
        assertNull(CarteSkyWars.lire(null));
        assertNull(CarteSkyWars.lire("lune"));
        for (CarteSkyWars c : CarteSkyWars.values()) {
            assertEquals(c, CarteSkyWars.lire(c.id()));
            assertEquals(c, CarteSkyWars.lire(c.nom()));
        }
    }

    @Test
    void choisirUneCarteAvecAssezDIles() {
        assertEquals(CarteSkyWars.ARCHIPEL, CarteSkyWars.plusGrande());
        assertEquals(CarteSkyWars.VOLCANS, CarteSkyWars.choisir(CarteSkyWars.VOLCANS, null, 8, 1));
        assertEquals(CarteSkyWars.ARCHIPEL, CarteSkyWars.choisir(CarteSkyWars.VOLCANS, null, 9, 1));
        assertEquals(CarteSkyWars.GLACES, CarteSkyWars.choisir(CarteSkyWars.VOLCANS, CarteSkyWars.GLACES, 4, 1));
        assertEquals(CarteSkyWars.ARCHIPEL, CarteSkyWars.choisir(null, CarteSkyWars.GLACES, 10, 1));
        Set<CarteSkyWars> vues = new HashSet<>();
        for (long g = 0; g < 200; g++) {
            vues.add(CarteSkyWars.choisir(null, null, 4, g));
            assertEquals(CarteSkyWars.ARCHIPEL, CarteSkyWars.choisir(null, null, 11, g));
            assertEquals(CarteSkyWars.choisir(null, null, 4, g), CarteSkyWars.choisir(null, null, 4, g));
        }
        assertEquals(Set.of(CarteSkyWars.values()), vues);
    }

    @Test
    void leVoteDeLaCarte() {
        assertNull(CarteSkyWars.depouiller(Map.of(), 1));
        Map<String, CarteSkyWars> v = new HashMap<>();
        v.put("a", CarteSkyWars.GLACES);
        v.put("b", CarteSkyWars.GLACES);
        v.put("c", CarteSkyWars.VOLCANS);
        assertEquals(CarteSkyWars.GLACES, CarteSkyWars.depouiller(v, 1));
        v.put("d", CarteSkyWars.VOLCANS);
        Set<CarteSkyWars> gagnantes = new HashSet<>();
        for (long g = 0; g < 100; g++) {
            gagnantes.add(CarteSkyWars.depouiller(v, g));
        }
        assertEquals(Set.of(CarteSkyWars.GLACES, CarteSkyWars.VOLCANS), gagnantes);
    }

    @Test
    void lesReglages() {
        ReglagesSkyWars d = ReglagesSkyWars.defaut();
        assertTrue(d.visible());
        assertFalse(d.parDeux());
        assertEquals(12, d.joueursMaxEffectif());
        assertTrue(d.voteOuvert());
        ReglagesSkyWars deux = new ReglagesSkyWars(true, 2, 30, 5, 10, 210, 360, 150, CarteSkyWars.VOLCANS, true);
        assertEquals(2, deux.joueursParEquipe());
        assertEquals(24, deux.joueursMaxEffectif());
        assertFalse(deux.voteOuvert());
        assertEquals(1, new ReglagesSkyWars(true, 1, 8, 0, 10, 0, 0, 0, null, false).joueursParEquipe());
    }

    @Test
    void lesApparitionsDesJoueursSeuls() {
        PlanSkyWars p = CarteSkyWars.VOLCANS.dessiner(3);
        List<PlanArene.Point> a = p.apparitions(8, 1);
        assertEquals(8, a.size());
        assertEquals(8, new HashSet<>(a).size(), "chacun sa cage");
        for (int i = 0; i < 8; i++) {
            assertEquals(p.iles().get(i).cages().getFirst(), a.get(i));
        }
        // deux joueurs : face à face
        List<PlanArene.Point> deux = p.apparitions(2, 1);
        assertEquals(p.iles().get(0).cages().getFirst(), deux.get(0));
        assertEquals(p.iles().get(4).cages().getFirst(), deux.get(1));
    }

    @Test
    void lesApparitionsParDeux() {
        PlanSkyWars p = CarteSkyWars.ARCHIPEL.dessiner(3);
        List<PlanArene.Point> a = p.apparitions(24, 2);
        assertEquals(24, new HashSet<>(a).size(), "chacun sa cage");
        for (int i = 0; i < 24; i += 2) {
            PlanSkyWars.IleDepart ile = p.iles().get(i / 2);
            assertEquals(ile.cages().get(0), a.get(i));
            assertEquals(ile.cages().get(1), a.get(i + 1));
        }
        // 5 joueurs par deux : 3 équipes, la dernière seule sur son île
        List<PlanArene.Point> cinq = p.apparitions(5, 2);
        assertEquals(cinq.get(4), p.iles().get(8).cages().getFirst());
    }

    @Test
    void leBilanSeLitBien() {
        assertEquals("<gray>Tu n'as éliminé personne et tu n'as ouvert aucun coffre.", PartieSkyWars.bilan(0, 0));
        assertEquals("<gray>Tu n'as éliminé personne, mais tu as ouvert <white>1 coffre</white>.", PartieSkyWars.bilan(0, 1));
        assertEquals("<gray>Tu as éliminé <white>1 joueur</white>, sans ouvrir aucun coffre.", PartieSkyWars.bilan(1, 0));
        assertEquals("<gray>Tu as éliminé <white>2 joueurs</white> et ouvert <white>3 coffres</white>.",
                PartieSkyWars.bilan(2, 3));
    }

    @Test
    void lesPlantesSeFauchent() {
        for (String id : new String[]{"short_grass", "minecraft:tall_grass", "fern", "oxeye_daisy", "cornflower",
                "dead_bush", "red_mushroom", "crimson_roots", "snow", "minecraft:snow[layers=1]", "lilac"}) {
            assertTrue(Socle.plante(id), id);
            assertNotNull(Material.matchMaterial(id.replaceAll("\\[.*", "")), id);
        }
        for (String id : new String[]{"grass_block", "snow_block", "stone", "oak_leaves", "cherry_leaves", "chest",
                "flowering_azalea", "vine"}) {
            assertFalse(Socle.plante(id), id);
        }
    }

    // ════════════════════════════════════════════════════════════
    //  Contre-vérification sceptique
    // ════════════════════════════════════════════════════════════

    /** Les deux derniers tombent ensemble (deux /kill au même moment) : ils gagnent ensemble, plus « Personne ». */
    @Test
    void lesDerniersTombesEnsembleGagnentEnsemble() {
        Map<String, Integer> groupe = Map.of("a", 0, "b", 1, "c", 2);
        // c éliminé d'abord (rang 1), a et b ensemble ensuite (rang 2)
        assertEquals(Set.of(0, 1), Groupes.derniersTombes(groupe, Map.of("a", 2, "b", 2, "c", 1), Set.of()));
        // un seul dernier
        assertEquals(Set.of(1), Groupes.derniersTombes(groupe, Map.of("a", 1, "b", 2, "c", 1), Set.of()));
        // le dernier debout est parti (abandon, rang le plus haut) : personne
        assertEquals(Set.of(), Groupes.derniersTombes(groupe, Map.of("a", 1, "b", 3, "c", 2), Set.of("b")));
        // personne d'éliminé
        assertEquals(Set.of(), Groupes.derniersTombes(groupe, Map.of("a", 0, "b", 0, "c", 0), Set.of()));
        // par deux : les deux équipes des derniers tombés, une seule fois chacune
        Map<String, Integer> duo = Map.of("a1", 0, "a2", 0, "b1", 1, "b2", 1);
        assertEquals(Set.of(0, 1), Groupes.derniersTombes(duo, Map.of("a1", 1, "a2", 3, "b1", 2, "b2", 3), Set.of()));
    }

    /** Un entraînement n'a pas de bordure (seul, tomber dehors ramenait sur son île… dehors, en boucle). */
    @Test
    void lEntrainementNaPasDeBordure() {
        Calendrier c = ReglagesSkyWars.defaut().calendrier();
        assertTrue(c.bordureMs() > 0);
        Calendrier s = c.sansBordure();
        assertEquals(0, s.bordureMs());
        assertEquals(c.remplissageMs(), s.remplissageMs());
        assertEquals(c.dureeMs(), s.dureeMs());
        assertFalse(s.bordureEnMouvement(c.bordureMs() + 1000));
        for (Calendrier.Etape e : s.etapes()) {
            assertTrue(e.sorte() != Calendrier.Sorte.BORDURE, e.toString());
        }
    }

    /** La phrase de la mort vient du coup mortel (une chute, la lave), même si Minecraft ne l'a pas retenu. */
    @Test
    void laPhraseDeLaMortSuitLaCause() {
        var dc = org.bukkit.event.entity.EntityDamageEvent.DamageCause.class;
        assertEquals("s'est écrasé", PartieSkyWars.pourquoi(false, false, false, Enum.valueOf(dc, "FALL")));
        assertEquals("a fini dans la lave", PartieSkyWars.pourquoi(false, false, false, Enum.valueOf(dc, "LAVA")));
        assertEquals("a brûlé", PartieSkyWars.pourquoi(false, false, false, Enum.valueOf(dc, "FIRE_TICK")));
        assertEquals("est mort", PartieSkyWars.pourquoi(false, false, false, null));
        assertEquals("est mort", PartieSkyWars.pourquoi(false, false, false, Enum.valueOf(dc, "KILL")));
        assertEquals("a été abattu", PartieSkyWars.pourquoi(false, false, true, Enum.valueOf(dc, "PROJECTILE")));
        assertEquals("a été tué", PartieSkyWars.pourquoi(false, false, true, Enum.valueOf(dc, "ENTITY_ATTACK")));
        assertEquals("a été poussé dans le vide", PartieSkyWars.pourquoi(false, true, true, null));
        assertEquals("est tombé dans le vide", PartieSkyWars.pourquoi(false, true, false, Enum.valueOf(dc, "FALL")));
        assertEquals("a été rattrapé par la bordure", PartieSkyWars.pourquoi(true, false, true, null));
    }
}
