package fr.leqg.minijeux.jeux.defense;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La logique pure de la Défense du QG : vagues, siège, barricades, secours, pièces, boutique, cartes, réglages. */
class LogiqueDefenseTest {

    static final ReglagesDefense R = ReglagesDefense.defaut();

    // ── Vagues ──

    @Test
    void lesVaguesGrossissentAvecLeNumeroEtLesJoueurs() {
        for (int n = 1; n < 30; n++) {
            assertTrue(Vagues.nombre(n + 1, 2, ReglagesDefense.Difficulte.NORMALE)
                    > Vagues.nombre(n, 2, ReglagesDefense.Difficulte.NORMALE));
            assertTrue(Vagues.nombre(n, 4, ReglagesDefense.Difficulte.NORMALE)
                    > Vagues.nombre(n, 1, ReglagesDefense.Difficulte.NORMALE));
            assertTrue(Vagues.nombre(n, 3, ReglagesDefense.Difficulte.FACILE)
                    < Vagues.nombre(n, 3, ReglagesDefense.Difficulte.DIFFICILE));
        }
        assertEquals(3, Vagues.nombre(1, 1, ReglagesDefense.Difficulte.NORMALE)); // seul, trois zombies pour commencer
        assertTrue(Vagues.nombre(1, 8, ReglagesDefense.Difficulte.DIFFICILE) < 30);
    }

    @Test
    void lesPremieresVaguesNeSontQueDesZombies() {
        for (int j = 1; j <= 8; j++) {
            for (Monstre m : Vagues.composer(1, j, ReglagesDefense.Difficulte.NORMALE, 5)) {
                assertEquals(Monstre.ZOMBIE, m);
            }
            for (Monstre m : Vagues.composer(2, j, ReglagesDefense.Difficulte.NORMALE, 5)) {
                assertEquals(Monstre.ZOMBIE, m);
            }
        }
        List<Monstre> v12 = Vagues.composer(12, 4, ReglagesDefense.Difficulte.NORMALE, 9);
        assertEquals(Vagues.nombre(12, 4, ReglagesDefense.Difficulte.NORMALE), v12.size());
        Set<Monstre> sortes = EnumSet.noneOf(Monstre.class);
        sortes.addAll(v12);
        assertTrue(sortes.containsAll(List.of(Monstre.ZOMBIE, Monstre.SQUELETTE, Monstre.ARAIGNEE, Monstre.CREEPER,
                Monstre.COSTAUD)));
        assertEquals(Monstre.ZOMBIE, v12.get(0));
        assertEquals(Monstre.ZOMBIE, v12.get(1));
        for (Monstre m : v12) {
            assertFalse(m.boss());
        }
        // la même graine, les mêmes vagues
        assertEquals(v12, Vagues.composer(12, 4, ReglagesDefense.Difficulte.NORMALE, 9));
    }

    @Test
    void lesBoss() {
        assertNull(Vagues.boss(1, 15));
        assertNull(Vagues.boss(4, 15));
        assertEquals(Monstre.BRUTE, Vagues.boss(5, 15));
        assertEquals(Monstre.BOURREAU, Vagues.boss(10, 15));
        assertEquals(Monstre.ROI, Vagues.boss(15, 15));
        assertEquals(Monstre.ROI, Vagues.boss(7, 7));
        assertEquals(Monstre.BRUTE, Vagues.boss(15, 20));
        assertEquals(Monstre.ROI, Vagues.boss(15, 0));
        assertEquals(Monstre.ROI, Vagues.boss(30, 0));
        assertEquals(Monstre.BRUTE, Vagues.boss(25, 0));
        for (Monstre m : Monstre.values()) {
            assertTrue(m.degatsAuCoeur(1) > 0, m.name());
            assertTrue(m.degatsAuCoeur(15) <= 3, m.name() + " : jamais plus de 3 au cœur par coup");
            assertTrue(m.vie() > 0 && m.prime() > 0);
        }
    }

