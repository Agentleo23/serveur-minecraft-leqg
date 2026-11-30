package fr.leqg.minijeux.jeux.buildbattle;

import fr.leqg.minijeux.jeu.RegistreJeux;
import fr.leqg.minijeux.jeu.Regles;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Build Battle : parcelles, votes (points, égalités, absents), thèmes, objets et créatures interdits, règles. */
class BuildBattleTest {

    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final Map<UUID, String> NOMS = Map.of(A, "Alice", B, "Bob", C, "Chloé");

    // ── parcelles ──

    @Test
    void bornesDUneParcelle() {
        Parcelle p = new Parcelle(0, 10, 20, 23, 100, 130, "west");
        assertEquals(32, p.maxX());
        assertEquals(42, p.maxZ());
        assertTrue(p.contient(10, 100, 20), "coin et sol compris");
        assertTrue(p.contient(32, 130, 42), "coin opposé et plafond compris");
        assertFalse(p.contient(9, 100, 20), "la bordure n'en fait pas partie");
        assertFalse(p.contient(33, 110, 30));
        assertFalse(p.contient(20, 99, 30), "sous le sol : l'île");
        assertFalse(p.contient(20, 131, 30), "au-dessus du plafond");
        assertTrue(p.dansLeSol(15, 100, 25));
        assertFalse(p.dansLeSol(15, 101, 25));
        assertEquals(21.5, p.centreX());
        assertEquals(31.5, p.centreZ());
    }

    @Test
    void zoneDuBatisseurEtRetourDouxAuBord() {
        Parcelle p = new Parcelle(0, 0, 0, 23, 100, 130, "north");
        int m = Parcelle.MARGE;
        assertTrue(p.dansLaZone(-m + 0.1, 101, 5, m), "sur la bordure");
        assertFalse(p.dansLaZone(-m - 0.1, 101, 5, m), "trop loin");
        assertFalse(p.dansLaZone(5, 99.9, 5, m), "sous le sol");
        assertTrue(p.dansLaZone(5, 133, 5, m));
        assertFalse(p.dansLaZone(5, 134, 5, m), "trop haut");
        double[] r = p.ramener(-10, 140, 40, m);
        assertTrue(p.dansLaZone(r[0], r[1], r[2], m), java.util.Arrays.toString(r));
        assertEquals(-m + 0.3, r[0], 1e-9);
        assertEquals(23 + m - 0.3, r[2], 1e-9);
        double[] same = p.ramener(5, 101, 5, m);
        assertEquals(5, same[0]);
        assertEquals(101, same[1]);
        assertEquals(5, same[2]);
    }

    @Test
    void devantEtLacet() {
        assertEquals("west", CarteQG.devant(58, 0));
        assertEquals("east", CarteQG.devant(-58, 0));
        assertEquals("north", CarteQG.devant(29, 50));
        assertEquals("south", CarteQG.devant(-29, -50));
        assertEquals(0f, Parcelle.lacet("south"));
        assertEquals(180f, Parcelle.lacet("north"));
        assertEquals(90f, Parcelle.lacet("west"));
        assertEquals(-90f, Parcelle.lacet("east"));
    }

    // ── votes ──

    @Test
    void lesPointsSAdditionnentEtLaMeilleureGagne() {
        Votes v = new Votes();
        v.voter(0, B, Votes.Note.LEGENDAIRE); // Alice (parcelle 0) : 6 + 5
        v.voter(0, C, Votes.Note.SUPERBE);
        v.voter(1, A, Votes.Note.BOF);        // Bob (parcelle 1) : 1 + 2
        v.voter(1, C, Votes.Note.PAS_MAL);
        v.voter(2, A, Votes.Note.TRES_BIEN);  // Chloé (parcelle 2) : 4 + 4
        v.voter(2, B, Votes.Note.TRES_BIEN);
        List<Votes.Ligne> l = v.classement(batisseurs(), NOMS, List.of(A, B, C), false);
        assertEquals(List.of("Alice", "Chloé", "Bob"), l.stream().map(Votes.Ligne::nom).toList());
        assertEquals(List.of(11, 8, 3), l.stream().map(Votes.Ligne::points).toList());
        assertEquals(List.of(1, 2, 3), l.stream().map(Votes.Ligne::place).toList());
        assertEquals(List.of("Alice"), Votes.premiers(l));
        assertEquals(1, l.getFirst().notes().get(Votes.Note.LEGENDAIRE));
    }

