package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;

import java.nio.file.Files;
import java.nio.file.Path;

/** Optional restart recovery: load only existing canonical world folders. */
final class SpecialWorldAutoLoad {
    private SpecialWorldAutoLoad() { }

    static boolean shouldLoad(boolean enabled, boolean loaded, boolean existingLevel) {
        return enabled && !loaded && existingLevel;
    }

    static void restore(BlissMP plugin) {
        restoreOne(plugin, "bliss_awakening", "bliss:awakening", "world-loading.awakening", true);
        restoreOne(plugin, "bliss_goldendream", "bliss:goldendream", "world-loading.golden-dream", false);
    }

    private static void restoreOne(BlissMP plugin, String name, String key, String config, boolean voidWorld) {
        if (!plugin.getConfig().getBoolean(config, false)) return;
        boolean loaded = Bukkit.getWorld(name) != null;
        for (World world : Bukkit.getWorlds()) if (world.getKey().toString().equals(key)) loaded = true;
        Path level = Bukkit.getWorldContainer().toPath().resolve(name).resolve("level.dat");
        if (!shouldLoad(true, loaded, Files.isRegularFile(level))) {
            if (!loaded) plugin.getLogger().info("World auto-load skipped: " + name + " has no existing level.dat. Use the explicit create command if desired.");
            return;
        }
        try {
            WorldCreator creator = new WorldCreator(name).environment(World.Environment.NORMAL);
            if (voidWorld) creator.type(WorldType.FLAT).generateStructures(false)
                    .generatorSettings("{\"layers\":[],\"biome\":\"minecraft:the_void\"}");
            World world = Bukkit.createWorld(creator);
            if (world == null) plugin.getLogger().warning("Could not auto-load existing world " + name + ".");
            else plugin.getLogger().info("Auto-loaded existing world " + world.getName() + ".");
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not auto-load existing world " + name + ": " + ex);
        }
    }
}
