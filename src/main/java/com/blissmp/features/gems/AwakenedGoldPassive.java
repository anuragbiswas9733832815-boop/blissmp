package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** Carry-based Awakened Gold passives; active abilities are handled separately. */
final class AwakenedGoldPassive implements Listener {
    private static final NamespacedKey HEARTS = new NamespacedKey("bliss", "agg_hearts");
    private final BlissMP plugin;
    private BukkitTask task;
    private BukkitTask buffTask;
    private long generation;
    private final GoldMidasPending pendingMidas = new GoldMidasPending();

    AwakenedGoldPassive(BlissMP plugin) { this.plugin = plugin; }

    void enable() {
        generation++;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            AwakenedSnapBatch.each(Bukkit.getOnlinePlayers(), player -> update(player, carries(player)),
                    ex -> plugin.getLogger().warning("Awakened Gold health refresh failed: " + ex.getMessage()));
        }, 1L, 10L);
        buffTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            AwakenedSnapBatch.each(Bukkit.getOnlinePlayers(), this::applyFragmentBuffs,
                    ex -> plugin.getLogger().warning("Awakened Gold fragment refresh failed: " + ex.getMessage()));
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
        return item != null && AwakenedGoldRules.harvests(Bliss.awakenedGoldHarvests(item)).contains(gem);
    }

    private void applyFragmentBuffs(Player player) {
        ItemStack item = awakenedOf(player);
        if (item == null || Bliss.goldGemOf(player) != null) return;
        Set<String> gems = AwakenedGoldRules.harvests(Bliss.awakenedGoldHarvests(item));
        List<Runnable> steps = new ArrayList<>();
        if (gems.contains("fire")) steps.add(() -> buff(player, PotionEffectType.FIRE_RESISTANCE, 0));
        if (gems.contains("speed")) steps.add(() -> buff(player, PotionEffectType.SPEED, 0));
        if (gems.contains("strength")) steps.add(() -> buff(player, PotionEffectType.STRENGTH, 0));
        if (gems.contains("wealth")) {
            steps.add(() -> buff(player, PotionEffectType.LUCK, 0));
            steps.add(() -> buff(player, PotionEffectType.HERO_OF_THE_VILLAGE, 1));
        }
        if (gems.contains("flux")) {
            steps.add(() -> player.removePotionEffect(PotionEffectType.SLOWNESS));
            steps.add(() -> player.removePotionEffect(PotionEffectType.HUNGER));
            steps.add(() -> player.removePotionEffect(PotionEffectType.WEAKNESS));
        }
        AwakenedSnapBatch.each(steps, Runnable::run, ex -> plugin.getLogger().warning(
                "Awakened Gold fragment effect failed for " + player.getUniqueId() + ": " + ex.getMessage()));
    }

    private static void buff(Player player, PotionEffectType type, int amplifier) {
        player.addPotionEffect(new PotionEffect(type, 80, amplifier, true, false, true));
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack item = event.getItemDrop().getItemStack();
        if (Bliss.isAwakenedGoldGem(item)) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(Text.mm("<##F6A849>You can't drop your gem."));
            return;
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onMidasDrop(PlayerDropItemEvent event) {
        try {
            Player player = event.getPlayer();
            if (!carries(player)) return;
            var drop = event.getItemDrop();
            ItemStack snapshot = drop.getItemStack().clone();
            String replacement = AwakenedGoldRules.midas(snapshot.getType().name(), snapshot.hasItemMeta());
            if (replacement == null) return;
            var ownerId = player.getUniqueId();
            var dropId = drop.getUniqueId();
            var worldId = player.getWorld().getUID();
            long expectedGeneration = generation;
            Object claim = pendingMidas.begin(dropId);
            if (claim == null) return;
            try {
                // Do not alter the drop while later listeners may still cancel or modify it.
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!pendingMidas.finish(dropId, claim)) return;
                    try {
                        boolean valid = drop.isValid() && !drop.isDead();
                        boolean exact = valid && snapshot.equals(drop.getItemStack());
                        boolean sameWorld = worldId.equals(player.getWorld().getUID())
                                && worldId.equals(drop.getWorld().getUID());
                        if (!AwakenedGoldRules.midasCommit(expectedGeneration == generation, event.isCancelled(),
                                player.isOnline() && !player.isDead() && carries(player),
                                Bukkit.getPlayer(ownerId) == player, sameWorld, valid, exact)) return;
                        drop.setItemStack(new ItemStack(Material.valueOf(replacement), snapshot.getAmount()));
                    } catch (RuntimeException ex) {
                        plugin.getLogger().warning("Awakened Gold Midas conversion failed or was uncertain; inspect the drop before retrying: " + ex);
                    }
                });
            } catch (RuntimeException ex) {
                pendingMidas.finish(dropId, claim);
                plugin.getLogger().warning("Awakened Gold Midas conversion could not be scheduled: " + ex);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Awakened Gold Midas drop check failed: " + ex);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        boolean personal = event.getView().getTopInventory().getType() == InventoryType.CRAFTING;
        boolean swapped = false;
        if (event.getHotbarButton() >= 0) {
            swapped = Bliss.isAwakenedGoldGem(player.getInventory().getItem(event.getHotbarButton()));
        } else if (event.getClick() == ClickType.SWAP_OFFHAND) {
            swapped = Bliss.isAwakenedGoldGem(player.getInventory().getItemInOffHand());
        }
        if (AwakenedGoldRules.protectInventoryMove(personal, Bliss.isAwakenedGoldGem(event.getCurrentItem()),
                Bliss.isAwakenedGoldGem(event.getCursor()), swapped)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        boolean personal = event.getView().getTopInventory().getType() == InventoryType.CRAFTING;
        if (AwakenedGoldRules.protectInventoryMove(personal, false,
                Bliss.isAwakenedGoldGem(event.getOldCursor()), false)) event.setCancelled(true);
    }

    static boolean carries(Player player) {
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
        generation++;
        pendingMidas.clear();
        if (task != null) task.cancel();
        if (buffTask != null) buffTask.cancel();
        HandlerList.unregisterAll(this);
        AwakenedSnapBatch.each(Bukkit.getOnlinePlayers(), player -> update(player, false),
                ex -> plugin.getLogger().warning("Awakened Gold health cleanup failed: " + ex.getMessage()));
    }
}
