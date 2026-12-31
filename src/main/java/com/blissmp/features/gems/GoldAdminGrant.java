package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Text;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.Objects;

/** Verifiable one-slot grants for the Gold builder and stage viewer. */
final class GoldAdminGrant {
    enum Result { DELIVERED, FULL, FAILED, UNCERTAIN }
    interface Slots<T> {
        int size();
        T get(int slot);
        boolean empty(T item);
        T copy(T item);
        void put(int slot, T item);
    }
    private GoldAdminGrant() { }

    static <T> Result place(T item, Slots<T> slots) {
        boolean writing = false;
        try {
            int chosen = -1;
            for (int i = 0; i < slots.size(); i++) {
                if (slots.empty(slots.get(i))) { chosen = i; break; }
            }
            if (chosen < 0) return Result.FULL;
            T snapshot = slots.copy(item);
            if (!slots.empty(slots.get(chosen))) return Result.FAILED;
            writing = true;
            slots.put(chosen, slots.copy(snapshot));
            return Objects.equals(snapshot, slots.get(chosen)) ? Result.DELIVERED : Result.UNCERTAIN;
        } catch (RuntimeException ex) {
            return writing ? Result.UNCERTAIN : Result.FAILED;
        }
    }

    static boolean give(Player player, ItemStack item) {
        return giveResult(player, item) == Result.DELIVERED;
    }

    static String failureForSender(Result result) {
        return switch (result) {
            case FULL -> "&cThe target has no free storage slot; nothing was dropped.";
            case FAILED -> "&cThe grant could not be prepared; no inventory write was attempted.";
            case UNCERTAIN -> "&cThe grant could not be confirmed. Inspect the target's inventory before retrying.";
            case DELIVERED -> "";
        };
    }

    static Result giveResult(Player player, ItemStack item) {
        if (player == null || !player.isOnline()) return Result.FAILED;
        if (player.isDead() || item == null || item.getType().isAir() || item.getAmount() != 1) {
            Text.send(player, "&cThe Gold Gem grant cannot be started right now.");
            return Result.FAILED;
        }
        PlayerInventory inventory = player.getInventory();
        Result result = place(item, new Slots<ItemStack>() {
            @Override public int size() { return inventory.getStorageContents().length; }
            @Override public ItemStack get(int slot) { return inventory.getItem(slot); }
            @Override public boolean empty(ItemStack value) { return value == null || value.getType().isAir(); }
            @Override public ItemStack copy(ItemStack value) { return value.clone(); }
            @Override public void put(int slot, ItemStack value) { inventory.setItem(slot, value); }
        });
        switch (result) {
            case DELIVERED -> { }
            case FULL -> Text.send(player, "&cFree an inventory storage slot before receiving a Gold Gem; nothing was dropped.");
            case FAILED -> Text.send(player, "&cCould not prepare the Gold Gem grant; no inventory write was attempted.");
            case UNCERTAIN -> {
                BlissMP.getInstance().getLogger().warning("Unconfirmed admin Gold Gem grant for " + player.getUniqueId() + "; inspect inventory before retrying.");
                Text.send(player, "&cGold Gem grant could not be confirmed. Check your inventory before trying again.");
            }
        }
        return result;
    }
}
