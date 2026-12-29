package com.blissmp.features.mythical.auratus;

import com.blissmp.features.mythical.auratus.AuratusState.ChainMeta;
import com.blissmp.features.mythical.auratus.AuratusState.PlayerState;
import com.blissmp.features.mythical.auratus.AuratusState.RopeState;
import com.blissmp.utils.Bliss;
import com.blissmp.managers.Vars;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static com.blissmp.features.mythical.auratus.AuratusState.*;

/**
 * Primary Chain, Double Chain, Rope Line Renderer ({@code prog4} ItemDisplay
 * links &amp; {@code prog5} {@link Particle#TRAIL}), Multi-Pierce Entity Reel,
 * Cross &amp; Block Self-Reel, Ground Slam + VFX, Retraction, and Watchdogs
 * converted 1:1 from {@code Mythical/auratus.sk}.
 */
public final class AuratusChainEngine {

    private final AuratusState s;
    private final AuratusShieldCross sc;

    public AuratusChainEngine(AuratusState s, AuratusShieldCross sc) {
        this.s = s;
        this.sc = sc;
    }

    public static String primaryKey(Player p) {
        return p.getUniqueId().toString();
    }

    public static String doubleKey(Player p) {
        return p.getUniqueId() + "_double";
    }

    public boolean chainGenerationValid(Player p, int generation) {
        PlayerState st = s.state(p);
        return st.activeChain && !st.chainCancel && st.chainGeneration == generation;
    }

    // ==================================================================
    // Periodic tick loops (called from AuratusFeature schedulers)
    // ==================================================================

    public void tickGroundSlamPending() {
        for (UUID uid : new ArrayList<>(s.groundSlamPendingPlayers)) {
            Player p = Bukkit.getPlayer(uid);
            if (p == null || !p.isOnline()) {
                clearGroundSlamWindow(uid);
                continue;
            }
            PlayerState st = s.state(p);
            if (st.slamExecuting || st.groundSlamAtMs <= 0L) {
                clearGroundSlamWindow(uid);
                continue;
            }
            trackSlamSneak(p);
            if (st.slamSneakHoldCancelled) {
                st.slamWindowExpired = true;
                clearGroundSlamWindow(uid);
                st.slamHookBroken = false;
                st.slamDetachedGrace = false;
                continue;
            }
            if (st.slamHookBroken) {
                if (st.slamDetachedGrace) {
                    st.slamHookBroken = false;
                } else {
                    clearGroundSlamWindow(uid);
                    cancelActiveChain(p);
                    continue;
                }
            }
            if (nowMs() - st.groundSlamAtMs > 10_000L) {
                st.slamWindowExpired = true;
                clearGroundSlamWindow(uid);
                st.slamHookBroken = false;
                st.slamDetachedGrace = false;
                continue;
            }
            if (!Bliss.isOnGround(p)) {
                st.slamGroundedGraceAtMs = 0L;
                continue;
            }
            if (slamLandingReady(p)) {
                ItemDisplay savedHook = st.groundSlamHook;
                String savedKey = st.groundSlamKey != null ? st.groundSlamKey : primaryKey(p);
                int savedGen = st.groundSlamGeneration != 0 ? st.groundSlamGeneration : st.chainGeneration;
                Location savedAnchor = st.groundSlamAnchor != null ? st.groundSlamAnchor.clone() : p.getLocation();
                Vector savedDir = st.groundSlamDirection != null ? st.groundSlamDirection.clone() : p.getLocation().getDirection();
                float savedYaw = st.groundSlamYaw;
                float savedPitch = st.groundSlamPitch;
                st.slamPeakFallSpeed = st.groundSlamPeakFall;
                st.slamPeakHorizontalSpeed = st.groundSlamPeakHorizontal;
                st.slamPeakReelSpeed = st.groundSlamPeakReel;
                st.reelPeakSpeed = st.groundSlamReelPeak;
                st.reelEstimatedStrength = st.groundSlamReelStrength;
                st.slamObservedSpeed = st.groundSlamObservedSpeed;
                st.slamAimDirection = savedDir.clone();
                st.slamPending = true;
                boolean usable = alive(savedHook) || st.slamDetachedGrace;
                if (usable) {
                    clearGroundSlamWindow(uid);
                    ropeSlam(p, savedAnchor, savedHook, savedKey, savedDir, savedGen, savedYaw, savedPitch);
                    st.slamPeakFallSpeed = 0;
                    st.slamPeakHorizontalSpeed = 0;
                    st.slamPeakReelSpeed = 0;
                    st.reelPeakSpeed = 0;
                    st.reelEstimatedStrength = 0;
                    st.slamObservedSpeed = 0;
                    st.slamAimDirection = null;
                    st.slamPending = false;
                } else {
                    clearGroundSlamWindow(uid);
                    cancelActiveChain(p);
                }
            } else {
                if (p.isSneaking()) {
                    st.slamGroundedGraceAtMs = 0L;
                } else if (st.slamGroundedGraceAtMs <= 0L) {
                    st.slamGroundedGraceAtMs = nowMs();
                } else if (nowMs() - st.slamGroundedGraceAtMs > 670L && st.slamGraceActive) {
                    st.slamWindowExpired = true;
                    clearGroundSlamWindow(uid);
                    st.slamHookBroken = false;
                    st.slamDetachedGrace = false;
                }
            }
        }
    }

    public void tickChargeRecharge() {
        for (UUID uid : new ArrayList<>(s.chargePlayers)) {
            Player p = Bukkit.getPlayer(uid);
            if (p == null || !p.isOnline()) {
                s.chargePlayers.remove(uid);
                continue;
            }
            PlayerState st = s.state(p);
            if (st.chargeRechargeExpiryMs <= 0L) {
                s.chargePlayers.remove(uid);
                continue;
            }
            if (st.chargeRechargeExpiryMs <= nowMs()) {
                st.chargeRechargeExpiryMs = 0L;
                int c = s.getCharges(p);
                if (c < 2) {
                    c++;
                    s.setCharges(p, c);
                }
                if (c >= 2) {
                    s.setCharges(p, 2);
                    s.setCooldown(p, 1, 0);
                    s.chargePlayers.remove(uid);
                } else {
                    s.startChargeRecharge(p);
                }
            }
        }
    }

    public void tickHookWatch() {
        for (UUID uid : new ArrayList<>(s.hookWatchPlayers)) {
            Player p = Bukkit.getPlayer(uid);
            if (p == null || !p.isOnline()) {
                s.hookWatchPlayers.remove(uid);
                continue;
            }
            String pk = primaryKey(p);
            RopeState pr = s.ropes.get(pk);
            if (pr != null && pr.hook != null) {
                if (!alive(pr.hook) || hookIsBlocked(p, pr.hook)) {
                    abortHookBoundRope(p, pk, true);
                    continue;
                }
            }
            String dk = doubleKey(p);
            RopeState dr = s.ropes.get(dk);
            if (dr != null && dr.hook != null) {
                if (!alive(dr.hook) || hookIsBlocked(p, dr.hook)) {
                    abortHookBoundRope(p, dk, true);
                    continue;
                }
            }
            if ((pr == null || pr.hook == null) && (dr == null || dr.hook == null)) {
                s.hookWatchPlayers.remove(uid);
            }
        }
    }

    public void tickTrackedPlayers() {
        for (UUID uid : new ArrayList<>(s.tickPlayers)) {
            Player p = Bukkit.getPlayer(uid);
            if (p == null || !p.isOnline()) {
                s.tickPlayers.remove(uid);
                continue;
            }
            PlayerState st = s.state(p);
            if (!st.activeChain && !st.chainReturnActive && !st.doubleChainReturnActive
                    && !st.chainEntities.isEmpty()) {
                cleanupChainEntities(p);
            }
            boolean relevant = st.activeChain || st.reachBonusActive
                    || st.crossPhase != null || !st.chainEntities.isEmpty();
            if (!relevant) {
                s.tickPlayers.remove(uid);
                continue;
            }
            if (st.crossPhase != null) {
                sc.crossStep(p);
            }
        }
    }

    public void tickHeartbeatWatchdog() {
        long now = nowMs();
        for (UUID uid : new ArrayList<>(s.activeChainPlayers)) {
            Player p = Bukkit.getPlayer(uid);
            if (p == null || !p.isOnline()) {
                s.activeChainPlayers.remove(uid);
                continue;
            }
            PlayerState st = s.state(p);
            if (!st.activeChain) {
                s.setActiveChain(p, false);
                continue;
            }
            if (st.chainStartedAtMs <= 0L || st.chainHeartbeatMs <= 0L
                    || (now - st.chainHeartbeatMs) > 2000L) {
                cancelActiveChain(p);
            }
        }
    }

    public void sweepOrphanChains() {
        List<Entity> purge = new ArrayList<>();
        for (Entity e : new ArrayList<>(s.globalChains)) {
            ChainMeta meta = s.chainMeta.get(e.getUniqueId());
            if (meta == null) {
                purge.add(e);
                continue;
            }
            PlayerState st = s.state(meta.ownerId);
            boolean shouldPurge = false;
            if (meta.returning || st.chainReturnActive) {
                shouldPurge = false;
            } else if (st.doubleChainReturnActive) {
                if (!meta.isDouble) {
                    shouldPurge = !st.activeChain || st.chainGeneration != meta.generation
                            || !meta.persistent || !alive(e);
                }
            } else if (meta.isDouble) {
                shouldPurge = !st.doubleChainRunning
                        || st.doubleChainGeneration != meta.doubleGeneration;
            } else {
                shouldPurge = !st.activeChain || st.chainGeneration != meta.generation
                        || !meta.persistent || !alive(e);
            }
            if (shouldPurge) {
                purge.add(e);
            }
        }
        for (Entity e : purge) {
            deleteChainEntity(e);
        }
    }

    // ==================================================================
    // Hook checks, abort, delete & cleanup
    // ==================================================================

    public boolean hookIsBlocked(Player p, Entity hook) {
        if (!alive(hook)) {
            return false;
        }
        Location hl = hook.getLocation();
        if (!isSolidBlock(hl)) {
            return false;
        }
        ChainMeta meta = s.chainMeta.get(hook.getUniqueId());
        if (meta != null && meta.hitCross) {
            return false;
        }
        if (sc.isOwnCrossHit(p, hl)) {
            return false;
        }
        Location cc = s.state(p).skyCross;
        return cc == null || !cc.getWorld().equals(hl.getWorld()) || hl.distance(cc) > 3.0;
    }

    public void breakDoubleChain(Player p, boolean ownerSound) {
        PlayerState st = s.state(p);
        if (!st.doubleChainRunning) {
            return;
        }
        String key = doubleKey(p);
        st.doubleChainGeneration++;
        st.doubleChainRunning = false;
        st.doubleChainReturnActive = false;
        RopeState rope = s.ropes.remove(key);
        Location breakLoc = p.getLocation();
        if (rope != null && alive(rope.hook)) {
            breakLoc = rope.hook.getLocation();
        }
        if (ownerSound) {
            playSound(p.getLocation(), "block.chain.break", 0.9f, 0.000000001f);
        }
        if (rope != null) {
            if (rope.hook != null) {
                if (alive(rope.hook)) {
                    playSound(breakLoc, "block.chain.break", 0.8f, 0.000000001f);
                    rope.hook.remove();
                }
                removeEntityMeta(rope.hook, st);
            }
            for (ItemDisplay seg : rope.links) {
                if (alive(seg)) {
                    seg.remove();
                }
                removeEntityMeta(seg, st);
            }
            rope.links.clear();
        }
        st.doubleChainSideX = 0;
        st.doubleChainSideZ = 0;
    }

    public void abortHookBoundRope(Player p, String key, boolean hard) {
        PlayerState st = s.state(p);
        if (!hard) {
            softAbortHookBoundRope(p, key);
            return;
        }
        if (st.hookAbortInProgress) {
            return;
        }
        String pk = primaryKey(p);
        String dk = doubleKey(p);
        RopeState pr = s.ropes.get(pk);
        RopeState dr = s.ropes.get(dk);
        if (st.hookHardAborted && (pr == null || pr.hook == null) && (dr == null || dr.hook == null)) {
            return;
        }
        st.hookAbortInProgress = true;
        Vector momentum = p.getVelocity();
        st.hookHardAborted = true;
        st.hookReelCancelled = true;
        st.slamHookBroken = true;
        st.slamWindowExpired = true;
        st.chainCancel = true;
        st.primaryChainResolved = true;
        st.chainGeneration++;
        st.doubleChainGeneration++;
        st.doubleChainRunning = false;
        st.chainReturnActive = false;
        st.doubleChainReturnActive = false;
        st.cancelAfterReturn = false;
        st.multiPierceInFlight = false;
        st.multiVictimReelActive = false;
        st.multiVictimReelStarted = false;
        s.setActiveChain(p, false);

        if (pr != null && alive(pr.hook)) {
            pr.hook.remove();
        }
        if (dr != null && alive(dr.hook)) {
            dr.hook.remove();
        }
        clearReelingAndSlamFields(p, st);
        cleanupChainEntities(p);
        s.ropes.remove(pk);
        s.ropes.remove(dk);
        st.doubleChainSideX = 0;
        st.doubleChainSideZ = 0;
        st.chainHeartbeatMs = 0L;
        st.chainStartedAtMs = 0L;
        s.hookWatchPlayers.remove(p.getUniqueId());
        if (p.isOnline()) {
            p.setVelocity(momentum);
        }
        st.slamHookBroken = false;
        st.hookAbortInProgress = false;
    }

