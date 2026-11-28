package fr.leqg.brume;

import fr.leqg.core.event.ChunkUnlockEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mise en scène d'une libération (annonce au tick suivant) : jamais après « leqg reset confirmer » (SPEC §3). */
class UnlockEffectsTest {

    @Test
    void unlocksAreStagedExceptTheStartZoneAndAfterAReset() {
        for (ChunkUnlockEvent.Cause cause : ChunkUnlockEvent.Cause.values()) {
            boolean start = cause == ChunkUnlockEvent.Cause.START;
            assertTrue(UnlockEffects.staged(cause, false) != start, cause + " : annoncé sauf la zone de départ");
            assertFalse(UnlockEffects.staged(cause, true),
                    cause + " : libéré juste avant la remise à zéro, rien n'est raconté après son annonce");
        }
    }
}
