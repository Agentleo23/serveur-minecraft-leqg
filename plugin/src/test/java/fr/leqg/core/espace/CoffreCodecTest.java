package fr.leqg.core.espace;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.leqg.core.espace.CoffreCodec.EtatCoffre;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le fichier d'un coffre : aller-retour exact de chaque champ, et jamais de plantage sur un fichier abîmé. */
class CoffreCodecTest {

    private static CoffreCodec.Ok ok(byte[] data) {
        return assertInstanceOf(CoffreCodec.Ok.class, CoffreCodec.decode(data));
    }

    @Test
    void allerRetourDeChaqueChamp() {
        CoffreSurvie c = Coffres.complet();
        byte[] data = CoffreCodec.encode(c, EtatCoffre.EN_COURS);
        CoffreCodec.Ok lu = ok(data);
        assertEquals(c, lu.coffre(), "le coffre relu est identique, champ par champ");
        assertEquals(java.util.List.of(), lu.avertissements());
        // chaque valeur délicate, une par une (flottants, négatifs, chaînes avec accents, effets cachés sur 2 niveaux)
        assertEquals(-1234.567891234, lu.coffre().lieu().x());
        assertEquals(0.123456789f, lu.coffre().corps().progression());
        assertEquals(13.5, lu.coffre().corps().vie());
        assertEquals(-0.0784000015258789, lu.coffre().corps().vy());
        assertEquals("CREATIVE", lu.coffre().corps().modeDeJeu());
        assertEquals(-1, lu.coffre().effets().getFirst().duree(), "durée infinie gardée");
        assertNotNull(lu.coffre().effets().get(1).cache().cache(), "effet caché sur deux niveaux");
        assertEquals(80, lu.coffre().statistiques().size());
        assertEquals(71_999, lu.coffre().statistiques().get("minecraft:time_since_rest"));
        assertEquals("Élodie_42", lu.entete().nom());
        assertEquals(EtatCoffre.EN_COURS, lu.entete().etat());
        assertEquals(c.objets().rangement(), lu.coffre().objets().rangement());
        assertEquals("équipe_rouge", lu.coffre().etiquettes().get(1));
    }

    @Test
    void encodeDecodeRedonneLesMemesOctets() {
        CoffreSurvie c = Coffres.complet();
        for (EtatCoffre e : EtatCoffre.values()) {
            byte[] data = CoffreCodec.encode(c, e);
            byte[] again = CoffreCodec.encode(ok(data).coffre(), e);
            assertArrayEquals(data, again, "octet pour octet (" + e + ")");
        }
        byte[] min = CoffreCodec.encode(Coffres.minimal(Coffres.JOUEUR, "s"), EtatCoffre.RENDU);
        assertArrayEquals(min, CoffreCodec.encode(ok(min).coffre(), EtatCoffre.RENDU));
        assertEquals(EtatCoffre.RENDU, ok(min).entete().etat());
    }

    @Test
    void changerLEtatNeChangePasLeContenu() {
        CoffreSurvie c = Coffres.complet();
        CoffreCodec.Ok lu = ok(CoffreCodec.encode(c, EtatCoffre.EN_COURS));
        CoffreCodec.Ok archived = ok(CoffreCodec.avecEtat(lu, EtatCoffre.RENDU));
        assertEquals(EtatCoffre.RENDU, archived.entete().etat());
        assertEquals(lu.entete().sha256(), archived.entete().sha256());
        assertEquals(c, archived.coffre());
    }

    @Test
    void chaqueOctetAbimeDonneUnEchecOuLeMemeCoffreJamaisUnPlantage() {
        CoffreSurvie c = Coffres.minimal(Coffres.JOUEUR, "20261129-103000-a1b2c3");
        byte[] data = CoffreCodec.encode(c, EtatCoffre.EN_COURS);
        int checksum = 0;
        int sameContent = 0;
        for (int i = 0; i < data.length; i++) {
            for (int bit : new int[]{0x01, 0x20}) {
                byte[] bad = data.clone();
                bad[i] ^= (byte) bit;
                CoffreCodec.Lecture l = CoffreCodec.decode(bad); // ne lève jamais d'exception
                if (l instanceof CoffreCodec.Ok o) {
                    // seulement un champ d'information de l'en-tête (nom, résumé, versions…) : le contenu est intact
                    assertEquals(c, o.coffre(), "octet " + i + " : un coffre lu doit être exactement le bon");
                    sameContent++;
                } else if (((CoffreCodec.Echec) l).probleme() == CoffreCodec.Probleme.CHECKSUM) {
                    checksum++;
                }
            }
        }
        assertTrue(checksum > 0, "les octets du contenu donnent une empreinte fausse");
        assertTrue(sameContent > 0, "les octets de l'en-tête lisible ne cassent pas le contenu");
    }

    @Test
    void unOctetDuContenuAbimeDonneEmpreinte() {
        byte[] data = CoffreCodec.encode(Coffres.complet(), EtatCoffre.EN_COURS);
        String text = new String(data, StandardCharsets.UTF_8);
        int at = text.indexOf("\"contenu\": \"") + 12 + 100;
        byte[] bad = data.clone();
        bad[at] = (byte) (bad[at] == 'A' ? 'B' : 'A');
        CoffreCodec.Echec e = assertInstanceOf(CoffreCodec.Echec.class, CoffreCodec.decode(bad));
        assertEquals(CoffreCodec.Probleme.CHECKSUM, e.probleme(), e.detail());
    }

