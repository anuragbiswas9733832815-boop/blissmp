package com.blissmp.features.mythical.auratus;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WindCharge;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared runtime state, cooldown/charge persistence (synced with {@link Vars}
 * for {@code ActionBarsFeature}), display/VFX builders, sound helpers, and
 * damage utilities converted from {@code Mythical/auratus.sk}.
 */
public final class AuratusState {

    public static final String ENTITY_TAG = "blissauratus";
    public static final boolean OPT_DOUBLE_CHAIN = true;
    public static final boolean OPT_CROSS_IMPACT_CLOUD = true;

    public final BlissMP plugin;

    /** Per-player runtime state keyed by player UUID. */
    public final Map<UUID, PlayerState> players = new ConcurrentHashMap<>();

    /** Per-chain-entity metadata keyed by display entity UUID. */
    public final Map<UUID, ChainMeta> chainMeta = new ConcurrentHashMap<>();

    /** Global registry of live chain displays (hooks + links). */
    public final Set<Entity> globalChains = ConcurrentHashMap.newKeySet();

    /** Detached ability displays (slam rings, hang heads, branch heads, cross boards). */
    public final Set<Entity> detachedDisplays = ConcurrentHashMap.newKeySet();

    /** Active hook-bound entities keyed by rope key ({@code uuid} or {@code uuid_double}). */
    public final Map<String, RopeState> ropes = new ConcurrentHashMap<>();

    /** Global Sky Cross barrier hitbox blocks per owner UUID string. */
    public final Map<String, List<Location>> crossHitboxBlocks = new ConcurrentHashMap<>();

    /** Global Sky Cross anchor points (shared fallback list). */
    public final List<Location> crossAnchors = new ArrayList<>();

    /** Wind charges launched by players: projectile UUID -> shooter UUID. */
    public final Map<UUID, UUID> windChargeOwner = new ConcurrentHashMap<>();
    public final Map<UUID, Set<WindCharge>> windChargesByOwner = new ConcurrentHashMap<>();

    /** Entities currently hung by Hang Sequence (no jump / no fall damage). */
    public final Set<UUID> hangVictims = ConcurrentHashMap.newKeySet();

    /** Entities currently pinned by Branched Chain (no jump) + owner mapping. */
    public final Map<UUID, UUID> branchedChainOwner = new ConcurrentHashMap<>();

    /** Most recent chain hit per victim; entries expire after five seconds. */
    public record RecentChainHit(UUID owner, long atMillis) { }
    public final Map<UUID, RecentChainHit> recentChainHits = new ConcurrentHashMap<>();

    public void recordChainHit(Player owner, LivingEntity victim) {
        recentChainHits.put(victim.getUniqueId(), new RecentChainHit(owner.getUniqueId(), nowMs()));
    }

    public void expireChainHits() {
        long now = nowMs();
        recentChainHits.values().removeIf(hit -> !AuratusCombatMath.withinGrace(now, hit.atMillis(), 5000));
    }

    /** Entities currently taking slam true damage (bypass shield/parry hooks). */
    public final Set<UUID> slamDamageFlag = ConcurrentHashMap.newKeySet();

    /** Players tracked by 1t/10t schedulers. */
    public final Set<UUID> chargePlayers = ConcurrentHashMap.newKeySet();
    public final Set<UUID> activeChainPlayers = ConcurrentHashMap.newKeySet();
    public final Set<UUID> tickPlayers = ConcurrentHashMap.newKeySet();
    public final Set<UUID> hookWatchPlayers = ConcurrentHashMap.newKeySet();
    public final Set<UUID> groundSlamPendingPlayers = ConcurrentHashMap.newKeySet();

    public AuratusState(BlissMP plugin) {
        this.plugin = plugin;
    }

    public PlayerState state(Player p) {
        return players.computeIfAbsent(p.getUniqueId(), id -> new PlayerState(id));
    }

    public PlayerState state(UUID id) {
        return players.computeIfAbsent(id, PlayerState::new);
    }

    // ==================================================================
    // Data structures
    // ==================================================================

    public static final class RopeState {
        public ItemDisplay hook;
        public final List<ItemDisplay> links = new ArrayList<>();
        public Location origin;
        public boolean follow;
        public boolean retracting;
        public double expandProgress;
        public String renderStyle;
    }

