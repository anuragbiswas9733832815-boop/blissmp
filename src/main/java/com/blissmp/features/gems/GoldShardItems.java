package com.blissmp.features.gems;

import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Item used both by the shard guide and harvest animation/drops. */
final class GoldShardItems {
    private GoldShardItems() { }

    static ItemStack create(String gem, int stage) {
        int model = GoldShardModels.model(gem, stage);
        if (model < 0) throw new IllegalArgumentException("invalid Gold shard");
        ItemStack item = new ItemStack(Material.FLINT);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.mm(GoldGemFeature.goldGemDisplayName(gem) + "&7 Shard"));
        Bliss.setCustomModelData(meta, model);
        item.setItemMeta(meta);
        return item;
    }
}