    @Test
    void onPeutChangerDAvisEtOnNeNoteJamaisSaPropreConstruction() {
        Votes v = new Votes();
        v.voter(0, B, Votes.Note.BOF);
        v.voter(0, B, Votes.Note.LEGENDAIRE); // changement d'avis
        v.voter(0, A, Votes.Note.LEGENDAIRE); // Alice note sa propre parcelle : ne compte pas (à plusieurs)
        Map<Integer, UUID> bat = Map.of(0, A, 1, B);
        List<Votes.Ligne> l = v.classement(bat, NOMS, List.of(A, B), false);
        Votes.Ligne alice = l.stream().filter(x -> x.nom().equals("Alice")).findFirst().orElseThrow();
        assertEquals(6, alice.points(), "seule la dernière note de Bob compte");
        assertEquals(Votes.Note.LEGENDAIRE, v.vote(0, B));
    }

    @Test
    void sansVoteCEstBien() {
        Votes v = new Votes();
        v.voter(0, B, Votes.Note.SUPERBE); // Alice : 5 (Bob) + 3 (Chloé n'a pas voté)
        List<Votes.Ligne> l = v.classement(batisseurs(), NOMS, List.of(A, B, C), false);
        assertEquals(8, ligne(l, "Alice").points());
        assertEquals(6, ligne(l, "Bob").points(), "deux « Bien » par défaut");
        assertEquals(0, ligne(l, "Bob").notes().size(), "aucune vraie note");
        assertEquals(Votes.Note.BIEN, Votes.PAR_DEFAUT);
    }

    @Test
    void lesVotesDUnJoueurPartiNeComptentPlus() {
        Votes v = new Votes();
        v.voter(0, C, Votes.Note.BOF);        // Chloé est partie : ses votes disparaissent partout
        v.voter(1, C, Votes.Note.LEGENDAIRE);
        v.voter(0, B, Votes.Note.TRES_BIEN);
        v.voter(1, A, Votes.Note.TRES_BIEN);
        Map<Integer, UUID> bat = Map.of(0, A, 1, B); // la parcelle de Chloé non plus
        List<Votes.Ligne> l = v.classement(bat, NOMS, List.of(A, B), false);
        assertEquals(2, l.size());
        assertEquals(4, ligne(l, "Alice").points());
        assertEquals(4, ligne(l, "Bob").points());
    }

    @Test
    void egalitesPartagees() {
        Votes v = new Votes();
        v.voter(0, B, Votes.Note.SUPERBE);
        v.voter(0, C, Votes.Note.BIEN);       // Alice 8
        v.voter(1, A, Votes.Note.TRES_BIEN);
        v.voter(1, C, Votes.Note.TRES_BIEN);  // Bob 8
        v.voter(2, A, Votes.Note.BOF);
        v.voter(2, B, Votes.Note.PAS_MAL);    // Chloé 3
        List<Votes.Ligne> l = v.classement(batisseurs(), NOMS, List.of(A, B, C), false);
        assertEquals(List.of(1, 1, 3), l.stream().map(Votes.Ligne::place).toList(), "1, 1, puis 3");
        assertEquals(List.of("Alice", "Bob"), Votes.premiers(l), "égalité : deux gagnants");
        // tout le monde à égalité
        List<Votes.Ligne> zero = new Votes().classement(batisseurs(), NOMS, List.of(A, B, C), false);
        assertEquals(3, Votes.premiers(zero).size());
        assertTrue(zero.stream().allMatch(x -> x.points() == 6));
    }

    @Test
    void seulOnNoteSaPropreConstruction() {
        Votes v = new Votes();
        v.voter(0, A, Votes.Note.SUPERBE);
        List<Votes.Ligne> l = v.classement(Map.of(0, A), NOMS, List.of(A), true);
        assertEquals(5, l.getFirst().points());
        assertEquals(1, l.getFirst().place());
        List<Votes.Ligne> sansNote = new Votes().classement(Map.of(0, A), NOMS, List.of(A), true);
        assertEquals(3, sansNote.getFirst().points(), "seul sans note : « Bien »");
    }

