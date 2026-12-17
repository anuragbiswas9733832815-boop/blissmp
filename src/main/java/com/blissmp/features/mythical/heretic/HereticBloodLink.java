package com.blissmp.features.mythical.heretic;

import com.blissmp.BlissMP;
import com.blissmp.features.ActionBarsFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Blood Crash (right-click Heretic leap / elytra dive / multi-hit chain),
 * launch droplet &amp; ground-crack {@link BlockDisplay} VFX, and Blood Link
 * shared-damage/knockback tether network for {@code Mythical/heretic.sk}.
 */
final class HereticBloodLink {

    private static final BlockData REDSTONE_DATA =
            Material.REDSTONE_BLOCK.createBlockData();

    private static final Set<String> CRACK_SKIP_TOKENS = Set.of(
            "chest", "barrel", "furnace", "hopper", "dispenser", "dropper",
            "shulker", "sign", "skull", "head", "spawner", "command_block",
            "_bed", "door", "trapdoor", "beehive", "bee_nest", "lectern",
            "campfire", "banner");

    private final BlissMP plugin;
    private final HereticFeature parent;

    // Active Blood Crash casters
    private final Set<UUID> activeCasters = new HashSet<>();
    private final Map<UUID, CrashState> crashStates = new HashMap<>();

    // Launch droplet + block display burst animations
    private final Set<UUID> launchVisualPlayers = new HashSet<>();
    private final Map<UUID, LaunchVisualState> launchVisuals = new HashMap<>();
    private final Map<String, UUID> activeCrackColumns = new HashMap<>();

    // Knockback re-apply next tick
    private final Map<UUID, PendingKnockback> pendingKnockbacks = new HashMap<>();

    // No-fall protection ticks
    private final Map<UUID, Integer> noFallTicks = new HashMap<>();

    // Blood Link groups (groupId = caster UUID string)
    private final Map<String, BloodLinkGroup> linkGroups = new HashMap<>();
    private final Map<UUID, String> memberToGroup = new HashMap<>();
    private final Set<UUID> reflectionLocks = new HashSet<>();
    private long linkVisualTick = 0;

    HereticBloodLink(BlissMP plugin, HereticFeature parent) {
        this.plugin = plugin;
        this.parent = parent;
    }

    // ------------------------------------------------------------------
    // State queries used by HereticFeature event handlers
    // ------------------------------------------------------------------

    boolean isLinkLocked(UUID id) {
        CrashState st = crashStates.get(id);
        return st != null && st.linkLock;
    }

    boolean isCrashActive(UUID id) {
        CrashState st = crashStates.get(id);
        return st != null && st.crashActive;
    }

    boolean isAutoDamageLocked(UUID id) {
        CrashState st = crashStates.get(id);
        return st != null && st.autoDamageLock;
    }

    boolean isGlideActive(UUID id) {
        CrashState st = crashStates.get(id);
        return st != null && st.crashActive && "glide".equals(st.phase);
    }

    boolean hasNoFall(UUID id) {
        Integer t = noFallTicks.get(id);
        return t != null && t > 0;
    }

    boolean isReflectionLocked(UUID id) {
        return reflectionLocks.contains(id);
    }

    String getGroupOfMember(UUID id) {
        return memberToGroup.get(id);
    }

    // ------------------------------------------------------------------
    // Right-click activation
    // ------------------------------------------------------------------

    void handleRightClick(Player player) {
        UUID id = player.getUniqueId();
        CrashState st = crashStates.computeIfAbsent(id, k -> new CrashState());

        if (!st.crashActive
                && !"active".equals(st.linkState)
                && !"linked".equals(st.linkState)
                && !parent.isCooldown2(player)) {
            st.linkLock = false;
            st.crashLock = false;
            st.cooldownArmed = false;
        }
        if (st.linkLock) {
            return;
        }
        if (parent.isCooldown2(player)) {
            return;
        }
        if (st.crashLock) {
            return;
        }
        st.crashLock = true;

        st.linkState = "active";
        activeCasters.add(id);
        st.cooldownArmed = false;
        st.linkLock = true;
        parent.setCooldown2Time(player, 0, 0);

        st.crashActive = true;
        st.gliding = false;
        st.crashTicks = 0;
        st.crashHits = 0;
        st.finalHoldTicks = 0;
        st.hitRegain = false;
        st.finalRecovery = false;
        st.armed = false;
        st.peakY = player.getLocation().getY();
        st.previousLoc = player.getLocation().clone();
        st.hitDirection = null;
        st.reverseDir = null;
        parent.clearLastBloodSaw(player);

        st.phase = "launch";
        st.phaseTicks = 16;
        st.launchGrace = true;
        st.launchGraceTicks = 16;

        player.getWorld().playSound(player.getLocation(),
                "bliss:strength.fracture.splinter", 1.0f, 1.0f);
        player.getWorld().playSound(player.getLocation(),
                "entity.warden.sonic_charge", 1.0f, 1.0f);

        Vector launch = horizontalUnit(player.getLocation().getDirection());
        launch = new Vector(-launch.getX() * 0.32, 2.10, -launch.getZ() * 0.32);
        player.setVelocity(launch);
        player.setGliding(false);
        player.setFallDistance(0f);

        Location bloodLaunch = player.getLocation().clone().add(0, 0.12, 0);
        startLaunchVisual(player, bloodLaunch);
        st.crashLock = false;
    }

    // ------------------------------------------------------------------
    // 1-tick driver (called from HereticFeature)
    // ------------------------------------------------------------------

    void tick() {
        tickPendingKnockbacks();
        tickLaunchVisuals();
        tickActiveCasters();
        tickLinkGroups();
        tickNoFall();
    }

