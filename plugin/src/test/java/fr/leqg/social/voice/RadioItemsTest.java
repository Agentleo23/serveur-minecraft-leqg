package fr.leqg.social.voice;

import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Apparence du talkie-walkie : modèle 3D du pack de ressources, lueur, nom qui dit l'état. */
class RadioItemsTest {

    @Test
    void modele3dDuPackDeRessources() {
        // les textes que lit client/ressources/assets/minecraft/items/echo_shard.json
        assertEquals("leqg:talkie", RadioItems.model(RadioState.off(7)));
        assertEquals("leqg:talkie_allume", RadioItems.model(new RadioState(true, 7)));
    }

    @Test
    void lueur_jamaisAvecLePack() {
        for (VoiceConfig.Glint g : VoiceConfig.Glint.values()) {
            assertFalse(RadioItems.glint(g, true, true), g + " : avec le pack, le modèle 3D montre l'état");
            assertFalse(RadioItems.glint(g, false, true), g.name());
        }
        assertTrue(RadioItems.glint(VoiceConfig.Glint.WHEN_ON, true, false), "sans le pack : brille allumé");
        assertFalse(RadioItems.glint(VoiceConfig.Glint.WHEN_ON, false, false));
        assertTrue(RadioItems.glint(VoiceConfig.Glint.ALWAYS, false, false));
        assertFalse(RadioItems.glint(VoiceConfig.Glint.NEVER, true, false));
    }

    @Test
    void leNomDitLEtat() {
        assertEquals("📻 Talkie-walkie (allumé) · canal 7", Msg.plain(RadioItems.name(new RadioState(true, 7))));
        assertEquals("📻 Talkie-walkie (éteint)", Msg.plain(RadioItems.name(RadioState.off(7))));
    }
}
