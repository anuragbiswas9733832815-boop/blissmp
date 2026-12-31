package com.blissmp.features.gems;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualVerificationTest {
    @Test void inventoryReceiptRequiresEverySlotToMatch() {
        ItemStack core = new ItemStack(Material.GOLD_INGOT);
        ItemStack reward = new ItemStack(Material.DIAMOND);
        ItemStack air = new ItemStack(Material.AIR);
        assertTrue(GoldRitualInventory.matches(new ItemStack[]{core, null, reward}, new ItemStack[]{core, air, reward}));
        assertTrue(GoldRitualInventory.matches(new ItemStack[]{air}, new ItemStack[]{null}));
        assertFalse(GoldRitualInventory.matches(new ItemStack[]{core, null, reward}, new ItemStack[]{core, core, reward}));
        assertFalse(GoldRitualInventory.matches(new ItemStack[]{core}, new ItemStack[]{}));
        assertFalse(GoldRitualInventory.matches(null, null));
    }
    @Test void groundRemovalMustBecomeInvalidOrDead() {
        assertTrue(GoldRitualDroppedInputs.removed(false, false));
        assertTrue(GoldRitualDroppedInputs.removed(true, true));
        assertFalse(GoldRitualDroppedInputs.removed(true, false));
    }
}
