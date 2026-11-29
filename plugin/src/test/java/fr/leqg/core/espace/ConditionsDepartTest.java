package fr.leqg.core.espace;

import fr.leqg.core.Msg;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chaque refus de départ a sa phrase en français ; un joueur tranquille peut partir. */
class ConditionsDepartTest {

    private static final ConditionsDepart.Etat OK = new ConditionsDepart.Etat(true, null, true, false, false, null, true,
            false, false, true, false, false, false, false, false, false, false, false, Long.MAX_VALUE, 10_000, false,
            false, false, false, false);

    private static ConditionsDepart.Etat with(UnaryOperator<Object[]> edit) {
        Object[] v = {OK.ouvert(), OK.fermeture(), OK.enSurvie(), OK.marqueur(), OK.coffreEnCours(), OK.stockage(),
                OK.salonPret(), OK.mort(), OK.dort(), OK.auSol(), OK.modeLibre(), OK.plane(), OK.trident(), OK.monture(),
                OK.passagers(), OK.laisse(), OK.perles(), OK.brule(), OK.depuisDegatsMs(), OK.combatMs(), OK.portail(),
                OK.enTransfert(), OK.quarantaine(), OK.tridentRevient(), OK.tridentEnVol()};
        v = edit.apply(v);
        return new ConditionsDepart.Etat((boolean) v[0], (String) v[1], (boolean) v[2], (boolean) v[3], (boolean) v[4],
                (String) v[5], (boolean) v[6], (boolean) v[7], (boolean) v[8], (boolean) v[9], (boolean) v[10],
                (boolean) v[11], (boolean) v[12], (boolean) v[13], (boolean) v[14], (boolean) v[15], (boolean) v[16],
                (boolean) v[17], (long) v[18], (long) v[19], (boolean) v[20], (boolean) v[21], (boolean) v[22],
                (boolean) v[23], (boolean) v[24]);
    }

    private static ConditionsDepart.Etat set(int i, Object value) {
        return with(v -> {
            v[i] = value;
            return v;
        });
    }

    private static String plain(ConditionsDepart.Etat e) {
        String r = ConditionsDepart.refus(e);
        return r == null ? null : Msg.plain(Msg.mm(r));
    }

    @Test
    void unJoueurTranquillePeutPartir() {
        assertNull(ConditionsDepart.refus(OK));
        // en créatif, pas besoin d'être au sol
        assertNull(ConditionsDepart.refus(with(v -> {
            v[9] = false;
            v[10] = true;
            return v;
        })));
    }

    @Test
    void chaqueRefusASaPhrase() {
        // hors de la survie sans marqueur : la même phrase que « déjà aux mini-jeux »
        assertEquals(plain(set(3, true)), plain(set(2, false)));
        List<ConditionsDepart.Etat> cases = List.of(set(0, false), set(21, true), set(22, true),
                set(3, true), set(4, true), set(5, "disque plein"), set(6, false), set(7, true), set(8, true),
                set(11, true), set(12, true), set(13, true), set(14, true), set(15, true), set(16, true), set(17, true),
                set(9, false), set(18, 3_500L), set(20, true), set(23, true), set(24, true));
        Set<String> seen = new HashSet<>();
        for (ConditionsDepart.Etat e : cases) {
            String text = plain(e);
            assertTrue(text != null && !text.isBlank(), e.toString());
            assertTrue(seen.add(text), "phrase en double : " + text);
            assertFalse(text.contains("(s)") || text.contains("vous "), "tutoiement et accords : " + text);
        }
        assertEquals(cases.size(), seen.size());
    }

    /**
     * Un trident lancé n'est plus dans l'inventaire, donc pas dans le coffre : refusé tant qu'il revient (Loyauté) ou
     * qu'il vole, même en créatif (réparation du 29/11/2026 : un trident Loyauté lancé pendant la préparation filait
     * à travers la survie vers les coordonnées du salon).
     */
    @Test
    void tridentLance() {
        assertEquals("Attends que ton trident soit revenu.", plain(with(v -> {
            v[9] = false;
            v[10] = true; // créatif : pas besoin d'être au sol, mais le trident compte
            v[23] = true;
            return v;
        })));
        assertEquals("Attends que ton trident soit revenu.", plain(with(v -> {
            v[23] = true;
            v[24] = true;
            return v;
        })), "les deux à la fois : celui qui revient d'abord");
        // la perle d'abord (même phrase qu'avant pour qui a les deux)
        assertEquals("Attends que ta perle de l'Ender soit retombée.", plain(with(v -> {
            v[16] = true;
            v[23] = true;
            return v;
        })));
    }

    @Test
    void phrasesPrecises() {
        assertEquals("Atterris d'abord : impossible de partir en plein vol en élytres.", plain(set(11, true)));
        assertEquals("Tu viens de prendre des dégâts : attends encore 7 s avant de partir.", plain(set(18, 3_500L)));
        assertEquals("Tu viens de prendre des dégâts : attends encore 1 s avant de partir.", plain(set(18, 9_999L)));
        assertEquals("Attends que ta perle de l'Ender soit retombée.", plain(set(16, true)));
        assertEquals("Attends que ton trident soit revenu.", plain(set(23, true)));
        assertEquals("Attends que ton trident soit retombé et ramasse-le avant de partir.", plain(set(24, true)));
        assertEquals("Pose-toi d'abord sur la terre ferme (pas en l'air ni dans l'eau).", plain(set(9, false)));
        assertEquals("Tu es déjà aux mini-jeux. Pour rentrer : /survie.", plain(set(3, true)));
        assertEquals("Les mini-jeux sont fermés pour le moment.", plain(set(0, false)));
        assertEquals("Fermé pour travaux", plain(with(v -> {
            v[0] = false;
            v[1] = "<red>Fermé pour travaux";
            return v;
        })));
        // sans exigence de combat (combat-secondes: 0)
        assertNull(ConditionsDepart.refus(with(v -> {
            v[18] = 0L;
            v[19] = 0L;
            return v;
        })));
    }
}
