package fr.leqg.core.espace;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Quand les progrès, statistiques et recettes de survie sont figés (réparation du 29/11/2026 : à la reconnexion
 * d'un joueur parti des mini-jeux, Minecraft lisait l'inventaire du salon ou du Spleef avant que son coffre soit
 * rendu, et débloquait en survie la recette de la carte grâce à la boussole, celles de la neige grâce aux boules).
 */
class GardeEspacesTest {

    @Test
    void figesTantQueLeJoueurPorteLEtatDesMiniJeux() {
        for (int i = 0; i < 16; i++) {
            boolean mj = (i & 1) != 0;
            boolean passage = (i & 2) != 0;
            boolean marqueur = (i & 4) != 0;
            boolean quarantaine = (i & 8) != 0;
            assertEquals(i != 0, GardeEspaces.progresFiges(mj, passage, marqueur, quarantaine),
                    "aux mini-jeux " + mj + ", en passage " + passage + ", marqueur " + marqueur + ", quarantaine " + quarantaine);
        }
    }

    @Test
    void casDeLaReconnexion() {
        // en survie (le point d'apparition est déjà celui du coffre), pas encore en passage, mais le marqueur est là
        assertTrue(GardeEspaces.progresFiges(false, false, true, false));
        // en quarantaine : spectateur en survie avec l'inventaire des mini-jeux
        assertTrue(GardeEspaces.progresFiges(false, false, true, true));
        assertTrue(GardeEspaces.progresFiges(false, false, false, true));
        // un joueur de survie ordinaire : tout compte
        assertFalse(GardeEspaces.progresFiges(false, false, false, false));
    }
}
