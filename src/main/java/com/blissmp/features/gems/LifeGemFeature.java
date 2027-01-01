package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.BlissGemOps;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Java port of {@code Gems/life.sk} — the Life gem: Heart Drainer, Heart
 * Precinct / Life Circle group buffs, Heart Lock, the Vitality Vortex block
 * conversion, and the layered max-health recalculation system
 * (base + precinct + circle + drainer deltas).
 * Skript bare-condition lines are chained as guards on the statements that
 * follow them.
 */
public class LifeGemFeature implements Feature {

    static BlissMP plugin;

    /* Player-keyed sets (Skript lists) */
    static final Set<UUID> DRAINER_PLAYERS = ConcurrentHashMap.newKeySet();
    static final Set<UUID> DRAINER_AFFECTED = ConcurrentHashMap.newKeySet();
    static final Set<UUID> LOCK_PLAYERS = ConcurrentHashMap.newKeySet();
    static final Set<UUID> CIRCLE_OWNERS = ConcurrentHashMap.newKeySet();
    static final Set<UUID> CIRCLE_AFFECTED = ConcurrentHashMap.newKeySet();
    static final Set<UUID> CIRCLE_CANDIDATES = ConcurrentHashMap.newKeySet();
    static final Set<UUID> PRECINCT_DRAIN_PLAYERS = ConcurrentHashMap.newKeySet();

    static final Color LIFE_PINK = Color.fromRGB(254, 4, 180);
    static final Color LIFE_DEEP = Color.fromRGB(255, 20, 147);
    private static long nextHeartLockVisualWarning;
    private static long nextPrecinctVisualWarning;
    private static long nextLifeCircleVisualWarning;
    private static long nextLifeVortexVisualWarning;
    private Listener listener;
    private LifePrecinctVisual precinctVisuals;
    private final List<org.bukkit.scheduler.BukkitTask> scheduledTasks = new ArrayList<>();

    @Override
    public String name() {
        return "Gems/life.sk";
    }

