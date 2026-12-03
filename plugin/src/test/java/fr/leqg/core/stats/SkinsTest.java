package fr.leqg.core.stats;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le skin vu en jeu (2.5.2) : décodage de la propriété textures, règle d'hôte, fichier skins.json. */
class SkinsTest {

    @TempDir
    Path dir;

    private static final String HEX = "1a4af718455d4aab528e7a61f86fa25e6a369d1768dcb13f7df319a713eb810b";
    private static final String URL = "https://textures.minecraft.net/texture/" + HEX;
    private final UUID a = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID b = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private final List<String> avert = new ArrayList<>();

    /** Une propriété textures comme celles de Mojang (ou de SkinsRestorer). */
    static String textures(String url, String modele) {
        String meta = modele == null ? "" : ",\"metadata\":{\"model\":\"" + modele + "\"}";
        String json = "{\"timestamp\":1764700000000,\"profileId\":\"0123\",\"profileName\":\"Adou\","
                + "\"signatureRequired\":true,\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"" + meta + "},"
                + "\"CAPE\":{\"url\":\"http://textures.minecraft.net/texture/abc\"}}}";
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void decodeUneVraiePropriete() {
        Skins.Skin s = Skins.depuisTextures(textures("http://textures.minecraft.net/texture/" + HEX, null));
        assertEquals(new Skins.Skin(URL, "classic"), s); // http → https, sans metadata : classic
        assertEquals("slim", Skins.depuisTextures(textures(URL, "slim")).modele());
        assertEquals("slim", Skins.depuisTextures(textures(URL, "SLIM")).modele());
        assertEquals("classic", Skins.depuisTextures(textures(URL, "autre")).modele());
        JsonObject j = s.enJson();
        assertEquals(URL, j.get("url").getAsString());
        assertEquals("classic", j.get("modele").getAsString());
    }

    @Test
    void base64AvecRetoursALaLigneOuSansRembourrage() {
        String t = textures(URL, "slim");
        String coupe = t.substring(0, 40) + "\n" + t.substring(40);
        assertEquals("slim", Skins.depuisTextures(coupe).modele());
        String sansEgal = t.replace("=", "");
        assertEquals(URL, Skins.depuisTextures(sansEgal).url());
    }

    @Test
    void reglesDHote() {
        assertEquals(URL, Skins.urlValide(URL));
        assertEquals(URL, Skins.urlValide("http://textures.minecraft.net/texture/" + HEX));
        assertEquals(URL, Skins.urlValide("HTTPS://Textures.Minecraft.NET/texture/" + HEX));
        assertNull(Skins.urlValide("https://evil.example/texture/" + HEX));
        assertNull(Skins.urlValide("https://textures.minecraft.net.evil.example/texture/" + HEX));
        assertNull(Skins.urlValide("https://user@textures.minecraft.net/texture/" + HEX));
        assertNull(Skins.urlValide("https://textures.minecraft.net:8080/texture/" + HEX));
        assertNull(Skins.urlValide("https://textures.minecraft.net/texture/" + HEX + "?x=1"));
        assertNull(Skins.urlValide("https://textures.minecraft.net/texture/" + HEX + "#x"));
        assertNull(Skins.urlValide("https://textures.minecraft.net/texture/../skin/" + HEX));
        assertNull(Skins.urlValide("https://textures.minecraft.net/texture/zz"));
        assertNull(Skins.urlValide("https://textures.minecraft.net/texture/"));
        assertNull(Skins.urlValide("https://textures.minecraft.net/texture/" + "a".repeat(129)));
        assertEquals("https://textures.minecraft.net/texture/" + "a".repeat(128),
                Skins.urlValide("https://textures.minecraft.net/texture/" + "a".repeat(128)));
        assertNull(Skins.urlValide("ftp://textures.minecraft.net/texture/" + HEX));
        assertNull(Skins.urlValide("file:///etc/passwd"));
        assertNull(Skins.urlValide("//textures.minecraft.net/texture/" + HEX));
        assertNull(Skins.urlValide(null));
        assertNull(Skins.urlValide("pas une adresse"));
        assertNull(Skins.depuisTextures(textures("https://evil.example/texture/" + HEX, "slim")));
    }

