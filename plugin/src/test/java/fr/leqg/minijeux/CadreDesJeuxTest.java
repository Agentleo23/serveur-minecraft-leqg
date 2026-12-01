package fr.leqg.minijeux;

import fr.leqg.minijeux.jeu.Classement;
import fr.leqg.minijeux.jeu.Cycle;
import fr.leqg.minijeux.jeu.Equipes;
import fr.leqg.minijeux.jeu.FileAttente;
import fr.leqg.minijeux.jeu.Participant;
import fr.leqg.minijeux.jeu.JoueursDeTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le cadre des mini-jeux avec une horloge factice : files d'attente, étapes d'une partie, équipes, gagnants. */
class CadreDesJeuxTest {

    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID D = new UUID(0, 4);

    // ── file d'attente ──

    @Test
    void fileDecompteAuMinimumRaccourciQuandPleineAnnuleSiQuelquUnPart() {
        FileAttente f = new FileAttente(2, 3, 30_000, 10_000);
        long t = 1_000_000;
        assertTrue(f.ajouter(A));
        assertFalse(f.ajouter(A), "une seule fois");
        assertNull(f.tick(t), "pas assez de joueurs : rien");
        f.ajouter(B);
        FileAttente.Debut d = assertInstanceOf(FileAttente.Debut.class, f.tick(t));
        assertEquals(30, d.secondes());
        assertNull(f.tick(t + 1000));
        assertEquals(29, f.secondes(t + 1000));
        f.ajouter(C); // pleine
        FileAttente.Raccourci r = assertInstanceOf(FileAttente.Raccourci.class, f.tick(t + 5000));
        assertEquals(10, r.secondes());
        f.retirer(C);
        f.retirer(B);
        FileAttente.Annule a = assertInstanceOf(FileAttente.Annule.class, f.tick(t + 6000));
        assertEquals(1, a.manque());
        assertFalse(f.enDecompte());
        assertEquals(-1, f.secondes(t + 6000));
    }

    @Test
    void fileLanceAvecLesPremiersArrives() {
        FileAttente f = new FileAttente(2, 3, 30_000, 10_000);
        long t = 0;
        f.ajouter(A);
        f.ajouter(B);
        f.tick(t);
        f.ajouter(C);
        f.ajouter(D); // un de trop : il attendra la suivante
        f.tick(t + 100);
        assertNull(f.tick(t + 9_000));
        FileAttente.Lancement l = assertInstanceOf(FileAttente.Lancement.class, f.tick(t + 10_200));
        assertEquals(List.of(A, B, C), l.joueurs());
        assertEquals(List.of(D), f.joueurs());
        assertNull(f.tick(t + 10_300), "seul, il attend");
    }

    @Test
    void filePleineDesLeDebut() {
        FileAttente f = new FileAttente(2, 2, 30_000, 10_000);
        f.ajouter(A);
        f.ajouter(B);
        FileAttente.Debut d = assertInstanceOf(FileAttente.Debut.class, f.tick(0));
        assertEquals(10, d.secondes(), "déjà pleine : le délai court");
        assertInstanceOf(FileAttente.Lancement.class, f.tick(10_000));
    }

    // ── étapes d'une partie ──

    @Test
    void cycleNormal() {
        Cycle c = new Cycle(0, 10_000, 60_000, 8_000);
        assertEquals(Cycle.Etat.PREPARATION, c.etat());
        assertFalse(c.tick(1000, 2, 2, 2, false));
        c.pret(2000);
        assertEquals(Cycle.Etat.ATTENTE, c.etat());
        assertEquals(10, c.secondesRestantes(2000));
        assertFalse(c.tick(5000, 2, 2, 2, false));
        assertTrue(c.tick(12_000, 2, 2, 2, false));
        assertEquals(Cycle.Etat.EN_COURS, c.etat());
        assertEquals(60, c.secondesRestantes(12_000));
        assertTrue(c.tick(20_000, 2, 1, 2, true), "le jeu a son gagnant");
        assertEquals(Cycle.Etat.FIN, c.etat());
        assertEquals(Cycle.Issue.GAGNANT, c.issue());
        assertFalse(c.tick(27_000, 2, 1, 2, true));
        assertTrue(c.tick(28_000, 2, 1, 2, true));
        assertEquals(Cycle.Etat.NETTOYAGE, c.etat());
    }

    @Test
    void cycleTempsEcoule() {
        Cycle c = new Cycle(0, 1000, 60_000, 8_000);
        c.pret(0);
        c.tick(1000, 3, 3, 2, false);
        assertEquals(Cycle.Etat.EN_COURS, c.etat());
        c.tick(61_000, 3, 3, 2, false);
        assertEquals(Cycle.Issue.TEMPS, c.issue());
    }

    @Test
    void cycleAnnuleSiQuelquUnPartPendantLAttente() {
        Cycle c = new Cycle(0, 10_000, 60_000, 8_000);
        c.pret(0);
        c.tick(3000, 1, 1, 2, false);
        assertEquals(Cycle.Etat.FIN, c.etat());
        assertEquals(Cycle.Issue.ANNULEE, c.issue());
    }

    @Test
    void cycleToutLeMondePart() {
        Cycle c = new Cycle(0, 1000, 0, 8_000);
        c.pret(0);
        c.tick(1000, 2, 2, 2, false);
        assertEquals(-1, c.secondesRestantes(1000), "sans limite de temps");
        c.tick(2000, 0, 0, 2, false);
        assertEquals(Cycle.Issue.DESERTEE, c.issue());
    }