    private void tickPendingKnockbacks() {
        if (pendingKnockbacks.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, PendingKnockback>> it =
                pendingKnockbacks.entrySet().iterator();
        while (it.hasNext()) {
            PendingKnockback pk = it.next().getValue();
            if (pk.entity != null && !pk.entity.isDead() && pk.entity.isValid()
                    && pk.velocity != null) {
                pk.entity.setVelocity(pk.velocity);
            }
            it.remove();
        }
    }

    private void tickNoFall() {
        if (noFallTicks.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Integer>> it = noFallTicks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !p.isOnline()) {
                it.remove();
                continue;
            }
            int next = e.getValue() - 1;
            if (next <= 0) {
                it.remove();
            } else {
                e.setValue(next);
            }
        }
    }

    // ------------------------------------------------------------------
    // Blood Crash per-tick state machine
    // ------------------------------------------------------------------

    private void tickActiveCasters() {
        if (activeCasters.isEmpty()) {
            return;
        }
        for (UUID id : new ArrayList<>(activeCasters)) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.isOnline() || p.isDead()) {
                activeCasters.remove(id);
                continue;
            }
            CrashState st = crashStates.get(id);
            if (st == null) {
                activeCasters.remove(id);
                continue;
            }

            if (p.isSneaking()) {
                startOriginalCooldown(p);
                continue;
            }

            if (st.launchGraceTicks > 0) {
                st.launchGraceTicks--;
                if (st.launchGraceTicks <= 0) {
                    st.launchGrace = false;
                }
            }

            renderActivationFrame(st);

            if (st.finalHoldTicks > 0) {
                p.setVelocity(new Vector(0, 0, 0));
                p.setGliding(false);
                st.finalHoldTicks--;
            }

            if (st.crashActive) {
                st.crashTicks++;

                if ("glide".equals(st.phase) && Bliss.isOnGround(p)) {
                    bloodCrashCheck(p, st);
                    if ("recovery".equals(st.phase)) {
                        continue;
                    }
                    p.setGliding(false);
                    startOriginalCooldown(p);
                    continue;
                }

                if (st.crashTicks >= 120 && !"recovery".equals(st.phase)) {
                    if ("glide".equals(st.phase)) {
                        bloodCrashCheck(p, st);
                        if ("recovery".equals(st.phase)) {
                            continue;
                        }
                    }
                    startOriginalCooldown(p);
                    continue;
                }

                if ("launch".equals(st.phase)) {
                    p.setGliding(false);
                    Vector fwd = horizontalUnit(p.getLocation().getDirection());
                    p.setVelocity(new Vector(
                            -fwd.getX() * 0.32, 2.10, -fwd.getZ() * 0.32));
                    p.setFallDistance(0f);
                    st.phaseTicks--;
                    if (st.phaseTicks <= 0) {
                        st.phase = "glide";
                        st.previousLoc = p.getLocation().clone();
                        st.launchGrace = false;
                        st.launchGraceTicks = 0;
                        st.gliding = true;
                    }
                } else if ("recovery".equals(st.phase)) {
                    p.setGliding(false);
                    Vector back = st.reverseDir != null
                            ? st.reverseDir.clone()
                            : horizontalUnit(p.getLocation().getDirection())
                                    .multiply(-1);
                    if (back.lengthSquared() < 0.0001) {
                        back = new Vector(0, 0, 1);
                    }
                    back.normalize().multiply(0.55);
                    back.setY(st.finalRecovery ? 0.30 : 1.80);
                    p.setVelocity(back);
                    p.setFallDistance(0f);
                    st.phaseTicks--;
                    if (st.phaseTicks <= 0) {
                        st.finalRecovery = false;
                        st.hitRegain = false;
                        st.phase = "glide";
                        st.previousLoc = p.getLocation().clone();
                        st.gliding = true;
                        p.getWorld().playSound(p.getLocation(),
                                "bliss:strength.fracture.splinter", 1.0f, 0.86f);
                    }
                } else if ("glide".equals(st.phase)) {
                    if (Bliss.isOnGround(p)) {
                        p.setGliding(false);
                        startOriginalCooldown(p);
                        continue;
                    }
                    p.setGliding(true);
                    Vector fwd = unitOrZ(p.getLocation().getDirection())
                            .multiply(2.45);
                    p.setVelocity(fwd);
                    p.setFallDistance(0f);
                    st.gliding = true;

                    World w = p.getWorld();
                    Location base = p.getLocation();
                    double yaw = base.getYaw();
                    ThreadLocalRandom rng = ThreadLocalRandom.current();
                    Particle.DustOptions redDust =
                            new Particle.DustOptions(Color.fromRGB(238, 0, 12), 1.18f);
                    for (int n = 0; n < 2; n++) {
                        double ang = yaw + n * 180.0;
                        double r1 = Math.toRadians(ang);
                        double r2 = Math.toRadians(ang + 120.0);
                        double r3 = Math.toRadians(ang + 240.0);

                        w.spawnParticle(Particle.SOUL_FIRE_FLAME,
                                base.getX() + Math.cos(r1) * 0.78,
                                base.getY() + rng.nextDouble(0.15, 1.80),
                                base.getZ() + Math.sin(r1) * 0.78,
                                1, 0, 0, 0, 0);
                        w.spawnParticle(Particle.BLOCK,
                                base.getX() + Math.cos(r2) * 0.92,
                                base.getY() + rng.nextDouble(0.10, 1.65),
                                base.getZ() + Math.sin(r2) * 0.92,
                                1, 0, 0, 0, 0, REDSTONE_DATA);
                        w.spawnParticle(Particle.DUST,
                                base.getX() + Math.cos(r3) * 1.06,
                                base.getY() + rng.nextDouble(0.20, 1.75),
                                base.getZ() + Math.sin(r3) * 1.06,
                                1, 0, 0, 0, 0, redDust);
                    }
                }
            }

