package fr.leqg.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * L'enveloppe chiffrée (DISCORD.md § 2.3), jouée avec les vecteurs communs {@code vecteurs-discord-v1.json} fabriqués
 * par le client Node de référence (tools/dev/discord/vecteurs.js) : Java et Node chiffrent pareil, octet pour octet.
 */
class EnveloppeTest {

    static JsonObject vecteurs() throws Exception {
        try (InputStream in = EnveloppeTest.class.getClassLoader().getResourceAsStream("vecteurs-discord-v1.json")) {
            assertNotNull(in, "vecteurs-discord-v1.json doit être dans les ressources de test");
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    static Enveloppe.Cles cles(JsonObject v) throws Exception {
        return Enveloppe.deriver(Enveloppe.deb64(v.get("secret").getAsString()));
    }

    @Test
    void lesClesSontCellesDuClientNode() throws Exception {
        JsonObject v = vecteurs();
        assertEquals(Enveloppe.INFO_REQUETE, v.get("infoRequete").getAsString());
        assertEquals(Enveloppe.INFO_REPONSE, v.get("infoReponse").getAsString());
        Enveloppe.Cles k = cles(v);
        assertEquals(v.get("cleRequete").getAsString(), HexFormat.of().formatHex(k.requete().getEncoded()));
        assertEquals(v.get("cleReponse").getAsString(), HexFormat.of().formatHex(k.reponse().getEncoded()));
    }

    @Test
    void requetes() throws Exception {
        JsonObject v = vecteurs();
        Enveloppe.Cles k = cles(v);
        JsonArray a = v.getAsJsonArray("requetes");
        assertEquals(3, a.size());
        for (JsonElement e : a) {
            JsonObject r = e.getAsJsonObject();
            long t = r.get("t").getAsLong();
            byte[] nonce = Enveloppe.deb64(r.get("nonce").getAsString());
            String clair = r.get("clair").getAsString();
            assertEquals(r.get("aad").getAsString(), Enveloppe.aadRequete(t, r.get("nonce").getAsString()));
            // même enveloppe, champ par champ et texte entier
            assertEquals(r.get("enveloppe").getAsString(), Enveloppe.scellerRequete(k, t, nonce, clair));
            Enveloppe.Ouverte o = Enveloppe.ouvrirRequete(k, r.get("enveloppe").getAsString());
            assertEquals(clair, o.clair());
            assertEquals(t, o.t());
            assertEquals(r.get("nonce").getAsString(), o.n());
        }
    }

    @Test
    void reponses() throws Exception {
        JsonObject v = vecteurs();
        Enveloppe.Cles k = cles(v);
        for (JsonElement e : v.getAsJsonArray("reponses")) {
            JsonObject r = e.getAsJsonObject();
            long tReq = r.get("tRequete").getAsLong();
            String nReq = r.get("nRequete").getAsString();
            String env = Enveloppe.scellerReponse(k, tReq, nReq, r.get("t").getAsLong(),
                    Enveloppe.deb64(r.get("nonce").getAsString()), r.get("clair").getAsString());
            assertEquals(r.get("enveloppe").getAsString(), env);
            assertEquals(r.get("clair").getAsString(), Enveloppe.ouvrirReponse(k, env, tReq, nReq).clair());
            // liée à SA requête
            Enveloppe.Refus x = assertThrows(Enveloppe.Refus.class, () -> Enveloppe.ouvrirReponse(k, env, tReq + 1, nReq));
            assertEquals(Enveloppe.Raison.SECRET, x.raison());
        }
    }

    @Test
    void enveloppesRefusees() throws Exception {
        JsonObject v = vecteurs();
        Enveloppe.Cles k = cles(v);
        JsonArray a = v.getAsJsonArray("refusees");
        assertTrue(a.size() >= 10);
        for (JsonElement e : a) {
            JsonObject r = e.getAsJsonObject();
            Enveloppe.Refus x = assertThrows(Enveloppe.Refus.class,
                    () -> Enveloppe.ouvrirRequete(k, r.get("enveloppe").getAsString()), r.get("note").getAsString());
            assertEquals(Enveloppe.Raison.valueOf(r.get("raison").getAsString()), x.raison(), r.get("note").getAsString());
        }
    }

    @Test
    void base64UrlAvecOuSansRemplissage() throws Exception {
        byte[] b = {1, 2, 3, 4, 5};
        assertEquals("AQIDBAU", Enveloppe.b64(b));
        assertArrayEquals(b, Enveloppe.deb64("AQIDBAU"));
        assertArrayEquals(b, Enveloppe.deb64("AQIDBAU="));
    }

    @Test
    void secretDeMauvaiseTaille() {
        assertThrows(IllegalArgumentException.class, () -> Enveloppe.deriver(new byte[31]));
        assertThrows(IllegalArgumentException.class, () -> Enveloppe.deriver(null));
    }
}
