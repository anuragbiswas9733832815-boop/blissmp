package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/** The persistent, dimension-scoped Awakening sky display from blissdev.sk. */
final class AwakeningSky implements Listener {
    private static final String TAG = "bliss_aw_sky";
    private final BlissMP plugin;

    AwakeningSky(BlissMP plugin) { this.plugin = plugin; }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTask(plugin, () -> {
            World world = builtWorld();
            if (world != null && !Vars.getBool("aw::skyOff", false)) ensure(world);
        });
    }

    void disable() { HandlerList.unregisterAll(this); }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        World loaded = event.getWorld();
        Bukkit.getScheduler().runTask(plugin, () -> {
            World expected = builtWorld();
            if (expected != null && expected.equals(loaded) && !Vars.getBool("aw::skyOff", false)) ensure(loaded);
        });
    }

    private static World builtWorld() {
        if (!Vars.getBool("aw::built", false)) return null;
        return Bukkit.getWorld(Vars.getString("aw::builtWorld", AwakeningDimension.NAME));
    }

    /** Existing displays are preserved across plugin/server restarts; no duplicate is spawned. */
    static void ensure(World world) {
        Chunk chunk = world.getChunkAt(0, 0);
        boolean found = false;
        for (Entity entity : chunk.getEntities()) {
            if (!(entity instanceof ItemDisplay) || !entity.getScoreboardTags().contains(TAG)) continue;
            if (!found) found = true; else entity.remove();
        }
        if (!found) spawn(world);
    }

    static void rebuild(World world) {
        clear(world);
        if (!Vars.getBool("aw::skyOff", false)) spawn(world);
    }

    static int clear(World world) {
        int removed = 0;
        for (Entity entity : world.getChunkAt(0, 0).getEntities()) {
            if (entity instanceof ItemDisplay && entity.getScoreboardTags().contains(TAG)) {
                entity.remove(); removed++;
            }
        }
        return removed;
    }

    private static void spawn(World world) {
        double radius = AwakeningShrineRules.skyRadius(Vars.getDouble("bcfg::awakening::skyRadius", 200));
        int color = AwakeningShrineRules.skyColor(Vars.getInt("bcfg::awakening::skyVariant", 0));
        Location arrival = Vars.getLocation("aw::arrival");
        double y = arrival != null && world.equals(arrival.getWorld()) ? arrival.getY() : 63;
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("skyboxes", "sky_10"));
        var modelData = meta.getCustomModelDataComponent();
        modelData.setColors(List.of(Color.fromRGB(color)));
        meta.setCustomModelDataComponent(modelData);
        item.setItemMeta(meta);
        float scale = (float) (-2 * radius);
        world.spawn(new Location(world, .5, y, .5), ItemDisplay.class, display -> {
            display.addScoreboardTag(TAG);
            display.setItemStack(item);
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(scale, scale, scale), new Quaternionf()));
            display.setBrightness(new Display.Brightness(15, 15));
            display.setViewRange(16f);
            display.setDisplayWidth(0f);
            display.setDisplayHeight(0f);
            display.setPersistent(true);
        });
    }
}
