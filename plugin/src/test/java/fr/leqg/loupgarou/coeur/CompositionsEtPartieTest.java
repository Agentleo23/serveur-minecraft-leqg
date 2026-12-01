package fr.leqg.loupgarou.coeur;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static fr.leqg.loupgarou.coeur.Role.CHASSEUR;
import static fr.leqg.loupgarou.coeur.Role.LOUP_GAROU;
import static fr.leqg.loupgarou.coeur.Role.SALVATEUR;
import static fr.leqg.loupgarou.coeur.Role.SIMPLE_VILLAGEOIS;
import static fr.leqg.loupgarou.coeur.Role.SORCIERE;
import static fr.leqg.loupgarou.coeur.Role.VOYANTE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rôles, compositions, distribution et sérialisation de la partie. */
class CompositionsEtPartieTest {

    @Test
    void toutesLesCompositionsLivreesSontJouables() {
        Compositions c = Compositions.defaut();
        for (Mode m : List.of(Mode.SIMPLE, Mode.NORMAL, Mode.MAX)) {
            for (int n = Compositions.MIN; n <= Compositions.MAX; n++) {
                List<Role> l = c.pour(m, n);
                assertEquals(n, l.size(), m + " " + n);
                assertEquals(List.of(), Compositions.erreurs(l, n), m + " " + n);
                long loups = l.stream().filter(r -> r == LOUP_GAROU).count();
                if (n <= 6) {
                    assertEquals(1, loups, "un seul loup de 4 à 6 joueurs : " + m + " " + n);
                }
                if (n < 7) {
                    assertFalse(l.contains(Role.CUPIDON), "Cupidon à partir de 7 joueurs");
                }
                if (m == Mode.SIMPLE) {
                    assertFalse(l.contains(Role.CUPIDON));
                }
            }
        }
        assertTrue(c.pour(Mode.NORMAL, 3).isEmpty());
        assertTrue(c.pour(Mode.PERSO, 6).isEmpty());
    }

    @Test
    void compositionsDuProprietairePour6Et7() {
        Compositions c = Compositions.defaut();
        assertEquals(Compositions.compte(List.of(LOUP_GAROU, VOYANTE, SALVATEUR, SORCIERE, CHASSEUR, SIMPLE_VILLAGEOIS)),
                Compositions.compte(c.pour(Mode.NORMAL, 6)));
        assertEquals(Compositions.compte(List.of(LOUP_GAROU, LOUP_GAROU, VOYANTE, SORCIERE, CHASSEUR,
                        SIMPLE_VILLAGEOIS, SIMPLE_VILLAGEOIS)),
                Compositions.compte(c.pour(Mode.NORMAL, 7)));
        assertEquals("2 Loups-Garous, Voyante, Sorcière, Chasseur, 2 Villageois",
                Compositions.decrire(c.pour(Mode.NORMAL, 7)));
        assertEquals("Loup-Garou, Voyante, Salvateur, Sorcière, Chasseur, Villageois",
                Compositions.decrire(c.pour(Mode.NORMAL, 6)));
    }

    @Test
    void validation() {
        assertEquals(List.of(), Compositions.erreurs(List.of(LOUP_GAROU, VOYANTE, SALVATEUR, SORCIERE, CHASSEUR,
                Role.CUPIDON), 6), "sans simple villageois : permis");
        assertTrue(Compositions.erreurs(List.of(VOYANTE, SORCIERE, CHASSEUR, SIMPLE_VILLAGEOIS), 4).contains(
                "Il faut au moins un Loup-Garou."));
        assertTrue(Compositions.erreurs(List.of(LOUP_GAROU, LOUP_GAROU, VOYANTE, SIMPLE_VILLAGEOIS), 4).getFirst()
                .startsWith("Trop de loups"));
        assertTrue(Compositions.erreurs(List.of(LOUP_GAROU, VOYANTE, VOYANTE, SIMPLE_VILLAGEOIS), 4)
                .contains("Voyante ne peut être qu'une fois dans la partie (2 cartes)."));
        assertTrue(Compositions.erreurs(List.of(LOUP_GAROU, VOYANTE, SIMPLE_VILLAGEOIS), 3).getFirst()
                .startsWith("Il faut au moins 4 joueurs"));
        assertTrue(Compositions.erreurs(List.of(LOUP_GAROU, VOYANTE, SIMPLE_VILLAGEOIS, SIMPLE_VILLAGEOIS), 5)
                .contains("La composition compte 4 cartes pour 5 joueurs."));
        assertTrue(Compositions.conseils(List.of(LOUP_GAROU, Role.CUPIDON, SIMPLE_VILLAGEOIS, SIMPLE_VILLAGEOIS), 4)
                .contains("Cupidon est déconseillé à moins de 7 joueurs."));
        for (String e : Compositions.erreurs(List.of(), 13)) {
            assertFalse(e.contains("(s)"), e);
        }
    }