    private void softAbortHookBoundRope(Player p, String key) {
        PlayerState st = s.state(p);
        RopeState rope = s.ropes.remove(key);
        UUID hookId = rope != null && rope.hook != null ? rope.hook.getUniqueId() : null;
        if (rope != null) {
            for (ItemDisplay seg : rope.links) {
                if (alive(seg)) {
                    seg.remove();
                }
                removeEntityMeta(seg, st);
            }
            rope.links.clear();
        }
        if (!key.contains("_double")) {
            for (Entity le : new ArrayList<>(st.chainEntities)) {
                if (!le.getUniqueId().equals(hookId)) {
                    if (alive(le)) {
                        le.remove();
                    }
                    removeEntityMeta(le, st);
                }
            }
            st.chainEntities.clear();
        } else {
            st.doubleChainRunning = false;
            st.doubleChainGeneration++;
            st.doubleChainReturnActive = false;
            st.doubleChainSideX = 0;
            st.doubleChainSideZ = 0;
            return;
        }
        st.chainCancel = true;
        s.setActiveChain(p, false);
        st.chainGeneration++;
        st.chainReturnActive = false;
        st.cancelAfterReturn = false;
        st.chainStartedAtMs = 0L;
        st.chainHeartbeatMs = 0L;
        st.multiPierceInFlight = false;
        st.multiVictimReelActive = false;
        st.multiVictimReelStarted = false;
        clearReelingAndSlamFields(p, st);
    }

    public void deleteChainEntity(Entity e) {
        if (e == null) {
            return;
        }
        UUID id = e.getUniqueId();
        ChainMeta meta = s.chainMeta.get(id);
        Player owner = meta != null ? Bukkit.getPlayer(meta.ownerId) : null;
        PlayerState st = meta != null ? s.state(meta.ownerId) : null;

        if (st != null && alive(e)) {
            if (meta.returning || st.chainReturnActive
                    || (st.doubleChainReturnActive && meta.isDouble)) {
                return;
            }
        }
        if (meta != null && meta.isHook) {
            if (!meta.isDouble && owner != null && st.doubleChainRunning) {
                breakDoubleChain(owner, false);
            }
            if (owner != null) {
                String hk = meta.isDouble ? doubleKey(owner) : primaryKey(owner);
                abortHookBoundRope(owner, hk, true);
                if (!meta.isDouble) {
                    for (Entity linked : new ArrayList<>(st.chainEntities)) {
                        if (!linked.getUniqueId().equals(id)) {
                            if (alive(linked)) {
                                linked.remove();
                            }
                            removeEntityMeta(linked, st);
                        }
                    }
                    st.chainEntities.clear();
                }
            }
            if (alive(e) && !meta.impactSoundPlayed) {
                if (owner != null && owner.isOnline()) {
                    playSound(owner.getLocation(), "block.chain.break", 0.9f, 0.000000001f);
                }
                playSound(e.getLocation(), "block.chain.break", 0.8f, 0.000000001f);
            }
        }
        if (alive(e)) {
            e.remove();
        }
        removeEntityMeta(e, st);
    }

    private void removeEntityMeta(Entity e, PlayerState st) {
        if (e == null) {
            return;
        }
        s.chainMeta.remove(e.getUniqueId());
        s.globalChains.remove(e);
        if (st != null) {
            st.chainEntities.remove(e);
        }
    }

    public void cleanupChainEntities(Player p) {
        PlayerState st = s.state(p);
        st.multiPierceInFlight = false;
        st.multiVictimReelActive = false;
        st.multiVictimReelStarted = false;
        clearHangComboMaps(st);
        if (st.chainReturnActive || st.doubleChainReturnActive) {
            st.cancelAfterReturn = true;
            st.cancelAfterReturnGeneration = st.chainGeneration;
            return;
        }
        String pk = primaryKey(p);
        String dk = doubleKey(p);
        if (st.doubleChainRunning) {
            st.primaryChainResolved = true;
            st.chainCancel = true;
            s.setActiveChain(p, false);
            for (Entity e : new ArrayList<>(st.chainEntities)) {
                ChainMeta m = s.chainMeta.get(e.getUniqueId());
                if (m == null || !m.isDouble) {
                    deleteChainEntity(e);
                }
            }
            st.chainEntities.clear();
            for (Entity e : new ArrayList<>(s.globalChains)) {
                ChainMeta m = s.chainMeta.get(e.getUniqueId());
                if (m != null && p.getUniqueId().equals(m.ownerId) && !m.isDouble) {
                    deleteChainEntity(e);
                }
            }
            s.ropes.remove(pk);
            st.chainStartedAtMs = 0L;
            st.chainHeartbeatMs = 0L;
            st.chainInitialDirection = null;
            st.slamWindowAtMs = 0L;
            return;
        }

        st.chainGeneration++;
        st.chainCancel = true;
        s.setActiveChain(p, false);
        List<Entity> own = new ArrayList<>(st.chainEntities);
        st.chainEntities.clear();
        s.ropes.remove(pk);
        if (!st.doubleChainRunning) {
            s.ropes.remove(dk);
        }
        for (Entity e : own) {
            deleteChainEntity(e);
        }
        for (Entity e : new ArrayList<>(s.globalChains)) {
            ChainMeta m = s.chainMeta.get(e.getUniqueId());
            if (m != null && p.getUniqueId().equals(m.ownerId)) {
                if (!m.isDouble || !st.doubleChainRunning) {
                    deleteChainEntity(e);
                }
            }
        }
        st.chainStartedAtMs = 0L;
        st.chainHeartbeatMs = 0L;
        st.chainInitialDirection = null;
        st.slamWindowAtMs = 0L;
        if (!s.ropes.containsKey(pk) && !s.ropes.containsKey(dk)) {
            s.hookWatchPlayers.remove(p.getUniqueId());
        }
    }

    public void cancelActiveChain(Player p) {
        PlayerState st = s.state(p);
        st.primaryChainResolved = true;
        st.slamComboPriorDamage.clear();
        saveGroundSlamWindow(p);
        if (st.slamGraceActive && (alive(st.groundSlamHook) || st.slamDetachedGrace)) {
            st.chainCancel = true;
            st.reeling = false;
            st.reelType = null;
            st.selfReel = false;
            st.chainHeartbeatMs = nowMs();
            return;
        }
        if (st.chainReturnActive || st.doubleChainReturnActive) {
            st.cancelAfterReturn = true;
            st.cancelAfterReturnGeneration = st.chainGeneration;
            return;
        }
        st.slamPending = false;
        st.slamSneakArmed = false;
        st.slamAimDirection = null;
        st.reeling = false;
        st.reelType = null;
        st.selfReel = false;
        s.releaseReelFallProtection(p);
        for (LivingEntity le : st.hangComboTargets) {
            if (le instanceof Player lp) {
                s.releaseReelFallProtection(lp);
            }
        }
        cleanupChainEntities(p);
        st.chainStartedAtMs = 0L;
        st.chainHeartbeatMs = 0L;
        st.lastSlamDirection = null;
        st.slamPeakFallSpeed = 0;
        st.slamPeakHorizontalSpeed = 0;
        st.slamPeakReelSpeed = 0;
        st.reelSpeed = 0;
        st.reelAccelerationRamp = 0;
        st.reelForce = 0;
        st.reelPeak = 0;
        st.preSlamVelocity = null;
        st.reelLoc = null;
        st.reelPeakSpeed = 0;
        st.reelEstimatedStrength = 0;
        st.slamObservedDirection = null;
        st.slamObservedSpeed = 0;
        st.slamObservedHorizontalTravel = 0;
        st.slamObservedDownTravel = 0;
        st.slamAnchorLocation = null;
        st.chainOriginLocation = null;
        st.slamAnchorHitLocation = null;
        st.slamAnchorBlockHit = false;
        st.slamAnchorDirection = null;
        st.chainInitialDirection = null;
        st.slamWindowAtMs = 0L;
        st.multiVictimReelActive = false;
        st.multiVictimReelStarted = false;
        st.hangComboShieldVictimHit.clear();
        st.slamDetachedGrace = false;
    }

    public void cancelAllRopes(Player p) {
        PlayerState st = s.state(p);
        st.doubleChainRunning = false;
        st.branchGen++;
        st.doubleChainGeneration++;
        if (st.branchVictim != null) {
            UUID vid = st.branchVictim.getUniqueId();
            if (p.getUniqueId().equals(s.branchedChainOwner.get(vid))) {
                s.branchedChainOwner.remove(vid);
            }
            st.branchVictim = null;
        }
        for (ItemDisplay link : st.branchLinks) {
            if (alive(link)) {
                link.remove();
            }
            s.detachedDisplays.remove(link);
        }
        st.branchLinks.clear();
        if (alive(st.branchHead)) {
            st.branchHead.remove();
        }
        if (st.branchHead != null) {
            s.detachedDisplays.remove(st.branchHead);
            st.branchHead = null;
        }
        cancelActiveChain(p);
    }

    /** Full reset called by {@code /blissdev chaincancel}. */
    public void resetState(Player p) {
        PlayerState st = s.state(p);
        st.slamRejecting = true;
        // Cancel deferred rope returns and invalidate delayed slam cleanup before
        // removing displays; a reset must not wait for an old animation.
        st.chainReturnActive = false;
        st.doubleChainReturnActive = false;
        st.cancelAfterReturn = false;
        st.slamSequence++;
        st.slamExecuting = false;
        st.slamImpactLock = false;
        st.slamImmune = false;
        sc.clearCrossHitbox(p.getUniqueId().toString());
        clearGroundSlamWindow(p.getUniqueId());
        sc.removeShieldCarrier(p);
        s.setParryActive(p, false);
        cancelAllRopes(p);
        if (alive(st.crossBoard)) {
            st.crossBoard.remove();
        }
        st.crossBoard = null;
        st.skyCross = null;
        st.crossPhase = null;
        st.reelFallProtection = false;
        st.reelFallProtectionGraceAtMs = 0L;
        st.comboParryState = false;
        st.comboShieldParried = false;
        st.sneakCrossPending = false;
        st.crossShieldCleanupDeferred = false;
        st.perfectParry = false;
        st.perfectParryAtMs = 0L;
        st.parryGraceAtMs = 0L;
        st.parryNoFallAtMs = 0L;
        st.shieldStartTick = -1;
        st.shieldOriginalStartMs = 0L;
        st.shieldBranchOrigin = null;
        st.slamRejecting = false;
    }

    private void clearReelingAndSlamFields(Player p, PlayerState st) {
        st.reeling = false;
        st.reelType = null;
        st.selfReel = false;
        st.reelSpeed = 0;
        st.reelForce = 0;
        st.reelPeak = 0;
        st.reelLoc = null;
        st.reelAccelerationRamp = 0;
        st.reelPeakSpeed = 0;
        st.reelEstimatedStrength = 0;
        st.slamPending = false;
        st.slamGraceActive = false;
        st.groundSlamHook = null;
        st.groundSlamKey = null;
        st.groundSlamAnchor = null;
        st.slamHookVisualHidden = false;
        st.slamDetachedGrace = false;
        st.slamHookNearRadiusAtMs = 0L;
        st.slamRopeKey = null;
        st.slamWindowAtMs = 0L;
        st.groundSlamAtMs = 0L;
        st.slamNotSneakingSinceMs = 0L;
        st.slamSneakArmed = false;
        st.slamSneakHoldSinceMs = 0L;
        st.slamSneakHoldCancelled = false;
        st.slamGroundedGraceAtMs = 0L;
        st.slamWindowExpired = false;
        clearGroundSlamWindow(p.getUniqueId());
        s.releaseReelFallProtection(p);
        for (LivingEntity le : st.hangComboTargets) {
            if (le instanceof Player lp) {
                s.releaseReelFallProtection(lp);
            }
        }
        clearHangComboMaps(st);
    }

    private static void clearHangComboMaps(PlayerState st) {
        st.hangComboTargets.clear();
        st.hangComboShieldVictimHit.clear();
        st.hangComboVictimReeled.clear();
        st.hangComboVictimReeling.clear();
        st.hangComboVictimHitLoc.clear();
        st.hangComboVictimProcessed.clear();
        st.hangComboHookTarget = null;
        st.hangComboRopesStopped = false;
        st.hangComboTarget = null;
        st.hangComboShieldHitLoc = null;
    }

    // ==================================================================
    // Ground slam sneak tracking & window
    // ==================================================================

    public void trackSlamSneak(Player p) {
        if (!p.isOnline()) {
            return;
        }
        PlayerState st = s.state(p);
        if (st.slamSneakHoldCancelled) {
            return;
        }
        if (p.isSneaking()) {
            st.slamSneakArmed = true;
            st.slamNotSneakingSinceMs = 0L;
            if (st.slamSneakHoldSinceMs <= 0L) {
                st.slamSneakHoldSinceMs = nowMs();
            } else if (nowMs() - st.slamSneakHoldSinceMs > 270L) {
                st.slamSneakHoldCancelled = true;
            }
        } else {
            st.slamSneakHoldSinceMs = 0L;
            if (st.slamNotSneakingSinceMs <= 0L) {
                st.slamNotSneakingSinceMs = nowMs();
            }
        }
    }

    public boolean slamLandingReady(Player p) {
        PlayerState st = s.state(p);
        if (st.slamWindowExpired) {
            return false;
        }
        if (st.slamHookBroken) {
            if (!st.slamDetachedGrace) {
                return false;
            }
            st.slamHookBroken = false;
        }
        if (!p.isSneaking() || st.slamSneakHoldCancelled || !st.slamSneakArmed
                || st.slamSneakHoldSinceMs <= 0L) {
            return false;
        }
        if (nowMs() - st.slamSneakHoldSinceMs > 270L) {
            st.slamSneakHoldCancelled = true;
            return false;
        }
        if (st.slamNotSneakingSinceMs > 0L && (nowMs() - st.slamNotSneakingSinceMs) > 2500L) {
            return false;
        }
        if (st.reeling && st.selfReel) {
            return true;
        }
        return st.slamGraceActive && st.groundSlamAtMs > 0L;
    }

