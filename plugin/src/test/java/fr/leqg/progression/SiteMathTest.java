package fr.leqg.progression;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SiteMathTest {

    @Test
    void spiralCoversEachChunkOnceRingByRing() {
        List<int[]> s = SiteMath.spiral(3);
        assertEquals(49, s.size());
        assertArrayEquals(new int[]{0, 0}, s.get(0));
        Set<Long> seen = new HashSet<>();
        int lastRing = 0;
        for (int[] o : s) {
            assertTrue(seen.add(((long) o[0] << 32) ^ (o[1] & 0xFFFFFFFFL)), "aucun doublon");
            int ring = Math.max(Math.abs(o[0]), Math.abs(o[1]));
            assertTrue(ring >= lastRing, "anneaux dans l'ordre");
            assertTrue(ring <= 3);
            lastRing = ring;
        }
        assertEquals(1, SiteMath.spiral(0).size());
        assertEquals(1, SiteMath.spiral(-5).size());
    }

    @Test
    void medianAndRange() {
        assertEquals(64, SiteMath.median(new int[]{70, 64, 63, 64, 90}));
        assertEquals(63, SiteMath.median(new int[]{63, 64}));
        assertEquals(27, SiteMath.range(new int[]{70, 64, 63, 64, 90}));
        assertEquals(0, SiteMath.range(new int[0]));
        assertThrows(IllegalArgumentException.class, () -> SiteMath.median(new int[0]));
    }

    @Test
    void scoreFavoursFlatAndTreeless() {
        assertTrue(SiteMath.score(2, 0) < SiteMath.score(2, 3));
        assertTrue(SiteMath.score(1, 2) < SiteMath.score(4, 0));
    }

    @Test
    void distanceOutsidePlatform() {
        assertEquals(0, SiteMath.distanceOutside(0, 0, 8));
        assertEquals(0, SiteMath.distanceOutside(8, -8, 8));
        assertEquals(1, SiteMath.distanceOutside(9, 0, 8));
        assertEquals(Math.sqrt(2), SiteMath.distanceOutside(-9, 9, 8), 1e-9);
        assertEquals(5, SiteMath.distanceOutside(0, -13, 8));
    }

    @Test
    void blendingSlopesGently() {
        int floor = 70;
        // juste au bord : à fleur (rabotage) ou un bloc sous la bordure (remblai)
        assertEquals(70, SiteMath.maxTop(floor, 1.0));
        assertEquals(69, SiteMath.minTop(floor, 1.0));
        assertEquals(71, SiteMath.maxTop(floor, 2.0));
        assertEquals(68, SiteMath.minTop(floor, 2.0));
        assertEquals(68, SiteMath.minTop(floor, 1.5));
        // colline : on rabote ; trou : on remblaie ; entre les deux : on garde le terrain naturel
        assertEquals(72, SiteMath.blendedTop(floor, 3.0, 80));
        assertEquals(66, SiteMath.blendedTop(floor, 4.0, 55));
        assertEquals(69, SiteMath.blendedTop(floor, 3.0, 69));
        assertEquals(71, SiteMath.blendedTop(floor, 3.0, 71));
    }

    @Test
    void noiseIsDeterministicAndInRange() {
        for (int x = -20; x < 20; x++) {
            for (int z = -20; z < 20; z++) {
                double n = SiteMath.noise(x, z, 3);
                assertTrue(n >= 0 && n < 1);
                assertEquals(n, SiteMath.noise(x, z, 3));
            }
        }
    }
}
