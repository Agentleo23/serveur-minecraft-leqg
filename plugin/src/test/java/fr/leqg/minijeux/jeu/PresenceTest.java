package fr.leqg.minijeux.jeu;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Qui une partie peut toucher, et à quelle partie appartient un joueur : le cas de deux parties en même temps (il quitte
 * la première, en rejoint une deuxième, puis rentre en survie ou se déconnecte pendant le compte à rebours) ne doit
 * jamais laisser la deuxième partie agir sur sa survie.
 */
class PresenceTest {

    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID D = new UUID(0, 4);

    /** Une partie réduite à ce que le module en lit : ses participants, ceux venus regarder, nettoyée ou non. */
    private static final class FaussePartie implements Presence.Inscrite {
        final String nom;
        final Map<UUID, Participant> participants = new LinkedHashMap<>();
        final Set<UUID> visiteurs = new HashSet<>();
        boolean nettoyee;
        int rang;

        FaussePartie(String nom, UUID... joueurs) {
            this.nom = nom;
            int n = 0;
            for (UUID id : joueurs) {
                participants.put(id, JoueursDeTest.p(id, "J" + id.getLeastSignificantBits(), n++));
            }
        }

        @Override
        public boolean nettoyee() {
            return nettoyee;
        }

        @Override
        public boolean actif(UUID id) {
            return Presence.actif(participants.get(id), visiteurs.contains(id));
        }

        /** Comme {@code Partie.quitter} : un spectateur cesse de regarder, un participant part (abandon). */
        void quitter(UUID id) {
            if (visiteurs.remove(id)) {
                return;
            }
            Participant p = participants.get(id);
            if (p != null && p.statut() != Participant.Statut.PARTI) {
                JoueursDeTest.partir(p, ++rang);
            }
        }

        @Override
        public String toString() {
            return nom;
        }
    }

    // ── où est le joueur ──

    @Test
    void seulUnJoueurVraimentDansLAreneEstTouche() {
        assertEquals(Presence.Ou.ICI, Presence.ou(true, true, true, true, false, false));
        // rentré en survie : autre monde, hors des mini-jeux, plus de marqueur
        assertEquals(Presence.Ou.AILLEURS, Presence.ou(true, false, false, false, false, false));
        // dans un autre monde des mini-jeux (le salon, une autre arène)
        assertEquals(Presence.Ou.AILLEURS, Presence.ou(true, false, true, true, false, false));
        // dans le bon monde mais sans coffre (anomalie : le contrôle des coffres s'en charge, la partie n'y touche pas)
        assertEquals(Presence.Ou.AILLEURS, Presence.ou(true, true, true, false, false, false));
        // coffre en quarantaine
        assertEquals(Presence.Ou.AILLEURS, Presence.ou(true, true, true, true, true, false));
        // hors ligne
        assertEquals(Presence.Ou.AILLEURS, Presence.ou(false, true, true, true, false, false));
        // monde de survie qui se dirait « dans ce monde » (impossible, mais jamais touché)
        assertEquals(Presence.Ou.AILLEURS, Presence.ou(true, true, false, true, false, false));
    }

    @Test
    void enPleinPassageOnAttendSansToucher() {
        assertEquals(Presence.Ou.EN_PASSAGE, Presence.ou(true, true, true, true, false, true));
        assertEquals(Presence.Ou.EN_PASSAGE, Presence.ou(true, false, false, false, false, true));
        assertEquals(Presence.Ou.AILLEURS, Presence.ou(false, true, true, true, false, true), "hors ligne : abandon");
    }

    @Test
    void toutesLesCombinaisonsSansLesCinqConditionsNeSontJamaisIci() {
        for (int bits = 0; bits < 64; bits++) {
            boolean enLigne = (bits & 1) != 0;
            boolean monde = (bits & 2) != 0;
            boolean mj = (bits & 4) != 0;
            boolean marque = (bits & 8) != 0;
            boolean quarantaine = (bits & 16) != 0;
            boolean passage = (bits & 32) != 0;
            boolean ici = Presence.ou(enLigne, monde, mj, marque, quarantaine, passage) == Presence.Ou.ICI;
            assertEquals(enLigne && monde && mj && marque && !quarantaine && !passage, ici, "combinaison " + bits);
        }
    }

