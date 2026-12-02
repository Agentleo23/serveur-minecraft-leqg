package fr.leqg.core.stats;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Survie = vanilla − hors survie : les scénarios de docs/dev/DISCORD.md § 5.1. */
class IsolationTest {

    private static Map<String, Long> m(Object... kv) {
        java.util.TreeMap<String, Long> out = new java.util.TreeMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            out.put((String) kv[i], ((Number) kv[i + 1]).longValue());
        }
        return out;
    }

    @Test
    void troisMortsAuSpleefUneEnSurvie() {
        Isolation iso = Isolation.vide();
        // en survie : 1 mort, 100 sauts
        Map<String, Long> v = m("custom/deaths", 1, "custom/jump", 100);
        iso = iso.partir(v);
        // aux mini-jeux : 3 morts, 50 sauts, 20 blocs de neige
        Map<String, Long> v2 = m("custom/deaths", 4, "custom/jump", 150, "mined/snow_block", 20);
        assertEquals(m("custom/deaths", 1, "custom/jump", 100), iso.survie(v2), "pendant le séjour");
        assertEquals(m("custom/deaths", 3, "custom/jump", 50, "mined/snow_block", 20), iso.miniJeux(v2));
        iso = iso.revenir(v2);
        assertNull(iso.depart());
        // de retour en survie : 10 sauts de plus
        Map<String, Long> v3 = m("custom/deaths", 4, "custom/jump", 160, "mined/snow_block", 20);
        assertEquals(m("custom/deaths", 1, "custom/jump", 110), iso.survie(v3));
        assertEquals(m("custom/deaths", 3, "custom/jump", 50, "mined/snow_block", 20), iso.miniJeux(v3));
    }

    @Test
    void plantagePendantLaPartie_statsDuDisquePlusAnciennes() {
        Isolation iso = Isolation.vide().partir(m("custom/deaths", 5, "custom/jump", 200));
        // plantage : Minecraft relit un fichier d'avant le départ (sauvegarde de 5 min plus tôt)
        Map<String, Long> disque = m("custom/deaths", 4, "custom/jump", 180);
        iso = iso.revenir(disque);
        assertEquals(Map.of(), iso.horsSurvie(), "jamais de différence négative : rien aux mini-jeux");
        assertEquals(m("custom/deaths", 4, "custom/jump", 180), iso.survie(disque), "la survie n'est jamais diminuée");
    }

    @Test
    void plantagePendantLaPartie_statsDuDisquePlusRecentes() {
        Isolation iso = Isolation.vide().partir(m("custom/deaths", 5));
        // la sauvegarde automatique a eu lieu pendant la partie (2 morts aux mini-jeux), puis plantage
        Map<String, Long> disque = m("custom/deaths", 7);
        iso = iso.revenir(disque);
        assertEquals(m("custom/deaths", 5), iso.survie(disque));
        assertEquals(m("custom/deaths", 2), iso.miniJeux(disque));
    }

    @Test
    void deconnexionAuxMiniJeux_laDifferenceEstClose() {
        Isolation iso = Isolation.vide().partir(m("custom/jump", 10));
        iso = iso.cloturer(m("custom/jump", 30)); // déconnexion : 20 sauts aux mini-jeux
        assertEquals(m("custom/jump", 20), iso.horsSurvie());
        assertEquals(m("custom/jump", 30), iso.depart(), "nouvelle photo");
        // il revient une semaine plus tard (retour en survie à la connexion) : rien de plus aux mini-jeux
        iso = iso.revenir(m("custom/jump", 30));
        assertEquals(m("custom/jump", 20), iso.horsSurvie());
        assertEquals(m("custom/jump", 10), iso.survie(m("custom/jump", 30)));
    }

    @Test
    void statsQuiNeSAdditionnentPas() {
        Isolation iso = Isolation.vide().partir(m("custom/time_since_death", 5000, "custom/jump", 1));
        Map<String, Long> v = m("custom/time_since_death", 100, "custom/jump", 3);
        assertEquals(m("custom/time_since_death", 100, "custom/jump", 1), iso.survie(v), "valeur de Minecraft telle quelle");
        assertEquals(m("custom/jump", 2), iso.miniJeux(v), "jamais aux mini-jeux");
    }

    @Test
    void departSansRetourPuisNouveauDepart() {
        // une photo restée (cas anormal) est d'abord close au départ suivant
        Isolation iso = Isolation.vide().partir(m("custom/jump", 10)).partir(m("custom/jump", 15));
        assertEquals(m("custom/jump", 5), iso.horsSurvie());
        assertEquals(m("custom/jump", 15), iso.depart());
    }
}
