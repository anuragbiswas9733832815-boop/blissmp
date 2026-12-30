package com.blissmp.features;

import org.bukkit.Material;

/** The updated Auratus HUD accepts the two model-based Auratus item forms. */
final class AuratusHudRules {
    static boolean matchesModel(Material material, Integer model) {
        if (model == null) return false;
        return (material == Material.COMMAND_BLOCK && model == 1)
                || (material == Material.REPEATING_COMMAND_BLOCK && model == 101);
    }
}
