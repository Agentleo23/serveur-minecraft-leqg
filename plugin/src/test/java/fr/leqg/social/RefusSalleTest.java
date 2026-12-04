package fr.leqg.social;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le refus d'un message privé dit de quel jeu il s'agit (avant : « Loup-Garou » même pour un mort du Meurtre au QG). */
class RefusSalleTest {

    @Test
    void leTexteDitLeBonJeu() {
        String mm = ChatModule.texteRefusSalle("mm:meurtre_3/morts");
        assertTrue(mm.contains("Meurtre au QG"), mm);
        assertFalse(mm.contains("Loup-Garou"), mm);
        assertTrue(mm.contains("<q>"));
        String lg = ChatModule.texteRefusSalle("lg:loupgarou_2/village");
        assertTrue(lg.contains("Loup-Garou"), lg);
        assertTrue(ChatModule.texteRefusSalle(null).contains("Loup-Garou"));
    }
}
