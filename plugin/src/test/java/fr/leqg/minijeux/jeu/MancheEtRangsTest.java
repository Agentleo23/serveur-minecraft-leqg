package fr.leqg.minijeux.jeu;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ce que le Spleef a ajouté au cadre : rangs partagés quand on tombe ensemble, retour en jeu à chaque manche,
 * partie lancée par un admin avec moins de joueurs, phrase de fin propre au jeu.
 */
class MancheEtRangsTest {

    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);

    @Test
    void ceuxQuiTombentAuMemePassageOntLeMemeRang() {
        Rangs r = new Rangs();
        assertEquals(1, r.elimination(10), "le premier éliminé");
        assertEquals(2, r.elimination(11));
        assertEquals(2, r.elimination(11), "même passage de la boucle : même rang");
        assertEquals(3, r.depart(), "un abandon prend un rang à part");
        assertEquals(4, r.elimination(12));
        assertEquals(5, r.elimination(11), "un passage plus ancien n'existe pas : nouveau rang");
    }

    @Test
    void deuxDerniersTombesEnsembleFinissentAEgalite() {
        Participant a = JoueursDeTest.p(A, "Alice", 0);
        Participant b = JoueursDeTest.p(B, "Bob", 1);
        Participant c = JoueursDeTest.p(C, "Chloé", 2);
        Rangs r = new Rangs();
        JoueursDeTest.eliminer(a, r.elimination(1));
        JoueursDeTest.eliminer(b, r.elimination(7));
        JoueursDeTest.eliminer(c, r.elimination(7));
        Classement.Resultat res = Classement.dernierDebout(List.of(a, b, c));
        assertTrue(res.egalite());
        assertEquals(List.of("Bob", "Chloé"), res.gagnants());
    }

    @Test
    void unJoueurEliminePeutRevenirPasUnJoueurParti() {
        Participant a = JoueursDeTest.p(A, "Alice", 0);
        Participant b = JoueursDeTest.p(B, "Bob", 1);
        JoueursDeTest.eliminer(a, 3);
        JoueursDeTest.partir(b, 4);
        JoueursDeTest.ranimer(a);
        JoueursDeTest.ranimer(b);
        assertTrue(a.enVie());
        assertEquals(0, a.rangElimination(), "nouvelle manche : plus de rang");
        assertEquals(Participant.Statut.PARTI, b.statut(), "un joueur parti ne revient jamais");
        a.ajouterScore(1);
        JoueursDeTest.ranimer(a);
        assertEquals(1, a.score(), "les points restent d'une manche à l'autre");
    }

    @Test
    void minimumDUnePartieLanceeParUnAdmin() {
        assertEquals(2, Rangs.minimum(2, 4), "assez de joueurs : le minimum du jeu");
        assertEquals(1, Rangs.minimum(2, 1), "seul : pour s'entraîner");
        assertEquals(1, Rangs.minimum(2, 0), "personne : annulée aussitôt (0 < 1)");
        assertEquals(1, Rangs.minimum(1, 5));
    }

    @Test
    void phraseDeFinDuJeu() {
        Classement.Resultat r = Classement.Resultat.sansGagnant("Entraînement terminé");
        assertEquals(List.of(), r.gagnants());
        assertFalse(r.egalite());
        assertEquals("Entraînement terminé", r.phrase());
        assertNull(Classement.Resultat.aucun().texte());
        assertEquals("Personne ne gagne cette fois.", Classement.Resultat.aucun().phrase());
        assertEquals("Entraînement terminé.", Partie.phrase(r), "le point final dans le chat");
        assertEquals("Personne ne gagne cette fois.", Partie.phrase(Classement.Resultat.aucun()));
        assertEquals("Alice gagne !", Partie.phrase(new Classement.Resultat(List.of("Alice"), false)));
        Classement.Resultat w = new Classement.Resultat(List.of("Alice"), false, "ignoré");
        assertEquals("Alice gagne !", w.phrase(), "avec un gagnant, la phrase habituelle");
        List<String> names = new java.util.ArrayList<>(List.of("Alice"));
        Classement.Resultat copy = new Classement.Resultat(names, false);
        names.add("Bob");
        assertEquals(List.of("Alice"), copy.gagnants(), "liste copiée");
        assertThrows(UnsupportedOperationException.class, () -> copy.gagnants().add("Chloé"));
    }

    @Test
    void unAbandonEntreDeuxManchesNeCompteSansRienVouloirDire() {
        // contre-vérification du TNT Run : un joueur parti pendant les résultats d'une manche était annoncé
        // « Finb2 abandonne. 0 joueur en vie. » (entre deux manches, tout le monde est debout ou spectateur)
        assertEquals("<gray><white>Alice</white> abandonne. 2 joueurs en vie.", Partie.texteAbandon("Alice", false, 2));
        assertEquals("<gray><white>Alice</white> abandonne. 1 joueur en vie.", Partie.texteAbandon("Alice", false, 1));
        assertEquals("<gray><white>Alice</white> abandonne.", Partie.texteAbandon("Alice", true, 0));
    }
}
