package fr.leqg.brume;

import fr.leqg.core.ChunkKey;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorderMathTest {

    private static final double EPS = 1e-9;

    /** Territoire de test : ensemble de chunks libres. */
    private static ChunkView view(int[]... free) {
        Set<Long> set = new HashSet<>();
        for (int[] c : free) {
            set.add(ChunkKey.of(c[0], c[1]));
        }
        return (x, z) -> set.contains(ChunkKey.of(x, z));
    }

    /** Carré 3×3 de chunks libres centré sur (cx, cz) — comme la zone de départ du Sanctuaire. */
    private static ChunkView square(int cx, int cz) {
        Set<Long> set = new HashSet<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                set.add(ChunkKey.of(cx + dx, cz + dz));
            }
        }
        return (x, z) -> set.contains(ChunkKey.of(x, z));
    }

    // ── cell / pathCells ──

    @Test
    void cellHandlesNegatives() {
        assertEquals(0, BorderMath.cell(0.0));
        assertEquals(0, BorderMath.cell(15.999));
        assertEquals(1, BorderMath.cell(16.0));
        assertEquals(-1, BorderMath.cell(-0.001));
        assertEquals(-1, BorderMath.cell(-16.0));
        assertEquals(-2, BorderMath.cell(-16.001));
        assertEquals(-7, BorderMath.cell(-104.5));
    }

    @Test
    void pathInsideOneChunk() {
        long[] cells = BorderMath.pathCells(1, 1, 15, 15, 64);
        assertEquals(1, cells.length);
        assertEquals(ChunkKey.of(0, 0), cells[0]);
    }

    @Test
    void pathStraightEastCrossesEveryChunk() {
        long[] cells = BorderMath.pathCells(8, 8, 8 + 16 * 3, 8, 64);
        assertEquals(4, cells.length);
        for (int i = 0; i < 4; i++) {
            assertEquals(ChunkKey.of(i, 0), cells[i]);
        }
    }

    @Test
    void pathWestwardWithNegativeCoordinates() {
        long[] cells = BorderMath.pathCells(1, -100, -20, -100, 64);
        assertEquals(ChunkKey.of(0, -7), cells[0]);
        assertEquals(ChunkKey.of(-1, -7), cells[1]);
        assertEquals(ChunkKey.of(-2, -7), cells[2]);
        assertEquals(3, cells.length);
    }

    @Test
    void pathDiagonalNeverJumpsCorners() {
        long[] cells = BorderMath.pathCells(2, 3, 40, 35, 64);
        for (int i = 1; i < cells.length; i++) {
            int d = Math.abs(ChunkKey.x(cells[i]) - ChunkKey.x(cells[i - 1]))
                    + Math.abs(ChunkKey.z(cells[i]) - ChunkKey.z(cells[i - 1]));
            assertEquals(1, d, "deux chunks consécutifs doivent partager un côté");
        }
        assertEquals(ChunkKey.of(2, 2), cells[cells.length - 1]);
    }

    @Test
    void pathThroughExactCornerIncludesSideChunk() {
        // de (8, 8) à (24, 24) : passe pile par le coin (16, 16)
        long[] cells = BorderMath.pathCells(8, 8, 24, 24, 64);
        assertEquals(3, cells.length);
        assertEquals(ChunkKey.of(0, 0), cells[0]);
        assertEquals(ChunkKey.of(1, 0), cells[1]);
        assertEquals(ChunkKey.of(1, 1), cells[2]);
    }

    @Test
    void pathFree() {
        ChunkView v = square(5, -7);
        assertTrue(BorderMath.pathFree(70, -110, 90, -100, v));
        assertFalse(BorderMath.pathFree(70, -110, 140, -110, v)); // sort à l'est (chunk 8)
    }

    // ── resolve : repousser un déplacement ──

    @Test
    void resolveReturnsNullWhenPathIsFree() {
        ChunkView v = square(5, -7);
        assertNull(BorderMath.resolve(80, -100, 81, -100, 0.3, v));
        assertNull(BorderMath.resolve(70, -110, 105, -97, 0.3, v));
    }

    @Test
    void resolveHeadOnEastStopsAtMargin() {
        ChunkView v = square(5, -7); // chunks x 4..6 → blocs 64..111 ; bord est en x = 112
        BorderMath.Resolution r = BorderMath.resolve(111.5, -100, 112.2, -100, 0.3, v);
        assertNotNull(r);
        assertFalse(r.rescue());
        assertEquals(111.7, r.x(), EPS);
        assertEquals(-100, r.z(), EPS);
        assertEquals(-1, r.normalX());
        assertEquals(0, r.normalZ());
    }

    @Test
    void resolveHeadOnWestNorthSouth() {
        ChunkView v = square(5, -7); // blocs x 64..111, z -128..-81
        BorderMath.Resolution w = BorderMath.resolve(64.5, -100, 63.8, -100, 0.3, v);
        assertEquals(64.3, w.x(), EPS);
        assertEquals(1, w.normalX());

        BorderMath.Resolution n = BorderMath.resolve(90, -127.5, 90, -128.4, 0.3, v);
        assertEquals(-127.7, n.z(), EPS);
        assertEquals(1, n.normalZ());

        BorderMath.Resolution s = BorderMath.resolve(90, -80.5, 90, -79.7, 0.3, v);
        assertEquals(-80.3, s.z(), EPS);
        assertEquals(-1, s.normalZ());
    }

    @Test
    void resolveSlidesAlongTheWall() {
        ChunkView v = square(5, -7);
        // marche en diagonale vers l'est : x bloqué, z continue
        BorderMath.Resolution r = BorderMath.resolve(111.5, -100, 112.2, -99.6, 0.3, v);
        assertTrue(r.slid());
        assertEquals(111.7, r.x(), EPS);
        assertEquals(-99.6, r.z(), EPS);
    }

    @Test
    void resolveNeverPullsBackBehindStart() {
        ChunkView v = square(5, -7);
        // déjà dans la bande de marge (111.9 > 111.7) : on reste à 111.9, on ne recule pas
        BorderMath.Resolution r = BorderMath.resolve(111.9, -100, 112.1, -100, 0.3, v);
        assertEquals(111.9, r.x(), EPS);
    }

    @Test
    void resolveCornerBlocksBothAxes() {
        ChunkView v = square(5, -7);
        // coin nord-est : bords x = 112 et z = -128
        BorderMath.Resolution r = BorderMath.resolve(111.5, -127.5, 112.4, -128.2, 0.3, v);
        assertNotNull(r);
        assertFalse(r.rescue());
        assertTrue(r.x() < 112 && r.z() >= -128, "doit rester dans le chunk libre");
        assertTrue(v.isFree(BorderMath.cell(r.x()), BorderMath.cell(r.z())));
    }

    @Test
    void resolveInnerCornerLetsSlideIntoFreeNeighbour() {
        // forme en L : (0,0) et (1,0) et (0,1) libres ; (1,1) verrouillé
        ChunkView v = view(new int[]{0, 0}, new int[]{1, 0}, new int[]{0, 1});
        // depuis (15.5, 15.5) vers (16.5, 16.5) : le chemin touche (1,0) libre puis (1,1) verrouillé
        BorderMath.Resolution r = BorderMath.resolve(15.5, 15.5, 16.5, 16.5, 0.3, v);
        assertNotNull(r);
        assertTrue(v.isFree(BorderMath.cell(r.x()), BorderMath.cell(r.z())));
        assertTrue(BorderMath.pathFree(15.5, 15.5, r.x(), r.z(), v));
    }

    @Test
    void resolveLongJumpOverLockedStripIsBlocked() {
        // libres : (4,-7) et (6,-7), mais (5,-7) verrouillé entre les deux
        ChunkView v = view(new int[]{4, -7}, new int[]{6, -7});
        BorderMath.Resolution r = BorderMath.resolve(79.5, -100, 97, -100, 0.3, v);
        assertNotNull(r, "on ne saute pas par-dessus la Brume");
        assertEquals(79.7, r.x(), EPS);
    }

    @Test
    void resolveFlagsRescueWhenStartIsLocked() {
        ChunkView v = square(5, -7);
        BorderMath.Resolution r = BorderMath.resolve(200, 200, 201, 200, 0.3, v);
        assertNotNull(r);
        assertTrue(r.rescue());
    }

    @Test
    void clampAxisCases() {
        // chunk 5 : [80, 96[ avec marge 0.3 → [80.3, 95.7]
        assertEquals(95.7, BorderMath.clampAxis(90, 97, 5, 0.3), EPS);
        assertEquals(95.9, BorderMath.clampAxis(95.9, 96.2, 5, 0.3), EPS);
        assertEquals(80.3, BorderMath.clampAxis(85, 79, 5, 0.3), EPS);
        assertEquals(80.1, BorderMath.clampAxis(80.1, 79.9, 5, 0.3), EPS);
        assertEquals(88, BorderMath.clampAxis(85, 88, 5, 0.3), EPS);
    }

    // ── segments de frontière ──

    @Test
    void edgesOfStartingSquareSeenFromCenter() {
        ChunkView v = square(0, 0); // blocs -16..31
        List<BorderMath.Edge> edges = BorderMath.edgesNear(8, 8, 100, v);
        // 3 segments de 16 par côté, 4 côtés
        assertEquals(12, edges.size());
        double total = edges.stream().mapToDouble(BorderMath.Edge::length).sum();
        assertEquals(4 * 48, total, EPS);
        for (BorderMath.Edge e : edges) {
            // la normale pointe vers l'intérieur (zone libre)
            double mx = (e.x1() + e.x2()) / 2 + e.normalX() * 0.5;
            double mz = (e.z1() + e.z2()) / 2 + e.normalZ() * 0.5;
            assertTrue(v.isFree(BorderMath.cell(mx), BorderMath.cell(mz)));
        }
    }

    @Test
    void edgesAreClippedToTheRadius() {
        ChunkView v = square(0, 0);
        // au centre (8, 8), rayon 10 : aucun bord à moins de 10 blocs (bords à 24 blocs)
        assertTrue(BorderMath.edgesNear(8, 8, 10, v).isEmpty());
        // près du bord est (x = 32) : seul le côté est (et morceaux des voisins) dans le carré
        List<BorderMath.Edge> edges = BorderMath.edgesNear(30, 8, 5, v);
        assertFalse(edges.isEmpty());
        for (BorderMath.Edge e : edges) {
            assertTrue(e.x1() >= 25 - EPS && e.x2() <= 35 + EPS);
            assertTrue(e.z1() >= 3 - EPS && e.z2() <= 13 + EPS);
        }
        assertEquals(2.0, BorderMath.distanceToNearest(30, 8, edges), EPS);
    }

    @Test
    void noEdgesWhenNothingIsFreeOrEverythingIsFree() {
        assertTrue(BorderMath.edgesNear(0, 0, 30, (x, z) -> false).isEmpty());
        assertTrue(BorderMath.edgesNear(0, 0, 30, (x, z) -> true).isEmpty());
        assertEquals(Double.POSITIVE_INFINITY, BorderMath.distanceToNearest(0, 0, List.of()));
    }

    @Test
    void edgeDistance() {
        BorderMath.Edge e = new BorderMath.Edge(0, 0, 16, 0, 0, 1);
        assertEquals(3, e.distanceTo(8, 3), EPS);
        assertEquals(5, e.distanceTo(19, 4), EPS); // depuis le bout (16, 0) : 3-4-5
        assertTrue(e.alongX());
        assertEquals(16, e.length(), EPS);
    }

    // ── /lueur : chunk visé ──

    @Test
    void aimedFrontierInEachDirection() {
        ChunkView v = square(0, 0); // libres : -1..1
        // yaw Minecraft : 0 = sud (+Z), 90 = ouest (-X), 180 = nord (-Z), -90 = est (+X)
        assertArrayEquals(new int[]{0, 2}, BorderMath.aimedFrontier(8, 8, 0f, 6, v));
        assertArrayEquals(new int[]{-2, 0}, BorderMath.aimedFrontier(8, 8, 90f, 6, v));
        assertArrayEquals(new int[]{0, -2}, BorderMath.aimedFrontier(8, 8, 180f, 6, v));
        assertArrayEquals(new int[]{2, 0}, BorderMath.aimedFrontier(8, 8, -90f, 6, v));
    }

    @Test
    void aimedFrontierRespectsRange() {
        ChunkView v = square(0, 0);
        assertNull(BorderMath.aimedFrontier(8, 8, 0f, 1, v)); // la Brume est à 2 chunks
        assertNotNull(BorderMath.aimedFrontier(8, 8, 0f, 2, v));
    }

    @Test
    void aimedFrontierFromInsideTheBrume() {
        ChunkView v = square(0, 0);
        // un admin en bypass dans un chunk de frontière : c'est ce chunk qui est visé
        assertArrayEquals(new int[]{2, 0}, BorderMath.aimedFrontier(40, 8, 0f, 6, v));
        // loin dans la Brume : rien de libérable
        assertNull(BorderMath.aimedFrontier(200, 200, 0f, 6, v));
    }

    @Test
    void distanceToChunk() {
        assertEquals(0, BorderMath.distanceToChunk(8, 8, 0, 0), EPS);
        assertEquals(4, BorderMath.distanceToChunk(20, 8, 0, 0), EPS);
        assertEquals(5, BorderMath.distanceToChunk(-3, -4, 0, 0), EPS);
    }

    @Test
    void frontierDefinition() {
        ChunkView v = square(0, 0);
        assertTrue(v.isFrontier(2, 0));
        assertTrue(v.isFrontier(0, -2));
        assertFalse(v.isFrontier(2, 2), "un coin en diagonale n'est pas libérable");
        assertFalse(v.isFrontier(0, 0), "déjà libre");
        assertFalse(v.isFrontier(5, 5));
    }
}