    // ── à quelle partie appartient-il ──

    @Test
    void unJoueurPartiNeFaitPlusPartieDeLaPartie() {
        Participant p = JoueursDeTest.p(A, "Alice", 0);
        assertTrue(Presence.actif(p, false));
        JoueursDeTest.eliminer(p, 1);
        assertTrue(Presence.actif(p, false), "éliminé : il regarde la fin, il est encore de la partie");
        JoueursDeTest.partir(p, 2);
        assertFalse(Presence.actif(p, false), "parti : plus jamais");
        assertTrue(Presence.actif(p, true), "revenu regarder");
        assertTrue(Presence.actif(null, true));
        assertFalse(Presence.actif(null, false));
    }

    @Test
    void deuxPartiesQuitteLaPremiereRejointLaDeuxiemePuisRentreEnSurvie() {
        FaussePartie p1 = new FaussePartie("spleef_1", A, B, C);
        List<FaussePartie> parties = List.of(p1);
        assertSame(p1, Presence.partieDe(parties, A));
        // /qg quitter : il quitte la partie 1 (qui continue) pour le salon
        Presence.partiesDe(parties, A).forEach(x -> x.quitter(A));
        assertNull(Presence.partieDe(parties, A), "au salon : dans aucune partie");
        // il rejoint une deuxième partie
        FaussePartie p2 = new FaussePartie("spleef_2", A, D);
        parties = List.of(p1, p2);
        assertSame(p2, Presence.partieDe(parties, A), "la partie 2, pas la partie 1 qu'il a quittée");
        assertEquals(List.of(p2), Presence.partiesDe(parties, A));
        // /survie (ou déconnexion) pendant le compte à rebours de la partie 2 : il quitte la partie 2
        Presence.partiesDe(parties, A).forEach(x -> x.quitter(A));
        assertEquals(Participant.Statut.PARTI, p1.participants.get(A).statut());
        assertEquals(Participant.Statut.PARTI, p2.participants.get(A).statut(), "la partie 2 ne le compte plus");
        assertNull(Presence.partieDe(parties, A));
        assertTrue(Presence.partiesDe(parties, A).isEmpty());
        // les autres ne bougent pas
        assertSame(p1, Presence.partieDe(parties, B));
        assertSame(p2, Presence.partieDe(parties, D));
        assertEquals(Participant.Statut.EN_VIE, p2.participants.get(D).statut());
    }

    @Test
    void quitterQuitteToutesLesPartiesOuIlEstEncore() {
        // spectateur d'une partie et participant d'une autre (cas d'un ancien passage raté) : il les quitte toutes
        FaussePartie p1 = new FaussePartie("spleef_1", B, C);
        p1.visiteurs.add(A);
        FaussePartie p2 = new FaussePartie("spleef_2", A, D);
        List<FaussePartie> parties = List.of(p1, p2);
        assertEquals(List.of(p1, p2), Presence.partiesDe(parties, A));
        Presence.partiesDe(parties, A).forEach(x -> x.quitter(A));
        assertFalse(p1.actif(A));
        assertFalse(p2.actif(A));
        assertNull(Presence.partieDe(parties, A));
    }

    @Test
    void unePartieNettoyeeNeCompteJamais() {
        FaussePartie p1 = new FaussePartie("spleef_1", A, B);
        FaussePartie p2 = new FaussePartie("spleef_2", A, C);
        p1.nettoyee = true;
        List<FaussePartie> parties = List.of(p1, p2);
        assertSame(p2, Presence.partieDe(parties, A));
        assertEquals(List.of(p2), Presence.partiesDe(parties, A));
        p2.nettoyee = true;
        assertNull(Presence.partieDe(parties, A));
    }
}
