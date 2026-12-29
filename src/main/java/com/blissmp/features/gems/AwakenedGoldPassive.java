package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import java.util.Set;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** Carry-based Awakened Gold passives. Active powers remain unimplemented. */
final class AwakenedGoldPassive implements Listener {
    private static final NamespacedKey HEARTS = new NamespacedKey("bliss", "agg_hearts");
    private final BlissMP plugin;
    private BukkitTask task;
    private BukkitTask buffTask;

    AwakenedGoldPassive(BlissMP plugin) { this.plugin = plugin; }

    void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) update(player, carries(player));
        }, 1L, 10L);
        buffTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) applyFragmentBuffs(player);
        }, 1L, 60L);
    }

    static ItemStack awakenedOf(Player player) {
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (Bliss.isAwakenedGoldGem(offhand)) return offhand;
        for (ItemStack item : player.getInventory().getContents()) {
            if (Bliss.isAwakenedGoldGem(item)) return item;
        }
        return null;
    }

    static boolean hasFragment(Player player, String gem) {
        if (Bliss.goldGemOf(player) != null) return false;
        ItemStack item = awakenedOf(player);
        return item != null && AwakenedGoldRules.harvests(Bliss.goldGemField(item, "agh")).contains(gem);
    }

    private static void applyFragmentBuffs(Player player) {
        ItemStack item = awakenedOf(player);
        if (item == null || Bliss.goldGemOf(player) != null) return;
        Set<String> gems = AwakenedGoldRules.harvests(Bliss.goldGemField(item, "agh"));
        if (gems.contains("fire")) buff(player, PotionEffectType.FIRE_RESISTANCE, 0);
        if (gems.contains("speed")) buff(player, PotionEffectType.SPEED, 0);
        if (gems.contains("strength")) buff(player, PotionEffectType.STRENGTH, 0);
        if (gems.contains("wealth")) {
            buff(player, PotionEffectType.LUCK, 0);
            buff(player, PotionEffectType.HERO_OF_THE_VILLAGE, 1);
        }
        if (gems.contains("flux")) {
            player.removePotionEffect(PotionEffectType.SLOWNESS);
            player.removePotionEffect(PotionEffectType.HUNGER);
            player.removePotionEffect(PotionEffectType.WEAKNESS);
        }
    }

    private static void buff(Player player, PotionEffectType type, int amplifier) {
        player.addPotionEffect(new PotionEffect(type, 80, amplifier, true, false, true));
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (!carries(event.getPlayer())) return;
        ItemStack item = event.getItemDrop().getItemStack();
        String replacement = AwakenedGoldRules.midas(item.getType().name(), item.hasItemMeta());
        if (replacement != null) event.getItemDrop().setItemStack(new ItemStack(Material.valueOf(replacement), item.getAmount()));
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
        if (buffTask != null) buffTask.cancel();
        HandlerList.unregisterAll(this);
        for (Player player : Bukkit.getOnlinePlayers()) update(player, false);
    }
}
