package com.blissmp.features.mythical.prismatic;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.world.StructureGrowEvent;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** Opt-in, conservative terrain cuts. Must only be used from the server thread. */
final class PrismaticCarving implements Listener {
    private static final Set<String> NATURAL = Set.of("STONE", "DEEPSLATE", "DIRT", "GRASS_BLOCK", "COARSE_DIRT",
            "ROOTED_DIRT", "PODZOL", "MYCELIUM", "MOSS_BLOCK", "CLAY", "TERRACOTTA", "TUFF", "CALCITE",
            "ANDESITE", "DIORITE", "GRANITE", "NETHERRACK", "BASALT", "BLACKSTONE", "END_STONE", "MUD");
    private final BlissMP plugin;
    private final PrismaticCarveRecovery recovery;
    private final java.util.function.BooleanSupplier ready;

    PrismaticCarving(BlissMP plugin, PrismaticCarveRecovery recovery, java.util.function.BooleanSupplier ready) {
        this.plugin = plugin;
        this.recovery = recovery;
        this.ready = ready;
    }

    static boolean isNatural(String name) { return NATURAL.contains(name); }

    void carve(Player player, boolean worldSlash, int length, long regenTicks) {
        if (!plugin.getConfig().getBoolean("prismatic-edge.terrain-carving", false)
                || !ready.getAsBoolean() || regenTicks <= 0) return;
        int maxBlocks = (length * 2 + 1) * (worldSlash ? 2 : 4);
        if (!recovery.hasCapacity(maxBlocks)) return;
        Location origin = player.getLocation();
        World world = origin.getWorld();
        double slope = ThreadLocalRandom.current().nextDouble(20, 50)
                * (ThreadLocalRandom.current().nextBoolean() ? 1 : -1);
        List<PrismaticCarveGeometry.Step> steps = worldSlash
                ? PrismaticCarveGeometry.worldSlash(origin.getX(), origin.getZ(), origin.getYaw(), length)
                : PrismaticCarveGeometry.longSlash(origin.getX(), origin.getZ(), origin.getYaw(), length, slope);
        Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> snapshots = new LinkedHashMap<>();
        Map<PrismaticCarveJournal.Position, Block> blocks = new LinkedHashMap<>();
        Set<PrismaticCarveGeometry.Column> visited = new HashSet<>();
        Set<PrismaticCarveJournal.Position> occupied = recovery.pending().keySet();
        long now = System.currentTimeMillis();
        long deadline = now + regenTicks * 50;
        int surfaceY = origin.getBlockY() - 1;
        for (var step : steps) {
            surfaceY = column(player, world, step.primary(), surfaceY, deadline, visited, occupied, snapshots, blocks);
            if (step.secondary() != null) column(player, world, step.secondary(), surfaceY, deadline, visited, occupied, snapshots, blocks);
        }
        if (snapshots.isEmpty()) return;
        try {
            recovery.prepare(snapshots); // durable before the first block is touched
        } catch (IOException ex) {
            plugin.getLogger().severe("Prismatic carve skipped: journal could not be saved: " + ex.getMessage());
            return;
        }
        for (var entry : blocks.entrySet()) {
            Block block = entry.getValue();
            // Protection listeners may have changed the block while another candidate was checked.
            if (block.getBlockData().getAsString().equals(snapshots.get(entry.getKey()).blockData())) {
                block.setType(Material.AIR, false);
            }
        }
    }

