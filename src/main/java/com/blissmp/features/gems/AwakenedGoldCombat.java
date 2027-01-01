package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Harvested fragment combat effects; does not implement awakened active powers. */
final class AwakenedGoldCombat implements Listener {
    private record Flow(UUID target, double stack) { }
    private final Map<UUID, Flow> flows = new HashMap<>();
    private final Map<UUID, BukkitTask> blackFlashCooldowns = new HashMap<>();
    private final BlissMP plugin;
    private final AwakenedBlackFlash blackFlash;
    private final GoldPhase goldPhase;
    private final GoldFireArrow fireArrows = new GoldFireArrow();
    private boolean active;
    private long generation;

    AwakenedGoldCombat(BlissMP plugin, GoldPhase goldPhase) {
        this.plugin = plugin; this.goldPhase = goldPhase; this.blackFlash = new AwakenedBlackFlash(plugin);
    }
    void enable() {
        generation++;
        active = true;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        blackFlash.enable();
    }
    void disable() {
        active = false;
        generation++;
        HandlerList.unregisterAll(this);
        fireArrows.clear();
        blackFlash.disable();
        flows.clear();
        for (BukkitTask task : blackFlashCooldowns.values()) task.cancel();
        blackFlashCooldowns.clear();
    }

    private static boolean has(Player player, String gem) { return AwakenedGoldPassive.hasFragment(player, gem); }
    private static double setting(String suffix, double fallback) {
        return AwakenedGoldRules.combatSetting(Vars.get("bcfg::goldgem::goldgem-" + suffix), fallback);
    }
    private static boolean undead(Entity entity) {
        return switch (entity.getType()) {
            case WITHER_SKELETON, WITHER, ZOMBIE, STRAY, HUSK, DROWNED, PHANTOM, SKELETON,
                    ZOGLIN, ZOMBIE_VILLAGER, ZOMBIFIED_PIGLIN -> true;
            default -> false;
        };
    }

    @EventHandler(ignoreCancelled = true)
    public void defense(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && has(player, "puff")) event.setCancelled(true);
        if (event.getCause() == EntityDamageEvent.DamageCause.WITHER && has(player, "life")) event.setCancelled(true);
        if (event instanceof EntityDamageByEntityEvent byEntity && byEntity.getDamager() instanceof Creeper creeper
                && creeper.isPowered() && has(player, "flux")) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void phase(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Entity attacker = event.getDamager();
        boolean self = attacker.equals(player) || attacker instanceof Projectile projectile && player.equals(projectile.getShooter());
        boolean alreadyPhasing = Boolean.TRUE.equals(Vars.getTemp("-phasing::" + player.getUniqueId()));
        if (!AwakenedGoldRules.phaseTriggers(has(player, "astra"), alreadyPhasing, self,
                ThreadLocalRandom.current().nextInt(100))) return;
        GoldPhase.startAndCancel(() -> goldPhase.start(player), () -> event.setCancelled(true));
    }

