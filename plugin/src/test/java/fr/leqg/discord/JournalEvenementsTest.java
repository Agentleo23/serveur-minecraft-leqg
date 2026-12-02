package fr.leqg.discord;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le journal des événements lu par le bot (DISCORD.md § 2.6) : numérotation persistante, identifiant, purge. */
class JournalEvenementsTest {

    @TempDir
    Path dossier;

    private final AtomicLong horloge = new AtomicLong(1_764_600_000_000L);
    private final List<String> avert = new ArrayList<>();

    private JournalEvenements journal() {
        JournalEvenements j = new JournalEvenements(dossier, avert::add, horloge::get);
        j.ouvrir();
        return j;
    }

    private static Map<String, Object> donnees(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    @Test
    void numerotationQuiSurvitAuRedemarrage() throws Exception {
        JournalEvenements j = journal();
        String id = j.id();
        assertTrue(id.matches("[A-Za-z0-9_-]{12}"), id);
        j.ajouter("demarrage", donnees("version", "2.5.0"));
        j.ajouter("arret-prevu", donnees("secondes", 900L, "raison", "mise à jour « 2.5.1 » \"ok\"", "par", "Léo"));
        j.ajouter("arret", donnees("prevu", true));
        j.fermer();
        List<String> lignes = Files.readAllLines(dossier.resolve(JournalEvenements.FICHIER), StandardCharsets.UTF_8);
        assertEquals(3, lignes.size());
        assertTrue(lignes.get(1).contains("\"raison\":\"mise à jour « 2.5.1 » \\\"ok\\\"\""), lignes.get(1));

        JournalEvenements j2 = journal();
        assertEquals(id, j2.id(), "même journal après un redémarrage");
        assertEquals(3, j2.dernier());
        JournalEvenements.Evenement e = j2.ajouter("demarrage", donnees());
        assertEquals(4, e.n());
        JournalEvenements.Page p = j2.depuis(2);
        assertEquals(List.of(3L, 4L), p.evenements().stream().map(JournalEvenements.Evenement::n).toList());
        assertEquals(4, p.dernier());
        assertEquals(1, p.plusAncien());
        assertFalse(p.suite());
        JsonObject json = JournalEvenements.enJson(p);
        assertEquals("arret", json.getAsJsonArray("evenements").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals(id, json.get("journal").getAsString());
        j2.fermer();
        assertTrue(avert.isEmpty(), avert.toString());
    }

    @Test
    void fichierPerduDonneUnNouveauJournal() throws Exception {
        JournalEvenements j = journal();
        String id = j.id();
        j.ajouter("demarrage", donnees());
        j.fermer();
        Files.delete(dossier.resolve(JournalEvenements.FICHIER));
        JournalEvenements j2 = journal();
        assertNotEquals(id, j2.id(), "le bot doit voir que le journal a changé");
        assertEquals(0, j2.dernier());
        assertEquals(1, j2.ajouter("demarrage", donnees()).n());
        j2.fermer();
    }

    @Test
    void lignesAbimeesIgnorees() throws Exception {
        Files.createDirectories(dossier);
        Files.writeString(dossier.resolve(JournalEvenements.FICHIER),
                "{\"n\":1,\"t\":1764600000000,\"type\":\"demarrage\",\"donnees\":{}}\n"
                        + "pas du json\n"
                        + "{\"n\":2,\"t\":1764600000001,\"type\":\"arret\",\"donnees\":{\"prevu\":false}}\n"
                        + "{\"n\":2,\"t\":1764600000002,\"type\":\"double\"}\n"
                        + "{\"n\":3,\"t\":1764600000003,\"type\":\"arr",
                StandardCharsets.UTF_8);
        JournalEvenements j = journal();
        assertEquals(2, j.dernier());
        assertEquals(2, j.taille());
        assertEquals(1, avert.size());
        assertTrue(avert.get(0).contains("3 lignes abîmées ignorées"), avert.get(0));
        j.fermer();
        // le fichier a été réécrit propre
        assertEquals(2, Files.readAllLines(dossier.resolve(JournalEvenements.FICHIER)).size());
    }

    @Test
    void purgeQuatorzeJoursEtDeuxMilleLignes() throws Exception {
        JournalEvenements j = journal();
        j.ajouter("vieux", donnees());
        horloge.addAndGet(15L * 24 * 3600 * 1000);
        for (int i = 0; i < JournalEvenements.MAX_LIGNES + JournalEvenements.MARGE + 1; i++) {
            j.ajouter("e", donnees("i", (long) i));
        }
        j.fermer();
        JournalEvenements j2 = journal();
        assertEquals(JournalEvenements.MAX_LIGNES, j2.taille());
        assertEquals(JournalEvenements.MAX_LIGNES + JournalEvenements.MARGE + 2, j2.dernier());
        JournalEvenements.Page p = j2.depuis(0);
        assertEquals(JournalEvenements.MAX_PAR_PAGE, p.evenements().size());
        assertTrue(p.suite());
        assertEquals(p.plusAncien(), p.evenements().get(0).n());
        assertEquals(JournalEvenements.MAX_LIGNES, Files.readAllLines(dossier.resolve(JournalEvenements.FICHIER)).size());
        // purge par l'âge au démarrage
        j2.fermer();
        horloge.addAndGet(15L * 24 * 3600 * 1000);
        JournalEvenements j3 = journal();
        assertEquals(1, j3.taille(), "le dernier reste, pour la numérotation");
        assertEquals(JournalEvenements.MAX_LIGNES + JournalEvenements.MARGE + 2, j3.dernier());
        assertEquals(JournalEvenements.MAX_LIGNES + JournalEvenements.MARGE + 3, j3.ajouter("demarrage", donnees()).n());
        j3.fermer();
    }

    @Test
    void ferme() {
        JournalEvenements j = journal();
        j.fermer();
        assertNull(j.ajouter("x", donnees()));
        assertEquals(0, j.depuis(0).evenements().size());
    }
}
