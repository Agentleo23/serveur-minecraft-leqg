package fr.leqg.core.maj;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Une vérification de bout en bout contre un petit serveur HTTP local : manifeste, téléchargement, vérification, jar
 * posé dans plugins/update/ et version précédente gardée ; et tout ce qui doit être refusé sans rien poser.
 */
class VerificationTest {

    @TempDir
    Path dir;

    private HttpServer http;
    /** Chemin → (code, contenu, en-têtes en plus). */
    private final Map<String, Object[]> pages = new ConcurrentHashMap<>();
    private File jarEnPlace;
    private File update;
    private File maj;
    private byte[] ancien;

    @BeforeEach
    void demarrer() throws Exception {
        http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        http.createContext("/", ex -> {
            Object[] p = pages.get(ex.getRequestURI().getPath());
            if (p == null) {
                p = new Object[]{404, "Not Found".getBytes(StandardCharsets.UTF_8), null};
            }
            if (p[2] != null) {
                ex.getResponseHeaders().add("Location", (String) p[2]);
            }
            byte[] b = (byte[]) p[1];
            ex.sendResponseHeaders((int) p[0], b.length == 0 ? -1 : b.length);
            try (OutputStream o = ex.getResponseBody()) {
                o.write(b);
            }
        });
        http.start();
        Path plugins = Files.createDirectories(dir.resolve("plugins"));
        ancien = MajPurTest.jar("LEQG", "2.13.2", true);
        jarEnPlace = plugins.resolve("LEQG.jar").toFile();
        Files.write(jarEnPlace.toPath(), ancien);
        update = plugins.resolve("update").toFile();
        maj = plugins.resolve("LEQG").resolve("maj").toFile();
    }

    @AfterEach
    void arreter() {
        http.stop(0);
    }

    private String base() {
        return "http://127.0.0.1:" + http.getAddress().getPort();
    }

    private void page(String chemin, int code, byte[] contenu) {
        pages.put(chemin, new Object[]{code, contenu, null});
    }

    private void publier(String version, byte[] jar, boolean auto) {
        page("/maj/derniere.json", 200, MajPurTest.manifeste(version, jar, "LEQG-" + version + ".jar", auto)
                .getBytes(StandardCharsets.UTF_8));
        page("/maj/LEQG-" + version + ".jar", 200, jar);
    }

    private Verification.Resultat verifier(String url, String shaEnAttente, Set<String> echouees, Set<String> ecartees,
                                           boolean forcer, boolean intact) {
        return new Verification(url, "2.13.2", jarEnPlace, update, maj, shaEnAttente, echouees, ecartees, forcer,
                f -> intact, true).executer();
    }

    private Verification.Resultat verifier() {
        return verifier(base() + "/maj/derniere.json", null, Set.of(), Set.of(), false, true);
    }

    private File pose() {
        return new File(update, "LEQG.jar");
    }

    private void rienPose() {
        assertFalse(pose().exists(), "rien dans plugins/update/");
    }

    @Test
    void nouvelleVersionTelechargeeVerifieeEtPosee() throws Exception {
        byte[] j = MajPurTest.jar("LEQG", "2.13.3", true);
        publier("2.13.3", j, true);
        Verification.Resultat r = verifier();
        assertEquals(Verification.Type.TELECHARGEE, r.type(), r.message());
        assertArrayEquals(j, Files.readAllBytes(pose().toPath()));
        assertEquals(JarLeqg.sha256(j), r.sha256());
        // l'ancienne version gardée
        assertArrayEquals(ancien, Files.readAllBytes(maj.toPath().resolve("precedente/LEQG.jar")));
        assertEquals("2.13.2", Files.readString(maj.toPath().resolve("precedente/version.txt")).strip());
        assertFalse(new File(maj, "telechargement.tmp").exists());
        // la fois suivante : déjà prête, rien de retéléchargé
        Verification.Resultat r2 = verifier(base() + "/maj/derniere.json", r.sha256(), Set.of(), Set.of(), false, true);
        assertEquals(Verification.Type.DEJA_PRETE, r2.type());
    }

    @Test
    void memeVersionOuPlusAncienne() throws Exception {
        publier("2.13.2", MajPurTest.jar("LEQG", "2.13.2", true), true);
        assertEquals(Verification.Type.A_JOUR, verifier().type());
        publier("2.12.0", MajPurTest.jar("LEQG", "2.12.0", true), true);
        assertEquals(Verification.Type.A_JOUR, verifier().type());
        rienPose();
    }

    @Test
    void mauvaisShaRefuse() throws Exception {
        byte[] j = MajPurTest.jar("LEQG", "2.13.3", true);
        publier("2.13.3", j, true);
        byte[] abime = j.clone();
        abime[abime.length - 30] ^= 0x55;
        page("/maj/LEQG-2.13.3.jar", 200, abime);
        Verification.Resultat r = verifier();
        assertEquals(Verification.Type.REFUSEE, r.type());
        assertTrue(r.message().contains("empreinte"), r.message());
        rienPose();
        assertFalse(new File(maj, "precedente").exists(), "rien touché");
    }

