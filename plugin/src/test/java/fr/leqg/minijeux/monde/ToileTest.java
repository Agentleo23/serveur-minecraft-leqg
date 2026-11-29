package fr.leqg.minijeux.monde;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La toile des cartes détaillées : états rangés par chunk, coordonnées négatives, liaisons des clôtures. */
class ToileTest {

    @Test
    void poserLireEffacer() {
        Toile t = new Toile(0, 128);
        t.poser(-17, 64, 33, "minecraft:Oak_Stairs[facing=north]");
        assertEquals("oak_stairs[facing=north]", t.etat(-17, 64, 33), "sans « minecraft: », en minuscules");
        assertEquals(Material.OAK_STAIRS, t.bloc(-17, 64, 33));
        assertEquals(1, t.nombre());
        assertNull(t.etat(-17, 65, 33));
        t.poser(-17, 64, 33, "air");
        assertNull(t.etat(-17, 64, 33));
        assertEquals(0, t.nombre());
        t.poser(5, 200, 5, "stone"); // hors des hauteurs dessinables : ignoré
        assertEquals(0, t.nombre());
        t = new Toile(0, 128); // (la boîte ne rétrécit pas quand on efface : une toile neuve pour la mesurer)
        t.remplir(2, 10, 2, 0, 12, 0, "dirt");
        assertEquals(27, t.nombre());
        assertEquals(0, t.minX());
        assertEquals(2, t.maxX());
        assertEquals(10, t.minY());
        assertEquals(12, t.maxY());
        t.poserSiVide(1, 11, 1, "stone");
        assertEquals("dirt", t.etat(1, 11, 1), "déjà plein : gardé");
    }

    @Test
    void unChunkSeParcourtSeul() {
        Toile t = new Toile(-64, 384);
        t.poser(-1, -10, -1, "stone");      // chunk (-1, -1)
        t.poser(0, 100, 0, "glass");        // chunk (0, 0)
        t.poser(15, 0, 15, "dirt");         // chunk (0, 0)
        t.poser(16, 0, 0, "sand");          // chunk (1, 0)
        List<String> vus = new ArrayList<>();
        t.parcourirChunk(0, 0, (x, y, z, s) -> vus.add(x + "," + y + "," + z + "=" + s));
        assertEquals(List.of("15,0,15=dirt", "0,100,0=glass").stream().sorted().toList(), vus.stream().sorted().toList());
        List<String> neg = new ArrayList<>();
        t.parcourirChunk(-1, -1, (x, y, z, s) -> neg.add(x + "," + y + "," + z + "=" + s));
        assertEquals(List.of("-1,-10,-1=stone"), neg);
        int[] n = {0};
        t.parcourir((x, y, z, s) -> n[0]++);
        assertEquals(4, n[0]);
        assertEquals(3, t.chunksOccupes());
    }

    @Test
    void proprietesEtEtats() {
        Map<String, String> p = Toile.proprietes("oak_stairs[facing=north,half=top]");
        assertEquals("north", p.get("facing"));
        assertEquals("top", p.get("half"));
        assertEquals("oak_stairs", Toile.id("oak_stairs[facing=north]"));
        assertEquals("stone", Toile.id("stone"));
        assertEquals("oak_stairs[facing=north,half=top]", Toile.etat("oak_stairs", p));
        assertTrue(Toile.proprietes("stone").isEmpty());
    }

    @Test
    void clotureVitresEtBarreauxSeLient() {
        Toile t = new Toile(0, 16);
        t.poser(0, 1, 0, "oak_fence");
        t.poser(1, 1, 0, "oak_fence");
        t.poser(0, 1, 1, "stone_bricks");
        t.poser(5, 1, 5, "iron_bars");
        t.poser(5, 1, 4, "glass");
        t.poser(10, 1, 10, "spruce_fence[north=true,east=false,south=false,west=false]");
        t.relier();
        Map<String, String> a = Toile.proprietes(t.etat(0, 1, 0));
        assertEquals("true", a.get("east"), "vers l'autre clôture");
        assertEquals("true", a.get("south"), "vers un bloc plein");
        assertEquals("false", a.get("north"));
        assertEquals("false", a.get("west"));
        Map<String, String> b = Toile.proprietes(t.etat(5, 1, 5));
        assertEquals("true", b.get("north"), "les barreaux se lient au verre");
        assertEquals("false", b.get("south"));
        assertEquals("spruce_fence[north=true,east=false,south=false,west=false]", t.etat(10, 1, 10), "déjà lié : gardé");
    }
}
