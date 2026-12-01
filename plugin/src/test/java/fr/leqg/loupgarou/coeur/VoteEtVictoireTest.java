package fr.leqg.loupgarou.coeur;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le vote (§ 5.6), le Maire (§ 5.5) et la victoire (§ 5.7). */
class VoteEtVictoireTest {

    private static Partie six() {
        return Partie.avec("Loup=loup-garou", "Voy=voyante", "Salva=salvateur", "Sorc=sorciere", "Chass=chasseur",
                "Vil=villageois");
    }

    private static Map<UUID, UUID> votes(Partie t, String... paires) {
        Map<UUID, UUID> m = new HashMap<>();
        for (String s : paires) {
            String[] kv = s.split(">");
            m.put(t.id(kv[0]), kv[1].equals("blanc") ? Vote.BLANC : t.id(kv[1]));
        }
        return m;
    }

    @Test
    void eliminationALaMajorite() {
        Partie t = six();
        Vote.Resultat r = Vote.compter(t.p, votes(t, "Voy>Loup", "Salva>Loup", "Loup>Voy"), t.tous(), null);
        assertEquals(Vote.Issue.ELIMINE, r.issue());
        assertEquals(t.id("Loup"), r.elimine());
        assertEquals(2, r.voix().get(t.id("Loup")));
    }

    @Test
    void seulsLesPresentsVotent() {
        Partie t = six();
        List<UUID> presents = List.of(t.id("Loup"), t.id("Voy"));
        Vote.Resultat r = Vote.compter(t.p, votes(t, "Voy>Loup", "Salva>Voy", "Sorc>Voy", "Loup>Voy"), presents, null);
        assertEquals(Vote.Issue.EGALITE, r.issue(), "Salva et Sorc ne sont pas à la mairie");
        assertFalse(Vote.peutVoter(t.p, t.id("Salva"), presents));
    }

    @Test
    void lesMortsNeVotentPasEtNeSontPasCibles() {
        Partie t = six();
        Morts.tuer(t.p, List.of(new Mort(t.id("Vil"), Cause.GRIFFE)), 1);
        Vote.Resultat r = Vote.compter(t.p, votes(t, "Vil>Loup", "Voy>Vil", "Salva>Loup"), t.tous(), null);
        assertEquals(t.id("Loup"), r.elimine());
        assertEquals(1, r.voix().get(t.id("Loup")));
    }

    @Test
    void blancEnTetePersonne() {
        Partie t = six();
        assertEquals(Vote.Issue.PERSONNE,
                Vote.compter(t.p, votes(t, "Voy>blanc", "Salva>blanc", "Loup>Voy"), t.tous(), null).issue());
        assertEquals(Vote.Issue.PERSONNE,
                Vote.compter(t.p, votes(t, "Voy>blanc", "Loup>Voy"), t.tous(), null).issue(), "blanc à égalité");
        assertEquals(Vote.Issue.PERSONNE, Vote.compter(t.p, Map.of(), t.tous(), null).issue(), "aucun vote");
    }

    @Test
    void voixDuMaireDouble() {
        Partie t = six();
        t.p.maire(t.id("Voy"));
        Vote.Resultat r = Vote.compter(t.p, votes(t, "Voy>Loup", "Loup>Voy"), t.tous(), null);
        assertEquals(t.id("Loup"), r.elimine());
        assertEquals(2, r.voix().get(t.id("Loup")));
        // sans l'option Maire, pas de voix double
        Partie s = Partie.avec(Mode.SIMPLE.options(500), "Loup=loup-garou", "Voy=voyante", "A=villageois",
                "B=villageois");
        s.p.maire(s.id("Voy"));
        assertEquals(Vote.Issue.EGALITE, Vote.compter(s.p, votes(s, "Voy>Loup", "Loup>Voy"), s.tous(), null).issue());
    }

    @Test
    void secondTourEntreLesExAequoSeulement() {
        Partie t = six();
        Vote.Resultat r = Vote.compter(t.p, votes(t, "Voy>Loup", "Salva>Vil", "Sorc>Vil", "Loup>Voy"),
                t.tous(), List.of(t.id("Loup"), t.id("Voy")));
        assertEquals(Vote.Issue.EGALITE, r.issue());
        assertEquals(Set.of(t.id("Loup"), t.id("Voy")), Set.copyOf(r.exaequo()));
    }

