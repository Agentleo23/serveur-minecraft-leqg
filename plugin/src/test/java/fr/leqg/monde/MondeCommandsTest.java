package fr.leqg.monde;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sous-commandes admin du monde refusées entre « /leqg reset confirmer » et le redémarrage. */
class MondeCommandsTest {

    private static String[] a(String... args) {
        return args;
    }

    @Test
    void commandesQuiChangeraientLaPartie() {
        assertTrue(MondeCommands.changesState("pnj", a("respawn")));
        assertTrue(MondeCommands.changesState("pnj", a("recreer")));
        assertTrue(MondeCommands.changesState("quete", a("sila", "passer")));
        assertTrue(MondeCommands.changesState("quete", a("bram", "terminer")));
        assertTrue(MondeCommands.changesState("quete", a("elya", "finir")));
        assertTrue(MondeCommands.changesState("quete", a("elya", "definir", "elya-x")));
        assertTrue(MondeCommands.changesState("quete", a("sila", "SKIP")));
        assertTrue(MondeCommands.changesState("coffre", a("ici")));
        assertTrue(MondeCommands.changesState("coffre", a("10", "64", "-20")));
        assertTrue(MondeCommands.changesState("coffre", a("pages", "3")));
        assertTrue(MondeCommands.changesState("marchand", a("venir")));
        assertTrue(MondeCommands.changesState("marchand", a("partir")));
        assertTrue(MondeCommands.changesState("evenement", a("nuit")));
        assertTrue(MondeCommands.changesState("evenement", a("stop")));
    }

    @Test
    void consultationsToujoursPermises() {
        assertFalse(MondeCommands.changesState("pnj", a()));
        assertFalse(MondeCommands.changesState("pnj", a("liste")));
        assertFalse(MondeCommands.changesState("quete", a()));
        assertFalse(MondeCommands.changesState("quete", a("liste")));
        assertFalse(MondeCommands.changesState("quete", a("liste", "sila")));
        assertFalse(MondeCommands.changesState("quete", a("sila")));
        assertFalse(MondeCommands.changesState("quete", a("sila", "info")));
        assertFalse(MondeCommands.changesState("coffre", a()));
        assertFalse(MondeCommands.changesState("coffre", a("liste")));
        assertFalse(MondeCommands.changesState("coffre", a("pages")));
        assertFalse(MondeCommands.changesState("coffre", a("page", "2")));
        assertFalse(MondeCommands.changesState("marchand", a()));
        assertFalse(MondeCommands.changesState("marchand", a("info")));
        assertFalse(MondeCommands.changesState("evenement", a()));
        assertFalse(MondeCommands.changesState("evenement", a("info")));
        assertFalse(MondeCommands.changesState("inconnue", a("ici")));
    }
}