    @Test
    void lectureDesCompositions() {
        List<String> av = new ArrayList<>();
        Map<String, Object> sec = new LinkedHashMap<>();
        Map<Object, Object> normal = new LinkedHashMap<>();
        normal.put(6, List.of("loup-garou", "voyante", "sorciere", "chasseur", "cupidon", "Petite Fille"));
        normal.put(7, List.of("2 loups", "voyante", "5 villageois"));
        normal.put(5, List.of("loup-garou", "magicien", "a", "b", "c"));
        normal.put(4, List.of("3 loup-garou", "voyante"));
        normal.put("trois", List.of());
        normal.put(20, List.of());
        sec.put("normal", normal);
        sec.put("perso", Map.of());
        sec.put("simple", "oui");
        Compositions c = Compositions.lire(sec, av::add);
        assertEquals("Loup-Garou, Voyante, Sorcière, Chasseur, Cupidon, Petite Fille",
                Compositions.decrire(c.pour(Mode.NORMAL, 6)));
        assertEquals(Compositions.DEFAUT.get(Mode.NORMAL).get(7), c.pour(Mode.NORMAL, 7));
        assertEquals(Compositions.DEFAUT.get(Mode.NORMAL).get(5), c.pour(Mode.NORMAL, 5));
        String tout = String.join("\n", av);
        assertTrue(tout.contains("compositions.normal.5 : rôle inconnu « magicien »"), tout);
        assertTrue(tout.contains("compositions.normal.7 : La composition compte 8 cartes pour 7 joueurs."), tout);
        assertTrue(tout.contains("compositions.normal.4 : Il faut au moins deux joueurs qui ne sont pas des loups."), tout);
        assertTrue(tout.contains("compositions.normal.trois : le nombre de joueurs doit être un nombre entier"), tout);
        assertTrue(tout.contains("compositions.normal.20 : de 4 à 12 joueurs seulement"), tout);
        assertTrue(tout.contains("compositions.perso : mode inconnu"), tout);
        assertTrue(tout.contains("compositions.simple doit donner une liste"), tout);
        // relecture de ce que l'on écrit : identique
        assertEquals(Compositions.DEFAUT,
                Compositions.lire(castMap(Compositions.ecrire(Compositions.defaut())), s -> { throw new AssertionError(s); }).tables());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Map<String, ?> m) {
        return (Map<String, Object>) m;
    }

    @Test
    void rolesParNom() {
        assertEquals(Role.SORCIERE, Role.parCle("Sorcière"));
        assertEquals(Role.SORCIERE, Role.parCle("sorciere"));
        assertEquals(LOUP_GAROU, Role.parCle("loup"));
        assertEquals(Role.PETITE_FILLE, Role.parCle("petite fille"));
        assertEquals(Role.BOUC_EMISSAIRE, Role.parCle("bouc-émissaire"));
        assertEquals(Role.IDIOT, Role.parCle("idiot du village"));
        assertNull(Role.parCle("magicien"));
        assertEquals("2 Loups-Garous", LOUP_GAROU.compte(2));
        assertEquals("1 Voyante", VOYANTE.compte(1));
        for (Role r : Role.values()) {
            assertEquals(r, Role.parCle(r.cle()));
            assertFalse(r.description().isBlank());
        }
        assertEquals(Mode.MAX, Mode.parCle("Max"));
        assertNull(Mode.parCle("extreme"));
    }

    @Test
    void distributionSecreteEtComplete() {
        PartieLG p = new PartieLG("x", UUID.randomUUID(), Mode.NORMAL, Mode.NORMAL.options(500), 0);
        for (int i = 0; i < 7; i++) {
            p.inscrire(UUID.nameUUIDFromBytes(("j" + i).getBytes()), "J" + i);
        }
        assertFalse(p.inscrire(UUID.nameUUIDFromBytes("j0".getBytes()), "J0"), "déjà inscrit");
        List<Role> compo = p.composition(Compositions.defaut());
        p.distribuer(compo, new Random(42));
        assertEquals(PartieLG.Etat.EN_COURS, p.etat());
        List<Role> donnes = new ArrayList<>();
        for (Habitant h : p.habitants()) {
            donnes.add(h.role());
            assertEquals(h.role().camp(), h.camp());
            assertTrue(h.vivant());
            assertFalse(h.revele(), "secret");
        }
        assertEquals(Compositions.compte(compo), Compositions.compte(donnes));
        assertEquals(2, p.loups().size());
        // un autre tirage donne un autre ordre (au moins une fois sur dix)
        boolean autre = false;
        for (int s = 0; s < 10 && !autre; s++) {
            PartieLG q = new PartieLG("y", UUID.randomUUID(), Mode.NORMAL, Mode.NORMAL.options(500), 0);
            for (int i = 0; i < 7; i++) {
                q.inscrire(UUID.nameUUIDFromBytes(("j" + i).getBytes()), "J" + i);
            }
            q.distribuer(compo, new Random(s));
            autre = !q.habitants().stream().map(Habitant::role).toList().equals(donnes);
        }
        assertTrue(autre);
        assertThrows(IllegalStateException.class, () -> p.distribuer(List.of(LOUP_GAROU), new Random(1)));
    }

