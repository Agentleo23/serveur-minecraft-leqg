package fr.leqg.core.stats;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Survie séparée des mini-jeux (docs/dev/DISCORD.md § 5.1, § 14.9). Les stats sans sous-type ({@code custom/…}) sont
 * remises à leur valeur de départ par le coffre de survie au retour ; on simule ici ce que fait le serveur.
 */
class IsolationTest {

    private static Map<String, Long> m(Object... kv) {
        TreeMap<String, Long> out = new TreeMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            out.put((String) kv[i], ((Number) kv[i + 1]).longValue());
        }
        return out;
    }

    /** Ce que fait le coffre de survie au retour : les stats sans sous-type reprennent la valeur du départ. */
    private static Map<String, Long> remise(Map<String, Long> vanilla, Map<String, Long> auDepart) {
        Map<String, Long> out = new TreeMap<>();
        vanilla.forEach((k, v) -> {
            if (Isolation.aSousType(k)) {
                out.put(k, v);
            }
        });
        auDepart.forEach((k, v) -> {
            if (!Isolation.aSousType(k)) {
                out.put(k, v);
            }
        });
        return out;
    }

    @Test
    void troisMortsAuSpleefUneEnSurvie() {
        Map<String, Long> v = m("custom/deaths", 1, "custom/jump", 100, "mined/stone", 5);
        Isolation iso = Isolation.vide().partir(v);
        // aux mini-jeux : 3 morts, 50 sauts, 20 blocs de neige
        Map<String, Long> v2 = m("custom/deaths", 4, "custom/jump", 150, "mined/stone", 5, "mined/snow_block", 20);
        assertEquals(m("custom/deaths", 1, "custom/jump", 100, "mined/stone", 5), iso.survie(v2), "pendant le séjour");
        assertEquals(m("custom/deaths", 3, "custom/jump", 50, "mined/snow_block", 20), iso.miniJeux(v2));
        // retour : relevé AVANT la remise, puis remise, puis fin du séjour
        iso = iso.relever(v2);
        Map<String, Long> v3 = remise(v2, v);
        iso = iso.revenir(v3);
        assertFalse(iso.enSejour());
        assertEquals(m("custom/deaths", 1, "custom/jump", 100, "mined/stone", 5), iso.survie(v3));
        assertEquals(m("custom/deaths", 3, "custom/jump", 50, "mined/snow_block", 20), iso.miniJeux(v3));
        // de retour en survie : 1 mort et 10 blocs de neige de plus (en survie)
        Map<String, Long> v4 = m("custom/deaths", 2, "custom/jump", 100, "mined/stone", 5, "mined/snow_block", 30);
        assertEquals(m("custom/deaths", 2, "custom/jump", 100, "mined/stone", 5, "mined/snow_block", 10), iso.survie(v4));
        assertEquals(m("custom/deaths", 3, "custom/jump", 50, "mined/snow_block", 20), iso.miniJeux(v4));
    }

    @Test
    void retourSansReleveAvant_laSurvieResteJuste() {
        // le relevé d'avant la remise a manqué : seules les stats à sous-type sont comptées aux mini-jeux
        Map<String, Long> v = m("custom/deaths", 1, "mined/stone", 5);
        Isolation iso = Isolation.vide().partir(v);
        Map<String, Long> v2 = m("custom/deaths", 4, "mined/stone", 5, "mined/snow_block", 20);
        Map<String, Long> v3 = remise(v2, v);
        iso = iso.revenir(v3);
        assertEquals(m("custom/deaths", 1, "mined/stone", 5), iso.survie(v3));
        assertEquals(m("mined/snow_block", 20), iso.miniJeux(v3));
    }

    @Test
    void deconnexionAuxMiniJeuxPuisRetourALaConnexion() {
        Map<String, Long> v = m("custom/deaths", 2, "mined/stone", 5);
        Isolation iso = Isolation.vide().partir(v);
        Map<String, Long> aLaDeconnexion = m("custom/deaths", 4, "mined/stone", 5, "mined/snow_block", 8);
        iso = iso.relever(aLaDeconnexion);
        // hors ligne (fichier = stats à la déconnexion) : la survie est celle du départ
        assertEquals(m("custom/deaths", 2, "mined/stone", 5), iso.survie(aLaDeconnexion));
        assertEquals(m("custom/deaths", 2, "mined/snow_block", 8), iso.miniJeux(aLaDeconnexion));
        // une semaine plus tard : connexion, relevé (rien de neuf), remise, fin du séjour
        iso = iso.relever(aLaDeconnexion);
        Map<String, Long> apres = remise(aLaDeconnexion, v);
        iso = iso.revenir(apres);
        assertEquals(m("custom/deaths", 2, "mined/stone", 5), iso.survie(apres));
        assertEquals(m("custom/deaths", 2, "mined/snow_block", 8), iso.miniJeux(apres));
    }

    @Test
    void plantagePendantLaPartie_statsDuDisquePlusAnciennes() {
        Map<String, Long> v = m("custom/deaths", 5, "mined/stone", 50);
        Isolation iso = Isolation.vide().partir(v);
        // plantage : Minecraft relit un fichier d'avant le départ (sauvegarde de 5 min plus tôt)
        Map<String, Long> disque = m("custom/deaths", 4, "mined/stone", 40);
        iso = iso.relever(disque);
        Map<String, Long> apres = remise(disque, v);
        iso = iso.revenir(apres);
        assertEquals(Map.of(), iso.horsSurvie(), "jamais de différence négative : rien aux mini-jeux");
        assertEquals(m("custom/deaths", 5, "mined/stone", 40), iso.survie(apres), "la survie n'est jamais diminuée"
                + " par l'isolation (la pierre perdue l'a été par le plantage)");
    }

    @Test
    void plantagePendantLaPartie_statsDuDisquePlusRecentes() {
        Map<String, Long> v = m("custom/deaths", 5, "mined/stone", 50);
        Isolation iso = Isolation.vide().partir(v);
        // la sauvegarde automatique a eu lieu pendant la partie, puis plantage
        Map<String, Long> disque = m("custom/deaths", 7, "mined/stone", 50, "mined/white_wool", 12);
        iso = iso.relever(disque);
        Map<String, Long> apres = remise(disque, v);
        iso = iso.revenir(apres);
        assertEquals(m("custom/deaths", 5, "mined/stone", 50), iso.survie(apres));
        assertEquals(m("custom/deaths", 2, "mined/white_wool", 12), iso.miniJeux(apres));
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
        // un séjour resté ouvert (cas anormal) est d'abord fermé au départ suivant
        Isolation iso = Isolation.vide().partir(m("mined/stone", 10)).partir(m("mined/stone", 15));
        assertEquals(m("mined/stone", 5), iso.horsSurvie());
        assertEquals(m("mined/stone", 15), iso.depart());
        assertEquals(m("mined/stone", 10), iso.survie(m("mined/stone", 15)));
    }

    @Test
    void deuxSejours() {
        Map<String, Long> v = m("mined/stone", 10, "custom/deaths", 1);
        Isolation iso = Isolation.vide().partir(v);
        Map<String, Long> v2 = m("mined/stone", 13, "custom/deaths", 2);
        iso = iso.relever(v2).revenir(remise(v2, v));
        Map<String, Long> v3 = m("mined/stone", 20, "custom/deaths", 1); // 7 pierres en survie
        iso = iso.partir(v3);
        Map<String, Long> v4 = m("mined/stone", 22, "custom/deaths", 3);
        assertEquals(m("mined/stone", 17, "custom/deaths", 1), iso.survie(v4));
        assertEquals(m("mined/stone", 5, "custom/deaths", 3), iso.miniJeux(v4));
    }
}
