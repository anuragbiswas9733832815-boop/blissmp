package com.blissmp.features.gems.astra;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.events.DragonGamesFeature;
import com.blissmp.features.particles.DomeParticlesFeature;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.GlowingLib;
import com.blissmp.utils.Text;
import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Gems/astra.sk} — the Astra gem feature suite:
 * Citizens NPC cache &amp; SkinsRestorer skin sync, per-viewer dark-purple
 * astral glow packets &amp; 20-second spectator tagging, Phantom Daggers
 * (5-stand orbiting array + boss bar, delegating projectile flight/hit/death
 * to {@link AstraDaggerSystem}), Spook on spectate, Astral Void (600-tick
 * 8-block disable dome), Astral Projection (personal border, decoy NPC,
 * blindness inside blocks, NPC left-click cancel), Dimensional Drift
 * (offhand double-click invisible horse + {@link PlayerInputEvent} double
 * jump + sneak cancel + fall immunity), Unbounded (melee spectator haunting
 * + 30s gem disable on exit), Phasing (10% T2 / 5% T1 dodge passive),
 * Soul Orb mob/player death harvest + sneak-right-click mob summon,
 * 1-second {@code -Disabled::*} countdown, and {@code /daggercooldown}.
 *
 * <p>Citizens, SkinsRestorer, and Mojang-mapped NMS glow packet classes are
 * invoked via runtime reflection so the plugin compiles cleanly against pure
 * Paper API and degrades gracefully when optional plugins are absent.</p>
 */
public final class AstraFeature implements Feature {

    private static final Particle.DustOptions PROJECTION_DUST =
            new Particle.DustOptions(Color.fromRGB(106, 11, 184), 1f);
    private static final Particle.DustOptions DRIFT_DUST =
            new Particle.DustOptions(Color.fromRGB(156, 16, 255), 1f);
    private static final Particle.DustOptions ASTRA_DUST =
            new Particle.DustOptions(Color.fromRGB(160, 31, 255), 1f);

    private BlissMP plugin;
    private Listener listener;
    private final List<BukkitTask> tasks = new ArrayList<>();
    private long nextVoidWarning;

