package fr.leqg.loupgarou.coeur;

import org.junit.jupiter.api.Test;

import java.util.List;

import static fr.leqg.loupgarou.coeur.Horloge.Moment.COUCHER;
import static fr.leqg.loupgarou.coeur.Horloge.Moment.FIN_GRIFFES;
import static fr.leqg.loupgarou.coeur.Horloge.Moment.NUIT;
import static fr.leqg.loupgarou.coeur.Horloge.Moment.RASSEMBLEMENT;
import static fr.leqg.loupgarou.coeur.Horloge.Moment.RESOLUTION;
import static fr.leqg.loupgarou.coeur.Horloge.Moment.REVEIL;
import static fr.leqg.loupgarou.coeur.Horloge.Moment.SORCIERE;
import static fr.leqg.loupgarou.coeur.Horloge.Moment.VERDICT;
import static fr.leqg.loupgarou.coeur.Horloge.Moment.VOTE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** L'horloge du jeu : phases, rattrapage en avant et en arrière (§ 0.3 et § 4). */
class HorlogeTest {

    private final Horloge h = new Horloge(Horloge.Heures.DEFAUT);

    @Test
    void phasesDuJour() {
        assertEquals(Horloge.Phase.JOURNEE, h.phase(0));
        assertEquals(Horloge.Phase.JOURNEE, h.phase(5999));
        assertEquals(Horloge.Phase.DEBAT, h.phase(6000));
        assertEquals(Horloge.Phase.VOTE, h.phase(9600));
        assertEquals(Horloge.Phase.VERDICT, h.phase(10800));
        assertEquals(Horloge.Phase.COUCHER, h.phase(12000));
        assertEquals(Horloge.Phase.NUIT, h.phase(13000));
        assertEquals(Horloge.Phase.FIN_DE_NUIT, h.phase(20000));
        assertEquals(Horloge.Phase.SORCIERE, h.phase(21500));
        assertEquals(Horloge.Phase.AUBE, h.phase(23999));
        assertEquals(Horloge.Phase.NUIT, h.phase(3 * 24000 + 15000), "les jours suivants aussi");
        assertTrue(h.phase(13000).nuit());
        assertFalse(h.phase(12999).nuit());
    }

    @Test
    void lHorlogeSuitLeMondeEnAvant() {
        assertEquals(1500, Horloge.suivre(1000, 50_000, 50_500));
        assertEquals(1000, Horloge.suivre(1000, 50_000, 50_000));
    }

    @Test
    void unRetourEnArriereDevientUnSautEnAvant() {
        // l'horloge est à 15 000 (nuit du jour 0) ; /time set 1000 : on va au prochain 1 000, le jour suivant
        long n = Horloge.suivre(15_000, 15_000, 1_000);
        assertEquals(24_000 + 1_000, n);
        // retour à la même heure, un jour plus tôt : rien ne bouge
        assertEquals(30_000, Horloge.suivre(30_000, 54_000, 30_000));
        // retour plus tard dans le jour (de 2 000 au jour 5 vers 20 000 au jour 1) : 20 000 du même jour
        assertEquals(20_000 + 24_000, Horloge.suivre(24_000 + 2_000, 5 * 24_000 + 2_000, 24_000 + 20_000));
    }

    @Test
    void echeancesDansLOrdreSurPlusieursJours() {
        List<Horloge.Echeance> e = h.echeances(12_500, 24_000 + 6_000, 100);
        assertEquals(List.of(NUIT, FIN_GRIFFES, SORCIERE, RESOLUTION, REVEIL, RASSEMBLEMENT),
                e.stream().map(Horloge.Echeance::moment).toList());
        assertEquals(24_000 + 6_000, e.getLast().t(), "la borne est comprise");
        assertEquals(1, e.getLast().jourAbsolu());
        assertTrue(h.echeances(5_000, 5_000, 10).isEmpty());
        assertTrue(h.echeances(6_000, 6_000, 10).isEmpty(), "déjà jouée");
        assertEquals(List.of(RASSEMBLEMENT), h.echeances(5_999, 6_000, 10).stream().map(Horloge.Echeance::moment).toList());
    }

    @Test
    void unSautDeDeuxJoursRejoueTout() {
        List<Horloge.Echeance> e = h.echeances(0, 2 * 24_000, 100);
        assertEquals(18, e.size(), "8 étapes le jour 0 (son réveil est déjà joué), 9 le jour 1, le réveil du jour 2");
        assertEquals(List.of(RASSEMBLEMENT, VOTE, VERDICT, COUCHER, NUIT, FIN_GRIFFES, SORCIERE, RESOLUTION, REVEIL),
                e.subList(0, 9).stream().map(Horloge.Echeance::moment).toList());
        for (int i = 1; i < e.size(); i++) {
            assertTrue(e.get(i).t() > e.get(i - 1).t());
        }
    }

    @Test
    void limiteDesEcheances() {
        List<Horloge.Echeance> e = h.echeances(0, 100 * 24_000, 5);
        assertEquals(5, e.size());
        assertEquals(RASSEMBLEMENT, e.getFirst().moment(), "les plus anciennes d'abord");
    }

    @Test
    void retourEnArriereEnPleineNuitRejoueLaFinDeLaNuitEtLAube() {
        long horloge = 15_000;
        long nouvelle = Horloge.suivre(horloge, 15_000, 500); // /time set 500
        List<Horloge.Echeance> e = h.echeances(horloge, nouvelle, 100);
        assertEquals(List.of(FIN_GRIFFES, SORCIERE, RESOLUTION, REVEIL), e.stream().map(Horloge.Echeance::moment).toList(),
                "aucune résolution sautée");
    }

    @Test
    void tempsNegatifsEtDurees() {
        assertEquals(23_000, Horloge.heureDuJour(-1_000));
        assertEquals(-1, Horloge.jourAbsolu(-1));
        assertEquals(1000, h.avantProchain(5_000, RASSEMBLEMENT));
        assertEquals(24_000 - 7_000 + 6_000, h.avantProchain(7_000, RASSEMBLEMENT));
        assertEquals("3:10", Horloge.duree(190 * 20));
        assertEquals("0:05", Horloge.duree(100));
        assertEquals("0:00", Horloge.duree(-5));
    }

    @Test
    void heuresReglables() {
        Horloge.Heures ok = new Horloge.Heures(5000, 9000, 10000, 11000, 12500, 19000, 21000, 22500);
        assertNull(ok.probleme());
        assertEquals(5000, new Horloge(ok).heures().rassemblement());
        Horloge.Heures ko = new Horloge.Heures(5000, 4000, 10000, 11000, 12500, 19000, 21000, 22500);
        assertNotNull(ko.probleme());
        assertEquals(Horloge.Heures.DEFAUT, new Horloge(ko).heures(), "heures impossibles : celles du plugin");
        assertNotNull(new Horloge.Heures(6000, 9600, 10800, 12000, 13000, 20000, 21500, 24000).probleme());
    }
}
