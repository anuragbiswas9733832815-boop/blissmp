package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** Harvested fragment combat effects; does not implement awakened active powers. */
final class AwakenedGoldCombat implements Listener {
    private record Flow(UUID target, double stack) { }
    private final Map<UUID, Flow> flows = new HashMap<>();
    private final Map<UUID, BukkitTask> blackFlashCooldowns = new HashMap<>();
    private record Phase(Player target, Set<UUID> viewers, BukkitTask endTask) { }
    private final Map<UUID, Phase> phases = new HashMap<>();
    private final BlissMP plugin;

    AwakenedGoldCombat(BlissMP plugin) { this.plugin = plugin; }
    void enable() { plugin.getServer().getPluginManager().registerEvents(this, plugin); }
    void disable() {
        HandlerList.unregisterAll(this);
        for (UUID id : Set.copyOf(phases.keySet())) endPhase(id);
        flows.clear();
        for (BukkitTask task : blackFlashCooldowns.values()) task.cancel();
        blackFlashCooldowns.clear();
    }

    private static boolean has(Player player, String gem) { return AwakenedGoldPassive.hasFragment(player, gem); }
    private static double setting(String suffix, double fallback) {
        Object value = Vars.get("bcfg::goldgem::goldgem-" + suffix);
        return value instanceof Number n && Double.isFinite(n.doubleValue()) ? n.doubleValue() : fallback;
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
        event.setCancelled(true);
        UUID id = player.getUniqueId();
        Vars.setTemp("-phasing::" + id, true);
        Set<UUID> viewers = new HashSet<>();
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.equals(player) && viewer.canSee(player)) {
                viewer.hidePlayer(plugin, player);
                viewers.add(viewer.getUniqueId());
            }
        }
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> endPhase(id), 10L);
        phases.put(id, new Phase(player, viewers, task));
    }

    private void endPhase(UUID id) {
        Phase phase = phases.remove(id);
        if (phase == null) return;
        phase.endTask().cancel();
        for (UUID viewerId : phase.viewers()) {
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer != null) viewer.showPlayer(plugin, phase.target());
        }
        Vars.setTemp("-phasing::" + id, false);
    }

    @EventHandler(ignoreCancelled = true)
    public void melee(EntityDamageByEntityEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                || !(event.getDamager() instanceof Player attacker)
                || !(event.getEntity() instanceof LivingEntity target) || attacker.equals(target)) return;
        UUID attackerId = attacker.getUniqueId();
        if (AwakenedGoldRules.blackFlashTriggers(AwakenedGoldPassive.carries(attacker),
                blackFlashCooldowns.containsKey(attackerId), ThreadLocalRandom.current().nextInt(100))) {
            event.setDamage(event.getDamage() + 6); // Skript adds three hearts.
            BukkitTask cooldown = Bukkit.getScheduler().runTaskLater(plugin, () -> blackFlashCooldowns.remove(attackerId), 200L);
            blackFlashCooldowns.put(attackerId, cooldown);
            Text.send(attacker, "&f<##FFC23A>🔮 &0&lʙʟᴀᴄᴋ ꜰʟᴀꜱʜ");
            blackFlashEffect(target);
        }
        if (has(attacker, "fire") && ThreadLocalRandom.current().nextInt(100) < 15) target.setFireTicks(80);
        if (has(attacker, "life") && undead(target)) {
            double bonus = setting("life-undead-bonus", .5);
            event.setDamage(Math.max(0, event.getDamage() * (1 + bonus)));
        }
        if (has(attacker, "flux")) {
            Flow previous = flows.get(attacker.getUniqueId());
            double stack = AwakenedGoldRules.conduction(previous == null ? 0 : previous.stack(),
                    previous != null && previous.target().equals(target.getUniqueId()),
                    setting("flux-conduction-step", .5), setting("flux-conduction-max", 4));
            flows.put(attacker.getUniqueId(), new Flow(target.getUniqueId(), stack));
            event.setDamage(event.getDamage() + stack * 2); // Skript damage values are hearts.
        }
    }

    private static void blackFlashEffect(LivingEntity target) {
        Location center = target.getLocation().add(0, 1.1, 0);
        var world = center.getWorld();
        world.playSound(center, "entity.generic.explode", 1.3f, 1.5f);
        world.playSound(center, "entity.player.attack.crit", 1.5f, .6f);
        world.playSound(center, "block.beacon.power_select", 1.5f, 2f);
        world.playSound(center, "entity.lightning_bolt.thunder", .6f, 1.8f);
        world.spawnParticle(Particle.WAX_ON, center, 24, 1, 1, 1, 0);
        world.spawnParticle(Particle.END_ROD, center, 16, .8, 1, .8, .04);
    }

    @EventHandler(ignoreCancelled = true)
    public void arrow(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && event.getProjectile() instanceof AbstractArrow
                && has(player, "fire") && ThreadLocalRandom.current().nextInt(100) < 15) {
            event.getProjectile().setFireTicks(80);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void trample(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL && event.getClickedBlock() != null
                && event.getClickedBlock().getType() == Material.FARMLAND && has(event.getPlayer(), "puff")) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void sculk(GenericGameEvent event) {
        if (event.getEvent() == org.bukkit.GameEvent.SCULK_SENSOR_TENDRILS_CLICKING
                && event.getEntity() instanceof Player player && has(player, "puff")) event.setCancelled(true);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        flows.remove(id);
        endPhase(id);
        for (Phase phase : phases.values()) phase.viewers().remove(id);
    }
}
