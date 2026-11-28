package fr.leqg.progression;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Récompenses mises de côté et écran de mort : remises à la réapparition, quel que soit le temps passé sur cet écran,
 * jamais avant l'heure prévue à la connexion (après la transparence et l'accueil), jamais deux fois, jamais perdues.
 */
class RespawnDeliveryTest {

    private final UUID lina = UUID.randomUUID();
    private final UUID noe = UUID.randomUUID();

    @Test
    void longTimeOnTheDeathScreenThenRespawn() {
        RespawnDelivery d = new RespawnDelivery();
        d.joined(lina);
        d.dead(lina, 0); // à l'heure de la remise (5 s après la connexion) : écran de mort
        assertTrue(d.isWaiting(lina));
        // 3,5 minutes plus tard (les nouveaux essais toutes les 2 s sont finis) : il réapparaît
        assertEquals(0, d.respawned(lina), "remise maintenant, titre « Pendant ton absence »");
        assertNull(d.respawned(lina), "une seule fois");
        assertFalse(d.isWaiting(lina));
    }

    @Test
    void aNewcomerKeepsTheTitleOfHisShare() {
        RespawnDelivery d = new RespawnDelivery();
        d.dead(noe, 2); // nouveau venu, part de 2 Rites, mort juste après son arrivée
        assertEquals(2, d.respawned(noe), "titre « Ta part des Rites déjà accomplis »");
        d.dead(noe, -3);
        assertEquals(0, d.respawned(noe));
    }

    @Test
    void aRespawnBeforeTheDeliveryTimeGivesNothing() {
        // reconnecté sur l'écran de mort, il réapparaît au bout d'une seconde : la remise prévue à 5 s s'en charge
        // (après l'accueil), pas la réapparition
        RespawnDelivery d = new RespawnDelivery();
        d.joined(lina);
        assertNull(d.respawned(lina));
    }

    @Test
    void leavingOrADeliveryForgetsTheWait() {
        RespawnDelivery d = new RespawnDelivery();
        d.dead(lina, 0);
        d.forget(lina); // il quitte depuis l'écran de mort : ses récompenses attendent sa prochaine connexion
        assertNull(d.respawned(lina));
        d.dead(lina, 0);
        d.joined(lina); // nouvelle connexion : rien avant l'heure de la nouvelle remise
        assertNull(d.respawned(lina));
        d.dead(lina, 0);
        d.forget(lina); // remise faite par un nouvel essai, juste avant la réapparition
        assertNull(d.respawned(lina), "pas une seconde fois à la réapparition");
    }

    @Test
    void playersAreIndependent() {
        RespawnDelivery d = new RespawnDelivery();
        d.dead(lina, 0);
        d.dead(noe, 1);
        d.forget(lina);
        assertEquals(1, d.respawned(noe));
        assertNull(d.respawned(lina));
    }
}