    @EventHandler(ignoreCancelled = true)
    public void melee(EntityDamageByEntityEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                || !(event.getDamager() instanceof Player attacker)
                || attacker.equals(event.getEntity())) return;
        Entity target = event.getEntity();
        UUID attackerId = attacker.getUniqueId();
        if (target instanceof LivingEntity && AwakenedGoldRules.blackFlashTriggers(AwakenedGoldPassive.carries(attacker),
                blackFlashCooldowns.containsKey(attackerId), ThreadLocalRandom.current().nextInt(100))) {
            blackFlash(event, attacker, target);
        }
        if (has(attacker, "fire") && ThreadLocalRandom.current().nextInt(100) < 15) {
            GoldFireIgnition.schedule(plugin, () -> active, event, target);
        }
        if (has(attacker, "life") && undead(target)) {
            double bonus = setting("life-undead-bonus", .5);
            double damage = GoldFragmentCombatRules.lifeDamage(event.getDamage(), bonus);
            if (Double.isFinite(damage)) event.setDamage(damage);
        }
        if (has(attacker, "flux")) {
            Flow previous = flows.get(attacker.getUniqueId());
            double stack = AwakenedGoldRules.conduction(previous == null ? 0 : previous.stack(),
                    previous != null && previous.target().equals(target.getUniqueId()),
                    setting("flux-conduction-step", .5), setting("flux-conduction-max", 4));
            double damage = AwakenedGoldRules.conductionDamage(event.getDamage(), stack);
            if (Double.isFinite(damage)) {
                event.setDamage(damage);
                deferConduction(event, attacker, target, previous, new Flow(target.getUniqueId(), stack));
            }
        }
    }

    private void deferConduction(EntityDamageByEntityEvent event, Player attacker, Entity target,
                                 Flow previous, Flow proposed) {
        UUID id = attacker.getUniqueId();
        long expectedGeneration = generation;
        try {
            UUID world = attacker.getWorld().getUID();
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    boolean sameSession = attacker.isOnline() && !attacker.isDead() && Bukkit.getPlayer(id) == attacker;
                    boolean sameWorld = world.equals(attacker.getWorld().getUID()) && world.equals(target.getWorld().getUID());
                    if (AwakenedGoldRules.conductionCommit(active && generation == expectedGeneration,
                            event.isCancelled(), event.getFinalDamage(), sameSession, sameWorld, flows.get(id) == previous)) {
                        flows.put(id, proposed);
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Awakened Gold Flux stack commit failed: " + ex);
                }
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Awakened Gold Flux stack commit could not be scheduled: " + ex);
        }
    }

    private void blackFlash(EntityDamageByEntityEvent event, Player attacker, Entity target) {
        double damage = AwakenedGoldRules.blackFlashDamage(event.getDamage());
        if (!Double.isFinite(damage)) return;
        UUID id = attacker.getUniqueId();
        try {
            BukkitTask cooldown = Bukkit.getScheduler().runTaskLater(plugin, () -> blackFlashCooldowns.remove(id), 200L);
            blackFlashCooldowns.put(id, cooldown);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Black Flash cooldown could not start; bonus skipped: " + ex);
            return;
        }
        try { event.setDamage(damage); }
        catch (RuntimeException ex) {
            // A setter may fail after mutation; retain the cooldown conservatively.
            plugin.getLogger().warning("Black Flash damage could not be confirmed; cooldown retained: " + ex);
            return;
        }
        deferBlackFlashVisual(event, attacker, target);
    }

    private void deferBlackFlashVisual(EntityDamageByEntityEvent event, Player attacker, Entity target) {
        UUID id = attacker.getUniqueId();
        long expectedGeneration = generation;
        try {
            UUID world = attacker.getWorld().getUID();
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    boolean sameSession = attacker.isOnline() && !attacker.isDead() && Bukkit.getPlayer(id) == attacker;
                    boolean sameWorld = world.equals(attacker.getWorld().getUID()) && world.equals(target.getWorld().getUID());
                    if (!AwakenedGoldRules.blackFlashVisual(active && generation == expectedGeneration,
                            event.isCancelled(), event.getFinalDamage(), sameSession, sameWorld,
                            target.isValid() && !target.isDead())) return;
                    try { Text.send(attacker, "&f<##FFC23A>🔮 &0&lʙʟᴀᴄᴋ ꜰʟᴀꜱʜ"); }
                    catch (RuntimeException ex) { plugin.getLogger().warning("Black Flash notification failed: " + ex); }
                    try { blackFlash.play(attacker, target); }
                    catch (RuntimeException ex) { plugin.getLogger().warning("Black Flash visual failed during combat: " + ex); }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Black Flash visual check failed: " + ex);
                }
            });
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Black Flash visual could not be scheduled: " + ex);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void pendingArrowHit(ProjectileHitEvent event) {
        if (event.getEntity() instanceof AbstractArrow arrow) fireArrows.impact(arrow.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void pendingArrowDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof AbstractArrow arrow) fireArrows.impact(arrow.getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void arrow(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && event.getProjectile() instanceof AbstractArrow arrow
                && has(player, "fire") && ThreadLocalRandom.current().nextInt(100) < 15) {
            fireArrows.schedule(plugin, () -> active, event, arrow);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void trample(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL && event.getClickedBlock() != null
                && event.getClickedBlock().getType() == Material.FARMLAND && has(event.getPlayer(), "puff")) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void trampleEntity(EntityInteractEvent event) {
        if (event.getEntity() instanceof Player player && event.getBlock().getType() == Material.FARMLAND
                && has(player, "puff")) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void sculk(GenericGameEvent event) {
        if (event.getEvent() == org.bukkit.GameEvent.SCULK_SENSOR_TENDRILS_CLICKING
                && event.getEntity() instanceof Player player && has(player, "puff")) event.setCancelled(true);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        flows.remove(id);
    }
}
