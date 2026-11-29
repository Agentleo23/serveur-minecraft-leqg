package fr.leqg.core.command;

import fr.leqg.core.ConfigUpdates;
import fr.leqg.core.Diagnostics;
import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /leqg diag : sections reconnues, copie de secours en mode sécurité, accords du bilan, restes de « La Brume ». */
class DiagSubcommandsTest {

    private static final List<String> MODULES = List.of("survie", "chat", "voice");

    @Test
    void sectionsEtModulesReconnus() {
        assertTrue(DiagSubcommands.isKnownSection(null, MODULES)); // « leqg diag » tout court
        for (String s : List.of("serveur", "partie", "coffres", "config", "fichier", "file", "perf")) {
            assertTrue(DiagSubcommands.isKnownSection(s, MODULES), s);
        }
        for (String m : MODULES) {
            assertTrue(DiagSubcommands.isKnownSection(m, MODULES), m);
        }
    }

    @Test
    void fauteDeFrappeNestPasToutEstEnOrdre() {
        assertFalse(DiagSubcommands.isKnownSection("xyz", MODULES));
        assertFalse(DiagSubcommands.isKnownSection("survi", MODULES));
        assertFalse(DiagSubcommands.isKnownSection("", MODULES));
        // les modules de « La Brume » n'existent plus : une faute de frappe comme une autre
        assertFalse(DiagSubcommands.isKnownSection("brume", MODULES));
        assertFalse(DiagSubcommands.isKnownSection("progression", MODULES));
        String text = Msg.plain(Msg.mm(DiagSubcommands.unknownSection(MODULES), Msg.p("s", "Survi")));
        assertEquals("Section inconnue : Survi. Au choix : serveur, partie, coffres, config, fichier, perf, ou un module :"
                + " survie, chat, voice.", text);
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
        assertTrue(l.text().contains("docs/ADMIN.md, partie « Sauvegardes »"), l.text());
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
    void joueursDeLaPartieAvecLeModeSecurite() {
        assertEquals("5 joueurs déjà venus — 0 muet — 2 en ligne", DiagSubcommands.playersLine(false, 5, 0, 2));
        assertEquals("1 joueur déjà venu — 2 muets — 0 en ligne", DiagSubcommands.playersLine(false, 1, 2, 0));
        // data.yml non lu : des nombres par défaut, on le dit
        assertEquals("État non lu (mode sécurité), valeurs par défaut : 0 joueur déjà venu — 0 muet — 1 en ligne",
                DiagSubcommands.playersLine(true, 0, 0, 1));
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
    void lignesDeMiseAJourDesFichiers() {
        assertEquals(null, DiagSubcommands.updateLine(null));
        assertEquals(null, DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml", ConfigUpdates.State.UP_TO_DATE, null, null)));
        assertEquals(null, DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml", ConfigUpdates.State.CREATED, null, null)));
        Diagnostics.Line newer = DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml",
                ConfigUpdates.State.EDITED_NEWER, "plugins/LEQG/modeles/chat.yml", null));
        assertEquals(Diagnostics.Level.WARN, newer.level());
        assertTrue(newer.text().contains("plugins/LEQG/modeles/chat.yml"), newer.text());
        assertTrue(newer.text().contains("/leqg reload"), newer.text());
        assertEquals(Diagnostics.Level.WARN, DiagSubcommands.updateLine(new ConfigUpdates.Result("voix.yml",
                ConfigUpdates.State.UNTRACKED, "plugins/LEQG/modeles/voix.yml", null)).level());
        assertEquals(Diagnostics.Level.WARN, DiagSubcommands.updateLine(new ConfigUpdates.Result("survie.yml",
                ConfigUpdates.State.UPDATE_FAILED, null, "IOException")).level());
        Diagnostics.Line updated = DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml",
                ConfigUpdates.State.UPDATED, "plugins/LEQG/anciens/chat-20261128-140512.yml", null));
        assertEquals(Diagnostics.Level.INFO, updated.level()); // pas un avertissement : c'est fait
        assertTrue(updated.text().contains("anciens/chat-20261128-140512.yml"), updated.text());
        assertEquals(Diagnostics.Level.INFO, DiagSubcommands.updateLine(new ConfigUpdates.Result("chat.yml",
                ConfigUpdates.State.EDITED, "plugins/LEQG/modeles/chat.yml", null)).level());
    }

    /** Les fichiers de « La Brume » d'une ancienne installation : simplement signalés (ℹ), jamais touchés. */
    @Test
    void fichiersDeLaBrumeRestes(@TempDir Path dir) throws IOException {
        assertEquals(List.of(), DiagSubcommands.presentLegacyFiles(dir.toFile()));
        assertNull(DiagSubcommands.legacyFilesLine(List.of()));
        Files.writeString(dir.resolve("brume.yml"), "rayon: 3\n");
        Files.writeString(dir.resolve("chat.yml"), "proximite: {}\n"); // un fichier encore utilisé : pas cité
        assertEquals(List.of("brume.yml"), DiagSubcommands.presentLegacyFiles(dir.toFile()));
        assertEquals("brume.yml : fichier de l'ancienne édition « La Brume », plus utilisé par LEQG (gardé tel quel ;"
                + " tu peux le supprimer)", DiagSubcommands.legacyFilesLine(DiagSubcommands.presentLegacyFiles(dir.toFile())));
        Files.writeString(dir.resolve("pnj.yml"), "x: 1\n");
        Files.writeString(dir.resolve("chapitres.yml"), "x: 1\n");
        List<String> present = DiagSubcommands.presentLegacyFiles(dir.toFile());
        assertEquals(List.of("brume.yml", "chapitres.yml", "pnj.yml"), present);
        assertEquals("brume.yml, chapitres.yml, pnj.yml : fichiers de l'ancienne édition « La Brume », plus utilisés par"
                + " LEQG (gardés tels quels ; tu peux les supprimer)", DiagSubcommands.legacyFilesLine(present));
        assertTrue(Files.exists(dir.resolve("brume.yml")), "jamais supprimé");
        for (String f : DiagSubcommands.LEGACY_FILES) {
            assertNull(DiagSubcommandsTest.class.getClassLoader().getResource(f), "plus livré par le plugin : " + f);
        }
    }
}
