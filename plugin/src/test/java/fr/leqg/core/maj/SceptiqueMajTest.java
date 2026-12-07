package fr.leqg.core.maj;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Contre-vérification sceptique de la mise à jour automatique (2.13.2). */
class SceptiqueMajTest {

    /** Un site qui envoie les en-têtes puis quelques octets, et se tait : le téléchargement ne doit pas rester bloqué. */
    @Test
    void unSiteQuiSeTaitEnPleinTelechargementNeBloquePas() throws Exception {
        try (ServerSocket ss = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
            Thread t = new Thread(() -> {
                try (Socket s = ss.accept()) {
                    InputStream in = s.getInputStream();
                    in.read(new byte[4096]);
                    OutputStream o = s.getOutputStream();
                    o.write(("HTTP/1.1 200 OK\r\nContent-Length: 100000\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    o.write(new byte[10]);
                    o.flush();
                    Thread.sleep(60_000);
                } catch (Exception ignored) {
                    // fin du test
                }
            });
            t.setDaemon(true);
            t.start();
            URI u = URI.create("http://127.0.0.1:" + ss.getLocalPort() + "/LEQG.jar");
            Telechargeur.Reponse r = assertTimeoutPreemptively(Duration.ofSeconds(30),
                    () -> new Telechargeur("test").lire(u, u, 200_000, Duration.ofSeconds(2)));
            assertFalse(r.reussie());
            assertEquals(Telechargeur.Echec.RESEAU, r.echec(), r.raison());
        }
    }

    /** Paper n'a pas mis notre fichier en place malgré un redémarrage : on abandonne au lieu de redémarrer en boucle. */
    @Test
    void pasDeBoucleSiPaperNeMetPasLaVersionEnPlace() {
        long pose = 1_000_000L;
        assertTrue(MajAuto.paperNeLaPasMiseEnPlace(true, pose + 60_000, pose)); // redémarré depuis : abandon
        assertFalse(MajAuto.paperNeLaPasMiseEnPlace(true, pose - 60_000, pose)); // simple rechargement du plugin
        assertFalse(MajAuto.paperNeLaPasMiseEnPlace(false, pose + 60_000, pose));
        assertFalse(MajAuto.paperNeLaPasMiseEnPlace(true, 0, pose)); // démarrage inconnu : on ne conclut rien
        assertFalse(MajAuto.paperNeLaPasMiseEnPlace(true, pose + 1, 0));
    }

    /** L'horloge recule : la prochaine vérification ne part pas à des jours. */
    @Test
    void horlogeQuiRecule() {
        long now = 10_000_000_000L;
        assertEquals(now + 3 * 3_600_000L, MajAuto.prochaineBornee(now + 3 * 3_600_000L, now, 3));
        assertEquals(now, MajAuto.prochaineBornee(now + 5L * 24 * 3_600_000L, now, 3));
        assertEquals(now - 5, MajAuto.prochaineBornee(now - 5, now, 3));
    }

    /** Retour en arrière après un plantage : jamais d'arrêt tout seul si l'hébergeur ne relance pas. */
    @Test
    void secoursSansArretSiLHebergeurNeRelancePas() {
        assertTrue(MajAuto.hebergeurRelance(null));
        org.bukkit.configuration.file.YamlConfiguration c = new org.bukkit.configuration.file.YamlConfiguration();
        c.set("fin", "redemarrage");
        assertTrue(MajAuto.hebergeurRelance(c));
        c.set("fin", "arret");
        assertFalse(MajAuto.hebergeurRelance(c));
    }

    /** Refusée (leqg maj annuler) pendant son téléchargement : pas gardée, sauf leqg maj installer. */
    @Test
    void refuseePendantLeTelechargement() {
        assertTrue(MajAuto.refuseePendantLeTelechargement("2.13.3", false, Set.of("2.13.3"), Set.of()));
        assertTrue(MajAuto.refuseePendantLeTelechargement("2.13.3", false, Set.of(), Set.of("2.13.3")));
        assertFalse(MajAuto.refuseePendantLeTelechargement("2.13.3", true, Set.of("2.13.3"), Set.of()));
        assertFalse(MajAuto.refuseePendantLeTelechargement("2.13.4", false, Set.of("2.13.3"), Set.of()));
    }

    /** L'admin remet l'ancien jar à la main : la version retirée ne se réinstalle pas trois heures plus tard. */
    @Test
    void retourALaMainPasReinstalle() throws Exception {
        assertEquals("2.13.3", MajAuto.revenueALaMain("2.13.3", "2.13.2", null));
        assertEquals(null, MajAuto.revenueALaMain("2.13.2", "2.13.3", null)); // mise à jour normale
        assertEquals(null, MajAuto.revenueALaMain("2.13.2", "2.13.2", null));
        assertEquals(null, MajAuto.revenueALaMain(null, "2.13.2", null)); // premier démarrage
        EtatMaj.Attente retour = new EtatMaj.Attente("2.13.4", "2.13.3", "x", java.util.List.of(), 1, true);
        assertEquals(null, MajAuto.revenueALaMain("2.13.4", "2.13.3", retour)); // retour automatique : déjà « échouée »
        // et c'est retenu d'un démarrage à l'autre
        java.nio.file.Path f = java.nio.file.Files.createTempDirectory("maj").resolve("etat.properties");
        EtatMaj e = new EtatMaj();
        e.tourne = "2.13.10";
        assertTrue(e.ecrire(f));
        assertEquals("2.13.10", EtatMaj.lire(f).tourne);
    }

    /** Les notes du manifeste finissent souvent par un point : pas de « .. » dans la console. */
    @Test
    void pasDeDoublePoint() {
        assertEquals("Version de banc", MajAuto.sansPoint("Version de banc."));
        assertEquals("Rien", MajAuto.sansPoint("Rien"));
        assertEquals("Et voilà...", MajAuto.sansPoint("Et voilà..."));
    }
}
