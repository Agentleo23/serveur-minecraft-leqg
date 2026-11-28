package fr.leqg.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Accord du pluriel : 0 et 1 au singulier, comme en français. */
class TextUtilTest {

    @Test
    void pluriel() {
        assertEquals("joueur", TextUtil.plural(0, "joueur", "joueurs"));
        assertEquals("joueur", TextUtil.plural(1, "joueur", "joueurs"));
        assertEquals("joueurs", TextUtil.plural(2, "joueur", "joueurs"));
        assertEquals("joueurs", TextUtil.plural(-3, "joueur", "joueurs"));
    }

    @Test
    void nombreEtNomAccorde() {
        assertEquals("0 joueur connecté", TextUtil.count(0, "joueur connecté", "joueurs connectés"));
        assertEquals("1 joueur connecté", TextUtil.count(1, "joueur connecté", "joueurs connectés"));
        assertEquals("12 joueurs connectés", TextUtil.count(12, "joueur connecté", "joueurs connectés"));
        assertEquals("3000000000 octets", TextUtil.count(3_000_000_000L, "octet", "octets"));
    }
}
