package fr.leqg.brume;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Petites briques pures du module : boussole, bordure du Nether, carte, délais, couleurs. */
class SmallLogicTest {

    // ── Compass ──

    @Test
    void compassEightDirections() {
        assertEquals("est", Compass.name(1, 0));
        assertEquals("nord-est", Compass.name(1, -1));
        assertEquals("nord", Compass.name(0, -1));
        assertEquals("nord-ouest", Compass.name(-1, -1));
        assertEquals("ouest", Compass.name(-1, 0));
        assertEquals("sud-ouest", Compass.name(-1, 1));
        assertEquals("sud", Compass.name(0, 1));
        assertEquals("sud-est", Compass.name(1, 1));
        assertNull(Compass.name(0, 0));
    }

    @Test
    void compassSectorsAndFrenchArticles() {
        assertEquals("est", Compass.name(10, -3)); // ~17° : encore l'est
        assertEquals("nord-est", Compass.name(10, -6)); // ~31°
        assertEquals("l'est", Compass.withArticle(5, 0));
        assertEquals("le nord-ouest", Compass.withArticle(-2, -2));
        assertEquals("l'ouest", Compass.withArticle(-3, 0));
        assertEquals("à l'est", Compass.locative(4, 0));
        assertEquals("au sud", Compass.locative(0, 7));
        assertEquals("au nord-est", Compass.locative(3, -3));
        assertNull(Compass.withArticle(0, 0));
    }

    // ── NetherMath ──

    @Test
    void netherInitialSize() {
        // pas de forteresse : taille mini
        assertEquals(384, NetherMath.initialSize(384, null, 96, 4096), 1e-9);
        // forteresse proche : la taille mini suffit
        assertEquals(384, NetherMath.initialSize(384, new int[]{50, -40}, 96, 4096), 1e-9);
        // forteresse à (-300, 120) : 2 × (300 + 96) = 792
        assertEquals(792, NetherMath.initialSize(384, new int[]{-300, 120}, 96, 4096), 1e-9);
        // plafonnée
        assertEquals(1000, NetherMath.initialSize(384, new int[]{5000, 0}, 96, 1000), 1e-9);
        // jamais sous la taille minimale absolue
        assertEquals(NetherMath.MIN_SIZE, NetherMath.initialSize(0, null, 0, 0), 1e-9);
    }

    @Test
    void netherGrowth() {
        assertEquals(480, NetherMath.grow(384, 96, 4096), 1e-9);
        assertEquals(4096, NetherMath.grow(4050, 96, 4096), 1e-9);
        assertEquals(384, NetherMath.grow(384, -50, 4096), 1e-9);
    }

    // ── MapLayout ──

    @Test
    void mapGridMapping() {
        assertEquals(0, MapLayout.dx(22));
        assertEquals(0, MapLayout.dz(22)); // case centrale
        assertEquals(-4, MapLayout.dx(0));
        assertEquals(-2, MapLayout.dz(0)); // coin nord-ouest
        assertEquals(4, MapLayout.dx(44));
        assertEquals(2, MapLayout.dz(44)); // coin sud-est
        for (int slot = 0; slot < MapLayout.GRID_SLOTS; slot++) {
            assertEquals(slot, MapLayout.slot(MapLayout.dx(slot), MapLayout.dz(slot)));
        }
        assertEquals(-1, MapLayout.slot(5, 0));
        assertEquals(-1, MapLayout.slot(0, -3));
        assertTrue(MapLayout.isGrid(44));
        assertFalse(MapLayout.isGrid(45));
        // les boutons sont tous dans la dernière rangée et distincts
        int[] buttons = {MapLayout.SLOT_LUEURS, MapLayout.SLOT_FILLER, MapLayout.SLOT_WEST, MapLayout.SLOT_NORTH,
                MapLayout.SLOT_CENTER, MapLayout.SLOT_SOUTH, MapLayout.SLOT_EAST, MapLayout.SLOT_LEGEND, MapLayout.SLOT_CLOSE};
        Set<Integer> seen = new HashSet<>();
        for (int b : buttons) {
            assertTrue(b >= 45 && b < MapLayout.SIZE);
            assertTrue(seen.add(b));
        }
    }

    // ── Cooldowns ──

    @Test
    void cooldowns() {
        Cooldowns c = new Cooldowns();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertTrue(c.ready(a, "msg", 1000, 3000));
        assertFalse(c.ready(a, "msg", 2000, 3000));
        assertTrue(c.ready(a, "autre", 2000, 3000), "clés indépendantes");
        assertTrue(c.ready(b, "msg", 2000, 3000), "joueurs indépendants");
        assertTrue(c.ready(a, "msg", 4000, 3000));
        c.clear(a);
        assertTrue(c.ready(a, "msg", 4001, 3000));
    }

    // ── couleurs de brume.yml ──

    @Test
    void parseRgb() {
        assertEquals(0xC3C7D1, BrumeConfig.parseRgb("#C3C7D1"));
        assertEquals(0xEEF0F5, BrumeConfig.parseRgb("eef0f5"));
        assertEquals(-1, BrumeConfig.parseRgb("#12345"));
        assertEquals(-1, BrumeConfig.parseRgb("gris"));
        assertEquals(-1, BrumeConfig.parseRgb(null));
    }
}
