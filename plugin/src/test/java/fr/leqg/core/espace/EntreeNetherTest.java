package fr.leqg.core.espace;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Le point d'entrée au Nether noté dans les données du joueur pendant les mini-jeux (sceptique 2.3.0). */
class EntreeNetherTest {

    @Test
    void allerRetourExact() {
        for (double[] v : new double[][]{{79.5, 72.0, -118.5}, {0, 0, 0}, {-29999984.123456789, -64, 29999984.987654321},
                {1e-9, 320.000001, -0.3000000000000001}}) {
            assertArrayEquals(v, EntreeNether.lire(EntreeNether.ecrire(v)), 0.0);
        }
        assertEquals("79.5;72.0;-118.5", EntreeNether.ecrire(new double[]{79.5, 72, -118.5}), "point décimal, jamais de virgule");
    }

    @Test
    void texteAbimeOuAbsent() {
        for (String s : new String[]{null, "", "1;2", "1;2;3;4", "a;b;c", "1,5;2;3", "NaN;1;2", "Infinity;1;2", ";;"}) {
            assertNull(EntreeNether.lire(s), String.valueOf(s));
        }
    }
}
