package com.blissmp.features.dev;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Sparse nonpersistent top-surface rings; never loads chunks or edits blocks. */
final class EmpRings {
    private final Plugin plugin;
    private final Map<UUID, Ring> rings = new HashMap<>();

    EmpRings(Plugin plugin) { this.plugin = plugin; }

    boolean start(ItemDisplay orb, double size) {
        if (rings.size() >= EmpRingRules.MAX_RINGS) return false;
        Ring ring = new Ring(orb, size);
        rings.put(orb.getUniqueId(), ring);
        ring.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(ring), 1L, 1L);
        return true;
    }

    private void tick(Ring ring) {
        if (!ring.orb.isValid() || !ring.orb.getWorld().isChunkLoaded(ring.center.getBlockX() >> 4, ring.center.getBlockZ() >> 4)) {
            remove(ring.orb.getUniqueId());
            return;
        }
        int end = Math.min(ring.columns.size(), ring.cursor + EmpRingRules.COLUMNS_PER_TICK);
        while (ring.cursor < end) {
            EmpRingRules.Offset offset = ring.columns.get(ring.cursor++);
            spawnColumn(ring, offset);
        }
        // Keep a lightweight liveness check so external orb removal also cleans up.
        if (ring.cursor == ring.columns.size()) {
            ring.task.cancel();
            ring.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!ring.orb.isValid()) remove(ring.orb.getUniqueId());
            }, 20L, 20L);
        }
    }

    private void spawnColumn(Ring ring, EmpRingRules.Offset offset) {
        World world = ring.center.getWorld();
        int x = ring.center.getBlockX() + offset.x(), z = ring.center.getBlockZ() + offset.z();
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
        int top = Math.min(world.getMaxHeight() - 1, ring.center.getBlockY() + 16);
        int bottom = Math.max(world.getMinHeight(), ring.center.getBlockY() - 16);
        int y = top;
        while (y >= bottom && !world.getBlockAt(x, y, z).getType().isSolid()) y--;
        if (y < bottom) return;
        ItemStack model = new ItemStack(Material.PAPER);
        ItemMeta meta = model.getItemMeta();
        meta.setItemModel(new NamespacedKey("mom", "ring"));
        var data = meta.getCustomModelDataComponent();
        data.setColors(List.of(Color.fromRGB(EmpRingRules.color(offset.x(), offset.z(), ring.size))));
        meta.setCustomModelDataComponent(data);
        model.setItemMeta(meta);
        ItemDisplay tile = world.spawn(new Location(world, x + .5, y + .5, z + .5), ItemDisplay.class, entity -> {
            entity.addScoreboardTag("bliss_emp_ring");
            entity.setItemStack(model);
            entity.setBrightness(new Display.Brightness(15, 15));
            entity.setViewRange(4f);
            entity.setPersistent(false);
        });
        ring.tiles.add(tile);
    }

    void remove(UUID orb) {
        Ring ring = rings.remove(orb);
        if (ring == null) return;
        if (ring.task != null) ring.task.cancel();
        for (ItemDisplay tile : ring.tiles) if (tile.isValid()) tile.remove();
    }

    void chunkUnloading(org.bukkit.Chunk chunk) {
        for (Ring ring : List.copyOf(rings.values())) {
            if (inChunk(ring.center, chunk) || ring.tiles.stream().anyMatch(tile -> inChunk(tile.getLocation(), chunk))) {
                remove(ring.orb.getUniqueId());
            }
        }
    }

    private static boolean inChunk(Location location, org.bukkit.Chunk chunk) {
        return location.getWorld().equals(chunk.getWorld()) && (location.getBlockX() >> 4) == chunk.getX()
                && (location.getBlockZ() >> 4) == chunk.getZ();
    }

    void clear() {
        for (UUID id : Set.copyOf(rings.keySet())) remove(id);
    }

    private static final class Ring {
        final ItemDisplay orb;
        final Location center;
        final double size;
        final List<EmpRingRules.Offset> columns;
        final List<ItemDisplay> tiles = new ArrayList<>();
        int cursor;
        BukkitTask task;
        Ring(ItemDisplay orb, double size) {
            this.orb = orb;
            this.center = orb.getLocation();
            this.size = size;
            this.columns = EmpRingRules.columns(size);
        }
    }
}