    public static final class ChainMeta {
        public final UUID ownerId;
        public int generation;
        public boolean isDouble;
        public int doubleGeneration;
        public boolean isHook;
        public boolean persistent = true;
        public long spawnAtMs = System.currentTimeMillis();
        public boolean returning;
        public boolean returned;
        public boolean impactSoundPlayed;
        public boolean nearPlayerSoundPlayed;
        public boolean hitCross;
        public float hookYaw;
        public float hookPitch;
        public Vector hookDirection;
        public long nearPlayerSinceMs;

        public ChainMeta(UUID ownerId, int generation) {
            this.ownerId = ownerId;
            this.generation = generation;
        }
    }

    public static final class PlayerState {
        public final UUID uuid;

        // Charge recharge & special expiry (epoch ms)
        public long chargeRechargeExpiryMs;
        public long specialAbilityExpiryMs;

        // Sneak boost
        public Double baseEntityReach;
        public boolean reachBonusActive;
        public boolean sneakHasteActive;

        // Primary chain & double chain
        public boolean activeChain;
        public int chainGeneration;
        public boolean chainCancel;
        public boolean primaryChainResolved;
        public boolean primaryChainHitBlock;
        public long chainStartedAtMs;
        public long chainHeartbeatMs;
        public boolean chainReturnActive;
        public boolean cancelAfterReturn;
        public int cancelAfterReturnGeneration;
        public boolean hookAbortInProgress;
        public boolean hookHardAborted;
        public boolean hookReelCancelled;
        public final Set<Entity> chainEntities = ConcurrentHashMap.newKeySet();
        public Vector chainInitialDirection;
        public float chainInitialYaw;
        public Location chainOriginLocation;

        public boolean doubleChainRunning;
        public int doubleChainGeneration;
        public boolean doubleChainReturnActive;
        public long doubleChainFirstShotAtMs;
        public boolean doubleChainUsed;
        public double doubleChainSideX;
        public double doubleChainSideZ;

        // Reeling
        public boolean reeling;
        public boolean selfReel;
        public String reelType;
        public double reelAccelerationRamp;
        public double reelSpeed;
        public double reelForce;
        public double reelPeak;
        public double reelPeakSpeed;
        public double reelEstimatedStrength;
        public Location reelLoc;
        public boolean reelFallProtection;
        public long reelFallProtectionGraceAtMs;

        // Ground slam & sneak window
        public boolean slamPending;
        public boolean slamExecuting;
        public boolean slamImpactLock;
        public boolean slamAborted;
        public boolean slamRejecting;
        public boolean slamHookBroken;
        public boolean slamHookVisualHidden;
        public boolean slamDetachedGrace;
        public boolean slamWindowExpired;
        public boolean slamGraceActive;
        public boolean slamImmune;
        public int slamSequence;
        public long slamWindowAtMs;
        public long groundSlamAtMs;
        public long slamGroundedGraceAtMs;
        public long slamHookNearRadiusAtMs;
        public boolean slamSneakArmed;
        public long slamSneakHoldSinceMs;
        public boolean slamSneakHoldCancelled;
        public long slamNotSneakingSinceMs;
        public String slamRopeKey;
        public ItemDisplay groundSlamHook;
        public String groundSlamKey;
        public int groundSlamGeneration;
        public Location groundSlamAnchor;
        public Vector groundSlamDirection;
        public float groundSlamYaw;
        public float groundSlamPitch;
        public double groundSlamPeakFall;
        public double groundSlamPeakHorizontal;
        public double groundSlamPeakReel;
        public double groundSlamReelPeak;
        public double groundSlamReelStrength;
        public double groundSlamObservedSpeed;
        public Location slamAnchorLocation;
        public Location slamAnchorHitLocation;
        public boolean slamAnchorBlockHit;
        public Vector slamAnchorDirection;
        public Vector slamAimDirection;
        public float slamHookYaw;
        public float slamHookPitch;
        public float slamPlayerPitch;
        public Vector preSlamVelocity;
        public Vector lastSlamDirection;
        public double slamPeakFallSpeed;
        public double slamPeakHorizontalSpeed;
        public double slamPeakReelSpeed;
        public Vector slamObservedDirection;
        public double slamObservedSpeed;
        public double slamObservedHorizontalTravel;
        public double slamObservedDownTravel;
        public double slamLandingFallCap = -1;
        public double slamLandingMovementCap = -1;
        public double slamLandingReelCap = -1;
        public final Map<UUID, Double> slamComboPriorDamage = new HashMap<>();
        public final Map<UUID, Double> slamDamageBudget = new HashMap<>();
        public final Set<String> slamDamageApplied = new HashSet<>();
        public final Set<Integer> slamCastResolved = new HashSet<>();

