package fr.leqg.progression;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void poorestStartChunkIgnoresTheSanctuaryChunk() {
        // le chunk du Sanctuaire (au centre) est toujours vidé par la plateforme : il ne compte pas
        int[][] logs = {{40, 31, 55}, {12, 0, 38}, {27, 64, 19}};
        assertEquals(12, SiteMath.poorestNeighbourLogs(logs));
        assertEquals(0, SiteMath.poorestNeighbourLogs(new int[][]{{0, 9, 9}, {9, 0, 9}, {9, 9, 9}}), "un vrai voisin vide compte");
        assertEquals(-1, SiteMath.poorestNeighbourLogs(new int[][]{{0}}), "rayon 0 : pas de voisin");
        int[][] r2 = new int[5][5];
        for (int[] row : r2) {
            java.util.Arrays.fill(row, 30);
        }
        r2[2][2] = 0;
        r2[0][4] = 7;
        assertEquals(7, SiteMath.poorestNeighbourLogs(r2), "rayon 2 : 24 voisins");
    }

    @Test
    void startWoodTextNamesTheNeighbours() {
        assertEquals("Bois dans les 9 chunks de départ : 292 bûches (le moins boisé des 8 chunks autour du Sanctuaire : 12), "
                + "1504 blocs de feuilles", SiteMath.startWoodText(9, 292, 12, 1504));
        assertEquals("Bois dans le chunk de départ : 1 bûche, 0 bloc de feuilles", SiteMath.startWoodText(1, 1, -1, 0));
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
    void siteScorePrefersOpenButWoodedSites() {
        int ring = 175; // points de la couronne autour de la plateforme (voir SanctuaryBuilder#evaluate)
        double clearing = SiteMath.siteScore(2, 0, 50, ring, 0);  // clairière au milieu des bois
        double sparse = SiteMath.siteScore(2, 0, 16, ring, 0);    // savane clairsemée
        double dark = SiteMath.siteScore(2, 0, 160, ring, 9);     // forêt noire (monstres sous la canopée)
        double bare = SiteMath.siteScore(0, 0, 2, ring, 0);       // plaine toute plate, presque sans arbres
        assertTrue(clearing < sparse, "une clairière boisée bat une savane clairsemée");
        assertTrue(sparse < dark, "la forêt noire ne gagne qu'à défaut de mieux");
        assertTrue(dark < bare, "un départ sans bois perd toujours (pas d'établi, pas de première offrande)");
        // même plate et sans arbre à abattre, une plaine nue perd contre une forêt un peu bosselée
        assertTrue(SiteMath.siteScore(5, 6, 60, ring, 0) < SiteMath.siteScore(0, 0, 0, ring, 0));
        // une canopée fermée coûte un peu, sans être éliminatoire
        assertTrue(SiteMath.siteScore(2, 0, 170, ring, 0) > clearing);
        assertTrue(SiteMath.siteScore(2, 0, 170, ring, 0) < bare);
    }

    @Test
    void woodedNeedsAFewTreesAround() {
        assertFalse(SiteMath.isWooded(0, 0));
        assertFalse(SiteMath.isWooded(2, 175));
        assertFalse(SiteMath.isWooded(13, 175));
        assertTrue(SiteMath.isWooded(14, 175));
        assertFalse(SiteMath.isWooded(2, 10), "au moins 3 points d'arbre, même sur une petite couronne");
        assertTrue(SiteMath.isWooded(3, 10));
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
