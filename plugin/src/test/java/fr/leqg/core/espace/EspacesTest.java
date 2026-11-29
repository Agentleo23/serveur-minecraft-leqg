package fr.leqg.core.espace;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La règle des espaces : la clé leqg:… est aux mini-jeux, tout le reste (inconnu compris) est la survie. */
class EspacesTest {

    @Test
    void regleDesCles() {
        assertEquals(Espace.MINIJEUX, Espaces.ofKey("leqg:minijeux"));
        assertEquals(Espace.MINIJEUX, Espaces.ofKey("leqg:partie_essai_3"));
        for (String k : new String[]{"minecraft:overworld", "minecraft:the_nether", "minecraft:the_end", "world",
                "terra:monde", "leqgx:minijeux", "minijeux", "", null}) {
            assertEquals(Espace.SURVIE, Espaces.ofKey(k), String.valueOf(k));
        }
        assertEquals(Espace.SURVIE, Espaces.of((org.bukkit.World) null), "un monde inconnu compte comme la survie");
    }

    @Test
    void drapeauDePassage() {
        UUID id = UUID.randomUUID();
        assertFalse(Espaces.isInTransfer(id));
        Espaces.marquerTransfert(id);
        assertTrue(Espaces.isInTransfer(id));
        Espaces.finTransfert(id);
        assertFalse(Espaces.isInTransfer(id));
    }

    /** Une session sert de nom de fichier (archives triées par date) : chiffres, tiret et hexadécimal seulement. */
    @Test
    void sessions() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 200; i++) {
            String s = CoffreStore.nouvelleSession();
            assertTrue(s.matches("\\d{8}-\\d{6}-[0-9a-f]{6}"), s);
            seen.add(s);
        }
        assertTrue(seen.size() > 190, "presque toutes différentes dans la même seconde");
    }

    @Test
    void textes() {
        assertEquals("la survie", Espace.SURVIE.texte());
        assertEquals("les mini-jeux", Espace.MINIJEUX.texte());
        // après « de » : la forme contractée (« de les mini-jeux » n'est pas du français)
        assertEquals("de la survie", Espace.SURVIE.texteDe());
        assertEquals("des mini-jeux", Espace.MINIJEUX.texteDe());
        for (Espace e : Espace.values()) {
            assertTrue(e.texteDe().startsWith("de la ") || e.texteDe().startsWith("des ") || e.texteDe().startsWith("du "),
                    e.texteDe());
        }
    }
}
