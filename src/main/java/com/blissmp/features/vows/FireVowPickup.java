package com.blissmp.features.vows;

import com.blissmp.BlissMP;
import com.blissmp.features.gems.FireGemFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Fire vow pickup smelting, bounded by actual net inventory gains. */
final class FireVowPickup implements Listener {
    private record Pickup(EntityPickupItemEvent event, int amount, int remaining) { }
    private static final class Batch {
        final Player player;
        final ItemStack input;
        final ItemStack result;
        final int before;
        final List<Pickup> pickups = new ArrayList<>();
        Batch(Player player, ItemStack input, ItemStack result, int before) {
            this.player = player;
            this.input = input;
            this.result = result;
            this.before = before;
        }
    }
    private final Map<UUID, Map<Material, Batch>> pending = new HashMap<>();

    private static boolean active(Player player) {
        return "fire".equalsIgnoreCase(Vars.getString("vow::of::" + player.getUniqueId(), ""))
                && !Bliss.isDisabled(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player) || !active(player)) return;
        // The existing Fire-gem pickup handler handles this case; do not convert twice.
        if (Bliss.isWieldingGemOrGold(player.getInventory().getItemInMainHand(), "fire")
                || Bliss.isWieldingGemOrGold(player.getInventory().getItemInOffHand(), "fire")) return;
        ItemStack raw = event.getItem().getItemStack();
        if (raw.getType().isAir() || raw.hasItemMeta()) return;
        ItemStack result = FireGemFeature.crispSmelt(raw);
        if (result == null || result.getType().isAir() || result.isSimilar(raw)) return;
        UUID id = player.getUniqueId();
        Map<Material, Batch> playerBatches = pending.computeIfAbsent(id, ignored -> new HashMap<>());
        Batch batch = playerBatches.get(raw.getType());
        if (batch == null) {
            ItemStack input = raw.clone();
            input.setAmount(1);
            batch = new Batch(player, input, result.clone(), count(player, input));
            playerBatches.put(raw.getType(), batch);
            Batch scheduled = batch;
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> finish(id, scheduled), 1L);
        }
        batch.pickups.add(new Pickup(event, raw.getAmount(), event.getRemaining()));
    }

    private void finish(UUID id, Batch batch) {
        Map<Material, Batch> playerBatches = pending.get(id);
        if (playerBatches == null || playerBatches.get(batch.input.getType()) != batch) return;
        playerBatches.remove(batch.input.getType());
        if (playerBatches.isEmpty()) pending.remove(id);
        Player player = batch.player;
        if (!player.isOnline() || !active(player)) return;
        long picked = 0;
        for (Pickup pickup : batch.pickups)
            picked += FireVowPickupRules.picked(pickup.amount(), pickup.remaining(), pickup.event().isCancelled());
        int amount = FireVowPickupRules.convertible(batch.before, count(player, batch.input),
                (int) Math.min(Integer.MAX_VALUE, picked));
        if (amount <= 0) return;
        ItemStack request = batch.input.clone();
        request.setAmount(amount);
        Map<Integer, ItemStack> notRemoved = player.getInventory().removeItem(request);
        for (ItemStack remaining : notRemoved.values()) amount -= remaining.getAmount();
        if (amount <= 0) return;
        int maxStack = Math.max(1, batch.result.getMaxStackSize());
        while (amount > 0) {
            ItemStack output = batch.result.clone();
            int size = Math.min(amount, maxStack);
            output.setAmount(size);
            for (ItemStack overflow : player.getInventory().addItem(output).values())
                player.getWorld().dropItemNaturally(player.getLocation(), overflow);
            amount -= size;
        }
        Location location = player.getLocation();
        location.getWorld().playSound(location, "block.fire.extinguish", 1.5f, 1.0f);
        location.add(0, 0.5, 0);
        location.getWorld().spawnParticle(Particle.FLAME, location, 5, .25, .4, .25, 0);
    }

    private static int count(Player player, ItemStack prototype) {
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents())
            if (item != null && item.isSimilar(prototype)) total += item.getAmount();
        return total;
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) { pending.remove(event.getPlayer().getUniqueId()); }
    void clear() { pending.clear(); }
}
