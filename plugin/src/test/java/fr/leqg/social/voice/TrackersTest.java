package fr.leqg.social.voice;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Suivi des transmissions (bips) et des joueurs qui parlent. */
class TrackersTest {

    private final UUID alice = new UUID(1, 1);
    private final UUID bob = new UUID(1, 2);
    private final UUID carol = new UUID(1, 3);

    @Test
    void transmission_ouvertureNouveauxAuditeursEtExpiration() {
        TransmissionTracker t = new TransmissionTracker();
        TransmissionTracker.Update u = t.onPacket(alice, 7, List.of(bob), 1000);
        assertTrue(u.started());
        assertEquals(List.of(bob), u.newReceivers(), "bip d'ouverture pour Bob");
        assertNull(u.previous());

        u = t.onPacket(alice, 7, List.of(bob), 1020);
        assertFalse(u.started());
        assertTrue(u.newReceivers().isEmpty(), "pas de second bip");

        u = t.onPacket(alice, 7, List.of(bob, carol), 1040);
        assertEquals(List.of(carol), u.newReceivers(), "Carol allume sa radio en cours de route");
        assertEquals(2, t.receiverCount(alice));

        assertTrue(t.expire(1300, 350).isEmpty(), "silence de 260 ms : toujours en cours");
        List<TransmissionTracker.Ended> ended = t.expire(1400, 350);
        assertEquals(1, ended.size());
        assertEquals(Set.of(bob, carol), ended.get(0).receivers(), "bip de fermeture pour les deux");
        assertEquals(7, ended.get(0).frequency());
        assertEquals(40, ended.get(0).durationMs());
        assertFalse(t.isActive(alice));
    }

    @Test
    void transmission_changementDeFrequenceEtFinExplicite() {
        TransmissionTracker t = new TransmissionTracker();
        t.onPacket(alice, 7, List.of(bob), 0);
        TransmissionTracker.Update u = t.onPacket(alice, 12, List.of(carol), 20);
        assertTrue(u.started(), "nouvelle transmission sur 12");
        assertNotNull(u.previous());
        assertEquals(7, u.previous().frequency());
        assertEquals(Set.of(bob), u.previous().receivers());
        assertEquals(List.of(carol), u.newReceivers());

        TransmissionTracker.Ended e = t.end(alice);
        assertNotNull(e);
        assertEquals(12, e.frequency());
        assertNull(t.end(alice), "déjà terminée");
        assertNull(t.end(bob), "jamais commencée");
    }

    @Test
    void transmission_sansAuditeurPuisUnArrive() {
        TransmissionTracker t = new TransmissionTracker();
        TransmissionTracker.Update u = t.onPacket(alice, 3, List.of(), 0);
        assertTrue(u.started());
        assertTrue(u.newReceivers().isEmpty());
        assertEquals(3, t.activeFrequencies().get(alice));
        u = t.onPacket(alice, 3, List.of(bob), 100);
        assertEquals(List.of(bob), u.newReceivers());
        t.clear();
        assertTrue(t.activeFrequencies().isEmpty());
    }

    @Test
    void parleurs_fenetreDe500ms() {
        SpeakerTracker s = new SpeakerTracker();
        assertTrue(s.current(0, 500).isEmpty());
        s.spoke(alice, 1000);
        s.spoke(bob, 1300);
        assertEquals(Set.of(alice, bob), s.current(1400, 500));
        assertEquals(Set.of(bob), s.current(1600, 500), "Alice s'est tue depuis 600 ms");
        s.stopped(bob);
        assertTrue(s.current(1600, 500).isEmpty(), "fin de parole explicite");
        s.prune(10_000, 5000);
        assertEquals(0, s.size(), "anciennes entrées purgées");
    }
}