    @Test
    void jarDUneAutreVersionOuPasLeqgRefuse() throws Exception {
        byte[] autre = MajPurTest.jar("LEQG", "2.13.4", true);
        page("/maj/derniere.json", 200, MajPurTest.manifeste("2.13.3", autre, "LEQG-2.13.3.jar", true)
                .getBytes(StandardCharsets.UTF_8));
        page("/maj/LEQG-2.13.3.jar", 200, autre);
        Verification.Resultat r = verifier();
        assertEquals(Verification.Type.REFUSEE, r.type());
        assertTrue(r.message().contains("2.13.4"), r.message());
        byte[] autrePlugin = MajPurTest.jar("Autre", "2.13.3", true);
        publier("2.13.3", autrePlugin, true);
        assertEquals(Verification.Type.REFUSEE, verifier().type());
        rienPose();
    }

    @Test
    void manifesteAbimeOuAbsent() {
        // rien publié : 404, pas une erreur
        Verification.Resultat r = verifier();
        assertEquals(Verification.Type.ABSENT, r.type());
        page("/maj/derniere.json", 200, "<html>oups</html>".getBytes(StandardCharsets.UTF_8));
        assertEquals(Verification.Type.ERREUR, verifier().type());
        page("/maj/derniere.json", 500, "panne".getBytes(StandardCharsets.UTF_8));
        assertEquals(Verification.Type.RESEAU, verifier().type());
        page("/maj/derniere.json", 403, "non".getBytes(StandardCharsets.UTF_8));
        assertEquals(Verification.Type.ERREUR, verifier().type());
        rienPose();
    }

    @Test
    void jarAbsentApresLeManifeste() throws Exception {
        byte[] j = MajPurTest.jar("LEQG", "2.13.3", true);
        publier("2.13.3", j, true);
        pages.remove("/maj/LEQG-2.13.3.jar");
        Verification.Resultat r = verifier();
        assertEquals(Verification.Type.ERREUR, r.type());
        rienPose();
    }

    @Test
    void reseauCoupe() {
        int port = http.getAddress().getPort();
        http.stop(0);
        Verification.Resultat r = verifier("http://127.0.0.1:" + port + "/maj/derniere.json", null, Set.of(), Set.of(),
                false, true);
        assertEquals(Verification.Type.RESEAU, r.type(), r.message());
        rienPose();
    }

    @Test
    void adresseRefusee() {
        Verification.Resultat r = verifier("http://192.0.2.1/derniere.json", null, Set.of(), Set.of(), false, true);
        assertEquals(Verification.Type.ERREUR, r.type());
        assertTrue(r.message().contains("refusée"), r.message());
    }

    @Test
    void redirectionsSurLeMemeSiteSeulement() throws Exception {
        byte[] j = MajPurTest.jar("LEQG", "2.13.3", true);
        publier("2.13.3", j, true);
        pages.put("/ailleurs.json", new Object[]{302, new byte[0], "/maj/derniere.json"});
        assertEquals(Verification.Type.TELECHARGEE, verifier(base() + "/ailleurs.json", null, Set.of(), Set.of(), false,
                true).type());
        Files.delete(pose().toPath());
        pages.put("/ailleurs.json", new Object[]{302, new byte[0], "https://evil.example.com/derniere.json"});
        Verification.Resultat r = verifier(base() + "/ailleurs.json", null, Set.of(), Set.of(), false, true);
        assertEquals(Verification.Type.ERREUR, r.type());
        pages.put("/boucle.json", new Object[]{302, new byte[0], "/boucle.json"});
        assertEquals(Verification.Type.ERREUR, verifier(base() + "/boucle.json", null, Set.of(), Set.of(), false, true).type());
        rienPose();
    }

    @Test
    void etapeALaMainOnPrevientSeulement() throws Exception {
        publier("2.14.0", MajPurTest.jar("LEQG", "2.14.0", true), false);
        assertEquals(Verification.Type.MANUELLE, verifier().type());
        rienPose();
        // leqg maj installer : l'admin le veut
        assertEquals(Verification.Type.TELECHARGEE, verifier(base() + "/maj/derniere.json", null, Set.of(), Set.of(), true,
                true).type());
    }

    @Test
    void versionEchoueeOuRefuseeIgnoree() throws Exception {
        publier("2.13.3", MajPurTest.jar("LEQG", "2.13.3", true), true);
        assertEquals(Verification.Type.IGNOREE, verifier(base() + "/maj/derniere.json", null, Set.of("2.13.3"), Set.of(),
                false, true).type());
        assertEquals(Verification.Type.IGNOREE, verifier(base() + "/maj/derniere.json", null, Set.of(), Set.of("2.13.3"),
                false, true).type());
        rienPose();
        assertEquals(Verification.Type.TELECHARGEE, verifier(base() + "/maj/derniere.json", null, Set.of("2.13.3"),
                Set.of(), true, true).type());
    }

