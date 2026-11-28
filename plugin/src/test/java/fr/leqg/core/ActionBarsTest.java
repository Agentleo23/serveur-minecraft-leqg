package fr.leqg.core;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionBarsTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void holdBlocksUntilExpiryThenFreesItself() {
        ActionBars g = new ActionBars();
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
        ActionBars g = new ActionBars();
        g.hold(a, 0, 3000);
        g.hold(a, 100, 500); // plus courte : ne raccourcit pas
        assertTrue(g.isHeld(a, 2900));
        g.hold(b, 0, 60_000);
        assertFalse(g.isHeld(b, ActionBars.MAX_HOLD_MS), "plafond de 10 s");
        g.hold(a, 0, 0);
        g.hold(null, 0, 1000);
        g.release(a);
        assertFalse(g.isHeld(a, 10));
        g.release(null);
        assertFalse(g.isHeld(null, 10), "joueur inconnu : jamais réservé");
    }

    @Test
    void defaultHoldKeepsAMessageReadableAtLeastTwoAndAHalfSeconds() {
        // Msg.actionBar réserve DEFAULT_HOLD_MS : l'indicateur d'écoute (vérifié toutes les 250 ms) ne revient
        // pas avant 2,5 s, mais revient avant que la barre vanilla (≈ 3 s) ne soit vide trop longtemps.
        assertTrue(ActionBars.DEFAULT_HOLD_MS >= 2500 && ActionBars.DEFAULT_HOLD_MS <= 3500);
        ActionBars g = new ActionBars();
        g.hold(a, 10_000, ActionBars.DEFAULT_HOLD_MS);
        for (long t = 10_000; t < 12_500; t += 250) {
            assertTrue(g.isHeld(a, t), "encore réservé à +" + (t - 10_000) + " ms");
        }
        // un nouveau message prolonge la réservation, un plus ancien ne la raccourcit pas
        g.hold(a, 12_000, ActionBars.DEFAULT_HOLD_MS);
        assertTrue(g.isHeld(a, 14_900));
        assertFalse(g.isHeld(a, 15_000));
    }

    @Test
    void forgetAndClear() {
        ActionBars g = new ActionBars();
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
        assertTrue(ActionBars.shouldSendIndicator(null, 0, "tout", 5000, false, 2000));
        // inchangé : seulement au rafraîchissement
        assertFalse(ActionBars.shouldSendIndicator("tout", 4000, "tout", 5000, false, 2000));
        assertTrue(ActionBars.shouldSendIndicator("tout", 3000, "tout", 5000, false, 2000));
        // quelqu'un parle : aussitôt
        assertTrue(ActionBars.shouldSendIndicator("tout", 4900, "tout|Bob", 5000, false, 2000));
        // barre réservée par un message plus important : jamais, même si le contenu change
        assertFalse(ActionBars.shouldSendIndicator("tout", 0, "tout|Bob", 5000, true, 2000));
        assertFalse(ActionBars.shouldSendIndicator(null, 0, "tout", 5000, true, 2000));
    }
}
