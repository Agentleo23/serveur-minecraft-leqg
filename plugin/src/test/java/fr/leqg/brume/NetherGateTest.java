package fr.leqg.brume;

import fr.leqg.monde.util.Narration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les Terres Brûlées : verrou (remise à zéro comprise) et moment de l'annonce d'ouverture. */
class NetherGateTest {

    private static YamlConfiguration bundled(String name) throws Exception {
        try (InputStream in = NetherGateTest.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull(in, name);
            YamlConfiguration y = new YamlConfiguration();
            y.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return y;
        }
    }

    @Test
    void verrouSelonLeChapitreEtLaBrume() {
        assertTrue(NetherGate.locked(false, true, 3, 4), "chapitre 3 : scellé");
        assertFalse(NetherGate.locked(false, true, 4, 4), "chapitre 4 : ouvert");
        assertFalse(NetherGate.locked(false, true, 5, 4), "chapitre 5 : ouvert");
        assertFalse(NetherGate.locked(false, false, 1, 4), "Brume dissipée (victoire, brume off) : ouvert");
    }

    @Test
    void remiseAZeroEnAttenteScelleLeNether() {
        // la Brume est suspendue (isEnabled() faux) mais le Nether ne s'ouvre pas pour autant : la nouvelle partie
        // repartira du chapitre 1
        assertTrue(NetherGate.locked(true, false, 4, 4));
        assertTrue(NetherGate.locked(true, false, 5, 4));
        assertTrue(NetherGate.locked(true, true, 1, 4));
    }

    @Test
    void bordureLaisseeParUnePartiePrecedente() {
        // après une remise à zéro faite au chapitre 4 ou plus, l'ancienne bordure (centrée en 0, 0) reste : la nouvelle
        // partie la reprend, pour pouvoir la retirer si la Brume se dissipe avant son propre chapitre 4
        assertTrue(NetherGate.isLeftoverBorder(800, 0, 0));
        assertTrue(NetherGate.isLeftoverBorder(4096, 0, 0));
        // monde neuf : la bordure de Minecraft, rien à reprendre
        assertFalse(NetherGate.isLeftoverBorder(NetherGate.VANILLA_BORDER, 0, 0));
        assertFalse(NetherGate.isLeftoverBorder(59_999_968, 0, 0));
        // une bordure posée ailleurs (pas par LEQG) n'est pas la nôtre
        assertFalse(NetherGate.isLeftoverBorder(800, 120, -40));
    }

    @Test
    void annonceJusteApresLeRecitDuChapitre() {
        assertEquals(Narration.chapterNarrationEnd(3, false) + NetherGate.OPEN_ANNOUNCE_PAUSE, NetherGate.openAnnounceDelay(3, false));
        assertEquals(270, NetherGate.openAnnounceDelay(3, false)); // offrande à 12,5 s, annonce à 13,5 s
        assertEquals(330, NetherGate.openAnnounceDelay(3, true)); // après un rite : tout est décalé de 3 s
    }

    @Test
    void ordreTitreElyaOffrandeNetherGardiens() throws Exception {
        YamlConfiguration chapitres = bundled("chapitres.yml");
        long reactionDelay = bundled("pnj.yml").getLong("reglages.delai-reactions", 50);
        for (int chapter : new int[]{4, 5}) { // « leqg chapitre 5 » depuis le chapitre 3 ouvre aussi le Nether
            int lines = Narration.introLines(chapitres, chapter);
            assertTrue(lines >= 1, "intro du chapitre " + chapter);
            for (boolean afterRite : new boolean[]{false, true}) {
                long title = afterRite ? Narration.RITE_CEREMONY_DELAY : 0;
                long lastIntroLine = title + Narration.INTRO_FIRST + Narration.INTRO_STEP * (lines - 1);
                long offering = Narration.chapterNarrationEnd(lines, afterRite);
                long nether = NetherGate.openAnnounceDelay(lines, afterRite);
                long firstGuardian = offering + reactionDelay; // MondeModule#onChapterChange
                String ctx = "chapitre " + chapter + (afterRite ? " après un rite" : "");
                assertTrue(title < lastIntroLine && lastIntroLine < offering, ctx);
                assertTrue(offering < nether, "l'annonce du Nether vient après le récit (" + ctx + ")");
                assertTrue(nether < firstGuardian, "et avant la première réaction d'un Gardien (" + ctx + ")");
            }
        }
    }
}