    @Test
    void unJarPoseALaMainNEstJamaisEcrase() throws Exception {
        publier("2.13.3", MajPurTest.jar("LEQG", "2.13.3", true), true);
        Files.createDirectories(update.toPath());
        byte[] aLaMain = MajPurTest.jar("LEQG", "2.13.9", true);
        Files.write(pose().toPath(), aLaMain);
        assertEquals(Verification.Type.BLOQUEE, verifier().type());
        assertArrayEquals(aLaMain, Files.readAllBytes(pose().toPath()));
        Files.delete(pose().toPath());
        // plugins/LEQG.jar remplacé à la main serveur allumé
        assertEquals(Verification.Type.BLOQUEE, verifier(base() + "/maj/derniere.json", null, Set.of(), Set.of(), false,
                false).type());
        rienPose();
    }

    @Test
    void uneVersionPlusRecenteRemplaceCelleQuiAttend() throws Exception {
        byte[] j3 = MajPurTest.jar("LEQG", "2.13.3", true);
        publier("2.13.3", j3, true);
        Verification.Resultat r = verifier();
        assertEquals(Verification.Type.TELECHARGEE, r.type());
        byte[] j4 = MajPurTest.jar("LEQG", "2.13.4", true);
        publier("2.13.4", j4, true);
        Verification.Resultat r2 = verifier(base() + "/maj/derniere.json", r.sha256(), Set.of(), Set.of(), false, true);
        assertEquals(Verification.Type.TELECHARGEE, r2.type());
        assertArrayEquals(j4, Files.readAllBytes(pose().toPath()));
        // la précédente reste celle qui tourne (2.13.2), pas la 2.13.3 jamais démarrée
        assertArrayEquals(ancien, Files.readAllBytes(maj.toPath().resolve("precedente/LEQG.jar")));
    }

    /** Sceptique : Paper met en place le premier LEQG qu'il trouve dans plugins/update/, quel que soit son nom. */
    @Test
    void unAutreLeqgSousUnAutreNomBloque() throws Exception {
        publier("2.13.3", MajPurTest.jar("LEQG", "2.13.3", true), true);
        Files.createDirectories(update.toPath());
        byte[] autre = MajPurTest.jar("LEQG", "2.13.1", true);
        Path f = update.toPath().resolve("LEQG (1).jar");
        Files.write(f, autre);
        Files.writeString(update.toPath().resolve("notes.txt"), "pas un jar");
        Files.write(update.toPath().resolve("AutrePlugin.jar"), MajPurTest.jar("Autre", "1.0", true));
        Verification.Resultat r = verifier();
        assertEquals(Verification.Type.BLOQUEE, r.type(), r.message());
        assertTrue(r.message().contains("LEQG (1).jar"), r.message());
        rienPose();
        // un autre plugin seul ne bloque rien
        Files.delete(f);
        assertEquals(Verification.Type.TELECHARGEE, verifier().type());
    }

    /** Sceptique : impossible d'écrire dans plugins/update/ (disque plein…) : rien de posé, aucun morceau laissé. */
    @Test
    void ecritureImpossibleNeLaisseRien() throws Exception {
        publier("2.13.3", MajPurTest.jar("LEQG", "2.13.3", true), true);
        // plugins/update/LEQG.jar est un dossier non vide : le déplacement final échoue
        Files.createDirectories(update.toPath().resolve("LEQG.jar"));
        Files.writeString(update.toPath().resolve("LEQG.jar").resolve("x"), "x");
        Verification.Resultat r = verifier();
        assertEquals(Verification.Type.ERREUR, r.type(), r.message());
        assertFalse(new File(maj, "telechargement.tmp").exists(), "morceau de jar laissé");
        assertTrue(pose().isDirectory());
    }

    /** Sceptique : mise à jour automatique coupée, « leqg maj verifier » regarde seulement (rien n'est téléchargé). */
    @Test
    void coupeeOnRegardeSansTelecharger() throws Exception {
        publier("2.13.3", MajPurTest.jar("LEQG", "2.13.3", true), true);
        String url = base() + "/maj/derniere.json";
        Verification.Resultat r = new Verification(url, "2.13.2", jarEnPlace, update, maj, null, Set.of(), Set.of(), false,
                f -> true, false).executer();
        assertEquals(Verification.Type.DISPONIBLE, r.type(), r.message());
        assertEquals("2.13.3", r.manifeste().version());
        rienPose();
        assertFalse(new File(maj, "precedente").exists());
        // même version : à jour, comme d'habitude
        publier("2.13.2", ancien, true);
        assertEquals(Verification.Type.A_JOUR, new Verification(url, "2.13.2", jarEnPlace, update, maj, null, Set.of(),
                Set.of(), false, f -> true, false).executer().type());
        // leqg maj installer (forcer) télécharge quand même
        publier("2.13.3", MajPurTest.jar("LEQG", "2.13.3", true), true);
        assertEquals(Verification.Type.TELECHARGEE, new Verification(url, "2.13.2", jarEnPlace, update, maj, null,
                Set.of(), Set.of(), true, f -> true, false).executer().type());
    }
}
