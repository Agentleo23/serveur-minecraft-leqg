package fr.leqg.core.espace;

import fr.leqg.core.espace.Decision.Action;
import fr.leqg.core.espace.Decision.Entree;
import fr.leqg.core.espace.Decision.Lecture;
import fr.leqg.core.espace.Decision.Moment;
import fr.leqg.core.espace.Decision.Sortie;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La table complète de la décision (marqueur, session rendue, coffre en cours, lisibilité, espace, moment). */
class DecisionTest {

    private static Sortie d(String m, String r, boolean q, String pending, Lecture l, Espace e, Moment mo) {
        return Decision.decide(new Entree(m, r, q, pending, l, e, mo, false));
    }

    @Test
    void cheminNormal() {
        // en survie, rien en cours : rien à faire
        assertEquals(Action.RIEN, d(null, null, false, null, Lecture.ABSENT, Espace.SURVIE, Moment.CONNEXION).action());
        assertEquals(Action.RIEN, d(null, "A", false, null, Lecture.ABSENT, Espace.SURVIE, Moment.CONTROLE).action());
        // aux mini-jeux avec son coffre : la situation normale au contrôle
        assertEquals(Action.RIEN, d("A", null, false, "A", Lecture.LISIBLE, Espace.MINIJEUX, Moment.CONTROLE).action());
    }

    @Test
    void marqueurEtCoffreLisibleOnRend() {
        // connexion : un joueur marqué revient toujours en survie
        for (Espace e : Espace.values()) {
            Sortie s = d("A", null, false, "A", Lecture.LISIBLE, e, Moment.CONNEXION);
            assertEquals(Action.RENDRE, s.action(), e.name());
            assertFalse(s.orphelinerEnAttente());
        }
        // contrôle : en survie avec un marqueur (passage interrompu par une erreur) → on rend (auto-réparation)
        assertEquals(Action.RENDRE, d("A", null, false, "A", Lecture.LISIBLE, Espace.SURVIE, Moment.CONTROLE).action());
        // coffre archivé ou orphelin (plus en cours) mais lisible : on rend aussi
        assertEquals(Action.RENDRE, d("A", "Z", false, null, Lecture.LISIBLE, Espace.SURVIE, Moment.CONNEXION).action());
    }

    @Test
    void marqueurEtUnAutreCoffreEnCours() {
        // .dat restauré d'une vieille sauvegarde : le marqueur A, mais un coffre B en cours
        Sortie s = d("A", null, false, "B", Lecture.LISIBLE, Espace.SURVIE, Moment.CONNEXION);
        assertEquals(Action.RENDRE, s.action());
        assertTrue(s.orphelinerEnAttente(), "B n'est désigné par personne : aux orphelins, jamais supprimé");
    }

    @Test
    void marqueurSansCoffreQuarantaine() {
        for (Lecture l : new Lecture[]{Lecture.ABSENT, Lecture.ILLISIBLE}) {
            assertEquals(Action.QUARANTAINE, d("A", null, false, null, l, Espace.MINIJEUX, Moment.CONNEXION).action());
            assertEquals(Action.QUARANTAINE, d("A", null, false, "A", l, Espace.SURVIE, Moment.CONNEXION).action());
            assertEquals(Action.QUARANTAINE, d("A", null, false, null, l, Espace.SURVIE, Moment.CONTROLE).action());
        }
        // déjà en quarantaine : le contrôle attend l'admin, la connexion réessaie
        assertEquals(Action.RIEN, d("A", null, true, null, Lecture.ILLISIBLE, Espace.SURVIE, Moment.CONTROLE).action());
        assertEquals(Action.QUARANTAINE, d("A", null, true, null, Lecture.ILLISIBLE, Espace.SURVIE, Moment.CONNEXION).action());
        // le coffre est redevenu lisible (l'admin a réparé le fichier) : rendu, quarantaine levée
        Sortie s = d("A", null, true, "A", Lecture.LISIBLE, Espace.SURVIE, Moment.CONNEXION);
        assertEquals(Action.RENDRE, s.action());
        assertTrue(s.leverQuarantaine());
    }

