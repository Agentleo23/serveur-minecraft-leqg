package fr.leqg.loupgarou;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sceptique 2.4.0 (mineur) : avec un objet du jeu en main, seuls les progrès de la longue-vue et du bouclier attendent. */
class GardeLGTest {

    @Test
    void progresRetenusSeulementPourLaLongueVueEtLeBouclier() {
        assertTrue(GardeLG.progresDObjet("adventure/spyglass_at_parrot"));
        assertTrue(GardeLG.progresDObjet("adventure/spyglass_at_dragon"));
        assertTrue(GardeLG.progresDObjet("story/deflect_arrow"));
        assertFalse(GardeLG.progresDObjet("story/mine_stone"));
        assertFalse(GardeLG.progresDObjet("adventure/kill_a_mob"));
        assertFalse(GardeLG.progresDObjet("husbandry/plant_seed"));
    }
}