    @Test
    void villageoisVillageoisEstReveleEtObjets() {
        Partie t = Partie.avec("L=loup-garou", "V=villageois-villageois", "A=villageois", "B=voyante");
        PartieLG p = new PartieLG("z", UUID.randomUUID(), Mode.PERSO, Mode.PERSO.options(500), 0);
        p.inscrire(t.id("L"), "L");
        p.inscrire(t.id("V"), "V");
        p.inscrire(t.id("A"), "A");
        p.inscrire(t.id("B"), "B");
        p.perso(List.of(Role.VILLAGEOIS_VILLAGEOIS, Role.VILLAGEOIS_VILLAGEOIS, LOUP_GAROU, VOYANTE));
        assertFalse(Compositions.erreurs(p.composition(Compositions.defaut()), 4).isEmpty(), "VV unique");
        p.perso(List.of(Role.VILLAGEOIS_VILLAGEOIS, SIMPLE_VILLAGEOIS, LOUP_GAROU, VOYANTE));
        p.distribuer(p.composition(Compositions.defaut()), new Random(1));
        Habitant vv = p.avecRole(Role.VILLAGEOIS_VILLAGEOIS).getFirst();
        assertTrue(vv.revele());
        assertEquals(List.of(ObjetJeu.RADIO_VILLAGE, ObjetJeu.GRIFFES, ObjetJeu.RADIO_LOUPS), PartieLG.objetsDe(LOUP_GAROU));
        assertEquals(List.of(ObjetJeu.RADIO_VILLAGE, ObjetJeu.POTION_VIE, ObjetJeu.POTION_MORT), PartieLG.objetsDe(SORCIERE));
        assertEquals(List.of(ObjetJeu.RADIO_VILLAGE), PartieLG.objetsDe(SIMPLE_VILLAGEOIS));
        assertEquals(List.of(ObjetJeu.RADIO_VILLAGE), PartieLG.objetsDe(null));
    }

    @Test
    void allerRetourSurLeDisque() {
        Partie t = Partie.avec("Loup=loup-garou", "Voy=voyante", "Salva=salvateur", "Sorc=sorciere", "Chass=chasseur",
                "Vil=villageois");
        PartieLG p = t.p;
        p.temps(123_456, 9_999_000);
        p.derniereEtape(120_000);
        p.jourZero(4);
        p.maire(t.id("Voy"));
        p.lierAmoureux(t.id("Chass"), t.id("Vil"));
        p.nuit().griffer(t.id("Vil"), t.id("Loup"));
        p.nuit().proteger(t.id("Voy"));
        p.nuit().empoisonner(t.id("Loup"));
        p.nuit().soigner(true);
        p.votantsAutorises(java.util.Set.of(t.id("Sorc")));
        Morts.tuer(p, List.of(new Mort(t.id("Chass"), Cause.VOTE)), 2);
        p.raconter("Jour 2 : Chass est éliminé.");
        p.noter("objets", Map.of("joueur", t.id("Loup").toString()));
        p.aDonner(t.id("Sorc"), List.of(ObjetJeu.POTION_VIE));
        p.perso(List.of(LOUP_GAROU, VOYANTE));
        p.pause(true);
        Map<String, Object> m = p.versMap();
        PartieLG q = PartieLG.depuisMap(m);
        assertEquals(m, q.versMap(), "rien ne se perd");
        assertEquals(p.jour(), q.jour());
        assertEquals(t.id("Vil"), q.nuit().proie());
        assertEquals(PartieLG.Etat.EN_COURS, q.etat());
        assertEquals(1, q.attentes().size(), "le tir du Chasseur attend");
    }

    @Test
    void lectureTolerante() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", "abc");
        m.put("hote", UUID.randomUUID().toString());
        m.put("etat", "INSCRIPTIONS");
        m.put("mode", "inconnu");
        m.put("options", "pas une map");
        m.put("horloge", "beaucoup");
        m.put("amoureux", List.of("x"));
        m.put("habitants", Map.of("pas-un-uuid", Map.of(), UUID.randomUUID().toString(), Map.of("vivant", "oui")));
        PartieLG p = PartieLG.depuisMap(m);
        assertEquals(Mode.NORMAL, p.mode());
        assertEquals(0, p.horloge());
        assertNull(p.amoureux1());
        assertEquals(1, p.habitants().size());
        assertTrue(p.habitants().getFirst().vivant());
        assertThrows(IllegalArgumentException.class, () -> PartieLG.depuisMap(Map.of("id", "x")));
        Map<String, Object> m2 = new LinkedHashMap<>(m);
        m2.put("etat", "PERDU");
        assertThrows(IllegalArgumentException.class, () -> PartieLG.depuisMap(m2));
        Map<String, Object> m3 = new LinkedHashMap<>(m);
        m3.put("etat", "EN_COURS");
        assertThrows(IllegalArgumentException.class, () -> PartieLG.depuisMap(m3), "en cours sans rôles");
        assertNotNull(PartieLG.Vainqueur.MAUDIT.texte());
    }
}
