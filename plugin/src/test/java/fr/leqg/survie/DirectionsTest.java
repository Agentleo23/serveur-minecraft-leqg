package fr.leqg.survie;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Direction du regard en français à partir du lacet Minecraft (0 = sud, 90 = ouest, 180 = nord, 270 = est). */
class DirectionsTest {

    private static String dir(float yaw) {
        int i = Directions.index(yaw);
        return Directions.name(i) + " (" + Directions.abbreviation(i) + ")";
    }

    @Test
    void lesQuatrePointsCardinaux() {
        assertEquals("Sud (S)", dir(0));
        assertEquals("Ouest (O)", dir(90));
        assertEquals("Nord (N)", dir(180));
        assertEquals("Nord (N)", dir(-180));
        assertEquals("Est (E)", dir(-90));
        assertEquals("Est (E)", dir(270));
    }

    @Test
    void lesDirectionsIntermediaires() {
        assertEquals("Sud-ouest (SO)", dir(45));
        assertEquals("Nord-ouest (NO)", dir(135));
        assertEquals("Nord-est (NE)", dir(-135));
        assertEquals("Nord-est (NE)", dir(225));
        assertEquals("Sud-est (SE)", dir(-45));
        assertEquals("Sud-est (SE)", dir(315));
    }

    @Test
    void limitesDesSecteursDe45Degres() {
        assertEquals("Sud (S)", dir(22.4f));
        assertEquals("Sud-ouest (SO)", dir(22.5f));
        assertEquals("Sud (S)", dir(-22.4f));
        assertEquals("Sud-est (SE)", dir(-22.6f));
        assertEquals("Sud (S)", dir(359.9f));
        assertEquals("Nord (N)", dir(157.5f));
        assertEquals("Ouest (O)", dir(157.4f - 45));
    }

    @Test
    void lacetsHorsDeLIntervalleHabituel() {
        assertEquals("Sud (S)", dir(720));
        assertEquals("Ouest (O)", dir(450));
        assertEquals("Est (E)", dir(-450));
        assertEquals("Nord (N)", dir(-540));
        assertEquals("Sud (S)", dir(Float.NaN)); // jamais d'exception
        assertEquals("Sud (S)", dir(Float.POSITIVE_INFINITY));
    }

    @Test
    void indicesToujoursValides() {
        for (int i = -16; i <= 16; i++) {
            Directions.name(i); // pas d'ArrayIndexOutOfBoundsException
            Directions.abbreviation(i);
        }
        assertEquals("Nord", Directions.name(4));
        assertEquals("N", Directions.abbreviation(12));
        for (float yaw = -1000; yaw <= 1000; yaw += 7.3f) {
            int i = Directions.index(yaw);
            assertEquals(true, i >= 0 && i < 8, "yaw " + yaw + " → " + i);
        }
    }
}
