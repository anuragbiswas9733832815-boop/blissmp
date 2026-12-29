package com.blissmp.features.vows;

import com.blissmp.features.gems.WealthGemFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.IdentityHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** Passive effects from updated Binding Vows/-VowWealth.sk. */
final class WealthVowPassives implements Listener {
    private final Map<BlockDropItemEvent, Location> pendingDebris = new IdentityHashMap<>();

    void clear() { pendingDebris.clear(); }
    private static boolean hasVow(Player player) {
        return "wealth".equalsIgnoreCase(Vars.getString("vow::of::" + player.getUniqueId(), ""))
                && !Bliss.isDisabled(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExperience(PlayerExpChangeEvent event) {
        if (hasVow(event.getPlayer()))
            event.setAmount(WealthVowPassiveRules.doubledExperience(event.getAmount()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArmorHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker) || !hasVow(attacker)) return;
        if (!event.isCritical() && !attacker.isSprinting()) return;
        Entity victim = event.getEntity();
        if (!(victim instanceof LivingEntity living) || living.equals(attacker)) return;
        WealthGemFeature.applyVowArmorWear(living);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void prepareDebris(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        if (!hasVow(player) || player.getGameMode() == GameMode.CREATIVE
                || event.getBlockState().getType() != Material.ANCIENT_DEBRIS
                || event.getItems().isEmpty()) return;
        // Remove only the drops, never the block itself; another plugin can still cancel.
        event.getItems().clear();
        pendingDebris.put(event, event.getBlockState().getLocation().add(0.5, 0.5, 0.5));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockDrops(BlockDropItemEvent event) {
        Location debrisLocation = pendingDebris.remove(event);
        if (event.isCancelled()) return;
        if (debrisLocation != null) {
            debrisLocation.getWorld().dropItemNaturally(debrisLocation, new ItemStack(Material.NETHERITE_SCRAP, 2));
            return;
        }
        Player player = event.getPlayer();
        if (!hasVow(player) || player.getGameMode() == GameMode.CREATIVE) return;
        BlockState block = event.getBlockState();
        Material material = block.getType();
        Location location = block.getLocation().add(0.5, 0.5, 0.5);
        if (!WealthVowPassiveRules.bonusOre(material) || ThreadLocalRandom.current().nextInt(100) >= 25) return;
        List<ItemStack> copies = new ArrayList<>();
        for (Item item : event.getItems()) {
            ItemStack stack = item.getItemStack();
            if (!stack.getType().isAir()) copies.add(stack.clone());
        }
        for (ItemStack stack : copies) block.getWorld().dropItemNaturally(location, stack);
    }
}
