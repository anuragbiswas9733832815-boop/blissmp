package com.blissmp.features.server;

import java.util.List;
import org.bukkit.Material;

/** Inventory space after removing the winner's existing dragon eggs. */
final class EggRollDeliveryRules {
    static boolean fitsInStorage(List<Material> slots) {
        for (Material material : slots) {
            if (material == null || material.isAir() || material == Material.DRAGON_EGG) return true;
        }
        return false;
    }
}
