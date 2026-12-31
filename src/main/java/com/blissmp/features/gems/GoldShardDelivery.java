package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;

/** Best-effort shard drops: never retry an uncertain spawn automatically. */
final class GoldShardDelivery {
    private GoldShardDelivery() { }

    static boolean confirmed(boolean exists, boolean valid, boolean dead, boolean exactStack) {
        return exists && valid && !dead && exactStack;
    }

    static GoldRitualDeliveryReport drop(BlissMP plugin, Location at, String gem, int stages, boolean ritual) {
        GoldRitualDeliveryReport report = new GoldRitualDeliveryReport();
        for (int stage = 1; stage <= stages; stage++) {
            boolean delivered = false;
            try {
                ItemStack expected = ritual ? GoldRitualItems.shard(gem, stage) : GoldShardItems.create(gem, stage);
                // Use a snapshot: event listeners can mutate the passed stack or spawned entity.
                ItemStack snapshot = expected.clone();
                Item dropped = at.getWorld().dropItemNaturally(at, expected);
                boolean exists = dropped != null;
                boolean valid = exists && dropped.isValid();
                delivered = confirmed(exists, valid, exists && dropped.isDead(),
                        valid && snapshot.equals(dropped.getItemStack()));
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Gold " + gem + " shard " + stage + " drop could not be confirmed: " + ex.getMessage());
            }
            report.record(stage, delivered);
        }
        if (!report.complete()) plugin.getLogger().warning("Gold " + gem + " shard stages "
                + report.unconfirmed() + " were not confirmed. Check drops before replacing them.");
        return report;
    }
}
