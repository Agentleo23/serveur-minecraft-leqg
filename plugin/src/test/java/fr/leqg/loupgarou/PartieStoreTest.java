package fr.leqg.loupgarou;

import fr.leqg.loupgarou.coeur.Mode;
import fr.leqg.loupgarou.coeur.PartieLG;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** partie.yml : écriture atomique, .bak, fichier abîmé, archive (§ 10.1). */
class PartieStoreTest {

    @TempDir
    Path dir;

    private static PartieLG partie(String id) {
        PartieLG p = new PartieLG(id, UUID.nameUUIDFromBytes("h".getBytes()), Mode.NORMAL, Mode.NORMAL.options(500), 7);
        p.inscrire(UUID.nameUUIDFromBytes("a".getBytes()), "Léo");
        p.inscrire(UUID.nameUUIDFromBytes("b".getBytes()), "Max");
        return p;
    }

    @Test
    void aucunePartie() {
        PartieStore s = new PartieStore(dir.toFile());
        assertEquals(PartieStore.Statut.AUCUNE, s.charger().statut());
    }

    @Test
    void ecrireEtRelire() throws Exception {
        PartieStore s = new PartieStore(dir.toFile());
        PartieLG p = partie("p1");
        s.ecrire(p);
        assertFalse(s.bak().exists(), "première écriture : pas encore de version précédente");
        PartieStore.Chargement c = s.charger();
        assertEquals(PartieStore.Statut.OK, c.statut());
        assertEquals(p.versMap(), c.partie().versMap());
        String texte = Files.readString(s.fichier().toPath(), StandardCharsets.UTF_8);
        assertTrue(texte.contains("Léo"), "accents gardés");
        assertTrue(texte.startsWith("# Partie de Loup-Garou"));
        // deuxième écriture : la première passe en .bak, pas de .tmp qui traîne
        p.inscrire(UUID.nameUUIDFromBytes("c".getBytes()), "Zoé");
        s.ecrire(p);
        assertTrue(s.bak().exists());
        assertFalse(new File(dir.toFile(), "partie.yml.tmp").exists());
        assertEquals(2, PartieStore.lire(s.bak()).habitants().size());
        assertEquals(3, s.charger().partie().habitants().size());
    }

    @Test
    void fichierAbimeRelitLaSauvegarde() throws Exception {
        PartieStore s = new PartieStore(dir.toFile());
        PartieLG p = partie("p2");
        s.ecrire(p);
        s.ecrire(p);
        Files.writeString(s.fichier().toPath(), "id: [cassé\n  : :", StandardCharsets.UTF_8);
        PartieStore.Chargement c = s.charger();
        assertEquals(PartieStore.Statut.RESTAUREE, c.statut());
        assertEquals("p2", c.partie().id());
        assertNotNull(c.erreur());
        assertTrue(c.erreur().startsWith("partie.yml : "), c.erreur());
    }

    @Test
    void fichierEtSauvegardeIllisibles() throws Exception {
        PartieStore s = new PartieStore(dir.toFile());
        Files.createDirectories(dir);
        Files.writeString(s.fichier().toPath(), "- juste une liste", StandardCharsets.UTF_8);
        Files.writeString(s.bak().toPath(), "id: x\n", StandardCharsets.UTF_8);
        PartieStore.Chargement c = s.charger();
        assertEquals(PartieStore.Statut.ILLISIBLE, c.statut());
        assertNull(c.partie());
        assertTrue(c.erreur().contains("partie.yml.bak"), c.erreur());
        File cote = s.mettreDeCote(LocalDateTime.of(2026, 12, 1, 8, 0));
        assertNotNull(cote);
        assertTrue(cote.getName().startsWith("partie.yml.illisible-2026-12-01"));
        assertEquals(PartieStore.Statut.AUCUNE, s.charger().statut());
    }

    @Test
    void sauvegardeSeuleQuandLeFichierManque() throws Exception {
        PartieStore s = new PartieStore(dir.toFile());
        s.ecrire(partie("p3"));
        s.ecrire(partie("p3"));
        Files.delete(s.fichier().toPath());
        assertEquals(PartieStore.Statut.RESTAUREE, s.charger().statut());
    }

    @Test
    void archiver() throws Exception {
        PartieStore s = new PartieStore(dir.toFile());
        PartieLG p = partie("p4");
        s.ecrire(p);
        s.ecrire(p);
        p.finir(PartieLG.Vainqueur.ARRET);
        File a = s.archiver(p, LocalDateTime.of(2026, 12, 1, 9, 30, 5));
        assertEquals("2026-12-01_09-30-05.yml", a.getName());
        assertFalse(s.fichier().exists());
        assertFalse(s.bak().exists());
        assertEquals(PartieLG.Etat.FINIE, PartieStore.lire(a).etat());
        File b = s.archiver(p, LocalDateTime.of(2026, 12, 1, 9, 30, 5));
        assertEquals("2026-12-01_09-30-05-2.yml", b.getName(), "jamais d'écrasement");
    }
}
