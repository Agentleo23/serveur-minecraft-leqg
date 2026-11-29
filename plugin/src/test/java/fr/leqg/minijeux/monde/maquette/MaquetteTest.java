package fr.leqg.minijeux.monde.maquette;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La maquette des cartes : poser, lire, ranger par chunks ; relier les barrières ; la police ; le bruit. */
class MaquetteTest {

    @Test
    void poserLireEffacer() {
        Maquette m = new Maquette();
        assertNull(m.etat(0, 100, 0));
        m.poser(0, 100, 0, "oak_planks");
        m.poser(-17, -64, 33, "minecraft:stone");
        m.poser(5, 319, -5, "lantern[hanging=true]");
        m.poser(5, 320, -5, "stone"); // trop haut : ignoré
        assertEquals("minecraft:oak_planks", m.etat(0, 100, 0));
        assertEquals("minecraft:stone", m.id(-17, -64, 33));
        assertEquals("minecraft:lantern[hanging=true]", m.etat(5, 319, -5));
        assertEquals("minecraft:lantern", m.id(5, 319, -5));
        assertTrue(m.est(5, 319, -5, "lantern"));
        assertNull(m.etat(5, 320, -5));
        assertEquals(3, m.blocs());
        m.poserSiVide(0, 100, 0, "dirt");
        assertEquals("minecraft:oak_planks", m.etat(0, 100, 0), "si vide : rien n'est écrasé");
        m.effacer(0, 100, 0);
        assertTrue(m.vide(0, 100, 0));
        m.poser(-17, -64, 33, "air");
        assertTrue(m.vide(-17, -64, 33));
        assertEquals(1, m.blocs());
        assertEquals(-17, m.minX());
        assertEquals(319, m.maxY());
    }

    @Test
    void rangementParColonneDeChunk() {
        Maquette m = new Maquette();
        m.poser(-1, 70, -1, "stone");   // chunk (-1, -1)
        m.poser(16, 64, 0, "dirt");     // chunk (1, 0)
        short[][] col = m.colonne(-1, -1);
        assertNotNull(col);
        int s = (70 - Maquette.Y_MIN) >> 4;
        assertNotNull(col[s]);
        int idx = ((70 & 15) << 8) | ((15) << 4) | 15;
        assertEquals("minecraft:stone", m.palette().get(col[s][idx]));
        assertNull(m.colonne(0, 0));
        Set<String> vus = new HashSet<>();
        m.pourChaque((x, y, z, e) -> vus.add(x + "," + y + "," + z + "=" + e));
        assertEquals(Set.of("-1,70,-1=minecraft:stone", "16,64,0=minecraft:dirt"), vus);
        assertEquals(1, m.compte().get("minecraft:stone"));
    }

    @Test
    void barrieresVitresEtMuretsRelies() {
        Maquette m = new Maquette();
        Pinceau p = new Pinceau(m);
        // une rangée de barrières contre un mur de pierre
        p.boite(0, 64, 0, 0, 64, 0, "stone");
        p.boite(1, 64, 0, 3, 64, 0, "oak_fence");
        m.poser(2, 64, 1, "oak_fence");
        // une vitre seule et une vitre entre deux murs
        m.poser(10, 64, 10, "light_blue_stained_glass_pane");
        m.poser(20, 64, 20, "stone");
        m.poser(21, 64, 20, "glass_pane");
        m.poser(22, 64, 20, "stone");
        // un muret droit, un coin
        p.boite(30, 64, 0, 30, 64, 2, "cobblestone_wall");
        m.poser(31, 64, 2, "cobblestone_wall");
        m.relier();
        assertEquals("minecraft:oak_fence[north=false,east=true,south=false,west=true,waterlogged=false]", m.etat(1, 64, 0));
        assertEquals("minecraft:oak_fence[north=false,east=true,south=true,west=true,waterlogged=false]", m.etat(2, 64, 0));
        assertEquals("minecraft:oak_fence[north=false,east=false,south=false,west=true,waterlogged=false]", m.etat(3, 64, 0));
        assertEquals("minecraft:light_blue_stained_glass_pane[north=false,east=false,south=false,west=false,waterlogged=false]",
                m.etat(10, 64, 10));
        assertEquals("minecraft:glass_pane[north=false,east=true,south=false,west=true,waterlogged=false]", m.etat(21, 64, 20));
        assertEquals("minecraft:cobblestone_wall[north=none,east=none,south=low,west=none,up=true]", m.etat(30, 64, 0),
                "bout : poteau");
        assertEquals("minecraft:cobblestone_wall[north=low,east=none,south=low,west=none,up=false]", m.etat(30, 64, 1),
                "droit : sans poteau");
        assertEquals("minecraft:cobblestone_wall[north=low,east=low,south=none,west=none,up=true]", m.etat(30, 64, 2),
                "coin : poteau");
        // relier une deuxième fois ne change rien
        String avant = m.etat(2, 64, 0);
        m.relier();
        assertEquals(avant, m.etat(2, 64, 0));
    }