        // Multi-pierce & Hang combo
        public boolean multiPierceInFlight;
        public boolean multiVictimReelActive;
        public boolean multiVictimReelStarted;
        public boolean hangComboRunning;
        public boolean shieldChainComboRunning;
        public boolean hangComboRopesStopped;
        public final List<LivingEntity> hangComboTargets = new ArrayList<>();
        public final Set<UUID> hangComboShieldVictimHit = new HashSet<>();
        public final Set<UUID> hangComboVictimReeled = new HashSet<>();
        public final Set<UUID> hangComboVictimReeling = new HashSet<>();
        public final Set<UUID> hangComboVictimProcessed = new HashSet<>();
        public final Map<UUID, Location> hangComboVictimHitLoc = new HashMap<>();
        public LivingEntity hangComboHookTarget;
        public LivingEntity hangComboTarget;
        public Location hangComboShieldHitLoc;

        // Twin shield & parry
        public ItemDisplay shield1;
        public ItemDisplay shield2;
        public Entity shieldCarrier;
        public Location shieldSpawnLoc;
        public Location shieldBranchOrigin;
        public Location shield2InitialLoc;
        public Vector shield1Direction;
        public double shield1Distance;
        public double shield1Velocity;
        public int shield1AgeTicks;
        public double shield2Distance;
        public double shield2Velocity;
        public int shield2AgeTicks = -1;
        public long shieldOriginalStartMs;
        public int shieldStartTick = -1;
        public int lastDamageTick = -1;
        public long parryNoFallAtMs;
        public long lastRightClickMs;
        public long lastLeftClickMs;
        public long branchWindowAtMs;
        public boolean parryActive;
        public long parryGraceAtMs;
        public boolean perfectParry;
        public long perfectParryAtMs;
        public boolean comboParryState;
        public boolean comboShieldParried;
        public boolean sneakCrossPending;
        public boolean crossShieldCleanupDeferred;
        public final Set<UUID> shieldWindHit = new HashSet<>();

        // Branched chain
        public int branchGen;
        public LivingEntity branchVictim;
        public ItemDisplay branchHead;
        public final List<ItemDisplay> branchLinks = new ArrayList<>();

        // Sky cross
        public Location skyCross;
        public String crossPhase;
        public Location crossRiseStart;
        public Location crossSkyLoc;
        public int crossTick;
        public ItemDisplay crossBoard;
        public float crossBoardYaw;
        public Location crossForcedRiseStart;

        public PlayerState(UUID uuid) {
            this.uuid = uuid;
        }
    }

    // ==================================================================
    // Cooldown & charge helpers (exact Vars keys for ActionBarsFeature)
    // ==================================================================

    public static long nowMs() {
        return System.currentTimeMillis();
    }

    public long remainingTicks(Player p, int slot) {
        String name = p.getName();
        Object exp = Vars.get("AuratusExpiry" + slot + "." + name);
        if (exp instanceof Number n) {
            return (n.longValue() - nowMs()) / 50L;
        }
        double sec = Vars.getDouble("AuratusSec" + slot + "." + name, 0.0);
        if (sec > 0) {
            return (long) (sec * 20.0);
        }
        return 0L;
    }

    public void ensureExpiry(Player p, int slot) {
        String name = p.getName();
        if (Vars.get("AuratusExpiry" + slot + "." + name) == null) {
            double sec = Vars.getDouble("AuratusSec" + slot + "." + name, 0.0);
            if (sec > 0) {
                Vars.set("AuratusExpiry" + slot + "." + name, nowMs() + (long) (sec * 1000.0));
            }
        }
    }

