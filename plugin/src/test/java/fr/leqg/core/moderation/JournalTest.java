package fr.leqg.core.moderation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le journal des sanctions (sanctions.yml). */
class JournalTest {

    @TempDir
    File dossier;

    private final UUID bob = UUID.fromString("00000000-0000-0000-0000-00000000b0b0");

    @Test
    void noteRelitEtCompteLesAvertissements() {
        File f = new File(dossier, "sanctions.yml");
        Journal j = new Journal(f, s -> { });
        j.charger();
        j.noter(bob, "Bob", Journal.Type.AVERTISSEMENT, "Leo", "spam", 0, true);
        j.noter(bob, "Bob", Journal.Type.AVERTISSEMENT, "Leo", "insultes", 0, false);
        j.noter(bob, "Bob", Journal.Type.BAN, "la console", "grief", 123_456_789L, true);
        Journal relu = new Journal(f, s -> { });
        relu.charger();
        assertEquals(3, relu.de(bob).size());
        assertEquals(2, relu.avertissements(bob).size());
        assertEquals(bob, relu.parPseudo("bob"));
        assertEquals("Bob", relu.pseudo(bob));
        assertEquals(123_456_789L, relu.de(bob).get(2).fin());
    }

    @Test
    void avertissementHorsLigneMontreUneSeuleFois() {
        Journal j = new Journal(new File(dossier, "sanctions.yml"), s -> { });
        j.noter(bob, "Bob", Journal.Type.AVERTISSEMENT, "Leo", "spam", 0, false);
        assertEquals(1, j.aMontrer(bob).size());
        assertEquals(0, j.aMontrer(bob).size(), "déjà vu");
        Journal relu = new Journal(new File(dossier, "sanctions.yml"), s -> { });
        relu.charger();
        assertEquals(0, relu.aMontrer(bob).size(), "« vu » est écrit sur le disque");
    }

    @Test
    void retirerLeDernierOuTous() {
        Journal j = new Journal(new File(dossier, "sanctions.yml"), s -> { });
        for (int i = 0; i < 3; i++) {
            j.noter(bob, "Bob", Journal.Type.AVERTISSEMENT, "Leo", "r" + i, 0, true);
        }
        assertEquals(1, j.retirerAvertissements(bob, false));
        assertEquals(2, j.avertissements(bob).size());
        assertEquals("r1", j.avertissements(bob).getLast().raison(), "le dernier est retiré en premier");
        assertEquals(2, j.retirerAvertissements(bob, true));
        assertEquals(0, j.avertissements(bob).size());
        assertEquals(3, j.de(bob).size(), "gardés dans l'historique");
        assertTrue(Journal.ligne(j.de(bob).getFirst()).endsWith("[retiré]"));
    }

    @Test
    void lignesDHistoriqueEnFrancais() {
        long d = java.time.Instant.parse("2026-12-01T13:30:00Z").toEpochMilli();
        assertEquals("01/12/2026 14 h 30 — Ban (3 jours) par Leo : grief", Journal.ligne(
                new Journal.Sanction(Journal.Type.BAN, d, "Leo", "grief", d + 3 * 86_400_000L, false, true)));
        assertEquals("01/12/2026 14 h 30 — Ban (définitif) par la console", Journal.ligne(
                new Journal.Sanction(Journal.Type.BAN, d, "la console", "", 0, false, true)));
        assertEquals("01/12/2026 14 h 30 — Avertissement par Leo : spam [pas encore vu]", Journal.ligne(
                new Journal.Sanction(Journal.Type.AVERTISSEMENT, d, "Leo", "spam", 0, false, false)));
        assertEquals("01/12/2026 14 h 30 — Mute (jusqu'à nouvel ordre) par Leo", Journal.ligne(
                new Journal.Sanction(Journal.Type.MUTE, d, "Leo", "", 0, false, true)));
    }

    @Test
    void fichierIllisibleMisDeCote() throws Exception {
        File f = new File(dossier, "sanctions.yml");
        Files.writeString(f.toPath(), "joueurs: [\n  : :");
        List<String> w = new ArrayList<>();
        Journal j = new Journal(f, w::add);
        j.charger();
        assertFalse(w.isEmpty());
        assertTrue(j.probleme().contains("bans de Minecraft sont intacts"), j.probleme());
        String[] copies = dossier.list((d, n) -> n.startsWith("sanctions.yml.illisible-"));
        assertEquals(1, copies.length);
    }
}
