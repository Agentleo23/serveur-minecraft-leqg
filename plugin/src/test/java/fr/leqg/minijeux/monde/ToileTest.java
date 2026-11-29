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

    @Test
    void uneClotureNeSAccrochePasAuxPlantesNiAuxBlocsFins() {
        // les herbes, fleurs et feuilles d'une carte ne doivent jamais faire pousser des bras aux lampadaires
        for (String fin : List.of("fern", "short_grass", "allium", "azure_bluet", "blue_orchid", "lily_of_the_valley",
                "poppy", "dandelion", "red_tulip", "cornflower", "oxeye_daisy", "pink_petals[facing=north,flower_amount=2]",
                "cherry_leaves[persistent=true,distance=1]", "lantern", "dark_oak_slab[type=bottom]", "light[level=12]",
                "end_rod[facing=up]", "potted_azure_bluet", "chest[facing=north]", "enchanting_table", "red_bed[part=foot]")) {
            Toile t = new Toile(0, 16);
            t.poser(0, 1, 0, "dark_oak_fence");
            t.poser(1, 1, 0, fin);
            t.relier();
            assertEquals("false", Toile.proprietes(t.etat(0, 1, 0)).get("east"), "clôture accrochée à " + fin);
            assertTrue(!Toile.plein(fin), fin + " n'est pas un bloc plein");
        }
        // mais bien aux blocs pleins, même quand leur nom ressemble à celui d'un bloc fin
        for (String plein : List.of("stone_bricks", "sea_lantern", "bookshelf", "chiseled_bookshelf", "crafting_table",
                "light_blue_concrete", "light_gray_wool", "pearlescent_froglight", "grass_block", "glass", "barrel[facing=up]",
                "stripped_dark_oak_log[axis=y]", "polished_deepslate")) {
            Toile t = new Toile(0, 16);
            t.poser(0, 1, 0, "dark_oak_fence");
            t.poser(1, 1, 0, plein);
            t.relier();
            assertEquals("true", Toile.proprietes(t.etat(0, 1, 0)).get("east"), "clôture pas accrochée à " + plein);
        }
    }

    @Test
    void lesMuretsSeLientCommeDansMinecraft() {
        Toile t = new Toile(0, 16);
        // une couronne de murets 2 × 2 : chacun fait un coin (deux liens à angle droit) et garde son poteau
        t.remplir(0, 1, 0, 1, 1, 1, "deepslate_brick_wall");
        // une ligne droite de trois : le muret du milieu n'a pas de poteau, sauf s'il porte quelque chose
        t.remplir(5, 1, 0, 7, 1, 0, "brick_wall");
        t.remplir(5, 1, 3, 7, 1, 3, "brick_wall");
        t.poser(6, 2, 3, "lantern");
        // un muret seul, contre un mur plein et sous un bloc plein : liaison haute
        t.poser(10, 1, 0, "stone_bricks");
        t.poser(11, 1, 0, "cobblestone_wall");
        t.poser(11, 2, 0, "stone_bricks");
        t.relier();
        assertEquals("deepslate_brick_wall[north=none,east=low,south=low,west=none,up=true]", t.etat(0, 1, 0));
        assertEquals("deepslate_brick_wall[north=low,east=none,south=none,west=low,up=true]", t.etat(1, 1, 1));
        assertEquals("brick_wall[north=none,east=low,south=none,west=low,up=false]", t.etat(6, 1, 0));
        assertEquals("brick_wall[north=none,east=none,south=none,west=low,up=true]", t.etat(7, 1, 0), "un bout : poteau");
        assertEquals("brick_wall[north=none,east=low,south=none,west=low,up=true]", t.etat(6, 1, 3), "sous une lanterne");
        assertEquals("cobblestone_wall[north=none,east=none,south=none,west=tall,up=true]", t.etat(11, 1, 0));
        // une bannière murale ou un panneau mural n'est pas un muret
        Toile u = new Toile(0, 16);
        u.poser(0, 1, 0, "red_wall_banner[facing=north]");
        u.poser(1, 1, 0, "oak_wall_sign[facing=north]");
        u.relier();
        assertEquals("red_wall_banner[facing=north]", u.etat(0, 1, 0));
        assertEquals("oak_wall_sign[facing=north]", u.etat(1, 1, 0));
    }
}