    public void setCooldown(Player p, int slot, double seconds) {
        String name = p.getName();
        if (seconds <= 0) {
            Vars.delete("AuratusExpiry" + slot + "." + name);
            Vars.set("AuratusSec" + slot + "." + name, 0);
            Vars.set("Auratus.cooldown" + slot + "::" + name, false);
            return;
        }
        long expiry = nowMs() + (long) (seconds * 1000.0);
        Vars.set("AuratusExpiry" + slot + "." + name, expiry);
        Vars.set("AuratusSec" + slot + "." + name, seconds);
        Vars.set("AuratusMax" + slot + "." + name, seconds);
        Vars.set("AuratusMin" + slot + "." + name, 0);
        Vars.set("Auratus.cooldown" + slot + "::" + name, true);
    }

    public void holdComboParryCooldown(Player p) {
        String name = p.getName();
        Vars.set("AuratusExpiry2." + name, nowMs() + 77_000L);
        Vars.set("AuratusSec2." + name, 77);
        Vars.set("AuratusMax2." + name, 77);
        Vars.set("AuratusMin2." + name, 0);
        Vars.set("Auratus.cooldown2::" + name, true);
    }

    public int getCharges(Player p) {
        Object o = Vars.get("AuratusCharges::" + p.getName());
        if (o instanceof Number n) {
            return n.intValue();
        }
        Vars.set("AuratusCharges::" + p.getName(), 2);
        return 2;
    }

    public void setCharges(Player p, int charges) {
        Vars.set("AuratusCharges::" + p.getName(), charges);
    }

    /** Approximate the updated two-slot refund using the legacy shared charge pool. */
    public void refundChainCharges(Player p) {
        setCharges(p, 2);
        startChargeRecharge(p); // clears the pending recharge and its HUD cooldown
        PlayerState st = state(p);
        st.doubleChainFirstShotAtMs = 0L;
        st.doubleChainUsed = false;
    }

    public void startChargeRecharge(Player p) {
        PlayerState st = state(p);
        int c = getCharges(p);
        if (c >= 2) {
            st.chargeRechargeExpiryMs = 0L;
            chargePlayers.remove(p.getUniqueId());
            setCooldown(p, 1, 0);
            return;
        }
        setCooldown(p, 1, 10);
        Object exp = Vars.get("AuratusExpiry1." + p.getName());
        st.chargeRechargeExpiryMs = exp instanceof Number n ? n.longValue() : nowMs() + 10_000L;
        chargePlayers.add(p.getUniqueId());
    }

    public boolean cooldownReady(Player p, int slot) {
        String name = p.getName();
        Object exp = Vars.get("AuratusExpiry" + slot + "." + name);
        if (exp instanceof Number n) {
            if (n.longValue() > nowMs()) {
                return false;
            }
            setCooldown(p, slot, 0);
            return true;
        }
        if (Boolean.TRUE.equals(Vars.get("Auratus.cooldown" + slot + "::" + name))) {
            double sec = Vars.getDouble("AuratusSec" + slot + "." + name, 0.0);
            if (sec > 0) {
                Vars.set("AuratusExpiry" + slot + "." + name, nowMs() + (long) (sec * 1000.0));
                return false;
            }
            Vars.set("Auratus.cooldown" + slot + "::" + name, false);
        }
        return true;
    }

    public boolean specialAbilityReady(Player p) {
        PlayerState st = state(p);
        if (!Boolean.TRUE.equals(Vars.get("Auratus.cooldown3::" + p.getName()))) {
            st.specialAbilityExpiryMs = 0L;
            return true;
        }
        if (st.specialAbilityExpiryMs > 0L) {
            if (st.specialAbilityExpiryMs > nowMs()) {
                return false;
            }
            st.specialAbilityExpiryMs = 0L;
        }
        return true;
    }

    public void setSpecialAbilityCooldown(Player p, double seconds) {
        state(p).specialAbilityExpiryMs = nowMs() + (long) (seconds * 1000.0);
        setCooldown(p, 3, seconds);
    }

    public void applyChainExhaustionCooldown(Player p) {
        setSpecialAbilityCooldown(p, 10);
    }

