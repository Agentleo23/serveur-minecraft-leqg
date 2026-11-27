package fr.leqg.progression;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DepositRulesTest {

    @Test
    void ordinaryItemsAreTaken() {
        assertFalse(DepositRules.keeps(Material.OAK_LOG, false, false, true));
        assertFalse(DepositRules.keeps(Material.BREAD, false, false, true));
        assertFalse(DepositRules.keeps(Material.IRON_PICKAXE, false, false, false));
    }

    @Test
    void enchantedOrRenamedItemsAreNeverTaken() {
        assertTrue(DepositRules.keeps(Material.IRON_PICKAXE, true, false, false));
        assertTrue(DepositRules.keeps(Material.SHIELD, false, true, false));
        assertTrue(DepositRules.keeps(Material.OAK_LOG, false, true, true));
    }

    @Test
    void preciousFoodIsKeptByGenericLinesOnly() {
        // « Nourriture (au choix) » ne doit pas avaler les pommes ni les carottes dorées…
        assertTrue(DepositRules.keeps(Material.GOLDEN_APPLE, false, false, true));
        assertTrue(DepositRules.keeps(Material.ENCHANTED_GOLDEN_APPLE, false, false, true));
        assertTrue(DepositRules.keeps(Material.GOLDEN_CARROT, false, false, true));
        // … mais une offrande qui réclame nommément une pomme dorée la reçoit.
        assertFalse(DepositRules.keeps(Material.GOLDEN_APPLE, false, false, false));
        assertFalse(DepositRules.keeps(Material.GOLDEN_CARROT, false, false, false));
    }
}
