package com.blissmp.features.mythical.auratus;

import com.blissmp.features.mythical.auratus.AuratusState.PlayerState;
import com.blissmp.features.gems.speed.SpeedGemFeature;
import com.blissmp.utils.Bliss;
import com.blissmp.managers.Vars;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WindCharge;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static com.blissmp.features.mythical.auratus.AuratusState.*;

/**
 * Auratus Twin Shield &amp; Parry, Wind Charge deflection, Sky Cross combo,
 * Hang Sequence combo, and Branched Chain converted 1:1 from
 * {@code Mythical/auratus.sk}.
 */
public final class AuratusShieldCross {

    private final AuratusState s;
    private AuratusChainEngine chains;

    public AuratusShieldCross(AuratusState s) {
        this.s = s;
    }

    public void setChains(AuratusChainEngine chains) {
        this.chains = chains;
    }

    // ==================================================================
    // Shield cleanup & Parry resolution
    // ==================================================================

    public void removeShieldCarrier(Player p) {
        PlayerState st = s.state(p);
        if (st.shield1 != null) {
            if (alive(st.shield1)) {
                st.shield1.setItemStack(null);
                st.shield1.remove();
            }
            st.shield1 = null;
        }
        if (st.shield2 != null) {
            if (alive(st.shield2)) {
                st.shield2.setItemStack(null);
                st.shield2.remove();
            }
            st.shield2 = null;
        }
        if (st.shieldCarrier != null) {
            if (alive(st.shieldCarrier)) {
                st.shieldCarrier.remove();
            }
            st.shieldCarrier = null;
        }
        st.shield2InitialLoc = null;
        st.shieldSpawnLoc = null;
    }

    public boolean handleShieldParry(Player p) {
        PlayerState st = s.state(p);
        boolean perfectParry = false;
        if (AuratusCombatMath.withinOneTick(Bukkit.getCurrentTick(), st.shieldStartTick)) {
            if (alive(st.shield1) || alive(st.shield2)) {
                perfectParry = true;
            }
        }
        if (perfectParry) {
            st.perfectParry = true;
            st.perfectParryAtMs = nowMs();
            playSound(p.getLocation(), "block.amethyst_cluster.break", 1.35f, 1.5f);
            playSound(p.getLocation(), "block.amethyst_block.chime", 1.0f, 2.0f);
        }
        boolean comboParry = st.comboParryState || st.sneakCrossPending;
        if (comboParry) {
            st.comboShieldParried = true;
            st.comboParryState = false;
            st.sneakCrossPending = false;
            st.crossForcedRiseStart = null;
        }
        if (alive(st.shield1)) {
            Location breakLoc = alive(st.shieldCarrier) ? st.shieldCarrier.getLocation() : st.shield1.getLocation();
            whiteFlash(breakLoc);
            st.shield1.remove();
            removeShieldCarrier(p);
            st.shield1Direction = null;
            st.shield1Distance = 0;
            st.shield1Velocity = 0;
            st.shield1AgeTicks = 0;
            st.shieldWindHit.clear();
            s.setParryActive(p, false);
            st.shieldOriginalStartMs = 0L;
            applyParryCooldown(p, perfectParry, comboParry);
            return true;
        }

        removeShieldCarrier(p);
        st.shield1Direction = null;
        st.shield1Distance = 0;
        st.shield1Velocity = 0;
        st.shield1AgeTicks = 0;

        boolean secondArmed = st.shield2AgeTicks >= 0 || alive(st.shield2);
        if (secondArmed) {
            if (alive(st.shield2)) {
                whiteFlash(st.shield2.getLocation());
                st.shield2.remove();
            } else {
                playSound(p.getLocation(), "block.amethyst_cluster.break", 1.35f, 1.5f);
            }
            st.shield2 = null;
            st.shield2InitialLoc = null;
            st.shield2AgeTicks = -1;
            st.shield2Distance = 0;
            st.shield2Velocity = 0;
            st.shieldWindHit.clear();
            s.setParryActive(p, false);
            st.shieldOriginalStartMs = 0L;
            applyParryCooldown(p, perfectParry, comboParry);
            return true;
        }

        s.setParryActive(p, false);
        st.shieldOriginalStartMs = 0L;
        if (comboParry) {
            s.setCooldown(p, 2, 0);
            p.setCooldown(Material.SHIELD, 0);
        }
        return false;
    }

    private void applyParryCooldown(Player p, boolean perfectParry, boolean comboParry) {
        if (perfectParry) {
            s.setCooldown(p, 2, 0);
            p.setCooldown(Material.SHIELD, 0);
        }
        if (comboParry) {
            s.setCooldown(p, 2, 0);
            p.setCooldown(Material.SHIELD, 0);
        }
    }

    // ==================================================================
    // Right-click Twin Shield launch
    // ==================================================================

