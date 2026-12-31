package com.blissmp.features.mythical.auratus;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.dev.BlissDevFeature;
import com.blissmp.features.mythical.auratus.AuratusState.ChainMeta;
import com.blissmp.features.mythical.auratus.AuratusState.PlayerState;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.WindCharge;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.blissmp.features.mythical.auratus.AuratusState.*;

/**
 * Complete native Java conversion of {@code Mythical/auratus.sk} —
 * Auratus Mythical Gem (2-charge Primary &amp; Double Chain, prog4 ItemDisplay
 * &amp; prog5 {@code Particle.TRAIL} rendering, Multi-Pierce Entity Reel,
 * Block &amp; Sky Cross Self-Reel, Ground Slam + Leap + Ring/Pillar VFX,
 * Twin Shield &amp; Parry with Projectile Reflection &amp; Wind Charge Recoil,
 * Sky Cross Combo, Hang Sequence Combo, Branched Chain, Sneak Haste
 * Boost, Shield-Break Extension, Sneak Reverse-KB, and {@code /chain}).
 */
public final class AuratusFeature implements Feature, Listener {

    private BlissMP plugin;
    private AuratusState state;
    private AuratusShieldCross shieldCross;
    private AuratusChainEngine chains;
    private AuratusPassives passives;
    private AuratusLeash leash;
    private final List<BukkitTask> tasks = new ArrayList<>();
    private final Map<UUID, Long> lastLeftClick = new HashMap<>();
    private final Map<UUID, Long> lastRightOrDrop = new HashMap<>();

