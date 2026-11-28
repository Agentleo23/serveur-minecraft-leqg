package fr.leqg.brume;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LogThrottleTest {

    @Test
    void premiereLigneToujoursEcrite() {
        LogThrottle t = new LogThrottle();
        assertEquals(0, t.pass("a:repousse", 1000, 1000));
    }

    @Test
    void lignesRapprocheesTuesPuisComptees() {
        LogThrottle t = new LogThrottle();
        assertEquals(0, t.pass("a:repousse", 0, 1000));
        // 20 refus par seconde pendant une seconde : tous tus
        for (int i = 1; i < 20; i++) {
            assertEquals(-1, t.pass("a:repousse", i * 50L, 1000));
        }
        // la ligne suivante dit combien ont été tues
        assertEquals(19, t.pass("a:repousse", 1000, 1000));
        assertEquals(-1, t.pass("a:repousse", 1500, 1000));
        assertEquals(1, t.pass("a:repousse", 2600, 1000));
    }

    @Test
    void clesIndependantes() {
        LogThrottle t = new LogThrottle();
        assertEquals(0, t.pass("a:repousse", 0, 1000));
        assertEquals(0, t.pass("b:repousse", 10, 1000));
        assertEquals(0, t.pass("a:bloc:casser", 20, 1000));
        assertEquals(-1, t.pass("a:repousse", 30, 1000));
    }

    @Test
    void oubliParJoueur() {
        LogThrottle t = new LogThrottle();
        t.pass("joueur1:repousse", 0, 1000);
        t.pass("joueur1:bloc:x", 0, 1000);
        t.pass("joueur2:repousse", 0, 1000);
        t.forget("joueur1");
        assertEquals(1, t.size());
        // après l'oubli, la première ligne repasse
        assertEquals(0, t.pass("joueur1:repousse", 10, 1000));
        t.clear();
        assertEquals(0, t.size());
    }

    @Test
    void intervalleNulLaisseToutPasser() {
        LogThrottle t = new LogThrottle();
        assertEquals(0, t.pass("k", 5, 0));
        assertEquals(0, t.pass("k", 5, 0));
    }
}
