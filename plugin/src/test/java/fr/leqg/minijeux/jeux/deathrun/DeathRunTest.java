package fr.leqg.minijeux.jeux.deathrun;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique pure du Death Run : états des pièges, rôles, points, robot, réglages, cartes. */
class DeathRunTest {

    private static Piege piege(TypePiege t, int x1) {
        return new Piege(1, t, t.nom(), x1, x1 + t.longueur() - 1, -3, 3, 80, new Bloc(x1, 86, 5, "b"), List.of(),
                List.of(), List.of());
    }

    @Test
    void unPiegeAgitPuisSeRechargePuisRedevientPret() {
        EtatPieges e = new EtatPieges(List.of(piege(TypePiege.TRAPPES, 10)), 100);
        assertEquals(EtatPieges.Etat.PRET, e.etat(0));
        assertTrue(e.declencher(0, 1000));
        assertFalse(e.declencher(0, 1001), "pas deux fois de suite");
        assertTrue(e.avancer(2000).isEmpty());
        var c = e.avancer(1000 + TypePiege.TRAPPES.actifMs());
        assertEquals(List.of(new EtatPieges.Changement(0, EtatPieges.Etat.ACTIF, EtatPieges.Etat.RECHARGE)), c);
        assertFalse(e.declencher(0, 5000), "en recharge");
        long fin = 1000 + TypePiege.TRAPPES.actifMs() + TypePiege.TRAPPES.rechargeMs();
        assertTrue(e.avancer(fin - 1).isEmpty());
        assertEquals(EtatPieges.Etat.PRET, e.avancer(fin).getFirst().apres());
        assertEquals(1, e.declenches(0));
        assertTrue(e.declencher(0, fin + 1));
        assertEquals(2, e.declenches(0));
    }

    @Test
    void unPiegePrevientAvantDAgir() {
        EtatPieges e = new EtatPieges(List.of(piege(TypePiege.TRAPPES, 10)), 100, 400);
        assertTrue(e.declencher(0, 1000));
        assertEquals(EtatPieges.Etat.ACTIF, e.etat(0), "voyant orange tout de suite");
        assertTrue(e.previent(0, 1000));
        assertTrue(e.previent(0, 1399));
        assertFalse(e.previent(0, 1400), "puis il agit");
        assertTrue(e.avancer(1000 + TypePiege.TRAPPES.actifMs()).isEmpty(), "il agit toute sa durée après l'alerte");
        assertEquals(EtatPieges.Etat.RECHARGE, e.avancer(1400 + TypePiege.TRAPPES.actifMs()).getFirst().apres());
        assertEquals(0, new EtatPieges(List.of(piege(TypePiege.TRAPPES, 10)), 100, -5).avertissement());
        assertEquals(1000, new EtatPieges(List.of(piege(TypePiege.TRAPPES, 10)), 100, 9000).avertissement());
    }

    @Test
    void unPiegeUniqueSEpuise() {
        EtatPieges e = new EtatPieges(List.of(piege(TypePiege.ENCLUMES, 10)), 100);
        e.declencher(0, 0);
        e.avancer(TypePiege.ENCLUMES.actifMs());
        assertEquals(EtatPieges.Etat.EPUISE, e.etat(0));
        assertTrue(e.avancer(1_000_000).isEmpty());
        assertFalse(e.declencher(0, 1_000_001));
        e.remettre();
        assertEquals(EtatPieges.Etat.PRET, e.etat(0));
        assertEquals(0, e.declenches(0));
    }

    @Test
    void laRechargeSuitLeReglageEtResteBornee() {
        EtatPieges lent = new EtatPieges(List.of(piege(TypePiege.FLECHES, 0)), 200);
        assertEquals(TypePiege.FLECHES.rechargeMs() * 2, lent.recharge(TypePiege.FLECHES));
        EtatPieges fou = new EtatPieges(List.of(piege(TypePiege.FLECHES, 0)), 1);
        assertEquals(TypePiege.FLECHES.rechargeMs() / 2, fou.recharge(TypePiege.FLECHES), "jamais moins de 50 %");
    }

    @Test
    void arreterRendLesPiegesEnMarche() {
        EtatPieges e = new EtatPieges(List.of(piege(TypePiege.FEU, 0), piege(TypePiege.MURS, 20)), 100);
        e.declencher(1, 0);
        assertEquals(List.of(1), e.arreter());
        assertEquals(0, e.prets());
        assertEquals(EtatPieges.Etat.EPUISE, e.etat(0));
    }

