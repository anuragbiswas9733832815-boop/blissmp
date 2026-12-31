package com.blissmp.features.gems;

import com.blissmp.utils.Bliss;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Capped, nonpersistent display-backed falling sparks for one readiness crown. */
final class GoldCrownSparkDisplays {
    private final Plugin plugin;
    private final Map<Long, ItemDisplay> displays = new HashMap<>();
    private final ItemStack[] models = new ItemStack[8];

    GoldCrownSparkDisplays(Plugin plugin) {
        this.plugin = plugin;
        for (int i = 0; i < models.length; i++) {
            ItemStack item = new ItemStack(Material.PAPER);
            ItemMeta meta = item.getItemMeta();
            Bliss.setCustomModelData(meta, i + 1);
            item.setItemMeta(meta);
            models[i] = item;
        }
    }

    void sync(World world, List<GoldCrownSparks.Spark> sparks) {
        Set<Long> keep = new HashSet<>();
        for (GoldCrownSparks.Spark spark : sparks) {
            Location at = new Location(world, spark.x(), spark.y(), spark.z());
            if (!world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) continue;
            keep.add(spark.id());
            ItemDisplay display = displays.get(spark.id());
            if (display == null || !display.isValid()) {
                display = world.spawn(at, ItemDisplay.class, entity -> {
                    entity.setPersistent(false);
                    entity.addScoreboardTag("bliss_gold_ritual_crown_spark");
                    entity.setInvulnerable(true);
                    entity.setBillboard(Display.Billboard.CENTER);
                    entity.setBrightness(new Display.Brightness(15, 15));
                    entity.setGlowing(true);
                    entity.setGlowColorOverride(Color.fromRGB(GoldRitualModels.GOLD_GLOW_RGB));
                    entity.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                            new Vector3f(.266f), new Quaternionf()));
                });
                displays.put(spark.id(), display);
            } else if (!display.teleport(at) || !display.getWorld().equals(world)
                    || display.getLocation().distanceSquared(at) > .25) {
                throw new IllegalStateException("Crown spark teleport cancelled or redirected");
            }
            display.setItemStack(models[GoldRitualModels.crownSpark(spark.age()) - 1]);
        }
        for (Long id : Set.copyOf(displays.keySet())) {
            if (!keep.contains(id)) remove(id);
        }
    }

    void clear() {
        for (Long id : Set.copyOf(displays.keySet())) remove(id);
    }

    private void remove(long id) {
        ItemDisplay display = displays.remove(id);
        if (display == null) return;
        try { display.remove(); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Gold crown spark cleanup failed: " + ex.getMessage()); }
    }
}
