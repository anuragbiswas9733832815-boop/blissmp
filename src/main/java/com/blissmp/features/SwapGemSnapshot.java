package com.blissmp.features;

import com.blissmp.utils.Bliss;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** The exact single gem shown in a swap offer, selected offhand first. */
record SwapGemSnapshot(int slot, ItemStack item) {
    static SwapGemSnapshot capture(Player player) {
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (Bliss.isGem(offhand)) return new SwapGemSnapshot(40, offhand.clone());
        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (Bliss.isGem(item)) return new SwapGemSnapshot(slot, item.clone());
        }
        return null;
    }

    boolean isUnchanged(Player player) {
        ItemStack current = player.getInventory().getItem(slot);
        return item.getAmount() == 1 && item.equals(current);
    }
}
