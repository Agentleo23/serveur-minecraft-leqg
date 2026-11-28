package fr.leqg.core.command;

import fr.leqg.core.ConfigUpdates;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /leqg diag : sections reconnues, copie de secours en mode sécurité, accords du bilan. */
class DiagSubcommandsTest {

    private static final List<String> MODULES = List.of("progression", "brume", "monde", "chat", "voice");

    @Test
    void sectionsEtModulesReconnus() {
        assertTrue(DiagSubcommands.isKnownSection(null, MODULES)); // « leqg diag » tout court
        for (String s : List.of("serveur", "partie", "config", "fichier", "file", "perf")) {
            assertTrue(DiagSubcommands.isKnownSection(s, MODULES), s);
        }
        for (String m : MODULES) {
            assertTrue(DiagSubcommands.isKnownSection(m, MODULES), m);
        }
    }

    @Test
    void fauteDeFrappeNestPasToutEstEnOrdre() {
        assertFalse(DiagSubcommands.isKnownSection("xyz", MODULES));
        assertFalse(DiagSubcommands.isKnownSection("progresion", MODULES));
        assertFalse(DiagSubcommands.isKnownSection("", MODULES));
        String text = Msg.plain(Msg.mm(DiagSubcommands.unknownSection(MODULES), Msg.p("s", "Progresion")));
        assertEquals("Section inconnue : Progresion. Au choix : serveur, partie, config, fichier, perf, ou un module :"
                + " progression, brume, monde, chat, voice.", text);
    }

    @Test
    void ceQuiEstTapeNestPasInterprete() {
        String text = Msg.plain(Msg.mm(DiagSubcommands.unknownSection(MODULES), Msg.p("s", "<red>x")));
        assertTrue(text.startsWith("Section inconnue : <red>x."), text);
    }

    @Test
    void copieDeSecoursEnTempsNormal() {
        Diagnostics.Line l = DiagSubcommands.backupLine("data.yml.bak", "430 octets", 12, false, false);
        assertEquals(Diagnostics.Level.INFO, l.level());
        assertTrue(l.text().contains("utilisée automatiquement si data.yml devient illisible"), l.text());
    }

    @Test
    void copieDeSecoursIllisibleEnModeSecurite() {
        Diagnostics.Line l = DiagSubcommands.backupLine("data.yml.bak", "5 octets", 120, true, true);
        assertEquals(Diagnostics.Level.ERROR, l.level());
        assertFalse(l.text().contains("utilisée automatiquement"), l.text());
        assertTrue(l.text().contains("illisible elle aussi"), l.text());
        assertTrue(l.text().contains("docs/ADMIN.md, partie 6"), l.text());
        assertFalse(l.text().contains("§"), l.text()); // la console le prendrait pour une couleur
    }

    @Test
    void copieDeSecoursApparueApresLeDemarrage() {
        // mode sécurité, mais la copie n'existait pas au démarrage (l'admin vient de la remettre)
        Diagnostics.Line l = DiagSubcommands.backupLine("data.yml.bak", "1.2 Ko", 3, true, false);
        assertEquals(Diagnostics.Level.WARN, l.level());
        assertFalse(l.text().contains("utilisée automatiquement"), l.text());
        assertTrue(l.text().contains("prochain démarrage"), l.text());
    }

    @Test
    void brumeArreteeEnModeSecurite() {
        // data.yml illisible : la valeur par défaut « Brume active » ne doit jamais s'afficher
        assertEquals("arrêtée (mode sécurité)", DiagSubcommands.brumeState(true, true, false, false));
        assertEquals("arrêtée (mode sécurité)", DiagSubcommands.brumeState(true, true, false, true));
        assertEquals("arrêtée (mode sécurité)", DiagSubcommands.brumeState(true, false, true, true));
        assertEquals("active", DiagSubcommands.brumeState(false, true, false, true));
        assertEquals("suspendue", DiagSubcommands.brumeState(false, false, true, false));
        assertEquals("suspendue (partie remise à zéro : redémarre le serveur)",
                DiagSubcommands.brumeState(false, false, true, true));
        assertEquals("dissipée", DiagSubcommands.brumeState(false, false, false, false));
    }

    @Test
    void bilanAccordeEnNombre() {
        assertEquals("0 erreur", DiagSubcommands.count(0, "erreur"));
        assertEquals("1 erreur", DiagSubcommands.count(1, "erreur"));
        assertEquals("2 erreurs", DiagSubcommands.count(2, "erreur"));
        assertEquals("1 avertissement", DiagSubcommands.count(1, "avertissement"));
        assertEquals("12 avertissements", DiagSubcommands.count(12, "avertissement"));
        assertEquals("1 tick", DiagSubcommands.count(1, "tick"));
        assertEquals("0 octet", DiagSubcommands.count(0, "octet"));
        assertEquals("430 octets", DiagSubcommands.count(430, "octet"));
    }

    @Test
    void sanctuaireInconnuEnModeSecurite() {
        // il est debout dans le monde : seul data.yml n'a pas été lu (ni « non construit », ni avertissement)
        assertEquals("inconnu (mode sécurité : data.yml n'a pas été lu)", DiagSubcommands.SANCTUARY_UNKNOWN);
        assertFalse(DiagSubcommands.SANCTUARY_UNKNOWN.contains("construit"));
    }

    @Test
    void lignesDeMiseAJourDesFichiers() {
        assertEquals(null, DiagSubcommands.updateLine(null));
        assertEquals(null, DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml", ConfigUpdates.State.UP_TO_DATE, null, null)));
        assertEquals(null, DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml", ConfigUpdates.State.CREATED, null, null)));
        Diagnostics.Line newer = DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml",
                ConfigUpdates.State.EDITED_NEWER, "plugins/LEQG/modeles/chat.yml", null));
        assertEquals(Diagnostics.Level.WARN, newer.level());
        assertTrue(newer.text().contains("plugins/LEQG/modeles/chat.yml"), newer.text());
        assertTrue(newer.text().contains("/leqg reload"), newer.text());
        assertEquals(Diagnostics.Level.WARN, DiagSubcommands.updateLine(new ConfigUpdates.Result("pnj.yml",
                ConfigUpdates.State.UNTRACKED, "plugins/LEQG/modeles/pnj.yml", null)).level());
        assertEquals(Diagnostics.Level.WARN, DiagSubcommands.updateLine(new ConfigUpdates.Result("pnj.yml",
                ConfigUpdates.State.UPDATE_FAILED, null, "IOException")).level());
        Diagnostics.Line updated = DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml",
                ConfigUpdates.State.UPDATED, "plugins/LEQG/anciens/chat-20261128-140512.yml", null));
        assertEquals(Diagnostics.Level.INFO, updated.level()); // pas un avertissement : c'est fait
        assertTrue(updated.text().contains("anciens/chat-20261128-140512.yml"), updated.text());
        assertEquals(Diagnostics.Level.INFO, DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml",
                ConfigUpdates.State.EDITED, "plugins/LEQG/modeles/chat.yml", null)).level());
    }
}