    @Override
    public String name() {
        return "Mythical/auratus.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        this.state = new AuratusState(plugin);
        this.shieldCross = new AuratusShieldCross(state);
        this.chains = new AuratusChainEngine(state, shieldCross);
        this.shieldCross.setChains(chains);
        this.passives = new AuratusPassives(plugin);
        this.leash = new AuratusLeash(state);
        passives.initialize();
        for (String key : List.of("en-chain", "en-double", "en-parry", "en-leash")) {
            if (!Vars.isSet("bcfg::auratus::" + key)) Vars.set("bcfg::auratus::" + key, true);
        }
        plugin.getServer().getPluginManager().registerEvents(passives, plugin);

        Vars.set("AuratusConfig::doubleChain", OPT_DOUBLE_CHAIN);
        Vars.set("AuratusConfig::crossImpactCloud", OPT_CROSS_IMPACT_CLOUD);

        // Register /blissdev chaincancel callback
        BlissDevFeature.setAuratusResetHook(this::resetPlayer);

        // Register /chain command + tab completion
        plugin.getCommands().register(new ChainCommand(), "chain");
        plugin.getCommands().register(new AuratusFixCommand(), "auratusfix");

        // Register events
        plugin.getServer().getPluginManager().registerEvents(this, plugin);

        // Initialize any currently online players
        for (Player p : Bukkit.getOnlinePlayers()) {
            initPlayerOnJoin(p);
        }

        // 1-tick scheduler: ground slam pending, charge recharge, hook watchdog, tracked players (cross)
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            leash.tick();
            chains.tickGroundSlamPending();
            chains.tickChargeRecharge();
            chains.tickHookWatch();
            chains.tickTrackedPlayers();
        }, 1L, 1L));

        // 10-tick scheduler: active chain heartbeat watchdog
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, chains::tickHeartbeatWatchdog, 10L, 10L));

        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, passives::tick, 20L, 20L));

        // 20-tick scheduler: global orphan chain sweeper
        tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            chains.sweepOrphanChains();
            state.expireChainHits();
        }, 20L, 20L));
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        if (passives != null) {
            HandlerList.unregisterAll(passives);
            passives.clear();
        }
        for (BukkitTask t : tasks) {
            t.cancel();
        }
        tasks.clear();
        if (leash != null) leash.clear();
        lastLeftClick.clear();
        lastRightOrDrop.clear();
        BlissDevFeature.setAuratusResetHook(null);

        if (state != null) {
            for (String ownerId : new ArrayList<>(state.crossHitboxBlocks.keySet())) {
                shieldCross.clearCrossHitbox(ownerId);
            }
            for (Entity e : new ArrayList<>(state.globalChains)) {
                if (alive(e)) {
                    e.remove();
                }
            }
            for (Entity e : new ArrayList<>(state.detachedDisplays)) {
                if (alive(e)) {
                    e.remove();
                }
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                state.setSneakBoost(p, false);
                shieldCross.removeShieldCarrier(p);
                state.setParryActive(p, false);
            }
            state.recentChainHits.clear();
            state.globalChains.clear();
            state.detachedDisplays.clear();
            state.ropes.clear();
            state.chainMeta.clear();
            state.hangVictims.clear();
            state.branchedChainOwner.clear();
            state.tickPlayers.clear();
            state.activeChainPlayers.clear();
            state.hookWatchPlayers.clear();
            state.groundSlamPendingPlayers.clear();
            state.chargePlayers.clear();
        }
    }

    // ==================================================================
    // /chain <prog4|prog5>
    // ==================================================================

    private static final class ChainCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!(sender instanceof Player p)) {
                Text.send(sender, "&cPlayers only.");
                return true;
            }
            String a1 = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
            if ("prog4".equals(a1)) {
                Vars.set("AuratusChainStyle::" + p.getUniqueId(), "prog4");
                Text.send(p, "&6Auratus &8» &fChain texture set to &eprog4&f (original).");
            } else if ("prog5".equals(a1)) {
                Vars.set("AuratusChainStyle::" + p.getUniqueId(), "prog5");
                Text.send(p, "&6Auratus &8» &fChain texture set to &eprog5&f (particle trail).");
            } else {
                Text.send(p, "&6Auratus &8» &fUsage: &e/chain prog4 &7or &e/chain prog5");
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (args.length == 1) {
                String p = args[0].toLowerCase(Locale.ROOT);
                List<String> out = new ArrayList<>();
                for (String opt : List.of("prog4", "prog5")) {
                    if (opt.startsWith(p)) {
                        out.add(opt);
                    }
                }
                return out;
            }
            return List.of();
        }
    }

    /** Reset transient ability state without changing charges or cooldowns. */
    private final class AuratusFixCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (args.length > 0) {
                if (!sender.isOp()) {
                    Text.send(sender, "&cOnly operators can fix other players.");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) {
                    Text.send(sender, "&cPlayer not found or offline.");
                    return true;
                }
                resetPlayer(target);
                Text.send(sender, "&6Auratus &7was reset for &f" + target.getName() + "&7.");
            } else if (sender instanceof Player player) {
                resetPlayer(player);
                Text.send(player, "&6Auratus &7has been reset.");
            } else {
                Text.send(sender, "&cUsage: /auratusfix <player>");
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (!sender.isOp() || args.length != 1) return List.of();
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) names.add(player.getName());
            return CommandManager.filter(names, args[0]);
        }
    }

    // ==================================================================
    // Wind Charge Tracking
    // ==================================================================

    @EventHandler(ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent e) {
        if (e.getEntity() instanceof WindCharge wc && wc.getShooter() instanceof Player owner) {
            UUID cid = wc.getUniqueId();
            UUID oid = owner.getUniqueId();
            state.windChargeOwner.put(cid, oid);
            state.windChargesByOwner.computeIfAbsent(oid, k -> ConcurrentHashMap.newKeySet()).add(wc);
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        if (e.getEntity() instanceof WindCharge wc) {
            UUID cid = wc.getUniqueId();
            UUID oid = state.windChargeOwner.get(cid);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (oid != null) {
                    Set<WindCharge> set = state.windChargesByOwner.get(oid);
                    if (set != null) {
                        set.removeIf(w -> w.getUniqueId().equals(cid));
                    }
                }
                state.windChargeOwner.remove(cid);
            }, 10L);
        }
    }

    // ==================================================================
    // Player Lifecycle & Sneak / Inventory Boost Events
    // ==================================================================

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        initPlayerOnJoin(e.getPlayer());
    }

    private void resetPlayer(Player player) {
        leash.cancel(player.getUniqueId());
        chains.resetState(player);
    }

    private void initPlayerOnJoin(Player p) {
        resetPlayer(p);
        String name = p.getName();
        int charges = state.getCharges(p);
        for (int slot = 1; slot <= 4; slot++) {
            if (Vars.get("Auratus.cooldown" + slot + "::" + name) == null) {
                Vars.set("Auratus.cooldown" + slot + "::" + name, false);
            }
        }
        PlayerState st = state.state(p);
        if (charges >= 2) {
            st.chargeRechargeExpiryMs = 0L;
            state.chargePlayers.remove(p.getUniqueId());
            state.setCooldown(p, 1, 0);
        } else {
            Object exp = Vars.get("AuratusExpiry1." + name);
            if (exp instanceof Number n) {
                st.chargeRechargeExpiryMs = n.longValue();
                state.chargePlayers.add(p.getUniqueId());
            } else {
                state.startChargeRecharge(p);
            }
        }
        state.setActiveChain(p, false);
        chains.cleanupChainEntities(p);
        chains.clearGroundSlamWindow(p.getUniqueId());
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (reach != null) {
            st.baseEntityReach = reach.getBaseValue();
        }
        st.reachBonusActive = false;
        state.updateTickPlayer(p);
        state.setSneakBoost(p, p.isSneaking());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID uid = p.getUniqueId();
        lastLeftClick.remove(uid);
        lastRightOrDrop.remove(uid);
        clearWindCharges(uid);
        leash.cancel(uid);
        PlayerState st = state.state(p);
        st.slamRejecting = true;
        shieldCross.clearCrossHitbox(uid.toString());
        chains.clearGroundSlamWindow(uid);
        shieldCross.removeShieldCarrier(p);
        state.setSneakBoost(p, false);
        state.setParryActive(p, false);
        state.tickPlayers.remove(uid);
        if (st.activeChain || !st.chainEntities.isEmpty()) {
            chains.cancelActiveChain(p);
        }
        chains.clearGroundSlamWindow(uid);
        st.slamRejecting = false;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        UUID uid = v.getUniqueId();
        clearWindCharges(uid);
        leash.cancel(uid);
        shieldCross.clearCrossHitbox(uid.toString());
        shieldCross.removeShieldCarrier(v);
        state.setParryActive(v, false);
        state.setSneakBoost(v, false);
        PlayerState st = state.state(v);
        st.slamPending = false;
        if (st.activeChain || !st.chainEntities.isEmpty()) {
            chains.cancelActiveChain(v);
        }
    }

    private void clearWindCharges(UUID uid) {
        Set<WindCharge> set = state.windChargesByOwner.remove(uid);
        if (set != null) {
            for (WindCharge wc : set) {
                state.windChargeOwner.remove(wc.getUniqueId());
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        leash.cancel(p.getUniqueId());
        PlayerState st = state.state(p);
        st.doubleChainRunning = false;
        st.doubleChainGeneration++;
        if (st.activeChain || !st.chainEntities.isEmpty()) {
            chains.cancelActiveChain(p);
        }
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        resetPlayer(e.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        resetPlayer(e.getPlayer());
    }

    @EventHandler
    public void onHeldItemChange(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        state.updateTickPlayer(p);
        scheduleSneakRefresh(p);
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        state.updateTickPlayer(p);
        scheduleSneakRefresh(p);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p) {
            scheduleSneakRefresh(p);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent e) {
        if (e.getWhoClicked() instanceof Player p) {
            scheduleSneakRefresh(p);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        lastRightOrDrop.put(e.getPlayer().getUniqueId(), nowMs());
        scheduleSneakRefresh(e.getPlayer());
    }

    private void scheduleSneakRefresh(Player p) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) {
                state.setSneakBoost(p, p.isSneaking());
            }
        }, 1L);
    }

    @EventHandler
    public void onSneakToggle(PlayerToggleSneakEvent e) {
        Player p = e.getPlayer();
        if (e.isSneaking()) {
            state.setSneakBoost(p, true);
            PlayerState st = state.state(p);
            if (st.groundSlamAtMs > 0L && !st.slamSneakHoldCancelled) {
                st.slamSneakArmed = true;
                st.slamSneakHoldSinceMs = nowMs();
                st.slamNotSneakingSinceMs = 0L;
            }
        } else {
            state.setSneakBoost(p, false);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onJump(PlayerJumpEvent e) {
        UUID uid = e.getPlayer().getUniqueId();
        if (state.branchedChainOwner.containsKey(uid) || state.hangVictims.contains(uid)) {
            e.setCancelled(true);
        }
    }

    // ==================================================================
    // Left-Click (Branched / Double / Primary Chain) & Right-Click (Twin Shield)
    // ==================================================================

    private static boolean abilityEnabled(String key) {
        return !Boolean.FALSE.equals(Vars.get("bcfg::auratus::" + key));
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Action action = e.getAction();
        boolean right = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        boolean left = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        if (right) lastRightOrDrop.put(p.getUniqueId(), nowMs());
        if (!AuratusPassives.isAuratusItem(p.getInventory().getItemInMainHand())) return;
        if (right && abilityEnabled("en-parry")) {
            shieldCross.castTwinShield(p);
        } else if (left) {
            e.setCancelled(true);
            lastLeftClick.put(p.getUniqueId(), nowMs());
            if (abilityEnabled("en-chain")) handleLeftClick(p);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArmSwing(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        if (!AuratusPassives.isAuratusItem(player.getInventory().getItemInMainHand())) return;
        UUID id = player.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || !abilityEnabled("en-chain")
                    || !AuratusPassives.isAuratusItem(player.getInventory().getItemInMainHand())) return;
            long now = nowMs();
            if (!AuratusInputTiming.allowSwing(now, lastLeftClick.get(id), lastRightOrDrop.get(id))) return;
            lastLeftClick.put(id, now);
            handleLeftClick(player);
        }, 1L);
    }

    private void handleLeftClick(Player p) {
        PlayerState st = state.state(p);
        if (st.parryActive && !st.sneakCrossPending && abilityEnabled("en-leash")) {
            leash.cast(p);
            return;
        }
        if (state.getCharges(p) > 0 && !st.activeChain) leash.cancel(p.getUniqueId());
        // 1. Branched Chain window (<= 90ms after right-click shield)
        if (st.branchWindowAtMs > 0L) {
            long elapsed = nowMs() - st.branchWindowAtMs;
            st.branchWindowAtMs = 0L;
            if (elapsed <= 90L) {
                if (st.sneakCrossPending || st.branchVictim != null || !st.branchLinks.isEmpty()) {
                    st.shieldBranchOrigin = null;
                    return;
                }
                int charges = state.getCharges(p);
                if (charges <= 0) {
                    st.shieldBranchOrigin = null;
                    return;
                }
                charges--;
                if (charges <= 0) {
                    charges = 0;
                    state.applyChainExhaustionCooldown(p);
                }
                state.setCharges(p, charges);
                if (charges < 2) {
                    state.startChargeRecharge(p);
                }
                Location start = st.shieldBranchOrigin != null ? st.shieldBranchOrigin.clone()
                        : (st.shieldSpawnLoc != null ? st.shieldSpawnLoc.clone()
                        : p.getLocation().clone().add(0, 1, 0));
                st.shieldBranchOrigin = null;
                shieldCross.fireBranchedChain(p, start);
                return;
            }
            st.shieldBranchOrigin = null;
        }

        // 2. Double Chain window (<= 270ms after first left-click)
        if (OPT_DOUBLE_CHAIN && abilityEnabled("en-double") && st.doubleChainFirstShotAtMs > 0L
                && (nowMs() - st.doubleChainFirstShotAtMs) <= 270L && !st.doubleChainUsed) {
            int charges = state.getCharges(p);
            if (charges > 0) {
                st.doubleChainUsed = true;
                charges--;
                state.setCharges(p, charges);
                if (charges < 2) {
                    state.startChargeRecharge(p);
                }
                if (charges <= 0) {
                    state.setCharges(p, 0);
                    state.applyChainExhaustionCooldown(p);
                }
                playSound(p.getLocation(), "block.chain.place", 0.65f, 1.25f);
                chains.fireDoubleChain(p);
                return;
            }
        }

        // 3. Primary Chain cast
        chains.castPrimaryChain(p);
    }

    // ==================================================================
    // Damage, Fall Immunity, Shield Parry, Shield-Break Extension & Sneak Pull
    // ==================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        Entity victim = e.getEntity();
        UUID vid = victim.getUniqueId();

        // Hook display invulnerability
        ChainMeta cm = state.chainMeta.get(vid);
        if (cm != null && cm.isHook) {
            e.setCancelled(true);
            return;
        }

        // Fall damage immunity
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL) {
            if (state.hangVictims.contains(vid)) {
                e.setDamage(0);
                e.setCancelled(true);
                return;
            }
            if (victim instanceof Player vp) {
                PlayerState st = state.state(vp);
                if (st.reelFallProtection || st.reeling || st.activeChain
                        || st.crossPhase != null || st.slamImmune) {
                    e.setDamage(0);
                    e.setCancelled(true);
                    return;
                }
                if (st.reelFallProtectionGraceAtMs > 0L) {
                    if ((nowMs() - st.reelFallProtectionGraceAtMs) <= 8000L) {
                        st.reelFallProtectionGraceAtMs = 0L;
                        e.setDamage(0);
                        e.setCancelled(true);
                        return;
                    }
                    st.reelFallProtectionGraceAtMs = 0L;
                }
                if (st.parryNoFallAtMs > 0) {
                    boolean protectedFall = AuratusCombatMath.withinGrace(nowMs(), st.parryNoFallAtMs, 1000);
                    st.parryNoFallAtMs = 0L;
                    if (protectedFall) {
                        e.setCancelled(true);
                        vp.setFallDistance(0);
                        return;
                    }
                }
                if (AuratusPassives.holdsAuratus(vp)) e.setDamage(e.getDamage() / 6.0);
            }
            return;
        }

        // Slam true damage bypass
        if (state.slamDamageFlag.remove(vid)) {
            return;
        }

        if (!(e instanceof EntityDamageByEntityEvent dbe)) {
            return;
        }
        Entity attacker = dbe.getDamager();
        if (victim instanceof Player hitPlayer) state.state(hitPlayer).lastDamageTick = Bukkit.getCurrentTick();

        // The updated perfect-parry grace can undo a vanilla shield cooldown.
        if (victim instanceof Player blocking && blocking.isBlocking()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!blocking.isOnline()) return;
                PlayerState st = state.state(blocking);
                if (st.perfectParry && AuratusCombatMath.withinGrace(nowMs(), st.perfectParryAtMs, 501)) {
                    blocking.setCooldown(Material.SHIELD, 0);
                    st.perfectParry = false;
                    st.perfectParryAtMs = 0L;
                }
            }, 1L);
        }

        Entity attackerSource = attacker;
        if (attacker instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
            attackerSource = shooter;
        }
        if (victim instanceof Player defender) {
            PlayerState defenderState = state.state(defender);
            double grace = Vars.getDouble("bcfg::auratus::parry-grace", 500);
            if (!defenderState.parryActive && Double.isFinite(grace)
                    && AuratusCombatMath.withinGrace(nowMs(), defenderState.parryGraceAtMs, grace)) {
                e.setCancelled(true);
                return;
            }
        }

        // Auratus Parry (Twin Shield active)
        if (victim instanceof Player vp && state.state(vp).parryActive
                && attackerSource != vp
                && (!(attackerSource instanceof Player ap) || !Bliss.isTrusted(vp, ap))) {
            state.state(vp).parryGraceAtMs = nowMs();
            state.setParryActive(vp, false);
            if (AuratusCombatMath.refundChains(attacker instanceof Projectile,
                    Vars.get("bcfg::auratus::parry-refund-chains"))) {
                state.refundChainCharges(vp);
            }
            if (attacker instanceof Projectile proj) {
                Vector inVel = proj.getVelocity();
                double inSpeed = inVel.length();
                Vector reflected = inVel.clone().multiply(-1);
                if (proj.getShooter() instanceof LivingEntity shooter && shooter != vp) {
                    Vector dir = shooter.getEyeLocation().toVector().subtract(proj.getLocation().toVector());
                    if (dir.length() > 0.001) {
                        reflected = dir.normalize().multiply(inSpeed);
                    }
                }
                proj.setVelocity(reflected);
                proj.setShooter(vp);
                playSound(vp.getLocation(), "block.chain.step", 0.67f, 0.1f);
                e.setCancelled(true);
                shieldCross.handleShieldParry(vp);
                return;
            }

            e.setCancelled(true);
            Location vloc = vp.getLocation();
            playSound(vloc, "item.shield.block", 1.5f, 1.2f);
            playSound(vloc, "entity.iron_golem.attack", 1.1f, 1.4f);
            playSound(vloc, "entity.player.attack.crit", 1.3f, 0.6f);
            playSound(vloc, "block.amethyst_block.resonate", 1.8f, 1.8f);
            playSound(vloc, "entity.zombie.attack_iron_door", 1.25f, 1.5f);

            Location eye = vp.getEyeLocation();
            whiteFlash(eye);
            vp.getWorld().spawnParticle(Particle.FIREWORK, eye, 30, 1.4, 1.1, 1.4, 0.05, null, true);
            vp.getWorld().spawnParticle(Particle.DUST, eye, 8, 1.0, 0.8, 1.0, 0,
                    new Particle.DustOptions(Color.fromRGB(255, 245, 170), 0.9f), true);
            PlayerState vst = state.state(vp);
            whiteFlash(alive(vst.shield1) ? vst.shield1.getLocation() : vp.getEyeLocation());

            if (attacker instanceof LivingEntity ale) {
                Vector kb = ale.getLocation().toVector().subtract(vloc.toVector());
                kb = kb.length() > 0.001 ? kb.normalize() : new Vector(0, 0, 1);
                ale.setVelocity(kb.multiply(1.55).setY(0.48));
                for (PotionEffect pe : ale.getActivePotionEffects()) {
                    vp.addPotionEffect(pe);
                }
            }

            vp.removePotionEffect(PotionEffectType.SPEED);
            vp.removePotionEffect(PotionEffectType.WEAVING);
            vp.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 2));
            vp.addPotionEffect(new PotionEffect(PotionEffectType.WEAVING, 100, 2));
            AttributeInstance maxHp = vp.getAttribute(Attribute.MAX_HEALTH);
            double cap = maxHp != null ? maxHp.getValue() : 20.0;
            vp.setHealth(Math.min(cap, vp.getHealth() + 6.0)); // +3 hearts = +6.0 HP

            if (attacker instanceof Player ap) {
                EntityEquipment eq = ap.getEquipment();
                eq.setHelmet(damageArmor(eq.getHelmet(), 30));
                eq.setChestplate(damageArmor(eq.getChestplate(), 30));
                eq.setLeggings(damageArmor(eq.getLeggings(), 30));
                eq.setBoots(damageArmor(eq.getBoots(), 30));
            }
            shieldCross.handleShieldParry(vp);
            return;
        }

        // Updated Hauling Strike only affects untrusted players when the
        // attacker holds an Auratus model; it does not alter unrelated PvP.
        if (attackerSource instanceof Player ap && victim instanceof Player target
                && !ap.equals(target) && AuratusPassives.holdsAuratus(ap)
                && !Bliss.isTrusted(ap, target)) {
            if (target.getInventory().getItemInMainHand().getType() == Material.SHIELD
                    || target.getInventory().getItemInOffHand().getType() == Material.SHIELD) {
                target.setCooldown(Material.SHIELD, 100);
            }
            if (attacker instanceof Player && ap.isSneaking()
                    && e.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                int cooldown = target.getCooldown(Material.SHIELD);
                int extended = AuratusCombatMath.extendShieldCooldown(cooldown);
                if (extended != cooldown) target.setCooldown(Material.SHIELD, extended);
                Vector pull = ap.getLocation().toVector().subtract(target.getLocation().toVector());
                if (pull.lengthSquared() > 0.000001) pull.normalize().multiply(1.8);
                target.setVelocity(pull.setY(0.35));
            }
        }
    }
}
