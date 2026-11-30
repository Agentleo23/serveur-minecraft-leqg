package fr.leqg.survie;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CouleursRepereTest {

    @Test
    void chacunUneCouleurDifferenteTantQuIlEnReste() {
        CouleursRepere c = new CouleursRepere();
        Set<String> vues = new HashSet<>();
        for (int i = 0; i < CouleursRepere.PALETTE.size(); i++) {
            assertTrue(vues.add(c.de(UUID.randomUUID()).nom()), "couleur en double au joueur " + (i + 1));
        }
        assertEquals("vert", CouleursRepere.PALETTE.getFirst().nom());
        // la 13e : la moins utilisée (toutes à 1 → la première)
        assertEquals("vert", c.de(UUID.randomUUID()).nom());
    }

    @Test
    void laCouleurResteLaMemeEtSeRelitDeDataYml() {
        CouleursRepere c = new CouleursRepere();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertEquals("vert", c.de(a).nom());
        assertEquals("jaune", c.de(b).nom());
        assertEquals("vert", c.de(a).nom(), "toujours la même");
        Map<String, Object> data = c.ecrire();
        assertEquals("vert", data.get(a.toString()));
        CouleursRepere relue = new CouleursRepere();
        Map<String, Object> abime = new LinkedHashMap<>(data);
        abime.put("pas-un-uuid", "rouge");
        abime.put(UUID.randomUUID().toString(), "fuchsia");
        relue.lire(abime);
        assertEquals(2, relue.taille(), "les lignes abîmées sont ignorées");
        assertEquals("jaune", relue.de(b).nom());
        assertEquals("bleu ciel", relue.de(UUID.randomUUID()).nom(), "un nouveau : la première couleur libre");
    }

    @Test
    void changerSaCouleurEtNomsTolerants() {
        CouleursRepere c = new CouleursRepere();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        c.de(a);
        c.de(b);
        assertEquals(1, CouleursRepere.index("JAUNE"));
        assertEquals(8, CouleursRepere.index("vert-fonce"));
        assertEquals(2, CouleursRepere.index("Bleu  Ciel"));
        assertNull(CouleursRepere.index("fuchsia"));
        assertEquals(b, c.proprietaire(CouleursRepere.PALETTE.get(1), a), "le jaune est à b");
        assertNull(c.proprietaire(CouleursRepere.PALETTE.get(0), a), "son propre vert n'est pas « pris »");
        assertEquals("rose", c.changer(a, "rose").nom());
        assertEquals("rose", c.de(a).nom());
        assertEquals("vert", c.de(UUID.randomUUID()).nom(), "le vert est libre à nouveau");
    }

    @Test
    void choisirLaMoinsUtilisee() {
        assertEquals(0, CouleursRepere.choisir(List.of()));
        assertEquals(2, CouleursRepere.choisir(List.of(0, 1, 3)));
        assertEquals(0, CouleursRepere.choisir(List.of(99, -1)));
    }

    @Test
    void commandeEtNomDansLaListe() {
        UUID a = UUID.fromString("00000000-0000-0000-0000-000000000001");
        assertEquals("waypoint modify 00000000-0000-0000-0000-000000000001 color hex 55ff55",
                CouleursRepere.commande(a, CouleursRepere.PALETTE.getFirst()));
        assertEquals("ffaa00", CouleursRepere.PALETTE.get(5).hex());
        String plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(CouleursRepere.nomDansLaListe("Adou", CouleursRepere.PALETTE.getFirst()));
        assertEquals("● Adou", plain);
        Set<Integer> rgb = new HashSet<>();
        CouleursRepere.PALETTE.forEach(x -> assertTrue(rgb.add(x.rgb()), x.nom()));
    }

    @Test
    void legendeDeCouleur() {
        String l = SurvieModule.legendeLigne("Adou", CouleursRepere.PALETTE.getFirst(), false);
        assertEquals("<#55ff55>● Adou</#55ff55> <gray>— vert</gray>", l);
        assertTrue(SurvieModule.legendeLigne("Moi", CouleursRepere.PALETTE.get(1), true).endsWith("— jaune (toi)</gray>"));
        String all = SurvieModule.legende(List.of(l));
        assertTrue(all.startsWith("<gray>Les couleurs sur la barre de repérage"), all);
        assertTrue(all.contains("\n " + l), all);
        assertTrue(all.contains("vert, jaune, bleu ciel"), all);
    }
}
