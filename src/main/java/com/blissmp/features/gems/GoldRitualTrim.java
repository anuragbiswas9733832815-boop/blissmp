package com.blissmp.features.gems;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;

/** Recolors existing armor trims to gold, using Silence for untrimmed armor. */
final class GoldRitualTrim {
    private GoldRitualTrim() { }
    static void apply(Player player) {
        ItemStack[] armor = player.getInventory().getArmorContents();
        for (int i = 0; i < armor.length; i++) {
            ItemStack item = armor[i];
            if (item == null || !(item.getItemMeta() instanceof ArmorMeta meta)) continue;
            TrimPattern pattern = meta.hasTrim() && meta.getTrim() != null ? meta.getTrim().getPattern() : TrimPattern.SILENCE;
            meta.setTrim(new ArmorTrim(TrimMaterial.GOLD, pattern));
            ItemStack copy = item.clone();
            copy.setItemMeta(meta);
            armor[i] = copy;
        }
        player.getInventory().setArmorContents(armor);
    }
}