    @Test
    void blocsPleins() {
        for (String s : new String[]{"stone", "calcite", "glass", "sea_lantern", "jack_o_lantern", "cherry_leaves",
                "bedrock", "purpur_block", "white_wool", "budding_amethyst", "brain_coral_block"}) {
            assertTrue(Connexions.plein("minecraft:" + s), s);
        }
        for (String s : new String[]{"air", "water", "oak_stairs", "stone_slab", "lantern", "red_bed", "torch", "lilac",
                "oak_fence", "glass_pane", "chest", "flower_pot", "snow", "light", "brain_coral", "end_rod"}) {
            assertFalse(Connexions.plein("minecraft:" + s), s);
        }
        assertEquals(Connexions.Famille.AUCUNE, Connexions.famille("minecraft:oak_fence_gate"));
        assertEquals(Connexions.Famille.AUCUNE, Connexions.famille("minecraft:oak_wall_sign"));
        assertEquals(Connexions.Famille.AUCUNE, Connexions.famille("minecraft:light_blue_wall_banner"));
        assertEquals(Connexions.Famille.MURET, Connexions.famille("minecraft:diorite_wall"));
        assertEquals(Connexions.Famille.VITRE, Connexions.famille("minecraft:iron_bars"));
        assertEquals(Connexions.Famille.BARRIERE_NETHER, Connexions.famille("minecraft:nether_brick_fence"));
    }

    @Test
    void etatsTousFaits() {
        assertEquals("purpur_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]",
                Etats.escalier("purpur_stairs", "north", false));
        assertEquals("oak_slab[type=top,waterlogged=false]", Etats.dalle("oak_slab", "top"));
        assertEquals("cherry_log[axis=x]", Etats.axe("cherry_log", 'x'));
        assertEquals("lantern[hanging=true,waterlogged=false]", Etats.lanterne("lantern", true));
        assertEquals("light_blue_banner[rotation=15]", Etats.banniere("light_blue", -1));
        assertEquals("south", Etats.oppose("north"));
        assertEquals("east", Etats.face(3, 1));
        assertEquals("north", Etats.face(0, -2));
        assertEquals(1, Etats.dx("east"));
        assertEquals(-1, Etats.dz("north"));
        assertEquals("waxed_lightning_rod[facing=up,powered=false,waterlogged=false]", Etats.tige("waxed_lightning_rod", "up"));
        assertEquals("end_rod[facing=up]", Etats.tige("end_rod", "up"));
    }

    @Test
    void policeLEQG() {
        assertEquals(30, Police.largeur("LEQG"));
        assertEquals(6, Police.largeur("L"));
        assertTrue(Police.connait('q'));
        assertFalse(Police.connait('Z'));
        int[] blocs = new int[4];
        int[] maxLigne = {0};
        Police.pourChaqueBloc("LEQG", (col, ligne, lettre) -> {
            blocs[lettre]++;
            maxLigne[0] = Math.max(maxLigne[0], ligne);
            assertTrue(col >= lettre * 8 && col < lettre * 8 + 6, "colonne dans sa lettre");
        });
        assertEquals(8, maxLigne[0], "la queue du Q descend sous la ligne de base");
        for (int n : blocs) {
            assertTrue(n >= 20, "lettres grasses : " + n);
        }
        for (String[] g : Police.LETTRES.values()) {
            for (String l : g) {
                assertEquals(Police.LARGEUR, l.length());
            }
        }
    }

    @Test
    void bruitReproductibleEtBorne() {
        Bruit a = new Bruit(42);
        Bruit b = new Bruit(42);
        Bruit c = new Bruit(43);
        boolean diff = false;
        for (int x = -50; x <= 50; x += 7) {
            for (int z = -50; z <= 50; z += 7) {
                double v = a.lisse(x, z, 6);
                assertEquals(v, b.lisse(x, z, 6));
                assertTrue(v >= 0 && v <= 1);
                double f = a.fractal(x, z, 20, 3);
                assertTrue(f >= 0 && f <= 1);
                diff |= a.hasard(x, z) != c.hasard(x, z);
            }
        }
        assertTrue(diff, "une autre graine, une autre carte");
    }

    @Test
    void ileFlottante() {
        Maquette m = new Maquette();
        Bruit b = new Bruit(7);
        Ile.dessiner(m, b, Ile.ronde(b, 0.5, 0.5, 8, 1), -12, -12, 12, 12, 100, 15, 1.0);
        assertEquals("minecraft:grass_block", m.id(0, 100, 0));
        assertNotNull(m.etat(0, 95, 0), "de la roche sous le centre");
        assertTrue(m.vide(0, 101, 0), "rien au-dessus (le dessus est laissé à l'appelant)");
        assertTrue(m.vide(12, 100, 12), "hors de la forme");
        // plus profond au centre qu'au bord
        int centre = 0;
        int bord = 0;
        for (int y = 99; y > 70; y--) {
            centre += m.vide(0, y, 0) ? 0 : 1;
            bord += m.vide(6, y, 0) ? 0 : 1;
        }
        assertTrue(centre > bord, centre + " > " + bord);
    }
}