    @Test
    void egaliteBoucPuisMairePuisSecondTourPuisPersonne() {
        Partie b = Partie.avec("Loup=loup-garou", "Bouc=bouc", "A=villageois", "B=villageois", "C=villageois");
        b.p.maire(b.id("A"));
        assertEquals(Vote.Suite.BOUC, Vote.apresEgalite(b.p, false, false));
        assertEquals(List.of("Bouc"), b.noms(Vote.sacrifierBouc(b.p, 1)));
        assertEquals(Cause.BOUC, b.h("Bouc").causeMort());

        Partie t = six();
        t.p.maire(t.id("Voy"));
        assertEquals(Vote.Suite.MAIRE, Vote.apresEgalite(t.p, false, false));
        assertEquals(Vote.Suite.SECOND_TOUR, Vote.apresEgalite(t.p, false, true), "le Maire n'a pas tranché");
        assertEquals(Vote.Suite.PERSONNE, Vote.apresEgalite(t.p, true, true));
        t.p.maire(null);
        assertEquals(Vote.Suite.SECOND_TOUR, Vote.apresEgalite(t.p, false, false), "pas de Maire");
    }

    @Test
    void maireTrancheUneEgalite() {
        Partie t = six();
        t.p.maire(t.id("Voy"));
        Attente a = t.p.ajouterAttente(Attente.Type.TRANCHE, t.id("Voy"), List.of(t.id("Loup"), t.id("Vil")));
        List<Mort> m = Morts.decider(t.p, a, t.id("Loup"), new Random(1), 1);
        assertEquals(List.of("Loup"), t.noms(m));
        assertEquals(Cause.VOTE, t.h("Loup").causeMort());
        // un choix hors des ex aequo ne compte pas
        Attente a2 = t.p.ajouterAttente(Attente.Type.TRANCHE, t.id("Voy"), List.of(t.id("Sorc"), t.id("Vil")));
        assertTrue(Morts.decider(t.p, a2, t.id("Salva"), new Random(1), 1).isEmpty());
        assertTrue(t.vivant("Salva"));
    }

    @Test
    void idiotGracieUneFoisPuisPerdSonVote() {
        Partie t = Partie.avec("Loup=loup-garou", "Idiot=idiot", "A=villageois", "B=villageois", "C=villageois");
        Vote.Elimination e = Vote.eliminer(t.p, t.id("Idiot"), 1);
        assertTrue(e.gracie());
        assertTrue(e.morts().isEmpty());
        assertTrue(t.vivant("Idiot"));
        assertTrue(t.h("Idiot").revele());
        assertFalse(Vote.peutVoter(t.p, t.id("Idiot"), t.tous()));
        Vote.Resultat r = Vote.compter(t.p, votes(t, "Idiot>Loup"), t.tous(), null);
        assertEquals(Vote.Issue.PERSONNE, r.issue(), "son vote ne compte plus");
        Vote.Elimination e2 = Vote.eliminer(t.p, t.id("Idiot"), 2);
        assertFalse(e2.gracie());
        assertFalse(t.vivant("Idiot"), "la deuxième fois, il meurt");
    }

    @Test
    void idiotMairePerdSaFonction() {
        Partie t = Partie.avec("Loup=loup-garou", "Idiot=idiot", "A=villageois", "B=villageois", "C=villageois");
        t.p.maire(t.id("Idiot"));
        Vote.eliminer(t.p, t.id("Idiot"), 1);
        assertNull(t.p.maire());
        Attente a = t.p.attentes().getFirst();
        assertEquals(Attente.Type.SUCCESSEUR, a.type());
        assertFalse(a.choix().contains(t.id("Idiot")));
        Morts.decider(t.p, a, t.id("A"), new Random(1), 1);
        assertEquals(t.id("A"), t.p.maire());
    }

    @Test
    void boucRestreintLeVoteDuLendemain() {
        Partie t = Partie.avec("Loup=loup-garou", "Bouc=bouc", "A=villageois", "B=villageois", "C=villageois");
        Vote.sacrifierBouc(t.p, 1);
        Morts.deciderBouc(t.p, t.p.attentes().getFirst(), Set.of(t.id("A")));
        Vote.Resultat r = Vote.compter(t.p, votes(t, "A>Loup", "B>C", "C>B", "Loup>A"), t.tous(), null);
        assertEquals(t.id("Loup"), r.elimine(), "seul A vote");
    }

