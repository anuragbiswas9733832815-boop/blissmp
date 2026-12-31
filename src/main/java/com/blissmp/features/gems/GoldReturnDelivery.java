package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Main-thread, one-slot return. Claims quarantine ambiguous writes for operator review. */
final class GoldReturnDelivery {
    enum Result { DELIVERED, WAIT, REVIEW, INVALID }
    private GoldReturnDelivery() { }
    static String claimKey(String itemKey) { return "GoldReturnClaim::" + itemKey; }
    static boolean validRecord(boolean present, boolean air, int amount) {
        return present && !air && amount == 1;
    }
    static Result preflight(boolean claimed, boolean valid, boolean onlineAndAlive) {
        if (claimed) return Result.REVIEW;
        if (!valid) return Result.INVALID;
        if (!onlineAndAlive) return Result.WAIT;
        return null; // eligible to attempt, not yet a delivery receipt
    }
    static Result place(Player player, ItemStack item, String itemKey) {
        boolean previouslyClaimed = Vars.getBool(claimKey(itemKey), false);
        Result result;
        try { result = attempt(player, item, itemKey); }
        catch (RuntimeException ex) { result = Result.REVIEW; }
        if (result == Result.REVIEW && !previouslyClaimed && Vars.getBool(claimKey(itemKey), false))
            BlissMP.getInstance().getLogger().warning("Gold return delivery uncertain; inspect before clearing: " + itemKey);
        return result;
    }
    private static Result attempt(Player player, ItemStack item, String itemKey) {
        Result preflight = preflight(Vars.getBool(claimKey(itemKey), false),
                validRecord(item != null, item == null || item.getType().isAir(), item == null ? 0 : item.getAmount()),
                player != null && player.isOnline() && !player.isDead());
        if (preflight != null) return preflight;
        ItemStack[] storage = player.getInventory().getStorageContents();
        int slot = -1;
        for (int i = 0; i < storage.length; i++) {
            if (storage[i] == null || storage[i].getType().isAir()) { slot = i; break; }
        }
        if (slot < 0) return Result.WAIT;
        ItemStack snapshot = item.clone();
        // Write-behind persistence is not a durable transaction; read back the in-memory claim first.
        Vars.set(claimKey(itemKey), true);
        if (!Vars.getBool(claimKey(itemKey), false)) return Result.REVIEW;
        try {
            player.getInventory().setItem(slot, snapshot.clone());
            ItemStack actual = player.getInventory().getItem(slot);
            return snapshot.equals(actual) ? Result.DELIVERED : Result.REVIEW;
        } catch (RuntimeException ex) {
            return Result.REVIEW;
        }
    }
    static boolean finish(String itemKey) {
        try {
            Vars.delete(itemKey);
            if (Vars.isSet(itemKey)) return false;
            Vars.delete(claimKey(itemKey));
            return true;
        } catch (RuntimeException ex) {
            return false; // claim remains when deletion is uncertain
        }
    }
}
