package fr.leqg.minijeux.jeux.meurtre;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnqueteTest {

    static Map<UUID, String> joueurs(int n) {
        Map<UUID, String> m = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            m.put(new UUID(7, i), "J" + i);
        }
        return m;
    }

    static UUID avec(Enquete e, Role r) {
        return e.roles().entrySet().stream().filter(x -> x.getValue() == r).findFirst().orElseThrow().getKey();
    }

    static List<UUID> tous(Enquete e, Role r) {
        return e.roles().entrySet().stream().filter(x -> x.getValue() == r).map(Map.Entry::getKey).toList();
    }

    @Test
    void unMeurtrierUnDetectiveEtDesInnocents() {
        for (int n = 2; n <= 16; n++) {
            Enquete e = new Enquete(joueurs(n), n * 31L, false, 10);
            assertEquals(1, tous(e, Role.MEURTRIER).size());
            assertEquals(1, tous(e, Role.DETECTIVE).size());
            assertEquals(n - 2, tous(e, Role.INNOCENT).size());
            assertFalse(e.solo());
        }
    }

    @Test
    void deuxMeurtriersSiDemande() {
        Enquete e = new Enquete(joueurs(12), 5, true, 10);
        assertEquals(2, tous(e, Role.MEURTRIER).size());
        assertEquals(1, tous(e, Role.DETECTIVE).size());
        assertEquals("Les meurtriers", e.leMeurtrier());
        // jamais à moins de 4
        Enquete petit = new Enquete(joueurs(3), 5, true, 10);
        assertEquals(1, tous(petit, Role.MEURTRIER).size());
    }

    @Test
    void lesRolesDependentDeLaGraineEtTournent() {
        Map<UUID, String> j = joueurs(6);
        assertEquals(new Enquete(j, 42, false, 10).roles(), new Enquete(j, 42, false, 10).roles());
        java.util.Set<UUID> meurtriers = new java.util.HashSet<>();
        for (long g = 0; g < 60; g++) {
            meurtriers.add(avec(new Enquete(j, g, false, 10), Role.MEURTRIER));
        }
        assertEquals(6, meurtriers.size(), "chacun peut être le meurtrier");
        // l'ordre d'affichage est celui des joueurs, pas celui du tirage
        assertEquals(List.copyOf(j.keySet()), List.copyOf(new Enquete(j, 9, false, 10).roles().keySet()));
    }

    @Test
    void entrainementSeul() {
        Enquete e = new Enquete(joueurs(1), 1, false, 10);
        assertTrue(e.solo());
        UUID id = e.roles().keySet().iterator().next();
        assertEquals(Role.DETECTIVE, e.role(id));
        assertEquals(Enquete.Victoire.AUCUNE, e.juger(false));
        assertFalse(e.finie());
        assertEquals(Enquete.Victoire.AUCUNE, e.juger(true));
        assertEquals(Enquete.Raison.ENTRAINEMENT, e.raison());
        assertTrue(e.gagnants().isEmpty());
        assertEquals("Entraînement terminé", e.phraseVictoire());
    }

    @Test
    void leMeurtrierTueToutLeMonde() {
        Enquete e = new Enquete(joueurs(5), 3, false, 10);
        e.armer();
        UUID m = avec(e, Role.MEURTRIER);
        UUID d = avec(e, Role.DETECTIVE);
        assertEquals(Enquete.Arc.DETECTIVE, e.arc(d));
        long t = 0;
        for (UUID id : List.copyOf(e.innocentsEnVie())) {
            Enquete.Coup c = e.poignarder(m, id, Enquete.Arme.EPEE, t++);
            assertEquals(List.of(id), c.morts());
            assertEquals(id.equals(d) ? d : null, c.arcTombe());
            if (e.innocentsVivants() > 0) {
                assertEquals(Enquete.Victoire.AUCUNE, e.juger(false));
            }
        }
        assertEquals(Enquete.Victoire.MEURTRIER, e.juger(false));
        assertEquals(Enquete.Raison.PLUS_D_INNOCENT, e.raison());
        assertEquals(List.of(e.nom(m)), e.gagnants());
        assertEquals(4, e.meurtres(m));
        assertEquals("Le meurtrier gagne !", e.phraseVictoire());
        assertTrue(e.arcAuSol());
        // la partie est finie : plus rien ne se passe
        assertTrue(e.poignarder(m, d, Enquete.Arme.EPEE, 9).rien());
    }

    @Test
    void leDetectiveTueLeMeurtrierEtDevientLeHeros() {
        Enquete e = new Enquete(joueurs(5), 11, false, 10);
        e.armer();
        UUID m = avec(e, Role.MEURTRIER);
        UUID d = avec(e, Role.DETECTIVE);
        UUID i = avec(e, Role.INNOCENT);
        e.poignarder(m, i, Enquete.Arme.EPEE_LANCEE, 1);
        Enquete.Coup c = e.tirer(d, m, 2);
        assertEquals(List.of(m), c.morts());
        assertEquals(d, c.heros());
        assertFalse(c.bavure());
        assertEquals(Enquete.Victoire.INNOCENTS, e.juger(false));
        assertEquals(Enquete.Raison.MEURTRIER_TUE, e.raison());
        // tout le camp gagne, même l'innocent tué
        assertEquals(4, e.gagnants().size());
        assertTrue(e.gagne(i));
        assertFalse(e.gagne(m));
        assertTrue(e.explication().startsWith(e.nom(d) + " est le héros"), e.explication());
    }

    @Test
    void uneBavureTueAussiLeTireurEtFaitTomberLArc() {
        Enquete e = new Enquete(joueurs(6), 2, false, 10);
        e.armer();
        UUID d = avec(e, Role.DETECTIVE);
        List<UUID> inn = tous(e, Role.INNOCENT);
        Enquete.Coup c = e.tirer(d, inn.get(0), 5);
        assertTrue(c.bavure());
        assertEquals(List.of(inn.get(0), d), c.morts());
        assertEquals(d, c.arcTombe());
        assertTrue(e.arcAuSol());
        assertNull(e.porteurArcDetective());
        assertEquals(Enquete.Victoire.AUCUNE, e.juger(false));
        // un innocent ramasse l'arc ; pas le meurtrier
        UUID m = avec(e, Role.MEURTRIER);
        assertFalse(e.peutRamasserArc(m));
        assertTrue(e.ramasserArc(inn.get(1)));
        assertFalse(e.arcAuSol());
        assertEquals(inn.get(1), e.porteurArcDetective());
        assertFalse(e.ramasserArc(inn.get(2)));
        // le journal note la bavure
        assertTrue(e.journal().getFirst().bavure());
    }

    @Test
    void sansArcOnNeTirePasEtLeMeurtrierNonPlus() {
        Enquete e = new Enquete(joueurs(4), 8, false, 10);
        e.armer();
        UUID m = avec(e, Role.MEURTRIER);
        UUID i = avec(e, Role.INNOCENT);
        assertTrue(e.tirer(i, m, 1).rien());
        assertTrue(e.tirer(m, i, 1).rien());
        // et un innocent ne poignarde pas
        assertTrue(e.poignarder(i, m, Enquete.Arme.EPEE, 1).rien());
    }

    @Test
    void lOrDonneUnArc() {
        Enquete e = new Enquete(joueurs(5), 4, false, 3);
        e.armer();
        UUID i = avec(e, Role.INNOCENT);
        UUID m = avec(e, Role.MEURTRIER);
        UUID d = avec(e, Role.DETECTIVE);
        assertFalse(e.ramasserOr(i).arcGagne());
        assertFalse(e.ramasserOr(i).arcGagne());
        Enquete.Lingot l = e.ramasserOr(i);
        assertTrue(l.arcGagne());
        assertEquals(0, l.or());
        assertEquals(Enquete.Arc.OR, e.arc(i));
        // le meurtrier ramasse sans rien gagner ; le détective garde son or
        for (int k = 0; k < 5; k++) {
            assertFalse(e.ramasserOr(m).arcGagne());
            assertFalse(e.ramasserOr(d).arcGagne());
        }
        assertEquals(5, e.or(m));
        assertEquals(3, e.orTotal(i));
        // l'arc de l'or ne tombe pas : il disparaît avec son porteur
        assertNull(e.poignarder(m, i, Enquete.Arme.EPEE, 3).arcTombe());
        assertFalse(e.arcAuSol());
    }

    @Test
    void leTempsDonneLaVictoireAuxInnocents() {
        Enquete e = new Enquete(joueurs(5), 6, false, 10);
        e.armer();
        UUID m = avec(e, Role.MEURTRIER);
        e.poignarder(m, avec(e, Role.INNOCENT), Enquete.Arme.EPEE, 1);
        assertEquals(Enquete.Victoire.INNOCENTS, e.juger(true));
        assertEquals(Enquete.Raison.TEMPS, e.raison());
        assertEquals("Le temps est écoulé : 3 innocents ont survécu.", e.explication());
        assertEquals("Les innocents ont tenu !", e.phraseVictoire());
    }

    @Test
    void leMeurtrierQuiPartFaitGagnerLesInnocents() {
        Enquete e = new Enquete(joueurs(4), 6, false, 10);
        e.armer();
        UUID m = avec(e, Role.MEURTRIER);
        assertNull(e.partir(m));
        assertEquals(Enquete.Victoire.INNOCENTS, e.juger(false));
        assertEquals(Enquete.Raison.MEURTRIER_PARTI, e.raison());
        assertEquals("Le meurtrier a quitté la partie.", e.explication());
        assertFalse(e.gagne(m));
        assertEquals(3, e.gagnants().size());
    }

    @Test
    void leDetectiveQuiPartLaisseTomberLArc() {
        Enquete e = new Enquete(joueurs(4), 6, false, 10);
        e.armer();
        UUID d = avec(e, Role.DETECTIVE);
        assertEquals(d, e.partir(d));
        assertTrue(e.arcAuSol());
        assertEquals(Enquete.Victoire.AUCUNE, e.juger(false));
        // partir deux fois ne change rien
        assertNull(e.partir(d));
        // il n'est pas parmi les gagnants
        UUID m = avec(e, Role.MEURTRIER);
        e.partir(m);
        e.juger(false);
        assertFalse(e.gagnants().contains(e.nom(d)));
    }

    @Test
    void unMortSansTueurCompteCommeMort() {
        Enquete e = new Enquete(joueurs(3), 6, false, 10);
        e.armer();
        UUID m = avec(e, Role.MEURTRIER);
        e.mortSansTueur(m);
        assertEquals(Enquete.Victoire.INNOCENTS, e.juger(false));
        assertEquals(Enquete.Raison.MEURTRIER_TUE, e.raison());
        assertEquals("Le meurtrier est hors d'état de nuire.", e.explication());
    }

    @Test
    void deuxMeurtriersIlFautLesTuerTousLesDeux() {
        Enquete e = new Enquete(joueurs(12), 13, true, 10);
        e.armer();
        List<UUID> ms = tous(e, Role.MEURTRIER);
        UUID d = avec(e, Role.DETECTIVE);
        // ils ne s'entretuent pas
        assertTrue(e.poignarder(ms.get(0), ms.get(1), Enquete.Arme.EPEE, 1).rien());
        e.tirer(d, ms.get(0), 2);
        assertEquals(Enquete.Victoire.AUCUNE, e.juger(false));
        e.tirer(d, ms.get(1), 3);
        assertEquals(Enquete.Victoire.INNOCENTS, e.juger(false));
        assertEquals(List.of(d, d), e.heros());
        assertTrue(e.explication().contains("les meurtriers sont hors d'état de nuire"), e.explication());
    }

    @Test
    void lesReglages() {
        ReglagesMeurtre r = ReglagesMeurtre.defaut();
        assertEquals(300 + 5 * 8, r.dureePartieSec(8));
        assertTrue(r.dureeMaxSec() > r.dureePartieSec(15) + r.armesApresSec());
        assertFalse(r.deuxMeurtriersA(15));
        ReglagesMeurtre deux = new ReglagesMeurtre(true, 3, 15, 300, 5, 10, 10, 3, true, 5, 4, 60, true, 12, null, true);
        assertTrue(deux.deuxMeurtriersA(12));
        assertFalse(deux.deuxMeurtriersA(11));
        assertTrue(r.voteOuvert());
    }

    @Test
    void lesCartesSeLisentEtSeVotent() {
        assertEquals(CarteMeurtre.MANOIR, CarteMeurtre.lire("manoir"));
        assertEquals(CarteMeurtre.TRAIN, CarteMeurtre.lire("le train de nuit"));
        assertEquals(CarteMeurtre.BASE, CarteMeurtre.lire("Base"));
        assertNull(CarteMeurtre.lire("lune"));
        assertEquals(CarteMeurtre.TRAIN, CarteMeurtre.choisir(CarteMeurtre.TRAIN, null, 1));
        assertEquals(CarteMeurtre.BASE, CarteMeurtre.choisir(null, CarteMeurtre.BASE, 1));
        assertNotNull(CarteMeurtre.choisir(null, null, 1));
        Map<String, CarteMeurtre> votes = new HashMap<>();
        votes.put("a", CarteMeurtre.MANOIR);
        votes.put("b", CarteMeurtre.MANOIR);
        votes.put("c", CarteMeurtre.TRAIN);
        assertEquals(CarteMeurtre.MANOIR, CarteMeurtre.depouiller(votes, 3));
        assertNull(CarteMeurtre.depouiller(Map.of(), 3));
    }
}