            bloodCrashCheck(p, st);
        }
    }

    // ------------------------------------------------------------------
    // Predictive swept hit detection & Blood Crash hit
    // ------------------------------------------------------------------

    private void bloodCrashCheck(Player crasher, CrashState st) {
        if (!st.crashActive || crasher.isDead()) {
            return;
        }
        Location current = crasher.getLocation();
        double currentY = current.getY();
        if (currentY > st.peakY) {
            st.peakY = currentY;
        }
        if (currentY <= st.peakY - 0.66) {
            st.armed = true;
        }
        if (!"glide".equals(st.phase) || st.launchGraceTicks > 0 || !st.armed) {
            st.previousLoc = current.clone();
            return;
        }
        Location previous = st.previousLoc;
        if (previous == null || previous.getWorld() != current.getWorld()) {
            st.previousLoc = current.clone();
            return;
        }

        double dx = current.getX() - previous.getX();
        double dy = current.getY() - previous.getY();
        double dz = current.getZ() - previous.getZ();
        st.previousLoc = current.clone();
        double lenSq = dx * dx + dy * dy + dz * dz;

        Vector impactDir = new Vector(dx, 0, dz);
        if (impactDir.length() > 0.02) {
            st.hitDirection = impactDir.normalize();
        } else {
            st.hitDirection = null;
        }

        double hitRadius = 1.38;
        double verticalRadius = 1.85;
        double travelDist = Math.sqrt(lenSq);
        double searchRadius = Math.min(14.0, Math.max(12.0, travelDist + 3.0));

        Vector vel = crasher.getVelocity();
        boolean descending = dy < -0.01 || vel.getY() < -0.05;

        Location futureShort = leadLocation(current, vel, 2.75, 4.0, 2.8);
        double shortFdx = futureShort.getX() - current.getX();
        double shortFdy = futureShort.getY() - current.getY();
        double shortFdz = futureShort.getZ() - current.getZ();
        double shortFutureLenSq = shortFdx * shortFdx + shortFdy * shortFdy + shortFdz * shortFdz;

        Location futureLong = leadLocation(current, vel, 5.0, 4.0, 2.8);
        double longFdx = futureLong.getX() - current.getX();
        double longFdy = futureLong.getY() - current.getY();
        double longFdz = futureLong.getZ() - current.getZ();
        double longFutureLenSq = longFdx * longFdx + longFdy * longFdy + longFdz * longFdz;

        LivingEntity bestTarget = null;
        double bestDist = 999999.0;

        for (Entity e : current.getWorld().getNearbyEntities(
                current, searchRadius, searchRadius, searchRadius)) {
            if (!(e instanceof LivingEntity cand) || e instanceof ArmorStand) {
                continue;
            }
            if (cand.isDead() || !cand.isValid() || cand.equals(crasher)) {
                continue;
            }
            if (cand.getLocation().distanceSquared(current)
                    > searchRadius * searchRadius) {
                continue;
            }
            if (cand instanceof Player tp && !HereticFeature.hereticCanAffect(crasher, tp)) {
                continue;
            }

            Location candLoc = cand.getLocation();
            double candBest = 999999.0;
            double tDx = candLoc.getX() - current.getX();
            double tDz = candLoc.getZ() - current.getZ();
            double tHorizSq = tDx * tDx + tDz * tDz;
            double tVert = Math.abs(candLoc.getY() - current.getY());

            double predTicks = 2.75;
            if (st.armed && descending && tHorizSq <= 64.0 && tVert <= 8.0) {
                predTicks = 5.0;
            }
            double fdx = predTicks == 5.0 ? longFdx : shortFdx;
            double fdy = predTicks == 5.0 ? longFdy : shortFdy;
            double fdz = predTicks == 5.0 ? longFdz : shortFdz;
            double futureLenSq = predTicks == 5.0 ? longFutureLenSq : shortFutureLenSq;

            candBest = Math.min(candBest, segmentHitDist(
                    previous, dx, dy, dz, lenSq, candLoc, hitRadius, verticalRadius));

            Vector cVel = cand.getVelocity();
            Location pastLoc = leadEntity(candLoc, cVel, -predTicks * 0.50, 1.85,
                    -predTicks * 0.36, 1.85);
            candBest = Math.min(candBest, segmentHitDist(
                    previous, dx, dy, dz, lenSq, pastLoc, hitRadius, verticalRadius));

            Location futureCand = leadEntity(candLoc, cVel, predTicks * 0.50, 2.65,
                    predTicks * 0.30, 1.80);
            candBest = Math.min(candBest, segmentHitDist(
                    current, fdx, fdy, fdz, futureLenSq, futureCand, hitRadius, verticalRadius));

            if (candBest < bestDist) {
                bestDist = candBest;
                bestTarget = cand;
            }
        }

        if (bestTarget != null) {
            bloodCrashHit(crasher, st, bestTarget);
        }
    }

    private static double segmentHitDist(Location segStart,
                                         double dx, double dy, double dz, double lenSq,
                                         Location point,
                                         double hitRadius, double verticalRadius) {
        double t = 0.0;
        if (lenSq > 0.000001) {
            double px = point.getX() - segStart.getX();
            double py = point.getY() - segStart.getY();
            double pz = point.getZ() - segStart.getZ();
            t = (px * dx + py * dy + pz * dz) / lenSq;
            if (t < 0.0) {
                t = 0.0;
            } else if (t > 1.0) {
                t = 1.0;
            }
        }
        double sx = segStart.getX() + dx * t;
        double sy = segStart.getY() + dy * t;
        double sz = segStart.getZ() + dz * t;
        double hDx = point.getX() - sx;
        double hDz = point.getZ() - sz;
        double hDist = Math.sqrt(hDx * hDx + hDz * hDz);
        double vDist = Math.abs(point.getY() - sy);
        return (hDist <= hitRadius && vDist <= verticalRadius) ? hDist : 999999.0;
    }

    private static Location leadLocation(Location base, Vector vel,
                                         double mult, double maxH, double maxY) {
        Vector h = new Vector(vel.getX(), 0, vel.getZ()).multiply(mult);
        if (h.length() > maxH) {
            h.normalize().multiply(maxH);
        }
        double y = Math.max(-maxY, Math.min(maxY, vel.getY() * mult));
        return base.clone().add(h.getX(), y, h.getZ());
    }

    private static Location leadEntity(Location base, Vector vel,
                                       double hMult, double maxH,
                                       double yMult, double maxY) {
        Vector h = new Vector(vel.getX(), 0, vel.getZ()).multiply(hMult);
        if (h.length() > maxH) {
            h.normalize().multiply(maxH);
        }
        double y = Math.max(-maxY, Math.min(maxY, vel.getY() * yMult));
        return base.clone().add(h.getX(), y, h.getZ());
    }

    private void bloodCrashHit(Player crasher, CrashState st, LivingEntity victim) {
        if (victim.isDead() || !victim.isValid() || victim instanceof ArmorStand
                || victim.equals(crasher)) {
            return;
        }
        if (victim instanceof Player tp && !HereticFeature.hereticCanAffect(crasher, tp)) {
            return;
        }

        UUID cid = crasher.getUniqueId();
        String cidStr = cid.toString();
        if (victim instanceof Player tp) {
            String existing = memberToGroup.get(tp.getUniqueId());
            if (cidStr.equals(existing)) {
                BloodLinkGroup grp = linkGroups.get(cidStr);
                if (grp != null) {
                    grp.timeRemaining = 30;
                }
            }
        }

        Location impact = victim.getLocation().clone().add(0, 0.7, 0);
        Location flameBase = victim.getLocation().clone().add(0, 0.2, 0);
        World w = victim.getWorld();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < 36; i++) {
            double rad = Math.toRadians(rng.nextDouble(0, 360));
            w.spawnParticle(Particle.SOUL_FIRE_FLAME,
                    flameBase.getX() + rng.nextDouble(-0.16, 0.16),
                    flameBase.getY() + rng.nextDouble(-0.12, 0.18),
                    flameBase.getZ() + rng.nextDouble(-0.16, 0.16),
                    0, Math.cos(rad), rng.nextDouble(0.15, 0.85), Math.sin(rad), 0.10);
        }

        Vector rev = horizontalUnit(crasher.getLocation().getDirection()).multiply(-1);
        st.reverseDir = rev;

        float pitch = (float) Math.max(0.8, 1.0 - st.crashHits * 0.05);
        w.playSound(impact, "minecraft:item.mace.smash_ground_heavy", 0.8f, pitch);

        if (victim instanceof Player tp) {
            registerLinkVictim(crasher, tp);
        }
        st.autoDamageLock = true;
        try {
            victim.damage(12.0, crasher); // Skript "damage {_victim} by 6" = 6 hearts = 12 HP
        } finally {
            st.autoDamageLock = false;
        }
        victim.setNoDamageTicks(0);

        Vector knockDir = st.hitDirection != null
                ? st.hitDirection.clone()
                : victim.getLocation().toVector()
                        .subtract(crasher.getLocation().toVector());
        knockDir.setY(0);
        if (knockDir.lengthSquared() < 0.000001) {
            knockDir = horizontalUnit(crasher.getLocation().getDirection());
        } else {
            knockDir.normalize();
        }
        Vector kb = new Vector(knockDir.getX() * 0.10, 0.18, knockDir.getZ() * 0.10);
        victim.setVelocity(kb);
        pendingKnockbacks.put(victim.getUniqueId(), new PendingKnockback(victim, kb));

        if (st.cooldownArmed) {
            if (!parent.isCooldown2(crasher)) {
                parent.setCooldown2(crasher, true, 0, 60);
                ActionBarsFeature.cooldownReset(crasher, 15);
            }
        } else {
            st.cooldownArmed = true;
        }

        st.crashHits++;
        st.crashTicks = 0;
        st.armed = false;
        st.phase = "recovery";
        st.phaseTicks = 12;
        st.hitRegain = true;
        st.finalRecovery = false;
        noFallTicks.put(cid, 40);
        st.gliding = false;
        crasher.setVelocity(new Vector(0, 0, 0));
        crasher.setGliding(false);
        crasher.setFallDistance(0f);
    }

    // ------------------------------------------------------------------
    // Launch droplet & ground-crack BlockDisplay visual system
    // ------------------------------------------------------------------

    private void startLaunchVisual(Player p, Location loc) {
        UUID id = p.getUniqueId();
        cleanupLaunchDisplays(id);

        LaunchVisualState lv = new LaunchVisualState();
        lv.yaw = loc.getYaw();
        lv.origin = loc.clone();
        lv.visualTicks = 54;
        launchVisuals.put(id, lv);
        launchVisualPlayers.add(id);

        CrashState st = crashStates.computeIfAbsent(id, k -> new CrashState());
        st.activationFxLoc = loc.clone();
        st.activationFxTick = 0;

        World w = loc.getWorld();
        for (int n = 0; n < 40; n++) {
            double rad = Math.toRadians(n * 9.0);
            w.spawnParticle(Particle.SOUL_FIRE_FLAME,
                    loc.getX() + 0.18 * Math.cos(rad),
                    loc.getY() + 0.05,
                    loc.getZ() + 0.18 * Math.sin(rad),
                    0, Math.cos(rad) * 0.40, 0, Math.sin(rad) * 0.40, 0.72);
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int n = 1; n <= 12; n++) {
            double rad = Math.toRadians(rng.nextDouble(0, 360));
            double spd = rng.nextDouble(0.48, 0.95);
            double vy = (n % 3 == 0)
                    ? rng.nextDouble(1.55, 1.95) : rng.nextDouble(0.95, 1.35);
            lv.droplets.add(new Droplet(n,
                    loc.getX(), loc.getY(), loc.getZ(),
                    Math.cos(rad) * spd, vy, Math.sin(rad) * spd));
        }

        Block ground = loc.getBlock().getRelative(0, -1, 0);
        for (int i = 0; i < 40; i++) {
            if (ground.getType().isSolid()) {
                break;
            }
            ground = ground.getRelative(0, -1, 0);
        }
        if (ground.getType().isSolid()) {
            lv.burstGround = ground.getLocation().clone().add(0.5, 1.0, 0.5);
            lv.burstStage = 1;
            lv.burstAge = 0;
        }
    }

    private void renderActivationFrame(CrashState st) {
        if (st.activationFxTick < 0 || st.activationFxLoc == null) {
            return;
        }
        int frame = st.activationFxTick;
        Location center = st.activationFxLoc;
        World w = center.getWorld();
        if (w == null) {
            st.activationFxTick = -1;
            st.activationFxLoc = null;
            return;
        }
        if (frame < 18) {
            double radius = Math.min(4.0, 0.18 + frame * 0.225);
            double mult = 0.34 + frame * 0.012;
            for (int n = 0; n < 40; n++) {
                double rad = Math.toRadians(n * 9.0 + frame * 2.2);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME,
                        center.getX() + radius * Math.cos(rad),
                        center.getY() + 0.05,
                        center.getZ() + radius * Math.sin(rad),
                        0, Math.cos(rad) * mult, 0, Math.sin(rad) * mult, 0.66);
            }
        }
        if (frame == 0) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            for (int i = 0; i < 266; i++) {
                double rad = Math.toRadians(rng.nextDouble(0, 360));
                double br = 4.0 * Math.sqrt(rng.nextDouble());
                w.spawnParticle(Particle.RAID_OMEN,
                        center.getX() + Math.cos(rad) * br,
                        center.getY() + rng.nextDouble(-0.55, 0.65),
                        center.getZ() + Math.sin(rad) * br,
                        1, 0, 0, 0, 0);
            }
        }
        st.activationFxTick++;
        if (st.activationFxTick >= 30) {
            st.activationFxTick = -1;
            st.activationFxLoc = null;
        }
    }

    private void tickLaunchVisuals() {
        if (launchVisualPlayers.isEmpty()) {
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (UUID id : new ArrayList<>(launchVisualPlayers)) {
            LaunchVisualState lv = launchVisuals.get(id);
            if (lv == null) {
                launchVisualPlayers.remove(id);
                continue;
            }
            Player p = Bukkit.getPlayer(id);

            if (lv.burstStage == 1 && lv.burstGround != null
                    && lv.burstGround.getWorld() != null) {
                double baseYaw = lv.yaw;
                World w = lv.burstGround.getWorld();
                for (int idx = 1; idx <= 32; idx++) {
                    double aDeg = baseYaw + idx * 137.508;
                    double rad = Math.toRadians(aDeg);
                    double radius = 0.30 + 1.35 * Math.sqrt((idx + 1.0) / 32.0);
                    Location probe = lv.burstGround.clone().add(
                            Math.cos(rad) * radius, 2.0, Math.sin(rad) * radius);
                    Block surf = probe.getBlock().getRelative(0, -1, 0);
                    for (int s = 0; s < 10; s++) {
                        if (surf.getType().isSolid()) {
                            break;
                        }
                        surf = surf.getRelative(0, -1, 0);
                    }
                    if (!surf.getType().isSolid()) {
                        continue;
                    }
                    String colKey = w.getName() + "-" + surf.getX() + "-" + surf.getZ();
                    if (activeCrackColumns.containsKey(colKey)
                            || !lv.seenColumns.add(colKey)) {
                        continue;
                    }
                    String typeName = surf.getType().name().toLowerCase(Locale.ROOT);
                    if (shouldSkipCrackBlock(typeName)) {
                        continue;
                    }
                    BlockData surfData = surf.getBlockData();
                    Location blockLoc = surf.getLocation();
                    Location spawnLoc = blockLoc.clone().add(0.1, 0.1, 0.1);

                    double shardYaw = ((aDeg + rng.nextDouble(-12, 12)) % 360.0 + 360.0) % 360.0;
                    if (shardYaw > 180.0) {
                        shardYaw -= 360.0;
                    }
                    float finalYaw = (float) shardYaw;
                    float finalTilt = (float) rng.nextDouble(-26, 26);
                    int axisChoice = rng.nextInt(1, 3);
                    Vector3f axisVec = axisChoice == 1
                            ? new Vector3f(1, 0, 0) : new Vector3f(0, 0, 1);

                    BlockDisplay shard = w.spawn(spawnLoc, BlockDisplay.class, bd -> {
                        bd.setPersistent(false);
                        bd.setBlock(surfData);
                        bd.setTransformation(new Transformation(
                                new Vector3f(-0.5f, -0.5f, -0.5f),
                                new Quaternionf().fromAxisAngleDeg(0, 1, 0, finalYaw),
                                new Vector3f(1f, 1f, 1f),
                                new Quaternionf().fromAxisAngleDeg(
                                        axisVec.x, axisVec.y, axisVec.z, finalTilt)));
                        bd.setInterpolationDuration(2);
                        bd.setInterpolationDelay(0);
                        bd.setViewRange(1.5f);
                    });
                    activeCrackColumns.put(colKey, id);
                    lv.shards.add(new CrackShard(shard, 1.0f, finalYaw,
                            finalTilt, axisChoice, blockLoc, surfData, colKey));
                }
                lv.burstStage = 2;
                lv.burstAge = 0;
            } else if (lv.burstStage == 2) {
                lv.burstAge++;
                if (lv.burstAge >= 40) {
                    lv.burstStage = 3;
                    lv.burstAge = 0;
                }
            } else if (lv.burstStage == 3) {
                lv.burstAge++;
                int sinkAge = lv.burstAge;
                if (sinkAge >= 35) {
                    cleanupLaunchDisplays(id);
                    lv.burstStage = 0;
                    if (lv.visualTicks <= 0) {
                        launchVisuals.remove(id);
                        launchVisualPlayers.remove(id);
                        continue;
                    }
                } else {
                    for (CrackShard cs : lv.shards) {
                        if (cs.entity.isDead() || !cs.entity.isValid()) {
                            continue;
                        }
                        float sinkYaw;
                        float sinkTilt;
                        float sinkDepth;
                        if (sinkAge <= 22) {
                            float prog = Math.min(1f, sinkAge / 22.0f);
                            float ease = prog * prog * (3f - 2f * prog);
                            sinkYaw = cs.startYaw * (1f - ease);
                            sinkTilt = cs.startTilt * (1f - ease);
                            sinkDepth = 0.2f * ease;
                        } else {
                            float prog = Math.min(1f, (sinkAge - 22) / 12.0f);
                            sinkYaw = 0f;
                            sinkTilt = 0f;
                            sinkDepth = 0.2f + prog * prog;
                        }
                        Vector3f axisVec = cs.axisChoice == 2
                                ? new Vector3f(0, 0, 1) : new Vector3f(1, 0, 0);
                        float s = cs.scale;
                        cs.entity.setTransformation(new Transformation(
                                new Vector3f(-s / 2f, -s / 2f - sinkDepth, -s / 2f),
                                new Quaternionf().fromAxisAngleDeg(0, 1, 0, sinkYaw),
                                new Vector3f(s, s, s),
                                new Quaternionf().fromAxisAngleDeg(
                                        axisVec.x, axisVec.y, axisVec.z, sinkTilt)));
                        cs.entity.setInterpolationDuration(2);
                        cs.entity.setInterpolationDelay(0);
                    }
                }
            }

            if (lv.visualTicks > 0) {
                if (lv.origin != null && lv.origin.getWorld() != null) {
                    World w = lv.origin.getWorld();
                    for (Droplet d : lv.droplets) {
                        d.age++;
                        drawDroplet(w, d.x, d.y, d.z, d.age, d.lane, d.vx, d.vy, d.vz);
                        d.x += d.vx;
                        d.y += d.vy;
                        d.z += d.vz;
                        d.vy -= 0.092;
                        d.vx *= 0.994;
                        d.vz *= 0.994;
                    }
                }
                lv.visualTicks--;
                if (lv.visualTicks <= 0) {
                    lv.droplets.clear();
                    lv.origin = null;
                    if (lv.burstStage == 0) {
                        launchVisuals.remove(id);
                        launchVisualPlayers.remove(id);
                    }
                }
            } else if (lv.burstStage == 0 || p == null) {
                if (lv.burstStage == 0) {
                    launchVisuals.remove(id);
                    launchVisualPlayers.remove(id);
                }
            }
        }
    }

    private static boolean shouldSkipCrackBlock(String typeName) {
        for (String tok : CRACK_SKIP_TOKENS) {
            if (typeName.contains(tok)) {
                return true;
            }
        }
        return false;
    }

    private static void drawDroplet(World w, double x, double y, double z,
                                    int frame, int lane,
                                    double vx, double vy, double vz) {
        double pulse = 1.0 + Math.sin(Math.toRadians(frame * 18.0 + lane * 27.0)) * 0.08;
        Particle.DustOptions dust1 = new Particle.DustOptions(Color.fromRGB(205, 0, 10), 1.0f);
        Particle.DustOptions dust2 = new Particle.DustOptions(Color.fromRGB(238, 0, 12), 1.0f);

        w.spawnParticle(Particle.BLOCK, x, y + 0.10 * pulse, z, 2, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.DUST, x, y + 0.10 * pulse, z, 1, 0, 0, 0, 0, dust1);
        w.spawnParticle(Particle.BLOCK, x + 0.40 * pulse, y + 0.16 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x - 0.40 * pulse, y + 0.16 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x + 0.54 * pulse, y + 0.01 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x - 0.54 * pulse, y + 0.01 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x + 0.34 * pulse, y - 0.05 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x - 0.34 * pulse, y - 0.05 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x, y, z, 3, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust2);
        w.spawnParticle(Particle.BLOCK, x + 0.29 * pulse, y - 0.20 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x - 0.29 * pulse, y - 0.20 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x + 0.12 * pulse, y - 0.30 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x - 0.12 * pulse, y - 0.30 * pulse, z, 1, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x, y - 0.40 * pulse, z, 3, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x - vx * 0.30, y - vy * 0.19, z - vz * 0.30, 2, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x - vx * 0.52, y - vy * 0.33, z - vz * 0.52, 2, 0, 0, 0, 0, REDSTONE_DATA);
        w.spawnParticle(Particle.BLOCK, x - vx * 0.78, y - vy * 0.49, z - vz * 0.78, 3, 0, 0, 0, 0, REDSTONE_DATA);
    }

    void cleanupLaunchDisplays(UUID id) {
        LaunchVisualState lv = launchVisuals.get(id);
        if (lv == null) {
            return;
        }
        for (CrackShard cs : lv.shards) {
            if (cs.blockLoc != null && cs.blockData != null
                    && cs.blockLoc.getBlock().getType().isAir()) {
                cs.blockLoc.getBlock().setBlockData(cs.blockData, false);
            }
            if (cs.columnKey != null) {
                activeCrackColumns.remove(cs.columnKey);
            }
            if (cs.entity != null && !cs.entity.isDead()) {
                cs.entity.remove();
            }
        }
        lv.shards.clear();
        lv.seenColumns.clear();
        lv.burstStage = 0;
        lv.burstAge = 0;
        lv.burstGround = null;
    }

    // ------------------------------------------------------------------
    // Cooldown reset & Blood Link group management
    // ------------------------------------------------------------------

    void startOriginalCooldown(Player p) {
        UUID id = p.getUniqueId();
        parent.setCooldown2(p, true, 0, 45);
        ActionBarsFeature.cooldownReset(p, 15);

        CrashState st = crashStates.computeIfAbsent(id, k -> new CrashState());
        st.linkState = memberToGroup.containsKey(id) ? "linked" : null;
        activeCasters.remove(id);
        launchVisualPlayers.remove(id);
        cleanupLaunchDisplays(id);
        launchVisuals.remove(id);

        st.linkLock = false;
        st.cooldownArmed = false;
        st.activationFxTick = -1;
        st.activationFxLoc = null;
        st.crashLock = false;
        st.crashActive = false;
        st.gliding = false;
        st.armed = false;
        st.phase = null;
        st.phaseTicks = 0;
        st.finalRecovery = false;
        st.hitRegain = false;
        st.reverseDir = null;
        st.hitDirection = null;
        st.crashHits = 0;
        st.launchGrace = false;
        st.launchGraceTicks = 0;
    }

    private void registerLinkVictim(Player crasher, Player victim) {
        if (victim.equals(crasher) || !HereticFeature.hereticCanAffect(crasher, victim)) {
            return;
        }
        String cid = crasher.getUniqueId().toString();
        UUID vid = victim.getUniqueId();
        String existing = memberToGroup.get(vid);

        if (cid.equals(existing)) {
            BloodLinkGroup grp = linkGroups.computeIfAbsent(cid,
                    k -> new BloodLinkGroup(cid, crasher.getUniqueId()));
            grp.timeRemaining = 30;
            grp.members.add(vid);
            crashStates.computeIfAbsent(vid, k -> new CrashState()).linkState = "linked";
            return;
        }
        if (existing != null) {
            return;
        }
        BloodLinkGroup grp = linkGroups.computeIfAbsent(cid,
                k -> new BloodLinkGroup(cid, crasher.getUniqueId()));
        grp.members.add(vid);
        memberToGroup.put(vid, cid);
        crashStates.computeIfAbsent(vid, k -> new CrashState()).linkState = "linked";
        parent.applyBleeding(victim, 2);
        parent.clearBleedFountain(victim);
        renderLinkNetwork(grp);
    }

    private void tickLinkGroups() {
        linkVisualTick++;
        if (linkGroups.isEmpty()) {
            return;
        }
        for (String cid : new ArrayList<>(linkGroups.keySet())) {
            BloodLinkGroup grp = linkGroups.get(cid);
            if (grp == null) {
                continue;
            }
            Player caster = Bukkit.getPlayer(grp.casterId);
            if (caster == null || !caster.isOnline()) {
                clearLinkGroup(cid, true);
                continue;
            }

            List<Player> valid = new ArrayList<>();
            Iterator<UUID> it = grp.members.iterator();
            while (it.hasNext()) {
                UUID mid = it.next();
                Player member = Bukkit.getPlayer(mid);
                if (member != null && member.isOnline()
                        && !member.getUniqueId().equals(grp.casterId)
                        && HereticFeature.hereticCanAffect(caster, member)) {
                    String cur = memberToGroup.get(mid);
                    if (cur == null || cid.equals(cur)) {
                        memberToGroup.put(mid, cid);
                        crashStates.computeIfAbsent(mid, k -> new CrashState())
                                .linkState = "linked";
                        valid.add(member);
                    }
                } else {
                    if (cid.equals(memberToGroup.get(mid))) {
                        memberToGroup.remove(mid);
                        CrashState ms = crashStates.get(mid);
                        if (ms != null) {
                            ms.linkState = null;
                        }
                        if (member != null) {
                            parent.clearBleeding(member);
                        }
                    }
                    it.remove();
                }
            }

            if (valid.isEmpty()) {
                clearLinkGroup(cid, false);
                continue;
            }

            if (linkVisualTick % 3 == 0) {
                renderLinkNetwork(grp);
            }
            if (linkVisualTick % 20 == 0) {
                grp.timeRemaining--;
                if (grp.timeRemaining <= 0) {
                    clearLinkGroup(cid, true);
                    continue;
                }
            }

            if (valid.size() > 1) {
                double sx = 0, sy = 0, sz = 0;
                for (Player m : valid) {
                    Location l = m.getLocation();
                    sx += l.getX();
                    sy += l.getY();
                    sz += l.getZ();
                }
                Location center = new Location(valid.get(0).getWorld(),
                        sx / valid.size(), sy / valid.size(), sz / valid.size());
                for (Player m : valid) {
                    if (m.getWorld() == center.getWorld()
                            && m.getLocation().distance(center) > 14.0) {
                        Vector pull = center.toVector()
                                .subtract(m.getLocation().toVector());
                        if (pull.length() > 0.001) {
                            pull.normalize().multiply(0.25);
                            m.setVelocity(m.getVelocity().add(pull));
                        }
                    }
                }
            }
        }
    }

    private void renderLinkNetwork(BloodLinkGroup grp) {
        List<Player> online = new ArrayList<>();
        for (UUID mid : grp.members) {
            Player p = Bukkit.getPlayer(mid);
            if (p != null && p.isOnline()) {
                online.add(p);
            }
        }
        int n = online.size();
        if (n < 2) {
            return;
        }
        for (int i = 0; i < n - 1; i++) {
            Player a = online.get(i);
            for (int j = i + 1; j < n; j++) {
                Player b = online.get(j);
                if (a.getWorld() == b.getWorld()) {
                    renderLinkSegment(a.getLocation().clone().add(0, 0.78, 0),
                            b.getLocation().clone().add(0, 0.78, 0));
                }
            }
        }
    }

    private static void renderLinkSegment(Location start, Location end) {
        if (start.getWorld() != end.getWorld()) {
            return;
        }
        double origDist = start.distance(end);
        if (origDist <= 0.04) {
            return;
        }
        Vector dir = end.toVector().subtract(start.toVector());
        if (dir.length() <= 0.001) {
            return;
        }
        dir.normalize();
        double inset = origDist < 1.0 ? origDist * 0.08 : 0.22;
        Location from = start.clone().add(dir.clone().multiply(inset));
        Location to = end.clone().subtract(dir.clone().multiply(inset));
        double dist = origDist - 2.0 * inset;
        if (dist < 0.04) {
            from = start;
            to = end;
            dist = origDist;
        }
        double dx = to.getX() - from.getX();
        double dy = (to.getY() - from.getY()) * 0.68;
        double dz = to.getZ() - from.getZ();
        int steps = Math.max(2, Math.min(40, (int) Math.round(dist * 5.0)));
        World w = from.getWorld();
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(76, 0, 0), 1.1f);
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (steps + 1);
            w.spawnParticle(Particle.DUST,
                    from.getX() + dx * t,
                    from.getY() + dy * t - 0.18,
                    from.getZ() + dz * t,
                    1, 0, 0, 0, 0, dust);
        }
    }

    void clearLinkGroup(String groupId, boolean applyCooldown) {
        BloodLinkGroup grp = linkGroups.remove(groupId);
        if (grp == null) {
            return;
        }
        for (UUID mid : new ArrayList<>(grp.members)) {
            if (groupId.equals(memberToGroup.get(mid))) {
                Player m = Bukkit.getPlayer(mid);
                if (applyCooldown && m != null && m.isOnline()) {
                    startOriginalCooldown(m);
                }
                memberToGroup.remove(mid);
                CrashState st = crashStates.get(mid);
                if (st != null) {
                    st.linkState = null;
                    st.linkLock = false;
                }
                reflectionLocks.remove(mid);
            }
        }
    }

    /** Shared damage + knockback reflection for linked victims. */
    void reflectDamage(Player sourceVictim, double actualDamage) {
        UUID vid = sourceVictim.getUniqueId();
        if (reflectionLocks.contains(vid) || actualDamage <= 0) {
            return;
        }
        String groupId = memberToGroup.get(vid);
        if (groupId == null) {
            return;
        }
        BloodLinkGroup grp = linkGroups.get(groupId);
        if (grp == null) {
            return;
        }
        Player caster = Bukkit.getPlayer(grp.casterId);
        if (caster != null && !HereticFeature.hereticCanAffect(caster, sourceVictim)) {
            return;
        }

        Vector velBefore = sourceVictim.getVelocity().clone();
        List<Player> linked = new ArrayList<>();
        for (UUID mid : grp.members) {
            if (mid.equals(vid)) {
                continue;
            }
            Player m = Bukkit.getPlayer(mid);
            if (m != null && m.isOnline() && !m.isDead() && m.isValid()) {
                reflectionLocks.add(mid);
                linked.add(m);
            }
        }
        for (Player m : linked) {
            try {
                m.damage(actualDamage);
            } finally {
                reflectionLocks.remove(m.getUniqueId());
            }
        }
        sourceVictim.getWorld().playSound(sourceVictim.getLocation(),
                "entity.player.hurt", 1.0f, 1.0f);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!sourceVictim.isOnline() || sourceVictim.isDead()) {
                return;
            }
            Vector delta = sourceVictim.getVelocity().clone().subtract(velBefore);
            if (delta.length() > 0.12) {
                if (!Bliss.isOnGround(sourceVictim)) {
                    delta.setY(delta.getY() + 0.08);
                }
                for (Player m : linked) {
                    if (m.isOnline() && !m.isDead() && m.isValid()) {
                        m.setVelocity(m.getVelocity().add(delta));
                    }
                }
            }
        }, 1L);
    }

    // ------------------------------------------------------------------
    // Quit / Death / Disable cleanup
    // ------------------------------------------------------------------

    void handleQuitOrDeath(Player p, boolean isDeath) {
        UUID id = p.getUniqueId();
        if (isDeath) {
            p.setGliding(false);
        }
        activeCasters.remove(id);
        launchVisualPlayers.remove(id);
        cleanupLaunchDisplays(id);
        launchVisuals.remove(id);
        reflectionLocks.remove(id);
        noFallTicks.remove(id);
        crashStates.remove(id);

        String memberGrp = memberToGroup.remove(id);
        if (memberGrp != null) {
            BloodLinkGroup grp = linkGroups.get(memberGrp);
            if (grp != null) {
                grp.members.remove(id);
                if (grp.members.size() < 2) {
                    clearLinkGroup(memberGrp, true);
                }
            }
        }
        if (linkGroups.containsKey(id.toString())) {
            clearLinkGroup(id.toString(), true);
        }
    }

    void cleanupAll() {
        for (UUID id : new ArrayList<>(launchVisuals.keySet())) {
            cleanupLaunchDisplays(id);
        }
        launchVisuals.clear();
        launchVisualPlayers.clear();
        activeCrackColumns.clear();
        activeCasters.clear();
        crashStates.clear();
        linkGroups.clear();
        memberToGroup.clear();
        reflectionLocks.clear();
        noFallTicks.clear();
        pendingKnockbacks.clear();
    }

    // ------------------------------------------------------------------
    // Math & data structures
    // ------------------------------------------------------------------

    static Vector horizontalUnit(Vector dir) {
        Vector v = dir.clone().setY(0);
        if (v.lengthSquared() < 0.0001) {
            return new Vector(0, 0, 1);
        }
        return v.normalize();
    }

    static Vector unitOrZ(Vector dir) {
        Vector v = dir.clone();
        if (v.lengthSquared() < 0.0001) {
            return new Vector(0, 0, 1);
        }
        return v.normalize();
    }

    private static final class CrashState {
        String linkState;
        boolean linkLock;
        boolean crashLock;
        boolean cooldownArmed;
        boolean crashActive;
        boolean gliding;
        boolean armed;
        boolean autoDamageLock;
        boolean hitRegain;
        boolean finalRecovery;
        boolean launchGrace;
        int launchGraceTicks;
        int crashTicks;
        int crashHits;
        int finalHoldTicks;
        String phase;
        int phaseTicks;
        double peakY;
        Location previousLoc;
        Vector reverseDir;
        Vector hitDirection;
        Location activationFxLoc;
        int activationFxTick = -1;
    }

    private static final class LaunchVisualState {
        double yaw;
        Location origin;
        int visualTicks;
        final List<Droplet> droplets = new ArrayList<>();
        Location burstGround;
        int burstStage;
        int burstAge;
        final List<CrackShard> shards = new ArrayList<>();
        final Set<String> seenColumns = new HashSet<>();
    }

    private static final class Droplet {
        final int lane;
        double x, y, z, vx, vy, vz;
        int age;

        Droplet(int lane, double x, double y, double z,
                double vx, double vy, double vz) {
            this.lane = lane;
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
        }
    }

    private record CrackShard(
            BlockDisplay entity, float scale, float startYaw, float startTilt,
            int axisChoice, Location blockLoc, BlockData blockData,
            String columnKey) {}

    private record PendingKnockback(LivingEntity entity, Vector velocity) {}

    private static final class BloodLinkGroup {
        final String id;
        final UUID casterId;
        final Set<UUID> members = new HashSet<>();
        int timeRemaining = 30;

        BloodLinkGroup(String id, UUID casterId) {
            this.id = id;
            this.casterId = casterId;
        }
    }
}
