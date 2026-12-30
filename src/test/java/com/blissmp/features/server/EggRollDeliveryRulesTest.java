package com.blissmp.features.server;

import java.util.Arrays;
import java.util.List;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EggRollDeliveryRulesTest {
    @Test void emptyOrExistingEggStorageSlotMakesRoom() {
        assertTrue(EggRollDeliveryRules.fitsInStorage(List.of(Material.STONE, Material.AIR)));
        assertTrue(EggRollDeliveryRules.fitsInStorage(List.of(Material.STONE, Material.DRAGON_EGG)));
        assertTrue(EggRollDeliveryRules.fitsInStorage(Arrays.asList(Material.STONE, null)));
    }
    @Test void fullStorageCannotAcceptEggJustBecauseOtherSlotsMayBeFree() {
        assertFalse(EggRollDeliveryRules.fitsInStorage(List.of(Material.STONE, Material.DIRT)));
        assertFalse(EggRollDeliveryRules.fitsInStorage(List.of()));
    }
}