    @Override
    public String name() {
        return "Gems/astra.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        onLoadSetup();

        AstraListener astraListener = new AstraListener();
        this.listener = astraListener;
        plugin.getServer().getPluginManager().registerEvents(astraListener, plugin);
        registerCitizensLeftClickListener(plugin, astraListener);

        plugin.getCommands().register(this::daggerCooldownCommand,
                "daggercooldown");

        // every 1 second — -Disabled::* countdown
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin,
                this::disabledTick, 20L, 20L));
        // every 4 ticks — astral tag 20s glow refresh
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin,
                this::astralTagTick, 4L, 4L));
        // every 10 ticks — Astral Void + Astral Projection timer/blindness
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin,
                this::everyTenTicks, 10L, 10L));
        // every 1 tick — projection particles, drift control/particles, unbounded particles
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin,
                this::everyOneTick, 1L, 1L));
        // every 5 ticks — projection border check + dagger boss bar drain
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin,
                this::everyFiveTicks, 5L, 5L));
        // every 2 ticks — orbiting phantom dagger armor stands
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin,
                this::daggerStandOrbitTick, 2L, 2L));
    }

    @Override
    public void disable() {
        if (listener != null) {
            if (listener instanceof AstraListener astra) {
                astra.active = false;
                astra.pendingVoid.clear();
            }
            org.bukkit.event.HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (BukkitTask task : tasks) {
            task.cancel();
        }
        tasks.clear();
        List<Object> voidPlayers = Vars.getTempList("-AstraVoidPlayers::*");
        if (voidPlayers != null) {
            for (Object entry : new ArrayList<>(voidPlayers)) {
                if (entry instanceof Player player) clearVoid(player.getUniqueId());
            }
        }
        Vars.deleteTemp("-AstraVoidPlayers::*");
        List<Object> daggerPlayers = Vars.getTempList("-AstraDaggerPlayers::*");
        if (daggerPlayers != null) {
            for (Object entry : new ArrayList<>(daggerPlayers)) {
                if (entry instanceof Player player) cleanupDaggerSession(player, true);
            }
        }
        Vars.deleteTemp("-AstraDaggerPlayers::*");
        CitizensSkinsBridge.resetRegistry();
    }

    // ------------------------------------------------------------------
    // on load
    // ------------------------------------------------------------------

    private void onLoadSetup() {
        List<Object> leftover = Vars.getTempList("-AstraDaggerProjectiles::*");
        if (leftover != null) {
            for (Object o : leftover) {
                if (o instanceof Projectile proj) {
                    proj.remove();
                }
            }
        }
        Vars.deleteTemp("-AstraDaggerProjectiles::*");
        Vars.deleteTemp("-AstraDaggerShooter::*");
        Vars.deleteTemp("-AstraDaggerSpawnedAt::*");
        Vars.deleteTemp("-AstraDaggerHit::*");
        Vars.deleteTemp("-AstraDaggerProcessing::*");

        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID uuid = p.getUniqueId();
            Object raw = Vars.getTemp("-Disabled::" + uuid);
            if (!(raw instanceof Number n)) {
                Vars.setTemp("-Disabled::" + uuid, 0);
            } else if (n.doubleValue() > 0) {
                addUniqueToTempList("-AstraDisabledPlayers::*", p);
            }
            if (!Vars.isTempSet("-daggercooldown::" + uuid)) {
                Vars.setTemp("-daggercooldown::" + uuid, false);
            }
        }
    }

    // ------------------------------------------------------------------
    // Citizens + SkinsRestorer NPC cache helpers (in-memory, lazy only)
    // ------------------------------------------------------------------

    /** Skript {@code astraApplyPlayerSkin(npc, p)}. */
    public static void astraApplyPlayerSkin(Object npc, Player p) {
        if (npc == null || p == null) {
            return;
        }
        CitizensSkinsBridge.applyPlayerSkin(npc, p);
    }

    /**
     * Lazily prepares an in-memory Citizens decoy NPC for Astral Projection.
     * Never called on {@code PlayerJoinEvent} and never spawns at world-border
     * cache coordinates, avoiding Citizens {@code PLAYER} NPC packet broadcasts
     * during join and persistent {@code saves.yml} leaks.
     */
    public static void astraEnsureNpcCache(Player p) {
        if (p == null) {
            return;
        }
        UUID uuid = p.getUniqueId();
        Object npc = null;
        Object cachedId = Vars.getTemp("-astraCacheNpcId::" + uuid);
        if (cachedId instanceof Number n) {
            npc = CitizensSkinsBridge.getNpcById(n.intValue());
        }
        if (npc == null) {
            npc = CitizensSkinsBridge.createPlayerNpc(p.getName());
            if (npc == null) {
                return; // Citizens absent
            }
            Integer id = CitizensSkinsBridge.getNpcId(npc);
            if (id != null) {
                Vars.setTemp("-astraCacheNpcId::" + uuid, id);
            }
        }
        String currentName = CitizensSkinsBridge.getNpcName(npc);
        if (!p.getName().equals(currentName)) {
            CitizensSkinsBridge.setNpcName(npc, p.getName());
        }
        astraApplyPlayerSkin(npc, p);
        Vars.setTemp("-astraSkinCacheNpc::" + uuid, npc);
    }

    /** Skript {@code astraReturnProjectionNpc(p)} — despawns the decoy NPC cleanly. */
    public static void astraReturnProjectionNpc(Player p) {
        if (p == null) {
            return;
        }
        UUID uuid = p.getUniqueId();
        Object npc = Vars.getTemp("-astraSkinCacheNpc::" + uuid);
        if (npc == null) {
            npc = Vars.getTemp("-npc::" + uuid);
        }
        if (npc != null) {
            CitizensSkinsBridge.despawnNpc(npc);
            Vars.setTemp("-astraSkinCacheNpc::" + uuid, npc);
            Vars.deleteTemp("-npc::" + uuid);
        }
    }

    /** Destroys any temporary in-memory Astra decoy NPC on disconnect. */
    private static void astraDestroyNpcOnQuit(UUID uuid) {
        Object npc = Vars.getTemp("-astraSkinCacheNpc::" + uuid);
        if (npc == null) {
            npc = Vars.getTemp("-npc::" + uuid);
        }
        if (npc != null) {
            CitizensSkinsBridge.despawnNpc(npc);
            CitizensSkinsBridge.destroyNpc(npc);
        }
        Vars.deleteTemp("-astraSkinCacheNpc::" + uuid);
        Vars.deleteTemp("-astraCacheNpcId::" + uuid);
        Vars.deleteTemp("-npc::" + uuid);
    }

    /** Skript {@code astraEquip(n, p)}. */
    public static void astraEquip(Object npc, Player p) {
        if (npc == null || p == null || !CitizensSkinsBridge.isNpcSpawned(npc)) {
            return;
        }
        Entity ent = CitizensSkinsBridge.getNpcEntity(npc);
        if (ent instanceof LivingEntity living && living.getEquipment() != null) {
            EntityEquipment dst = living.getEquipment();
            EntityEquipment src = p.getEquipment();
            if (src != null) {
                dst.setHelmet(src.getHelmet());
                dst.setChestplate(src.getChestplate());
                dst.setLeggings(src.getLeggings());
                dst.setBoots(src.getBoots());
                dst.setItemInMainHand(src.getItemInMainHand());
                dst.setItemInOffHand(src.getItemInOffHand());
            }
        }
    }

    // ------------------------------------------------------------------
    // Disabled timer
    // ------------------------------------------------------------------

    /** Clears any active {@code -Disabled::*} timer for {@code uuid}. */
    public static void clearDisabled(UUID uuid) {
        if (uuid == null) {
            return;
        }
        Vars.setTemp("-Disabled::" + uuid, 0);
    }

    /**
     * Decrements {@code -Disabled::<uuid>} by 1 second (clamped at 0) and
     * returns the remaining seconds.
     */
    public static int decrementDisabled(UUID uuid) {
        if (uuid == null) {
            return 0;
        }
        Object raw = Vars.getTemp("-Disabled::" + uuid);
        if (raw instanceof Number n) {
            int next = Math.max(0, (int) Math.floor(n.doubleValue()) - 1);
            Vars.setTemp("-Disabled::" + uuid, next);
            return next;
        }
        Vars.setTemp("-Disabled::" + uuid, 0);
        return 0;
    }

    /** Skript {@code astraSetDisabled(target, duration)}. */
    public static void astraSetDisabled(Entity target, int duration) {
        if (target == null) {
            return;
        }
        UUID targetUuid = target.getUniqueId();
        Vars.setTemp("-Disabled::" + targetUuid, Math.max(0, duration));
        if (duration > 0 && target instanceof Player player && player.isOnline()) {
            addUniqueToTempList("-AstraDisabledPlayers::*", player);
        }
    }

    private void disabledTick() {
        // Scan every online player so any feature setting -Disabled::<uuid>
        // (Astra, Revival pedestal, Spawn-Disable, NemAstra) always counts down
        // cleanly to 0 instead of freezing on the action bar.
        List<Object> stillDisabled = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID uuid = p.getUniqueId();
            Object raw = Vars.getTemp("-Disabled::" + uuid);
            if (raw instanceof Number n && n.doubleValue() > 0) {
                if (decrementDisabled(uuid) > 0) {
                    stillDisabled.add(p);
                }
            }
        }
        Vars.setTemp("-AstraDisabledPlayers::*", stillDisabled);
    }

    // ------------------------------------------------------------------
    // Per-viewer purple astral glow & 20s tagging
    // ------------------------------------------------------------------

    private static String astraSpookedName(Entity target) {
        if (target instanceof Player p) {
            return p.getName();
        }
        return target.getType().name().toLowerCase().replace("_", " ");
    }

    private static boolean astraViewerAuthorized(Player owner, Player viewer) {
        if (viewer.getUniqueId().equals(owner.getUniqueId())) {
            return true;
        }
        return Bliss.isTrusted(owner, viewer);
    }

    private static void astraAddGlowSource(String ownerUuid, Entity target,
                                           Player viewer) {
        String targetUuid = target.getUniqueId().toString();
        UUID viewerUuid = viewer.getUniqueId();
        String key = "-AstraGlowSources::" + targetUuid + "::"
                + viewerUuid + "::*";
        addUniqueToTempList(key, ownerUuid);
        NmsGlowBridge.applyViewerGlow(target, viewer);
    }

    private static void astraRemoveGlowSource(String ownerUuid,
                                              String targetUuid,
                                              Entity target, Player viewer) {
        UUID viewerUuid = viewer.getUniqueId();
        String key = "-AstraGlowSources::" + targetUuid + "::"
                + viewerUuid + "::*";
        removeFromTempList(key, ownerUuid);
        List<Object> sources = Vars.getTempList(key);
        if (sources == null || sources.isEmpty()) {
            NmsGlowBridge.removeViewerGlow(target, viewer);
        }
    }

    private static void astraEndAstralTag(String ownerUuid, String targetUuid,
                                          Entity target) {
        String ownersKey = "-AstraGlowTagOwners::" + targetUuid + "::*";
        removeFromTempList(ownersKey, ownerUuid);

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            astraRemoveGlowSource(ownerUuid, targetUuid, target, viewer);
        }

        List<Object> remainingOwners = Vars.getTempList(ownersKey);
        if (remainingOwners == null || remainingOwners.isEmpty()) {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                String memKey = "-AstraGlowMembership::" + viewer.getUniqueId()
                        + "::" + targetUuid;
                if (Boolean.TRUE.equals(Vars.getTemp(memKey))) {
                    NmsGlowBridge.removeViewerGlow(target, viewer);
                }
            }
            Vars.deleteTemp("-AstraGlowOriginalState::" + targetUuid);
        }
    }

    private void astralTagTick() {
        List<Object> owners = Vars.getTempList("-AstraTagOwners::*");
        if (owners == null || owners.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        List<Object> keepOwners = new ArrayList<>(owners.size());
        boolean ownersChanged = false;

        for (Object ownerObj : owners) {
            if (!(ownerObj instanceof Player owner) || !owner.isOnline()) {
                ownersChanged = true;
                continue;
            }
            keepOwners.add(owner);
            String ownerUuid = owner.getUniqueId().toString();
            List<String> targetKeys = Vars.tempChildKeys(
                    "-AstraTagged::" + ownerUuid + "::*");
            for (String targetKey : targetKeys) {
                Object targetObj = Vars.getTemp(
                        "-AstraTagged::" + ownerUuid + "::" + targetKey);
                if (!(targetObj instanceof Entity target)) {
                    Vars.deleteTemp("-AstraTagged::" + ownerUuid + "::" + targetKey);
                    Vars.deleteTemp("-AstraTaggedAt::" + ownerUuid + "::" + targetKey);
                    continue;
                }
                String targetUuid = target.getUniqueId().toString();
                Object taggedAtObj = Vars.getTemp(
                        "-AstraTaggedAt::" + ownerUuid + "::" + targetUuid);
                long taggedAt = taggedAtObj instanceof Number n
                        ? n.longValue() : 0L;

                if (!isAlive(target) || (now - taggedAt) > 20_000L) {
                    astraEndAstralTag(ownerUuid, targetUuid, target);
                    Vars.deleteTemp("-AstraTagged::" + ownerUuid + "::" + targetUuid);
                    Vars.deleteTemp("-AstraTaggedAt::" + ownerUuid + "::" + targetUuid);
                } else {
                    for (Player viewer : Bukkit.getOnlinePlayers()) {
                        if (astraViewerAuthorized(owner, viewer)) {
                            astraAddGlowSource(ownerUuid, target, viewer);
                        } else {
                            astraRemoveGlowSource(ownerUuid, targetUuid,
                                    target, viewer);
                        }
                    }
                }
            }
        }
        if (ownersChanged) {
            Vars.setTemp("-AstraTagOwners::*", keepOwners);
        }
    }

    // ------------------------------------------------------------------
    // Personal world border & projection helpers
    // ------------------------------------------------------------------

    /** Skript {@code setPersonalBorder(player, radius, warning, buffer)}. */
    public static void setPersonalBorder(Player player, double radius,
                                         int warning, double buffer) {
        WorldBorder border = Bukkit.createWorldBorder();
        border.setCenter(player.getLocation());
        border.setSize(radius * 2.0); // Skript radius -> Bukkit diameter
        border.setWarningDistance(warning);
        border.setDamageBuffer(buffer);
        player.setWorldBorder(border);
    }

    /** Skript {@code setPersonalBorder(player, radius)} (defaults: 5, 10). */
    public static void setPersonalBorder(Player player, double radius) {
        setPersonalBorder(player, radius, 5, 10.0);
    }

    private static void resetPlayerBorder(Player player) {
        player.setWorldBorder(player.getWorld().getWorldBorder());
        if (Boolean.TRUE.equals(Vars.get("dragongames::" + player.getUniqueId()))) {
            DragonGamesFeature.dragonGamesBorder(player, 1000);
        }
    }

    /** Skript {@code astraFinishProjection(p)}. */
    public static void astraFinishProjection(Player p) {
        UUID uuid = p.getUniqueId();
        Object npc = Vars.getTemp("-npc::" + uuid);
        p.setGameMode(GameMode.SURVIVAL);
        Vars.setTemp("-AstralProjection::" + uuid, false);
        removeFromTempList("-AstraProjectionPlayers::*", p);
        Vars.deleteTemp("-AstraProjectionTicks::" + uuid);
        Object savedLoc = Vars.getTemp("-Loc::" + uuid);
        if (savedLoc instanceof Location loc) {
            p.teleport(loc);
        }
        applyProjectionCancelCooldowns(p, true);
        resetPlayerBorder(p);
        if (npc != null) {
            astraReturnProjectionNpc(p);
        }
        Text.send(p, "<##A01FFF>🔮 <##B8FFFB>Your <##C7C7C7>Astral Projection "
                + "<##B8FFFB>has ended");
    }

    private static void applyProjectionCancelCooldowns(Player p,
                                                       boolean checkGoldHeld) {
        UUID uuid = p.getUniqueId();
        String key = "Astral::" + uuid;
        for (ItemStack item : p.getInventory().getContents()) {
            if (item != null && Bliss.isGem(item)) {
                Integer energyObj = Bliss.getEnergy(item);
                int e = energyObj != null ? energyObj : 0;
                if (e == 1) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(2, 50), p);
                }
                if (e == 2) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(2, 45), p);
                }
                if (e == 3) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(2, 40), p);
                }
                if (e == 4) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(2, 35), p);
                }
                if (e > 4) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(2, 30), p);
                }
            }
        }
        if (checkGoldHeld && Bliss.isGoldGem(p.getInventory().getItemInMainHand())) {
            Bliss.blissSetCooldown(key, Bliss.toMilliseconds(2, 30), p);
        }
    }

    /** Skript {@code astraParticles(p)}. */
    public static void astraParticles(Player p) {
        World w = p.getWorld();
        spawnDust(w, relativeLoc(p, 1.2, 0.5, 0.5), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 1.2, -0.5, -0.5), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 1.2, -0.5, 0.5), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 1.2, 0.5, -0.5), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 0.4, 0.3, 0.3), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 0.4, -0.3, -0.3), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 0.4, -0.3, 0.3), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 0.4, 0.3, -0.3), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 1.6, 0.3, 0.3), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 1.6, -0.3, -0.3), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 1.6, -0.3, 0.3), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, relativeLoc(p, 1.6, 0.3, -0.3), 1, 0, 0, 0, PROJECTION_DUST);
        spawnDust(w, p.getLocation(), 1, 0, 0, 0, PROJECTION_DUST);
    }

    // ------------------------------------------------------------------
    // Dimensional Drift helpers
    // ------------------------------------------------------------------

    /** Horizontal movement speed (blocks/tick) while steering the invisible ghost horse. */
    public static final double DRIFT_HORIZONTAL_SPEED = 0.55;

    /** Standard double-click activation window (milliseconds). */
    public static final long DRIFT_DOUBLE_CLICK_MS = 500L;

    /** True iff {@code lastClickMs} is within {@code windowMs} of {@code nowMs}. */
    public static boolean isWithinDoubleClickWindow(Long lastClickMs, long nowMs, long windowMs) {
        if (lastClickMs == null || windowMs <= 0L) {
            return false;
        }
        long delta = nowMs - lastClickMs;
        return delta >= 0L && delta <= windowMs;
    }

    /** Computes horizontal ghost-horse velocity vector from yaw + WASD inputs. */
    public static Vector computeDriftHorizontalVelocity(
            float yaw, boolean forward, boolean backward, boolean left, boolean right) {
        double radians = Math.toRadians(yaw);
        double sin = -Math.sin(radians);
        double cos = Math.cos(radians);
        Vector fwd = new Vector(sin, 0, cos);
        Vector leftVec = fwd.clone().rotateAroundY(Math.PI / 2.0);
        Vector move = new Vector(0, 0, 0);
        if (forward) move.add(fwd);
        if (backward) move.subtract(fwd);
        if (left) move.add(leftVec);
        if (right) move.subtract(leftVec);
        if (move.lengthSquared() > 1.0e-9) {
            move.normalize().multiply(DRIFT_HORIZONTAL_SPEED);
        }
        return move;
    }

    /** Registers {@code player} in the active Dimensional Drift tick list. */
    public static void addDriftPlayer(Player player) {
        if (player != null) {
            addUniqueToTempList("-AstraDriftPlayers::*", player);
        }
    }

    /** Silently removes a drift horse without death flash, sound, or leather drops. */
    private static void removeDriftHorse(Entity horse) {
        if (horse == null) {
            return;
        }
        horse.eject();
        horse.setSilent(true);
        if (!horse.isDead()) {
            horse.remove();
        }
    }

    /** Skript {@code astraControlDriftHorse(p, horse)}. */
    public static void astraControlDriftHorse(Player p, Entity horse) {
        Input input = p.getCurrentInput();
        float yaw = p.getLocation().getYaw();
        Vector move = computeDriftHorizontalVelocity(
                yaw, input.isForward(), input.isBackward(),
                input.isLeft(), input.isRight());
        Vector velocity = horse.getVelocity();
        if (move.lengthSquared() > 0) {
            velocity.setX(move.getX());
            velocity.setZ(move.getZ());
        } else {
            velocity.setX(velocity.getX() * 0.60);
            velocity.setZ(velocity.getZ() * 0.60);
        }
        horse.setVelocity(velocity);
        horse.setRotation(yaw, 0f);
    }

    /** Skript {@code astraDriftJump(p)} — ejects cleanly and launches 1 tick later so Paper dismount never cancels velocity. */
    public static void astraDriftJump(Player p) {
        UUID uuid = p.getUniqueId();
        if (!Boolean.TRUE.equals(Vars.getTemp("-driftActive::" + uuid))) {
            return;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-Jumping::" + uuid))) {
            return;
        }
        Object jumpsObj = Vars.getTemp("-jumpAmount::" + uuid);
        if (!(jumpsObj instanceof Number n) || n.intValue() <= 0) {
            return;
        }
        Object horseObj = Vars.getTemp("-astraHorse::" + uuid);
        if (!(horseObj instanceof Entity horse)
                || !horse.equals(p.getVehicle())) {
            return;
        }
        int session = Vars.getTempInt("-driftSession::" + uuid, 0);
        Vars.setTemp("-Jumping::" + uuid, true);
        Vars.setTemp("-jumpAmount::" + uuid, n.intValue() - 1);
        Vars.setTemp("-driftHorseLock::" + uuid, true);
        Vars.deleteTemp("-astraHorse::" + uuid);
        removeDriftHorse(horse);

        Vector lookDir = p.getLocation().getDirection();
        Vector pushFwd = lookDir.lengthSquared() > 1.0e-6
                ? lookDir.clone().normalize().multiply(1.35)
                : new Vector(0, 0, 0);
        Vector launch = new Vector(pushFwd.getX(), Math.max(0.72, pushFwd.getY() + 0.55), pushFwd.getZ());

        BlissMP inst = BlissMP.getInstance();
        Bukkit.getScheduler().runTaskLater(inst, () -> {
            if (!p.isOnline() || Vars.getTempInt("-driftSession::" + uuid, -1) != session) {
                return;
            }
            if (!Boolean.TRUE.equals(Vars.getTemp("-driftActive::" + uuid))) {
                Vars.deleteTemp("-Jumping::" + uuid);
                Vars.deleteTemp("-driftHorseLock::" + uuid);
                return;
            }
            p.setFallDistance(0f);
            p.setVelocity(launch);
            spawnDust(p.getWorld(), p.getLocation().add(0, 0.5, 0),
                    24, 0.5, 0.3, 0.5, DRIFT_DUST);
            p.getWorld().playSound(p.getLocation(),
                    "entity.breeze.jump", 1.1f, 1.2f);

            Bukkit.getScheduler().runTaskLater(inst, () -> {
                if (Vars.getTempInt("-driftSession::" + uuid, -1) == session) {
                    Vars.deleteTemp("-driftHorseLock::" + uuid);
                    Vars.setTemp("-Jumping::" + uuid, false);
                }
            }, 8L);
        }, 1L);
    }

    private static Horse summonDriftHorse(Player player) {
        Horse horse = player.getWorld().spawn(player.getLocation(), Horse.class);
        horse.setAdult();
        horse.setInvulnerable(true);
        horse.setInvisible(true);
        horse.setSilent(true);
        horse.setPersistent(false);
        horse.setCollidable(false);
        Bukkit.getMobGoals().removeAllGoals(horse);
        AttributeInstance speedAttr = horse.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speedAttr != null) {
            speedAttr.setBaseValue(0.34);
        }
        AttributeInstance healthAttr = horse.getAttribute(Attribute.MAX_HEALTH);
        if (healthAttr != null) {
            healthAttr.setBaseValue(20.0);
        }
        horse.setHealth(20.0);
        AttributeInstance stepAttr = horse.getAttribute(Attribute.STEP_HEIGHT);
        if (stepAttr != null) {
            stepAttr.setBaseValue(1.25);
        }
        horse.setTamed(true);
        horse.setOwner(player);
        horse.addPassenger(player);
        return horse;
    }

    // ------------------------------------------------------------------
    // Unbounded helpers
    // ------------------------------------------------------------------

    /** Skript {@code astraGetAstraEnergy(p)}. */
    public static int astraGetAstraEnergy(Player p) {
        int energy = 5;
        for (ItemStack item : p.getInventory().getContents()) {
            if (item == null) {
                continue;
            }
            if (Bliss.isGoldGem(item)) {
                return 5;
            }
            if (Bliss.isWieldingGemOrGold(item, "astra")) {
                Integer e = Bliss.getEnergy(item);
                energy = e != null ? e : 5;
                if (energy > 5) {
                    energy = 5;
                }
                return energy;
            }
        }
        return energy;
    }

    /** Skript {@code astraHauntedGem(p)}. */
    public static String astraHauntedGem(Player p) {
        for (ItemStack item : p.getInventory().getContents()) {
            if (item == null) {
                continue;
            }
            if (Bliss.isGoldGem(item)) {
                return "&x&F&6&C&5&0&0&lɢᴏʟᴅ &x&F&F&D&7&7&3ɢᴇᴍ";
            }
            String gem = Bliss.getGem(item);
            if ("astra".equals(gem)) {
                return "<##A01FFF>&lᴀsᴛʀᴀ";
            }
            if ("wealth".equals(gem)) {
                return "<##0EC912>&lᴡᴇᴀʟᴛʜ";
            }
            if ("puff".equals(gem)) {
                return "<##EFEFEF>&lᴘᴜғғ";
            }
            if ("speed".equals(gem)) {
                return "<##FEFD17>&lsᴘᴇᴇᴅ";
            }
            if ("life".equals(gem)) {
                return "<##FE04B4>&lʟɪғᴇ";
            }
            if ("strength".equals(gem)) {
                return "<##F10103>&lѕᴛʀᴇɴɢᴛʜ";
            }
            if ("flux".equals(gem)) {
                return "<##5ED7FF>&lғʟᴜx";
            }
            if ("fire".equals(gem)) {
                return "<##FE8120>&lғɪʀᴇ";
            }
        }
        return "";
    }

    /** Skript {@code astraSetHauntingCooldown(p)}. */
    public static void astraSetHauntingCooldown(Player p) {
        UUID pUuid = p.getUniqueId();
        Object raw = Vars.getTemp("-UnboundEnergy::" + pUuid);
        int energy = raw instanceof Number n
                ? n.intValue() : astraGetAstraEnergy(p);
        if (energy > 5) {
            energy = 5;
        }
        String key = "Daggers::" + pUuid;
        if (energy == 5) {
            Bliss.blissSetCooldown(key, Bliss.toMilliseconds(4, 30), p);
        } else if (energy == 4) {
            Bliss.blissSetCooldown(key, Bliss.toMilliseconds(5, 0), p);
        } else if (energy == 3) {
            Bliss.blissSetCooldown(key, Bliss.toMilliseconds(5, 30), p);
        } else if (energy == 2) {
            Bliss.blissSetCooldown(key, Bliss.toMilliseconds(6, 0), p);
        } else {
            Bliss.blissSetCooldown(key, Bliss.toMilliseconds(6, 30), p);
        }
    }

    /** Skript {@code astraFinishUnbound(p, victim)}. */
    public static void astraFinishUnbound(Player p, Player victim) {
        UUID pUuid = p.getUniqueId();
        if (Boolean.TRUE.equals(Vars.getTemp("-UnboundFinishing::" + pUuid))) {
            return;
        }
        Vars.setTemp("-UnboundFinishing::" + pUuid, true);

        Vars.setTemp("-Unbounded::" + pUuid, false);
        removeFromTempList("-AstraUnboundedPlayers::*", p);
        String gem = victim != null ? astraHauntedGem(victim) : "";

        if (victim != null && victim.isOnline()) {
            astraSetDisabled(victim, 30);
            if (!gem.isEmpty()) {
                if (victim.isInvisible()) {
                    Text.send(p, "<##A01FFF>🔮 <##B8FFFB>You haunted and "
                            + "disabled &e&k???&e's " + gem
                            + " <##B8FFFB>for &e30s");
                } else {
                    Text.send(p, "<##A01FFF>🔮 <##B8FFFB>You haunted and "
                            + "disabled &e" + victim.getName() + "'s " + gem
                            + " <##B8FFFB>for &e30s");
                }
            } else {
                Text.send(p, "<##A01FFF>🔮 <##B8FFFB>You haunted and "
                        + "disabled &e" + victim.getName()
                        + " <##B8FFFB>for &e30s");
            }
        }

        astraSetHauntingCooldown(p);
        Vars.deleteTemp("-UnboundVictim::" + pUuid);
        Vars.deleteTemp("-UnboundEnergy::" + pUuid);
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(),
                () -> Vars.deleteTemp("-UnboundFinishing::" + pUuid), 1L);
    }

    // ------------------------------------------------------------------
    // Repeating tasks (1t / 2t / 5t / 10t)
    // ------------------------------------------------------------------

    private void everyOneTick() {
        projectionParticlesTick();
        driftTick();
        unboundedParticlesTick();
    }

    private void projectionParticlesTick() {
        List<Object> players = Vars.getTempList("-AstraProjectionPlayers::*");
        if (players == null || players.isEmpty()) {
            return;
        }
        List<Object> keep = new ArrayList<>(players.size());
        boolean changed = false;
        for (Object obj : players) {
            if (!(obj instanceof Player p) || !p.isOnline()) {
                if (obj instanceof Player offline) {
                    Vars.deleteTemp("-AstraProjectionTicks::"
                            + offline.getUniqueId());
                }
                changed = true;
                continue;
            }
            UUID uuid = p.getUniqueId();
            if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
                keep.add(p);
                if (p.getGameMode() == GameMode.SPECTATOR) {
                    astraParticles(p);
                }
            } else {
                Vars.deleteTemp("-AstraProjectionTicks::" + uuid);
                changed = true;
            }
        }
        if (changed) {
            Vars.setTemp("-AstraProjectionPlayers::*", keep);
        }
    }

    private void driftTick() {
        List<Object> players = Vars.getTempList("-AstraDriftPlayers::*");
        if (players == null || players.isEmpty()) {
            return;
        }
        List<Object> keep = new ArrayList<>(players.size());
        boolean changed = false;
        for (Object obj : players) {
            if (!(obj instanceof Player driftPlayer)
                    || !driftPlayer.isOnline()) {
                changed = true;
                continue;
            }
            UUID uuid = driftPlayer.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.getTemp("-driftActive::" + uuid))) {
                changed = true;
                continue;
            }
            Object jumpsObj = Vars.getTemp("-jumpAmount::" + uuid);
            int jumps = jumpsObj instanceof Number n ? n.intValue() : 0;
            if (jumpsObj == null) {
                Vars.setTemp("-jumpAmount::" + uuid, 0);
            }

            boolean horseAlive = false;
            Object horseObj = Vars.getTemp("-astraHorse::" + uuid);
            if (horseObj instanceof Entity trackedHorse
                    && isAlive(trackedHorse)) {
                horseAlive = true;
                if (trackedHorse.equals(driftPlayer.getVehicle())) {
                    astraControlDriftHorse(driftPlayer, trackedHorse);
                }
            }

            boolean driftStopped = false;
            if (!horseAlive) {
                boolean landed = driftPlayer.getVehicle() == null
                        && (Bliss.isOnGround(driftPlayer) || driftPlayer.isInWater());
                if (landed) {
                    driftPlayer.setFallDistance(0f);
                    if (jumps <= 0) {
                        int session = Vars.getTempInt("-driftSession::" + uuid, 0);
                        driftPlayer.removePotionEffect(
                                PotionEffectType.INVISIBILITY);
                        Vars.setTemp("-driftActive::" + uuid, false);
                        Vars.deleteTemp("-Jumping::" + uuid);
                        Vars.deleteTemp("-driftHorseLock::" + uuid);
                        Vars.deleteTemp("-AstraDriftJumpKeyDown::" + uuid);
                        driftStopped = true;
                        changed = true;
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (Vars.getTempInt("-driftSession::" + uuid, -1) == session) {
                                Vars.setTemp("-driftNoFall::" + uuid, false);
                            }
                        }, 40L);
                    } else if (!Boolean.TRUE.equals(
                            Vars.getTemp("-Jumping::" + uuid))
                            && !Boolean.TRUE.equals(
                            Vars.getTemp("-driftHorseLock::" + uuid))) {
                        Horse horse = summonDriftHorse(driftPlayer);
                        if (horse != null) {
                            Vars.setTemp("-astraHorse::" + uuid, horse);
                        } else {
                            driftPlayer.removePotionEffect(
                                    PotionEffectType.INVISIBILITY);
                            Vars.setTemp("-driftActive::" + uuid, false);
                            Vars.setTemp("-driftNoFall::" + uuid, false);
                            driftStopped = true;
                            changed = true;
                        }
                    }
                }
            }

            if (!driftStopped) {
                keep.add(driftPlayer);
                Location loc = driftPlayer.getLocation().add(0, 1, 0);
                spawnDust(driftPlayer.getWorld(), loc, 20, 0.4, 0.4, 0.4,
                        DRIFT_DUST);
            }
        }
        if (changed) {
            Vars.setTemp("-AstraDriftPlayers::*", keep);
        }
    }

    private void unboundedParticlesTick() {
        List<Object> players = Vars.getTempList("-AstraUnboundedPlayers::*");
        if (players == null || players.isEmpty()) {
            return;
        }
        List<Object> keep = new ArrayList<>(players.size());
        boolean changed = false;
        for (Object obj : players) {
            if (!(obj instanceof Player p) || !p.isOnline()) {
                changed = true;
                continue;
            }
            if (Boolean.TRUE.equals(
                    Vars.getTemp("-Unbounded::" + p.getUniqueId()))) {
                keep.add(p);
                if (p.getGameMode() == GameMode.SPECTATOR) {
                    astraParticles(p);
                }
            } else {
                changed = true;
            }
        }
        if (changed) {
            Vars.setTemp("-AstraUnboundedPlayers::*", keep);
        }
    }

    private void everyFiveTicks() {
        projectionBorderTick();
        daggerBossBarTick();
    }

    private void projectionBorderTick() {
        List<Object> players = Vars.getTempList("-AstraProjectionPlayers::*");
        if (players == null || players.isEmpty()) {
            return;
        }
        List<Object> keep = new ArrayList<>(players.size());
        boolean changed = false;
        for (Object obj : players) {
            if (!(obj instanceof Player p) || !p.isOnline()) {
                if (obj instanceof Player offline) {
                    Vars.deleteTemp("-AstraProjectionTicks::"
                            + offline.getUniqueId());
                }
                changed = true;
                continue;
            }
            UUID uuid = p.getUniqueId();
            if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
                keep.add(p);
                if (p.getGameMode() != GameMode.SPECTATOR) {
                    resetPlayerBorder(p);
                }
            } else {
                Vars.deleteTemp("-AstraProjectionTicks::" + uuid);
                changed = true;
            }
        }
        if (changed) {
            Vars.setTemp("-AstraProjectionPlayers::*", keep);
        }
    }

    private void daggerBossBarTick() {
        List<Object> players = Vars.getTempList("-AstraDaggerPlayers::*");
        if (players == null || players.isEmpty()) {
            return;
        }
        List<Object> keep = new ArrayList<>(players.size());
        boolean changed = false;
        for (Object obj : players) {
            if (!(obj instanceof Player p) || !p.isOnline()) {
                changed = true;
                continue;
            }
            UUID uuid = p.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.getTemp("-Daggers::" + uuid))) {
                changed = true;
                continue;
            }
            Object barObj = Vars.getTemp("-daggersBossBar::" + uuid);
            BossBar bar = barObj instanceof BossBar b ? b : null;
            Object progObj = Vars.getTemp("-daggersBossBarProgress::" + uuid);
            int prog;
            if (progObj instanceof Number n) {
                prog = n.intValue();
            } else {
                prog = bar != null ? Math.round(bar.progress() * 100f) : 0;
            }
            if (prog > 0) {
                prog -= 1;
                Vars.setTemp("-daggersBossBarProgress::" + uuid, prog);
                if (bar != null) {
                    bar.progress(Math.max(0f, Math.min(1f, prog / 100f)));
                }
                keep.add(p);
            } else {
                if (bar != null) {
                    p.hideBossBar(bar);
                }
                for (int i = 1; i <= 5; i++) {
                    killDaggerStand(uuid, i);
                }
                Vars.setTemp("-daggerAmount::" + uuid, 0);
                Vars.setTemp("-Daggers::" + uuid, false);
                Vars.deleteTemp("-NemDaggerSession::" + uuid);
                Vars.deleteTemp("-daggersBossBarProgress::" + uuid);
                Bliss.blissSetCooldown("Daggers::" + uuid,
                        Bliss.toMilliseconds(4, 35), p);
                if (p.equals(Vars.getTemp("-Daggering"))) Vars.deleteTemp("-Daggering");
                changed = true;
            }
        }
        if (changed) {
            Vars.setTemp("-AstraDaggerPlayers::*", keep);
        }
    }

    /** End an interrupted shared dagger session without leaving displays or a boss bar behind. */
    private static void cleanupDaggerSession(Player player, boolean applyCooldown) {
        UUID uuid = player.getUniqueId();
        boolean active = Boolean.TRUE.equals(Vars.getTemp("-Daggers::" + uuid));
        Object bar = Vars.getTemp("-daggersBossBar::" + uuid);
        if (bar instanceof BossBar bossBar) player.hideBossBar(bossBar);
        for (int i = 1; i <= 5; i++) {
            killDaggerStand(uuid, i);
            Vars.deleteTemp("-Dagger" + i + "::" + uuid);
            Vars.deleteTemp("-ShotDagger" + i + "::" + uuid);
        }
        Vars.deleteTemp("-daggersBossBar::" + uuid);
        Vars.deleteTemp("-daggersBossBarProgress::" + uuid);
        Vars.deleteTemp("-daggerAmount::" + uuid);
        Vars.deleteTemp("-daggercooldown::" + uuid);
        Vars.deleteTemp("-NemDaggerSession::" + uuid);
        Vars.deleteTemp("-Daggers::" + uuid);
        if (player.equals(Vars.getTemp("-Daggering"))) Vars.deleteTemp("-Daggering");
        if (active && applyCooldown) {
            Bliss.blissSetCooldown("Daggers::" + uuid, Bliss.toMilliseconds(4, 35), player);
        }
    }

    private void warnVoid(RuntimeException ex) {
        long now = System.currentTimeMillis();
        if (now < nextVoidWarning) return;
        nextVoidWarning = now + 10_000;
        plugin.getLogger().warning("Astra timer or Void processing failed: " + ex);
    }

    private void everyTenTicks() {
        try { astralVoidTick(); }
        catch (RuntimeException ex) { warnVoid(ex); }
        try { projectionTimerTick(); }
        catch (RuntimeException ex) { warnVoid(ex); }
    }

    private void clearVoid(UUID id) {
        Vars.deleteTemp("-AstraVoidTicks::" + id);
        Vars.deleteTemp("-AstraVoidLoc::" + id);
    }

    private boolean voidCenterReady(Player owner, Location loc) {
        return owner.isOnline() && owner.isValid() && !owner.isDead()
                && Bukkit.getPlayer(owner.getUniqueId()) == owner && loc != null && loc.getWorld() != null
                && owner.getWorld().equals(loc.getWorld())
                && loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
    }

    private void voidPulse(Player owner, Location loc) {
        World world = loc.getWorld();
        try {
            for (Player other : world.getNearbyPlayers(loc, 8)) {
                if (!voidCenterReady(owner, loc)) break;
                try {
                    boolean sameWorld = world.equals(other.getWorld());
                    double distance = sameWorld ? other.getLocation().distanceSquared(loc) : Double.NaN;
                    boolean self = other.getUniqueId().equals(owner.getUniqueId());
                    boolean trusted = !self && Bliss.isTrusted(owner, other);
                    if (AstraVoidRules.target(self, sameWorld, other.isOnline(), other.isValid(),
                            other.isDead(), trusted, distance)
                            && AstraVoidRules.mayRefresh(Vars.getTemp("-Disabled::" + other.getUniqueId())))
                        astraSetDisabled(other, 2);
                } catch (RuntimeException ex) { warnVoid(ex); }
            }
        } catch (RuntimeException ex) { warnVoid(ex); }
        try { if (voidCenterReady(owner, loc)) DomeParticlesFeature.domeparticles(loc, 7, 1); }
        catch (RuntimeException ex) { warnVoid(ex); }
    }

    private void astralVoidTick() {
        List<Object> players = Vars.getTempList("-AstraVoidPlayers::*");
        if (players == null || players.isEmpty()) return;
        List<Object> keep = new ArrayList<>(players.size());
        boolean changed = false;
        for (Object obj : players) {
            if (!(obj instanceof Player owner)) { changed = true; continue; }
            UUID id = owner.getUniqueId();
            try {
                Object ticksObj = Vars.getTemp("-AstraVoidTicks::" + id);
                int ticks = ticksObj instanceof Number n ? n.intValue() : 0;
                Object locObj = Vars.getTemp("-AstraVoidLoc::" + id);
                if (ticks <= 0 || !(locObj instanceof Location loc) || !voidCenterReady(owner, loc)) {
                    clearVoid(id);
                    changed = true;
                    continue;
                }
                Vars.setTemp("-AstraVoidTicks::" + id, ticks - 10);
                keep.add(owner);
                voidPulse(owner, loc);
            } catch (RuntimeException ex) {
                warnVoid(ex);
                try { clearVoid(id); } catch (RuntimeException cleanup) { warnVoid(cleanup); }
                changed = true;
            }
        }
        if (changed) Vars.setTemp("-AstraVoidPlayers::*", keep);
    }

    private void projectionTimerTick() {
        List<Object> players = Vars.getTempList("-AstraProjectionPlayers::*");
        if (players == null || players.isEmpty()) {
            return;
        }
        List<Object> keep = new ArrayList<>(players.size());
        boolean changed = false;
        for (Object obj : players) {
            if (!(obj instanceof Player p) || !p.isOnline()) {
                if (obj instanceof Player offline) {
                    Vars.deleteTemp("-AstraProjectionTicks::"
                            + offline.getUniqueId());
                }
                changed = true;
                continue;
            }
            UUID uuid = p.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
                Vars.deleteTemp("-AstraProjectionTicks::" + uuid);
                changed = true;
                continue;
            }
            Object ticksObj = Vars.getTemp("-AstraProjectionTicks::" + uuid);
            int ticks = ticksObj instanceof Number n ? n.intValue() : 72000;
            ticks -= 10;
            Vars.setTemp("-AstraProjectionTicks::" + uuid, ticks);
            if (ticks <= 0) {
                astraFinishProjection(p);
                changed = true;
            } else {
                keep.add(p);
                Block currentBlock = p.getLocation().getBlock();
                Material mat = currentBlock.getType();
                if (!mat.isAir() && mat != Material.WATER) {
                    p.addPotionEffect(new PotionEffect(
                            PotionEffectType.BLINDNESS, 40, 3));
                }
            }
        }
        if (changed) {
            Vars.setTemp("-AstraProjectionPlayers::*", keep);
        }
    }

    private void daggerStandOrbitTick() {
        List<Object> players = Vars.getTempList("-AstraDaggerPlayers::*");
        if (players == null || players.isEmpty()) {
            return;
        }
        for (Object obj : players) {
            if (!(obj instanceof Player p) || !p.isOnline()) {
                continue;
            }
            UUID uuid = p.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.getTemp("-Daggers::" + uuid))) {
                continue;
            }
            Object amtObj = Vars.getTemp("-daggerAmount::" + uuid);
            int amount = amtObj instanceof Number n ? n.intValue() : 0;
            if (amount == 5) {
                tpStand(uuid, 1, relativeLoc(p, -0.1, 2.0, 0.1));
                tpStand(uuid, 2, relativeLoc(p, -0.1, 1.5, 1.0));
                tpStand(uuid, 3, relativeLoc(p, -0.1, 1.5, -1.0));
                tpStand(uuid, 4, relativeLoc(p, -0.1, 0.5, 1.7));
                tpStand(uuid, 5, relativeLoc(p, -0.1, 0.5, -1.7));
            } else if (amount == 4) {
                tpStand(uuid, 1, relativeLoc(p, -0.1, 2.0, 0.1));
                tpStand(uuid, 2, relativeLoc(p, -0.1, 1.5, 1.0));
                tpStand(uuid, 3, relativeLoc(p, -0.1, 1.5, -1.0));
                tpStand(uuid, 4, relativeLoc(p, -0.1, 0.5, 1.7));
            } else if (amount == 3) {
                tpStand(uuid, 1, relativeLoc(p, -0.1, 2.0, 0.1));
                tpStand(uuid, 2, relativeLoc(p, -0.1, 1.5, 1.0));
                tpStand(uuid, 4, relativeLoc(p, -0.1, 0.5, 1.7));
            } else if (amount == 2) {
                tpStand(uuid, 2, relativeLoc(p, -0.1, 1.5, 1.0));
                tpStand(uuid, 4, relativeLoc(p, -0.1, 0.5, 1.7));
            } else if (amount == 1) {
                tpStand(uuid, 4, relativeLoc(p, -0.1, 0.5, 1.7));
            }
        }
    }

    private static void tpStand(UUID uuid, int index, Location target) {
        Object standObj = Vars.getTemp("-Dagger" + index + "::" + uuid);
        if (standObj instanceof Entity stand && !stand.isDead()) {
            stand.teleport(target);
        }
    }

    // ------------------------------------------------------------------
    // Phantom dagger display stand helpers
    // ------------------------------------------------------------------

    private static ItemStack daggerDisplayItem() {
        ItemStack item = new ItemStack(Material.NAUTILUS_SHELL);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            Bliss.setCustomModelData(meta, 230);
            meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static void spawnDaggerDisplayStand(Player player, int index) {
        ItemStack helmet = daggerDisplayItem();
        ArmorStand stand = player.getWorld().spawn(player.getLocation(),
                ArmorStand.class, as -> {
                    as.setMarker(true);
                    as.setInvisible(true);
                    as.setInvulnerable(true);
                    as.addScoreboardTag(player.getName() + "dag" + index);
                    as.addScoreboardTag("astra_phantom_dagger_display");
                    as.addDisabledSlots(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                            EquipmentSlot.LEGS, EquipmentSlot.FEET,
                            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND);
                    EntityEquipment eq = as.getEquipment();
                    if (eq != null) {
                        eq.setHelmet(helmet);
                    }
                });
        Vars.setTemp("-Dagger" + index + "::" + player.getUniqueId(), stand);
    }

    private static void killDaggerStand(UUID uuid, int index) {
        Object standObj = Vars.getTemp("-Dagger" + index + "::" + uuid);
        if (standObj instanceof Entity stand && !stand.isDead()) {
            stand.remove();
        }
    }

    // ------------------------------------------------------------------
    // Command: /daggercooldown
    // ------------------------------------------------------------------

    private boolean daggerCooldownCommand(CommandSender sender, String label,
                                          String[] args) {
        if (!Bliss.isOpOrAdmin(sender)) {
            Text.send(sender, "&cOnly operators can use /daggercooldown.");
            return true;
        }
        Player target = args.length >= 1
                ? Bliss.resolveOnlinePlayer(args[0])
                : (sender instanceof Player p ? p : null);
        if (target == null) {
            Text.send(sender, "&cUsage: /daggercooldown [player]");
            return true;
        }
        Vars.setTemp("-daggercooldown::" + target.getUniqueId(), false);
        Text.send(sender, "<##A01FFF>Reset Astra Phantom Dagger cooldown for &f" + target.getName() + "<##A01FFF>.");
        return true;
    }

    // ------------------------------------------------------------------
    // Citizens NPCLeftClickEvent dynamic registration
    // ------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private void registerCitizensLeftClickListener(BlissMP plugin,
                                                   Listener listener) {
        try {
            Class<? extends Event> eventClass = (Class<? extends Event>)
                    Class.forName("net.citizensnpcs.api.event.NPCLeftClickEvent");
            Method getNpc = eventClass.getMethod("getNPC");
            EventExecutor executor = (l, event) -> {
                if (!eventClass.isInstance(event)) {
                    return;
                }
                try {
                    Object eventNpc = getNpc.invoke(event);
                    if (eventNpc != null) {
                        handleNpcLeftClick(eventNpc);
                    }
                } catch (ReflectiveOperationException ignored) {
                    // Citizens version mismatch
                }
            };
            plugin.getServer().getPluginManager().registerEvent(
                    eventClass, listener, EventPriority.NORMAL,
                    executor, plugin, false);
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            // Citizens is an optional soft-dependency
        }
    }

    private void handleNpcLeftClick(Object eventNpc) {
        for (Player loopPlayer : Bukkit.getOnlinePlayers()) {
            UUID uuid = loopPlayer.getUniqueId();
            Object tracked = Vars.getTemp("-npc::" + uuid);
            if (tracked != null && tracked.equals(eventNpc)
                    && Boolean.TRUE.equals(
                            Vars.getTemp("-AstralProjection::" + uuid))
                    && loopPlayer.getGameMode() == GameMode.SPECTATOR) {
                loopPlayer.setGameMode(GameMode.SURVIVAL);
                Vars.setTemp("-AstralProjection::" + uuid, false);
                removeFromTempList("-AstraProjectionPlayers::*", loopPlayer);
                Vars.deleteTemp("-AstraProjectionTicks::" + uuid);
                Entity npcEnt = CitizensSkinsBridge.getNpcEntity(eventNpc);
                if (npcEnt != null) {
                    loopPlayer.teleport(npcEnt.getLocation());
                } else {
                    Object savedLoc = Vars.getTemp("-Loc::" + uuid);
                    if (savedLoc instanceof Location loc) {
                        loopPlayer.teleport(loc);
                    }
                }
                astraReturnProjectionNpc(loopPlayer);
                applyProjectionCancelCooldowns(loopPlayer, false);
                resetPlayerBorder(loopPlayer);
            }
        }
    }

    // ------------------------------------------------------------------
    // Listeners
    // ------------------------------------------------------------------

    private final class AstraListener implements Listener {
        private final java.util.Map<UUID, VoidClick> pendingVoid = new java.util.HashMap<>();
        private boolean active = true;

        private final class VoidClick {
            final Player player;
            final Entity target;
            final UUID world;
            final int slot;
            final ItemStack item;
            final List<PlayerInteractEntityEvent> events = new ArrayList<>();
            boolean ambiguous;
            VoidClick(Player player, Entity target, ItemStack item) {
                this.player = player;
                this.target = target;
                this.world = player.getWorld().getUID();
                this.slot = player.getInventory().getHeldItemSlot();
                this.item = item.clone();
            }
        }

        /**
         * Skript {@code right click on entity}:
         * (1) Spectator Astral Projection 20s glow tagging;
         * (2) Non-spectator Tier 2 Astra Astral Void dome.
         */
        @EventHandler
        public void onRightClickEntity(PlayerInteractEntityEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            Entity target = event.getRightClicked();
            if (target == null) {
                return;
            }

            // (1) Astral Tagging in spectator projection
            if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))
                    && player.getGameMode() == GameMode.SPECTATOR) {
                String targetUuid = target.getUniqueId().toString();
                String ownerUuid = uuid.toString();

                if (target instanceof LivingEntity living
                        && living.isInvisible()) {
                    Text.send(player, "<##A01FFF>🔮 <##B8FFFB>Tagged &k???");
                } else if (target instanceof Player tp) {
                    Text.send(player, "<##A01FFF>🔮 <##B8FFFB>Tagged "
                            + tp.getName());
                } else {
                    Text.send(player, "<##A01FFF>🔮 <##B8FFFB>Tagged "
                            + astraSpookedName(target));
                }

                Vars.setTemp("-AstraTagged::" + ownerUuid + "::" + targetUuid,
                        target);
                addUniqueToTempList("-AstraTagOwners::*", player);
                Vars.setTemp("-AstraTaggedAt::" + ownerUuid + "::" + targetUuid,
                        System.currentTimeMillis());

                String glowOwnersKey = "-AstraGlowTagOwners::" + targetUuid + "::*";
                List<Object> glowOwners = Vars.getTempList(glowOwnersKey);
                if (glowOwners == null || glowOwners.isEmpty()) {
                    Vars.setTemp("-AstraGlowOriginalState::" + targetUuid,
                            target.isGlowing());
                }
                addUniqueToTempList(glowOwnersKey, ownerUuid);

                for (Player viewer : Bukkit.getOnlinePlayers()) {
                    if (astraViewerAuthorized(player, viewer)) {
                        astraAddGlowSource(ownerUuid, target, viewer);
                    }
                }
                return;
            }

            // (2) Wait for every listener to resolve entity-interaction cancellation.
            if (player.getGameMode() == GameMode.SPECTATOR || Bliss.isDisabled(player)) return;
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "astra")) return;
            VoidClick existing = pendingVoid.get(uuid);
            if (existing != null) {
                if (existing.player != player || existing.target != target) existing.ambiguous = true;
                existing.events.add(event);
                return;
            }
            try {
                VoidClick click = new VoidClick(player, target, held);
                click.events.add(event);
                pendingVoid.put(uuid, click);
                try {
                    Bukkit.getScheduler().runTask(plugin, () -> finishVoidClick(uuid, click));
                } catch (RuntimeException ex) {
                    pendingVoid.remove(uuid, click);
                    warnVoid(ex);
                }
            } catch (RuntimeException ex) { warnVoid(ex); }
        }

        private void finishVoidClick(UUID id, VoidClick click) {
            if (!pendingVoid.remove(id, click)) return;
            try {
                Player player = click.player;
                Entity target = click.target;
                boolean cancelled = false;
                for (PlayerInteractEntityEvent event : click.events) cancelled |= event.isCancelled();
                if (!AstraVoidClickRules.ready(active, click.ambiguous, cancelled,
                        player.isOnline(), player.isValid() && !player.isDead(), Bukkit.getPlayer(id) == player,
                        player.getWorld().getUID().equals(click.world),
                        player.getInventory().getHeldItemSlot() == click.slot,
                        click.item.equals(player.getInventory().getItemInMainHand()),
                        target.isValid() && !target.isDead(), target.getWorld().getUID().equals(click.world),
                        Bliss.isDisabled(player)) || player.getGameMode() == GameMode.SPECTATOR) return;
                ItemStack held = player.getInventory().getItemInMainHand();
                if (!Bliss.isWieldingGemOrGold(held, "astra") || Bliss.getTier(held) != 2
                        || !Bliss.gemNotBroken(held) || !Bliss.canUsePower("Astral::" + id)) return;
                long cooldown = AstraVoidRules.cooldownMillis(Bliss.getEnergy(held), Bliss.isGoldGem(held));
                if (cooldown == 0) return;
                Location loc = target.getLocation().clone();
                if (!voidCenterReady(player, loc)) return;
                Bliss.blissSetCooldown("Astral::" + id, cooldown, player);
                Vars.setTemp("-AstraVoidLoc::" + id, loc);
                Vars.setTemp("-AstraVoidTicks::" + id, 600);
                addUniqueToTempList("-AstraVoidPlayers::*", player);
                try { Text.send(player, "<##A01FFF>🔮 <##B8FFFB>You have activated &7Astral Void"); }
                catch (RuntimeException ex) { warnVoid(ex); }
                voidPulse(player, loc);
            } catch (RuntimeException ex) { warnVoid(ex); }
        }

        /**
         * Skript {@code left click} (Phantom Daggers) and {@code on right click}
         * (Astral Projection, Dimensional Drift, Soul Orb mob summon).
         */
        @EventHandler
        public void onInteract(PlayerInteractEvent event) {
            Action action = event.getAction();
            Player player = event.getPlayer();

            if (action == Action.LEFT_CLICK_AIR
                    || action == Action.LEFT_CLICK_BLOCK) {
                if (event.getHand() != EquipmentSlot.HAND) {
                    return;
                }
                handleLeftClickDaggers(player);
                return;
            }
            if (Bliss.isPrimaryRightClick(event)) {
                Block clicked = event.getClickedBlock();
                if (action == Action.RIGHT_CLICK_AIR && clicked == null
                        && event.getHand() == EquipmentSlot.HAND) {
                    handleRightClickProjection(player);
                }
                handleRightClickDrift(player, action, clicked);
                if (action == Action.RIGHT_CLICK_BLOCK && clicked != null) {
                    handleRightClickMobSummon(player, clicked);
                }
            }
        }

        private void handleLeftClickDaggers(Player player) {
            UUID uuid = player.getUniqueId();
            if (player.getGameMode() == GameMode.SPECTATOR) {
                return;
            }
            if (Boolean.TRUE.equals(Vars.getTemp("-Unbounded::" + uuid))) {
                return;
            }
            if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
                return;
            }
            if (Bliss.isDisabled(player)) {
                return;
            }
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "astra")
                    || Bliss.getTier(held) != 2
                    || !Bliss.gemNotBroken(held)) {
                return;
            }
            if (!Boolean.TRUE.equals(Vars.getTemp("-Daggers::" + uuid))) {
                if (!Bliss.canUsePower("Daggers::" + uuid)) {
                    return;
                }
                Text.send(player, "<##A01FFF>🔮 <##B8FFFB>You have used "
                        + "<##c7c7c7>Phantom Daggers");
                Object oldBarObj = Vars.getTemp("-daggersBossBar::" + uuid);
                if (oldBarObj instanceof BossBar oldBar) {
                    player.hideBossBar(oldBar);
                }
                BossBar bar = BossBar.bossBar(Component.text("Daggers"), 1f,
                        BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
                Vars.setTemp("-daggersBossBar::" + uuid, bar);
                Vars.setTemp("-daggersBossBarProgress::" + uuid, 100);
                player.showBossBar(bar);
                Vars.setTemp("-daggerAmount::" + uuid, 5);
                Vars.setTemp("-daggercooldown::" + uuid, false);
                Vars.setTemp("-Daggering", player);
                Vars.setTemp("-Daggers::" + uuid, true);
                addUniqueToTempList("-AstraDaggerPlayers::*", player);
                for (int i = 1; i <= 5; i++) {
                    Vars.setTemp("-ShotDagger" + i + "::" + uuid, false);
                    spawnDaggerDisplayStand(player, i);
                }
            } else if (!Boolean.TRUE.equals(
                    Vars.getTemp("-daggercooldown::" + uuid))) {
                player.playSound(player.getLocation(),
                        "item.trident.throw", 1f, 2f);
                Vars.setTemp("-daggercooldown::" + uuid, true);
                Object amtObj = Vars.getTemp("-daggerAmount::" + uuid);
                int amount = amtObj instanceof Number n ? n.intValue() : 0;
                if (amount == 5) {
                    Vars.setTemp("-daggerAmount::" + uuid, 4);
                    Vars.setTemp("-ShotDagger5::" + uuid, true);
                    killDaggerStand(uuid, 5);
                    AstraDaggerSystem.launchDagger(player);
                } else if (amount == 4) {
                    Vars.setTemp("-daggerAmount::" + uuid, 3);
                    Vars.setTemp("-ShotDagger3::" + uuid, true);
                    killDaggerStand(uuid, 3);
                    AstraDaggerSystem.launchDagger(player);
                } else if (amount == 3) {
                    Vars.setTemp("-daggerAmount::" + uuid, 2);
                    Vars.setTemp("-ShotDagger1::" + uuid, true);
                    killDaggerStand(uuid, 1);
                    AstraDaggerSystem.launchDagger(player);
                } else if (amount == 2) {
                    Vars.setTemp("-daggerAmount::" + uuid, 1);
                    Vars.setTemp("-ShotDagger2::" + uuid, true);
                    killDaggerStand(uuid, 2);
                    AstraDaggerSystem.launchDagger(player);
                } else if (amount == 1) {
                    Vars.setTemp("-daggerAmount::" + uuid, 0);
                    Vars.setTemp("-ShotDagger4::" + uuid, true);
                    killDaggerStand(uuid, 4);
                    AstraDaggerSystem.launchDagger(player);
                    Vars.setTemp("-Daggers::" + uuid, false);
                    Vars.deleteTemp("-daggersBossBarProgress::" + uuid);
                    Object barObj = Vars.getTemp("-daggersBossBar::" + uuid);
                    if (barObj instanceof BossBar bar) {
                        player.hideBossBar(bar);
                    }
                    String key = "Daggers::" + uuid;
                    Integer energyObj = Bliss.getEnergy(held);
                    int e = energyObj != null ? energyObj : 0;
                    if (e == 1) {
                        Bliss.blissSetCooldown(key, Bliss.toMilliseconds(1, 50), player);
                    }
                    if (e == 2) {
                        Bliss.blissSetCooldown(key, Bliss.toMilliseconds(1, 45), player);
                    }
                    if (e == 3) {
                        Bliss.blissSetCooldown(key, Bliss.toMilliseconds(1, 40), player);
                    }
                    if (e == 4) {
                        Bliss.blissSetCooldown(key, Bliss.toMilliseconds(1, 35), player);
                    }
                    if (e > 4) {
                        Bliss.blissSetCooldown(key, Bliss.toMilliseconds(1, 30), player);
                    }
                    if (Bliss.isGoldGem(held)) {
                        Bliss.blissSetCooldown(key, Bliss.toMilliseconds(1, 30), player);
                    }
                    Vars.deleteTemp("-Daggering");
                }
                Bukkit.getScheduler().runTaskLater(plugin,
                        () -> Vars.setTemp("-daggercooldown::" + uuid, false),
                        10L);
            }
        }

        private void handleRightClickProjection(Player player) {
            UUID uuid = player.getUniqueId();
            if (Bliss.isDisabled(player)) {
                return;
            }
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "astra")
                    || Bliss.getTier(held) != 2
                    || !Bliss.gemNotBroken(held)) {
                return;
            }
            String key = "Astral::" + uuid;
            if (!Bliss.canUsePower(key)) {
                return;
            }
            if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
                return;
            }
            Integer energyObj = Bliss.getEnergy(held);
            int e = energyObj != null ? energyObj : 0;
            if (e > 0) {
                Bliss.blissSetCooldown(key, Bliss.toMilliseconds(7, 45), player);
            }
            if (e > 2) {
                Bliss.blissSetCooldown(key, Bliss.toMilliseconds(5, 45), player);
            }
            if (e > 4) {
                Bliss.blissSetCooldown(key, Bliss.toMilliseconds(4, 45), player);
            }
            if (e > 6) {
                Bliss.blissSetCooldown(key, Bliss.toMilliseconds(4, 0), player);
            }
            if (e > 7) {
                Bliss.blissSetCooldown(key, Bliss.toMilliseconds(3, 45), player);
            }
            if (Bliss.isGoldGem(held)) {
                Bliss.blissSetCooldown(key, Bliss.toMilliseconds(3, 45), player);
            }
            Text.send(player, "<##A01FFF>🔮 <##B8FFFB>You have activated "
                    + "<##c7c7c7>Astral Projection");
            Location loc = player.getLocation().clone();
            Vars.setTemp("-Loc::" + uuid, loc);
            astraEnsureNpcCache(player);
            Object npc = Vars.getTemp("-astraSkinCacheNpc::" + uuid);
            if (npc != null) {
                if (!player.isInvisible()) {
                    if (!player.getName().equals(
                            CitizensSkinsBridge.getNpcName(npc))) {
                        CitizensSkinsBridge.setNpcName(npc, player.getName());
                    }
                    astraApplyPlayerSkin(npc, player);
                } else {
                    if (!"§k???".equals(CitizensSkinsBridge.getNpcName(npc))) {
                        CitizensSkinsBridge.setNpcName(npc, "§k???");
                    }
                    CitizensSkinsBridge.applyMugmSkin(npc);
                }
                if (CitizensSkinsBridge.isNpcSpawned(npc)) {
                    Entity ent = CitizensSkinsBridge.getNpcEntity(npc);
                    if (ent != null) {
                        ent.teleport(loc);
                    }
                } else {
                    CitizensSkinsBridge.spawnNpc(npc, loc);
                }
                astraEquip(npc, player);
                Vars.setTemp("-npc::" + uuid, npc);
                CitizensSkinsBridge.setNpcGravity(npc, false);
            }
            Vars.setTemp("-AstralProjection::" + uuid, true);
            Vars.setTemp("-AstraProjectionTicks::" + uuid, 72000);
            addUniqueToTempList("-AstraProjectionPlayers::*", player);
            player.setGameMode(GameMode.SPECTATOR);
            setPersonalBorder(player, 100);
        }

        private void handleRightClickDrift(Player player, Action action, Block clicked) {
            ItemStack main = player.getInventory().getItemInMainHand();
            ItemStack off = player.getInventory().getItemInOffHand();
            if (!Bliss.handCheck(main)
                    || player.getGameMode() == GameMode.SPECTATOR
                    || Bliss.isDisabled(player)) {
                return;
            }
            if (!Bliss.isWieldingGemOrGold(off, "astra")) {
                return;
            }
            int tier = Bliss.getTier(off);
            if ((tier != 1 && tier != 2) || !Bliss.gemNotBroken(off)) {
                return;
            }
            UUID uuid = player.getUniqueId();
            // Do not hijack sneak + right-click-block when player has saved mob kills to summon
            if (player.isSneaking() && action == Action.RIGHT_CLICK_BLOCK && clicked != null) {
                String name = player.getName();
                if (Vars.getTemp("-mobkills::" + name + "::1") != null
                        || Vars.getTemp("-mobkills::" + name + "::2") != null) {
                    return;
                }
            }
            // Do not re-trigger while already drifting
            if (Boolean.TRUE.equals(Vars.getTemp("-driftActive::" + uuid))) {
                return;
            }
            String dblKey = "-AstraDriftDblClick::" + uuid;
            long now = System.currentTimeMillis();
            Object prev = Vars.getTemp(dblKey);
            Long lastMs = prev instanceof Number n ? n.longValue() : null;
            if (!isWithinDoubleClickWindow(lastMs, now, DRIFT_DOUBLE_CLICK_MS)) {
                Vars.setTemp(dblKey, now);
                return;
            }
            Vars.deleteTemp(dblKey);

            String cdKey = "Drift::" + uuid;
            if (!Bliss.canUsePower(cdKey)) {
                String rem = Bliss.getActionBarCooldown(cdKey);
                Text.send(player, "<##A01FFF>🔮 <##FF686F>Your <##C7C7C7>Dimensional Drift "
                        + "<##FF686F>skill is on cooldown for <##A01FFF>" + rem);
                return;
            }

            // Start fresh Dimensional Drift session
            cleanupDriftHorse(uuid);
            int session = Vars.getTempInt("-driftSession::" + uuid, 0) + 1;
            Vars.setTemp("-driftSession::" + uuid, session);
            Vars.setTemp("-jumpAmount::" + uuid, 2);
            Vars.deleteTemp("-Jumping::" + uuid);
            Vars.deleteTemp("-driftHorseLock::" + uuid);
            Vars.deleteTemp("-AstraDriftJumpKeyDown::" + uuid);
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(0, 36), player);
            player.addPotionEffect(new PotionEffect(
                    PotionEffectType.INVISIBILITY, 200, 0));
            Text.send(player, "<##A01FFF>🔮 <##FF686F>You used "
                    + "<##C7C7C7>Dimensional Drift");
            player.getWorld().playSound(player.getLocation(),
                    "entity.enderman.teleport", 1.2f, 1.3f);

            Horse horse = summonDriftHorse(player);
            Vars.setTemp("-astraHorse::" + uuid, horse);
            Vars.setTemp("-driftActive::" + uuid, true);
            Vars.setTemp("-driftNoFall::" + uuid, true);
            addUniqueToTempList("-AstraDriftPlayers::*", player);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (Vars.getTempInt("-driftSession::" + uuid, -1) != session) {
                    return;
                }
                endDriftSession(player, false, session);
            }, 6L * 20L);
        }

        private void endDriftSession(Player player, boolean voluntaryCancel, int expectedSession) {
            UUID uuid = player.getUniqueId();
            if (expectedSession >= 0
                    && Vars.getTempInt("-driftSession::" + uuid, -1) != expectedSession) {
                return;
            }
            int activeSession = Vars.getTempInt("-driftSession::" + uuid, 0);
            Vars.setTemp("-driftActive::" + uuid, false);
            Vars.deleteTemp("-jumpAmount::" + uuid);
            Vars.deleteTemp("-AstraDriftJumpKeyDown::" + uuid);
            Vars.deleteTemp("-Jumping::" + uuid);
            Vars.deleteTemp("-driftHorseLock::" + uuid);
            removeFromTempList("-AstraDriftPlayers::*", player);
            if (player.isOnline()) {
                player.removePotionEffect(PotionEffectType.INVISIBILITY);
                player.setFallDistance(0f);
            }
            cleanupDriftHorse(uuid);
            if (voluntaryCancel && player.isOnline()) {
                Bliss.blissSetCooldown("Drift::" + uuid,
                        Bliss.toMilliseconds(0, 31), player);
            }
            // Clear fall-damage immunity after a short landing grace (never permanent!)
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (Vars.getTempInt("-driftSession::" + uuid, -1) == activeSession) {
                    Vars.setTemp("-driftNoFall::" + uuid, false);
                    cleanupDriftHorse(uuid);
                }
            }, 3L * 20L);
        }

        private void cleanupDriftHorse(UUID uuid) {
            Object horseObj = Vars.getTemp("-astraHorse::" + uuid);
            if (horseObj instanceof Entity activeHorse) {
                removeDriftHorse(activeHorse);
                Vars.deleteTemp("-astraHorse::" + uuid);
            }
        }

        private void handleRightClickMobSummon(Player player, Block clicked) {
            if (Bliss.isDisabled(player) || !player.isSneaking()) {
                return;
            }
            ItemStack off = player.getInventory().getItemInOffHand();
            if (!Bliss.isWieldingGemOrGold(off, "astra")) {
                return;
            }
            Integer energyObj = Bliss.getEnergy(off);
            int e = energyObj != null ? energyObj : 0;
            if (!Bliss.isGoldGem(off) && e <= 1) {
                return;
            }
            if (!clicked.getWorld().equals(player.getWorld())
                    || clicked.getLocation().distance(player.getLocation()) > 5.0) {
                return;
            }
            String name = player.getName();
            String listKey = "-mobkills::" + name + "::*";
            Object second = Vars.getTemp("-mobkills::" + name + "::2");
            Object first = Vars.getTemp("-mobkills::" + name + "::1");
            Location spawnLoc = clicked.getLocation().clone().add(0, 1, 0);
            if (second != null) {
                EntityType type = parseEntityType(String.valueOf(second));
                if (type != null) {
                    Entity spawned = player.getWorld().spawnEntity(spawnLoc, type);
                    Vars.setTemp("-AstraSpawning::" + spawned.getUniqueId(), 3);
                }
                removeFromTempList(listKey, second);
            } else if (first != null) {
                EntityType type = parseEntityType(String.valueOf(first));
                if (type != null) {
                    Entity spawned = player.getWorld().spawnEntity(spawnLoc, type);
                    Vars.setTemp("-AstraSpawning::" + spawned.getUniqueId(), 3);
                }
                Vars.deleteTemp(listKey);
            }
        }

        /** Skript {@code on PlayerInputEvent} — Dimensional Drift jump trigger. */
        @EventHandler
        public void onPlayerInput(PlayerInputEvent event) {
            Player inputPlayer = event.getPlayer();
            Input input = event.getInput();
            UUID uuid = inputPlayer.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.getTemp("-driftActive::" + uuid))) {
                Vars.deleteTemp("-AstraDriftJumpKeyDown::" + uuid);
                return;
            }
            if (input.isJump()) {
                if (!Boolean.TRUE.equals(
                        Vars.getTemp("-AstraDriftJumpKeyDown::" + uuid))) {
                    Vars.setTemp("-AstraDriftJumpKeyDown::" + uuid, true);
                    Object horseObj = Vars.getTemp("-astraHorse::" + uuid);
                    if (horseObj instanceof Entity horse
                            && horse.equals(inputPlayer.getVehicle())) {
                        astraDriftJump(inputPlayer);
                    }
                }
            } else {
                Vars.deleteTemp("-AstraDriftJumpKeyDown::" + uuid);
            }
        }

        /** Skript {@code on player start spectating} — Spook during Astral Projection. */
        @EventHandler
        public void onStartSpectating(PlayerStartSpectatingEntityEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
                return;
            }
            boolean nemGem = Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid));
            ItemStack held = player.getInventory().getItemInMainHand();
            boolean canSpook = nemGem
                    || (Bliss.isWieldingGemOrGold(held, "astra")
                        && Bliss.getTier(held) == 2
                        && Bliss.gemNotBroken(held));
            if (!canSpook) {
                return;
            }
            Entity target = event.getNewSpectatorTarget();
            if (target == null) {
                return;
            }
            boolean targetInvisible = target instanceof LivingEntity l
                    && l.isInvisible();
            if (targetInvisible) {
                Text.send(player, "<##A01FFF>🔮 <##B8FFFB>Spooked &e&k??? "
                        + "<##B8FFFB>for &e10s");
            } else {
                Text.send(player, "<##A01FFF>🔮 <##B8FFFB>Spooked &e"
                        + astraSpookedName(target) + " <##B8FFFB>for &e10s");
            }
            if (target instanceof Player tp) {
                Text.send(tp, "<##A01FFF>🔮 <##B8FFFB>You have been Spooked by "
                        + "&e" + player.getName() + " <##B8FFFB>for &e10 "
                        + "&7seconds");
            }
            if (target instanceof LivingEntity living) {
                living.addPotionEffect(new PotionEffect(
                        PotionEffectType.DARKNESS, 200, 0));
            }
            target.getWorld().playSound(target.getLocation(),
                    "entity.warden.nearby_closer", 20f, 0.5f);
            astraSetDisabled(target, 10);

            Object savedLoc = Vars.getTemp("-Loc::" + uuid);
            if (savedLoc instanceof Location loc) {
                player.teleport(loc);
            }
            player.setGameMode(GameMode.SURVIVAL);
            astraReturnProjectionNpc(player);
            Vars.setTemp("-AstralProjection::" + uuid, false);
            removeFromTempList("-AstraProjectionPlayers::*", player);
            Vars.deleteTemp("-AstraProjectionTicks::" + uuid);
            resetPlayerBorder(player);

            String key = "Astral::" + uuid;
            if (nemGem) {
                Bliss.blissSetCooldown(key, Bliss.toMilliseconds(4, 45), player);
            } else {
                Integer energyObj = Bliss.getEnergy(held);
                int e = energyObj != null ? energyObj : 0;
                if (e == 1) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(6, 30), player);
                }
                if (e == 2) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(5, 45), player);
                }
                if (e == 3) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(4, 30), player);
                }
                if (e == 4) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(3, 45), player);
                }
                if (e >= 5) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(2, 30), player);
                }
                if (Bliss.isGoldGem(held)) {
                    Bliss.blissSetCooldown(key, Bliss.toMilliseconds(2, 30), player);
                }
            }
        }

        /**
         * Skript {@code on player stop spectating} — Unbounded exit.
         * Runs at {@link EventPriority#LOW} so regular Astra Unbounded (which
         * sets {@code -UnboundVictim::uuid}) finishes cleanly before
         * {@code NemAstraFeature}'s {@code NORMAL}-priority handler runs.
         */
        @EventHandler(priority = EventPriority.LOW)
        public void onStopSpectating(PlayerStopSpectatingEntityEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.getTemp("-Unbounded::" + uuid))) {
                return;
            }
            Object victimObj = Vars.getTemp("-UnboundVictim::" + uuid);
            if (victimObj instanceof Player victim) {
                Vars.setTemp("-Unbounded::" + uuid, false);
                player.setGameMode(GameMode.SURVIVAL);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    player.teleport(victim);
                    astraFinishUnbound(player, victim);
                }, 1L);
            } else if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
                Vars.setTemp("-Unbounded::" + uuid, false);
                player.setGameMode(GameMode.SURVIVAL);
            }
        }

        /**
         * Paper 1.21 dismount handler — catches Shift dismount from the
         * invisible Dimensional Drift horse cleanly (where PlayerToggleSneakEvent
         * previously saw {@code getVehicle() == null}). Programmatic jump ejects
         * are ignored while {@code -Jumping::uuid} is true.
         */
        @EventHandler
        public void onEntityDismount(EntityDismountEvent event) {
            if (!(event.getEntity() instanceof Player player)) {
                return;
            }
            UUID uuid = player.getUniqueId();
            Object horseObj = Vars.getTemp("-astraHorse::" + uuid);
            if (!(horseObj instanceof Entity horse)
                    || !horse.equals(event.getDismounted())) {
                return;
            }
            if (Boolean.TRUE.equals(Vars.getTemp("-Jumping::" + uuid))
                    || Boolean.TRUE.equals(Vars.getTemp("-driftHorseLock::" + uuid))) {
                return;
            }
            if (Boolean.TRUE.equals(Vars.getTemp("-driftActive::" + uuid))) {
                endDriftSession(player, true, -1);
            } else {
                cleanupDriftHorse(uuid);
            }
        }

        /**
         * Skript {@code on sneak toggle}:
         * (1) Dimensional Drift cancel when riding {@code -astraHorse};
         * (2) Unbounded spectator exit.
         */
        @EventHandler
        public void onSneakToggle(PlayerToggleSneakEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();

            // (1) Drift sneak cancel fallback
            Object horseObj = Vars.getTemp("-astraHorse::" + uuid);
            if (horseObj instanceof Entity horse
                    && horse.equals(player.getVehicle())
                    && Boolean.TRUE.equals(Vars.getTemp("-driftActive::" + uuid))) {
                endDriftSession(player, true, -1);
            }

            // (2) Unbounded sneak exit
            if (Boolean.TRUE.equals(Vars.getTemp("-Unbounded::" + uuid))
                    && player.getGameMode() == GameMode.SPECTATOR) {
                Object victimObj = Vars.getTemp("-UnboundVictim::" + uuid);
                if (!(victimObj instanceof Player victim)) {
                    Vars.setTemp("-Unbounded::" + uuid, false);
                    player.setGameMode(GameMode.SURVIVAL);
                    return;
                }
                if (!Boolean.TRUE.equals(
                        Vars.getTemp("-UnboundFinishing::" + uuid))) {
                    Vars.setTemp("-Unbounded::" + uuid, false);
                    player.setGameMode(GameMode.SURVIVAL);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        player.teleport(victim);
                        astraFinishUnbound(player, victim);
                        spawnDust(player.getWorld(), player.getLocation(),
                                150, 1.0, 1.0, 1.0, ASTRA_DUST);
                        player.getWorld().playSound(player.getLocation(),
                                "entity.enderman.teleport", 2f, 0.7f);
                    }, 1L);
                }
            }
        }

        /**
         * Skript {@code on damage}:
         * (1) Fall damage immunity during Dimensional Drift;
         * (2) Damage immunity while Phasing;
         * (3) Unbounded activation on melee hit;
         * (4) Phasing dodge passive (10% T2 / 5% T1).
         */
        @EventHandler
        public void onDamage(EntityDamageEvent event) {
            Entity victim = event.getEntity();
            UUID victimUuid = victim.getUniqueId();

            // (1) Drift fall immunity
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                    && Boolean.TRUE.equals(
                            Vars.getTemp("-driftNoFall::" + victimUuid))) {
                event.setCancelled(true);
                return;
            }

            // (2) Invulnerable while phasing
            if (Boolean.TRUE.equals(Vars.getTemp("-phasing::" + victimUuid))) {
                event.setCancelled(true);
                return;
            }

            if (!(event instanceof EntityDamageByEntityEvent ebe)) {
                return;
            }
            Entity damager = ebe.getDamager();

            // (3) Unbounded melee activation
            if (damager instanceof Player attacker && !victim.equals(attacker)
                    && !Boolean.TRUE.equals(
                            Vars.getTemp("-AstraDaggerVictimDamage::" + victimUuid))
                    && !Boolean.TRUE.equals(
                            Vars.getTemp("-Daggers::" + attacker.getUniqueId()))
                    && !Boolean.TRUE.equals(Vars.getTemp(
                            "-AstraDaggerDamage::" + attacker.getUniqueId()))
                    && !Bliss.isDisabled(attacker)) {
                ItemStack held = attacker.getInventory().getItemInMainHand();
                if (Bliss.isWieldingGemOrGold(held, "astra")
                        && Bliss.getTier(held) == 2
                        && Bliss.gemNotBroken(held)) {
                    UUID aUuid = attacker.getUniqueId();
                    if (victim instanceof Player victimPlayer) {
                        if (Bliss.canUsePower("Daggers::" + aUuid)) {
                            if (!Boolean.TRUE.equals(
                                    Vars.getTemp("-Unbounded::" + aUuid))) {
                                Vars.setTemp("-Unbounded::" + aUuid, true);
                                addUniqueToTempList(
                                        "-AstraUnboundedPlayers::*", attacker);
                                Vars.setTemp("-UnboundFinishing::" + aUuid, false);
                                Vars.setTemp("-UnboundVictim::" + aUuid,
                                        victimPlayer);
                                Vars.setTemp("-UnboundEnergy::" + aUuid,
                                        astraGetAstraEnergy(attacker));
                                event.setCancelled(true);
                                if (!victimPlayer.isInvisible()) {
                                    Text.send(attacker, "<##A01FFF>🔮 <##B8FFFB>"
                                            + "You have used <##C7C7C7>Unbounded "
                                            + "<##B8FFFB>on &2"
                                            + victimPlayer.getName());
                                } else {
                                    Text.send(attacker, "<##A01FFF>🔮 <##B8FFFB>"
                                            + "You have used <##C7C7C7>Unbounded "
                                            + "<##B8FFFB>on &2&k???");
                                }
                                attacker.setGameMode(GameMode.SPECTATOR);
                                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                                    if (Boolean.TRUE.equals(
                                            Vars.getTemp("-Unbounded::" + aUuid))
                                            && attacker.getGameMode()
                                                    == GameMode.SPECTATOR) {
                                        attacker.setSpectatorTarget(victimPlayer);
                                    }
                                }, 1L);
                                return;
                            }
                        } else {
                            String msg = Bliss.getActionBarCooldown(
                                    "Daggers::" + aUuid);
                            Text.send(attacker, "<##A01FFF>🔮 <##C7C7C7>Unbounded "
                                    + "<##FF686F>is on cooldown for <##A01FFF>"
                                    + msg);
                        }
                    } else {
                        Text.send(attacker, "<##A01FFF>🔮&c You can only "
                                + "unbound on &eplayers");
                    }
                }
            }

            // (4) Phasing dodge passive
            if (!event.isCancelled()
                    && victim instanceof Player victimPlayer
                    && damager != null
                    && !victim.equals(damager)
                    && !Boolean.TRUE.equals(
                            Vars.getTemp("-phasing::" + victimUuid))) {
                for (ItemStack item : victimPlayer.getInventory().getContents()) {
                    if (item == null
                            || !Bliss.isWieldingGemOrGold(item, "astra")) {
                        continue;
                    }
                    int tier = Bliss.getTier(item);
                    if (tier == 2) {
                        boolean lowHp = victimPlayer.getHealth() < 4.0; // < 2 hearts
                        if (ThreadLocalRandom.current().nextInt(100) < 10) {
                            event.setCancelled(true);
                            triggerPhase(victimPlayer, false, lowHp);
                            break;
                        }
                    } else if (tier == 1) {
                        boolean lowHp = victimPlayer.getHealth() < 4.0; // < 2 hearts
                        if (ThreadLocalRandom.current().nextInt(100) < 5) {
                            event.setCancelled(true);
                            triggerPhase(victimPlayer, true, lowHp);
                            break;
                        }
                    }
                }
            }
        }

        private void triggerPhase(Player victim, boolean applyInvis,
                                  boolean lowHp) {
            UUID uuid = victim.getUniqueId();
            Vars.setTemp("-phasing::" + uuid, true);
            if (applyInvis) {
                victim.addPotionEffect(new PotionEffect(
                        PotionEffectType.INVISIBILITY, 10, 0));
            }
            hidePlayerFromAll(victim);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                revealPlayerToAll(victim);
                Vars.setTemp("-phasing::" + uuid, false);
                if (lowHp) {
                    AdvancementsFeature.addProgress(victim, "bliss/phase", 1);
                }
            }, 10L);
        }

        /** Skript {@code on player teleport} — block teleports during Unbounded & spectate teleports during Projection. */
        @EventHandler
        public void onTeleport(PlayerTeleportEvent event) {
            UUID uuid = event.getPlayer().getUniqueId();
            if (Boolean.TRUE.equals(Vars.getTemp("-Unbounded::" + uuid))) {
                event.setCancelled(true);
                return;
            }
            if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))
                    && event.getCause()
                            == PlayerTeleportEvent.TeleportCause.SPECTATE) {
                event.setCancelled(true);
            }
        }

        /** Skript {@code on death}: Soul orb harvest + Astra purple burst on holder death. */
        @EventHandler
        public void onDeath(EntityDeathEvent event) {
            LivingEntity victim = event.getEntity();
            if (victim instanceof Player player) pendingVoid.remove(player.getUniqueId());

            // (1) Soul orb harvest on kill while holding Astra in offhand
            Player attacker = victim.getKiller();
            if (attacker != null) {
                ItemStack off = attacker.getInventory().getItemInOffHand();
                if (Bliss.isWieldingGemOrGold(off, "astra")) {
                    Integer energyObj = Bliss.getEnergy(off);
                    int e = energyObj != null ? energyObj : 0;
                    if (Bliss.isGoldGem(off) || e > 2) {
                        Location mobLoc = victim.getLocation().clone();
                        if (!(victim instanceof Player)) {
                            String mobType = victim.getType().name();
                            addToTempList("-mobLocs::*", mobLoc);
                            addToTempList("-mobTypes::*", mobType);
                            startMobSoulOrb(attacker, mobLoc, mobType);
                        } else {
                            startPlayerSoulOrb(attacker, mobLoc);
                        }
                    }
                }
            }

            // (2) Purple dust burst & drift cleanup when an Astra holder dies
            if (victim instanceof Player deadPlayer) {
                UUID deadUuid = deadPlayer.getUniqueId();
                if (Boolean.TRUE.equals(Vars.getTemp("-driftActive::" + deadUuid))
                        || Vars.isTempSet("-astraHorse::" + deadUuid)) {
                    endDriftSession(deadPlayer, false, -1);
                    Vars.setTemp("-driftNoFall::" + deadUuid, false);
                }
                for (ItemStack item : deadPlayer.getInventory().getContents()) {
                    if (item != null
                            && Bliss.isWieldingGemOrGold(item, "astra")) {
                        spawnDust(deadPlayer.getWorld(),
                                deadPlayer.getLocation().add(0, 1, 0),
                                250, 1.0, 1.0, 1.0, ASTRA_DUST);
                        break;
                    }
                }
            }
        }

        private void startMobSoulOrb(Player attacker, Location mobLoc,
                                     String initialMobType) {
            final int[] iter = {0};
            final BukkitTask[] handle = new BukkitTask[1];
            handle[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (++iter[0] > 60 || !attacker.isOnline()
                        || attacker.isDead() || mobLoc.getWorld() == null) {
                    if (handle[0] != null) {
                        handle[0].cancel();
                    }
                    return;
                }
                if (attacker.getWorld().equals(mobLoc.getWorld())
                        && attacker.getLocation().distance(mobLoc) <= 1.0) {
                    healPlayer(attacker, 4.0); // 2 hearts
                    attacker.setSaturation(attacker.getSaturation() + 4f);

                    List<Object> locs = mutableTempList("-mobLocs::*");
                    List<Object> types = mutableTempList("-mobTypes::*");
                    String foundType = initialMobType;
                    int matchIdx = locs.indexOf(mobLoc);
                    if (matchIdx >= 0 && matchIdx < types.size()) {
                        foundType = String.valueOf(types.get(matchIdx));
                    }

                    String killsKey = "-mobkills::" + attacker.getName() + "::*";
                    List<Object> kills = mutableTempList(killsKey);
                    if (kills.size() >= 2) {
                        kills.remove(1);
                    }
                    kills.add(foundType);
                    Vars.setTemp(killsKey, kills);

                    if (matchIdx >= 0) {
                        locs.remove(matchIdx);
                        if (matchIdx < types.size()) {
                            types.remove(matchIdx);
                        }
                        Vars.setTemp("-mobLocs::*", locs);
                        Vars.setTemp("-mobTypes::*", types);
                    }
                    addToTempList("-collectedMobLocs::*", mobLoc);

                    ItemStack offNow = attacker.getInventory().getItemInOffHand();
                    if (!Bliss.isGoldGem(offNow)) {
                        Integer energyNow = Bliss.getEnergy(offNow);
                        if (energyNow != null) {
                            final int savedEnergy = energyNow;
                            Bliss.setEnergy(attacker, savedEnergy - 1);
                            Bukkit.getScheduler().runTaskLater(plugin,
                                    () -> Bliss.setEnergy(attacker, savedEnergy),
                                    4L);
                        }
                    }
                    healPlayer(attacker, 4.0); // 2 hearts
                    attacker.setSaturation(attacker.getSaturation() + 3f);
                    if (handle[0] != null) {
                        handle[0].cancel();
                    }
                } else {
                    spawnDust(mobLoc.getWorld(),
                            mobLoc.clone().add(0, 1, 0),
                            180, 0.15, 0.15, 0.15, ASTRA_DUST);
                }
            }, 0L, 10L);
        }

        private void startPlayerSoulOrb(Player attacker, Location mobLoc) {
            final int[] iter = {0};
            final BukkitTask[] handle = new BukkitTask[1];
            handle[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (++iter[0] > 60 || !attacker.isOnline()
                        || attacker.isDead() || mobLoc.getWorld() == null) {
                    if (handle[0] != null) {
                        handle[0].cancel();
                    }
                    return;
                }
                if (attacker.getWorld().equals(mobLoc.getWorld())
                        && attacker.getLocation().distance(mobLoc) <= 1.0) {
                    healPlayer(attacker, 8.0); // 4 hearts
                    attacker.setSaturation(attacker.getSaturation() + 10f);
                    if (handle[0] != null) {
                        handle[0].cancel();
                    }
                } else {
                    spawnDust(mobLoc.getWorld(),
                            mobLoc.clone().add(0, 1, 0),
                            180, 0.15, 0.15, 0.15, ASTRA_DUST);
                }
            }, 0L, 10L);
        }

        /**
         * Skript {@code on join} (all three join blocks in {@code astra.sk}):
         * glow team re-send, Citizens NPC cache &amp; stuck-projection restore,
         * {@code -Disabled} initialization &amp; player reveal.
         */
        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();

            // (1) Glow team re-send (fresh client connection has an empty scoreboard)
            Vars.deleteTemp("-AstraGlowViewerTeamSent::" + uuid);
            Vars.deleteTemp("-AstraGlowMembership::" + uuid + "::*");
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()
                        && Vars.isTempSet("-AstraGlowViewerTeam::" + uuid)
                        && !Boolean.TRUE.equals(
                                Vars.getTemp("-AstraGlowViewerTeamSent::" + uuid))) {
                    NmsGlowBridge.sendViewerGlowTeam(player);
                }
            }, 2L);

            // (2) Restore stuck Astral Projection (never spawn Citizens PLAYER NPCs on join)
            if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))
                    && player.getGameMode() == GameMode.SPECTATOR) {
                player.setGameMode(GameMode.SURVIVAL);
                Vars.setTemp("-AstralProjection::" + uuid, false);
                removeFromTempList("-AstraProjectionPlayers::*", player);
                Vars.deleteTemp("-AstraProjectionTicks::" + uuid);
                Object savedLoc = Vars.getTemp("-Loc::" + uuid);
                if (savedLoc instanceof Location loc) {
                    player.teleport(loc);
                }
                applyProjectionCancelCooldowns(player, true);
                astraReturnProjectionNpc(player);
                resetPlayerBorder(player);
            }

            // (3) -Disabled init + reveal player
            Object rawDisabled = Vars.getTemp("-Disabled::" + uuid);
            if (!(rawDisabled instanceof Number n)) {
                Vars.setTemp("-Disabled::" + uuid, 0);
            } else if (n.doubleValue() > 0) {
                addUniqueToTempList("-AstraDisabledPlayers::*", player);
            }
            revealPlayerToAll(player);
        }

        /**
         * Minecraft 1.21 clients preserve scoreboard teams across respawn.
         * Re-sending {@code ClientboundSetPlayerTeamPacket} with {@code METHOD_ADD}
         * for an already-registered {@code AGV<n>} team disconnects the client with
         * {@code Network Protocol Error ("A team with the name '...' already exists!")},
         * so respawn leaves the already-sent viewer team intact.
         */
        @EventHandler
        public void onRespawn(PlayerRespawnEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()
                        && Vars.isTempSet("-AstraGlowViewerTeam::" + uuid)
                        && !Boolean.TRUE.equals(
                                Vars.getTemp("-AstraGlowViewerTeamSent::" + uuid))) {
                    NmsGlowBridge.sendViewerGlowTeam(player);
                }
            }, 2L);
        }

        @EventHandler
        public void onVoidWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent event) {
            pendingVoid.remove(event.getPlayer().getUniqueId());
        }

        /** Skript {@code on disconnect} — full Astra session cleanup. */
        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            pendingVoid.remove(uuid);

            Vars.deleteTemp("-AstraGlowViewerTeamSent::" + uuid);
            Vars.deleteTemp("-AstraGlowMembership::" + uuid + "::*");

            if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
                astraReturnProjectionNpc(player);
            }
            astraDestroyNpcOnQuit(uuid);
            removeFromTempList("-AstraProjectionPlayers::*", player);
            removeFromTempList("-AstraVoidPlayers::*", player);
            removeFromTempList("-AstraDriftPlayers::*", player);

            Object horseObj = Vars.getTemp("-astraHorse::" + uuid);
            if (horseObj instanceof Entity driftHorse) {
                removeDriftHorse(driftHorse);
            }
            Vars.deleteTemp("-astraHorse::" + uuid);
            Vars.deleteTemp("-AstraDriftDblClick::" + uuid);
            Vars.deleteTemp("-driftSession::" + uuid);
            Vars.setTemp("-driftActive::" + uuid, false);
            Vars.setTemp("-driftNoFall::" + uuid, false);
            Vars.deleteTemp("-jumpAmount::" + uuid);
            Vars.deleteTemp("-Jumping::" + uuid);
            Vars.deleteTemp("-driftHorseLock::" + uuid);
            Vars.deleteTemp("-AstraDriftJumpKeyDown::" + uuid);

            removeFromTempList("-AstraUnboundedPlayers::*", player);
            cleanupDaggerSession(player, true);
            removeFromTempList("-AstraDaggerPlayers::*", player);
            removeFromTempList("-AstraTagOwners::*", player);
            Vars.deleteTemp("-AstraProjectionTicks::" + uuid);
            Vars.deleteTemp("-AstraVoidTicks::" + uuid);
            Vars.deleteTemp("-AstraVoidLoc::" + uuid);
            if (Boolean.TRUE.equals(Vars.getTemp("-Unbounded::" + uuid))) {
                Vars.setTemp("-Unbounded::" + uuid, false);
            }
            Vars.deleteTemp("-UnboundVictim::" + uuid);
            Vars.deleteTemp("-UnboundEnergy::" + uuid);
            Vars.deleteTemp("-UnboundFinishing::" + uuid);
        }
    }

    // ------------------------------------------------------------------
    // Utility helpers
    // ------------------------------------------------------------------

    /**
     * Computes Skript's {@code location <up> above and <forward> infront and
     * <left> left <player>} using horizontal yaw facing.
     */
    private static Location relativeLoc(Player p, double up, double forward,
                                        double left) {
        Location base = p.getLocation().clone();
        double rad = Math.toRadians(base.getYaw());
        double fwdX = -Math.sin(rad);
        double fwdZ = Math.cos(rad);
        double leftX = Math.cos(rad);
        double leftZ = Math.sin(rad);
        base.add(fwdX * forward + leftX * left, up,
                fwdZ * forward + leftZ * left);
        return base;
    }

    private static void spawnDust(World world, Location loc, int count,
                                  double ox, double oy, double oz,
                                  Particle.DustOptions opts) {
        if (world == null || loc == null) {
            return;
        }
        world.spawnParticle(Particle.DUST, loc, count, ox, oy, oz, 0, opts, true);
    }

    private static boolean isAlive(Entity entity) {
        return entity != null && !entity.isDead() && entity.isValid();
    }

    private static void killEntity(Entity entity) {
        if (entity instanceof LivingEntity living) {
            living.setHealth(0);
        }
        if (!entity.isDead()) {
            entity.remove();
        }
    }

    private static void healPlayer(Player player, double amount) {
        AttributeInstance maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
        double max = maxAttr != null ? maxAttr.getValue() : 20.0;
        player.setHealth(Math.min(max, player.getHealth() + amount));
    }

    private void hidePlayerFromAll(Player target) {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.equals(target)) {
                viewer.hidePlayer(plugin, target);
            }
        }
    }

    private void revealPlayerToAll(Player target) {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.equals(target)) {
                viewer.showPlayer(plugin, target);
            }
        }
    }

    private static EntityType parseEntityType(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String norm = raw.trim().toUpperCase().replace(' ', '_');
        try {
            return EntityType.valueOf(norm);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static List<Object> mutableTempList(String key) {
        List<Object> list = Vars.getTempList(key);
        return list != null ? new ArrayList<>(list) : new ArrayList<>();
    }

    private static void addToTempList(String key, Object value) {
        List<Object> list = mutableTempList(key);
        list.add(value);
        Vars.setTemp(key, list);
    }

    private static void addUniqueToTempList(String key, Object value) {
        List<Object> list = mutableTempList(key);
        if (!list.contains(value)) {
            list.add(value);
            Vars.setTemp(key, list);
        }
    }

    private static void removeFromTempList(String key, Object value) {
        List<Object> list = Vars.getTempList(key);
        if (list == null || list.isEmpty()) {
            return;
        }
        List<Object> copy = new ArrayList<>(list);
        if (copy.remove(value)) {
            if (copy.isEmpty()) {
                Vars.deleteTemp(key);
            } else {
                Vars.setTemp(key, copy);
            }
        }
    }

    // ------------------------------------------------------------------
    // Reflective Citizens + SkinsRestorer bridge
    // ------------------------------------------------------------------

    private static final class CitizensSkinsBridge {

        private static boolean citizensWarned;
        private static Object cachedRegistry;

        private static Object registry() throws ReflectiveOperationException {
            if (cachedRegistry != null) {
                return cachedRegistry;
            }
            Class<?> api = Class.forName("net.citizensnpcs.api.CitizensAPI");
            Object reg = null;
            try {
                reg = api.getMethod("getNamedNPCRegistry", String.class)
                        .invoke(null, "BlissAstra");
                if (reg == null) {
                    reg = api.getMethod("createInMemoryNPCRegistry", String.class)
                            .invoke(null, "BlissAstra");
                }
            } catch (NoSuchMethodException fallback) {
                reg = api.getMethod("getNPCRegistry").invoke(null);
            }
            cachedRegistry = reg;
            return reg;
        }

        static Object getNpcById(int id) {
            try {
                Object reg = registry();
                return reg.getClass().getMethod("getById", int.class)
                        .invoke(reg, id);
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        static Object createPlayerNpc(String name) {
            try {
                Object reg = registry();
                return reg.getClass()
                        .getMethod("createNPC", EntityType.class, String.class)
                        .invoke(reg, EntityType.PLAYER, name);
            } catch (ReflectiveOperationException ex) {
                if (!citizensWarned) {
                    citizensWarned = true;
                    Bukkit.getLogger().warning("[BlissMP] Citizens not "
                            + "available; Astra projection runs without decoy "
                            + "NPCs (" + ex + ").");
                }
                return null;
            }
        }

        static Integer getNpcId(Object npc) {
            try {
                Object id = npc.getClass().getMethod("getId").invoke(npc);
                return id instanceof Number n ? n.intValue() : null;
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        static String getNpcName(Object npc) {
            try {
                Object n = npc.getClass().getMethod("getName").invoke(npc);
                return n instanceof String s ? s : null;
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        static void setNpcName(Object npc, String name) {
            try {
                npc.getClass().getMethod("setName", String.class)
                        .invoke(npc, name);
            } catch (ReflectiveOperationException ignored) {
                // ignore
            }
        }

        static boolean isNpcSpawned(Object npc) {
            try {
                Object res = npc.getClass().getMethod("isSpawned").invoke(npc);
                return Boolean.TRUE.equals(res);
            } catch (ReflectiveOperationException ignored) {
                return false;
            }
        }

        static void spawnNpc(Object npc, Location loc) {
            try {
                npc.getClass().getMethod("spawn", Location.class)
                        .invoke(npc, loc);
            } catch (ReflectiveOperationException ignored) {
                // ignore
            }
        }

        static Entity getNpcEntity(Object npc) {
            try {
                Object ent = npc.getClass().getMethod("getEntity").invoke(npc);
                return ent instanceof Entity e ? e : null;
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        static void setNpcGravity(Object npc, boolean gravity) {
            Entity ent = getNpcEntity(npc);
            if (ent != null) {
                ent.setGravity(gravity);
            }
            try {
                Object data = npc.getClass().getMethod("data").invoke(npc);
                data.getClass()
                        .getMethod("setPersistent", String.class, Object.class)
                        .invoke(data, "gravity", gravity);
            } catch (ReflectiveOperationException ignored) {
                // ignore
            }
        }

        static void despawnNpc(Object npc) {
            try {
                if (isNpcSpawned(npc)) {
                    npc.getClass().getMethod("despawn").invoke(npc);
                }
            } catch (ReflectiveOperationException ignored) {
                // ignore
            }
        }

        static void destroyNpc(Object npc) {
            try {
                npc.getClass().getMethod("destroy").invoke(npc);
            } catch (ReflectiveOperationException ignored) {
                // ignore
            }
        }

        static void resetRegistry() {
            Object reg = cachedRegistry;
            if (reg == null) {
                return;
            }
            try {
                Object it = reg.getClass().getMethod("iterator").invoke(reg);
                Method hasNext = it.getClass().getMethod("hasNext");
                Method next = it.getClass().getMethod("next");
                List<Object> all = new ArrayList<>();
                while (Boolean.TRUE.equals(hasNext.invoke(it))) {
                    all.add(next.invoke(it));
                }
                for (Object npc : all) {
                    despawnNpc(npc);
                    destroyNpc(npc);
                }
            } catch (ReflectiveOperationException ignored) {
                // ignore
            }
        }

        private static Class<?> skinTraitClass() throws ClassNotFoundException {
            try {
                return Class.forName("net.citizensnpcs.trait.SkinTrait");
            } catch (ClassNotFoundException first) {
                return Class.forName("net.citizensnpcs.npc.skin.SkinTrait");
            }
        }

        private static Object getOrAddSkinTrait(Object npc)
                throws ReflectiveOperationException {
            Class<?> traitClass = skinTraitClass();
            return npc.getClass().getMethod("getOrAddTrait", Class.class)
                    .invoke(npc, traitClass);
        }

        static void applyPlayerSkin(Object npc, Player p) {
            try {
                Object skinTrait = getOrAddSkinTrait(npc);
                if (trySkinsRestorer(skinTrait, p)) {
                    return;
                }
                invokeSetSkinName(skinTrait, p.getName(), true);
            } catch (ReflectiveOperationException ignored) {
                // Citizens SkinTrait unavailable
            }
        }

        static void setSkinName(Object npc, String name, boolean force) {
            try {
                Object skinTrait = getOrAddSkinTrait(npc);
                invokeSetSkinName(skinTrait, name, force);
            } catch (ReflectiveOperationException ignored) {
                // ignore
            }
        }

        static void applyMugmSkin(Object npc) {
            try {
                Object skinTrait = getOrAddSkinTrait(npc);
                Object tex = null;
                try {
                    tex = skinTrait.getClass().getMethod("getTexture")
                            .invoke(skinTrait);
                } catch (ReflectiveOperationException ignored) {
                    // older Citizens
                }
                Object skinName = null;
                try {
                    skinName = skinTrait.getClass().getMethod("getSkinName")
                            .invoke(skinTrait);
                } catch (ReflectiveOperationException ignored) {
                    // older Citizens
                }
                if (tex == null || !"mugm_".equals(skinName)) {
                    invokeSetSkinName(skinTrait, "mugm_", true);
                }
            } catch (ReflectiveOperationException ignored) {
                // ignore
            }
        }

        private static void invokeSetSkinName(Object skinTrait, String name,
                                              boolean force)
                throws ReflectiveOperationException {
            try {
                skinTrait.getClass()
                        .getMethod("setSkinName", String.class, boolean.class)
                        .invoke(skinTrait, name, force);
            } catch (NoSuchMethodException fallback) {
                skinTrait.getClass().getMethod("setSkinName", String.class)
                        .invoke(skinTrait, name);
            }
        }

        private static boolean trySkinsRestorer(Object skinTrait, Player p) {
            try {
                Class<?> provider = Class.forName(
                        "net.skinsrestorer.api.SkinsRestorerProvider");
                Object api = provider.getMethod("get").invoke(null);
                Object storage = api.getClass().getMethod("getPlayerStorage")
                        .invoke(api);
                Object optObj = storage.getClass()
                        .getMethod("getSkinOfPlayer", UUID.class)
                        .invoke(storage, p.getUniqueId());
                if (optObj instanceof Optional<?> opt && opt.isPresent()) {
                    Object prop = opt.get();
                    Object texture = prop.getClass().getMethod("getValue")
                            .invoke(prop);
                    Object signature = prop.getClass().getMethod("getSignature")
                            .invoke(prop);
                    if (texture instanceof String tex && !tex.isBlank()
                            && signature instanceof String sig && !sig.isBlank()) {
                        skinTrait.getClass()
                                .getMethod("setSkinPersistent",
                                        String.class, String.class, String.class)
                                .invoke(skinTrait, p.getName(), sig, tex);
                        return true;
                    }
                }
            } catch (Throwable ignored) {
                // SkinsRestorer is optional; fall back to Citizens setSkinName
            }
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Reflective Mojang-mapped NMS per-viewer purple glow packet bridge
    // ------------------------------------------------------------------

    private static final class NmsGlowBridge {

        private static boolean nmsWarned;

        private static String glowEntry(Entity target)
                throws ReflectiveOperationException {
            Object handle = target.getClass().getMethod("getHandle")
                    .invoke(target);
            Object name = handle.getClass().getMethod("getScoreboardName")
                    .invoke(handle);
            return String.valueOf(name);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static Object ensureViewerGlowTeam(Player viewer)
                throws ReflectiveOperationException {
            UUID viewerUuid = viewer.getUniqueId();
            Object existing = Vars.getTemp(
                    "-AstraGlowViewerTeam::" + viewerUuid);
            if (existing != null) {
                return existing;
            }
            Object cntObj = Vars.getTemp("-AstraGlowViewerTeamCounter");
            int cnt = (cntObj instanceof Number n ? n.intValue() : 0) + 1;
            Vars.setTemp("-AstraGlowViewerTeamCounter", cnt);
            String teamName = "AGV" + cnt;

            Class<?> scoreboardClass = Class.forName(
                    "net.minecraft.world.scores.Scoreboard");
            Object board = scoreboardClass.getDeclaredConstructor()
                    .newInstance();
            Object team = scoreboardClass
                    .getMethod("addPlayerTeam", String.class)
                    .invoke(board, teamName);

            Class<?> chatFmt = Class.forName("net.minecraft.ChatFormatting");
            Object purple = Enum.valueOf(
                    (Class<Enum>) chatFmt.asSubclass(Enum.class),
                    "DARK_PURPLE");
            team.getClass().getMethod("setColor", chatFmt).invoke(team, purple);

            Vars.setTemp("-AstraGlowViewerTeam::" + viewerUuid, team);
            Vars.deleteTemp("-AstraGlowViewerTeamSent::" + viewerUuid);
            return team;
        }

        private static void sendPacket(Player viewer, Object packet)
                throws ReflectiveOperationException {
            Object handle = viewer.getClass().getMethod("getHandle")
                    .invoke(viewer);
            Object connection = handle.getClass().getField("connection")
                    .get(handle);
            for (Method m : connection.getClass().getMethods()) {
                if (m.getName().equals("send") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0].isInstance(packet)) {
                    m.invoke(connection, packet);
                    return;
                }
            }
            throw new NoSuchMethodException("connection.send(Packet)");
        }

        static void sendViewerGlowTeam(Player viewer) {
            UUID viewerUuid = viewer.getUniqueId();
            if (Boolean.TRUE.equals(
                    Vars.getTemp("-AstraGlowViewerTeamSent::" + viewerUuid))) {
                return;
            }
            try {
                Object team = ensureViewerGlowTeam(viewer);
                if (Boolean.TRUE.equals(
                        Vars.getTemp("-AstraGlowViewerTeamSent::" + viewerUuid))) {
                    return;
                }
                Class<?> teamPacketClass = Class.forName(
                        "net.minecraft.network.protocol.game."
                                + "ClientboundSetPlayerTeamPacket");
                Class<?> playerTeamClass = Class.forName(
                        "net.minecraft.world.scores.PlayerTeam");
                Object packet = teamPacketClass
                        .getMethod("createAddOrModifyPacket",
                                playerTeamClass, boolean.class)
                        .invoke(null, team, true);
                sendPacket(viewer, packet);
                Vars.setTemp("-AstraGlowViewerTeamSent::" + viewerUuid, true);
            } catch (ReflectiveOperationException ex) {
                warnOnce(ex);
            }
        }

        private static Object buildGlowPacket(Entity target, boolean glowing)
                throws ReflectiveOperationException {
            Object handle = target.getClass().getMethod("getHandle")
                    .invoke(target);
            Object accessor = Vars.getTemp("-AstraGlowSharedFlagsAccessor");
            if (accessor == null) {
                Class<?> nmsEntity = Class.forName(
                        "net.minecraft.world.entity.Entity");
                Field flagsField = nmsEntity
                        .getDeclaredField("DATA_SHARED_FLAGS_ID");
                flagsField.setAccessible(true);
                accessor = flagsField.get(null);
                Vars.setTemp("-AstraGlowSharedFlagsAccessor", accessor);
            }
            Object entityData = handle.getClass().getMethod("getEntityData")
                    .invoke(handle);
            Object flagsObj = null;
            for (Method m : entityData.getClass().getMethods()) {
                if (m.getName().equals("get") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0].isInstance(accessor)) {
                    flagsObj = m.invoke(entityData, accessor);
                    break;
                }
            }
            int flags = flagsObj instanceof Number n ? n.intValue() : 0;
            if (flags < 0) {
                flags += 256;
            }
            int glowFlag = Math.floorMod(Math.floorDiv(flags, 64), 2);
            boolean shouldGlow = glowing || target.isGlowing();
            if (shouldGlow) {
                if (glowFlag == 0) {
                    flags += 64;
                }
            } else if (glowFlag == 1) {
                flags -= 64;
            }
            if (flags > 127) {
                flags -= 256;
            }
            Byte byteValue = (byte) flags;

            Class<?> serializers = Class.forName(
                    "net.minecraft.network.syncher.EntityDataSerializers");
            Object byteSerializer = serializers.getField("BYTE").get(null);
            Class<?> dataValueClass = Class.forName(
                    "net.minecraft.network.syncher.SynchedEntityData$DataValue");
            Object dataValue = null;
            for (Constructor<?> ctor : dataValueClass.getConstructors()) {
                if (ctor.getParameterCount() == 3) {
                    dataValue = ctor.newInstance(0, byteSerializer, byteValue);
                    break;
                }
            }
            if (dataValue == null) {
                throw new NoSuchMethodException("DataValue(int, serializer, value)");
            }
            List<Object> values = new ArrayList<>(1);
            values.add(dataValue);

            Class<?> dataPacketClass = Class.forName(
                    "net.minecraft.network.protocol.game."
                            + "ClientboundSetEntityDataPacket");
            return dataPacketClass
                    .getConstructor(int.class, List.class)
                    .newInstance(target.getEntityId(), values);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static Object buildMembershipPacket(Object team, String entry,
                                                    String actionName)
                throws ReflectiveOperationException {
            Class<?> teamPacketClass = Class.forName(
                    "net.minecraft.network.protocol.game."
                            + "ClientboundSetPlayerTeamPacket");
            Class<?> playerTeamClass = Class.forName(
                    "net.minecraft.world.scores.PlayerTeam");
            Class<?> actionClass = Class.forName(
                    "net.minecraft.network.protocol.game."
                            + "ClientboundSetPlayerTeamPacket$Action");
            Object action = Enum.valueOf(
                    (Class<Enum>) actionClass.asSubclass(Enum.class),
                    actionName);
            return teamPacketClass
                    .getMethod("createPlayerPacket",
                            playerTeamClass, String.class, actionClass)
                    .invoke(null, team, entry, action);
        }

        private static boolean hasRealScoreboardTeam(Player viewer, String entry) {
            if (entry == null || entry.isEmpty()) {
                return false;
            }
            org.bukkit.scoreboard.Scoreboard viewerBoard = viewer.getScoreboard();
            if (viewerBoard != null && viewerBoard.getEntryTeam(entry) != null) {
                return true;
            }
            org.bukkit.scoreboard.ScoreboardManager mgr = Bukkit.getScoreboardManager();
            return mgr != null && mgr.getMainScoreboard().getEntryTeam(entry) != null;
        }

        private static Object resolveRealNmsTeam(Player viewer, String entry) {
            if (entry == null || entry.isEmpty()) {
                return null;
            }
            org.bukkit.scoreboard.Scoreboard sb = viewer.getScoreboard();
            if (sb == null || sb.getEntryTeam(entry) == null) {
                org.bukkit.scoreboard.ScoreboardManager mgr = Bukkit.getScoreboardManager();
                if (mgr != null) {
                    sb = mgr.getMainScoreboard();
                }
            }
            if (sb == null || sb.getEntryTeam(entry) == null) {
                return null;
            }
            try {
                Object nmsBoard = sb.getClass().getMethod("getHandle").invoke(sb);
                return nmsBoard.getClass()
                        .getMethod("getPlayersTeam", String.class)
                        .invoke(nmsBoard, entry);
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        static void applyViewerGlow(Entity target, Player viewer) {
            String targetUuid = target.getUniqueId().toString();
            UUID viewerUuid = viewer.getUniqueId();
            try {
                String entry = glowEntry(target);
                // Never steal a player out of their real scoreboard team (e.g. a
                // clan/teams plugin team) via a raw AGV team packet: doing so
                // desyncs the client's Scoreboard from ServerScoreboard and causes
                // MC 1.21 clients to disconnect with "Player '...' is not on any
                // team. Cannot remove from team '...'" when the real team updates.
                boolean preserveRealTeam = (target instanceof Player)
                        && hasRealScoreboardTeam(viewer, entry);
                if (!preserveRealTeam) {
                    Object team = ensureViewerGlowTeam(viewer);
                    if (!Boolean.TRUE.equals(
                            Vars.getTemp("-AstraGlowViewerTeamSent::" + viewerUuid))) {
                        sendViewerGlowTeam(viewer);
                    }
                    if (Boolean.TRUE.equals(
                            Vars.getTemp("-AstraGlowViewerTeamSent::" + viewerUuid))) {
                        String memKey = "-AstraGlowMembership::" + viewerUuid
                                + "::" + targetUuid;
                        if (!Boolean.TRUE.equals(Vars.getTemp(memKey))) {
                            sendPacket(viewer, buildMembershipPacket(team, entry, "ADD"));
                            Vars.setTemp(memKey, true);
                        }
                    }
                }
                sendPacket(viewer, buildGlowPacket(target, true));
            } catch (ReflectiveOperationException ex) {
                warnOnce(ex);
                GlowingLib.setGlowing(target, viewer, NamedTextColor.DARK_PURPLE);
            }
        }

        static void removeViewerGlow(Entity target, Player viewer) {
            String targetUuid = target.getUniqueId().toString();
            UUID viewerUuid = viewer.getUniqueId();
            String memKey = "-AstraGlowMembership::" + viewerUuid
                    + "::" + targetUuid;
            try {
                Object team = Vars.getTemp("-AstraGlowViewerTeam::" + viewerUuid);
                boolean teamSent = Boolean.TRUE.equals(
                        Vars.getTemp("-AstraGlowViewerTeamSent::" + viewerUuid));
                if (team != null && teamSent
                        && Boolean.TRUE.equals(Vars.getTemp(memKey))) {
                    String entry = glowEntry(target);
                    Object realNmsTeam = resolveRealNmsTeam(viewer, entry);
                    if (realNmsTeam != null) {
                        // Restore real scoreboard team atomically via ADD (never
                        // send REMOVE from AGV if the player moved to a real team).
                        sendPacket(viewer,
                                buildMembershipPacket(realNmsTeam, entry, "ADD"));
                    } else if (!hasRealScoreboardTeam(viewer, entry)) {
                        sendPacket(viewer,
                                buildMembershipPacket(team, entry, "REMOVE"));
                    }
                }
                Vars.deleteTemp(memKey);
                sendPacket(viewer, buildGlowPacket(target, false));
            } catch (ReflectiveOperationException ex) {
                Vars.deleteTemp(memKey);
                warnOnce(ex);
                GlowingLib.unsetGlowing(target, viewer);
            }
        }

        private static void warnOnce(ReflectiveOperationException ex) {
            if (!nmsWarned) {
                nmsWarned = true;
                Bukkit.getLogger().warning("[BlissMP] NMS astral glow bridge "
                        + "unavailable (" + ex + "); falling back to "
                        + "GlowingLib.");
            }
        }
    }
}
