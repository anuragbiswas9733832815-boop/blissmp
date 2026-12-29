package com.blissmp.features.gems.flux;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WattDepositSettlementTest {
    @Test void settlementCanOnlyBeginOnce() {
        WattDepositSettlement settlement = new WattDepositSettlement();
        assertTrue(settlement.begin());
        assertFalse(settlement.begin());
        assertFalse(settlement.begin());
        assertTrue(new WattDepositSettlement().begin());
    }

    @Test void fuelValuesAndCustomItems() {
        assertEquals(17352, WattDepositSettlement.wattsPerItem(Material.DIAMOND_BLOCK, false));
        assertEquals(1928, WattDepositSettlement.wattsPerItem(Material.DIAMOND, false));
        assertEquals(46819, WattDepositSettlement.wattsPerItem(Material.NETHERITE_INGOT, false));
        assertEquals(421378, WattDepositSettlement.wattsPerItem(Material.NETHERITE_BLOCK, false));
        assertEquals(112047, WattDepositSettlement.wattsPerItem(Material.WITHER_SKELETON_SKULL, false));
        assertEquals(336141, WattDepositSettlement.wattsPerItem(Material.NETHER_STAR, false));
        assertEquals(0, WattDepositSettlement.wattsPerItem(Material.DIAMOND, true));
        assertEquals(0, WattDepositSettlement.wattsPerItem(Material.STONE, false));
        assertEquals(0, WattDepositSettlement.wattsPerItem(null, false));
    }
}
