package fr.leqg.minijeux.jeux.bedwars;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Un lit entièrement couvert ne se casse pas « à travers » les blocs (sceptique 2.4.1, X1). */
class LitCouvertTest {

    private static final CarteQG.Bloc TETE = new CarteQG.Bloc(0, 65, -3);
    private static final CarteQG.Bloc PIED = new CarteQG.Bloc(0, 65, -2);

    /** Les blocs qui touchent le lit : le sol (2), six laines autour, deux dessus, comme au banc X1. */
    private static Set<List<Integer>> autour() {
        Set<List<Integer>> s = new HashSet<>();
        for (CarteQG.Bloc b : List.of(TETE, PIED)) {
            s.add(List.of(b.x(), b.y() - 1, b.z()));
            s.add(List.of(b.x(), b.y() + 1, b.z()));
            s.add(List.of(b.x() + 1, b.y(), b.z()));
            s.add(List.of(b.x() - 1, b.y(), b.z()));
        }
        s.add(List.of(0, 65, -4));
        s.add(List.of(0, 65, -1));
        return s;
    }

    @Test
    void litEntoureDeLaineCouvert() {
        Set<List<Integer>> pleins = autour();
        assertEquals(10, pleins.size());
        List<int[]> vus = new ArrayList<>();
        assertTrue(LitCouvert.couvert(TETE, PIED, (x, y, z, dx, dy, dz) -> {
            vus.add(new int[]{x, y, z, dx, dy, dz});
            return pleins.contains(List.of(x, y, z));
        }));
        assertEquals(10, vus.size(), "cinq faces par moitié (pas celle entre la tête et le pied)");
        for (int[] v : vus) {
            // la face demandée est tournée vers le lit
            int bx = v[0] + v[3];
            int by = v[1] + v[4];
            int bz = v[2] + v[5];
            assertTrue((bx == TETE.x() && by == TETE.y() && bz == TETE.z()) || (bx == PIED.x() && by == PIED.y()
                    && bz == PIED.z()), "face vers le lit");
        }
    }

    @Test
    void uneSeuleFaceOuverteSuffit() {
        for (List<Integer> retire : autour()) {
            Set<List<Integer>> pleins = autour();
            pleins.remove(retire);
            assertFalse(LitCouvert.couvert(TETE, PIED, (x, y, z, dx, dy, dz) -> pleins.contains(List.of(x, y, z))),
                    "ouvert par " + retire);
        }
    }

    @Test
    void litADecouvert() {
        assertFalse(LitCouvert.couvert(TETE, PIED, (x, y, z, dx, dy, dz) -> y < 65), "seulement le sol dessous");
    }

    @Test
    void litDansLAutreSens() {
        CarteQG.Bloc t = new CarteQG.Bloc(5, 70, 5);
        CarteQG.Bloc p = new CarteQG.Bloc(6, 70, 5);
        assertTrue(LitCouvert.couvert(t, p, (x, y, z, dx, dy, dz) -> !(x == 5 && y == 70 && z == 5)
                && !(x == 6 && y == 70 && z == 5)));
        assertFalse(LitCouvert.couvert(t, p, (x, y, z, dx, dy, dz) -> !(x == 7 && y == 70 && z == 5)));
    }
}
