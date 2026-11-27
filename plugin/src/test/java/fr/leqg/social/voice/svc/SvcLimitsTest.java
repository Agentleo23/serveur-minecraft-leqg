package fr.leqg.social.voice.svc;

import fr.leqg.social.voice.VolumeIcons;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Limites du protocole Simple Voice Chat 2.6.27 (vues sur le banc : un nom de catégorie trop long fait
 * échouer l'envoi du paquet à CHAQUE joueur), et stabilité des identifiants de canaux.
 */
class SvcLimitsTest {

    @Test
    void categoriesDeVolumeDansLesLimitesDeSvc() {
        for (String id : new String[]{SvcVoiceBackend.CATEGORY_RADIO, SvcVoiceBackend.CATEGORY_SPY}) {
            assertTrue(id.matches("[a-z_]{1,16}"), "identifiant SVC invalide : " + id);
        }
        for (String name : new String[]{SvcVoiceBackend.CATEGORY_RADIO_NAME, SvcVoiceBackend.CATEGORY_SPY_NAME}) {
            assertTrue(name.length() <= 16, "nom de catégorie > 16 caractères : " + name);
        }
        assertEquals(16, VolumeIcons.radio().length);
        assertEquals(16, VolumeIcons.spy()[0].length);
    }

    @Test
    void canauxStablesEtDistinctsDuCanalDeProximite() {
        UUID player = UUID.fromString("5e4b2f3a-1111-4222-8333-944455556666");
        UUID radio = RadioCodec.channelFor("leqg-radio:", player);
        assertEquals(radio, RadioCodec.channelFor("leqg-radio:", player), "même joueur → même canal");
        assertNotEquals(player, radio, "le canal radio ne doit pas être le canal de proximité (UUID du joueur)");
        assertNotEquals(radio, RadioCodec.channelFor("leqg-ecoute:", player), "radio et écoute séparées");
        assertEquals(radio, new RadioCodec(player).channelId());
    }
}