    @Test
    void proprieteAbimeeOuIncomplete() {
        assertNull(Skins.depuisTextures(null));
        assertNull(Skins.depuisTextures(""));
        assertNull(Skins.depuisTextures("%%% pas du base64 %%%"));
        assertNull(Skins.depuisTextures(Base64.getEncoder().encodeToString("pas du json {".getBytes())));
        assertNull(Skins.depuisTextures(Base64.getEncoder().encodeToString("[1,2]".getBytes())));
        assertNull(Skins.depuisTextures(Base64.getEncoder().encodeToString("{\"textures\":{}}".getBytes())));
        assertNull(Skins.depuisTextures(Base64.getEncoder().encodeToString(
                "{\"textures\":{\"SKIN\":{\"url\":42}}}".getBytes())));
        assertNull(Skins.depuisTextures(Base64.getEncoder().encodeToString(
                "{\"textures\":{\"SKIN\":{\"url\":{\"x\":1}}}}".getBytes())));
        assertNull(Skins.depuisTextures("A".repeat(40_000)));
    }

    @Test
    void valeurGardeeHorsLigneEtRelue() throws Exception {
        Path f = dir.resolve("skins.json");
        Skins s = new Skins(f, avert::add);
        assertTrue(s.noter(a, textures(URL, "slim")));
        assertFalse(s.noter(a, textures(URL, "slim"))); // même valeur : rien
        assertFalse(s.noter(a, null)); // profil sans textures : la valeur gardée reste
        assertEquals("slim", s.de(a).modele());
        assertNull(s.de(b));
        assertTrue(s.sauver());
        assertFalse(s.sauver()); // rien de nouveau
        s.oublierBrute(a); // déconnexion

        Skins relu = new Skins(f, avert::add);
        relu.charger();
        assertEquals(new Skins.Skin(URL, "slim"), relu.de(a));
        assertNull(relu.de(b));
        assertTrue(avert.isEmpty(), avert.toString());

        // un nouveau skin (SkinsRestorer) remplace l'ancien
        String autre = "https://textures.minecraft.net/texture/abcdef";
        assertTrue(relu.noter(a, textures(autre, null)));
        assertEquals(new Skins.Skin(autre, "classic"), relu.de(a));
        // une propriété abîmée ne remplace pas le skin connu
        assertFalse(relu.noter(a, "abîmé"));
        assertEquals(autre, relu.de(a).url());
        assertTrue(relu.sauver());
        JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
        assertEquals(autre, o.getAsJsonObject("joueurs").getAsJsonObject(a.toString()).get("url").getAsString());
    }

    @Test
    void fichierAbimeMisDeCote() throws Exception {
        Path f = dir.resolve("skins.json");
        Files.writeString(f, "{ pas du json");
        Skins s = new Skins(f, avert::add);
        s.charger();
        assertNull(s.de(a));
        assertEquals(1, avert.size());
        assertTrue(avert.get(0).contains("skins.json"), avert.toString());
        assertTrue(Files.exists(dir.resolve("skins.json.illisible")));
        assertFalse(Files.exists(f));
        assertTrue(s.noter(a, textures(URL, null)));
        assertTrue(s.sauver());
        Skins relu = new Skins(f, avert::add);
        relu.charger();
        assertEquals(URL, relu.de(a).url());
    }

