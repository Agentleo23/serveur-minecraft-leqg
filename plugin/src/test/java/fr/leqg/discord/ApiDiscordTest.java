package fr.leqg.discord;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * L'API de bout en bout sur un vrai port (sans serveur Minecraft) : requête chiffrée → réponse chiffrée liée à la
 * requête ; tous les refus de DISCORD.md § 2.3 (404 muet, horloge, rejeu, op inconnue, adresse, force brute, corps
 * géant, route, méthode, lenteur).
 */
class ApiDiscordTest {

    @TempDir
    Path dossier;

    private final SecureRandom rnd = new SecureRandom();
    private final AtomicLong horloge = new AtomicLong(System.currentTimeMillis());
    private final List<String> journalServeur = new ArrayList<>();
    private Enveloppe.Cles cles;
    private JournalEvenements journal;
    private ApiDiscord api;
    private long debut;

    @BeforeEach
    void ouvrir() throws Exception {
        byte[] s = new byte[32];
        rnd.nextBytes(s);
        cles = Enveloppe.deriver(s);
        journal = new JournalEvenements(dossier, w -> { }, horloge::get);
        journal.ouvrir();
        journal.ajouter("demarrage", Map.of("version", "2.5.0"));
        journal.ajouter("maintenance", Map.of("raison", "@everyone [clic](http://x) <click:run_command:/op x>"));
        JsonObject etat = new JsonObject();
        etat.addProperty("version", "2.5.0");
        debut = horloge.get() - 1000;
        OperationsDiscord ops = new OperationsDiscord(() -> etat, journal, d -> { });
        api = new ApiDiscord(0, cles, Set.of(), ops, new AntiForceBrute(), debut, horloge::get, journalServeur::add);
        api.ouvrir();
    }

    @AfterEach
    void fermer() {
        api.fermer();
        journal.fermer();
    }

    private record Rep(int statut, String corps) {
    }

    private Rep http(String brut) throws Exception {
        try (Socket s = new Socket("127.0.0.1", api.port())) {
            s.setSoTimeout(10_000);
            OutputStream out = s.getOutputStream();
            out.write(brut.getBytes(StandardCharsets.UTF_8));
            out.flush();
            InputStream in = s.getInputStream();
            String r = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            if (r.isEmpty()) {
                return new Rep(-1, "");
            }
            int statut = Integer.parseInt(r.substring(9, 12));
            int fin = r.indexOf("\r\n\r\n");
            return new Rep(statut, fin < 0 ? "" : r.substring(fin + 4));
        }
    }

    private Rep post(String corps) throws Exception {
        byte[] b = corps.getBytes(StandardCharsets.UTF_8);
        return http("POST /leqg/v1 HTTP/1.1\r\nHost: x\r\nContent-Type: application/json\r\nContent-Length: " + b.length
                + "\r\n\r\n" + corps);
    }

    private record Envoi(String corps, long t, String n) {
    }

    private Envoi requete(Enveloppe.Cles k, long t, String clair) {
        byte[] nonce = new byte[12];
        rnd.nextBytes(nonce);
        return new Envoi(Enveloppe.scellerRequete(k, t, nonce, clair), t, Enveloppe.b64(nonce));
    }

    private JsonObject appeler(String clair) throws Exception {
        Envoi e = requete(cles, horloge.get(), clair);
        Rep r = post(e.corps());
        assertEquals(200, r.statut(), r.corps());
        return JsonParser.parseString(Enveloppe.ouvrirReponse(cles, r.corps(), e.t(), e.n()).clair()).getAsJsonObject();
    }

    @Test
    void etatEtEvenements() throws Exception {
        JsonObject e = appeler("{\"op\":\"etat\",\"args\":{}}");
        assertEquals("2.5.0", e.get("version").getAsString());
        assertEquals(horloge.get(), e.get("maintenant").getAsLong());
        JsonObject ev = appeler("{\"op\":\"evenements\",\"args\":{\"depuis\":1}}");
        assertEquals(2, ev.get("dernier").getAsLong());
        assertEquals(1, ev.getAsJsonArray("evenements").size());
        assertEquals("@everyone [clic](http://x) <click:run_command:/op x>", ev.getAsJsonArray("evenements").get(0)
                .getAsJsonObject().getAsJsonObject("donnees").get("raison").getAsString(), "texte transmis tel quel");
        assertEquals(2, api.requetes());
        assertEquals("evenements", api.dernierOp());
        assertEquals("127.0.0.1", api.derniereIp());
        assertTrue(api.refus().isEmpty(), api.refus().toString());
    }

