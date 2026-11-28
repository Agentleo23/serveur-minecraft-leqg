package fr.leqg.brume;

import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Petits textes du module : distance de /lueur, Brume suspendue, commandes refusées pendant une remise à zéro. */
class BrumeTextsTest {

    @Test
    void distanceDeLueurAccordeeSurLeNombreAffiche() {
        assertEquals("2 blocs", LueurCommand.blocks(1.6)); // affichait « ~2 bloc »
        assertEquals("2 blocs", LueurCommand.blocks(1.5));
        assertEquals("1 bloc", LueurCommand.blocks(1.4));
        assertEquals("1 bloc", LueurCommand.blocks(0.6));
        assertEquals("0 bloc", LueurCommand.blocks(0.2));
        assertEquals("2 blocs", LueurCommand.blocks(2.0));
        assertEquals("13 blocs", LueurCommand.blocks(12.7));
    }

    @Test
    void brumeSuspendueEtNonDissipee() {
        String text = Msg.plain(Msg.mm(BrumeModule.SUSPENDED));
        assertTrue(text.contains("La Brume est suspendue"), text);
        assertTrue(text.contains("remise à zéro"), text);
        assertTrue(text.contains("redémarrage du serveur"), text);
        assertFalse(text.contains("dissipée"), text);
        assertFalse(text.contains("libre"), text);
    }

    /**
     * « leqg brume info » pendant une remise à zéro en attente : chunks libérés, frontière et Lueurs sont déjà ceux de
     * la nouvelle partie (à zéro), et c'est dit, comme dans « leqg info » ; « Ton chunk » ne dit pas « Brume ».
     */
    @Test
    void infoPendantUneRemiseAZero() {
        String t = Msg.plain(Msg.mm(BrumeAdmin.RESET_INFO_NOTE));
        assertEquals(" Partie remise à zéro : chunks libérés, frontière et Lueurs ci-dessous sont déjà ceux de la nouvelle"
                + " partie, qui commence au redémarrage du serveur.", t);
        // les bancs lisent « Chunks libérés : N » dans leqg brume info : pas de faux positif
        assertFalse(t.matches("(?s).*(Chunks libérés :|Frontière :|Lueurs :).*"), t);
        assertEquals("Brume suspendue jusqu'au redémarrage", BrumeAdmin.RESET_HERE);
    }

    @Test
    void commandesQuiChangeraientLaPartie() {
        String[] none = new String[0];
        for (String sub : new String[]{"on", "activer", "off", "desactiver", "dissiper", "liberer", "unlock", "verrouiller", "lock"}) {
            assertTrue(BrumeAdmin.changesState(sub, none), sub);
        }
        assertTrue(BrumeAdmin.changesState("liberer", new String[]{"5", "-7", "1"}));
        assertTrue(BrumeAdmin.changesState("nether", new String[]{"recalculer"}));
        assertTrue(BrumeAdmin.changesState("nether", new String[]{"agrandir", "64"}));
        // lecture seule : toujours permise
        assertFalse(BrumeAdmin.changesState("info", none));
        assertFalse(BrumeAdmin.changesState("frontiere", none));
        assertFalse(BrumeAdmin.changesState("nether", none));
        assertFalse(BrumeAdmin.changesState("nether", new String[]{"info"}));
        assertFalse(BrumeAdmin.changesState("nether", new String[]{"xyz"}));
    }
}