    @Test
    void chaquePiegeEstJuste() {
        for (TypePiege t : TypePiege.values()) {
            assertTrue(t.actifMs() > 0 && t.actifMs() <= 6000, t + " : agit trop longtemps");
            assertTrue(t.unique() || t.rechargeMs() >= t.actifMs(), t + " : on ne peut pas attendre qu'il se recharge");
            assertTrue(t.longueur() >= 3 && t.longueur() <= 8, t.name());
            if (t.mecanisme() == TypePiege.Mecanisme.ECRASEMENT) {
                // sprint : 5,6 blocs par seconde ; on traverse toute la zone avant d'être écrasé
                double traversee = t.longueur() / 5.6 * 1000;
                assertTrue(t.ecraseApresMs() > traversee, t + " : écrase avant qu'on puisse traverser");
            }
        }
    }

    @Test
    void lesVoyantsOntUneCouleurParEtat() {
        Set<String> c = new HashSet<>();
        for (EtatPieges.Etat e : EtatPieges.Etat.values()) {
            c.add(EtatPieges.voyant(e));
        }
        assertEquals(4, c.size());
        assertEquals("minecraft:lime_concrete", EtatPieges.voyant(EtatPieges.Etat.PRET));
    }

    // ═══ Rôles ═══

    private static List<UUID> joueurs(int n) {
        List<UUID> l = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            l.add(new UUID(0, i + 1));
        }
        return l;
    }

    @Test
    void lePiegeurEvitCeluiDeLaPartieDAvant() {
        List<UUID> j = joueurs(4);
        for (long g = 0; g < 200; g++) {
            List<UUID> p = Roles.choisir(j, Set.of(), Set.of(j.get(2)), 1, g);
            assertEquals(1, p.size());
            assertFalse(p.contains(j.get(2)));
        }
    }

    @Test
    void chacunSonTourPuisToutLeMonde() {
        List<UUID> j = joueurs(4);
        Set<UUID> deja = new HashSet<>();
        for (int m = 0; m < 4; m++) {
            List<UUID> p = Roles.choisir(j, deja, Set.of(), 1, m * 31L);
            assertFalse(deja.contains(p.getFirst()), "chacun une fois");
            deja.add(p.getFirst());
        }
        assertEquals(4, deja.size());
        assertEquals(1, Roles.choisir(j, deja, Set.of(), 1, 5).size(), "ensuite, n'importe qui");
    }

    @Test
    void toujoursUnCoureur() {
        assertTrue(Roles.choisir(joueurs(1), Set.of(), Set.of(), 1, 1).isEmpty());
        assertEquals(1, Roles.choisir(joueurs(2), Set.of(), Set.of(), 2, 1).size());
        List<UUID> deux = Roles.choisir(joueurs(10), Set.of(), Set.of(), 2, 3);
        assertEquals(2, new HashSet<>(deux).size());
        // tout le monde l'avait déjà été avant : on en prend quand même un
        List<UUID> j = joueurs(3);
        assertEquals(1, Roles.choisir(j, Set.of(), Set.copyOf(j), 1, 9).size());
    }

    @Test
    void leTirageEstLeMemeAvecLaMemeGraine() {
        List<UUID> j = joueurs(8);
        assertEquals(Roles.choisir(j, Set.of(), Set.of(), 2, 42), Roles.choisir(j, Set.of(), Set.of(), 2, 42));
    }

    // ═══ Points ═══

    @Test
    void lesPointsDesArrivees() {
        assertEquals(5, Bareme.arrivee(1));
        assertEquals(3, Bareme.arrivee(2));
        assertEquals(2, Bareme.arrivee(3));
        assertEquals(1, Bareme.arrivee(7));
        assertEquals(0, Bareme.arrivee(0));
        assertEquals(2, Bareme.piegeur(2, false));
        assertEquals(2 + Bareme.BONUS_PIEGEUR, Bareme.piegeur(2, true));
    }

    @Test
    void lePremierArriveGagneSinonLePiegeur() {
        List<UUID> j = joueurs(4);
        var m = Bareme.manche(List.of(j.get(2), j.get(1)), List.of(j.get(0)));
        assertEquals(List.of(j.get(2)), m.gagnants());
        assertFalse(m.piegeurGagne());
        var p = Bareme.manche(List.of(), List.of(j.get(0)));
        assertTrue(p.piegeurGagne());
        assertEquals(List.of(j.get(0)), p.gagnants());
        var vide = Bareme.manche(List.of(), List.of());
        assertTrue(vide.gagnants().isEmpty());
        assertFalse(vide.piegeurGagne());
    }

    @Test
    void chronoEtRang() {
        assertEquals("1:05.3", Bareme.chrono(65_300));
        assertEquals("0:00.0", Bareme.chrono(-5));
        assertEquals("1er", Bareme.rang(1));
        assertEquals("2e", Bareme.rang(2));
    }

    // ═══ Robot ═══

    @Test
    void leRobotNeDeclencheQueQuandUnCoureurEstDessus() {
        Piege p = piege(TypePiege.TRAPPES, 20);
        Robot r = new Robot(7);
        for (int i = 0; i < 500; i++) {
            assertEquals(-1, r.choisir(List.of(p), new boolean[]{true}, List.of(19.0, 10.0)), "avant la zone");
            assertEquals(-1, r.choisir(List.of(p), new boolean[]{false}, List.of(21.0)), "pas prêt");
        }
        int oui = 0;
        for (int i = 0; i < 1000; i++) {
            if (r.choisir(List.of(p), new boolean[]{true}, List.of(21.0)) == 0) {
                oui++;
            }
        }
        assertTrue(oui > 200 && oui < 500, "pas à tous les coups : " + oui);
    }

    // ═══ Réglages ═══

    @Test
    void manchesEtPiegeurs() {
        ReglagesDeathRun d = ReglagesDeathRun.defaut();
        assertEquals(1, d.manchesPour(1));
        assertEquals(3, d.manchesPour(3), "chacun son tour à 3");
        assertEquals(4, d.manchesPour(4));
        assertEquals(1, d.manchesPour(5));
        assertEquals(0, d.piegeursPour(1));
        assertEquals(1, d.piegeursPour(9));
        assertEquals(2, d.piegeursPour(10));
        assertTrue(d.voteOuvert());
        ReglagesDeathRun r = new ReglagesDeathRun(true, 2, 12, 3, 0, 300, 0, 100, true, true, CarteDeathRun.USINE,
                true, 400, 20);
        assertEquals(3, r.manchesPour(2));
        assertEquals(1, r.piegeursPour(12));
        assertFalse(r.voteOuvert());
    }

    /**
     * Sceptique : en « chacun son tour », qui part avant d'avoir été piégeur ne laisse pas une manche de trop (un autre
     * aurait été piégeur deux fois) ; jamais moins que le réglage, jamais plus que prévu.
     */
    @Test
    void chacunSonTourApresUnDepart() {
        ReglagesDeathRun d = ReglagesDeathRun.defaut(); // manches 1, chacun son tour jusqu'à 4
        assertEquals(4, d.manchesApresDeparts(4, 1, 3), "personne n'est parti");
        assertEquals(3, d.manchesApresDeparts(4, 2, 1), "le 4e est parti avant son tour");
        assertEquals(2, d.manchesApresDeparts(4, 2, 0), "tout le monde encore là a été piégeur");
        assertEquals(1, d.manchesApresDeparts(1, 1, 0));
        ReglagesDeathRun r = new ReglagesDeathRun(true, 2, 12, 5, 4, 300, 0, 100, true, true, null, true, 400, 20);
        assertEquals(5, r.manchesApresDeparts(5, 1, 0), "le réglage « manches » est gardé");
        assertEquals(5, r.manchesApresDeparts(5, 2, 9), "jamais plus que prévu");
    }

    @Test
    void lesPiegeursSAccordent() {
        assertEquals("Piégeur", PartieDeathRun.libellePiegeurs(1));
        assertEquals("Piégeurs", PartieDeathRun.libellePiegeurs(2));
    }

    // ═══ Cartes ═══

    @Test
    void lireLesCartes() {
        assertEquals(CarteDeathRun.TEMPLE, CarteDeathRun.lire("temple"));
        assertEquals(CarteDeathRun.TEMPLE, CarteDeathRun.lire("Le Temple du QG"));
        assertEquals(CarteDeathRun.USINE, CarteDeathRun.lire("l'usine"));
        assertEquals(CarteDeathRun.GLACE, CarteDeathRun.lire("Le Château de glace"));
        assertEquals(CarteDeathRun.GLACE, CarteDeathRun.lire("chateau"));
        assertNull(CarteDeathRun.lire("lune"));
        assertNull(CarteDeathRun.lire(null));
    }

    @Test
    void choisirEtDepouiller() {
        assertEquals(CarteDeathRun.USINE, CarteDeathRun.choisir(CarteDeathRun.TEMPLE, CarteDeathRun.USINE, 1));
        assertEquals(CarteDeathRun.TEMPLE, CarteDeathRun.choisir(CarteDeathRun.TEMPLE, null, 1));
        Set<CarteDeathRun> vues = new HashSet<>();
        for (long g = 0; g < 100; g++) {
            vues.add(CarteDeathRun.choisir(null, null, g));
        }
        assertEquals(3, vues.size());
        Map<UUID, CarteDeathRun> votes = new HashMap<>();
        assertNull(CarteDeathRun.depouiller(votes, 1));
        votes.put(new UUID(0, 1), CarteDeathRun.GLACE);
        votes.put(new UUID(0, 2), CarteDeathRun.GLACE);
        votes.put(new UUID(0, 3), CarteDeathRun.TEMPLE);
        assertEquals(CarteDeathRun.GLACE, CarteDeathRun.depouiller(votes, 1));
    }
}
