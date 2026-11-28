package fr.leqg.social;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionBarGateTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void holdBlocksUntilExpiryThenFreesItself() {
        ActionBarGate g = new ActionBarGate();
        assertFalse(g.isHeld(a, 1000));
        g.hold(a, 1000, 2500);
        assertTrue(g.isHeld(a, 1000));
        assertTrue(g.isHeld(a, 3499));
        assertFalse(g.isHeld(b, 2000), "un autre joueur n'est pas concerné");
        assertFalse(g.isHeld(a, 3500));
        assertEquals(0, g.size(), "réservation expirée oubliée (pas de fuite)");
    }

    @Test
    void longestHoldWinsAndIsCapped() {
        ActionBarGate g = new ActionBarGate();
        g.hold(a, 0, 3000);
        g.hold(a, 100, 500); // plus courte : ne raccourcit pas
        assertTrue(g.isHeld(a, 2900));
        g.hold(b, 0, 60_000);
        assertFalse(g.isHeld(b, ActionBarGate.MAX_HOLD_MS), "plafond de 10 s");
        g.hold(a, 0, 0);
        g.hold(null, 0, 1000);
        g.release(a);
        assertFalse(g.isHeld(a, 10));
    }

    @Test
    void forgetAndClear() {
        ActionBarGate g = new ActionBarGate();
        g.hold(a, 0, 1000);
        g.hold(b, 0, 1000);
        g.forget(a);
        assertFalse(g.isHeld(a, 1));
        assertTrue(g.isHeld(b, 1));
        g.clear();
        assertEquals(0, g.size());
    }

    @Test
    void indicatorPolicy() {
        // jamais envoyé → tout de suite
        assertTrue(ActionBarGate.shouldSendIndicator(null, 0, "tout", 5000, false, 2000));
        // inchangé : seulement au rafraîchissement
        assertFalse(ActionBarGate.shouldSendIndicator("tout", 4000, "tout", 5000, false, 2000));
        assertTrue(ActionBarGate.shouldSendIndicator("tout", 3000, "tout", 5000, false, 2000));
        // quelqu'un parle : aussitôt
        assertTrue(ActionBarGate.shouldSendIndicator("tout", 4900, "tout|Bob", 5000, false, 2000));
        // barre réservée par un message plus important : jamais, même si le contenu change
        assertFalse(ActionBarGate.shouldSendIndicator("tout", 0, "tout|Bob", 5000, true, 2000));
        assertFalse(ActionBarGate.shouldSendIndicator(null, 0, "tout", 5000, true, 2000));
    }
}
