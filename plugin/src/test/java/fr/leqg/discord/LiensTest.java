package fr.leqg.discord;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le fichier des liens : unicité des deux côtés, relecture, fichier illisible mis de côté. */
class LiensTest {

    @TempDir
    Path dir;

    private final List<String> avert = new ArrayList<>();
    private final UUID a = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final UUID b = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String DA = "100000000000000001";
    private static final String DB = "100000000000000002";

    private Liens nouveaux() {
        return new Liens(dir.resolve("liens.yml"), avert::add);
    }

    @Test
    void uniciteDesDeuxCotes() {
        Liens l = nouveaux();
        assertEquals(Liens.Issue.LIE, l.lier(new Liens.Lien(a, "Adou", DA, "adou", 1, "")));
        assertEquals(Liens.Issue.DISCORD_DEJA_LIE, l.lier(new Liens.Lien(b, "Bob", DA, "adou", 2, "")));
        assertEquals(Liens.Issue.COMPTE_DEJA_LIE, l.lier(new Liens.Lien(a, "Adou", DB, "bob", 3, "")));
        assertEquals(1, l.taille());
        assertEquals(a, l.parDiscord(DA).uuid());
        assertEquals(DA, l.parUuid(a).discord());
        assertEquals(a, l.parPseudo("adou").uuid());
        assertNotNull(l.delierDiscord(DA));
        assertNull(l.parUuid(a));
        assertNull(l.delierUuid(a));
        assertEquals(Liens.Issue.LIE, l.lier(new Liens.Lien(b, "Bob", DA, "adou", 4, "")), "délié : de nouveau libre");
    }

    @Test
    void relecture() throws Exception {
        Liens l = nouveaux();
        l.lier(new Liens.Lien(a, "Adou", DA, "adou_le_vrai", 1764612345678L, ""));
        l.lier(new Liens.Lien(b, "Bob", DB, "bob", 1764612345999L, "Léo (Discord)"));
        l.majPseudo(a, "Adou2");
        l.ecrire(l.contenu());
        Liens m = nouveaux();
        m.charger();
        assertEquals(2, m.taille());
        assertEquals(new Liens.Lien(a, "Adou2", DA, "adou_le_vrai", 1764612345678L, ""), m.parUuid(a));
        assertEquals("Léo (Discord)", m.parUuid(b).par());
        assertEquals(l.maj(), m.maj());
        assertTrue(avert.isEmpty(), avert.toString());
        assertNull(m.probleme());
    }

    @Test
    void doublonALaLectureGardeLePlusAncien() throws Exception {
        Files.writeString(dir.resolve("liens.yml"), """
                liens:
                  11111111-1111-1111-1111-111111111111: {pseudo: Adou, discord: '100000000000000001', nom-discord: a, depuis: 50}
                  22222222-2222-2222-2222-222222222222: {pseudo: Bob, discord: '100000000000000001', nom-discord: a, depuis: 10}
                  pas-un-uuid: {pseudo: X, discord: '100000000000000003', depuis: 1}
                  33333333-3333-3333-3333-333333333333: {pseudo: Y, discord: 'abc', depuis: 1}
                """, StandardCharsets.UTF_8);
        Liens m = nouveaux();
        m.charger();
        assertEquals(1, m.taille());
        assertEquals(b, m.parDiscord(DA).uuid(), "le lien le plus ancien gagne");
        assertEquals(3, avert.size(), avert.toString());
    }

    @Test
    void fichierIllisibleMisDeCoteEtCopieDeSecoursRelue() throws Exception {
        Liens l = nouveaux();
        l.lier(new Liens.Lien(a, "Adou", DA, "adou", 1, ""));
        l.ecrire(l.contenu());
        l.lier(new Liens.Lien(b, "Bob", DB, "bob", 2, ""));
        l.ecrire(l.contenu()); // .bak = la version avec Adou seul
        Files.writeString(dir.resolve("liens.yml"), "liens: [ : pas du yaml", StandardCharsets.UTF_8);
        Liens m = nouveaux();
        m.charger();
        assertNotNull(m.probleme());
        assertTrue(m.probleme().contains("liens.yml.bak"), m.probleme());
        assertEquals(1, m.taille(), "relu dans la copie de secours");
        try (var s = Files.list(dir)) {
            assertTrue(s.anyMatch(f -> f.getFileName().toString().startsWith("liens-illisible-")), "mis de côté");
        }
        // et sans copie de secours : aucun lien, rien ne plante
        Files.delete(dir.resolve("liens.yml.bak"));
        Files.writeString(dir.resolve("liens.yml"), "\t\tnope: [", StandardCharsets.UTF_8);
        Liens n = nouveaux();
        n.charger();
        assertEquals(0, n.taille());
        assertTrue(n.probleme().contains("aucun lien"), n.probleme());
    }
}