    @Test
    void lesVotantsQuiOntDejaNote() {
        Votes v = new Votes();
        v.voter(1, A, Votes.Note.BIEN);
        v.voter(1, C, Votes.Note.BOF);
        assertEquals(2, v.votants(1, List.of(A, B, C)));
        assertEquals(1, v.votants(1, List.of(A, B)));
        assertEquals(0, v.votants(2, List.of(A, B, C)));
        assertNull(v.vote(2, A));
    }

    @Test
    void notesEtPlaces() {
        int i = 1;
        for (Votes.Note n : Votes.Note.values()) {
            assertEquals(i++, n.points());
            assertFalse(n.nom().isBlank());
            Material.valueOf(n.couleur().toUpperCase(java.util.Locale.ROOT) + "_CONCRETE"); // un vrai bloc
        }
        assertEquals("Bof", Votes.Note.BOF.nom());
        assertEquals("Légendaire", Votes.Note.LEGENDAIRE.nom());
        assertEquals("1re", Votes.place(1));
        assertEquals("2e", Votes.place(2));
        assertEquals("<gold><b>1re place ex æquo !</b>", PartieBuildBattle.titrePlace(1, true));
        assertEquals("<gold><b>1re place !</b>", PartieBuildBattle.titrePlace(1, false));
        assertEquals("<gray>4e place", PartieBuildBattle.titrePlace(4, false));
    }

    private static Map<Integer, UUID> batisseurs() {
        Map<Integer, UUID> m = new LinkedHashMap<>();
        m.put(0, A);
        m.put(1, B);
        m.put(2, C);
        return m;
    }

    private static Votes.Ligne ligne(List<Votes.Ligne> l, String nom) {
        return l.stream().filter(x -> x.nom().equals(nom)).findFirst().orElseThrow();
    }

    // ── thèmes ──

    @Test
    void troisThemesDifferentsEnEvitantLesDerniers() {
        List<String> tous = List.of("A", "B", "C", "D", "E");
        for (long s = 0; s < 200; s++) {
            List<String> t = Themes.tirer(tous, List.of("A", "B"), new SplittableRandom(s), 3);
            assertEquals(3, t.size());
            assertEquals(3, new HashSet<>(t).size(), "différents");
            assertEquals(Set.of("C", "D", "E"), new HashSet<>(t), "les récents sont évités quand on peut");
        }
        List<String> t = Themes.tirer(tous, List.of("A", "B", "C", "D"), new SplittableRandom(3), 3);
        assertTrue(t.contains("E"), "le seul frais est pris");
        assertEquals(3, new HashSet<>(t).size(), "complété par des récents");
        assertEquals(2, Themes.tirer(List.of("X", "Y"), List.of(), new SplittableRandom(1), 3).size());
    }

    @Test
    void leThemeLePlusVoteGagneEtLesEgalitesSontTireesAuSort() {
        List<String> p = List.of("Château", "Dragon", "Fusée");
        Map<UUID, Integer> choix = new HashMap<>();
        choix.put(A, 1);
        choix.put(B, 1);
        choix.put(C, 2);
        for (long s = 0; s < 50; s++) {
            assertEquals("Dragon", Themes.choisir(p, choix, new SplittableRandom(s)));
        }
        choix.put(B, 2); // Dragon 1, Fusée 2
        assertEquals("Fusée", Themes.choisir(p, choix, new SplittableRandom(7)));
        Map<UUID, Integer> egal = Map.of(A, 0, B, 2);
        Set<String> vus = new HashSet<>();
        for (long s = 0; s < 200; s++) {
            vus.add(Themes.choisir(p, egal, new SplittableRandom(s)));
        }
        assertEquals(Set.of("Château", "Fusée"), vus, "égalité : l'un ou l'autre, jamais le troisième");
        Set<String> sansVoix = new HashSet<>();
        for (long s = 0; s < 200; s++) {
            sansVoix.add(Themes.choisir(p, Map.of(), new SplittableRandom(s)));
        }
        assertEquals(Set.of("Château", "Dragon", "Fusée"), sansVoix, "personne n'a voté : au hasard");
        assertEquals(Map.of("Château", 1, "Dragon", 0, "Fusée", 1), Themes.voixParTheme(p, egal));
    }