    @Test
    void mauvaisSecretOuMessageModifie404Muet() throws Exception {
        byte[] autre = new byte[32];
        rnd.nextBytes(autre);
        Rep r = post(requete(Enveloppe.deriver(autre), horloge.get(), "{\"op\":\"etat\"}").corps());
        assertEquals(404, r.statut());
        assertEquals("", r.corps());
        assertEquals(1L, api.refus().get("secret"));
        Rep r2 = post("{\"v\":1}");
        assertEquals(404, r2.statut());
        assertEquals(1L, api.refus().get("forme"));
    }

    @Test
    void horlogeRefuseeAvecUneReponseChiffree() throws Exception {
        Envoi e = requete(cles, horloge.get() + 120_000, "{\"op\":\"etat\"}");
        Rep r = post(e.corps());
        assertEquals(200, r.statut());
        JsonObject o = JsonParser.parseString(Enveloppe.ouvrirReponse(cles, r.corps(), e.t(), e.n()).clair()).getAsJsonObject();
        assertEquals("horloge", o.get("erreur").getAsString());
        assertEquals(120_000, api.dernierEcartRefuse());
        // datée d'avant le démarrage du module (rejeu d'une requête captée avant un redémarrage)
        Envoi avant = requete(cles, debut - 10, "{\"op\":\"etat\"}");
        assertEquals(200, post(avant.corps()).statut());
        assertEquals(2L, api.refus().get("horloge"));
    }

    @Test
    void rejeu404() throws Exception {
        Envoi e = requete(cles, horloge.get(), "{\"op\":\"etat\"}");
        assertEquals(200, post(e.corps()).statut());
        assertEquals(404, post(e.corps()).statut());
        assertEquals(1L, api.refus().get("rejeu"));
    }

    @Test
    void opsInconnues() throws Exception {
        assertEquals("inconnue", appeler("{\"op\":\"console\",\"args\":{\"commande\":\"op x\"}}").get("erreur").getAsString());
        assertEquals(1L, api.refus().get("inconnue"));
        // les ops prévues plus tard répondent « inconnue » sans compter comme un échec
        for (String op : OperationsDiscord.A_VENIR) {
            assertEquals("inconnue", appeler("{\"op\":\"" + op + "\",\"args\":{}}").get("erreur").getAsString());
        }
        assertEquals(1L, api.refus().get("inconnue"));
        assertEquals("forme", appeler("{\"args\":{}}").get("erreur").getAsString());
    }

    @Test
    void routesMethodesEtTailles() throws Exception {
        assertEquals(404, http("GET / HTTP/1.1\r\nHost: x\r\n\r\n").statut());
        assertEquals(404, http("GET /leqg/v1 HTTP/1.1\r\nHost: x\r\n\r\n").statut());
        assertEquals(404, http("POST /leqg/v2 HTTP/1.1\r\nContent-Length: 0\r\n\r\n").statut());
        assertEquals(404, http("POST /leqg/v1 HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n").statut());
        assertEquals(404, http("POST /leqg/v1 HTTP/1.1\r\nContent-Length: " + (ServeurHttp.MAX_CORPS + 1) + "\r\n\r\n").statut());
        assertEquals(404, http("n'importe quoi\r\n\r\n").statut());
        Rep r = http("GET / HTTP/1.1\r\n\r\n");
        assertFalse(r.corps().contains("LEQG"));
        assertTrue(api.refus().get("http") >= 6);
        assertEquals(0, api.requetes());
    }

    @Test
    void connexionLenteFermeeApresCinqSecondes() throws Exception {
        long t0 = System.currentTimeMillis();
        try (Socket s = new Socket("127.0.0.1", api.port())) {
            s.setSoTimeout(15_000);
            s.getOutputStream().write("POST /leqg/v1 HTTP/1.1\r\n".getBytes(StandardCharsets.UTF_8));
            assertEquals(-1, s.getInputStream().read(), "fermée sans réponse");
        }
        long d = System.currentTimeMillis() - t0;
        assertTrue(d >= 4_500 && d < 9_000, "fermée après " + d + " ms");
        // et pendant ce temps, l'API répond toujours
        assertEquals("2.5.0", appeler("{\"op\":\"etat\"}").get("version").getAsString());
    }

