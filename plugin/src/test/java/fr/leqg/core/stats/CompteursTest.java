package fr.leqg.core.stats;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les compteurs du QG : sommes, plus grande et plus petite valeur, ensembles, fichiers, fils. */
class CompteursTest {

    @TempDir
    Path dir;

    private final UUID a = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private final List<String> avert = new ArrayList<>();

    @AfterEach
    void debrancher() {
        Compteurs.brancher(null);
    }

    @Test
    void rienTantQueLeServiceNEstPasBranche() {
        Compteurs.ajouter(a, "chat.messages", 1); // ne plante pas
        Compteurs c = new Compteurs(dir, avert::add);
        assertEquals(Map.of(), c.valeurs(a));
    }

    @Test
    void effacerUneClePourTousEtLeDisque() {
        Compteurs c = new Compteurs(dir, avert::add);
        Compteurs.brancher(c);
        UUID b = UUID.randomUUID();
        Compteurs.min(a, "mj.parkour.meilleur-temps-toits", 61_000);
        Compteurs.min(b, "mj.parkour.meilleur-temps-toits", 59_000);
        Compteurs.min(b, "mj.parkour.meilleur-temps-tour", 30_000);
        Compteurs.ajouter(a, "mj.parkour.chutes", 4);
        c.sauver();
        assertEquals(2, Compteurs.effacerPourTous("mj.parkour.meilleur-temps-toits"));
        assertEquals(0, Compteurs.effacerPourTous("mj.parkour.meilleur-temps-toits"));
        assertEquals(Map.of("mj.parkour.chutes", 4L), c.valeurs(a));
        assertEquals(Map.of("mj.parkour.meilleur-temps-tour", 30_000L), c.valeurs(b));
        c.sauver();
        Compteurs relu = new Compteurs(dir, avert::add);
        relu.charger();
        assertEquals(Map.of("mj.parkour.meilleur-temps-tour", 30_000L), relu.valeurs(b));
        assertEquals(Set.of("mj.parkour.meilleur-temps-tour"), relu.nonAdditives(b));
        // un nouveau temps après l'effacement repart de zéro (pas le minimum de l'ancien)
        Compteurs.min(a, "mj.parkour.meilleur-temps-toits", 90_000);
        assertEquals(90_000L, c.valeurs(a).get("mj.parkour.meilleur-temps-toits"));
    }

    @Test
    void sommesMaxMinEnsembles() {
        Compteurs c = new Compteurs(dir, avert::add);
        Compteurs.brancher(c);
        Compteurs.ajouter(a, "chat.messages", 1);
        Compteurs.ajouter(a, "chat.messages", 2);
        Compteurs.ajouter(null, "chat.messages", 2);
        Compteurs.max(a, "survie.y-max", 70);
        Compteurs.max(a, "survie.y-max", 64);
        Compteurs.min(a, "survie.y-min", 12);
        Compteurs.min(a, "survie.y-min", -59);
        Compteurs.min(a, "survie.y-min", 0);
        Compteurs.ensemble(a, "survie.biomes", "minecraft:plains");
        Compteurs.ensemble(a, "survie.biomes", "minecraft:plains");
        Compteurs.ensemble(a, "survie.biomes", "minecraft:desert");
        Compteurs.texte(a, "survie.derniere-mort", "chute|world|1|2|3|4");
        assertEquals(Map.of("chat.messages", 3L, "survie.y-max", 70L, "survie.y-min", -59L, "survie.biomes", 2L),
                c.valeurs(a));
        assertEquals(Set.of("survie.y-max", "survie.y-min"), c.nonAdditives(a));
        assertEquals("chute|world|1|2|3|4", c.textes(a).get("survie.derniere-mort"));
    }

    @Test
    void fichiersRelus() throws Exception {
        Compteurs c = new Compteurs(dir, avert::add);
        Compteurs.brancher(c);
        Compteurs.pseudo(a, "Adou");
        Compteurs.ajouter(a, "mj.spleef.victoires", 2);
        Compteurs.min(a, "survie.y-min", -10);
        Compteurs.ensemble(a, "survie.biomes", "minecraft:plains");
        Compteurs.texte(a, "survie.derniere-mort", "lave|world|0|0|0|1");
        assertEquals(1, c.sauver());
        assertEquals(0, c.sauver(), "rien de changé : rien d'écrit");
        Compteurs d = new Compteurs(dir, avert::add);
        d.charger();
        assertEquals(c.valeurs(a), d.valeurs(a));
        assertEquals(c.textes(a), d.textes(a));
        assertEquals(Set.of("survie.y-min"), d.nonAdditives(a));
        assertEquals("Adou", d.pseudoDe(a));
        assertTrue(avert.isEmpty(), avert.toString());
    }

    @Test
    void fichierAbimeMisDeCote() throws Exception {
        Files.writeString(dir.resolve(a + ".json"), "{ pas du json", StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("pas-un-uuid.json"), "{}", StandardCharsets.UTF_8);
        Compteurs c = new Compteurs(dir, avert::add);
        c.charger();
        assertEquals(1, avert.size(), avert.toString());
        assertTrue(Files.exists(dir.resolve(a + ".json.illisible")));
        assertEquals(Map.of(), c.valeurs(a));
    }

    @Test
    void surEntreFils() throws Exception {
        Compteurs c = new Compteurs(dir, avert::add);
        Compteurs.brancher(c);
        Thread[] t = new Thread[8];
        for (int i = 0; i < t.length; i++) {
            t[i] = Thread.ofPlatform().start(() -> {
                for (int k = 0; k < 10_000; k++) {
                    Compteurs.ajouter(a, "radio.transmissions", 1);
                    Compteurs.max(a, "m", k);
                }
            });
        }
        for (Thread x : t) {
            x.join();
        }
        assertEquals(80_000L, c.valeurs(a).get("radio.transmissions"));
        assertEquals(9_999L, c.valeurs(a).get("m"));
    }
}