    @Test
    void cyclePreparationTropLongue() {
        Cycle c = new Cycle(0, 1000, 0, 8_000);
        c.tick(31_000, 2, 2, 2, false);
        assertEquals(Cycle.Issue.ANNULEE, c.issue());
        Cycle d = new Cycle(0, 1000, 0, 8_000);
        d.arreter(5, Cycle.Issue.ARRETEE);
        assertEquals(Cycle.Etat.FIN, d.etat());
        d.arreter(6, Cycle.Issue.TEMPS);
        assertEquals(Cycle.Issue.ARRETEE, d.issue(), "une partie arrêtée le reste");
    }

    // ── équipes ──

    @Test
    void equipesEquilibrees() {
        List<List<String>> t = Equipes.repartir(List.of("a", "b", "c", "d", "e"), 2);
        assertEquals(List.of("a", "c", "e"), t.get(0));
        assertEquals(List.of("b", "d"), t.get(1));
        List<List<String>> four = Equipes.repartir(List.of("a", "b"), 4);
        assertEquals(4, four.size());
        assertEquals(List.of(), four.get(3));
        for (int n = 0; n < 12; n++) {
            List<String> players = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                players.add("p" + i);
            }
            for (int teams = 1; teams <= 4; teams++) {
                List<List<String>> r = Equipes.repartir(players, teams);
                int min = r.stream().mapToInt(List::size).min().orElse(0);
                int max = r.stream().mapToInt(List::size).max().orElse(0);
                assertTrue(max - min <= 1, n + " en " + teams);
                assertEquals(n, r.stream().mapToInt(List::size).sum());
            }
        }
    }

    // ── gagnants ──

    @Test
    void dernierDebout() {
        Participant a = JoueursDeTest.p(A, "Alice", 0);
        Participant b = JoueursDeTest.p(B, "Bob", 1);
        Participant c = JoueursDeTest.p(C, "Chloé", 2);
        List<Participant> all = List.of(a, b, c);
        assertNull(Classement.dernierDebout(all), "trois en vie : on continue");
        JoueursDeTest.eliminer(a, 1);
        assertNull(Classement.dernierDebout(all));
        JoueursDeTest.eliminer(b, 2);
        Classement.Resultat r = Classement.dernierDebout(all);
        assertEquals(List.of("Chloé"), r.gagnants());
        assertEquals("Chloé gagne !", r.phrase());
    }

    @Test
    void egaliteQuandLesDeuxDerniersTombentEnsemble() {
        Participant a = JoueursDeTest.p(A, "Alice", 0);
        Participant b = JoueursDeTest.p(B, "Bob", 1);
        Participant c = JoueursDeTest.p(C, "Chloé", 2);
        JoueursDeTest.eliminer(a, 1);
        JoueursDeTest.eliminer(b, 2);
        JoueursDeTest.eliminer(c, 2);
        Classement.Resultat r = Classement.dernierDebout(List.of(a, b, c));
        assertTrue(r.egalite());
        assertEquals("Égalité entre Bob et Chloé !", r.phrase());
    }

    @Test
    void personneSiToutLeMondeEstParti() {
        Participant a = JoueursDeTest.p(A, "Alice", 0);
        JoueursDeTest.partir(a, 1);
        Classement.Resultat r = Classement.dernierDebout(List.of(a));
        assertEquals(List.of(), r.gagnants());
        assertEquals("Personne ne gagne cette fois.", r.phrase());
    }

    @Test
    void meilleurScoreAvecEgalite() {
        Participant a = JoueursDeTest.p(A, "Alice", 0);
        Participant b = JoueursDeTest.p(B, "Bob", 1);
        Participant c = JoueursDeTest.p(C, "Chloé", 2);
        a.ajouterScore(5);
        b.ajouterScore(7);
        c.ajouterScore(7);
        assertEquals("Égalité entre Bob et Chloé !", Classement.meilleurScore(List.of(a, b, c)).phrase());
        JoueursDeTest.partir(c, 1);
        assertEquals("Bob gagne !", Classement.meilleurScore(List.of(a, b, c)).phrase());
    }

    @Test
    void textesAuPluriel() {
        assertEquals("Alice, Bob et Chloé", Classement.liste(List.of("Alice", "Bob", "Chloé")));
        assertEquals("Alice", Classement.liste(List.of("Alice")));
        assertEquals("1 joueur en vie", Classement.enVie(1));
        assertEquals("0 joueur en vie", Classement.enVie(0));
        assertEquals("3 joueurs en vie", Classement.enVie(3));
    }

    @Test
    void lancerSansPersonneDansLaFileRefuse() {
        String refus = MiniJeuxAdmin.refusLancer("bedwars", "BedWars", 0);
        String texte = fr.leqg.core.Msg.plain(fr.leqg.core.Msg.mm(refus));
        assertTrue(texte.startsWith("Personne n'attend dans la file de BedWars : rien à lancer."), texte);
        assertTrue(texte.contains("/leqg minijeux envoyer <joueur>"), texte);
        assertNull(MiniJeuxAdmin.refusLancer("bedwars", "BedWars", 1), "un joueur seul : entraînement");
        assertNull(MiniJeuxAdmin.refusLancer("essai", "Essai", 0), "le jeu d'essai (tests) se lance vide");
    }
}
