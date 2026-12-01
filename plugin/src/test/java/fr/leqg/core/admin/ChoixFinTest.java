package fr.leqg.core.admin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lecture de « leqg maintenance … » et du choix de la fin de « leqg redemarrer … ». */
class ChoixFinTest {

    private static String[] a(String s) {
        return s.isEmpty() ? new String[0] : s.split(" ");
    }

    private static ChoixFin.Maintenance m(String s) {
        return ChoixFin.lireMaintenance(a(s));
    }

    private static ChoixFin.FinRedemarrage f(String s) {
        return ChoixFin.lireFin(a(s), 0);
    }

    // ── leqg maintenance ──

    @Test
    void dureeSeuleLeServeurResteAllume() {
        assertEquals(new ChoixFin.Maintenance(3600, ChoixFin.Action.RESTER, 60, ""), m("1h"));
        assertEquals(new ChoixFin.Maintenance(1800, ChoixFin.Action.RESTER, 60, "mise à jour"), m("30m mise à jour"));
        assertEquals(new ChoixFin.Maintenance(0, ChoixFin.Action.RESTER, 60, "travaux"), m("indeterminee travaux"));
        assertEquals(new ChoixFin.Maintenance(0, ChoixFin.Action.RESTER, 60, ""), m("indéterminée"));
        assertEquals(new ChoixFin.Maintenance(5400, ChoixFin.Action.RESTER, 60, ""), m("1h30"));
        assertEquals(new ChoixFin.Maintenance(7200, ChoixFin.Action.RESTER, 60, "test"), m("2 heures test"), "en deux mots");
        assertEquals(new ChoixFin.Maintenance(900, ChoixFin.Action.RESTER, 60, ""), m("on 15m"), "« on » comme /maintenance");
    }

    @Test
    void lesTroisActions() {
        assertEquals(ChoixFin.Action.RESTER, m("1h rester").action());
        assertEquals(ChoixFin.Action.RESTER, m("1h liste-blanche").action());
        assertEquals(ChoixFin.Action.REDEMARRER, m("1h redemarrer").action());
        assertEquals(ChoixFin.Action.REDEMARRER, m("1h Redémarrer").action());
        assertEquals(ChoixFin.Action.ARRETER, m("1h arreter").action());
        assertEquals(ChoixFin.Action.ARRETER, m("1h arrêter").action());
        assertEquals(ChoixFin.Action.ARRETER, m("1h arrêt").action());
        assertEquals(new ChoixFin.Maintenance(3600, ChoixFin.Action.REDEMARRER, 60, "mise à jour"),
                m("1h redemarrer mise à jour"));
        assertEquals("", m("1h rester").raison(), "le mot de l'action n'entre pas dans la raison");
    }

    @Test
    void compteARebours() {
        assertEquals(new ChoixFin.Maintenance(0, ChoixFin.Action.ARRETER, 300, ""), m("indeterminee arreter 5m"));
        assertEquals(new ChoixFin.Maintenance(3600, ChoixFin.Action.REDEMARRER, 30, "maj"), m("1h redemarrer 30s maj"));
        assertEquals(new ChoixFin.Maintenance(3600, ChoixFin.Action.REDEMARRER, 60, "2 joueurs"), m("1h redemarrer 2 joueurs"),
                "un nombre sans unité reste dans la raison");
        assertEquals(new ChoixFin.Maintenance(3600, ChoixFin.Action.RESTER, 60, "5m de pause"), m("1h rester 5m de pause"),
                "pas de compte à rebours pour « rester »");
        assertThrows(ChoixFin.Refus.class, () -> m("1h redemarrer 48h"), "24 heures au plus");
    }

    @Test
    void refusClairs() {
        ChoixFin.Refus r = assertThrows(ChoixFin.Refus.class, () -> m("arreter"));
        assertTrue(r.getMessage().contains("maintenance off"), "« arreter » sans durée : lever ? arrêter le serveur ? " + r.getMessage());
        ChoixFin.Refus r2 = assertThrows(ChoixFin.Refus.class, () -> m("bientot"));
        assertTrue(r2.getMessage().contains("Durée non comprise") && r2.getMessage().contains("bientot"), r2.getMessage());
        ChoixFin.Refus r3 = assertThrows(ChoixFin.Refus.class, () -> m("<rouge>"));
        assertTrue(r3.getMessage().contains("\\<rouge>"), "pas de balise injectée : " + r3.getMessage());
    }

    // ── leqg redemarrer <durée> … ──

    @Test
    void sansChoixLaFinDeConfigYml() {
        assertEquals(new ChoixFin.FinRedemarrage(null, -1, ""), f(""));
        assertEquals(new ChoixFin.FinRedemarrage(null, -1, "mise à jour"), f("mise à jour"), "compatibilité 2.4.0");
        assertEquals(new ChoixFin.FinRedemarrage(null, -1, "nouvelle version"), f("nouvelle version"));
    }

    @Test
    void choixDeLaFin() {
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.ARRET, -1, "travaux"), f("arreter travaux"));
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.ARRET, -1, ""), f("arrêt"));
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.REDEMARRAGE, -1, "mise à jour"), f("redemarrer mise à jour"));
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.MAINTENANCE, 3600, "travaux"), f("maintenance 1h travaux"));
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.MAINTENANCE, 0, ""), f("maintenance"));
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.MAINTENANCE, 0, "mise à jour"), f("maintenance mise à jour"),
                "sans durée : indéterminée");
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.MAINTENANCE, 7200, ""), f("maintenance 2 heures"));
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.MAINTENANCE, 0, "x"), f("Maintenance indéterminée x"));
    }

    @Test
    void seulLePremierMotEstLeChoix() {
        // une raison qui commence par l'un des mots : on écrit d'abord le choix
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.REDEMARRAGE, -1, "arrêt des fermes"),
                f("redemarrer arrêt des fermes"));
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.REDEMARRAGE, -1, "maintenance du serveur"),
                f("redemarrer maintenance du serveur"));
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.ARRET, -1, "redemarrer demain"),
                f("arreter redemarrer demain"));
        // le choix ne se cherche qu'à l'endroit donné (après la durée)
        assertEquals(new ChoixFin.FinRedemarrage(RestartCountdown.End.ARRET, -1, ""), ChoixFin.lireFin(a("10m arreter"), 1));
        assertEquals(new ChoixFin.FinRedemarrage(null, -1, ""), ChoixFin.lireFin(a("10 minutes"), 2));
    }

    @Test
    void mots() {
        assertEquals("arreter", ChoixFin.mot(" Arrêter "));
        assertNull(ChoixFin.action("maintenance"));
        assertNull(ChoixFin.fin("rester"), "« rester » n'est pas une fin de leqg redemarrer (c'est « maintenance »)");
        assertEquals(RestartCountdown.End.MAINTENANCE, ChoixFin.fin("MAINTENANCE"));
    }
}
