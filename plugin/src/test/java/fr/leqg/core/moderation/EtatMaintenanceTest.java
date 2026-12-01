package fr.leqg.core.moderation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La maintenance garde son état sur le disque, finit à l'heure prévue, et ses autorisés. */
class EtatMaintenanceTest {

    @TempDir
    File dossier;

    @Test
    void persistanteApresUnRedemarrage() {
        EtatMaintenance e = new EtatMaintenance(dossier, s -> { });
        e.charger();
        assertFalse(e.active(), "sans fichier : pas de maintenance");
        e.activer(1_000_000, 1800, "mise à jour", "Leo");
        EtatMaintenance apres = new EtatMaintenance(dossier, s -> { });
        apres.charger();
        assertTrue(apres.active());
        assertEquals(1_000_000, apres.debut());
        assertEquals(1_000_000 + 1_800_000, apres.fin());
        assertEquals("mise à jour", apres.raison());
        assertEquals("Leo", apres.par());
    }

    @Test
    void finAutomatiqueALHeurePrevue() {
        EtatMaintenance e = new EtatMaintenance(dossier, s -> { });
        e.activer(0, 60, "", "Leo");
        assertFalse(e.expiree(59_999));
        assertTrue(e.expiree(60_000));
        e.activer(0, 0, "", "Leo");
        assertEquals(0, e.fin(), "0 = durée indéterminée");
        assertFalse(e.expiree(Long.MAX_VALUE), "une maintenance indéterminée ne finit jamais toute seule");
        assertTrue(e.desactiver());
        assertFalse(e.desactiver(), "déjà levée");
        EtatMaintenance apres = new EtatMaintenance(dossier, s -> { });
        apres.charger();
        assertFalse(apres.active(), "levée : reste levée après un redémarrage");
    }

    @Test
    void miseAJourGardeLeDebut() {
        EtatMaintenance e = new EtatMaintenance(dossier, s -> { });
        e.activer(1000, 60, "a", "Leo");
        e.activer(5000, 0, "b", "Max");
        assertEquals(1000, e.debut());
        assertEquals(0, e.fin());
        assertEquals("b", e.raison());
    }

    @Test
    void autorisesSansDoublonNiMajuscules() {
        EtatMaintenance e = new EtatMaintenance(dossier, s -> { });
        assertTrue(e.autoriser("Bob"));
        assertFalse(e.autoriser("bob"));
        EtatMaintenance apres = new EtatMaintenance(dossier, s -> { });
        apres.charger();
        assertEquals(List.of("Bob"), apres.autorises());
        assertTrue(EtatMaintenance.contient(apres.autorises(), "BOB"));
        assertTrue(apres.retirer("BOB"));
        assertFalse(apres.retirer("Bob"));
    }

    @Test
    void fichierIllisibleParPrudenceLaMaintenanceResteActive() throws Exception {
        Files.writeString(new File(dossier, EtatMaintenance.FICHIER).toPath(), "active: [true\n  : :");
        List<String> w = new ArrayList<>();
        EtatMaintenance e = new EtatMaintenance(dossier, w::add);
        e.charger();
        assertTrue(e.active());
        assertEquals(0, e.fin());
        assertTrue(w.getFirst().contains("maintenance off"), w.toString());
    }
}
