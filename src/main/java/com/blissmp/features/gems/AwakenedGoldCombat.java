package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import org.bukkit.Material;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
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

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Harvested fragment combat effects; does not implement awakened active powers. */
final class AwakenedGoldCombat implements Listener {
    private record Flow(UUID target, double stack) { }
    private final Map<UUID, Flow> flows = new HashMap<>();
    private final BlissMP plugin;

    AwakenedGoldCombat(BlissMP plugin) { this.plugin = plugin; }
    void enable() { plugin.getServer().getPluginManager().registerEvents(this, plugin); }
    void disable() { HandlerList.unregisterAll(this); flows.clear(); }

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
    public void melee(EntityDamageByEntityEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                || !(event.getDamager() instanceof Player attacker)
                || !(event.getEntity() instanceof LivingEntity target) || attacker.equals(target)) return;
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

    @EventHandler public void quit(PlayerQuitEvent event) { flows.remove(event.getPlayer().getUniqueId()); }
}
