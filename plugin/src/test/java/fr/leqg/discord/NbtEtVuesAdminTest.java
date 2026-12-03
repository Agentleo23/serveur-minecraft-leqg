package fr.leqg.discord;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.AbstractMap;
import java.util.List;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** L4 (2.5.3) : lecture du fichier d'un joueur hors ligne, et forme des réponses inventaire / fiche. */
class NbtEtVuesAdminTest {

    /** Un petit écrivain NBT, pour fabriquer un fichier de joueur comme celui de Minecraft 26.3. */
    private static final class Ecrivain {
        final ByteArrayOutputStream b = new ByteArrayOutputStream();
        final DataOutputStream d = new DataOutputStream(b);

        Ecrivain tag(int type, String nom) throws IOException {
            d.writeByte(type);
            d.writeUTF(nom);
            return this;
        }

        Ecrivain chaine(String nom, String v) throws IOException {
            tag(8, nom);
            d.writeUTF(v);
            return this;
        }

        Ecrivain entier(String nom, int v) throws IOException {
            tag(3, nom);
            d.writeInt(v);
            return this;
        }

        Ecrivain octet(String nom, int v) throws IOException {
            tag(1, nom);
            d.writeByte(v);
            return this;
        }

        Ecrivain fin() throws IOException {
            d.writeByte(0);
            return this;
        }
    }

    private static byte[] gzip(byte[] b) throws IOException {
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        try (GZIPOutputStream g = new GZIPOutputStream(z)) {
            g.write(b);
        }
        return z.toByteArray();
    }

    /** Racine : DataVersion, Pos, Dimension, Health, Inventory (2 objets), equipment.head, EnderItems (vide). */
    private static byte[] fichier() throws IOException {
        Ecrivain e = new Ecrivain();
        e.tag(10, "");
        e.entier("DataVersion", 5023);
        e.tag(9, "Pos");
        e.d.writeByte(6);
        e.d.writeInt(3);
        e.d.writeDouble(305.5);
        e.d.writeDouble(121.0);
        e.d.writeDouble(-301.25);
        e.chaine("Dimension", "minecraft:the_nether");
        e.tag(5, "Health");
        e.d.writeFloat(13.5f);
        e.tag(9, "Inventory");
        e.d.writeByte(10);
        e.d.writeInt(2);
        e.octet("Slot", 0).chaine("id", "minecraft:netherite_sword").entier("count", 1);
        e.tag(10, "components").entier("minecraft:damage", 50).chaine("minecraft:custom_name", "Épée de Léo").fin();
        e.fin();
        e.octet("Slot", 35).chaine("id", "minecraft:torch").entier("count", 63).fin();
        e.tag(10, "equipment");
        e.tag(10, "head").chaine("id", "minecraft:turtle_helmet").entier("count", 1).fin();
        e.fin();
        e.tag(9, "EnderItems");
        e.d.writeByte(0);
        e.d.writeInt(0);
        e.tag(11, "UUID");
        e.d.writeInt(4);
        for (int i = 0; i < 4; i++) {
            e.d.writeInt(i);
        }
        e.fin();
        return e.b.toByteArray();
    }

