package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** Bounded, nonpersistent version of the updated Dash ground distortion. */
final class PuffGroundEffects {
    private static final int MAX_DISPLAYS = 96;
    private final Set<BlockDisplay> displays = new HashSet<>();
    private final Set<BukkitTask> tasks = new HashSet<>();
    private record Piece(BlockDisplay display, int start, int reset, int end,
                         Transformation raised, Transformation flat, int chunkX, int chunkZ) { }

    void show(Location origin) {
        World world = origin.getWorld();
        if (world == null) return;
        List<Piece> pieces = new ArrayList<>();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int bx = origin.getBlockX(), by = origin.getBlockY(), bz = origin.getBlockZ();
        try {
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                int distanceSquared = dx * dx + dz * dz;
                if (!PuffGroundRules.inRadius(dx, dz, 3) || !world.isChunkLoaded((bx + dx) >> 4, (bz + dz) >> 4)) continue;
                Block ground = surface(world, bx + dx, by, bz + dz);
                if (ground == null) continue;
                double distance = Math.sqrt(distanceSquared);
                Location point = ground.getLocation().add(.5, 1.02, .5);
                world.spawnParticle(Particle.BLOCK, point, distance < 2 ? 4 : 2, .25, .05, .25, .2, ground.getBlockData());
                world.spawnParticle(Particle.CLOUD, point, 1, .15, .1, .15, .04);
                if (distanceSquared > 4 || random.nextDouble() > .85 || displays.size() >= MAX_DISPLAYS) continue;
                BlockDisplay display = null;
                try {
                    display = world.spawn(ground.getLocation(), BlockDisplay.class, entity -> {
                        entity.setPersistent(false);
                        entity.setBlock(ground.getBlockData());
                        entity.setInterpolationDuration(6);
                        entity.addScoreboardTag("puffdistort");
                    });
                    if (!display.isValid()) { display.remove(); continue; }
                    double direction = random.nextInt(8) * Math.PI / 4;
                    float dirX = (float) Math.cos(direction), dirZ = (float) Math.sin(direction);
                    Vector3f axis = new Vector3f(-dirZ, 0, dirX);
                    Vector3f pivot = new Vector3f(.5f - .5f * dirX, 0, .5f - .5f * dirZ);
                    float degrees = (float) ((5 + 9 * (1 - distance / 2)) * random.nextDouble(.4, 1.6));
                    Quaternionf rotation = new Quaternionf().rotationAxis((float) Math.toRadians(degrees), axis);
                    Vector3f shift = new Vector3f(pivot).sub(new Vector3f(pivot).rotate(rotation)).add(-.001f, .02f, -.001f);
                    Vector3f scale = new Vector3f(1.002f, 1.002f, 1.002f);
                    Transformation raised = new Transformation(shift, rotation, scale, new Quaternionf());
                    Transformation flat = new Transformation(new Vector3f(-.001f, .02f, -.001f), new Quaternionf(),
                            new Vector3f(scale), new Quaternionf());
                    display.setTransformation(flat);
                    int start = (int) Math.floor(distance * 1.5) + random.nextInt(4);
                    int reset = start + random.nextInt(20, 35);
                    pieces.add(new Piece(display, start, reset, reset + 8, raised, flat, (bx + dx) >> 4, (bz + dz) >> 4));
                    displays.add(display);
                } catch (RuntimeException ex) {
                    if (display != null) display.remove();
                    BlissMP.getInstance().getLogger().warning("Puff ground display could not spawn: " + ex.getMessage());
                }
            }
        } catch (RuntimeException ex) {
            removePieces(pieces);
            throw ex;
        }
        if (pieces.isEmpty()) return;
        int[] tick = {-1};
        BukkitTask[] handle = new BukkitTask[1];
        try {
            handle[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(), () -> {
                try {
                    tick[0]++;
                    boolean any = false;
                    for (Piece piece : pieces) {
                        BlockDisplay display = piece.display();
                        if (!displays.contains(display)) continue;
                        if (!world.isChunkLoaded(piece.chunkX(), piece.chunkZ()) || !display.isValid() || tick[0] >= piece.end()) {
                            display.remove();
                            displays.remove(display);
                            continue;
                        }
                        any = true;
                        int change = PuffGroundRules.changeAt(tick[0], piece.start(), piece.reset());
                        if (change != 0) {
                            display.setInterpolationDelay(0);
                            display.setTransformation(change == 1 ? piece.raised() : piece.flat());
                        }
                    }
                    if (!any || tick[0] >= 56) {
                        removePieces(pieces);
                        tasks.remove(handle[0]);
                        handle[0].cancel();
                    }
                } catch (RuntimeException ex) {
                    removePieces(pieces);
                    tasks.remove(handle[0]);
                    handle[0].cancel();
                    BlissMP.getInstance().getLogger().warning("Puff ground animation stopped: " + ex.getMessage());
                }
            }, 1L, 1L);
            tasks.add(handle[0]);
        } catch (RuntimeException ex) {
            if (handle[0] != null) handle[0].cancel();
            removePieces(pieces);
            throw ex;
        }
    }

    private void removePieces(List<Piece> pieces) {
        for (Piece piece : pieces) {
            displays.remove(piece.display());
            try { piece.display().remove(); }
            catch (RuntimeException ex) {
                BlissMP.getInstance().getLogger().warning("Puff ground display cleanup failed: " + ex.getMessage());
            }
        }
    }

    private static Block surface(World world, int x, int y, int z) {
        for (int depth = 0; depth <= 2; depth++) {
            int sample = y - depth;
            if (sample < world.getMinHeight() || sample + 1 >= world.getMaxHeight()) continue;
            Block block = world.getBlockAt(x, sample, z);
            if (block.getType().isSolid() && block.getRelative(0, 1, 0).getType().isAir()) return block;
        }
        return null;
    }

    void clear() {
        for (BukkitTask task : tasks) task.cancel();
        tasks.clear();
        for (BlockDisplay display : displays) display.remove();
        displays.clear();
    }
}
