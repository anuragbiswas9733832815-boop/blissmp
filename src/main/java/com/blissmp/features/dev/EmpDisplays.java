package com.blissmp.features.dev;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Native, scoped EMP orb placement and bounded terrain-ring visuals. */
final class EmpDisplays {
    private static final String TAG = "bliss_emp";
    private final Plugin plugin;
    private final NamespacedKey ringSizeKey;
    private final EmpRings rings;
    private BukkitTask startupScan;
    private final Map<UUID, BukkitTask> tasks = new HashMap<>();
    private final Map<UUID, ItemDisplay> clearing = new HashMap<>();
    private final Map<UUID, ItemDisplay> popping = new HashMap<>();

    EmpDisplays(Plugin plugin) {
        this.plugin = plugin;
        this.ringSizeKey = new NamespacedKey(plugin, "emp_ring_size");
        this.rings = new EmpRings(plugin);
    }

    /** Scan only a bounded snapshot of already loaded chunks, spreading work over ticks. */
    void restoreLoadedOrbs() {
        if (startupScan != null) startupScan.cancel();
        List<org.bukkit.Chunk> chunks = new ArrayList<>();
        for (World world : Bukkit.getWorlds()) {
            for (org.bukkit.Chunk chunk : world.getLoadedChunks()) {
                if (chunks.size() == EmpDisplayRules.MAX_STARTUP_CHUNKS) break;
                chunks.add(chunk);
            }
            if (chunks.size() == EmpDisplayRules.MAX_STARTUP_CHUNKS) break;
        }
        if (chunks.isEmpty()) return;
        int[] cursor = {0};
        startupScan = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int end = EmpDisplayRules.startupBatchEnd(cursor[0], chunks.size());
            while (cursor[0] < end) {
                org.bukkit.Chunk chunk = chunks.get(cursor[0]++);
                // Do not load chunks or force their entity data into memory.
                if (chunk.isLoaded() && chunk.isEntitiesLoaded()) entitiesLoaded(Arrays.asList(chunk.getEntities()));
            }
            if (cursor[0] >= chunks.size()) {
                startupScan.cancel();
                startupScan = null;
            }
        }, 1L, 1L);
    }

    boolean place(Player player, double size) {
        Block target = player.getTargetBlockExact(30);
        Location base = target == null ? player.getLocation() : target.getLocation();
        World world = base.getWorld();
        int x = base.getBlockX(), z = base.getBlockZ();
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
        int y = base.getBlockY();
        int steps = 0;
        while (y >= world.getMinHeight() && !world.getBlockAt(x, y, z).getType().isSolid()
                && steps < EmpDisplayRules.GROUND_SCAN_DEPTH) {
            y--;
            steps++;
        }
        if (y < world.getMinHeight() || y + 1 >= world.getMaxHeight()
                || !world.getBlockAt(x, y, z).getType().isSolid()) return false;
        Location at = new Location(world, x + .5, y + 1, z + .5);
        ItemStack model = new ItemStack(Material.PAPER);
        ItemMeta meta = model.getItemMeta();
        meta.setItemModel(new NamespacedKey("mom", "orb"));
        model.setItemMeta(meta);
        ItemDisplay display = world.spawn(at, ItemDisplay.class, entity -> {
            entity.addScoreboardTag(TAG);
            entity.getPersistentDataContainer().set(ringSizeKey, PersistentDataType.DOUBLE, size);
            entity.setItemStack(model);
            entity.setBrightness(new Display.Brightness(15, 15));
            entity.setViewRange(8f);
            entity.setPersistent(true);
            entity.setTransformation(transform((float) size, true));
        });
        if (!rings.start(display, size)) {
            player.sendMessage("EMP ring limit reached; the orb was placed without a ring for now.");
        }
        UUID id = display.getUniqueId();
        popping.put(id, display);
        tasks.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
            tasks.remove(id);
            popping.remove(id);
            if (display.isValid()) animate(display, false);
        }, 2L));
        return true;
    }

    int clear(Player player) {
        Location at = player.getLocation();
        int count = 0;
        double r = EmpDisplayRules.CLEAR_RADIUS;
        for (Entity entity : player.getWorld().getNearbyEntities(at, r, r, r)) {
            if (!(entity instanceof ItemDisplay display) || !display.getScoreboardTags().contains(TAG)
                    || !EmpDisplayRules.inClearRadius(display.getLocation().distanceSquared(at))) continue;
            UUID id = display.getUniqueId();
            if (clearing.containsKey(id)) continue;
            cancel(id);
            popping.remove(id);
            rings.remove(id);
            clearing.put(id, display);
            animate(display, true);
            tasks.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
                tasks.remove(id);
                clearing.remove(id);
                if (display.isValid()) display.remove();
            }, 10L));
            count++;
        }
        return count;
    }

    void blockChanged(Location location) { rings.blockChanged(location); }

    void chunkLoaded(org.bukkit.Chunk chunk) { rings.chunkLoaded(chunk); }

    void entitiesLoaded(Iterable<Entity> entities) {
        for (Entity entity : entities) {
            if (!(entity instanceof ItemDisplay display) || !display.getScoreboardTags().contains(TAG)
                    || clearing.containsKey(display.getUniqueId())) continue;
            Double size = display.getPersistentDataContainer().get(ringSizeKey, PersistentDataType.DOUBLE);
            if (size != null && EmpDisplayRules.validSize(size)) rings.start(display, size);
        }
    }

    void chunkUnloading(org.bukkit.Chunk chunk) {
        rings.chunkUnloading(chunk);
        for (ItemDisplay display : Set.copyOf(clearing.values())) {
            if (inChunk(display, chunk)) {
                UUID id = display.getUniqueId();
                cancel(id);
                clearing.remove(id);
                display.remove();
            }
        }
        for (ItemDisplay display : Set.copyOf(popping.values())) {
            if (inChunk(display, chunk)) {
                UUID id = display.getUniqueId();
                cancel(id);
                popping.remove(id);
                animate(display, false);
            }
        }
    }

    private static boolean inChunk(ItemDisplay display, org.bukkit.Chunk chunk) {
        Location at = display.getLocation();
        return at.getWorld().equals(chunk.getWorld())
                && (at.getBlockX() >> 4) == chunk.getX() && (at.getBlockZ() >> 4) == chunk.getZ();
    }

    void disable() {
        if (startupScan != null) {
            startupScan.cancel();
            startupScan = null;
        }
        rings.clear();
        for (UUID id : Set.copyOf(tasks.keySet())) cancel(id);
        for (ItemDisplay display : clearing.values()) if (display.isValid()) display.remove();
        for (ItemDisplay display : popping.values()) if (display.isValid()) animate(display, false);
        clearing.clear();
        popping.clear();
    }

    private void cancel(UUID id) {
        BukkitTask task = tasks.remove(id);
        if (task != null) task.cancel();
    }

    private static Transformation transform(float size, boolean tilted) {
        Quaternionf rotation = tilted ? new Quaternionf(.19747f, .19747f, .19747f, .93969f) : new Quaternionf();
        return new Transformation(new Vector3f(), rotation, new Vector3f(size), new Quaternionf());
    }

    private static void animate(ItemDisplay display, boolean tilted) {
        Transformation old = display.getTransformation();
        Quaternionf rotation = tilted ? new Quaternionf(.19747f, .19747f, .19747f, .93969f) : new Quaternionf();
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(8);
        display.setTransformation(new Transformation(old.getTranslation(), rotation, old.getScale(), old.getRightRotation()));
    }
}