    @Test
    void sansMarqueurCoffreDejaRenduOnArchive() {
        // plantage entre l'enregistrement du joueur et l'archivage
        Sortie s = d(null, "A", false, "A", Lecture.ABSENT, Espace.SURVIE, Moment.CONNEXION);
        assertEquals(Action.ARCHIVER, s.action());
        assertFalse(s.renvoyerEnSurvie());
        assertEquals(Action.ARCHIVER, d(null, "A", false, "A", Lecture.ABSENT, Espace.SURVIE, Moment.CONTROLE).action());
    }

    @Test
    void sansMarqueurCoffreEnCoursOrphelin() {
        // le départ n'a jamais atteint le .dat (plantage juste après) : l'état enregistré est celui de la survie
        Sortie s = d(null, null, false, "A", Lecture.ABSENT, Espace.SURVIE, Moment.CONNEXION);
        assertEquals(Action.ORPHELIN, s.action());
        assertFalse(s.renvoyerEnSurvie());
        assertEquals(Action.ORPHELIN, d(null, "Z", false, "A", Lecture.ABSENT, Espace.SURVIE, Moment.CONNEXION).action());
        // … et s'il est (impossible en principe) aux mini-jeux, on le renvoie aussi en survie
        Sortie odd = d(null, "Z", false, "A", Lecture.ABSENT, Espace.MINIJEUX, Moment.CONNEXION);
        assertEquals(Action.ORPHELIN, odd.action());
        assertTrue(odd.renvoyerEnSurvie());
    }

    @Test
    void anomalieAuxMiniJeuxSansRien() {
        Sortie s = d(null, null, false, null, Lecture.ABSENT, Espace.MINIJEUX, Moment.CONTROLE);
        assertEquals(Action.ANOMALIE, s.action());
        assertTrue(s.renvoyerEnSurvie());
        assertEquals(Action.ANOMALIE, d(null, "A", false, null, Lecture.ABSENT, Espace.MINIJEUX, Moment.CONNEXION).action());
    }

    @Test
    void quarantainePerimeeLevee() {
        Sortie s = d(null, "A", true, null, Lecture.ABSENT, Espace.SURVIE, Moment.CONNEXION);
        assertEquals(Action.RIEN, s.action());
        assertTrue(s.leverQuarantaine());
    }

    @Test
    void pendantUnPassageRien() {
        for (String m : new String[]{null, "A"}) {
            for (Espace e : Espace.values()) {
                for (Moment mo : Moment.values()) {
                    assertEquals(Action.RIEN, Decision.decide(new Entree(m, null, false, "B", Lecture.ILLISIBLE, e, mo,
                            true)).action());
                }
            }
        }
    }

    /** Toutes les combinaisons : jamais d'erreur, et jamais une action qui détruirait l'un des deux états. */
    @Test
    void tableComplete() {
        String[] markers = {null, "A"};
        String[] rendus = {null, "A", "Z"};
        String[] pendings = {null, "A", "B"};
        int n = 0;
        for (String m : markers) {
            for (String r : rendus) {
                for (boolean q : new boolean[]{false, true}) {
                    for (String p : pendings) {
                        for (Lecture l : Lecture.values()) {
                            for (Espace e : Espace.values()) {
                                for (Moment mo : Moment.values()) {
                                    Sortie s = Decision.decide(new Entree(m, r, q, p, l, e, mo, false));
                                    n++;
                                    if (s.action() == Action.RENDRE) {
                                        assertTrue(m != null && l == Lecture.LISIBLE, "rendre exige un coffre lisible");
                                    }
                                    if (s.action() == Action.ARCHIVER) {
                                        assertTrue(m == null && p != null && p.equals(r),
                                                "archiver seulement un coffre déjà rendu");
                                    }
                                    if (s.action() == Action.ORPHELIN) {
                                        assertTrue(m == null && p != null && !p.equals(r));
                                    }
                                    if (m != null) {
                                        assertFalse(s.action() == Action.ORPHELIN || s.action() == Action.ARCHIVER
                                                || s.action() == Action.ANOMALIE, "un joueur marqué n'est jamais « libéré » sans son coffre");
                                    }
                                    if (s.orphelinerEnAttente()) {
                                        assertTrue(p != null && !p.equals(m));
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        assertEquals(2 * 3 * 2 * 3 * 3 * 2 * 2, n);
    }
}