    @Test
    void lireUnFichierDeJoueur() throws IOException {
        for (byte[] brut : List.of(fichier(), gzip(fichier()))) {
            Nbt.Fichier f = Nbt.lire(brut);
            Nbt.Compose r = f.racine();
            assertEquals(5023, Nbt.nombre(r, "DataVersion").intValue());
            assertEquals(List.of(305.5, 121.0, -301.25), Nbt.liste(r, "Pos"));
            assertEquals("minecraft:the_nether", Nbt.texte(r, "Dimension"));
            assertEquals(13.5, Nbt.nombre(r, "Health", 0), 1e-6);
            List<?> inv = Nbt.liste(r, "Inventory");
            assertEquals(2, inv.size());
            Nbt.Compose epee = Nbt.compose(inv.get(0));
            assertEquals("Épée de Léo", Nbt.texte(Nbt.compose(epee, "components"), "minecraft:custom_name"));
            assertEquals("minecraft:turtle_helmet", Nbt.texte(Nbt.compose(Nbt.compose(r, "equipment"), "head"), "id"));
            assertTrue(Nbt.liste(r, "EnderItems").isEmpty());
            // mauvais type = absent, jamais d'exception
            assertNull(Nbt.texte(r, "Health"));
            assertNull(Nbt.compose(r, "Pos"));
            assertTrue(Nbt.liste(r, "Dimension").isEmpty());

            // l'objet seul, au format de ItemStack.serializeAsBytes : son contenu d'origine + DataVersion
            byte[] seul = Nbt.objetAutonome(f, epee, 5023);
            assertEquals(0x1f, seul[0] & 0xff, "compressé");
            Nbt.Compose relu = Nbt.lire(seul).racine();
            assertEquals("minecraft:netherite_sword", Nbt.texte(relu, "id"));
            assertEquals(5023, Nbt.nombre(relu, "DataVersion").intValue());
            assertEquals(0, Nbt.nombre(relu, "Slot").intValue());
            assertEquals(50, Nbt.nombre(Nbt.compose(relu, "components"), "minecraft:damage").intValue());
        }
    }

    @Test
    void fichiersAbimes() throws IOException {
        byte[] b = fichier();
        // tronqué n'importe où : une IOException, jamais autre chose
        for (int n = 0; n < b.length - 1; n += 7) {
            byte[] t = java.util.Arrays.copyOf(b, n);
            assertThrows(IOException.class, () -> Nbt.lire(t), "tronqué à " + n);
        }
        assertThrows(IOException.class, () -> Nbt.lire(new byte[]{8, 0, 0}), "racine qui n'est pas un compound");
        // liste annoncée immense : refusée sans tout allouer
        Ecrivain e = new Ecrivain();
        e.tag(10, "").tag(9, "L");
        e.d.writeByte(10);
        e.d.writeInt(Integer.MAX_VALUE);
        assertThrows(IOException.class, () -> Nbt.lire(e.b.toByteArray()));
        // imbrication sans fin
        Ecrivain p = new Ecrivain();
        p.tag(10, "");
        for (int i = 0; i < 200; i++) {
            p.tag(10, "x");
        }
        assertThrows(IOException.class, () -> Nbt.lire(p.b.toByteArray()));
    }

    @Test
    void textesLibresNettoyes() {
        assertEquals("Épée de Léo", VuesAdmin.nettoyer("  Épée\n de‮ Léo\u0000 "));
        assertNull(VuesAdmin.nettoyer("​\u0007 "));
        assertNull(VuesAdmin.nettoyer(null));
        String long60 = "a".repeat(60);
        String n = VuesAdmin.nettoyer(long60);
        assertEquals(VuesAdmin.TEXTE_MAX, n.codePointCount(0, n.length()));
        assertTrue(n.endsWith("…"));
        // emojis (hors du plan de base) gardés entiers
        assertEquals("📻 radio", VuesAdmin.nettoyer("📻 radio"));
    }