    @Override
    public void enable(BlissMP p) {
        plugin = p;
        precinctVisuals = new LifePrecinctVisual(p);
        listener = new Handler(precinctVisuals);
        Bukkit.getPluginManager().registerEvents(listener, plugin);

        // every 1 tick: Heart Drainer zone application
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (DRAINER_PLAYERS.isEmpty()) return;
            for (UUID owner : List.copyOf(DRAINER_PLAYERS)) {
                Player drainerOwner = Bukkit.getPlayer(owner);
                if (drainerOwner == null || !drainerOwner.isOnline()) {
                    DRAINER_PLAYERS.remove(owner);
                    continue;
                }
                if (!Boolean.TRUE.equals(Vars.getTemp("-LifeHeartDrainerActive::" + owner))) {
                    DRAINER_PLAYERS.remove(owner);
                    continue;
                }
                Object radiusObj = Vars.getTemp("-LifeHeartDrainerRadius::" + owner);
                Object centerObj = Vars.getTemp("-LifeHeartDrainerCenter::" + owner);
                if (!(radiusObj instanceof Number) || !(centerObj instanceof org.bukkit.Location center)) {
                    continue;
                }
                double radius = ((Number) radiusObj).doubleValue();
                for (Player loop : center.getWorld().getNearbyPlayers(center, radius)) {
                    if (loop.getUniqueId().equals(owner)) continue;
                    if (Bliss.isTrusted(drainerOwner, loop)) continue;
                    UUID luuid = loop.getUniqueId();
                    if (Boolean.TRUE.equals(Vars.get("HeartPrecinctDrain::" + luuid))) continue;
                    if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartLockActive::" + luuid))) continue;
                    if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartDrainer::" + luuid))) continue;
                    if (!Vars.isTempSet("-LifeHealthBaseMax::" + luuid)) {
                        Vars.setTemp("-LifeHealthBaseMax::" + luuid, lifeNormalMax(loop));
                    }
                    Vars.setTemp("-LifeHeartDrainer::" + luuid, true);
                    DRAINER_AFFECTED.add(luuid);
                    Vars.setTemp("-LifeHeartDrainerAppliedAt::" + luuid, Instant.now());
                    Vars.setTemp("-LifeHeartDrainerDelta::" + luuid, -2);
                    Vars.set("HeartLocked::" + luuid, true);
                    lifeRecalculateHealth(loop);
                    Vars.set("HeartLockMax::" + luuid, getMaxHealthHearts(loop));
                    loop.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>Your heart count has been reduced by <##FE04B4>2 hearts <##B8FFFB>for <##FE04B4>20 seconds."));
                }
            }
        }, 1L, 1L));

        // every 1 second: drainer affected expiry (20s)
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (DRAINER_AFFECTED.isEmpty()) return;
            for (UUID uuid : List.copyOf(DRAINER_AFFECTED)) {
                Player affected = Bukkit.getPlayer(uuid);
                if (affected == null || !affected.isOnline()) { DRAINER_AFFECTED.remove(uuid); continue; }
                if (!Boolean.TRUE.equals(Vars.getTemp("-LifeHeartDrainer::" + uuid))) {
                    DRAINER_AFFECTED.remove(uuid);
                    continue;
                }
                Object appliedAt = Vars.getTemp("-LifeHeartDrainerAppliedAt::" + uuid);
                if (appliedAt instanceof Instant inst
                        && !inst.plusSeconds(20).isAfter(Instant.now())) {
                    Vars.deleteTemp("-LifeHeartDrainer::" + uuid);
                    Vars.deleteTemp("-LifeHeartDrainerAppliedAt::" + uuid);
                    Vars.deleteTemp("-LifeHeartDrainerDelta::" + uuid);
                    Vars.delete("HeartLockMax::" + uuid);
                    Vars.set("HeartLocked::" + uuid, false);
                    lifeRecalculateHealth(affected);
                    DRAINER_AFFECTED.remove(uuid);
                }
            }
        }, 20L, 20L));

        // every 1 tick: Heart Precinct drain expiry (30s)
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (PRECINCT_DRAIN_PLAYERS.isEmpty()) return;
            for (UUID uuid : List.copyOf(PRECINCT_DRAIN_PLAYERS)) {
                Player affected = Bukkit.getPlayer(uuid);
                if (affected == null || !affected.isOnline()) { PRECINCT_DRAIN_PLAYERS.remove(uuid); continue; }
                if (!Boolean.TRUE.equals(Vars.get("HeartPrecinctDrain::" + uuid))) {
                    PRECINCT_DRAIN_PLAYERS.remove(uuid);
                    continue;
                }
                Object appliedAt = Vars.get("HeartPrecinctAppliedAt::" + uuid);
                if (appliedAt instanceof Instant inst
                        && !inst.plusSeconds(30).isAfter(Instant.now())) {
                    Vars.delete("HeartPrecinctDrain::" + uuid);
                    Vars.delete("HeartPrecinctAppliedAt::" + uuid);
                    Vars.delete("HeartPrecinctDelta::" + uuid);
                    Vars.deleteTemp("-LifeHealthPrecinctDelta::" + uuid);
                    lifeRecalculateHealth(affected);
                    PRECINCT_DRAIN_PLAYERS.remove(uuid);
                }
            }
        }, 1L, 1L));

        // every 5 seconds: reset max health for players with no locks/deltas
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player loop : Bukkit.getOnlinePlayers()) {
                UUID uuid = loop.getUniqueId();
                if (Boolean.TRUE.equals(Vars.get("HeartLocked::" + uuid))) continue;
                if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartLockActive::" + uuid))) continue;
                if (Boolean.TRUE.equals(Vars.get("HeartPrecinctDrain::" + uuid))) continue;
                if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartDrainer::" + uuid))) continue;
                if (Vars.isTempSet("-LifeHealthCircleOwner::" + uuid)) continue;
                double base = lifeNormalMax(loop);
                Vars.setTemp("-LifeHealthBaseMax::" + uuid, base);
                if (Math.abs(getBaseMaxHealthHearts(loop) - base) > 1e-6) {
                    setMaxHealthHearts(loop, base);
                }
            }
        }, 100L, 100L));

        // every 2 ticks: Life Circle candidate assignment/diffing
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            List<UUID> previous = List.copyOf(CIRCLE_AFFECTED);
            CIRCLE_CANDIDATES.clear();
            for (UUID old : previous) {
                Vars.deleteTemp("-LifeCircleCandidateDelta::" + old);
                Vars.deleteTemp("-LifeCircleCandidateOwner::" + old);
                Vars.deleteTemp("-LifeCircleCandidateRegen::" + old);
                Vars.deleteTemp("-LifeCircleCandidateLocked::" + old);
            }
            for (UUID owner : List.copyOf(CIRCLE_OWNERS)) {
                Player circleOwner = Bukkit.getPlayer(owner);
                if (circleOwner == null || !circleOwner.isOnline()) continue;
                if (!Boolean.TRUE.equals(Vars.getTemp("-LifeCircleActive::" + owner))) continue;
                Object radiusObj = Vars.getTemp("-LifeCircleActiveRadius::" + owner);
                if (!(radiusObj instanceof Number)) continue;
                double radius = ((Number) radiusObj).doubleValue();
                for (Player loop : circleOwner.getWorld().getNearbyPlayers(circleOwner.getLocation(), radius)) {
                    if (circleOwner.getLocation().distance(loop.getLocation()) <= radius) {
                        lifeCircleAssignCandidate(circleOwner, loop);
                    }
                }
            }
            List<UUID> current = List.copyOf(CIRCLE_CANDIDATES);
            for (UUID v : current) {
                Player vp = Bukkit.getPlayer(v);
                if (vp != null) lifeCircleApplyCandidate(vp, true);
            }
            for (UUID v : previous) {
                if (!current.contains(v)) {
                    Player vp = Bukkit.getPlayer(v);
                    if (vp != null) lifeCircleApplyCandidate(vp, false);
                }
            }
            CIRCLE_AFFECTED.clear();
            for (UUID v : current) {
                Player vp = Bukkit.getPlayer(v);
                if (vp != null && vp.isOnline()) CIRCLE_AFFECTED.add(v);
            }
        }, 2L, 2L));

        // every 1 tick: Heart Lock expiry (20s) + line visual (first 2s)
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (LOCK_PLAYERS.isEmpty()) return;
            for (UUID uuid : List.copyOf(LOCK_PLAYERS)) {
                Player locked = Bukkit.getPlayer(uuid);
                if (locked == null || !locked.isOnline()) { LOCK_PLAYERS.remove(uuid); continue; }
                if (!Boolean.TRUE.equals(Vars.getTemp("-LifeHeartLockActive::" + uuid))) {
                    LOCK_PLAYERS.remove(uuid);
                    continue;
                }
                Object appliedAt = Vars.getTemp("-LifeHeartLockAppliedAt::" + uuid);
                if (appliedAt instanceof Instant inst
                        && !inst.plusSeconds(20).isAfter(Instant.now())) {
                    Vars.deleteTemp("-LifeHeartLockActive::" + uuid);
                    Vars.deleteTemp("-LifeHeartLockMax::" + uuid);
                    Vars.deleteTemp("-LifeHeartLockAppliedAt::" + uuid);
                    Vars.deleteTemp("-LifeHeartLockLineAppliedAt::" + uuid);
                    Vars.deleteTemp("-LifeHeartLockCaster::" + uuid);
                    lifeRecalculateHealth(locked);
                    locked.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>Your &f\u2665\u2665<##FE04B4>Heart Lock <##B8FFFB>has expired."));
                    LOCK_PLAYERS.remove(uuid);
                } else {
                    Object lineAt = Vars.getTemp("-LifeHeartLockLineAppliedAt::" + uuid);
                    if (lineAt instanceof Instant lin
                            && !lin.plusSeconds(2).isBefore(Instant.now())) {
                        Object casterObj = Vars.getTemp("-LifeHeartLockCaster::" + uuid);
                        if (casterObj instanceof String cuuid) {
                            try {
                                Player caster = Bukkit.getPlayer(UUID.fromString(cuuid));
                                if (caster != null && caster.isOnline()) {
                                    try { lifeHeartLockLine(caster, locked); }
                                    catch (RuntimeException ex) { warnHeartLockVisual(ex); }
                                }
                            } catch (IllegalArgumentException ignored) {
                                Vars.deleteTemp("-LifeHeartLockCaster::" + uuid);
                            }
                        }
                    }
                }
            }
        }, 1L, 1L));
    }

    @Override
    public void disable() {
        if (listener != null) {
            if (listener instanceof Handler handler) {
                handler.active = false;
                handler.pendingConsumes.clear();
                handler.pendingBonemeal.clear();
                handler.stopVortex();
                handler.stopAllCircles();
                handler.vortexClicks.clear();
            }
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (org.bukkit.scheduler.BukkitTask t : scheduledTasks) {
            if (t != null && !t.isCancelled()) t.cancel();
        }
        scheduledTasks.clear();
        if (precinctVisuals != null) precinctVisuals.disable();
        precinctVisuals = null;
        DRAINER_PLAYERS.clear();
        DRAINER_AFFECTED.clear();
        LOCK_PLAYERS.clear();
        CIRCLE_OWNERS.clear();
        CIRCLE_AFFECTED.clear();
        CIRCLE_CANDIDATES.clear();
        PRECINCT_DRAIN_PLAYERS.clear();
    }

    /* ------------------------------------------------------------------ */
    /* Health system                                                       */
    /* ------------------------------------------------------------------ */

    /** LifeNormalMax: 10, 20 with a dragon egg, + {hearts::uuid} in dragon games. */
    static double lifeNormalMax(Player p) {
        boolean hasEgg = p.getInventory().contains(Material.DRAGON_EGG, 1);
        boolean inDragonGames = Boolean.TRUE.equals(Vars.get("dragongames::" + p.getUniqueId()));
        Object hearts = inDragonGames ? Vars.get("hearts::" + p.getUniqueId()) : null;
        return normalMaxHearts(hasEgg, hearts);
    }

    static double normalMaxHearts(boolean hasEgg, Object dragonGamesHearts) {
        double base = hasEgg ? 20.0 : 10.0;
        return dragonGamesHearts instanceof Number n ? base + n.doubleValue() : base;
    }

    /** Effective max health in Skript hearts (1 heart = 2.0 Bukkit HP). */
    static double getMaxHealthHearts(Player p) {
        AttributeInstance inst = p.getAttribute(Attribute.MAX_HEALTH);
        return inst != null ? inst.getValue() / 2.0 : 10.0;
    }

    /** Effective max health in Bukkit HP. */
    static double getMaxHealthHp(Player p) {
        AttributeInstance inst = p.getAttribute(Attribute.MAX_HEALTH);
        return inst != null ? inst.getValue() : 20.0;
    }

    /** Base max health in Skript hearts (without temporary attribute modifiers). */
    static double getBaseMaxHealthHearts(Player p) {
        AttributeInstance inst = p.getAttribute(Attribute.MAX_HEALTH);
        return inst != null ? inst.getBaseValue() / 2.0 : 10.0;
    }

    /** Sets base max health from Skript hearts (1 heart = 2.0 Bukkit HP), clamped safely. */
    static void setMaxHealthHearts(Player p, double hearts) {
        double safeHearts = Double.isFinite(hearts)
                ? Math.max(1.0, Math.min(1024.0, hearts)) : 10.0;
        AttributeInstance inst = p.getAttribute(Attribute.MAX_HEALTH);
        if (inst != null) {
            inst.setBaseValue(safeHearts * 2.0);
            double effectiveMax = inst.getValue();
            if (!p.isDead() && p.getHealth() > effectiveMax) {
                p.setHealth(effectiveMax);
            }
        }
    }

    /** LifeRecalculateHealth */
    static void lifeRecalculateHealth(Player p) {
        UUID uuid = p.getUniqueId();
        if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartLockActive::" + uuid))) {
            Object lockedMaxObj = Vars.getTemp("-LifeHeartLockMax::" + uuid);
            if (lockedMaxObj instanceof Number n) {
                double lockedMaxHearts = Math.max(1.0, n.doubleValue());
                setMaxHealthHearts(p, lockedMaxHearts);
                double capHp = Math.min(getMaxHealthHp(p), lockedMaxHearts * 2.0);
                if (!p.isDead() && p.getHealth() > capHp) p.setHealth(capHp);
            }
            return;
        }
        if (Boolean.TRUE.equals(Vars.get("HeartLocked::" + uuid))) {
            if (!Boolean.TRUE.equals(Vars.getTemp("-LifeHeartDrainer::" + uuid))) return;
        }
        double newMaxHearts = lifeNormalMax(p);
        Vars.setTemp("-LifeHealthBaseMax::" + uuid, newMaxHearts);
        Object precinct = Vars.getTemp("-LifeHealthPrecinctDelta::" + uuid);
        if (precinct instanceof Number n) newMaxHearts += n.doubleValue();
        Object circle = Vars.getTemp("-LifeHealthCircleDelta::" + uuid);
        if (circle instanceof Number n) newMaxHearts += n.doubleValue();
        Object drainer = Vars.getTemp("-LifeHeartDrainerDelta::" + uuid);
        if (drainer instanceof Number n) newMaxHearts += n.doubleValue();
        if (newMaxHearts < 1.0) newMaxHearts = 1.0;
        setMaxHealthHearts(p, newMaxHearts);
        double capHp = Math.min(getMaxHealthHp(p), newMaxHearts * 2.0);
        if (!p.isDead() && p.getHealth() > capHp) p.setHealth(capHp);
    }

    /* ------------------------------------------------------------------ */
    /* Circle candidate system                                             */
    /* ------------------------------------------------------------------ */

    static void lifeCircleAssignCandidate(Player owner, Player victim) {
        UUID vuuid = victim.getUniqueId();
        if (Boolean.TRUE.equals(Vars.getTemp("-LifeCircleCandidateLocked::" + vuuid))) return;
        CIRCLE_CANDIDATES.add(vuuid);
        String ownerUuid = owner.getUniqueId().toString();
        Vars.setTemp("-LifeCircleCandidateOwner::" + vuuid, ownerUuid);
        if (owner.getUniqueId().equals(vuuid) || Bliss.isTrusted(owner, victim)) {
            Vars.setTemp("-LifeCircleCandidateDelta::" + vuuid, 2);
            Vars.setTemp("-LifeCircleCandidateRegen::" + vuuid, true);
        } else {
            Vars.setTemp("-LifeCircleCandidateDelta::" + vuuid, -4);
            Vars.setTemp("-LifeCircleCandidateRegen::" + vuuid, false);
            Vars.setTemp("-LifeCircleCandidateLocked::" + vuuid, true);
        }
    }

    static void lifeCircleApplyCandidate(Player victim, boolean hasCandidate) {
        UUID vuuid = victim.getUniqueId();
        if (hasCandidate) {
            Object delta = Vars.getTemp("-LifeCircleCandidateDelta::" + vuuid);
            Object owner = Vars.getTemp("-LifeCircleCandidateOwner::" + vuuid);
            boolean regen = Boolean.TRUE.equals(Vars.getTemp("-LifeCircleCandidateRegen::" + vuuid));
            String desiredOwner = owner instanceof String s ? s : null;
            if (desiredOwner == null) return;
            if (regen) Vars.setTemp("-LifeCircleRegen::" + vuuid, true);
            else Vars.deleteTemp("-LifeCircleRegen::" + vuuid);
            Object currentDelta = Vars.getTemp("-LifeHealthCircleDelta::" + vuuid);
            if (!Objects.equals(currentDelta, delta)) {
                Vars.setTemp("-LifeHealthCircleDelta::" + vuuid, delta);
                Vars.setTemp("-LifeHealthCircleOwner::" + vuuid, desiredOwner);
                Vars.setTemp("-LifeCircleInsideOwner::" + vuuid, desiredOwner);
                if (victim.isOnline()) lifeRecalculateHealth(victim);
            } else if (!Objects.equals(Vars.getTemp("-LifeHealthCircleOwner::" + vuuid), desiredOwner)) {
                Vars.setTemp("-LifeHealthCircleOwner::" + vuuid, desiredOwner);
                Vars.setTemp("-LifeCircleInsideOwner::" + vuuid, desiredOwner);
                if (victim.isOnline()) lifeRecalculateHealth(victim);
            }
        } else {
            boolean hasDelta = Vars.isTempSet("-LifeHealthCircleDelta::" + vuuid);
            boolean hasOwner = Vars.isTempSet("-LifeHealthCircleOwner::" + vuuid);
            if (hasDelta || hasOwner) {
                Vars.deleteTemp("-LifeHealthCircleDelta::" + vuuid);
                Vars.deleteTemp("-LifeHealthCircleOwner::" + vuuid);
                Vars.deleteTemp("-LifeCircleInsideOwner::" + vuuid);
                Vars.deleteTemp("-LifeCircleRegen::" + vuuid);
                Vars.deleteTemp("-Lifeblessed::" + vuuid);
                if (victim.isOnline()) lifeRecalculateHealth(victim);
            }
        }
        Vars.deleteTemp("-LifeCircleCandidateDelta::" + vuuid);
        Vars.deleteTemp("-LifeCircleCandidateOwner::" + vuuid);
        Vars.deleteTemp("-LifeCircleCandidateRegen::" + vuuid);
        Vars.deleteTemp("-LifeCircleCandidateLocked::" + vuuid);
    }

    /* ------------------------------------------------------------------ */
    /* Particle helpers                                                    */
    /* ------------------------------------------------------------------ */

    static Vector spherical(double r, double skriptYaw) {
        double yaw = skriptYaw > 270 ? skriptYaw - 270 : skriptYaw + 90;
        double phi = Math.toRadians(90);
        double theta = Math.toRadians(yaw);
        return new Vector(
                r * Math.sin(phi) * Math.cos(theta),
                r * Math.cos(phi),
                r * Math.sin(phi) * Math.sin(theta));
    }

    static String particleLevel(Player viewer) {
        Object o = Vars.get("particlelvl::" + viewer.getUniqueId());
        String lvl = o instanceof String s ? s : null;
        return lvl != null ? lvl : "default";
    }

    private static void warnLifeCircleVisual(RuntimeException ex) {
        long now = System.currentTimeMillis();
        if (now < nextLifeCircleVisualWarning) return;
        nextLifeCircleVisualWarning = now + 10_000;
        if (plugin != null) plugin.getLogger().warning("Life Circle visual failed: " + ex);
    }

    /** LifeCircle / LifeCircle1 (identical in Skript). */
    static void lifeCircle(double s, org.bukkit.Location pl) {
        if (!Double.isFinite(s) || s <= 0 || s > 16 || pl == null || pl.getWorld() == null) return;
        double circumference = 2 * Math.PI * s;
        LifeHeartLockVisual.forViewers(Bukkit.getOnlinePlayers(), viewer -> {
            if (!viewer.getWorld().equals(pl.getWorld())) return;
            String lvl = particleLevel(viewer);
            double spacing = switch (lvl) {
                case "less" -> 0.15;
                case "none" -> 0.5;
                default -> 0.1;
            };
            int num = (int) Math.floor(circumference / spacing);
            Particle.DustOptions dust = new Particle.DustOptions(LIFE_DEEP, 1f);
            for (int i = 1; i <= num; i++) {
                double angle = i * 360.0 / num;
                org.bukkit.Location at = pl.clone().add(spherical(s, angle));
                if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) continue;
                viewer.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust);
            }
        }, LifeGemFeature::warnLifeCircleVisual);
    }

    static void lifeCircleReal(double s, Entity p) {
        org.bukkit.Location pl = p.getLocation();
        LifeHeartLockVisual.forViewers(Bukkit.getOnlinePlayers(), viewer -> {
            if (!viewer.getWorld().equals(pl.getWorld())) return;
            String lvl = particleLevel(viewer);
            if (lvl.equals("none")) return;
            float size = lvl.equals("less") ? 0.4f : 0.9f;
            Particle.DustOptions dust = new Particle.DustOptions(LIFE_PINK, size);
            for (int i = 1; i <= 120; i++) {
                org.bukkit.Location at = pl.clone().add(spherical(s, i * 3.0));
                if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) continue;
                viewer.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust, true);
            }
        }, ex -> {
            long now = System.currentTimeMillis();
            if (now >= nextPrecinctVisualWarning) {
                nextPrecinctVisualWarning = now + 10_000;
                plugin.getLogger().warning("Life Precinct viewer failed: " + ex);
            }
        });
    }

    /** Draw one of the source's three final rings at its captured center. */
    static void lifeCircleRealLast(double s, org.bukkit.Location pl) {
        Particle.DustOptions dust = new Particle.DustOptions(LIFE_PINK, 0.9f);
        for (int i = 1; i <= 120; i++) {
            org.bukkit.Location at = pl.clone().add(spherical(s, i * 3.0));
            if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) continue;
            pl.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust, true);
        }
    }

    private static void warnLifeVortexVisual(RuntimeException ex) {
        long now = System.currentTimeMillis();
        if (now < nextLifeVortexVisualWarning) return;
        nextLifeVortexVisualWarning = now + 10_000;
        if (plugin != null) plugin.getLogger().warning("Life Vortex visual failed: " + ex);
    }

    static void lifeVortexDustCircle(double s, org.bukkit.Location center) {
        if (s <= 0) return;
        for (Player viewer : center.getWorld().getNearbyPlayers(center, 96)) {
            String lvl = particleLevel(viewer);
            if (lvl.equals("none")) continue;
            int samples = lvl.equals("less") ? 48 : 75;
            for (int i = 1; i <= samples; i++) {
                double angle = i * 360.0 / samples;
                Vector v = spherical(s, angle);
                viewer.spawnParticle(Particle.DUST, center.clone().add(v), 1,
                        0, 0, 0, 0, new Particle.DustOptions(LIFE_PINK, 0.9f));
            }
        }
    }

    static void lifeVortexCompleteCircle(double s, org.bukkit.Location center) {
        for (int n = 1; n <= 72; n++) {
            double angle = n * 360.0 / 72;
            Vector v = spherical(s, angle);
            center.getWorld().spawnParticle(Particle.DUST, center.clone().add(v), 1,
                    0, 0, 0, 0, new Particle.DustOptions(LIFE_PINK, 0.9f));
        }
    }

    private static void warnHeartLockVisual(RuntimeException ex) {
        long now = System.currentTimeMillis();
        if (now < nextHeartLockVisualWarning) return;
        nextHeartLockVisualWarning = now + 10_000;
        if (plugin != null) plugin.getLogger().warning("Life Heart Lock visual failed: " + ex);
    }

    /** LifeHeartLockLine — bounded dust line between caster and locked player. */
    static void lifeHeartLockLine(Player p, Player v) {
        if (!p.isOnline() || !v.isOnline()) return;
        if (!p.getWorld().equals(v.getWorld())) return;
        org.bukkit.Location start = p.getEyeLocation().subtract(0, 0.7, 0);
        org.bukkit.Location end = v.getEyeLocation().subtract(0, 0.7, 0);
        int steps = LifeHeartLockVisual.points(start.distance(end));
        if (steps == 0) return;
        Vector direction = Bliss.safeNormalize(
                v.getEyeLocation().toVector().subtract(p.getEyeLocation().toVector())).multiply(0.1);
        if (direction.lengthSquared() <= 1.0e-12) return;
        Particle.DustOptions dust = new Particle.DustOptions(LIFE_PINK, 1f);
        LifeHeartLockVisual.forViewers(Bukkit.getOnlinePlayers(), viewer -> {
            if (!viewer.getWorld().equals(start.getWorld())) return;
            String lvl = particleLevel(viewer);
            if (lvl.equals("none")) return;
            org.bukkit.Location step = start.clone();
            for (int i = 0; i < steps; i++) {
                if (step.getWorld().isChunkLoaded(step.getBlockX() >> 4, step.getBlockZ() >> 4)) {
                    viewer.spawnParticle(Particle.DUST, step, 1, 0, 0, 0, 0, dust, true);
                    if (lvl.equals("default")) {
                        viewer.spawnParticle(Particle.SMOKE, step, 1, 0, 0, 0, 0, null, true);
                    }
                }
                step.add(direction);
            }
        }, LifeGemFeature::warnHeartLockVisual);
    }

    /* ------------------------------------------------------------------ */
    /* Events                                                              */
    /* ------------------------------------------------------------------ */

    static final class Handler implements Listener {
        private boolean active = true;
        private final LifeConsumePending pendingConsumes = new LifeConsumePending();
        private final LifeBonemealPending pendingBonemeal = new LifeBonemealPending();
        private final LifeVortexClicks<PlayerInteractEvent> vortexClicks = new LifeVortexClicks<>();
        private final LifeCircleSessions circles = new LifeCircleSessions();
        private LifeVortexLifecycle vortex;
        private UUID vortexOwner;
        private final LifePrecinctVisual precinctVisuals;
        Handler(LifePrecinctVisual precinctVisuals) { this.precinctVisuals = precinctVisuals; }

        /* --- LMB: Heart Drainer --- */
        @EventHandler(priority = EventPriority.HIGH)
        public void onLeftClick(PlayerInteractEvent e) {
            if (e.getAction() != Action.LEFT_CLICK_AIR && e.getAction() != Action.LEFT_CLICK_BLOCK) return;
            if (e.getHand() != EquipmentSlot.HAND) return;
            Player p = e.getPlayer();
            if (Bliss.isDisabled(p)) return;
            ItemStack held = p.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "life") || Bliss.getTier(held) != 2) {
                if (Bliss.isWieldingGemOrGold(held, "life") && Bliss.getTier(held) != 2) {
                    p.sendMessage(Text.mm("&f\u25b2 <##FD8988>You need a Tier 2 gem to cast this skill!"));
                }
                return;
            }
            if (!Bliss.gemNotBroken(held)) return;
            String key = "HeartLock::" + p.getUniqueId();
            if (!Bliss.canUsePower(key)) {
                p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##FF686F>Your &f\u2665\u2665<##FE04B4>Heart Drainer <##FF686F>ability is on cooldown for <##FE04B4>"
                        + Bliss.getCooldownSeconds(key) + "s"));
                return;
            }
            int energy = Bliss.energyOrZero(held);
            double num;
            if (Bliss.isGoldGem(held)) { Bliss.blissSetCooldown(key, ms(2, 0), p); num = 3; }
            else if (energy > 4) { Bliss.blissSetCooldown(key, ms(2, 0), p); num = 3; }
            else if (energy == 4) { Bliss.blissSetCooldown(key, ms(2, 10), p); num = 2.5; }
            else if (energy == 3) { Bliss.blissSetCooldown(key, ms(2, 20), p); num = 2.5; }
            else if (energy == 2) { Bliss.blissSetCooldown(key, ms(2, 30), p); num = 1.5; }
            else { Bliss.blissSetCooldown(key, ms(2, 35), p); num = 1.5; }

            UUID uuid = p.getUniqueId();
            Vars.setTemp("-LifeHeartDrainerActive::" + uuid, true);
            DRAINER_PLAYERS.add(uuid);
            Vars.setTemp("-LifeHeartDrainerRadius::" + uuid, num);
            Vars.setTemp("-LifeHeartDrainerCenter::" + uuid, p.getLocation());
            p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>You used &f\u2665\u2665<##FE04B4>Heart Drainer"));

            int total = (int) (num + num);
            org.bukkit.Location loc = p.getLocation();
            // (2num - 1) expanding circles, 1 tick apart, then LifeCirclelast
            new org.bukkit.scheduler.BukkitRunnable() {
                int step = 0;
                double s = 1;

                @Override
                public void run() {
                    if (step < total - 1) {
                        lifeCircle(s, loc);
                        s += 0.5;
                        step++;
                    } else {
                        cancel();
                        lifeCircleLast(s, loc, () -> {
                            Vars.setTemp("-LifeHeartDrainerActive::" + uuid, false);
                            DRAINER_PLAYERS.remove(uuid);
                            Vars.deleteTemp("-LifeHeartDrainerRadius::" + uuid);
                            Vars.deleteTemp("-LifeHeartDrainerCenter::" + uuid);
                        });
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }

        /** LifeCirclelast — 7 circles, 0.3s apart. */
        static void lifeCircleLast(double s, org.bukkit.Location loc, Runnable done) {
            new org.bukkit.scheduler.BukkitRunnable() {
                int i = 0;

                @Override
                public void run() {
                    lifeCircle(s, loc);
                    i++;
                    if (i >= 7) {
                        cancel();
                        if (done != null) done.run();
                    }
                }
            }.runTaskTimer(plugin, 6L, 6L);
        }

        static long ms(int min, int sec) {
            return min * 60_000L + sec * 1000L;
        }

        /* --- death / quit / join / egg drop-pickup cleanup --- */
        @EventHandler(priority = EventPriority.MONITOR)
        public void onDeath(org.bukkit.event.entity.PlayerDeathEvent e) {
            Player victim = e.getEntity();
            UUID uuid = victim.getUniqueId();
            if (uuid.equals(vortexOwner)) stopVortex();
            stopCircle(uuid);
            vortexClicks.remove(uuid);
            Vars.deleteTemp("-LifeHealthBaseMax::" + uuid);
            Vars.deleteTemp("-LifeHealthPrecinctDelta::" + uuid);
            Vars.deleteTemp("-LifeHealthCircleDelta::" + uuid);
            Vars.deleteTemp("-LifeHealthCircleOwner::" + uuid);
            Vars.deleteTemp("-LifeCircleInsideOwner::" + uuid);
            Vars.deleteTemp("-LifeHeartDrainer::" + uuid);
            Vars.deleteTemp("-LifeHeartDrainerAppliedAt::" + uuid);
            DRAINER_AFFECTED.remove(uuid);
            Vars.deleteTemp("-LifeHeartDrainerDelta::" + uuid);
            Vars.deleteTemp("-LifeHeartDrainerActive::" + uuid);
            DRAINER_PLAYERS.remove(uuid);
            Vars.deleteTemp("-LifeHeartDrainerRadius::" + uuid);
            Vars.deleteTemp("-LifeHeartDrainerCenter::" + uuid);
            Vars.delete("HeartLocked::" + uuid);
            Vars.deleteTemp("-LifeHeartLockActive::" + uuid);
            LOCK_PLAYERS.remove(uuid);
            Vars.deleteTemp("-LifeHeartLockMax::" + uuid);
            Vars.deleteTemp("-LifeHeartLockAppliedAt::" + uuid);
            Vars.deleteTemp("-LifeHeartLockLineAppliedAt::" + uuid);
            Vars.deleteTemp("-LifeHeartLockCaster::" + uuid);
            Vars.delete("HeartLockMax::" + uuid);
            Vars.delete("HeartPrecinctDrain::" + uuid);
            Vars.delete("HeartPrecinctDelta::" + uuid);
            Vars.delete("HeartPrecinctAppliedAt::" + uuid);
            PRECINCT_DRAIN_PLAYERS.remove(uuid);
            CIRCLE_OWNERS.remove(uuid);
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onQuit(PlayerQuitEvent e) {
            UUID uuid = e.getPlayer().getUniqueId();
            if (uuid.equals(vortexOwner)) stopVortex();
            stopCircle(uuid);
            vortexClicks.remove(uuid);
            CIRCLE_OWNERS.remove(uuid);
            DRAINER_PLAYERS.remove(uuid);
            DRAINER_AFFECTED.remove(uuid);
            Vars.deleteTemp("-LifeHeartDrainerActive::" + uuid);
            Vars.deleteTemp("-LifeHeartDrainerRadius::" + uuid);
            Vars.deleteTemp("-LifeHeartDrainerCenter::" + uuid);
            PRECINCT_DRAIN_PLAYERS.remove(uuid);
            Vars.deleteTemp("-LifeCircleActive::" + uuid);
            Vars.deleteTemp("-LifeCircleActiveRadius::" + uuid);
            Vars.deleteTemp("-LifeCircleActiveCenter::" + uuid);
            Vars.deleteTemp("-LifeCircleRegen::" + uuid);
            Vars.deleteTemp("-LifeCircleRegenRadius::" + uuid);
            Vars.deleteTemp("-LifeCircleRegenCenter::" + uuid);
            Vars.deleteTemp("-LifeHealthCircleDelta::" + uuid);
            Vars.deleteTemp("-LifeHealthCircleOwner::" + uuid);
            Vars.deleteTemp("-LifeCircleInsideOwner::" + uuid);
            Vars.deleteTemp("-LifeHealthPrecinctDelta::" + uuid);
            Vars.delete("HeartPrecinctDelta::" + uuid);
            Vars.delete("HeartPrecinctDrain::" + uuid);
            Vars.delete("HeartPrecinctAppliedAt::" + uuid);
            Vars.deleteTemp("-LifeHeartDrainer::" + uuid);
            Vars.deleteTemp("-LifeHeartDrainerAppliedAt::" + uuid);
            Vars.deleteTemp("-LifeHeartDrainerDelta::" + uuid);
            Vars.delete("HeartLocked::" + uuid);
            Vars.delete("HeartLockMax::" + uuid);
            Vars.deleteTemp("-LifeHeartLockActive::" + uuid);
            LOCK_PLAYERS.remove(uuid);
            Vars.deleteTemp("-LifeHeartLockMax::" + uuid);
            Vars.deleteTemp("-LifeHeartLockAppliedAt::" + uuid);
            Vars.deleteTemp("-LifeHeartLockLineAppliedAt::" + uuid);
            Vars.deleteTemp("-LifeHeartLockCaster::" + uuid);
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onJoin(PlayerJoinEvent e) {
            Player p = e.getPlayer();
            UUID uuid = p.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.get("HeartLocked::" + uuid))
                    && !Boolean.TRUE.equals(Vars.getTemp("-LifeHeartLockActive::" + uuid))) {
                double base = lifeNormalMax(p);
                Vars.setTemp("-LifeHealthBaseMax::" + uuid, base);
                setMaxHealthHearts(p, base);
            }
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDropEgg(PlayerDropItemEvent e) {
            if (e.getItemDrop().getItemStack().getType() != Material.DRAGON_EGG) return;
            Player p = e.getPlayer();
            UUID uuid = p.getUniqueId();
            if (Boolean.TRUE.equals(Vars.get("HeartLocked::" + uuid))) return;
            if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartLockActive::" + uuid))) return;
            if (Boolean.TRUE.equals(Vars.get("HeartPrecinctDrain::" + uuid))) return;
            if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartDrainer::" + uuid))) return;
            if (Vars.isTempSet("-LifeHealthCircleOwner::" + uuid)) return;
            double base = lifeNormalMax(p);
            Vars.setTemp("-LifeHealthBaseMax::" + uuid, base);
            setMaxHealthHearts(p, base);
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onPickupEgg(EntityPickupItemEvent e) {
            if (e.getItem().getItemStack().getType() != Material.DRAGON_EGG) return;
            if (!(e.getEntity() instanceof Player p)) return;
            UUID uuid = p.getUniqueId();
            if (Boolean.TRUE.equals(Vars.get("HeartLocked::" + uuid))) return;
            if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartLockActive::" + uuid))) return;
            if (Boolean.TRUE.equals(Vars.get("HeartPrecinctDrain::" + uuid))) return;
            if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartDrainer::" + uuid))) return;
            if (Vars.isTempSet("-LifeHealthCircleOwner::" + uuid)) return;
            double base = lifeNormalMax(p);
            Vars.setTemp("-LifeHealthBaseMax::" + uuid, base);
            setMaxHealthHearts(p, base);
        }

        /* --- entity RMB: Heart Precinct on target --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onPrecinct(PlayerInteractEntityEvent e) {
            if (e.getHand() != EquipmentSlot.HAND) return;
            Player p = e.getPlayer();
            if (Bliss.isDisabled(p)) return;
            ItemStack held = p.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "life")) return;
            if (Bliss.getTier(held) != 2) {
                p.sendMessage(Text.mm("&f\u25b2 <##FD8988>You need a Tier 2 gem to cast this skill!"));
                return;
            }
            if (!Bliss.gemNotBroken(held)) return;
            Entity victim = e.getRightClicked();
            Vars.setTemp("-LifePrecinctTick::" + p.getUniqueId(), Bukkit.getCurrentTick());
            if (!(victim instanceof Player target)) {
                p.sendMessage(Text.mm("<##FFD773>\ud83d\udd2e <##FFE4AB>This ability requires a player target!"));
                return;
            }
            if (target.getUniqueId().equals(p.getUniqueId())) return;

            String precinctKey = "HeartPrecinct::" + p.getUniqueId();
            if (!Bliss.canUsePower(precinctKey)) {
                int m = Bliss.getCooldownMinutes(precinctKey);
                int s = Bliss.getCooldownSeconds(precinctKey);
                if (m > 0) {
                    p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##FF686F>Your &f\u2764\u2764<##FE04B4>Life Circle <##FF686F>ability is on cooldown for <##FE04B4>"
                            + m + "m " + s + "s"));
                } else {
                    p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##FF686F>Your &f\u2764\u2764<##FE04B4>Life Circle <##FF686F>ability is on cooldown for <##FE04B4>"
                            + s + "s"));
                }
                return;
            }
            int energy = Bliss.energyOrZero(held);
            long cd = Bliss.isGoldGem(held) || energy > 4 || energy == 4 ? ms(3, 0)
                    : energy == 3 ? ms(3, 10)
                    : energy == 2 ? ms(3, 20) : ms(3, 35);
            Bliss.blissSetCooldown(precinctKey, cd, p);
            Bliss.blissSetCooldown("LifeCircle::" + p.getUniqueId(), cd, p);

            UUID puuid = p.getUniqueId();
            if (!Vars.isTempSet("-LifeHealthBaseMax::" + puuid)) {
                Vars.setTemp("-LifeHealthBaseMax::" + puuid, lifeNormalMax(p));
            }
            p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>You have activated group &f\u2764\u2764<##FE04B4>Life Circle &r&7(Radius 3)"));

            for (Player loop : Bukkit.getOnlinePlayers()) {
                boolean apply = false;
                if (loop.getUniqueId().equals(puuid)) apply = true;
                else if (loop.getWorld().equals(target.getWorld())
                        && loop.getLocation().distance(target.getLocation()) <= 3
                        && Bliss.isTrusted(p, loop)) apply = true;
                if (!apply) continue;
                UUID luuid = loop.getUniqueId();
                if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartLockActive::" + luuid))) continue;
                if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartDrainer::" + luuid))) {
                    Vars.deleteTemp("-LifeHeartDrainer::" + luuid);
                    Vars.deleteTemp("-LifeHeartDrainerAppliedAt::" + luuid);
                    Vars.deleteTemp("-LifeHeartDrainerDelta::" + luuid);
                    Vars.delete("HeartLockMax::" + luuid);
                    Vars.set("HeartLocked::" + luuid, false);
                    DRAINER_AFFECTED.remove(luuid);
                    lifeRecalculateHealth(loop);
                }
                Vars.setTemp("-LifeHealthPrecinctDelta::" + luuid, 5);
                Vars.set("HeartPrecinctDelta::" + luuid, 5);
                Vars.set("HeartPrecinctDrain::" + luuid, true);
                PRECINCT_DRAIN_PLAYERS.add(luuid);
                Vars.set("HeartPrecinctAppliedAt::" + luuid, Instant.now());
                lifeRecalculateHealth(loop);
                if (!loop.isDead()) loop.setHealth(getMaxHealthHp(loop));
            }

            // Cosmetic work is bounded and does not change the applied health effects.
            try { precinctVisuals.start(p, target); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Life Precinct visual could not start: " + ex); }
        }

        /* --- RMB: Life Circle (no target), bonemeal, Vitality Vortex double-click --- */
        @EventHandler(priority = EventPriority.HIGH)
        public void onRightClick(PlayerInteractEvent e) {
            if (!Bliss.isPrimaryRightClick(e)) return;
            Player p = e.getPlayer();
            if (Bliss.isDisabled(p)) return;
            UUID uuid = p.getUniqueId();

            ItemStack held = p.getInventory().getItemInMainHand();
            ItemStack off = p.getInventory().getItemInOffHand();

            // 1) Life Circle (tier 2 held, not right-clicking an entity via Precinct)
            Object precinctTick = Vars.getTemp("-LifePrecinctTick::" + uuid);
            boolean precinctHandled = precinctTick instanceof Integer pt
                    && pt == Bukkit.getCurrentTick();
            if (!precinctHandled && Bliss.isWieldingGemOrGold(held, "life") && Bliss.getTier(held) == 2
                    && Bliss.gemNotBroken(held)) {
                if (circles.contains(uuid)) return;
                String key = "LifeCircle::" + uuid;
                if (Bliss.canUsePower(key)) {
                    int energy = Bliss.energyOrZero(held);
                    long cd = Bliss.isGoldGem(held) || energy > 4 || energy == 4 ? ms(3, 0)
                            : energy == 3 ? ms(3, 10)
                            : energy == 2 ? ms(3, 20) : ms(3, 35);
                    Bliss.blissSetCooldown(key, cd, p);
                    Bliss.blissSetCooldown("HeartPrecinct::" + uuid, cd, p);
                    double num = Bliss.isGoldGem(held) || energy > 4 || energy == 4 ? 3.5
                            : energy == 3 || energy == 2 ? 2.5 : 1.5;

                    p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>You used &f\u2764\u2764<##FE04B4>Life Circle"));
                    try {
                        Vars.setTemp("-LifeCircleRegen::" + uuid, true);
                        Vars.setTemp("-LifeCircleRegenRadius::" + uuid, num);
                        Vars.setTemp("-LifeCircleRegenCenter::" + uuid, p.getLocation());
                        Vars.setTemp("-LifeCircleActive::" + uuid, true);
                        CIRCLE_OWNERS.add(uuid);
                        Vars.setTemp("-LifeCircleActiveRadius::" + uuid, num);
                        Vars.setTemp("-LifeCircleActiveCenter::" + uuid, p.getLocation());
                        Vars.setTemp("-Lifeblessed::" + uuid, true);

                        startLifeCircleLoop(p, num);
                    } catch (RuntimeException ex) {
                        plugin.getLogger().warning("Life Circle setup failed: " + ex);
                        try { finishLifeCircle(p); }
                        catch (RuntimeException cleanup) { plugin.getLogger().warning("Life Circle cleanup failed: " + cleanup); }
                    }
                } else {
                    int m = Bliss.getCooldownMinutes(key);
                    int s = Bliss.getCooldownSeconds(key);
                    if (m > 0) {
                        p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##FF686F>Your &f\u2764\u2764<##FE04B4>Life Circle <##FF686F>ability is on cooldown for <##FE04B4>"
                                + m + "m " + s + "s"));
                    } else {
                        p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##FF686F>Your &f\u2764\u2764<##FE04B4>Life Circle <##FF686F>ability is on cooldown for <##FE04B4>"
                                + s + "s"));
                    }
                }
                return;
            }

            // 2) Bonemeal: defer the block mutation until interaction cancellation settles.
            if (Bliss.isWieldingGemOrGold(off, "life")
                    && (Bliss.isGoldGem(off) || Bliss.energyOrZero(off) > 1)
                    && e.getClickedBlock() != null && p.isSneaking()
                    && LifeBonemealRules.target(e.getClickedBlock().getType())) {
                scheduleBonemeal(e, p, held, off);
            }

            // 3) Vitality Vortex double-click (source: strictly under 200 ms).
            if (Bliss.handCheck(held)) scheduleVortexClick(e, p, held, off);
        }

        private static boolean vortexClickAllowed(LifeVortexClicks.Click<PlayerInteractEvent> click) {
            PlayerInteractEvent event = click.event();
            return PuffDashClickRules.clickAllowed(click.block(), click.initiallyItemDenied(),
                    event.useItemInHand() == org.bukkit.event.Event.Result.DENY,
                    event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY);
        }

        private void scheduleVortexClick(PlayerInteractEvent event, Player player, ItemStack main, ItemStack gem) {
            try {
                UUID id = player.getUniqueId();
                UUID world = player.getWorld().getUID();
                boolean block = event.getAction() == Action.RIGHT_CLICK_BLOCK;
                boolean denied = event.useItemInHand() == org.bukkit.event.Event.Result.DENY;
                var current = new LifeVortexClicks.Click<>(System.currentTimeMillis(), world, event, block, denied);
                if (!vortexClickAllowed(current)) { vortexClicks.remove(id); return; }
                var pair = vortexClicks.click(id, current);
                if (pair == null) return;
                try {
                    int slot = player.getInventory().getHeldItemSlot();
                    ItemStack mainSnapshot = main.clone();
                    ItemStack gemSnapshot = gem.clone();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!vortexClicks.finish(id, pair.token())) return;
                        try {
                            if (!active || !player.isOnline() || !player.isValid() || player.isDead()
                                    || Bukkit.getPlayer(id) != player || !world.equals(player.getWorld().getUID())
                                    || slot != player.getInventory().getHeldItemSlot()
                                    || !mainSnapshot.equals(player.getInventory().getItemInMainHand())
                                    || !gemSnapshot.equals(player.getInventory().getItemInOffHand())
                                    || Bliss.isDisabled(player) || !vortexClickAllowed(pair.first())
                                    || !vortexClickAllowed(current)) return;
                            startVortex(player);
                        } catch (RuntimeException ex) {
                            plugin.getLogger().warning("Life Vortex deferred click failed: " + ex);
                        }
                    });
                } catch (RuntimeException ex) {
                    vortexClicks.finish(id, pair.token());
                    plugin.getLogger().warning("Life Vortex click could not be scheduled: " + ex);
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Life Vortex click check failed: " + ex);
            }
        }

        private void scheduleBonemeal(PlayerInteractEvent event, Player player, ItemStack main, ItemStack gem) {
            try {
                Block block = event.getClickedBlock();
                if (block == null || event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY
                        || event.useItemInHand() == org.bukkit.event.Event.Result.DENY
                        || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) return;
                BlockData original = block.getBlockData().clone();
                ItemStack mainSnapshot = main.clone();
                ItemStack gemSnapshot = gem.clone();
                UUID id = player.getUniqueId();
                UUID worldId = player.getWorld().getUID();
                int slot = player.getInventory().getHeldItemSlot();
                Object token = pendingBonemeal.begin(id);
                if (token == null) return;
                try {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!pendingBonemeal.finish(id, token)) return;
                        try {
                            boolean loaded = block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
                            ItemStack currentGem = player.getInventory().getItemInOffHand();
                            boolean eligible = player.isOnline() && player.isValid() && !player.isDead()
                                    && player.isSneaking() && !Bliss.isDisabled(player)
                                    && Bliss.isWieldingGemOrGold(currentGem, "life")
                                    && (Bliss.isGoldGem(currentGem) || Bliss.energyOrZero(currentGem) > 1);
                            boolean allowed = event.useInteractedBlock() != org.bukkit.event.Event.Result.DENY
                                    && event.useItemInHand() != org.bukkit.event.Event.Result.DENY;
                            if (!LifeBonemealRules.commit(active, allowed, Bukkit.getPlayer(id) == player,
                                    worldId.equals(player.getWorld().getUID()) && worldId.equals(block.getWorld().getUID()),
                                    eligible, slot == player.getInventory().getHeldItemSlot(),
                                    mainSnapshot.equals(player.getInventory().getItemInMainHand()),
                                    gemSnapshot.equals(currentGem), loaded,
                                    loaded && original.equals(block.getBlockData()))) return;
                            block.applyBoneMeal(BlockFace.UP);
                        } catch (RuntimeException ex) {
                            plugin.getLogger().warning("Life bonemeal update failed: " + ex);
                        }
                    });
                } catch (RuntimeException ex) {
                    pendingBonemeal.finish(id, token);
                    plugin.getLogger().warning("Life bonemeal update could not be scheduled: " + ex);
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Life bonemeal check failed: " + ex);
            }
        }

        /** Twelve 50-tick Life Circle pulses, with the source's two opening rings. */
        void startLifeCircleLoop(Player p, double num) {
            UUID uuid = p.getUniqueId();
            LifeVortexLifecycle session = circles.begin(uuid, () -> finishLifeCircle(p),
                    ex -> plugin.getLogger().warning("Life Circle cleanup failed: " + ex));
            if (session == null) return;
            try {
                org.bukkit.scheduler.BukkitTask task = new org.bukkit.scheduler.BukkitRunnable() {
                    int tick = 0;

                    @Override
                    public void run() {
                        try { advance(); }
                        catch (RuntimeException ex) {
                            plugin.getLogger().warning("Life Circle timer stopped: " + ex);
                            session.finish();
                        }
                    }

                    private void advance() {
                        if (!session.active()) return;
                        if (!active || !p.isOnline() || !p.isValid() || p.isDead() || Bukkit.getPlayer(uuid) != p
                                || !Boolean.TRUE.equals(Vars.getTemp("-LifeCircleActive::" + uuid))) {
                            session.finish();
                            return;
                        }
                        Vars.setTemp("-LifeCircleActiveCenter::" + uuid, p.getLocation());
                        Vars.setTemp("-LifeCircleRegenCenter::" + uuid, p.getLocation());
                        if (LifeCircleTimeline.finished(tick)) {
                            session.finish();
                            return;
                        }
                        if (LifeCircleTimeline.repair(tick)) {
                            repairArmor(p);
                            try {
                                p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER,
                                        p.getLocation().add(0, 1, 0), 1, 0.3, 0.4, 0.3, 0, null, true);
                            } catch (RuntimeException ex) { warnLifeCircleVisual(ex); }
                        }
                        for (int i = 0; i < LifeCircleTimeline.rings(tick); i++) {
                            try { lifeCircle(num, p.getLocation()); }
                            catch (RuntimeException ex) { warnLifeCircleVisual(ex); }
                        }
                        tick++;
                    }
                }.runTaskTimer(plugin, 1L, 1L);
                session.track(task::cancel);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Life Circle timer could not start: " + ex);
                session.finish();
            }
        }

        private void stopCircle(UUID owner) {
            circles.stop(owner);
        }

        private void stopAllCircles() {
            circles.stopAll();
        }

        static void repairArmor(Player p) {
            repairOne(p.getInventory().getHelmet());
            repairOne(p.getInventory().getChestplate());
            repairOne(p.getInventory().getLeggings());
            repairOne(p.getInventory().getBoots());
        }

        static void repairOne(ItemStack armor) {
            if (armor == null || armor.getType() == Material.AIR) return;
            Integer dmg = armor.getData(DataComponentTypes.DAMAGE);
            if (dmg == null || dmg <= 0) return;
            armor.setData(DataComponentTypes.DAMAGE, dmg - 1);
        }

        /** Clear previous circle owner's deltas + this owner's state. */
        void finishLifeCircle(Player p) {
            UUID puuid = p.getUniqueId();
            Vars.deleteTemp("-LifeCircleActive::" + puuid);
            CIRCLE_OWNERS.remove(puuid);
            Vars.deleteTemp("-LifeCircleActiveRadius::" + puuid);
            Vars.deleteTemp("-LifeCircleActiveCenter::" + puuid);
            Vars.deleteTemp("-LifeCircleRegen::" + puuid);
            Vars.deleteTemp("-LifeCircleRegenRadius::" + puuid);
            Vars.deleteTemp("-LifeCircleRegenCenter::" + puuid);
            Vars.deleteTemp("-Lifeblessed::" + puuid);
            for (Player loop : Bukkit.getOnlinePlayers()) {
                try {
                    UUID luuid = loop.getUniqueId();
                    if (Objects.equals(Vars.getTemp("-LifeHealthCircleOwner::" + luuid), puuid.toString())) {
                        Vars.deleteTemp("-LifeHealthCircleDelta::" + luuid);
                        Vars.deleteTemp("-LifeHealthCircleOwner::" + luuid);
                        Vars.deleteTemp("-LifeCircleInsideOwner::" + luuid);
                        Vars.deleteTemp("-LifeCircleRegen::" + luuid);
                        Vars.deleteTemp("-Lifeblessed::" + luuid);
                        lifeRecalculateHealth(loop);
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Life Circle target cleanup failed: " + ex);
                }
            }
        }

        @EventHandler
        public void onVortexWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent event) {
            UUID id = event.getPlayer().getUniqueId();
            vortexClicks.remove(id);
            if (id.equals(vortexOwner)) stopVortex();
        }

        private void stopVortex() {
            if (vortex != null) vortex.finish();
        }

        /* --- Vitality Vortex --- */
        void startVortex(Player p) {
            UUID uuid = p.getUniqueId();
            if (Vars.isTempSet("-LifeVortexCasting::" + uuid)) return;
            if (!Bliss.isWieldingGemOrGold(p.getInventory().getItemInOffHand(), "life")) return;
            if (!Bliss.gemNotBroken(p.getInventory().getItemInOffHand())) return;
            if (vortex != null) {
                p.sendMessage(Text.mm("&cAnother Life Vortex is already active."));
                return;
            }
            if (Vars.isTempSet("-lifeActive")) {
                p.sendMessage(Text.mm("&cLife Vortex is unavailable while its shared flag is in use."));
                return;
            }
            String key = "Vitality::" + uuid;
            if (!Bliss.canUsePower(key)) {
                int m = Bliss.getCooldownMinutes(key);
                int s = Bliss.getCooldownSeconds(key);
                if (m > 0) {
                    p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##FF686F>Your &f\u2764\u2764<##FE04B4>Vitality Vortex <##FF686F>ability is on cooldown for <##FE04B4>"
                            + m + "m " + s + "s"));
                } else {
                    p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##FF686F>Your &f\u2764\u2764<##FE04B4>Vitality Vortex <##FF686F>ability is on cooldown for <##FE04B4>"
                            + s + "s"));
                }
                return;
            }
            Map<Integer, List<Block>> stepBlocks = new HashMap<>();
            Map<String, String> cat = new HashMap<>();
            Map<String, BlockData> origData = new HashMap<>();
            Map<String, BlockData> writtenData = new HashMap<>();
            Map<String, String> flags = new HashMap<>();
            List<org.bukkit.Location> changed = new ArrayList<>();
            boolean[] completed = {false};
            LifeVortexFlagClaims claims = new LifeVortexFlagClaims();
            LifeVortexLifecycle[] ref = new LifeVortexLifecycle[1];
            ref[0] = new LifeVortexLifecycle(() -> {
                try { restoreVortex(p, uuid, changed, origData, writtenData, flags, claims, completed[0]); }
                finally {
                    if (vortex == ref[0]) { vortex = null; vortexOwner = null; }
                }
            }, ex -> plugin.getLogger().warning("Life Vortex cleanup failed: " + ex));
            LifeVortexLifecycle session = ref[0];
            vortex = session;
            vortexOwner = uuid;
            try {
                if (!claims.claimOwner(Vars.isTempSet("-LifeVortexCasting::" + uuid))) {
                    session.finish();
                    return;
                }
                Vars.setTemp("-LifeVortexCasting::" + uuid, true);
                Bliss.blissSetCooldown(key, ms(0, 59), p);
                if (!session.active()) return;
                p.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>You used &f\u2764\u2764<##FE04B4>Vitality Vortex"));
                if (!session.active()) return;
                if (!claims.claimGlobal(Vars.isTempSet("-lifeActive"))) {
                    plugin.getLogger().warning("Life Vortex stopped because its shared flag became occupied.");
                    session.finish();
                    return;
                }
                Vars.setTemp("-lifeActive", true);
                org.bukkit.Location loc = p.getLocation();
                loc.setX(Math.floor(loc.getX()) + 0.5);
                loc.setZ(Math.floor(loc.getZ()) + 0.5);
                double circleRadius = 4;
                p.setFoodLevel(Math.min(20, p.getFoodLevel() + 6));
                if (!session.active()) return;
                p.setSaturation(Math.min(20f, p.getSaturation() + 12));
                if (!session.active()) return;

                int frames = 14;
                int shellsPerBlock = 3;
                int totalShells = 4 * shellsPerBlock;
                int scanRadius = 5;
                org.bukkit.World w = loc.getWorld();


                for (int x = -scanRadius; x <= scanRadius; x++) {
                    for (int y = -scanRadius; y <= scanRadius; y++) {
                        for (int z = -scanRadius; z <= scanRadius; z++) {
                            int bx = loc.getBlockX() + x, by = loc.getBlockY() + y, bz = loc.getBlockZ() + z;
                            if (by < w.getMinHeight() || by >= w.getMaxHeight() || !w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
                            Block block = w.getBlockAt(bx, by, bz);
                            org.bukkit.Location candidateLoc = block.getLocation();
                            double dx = (Math.floor(candidateLoc.getX()) + 0.5) - loc.getX();
                            double dy = (Math.floor(candidateLoc.getY()) + 0.5) - loc.getY();
                            double dz = (Math.floor(candidateLoc.getZ()) + 0.5) - loc.getZ();
                            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                            String blockKey = blockKey(block);
                            if (block.getType() == Material.AIR) continue;
                            int shell = (int) Math.ceil(distance * shellsPerBlock);
                            if (shell < 1) shell = 1;
                            if (shell > totalShells) continue;
                            String c = vortexCategorize(block);
                            if (c.isEmpty()) continue;
                            cat.put(blockKey, c);
                            origData.put(blockKey, block.getBlockData().clone());
                            int step = (int) Math.ceil((shell * (double) frames) / totalShells);
                            stepBlocks.computeIfAbsent(step, k -> new ArrayList<>()).add(block);
                        }
                    }
                }

                if (!session.active()) return;
                org.bukkit.Location loc2 = loc.clone().add(0, 0.3, 0);
                org.bukkit.scheduler.BukkitTask expansion = new org.bukkit.scheduler.BukkitRunnable() {
                    int frame = 0;

                    @Override public void run() {
                        try { advance(); }
                        catch (RuntimeException ex) {
                            plugin.getLogger().warning("Life Vortex expansion stopped: " + ex);
                            session.finish();
                        }
                    }
                    private void advance() {
                        if (!session.active()) return;
                        frame++;
                        List<Block> blocks = stepBlocks.get(frame);
                        if (blocks != null) {
                            for (Block block : blocks) {
                                if (!session.active()) return;
                                String c = cat.get(blockKey(block));
                                if (c == null) continue;
                                try {
                                    if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                                            || block.getState() instanceof org.bukkit.block.TileState) continue;
                                    Material replacement = switch (c) {
                                        case "plant" -> Material.DEAD_TUBE_CORAL_FAN;
                                        case "upper", "water" -> Material.AIR;
                                        case "leaves" -> List.of(Material.TUFF, Material.DEAD_TUBE_CORAL_BLOCK,
                                                Material.DEAD_BUBBLE_CORAL_BLOCK).get(ThreadLocalRandom.current().nextInt(3));
                                        case "wood" -> Material.ACACIA_LOG;
                                        case "terrain" -> List.of(Material.TUFF, Material.DEAD_TUBE_CORAL_BLOCK,
                                                Material.DEAD_BUBBLE_CORAL_BLOCK, Material.DEAD_BRAIN_CORAL_BLOCK,
                                                Material.DEAD_FIRE_CORAL_BLOCK, Material.DEAD_HORN_CORAL_BLOCK)
                                                .get(ThreadLocalRandom.current().nextInt(6));
                                        default -> null;
                                    };
                                    if (replacement == null) continue;
                                    BlockData proposed = Bukkit.createBlockData(replacement);
                                    if (proposed instanceof Waterlogged waterlogged) waterlogged.setWaterlogged(false);
                                    String key = blockKey(block);
                                    if (!LifeVortexBlockRules.convert(true, origData.get(key), block.getBlockData(), proposed)) continue;
                                    boolean protectedBlock = false;
                                    for (int kind = 1; kind <= 3; kind++) {
                                        String existing = LifeVortexFlags.key(kind, block.getType().name(), block.getX(),
                                                block.getY(), block.getZ(), block.getWorld().getName());
                                        if (Boolean.TRUE.equals(Vars.getTemp(existing))) { protectedBlock = true; break; }
                                    }
                                    if (protectedBlock) continue;
                                    int flagKind = LifeVortexFlags.kind(c);
                                    String flagPath = flagKind == 0 ? null : LifeVortexFlags.key(flagKind, replacement.name(),
                                            block.getX(), block.getY(), block.getZ(), block.getWorld().getName());
                                    if (flagPath != null && !LifeVortexFlags.canClaim(Vars.isTempSet(flagPath))) continue;
                                    // Track the intended write first: a throwing setter may already have changed the block.
                                    writtenData.put(key, proposed.clone());
                                    changed.add(block.getLocation());
                                    block.setBlockData(proposed, false);
                                    if (!session.active()) {
                                        if (block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                                                && LifeVortexBlockRules.restore(true, origData.get(key), proposed, block.getBlockData())) {
                                            block.setBlockData(origData.get(key), false);
                                        }
                                        return;
                                    }
                                    if (!proposed.equals(block.getBlockData())) continue;
                                    if (flagPath != null && LifeVortexFlags.canClaim(Vars.isTempSet(flagPath))) {
                                        flags.put(key, flagPath);
                                        Vars.setTemp(flagPath, true);
                                    }
                                    switch (c) {
                                        case "plant" -> p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20, 1, false, false, true));
                                        case "leaves" -> p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 1800, 1, false, false, true));
                                        case "wood" -> p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 20, 0, false, false, true));
                                        default -> { }
                                    }
                                } catch (RuntimeException ex) {
                                    plugin.getLogger().warning("Life Vortex block conversion failed at " + blockKey(block) + ": " + ex);
                                }
                            }
                        }
                        if (!session.active()) return;
                        double visualRadius = (circleRadius * frame) / frames;
                        double prevVisual = (circleRadius * (frame - 1.0)) / frames;
                        try {
                            lifeVortexDustCircle(prevVisual + (visualRadius - prevVisual) / 3, loc2);
                            lifeVortexDustCircle(prevVisual + ((visualRadius - prevVisual) * 2) / 3, loc2);
                            lifeVortexDustCircle(visualRadius, loc2);
                        } catch (RuntimeException ex) { warnLifeVortexVisual(ex); }
                        if (frame >= frames) {
                            cancel();
                            runAfterFrames(loc2, circleRadius, session, completed);
                        }
                    }
                }.runTaskTimer(plugin, 1L, 1L);
                session.track(expansion::cancel);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Life Vortex setup failed: " + ex);
                session.finish();
            }
        }

        static String blockKey(Block b) {
            return b.getX() + "," + b.getY() + "," + b.getZ();
        }

        static String vortexCategorize(Block block) {
            Material m = block.getType();
            if (m == Material.CORNFLOWER || m == Material.POPPY || m == Material.SUNFLOWER
                    || m == Material.DANDELION || m == Material.BLUE_ORCHID
                    || m == Material.SHORT_GRASS || m == Material.TALL_GRASS
                    || m == Material.FERN || m == Material.LARGE_FERN
                    || Tag.FLOWERS.isTagged(m)) {
                String c = "plant";
                if (block.getBlockData().getAsString().contains("half=upper")) c = "upper";
                return c;
            }
            if (Tag.LEAVES.isTagged(m)) return "leaves";
            if (Tag.LOGS.isTagged(m) || Tag.PLANKS.isTagged(m)) return "wood";
            if (m == Material.GRASS_BLOCK || m == Material.STONE || m == Material.DIRT
                    || m == Material.MUD || Tag.SAND.isTagged(m)
                    || m == Material.GRAVEL || m == Material.DEEPSLATE) return "terrain";
            if (m == Material.WATER) return "water";
            return "";
        }

        /** Complete circles ×120 (every other), then finish the tracked cast. */
        private static void runAfterFrames(org.bukkit.Location loc2, double circleRadius,
                                           LifeVortexLifecycle session, boolean[] completed) {
            try { lifeVortexCompleteCircle(circleRadius, loc2); }
            catch (RuntimeException ex) { warnLifeVortexVisual(ex); }
            try {
                org.bukkit.scheduler.BukkitTask holding = new org.bukkit.scheduler.BukkitRunnable() {
                    int i;
                    @Override public void run() {
                        try {
                            i++;
                            if (i % 2 == 0) {
                                try { lifeVortexCompleteCircle(circleRadius, loc2); }
                                catch (RuntimeException ex) { warnLifeVortexVisual(ex); }
                            }
                            if (i >= 120) {
                                completed[0] = true;
                                session.finish();
                            }
                        } catch (RuntimeException ex) {
                            plugin.getLogger().warning("Life Vortex holding task stopped: " + ex);
                            session.finish();
                        }
                    }
                }.runTaskTimer(plugin, 2L, 2L);
                session.track(holding::cancel);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Life Vortex holding task could not start: " + ex);
                session.finish();
            }
        }

        private static void restoreVortex(Player p, UUID uuid, List<org.bukkit.Location> changed,
                                          Map<String, BlockData> origData, Map<String, BlockData> writtenData,
                                          Map<String, String> flags, LifeVortexFlagClaims claims, boolean completed) {
            int skipped = 0;
            int flagFailures = 0;
            for (org.bukkit.Location blockLoc : changed) {
                String key = blockLoc.getBlockX() + "," + blockLoc.getBlockY() + "," + blockLoc.getBlockZ();
                String flag = flags.get(key);
                try {
                    if (flag != null && LifeVortexFlags.shouldClear(Vars.getTemp(flag))) Vars.deleteTemp(flag);
                } catch (RuntimeException ex) {
                    flagFailures++;
                    plugin.getLogger().warning("Life Vortex flag cleanup failed: " + ex);
                }
                try {
                    var world = blockLoc.getWorld();
                    if (world == null || !world.isChunkLoaded(blockLoc.getBlockX() >> 4, blockLoc.getBlockZ() >> 4)) {
                        skipped++;
                        continue;
                    }
                    Block b = blockLoc.getBlock();
                    BlockData original = origData.get(key);
                    if (LifeVortexBlockRules.restore(true, original, writtenData.get(key), b.getBlockData())) {
                        b.setBlockData(original, false);
                    } else skipped++;
                } catch (RuntimeException ex) {
                    skipped++;
                    plugin.getLogger().warning("Life Vortex block restoration failed: " + ex);
                }
            }
            if (skipped > 0 || flagFailures > 0) {
                plugin.getLogger().warning("Life Vortex left " + skipped + " block(s) unchanged or unconfirmed and "
                        + flagFailures + " flag(s) unconfirmed; inspect the cast area.");
                try {
                    if (p.isOnline()) p.sendMessage(Text.mm("&cSome Vortex blocks or flags could not be safely restored; inspect the cast area."));
                } catch (RuntimeException ex) { plugin.getLogger().warning("Life Vortex warning could not be sent: " + ex); }
            }
            try {
                if (claims.clearGlobal(Vars.getTemp("-lifeActive"))) Vars.deleteTemp("-lifeActive");
            } catch (RuntimeException ex) { plugin.getLogger().warning("Life Vortex global flag cleanup failed: " + ex); }
            try {
                String ownerFlag = "-LifeVortexCasting::" + uuid;
                if (claims.clearOwner(Vars.getTemp(ownerFlag))) Vars.deleteTemp(ownerFlag);
            } catch (RuntimeException ex) { plugin.getLogger().warning("Life Vortex owner flag cleanup failed: " + ex); }
            if (completed) {
                try { Bliss.blissSetCooldown("Vitality::" + uuid, 31_000L, p); }
                catch (RuntimeException ex) { plugin.getLogger().warning("Life Vortex cooldown update failed: " + ex); }
            }
        }

        /* --- on damage: circle regen when dealing damage --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageRegen(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
            if (!(e.getDamager() instanceof Player attacker)) return;
            if (Boolean.TRUE.equals(Vars.getTemp("-LifeCircleRegen::" + attacker.getUniqueId()))) {
                attacker.addPotionEffect(new PotionEffect(
                        PotionEffectType.REGENERATION, 40, 1, false, false, true));
            }
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageHeartLock(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
            if (!(e.getDamager() instanceof Player attacker)) return;
            if (!(e.getEntity() instanceof Player victim)) return;

            // Heart Lock
            if (Bliss.isDisabled(attacker)) return;
            ItemStack held = attacker.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "life") || Bliss.getTier(held) != 2) return;
            if (!Bliss.gemNotBroken(held)) return;
            UUID vuuid = victim.getUniqueId();
            if (Boolean.TRUE.equals(Vars.getTemp("-LifeHeartLockActive::" + vuuid))) return;
            String key = "HeartLock::" + attacker.getUniqueId();
            if (!Bliss.canUsePower(key)) return;
            int energy = Bliss.energyOrZero(held);
            if (Bliss.isGoldGem(held) || energy > 4) Bliss.blissSetCooldown(key, ms(2, 0), attacker);
            else if (energy == 4) Bliss.blissSetCooldown(key, ms(2, 10), attacker);
            else if (energy == 3) Bliss.blissSetCooldown(key, ms(2, 20), attacker);
            else if (energy == 2) Bliss.blissSetCooldown(key, ms(2, 30), attacker);
            else Bliss.blissSetCooldown(key, ms(2, 35), attacker);

            double lockedMaxHearts = Math.max(1.0, victim.getHealth() / 2.0);
            Vars.setTemp("-LifeHeartLockMax::" + vuuid, lockedMaxHearts);
            Vars.setTemp("-LifeHeartLockActive::" + vuuid, true);
            LOCK_PLAYERS.add(vuuid);
            Instant now = Instant.now();
            Vars.setTemp("-LifeHeartLockAppliedAt::" + vuuid, now);
            Vars.setTemp("-LifeHeartLockLineAppliedAt::" + vuuid, now);
            Vars.setTemp("-LifeHeartLockCaster::" + vuuid, attacker.getUniqueId().toString());
            setMaxHealthHearts(victim, lockedMaxHearts);
            double capHp = Math.min(getMaxHealthHp(victim), lockedMaxHearts * 2.0);
            if (!victim.isDead() && victim.getHealth() > capHp) victim.setHealth(capHp);
            if (attacker.isOnline()) {
                if (!victim.isInvisible()) {
                    attacker.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>You used &f\u2665\u2665<##FE04B4>Heart Lock <##B8FFFB>on <##FE04B4>" + victim.getName()));
                } else {
                    attacker.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>You used &f\u2665\u2665<##FE04B4>Heart Lock <##B8FFFB>on <##FE04B4>&k???"));
                }
                if (!attacker.isInvisible()) {
                    victim.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>Your heart count has been locked for <##FE04B4>20 seconds <##B8FFFB>by <##FE04B4>" + attacker.getName()));
                } else {
                    victim.sendMessage(Text.mm("<##FE04B4>\ud83d\udd2e <##B8FFFB>Your heart count has been locked for <##FE04B4>20 seconds <##B8FFFB>by <##FE04B4>&k???"));
                }
            }
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageUndead(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
            if (!(e.getDamager() instanceof Player attacker)) return;
            if (Bliss.isDisabled(attacker)) return;
            ItemStack off = attacker.getInventory().getItemInOffHand();
            if (!Bliss.isWieldingGemOrGold(off, "life")) return;
            if (!isUndead(e.getEntity())) return;
            int energy = Bliss.energyOrZero(off);
            if (energy <= 4) return;
            double damage = LifeUndeadDamage.calculate(e.getDamage(), Bliss.getTier(off), Bliss.getGemTier(off));
            if (!Double.isFinite(damage)) return;
            e.setDamage(damage);
            GoldLifeParticles.schedule(plugin, () -> active, e, e.getEntity());
        }

        static boolean isUndead(Entity entity) {
            switch (entity.getType()) {
                case WITHER_SKELETON, WITHER, ZOMBIE, STRAY, HUSK, DROWNED, PHANTOM,
                     SKELETON, ZOGLIN, ZOMBIE_VILLAGER, ZOMBIFIED_PIGLIN:
                    return true;
                default:
                    return false;
            }
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageWitherImmunity(EntityDamageEvent e) {
            if (!(e.getEntity() instanceof Player victim)) return;
            if (Bliss.isDisabled(victim)) return;
            if (e.getCause() != EntityDamageEvent.DamageCause.WITHER) return;
            ItemStack off = victim.getInventory().getItemInOffHand();
            if (Bliss.isWieldingGemOrGold(off, "life")
                    && (Bliss.isGoldGem(off) || Bliss.energyOrZero(off) > 3)) {
                e.setCancelled(true);
                return;
            }
            ItemStack held = victim.getInventory().getItemInMainHand();
            if (Bliss.isWieldingGemOrGold(held, "life")
                    && (Bliss.isGoldGem(held) || Bliss.energyOrZero(held) > 3)) {
                e.setCancelled(true);
            }
        }

        /* --- consume: saturation / golden apple absorption --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onConsume(PlayerItemConsumeEvent e) {
            try {
                Player p = e.getPlayer();
                if (Bliss.isDisabled(p)) return;
                ItemStack gem = p.getInventory().getItemInOffHand();
                if (!Bliss.isWieldingGemOrGold(gem, "life")
                        || (!Bliss.isGoldGem(gem) && Bliss.energyOrZero(gem) <= 2)) return;
                ItemStack gemSnapshot = gem.clone();
                ItemStack consumed = e.getItem().clone();
                Material item = consumed.getType();
                boolean golden = item == Material.GOLDEN_APPLE;
                boolean enchanted = item == Material.ENCHANTED_GOLDEN_APPLE;
                UUID id = p.getUniqueId();
                UUID world = p.getWorld().getUID();
                Object token = pendingConsumes.begin(id);
                if (token == null) return;
                try {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!pendingConsumes.finish(id, token)) return;
                        try {
                            ItemStack current = p.getInventory().getItemInOffHand();
                            boolean eligible = p.isOnline() && p.isValid() && !p.isDead() && !Bliss.isDisabled(p)
                                    && Bliss.isWieldingGemOrGold(current, "life")
                                    && (Bliss.isGoldGem(current) || Bliss.energyOrZero(current) > 2);
                            if (!LifeConsumeRules.commit(active, e.isCancelled(), Bukkit.getPlayer(id) == p,
                                    world.equals(p.getWorld().getUID()), eligible, gemSnapshot.equals(current),
                                    consumed.equals(e.getItem()))) return;
                            if (golden || enchanted) {
                                try {
                                    p.removePotionEffect(PotionEffectType.ABSORPTION);
                                    p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION,
                                            60 * 20, enchanted ? 4 : 1, false, false, true));
                                } catch (RuntimeException ex) {
                                    plugin.getLogger().warning("Life apple absorption update failed: " + ex);
                                }
                                p.setSaturation(20f);
                            } else {
                                float result = LifeConsumeRules.saturation(p.getSaturation(),
                                        Bliss.getGemTier(current) == 1, Bliss.getTier(current) == 2);
                                if (Float.isFinite(result)) p.setSaturation(result);
                            }
                        } catch (RuntimeException ex) {
                            plugin.getLogger().warning("Life consume update failed: " + ex);
                        }
                    });
                } catch (RuntimeException ex) {
                    pendingConsumes.finish(id, token);
                    plugin.getLogger().warning("Life consume update could not be scheduled: " + ex);
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Life consume check failed: " + ex);
            }
        }
    }
}