    @Test
    void forceDesMonstres() {
        assertTrue(Vagues.vie(Monstre.ZOMBIE, 10, 2, ReglagesDefense.Difficulte.NORMALE)
                > Vagues.vie(Monstre.ZOMBIE, 1, 2, ReglagesDefense.Difficulte.NORMALE));
        assertTrue(Vagues.vie(Monstre.BRUTE, 5, 6, ReglagesDefense.Difficulte.NORMALE)
                > Vagues.vie(Monstre.BRUTE, 5, 1, ReglagesDefense.Difficulte.NORMALE));
        assertTrue(Vagues.degats(Monstre.ZOMBIE, 1, ReglagesDefense.Difficulte.FACILE)
                < Vagues.degats(Monstre.ZOMBIE, 1, ReglagesDefense.Difficulte.DIFFICILE));
        assertEquals(0.0, Vagues.degats(Monstre.CREEPER, 5, ReglagesDefense.Difficulte.NORMALE));
        assertTrue(Vagues.vitesse(Monstre.ZOMBIE, 15) > Vagues.vitesse(Monstre.ZOMBIE, 1));
        assertEquals(16, Vagues.enMemeTemps(1, 40));
        assertEquals(40, Vagues.enMemeTemps(8, 40));
        assertEquals(58, Vagues.enMemeTemps(8, 500));
        assertTrue(Vagues.enMemeTemps(8, 500) <= Vagues.EN_MEME_TEMPS_MAX);
        assertEquals(4, Vagues.enMemeTemps(1, 0));
        assertEquals(400, Vagues.intervalleMs(40, 8));
        assertTrue(Vagues.intervalleMs(1, 1) > Vagues.intervalleMs(5, 1));
        assertEquals(30, Vagues.primeDeVague(1));
    }

    // ── Siège ──

    /** Joue une vague entière : chaque monstre qui apparaît meurt tout de suite. */
    private static int jouerVague(Siege s, long[] t) {
        int vus = 0;
        while (s.phase() == Siege.Phase.VAGUE && vus < 10_000) {
            t[0] += 250;
            Monstre b = s.bossAFaireVenir(t[0]);
            if (b != null) {
                s.mort(b);
                vus++;
            }
            Monstre m = s.aFaireApparaitre(t[0], 1000);
            if (m != null) {
                s.mort(m);
                vus++;
            }
            s.tick(t[0]);
        }
        return vus;
    }

    @Test
    void unePartieGagneeDeBoutEnBout() {
        ReglagesDefense r = new ReglagesDefense(true, 1, 8, 5, 10, 8, 100, 30, 3, 50, 40,
                ReglagesDefense.Difficulte.NORMALE, 100, null, true);
        long[] t = {1000};
        Siege s = new Siege(r, 2, 4, t[0]);
        assertEquals(Siege.Phase.PREPARATION, s.phase());
        assertEquals(10, s.secondesAvantVague(t[0]));
        List<Siege.Fait> faits = new ArrayList<>();
        while (s.phase() == Siege.Phase.PREPARATION) {
            t[0] += 250;
            faits.addAll(s.tick(t[0]));
        }
        // le décompte 5, 4, 3, 2, 1 puis la vague
        List<Integer> decompte = faits.stream().filter(f -> f.quoi() == Siege.Quoi.DECOMPTE).map(Siege.Fait::valeur).toList();
        assertEquals(List.of(5, 4, 3, 2, 1), decompte);
        assertEquals(Siege.Quoi.VAGUE, faits.getLast().quoi());
        assertEquals(1, s.vague());
        for (int v = 1; v <= 5; v++) {
            int total = s.total();
            assertEquals(total, s.restants());
            assertEquals(total, jouerVague(s, t));
            if (v < 5) {
                assertEquals(Siege.Phase.REPIT, s.phase());
                assertEquals(v, s.tenues());
                assertEquals(0, s.restants());
                while (s.phase() == Siege.Phase.REPIT) {
                    t[0] += 250;
                    s.tick(t[0]);
                }
            }
        }
        assertEquals(Siege.Phase.GAGNE, s.phase());
        assertTrue(s.fini());
        assertEquals(5, s.tenues());
        assertTrue(s.tues() > 20);
    }