    @Test
    void electionDuMaire() {
        Partie t = six();
        UUID m = Vote.elireMaire(t.p, votes(t, "Voy>Sorc", "Salva>Sorc", "Loup>Voy", "Vil>blanc"), t.tous(),
                new Random(1));
        assertEquals(t.id("Sorc"), m);
        assertEquals(m, t.p.maire());
        // égalité : tirage au sort entre les ex aequo
        for (int seed = 0; seed < 20; seed++) {
            UUID x = Vote.elireMaire(t.p, votes(t, "Voy>Sorc", "Loup>Voy"), t.tous(), new Random(seed));
            assertTrue(x.equals(t.id("Sorc")) || x.equals(t.id("Voy")));
        }
        // aucune voix : un présent vivant
        UUID y = Vote.elireMaire(t.p, Map.of(), List.of(t.id("Vil")), new Random(3));
        assertEquals(t.id("Vil"), y);
    }

    // ── victoire ──

    @Test
    void villageGagneQuandLeDernierLoupMeurt() {
        Partie t = six();
        assertNull(Victoire.verifier(t.p));
        Morts.tuer(t.p, List.of(new Mort(t.id("Loup"), Cause.VOTE)), 1);
        assertEquals(PartieLG.Vainqueur.VILLAGE, Victoire.verifier(t.p));
    }

    @Test
    void loupsGagnentAEgaliteDeNombre() {
        Partie t = Partie.avec("L1=loup-garou", "L2=loup-garou", "A=villageois", "B=villageois", "C=voyante");
        assertNull(Victoire.verifier(t.p));
        Morts.tuer(t.p, List.of(new Mort(t.id("A"), Cause.GRIFFE)), 1);
        assertEquals(PartieLG.Vainqueur.LOUPS, Victoire.verifier(t.p), "2 loups contre 2");
    }

    @Test
    void victoireTotaleDesLoups() {
        Mode.Options o = new Mode.Options(true, false, true, true, 500);
        Partie t = Partie.avec(o, "L1=loup-garou", "A=villageois", "B=villageois", "C=voyante");
        Morts.tuer(t.p, List.of(new Mort(t.id("A"), Cause.GRIFFE), new Mort(t.id("B"), Cause.VOTE)), 1);
        assertNull(Victoire.verifier(t.p), "1 contre 1 : pas encore en victoire totale");
        Morts.tuer(t.p, List.of(new Mort(t.id("C"), Cause.GRIFFE)), 2);
        assertEquals(PartieLG.Vainqueur.LOUPS, Victoire.verifier(t.p));
    }

    @Test
    void amoureuxMixtesSeuls() {
        Partie t = Partie.avec("L1=loup-garou", "A=villageois", "B=villageois", "C=voyante");
        t.p.lierAmoureux(t.id("L1"), t.id("A"));
        assertTrue(t.p.coupleMixte());
        Morts.tuer(t.p, List.of(new Mort(t.id("B"), Cause.GRIFFE), new Mort(t.id("C"), Cause.VOTE)), 1);
        assertEquals(PartieLG.Vainqueur.AMOUREUX, Victoire.verifier(t.p));
    }

    @Test
    void personneSiToutLeMondeMeurt() {
        Partie t = Partie.avec("L1=loup-garou", "A=villageois", "B=villageois", "C=voyante");
        t.p.lierAmoureux(t.id("L1"), t.id("A"));
        Morts.tuer(t.p, List.of(new Mort(t.id("B"), Cause.GRIFFE), new Mort(t.id("C"), Cause.VOTE),
                new Mort(t.id("A"), Cause.POISON)), 1);
        assertEquals(PartieLG.Vainqueur.PERSONNE, Victoire.verifier(t.p));
    }

    @Test
    void villageMaudit() {
        Partie t = six();
        assertFalse(Victoire.maudit(t.p, 8, 8));
        assertTrue(Victoire.maudit(t.p, 9, 8));
        assertFalse(Victoire.maudit(t.p, 99, 0), "0 = pas de plafond");
    }
}