    public void saveGroundSlamWindow(Player p) {
        PlayerState st = s.state(p);
        if (st.slamWindowExpired || !st.slamSneakArmed || st.slamSneakHoldCancelled
                || st.slamExecuting || st.slamRejecting || !st.reeling || !st.selfReel
                || st.chainReturnActive || st.doubleChainReturnActive) {
            return;
        }
        if (st.slamHookBroken) {
            if (!st.slamDetachedGrace) {
                return;
            }
            st.slamHookBroken = false;
        }
        String key = st.slamRopeKey != null ? st.slamRopeKey : primaryKey(p);
        RopeState rope = s.ropes.get(key);
        if (rope == null || !alive(rope.hook)) {
            return;
        }
        ChainMeta meta = s.chainMeta.get(rope.hook.getUniqueId());
        if (meta != null && meta.returned) {
            return;
        }
        st.groundSlamAtMs = nowMs();
        st.slamGraceActive = true;
        st.groundSlamHook = rope.hook;
        st.groundSlamKey = key;
        st.groundSlamGeneration = st.chainGeneration;
        st.groundSlamAnchor = st.slamAnchorLocation != null ? st.slamAnchorLocation.clone()
                : (st.slamAnchorHitLocation != null ? st.slamAnchorHitLocation.clone() : p.getLocation());
        st.groundSlamDirection = st.slamAimDirection != null ? st.slamAimDirection.clone()
                : (st.slamAnchorDirection != null ? st.slamAnchorDirection.clone()
                : (st.chainInitialDirection != null ? st.chainInitialDirection.clone() : p.getLocation().getDirection()));
        st.groundSlamYaw = meta != null ? meta.hookYaw : rope.hook.getLocation().getYaw();
        st.groundSlamPitch = meta != null ? meta.hookPitch : rope.hook.getLocation().getPitch();
        st.groundSlamPeakFall = st.slamPeakFallSpeed;
        st.groundSlamPeakHorizontal = st.slamPeakHorizontalSpeed;
        st.groundSlamPeakReel = st.slamPeakReelSpeed;
        st.groundSlamReelPeak = st.reelPeakSpeed;
        st.groundSlamReelStrength = st.reelEstimatedStrength;
        st.groundSlamObservedSpeed = st.slamObservedSpeed;
        s.groundSlamPendingPlayers.add(p.getUniqueId());
    }

    public void clearGroundSlamWindow(UUID uid) {
        s.groundSlamPendingPlayers.remove(uid);
        PlayerState st = s.state(uid);
        st.slamSneakArmed = false;
        st.slamSneakHoldSinceMs = 0L;
        st.slamSneakHoldCancelled = false;
        st.slamNotSneakingSinceMs = 0L;
        st.slamGraceActive = false;
        st.groundSlamAtMs = 0L;
        st.slamGroundedGraceAtMs = 0L;
        st.slamHookNearRadiusAtMs = 0L;
        st.groundSlamHook = null;
        st.groundSlamKey = null;
        st.groundSlamGeneration = 0;
        st.groundSlamAnchor = null;
        st.groundSlamDirection = null;
        st.groundSlamPeakFall = 0;
        st.groundSlamPeakHorizontal = 0;
        st.groundSlamPeakReel = 0;
        st.groundSlamReelPeak = 0;
        st.groundSlamReelStrength = 0;
        st.groundSlamObservedSpeed = 0;
    }

    public void breakRejectedSlam(Player p, Entity hook) {
        PlayerState st = s.state(p);
        st.slamRejecting = true;
        st.slamAborted = true;
        st.slamExecuting = false;
        st.slamImpactLock = false;
        clearGroundSlamWindow(p.getUniqueId());
        st.slamPending = false;
        st.slamNotSneakingSinceMs = 0L;
        st.chainReturnActive = false;
        st.doubleChainReturnActive = false;
        if (hook != null) {
            ChainMeta m = s.chainMeta.get(hook.getUniqueId());
            if (m != null) {
                m.returning = false;
                m.returned = false;
                m.impactSoundPlayed = false;
            }
            if (alive(hook)) {
                deleteChainEntity(hook);
            }
        }
        cancelActiveChain(p);
        st.slamRejecting = false;
    }

    public void hideSlamHookVisual(Player p, ItemDisplay hook, String key) {
        PlayerState st = s.state(p);
        if (st.slamHookVisualHidden) {
            return;
        }
        ChainMeta hm = hook != null ? s.chainMeta.get(hook.getUniqueId()) : null;
        if (st.groundSlamHook == null) {
            st.groundSlamHook = hook;
        }
        if (st.groundSlamKey == null) {
            st.groundSlamKey = key;
        }
        if (st.groundSlamGeneration == 0) {
            st.groundSlamGeneration = st.chainGeneration;
        }
        if (st.groundSlamAnchor == null) {
            st.groundSlamAnchor = st.slamAnchorLocation != null ? st.slamAnchorLocation.clone()
                    : (st.slamAnchorHitLocation != null ? st.slamAnchorHitLocation.clone()
                    : (hook != null ? hook.getLocation() : p.getLocation()));
        }
        Vector aim = hm != null && hm.hookDirection != null ? hm.hookDirection
                : (st.groundSlamDirection != null ? st.groundSlamDirection
                : (st.slamAimDirection != null ? st.slamAimDirection
                : (st.slamAnchorDirection != null ? st.slamAnchorDirection
                : (st.chainInitialDirection != null ? st.chainInitialDirection : p.getLocation().getDirection()))));
        st.groundSlamDirection = aim.clone();
        st.groundSlamYaw = hm != null ? hm.hookYaw : (hook != null ? hook.getLocation().getYaw() : p.getLocation().getYaw());
        st.groundSlamPitch = hm != null ? hm.hookPitch : (hook != null ? hook.getLocation().getPitch() : p.getLocation().getPitch());
        if (st.groundSlamPeakFall == 0) {
            st.groundSlamPeakFall = st.slamPeakFallSpeed;
        }
        if (st.groundSlamPeakHorizontal == 0) {
            st.groundSlamPeakHorizontal = st.slamPeakHorizontalSpeed;
        }
        if (st.groundSlamPeakReel == 0) {
            st.groundSlamPeakReel = st.slamPeakReelSpeed;
        }
        if (st.groundSlamReelPeak == 0) {
            st.groundSlamReelPeak = st.reelPeakSpeed;
        }
        if (st.groundSlamReelStrength == 0) {
            st.groundSlamReelStrength = st.reelEstimatedStrength;
        }
        if (st.groundSlamObservedSpeed == 0) {
            st.groundSlamObservedSpeed = st.slamObservedSpeed;
        }
        st.groundSlamAtMs = nowMs();
        st.slamGraceActive = true;
        st.slamWindowExpired = false;
        s.groundSlamPendingPlayers.add(p.getUniqueId());
        st.slamHookVisualHidden = true;
        st.slamDetachedGrace = true;
        st.slamHookBroken = false;
        st.hookReelCancelled = true;
        st.hookHardAborted = true;
        st.chainGeneration++;
        st.chainCancel = true;
        s.setActiveChain(p, false);
        st.doubleChainGeneration++;
        st.doubleChainRunning = false;
        st.chainReturnActive = false;
        st.doubleChainReturnActive = false;
        st.multiPierceInFlight = false;
        st.multiVictimReelActive = false;
        st.multiVictimReelStarted = false;
        st.reeling = false;
        st.reelType = null;
        st.selfReel = false;

        destroyRopeDisplays(st, primaryKey(p));
        destroyRopeDisplays(st, doubleKey(p));
        for (Entity orphan : new ArrayList<>(st.chainEntities)) {
            if (alive(orphan)) {
                orphan.remove();
            }
            removeEntityMeta(orphan, st);
        }
        st.chainEntities.clear();
        s.hookWatchPlayers.remove(p.getUniqueId());
    }

    private void destroyRopeDisplays(PlayerState st, String key) {
        RopeState r = s.ropes.remove(key);
        if (r == null) {
            return;
        }
        if (alive(r.hook)) {
            r.hook.remove();
        }
        removeEntityMeta(r.hook, st);
        for (ItemDisplay seg : r.links) {
            if (alive(seg)) {
                seg.remove();
            }
            removeEntityMeta(seg, st);
        }
        r.links.clear();
    }

    // ==================================================================
    // Rope Line Renderer (prog4 ItemDisplay links / prog5 Particle.TRAIL)
    // ==================================================================

    public void ropeLine(Player p, Location endLoc, String key) {
        PlayerState st = s.state(p);
        if (st.hookReelCancelled || st.slamDetachedGrace) {
            return;
        }
        RopeState rope = s.ropes.get(key);
        if (rope == null || !alive(rope.hook)) {
            abortHookBoundRope(p, key, true);
            return;
        }
        if (hookIsBlocked(p, rope.hook)) {
            abortHookBoundRope(p, key, true);
            return;
        }
        if (st.slamHookVisualHidden && st.selfReel) {
            rope.hook.setItemStack(null);
            for (ItemDisplay seg : rope.links) {
                if (alive(seg)) {
                    seg.setItemStack(null);
                }
            }
            return;
        }
        boolean originWasSaved = false;
        Location start;
        if (rope.follow || alive(rope.hook)) {
            start = p.getLocation().clone().add(0, 0.82, 0);
        } else if (rope.origin != null) {
            start = rope.origin.clone();
            originWasSaved = true;
        } else {
            start = p.getLocation().clone().add(0, 0.82, 0);
        }
        if (key.contains("_double") && !originWasSaved) {
            start.add(st.doubleChainSideX * 0.28, 0, st.doubleChainSideZ * 0.28);
        }
        if (!start.getWorld().equals(endLoc.getWorld())) {
            return;
        }
        Vector line = endLoc.toVector().subtract(start.toVector());
        double length = line.length();

        if (s.isProg5Style(p)) {
            if (!"prog5".equals(rope.renderStyle)) {
                for (ItemDisplay seg : rope.links) {
                    if (alive(seg)) {
                        seg.remove();
                    }
                    removeEntityMeta(seg, st);
                }
                rope.links.clear();
                rope.renderStyle = "prog5";
            }
            if (length > 0.001) {
                auratusTrail(start, endLoc);
            }
            return;
        }
        rope.renderStyle = "prog4";
        int wanted = length > 0.001 ? Math.max(1, Math.min(110, (int) Math.floor(length / 1.15))) : 0;

        if (rope.follow || rope.retracting) {
            rope.expandProgress = 1.0;
        } else if (rope.expandProgress <= 0.0) {
            rope.expandProgress = 0.30;
        } else {
            rope.expandProgress = Math.min(1.0, rope.expandProgress + 0.40);
        }

        boolean isDouble = key.contains("_double");
        if (!rope.retracting) {
            while (rope.links.size() < wanted) {
                ItemDisplay seg = spawnTaggedDisplay(start);
                ropeDisplay(seg, false);
                rope.links.add(seg);
                ChainMeta sm = new ChainMeta(p.getUniqueId(), st.chainGeneration);
                sm.isDouble = isDouble;
                sm.doubleGeneration = st.doubleChainGeneration;
                s.chainMeta.put(seg.getUniqueId(), sm);
                s.globalChains.add(seg);
                if (!isDouble) {
                    st.chainEntities.add(seg);
                }
            }
        }
        while (rope.links.size() > wanted) {
            ItemDisplay last = rope.links.remove(rope.links.size() - 1);
            if (alive(last)) {
                last.remove();
            }
            removeEntityMeta(last, st);
        }

        if (length <= 0.001) {
            for (ItemDisplay seg : rope.links) {
                if (alive(seg)) {
                    seg.teleport(start);
                }
            }
            return;
        }
        Vector dir = line.clone().normalize();
        float lineYaw = yawOf(dir.clone().setY(0));
        float linePitch = pitchOf(dir);

        if (alive(rope.hook)) {
            float hy = lineYaw;
            float hp = linePitch;
            Vector hdir = dir;
            if (key.equals(primaryKey(p))) {
                if (!st.primaryChainResolved && st.chainInitialDirection != null) {
                    hdir = st.chainInitialDirection;
                    hy = yawOf(hdir);
                    hp = pitchOf(hdir);
                }
                st.slamAimDirection = hdir.clone();
                st.slamHookYaw = hy;
                st.slamHookPitch = hp;
            }
            rope.hook.setRotation(hy, hp);
            ChainMeta hm = s.chainMeta.get(rope.hook.getUniqueId());
            if (hm != null) {
                hm.hookYaw = hy;
                hm.hookPitch = hp;
                hm.hookDirection = hdir.clone();
            }
        }

        int count = rope.links.size();
        double shownLen = length * rope.expandProgress;
        for (int i = 0; i < count; i++) {
            ItemDisplay seg = rope.links.get(i);
            if (!alive(seg)) {
                continue;
            }
            double frac = (double) (i + 1) / (count + 1);
            Location sl = start.clone().add(dir.clone().multiply(shownLen * frac));
            sl.setYaw(lineYaw);
            sl.setPitch(linePitch);
            seg.teleport(sl);
        }
    }