    @Test
    void fichiersAbimes() {
        byte[] data = CoffreCodec.encode(Coffres.complet(), EtatCoffre.EN_COURS);
        for (byte[] bad : new byte[][]{
                new byte[0],
                new byte[4096],                                     // que des zéros
                Arrays.copyOf(data, data.length / 2),               // tronqué
                Arrays.copyOf(data, 10),
                "{".getBytes(StandardCharsets.UTF_8),
                "[]".getBytes(StandardCharsets.UTF_8),
                "null".getBytes(StandardCharsets.UTF_8),
                "{\"format\": \"un\"}".getBytes(StandardCharsets.UTF_8),
                "{\"format\": 1}".getBytes(StandardCharsets.UTF_8),
                "pas du json du tout".getBytes(StandardCharsets.UTF_8),
                "{\"format\":1,\"session\":\"s\",\"sha256\":\"00\",\"contenu\":\"!!!\"}".getBytes(StandardCharsets.UTF_8)}) {
            CoffreCodec.Lecture l = CoffreCodec.decode(bad);
            CoffreCodec.Echec e = assertInstanceOf(CoffreCodec.Echec.class, l, new String(bad, StandardCharsets.UTF_8));
            assertTrue(e.probleme() == CoffreCodec.Probleme.ILLISIBLE || e.probleme() == CoffreCodec.Probleme.CHECKSUM,
                    e.toString());
        }
        assertInstanceOf(CoffreCodec.Echec.class, CoffreCodec.decode(null));
    }

    @Test
    void unFormatPlusRecentEstRefuse() {
        byte[] data = CoffreCodec.encode(Coffres.complet(), EtatCoffre.EN_COURS);
        JsonObject o = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
        o.addProperty("format", 99);
        CoffreCodec.Echec e = assertInstanceOf(CoffreCodec.Echec.class,
                CoffreCodec.decode(o.toString().getBytes(StandardCharsets.UTF_8)));
        assertEquals(CoffreCodec.Probleme.TROP_RECENT, e.probleme());
        assertTrue(e.detail().contains("99"), e.detail());
    }

    @Test
    void lEnteteDoitParlerDuMemeCoffre() {
        byte[] data = CoffreCodec.encode(Coffres.complet(), EtatCoffre.EN_COURS);
        JsonObject o = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
        o.addProperty("session", "une-autre-session");
        CoffreCodec.Echec e = assertInstanceOf(CoffreCodec.Echec.class,
                CoffreCodec.decode(o.toString().getBytes(StandardCharsets.UTF_8)));
        assertEquals(CoffreCodec.Probleme.CHECKSUM, e.probleme());
    }

    @Test
    void unChampFacultatifAbsentPrendSaValeurParDefautAvecUnAvertissement() {
        byte[] data = CoffreCodec.encode(Coffres.complet(), EtatCoffre.EN_COURS);
        JsonObject root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject payload = JsonParser.parseString(new String(Base64.getDecoder().decode(root.get("contenu").getAsString()),
                StandardCharsets.UTF_8)).getAsJsonObject();
        payload.getAsJsonObject("corps").remove("graine-enchantement");
        payload.remove("statistiques");
        byte[] raw = payload.toString().getBytes(StandardCharsets.UTF_8);
        root.addProperty("contenu", Base64.getEncoder().encodeToString(raw));
        root.addProperty("sha256", CoffreCodec.sha256(raw));
        CoffreCodec.Ok lu = ok(root.toString().getBytes(StandardCharsets.UTF_8));
        assertEquals(0, lu.coffre().corps().graineEnchantement());
        assertTrue(lu.coffre().statistiques().isEmpty());
        assertTrue(lu.avertissements().contains("corps.graine-enchantement absent : valeur par défaut"), lu.avertissements().toString());
        assertTrue(lu.avertissements().contains("statistiques absentes : celles du joueur gardées"), lu.avertissements().toString());
        // un champ indispensable absent : illisible
        payload.getAsJsonObject("objets").remove("coffre-ender");
        raw = payload.toString().getBytes(StandardCharsets.UTF_8);
        root.addProperty("contenu", Base64.getEncoder().encodeToString(raw));
        root.addProperty("sha256", CoffreCodec.sha256(raw));
        CoffreCodec.Echec e = assertInstanceOf(CoffreCodec.Echec.class,
                CoffreCodec.decode(root.toString().getBytes(StandardCharsets.UTF_8)));
        assertEquals(CoffreCodec.Probleme.ILLISIBLE, e.probleme());
    }

    /** Un coffre écrit par la version 2.2.0 (format 1), gardé tel quel : il doit toujours se lire. */
    @Test
    void lesCoffresDuFormat1SeLisentToujours() throws Exception {
        byte[] fixture;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("coffres/format-1.json")) {
            assertNotNull(in, "fixture coffres/format-1.json");
            fixture = in.readAllBytes();
        }
        CoffreCodec.Ok lu = ok(fixture);
        assertEquals(Coffres.complet(), lu.coffre());
        assertArrayEquals(fixture, CoffreCodec.encode(lu.coffre(), lu.entete().etat()),
                "le format 1 s'écrit toujours de la même façon (sinon : nouveau format, nouvelle fixture)");
    }

    @Test
    void leResumeEstEnFrancais() {
        CoffreSurvie c = Coffres.complet();
        assertEquals("23 objets, 4 dans le coffre de l'Ender, niveau 37, 13.5 de vie — minecraft:overworld -1235 63 98765",
                CoffreCodec.resume(c));
        CoffreSurvie one = new CoffreSurvie(c.meta(), c.lieu(), new CoffreSurvie.Objets("", "", "", 0, 41, "", 1, 0),
                c.corps(), c.attributs(), c.modificateurs(), c.effets(), c.statistiques(), null, null, c.etiquettes());
        assertTrue(CoffreCodec.resume(one).startsWith("1 objet, 0 dans le coffre"), CoffreCodec.resume(one));
        assertFalse(CoffreCodec.resume(one).contains("(s)"));
    }
}