    @Test
    void uneAdresseNePrendPasToutesLesPlaces() throws Exception {
        java.net.InetAddress autre = java.net.InetAddress.getByName("127.0.0.2");
        java.util.List<Socket> lentes = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < ServeurHttp.MAX_PAR_ADRESSE; i++) {
                Socket s = new Socket(java.net.InetAddress.getLoopbackAddress(), api.port(), autre, 0);
                s.getOutputStream().write("POST /leqg/v1 HTTP/1.1\r\n".getBytes(StandardCharsets.UTF_8));
                lentes.add(s);
            }
            Thread.sleep(300);
            // la suivante de la même adresse est fermée tout de suite (pas au bout de 5 s)
            long t0 = System.currentTimeMillis();
            try (Socket s = new Socket(java.net.InetAddress.getLoopbackAddress(), api.port(), autre, 0)) {
                s.setSoTimeout(3_000);
                assertEquals(-1, s.getInputStream().read());
            }
            assertTrue(System.currentTimeMillis() - t0 < 2_000);
            assertTrue(api.refus().getOrDefault("trop", 0L) >= 1);
            // une autre adresse (le bot) passe toujours
            assertEquals("2.5.0", appeler("{\"op\":\"etat\"}").get("version").getAsString());
        } finally {
            for (Socket s : lentes) {
                s.close();
            }
        }
    }

    @Test
    void connexionsTropLentesCompteesCommeEchecs() throws Exception {
        for (int i = 0; i < AntiForceBrute.MAX_ECHECS; i++) {
            api.rejet(ServeurHttp.Rejet.DELAI, "127.0.0.2");
        }
        assertTrue(api.antiForceBrute().bloquee("127.0.0.2", horloge.get()));
        assertEquals(1, journalServeur.size());
        // les autres refus (trop de connexions, forme) ne bloquent pas
        for (int i = 0; i < 3 * AntiForceBrute.MAX_ECHECS; i++) {
            api.rejet(ServeurHttp.Rejet.TROP, "127.0.0.3");
            api.rejet(ServeurHttp.Rejet.FORME, "127.0.0.3");
        }
        assertTrue(!api.antiForceBrute().bloquee("127.0.0.3", horloge.get()));
    }

    @Test
    void beaucoupDAdressesBloqueesNeNoientPasLaConsole() {
        for (int a = 1; a <= 30; a++) {
            for (int i = 0; i < AntiForceBrute.MAX_ECHECS; i++) {
                api.rejet(ServeurHttp.Rejet.DELAI, "127.0.5." + a);
            }
        }
        assertEquals(30, api.antiForceBrute().bloquees(horloge.get()).size());
        assertEquals(ApiDiscord.MAX_LIGNES_BLOCAGE + 1, journalServeur.size(), String.join("\n", journalServeur));
        assertTrue(journalServeur.get(ApiDiscord.MAX_LIGNES_BLOCAGE).contains("leqg discord diag"));
    }

    @Test
    void adressesAutorisees() throws Exception {
        api.adresses(Set.of("203.0.113.10"));
        assertEquals(404, post(requete(cles, horloge.get(), "{\"op\":\"etat\"}").corps()).statut());
        assertEquals(1L, api.refus().get("adresse"));
        api.adresses(Set.of("127.0.0.1"));
        assertEquals("2.5.0", appeler("{\"op\":\"etat\"}").get("version").getAsString());
    }

    @Test
    void forceBrute() throws Exception {
        byte[] autre = new byte[32];
        rnd.nextBytes(autre);
        Enveloppe.Cles faux = Enveloppe.deriver(autre);
        for (int i = 0; i < AntiForceBrute.MAX_ECHECS; i++) {
            assertEquals(404, post(requete(faux, horloge.get(), "{}").corps()).statut());
        }
        assertEquals(1, journalServeur.size());
        assertTrue(journalServeur.get(0).contains("127.0.0.1") && journalServeur.get(0).contains("10 minutes"));
        // même une bonne requête est ignorée maintenant
        assertEquals(404, post(requete(cles, horloge.get(), "{\"op\":\"etat\"}").corps()).statut());
        assertEquals(1L, api.refus().get("bloquee"));
        api.antiForceBrute().toutDebloquer(horloge.get());
        assertEquals("2.5.0", appeler("{\"op\":\"etat\"}").get("version").getAsString());
    }

    @Test
    void nouveauSecret() throws Exception {
        byte[] s = new byte[32];
        rnd.nextBytes(s);
        Enveloppe.Cles nouvelles = Enveloppe.deriver(s);
        Enveloppe.Cles anciennes = cles;
        api.cles(nouvelles);
        assertEquals(404, post(requete(anciennes, horloge.get(), "{\"op\":\"etat\"}").corps()).statut());
        cles = nouvelles;
        assertEquals("2.5.0", appeler("{\"op\":\"etat\"}").get("version").getAsString());
    }

    @Test
    void fermeLibereLePort() throws Exception {
        int port = api.port();
        api.fermer();
        assertFalse(api.ouverte());
        try (java.net.ServerSocket s = new java.net.ServerSocket(port)) {
            assertEquals(port, s.getLocalPort(), "le port est libre tout de suite");
        }
    }
}
