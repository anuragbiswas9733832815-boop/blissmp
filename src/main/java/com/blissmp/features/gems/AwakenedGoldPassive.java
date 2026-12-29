package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** Awakened Gold's carry-based ten-heart bonus. Other awakened abilities are not yet ported. */
final class AwakenedGoldPassive {
    private static final NamespacedKey HEARTS = new NamespacedKey("bliss", "agg_hearts");
    private final BlissMP plugin;
    private BukkitTask task;

    AwakenedGoldPassive(BlissMP plugin) { this.plugin = plugin; }

    void enable() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) update(player, carries(player));
        }, 1L, 10L);
    }

    private static boolean carries(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (Bliss.isAwakenedGoldGem(item)) return true;
        }
        return false;
    }

    private static void update(Player player, boolean hasGem) {
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health == null) return;
        AttributeModifier existing = health.getModifier(HEARTS);
        if (hasGem && existing == null) {
            health.addTransientModifier(new AttributeModifier(HEARTS, 20, AttributeModifier.Operation.ADD_NUMBER));
        } else if (!hasGem && existing != null) {
            health.removeModifier(existing);
            if (player.getHealth() > health.getValue()) player.setHealth(health.getValue());
        }
    }

    void disable() {
        if (task != null) task.cancel();
        for (Player player : Bukkit.getOnlinePlayers()) update(player, false);
    }
}
