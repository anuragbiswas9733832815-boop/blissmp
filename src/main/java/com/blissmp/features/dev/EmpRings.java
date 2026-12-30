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

/** Sparse nonpersistent terrain rings; never loads chunks or edits blocks. */
final class EmpRings {
    private final Plugin plugin;
    private final Map<UUID, Ring> rings = new HashMap<>();
    private final EmpRingWaitlist waiting = new EmpRingWaitlist();
    private final BukkitTask retryTask;

    EmpRings(Plugin plugin) {
        this.plugin = plugin;
        retryTask = Bukkit.getScheduler().runTaskTimer(plugin, this::retryWaiting, 20L, 20L);
    }

    boolean start(ItemDisplay orb, double size) {
        if (rings.containsKey(orb.getUniqueId())) return true;
        if (!EmpDisplayRules.validSize(size)) return false;
        if (rings.size() >= EmpRingRules.MAX_RINGS) {
            waiting.offer(orb.getUniqueId(), size);
            return false;
        }
        waiting.remove(orb.getUniqueId());
        Ring ring = new Ring(orb, size);
        rings.put(orb.getUniqueId(), ring);
        ring.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(ring), 1L, 1L);
        return true;
    }

    private void retryWaiting() {
        for (int i = 0; i < EmpRingWaitlist.CHECKS_PER_TICK && rings.size() < EmpRingRules.MAX_RINGS; i++) {
            EmpRingWaitlist.Candidate candidate = waiting.poll();
            if (candidate == null) return;
            org.bukkit.entity.Entity entity = Bukkit.getEntity(candidate.id());
            if (entity instanceof ItemDisplay orb && orb.isValid()
                    && orb.getScoreboardTags().contains("bliss_emp")) start(orb, candidate.size());
        }
    }

    private void tick(Ring ring) {
        if (!ring.orb.isValid() || !ring.orb.getWorld().isChunkLoaded(ring.center.getBlockX() >> 4, ring.center.getBlockZ() >> 4)) {
            remove(ring.orb.getUniqueId());
            return;
        }
        int budget = EmpRingRules.COLUMNS_PER_TICK;
        for (EmpRingRules.Offset offset : ring.updates.takeReady(Bukkit.getCurrentTick(), budget)) {
            replaceColumn(ring, offset);
            budget--;
        }
        int end = Math.min(ring.columns.size(), ring.cursor + budget);
        while (ring.cursor < end) replaceColumn(ring, ring.columns.get(ring.cursor++));
    }

    private void replaceColumn(Ring ring, EmpRingRules.Offset offset) {
        List<ItemDisplay> previous = ring.tiles.remove(offset);
        if (previous != null) for (ItemDisplay tile : previous) if (tile.isValid()) tile.remove();
        spawnColumn(ring, offset);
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
        List<ItemDisplay> tiles = new ArrayList<>();
        // The top is always shown. A few exposed solid blocks beneath it get
        // shells as well, bounded below the source's six per column.
        do {
            ItemDisplay tile = world.spawn(new Location(world, x + .5, y + .5, z + .5), ItemDisplay.class, entity -> {
                entity.addScoreboardTag("bliss_emp_ring");
                entity.setItemStack(model);
                entity.setBrightness(new Display.Brightness(15, 15));
                entity.setViewRange(4f);
                entity.setPersistent(false);
            });
            tiles.add(tile);
            y--;
        } while (y >= bottom && EmpRingRules.continueCliff(
                world.getBlockAt(x, y, z).getType().isSolid(), exposed(world, x, y, z), tiles.size()));
        ring.tiles.put(offset, tiles);
    }

    private static boolean exposed(World world, int x, int y, int z) {
        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] direction : directions) {
            int nx = x + direction[0], nz = z + direction[1];
            // Unknown unloaded neighbors are treated as solid, never loaded.
            if (world.isChunkLoaded(nx >> 4, nz >> 4)
                    && !world.getBlockAt(nx, y, nz).getType().isSolid()) return true;
        }
        return false;
    }

    void remove(UUID orb) {
        waiting.remove(orb);
        Ring ring = rings.remove(orb);
        if (ring == null) return;
        if (ring.task != null) ring.task.cancel();
        for (List<ItemDisplay> column : ring.tiles.values())
            for (ItemDisplay tile : column) if (tile.isValid()) tile.remove();
    }

    void blockChanged(Location location) {
        int now = Bukkit.getCurrentTick();
        for (Ring ring : rings.values()) {
            if (!ring.center.getWorld().equals(location.getWorld())) continue;
            EmpRingRules.Offset offset = new EmpRingRules.Offset(
                    location.getBlockX() - ring.center.getBlockX(), location.getBlockZ() - ring.center.getBlockZ());
            ring.updates.mark(offset, now);
            ring.updates.mark(new EmpRingRules.Offset(offset.x() + 1, offset.z()), now);
            ring.updates.mark(new EmpRingRules.Offset(offset.x() - 1, offset.z()), now);
            ring.updates.mark(new EmpRingRules.Offset(offset.x(), offset.z() + 1), now);
            ring.updates.mark(new EmpRingRules.Offset(offset.x(), offset.z() - 1), now);
        }
    }

    void chunkUnloading(org.bukkit.Chunk chunk) {
        for (Ring ring : List.copyOf(rings.values())) {
            if (inChunk(ring.center, chunk)) {
                remove(ring.orb.getUniqueId());
                continue;
            }
            // Remove only tiles in the unloading chunk; keep other chunks intact.
            var iterator = ring.tiles.entrySet().iterator();
            while (iterator.hasNext()) {
                var column = iterator.next();
                if (column.getValue().isEmpty() || !inChunk(column.getValue().get(0).getLocation(), chunk)) continue;
                for (ItemDisplay tile : column.getValue()) if (tile.isValid()) tile.remove();
                iterator.remove();
            }
        }
    }

    void chunkLoaded(org.bukkit.Chunk chunk) {
        int tick = Bukkit.getCurrentTick();
        for (Ring ring : rings.values()) {
            if (!ring.center.getWorld().equals(chunk.getWorld())) continue;
            for (EmpRingRules.Offset offset : ring.columns) {
                if (EmpRingRules.touchesChunk(ring.center.getBlockX(), ring.center.getBlockZ(), offset,
                        chunk.getX(), chunk.getZ())) ring.updates.mark(offset, tick);
            }
        }
    }

    private static boolean inChunk(Location location, org.bukkit.Chunk chunk) {
        return location.getWorld().equals(chunk.getWorld()) && (location.getBlockX() >> 4) == chunk.getX()
                && (location.getBlockZ() >> 4) == chunk.getZ();
    }

    void clear() {
        retryTask.cancel();
        waiting.clear();
        for (UUID id : Set.copyOf(rings.keySet())) remove(id);
    }

    private static final class Ring {
        final ItemDisplay orb;
        final Location center;
        final double size;
        final List<EmpRingRules.Offset> columns;
        final Map<EmpRingRules.Offset, List<ItemDisplay>> tiles = new HashMap<>();
        final EmpRingUpdates updates;
        int cursor;
        BukkitTask task;
        Ring(ItemDisplay orb, double size) {
            this.orb = orb;
            this.center = orb.getLocation();
            this.size = size;
            this.columns = EmpRingRules.columns(size);
            this.updates = new EmpRingUpdates(columns);
        }
    }
}
