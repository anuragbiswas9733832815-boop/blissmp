package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Updated gem Dash. The legacy vow Dash continues to use its existing engine. */
final class PuffGemDash {
    private final Map<UUID, BukkitTask> tasks = new HashMap<>();
    private final Set<UUID> damaging = new HashSet<>();
    private final PuffGroundEffects groundEffects = new PuffGroundEffects();

    void start(Player player, Vector launch) {
        stop(player.getUniqueId());
        World world = player.getWorld();
        Set<UUID> hit = new HashSet<>();
        Vector dir = Bliss.safeUnit(launch, new Vector(0, 0, 1));
        Vector side = Math.abs(dir.getY()) > .95 ? new Vector(1, 0, 0)
                : Bliss.safeUnit(dir.clone().getCrossProduct(new Vector(0, 1, 0)), new Vector(1, 0, 0));
        Vector up = Bliss.safeUnit(side.clone().getCrossProduct(dir), new Vector(0, 1, 0));
        int[] tick = {0};
        boolean[] airborne = {false};
        PuffDashCycle cycle = new PuffDashCycle((stage, ex) -> BlissMP.getInstance().getLogger().warning(
                "Puff Dash " + stage + " failed for " + player.getUniqueId() + ": " + ex));
        PuffVisualGuard visuals = new PuffVisualGuard(ex ->
                BlissMP.getInstance().getLogger().warning("Puff Dash visuals stopped for "
                        + player.getUniqueId() + ": " + ex.getMessage()));
        UUID id = player.getUniqueId();
        BukkitTask[] session = new BukkitTask[1];
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(), () -> {
            try {
                if (tasks.get(id) != session[0]) return;
                tick[0]++;
                if (!casterReady(player, world) || tick[0] > 100) {
                    stopIfCurrent(id, session[0]);
                    return;
                }
                if (tick[0] == 1) visuals.run(() -> {
                    for (int i = 1; i <= 10; i++) {
                        double angle = Math.toRadians(55 + i * 180);
                        Vector offset = side.clone().multiply(Math.cos(angle) * 2.6).add(up.clone().multiply(Math.sin(angle) * 2.6));
                        world.spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0).add(offset), 2, .1, .1, .1, 0,
                                new Particle.DustOptions(Color.WHITE, 2), true);
                    }
                });
                boolean grounded = Bliss.isOnGround(player);
                if (!grounded) {
                    airborne[0] = true;
                    visuals.run(() -> {
                        world.spawnParticle(Particle.CLOUD, player.getLocation().add(0, .5, 0), 3, .1, .8, .1, 0, null, true);
                        world.spawnParticle(Particle.CLOUD, player.getLocation().add(0, 1.8, 0), 2, .1, .6, .1, 0, null, true);
                        if (tick[0] % 5 == 0) swirl(player.getLocation());
                        if (tick[0] % 3 == 0) world.spawnParticle(Particle.SNOWFLAKE, player.getLocation().add(0, 1, 0), 2, .5, 1, .5, 0, null, true);
                    });
                    Location center = player.getLocation();
                    double radius = PuffGemDashRules.TARGET_RADIUS;
                    cycle.attempt("air scan", () -> {
                        for (Entity entity : player.getNearbyEntities(radius, radius, radius)) {
                            if (tasks.get(id) != session[0] || !casterReady(player, world)) break;
                            cycle.attempt("air target", () -> {
                                if (entity instanceof LivingEntity target && target.isValid() && !target.isDead()
                                        && withinRadius(center, target) && !trusted(player, target)
                                        && hit.add(target.getUniqueId())) damage(player, target, 2);
                            });
                        }
                    });
                } else if (PuffGemDashRules.impact(airborne[0], tick[0])) {
                    stopIfCurrent(id, session[0]);
                    impact(player, visuals, cycle);
                }
            } catch (RuntimeException ex) {
                BlissMP.getInstance().getLogger().warning("Puff Dash timer stopped for "
                        + player.getUniqueId() + ": " + ex);
                stopIfCurrent(id, session[0]);
            }
        }, 1L, 1L);
        session[0] = task;
        tasks.put(id, task);
    }

    private void stopIfCurrent(UUID id, BukkitTask task) {
        if (tasks.get(id) == task) stop(id);
    }
    void stop(UUID id) {
        BukkitTask task = tasks.remove(id);
        if (task != null) task.cancel();
    }
    void clear() {
        for (UUID id : Set.copyOf(tasks.keySet())) stop(id);
        groundEffects.clear();
        damaging.clear();
    }
    boolean isDamaging(Player player) { return damaging.contains(player.getUniqueId()); }
    private void damage(Player player, LivingEntity target, double amount) {
        UUID id = player.getUniqueId();
        boolean added = damaging.add(id);
        try { target.damage(amount, player); }
        finally { if (added) damaging.remove(id); }
    }
    private static boolean casterReady(Player player, World world) {
        return player.isOnline() && !player.isDead() && player.isValid()
                && Bukkit.getPlayer(player.getUniqueId()) == player && player.getWorld().equals(world);
    }
    private static boolean withinRadius(Location center, LivingEntity target) {
        Location at = target.getLocation();
        if (!center.getWorld().equals(at.getWorld())) return false;
        return PuffGemDashRules.withinRadius(at.getX() - center.getX(),
                at.getY() - center.getY(), at.getZ() - center.getZ());
    }
    private static boolean trusted(Player caster, LivingEntity target) {
        return target.equals(caster) || (target instanceof Player player && Bliss.isTrusted(caster, player));
    }
    private static void swirl(Location at) {
        World world = at.getWorld();
        for (int i = 0; i < 48; i++) {
            double a = 2 * Math.PI * i / 48;
            world.spawnParticle(Particle.CLOUD, at.clone().add(Math.cos(a) * .1, -.6, Math.sin(a) * .1), 0,
                    Math.cos(a) * 2.5, 0, Math.sin(a) * 2.5, .1);
        }
    }
    private void impact(Player caster, PuffVisualGuard visuals, PuffDashCycle cycle) {
        Location at = caster.getLocation();
        World world = at.getWorld();
        visuals.run(() -> {
            world.playSound(at, Sound.ENTITY_WITHER_BREAK_BLOCK, 1f, 1.3f);
            groundEffects.show(at);
            world.spawnParticle(Particle.BLOCK, at, 100, 1.5, 10, 1.5, 0, Material.DIRT.createBlockData());
            world.spawnParticle(Particle.CLOUD, at.clone().add(0, .3, 0), 100, 1.2, .3, 1.2, .15, null, true);
            world.spawnParticle(Particle.EXPLOSION, at.clone().add(0, .5, 0), 10, 1, .4, 1, 0, null, true);
            for (int i = 0; i < 24; i++) {
                double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                double radius = Math.sqrt(ThreadLocalRandom.current().nextDouble()) * 2.5;
                world.spawnParticle(Particle.DUST, at.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius), 1,
                        0, .1, 0, .08, new Particle.DustOptions(Color.WHITE, 2), true);
            }
            Location sample = at.clone().add(0, -.2, 0);
            BlockData ground = null;
            if (world.isChunkLoaded(sample.getBlockX() >> 4, sample.getBlockZ() >> 4)
                    && sample.getBlockY() >= world.getMinHeight() && sample.getBlockY() < world.getMaxHeight()
                    && sample.getBlock().getType().isSolid()) ground = sample.getBlock().getBlockData();
            if (ground != null)
                world.spawnParticle(Particle.BLOCK, at.clone().add(0, .2, 0), 45, 1.1, .3, 1.1, .3, ground, true);
            for (int i = 0; i < 20; i++) {
                var direction = PuffDashVisualGeometry.landingDirection(i);
                if (ground != null)
                    world.spawnParticle(Particle.BLOCK, at.clone().add(0, .15, 0), 0,
                            direction.x(), .55, direction.z(), .6, ground, true);
                if (PuffDashVisualGeometry.cloudDirection(i))
                    world.spawnParticle(Particle.CLOUD, at.clone().add(0, .2, 0), 0,
                            direction.x(), .25, direction.z(), .34, null, true);
            }
        });
        double radius = PuffGemDashRules.TARGET_RADIUS;
        cycle.attempt("impact scan", () -> {
            for (Entity entity : caster.getNearbyEntities(radius, radius, radius)) {
                if (!casterReady(caster, world)) break;
                cycle.attempt("impact target", () -> {
                    if (!(entity instanceof LivingEntity target) || !target.isValid() || target.isDead()
                            || !withinRadius(at, target) || trusted(caster, target)) return;
                    double before = target.getHealth() + target.getAbsorptionAmount();
                    damage(caster, target, ThreadLocalRandom.current().nextDouble(4, 6));
                    if (!casterReady(caster, world) || !target.isValid() || target.isDead()
                            || !target.getWorld().equals(world)
                            || target.getHealth() + target.getAbsorptionAmount() >= before) return;
                    Vector toward = caster.getLocation().toVector().subtract(target.getLocation().toVector());
                    if (toward.lengthSquared() > 1e-6) toward.normalize();
                    target.setVelocity(target.getVelocity().add(toward).add(new Vector(0, .4, 0)));
                });
            }
        });
    }
}
