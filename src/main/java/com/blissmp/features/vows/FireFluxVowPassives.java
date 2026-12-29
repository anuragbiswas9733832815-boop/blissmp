package com.blissmp.features.vows;

import com.blissmp.BlissMP;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;

import java.util.concurrent.ThreadLocalRandom;

/** Fire ignition and Flux charged-creeper immunity from the updated vow scripts. */
final class FireFluxVowPassives implements Listener {
    private static boolean hasVow(Player player, String gem) {
        return gem.equalsIgnoreCase(Vars.getString("vow::of::" + player.getUniqueId(), ""))
                && !Bliss.isDisabled(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player victim && hasVow(victim, "flux")
                && event.getDamager() instanceof Creeper creeper && creeper.isPowered()) {
            event.setCancelled(true);
            return;
        }
        if (!(event.getDamager() instanceof Player attacker) || attacker.equals(event.getEntity())
                || !hasVow(attacker, "fire") || !FireFluxVowRules.ignites(ThreadLocalRandom.current().nextInt(100))) return;
        Entity victim = event.getEntity();
        // Like the gem passive, ignite after damage; respect later cancellation too.
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            if (!event.isCancelled() && victim.isValid() && !victim.isDead())
                victim.setFireTicks(Math.max(victim.getFireTicks(), FireFluxVowRules.FIRE_TICKS));
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player shooter) || !hasVow(shooter, "fire")
                || !(event.getProjectile() instanceof Arrow arrow)
                || !FireFluxVowRules.ignites(ThreadLocalRandom.current().nextInt(100))) return;
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            if (!event.isCancelled() && arrow.isValid())
                arrow.setFireTicks(Math.max(arrow.getFireTicks(), FireFluxVowRules.FIRE_TICKS));
        }, 1L);
    }
}
