package fr.leqg.core.moderation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * « /maintenance 1h redemarrer … » est passé à « leqg maintenance » (rester, redémarrer, arrêter) au lieu de lancer une
 * maintenance immédiate avec « redemarrer » pour raison.
 */
class MaintenanceChoixTest {

    private static boolean choix(String s) {
        return CommandesModeration.MaintenanceCommande.choixApresDuree(s.isEmpty() ? new String[0] : s.split(" "));
    }

    @Test
    void unChoixApresLaDureeEstPasseALeqgMaintenance() {
        assertTrue(choix("1h redemarrer"));
        assertTrue(choix("30m redemarrer mise à jour"));
        assertTrue(choix("indeterminee arreter 5m"));
        assertTrue(choix("2 heures arrêter"));
        assertTrue(choix("on 15m rester travaux"));
        assertTrue(choix("1h Redémarrer"));
        assertTrue(choix("redemarrer"), "sans durée : leqg maintenance explique qu'il faut une durée");
    }

    @Test
    void uneMaintenanceNormaleResteCommeAvant() {
        assertFalse(choix("30m mise à jour"));
        assertFalse(choix("1h"));
        assertFalse(choix("indeterminee"));
        assertFalse(choix(""));
        assertFalse(choix("on"));
        assertFalse(choix("2 heures test du redemarrage"), "le choix n'est lu que juste après la durée");
        assertFalse(choix("travaux sur le spawn"));
    }
}