    public void followHangRopeTarget(Player p, ItemDisplay hook, String key, float hookYaw, float hookPitch) {
        PlayerState st = s.state(p);
        if (st.hangComboRopesStopped) {
            return;
        }
        LivingEntity victim = st.hangComboHookTarget;
        if (!alive(victim)) {
            return;
        }
        UUID vid = victim.getUniqueId();
        if (!st.hangComboShieldVictimHit.contains(vid) || !st.hangComboVictimReeled.contains(vid)) {
            return;
        }
        Location hl = victim.getLocation().clone().add(0, 0.90, 0);
        hl.setYaw(hookYaw);
        hl.setPitch(hookPitch);
        if (alive(hook)) {
            hook.setTeleportDuration(1);
            hook.setInterpolationDuration(2);
            hook.teleport(hl);
            ropeLine(p, hl, key);
            chainReelStep(p);
        }
    }

    public void updateHangRope(Player p) {
        String key = primaryKey(p);
        RopeState rope = s.ropes.get(key);
        if (rope == null || !alive(rope.hook)) {
            return;
        }
        ChainMeta hm = s.chainMeta.get(rope.hook.getUniqueId());
        float yaw = hm != null ? hm.hookYaw : rope.hook.getLocation().getYaw();
        float pitch = hm != null ? hm.hookPitch : rope.hook.getLocation().getPitch();
        followHangRopeTarget(p, rope.hook, key, yaw, pitch);
    }

    // ==================================================================
    // Rope Pull & Smooth Retraction (ropeReturn)
    // ==================================================================

    public void ropePull(Player p, Location anchor, double strength, String key) {
        PlayerState st = s.state(p);
        if (st.hookReelCancelled || st.slamDetachedGrace) {
            return;
        }
        RopeState rope = s.ropes.get(key);
        if (rope == null || !alive(rope.hook)) {
            abortHookBoundRope(p, key, true);
            return;
        }
        Location body = p.getLocation().clone().add(0, 0.82, 0);
        if (key.contains("_double")) {
            body.add(st.doubleChainSideX * 0.28, 0, st.doubleChainSideZ * 0.28);
        }
        if (!body.getWorld().equals(anchor.getWorld())) {
            return;
        }
        Vector pullVec = anchor.toVector().subtract(body.toVector());
        double dist = pullVec.length();
        if (dist <= 0.001) {
            return;
        }
        pullVec.setY(pullVec.getY() * 0.82);
        if (pullVec.length() <= 0.001) {
            return;
        }
        pullVec.normalize();

        double targetAccel = Math.max(0, Math.min(0.70, strength));
        if (st.reelAccelerationRamp <= 0.0) {
            st.reelAccelerationRamp = 0.12;
        }
        double pullAccel = Math.max(0, Math.min(targetAccel, st.reelAccelerationRamp));
        st.reelAccelerationRamp = Math.min(targetAccel, st.reelAccelerationRamp + 0.10);

        Location lastBody = st.reelLoc != null ? st.reelLoc : p.getLocation();
        boolean nearGround = false;
        if (p.getGameMode() == GameMode.SURVIVAL) {
            if (Bliss.isOnGround(p) || isSolidBlock(p.getLocation().clone().subtract(0, 0.38, 0))) {
                nearGround = true;
            }
        }
        if (nearGround) {
            Vector vel = p.getVelocity();
            Vector horiz = vel.clone().setY(0);
            double maxH = Bliss.isOnGround(p) ? 1.10 : 1.50;
            if (Bliss.isOnGround(p)) {
                vel.setY(0);
            } else if (vel.getY() < -0.45) {
                vel.setY(-0.45);
            }
            if (horiz.length() > maxH) {
                horiz.normalize().multiply(maxH);
                vel.setX(horiz.getX());
                vel.setZ(horiz.getZ());
            }
            p.setVelocity(vel);
        } else {
            double maxCap = st.groundSlamAtMs > 0L ? 5.20 : 3.10;
            applyReelAcceleration(p, pullVec, pullAccel, maxCap, maxCap);
        }

        if (dist <= 2.25) {
            Vector nearVel = p.getVelocity();
            Vector brakeDir = pullVec.clone().setY(0);
            if (brakeDir.length() > 0.001) {
                brakeDir.normalize();
                double towardSpeed = nearVel.getX() * brakeDir.getX() + nearVel.getZ() * brakeDir.getZ();
                double allowed = dist * 0.32;
                if (towardSpeed > allowed) {
                    nearVel.subtract(brakeDir.multiply(towardSpeed - allowed));
                    p.setVelocity(nearVel);
                }
            }
        }
        double est = estimateReelStrength(p, st, lastBody, pullVec);
        st.reelLoc = p.getLocation();
        st.reelSpeed = est;
        st.reelForce = est;
        st.reelEstimatedStrength = est;
        st.reelPeakSpeed = Math.max(st.reelPeakSpeed, est);
        st.reelPeak = Math.max(st.reelPeak, est);
        st.slamPeakReelSpeed = Math.max(st.slamPeakReelSpeed, est);
    }

    private void applyReelAcceleration(Player p, Vector dir, double accel, double maxH, double maxV) {
        if (s.state(p).hookReelCancelled || dir.length() <= 0.001) {
            return;
        }
        Vector d = dir.clone().normalize();
        Vector vel = p.getVelocity().add(d.multiply(accel));
        Vector horiz = vel.clone().setY(0);
        if (horiz.length() > maxH) {
            horiz.normalize().multiply(maxH);
            vel.setX(horiz.getX());
            vel.setZ(horiz.getZ());
        }
        vel.setY(Math.max(-maxV, Math.min(maxV, vel.getY())));
        p.setVelocity(vel);
    }

    private static double estimateReelStrength(Player p, PlayerState st, Location lastBody, Vector dir) {
        if (dir.length() <= 0.001 || !lastBody.getWorld().equals(p.getWorld())) {
            return 0;
        }
        Vector d = dir.clone().normalize();
        Vector motion = p.getLocation().toVector().subtract(lastBody.toVector());
        Vector horiz = motion.clone().setY(0);
        double hSpeed = horiz.length();
        if (hSpeed > 0.025) {
            st.slamObservedDirection = horiz.clone().normalize();
            st.slamObservedSpeed = hSpeed;
        }
        st.slamObservedHorizontalTravel += hSpeed;
        if (motion.getY() < 0) {
            st.slamObservedDownTravel += Math.abs(motion.getY());
        }
        double est = motion.dot(d);
        return Math.max(0, Math.min(10.0, est));
    }

