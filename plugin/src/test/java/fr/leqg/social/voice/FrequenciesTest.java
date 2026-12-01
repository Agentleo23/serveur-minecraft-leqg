package fr.leqg.social.voice;

import fr.leqg.social.voice.Frequencies.FrequencySet;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrequenciesTest {

    @Test
    void clampEtValidite() {
        assertEquals(1, Frequencies.clamp(-5));
        assertEquals(1, Frequencies.clamp(0));
        assertEquals(42, Frequencies.clamp(42));
        assertEquals(99, Frequencies.clamp(100));
        assertTrue(Frequencies.isValid(1));
        assertTrue(Frequencies.isValid(99));
        assertFalse(Frequencies.isValid(0));
        assertFalse(Frequencies.isValid(100));
    }

    @Test
    void laMoletteBoucle() {
        assertEquals(2, Frequencies.step(1, 1));
        assertEquals(1, Frequencies.step(99, 1));
        assertEquals(99, Frequencies.step(1, -1));
        assertEquals(90, Frequencies.step(1, -10)); // 99, 98, … , 90 : dix crans vers le bas
        assertEquals(9, Frequencies.step(98, 10));
        assertEquals(50, Frequencies.step(50, 99));
        assertEquals(50, Frequencies.step(50, -198));
    }

    @Test
    void lectureDesFrequencesTapees() {
        assertEquals(OptionalInt.of(7), Frequencies.parse("7"));
        assertEquals(OptionalInt.of(42), Frequencies.parse(" 42 "));
        assertEquals(OptionalInt.of(7), Frequencies.parse("07"));
        assertEquals(OptionalInt.empty(), Frequencies.parse("0"));
        assertEquals(OptionalInt.empty(), Frequencies.parse("100"));
        assertEquals(OptionalInt.empty(), Frequencies.parse("-3"));
        assertEquals(OptionalInt.empty(), Frequencies.parse("canal 7"));
        assertEquals(OptionalInt.empty(), Frequencies.parse(""));
        assertEquals(OptionalInt.empty(), Frequencies.parse(null));
        assertEquals(OptionalInt.empty(), Frequencies.parse("99999999999"));
    }

    @Test
    void ensembleDeFrequencesSur128Bits() {
        FrequencySet s = FrequencySet.EMPTY;
        assertTrue(s.isEmpty());
        s = s.with(1).with(63).with(64).with(99).with(0).with(102).with(63);
        assertEquals(4, s.size());
        assertTrue(s.contains(1));
        assertTrue(s.contains(63));
        assertTrue(s.contains(64));
        assertTrue(s.contains(99));
        assertFalse(s.contains(2));
        assertFalse(s.contains(0));
        assertFalse(s.contains(102));
        assertEquals(List.of(1, 63, 64, 99), s.toList());
        assertEquals(FrequencySet.of(1, 63, 64, 99), s, "record : égalité par valeur");
    }

    @Test
    void etatDeRadio() {
        RadioState st = new RadioState(false, 150);
        assertEquals(99, st.frequency());
        assertTrue(st.toggled().on());
        assertEquals(5, st.withFrequency(5).frequency());
        assertFalse(RadioState.off(3).on());
    }

    @Test
    void canauxReservesDuLoupGarou() {
        assertTrue(Frequencies.isChannel(Frequencies.CANAL_VILLAGE));
        assertTrue(Frequencies.isChannel(Frequencies.CANAL_MEUTE));
        assertTrue(Frequencies.isChannel(7));
        assertFalse(Frequencies.isChannel(102));
        assertFalse(Frequencies.isValid(Frequencies.CANAL_VILLAGE), "jamais réglable à la molette");
        assertTrue(Frequencies.parse("100").isEmpty(), "ni tapé par un joueur");
        FrequencySet s = FrequencySet.of(7, Frequencies.CANAL_VILLAGE, Frequencies.CANAL_MEUTE);
        assertTrue(s.contains(Frequencies.CANAL_MEUTE));
        assertEquals(List.of(7, 100, 101), s.toList());
        assertEquals(List.of(7), s.withoutReserved().toList());
        assertEquals(3, s.size());
        assertEquals("village", Frequencies.label(100));
        assertEquals("meute", Frequencies.label(101));
        assertEquals("7", Frequencies.label(7));
    }
}
