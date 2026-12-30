package com.blissmp.features;

import com.blissmp.utils.Bliss;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** The exact single gem shown in a swap offer, selected offhand first. */
public record SwapGemSnapshot(int slot, ItemStack item) {
    public static SwapGemSnapshot capture(Player player) {
        int slot = GemSlotRules.firstGem(index -> Bliss.isGem(player.getInventory().getItem(index)));
        return slot < 0 ? null : new SwapGemSnapshot(slot, player.getInventory().getItem(slot).clone());
    }

    public boolean isUnchanged(Player player) {
        ItemStack current = player.getInventory().getItem(slot);
        return item.getAmount() == 1 && item.equals(current);
    }
}