    @Test
    void leBossTombeAuDebutDeSaVague() {
        ReglagesDefense r = new ReglagesDefense(true, 1, 8, 5, 0, 0, 100, 30, 3, 50, 40,
                ReglagesDefense.Difficulte.NORMALE, 100, null, true);
        long[] t = {0};
        Siege s = new Siege(r, 1, 1, 0);
        for (int v = 1; v <= 4; v++) {
            t[0] += 10;
            s.tick(t[0]);
            assertNull(s.bossDeLaVague());
            jouerVague(s, t);
            t[0] += 10;
            s.tick(t[0]);
        }
        t[0] += 10;
        s.tick(t[0]);
        assertEquals(5, s.vague());
        assertEquals(Monstre.ROI, s.bossDeLaVague());
        // annoncé : il sort de son antre dix secondes après le début de la vague
        assertTrue(s.bossAttendu());
        assertEquals(10, s.secondesAvantBoss(s.debutVague()));
        assertEquals(1, s.secondesAvantBoss(s.debutVague() + 9500));
        assertNull(s.bossAFaireVenir(s.debutVague() + 9000));
        assertEquals(Monstre.ROI, s.bossAFaireVenir(s.debutVague() + 10_000));
        assertFalse(s.bossAttendu());
        assertEquals(0, s.secondesAvantBoss(s.debutVague() + 10_000));
        assertNull(s.bossAFaireVenir(s.debutVague() + 11_000));
        // retiré (coincé) : il ressort de son antre
        s.retire(Monstre.ROI);
        assertEquals(Monstre.ROI, s.bossAFaireVenir(s.debutVague() + 12_000));
    }

    @Test
    void lesMonstresRetiresReviennentEtLaCapaciteEstRespectee() {
        long[] t = {0};
        Siege s = new Siege(R, 4, 3, 0);
        t[0] = 25_000;
        s.tick(t[0]);
        assertEquals(Siege.Phase.VAGUE, s.phase());
        int total = s.total();
        Monstre m = null;
        while (m == null) {
            t[0] += 100;
            m = s.aFaireApparaitre(t[0], 1);
        }
        assertNull(s.aFaireApparaitre(t[0] + 100_000, 1), "capacité de 1");
        s.retire(m);
        assertEquals(total, s.restants());
        assertEquals(0, s.enVie());
        int vus = jouerVague(s, t);
        assertEquals(total, vus);
    }

    @Test
    void leCoeurEtLaDefaite() {
        Siege s = new Siege(R, 2, 1, 0);
        assertEquals(150, s.coeur()); // 100 + 25 par joueur
        assertEquals(150, s.coeurMax());
        assertFalse(s.toucherCoeur(0));
        assertFalse(s.toucherCoeur(40));
        s.soignerCoeur(25);
        assertEquals(135, s.coeur());
        s.soignerCoeur(1000);
        assertEquals(150, s.coeur());
        assertTrue(s.toucherCoeur(150));
        assertEquals(Siege.Phase.PERDU, s.phase());
        assertFalse(s.toucherCoeur(5));
        assertTrue(s.tick(1_000_000).isEmpty());

        Siege s2 = new Siege(R, 2, 1, 0);
        s2.perdre();
        assertEquals(Siege.Phase.PERDU, s2.phase());
    }

    @Test
    void leCoeurSeRepareUnPeuEntreDeuxVagues() {
        ReglagesDefense r = new ReglagesDefense(true, 1, 8, 5, 0, 10, 100, 30, 3, 50, 40,
                ReglagesDefense.Difficulte.NORMALE, 100, null, true);
        long[] t = {0};
        Siege s = new Siege(r, 1, 1, 0);
        t[0] = 10;
        s.tick(t[0]);
        s.toucherCoeur(50);
        jouerVague(s, t);
        assertEquals(125 - 50 + 15, s.coeur()); // +15 à chaque répit
        // presser le répit : la vague arrive dans 3 s
        s.presser(t[0], 3);
        assertEquals(3, s.secondesAvantVague(t[0]));
        assertTrue(s.avanceeRepit(t[0]) > 0.6f);
    }