    public void setParryActive(Player p, boolean active) {
        state(p).parryActive = active;
        if (active) {
            Vars.setTemp("-AuratusParryActive::" + p.getName(), true);
        } else {
            Vars.deleteTemp("-AuratusParryActive::" + p.getName());
        }
    }

    public void setActiveChain(Player p, boolean active) {
        PlayerState st = state(p);
        st.activeChain = active;
        if (active) {
            activeChainPlayers.add(p.getUniqueId());
            tickPlayers.add(p.getUniqueId());
        } else {
            activeChainPlayers.remove(p.getUniqueId());
            if (st.crossPhase == null && !st.reachBonusActive && st.chainEntities.isEmpty()) {
                tickPlayers.remove(p.getUniqueId());
            }
        }
    }

    public void updateTickPlayer(Player p) {
        if (p == null || !p.isOnline()) {
            if (p != null) {
                tickPlayers.remove(p.getUniqueId());
            }
            return;
        }
        PlayerState st = state(p);
        boolean relevant = st.activeChain || st.crossPhase != null
                || !st.chainEntities.isEmpty() || st.reachBonusActive;
        if (relevant) {
            tickPlayers.add(p.getUniqueId());
        } else {
            tickPlayers.remove(p.getUniqueId());
        }
    }

    // ==================================================================
    // Cleanup of legacy sneak boost state
    // ==================================================================

    public void setSneakBoost(Player p, boolean enabled) {
        PlayerState st = state(p);
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        // The updated script uses short, refreshed haste rather than an
        // infinite offhand effect or an entity-reach base-value change.
        if (st.sneakHasteActive) {
            p.removePotionEffect(PotionEffectType.HASTE);
            st.sneakHasteActive = false;
        }
        if (st.reachBonusActive) {
            if (reach != null && st.baseEntityReach != null) {
                reach.setBaseValue(st.baseEntityReach);
            }
            st.reachBonusActive = false;
        }
        updateTickPlayer(p);
    }

    // ==================================================================
    // Style / trust / protection / damage helpers
    // ==================================================================

    public boolean isProg5Style(Player p) {
        Object perPlayer = Vars.get("AuratusChainStyle::" + p.getUniqueId());
        if (perPlayer != null) {
            return "prog5".equalsIgnoreCase(String.valueOf(perPlayer));
        }
        Object global = Vars.get("bcfg::auratus::chain-style");
        return global != null && "prog5".equalsIgnoreCase(String.valueOf(global));
    }

    public static boolean isTrusted(Player caster, Entity target) {
        if (target instanceof Player tp) {
            if (Bliss.isTrusted(caster, tp)) {
                return true;
            }
            return Boolean.TRUE.equals(Vars.get("Trusted::" + caster.getName() + "::" + tp.getName()));
        }
        return false;
    }

    public static double applyHeldGemFallProtection(Player p, double amount) {
        if (Bliss.isAuratusGem(p.getInventory().getItemInMainHand())
                || Bliss.isAuratusGem(p.getInventory().getItemInOffHand())) {
            return amount / 6.0;
        }
        return amount;
    }

    public void releaseReelFallProtection(Player p) {
        PlayerState st = state(p);
        if (st.reelFallProtection) {
            if (p.isOnline() && !Bliss.isOnGround(p)) {
                st.reelFallProtectionGraceAtMs = nowMs();
            } else {
                st.reelFallProtectionGraceAtMs = 0L;
            }
        }
        st.reelFallProtection = false;
    }

