package fr.leqg.core.event;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les événements du noyau : rien sans récepteur, valeurs nulles omises, un récepteur qui plante n'arrête rien. */
class EvenementsServeurTest {

    @Test
    void brancherSignalerDebrancher() {
        List<String> recus = new ArrayList<>();
        BiConsumer<String, Map<String, Object>> r = (type, d) -> recus.add(type + " " + d);
        EvenementsServeur.signaler("avant", "a", 1); // personne : rien
        EvenementsServeur.brancher(r);
        try {
            assertTrue(EvenementsServeur.branche());
            EvenementsServeur.signaler("arret-prevu", "secondes", 60L, "raison", null, "par", "Léo");
            assertEquals(List.of("arret-prevu {secondes=60, par=Léo}"), recus);
        } finally {
            EvenementsServeur.debrancher(r);
        }
        assertFalse(EvenementsServeur.branche());
        EvenementsServeur.signaler("apres");
        assertEquals(1, recus.size());
    }

    @Test
    void unRecepteurQuiPlanteNArreteRien() {
        BiConsumer<String, Map<String, Object>> r = (type, d) -> {
            throw new IllegalStateException("disque plein");
        };
        EvenementsServeur.brancher(r);
        try {
            EvenementsServeur.signaler("maintenance", "par", "x"); // pas d'exception
        } finally {
            EvenementsServeur.debrancher(r);
        }
    }
}