    @Test
    void themesLusDansMinijeuxYml() {
        List<String> w = new ArrayList<>();
        List<String> t = Themes.lire(List.of("  Château ", "château", "", "Un thème bien trop long pour tenir à l'écran",
                "<red>Pirate", "Dragon", "Fusée", 42), w::add);
        assertEquals(List.of("Château", "Dragon", "Fusée", "42"), t, "nettoyés, sans doublon");
        assertTrue(w.getFirst().contains("3 thèmes ignorés"), w.toString());
        List<String> w2 = new ArrayList<>();
        assertEquals(Themes.DEFAUT, Themes.lire(List.of("A", "B"), w2::add), "moins de 3 : ceux livrés");
        assertTrue(w2.getFirst().contains("au moins 3 thèmes"), w2.toString());
        List<String> w3 = new ArrayList<>();
        assertEquals(Themes.DEFAUT, Themes.lire("Château", w3::add));
        assertTrue(w3.getFirst().contains("doit être une liste"));
        assertEquals(Themes.DEFAUT, Themes.lire(null, x -> { }));
        // les thèmes livrés : assez nombreux, sans doublon, courts
        assertTrue(Themes.DEFAUT.size() >= 60);
        assertEquals(Themes.DEFAUT.size(), new HashSet<>(Themes.DEFAUT.stream().map(String::toLowerCase).toList()).size());
        assertTrue(Themes.DEFAUT.stream().allMatch(s -> s.length() <= Themes.LONGUEUR_MAX && !s.contains("<")));
        assertTrue(Themes.DEFAUT.contains("Le QG") && Themes.DEFAUT.contains("Talkie-walkie"));
    }

    @Test
    void lesDerniersThemes() {
        Themes.Recents r = new Themes.Recents(3);
        for (String s : List.of("A", "B", "C", "A", "D")) {
            r.ajouter(s);
        }
        assertEquals(List.of("C", "A", "D"), r.liste());
    }

    // ── objets et créatures interdits ──

    @Test
    void objetsInterditsEnCreatif() {
        for (Material m : List.of(Material.TNT, Material.TNT_MINECART, Material.END_CRYSTAL, Material.ENDER_PEARL,
                Material.ENDER_EYE, Material.CHORUS_FRUIT, Material.DRAGON_EGG, Material.COMMAND_BLOCK,
                Material.STRUCTURE_BLOCK, Material.JIGSAW, Material.DEBUG_STICK, Material.ZOMBIE_SPAWN_EGG,
                Material.CREEPER_SPAWN_EGG, Material.WITHER_SPAWN_EGG, Material.ENDER_DRAGON_SPAWN_EGG,
                Material.WARDEN_SPAWN_EGG, Material.GHAST_SPAWN_EGG, Material.SLIME_SPAWN_EGG, Material.SHULKER_SPAWN_EGG)) {
            assertTrue(Interdits.objet(m), m.name());
        }
        for (Material m : List.of(Material.STONE, Material.OAK_PLANKS, Material.WATER_BUCKET, Material.LAVA_BUCKET,
                Material.FLINT_AND_STEEL, Material.ARMOR_STAND, Material.ITEM_FRAME, Material.PAINTING,
                Material.COW_SPAWN_EGG, Material.CAT_SPAWN_EGG, Material.VILLAGER_SPAWN_EGG, Material.AXOLOTL_SPAWN_EGG,
                Material.PIG_SPAWN_EGG, Material.CHEST, Material.SHULKER_BOX, Material.SPAWNER, Material.BOW,
                Material.RED_BED, Material.WHITE_BANNER, Material.SEA_LANTERN)) {
            assertFalse(Interdits.objet(m), m.name());
        }
        assertFalse(Interdits.objet(null));
        assertEquals(EntityType.MOOSHROOM, Interdits.typeDeLOeuf(Material.MOOSHROOM_SPAWN_EGG));
        assertNull(Interdits.typeDeLOeuf(Material.STONE));
    }

    @Test
    void creaturesInterdites() {
        for (EntityType t : List.of(EntityType.ZOMBIE, EntityType.CREEPER, EntityType.WITHER, EntityType.ENDER_DRAGON,
                EntityType.WARDEN, EntityType.GHAST, EntityType.SLIME, EntityType.PHANTOM, EntityType.SHULKER,
                EntityType.HOGLIN, EntityType.UNKNOWN)) {
            assertTrue(Interdits.creature(t), t.name());
        }
        assertTrue(Interdits.creature(null));
        for (EntityType t : List.of(EntityType.COW, EntityType.PIG, EntityType.CAT, EntityType.VILLAGER,
                EntityType.ARMOR_STAND, EntityType.IRON_GOLEM, EntityType.SNOW_GOLEM, EntityType.AXOLOTL,
                EntityType.PARROT)) {
            assertFalse(Interdits.creature(t), t.name());
        }
        // chaque œuf d'apparition est soit permis (animal), soit refusé (monstre) : aucun n'est inconnu
        for (Material m : Material.values()) {
            if (!m.isLegacy() && m.name().endsWith("_SPAWN_EGG")) {
                assertTrue(Interdits.typeDeLOeuf(m) != null, "créature de " + m.name());
            }
        }
    }

