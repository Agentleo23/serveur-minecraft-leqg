package fr.leqg.discord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Anti-rejeu et anti-force brute de l'API Discord (DISCORD.md § 2.3). */
class ProtectionsTest {

    private static final long DEBUT = 1_000_000_000L;

    @Test
    void horlogeAPlusOuMoinsSoixanteSecondes() {
        AntiRejeu a = new AntiRejeu(DEBUT);
        long now = DEBUT + 300_000;
        assertEquals(AntiRejeu.Verdict.OK, a.verifier(now - 60_000, "a", now));
        assertEquals(AntiRejeu.Verdict.OK, a.verifier(now + 60_000, "b", now));
        assertEquals(AntiRejeu.Verdict.HORLOGE, a.verifier(now - 60_001, "c", now));
        assertEquals(AntiRejeu.Verdict.HORLOGE, a.verifier(now + 120_000, "d", now));
    }

    @Test
    void requeteDAvantLeDemarrageDuModule() {
        AntiRejeu a = new AntiRejeu(DEBUT);
        // captée 5 s avant un redémarrage, rejouée juste après : les nonces vus ont été perdus, mais elle est refusée
        assertEquals(AntiRejeu.Verdict.AVANT_DEMARRAGE, a.verifier(DEBUT - 5_000, "x", DEBUT + 1_000));
        assertEquals(AntiRejeu.Verdict.OK, a.verifier(DEBUT + 500, "y", DEBUT + 1_000));
    }

    @Test
    void rejeuRefuseTantQueLeNonceEstGarde() {
        AntiRejeu a = new AntiRejeu(DEBUT);
        long now = DEBUT + 10_000;
        assertEquals(AntiRejeu.Verdict.OK, a.verifier(now, "n1", now));
        assertEquals(AntiRejeu.Verdict.REJEU, a.verifier(now, "n1", now + 1_000));
        assertEquals(AntiRejeu.Verdict.REJEU, a.verifier(now, "n1", now + 59_000));
        // au-delà de 120 s le nonce est oublié… mais la requête est de toute façon hors de la fenêtre de 60 s
        assertEquals(AntiRejeu.Verdict.HORLOGE, a.verifier(now, "n1", now + 121_000));
        assertEquals(1, a.taille());
    }

    @Test
    void auPlusDixMilleNonces() {
        AntiRejeu a = new AntiRejeu(DEBUT);
        long now = DEBUT + 10_000;
        for (int i = 0; i < AntiRejeu.MAX_NONCES; i++) {
            assertEquals(AntiRejeu.Verdict.OK, a.verifier(now, "n" + i, now));
        }
        assertEquals(AntiRejeu.Verdict.PLEIN, a.verifier(now, "encore", now));
        // 2 minutes plus tard, les anciens sont oubliés
        assertEquals(AntiRejeu.Verdict.OK, a.verifier(now + 121_000, "encore", now + 121_000));
        assertEquals(1, a.taille());
    }

    @Test
    void vingtEchecsEnUneMinuteBloquentDixMinutes() {
        AntiForceBrute b = new AntiForceBrute();
        long t = 5_000_000;
        for (int i = 1; i < AntiForceBrute.MAX_ECHECS; i++) {
            assertFalse(b.echec("1.2.3.4", t + i));
        }
        assertFalse(b.bloquee("1.2.3.4", t + 100));
        assertTrue(b.echec("1.2.3.4", t + 200), "le 20e échec bloque (et le dit une fois)");
        assertFalse(b.echec("1.2.3.4", t + 300), "déjà bloquée : on ne le redit pas");
        assertTrue(b.bloquee("1.2.3.4", t + 300));
        assertFalse(b.bloquee("5.6.7.8", t + 300), "les autres adresses passent");
        assertTrue(b.bloquee("1.2.3.4", t + 200 + AntiForceBrute.BLOCAGE_MS - 1));
        assertFalse(b.bloquee("1.2.3.4", t + 200 + AntiForceBrute.BLOCAGE_MS + 1));
        assertEquals(0, b.bloquees(t + 200 + AntiForceBrute.BLOCAGE_MS + 1).size());
    }

    @Test
    void echecsEspacesNeBloquentPas() {
        AntiForceBrute b = new AntiForceBrute();
        long t = 0;
        for (int i = 0; i < 100; i++) {
            t += 4_000; // 15 par minute
            assertFalse(b.echec("1.2.3.4", t));
        }
        assertFalse(b.bloquee("1.2.3.4", t));
    }

    @Test
    void debloquer() {
        AntiForceBrute b = new AntiForceBrute();
        for (int i = 0; i < AntiForceBrute.MAX_ECHECS; i++) {
            b.echec("1.2.3.4", 10 + i);
        }
        assertTrue(b.bloquee("1.2.3.4", 100));
        assertEquals(1, b.toutDebloquer(100));
        assertFalse(b.bloquee("1.2.3.4", 101));
    }
}