    @Test
    void sansFinLesVaguesContinuent() {
        ReglagesDefense r = new ReglagesDefense(true, 1, 8, 0, 0, 0, 100, 30, 3, 50, 40,
                ReglagesDefense.Difficulte.FACILE, 100, null, true);
        assertTrue(r.sansFin());
        long[] t = {0};
        Siege s = new Siege(r, 1, 1, 0);
        for (int v = 1; v <= 16; v++) {
            t[0] += 10;
            s.tick(t[0]);
            jouerVague(s, t);
            assertFalse(s.fini());
        }
        assertEquals(16, s.tenues());
        assertEquals(7200, r.dureeMaxSec());
    }

    // ── Barricades ──

    @Test
    void barricade() {
        Barricade b = new Barricade(6);
        assertTrue(b.entiere());
        assertFalse(b.ouverte());
        assertEquals(-1, b.reclouer());
        List<Integer> ordre = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            ordre.add(b.arracher());
        }
        assertEquals(List.of(5, 4, 3, 2, 1, 0), ordre);
        assertTrue(b.ouverte());
        assertEquals(-1, b.arracher());
        assertEquals(0, b.reclouer());
        assertEquals(1, b.reclouer());
        assertFalse(b.ouverte());
        assertEquals(4, b.toutReclouer());
        assertTrue(b.entiere());
    }

    // ── Secours ──

    @Test
    void aTerreReleveOuHorsJeu() {
        Secours s = new Secours(30_000, 3_000);
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertTrue(s.debout(a));
        assertTrue(s.tomber(a, 0));
        assertFalse(s.tomber(a, 10));
        assertTrue(s.aTerre(a));
        assertEquals(20_000, s.resteMs(a, 10_000));
        assertFalse(s.aider(a, true, 2000));
        assertTrue(s.progres(a) > 0.6f);
        assertFalse(s.aider(a, false, 250));
        assertEquals(0f, s.progres(a));
        assertFalse(s.aider(a, true, 2900));
        assertTrue(s.aider(a, true, 200));
        assertTrue(s.debout(a));

        s.tomber(b, 0);
        // une trousse (ou le relevé tout seul) en route : il attend, même après le temps à terre
        assertTrue(s.horsJeu(31_000, id -> id.equals(b)).isEmpty());
        assertTrue(s.aTerre(b));
        assertTrue(s.horsJeu(29_999).isEmpty());
        assertEquals(List.of(b), s.horsJeu(30_000));
        assertEquals(Secours.Etat.HORS_JEU, s.etat(b));
        assertFalse(s.aider(b, true, 10_000));
        assertEquals(List.of(b), s.pasDebout());
        assertEquals(1, s.debout(List.of(a, b)));
        s.relever(b);
        assertTrue(s.debout(b));
        s.sortir(a);
        assertEquals(Secours.Etat.HORS_JEU, s.etat(a));
        s.oublier(a);
        assertTrue(s.debout(a));
    }

    // ── Bourse ──

    @Test
    void piecesEtBilan() {
        Bourse b = new Bourse(50);
        UUID a = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        assertEquals(50, b.argent(a));
        b.coup(a);
        b.tue(a, Monstre.ZOMBIE);
        b.tue(a, Monstre.BRUTE);
        b.planche(c);
        b.planche(c);
        b.releve(c);
        assertEquals(50 + Bourse.PAR_COUP + Monstre.ZOMBIE.prime() + Monstre.BRUTE.prime(), b.argent(a));
        assertEquals(50 + 2 * Bourse.PAR_PLANCHE + Bourse.PAR_RELEVE, b.argent(c));
        assertFalse(b.payer(c, 10_000));
        assertTrue(b.payer(c, 100));
        assertEquals(100, b.fiche(c).depense());
        assertEquals(2, b.fiche(a).tues());
        assertEquals(1, b.fiche(a).boss());
        assertEquals(List.of(a), b.meilleurs("tues"));
        assertEquals(List.of(c), b.meilleurs("planches"));
        assertEquals(List.of(c), b.meilleurs("releves"));
        assertTrue(b.meilleurs("boss").contains(a));
    }

    // ── Boutique ──

    @Test
    void boutique() {
        Bourse b = new Bourse(0);
        UUID a = UUID.randomUUID();
        Boutique.Equipement e = new Boutique.Equipement();
        Set<Boutique.Bonus> hall = EnumSet.noneOf(Boutique.Bonus.class);
        assertEquals(Boutique.Verdict.PAS_ASSEZ, Boutique.acheter(Boutique.Article.EPEE_FER, e, b, a, hall, false, false, false));
        b.gagner(a, 5000);
        assertEquals(Boutique.Verdict.OK, Boutique.acheter(Boutique.Article.EPEE_FER, e, b, a, hall, false, false, false));
        assertEquals(2, e.epee());
        assertEquals(Boutique.Verdict.DEJA, Boutique.acheter(Boutique.Article.EPEE_FER, e, b, a, hall, false, false, false));
        assertEquals(Boutique.Verdict.FERME, Boutique.acheter(Boutique.Article.EPEE_DIAMANT, e, b, a, hall, false, false, false));
        assertEquals(Boutique.Verdict.INUTILE, Boutique.acheter(Boutique.Article.FLECHES, e, b, a, hall, false, false, false));
        assertEquals(Boutique.Verdict.OK, Boutique.acheter(Boutique.Article.ARC, e, b, a, hall, false, false, false));
        assertEquals(Boutique.Verdict.OK, Boutique.acheter(Boutique.Article.FLECHES, e, b, a, hall, false, false, false));
        assertEquals(Boutique.Verdict.OK, Boutique.acheter(Boutique.Article.FLECHES, e, b, a, hall, false, false, false));
        assertEquals(Boutique.Verdict.UN_SEUL, Boutique.acheter(Boutique.Article.GOLEM, e, b, a, hall, true, false, false));
        assertEquals(Boutique.Verdict.INUTILE, Boutique.acheter(Boutique.Article.COEUR, e, b, a, hall, false, true, false));
        assertEquals(Boutique.Verdict.INUTILE, Boutique.acheter(Boutique.Article.BARRICADES, e, b, a, hall, false, false, true));
        Set<Boutique.Bonus> tout = EnumSet.allOf(Boutique.Bonus.class);
        assertEquals(Boutique.Verdict.OK, Boutique.acheter(Boutique.Article.TROUSSE, e, b, a, tout, false, false, false));
        assertEquals(Boutique.Verdict.UN_SEUL, Boutique.acheter(Boutique.Article.TROUSSE, e, b, a, tout, false, false, false));
        assertTrue(e.trousse());
        e.utiliserTrousse();
        assertFalse(e.trousse());
        assertEquals(Boutique.Verdict.OK, Boutique.acheter(Boutique.Article.ARMURE_DIAMANT, e, b, a, tout, false, false, false));
        assertEquals(Boutique.Verdict.DEJA, Boutique.acheter(Boutique.Article.ARMURE_FER, e, b, a, tout, false, false, false));
        assertEquals(4, e.armure());
        int avant = b.argent(a);
        assertEquals(Boutique.Verdict.OK, Boutique.acheter(Boutique.Article.TRANCHANT_2, e, b, a, tout, false, false, false));
        assertEquals(Boutique.Verdict.DEJA, Boutique.acheter(Boutique.Article.TRANCHANT_1, e, b, a, tout, false, false, false));
        assertEquals(avant - Boutique.Article.TRANCHANT_2.prix(), b.argent(a));
        // chaque rayon a ses articles, chaque article un rayon
        int n = 0;
        for (Boutique.Rayon r : Boutique.Rayon.values()) {
            assertFalse(Boutique.rayon(r).isEmpty());
            n += Boutique.rayon(r).size();
        }
        assertEquals(Boutique.Article.values().length, n);
        assertTrue(Boutique.Article.values().length <= 28, "le menu tient en une page");
    }

    // ── Cartes et réglages ──

    @Test
    void cartesEtReglages() {
        assertEquals(CarteDefense.QG, CarteDefense.lire("qg"));
        assertEquals(CarteDefense.QG, CarteDefense.lire("Le QG assiégé"));
        assertEquals(CarteDefense.VILLAGE, CarteDefense.lire("village"));
        assertEquals(CarteDefense.BASE, CarteDefense.lire("neige"));
        assertEquals(CarteDefense.BASE, CarteDefense.lire("La Base enneigée"));
        assertNull(CarteDefense.lire("lune"));
        assertNull(CarteDefense.lire(null));
        assertEquals(CarteDefense.BASE, CarteDefense.choisir(CarteDefense.VILLAGE, CarteDefense.BASE, 3));
        assertEquals(CarteDefense.VILLAGE, CarteDefense.choisir(CarteDefense.VILLAGE, null, 3));
        assertEquals(CarteDefense.BASE, CarteDefense.choisir(null, CarteDefense.BASE, 3));
        assertNotNull(CarteDefense.choisir(null, null, 3));
        Map<String, CarteDefense> votes = new HashMap<>();
        votes.put("a", CarteDefense.BASE);
        votes.put("b", CarteDefense.BASE);
        votes.put("c", CarteDefense.QG);
        assertEquals(CarteDefense.BASE, CarteDefense.depouiller(votes, 1));
        assertNull(CarteDefense.depouiller(Map.of(), 1));
        for (CarteDefense c : CarteDefense.values()) {
            assertFalse(c.nom().isBlank());
            assertFalse(c.description().isBlank());
            assertFalse(c.lieu().isBlank());
        }

        assertEquals(ReglagesDefense.Difficulte.FACILE, ReglagesDefense.Difficulte.lire("Facile"));
        assertEquals(ReglagesDefense.Difficulte.NORMALE, ReglagesDefense.Difficulte.lire("normal"));
        assertEquals(ReglagesDefense.Difficulte.DIFFICILE, ReglagesDefense.Difficulte.lire("DIFFICILE"));
        assertNull(ReglagesDefense.Difficulte.lire("extrême"));
        assertEquals(750, R.prixPorte(750));
        assertEquals(380, new ReglagesDefense(true, 1, 8, 15, 25, 20, 100, 30, 3, 50, 40,
                ReglagesDefense.Difficulte.NORMALE, 50, null, true).prixPorte(750));
        assertEquals(10, new ReglagesDefense(true, 1, 8, 15, 25, 20, 100, 30, 3, 50, 40,
                ReglagesDefense.Difficulte.NORMALE, 0, null, true).prixPorte(750));
        assertTrue(R.voteOuvert());
        assertFalse(R.sansFin());
        assertTrue(R.dureeMaxSec() > 15 * 60);
    }

    // ── Retouches : des premières vagues qu'on apprend, des boss annoncés ──

    @Test
    void lesPremieresVaguesSontDouces() {
        // une seule entrée à la première vague, deux à la deuxième, toutes ensuite
        assertEquals(1, Vagues.entrees(1, 2));
        assertEquals(2, Vagues.entrees(2, 4));
        assertEquals(1, Vagues.entrees(2, 1));
        assertEquals(6, Vagues.entrees(3, 6));
        assertEquals(0, Vagues.entrees(1, 0));
        // 3 s par planche aux deux premières vagues, puis de moins en moins, jamais sous le monstre
        assertEquals(3000, Vagues.casseMs(Monstre.ZOMBIE, 1));
        assertEquals(3000, Vagues.casseMs(Monstre.ZOMBIE, 2));
        assertEquals(2800, Vagues.casseMs(Monstre.ZOMBIE, 3));
        assertEquals(Monstre.ZOMBIE.casseMs(), Vagues.casseMs(Monstre.ZOMBIE, 30));
        assertEquals(Monstre.ROI.casseMs(), Vagues.casseMs(Monstre.ROI, 15));
        // un point par coup jusqu'à la vague 5, le cœur n'est touché qu'une fois toutes les deux secondes
        assertEquals(1, Monstre.ZOMBIE.degatsAuCoeur(5));
        assertEquals(2, Monstre.ZOMBIE.degatsAuCoeur(6));
        assertEquals(3, Monstre.ROI.degatsAuCoeur(15));
        assertEquals(2000, Monstre.COUP_AU_COEUR_MS);
        // le cœur : 100 + 25 par joueur
        assertEquals(125, Siege.coeurMax(100, 1));
        assertEquals(300, Siege.coeurMax(100, 8));
        // les boss passent par les ouvertures (moins de trois blocs de haut)
        for (Monstre m : Monstre.values()) {
            assertTrue(m.taille() * 2.0 < 3.0, m.name());
        }
    }

    // ── Contre-vérification sceptique ──

    @Test
    void lesBossSAccordent() {
        assertEquals("La Brute est vaincue !", Monstre.BRUTE.vaincu());
        assertEquals("Le Bourreau est vaincu !", Monstre.BOURREAU.vaincu());
        assertEquals("Le Roi Squelette est vaincu !", Monstre.ROI.vaincu());
        assertEquals("Elle", Monstre.BRUTE.pronom());
        assertEquals("Il", Monstre.ROI.pronom());
        // au milieu d'une phrase : « dont la Brute », « Alice abat le Bourreau »
        assertEquals("la Brute", Monstre.BRUTE.nomDansLaPhrase());
        assertEquals("le Bourreau", Monstre.BOURREAU.nomDansLaPhrase());
        assertEquals("le Roi Squelette", Monstre.ROI.nomDansLaPhrase());
        assertEquals("Zombie", Monstre.ZOMBIE.nomDansLaPhrase());
    }

    @Test
    void ilTeManqueUnePiece() {
        // des pièces au départ réglables (49…) : « Il te manque 1 pièce. », jamais « 1 pièces »
        assertEquals("1 pièce", MenuBoutique.manque(1));
        assertEquals("40 pièces", MenuBoutique.manque(40));
        assertEquals("Il te manque 1 pièce.", MenuBoutique.raison(Boutique.Verdict.PAS_ASSEZ, Boutique.Article.POMME, 99));
        assertEquals("Il te manque 50 pièces.", MenuBoutique.raison(Boutique.Verdict.PAS_ASSEZ, Boutique.Article.POMME, 50));
    }

    @Test
    void unRavitaillementEntreDeuxFinsDeVague() {
        // pris pendant la préparation (ou un répit) : plus rien pendant la vague qui suit ; la caisse se remplit quand
        // cette vague est repoussée
        ReglagesDefense r = new ReglagesDefense(true, 1, 8, 5, 0, 5, 100, 30, 3, 50, 40,
                ReglagesDefense.Difficulte.NORMALE, 100, null, true);
        long[] t = {0};
        Siege s = new Siege(r, 1, 1, 0);
        assertEquals(Siege.Phase.PREPARATION, s.phase());
        assertEquals(0, s.tourDeRavitaillement());
        t[0] += 10;
        s.tick(t[0]);
        assertEquals(Siege.Phase.VAGUE, s.phase());
        assertEquals(0, s.tourDeRavitaillement()); // le même tour que la préparation
        jouerVague(s, t);
        assertEquals(Siege.Phase.REPIT, s.phase());
        assertEquals(1, s.tourDeRavitaillement()); // vague 1 repoussée : la caisse est pleine
        t[0] += 5_000;
        s.tick(t[0]);
        assertEquals(Siege.Phase.VAGUE, s.phase());
        assertEquals(2, s.vague());
        assertEquals(1, s.tourDeRavitaillement());
    }
}