    @Test
    void objetEnJson() {
        VuesAdmin.ObjetVu epee = new VuesAdmin.ObjetVu("minecraft:diamond_sword", 1, "Excalibur",
                List.of(new AbstractMap.SimpleEntry<>("minecraft:sharpness", 5),
                        new AbstractMap.SimpleEntry<>("autre:truc", 2)), 123, 1561, false, null, null, null);
        JsonObject j = VuesAdmin.enJson(epee);
        assertEquals("{\"id\":\"minecraft:diamond_sword\",\"n\":1,\"nom\":\"Excalibur\",\"enchantements\":[[\"sharpness\",5],"
                + "[\"autre:truc\",2]],\"usure\":[123,1561]}", j.toString());
        VuesAdmin.ObjetVu torche = new VuesAdmin.ObjetVu("minecraft:torch", 63, null, List.of(), 0, 0, false, null, null,
                null);
        assertEquals("{\"id\":\"minecraft:torch\",\"n\":63}", VuesAdmin.enJson(torche).toString());
        VuesAdmin.ObjetVu incassable = new VuesAdmin.ObjetVu("minecraft:bow", 1, null, List.of(), 5, 384, true, null,
                "objet", null);
        assertEquals("{\"id\":\"minecraft:bow\",\"n\":1,\"incassable\":true,\"leqg\":\"objet\"}",
                VuesAdmin.enJson(incassable).toString());
        VuesAdmin.ObjetVu livre = new VuesAdmin.ObjetVu("minecraft:written_book", 1, null, List.of(), 0, 0, false,
                "Carnet", null, null);
        assertEquals("Carnet", VuesAdmin.enJson(livre).get("livre").getAsString());
        // boîte : un seul niveau, chaque objet avec sa case ; une boîte dans la boîte n'est pas ouverte
        VuesAdmin.ObjetVu interieure = new VuesAdmin.ObjetVu("minecraft:shulker_box", 1, null, List.of(), 0, 0, false,
                null, null, List.of(new VuesAdmin.Case(0, torche)));
        VuesAdmin.ObjetVu boite = new VuesAdmin.ObjetVu("minecraft:shulker_box", 1, null, List.of(), 0, 0, false, null,
                null, List.of(new VuesAdmin.Case(3, epee), new VuesAdmin.Case(26, interieure)));
        JsonObject b = VuesAdmin.cases(List.of(new VuesAdmin.Case(1, boite)), true).get(0).getAsJsonObject();
        assertEquals(1, b.get("case").getAsInt());
        assertEquals(3, b.getAsJsonArray("contenu").get(0).getAsJsonObject().get("case").getAsInt());
        assertFalse(b.getAsJsonArray("contenu").get(1).getAsJsonObject().has("contenu"));
        // usure bornée
        VuesAdmin.ObjetVu trop = new VuesAdmin.ObjetVu("minecraft:elytra", 1, null, List.of(), 900, 432, false, null,
                null, null);
        assertEquals("[432,432]", VuesAdmin.enJson(trop).get("usure").toString());
    }

    @Test
    void dimensionsCarteModesEffets() {
        assertEquals("surface", VuesAdmin.dimension("minecraft:overworld"));
        assertEquals("nether", VuesAdmin.dimension("minecraft:the_nether"));
        assertEquals("end", VuesAdmin.dimension("minecraft:the_end"));
        assertEquals("minijeux", VuesAdmin.dimension("leqg:minijeux"));
        assertEquals("inconnue", VuesAdmin.dimension(null));
        assertEquals("https://carte.exemple.fr/?world=minecraft_overworld&zoom=4&x=1204&z=-3381",
                VuesAdmin.lienCarte("https://carte.exemple.fr", "minecraft:overworld", 1204.7, -3380.2));
        assertEquals("http://1.2.3.4:8123/?world=minecraft_the_nether&zoom=4&x=0&z=-1",
                VuesAdmin.lienCarte(" http://1.2.3.4:8123/?world=x#y ", "minecraft:the_nether", 0.4, -0.5));
        assertNull(VuesAdmin.lienCarte("", "minecraft:overworld", 0, 0), "carte.lien vide");
        assertNull(VuesAdmin.lienCarte("https://c.fr", "leqg:minijeux", 0, 0), "les mini-jeux ne sont pas sur la carte");
        assertEquals("survie", VuesAdmin.modeDeJeu("SURVIVAL"));
        assertEquals("creatif", VuesAdmin.modeDeJeu("1"));
        assertEquals("spectateur", VuesAdmin.modeDeJeu("SPECTATOR"));
        assertEquals("inconnu", VuesAdmin.modeDeJeu(null));
        assertEquals("{\"type\":\"speed\",\"niveau\":3,\"secondes\":290}",
                VuesAdmin.effet("minecraft:speed", 2, 5810).toString());
        assertEquals(-1, VuesAdmin.effet("NIGHT_VISION", 0, -1).get("secondes").getAsInt());
        assertEquals(13.5, VuesAdmin.dixieme(13.4999));
        assertNotNull(VuesAdmin.dixieme(Double.NaN));
    }
}
