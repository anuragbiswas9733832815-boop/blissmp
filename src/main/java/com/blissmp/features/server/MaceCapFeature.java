package com.blissmp.features.server;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;

/** Port of updated/Server Stuff/Macecap.sk. Bukkit health is measured in half-hearts. */
public final class MaceCapFeature implements Feature, Listener {
    private static final double MAX_MACE_DAMAGE = 3.5;
    private static final double MINIMUM_REMAINING_HEALTH = 1.0;

    @Override
    public String name() {
        return "Macecap.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
    }

    /** Compute the script's capped base damage in Bukkit health points. */
    static double cappedDamage(double damage, double health) {
        double capped = Math.min(damage, MAX_MACE_DAMAGE);
        if (capped >= health) {
            return health <= MINIMUM_REMAINING_HEALTH ? 0.0 : health - MINIMUM_REMAINING_HEALTH;
        }
        return capped;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onMaceDamage(EntityDamageByEntityEvent event) {
        if (event.getCause() != DamageCause.ENTITY_ATTACK
                || !(event.getDamager() instanceof Player attacker)
                || !(event.getEntity() instanceof LivingEntity victim)
                || attacker.getInventory().getItemInMainHand().getType() != Material.MACE) {
            return;
        }

        double damage = event.getDamage();
        double health = victim.getHealth();
        boolean wouldFinish = Math.min(damage, MAX_MACE_DAMAGE) >= health;
        double capped = cappedDamage(damage, health);
        if (wouldFinish && health <= MINIMUM_REMAINING_HEALTH) {
            event.setCancelled(true);
        } else if (Double.compare(capped, damage) != 0) {
            event.setDamage(capped);
            // Skript's HealthUtils also updates last damage when changing damage.
            victim.setLastDamage(capped);
        }
        if (wouldFinish && victim instanceof Player player) {
            player.sendMessage(Component.text("The mace did not finish you...", NamedTextColor.RED));
        }
    }
}
