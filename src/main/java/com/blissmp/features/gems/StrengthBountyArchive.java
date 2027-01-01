package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Best-effort shutdown snapshots. Restoring is always operator-reviewed and claimed. */
final class StrengthBountyArchive {
    private StrengthBountyArchive() { }
    static String key(UUID id) { return "BountyRecoveryArchive::" + id; }
    static String claimKey(UUID id) { return "BountyRecoveryArchiveClaim::" + id; }

    static void save(UUID id, Inventory inventory) {
        if (Vars.isSet(key(id)) || Vars.isSet(claimKey(id))) {
            BlissMP.getInstance().getLogger().severe("Existing Bounty archive/claim for " + id + "; new deposit was not archived.");
            return;
        }
        if (inventory == null || inventory.getSize() != StrengthBountyArchiveCodec.SLOTS)
            throw new IllegalStateException("unexpected inventory size");
        List<byte[]> slots = new ArrayList<>();
        boolean any = false;
        for (int i = 0; i < StrengthBountyArchiveCodec.SLOTS; i++) {
            ItemStack item = inventory.getItem(i);
            if (item == null || item.getType() == Material.AIR) slots.add(null);
            else { slots.add(item.clone().serializeAsBytes()); any = true; }
        }
        if (!any) return;
        List<String> encoded = StrengthBountyArchiveCodec.encode(slots);
        Vars.set(key(id), encoded);
        if (!encoded.equals(Vars.get(key(id)))) throw new IllegalStateException("archive cache verification failed");
        BlissMP.getInstance().getLogger().warning("Bounty deposit snapshot queued for " + id
                + "; operator review required; persistence is not guaranteed.");
    }

    static ItemStack[] read(UUID id) {
        List<byte[]> bytes = StrengthBountyArchiveCodec.decode(Vars.get(key(id)));
        ItemStack[] slots = new ItemStack[StrengthBountyArchiveCodec.SLOTS];
        boolean any = false;
        for (int i = 0; i < slots.length; i++) {
            if (bytes.get(i) == null) continue;
            ItemStack item = ItemStack.deserializeBytes(bytes.get(i));
            if (item == null || item.getType().isAir() || item.getAmount() <= 0)
                throw new IllegalStateException("invalid archived item");
            slots[i] = item;
            any = true;
        }
        if (!any) throw new IllegalStateException("empty archived deposit");
        return slots;
    }
}
