package fr.leqg.loupgarou.coeur;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le vote ouvert à la mairie (L4), les actions de la nuit gardées sur disque et les objets attendus de chacun. */
class ScrutinEtObjetsTest {

    private static Partie six() {
        return Partie.avec("Loup=loup-garou", "Voy=voyante", "Salva=salvateur", "Sorc=sorciere", "Chass=chasseur",
                "Vil=villageois");
    }

    @Test
    void voterChangerEtRefus() {
        Partie t = six();
        Scrutin s = new Scrutin(Scrutin.Type.VILLAGE, List.of(), 0, false);
        assertNull(s.voter(t.p, t.id("Voy"), t.id("Loup")));
        assertNull(s.voter(t.p, t.id("Voy"), t.id("Vil"))); // on peut changer d'avis
        assertEquals(1, s.votes().size());
        assertEquals(t.id("Vil"), s.votes().get(t.id("Voy")));
        assertNull(s.voter(t.p, t.id("Salva"), Vote.BLANC));
        Morts.tuer(t.p, List.of(new Mort(t.id("Chass"), Cause.GRIFFE)), 1);
        assertNotNull(s.voter(t.p, t.id("Chass"), t.id("Loup")), "un mort ne vote pas");
        assertNotNull(s.voter(t.p, t.id("Voy"), t.id("Chass")), "on ne vote pas pour un mort");
        t.p.attentes().forEach(a -> { });
    }

    @Test
    void maireSansBlancEtSecondTourLimite() {
        Partie t = six();
        Scrutin m = new Scrutin(Scrutin.Type.MAIRE, List.of(), 0, false);
        assertNotNull(m.voter(t.p, t.id("Voy"), Vote.BLANC));
        Scrutin s = new Scrutin(Scrutin.Type.SECOND_TOUR, List.of(t.id("Loup"), t.id("Vil")), 1234, true);
        assertNotNull(s.voter(t.p, t.id("Voy"), t.id("Sorc")));
        assertNull(s.voter(t.p, t.id("Voy"), t.id("Vil")));
        assertNull(s.voter(t.p, t.id("Sorc"), Vote.BLANC));
        assertEquals(List.of("Voy → Vil", "Sorc → blanc"), s.lignes(t.p));
    }

    @Test
    void boucRestreintLesVotantsDuVillageSeulement() {
        Partie t = six();
        t.p.votantsAutorises(Set.of(t.id("Voy")));
        Scrutin v = new Scrutin(Scrutin.Type.VILLAGE, List.of(), 0, false);
        assertNotNull(v.voter(t.p, t.id("Salva"), t.id("Loup")));
        assertNull(v.voter(t.p, t.id("Voy"), t.id("Loup")));
        Scrutin m = new Scrutin(Scrutin.Type.MAIRE, List.of(), 0, false);
        assertNull(m.voter(t.p, t.id("Salva"), t.id("Loup")));
    }

    @Test
    void idiotGracieNeVotePlus() {
        Partie t = Partie.avec("Loup=loup-garou", "Idiot=idiot", "A=villageois", "B=villageois");
        assertTrue(Vote.eliminer(t.p, t.id("Idiot"), 2).gracie());
        Scrutin v = new Scrutin(Scrutin.Type.VILLAGE, List.of(), 0, false);
        assertEquals("Tu n'as plus le droit de vote.", v.voter(t.p, t.id("Idiot"), t.id("Loup")));
    }

    @Test
    void scrutinEtNuitRelusDuDisque() {
        Partie t = six();
        Scrutin s = new Scrutin(Scrutin.Type.SECOND_TOUR, List.of(t.id("Loup"), t.id("Vil")), 5000, true);
        s.voter(t.p, t.id("Voy"), t.id("Loup"));
        s.voter(t.p, t.id("Salva"), Vote.BLANC);
        t.p.scrutin(s);
        t.p.nuit().griffer(t.id("Vil"), t.id("Loup"));
        assertTrue(t.p.nuit().faire("voyante"));
        assertFalse(t.p.nuit().faire("voyante"), "une seule fois par nuit");
        t.p.marque("cupidon", t.id("Voy").toString());
        PartieLG r = PartieLG.depuisMap(t.p.versMap());
        Scrutin rs = r.scrutin();
        assertNotNull(rs);
        assertEquals(Scrutin.Type.SECOND_TOUR, rs.type());
        assertEquals(List.of(t.id("Loup"), t.id("Vil")), rs.candidats());
        assertEquals(5000, rs.fin());
        assertTrue(rs.maireAPasse());
        assertEquals(Map.of(t.id("Voy"), t.id("Loup"), t.id("Salva"), Vote.BLANC), rs.votes());
        assertTrue(r.nuit().fait("voyante"));
        assertFalse(r.nuit().fait("salvateur"));
        assertEquals(t.id("Vil"), r.nuit().proie());
        assertEquals(t.id("Voy").toString(), r.marque("cupidon"));
        r.marque("cupidon", null);
        assertNull(r.marque("cupidon"));
    }

    @Test
    void objetsAttendusSelonLeRoleEtLEtat() {
        Partie t = Partie.avec("Loup=loup-garou", "Sorc=sorciere", "Chass=chasseur", "Cup=cupidon", "Vil=villageois");
        assertEquals(List.of(ObjetJeu.RADIO_VILLAGE, ObjetJeu.GRIFFES, ObjetJeu.RADIO_LOUPS), t.p.objetsAttendus(t.id("Loup")));
        assertEquals(List.of(ObjetJeu.RADIO_VILLAGE, ObjetJeu.POTION_VIE, ObjetJeu.POTION_MORT), t.p.objetsAttendus(t.id("Sorc")));
        t.h("Sorc").potionVie(false);
        assertEquals(List.of(ObjetJeu.RADIO_VILLAGE, ObjetJeu.POTION_MORT), t.p.objetsAttendus(t.id("Sorc")),
                "potion bue : elle disparaît");
        assertEquals(List.of(ObjetJeu.RADIO_VILLAGE, ObjetJeu.COEUR), t.p.objetsAttendus(t.id("Cup")));
        t.p.lierAmoureux(t.id("Vil"), t.id("Sorc"));
        assertEquals(List.of(ObjetJeu.RADIO_VILLAGE), t.p.objetsAttendus(t.id("Cup")), "amoureux liés : plus de cœur");
        // le Chasseur mort garde son arc le temps de son dernier tir, puis plus rien
        Morts.tuer(t.p, List.of(new Mort(t.id("Chass"), Cause.GRIFFE)), 1);
        assertEquals(List.of(ObjetJeu.ARC), t.p.objetsAttendus(t.id("Chass")));
        Attente a = t.p.attentes().getFirst();
        Morts.decider(t.p, a, null, new Random(1), 1);
        assertEquals(List.of(), t.p.objetsAttendus(t.id("Chass")));
        // /lg quitter, et une partie finie : plus rien
        t.h("Vil").partir();
        assertEquals(List.of(), t.p.objetsAttendus(t.id("Vil")));
        t.p.finir(PartieLG.Vainqueur.ARRET);
        assertEquals(List.of(), t.p.objetsAttendus(t.id("Loup")));
    }

    @Test
    void rienAvantLaDistribution() {
        PartieLG p = new PartieLG("x", java.util.UUID.randomUUID(), Mode.NORMAL, Mode.NORMAL.options(500), 0);
        java.util.UUID a = java.util.UUID.randomUUID();
        p.inscrire(a, "A");
        p.etat(PartieLG.Etat.ATTENTE_AUBE);
        assertEquals(List.of(), p.objetsAttendus(a));
    }
}
