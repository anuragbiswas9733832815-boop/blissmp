package com.blissmp.features.gems;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Optional resource-pack dome; two opposite faces follow the source model setup. */
final class GoldRitualDome {
    private GoldRitualDome() { }
    static List<ItemDisplay> spawn(Location center) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("astral", "fx/dome_gold"));
        item.setItemMeta(meta);
        List<ItemDisplay> displays = new ArrayList<>();
        try {
            for (int face = 0; face < 2; face++) {
                final float xScale = face == 0 ? 140f : -140f;
                displays.add(center.getWorld().spawn(center, ItemDisplay.class, display -> {
                    display.addScoreboardTag("bliss_gold_ritual_dome");
                    display.setPersistent(false);
                    display.setInvulnerable(true);
                    display.setItemStack(item);
                    display.setBillboard(Display.Billboard.FIXED);
                    display.setViewRange(256f);
                    display.setDisplayWidth(160f);
                    display.setDisplayHeight(160f);
                    display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                            new Vector3f(xScale, 140f, 140f), new Quaternionf()));
                }));
            }
            return displays;
        } catch (RuntimeException ex) {
            displays.forEach(ItemDisplay::remove);
            throw ex;
        }
    }
}
