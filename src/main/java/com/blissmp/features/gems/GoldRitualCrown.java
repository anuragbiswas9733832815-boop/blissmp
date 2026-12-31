package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Non-consuming visual indicator for the source ritual's seven-fragment/core prerequisite. */
final class GoldRitualCrown implements Listener {
    private static final int LIMIT = 16;
    private final BlissMP plugin;
    private final GoldRitualWheelPreview wheelPreview;
    private final GoldRitualDrops ritualDrops;
    private final Map<UUID, List<ItemDisplay>> active = new HashMap<>();
    private final Map<UUID, Long> retryAfter = new HashMap<>();
    private final Map<UUID, GoldCrownSparks> sparks = new HashMap<>();
    private final Map<UUID, Long> sparkRetryAfter = new HashMap<>();
    private final Map<UUID, GoldCrownFeet> feetSparks = new HashMap<>();
    private final Map<UUID, Long> feetRetryAfter = new HashMap<>();
    private BukkitTask task;
    private long tick;

    GoldRitualCrown(BlissMP plugin, GoldRitualWheelPreview wheelPreview, GoldRitualDrops ritualDrops) {
        this.plugin = plugin;
        this.wheelPreview = wheelPreview;
        this.ritualDrops = ritualDrops;
    }
    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::update, 1L, 2L);
    }
    void disable() {
        if (task != null) task.cancel();
        HandlerList.unregisterAll(this);
        for (UUID id : List.copyOf(active.keySet())) clear(id);
        retryAfter.clear();
        sparkRetryAfter.clear();
        feetRetryAfter.clear();
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        clear(id);
        retryAfter.remove(id);
    }

    private void update() {
        tick += 2;
        GoldCrownBatch.each(Bukkit.getOnlinePlayers(), this::updatePlayer, (player, ex) -> {
            UUID id = player.getUniqueId();
            clear(id);
            retryAfter.put(id, tick + 200);
            plugin.getLogger().warning("Gold ritual crown update failed for " + id + ": " + ex.getMessage());
        });
    }

    private void updatePlayer(Player player) {
        UUID id = player.getUniqueId();
        if (!active.containsKey(id) && tick < retryAfter.getOrDefault(id, 0L)) return;
        var inventory = Arrays.asList(player.getInventory().getContents());
        boolean ready = GoldCrownReadiness.show(player.isValid(), player.isDead(),
                GoldRitualItems.hasAllFragments(inventory), inventory.stream().anyMatch(GoldRitualItems::isCore),
                wheelPreview.active(id), ritualDrops.assembling(id));
        List<ItemDisplay> displays = active.get(id);
        if (!ready || displays != null && displays.stream().anyMatch(display -> !display.isValid()
                || !display.getWorld().equals(player.getWorld()))) {
            clear(id);
            displays = null;
        }
        if (!ready) { retryAfter.remove(id); return; }
        if (displays == null) {
            if (active.size() >= LIMIT || tick < retryAfter.getOrDefault(id, 0L)) return;
            displays = spawn(player);
            if (displays == null) { retryAfter.put(id, tick + 200); return; }
            active.put(id, displays);
        }
        try { animate(player, displays); }
        catch (RuntimeException ex) {
            clear(id);
            retryAfter.put(id, tick + 200);
            plugin.getLogger().warning("Gold ritual crown stopped: " + ex.getMessage());
            return;
        }
        if (tick >= sparkRetryAfter.getOrDefault(id, 0L)) {
            try { animateSparks(player); }
            catch (RuntimeException ex) {
                sparks.remove(id);
                sparkRetryAfter.put(id, tick + 200);
                plugin.getLogger().warning("Gold ritual crown sparks stopped: " + ex.getMessage());
            }
        }
        if (tick >= feetRetryAfter.getOrDefault(id, 0L)) {
            try { animateFeet(player); }
            catch (RuntimeException ex) {
                feetSparks.remove(id);
                feetRetryAfter.put(id, tick + 200);
                plugin.getLogger().warning("Gold ritual crown foot sparks stopped: " + ex.getMessage());
            }
        }
    }

    private List<ItemDisplay> spawn(Player player) {
        List<ItemDisplay> displays = new ArrayList<>();
        try {
            Location location = player.getEyeLocation().add(0, .42, 0);
            for (int i = 0; i < 7; i++) {
                int fragment = i + 1;
                ItemDisplay display = player.getWorld().spawn(location, ItemDisplay.class, entity -> {
                    entity.setPersistent(false);
                    entity.addScoreboardTag("bliss_gold_ritual_crown");
                    entity.setItemStack(GoldRitualItems.fragment(fragment));
                    entity.setBillboard(Display.Billboard.VERTICAL);
                    entity.setDisplayWidth(.35f);
                    entity.setDisplayHeight(.35f);
                    entity.setInvulnerable(true);
                    entity.setGlowing(true);
                    entity.setGlowColorOverride(Color.fromRGB(246, 197, 0));
                    entity.setTeleportDuration(1);
                });
                displays.add(display);
            }
            return displays;
        } catch (RuntimeException ex) {
            cleanupDisplays(displays);
            plugin.getLogger().warning("Gold ritual crown could not be created: " + ex.getMessage());
            return null;
        }
    }

    private void animate(Player player, List<ItemDisplay> displays) {
        Location eye = player.getEyeLocation();
        World world = player.getWorld();
        for (int i = 0; i < displays.size(); i++) {
            GoldRitualCrownGeometry.Point p = GoldRitualCrownGeometry.point(tick, i);
            Location point = eye.clone().add(p.x(), p.y(), p.z());
            if (!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) {
                throw new IllegalStateException("Crown destination chunk is not loaded");
            }
            ItemDisplay display = displays.get(i);
            if (!display.teleport(point) || !display.getWorld().equals(world)
                    || display.getLocation().distanceSquared(point) > .25)
                throw new IllegalStateException("Crown display teleport cancelled or redirected");
            Vector3f axis = new Vector3f(GoldRitualCrownGeometry.axis(i, 0), GoldRitualCrownGeometry.axis(i, 1),
                    GoldRitualCrownGeometry.axis(i, 2)).normalize();
            Quaternionf rotation = new Quaternionf().fromAxisAngleRad(axis, (float) GoldRitualCrownGeometry.rotation(tick, i));
            display.setTransformation(new Transformation(new Vector3f(), rotation, new Vector3f(.3f), new Quaternionf()));
        }
    }

    private void animateSparks(Player player) {
        UUID id = player.getUniqueId();
        GoldCrownSparks current = sparks.computeIfAbsent(id, ignored -> new GoldCrownSparks());
        Location eye = player.getEyeLocation();
        Location feet = player.getLocation();
        World world = player.getWorld();
        if (tick % 8 == 0) {
            var point = GoldRitualCrownGeometry.point(tick, ThreadLocalRandom.current().nextInt(7));
            current.add(eye.getX() + point.x(), eye.getY() + point.y(), eye.getZ() + point.z());
        }
        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(246, 197, 0), .7f);
        for (GoldCrownSparks.Spark spark : current.advance(feet.getX(), feet.getY(), feet.getZ(), eye.getY())) {
            int chunkX = ((int) Math.floor(spark.x())) >> 4;
            int chunkZ = ((int) Math.floor(spark.z())) >> 4;
            if (world.isChunkLoaded(chunkX, chunkZ))
                world.spawnParticle(Particle.DUST, spark.x(), spark.y(), spark.z(), 1, 0, 0, 0, 0, gold);
        }
    }
    private void animateFeet(Player player) {
        GoldCrownFeet current = feetSparks.computeIfAbsent(player.getUniqueId(), ignored -> new GoldCrownFeet());
        Location position = player.getLocation();
        World world = player.getWorld();
        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(246, 197, 0), .65f);
        for (GoldCrownFeet.Spark spark : current.advance(position.getX(), position.getY(), position.getZ())) {
            int chunkX = ((int) Math.floor(spark.x())) >> 4;
            int chunkZ = ((int) Math.floor(spark.z())) >> 4;
            if (world.isChunkLoaded(chunkX, chunkZ))
                world.spawnParticle(Particle.DUST, spark.x(), spark.y(), spark.z(), 1, 0, 0, 0, 0, gold);
        }
    }
    private void clear(UUID id) {
        sparks.remove(id);
        sparkRetryAfter.remove(id);
        feetSparks.remove(id);
        feetRetryAfter.remove(id);
        List<ItemDisplay> displays = active.remove(id);
        if (displays != null) cleanupDisplays(displays);
    }
    private void cleanupDisplays(List<ItemDisplay> displays) {
        GoldCrownBatch.cleanup(displays, ItemDisplay::remove,
                ex -> plugin.getLogger().warning("Gold ritual crown display cleanup failed: " + ex.getMessage()));
    }
}