    public static void cutWebs(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        World w = loc.getWorld();
        int cx = loc.getBlockX(), cy = loc.getBlockY(), cz = loc.getBlockZ();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= 9) {
                        Block b = w.getBlockAt(cx + dx, cy + dy, cz + dz);
                        if (b.getType() == Material.COBWEB) {
                            b.setType(Material.AIR);
                        }
                    }
                }
            }
        }
    }

    /**
     * Skript {@code TrueDamage(target, hearts)}: {@code hearts} is in Skript
     * hearts (1 heart = 2.0 Bukkit HP). Preserves armor when popping a held
     * Totem of Undying.
     */
    public static void trueDamage(LivingEntity target, double hearts) {
        if (target == null || !target.isValid() || target.isDead() || hearts <= 0) {
            return;
        }
        double hp = hearts * 2.0;
        target.setNoDamageTicks(0);
        target.damage(0.0001);
        if (target.isDead() || !target.isValid()) {
            return;
        }
        target.setNoDamageTicks(0);
        double remaining = target.getHealth() - hp;
        if (remaining <= 0.0) {
            if (target instanceof Player p) {
                boolean hasTotem = p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                        || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
                if (hasTotem) {
                    EntityEquipment eq = p.getEquipment();
                    ItemStack h = eq.getHelmet();
                    ItemStack c = eq.getChestplate();
                    ItemStack l = eq.getLeggings();
                    ItemStack b = eq.getBoots();
                    eq.setHelmet(null);
                    eq.setChestplate(null);
                    eq.setLeggings(null);
                    eq.setBoots(null);
                    try {
                        p.setNoDamageTicks(0);
                        p.damage(hp);
                    } finally {
                        if (p.isValid() && !p.isDead()) {
                            eq.setHelmet(h);
                            eq.setChestplate(c);
                            eq.setLeggings(l);
                            eq.setBoots(b);
                        } else if (p.getWorld() != null) {
                            // Never silently delete armor if death occurred despite holding a totem
                            boolean keep = Boolean.TRUE.equals(
                                    p.getWorld().getGameRuleValue(org.bukkit.GameRules.KEEP_INVENTORY));
                            if (keep) {
                                eq.setHelmet(h);
                                eq.setChestplate(c);
                                eq.setLeggings(l);
                                eq.setBoots(b);
                            } else {
                                for (ItemStack piece : new ItemStack[]{h, c, l, b}) {
                                    if (piece != null && !piece.getType().isAir()) {
                                        p.getWorld().dropItemNaturally(p.getLocation(), piece);
                                    }
                                }
                            }
                        }
                    }
                    p.setNoDamageTicks(0);
                    return;
                }
            }
            target.setHealth(0.0);
        } else {
            target.setHealth(remaining);
        }
        target.setNoDamageTicks(0);
    }

    /**
     * Skript {@code auratusSlamTrueDamage(target, hearts)}: drains absorption
     * first (in HP), then applies remaining via {@link #trueDamage}.
     */
    public static void slamTrueDamage(LivingEntity target, double hearts) {
        if (target == null || !target.isValid() || target.isDead() || hearts <= 0) {
            return;
        }
        double hp = hearts * 2.0;
        target.setNoDamageTicks(0);
        double abs = target.getAbsorptionAmount();
        if (abs > 0.0) {
            if (abs >= hp) {
                target.setAbsorptionAmount(abs - hp);
                target.setNoDamageTicks(0);
                target.damage(0.0001);
                target.setNoDamageTicks(0);
                return;
            }
            hp -= abs;
            target.setAbsorptionAmount(0.0);
        }
        trueDamage(target, hp / 2.0);
    }

    /** Skript {@code auratusArmorEater(attacker, victim)}. */
    public static void armorEater(Player attacker, Player victim) {
        if (!Bliss.isAuratusGem(attacker.getInventory().getItemInOffHand())) {
            return;
        }
        EntityEquipment ve = victim.getEquipment();
        EntityEquipment ae = attacker.getEquipment();
        ve.setHelmet(damageArmor(ve.getHelmet(), 5));
        ae.setHelmet(repairArmor(ae.getHelmet(), 5));
        ve.setChestplate(damageArmor(ve.getChestplate(), 5));
        ae.setChestplate(repairArmor(ae.getChestplate(), 5));
        ve.setLeggings(damageArmor(ve.getLeggings(), 5));
        ae.setLeggings(repairArmor(ae.getLeggings(), 5));
        ve.setBoots(damageArmor(ve.getBoots(), 5));
        ae.setBoots(repairArmor(ae.getBoots(), 5));
    }

    public static ItemStack damageArmor(ItemStack piece, int delta) {
        if (piece == null || piece.getType().isAir()) {
            return piece;
        }
        int max = piece.getType().getMaxDurability();
        if (max <= 0) {
            return piece;
        }
        ItemMeta meta = piece.getItemMeta();
        if (meta instanceof Damageable d) {
            int next = Math.min(max - 1, d.getDamage() + delta);
            d.setDamage(Math.max(0, next));
            piece.setItemMeta(meta);
        }
        return piece;
    }

    public static ItemStack repairArmor(ItemStack piece, int delta) {
        if (piece == null || piece.getType().isAir()) {
            return piece;
        }
        ItemMeta meta = piece.getItemMeta();
        if (meta instanceof Damageable d) {
            d.setDamage(Math.max(0, d.getDamage() - delta));
            piece.setItemMeta(meta);
        }
        return piece;
    }

    // ==================================================================
    // Display builders, VFX, sounds & vector math
    // ==================================================================

    public static ItemDisplay spawnTaggedDisplay(Location loc) {
        ItemDisplay id = loc.getWorld().spawn(loc, ItemDisplay.class);
        id.setPersistent(false);
        id.addScoreboardTag(ENTITY_TAG);
        return id;
    }

    public static void setDisplayModel(ItemDisplay e, int model) {
        int cmd = switch (model) {
            case 12345 -> 4;
            case 12346 -> 6;
            case 12347 -> 5;
            case 12348 -> 3;
            case 12349 -> 2;
            default -> 0;
        };
        ItemStack item = new ItemStack(Material.COMMAND_BLOCK);
        if (cmd > 0) {
            ItemMeta m = item.getItemMeta();
            Bliss.setCustomModelData(m, cmd);
            item.setItemMeta(m);
        }
        e.setItemStack(item);
        if (model == 12346 || model == 12347) {
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBillboard(Display.Billboard.FIXED);
            setDisplayTransform(e, new Vector3f(0, 0, 0), new Vector3f(1, 1, 1));
        }
    }

    public static void setDisplayTransform(ItemDisplay e, Vector3f translation, Vector3f scale) {
        e.setTransformation(new Transformation(
                translation,
                new Quaternionf(),
                scale,
                new Quaternionf()));
    }

    public static void setDisplayScale(ItemDisplay e, float sx, float sy, float sz) {
        Transformation cur = e.getTransformation();
        e.setTransformation(new Transformation(
                cur.getTranslation(),
                cur.getLeftRotation(),
                new Vector3f(sx, sy, sz),
                cur.getRightRotation()));
    }

    public static void setDisplayTranslation(ItemDisplay e, float tx, float ty, float tz) {
        Transformation cur = e.getTransformation();
        e.setTransformation(new Transformation(
                new Vector3f(tx, ty, tz),
                cur.getLeftRotation(),
                cur.getScale(),
                cur.getRightRotation()));
    }

    public static void ropeDisplay(ItemDisplay e, boolean hook) {
        ItemStack item = new ItemStack(Material.COMMAND_BLOCK);
        ItemMeta m = item.getItemMeta();
        Bliss.setCustomModelData(m, hook ? 2 : 3);
        item.setItemMeta(m);
        e.setItemStack(item);
        if (hook) {
            setDisplayTransform(e, new Vector3f(0f, 0.24f, 0f), new Vector3f(1.40f, 1.40f, 1.40f));
            e.setTeleportDuration(1);
            e.setInterpolationDuration(2);
        } else {
            setDisplayTransform(e, new Vector3f(0f, 0f, 0f), new Vector3f(1.30f, 1.30f, 1.30f));
            e.setTeleportDuration(0);
            e.setInterpolationDuration(0);
        }
        e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        e.setBillboard(Display.Billboard.FIXED);
    }

    public static void whiteFlash(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        loc.getWorld().spawnParticle(Particle.FLASH, loc, 2, 0, 0, 0, 0,
                Color.fromRGB(255, 255, 255), true);
    }

    public static void auratusTrail(Location a, Location b) {
        if (a == null || b == null || a.getWorld() == null || !a.getWorld().equals(b.getWorld())) {
            return;
        }
        double d = a.distance(b);
        if (d < 0.3) {
            return;
        }
        World w = a.getWorld();
        Color col = Color.fromRGB(255, 255, 194);
        Vector dir = b.toVector().subtract(a.toVector()).normalize();
        double step = 0.30;
        int count = (int) Math.floor(d / step);
        Location pt = a.clone();
        Vector stepVec = dir.clone().multiply(step);
        Vector tiny = dir.clone().multiply(0.02);
        for (int i = 0; i < count; i++) {
            Location tgt = pt.clone().add(tiny);
            w.spawnParticle(Particle.TRAIL, pt, 3, 0.0, 0.0, 0.0, 0.0,
                    new Particle.Trail(tgt, col, 1), true);
            pt.add(stepVec);
        }
    }

    public static void playChainEntityHitSound(Location impact) {
        if (impact == null || impact.getWorld() == null) {
            return;
        }
        World w = impact.getWorld();
        w.playSound(impact, "block.chain.hit", 1.0f, 1.0f);
        w.playSound(impact, "entity.player.hurt", 0.6f, 1.4f);
        w.playSound(impact, "entity.zombie.break_wooden_door", 2.0f, 2.0f);
    }

    public static void playChainBlockHitSound(Location impact) {
        if (impact != null && impact.getWorld() != null) {
            impact.getWorld().playSound(impact, "block.chain.hit", 1.0f, 1.0f);
        }
    }

    public static void chainStep(Player p, Location atLoc) {
        p.getWorld().playSound(p.getLocation(), "block.chain.step", 0.6f, 1.28f);
        if (atLoc != null && atLoc.getWorld() != null) {
            atLoc.getWorld().playSound(atLoc, "block.chain.step", 0.6f, 1.28f);
        }
    }

    public static void chainReelStep(Player p) {
        p.getWorld().playSound(p.getLocation(), "block.chain.step", 0.6f, 0.67f);
    }

    public static void reelStep(Entity target) {
        target.getWorld().playSound(target.getLocation(), "block.chain.step", 0.6f, 0.67f);
    }

    public static void playSound(Location loc, String sound, float vol, float pitch) {
        if (loc != null && loc.getWorld() != null) {
            loc.getWorld().playSound(loc, sound, vol, pitch);
        }
    }

    public static boolean alive(Entity e) {
        return e != null && e.isValid() && !e.isDead();
    }

    public static float yawOf(Vector v) {
        if (v == null || (v.getX() == 0 && v.getZ() == 0)) {
            return 0f;
        }
        return (float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ()));
    }

    public static float pitchOf(Vector v) {
        if (v == null) {
            return 0f;
        }
        double horiz = Math.hypot(v.getX(), v.getZ());
        if (horiz == 0 && v.getY() == 0) {
            return 0f;
        }
        return (float) Math.toDegrees(Math.atan2(-v.getY(), horiz));
    }

    public static Vector safeDir(Vector v) {
        if (v == null || v.length() <= 0.001) {
            return new Vector(0, 0, 1);
        }
        return v.clone().normalize();
    }

    public static boolean isSolidBlock(Location loc) {
        return loc != null && loc.getWorld() != null && loc.getBlock().getType().isSolid();
    }

    public static void pullPlayerToward(Player pulled, Location destination, double maxStep) {
        if (pulled == null || !pulled.isOnline()) {
            return;
        }
        Location from = pulled.getLocation();
        if (!from.getWorld().equals(destination.getWorld())) {
            return;
        }
        Vector toward = destination.toVector().subtract(from.toVector());
        double dist = toward.length();
        if (dist <= 0.001) {
            pulled.setVelocity(new Vector(0, 0, 0));
            return;
        }
        double stepDist = Math.min(maxStep, dist);
        toward.normalize();
        Location nextLoc = from.clone().add(toward.clone().multiply(stepDist));
        nextLoc.setYaw(from.getYaw());
        nextLoc.setPitch(from.getPitch());
        Location headLoc = nextLoc.clone().add(0, 1.0, 0);
        Location topLoc = nextLoc.clone().add(0, 1.8, 0);
        if (!isSolidBlock(nextLoc) && !isSolidBlock(headLoc) && !isSolidBlock(topLoc)) {
            pulled.teleport(nextLoc);
            pulled.setVelocity(new Vector(0, 0, 0));
        } else {
            pulled.setVelocity(toward.multiply(0.67));
        }
    }
}