    // ── le jeu ──

    @Test
    void reglesEtRegistre() {
        BuildBattle bb = new BuildBattle(ReglagesBuildBattle.defaut());
        assertEquals("buildbattle", bb.id());
        RegistreJeux registre = new RegistreJeux();
        registre.enregistrer(bb); // un identifiant valable (sinon refusé)
        assertEquals(bb, registre.get("BUILDBATTLE"));
        assertEquals("Build Battle", bb.nom());
        assertEquals(2, bb.minJoueurs());
        assertEquals(6, bb.maxJoueurs());
        assertTrue(bb.visible());
        Regles r = bb.regles();
        assertFalse(r.pvp(), "pas de coups");
        assertTrue(r.poser() && r.casser(), "on construit (sur sa parcelle seulement)");
        assertFalse(r.jeter(), "rien ne tombe au sol");
        assertFalse(r.artisanat());
        assertFalse(r.faim());
        assertFalse(r.chute());
        assertEquals(GameMode.ADVENTURE, r.mode(), "aventure à l'arrivée ; créatif seulement pendant la construction");
        assertTrue(r.spectateurs());
        int attendu = 12 + 3 + 300 + 6 * (20 + 4) + BuildBattle.RESULTATS_SEC + 90;
        assertEquals(attendu, r.dureeMaxSec(), "filet de sécurité : toutes les étapes et de la marge");
    }

    @Test
    void textesDuTemps() {
        assertEquals("5 min", PartieBuildBattle.minutesTexte(300));
        assertEquals("2 min 30 s", PartieBuildBattle.minutesTexte(150));
        assertEquals("45 s", PartieBuildBattle.minutesTexte(45));
        assertEquals("4:05", PartieBuildBattle.minutes(245));
        assertEquals("0:00", PartieBuildBattle.minutes(-2));
    }

    @Test
    void menuDeLaParcelle() {
        assertTrue(MenuParcelle.SOLS.size() <= 27, "les sols tiennent sur trois rangées");
        assertEquals(MenuParcelle.SOLS.size(), new HashSet<>(MenuParcelle.SOLS.stream().map(MenuParcelle.Sol::nom).toList()).size());
        for (MenuParcelle.Sol s : MenuParcelle.SOLS) {
            String id = fr.leqg.minijeux.monde.maquette.Maquette.id(s.etat());
            assertTrue(Material.matchMaterial(id) != null, s.etat());
            assertFalse(Interdits.objet(Material.matchMaterial(id)), s.nom());
        }
        assertTrue(MenuParcelle.BIOMES.size() <= 9);
        assertEquals(4, MenuParcelle.HEURES.size());
        assertTrue(MenuParcelle.HEURES.stream().anyMatch(h -> h.ticks() == PartieBuildBattle.MIDI));
    }

    // ── forfait ──

    @Test
    void forfaitSeulementAvantLesResultats() {
        // sceptique 2.3.0 : le gagnant qui rentrait en survie pendant l'écran des résultats faisait gagner l'autre
        for (PartieBuildBattle.Phase ph : PartieBuildBattle.Phase.values()) {
            boolean avant = ph == PartieBuildBattle.Phase.THEME || ph == PartieBuildBattle.Phase.CONSTRUCTION
                    || ph == PartieBuildBattle.Phase.VOTE;
            assertEquals(avant, PartieBuildBattle.gagneParForfait(ph, false, 1), ph + " : un seul restant");
            assertFalse(PartieBuildBattle.gagneParForfait(ph, true, 1), ph + " : entraînement, jamais de forfait");
            assertFalse(PartieBuildBattle.gagneParForfait(ph, false, 2), ph + " : deux restants");
            assertFalse(PartieBuildBattle.gagneParForfait(ph, false, 0), ph + " : plus personne (partie désertée)");
        }
    }
}