    public void castTwinShield(Player player) {
        PlayerState st = s.state(player);
        if (st.shieldChainComboRunning || alive(st.shield1) || alive(st.shield2)) {
            return;
        }
        if (!s.cooldownReady(player, 2)) {
            return;
        }
        st.perfectParry = false;
        st.perfectParryAtMs = 0L;
        st.crossShieldCleanupDeferred = false;
        st.lastRightClickMs = nowMs();
        st.branchWindowAtMs = nowMs();
        st.comboShieldParried = false;

        s.setParryActive(player, true);
        if (player.isSneaking()) {
            st.comboParryState = true;
            s.holdComboParryCooldown(player);
        } else {
            st.comboParryState = false;
            double cooldown = AuratusCombatMath.cooldownSeconds(
                    Vars.get("bcfg::auratus::cd-AuratusParry-1"), 20);
            s.setCooldown(player, 2, cooldown);
        }
        st.parryNoFallAtMs = nowMs();
        playSound(player.getLocation(), "block.amethyst_block.place", 2.0f, 2.0f);
        playSound(player.getLocation(), "block.amethyst_block.chime", 2.0f, 0.5f);
        playSound(player.getLocation(), "haul_gem_push", 1.5f, 1.0f);
        cutWebs(player.getLocation());

        Location initialLoc = player.getLocation().clone().add(0, 1.60, 0);
        st.shieldSpawnLoc = initialLoc.clone();
        st.sneakCrossPending = player.isSneaking();

        ItemDisplay shield1 = spawnTaggedDisplay(initialLoc);
        setDisplayModel(shield1, 6);
        shield1.setBrightness(new Display.Brightness(15, 15));
        setDisplayTransform(shield1, new Vector3f(0, 0, 0), new Vector3f(3.85f, 3.85f, 3.85f));
        shield1.setTeleportDuration(2);
        shield1.setInterpolationDuration(2);
        st.shield1 = shield1;

        ItemDisplay shield2 = spawnTaggedDisplay(initialLoc);
        setDisplayModel(shield2, 5);
        shield2.setBrightness(new Display.Brightness(15, 15));
        setDisplayTransform(shield2, new Vector3f(0, 0, 0), new Vector3f(3.85f, 3.85f, 3.85f));
        shield2.setTeleportDuration(2);
        shield2.setInterpolationDuration(2);
        st.shield2 = shield2;
        st.shield2InitialLoc = initialLoc.clone();

        Vector dir = safeDir(player.getLocation().getDirection());
        st.shield1Direction = dir.clone();
        st.shieldOriginalStartMs = nowMs();
        st.shieldStartTick = Bukkit.getCurrentTick();
        if (AuratusCombatMath.withinOneTick(st.shieldStartTick, st.lastDamageTick)) {
            st.perfectParry = true;
            st.perfectParryAtMs = nowMs();
            player.setCooldown(Material.SHIELD, 0);
            s.setCooldown(player, 2, 0);
            playSound(player.getLocation(), "block.amethyst_cluster.break", 1.35f, 1.5f);
            playSound(player.getLocation(), "block.amethyst_block.chime", 1.0f, 2.0f);
        }
        parryLift(player);
        st.shield1Distance = 0.48;
        st.shield1Velocity = 0.12;
        st.shield1AgeTicks = 0;
        st.shield2Distance = 0.48;
        st.shield2Velocity = 0.28;
        st.shield2AgeTicks = 0;

        shield1.teleport(initialLoc);
        shield2.teleport(initialLoc);
        st.shieldBranchOrigin = initialLoc.clone();
        whiteFlash(player.getEyeLocation());

        final Vector moveVec = dir.clone();
        final float initYaw = initialLoc.getYaw();
        final float initPitch = initialLoc.getPitch();
        final int[] age = {0};
        final BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            // A reset or a newer cast owns the state now; do not clean it up.
            if (st.shield1 != shield1) {
                holder[0].cancel();
                return;
            }
            if (!player.isOnline() || !alive(st.shield1)) {
                holder[0].cancel();
                finishShieldLoop(player);
                return;
            }
            if (st.comboParryState) {
                if (st.parryActive) {
                    s.holdComboParryCooldown(player);
                } else {
                    st.comboParryState = false;
                }
            }
            age[0]++;
            st.shield1AgeTicks = age[0];
            st.shield1Velocity = 0.12;
            st.shield1Distance += st.shield1Velocity;
            Location shieldLoc = initialLoc.clone().add(moveVec.clone().multiply(st.shield1Distance));
            shieldLoc.setYaw(initYaw);
            shieldLoc.setPitch(initPitch);
            st.shield1.teleport(shieldLoc);
            st.shield1.setRotation(initYaw, initPitch);

            Location shield2Loc = shieldLoc;
            if (alive(st.shield2)) {
                st.shield2AgeTicks++;
                st.shield2Velocity = st.shield2AgeTicks <= 4 ? 0.28 : 0.12;
                st.shield2Distance += st.shield2Velocity;
                shield2Loc = initialLoc.clone().add(moveVec.clone().multiply(st.shield2Distance));
                shield2Loc.setYaw(initYaw);
                shield2Loc.setPitch(initPitch);
                st.shield2.setTeleportDuration(1);
                st.shield2.setInterpolationDuration(2);
                st.shield2.teleport(shield2Loc);
                st.shield2.setRotation(initYaw, initPitch);
            }

            // Tracked WindCharge interception -> reverse recoil launch
            if (checkWindCharges(player, st, shieldLoc, shield2Loc, moveVec)) {
                holder[0].cancel();
                finishShieldLoop(player);
                return;
            }

            // Reeling victim shield-intercept -> Hang Combo preparation
            if (s.specialAbilityReady(player)) {
                checkHangShieldIntercept(player, st, shieldLoc, shield2Loc);
            }

            // Ambient shield sparks
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            World w = shieldLoc.getWorld();
            if (w != null) {
                for (int i = 0; i < 3; i++) {
                    double a1 = Math.toRadians(rng.nextDouble(0, 360));
                    double r1 = rng.nextDouble(1.10, 2.60);
                    w.spawnParticle(Particle.FIREWORK,
                            shieldLoc.getX() + Math.cos(a1) * r1,
                            shieldLoc.getY() + rng.nextDouble(-1.10, 1.60),
                            shieldLoc.getZ() + Math.sin(a1) * r1,
                            1, 0, 0, 0, 0, null, true);
                }

                double a2 = Math.toRadians(rng.nextDouble(0, 360));
                double r2 = rng.nextDouble(3.20, 4.80);
                w.spawnParticle(Particle.CRIT,
                        shieldLoc.getX() + Math.cos(a2) * r2,
                        shieldLoc.getY() + rng.nextDouble(-2.50, 2.50),
                        shieldLoc.getZ() + Math.sin(a2) * r2,
                        1, 0, 0, 0, 0.018, null, true);
            }

            // Sneak Cross Combo trigger at tick 20
            if (st.sneakCrossPending) {
                if (age[0] >= 20 && s.specialAbilityReady(player)) {
                    st.crossShieldCleanupDeferred = true;
                    st.crossForcedRiseStart = shieldLoc.clone();
                    whiteFlash(shieldLoc);
                    playSound(shieldLoc, "block.amethyst_block.break", 1.0f, 2.0f);
                    st.sneakCrossPending = false;
                    holder[0].cancel();
                    crossComboSequence(player);
                    finishShieldLoop(player);
                    return;
                }
            } else if (age[0] >= 20) {
                playSound(player.getLocation(), "block.amethyst_cluster.break", 1.35f, 1.5f);
                if (alive(st.shield1)) {
                    st.shield1.setItemStack(null);
                    st.shield1.remove();
                }
                st.shield1 = null;
                st.shieldSpawnLoc = null;
                st.shield1Distance = 0;
                st.shield1Velocity = 0;
                st.shield1AgeTicks = 0;
                st.shield1Direction = null;
                holder[0].cancel();
                finishShieldLoop(player);
            }
        }, 0L, 1L);
    }

    /** Lift nearby targets struck by this player's chain in the last five seconds. */
    private void parryLift(Player player) {
        Location origin = player.getLocation();
        double damage = Vars.getDouble("bcfg::auratus::dmg-AuratusParryLift-1", 4);
        if (!Double.isFinite(damage) || damage < 0) damage = 4;
        for (Entity entity : player.getNearbyEntities(4, 4, 4)) {
            if (!(entity instanceof LivingEntity target) || target instanceof ArmorStand || !alive(target)) continue;
            AuratusState.RecentChainHit hit = s.recentChainHits.get(target.getUniqueId());
            if (hit == null || !AuratusCombatMath.liftEligible(hit.owner().equals(player.getUniqueId()),
                    target instanceof Player other && Bliss.isTrusted(player, other),
                    origin.distanceSquared(target.getLocation()), nowMs(), hit.atMillis())) continue;
            s.recentChainHits.remove(target.getUniqueId(), hit);
            target.setVelocity(new Vector(0, 1.4, 0));
            // Existing absorption-aware damage helper; full TDamage attribution and
            // iframe behavior still require a shared implementation.
            s.slamDamageFlag.add(target.getUniqueId());
            try {
                slamTrueDamage(target, damage);
            } finally {
                s.slamDamageFlag.remove(target.getUniqueId());
            }
            playSound(target.getLocation(), "block.chain.break", 1.0f, 0.6f);
            target.getWorld().spawnParticle(Particle.DUST, target.getLocation(), 30,
                    0.4, 0.8, 0.4, 0, new Particle.DustOptions(Color.fromRGB(250, 249, 198), 1.4f), true);
        }
    }

    private boolean checkWindCharges(Player player, PlayerState st,
                                  Location shieldLoc, Location shield2Loc, Vector moveVec) {
        Set<WindCharge> charges = s.windChargesByOwner.get(player.getUniqueId());
        if (charges == null || charges.isEmpty()) {
            return false;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Iterator<WindCharge> it = charges.iterator();
        while (it.hasNext()) {
            WindCharge wc = it.next();
            UUID cid = wc.getUniqueId();
            if (!alive(wc)) {
                s.windChargeOwner.remove(cid);
                it.remove();
                continue;
            }
            if (!player.getUniqueId().equals(s.windChargeOwner.get(cid))) {
                continue;
            }
            if (!wc.getWorld().equals(shieldLoc.getWorld())) {
                continue;
            }
            double d1 = wc.getLocation().distance(shieldLoc);
            if (d1 > 4.1) {
                continue;
            }
            double bestDist = d1;
            Location bestLoc = shieldLoc;
            if (alive(st.shield2) && Bliss.sameWorld(wc.getLocation(), shield2Loc)) {
                double d2 = wc.getLocation().distance(shield2Loc);
                if (d2 < bestDist) {
                    bestDist = d2;
                    bestLoc = shield2Loc;
                }
            }
            if (bestDist <= 1.67 && st.shieldWindHit.add(cid)) {
                s.windChargeOwner.remove(cid);
                it.remove();
                playSound(player.getLocation(), "entity.zombie.attack_iron_door", 2.0f, 1.5f);
                whiteFlash(bestLoc);
                World w = bestLoc.getWorld();
                if (w != null) {
                    for (int k = 0; k < 16; k++) {
                        w.spawnParticle(Particle.FIREWORK,
                                bestLoc.getX() + rng.nextDouble(-0.62, 0.62),
                                bestLoc.getY() + rng.nextDouble(-0.35, 0.85),
                                bestLoc.getZ() + rng.nextDouble(-0.62, 0.62),
                                1, 0, 0, 0, 0.035, null, true);
                    }
                }
                double push = Vars.getDouble("bcfg::auratus::parry-wind-push", 1.45);
                double max = Vars.getDouble("bcfg::auratus::parry-wind-max", 3.77);
                if (!Double.isFinite(push)) push = 1.45;
                if (!Double.isFinite(max) || max <= 0) max = 3.77;
                Vector impulse = moveVec.clone().multiply(-push);
                Vector incoming = wc.getVelocity();
                if (incoming.length() > 0.01) {
                    impulse.add(incoming.clone().normalize().multiply(-0.45));
                }
                impulse.add(new Vector(
                        rng.nextDouble(-0.12, 0.12),
                        rng.nextDouble(-0.10, 0.16),
                        rng.nextDouble(-0.12, 0.12)));
                if (impulse.length() > max) impulse.normalize().multiply(max);
                player.setVelocity(impulse);
                player.setFallDistance(0);
                st.parryNoFallAtMs = nowMs();
                wc.remove();
                s.setParryActive(player, false);
                return true;
            }
        }
        return false;
    }

    private void checkHangShieldIntercept(Player player, PlayerState st,
                                          Location shieldLoc, Location shield2Loc) {
        for (LivingEntity victim : new ArrayList<>(st.hangComboTargets)) {
            if (!alive(victim)) {
                continue;
            }
            UUID vid = victim.getUniqueId();
            if (!st.hangComboVictimReeling.contains(vid) || st.hangComboShieldVictimHit.contains(vid)) {
                continue;
            }
            Location body = victim.getLocation().clone().add(0, 0.9, 0);
            if (!body.getWorld().equals(shieldLoc.getWorld())) {
                continue;
            }
            Location hitLoc = shieldLoc;
            double dist = body.distance(shieldLoc);
            if (alive(st.shield2)) {
                double d2 = body.distance(shield2Loc);
                if (d2 < dist) {
                    dist = d2;
                    hitLoc = shield2Loc;
                }
            }
            if (dist <= 2.6) {
                st.hangComboShieldVictimHit.add(vid);
                st.hangComboVictimReeled.add(vid);
                st.hangComboVictimReeling.remove(vid);
                st.hangComboHookTarget = victim;
                st.hangComboVictimHitLoc.put(vid, hitLoc.clone());
                st.hangComboShieldHitLoc = hitLoc.clone();
                Vector push = victim.getLocation().toVector().subtract(hitLoc.toVector());
                push.setY(0);
                if (push.length() > 0.001) {
                    push.normalize().multiply(1.65).setY(0.28);
                    victim.setVelocity(push);
                } else {
                    victim.setVelocity(new Vector(0, 0.28, 0));
                }
                playSound(hitLoc, "entity.zombie.attack_iron_door", 2.0f, 1.5f);
                whiteFlash(hitLoc);
            } else {
                Vector toward = hitLoc.toVector().subtract(body.toVector());
                if (toward.length() > 0.001) {
                    toward.normalize();
                    double pullSpeed = Math.min(2.05, 1.12 + dist * 0.032);
                    Vector vel = victim.getVelocity().multiply(0.22)
                            .add(toward.multiply(pullSpeed * 0.78));
                    if (victim instanceof Player vp) {
                        pullPlayerToward(vp, hitLoc, 1.12);
                    } else {
                        victim.setVelocity(vel);
                    }
                }
            }
        }
    }

    private void finishShieldLoop(Player player) {
        PlayerState st = s.state(player);
        if (st.comboParryState) {
            st.comboParryState = false;
            if (!st.comboShieldParried) {
                s.setCooldown(player, 2, 10);
            }
        }
        st.comboShieldParried = false;
        if (st.crossShieldCleanupDeferred) {
            st.crossShieldCleanupDeferred = false;
        } else {
            removeShieldCarrier(player);
        }
        st.sneakCrossPending = false;
        st.shield1Distance = 0;
        st.shield1Velocity = 0;
        st.shield1AgeTicks = 0;
        st.shield2AgeTicks = -1;
        st.shield2InitialLoc = null;
        st.shield2Distance = 0;
        st.shield2Velocity = 0;
        st.shield1Direction = null;
        st.shieldWindHit.clear();
        st.shieldOriginalStartMs = 0L;
        st.shieldStartTick = -1;
        s.setParryActive(player, false);
    }

    // ==================================================================
    // Sky Cross Combo & Hitbox
    // ==================================================================

    public void clearCrossHitbox(String ownerKey) {
        List<Location> blocks = s.crossHitboxBlocks.remove(ownerKey);
        if (blocks != null) {
            for (Location loc : blocks) {
                if (loc.getWorld() != null && loc.getBlock().getType() == Material.BARRIER) {
                    loc.getBlock().setType(Material.AIR);
                }
            }
        }
    }

    public void placeCrossHitbox(Player p, Location center) {
        String id = p.getUniqueId().toString();
        clearCrossHitbox(id);
        if (center == null || center.getWorld() == null) {
            return;
        }
        Location base = center.getBlock().getLocation();
        if (!base.getBlock().getType().isAir()) {
            base.add(0, 1, 0);
        }
        List<Location> placed = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Location bl = base.clone().add(dx, 0, dz);
                if (bl.getBlock().getType().isAir()) {
                    bl.getBlock().setType(Material.BARRIER);
                    placed.add(bl);
                }
            }
        }
        if (!placed.isEmpty()) {
            s.crossHitboxBlocks.put(id, placed);
        }
    }

    public boolean isOwnCrossHit(Player p, Location l) {
        Location center = s.state(p).skyCross;
        if (center == null || l == null || center.getWorld() == null || !center.getWorld().equals(l.getWorld())) {
            return false;
        }
        if (l.distance(center) <= 1.60) {
            return true;
        }
        double yawRad = Math.toRadians(center.getYaw());
        double sideX = Math.cos(yawRad);
        double sideZ = Math.sin(yawRad);
        double sideLen = Math.hypot(sideX, sideZ);
        if (sideLen <= 0.001) {
            sideX = 1;
            sideZ = 0;
        } else {
            sideX /= sideLen;
            sideZ /= sideLen;
        }
        double dx = l.getX() - center.getX();
        double dz = l.getZ() - center.getZ();
        double alongAbs = Math.abs(dx * sideX + dz * sideZ);
        double offAbs = Math.abs(-dx * sideZ + dz * sideX);
        double dy = l.getY() - center.getY();
        if (offAbs <= 1.22) {
            if (alongAbs <= 1.22 && dy >= -3.9 && dy <= 4.3) {
                return true;
            }
            if (alongAbs <= 2.60 && dy >= 0.95 && dy <= 2.75) {
                return true;
            }
            if (alongAbs <= 2.35 && dy >= 2.45 && dy <= 5.25) {
                return true;
            }
        }
        return false;
    }

    public Location findOwnCrossAnchor(Player p, Location fallback) {
        Location center = s.state(p).skyCross;
        return center != null ? center.clone() : fallback;
    }

    public void crossComboSequence(Player caster) {
        if (!s.specialAbilityReady(caster)) {
            return;
        }
        PlayerState st = s.state(caster);
        st.comboParryState = false;
        s.setCooldown(caster, 2, st.comboShieldParried ? 0 : 10);

        Location riseStart = st.crossForcedRiseStart;
        st.crossForcedRiseStart = null;
        if (riseStart == null && alive(st.shield1)) {
            riseStart = alive(st.shieldCarrier) ? st.shieldCarrier.getLocation() : st.shield1.getLocation();
        }
        if (riseStart == null && alive(st.shield2)) {
            riseStart = st.shield2.getLocation();
        }
        if (riseStart == null) {
            Vector fwd = st.shield1Direction != null ? st.shield1Direction
                    : (st.chainInitialDirection != null ? st.chainInitialDirection : caster.getLocation().getDirection());
            fwd = safeDir(fwd);
            riseStart = caster.getLocation().clone().add(0, 1.0, 0).add(fwd.multiply(6.28));
        }

        if (alive(st.shield1)) {
            playSound(st.shield1.getLocation(), "block.amethyst_block.break", 1.0f, 1.5f);
            st.shield1.remove();
        }
        if (alive(st.shield2)) {
            playSound(st.shield2.getLocation(), "block.amethyst_block.break", 1.0f, 1.5f);
            st.shield2.remove();
        }
        removeShieldCarrier(caster);
        st.shield2AgeTicks = -1;
        st.shield2Distance = 0;
        st.shield2Velocity = 0;
        s.setParryActive(caster, false);

        playSound(caster.getLocation(), "block.amethyst_block.break", 1.0f, 2.0f);
        Location crossTarget = riseStart.clone().add(0, 30, 0);
        st.skyCross = crossTarget.clone();
        placeCrossHitbox(caster, crossTarget);

        s.setSpecialAbilityCooldown(caster, 20);

        st.crossPhase = "cross";
        st.crossSkyLoc = crossTarget.clone();
        st.crossRiseStart = riseStart.clone();
        st.crossTick = 0;
        s.updateTickPlayer(caster);
        crossStep(caster);
    }

    public void crossStep(Player p) {
        PlayerState st = s.state(p);
        String id = p.getUniqueId().toString();
        if ("rise".equals(st.crossPhase)) {
            st.crossPhase = "cross";
            st.crossTick = 0;
        }
        if (!"cross".equals(st.crossPhase)) {
            return;
        }
        if (st.skyCross == null) {
            clearCrossHitbox(id);
            if (alive(st.crossBoard)) {
                st.crossBoard.remove();
            }
            if (st.crossBoard != null) {
                s.detachedDisplays.remove(st.crossBoard);
                st.crossBoard = null;
            }
            st.crossPhase = null;
            st.crossRiseStart = null;
            st.crossSkyLoc = null;
            st.crossTick = 0;
            return;
        }
        st.crossTick++;
        crossFx(st.skyCross, st.crossTick);
        if (alive(st.crossBoard)) {
            Location bl = st.skyCross.clone();
            bl.setYaw(st.crossBoardYaw);
            st.crossBoard.teleport(bl);
        }
        if (st.crossTick >= 100) {
            clearCrossHitbox(id);
            if (alive(st.crossBoard)) {
                st.crossBoard.remove();
            }
            if (st.crossBoard != null) {
                s.detachedDisplays.remove(st.crossBoard);
                st.crossBoard = null;
            }
            st.skyCross = null;
            st.crossPhase = null;
            st.crossRiseStart = null;
            st.crossSkyLoc = null;
            st.crossTick = 0;
        }
    }

    private static void crossHookPop(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        World w = loc.getWorld();
        w.spawnParticle(Particle.FLASH, loc, 4, 0, 0, 0, 0, Color.fromRGB(255, 255, 255), true);
        for (int i = 0; i < 4; i++) {
            double phi = Math.toRadians(i * 60.0);
            double yOff = Math.cos(phi) * 3.0;
            double ringR = Math.sin(phi) * 3.0;
            for (int j = 1; j <= 50; j++) {
                double th = Math.toRadians(j * 7.2);
                w.spawnParticle(Particle.FIREWORK,
                        loc.getX() + Math.cos(th) * ringR,
                        loc.getY() + yOff,
                        loc.getZ() + Math.sin(th) * ringR,
                        1, 0, 0, 1, 0, null, true);
            }
        }
    }

    private static void crossFx(Location center, int tick) {
        if (tick <= 10) {
            drawCrossFrame(center, tick);
        } else if (tick == 11) {
            crossHookPop(center);
        } else if (tick <= 21) {
            drawCrossFrame(center, tick - 11);
        } else if (tick <= 100) {
            for (int f = 1; f <= 10; f++) {
                drawCrossFrame(center, f);
            }
        }
    }

    private static void drawCrossFrame(Location center, int frame) {
        if (center == null || center.getWorld() == null) {
            return;
        }
        World w = center.getWorld();
        Location base = center.clone().subtract(0, 30.0, 0);
        double height = 30.0;
        double t = frame / 10.0;
        w.spawnParticle(Particle.FIREWORK, base.getX(), base.getY() + t * height, base.getZ(),
                1, 0, 0, 0, 0, null, true);
        double bx = base.getX() + (center.getX() - base.getX()) * t
                + Math.sin(Math.toRadians(180.0 * t)) * (height * 0.07);
        double by = base.getY() + (center.getY() - base.getY()) * t;
        double bz = base.getZ() + (center.getZ() - base.getZ()) * t;
        w.spawnParticle(Particle.FIREWORK, bx, by, bz, 1, 0, 0, 0, 0, null, true);

        Vector off = SpeedGemFeature.sphericalV(1.5, 1080.0 * t, 0.0);
        w.spawnParticle(Particle.FIREWORK,
                center.getX() + off.getX(),
                center.getY() + 5.0 * t + off.getY(),
                center.getZ() + off.getZ(),
                1, 0, 0, 0, 0, null, true);
    }

    // ==================================================================
    // Hang Combo & Hang Sequence
    // ==================================================================

    public void hangCombo(Player p) {
        PlayerState st = s.state(p);
        if (st.shieldChainComboRunning || !s.specialAbilityReady(p)) {
            return;
        }
        LivingEntity victim = st.hangComboTarget;
        if (victim != null) {
            UUID vid = victim.getUniqueId();
            if (!alive(victim) || !st.hangComboShieldVictimHit.contains(vid)
                    || !st.hangComboVictimReeled.contains(vid)
                    || st.hangComboVictimProcessed.contains(vid)) {
                victim = null;
            }
        }
        if (victim == null) {
            for (LivingEntity cand : st.hangComboTargets) {
                UUID vid = cand.getUniqueId();
                if (alive(cand) && st.hangComboShieldVictimHit.contains(vid)
                        && st.hangComboVictimReeled.contains(vid)
                        && !st.hangComboVictimProcessed.contains(vid)) {
                    victim = cand;
                    break;
                }
            }
        }
        if (victim == null) {
            return;
        }
        final LivingEntity hangVictim = victim;
        Location hitLoc = st.hangComboVictimHitLoc.get(hangVictim.getUniqueId());
        if (hitLoc == null) {
            hitLoc = st.hangComboShieldHitLoc != null ? st.hangComboShieldHitLoc : p.getLocation();
        }
        final Location comboHitLoc = hitLoc.clone();

        s.setSpecialAbilityCooldown(p, 20);
        st.shieldChainComboRunning = true;

        Vector pushDir = hangVictim.getLocation().toVector().subtract(p.getEyeLocation().toVector());
        pushDir.setY(0);
        if (pushDir.length() > 0.001) {
            pushDir.normalize();
        } else {
            Vector fb = st.chainInitialDirection != null
                    ? st.chainInitialDirection.clone() : p.getLocation().getDirection();
            fb.setY(0);
            pushDir = fb.length() > 0.001 ? fb.normalize() : new Vector(0, 0, 1);
        }
        final Vector pushDirection = pushDir;
        if (!st.multiVictimReelActive && chains != null) {
            chains.cancelActiveChain(p);
        }
        hangVictim.setVelocity(pushDirection.clone().multiply(2.0).setY(0));

        final int[] step = {0};
        final BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            int cur = step[0]++;
            if (cur < 2) {
                if (chains != null) {
                    chains.updateHangRope(p);
                }
                return;
            }
            if (cur == 2 && alive(hangVictim)) {
                hangVictim.setVelocity(pushDirection.clone().multiply(1.5).setY(0));
            }
            if (cur < 8) {
                if (chains != null) {
                    chains.updateHangRope(p);
                }
                return;
            }
            holder[0].cancel();
            Location actLoc = alive(hangVictim) ? hangVictim.getLocation() : comboHitLoc;
            whiteFlash(actLoc);
            if (actLoc.getWorld() != null) {
                actLoc.getWorld().spawnParticle(Particle.FIREWORK, actLoc, 1, 0, 0, 0, 0, null, true);
            }
            if (alive(hangVictim)) {
                hangVictim.setVelocity(pushDirection.clone().multiply(1.2).setY(0));
            }
            st.hangComboRopesStopped = true;
            hangSequence(p, hangVictim, () -> {
                if (st.hangComboTarget == hangVictim) {
                    st.hangComboTarget = null;
                }
                if (!st.multiVictimReelActive) {
                    st.hangComboTargets.clear();
                    st.hangComboShieldVictimHit.clear();
                    st.hangComboVictimReeled.clear();
                    st.hangComboVictimReeling.clear();
                    st.hangComboVictimHitLoc.clear();
                    st.hangComboVictimProcessed.clear();
                    st.hangComboHookTarget = null;
                    st.hangComboRopesStopped = false;
                    st.hangComboShieldHitLoc = null;
                }
                st.shieldChainComboRunning = false;
            });
        }, 0L, 1L);
    }

    private void hangSequence(Player caster, LivingEntity initialTarget, Runnable onComplete) {
        PlayerState st = s.state(caster);
        List<LivingEntity> targets = new ArrayList<>();
        if (alive(initialTarget)) {
            UUID vid = initialTarget.getUniqueId();
            if (st.hangComboShieldVictimHit.contains(vid)
                    && st.hangComboVictimReeled.contains(vid)
                    && st.hangComboVictimProcessed.add(vid)) {
                targets.add(initialTarget);
            }
        }
        for (LivingEntity cand : st.hangComboTargets) {
            if (cand != initialTarget && alive(cand)) {
                UUID vid = cand.getUniqueId();
                if (st.hangComboShieldVictimHit.contains(vid)
                        && st.hangComboVictimReeled.contains(vid)
                        && st.hangComboVictimProcessed.add(vid)) {
                    targets.add(cand);
                }
            }
        }
        if (targets.isEmpty()) {
            onComplete.run();
            return;
        }
        st.hangComboRunning = true;
        Map<UUID, Integer> joinTick = new HashMap<>();
        Map<UUID, Location> baseLoc = new HashMap<>();
        Map<UUID, ItemDisplay> heads = new HashMap<>();
        for (LivingEntity v : targets) {
            initHangTarget(v, 1, joinTick, baseLoc, heads);
        }

        final int[] tick = {0};
        final BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            int t = ++tick[0];
            // Pick up any newly shield-hit victims mid-sequence
            for (LivingEntity cand : new ArrayList<>(st.hangComboTargets)) {
                if (alive(cand)) {
                    UUID cid = cand.getUniqueId();
                    if (st.hangComboShieldVictimHit.contains(cid)
                            && st.hangComboVictimReeled.contains(cid)
                            && st.hangComboVictimProcessed.add(cid)) {
                        targets.add(cand);
                        initHangTarget(cand, t, joinTick, baseLoc, heads);
                    }
                }
            }
            for (LivingEntity v : targets) {
                if (!alive(v)) {
                    continue;
                }
                UUID vid = v.getUniqueId();
                int vt = t - joinTick.getOrDefault(vid, 1) + 1;
                if (vt > 200) {
                    continue;
                }
                Location hl = baseLoc.get(vid).clone().add(0, 0.17 * vt, 0);
                hl.setPitch(-90f);
                ItemDisplay head = heads.get(vid);
                if (alive(head)) {
                    head.teleport(hl);
                }
                World w = hl.getWorld();
                if (w != null) {
                    w.spawnParticle(Particle.FIREWORK, hl, 1, 0, 0, 0, 0, null, true);
                    double spiralAngle = Math.toRadians(vt * 5.0);
                    w.spawnParticle(Particle.FIREWORK,
                            hl.getX() + Math.cos(spiralAngle) * 1.10,
                            hl.getY() + Math.sin(spiralAngle * 0.5) * 0.18,
                            hl.getZ() + Math.sin(spiralAngle) * 1.10,
                            1, 0, 0, 0, 0, null, true);
                }
                Location vc = v.getLocation().clone().add(0, 0.90, 0);
                Vector tv = v.getVelocity();
                Vector toHead = hl.toVector().subtract(vc.toVector());
                double headDist = toHead.length();
                double vertOff = vc.getY() - hl.getY();
                Vector horiz = toHead.clone().setY(0);
                if (horiz.length() > 0.001) {
                    horiz.normalize();
                    double pullStr = Math.min(1.10, 0.45 + headDist * 0.09);
                    Vector hv = tv.clone().setY(0).multiply(0.35).add(horiz.multiply(pullStr));
                    if (hv.length() > 1.10) {
                        hv.normalize().multiply(1.10);
                    }
                    tv.setX(hv.getX());
                    tv.setZ(hv.getZ());
                } else {
                    tv.setX(tv.getX() * 0.30);
                    tv.setZ(tv.getZ() * 0.30);
                }
                if (vertOff > 0.95) {
                    tv.setY(-Math.min(0.85, 0.35 + (vertOff - 0.95) * 0.22));
                } else if (vertOff < -0.95) {
                    tv.setY(Math.min(1.00, 0.45 + (-vertOff - 0.95) * 0.28));
                } else {
                    tv.setY(tv.getY() * 0.85);
                }
                if (v instanceof Player vp) {
                    Vector stepVec = tv.clone().multiply(0.35);
                    if (stepVec.length() > 0.65) {
                        stepVec.normalize().multiply(0.65);
                    }
                    Location nl = vp.getLocation().clone().add(stepVec);
                    if (!isSolidBlock(nl) && !isSolidBlock(nl.clone().add(0, 1, 0))
                            && !isSolidBlock(nl.clone().add(0, 1.8, 0))) {
                        vp.teleport(nl);
                        vp.setVelocity(new Vector(0, 0, 0));
                    } else {
                        vp.setVelocity(tv);
                    }
                } else {
                    v.setVelocity(tv);
                }
                if (vt == 1 && alive(v)) {
                    trueDamage(v, 3.0);
                }
            }

            boolean stillActive = false;
            if (t < 1000) {
                for (LivingEntity v : targets) {
                    if (alive(v) && (t - joinTick.getOrDefault(v.getUniqueId(), 1) + 1) < 200) {
                        stillActive = true;
                        break;
                    }
                }
                if (!stillActive) {
                    for (LivingEntity cand : st.hangComboTargets) {
                        if (st.hangComboVictimReeling.contains(cand.getUniqueId())) {
                            stillActive = true;
                            break;
                        }
                    }
                }
            }
            if (!stillActive) {
                holder[0].cancel();
                for (LivingEntity v : targets) {
                    UUID vid = v.getUniqueId();
                    ItemDisplay head = heads.get(vid);
                    if (alive(head)) {
                        head.remove();
                    }
                    if (head != null) {
                        s.detachedDisplays.remove(head);
                    }
                    s.hangVictims.remove(vid);
                }
                st.hangComboRunning = false;
                onComplete.run();
            }
        }, 0L, 1L);
    }

    private void initHangTarget(LivingEntity v, int tick,
                                Map<UUID, Integer> joinTick,
                                Map<UUID, Location> baseLoc,
                                Map<UUID, ItemDisplay> heads) {
        UUID vid = v.getUniqueId();
        s.hangVictims.add(vid);
        joinTick.put(vid, tick);
        Location bl = v.getLocation().clone();
        baseLoc.put(vid, bl);
        Location hl = bl.clone().add(0, 0.35, 0);
        hl.setPitch(-90f);
        ItemDisplay head = spawnTaggedDisplay(hl);
        setDisplayModel(head, 12349);
        head.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        head.setBillboard(Display.Billboard.FIXED);
        setDisplayTransform(head, new Vector3f(0, 0, 0), new Vector3f(1.4f, 1.4f, 1.4f));
        head.setTeleportDuration(2);
        head.setInterpolationDuration(2);
        s.detachedDisplays.add(head);
        heads.put(vid, head);
    }

    // ==================================================================
    // Branched Chain (left-click within 0.09s of right-click shield)
    // ==================================================================

    public void fireBranchedChain(Player caster, Location spawnLoc) {
        if (caster == null || !caster.isOnline() || spawnLoc == null || spawnLoc.getWorld() == null) {
            return;
        }
        PlayerState st = s.state(caster);
        if (st.branchVictim != null || !st.branchLinks.isEmpty()) {
            return;
        }
        Vector rawDir = st.shield1Direction != null ? st.shield1Direction
                : (st.chainInitialDirection != null ? st.chainInitialDirection : caster.getLocation().getDirection());
        final Vector direction = safeDir(rawDir);
        final float dirYaw = yawOf(direction);
        final float dirPitch = pitchOf(direction);
        final int gen = ++st.branchGen;
        final Location origin = spawnLoc.clone();

        ItemDisplay head = spawnTaggedDisplay(origin);
        st.branchHead = head;
        setDisplayModel(head, 12349);
        head.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        head.setBillboard(Display.Billboard.FIXED);
        setDisplayTransform(head, new Vector3f(0, 0.02f, 0), new Vector3f(1.45f, 1.45f, 1.45f));
        head.setTeleportDuration(2);
        head.setInterpolationDuration(2);
        head.setRotation(dirYaw, dirPitch);
        s.detachedDisplays.add(head);
        origin.getWorld().spawnParticle(Particle.FIREWORK, origin, 1, 0, 0, 0, 0, null, true);

        final double speed = 0.21;
        final double[] travelled = {0.0};
        final int[] step = {0};
        final BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            int t = ++step[0];
            if (t > 50 || st.branchGen != gen || !caster.isOnline()) {
                holder[0].cancel();
                cleanupBranchHead(st, head);
                return;
            }
            double prev = travelled[0];
            travelled[0] += speed;
            Location nextLoc = origin.clone().add(direction.clone().multiply(travelled[0]));
            Location mid = origin.clone().add(direction.clone().multiply((prev + travelled[0]) * 0.5));
            double qr = (travelled[0] - prev) * 0.5 + 2.25;
            List<LivingEntity> cands = new ArrayList<>();
            for (Entity e : mid.getWorld().getNearbyEntities(mid, qr, qr, qr)) {
                if (e instanceof LivingEntity le && le != caster && !(le instanceof ArmorStand)
                        && !isTrusted(caster, le)) {
                    cands.add(le);
                }
            }
            boolean hit = false;
            boolean hitBlock = false;
            LivingEntity victim = null;
            Location endLoc = nextLoc;
            for (int sub = 1; sub <= 3 && !hit; sub++) {
                double sd = prev + (travelled[0] - prev) * (sub / 3.0);
                if (sd < 0.92) {
                    continue;
                }
                Location sl = origin.clone().add(direction.clone().multiply(sd));
                if (isSolidBlock(sl)) {
                    endLoc = sl;
                    nextLoc = sl;
                    hit = true;
                    hitBlock = true;
                } else {
                    for (LivingEntity cand : cands) {
                        if (!alive(cand)) {
                            continue;
                        }
                        double ft = (sd - prev) / speed;
                        Location fl = cand.getLocation().clone().add(0, 0.8, 0)
                                .add(cand.getVelocity().multiply(ft));
                        if (fl.getWorld() != null && fl.getWorld().equals(sl.getWorld())
                                && fl.distance(sl) <= 1.65) {
                            victim = cand;
                            endLoc = sl;
                            nextLoc = sl;
                            hit = true;
                            break;
                        }
                    }
                }
            }
            nextLoc.setYaw(dirYaw);
            nextLoc.setPitch(dirPitch);
            if (alive(head)) {
                head.setTeleportDuration(2);
                head.setInterpolationDuration(2);
                head.teleport(nextLoc);
            }
            nextLoc.getWorld().spawnParticle(Particle.FIREWORK, nextLoc, 1, 0, 0, 0, 0, null, true);
            chainStep(caster, nextLoc);

            if (!hit) {
                return;
            }
            holder[0].cancel();
            if (hitBlock) {
                playChainBlockHitSound(endLoc);
                playSound(caster.getLocation(), "block.chain.break", 0.9f, 0.000000001f);
                playSound(endLoc, "block.chain.break", 0.8f, 0.000000001f);
                cleanupBranchHead(st, head);
                return;
            }
            if (victim != null && alive(victim)) {
                if (alive(head)) {
                    setDisplayScale(head, 1.8f, 1.8f, 1.8f);
                    head.setTeleportDuration(2);
                    head.setInterpolationDuration(2);
                    endLoc.setYaw(dirYaw);
                    endLoc.setPitch(dirPitch);
                    head.teleport(endLoc);
                }
                s.setCooldown(caster, 2, 0);
                trueDamage(victim, 3.0);
                Vector kb = victim.getLocation().toVector().subtract(caster.getLocation().toVector()).setY(0);
                kb = kb.length() > 0.001 ? kb.normalize() : direction.clone();
                victim.setVelocity(kb.multiply(1.25).setY(0.38));
                playChainEntityHitSound(endLoc);

                final LivingEntity bound = victim;
                final UUID vid = bound.getUniqueId();
                s.branchedChainOwner.put(vid, caster.getUniqueId());
                st.branchVictim = bound;
                final int[] linkTicks = {0};
                final BukkitTask[] pinHolder = new BukkitTask[1];
                pinHolder[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
                    if (linkTicks[0]++ >= 100 || st.branchGen != gen || !caster.isOnline()
                            || !alive(bound) || !caster.getWorld().equals(bound.getWorld())) {
                        pinHolder[0].cancel();
                        if (caster.getUniqueId().equals(s.branchedChainOwner.get(vid))) {
                            s.branchedChainOwner.remove(vid);
                        }
                        if (st.branchVictim == bound) {
                            st.branchVictim = null;
                        }
                        cleanupBranchHead(st, head);
                        return;
                    }
                    bound.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 2, 2, false, false, true));
                }, 0L, 1L);
            } else {
                cleanupBranchHead(st, head);
            }
        }, 0L, 1L);
    }

    private void cleanupBranchHead(PlayerState st, ItemDisplay head) {
        if (alive(head)) {
            head.remove();
        }
        s.detachedDisplays.remove(head);
        if (st.branchHead == head) {
            st.branchHead = null;
        }
    }
}