    public void ropeReturn(Player p, ItemDisplay hook, String key, Vector direction,
                           int generation, Runnable onDone) {
        PlayerState st = s.state(p);
        if (st.hookReelCancelled || !alive(hook)) {
            if (onDone != null) {
                onDone.run();
            }
            return;
        }
        ChainMeta hm = s.chainMeta.get(hook.getUniqueId());
        if (hm != null) {
            hm.returning = true;
            hm.returned = false;
        }
        RopeState rope = s.ropes.get(key);
        if (rope != null) {
            rope.follow = true;
            rope.retracting = true;
        }
        boolean isDouble = key.contains("_double");
        if (isDouble) {
            st.doubleChainReturnActive = true;
        } else {
            st.chainReturnActive = true;
            if (st.chainGeneration == generation) {
                st.chainCancel = false;
                s.setActiveChain(p, true);
            }
        }
        final float yaw = hm != null ? hm.hookYaw : hook.getLocation().getYaw();
        final float pitch = hm != null ? hm.hookPitch : hook.getLocation().getPitch();
        final int[] ticks = {0};
        final double returnStart = chainSetting("chain-return-speed", 5.25, 0.1, 10);
        final double returnRamp = chainSetting("chain-return-ramp", 0.15, 0, 5);
        final BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            if (!p.isOnline() || !alive(hook)) {
                holder[0].cancel();
                finishReturn(p, hook, key, isDouble, hm, onDone);
                return;
            }
            int t = ++ticks[0];
            double stepSpeed = AuratusCombatMath.returnSpeed(returnStart, returnRamp, t);
            st.chainHeartbeatMs = nowMs();
            Location hl = hook.getLocation();
            Location hand = p.getLocation().clone().add(0, 0.82, 0);
            if (isDouble) {
                hand.add(st.doubleChainSideX * 0.28, 0, st.doubleChainSideZ * 0.28);
            }
            if (!hl.getWorld().equals(hand.getWorld())) {
                holder[0].cancel();
                finishReturn(p, hook, key, isDouble, hm, onDone);
                return;
            }
            Vector toHand = hand.toVector().subtract(hl.toVector());
            double dist = toHand.length();
            boolean arrived = dist <= stepSpeed;
            Location next = arrived ? hand : hl.clone().add(toHand.normalize().multiply(stepSpeed));
            if (arrived && hm != null) {
                hm.returned = true;
            }
            next.setYaw(yaw);
            next.setPitch(pitch);
            hook.setTeleportDuration(1);
            hook.setInterpolationDuration(2);
            hook.teleport(next);
            ropeLine(p, next, key);
            chainReelStep(p);
            if (arrived) {
                playSound(p.getLocation(), "block.chain.break", 0.9f, 0.000000001f);
                playSound(next, "block.chain.break", 0.8f, 0.000000001f);
                holder[0].cancel();
                finishReturn(p, hook, key, isDouble, hm, onDone);
            }
        }, 0L, 1L);
    }

    private void finishReturn(Player p, ItemDisplay hook, String key, boolean isDouble,
                              ChainMeta hm, Runnable onDone) {
        PlayerState st = s.state(p);
        if (!alive(hook)) {
            abortHookBoundRope(p, key, true);
            if (onDone != null) {
                onDone.run();
            }
            return;
        }
        if (hm != null) {
            if (hm.returned) {
                hm.impactSoundPlayed = true;
            }
            hm.returning = false;
        }
        if (isDouble) {
            st.doubleChainReturnActive = false;
        } else {
            st.chainReturnActive = false;
        }
        if (st.cancelAfterReturn) {
            int cg = st.cancelAfterReturnGeneration;
            st.cancelAfterReturn = false;
            st.cancelAfterReturnGeneration = 0;
            if (st.chainGeneration == cg) {
                cancelActiveChain(p);
            }
        }
        if (onDone != null) {
            onDone.run();
        }
    }

    // ==================================================================
    // Ground Slam, Leap Kinematics & Ring Expand VFX
    // ==================================================================

    private void saveSlamLandingCaps(Player p) {
        PlayerState st = s.state(p);
        double fall = st.groundSlamPeakFall > 0 ? st.groundSlamPeakFall : st.slamPeakFallSpeed;
        double curFall = -p.getVelocity().getY();
        if (curFall > fall) {
            fall = curFall;
        }
        st.slamLandingFallCap = Math.max(0, Math.min(6.5, fall));

        double move = Math.max(st.groundSlamPeakHorizontal,
                Math.max(st.slamPeakHorizontalSpeed,
                        Math.max(st.slamObservedSpeed, st.groundSlamObservedSpeed)));
        st.slamLandingMovementCap = Math.max(0, Math.min(10.0, move));

        double reel = Math.max(st.groundSlamReelStrength,
                Math.max(st.groundSlamReelPeak,
                        Math.max(st.groundSlamPeakReel,
                                Math.max(st.slamPeakReelSpeed,
                                        Math.max(st.reelPeakSpeed, st.reelEstimatedStrength)))));
        st.slamLandingReelCap = Math.max(0, Math.min(10.0, reel));
    }

    private void slamLeap(Player p, Vector hookDir, float hookYaw, float hookPitch) {
        PlayerState st = s.state(p);
        double fall = st.slamLandingFallCap >= 0 ? st.slamLandingFallCap : st.slamPeakFallSpeed;
        double curFall = -p.getVelocity().getY();
        if (curFall > fall) {
            fall = curFall;
        }
        fall = Math.max(0, Math.min(6.5, fall));

        double move = st.slamLandingMovementCap >= 0 ? st.slamLandingMovementCap
                : Math.max(st.slamPeakHorizontalSpeed, st.slamObservedSpeed);
        double reel = st.slamLandingReelCap >= 0 ? st.slamLandingReelCap
                : Math.max(st.slamPeakReelSpeed, Math.max(st.reelPeakSpeed, st.reelEstimatedStrength));
        move = Math.max(0, Math.min(10.0, move));
        reel = Math.max(0, Math.min(10.0, reel));

        double forwardSrc = move + reel * 0.65;
        double forwardSpeed = Math.max(1.40, Math.min(6.5, 0.65 * (1.50 + forwardSrc * 2.00)));
        double upwardSpeed = Math.max(0.85, 0.45 * (0.55 + fall * 1.80));

        Vector launchDir = hookDir != null && hookDir.length() > 0.001 ? hookDir.clone()
                : (st.slamAimDirection != null && st.slamAimDirection.length() > 0.001 ? st.slamAimDirection.clone() : null);
        if (launchDir == null) {
            Location basis = p.getLocation().clone();
            basis.setYaw(hookYaw);
            basis.setPitch(0f);
            launchDir = basis.getDirection();
        }
        Vector horiz = launchDir.clone().setY(0);
        if (horiz.length() <= 0.001) {
            Location basis = p.getLocation().clone();
            basis.setYaw(hookYaw);
            basis.setPitch(0f);
            horiz = basis.getDirection().setY(0);
        }
        horiz = horiz.length() > 0.001 ? horiz.normalize() : new Vector(0, 0, 1);

        double pitchMag = Math.abs(hookPitch);
        if (hookDir != null && hookDir.getY() > 0.85) {
            pitchMag = 90.0;
        }
        double pitchBias;
        if (pitchMag <= 85.0) {
            pitchBias = (pitchMag / 85.0) * 0.50;
        } else {
            double over = Math.min(5.0, pitchMag - 85.0);
            pitchBias = 0.50 + (over / 5.0) * 0.50;
        }
        pitchBias = Math.max(0, Math.min(1, pitchBias));
        forwardSpeed *= (1.0 - pitchBias);
        upwardSpeed *= (1.0 + pitchBias);

        if (pitchMag >= 85.0) {
            upwardSpeed = Math.max(1.15, upwardSpeed);
            forwardSpeed = 0.0;
        }
        if (forwardSpeed > upwardSpeed * 1.30) {
            forwardSpeed *= 1.15;
            upwardSpeed *= 0.85;
        } else if (upwardSpeed > forwardSpeed * 1.30) {
            upwardSpeed *= 1.25;
            forwardSpeed *= 0.80;
        }
        forwardSpeed = Math.min(6.5, forwardSpeed);
        upwardSpeed = Math.max(0, Math.min(1.8, upwardSpeed));

        Vector launch = horiz.clone().multiply(forwardSpeed).setY(upwardSpeed);
        st.lastSlamDirection = horiz;
        st.slamAimDirection = launchDir;
        p.setVelocity(launch);
        st.preSlamVelocity = null;
    }

    public void ropeSlam(Player p, Location anchor, ItemDisplay hook, String key,
                         Vector direction, int generation, float hookYaw, float hookPitch) {
        PlayerState st = s.state(p);
        if (st.slamImpactLock || st.slamCastResolved.contains(generation) || st.slamAborted) {
            return;
        }
        boolean detached = st.slamDetachedGrace && st.slamHookVisualHidden;
        if (st.slamWindowExpired) {
            breakRejectedSlam(p, hook);
            return;
        }
        if (st.slamHookBroken) {
            if (!st.slamDetachedGrace) {
                breakRejectedSlam(p, hook);
                return;
            }
            st.slamHookBroken = false;
        }
        if (!alive(hook) && !st.slamDetachedGrace) {
            breakRejectedSlam(p, hook);
            return;
        }
        if (!p.isSneaking()) {
            breakRejectedSlam(p, hook);
            return;
        }
        if (st.slamExecuting || !Bliss.isOnGround(p)) {
            return;
        }
        Location body = p.getLocation().clone().add(0, 1, 0);
        if (!detached && anchor != null && body.getWorld().equals(anchor.getWorld())
                && body.distance(anchor) > 7.7) {
            breakRejectedSlam(p, hook);
            return;
        }

        st.slamImpactLock = true;
        saveSlamLandingCaps(p);
        p.setSneaking(false);
        if (!p.isOnline() || st.slamExecuting || !Bliss.isOnGround(p)) {
            st.slamImpactLock = false;
            return;
        }
        float pPitch = p.getLocation().getPitch();
        boolean vertical = Math.abs(hookPitch) >= 85f || Math.abs(pPitch) >= 85f
                || (direction != null && Math.abs(direction.getY()) > 0.85);
        if (pPitch > 55f && !vertical && !detached) {
            breakRejectedSlam(p, hook);
            return;
        }

        st.slamCastResolved.add(generation);
        st.slamExecuting = true;
        destroyRopeDisplays(st, key);
        int seq = ++st.slamSequence;
        st.slamImmune = true;
        if (st.preSlamVelocity == null) {
            st.preSlamVelocity = p.getVelocity().setY(0);
        }
        st.slamAimDirection = direction != null ? direction.clone() : p.getLocation().getDirection();
        slamLeap(p, direction, hookYaw, hookPitch);
        if (st.slamAborted) {
            st.slamExecuting = false;
            st.slamImpactLock = false;
            return;
        }

        Location slamLoc = p.getLocation().clone();
        playSound(slamLoc, "entity.player.hurt", 3.0f, 1.0f);
        playSound(slamLoc, "entity.wind_charge.wind_burst", 3.0f, 1.0f);
        playSound(slamLoc, "item.mace.smash_ground_heavy", 0.65f, 1.6f);
        playSound(slamLoc, "entity.lightning_bolt.thunder", 2.0f, 1.0f);

        for (Entity e : slamLoc.getWorld().getNearbyEntities(slamLoc, 5.5, 5.5, 5.5)) {
            if (!(e instanceof LivingEntity le) || le == p || isTrusted(p, le)) {
                continue;
            }
            if (le.getLocation().distance(slamLoc) > 5.5) {
                continue;
            }
            UUID vid = le.getUniqueId();
            String appKey = generation + ":" + vid;
            if (st.slamDamageApplied.add(appKey)) {
                double already = st.slamDamageBudget.getOrDefault(vid,
                        st.slamComboPriorDamage.getOrDefault(vid, 0.0));
                double dmgHearts = 6.0 - already;
                if (dmgHearts > 0) {
                    s.slamDamageFlag.add(vid);
                    slamTrueDamage(le, dmgHearts);
                    st.slamDamageBudget.put(vid, 6.0);
                    s.slamDamageFlag.remove(vid);
                }
            }
            Vector kb = le.getLocation().toVector().subtract(slamLoc.toVector()).setY(0);
            kb = kb.length() > 0.001 ? kb.normalize() : new Vector(0, 0, 1);
            le.setVelocity(kb.multiply(1.25).setY(0.62));
            if (le instanceof Player vp) {
                vp.setCooldown(Material.SHIELD, 120);
                vp.setCooldown(Material.WIND_CHARGE, 120);
            }
        }

        // Refund +1 chain charge
        int charges = s.getCharges(p);
        if (charges < 2) {
            charges++;
            s.setCharges(p, charges);
        }
        if (charges >= 2) {
            st.chargeRechargeExpiryMs = 0L;
            s.chargePlayers.remove(p.getUniqueId());
            s.setCooldown(p, 1, 0);
        } else {
            s.startChargeRecharge(p);
        }

        slamExpand(slamLoc);
        Bukkit.getScheduler().runTaskLater(s.plugin, () -> {
            if (st.slamSequence != seq) return;
            st.slamImmune = false;
            st.slamExecuting = false;
            st.slamImpactLock = false;
            st.slamLandingFallCap = -1;
            st.slamLandingMovementCap = -1;
            st.slamLandingReelCap = -1;
            st.reelFallProtection = false;
            st.reelFallProtectionGraceAtMs = 0L;
            st.slamHookBroken = false;
            st.slamDetachedGrace = false;
        }, 10L);
    }

    private void slamExpand(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        World w = loc.getWorld();
        Location core = loc.clone().add(0, 0.1, 0);
        core.setPitch(0f);
        ItemDisplay fx = spawnTaggedDisplay(core);
        setDisplayModel(fx, 12345);
        fx.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        fx.setBillboard(Display.Billboard.FIXED);
        setDisplayTransform(fx, new Vector3f(0, 0, 0), new Vector3f(1.50f, 0.08f, 1.50f));
        fx.setTeleportDuration(0);
        fx.setInterpolationDuration(0);
        s.detachedDisplays.add(fx);
        whiteFlash(core);

        BlockData pillarData = loc.clone().subtract(0, 1, 0).getBlock().getBlockData();
        if (pillarData.getMaterial().isAir()) {
            pillarData = Material.STONE.createBlockData();
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < 420; i++) {
            double ang = Math.toRadians(rng.nextDouble(0, 360));
            double r = Math.sqrt(rng.nextDouble()) * 4.5;
            w.spawnParticle(Particle.DUST_PILLAR,
                    loc.getX() + Math.cos(ang) * r,
                    loc.getY() + rng.nextDouble(0.02, 1.35),
                    loc.getZ() + Math.sin(ang) * r,
                    1, 0, 0, 0, 0, pillarData, true);
        }
        for (int i = 0; i < 112; i++) {
            double ang = Math.toRadians(rng.nextDouble(0, 360));
            double r = Math.sqrt(rng.nextDouble()) * 8.80;
            w.spawnParticle(Particle.FIREWORK,
                    loc.getX() + Math.cos(ang) * r,
                    loc.getY() + rng.nextDouble(0.05, 3.00),
                    loc.getZ() + Math.sin(ang) * r,
                    1, 0.18, 0.12, 0.18, 0, null, true);
        }

        final int[] tick = {0};
        final BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            int t = ++tick[0];
            if (!alive(fx)) {
                holder[0].cancel();
                s.detachedDisplays.remove(fx);
                return;
            }
            if (t <= 14) {
                double frac = t / 14.0;
                double scale;
                if (frac <= 0.5) {
                    scale = 1.50 + 7.00 * (frac * 2.0);
                } else {
                    double prog = (frac - 0.5) * 2.0;
                    double ease = 1.0 - Math.pow(1.0 - prog, 1.25);
                    scale = 8.50 + 5.00 * ease;
                }
                fx.setInterpolationDelay(0);
                fx.setInterpolationDuration(3);
                setDisplayScale(fx, (float) scale, 0.08f, (float) scale);
            } else if (t == 15) {
                fx.setInterpolationDuration(1);
                setDisplayScale(fx, 13.50f, 0.08f, 13.50f);
            } else {
                holder[0].cancel();
                fx.remove();
                s.detachedDisplays.remove(fx);
            }
        }, 0L, 1L);
    }

    // ==================================================================
    // Double Chain (second left-click within 0.27s)
    // ==================================================================

    public void fireDoubleChain(Player p) {
        PlayerState st = s.state(p);
        String key = doubleKey(p);
        final int gen = ++st.doubleChainGeneration;
        st.doubleChainRunning = true;

        Location start = p.getLocation().clone().add(0, 0.82, 0);
        double sideRad = Math.toRadians(p.getLocation().getYaw() + 90.0);
        st.doubleChainSideX = Math.cos(sideRad);
        st.doubleChainSideZ = Math.sin(sideRad);
        start.add(st.doubleChainSideX * 0.28, 0, st.doubleChainSideZ * 0.28);

        final Vector direction = safeDir(p.getLocation().getDirection());
        final float hookYaw = yawOf(direction);
        final float hookPitch = pitchOf(direction);

        ItemDisplay hook = spawnTaggedDisplay(start);
        hook.setInvulnerable(true);
        st.hookHardAborted = false;
        RopeState rope = new RopeState();
        rope.hook = hook;
        rope.origin = start.clone();
        s.ropes.put(key, rope);
        s.hookWatchPlayers.add(p.getUniqueId());
        ropeDisplay(hook, true);
        ChainMeta hm = new ChainMeta(p.getUniqueId(), st.chainGeneration);
        hm.isHook = true;
        hm.isDouble = true;
        hm.doubleGeneration = gen;
        hm.hookYaw = hookYaw;
        hm.hookPitch = hookPitch;
        hm.hookDirection = direction.clone();
        s.chainMeta.put(hook.getUniqueId(), hm);
        s.globalChains.add(hook);

        final double maxDist = 27.0;
        final double[] travelled = {0.0};
        final double[] speed = {1.35};
        final boolean[] hit = {false};
        final boolean[] crossHit = {false};
        final LivingEntity[] target = {null};
        final Location[] impactLoc = {start.clone()};

        final BukkitTask[] flight = new BukkitTask[1];
        flight[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            if (!p.isOnline() || !st.doubleChainRunning || st.doubleChainGeneration != gen) {
                flight[0].cancel();
                return;
            }
            if (!alive(hook)) {
                flight[0].cancel();
                abortHookBoundRope(p, key, true);
                return;
            }
            st.chainHeartbeatMs = nowMs();
            double prev = travelled[0];
            travelled[0] = Math.min(maxDist, travelled[0] + speed[0]);
            Location mid = start.clone().add(direction.clone().multiply((prev + travelled[0]) * 0.5));
            double qr = (travelled[0] - prev) * 0.5 + 2.1;
            List<LivingEntity> cands = new ArrayList<>();
            for (Entity e : mid.getWorld().getNearbyEntities(mid, qr, qr, qr)) {
                if (e instanceof LivingEntity le && le != p && !(le instanceof ArmorStand)
                        && !isTrusted(p, le)) {
                    cands.add(le);
                }
            }
            for (double sd = prev + 0.20; sd <= travelled[0] && !hit[0]; sd += 0.20) {
                Location sl = start.clone().add(direction.clone().multiply(sd));
                Location cc = st.skyCross;
                if (cc != null && cc.getWorld().equals(sl.getWorld())) {
                    if ((sl.getBlock().getType() == Material.BARRIER && sl.distance(cc) <= 3.0)
                            || sc.isOwnCrossHit(p, sl) || sl.distance(cc) <= 1.75) {
                        crossHit[0] = true;
                        impactLoc[0] = cc.clone();
                        hit[0] = true;
                        break;
                    }
                }
                if (isSolidBlock(sl)) {
                    Location back = sl.clone();
                    for (int b = 0; b < 12 && isSolidBlock(back); b++) {
                        back.add(direction.clone().multiply(-0.20));
                    }
                    back.add(direction.clone().multiply(-0.25));
                    impactLoc[0] = back;
                    hit[0] = true;
                    break;
                }
                for (LivingEntity cand : cands) {
                    if (!alive(cand)) {
                        continue;
                    }
                    double ft = (sd - prev) / speed[0];
                    Location fl = cand.getLocation().clone().add(0, 0.9, 0)
                            .add(cand.getVelocity().multiply(ft));
                    if (fl.getWorld() != null && fl.getWorld().equals(sl.getWorld())
                            && fl.distance(sl) <= 1.30) {
                        target[0] = cand;
                        impactLoc[0] = cand.getLocation().clone().add(0, 0.9, 0);
                        hit[0] = true;
                        break;
                    }
                }
            }
            Location hl = hit[0] ? impactLoc[0].clone() : start.clone().add(direction.clone().multiply(travelled[0]));
            hl.setYaw(hookYaw);
            hl.setPitch(hookPitch);
            hook.setTeleportDuration(1);
            hook.setInterpolationDuration(2);
            hook.teleport(hl);
            ropeLine(p, hl, key);
            chainStep(p, hl);

            if (hit[0]) {
                flight[0].cancel();
                if (target[0] != null) {
                    if (alive(target[0])) {
                        trueDamage(target[0], 3.0);
                    }
                    playChainEntityHitSound(impactLoc[0]);
                } else if (crossHit[0]) {
                    playChainBlockHitSound(impactLoc[0]);
                } else {
                    playSound(impactLoc[0], "block.chain.hit", 1.0f, 0.8f);
                }
                doubleChainHoldAndResolve(p, hook, key, direction, gen, hookYaw, hookPitch,
                        true, crossHit[0], target[0] != null, start);
                return;
            }
            speed[0] = Math.min(2.48, speed[0] + 0.20);
            if (travelled[0] >= maxDist) {
                flight[0].cancel();
                doubleChainHoldAndResolve(p, hook, key, direction, gen, hookYaw, hookPitch,
                        false, false, false, start);
            }
        }, 0L, 1L);
    }

    private void doubleChainHoldAndResolve(Player p, ItemDisplay hook, String key, Vector direction,
                                           int gen, float hookYaw, float hookPitch,
                                           boolean hit, boolean crossHit, boolean hitEntity,
                                           Location start) {
        PlayerState st = s.state(p);
        Location parked = start.clone().add(direction.clone().multiply(27.0));
        parked.setYaw(hookYaw);
        parked.setPitch(hookPitch);

        final int[] hold = {0};
        final BukkitTask[] waiter = new BukkitTask[1];
        waiter[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            if (!p.isOnline() || !st.doubleChainRunning || st.doubleChainGeneration != gen) {
                waiter[0].cancel();
                return;
            }
            if (!alive(hook)) {
                waiter[0].cancel();
                if (!st.slamDetachedGrace) {
                    abortHookBoundRope(p, key, true);
                }
                return;
            }
            st.chainHeartbeatMs = nowMs();
            if (hold[0] < 4) {
                hold[0]++;
                if (!hit) {
                    hook.teleport(parked);
                    ropeLine(p, parked, key);
                } else {
                    ropeLine(p, hook.getLocation(), key);
                }
                return;
            }
            if (!st.primaryChainResolved) {
                ropeLine(p, hook.getLocation(), key);
                return;
            }
            waiter[0].cancel();
            RopeState r = s.ropes.get(key);
            if (r != null) {
                r.follow = true;
            }
            if (crossHit && st.skyCross != null) {
                ChainMeta hm = s.chainMeta.get(hook.getUniqueId());
                if (hm != null) {
                    hm.hitCross = true;
                }
                Location anchor = st.skyCross.clone();
                boolean[] airborne = {false};
                BukkitTask[] pullTask = new BukkitTask[1];
                pullTask[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
                    if (!p.isOnline() || !st.doubleChainRunning || st.doubleChainGeneration != gen) {
                        pullTask[0].cancel();
                        return;
                    }
                    if (!alive(hook)) {
                        pullTask[0].cancel();
                        abortHookBoundRope(p, key, true);
                        return;
                    }
                    st.chainHeartbeatMs = nowMs();
                    Location chl = anchor.clone();
                    chl.setYaw(hookYaw);
                    chl.setPitch(hookPitch);
                    hook.teleport(chl);
                    ropeLine(p, chl, key);
                    chainReelStep(p);
                    Location torso = p.getLocation().clone().add(0, 1, 0);
                    if (torso.getWorld() == null || !torso.getWorld().equals(anchor.getWorld())) {
                        pullTask[0].cancel();
                        finishDoubleChain(p, hook, key, gen);
                        return;
                    }
                    if (!Bliss.isOnGround(p)) {
                        airborne[0] = true;
                    }
                    if (torso.distance(anchor) <= 5.0 || (airborne[0] && Bliss.isOnGround(p))) {
                        pullTask[0].cancel();
                        ropeReturn(p, hook, key, direction, gen, () -> finishDoubleChain(p, hook, key, gen));
                        return;
                    }
                    ropePull(p, anchor, 0.57, key);
                }, 0L, 1L);
            } else {
                ropeReturn(p, hook, key, direction, gen, () -> finishDoubleChain(p, hook, key, gen));
            }
        }, 0L, 1L);
    }

    private void finishDoubleChain(Player p, ItemDisplay hook, String key, int gen) {
        PlayerState st = s.state(p);
        if (st.doubleChainGeneration != gen) {
            return;
        }
        RopeState r = s.ropes.remove(key);
        if (r != null) {
            for (ItemDisplay seg : r.links) {
                ChainMeta sm = s.chainMeta.get(seg.getUniqueId());
                if (sm != null) {
                    sm.impactSoundPlayed = true;
                }
                if (alive(seg)) {
                    seg.remove();
                }
                removeEntityMeta(seg, st);
            }
            r.links.clear();
        }
        Location hl = alive(hook) ? hook.getLocation() : p.getLocation();
        if (alive(hook)) {
            hook.remove();
        }
        removeEntityMeta(hook, st);
        playSound(p.getLocation(), "block.chain.break", 0.9f, 0.000000001f);
        playSound(hl, "block.chain.break", 0.8f, 0.000000001f);
        st.doubleChainSideX = 0;
        st.doubleChainSideZ = 0;
        st.primaryChainHitBlock = false;
        st.doubleChainRunning = false;
    }

    // ==================================================================
    // Primary Chain (castRope -> flight -> cross / entity / block reel)
    // ==================================================================

    public void castPrimaryChain(Player p) {
        PlayerState st = s.state(p);
        if (s.cooldownReady(p, 3)) {
            st.lastLeftClickMs = nowMs();
        }
        int charges = s.getCharges(p);
        if (charges <= 0 || st.activeChain) {
            return;
        }
        cleanupChainEntities(p);
        final int gen = ++st.chainGeneration;
        st.chainCancel = false;
        st.primaryChainResolved = false;
        st.primaryChainHitBlock = false;
        s.setActiveChain(p, true);
        st.chainStartedAtMs = nowMs();
        st.chainHeartbeatMs = nowMs();
        st.doubleChainFirstShotAtMs = nowMs();
        st.doubleChainUsed = false;
        st.slamPending = false;
        charges--;
        if (charges <= 0) {
            charges = 0;
            s.applyChainExhaustionCooldown(p);
        }
        s.setCharges(p, charges);
        if (charges < 2) {
            s.startChargeRecharge(p);
        }
        playSound(p.getLocation(), "block.chain.place", 0.4f, 0.87f);
        playSound(p.getLocation().clone().add(0, 0.78, 0), "block.chain.place", 0.4f, 0.87f);
        st.chainOriginLocation = p.getLocation().clone();
        Vector aim = safeDir(p.getLocation().getDirection());
        st.chainInitialDirection = aim.clone();
        st.chainInitialYaw = p.getLocation().getYaw();
        st.slamAimDirection = aim.clone();
        st.slamPlayerPitch = p.getLocation().getPitch();

        castRope(p, gen);
    }

    private void castRope(Player p, int generation) {
        PlayerState st = s.state(p);
        st.hookReelCancelled = false;
        st.slamComboPriorDamage.clear();
        st.slamAborted = false;
        st.slamDamageApplied.clear();
        st.slamDamageBudget.clear();
        st.slamCastResolved.clear();
        st.slamHookBroken = false;
        st.slamLandingFallCap = -1;
        st.slamLandingMovementCap = -1;
        st.slamLandingReelCap = -1;
        st.slamPeakFallSpeed = 0;
        st.slamPeakHorizontalSpeed = 0;
        st.slamPeakReelSpeed = 0;
        st.reelPeak = 0;
        st.reelAccelerationRamp = 0.12;
        st.reelSpeed = 0;
        st.reelForce = 0;
        st.reelEstimatedStrength = 0;
        st.reelLoc = p.getLocation();
        st.reelPeakSpeed = 0;
        st.slamObservedDirection = null;
        st.slamObservedSpeed = 0;
        st.slamObservedHorizontalTravel = 0;
        st.slamObservedDownTravel = 0;
        st.slamPlayerPitch = p.getLocation().getPitch();

        final String key = primaryKey(p);
        final Location start = p.getLocation().clone().add(0, 0.82, 0);
        final Vector direction = safeDir(p.getLocation().getDirection());
        st.chainInitialDirection = direction.clone();
        st.chainInitialYaw = p.getLocation().getYaw();
        final float hookYaw = yawOf(direction);
        final float hookPitch = pitchOf(direction);

        ItemDisplay hook = spawnTaggedDisplay(start);
        hook.setInvulnerable(true);
        st.hookHardAborted = false;
        RopeState rope = new RopeState();
        rope.hook = hook;
        rope.origin = start.clone();
        s.ropes.put(key, rope);
        s.hookWatchPlayers.add(p.getUniqueId());
        ropeDisplay(hook, true);
        st.chainEntities.add(hook);
        s.globalChains.add(hook);
        ChainMeta hm = new ChainMeta(p.getUniqueId(), generation);
        hm.isHook = true;
        hm.hookYaw = hookYaw;
        hm.hookPitch = hookPitch;
        hm.hookDirection = direction.clone();
        s.chainMeta.put(hook.getUniqueId(), hm);

        st.multiPierceInFlight = true;
        st.multiVictimReelStarted = false;
        clearHangComboMaps(st);

        // Snapshot settings for this flight; reject invalid values that could
        // stall a flight or create unbounded collision/particle workloads.
        double initialSpeed = chainSetting("chain-speed-start", 1.35, 0.05, 10);
        double maxSpeed = chainSetting("chain-speed-max", 2.48, 0.05, 10);
        double speedRamp = chainSetting("chain-speed-ramp", 0.2, 0, 5);
        int pierceTicks = (int) chainSetting("chain-pierce-ticks", 40, 0, 200);
        int reelDelay = (int) chainSetting("chain-reel-delay", 4, 0, 100);
        double hitDamage = chainSetting("dmg-AuratusChain-1", 4, 0, 100);
        final List<LivingEntity> pierced = new ArrayList<>();
        final double[] travelled = {0.0};
        final double[] speed = {initialSpeed};
        final int[] travelTicks = {0};
        final int[] reelStartTick = {0};
        final double[] nextEntitySample = {0.40};
        final String[] hitType = {"none"};
        final Location[] point = {start.clone()};
        final Location[] anchor = {start.clone()};

        final BukkitTask[] flight = new BukkitTask[1];
        flight[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            if (!p.isOnline() || !chainGenerationValid(p, generation)) {
                flight[0].cancel();
                st.multiPierceInFlight = false;
                st.primaryChainResolved = true;
                s.ropes.remove(key);
                return;
            }
            if (!alive(hook)) {
                flight[0].cancel();
                abortHookBoundRope(p, key, true);
                return;
            }
            if (!pierced.isEmpty() && travelTicks[0] >= reelStartTick[0]) {
                flight[0].cancel();
                onPrimaryFlightComplete(p, hook, key, direction, generation, hookYaw, hookPitch,
                        hitType[0], point[0], anchor[0], pierced);
                return;
            }
            st.chainHeartbeatMs = nowMs();
            int t = ++travelTicks[0];
            double prev = travelled[0];
            travelled[0] = Math.min(160.0, travelled[0] + speed[0]);

            List<LivingEntity> cands = new ArrayList<>();
            if (t <= pierceTicks) {
                Location mid = start.clone().add(direction.clone().multiply((prev + travelled[0]) * 0.5));
                double qr = (travelled[0] - prev) * 0.5 + 2.1;
                for (Entity e : mid.getWorld().getNearbyEntities(mid, qr, qr, qr)) {
                    if (e instanceof LivingEntity le && le != p && !(le instanceof ArmorStand)
                            && !isTrusted(p, le)
                            && (!(le instanceof Player target) || (target.getGameMode() != GameMode.CREATIVE
                            && target.getGameMode() != GameMode.SPECTATOR))) {
                        cands.add(le);
                    }
                }
            }

            for (double sd = prev + 0.20; sd <= travelled[0] && "none".equals(hitType[0]); sd += 0.20) {
                Location sl = start.clone().add(direction.clone().multiply(sd));
                Location cc = st.skyCross;
                if (cc != null && cc.getWorld().equals(sl.getWorld())) {
                    if (sl.getBlock().getType() == Material.BARRIER && sl.distance(cc) <= 3.0) {
                        hitType[0] = "crossTop";
                        point[0] = sl;
                        anchor[0] = cc.clone();
                        break;
                    }
                    if (sc.isOwnCrossHit(p, sl)) {
                        hitType[0] = "cross";
                        point[0] = sl;
                        anchor[0] = sc.findOwnCrossAnchor(p, sl);
                        break;
                    }
                }
                if (isSolidBlock(sl)) {
                    Location back = sl.clone();
                    for (int b = 0; b < 12 && isSolidBlock(back); b++) {
                        back.add(direction.clone().multiply(-0.20));
                    }
                    back.add(direction.clone().multiply(-0.25));
                    hitType[0] = "block";
                    point[0] = back;
                    anchor[0] = back.clone();
                    break;
                }
                if (t <= pierceTicks && sd >= nextEntitySample[0]) {
                    nextEntitySample[0] = sd + 0.40;
                    for (LivingEntity cand : cands) {
                        if (!alive(cand) || pierced.contains(cand)) {
                            continue;
                        }
                        double ft = (sd - prev) / speed[0];
                        Location fl = cand.getLocation().clone().add(0, 0.9, 0)
                                .add(cand.getVelocity().multiply(ft));
                        if (fl.getWorld() != null && fl.getWorld().equals(sl.getWorld())
                                && fl.distance(sl) <= 1.30) {
                            if (pierced.isEmpty()) {
                                reelStartTick[0] = t + reelDelay;
                            }
                            pierced.add(cand);
                            Location hitLoc = cand.getLocation().clone().add(0, 0.9, 0);
                            UUID vid = cand.getUniqueId();
                            st.slamComboPriorDamage.put(vid, hitDamage);
                            st.slamDamageBudget.put(vid, hitDamage);
                            slamTrueDamage(cand, hitDamage);
                            s.recordChainHit(p, cand);
                            playChainEntityHitSound(hitLoc);
                        }
                    }
                }
            }

            Location hl = !"none".equals(hitType[0]) ? point[0].clone()
                    : start.clone().add(direction.clone().multiply(travelled[0]));
            if ("cross".equals(hitType[0])) {
                hl.add(0, 0.20, 0);
                setDisplayTranslation(hook, 0f, 0.08f, 0f);
            }
            hl.setYaw(hookYaw);
            hl.setPitch(hookPitch);
            hook.setTeleportDuration(1);
            hook.setInterpolationDuration(2);
            hook.teleport(hl);
            ropeLine(p, hl, key);
            chainStep(p, hl);

            if (!"none".equals(hitType[0]) || travelled[0] >= 160.0) {
                flight[0].cancel();
                // If pierced targets exist and reelDelay hasn't elapsed, wait remaining ticks first
                int waitTicks = (!pierced.isEmpty() && travelTicks[0] < reelStartTick[0])
                        ? (reelStartTick[0] - travelTicks[0]) : 0;
                if (waitTicks > 0) {
                    delayThenResolve(p, hook, key, direction, generation, hookYaw, hookPitch,
                            hitType[0], point[0], anchor[0], pierced, waitTicks);
                } else {
                    onPrimaryFlightComplete(p, hook, key, direction, generation, hookYaw, hookPitch,
                            hitType[0], point[0], anchor[0], pierced);
                }
                return;
            }
            for (LivingEntity pe : pierced) {
                if (alive(pe)) {
                    pe.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 2, 2, false, false, true));
                    pe.setVelocity(new Vector(0, 0, 0));
                }
            }
            speed[0] = AuratusCombatMath.nextChainSpeed(speed[0], maxSpeed, speedRamp);
        }, 0L, 1L);
    }

    private static double chainSetting(String key, double fallback, double min, double max) {
        return AuratusCombatMath.boundedNumber(Vars.get("bcfg::auratus::" + key), fallback, min, max);
    }

    private void delayThenResolve(Player p, ItemDisplay hook, String key, Vector direction,
                                  int generation, float hookYaw, float hookPitch,
                                  String hitType, Location point, Location anchor,
                                  List<LivingEntity> pierced, int ticks) {
        final int[] rem = {ticks};
        final BukkitTask[] waiter = new BukkitTask[1];
        waiter[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            if (!p.isOnline() || !chainGenerationValid(p, generation)) {
                waiter[0].cancel();
                s.state(p).multiPierceInFlight = false;
                return;
            }
            if (!alive(hook)) {
                waiter[0].cancel();
                abortHookBoundRope(p, key, true);
                return;
            }
            ropeLine(p, hook.getLocation(), key);
            chainStep(p, hook.getLocation());
            for (LivingEntity pe : pierced) {
                if (alive(pe)) {
                    pe.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 2, 2, false, false, true));
                    pe.setVelocity(new Vector(0, 0, 0));
                }
            }
            if (--rem[0] <= 0) {
                waiter[0].cancel();
                onPrimaryFlightComplete(p, hook, key, direction, generation, hookYaw, hookPitch,
                        hitType, point, anchor, pierced);
            }
        }, 0L, 1L);
    }

    private void onPrimaryFlightComplete(Player p, ItemDisplay hook, String key, Vector direction,
                                         int generation, float hookYaw, float hookPitch,
                                         String hitType, Location point, Location anchor,
                                         List<LivingEntity> pierced) {
        PlayerState st = s.state(p);
        if (!chainGenerationValid(p, generation)) {
            st.multiPierceInFlight = false;
            return;
        }
        st.primaryChainResolved = true;
        if (pierced.isEmpty()) {
            st.multiPierceInFlight = false;
        } else {
            hitType = "entity";
            LivingEntity first = pierced.get(0);
            if (alive(first)) {
                point = first.getLocation().clone().add(0, 0.9, 0);
                anchor = point.clone();
                st.hangComboTarget = first;
            }
            st.hangComboTargets.clear();
            for (LivingEntity le : pierced) {
                if (alive(le)) {
                    st.hangComboTargets.add(le);
                }
            }
        }

        if ("block".equals(hitType)) {
            if (sc.isOwnCrossHit(p, point)) {
                hitType = "crossTop";
                anchor = st.skyCross != null ? st.skyCross.clone() : point.clone();
            } else {
                st.primaryChainHitBlock = true;
                playChainBlockHitSound(point);
                playSound(point, "block.chain.hit", 1.0f, 0.8f);
            }
        } else if ("cross".equals(hitType) || "crossTop".equals(hitType)) {
            playChainBlockHitSound(point);
            playSound(point, "block.chain.hit", 1.0f, 1.0f);
            hitType = "crossTop";
        }

        if ("block".equals(hitType) || "crossTop".equals(hitType)) {
            playSound(p.getLocation(), "block.chain.break", 0.9f, 0.000000001f);
            playSound(point, "block.chain.break", 0.8f, 0.000000001f);
        }

        if ("crossTop".equals(hitType)) {
            runCrossSelfReel(p, hook, key, direction, generation, hookYaw, hookPitch,
                    st.skyCross != null ? st.skyCross.clone() : anchor);
        } else if ("none".equals(hitType)) {
            Location bl = alive(hook) ? hook.getLocation() : p.getLocation();
            playSound(p.getLocation(), "block.chain.break", 0.9f, 0.000000001f);
            playSound(bl, "block.chain.break", 0.8f, 0.000000001f);
            ChainMeta hm = s.chainMeta.get(hook.getUniqueId());
            if (hm != null) {
                hm.impactSoundPlayed = true;
            }
            RopeState r = s.ropes.get(key);
            if (r != null) {
                for (ItemDisplay seg : r.links) {
                    ChainMeta sm = s.chainMeta.get(seg.getUniqueId());
                    if (sm != null) {
                        sm.impactSoundPlayed = true;
                    }
                }
            }
            if (st.chainGeneration == generation) {
                cancelActiveChain(p);
            }
        } else if ("entity".equals(hitType)) {
            runMultiEntityReel(p, hook, key, direction, generation, hookYaw, hookPitch, pierced);
        } else {
            runBlockSelfReel(p, hook, key, direction, generation, hookYaw, hookPitch, anchor, point);
        }
    }

    // ------------------------------------------------------------------
    // Cross Self-Reel
    // ------------------------------------------------------------------

    private void runCrossSelfReel(Player p, ItemDisplay hook, String key, Vector direction,
                                  int generation, float hookYaw, float hookPitch, Location anchor) {
        PlayerState st = s.state(p);
        ChainMeta hm = s.chainMeta.get(hook.getUniqueId());
        if (hm != null) {
            hm.hitCross = true;
        }
        st.reeling = true;
        st.reelType = "cross";
        st.reelSpeed = 0;
        st.reelForce = 0;
        st.reelAccelerationRamp = 0;
        st.reelEstimatedStrength = 0;
        st.reelLoc = p.getLocation();
        RopeState r = s.ropes.get(key);
        if (r != null) {
            r.follow = true;
        }
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            if (!p.isOnline() || !chainGenerationValid(p, generation)) {
                task[0].cancel();
                return;
            }
            if (!alive(hook)) {
                task[0].cancel();
                abortHookBoundRope(p, key, true);
                return;
            }
            st.chainHeartbeatMs = nowMs();
            Location hl = anchor.clone();
            hl.setYaw(hookYaw);
            hl.setPitch(hookPitch);
            hook.teleport(hl);
            ropeLine(p, hl, key);
            chainReelStep(p);
            Location torso = p.getLocation().clone().add(0, 1, 0);
            if (torso.getWorld() == null || !torso.getWorld().equals(anchor.getWorld())) {
                task[0].cancel();
                abortHookBoundRope(p, key, true);
                return;
            }
            if (torso.distance(anchor) <= 5.0) {
                task[0].cancel();
                ropeReturn(p, hook, key, direction, generation, () -> cancelActiveChain(p));
                return;
            }
            ropePull(p, anchor, 0.57, key);
        }, 0L, 1L);
    }

    // ------------------------------------------------------------------
    // Multi-Pierce Entity Reel
    // ------------------------------------------------------------------

    private void runMultiEntityReel(Player p, ItemDisplay hook, String key, Vector direction,
                                    int generation, float hookYaw, float hookPitch,
                                    List<LivingEntity> pierced) {
        PlayerState st = s.state(p);
        st.hangComboTargets.clear();
        st.hangComboShieldVictimHit.clear();
        st.hangComboVictimProcessed.clear();
        st.hangComboShieldHitLoc = null;
        st.hangComboTarget = null;
        for (LivingEntity le : pierced) {
            if (alive(le)) {
                st.hangComboTargets.add(le);
                st.hangComboVictimReeling.add(le.getUniqueId());
                if (le instanceof Player lp) {
                    s.state(lp).reelFallProtection = true;
                    s.state(lp).reelFallProtectionGraceAtMs = 0L;
                }
            }
        }
        st.reeling = true;
        st.reelType = "entity";
        st.multiVictimReelActive = true;
        st.multiVictimReelStarted = true;
        RopeState r = s.ropes.get(key);
        if (r != null) {
            r.follow = true;
        }

        final Set<UUID> done = new HashSet<>();
        final Map<UUID, AuratusCombatMath.ReelProgress> progress = new HashMap<>();
        final int[] tick = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            if (!p.isOnline() || !alive(hook)) {
                task[0].cancel();
                if (!alive(hook)) {
                    abortHookBoundRope(p, key, true);
                }
                finishEntityReel(p, hook, key, direction, generation, pierced);
                return;
            }
            st.chainHeartbeatMs = nowMs();
            boolean hookUpdated = false;
            for (LivingEntity victim : pierced) {
                UUID vid = victim.getUniqueId();
                if (!alive(victim)) {
                    done.add(vid);
                    st.hangComboVictimReeling.remove(vid);
                    if (victim instanceof Player vp) {
                        s.state(vp).reelFallProtection = false;
                        s.state(vp).reelFallProtectionGraceAtMs = 0L;
                    }
                    continue;
                }
                if (done.contains(vid)) {
                    continue;
                }
                if (st.hangComboShieldVictimHit.contains(vid)) {
                    done.add(vid);
                    st.hangComboVictimReeling.remove(vid);
                    st.hangComboHookTarget = victim;
                    continue;
                }
                Location casterBody = p.getLocation().clone().add(0, 0.9, 0);
                Location victimBody = victim.getLocation().clone().add(0, 0.9, 0);
                if (victimBody.getWorld() == null || !victimBody.getWorld().equals(casterBody.getWorld())) {
                    done.add(vid);
                    st.hangComboVictimReeling.remove(vid);
                    if (victim instanceof Player vp) s.releaseReelFallProtection(vp);
                    continue;
                }
                Location dest = casterBody;
                ItemDisplay shieldTarget = null;
                if (s.specialAbilityReady(p)) {
                    if (alive(st.shield1) && victimBody.getWorld().equals(st.shield1.getWorld())) {
                        shieldTarget = st.shield1;
                        dest = st.shield1.getLocation();
                    }
                    if (alive(st.shield2) && victimBody.getWorld().equals(st.shield2.getWorld())) {
                        Location d2 = st.shield2.getLocation();
                        if (shieldTarget == null || victimBody.distance(d2) < victimBody.distance(dest)) {
                            shieldTarget = st.shield2;
                            dest = d2;
                        }
                    }
                }
                Vector toward = dest.toVector().subtract(victimBody.toVector());
                double dist = toward.length();
                if (shieldTarget != null && dist <= 2.6) {
                    st.hangComboShieldVictimHit.add(vid);
                    st.hangComboVictimReeled.add(vid);
                    st.hangComboVictimReeling.remove(vid);
                    if (victim instanceof Player vp) {
                        s.releaseReelFallProtection(vp);
                    }
                    st.hangComboHookTarget = victim;
                    st.hangComboVictimHitLoc.put(vid, dest.clone());
                    st.hangComboShieldHitLoc = dest.clone();
                    Vector push = victim.getLocation().toVector().subtract(dest.toVector()).setY(0);
                    if (push.length() <= 0.001) {
                        push = victim.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
                    }
                    victim.setVelocity(push.length() > 0.001
                            ? push.normalize().multiply(1.65).setY(0.28)
                            : new Vector(0, 0.28, 0));
                    done.add(vid);
                } else if (shieldTarget == null
                        && victim.getWorld().equals(p.getWorld())
                        && victim.getLocation().distance(p.getLocation()) <= 1.0) {
                    victim.setVelocity(new Vector(0, 0, 0));
                    victim.setFallDistance(0);
                    done.add(vid);
                    st.hangComboVictimReeling.remove(vid);
                    if (victim instanceof Player vp) s.releaseReelFallProtection(vp);
                } else if (dist > 0.001) {
                    double casterGap = casterBody.distance(victimBody);
                    if (progress.computeIfAbsent(vid, ignored -> new AuratusCombatMath.ReelProgress())
                            .stalled(casterGap)) {
                        done.add(vid);
                        st.hangComboVictimReeling.remove(vid);
                        if (victim instanceof Player vp) s.releaseReelFallProtection(vp);
                        continue;
                    }
                    toward.normalize();
                    double pullSpd = Math.min(2.05, 1.12 + dist * 0.032);
                    pullSpd = Math.min(pullSpd, Math.max(0.35, dist * 0.5));
                    victim.setFallDistance(0);
                    Vector vel = victim.getVelocity().multiply(0.22).add(toward.multiply(pullSpd * 0.78));
                    if (victim instanceof Player vp) {
                        pullPlayerToward(vp, dest, 1.12);
                    } else {
                        victim.setVelocity(vel);
                    }
                    if (st.hangComboHookTarget == null && !hookUpdated) {
                        Location hl = victim.getLocation().clone().add(0, 0.90, 0);
                        hl.setYaw(hookYaw);
                        hl.setPitch(hookPitch);
                        hook.teleport(hl);
                        ropeLine(p, hl, key);
                        chainReelStep(p);
                        hookUpdated = true;
                    }
                    if (victim instanceof Player) {
                        reelStep(victim);
                    }
                }
            }
            if (alive(st.hangComboHookTarget)) {
                followHangRopeTarget(p, hook, key, hookYaw, hookPitch);
            }
            ChainMeta hm = s.chainMeta.get(hook.getUniqueId());
            if (alive(hook) && hm != null && hook.getWorld().equals(p.getWorld())) {
                double distToCaster = hook.getLocation().distance(p.getLocation());
                if (st.slamAnchorBlockHit && st.reeling && distToCaster <= 0.7) {
                    hm.nearPlayerSinceMs = 0L;
                    hm.impactSoundPlayed = true;
                    deleteChainEntity(hook);
                    task[0].cancel();
                    finishEntityReel(p, hook, key, direction, generation, pierced);
                    return;
                }
                double near = chainSetting("chain-near", 7.7, 0, 64);
                double holdMillis = chainSetting("chain-hold-sneak", 270, 0, 10_000);
                if (distToCaster <= near) {
                    if (p.isSneaking()) {
                        hm.nearPlayerSinceMs = 0L;
                    } else if (hm.nearPlayerSinceMs <= 0L) {
                        hm.nearPlayerSinceMs = nowMs();
                    } else if (nowMs() - hm.nearPlayerSinceMs >= holdMillis
                            && !st.shieldChainComboRunning && st.hangComboHookTarget == null) {
                        hm.nearPlayerSinceMs = 0L;
                        task[0].cancel();
                        ropeReturn(p, hook, key, direction, generation, () -> {
                            if (alive(hook)) {
                                hm.impactSoundPlayed = true;
                                deleteChainEntity(hook);
                            }
                            finishEntityReel(p, hook, key, direction, generation, pierced);
                        });
                        return;
                    }
                } else {
                    hm.nearPlayerSinceMs = 0L;
                }
            }
            boolean allDone = ++tick[0] >= 600;
            if (!allDone) {
                allDone = true;
                for (LivingEntity v : pierced) {
                    if (alive(v) && !done.contains(v.getUniqueId())) {
                        allDone = false;
                        break;
                    }
                }
            }
            if (allDone) {
                task[0].cancel();
                finishEntityReel(p, hook, key, direction, generation, pierced);
            }
        }, 0L, 1L);
    }

    private void finishEntityReel(Player p, ItemDisplay hook, String key, Vector direction,
                                  int generation, List<LivingEntity> pierced) {
        PlayerState st = s.state(p);
        LivingEntity triggerVictim = null;
        for (LivingEntity v : st.hangComboTargets) {
            UUID vid = v.getUniqueId();
            if (alive(v) && st.hangComboShieldVictimHit.contains(vid)
                    && st.hangComboVictimReeled.contains(vid)
                    && !st.hangComboVictimProcessed.contains(vid)) {
                triggerVictim = v;
                break;
            }
        }
        if (triggerVictim != null && !st.sneakCrossPending && st.crossPhase == null
                && s.specialAbilityReady(p)) {
            st.hangComboTarget = triggerVictim;
            Location cl = st.hangComboVictimHitLoc.getOrDefault(triggerVictim.getUniqueId(),
                    st.hangComboShieldHitLoc != null ? st.hangComboShieldHitLoc
                            : (alive(st.shield1) ? st.shield1.getLocation() : p.getLocation()));
            st.hangComboShieldHitLoc = cl;
            if (!st.shieldChainComboRunning) {
                playSound(p.getLocation(), "entity.zombie.attack_iron_door", 2.0f, 1.5f);
                playSound(cl, "entity.zombie.attack_iron_door", 2.0f, 1.5f);
                sc.hangCombo(p);
            }
        }

        Runnable cleanup = () -> {
            st.multiPierceInFlight = false;
            Runnable postReturn = () -> {
                if (st.chainGeneration == generation && st.activeChain) {
                    cancelActiveChain(p);
                }
                st.multiVictimReelActive = false;
                st.multiVictimReelStarted = false;
                clearHangComboMaps(st);
                st.reeling = false;
                st.reelType = null;
                st.selfReel = false;
                for (LivingEntity le : pierced) {
                    if (le instanceof Player lp) {
                        s.releaseReelFallProtection(lp);
                    }
                }
            };
            if (alive(hook) && chainGenerationValid(p, generation)) {
                ropeReturn(p, hook, key, direction, generation, postReturn);
            } else {
                postReturn.run();
            }
        };

        if (st.shieldChainComboRunning) {
            BukkitTask[] waitHang = new BukkitTask[1];
            waitHang[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
                if (!st.shieldChainComboRunning || !p.isOnline()) {
                    waitHang[0].cancel();
                    cleanup.run();
                }
            }, 1L, 1L);
        } else {
            cleanup.run();
        }
    }

    // ------------------------------------------------------------------
    // Block Self-Reel & Hook-Zone Slam Window
    // ------------------------------------------------------------------

    private void runBlockSelfReel(Player p, ItemDisplay hook, String key, Vector direction,
                                  int generation, float hookYaw, float hookPitch,
                                  Location anchor, Location point) {
        PlayerState st = s.state(p);
        anchor.setYaw(hookYaw);
        anchor.setPitch(hookPitch);
        st.slamAnchorLocation = anchor.clone();
        st.slamAnchorHitLocation = point.clone();
        st.slamAnchorBlockHit = true;
        st.slamAnchorDirection = direction.clone();
        st.preSlamVelocity = p.getVelocity().setY(0);
        st.slamPeakFallSpeed = 0;
        st.slamPeakHorizontalSpeed = 0;
        st.slamPeakReelSpeed = 0;
        st.reelPeakSpeed = 0;
        st.reelPeak = 0;
        st.reelSpeed = 0;
        st.reelAccelerationRamp = 0;
        st.reelForce = 0;
        st.reelEstimatedStrength = 0;
        st.slamObservedDirection = null;
        st.slamObservedSpeed = 0;
        st.slamObservedHorizontalTravel = 0;
        st.slamObservedDownTravel = 0;
        st.slamWindowAtMs = 0L;
        st.slamPending = false;
        clearGroundSlamWindow(p.getUniqueId());
        st.slamNotSneakingSinceMs = 0L;
        st.slamRopeKey = key;
        st.reelFallProtection = true;
        st.reelFallProtectionGraceAtMs = 0L;
        st.slamHookVisualHidden = false;
        st.slamDetachedGrace = false;
        st.slamWindowExpired = false;
        st.groundSlamAtMs = nowMs();
        st.slamGraceActive = false;
        st.reeling = true;
        st.selfReel = true;
        st.reelType = "self-reel";
        st.reelLoc = p.getLocation();
        RopeState r = s.ropes.get(key);
        if (r != null) {
            r.follow = true;
        }

        final boolean[] wasAirborne = {false};
        final boolean[] inHookZone = {false};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(s.plugin, () -> {
            if (!p.isOnline() || !chainGenerationValid(p, generation)) {
                task[0].cancel();
                if (st.slamDetachedGrace) {
                    st.reeling = false;
                    st.reelType = null;
                    st.selfReel = false;
                }
                return;
            }
            if (!alive(hook) && !st.slamDetachedGrace) {
                task[0].cancel();
                abortHookBoundRope(p, key, true);
                return;
            }
            st.chainHeartbeatMs = nowMs();
            st.slamWindowAtMs = nowMs();
            if (!st.slamWindowExpired && st.groundSlamAtMs <= 0L) {
                st.groundSlamAtMs = nowMs();
            }
            st.groundSlamHook = hook;
            st.groundSlamKey = key;
            st.groundSlamGeneration = generation;
            st.groundSlamAnchor = anchor.clone();
            st.groundSlamDirection = direction.clone();
            st.groundSlamYaw = hookYaw;
            st.groundSlamPitch = hookPitch;
            if (!st.slamWindowExpired) {
                s.groundSlamPendingPlayers.add(p.getUniqueId());
            }

            if (!st.slamDetachedGrace && alive(hook)) {
                Location hl = anchor.clone();
                hl.setYaw(hookYaw);
                hl.setPitch(hookPitch);
                hook.teleport(hl);
                ropeLine(p, hl, key);
            }

            Location torso = p.getLocation().clone().add(0, 1, 0);
            if (torso.getWorld() == null || !torso.getWorld().equals(anchor.getWorld())) {
                task[0].cancel();
                abortHookBoundRope(p, key, true);
                return;
            }
            double distToAnchor = torso.distance(anchor);
            double proxDist = p.getLocation().distance(anchor);
            ChainMeta hm = s.chainMeta.get(hook.getUniqueId());
            if (proxDist <= 4.7 && hm != null && !hm.nearPlayerSoundPlayed) {
                playSound(p.getLocation(), "block.chain.break", 1.0f, 1.0f);
                hm.nearPlayerSoundPlayed = true;
            }

            trackSlamSneak(p);
            if (st.slamSneakHoldCancelled) {
                task[0].cancel();
                breakRejectedSlam(p, hook);
                return;
            }
            if (distToAnchor <= 7.7) {
                if (!st.slamHookVisualHidden) {
                    if (st.slamHookNearRadiusAtMs <= 0L) {
                        st.slamHookNearRadiusAtMs = nowMs();
                    } else if (nowMs() - st.slamHookNearRadiusAtMs >= 170L && !st.slamWindowExpired) {
                        if (!st.slamSneakArmed) {
                            task[0].cancel();
                            abortHookBoundRope(p, key, true);
                            return;
                        }
                        if (st.slamSneakHoldCancelled) {
                            task[0].cancel();
                            breakRejectedSlam(p, hook);
                            return;
                        }
                        st.slamGraceActive = true;
                        hideSlamHookVisual(p, hook, key);
                    }
                }
            } else {
                st.slamHookNearRadiusAtMs = 0L;
            }

            Vector vel = p.getVelocity();
            double fallNow = -vel.getY();
            if (fallNow > st.slamPeakFallSpeed) {
                st.slamPeakFallSpeed = fallNow;
            }
            double horizNow = vel.clone().setY(0).length();
            if (horizNow > st.slamPeakHorizontalSpeed) {
                st.slamPeakHorizontalSpeed = horizNow;
            }
            st.groundSlamPeakFall = st.slamPeakFallSpeed;
            st.groundSlamPeakHorizontal = st.slamPeakHorizontalSpeed;
            st.groundSlamPeakReel = st.slamPeakReelSpeed;
            st.groundSlamReelPeak = st.reelPeakSpeed;
            st.groundSlamReelStrength = st.reelEstimatedStrength;
            st.groundSlamObservedSpeed = st.slamObservedSpeed;

            if (!Bliss.isOnGround(p)) {
                wasAirborne[0] = true;
                if (p.isSneaking()) {
                    st.slamSneakArmed = true;
                }
                st.slamGroundedGraceAtMs = 0L;
            } else {
                if (st.slamWindowExpired) {
                    task[0].cancel();
                    ropeReturn(p, hook, key, direction, generation, () -> cancelActiveChain(p));
                    return;
                }
                if (slamLandingReady(p)) {
                    task[0].cancel();
                    st.slamPending = true;
                    Vector fdir = hm != null && hm.hookDirection != null ? hm.hookDirection : direction;
                    float fyaw = hm != null ? hm.hookYaw : hookYaw;
                    float fpitch = hm != null ? hm.hookPitch : hookPitch;
                    st.slamAimDirection = fdir.clone();
                    ropeSlam(p, anchor, hook, key, fdir, generation, fyaw, fpitch);
                    return;
                }
                if (p.isSneaking()) {
                    st.slamGroundedGraceAtMs = 0L;
                } else if (inHookZone[0]) {
                    if (st.slamGroundedGraceAtMs <= 0L) {
                        st.slamGroundedGraceAtMs = nowMs();
                    } else if (nowMs() - st.slamGroundedGraceAtMs > 670L) {
                        task[0].cancel();
                        ropeReturn(p, hook, key, direction, generation, () -> cancelActiveChain(p));
                        return;
                    }
                }
            }
            if (!inHookZone[0] && distToAnchor <= 1.7 && p.isSneaking()) {
                inHookZone[0] = true;
            }

            Vector pullDir = anchor.toVector().subtract(torso.toVector());
            if (pullDir.length() > 0.001) {
                pullDir.normalize();
                double towardSpd = Math.min(10.0, vel.dot(pullDir));
                if (towardSpd > st.slamPeakReelSpeed) {
                    st.slamPeakReelSpeed = towardSpd;
                }
                if (!st.slamDetachedGrace) {
                    ropePull(p, anchor, 0.57, key);
                    if (st.selfReel && (!inHookZone[0] || distToAnchor > 0.75)) {
                        reelStep(p);
                    }
                }
            }
        }, 0L, 1L);
    }
}