    private int column(Player player, World world, PrismaticCarveGeometry.Column column, int initialY, long deadline,
                       Set<PrismaticCarveGeometry.Column> visited, Set<PrismaticCarveJournal.Position> occupied,
                       Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> snapshots,
                       Map<PrismaticCarveJournal.Position, Block> blocks) {
        if (!visited.add(column) || !world.isChunkLoaded(column.x() >> 4, column.z() >> 4)) return initialY;
        int found = Integer.MIN_VALUE;
        for (int y = initialY + 1; y >= initialY - 2; y--) {
            if (y < world.getMinHeight() || y + 1 >= world.getMaxHeight()) continue;
            Block block = world.getBlockAt(column.x(), y, column.z());
            if (!block.getType().isAir() && block.getRelative(BlockFace.UP).getType().isAir()) { found = y; break; }
        }
        if (found == Integer.MIN_VALUE) return initialY;
        for (int y = found; y >= found - 1; y--) {
            if (y < world.getMinHeight()) continue;
            Block block = world.getBlockAt(column.x(), y, column.z());
            var key = position(block);
            if (occupied.contains(key) || !isNatural(block.getType().name()) || adjacentLiquid(block)
                    || inSpawnProtection(block) || !world.getWorldBorder().isInside(block.getLocation())) continue;
            String original = block.getBlockData().getAsString();
            BlockBreakEvent event = new BlockBreakEvent(block, player);
            event.setDropItems(false);
            event.setExpToDrop(0);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !block.getBlockData().getAsString().equals(original)) continue;
            snapshots.put(key, new PrismaticCarveJournal.Snapshot(original, deadline));
            blocks.put(key, block);
        }
        return found;
    }

    private boolean inSpawnProtection(Block block) {
        int radius = plugin.getServer().getSpawnRadius();
        Location spawn = block.getWorld().getSpawnLocation();
        return radius > 0 && Math.max(Math.abs((long) block.getX() - spawn.getBlockX()),
                Math.abs((long) block.getZ() - spawn.getBlockZ())) <= radius;
    }

    private static boolean adjacentLiquid(Block block) {
        for (BlockFace face : new BlockFace[]{BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Block neighbor = block.getRelative(face);
            World world = neighbor.getWorld();
            if (neighbor.getY() < world.getMinHeight() || neighbor.getY() >= world.getMaxHeight()
                    || !world.isChunkLoaded(neighbor.getX() >> 4, neighbor.getZ() >> 4) || neighbor.isLiquid()) return true;
        }
        return false;
    }

    private static PrismaticCarveJournal.Position position(Block block) {
        return new PrismaticCarveJournal.Position(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }

    /** Retire snapshots before player/fluid/entity changes; cancel if the journal is unavailable. */
    private boolean retire(List<Block> blocks) {
        List<PrismaticCarveJournal.Position> positions = new ArrayList<>();
        for (Block block : blocks) {
            var position = position(block);
            if (recovery.contains(position)) positions.add(position);
        }
        if (positions.isEmpty()) return true;
        try { recovery.forgetBeforeEdit(positions); return true; }
        catch (IOException ex) {
            plugin.getLogger().severe("Prismatic journal unavailable; cancelled a conflicting block change: " + ex.getMessage());
            return false;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        List<Block> blocks = new ArrayList<>();
        if (event instanceof BlockMultiPlaceEvent multi) {
            for (BlockState state : multi.getReplacedBlockStates()) blocks.add(state.getBlock());
        } else blocks.add(event.getBlockPlaced());
        if (!retire(blocks)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFluid(BlockFromToEvent event) {
        if (!retire(List.of(event.getToBlock()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (!retire(List.of(event.getBlock()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (event.getItem().getType().name().endsWith("_BUCKET")
                && event.getBlock().getBlockData() instanceof Directional direction
                && !retire(List.of(event.getBlock().getRelative(direction.getFacing())))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStructureGrow(StructureGrowEvent event) {
        List<Block> blocks = new ArrayList<>();
        for (BlockState state : event.getBlocks()) blocks.add(state.getBlock());
        if (!retire(blocks)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        if (!retire(List.of(event.getBlock()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGrow(BlockGrowEvent event) {
        if (!retire(List.of(event.getBlock()))) event.setCancelled(true);
    }

    private List<Block> pistonBlocks(Block piston, List<Block> moving, BlockFace direction) {
        List<Block> blocks = new ArrayList<>();
        blocks.add(piston.getRelative(direction));
        for (Block block : moving) {
            blocks.add(block);
            blocks.add(block.getRelative(direction));
            blocks.add(block.getRelative(direction.getOppositeFace()));
        }
        return blocks;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (!retire(pistonBlocks(event.getBlock(), event.getBlocks(), event.getDirection()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (!retire(pistonBlocks(event.getBlock(), event.getBlocks(), event.getDirection()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent event) {
        if (!retire(List.of(event.getBlock()))) event.setCancelled(true);
    }
}