    @Test
    void entreesDouteusesIgnoreesALaLecture() throws Exception {
        Path f = dir.resolve("skins.json");
        Files.writeString(f, "{\"version\":1,\"joueurs\":{"
                + "\"" + a + "\":{\"url\":\"https://evil.example/texture/" + HEX + "\",\"modele\":\"slim\"},"
                + "\"" + b + "\":{\"url\":\"http://textures.minecraft.net/texture/" + HEX + "\",\"modele\":\"bizarre\"},"
                + "\"pas-un-uuid\":{\"url\":\"" + URL + "\"},"
                + "\"33333333-3333-3333-3333-333333333333\":42}}");
        Skins s = new Skins(f, avert::add);
        s.charger();
        assertNull(s.de(a)); // hôte refusé
        assertEquals(new Skins.Skin(URL, "classic"), s.de(b)); // http → https, modèle inconnu → classic
        assertEquals(1, s.taille());
        assertTrue(avert.isEmpty(), avert.toString());
    }

    @Test
    void pasDeFichierPasDAvertissement() {
        Skins s = new Skins(dir.resolve("skins.json"), avert::add);
        s.charger();
        assertEquals(0, s.taille());
        assertFalse(s.sauver());
        assertFalse(Files.exists(dir.resolve("skins.json")));
        assertTrue(avert.isEmpty());
    }

    @Test
    void plusieursFils() throws Exception {
        Path f = dir.resolve("skins.json");
        Skins s = new Skins(f, avert::add);
        ExecutorService ex = Executors.newFixedThreadPool(8);
        CountDownLatch fin = new CountDownLatch(8);
        for (int t = 0; t < 8; t++) {
            int n = t;
            ex.execute(() -> {
                for (int i = 0; i < 200; i++) {
                    UUID id = new UUID(n, i);
                    s.noter(id, textures("https://textures.minecraft.net/texture/" + Integer.toHexString(n * 1000 + i),
                            i % 2 == 0 ? "slim" : null));
                    s.de(id);
                    if (i % 50 == 0) {
                        s.sauver();
                    }
                }
                fin.countDown();
            });
        }
        assertTrue(fin.await(30, TimeUnit.SECONDS));
        ex.shutdown();
        s.sauver();
        assertEquals(1600, s.taille());
        Skins relu = new Skins(f, avert::add);
        relu.charger();
        assertEquals(1600, relu.taille());
        assertEquals("slim", relu.de(new UUID(3, 10)).modele());
        assertEquals("classic", relu.de(new UUID(3, 11)).modele());
        assertTrue(avert.isEmpty(), avert.toString());
    }

    /** Contre-vérification : « /skin clear » (ou un compte sans skin) donne des textures sans SKIN → l'ancien skin part. */
    @Test
    void skinParDefautOublieLAncien() throws Exception {
        Path f = dir.resolve("skins.json");
        Skins s = new Skins(f, avert::add);
        assertTrue(s.noter(a, textures(URL, "slim")));
        String sansSkin = Base64.getEncoder().encodeToString(
                "{\"timestamp\":1,\"profileName\":\"Adou\",\"textures\":{}}".getBytes(StandardCharsets.UTF_8));
        assertTrue(s.noter(a, sansSkin));
        assertNull(s.de(a));
        assertTrue(s.sauver());
        Skins relu = new Skins(f, avert::add);
        relu.charger();
        assertNull(relu.de(a));
        // abîmée, mauvais hôte ou pas de propriété : on ne sait rien, la valeur gardée reste
        assertTrue(s.noter(b, textures(URL, null)));
        assertFalse(s.noter(b, "pas du base64 !"));
        assertFalse(s.noter(b, textures("https://evil.example/texture/" + HEX, null)));
        assertFalse(s.noter(b, Base64.getEncoder().encodeToString("{\"pas\":\"de textures\"}".getBytes(StandardCharsets.UTF_8))));
        assertFalse(s.noter(b, null));
        assertEquals(URL, s.de(b).url());
        // un joueur jamais vu, skin par défaut : rien à changer
        assertFalse(s.noter(UUID.randomUUID(), sansSkin));
        assertTrue(avert.isEmpty());
    }
}
