package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Converts only confirmed whole new storage slots, with no remove/add or overflow drops. */
final class FireGemPickup implements Listener {
    private record Pickup(EntityPickupItemEvent event, int amount, int remaining) { }
    private static final class Batch {
        final Player player;
        final ItemStack input, output;
        final boolean[] empty;
        final List<Pickup> pickups = new ArrayList<>();
        Batch(Player player, ItemStack input, ItemStack output, boolean[] empty) {
            this.player = player; this.input = input; this.output = output; this.empty = empty;
        }
    }
    private final BlissMP plugin;
    private final Map<UUID, Map<Material, Batch>> pending = new HashMap<>();
    FireGemPickup(BlissMP plugin) { this.plugin = plugin; }
    void enable() { Bukkit.getPluginManager().registerEvents(this, plugin); }

    static boolean plain(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || stack.hasItemMeta()) return false;
        return stack.isSimilar(new ItemStack(stack.getType()));
    }
    private static boolean hasGem(Player player) {
        return Bliss.isWieldingGemOrGold(player.getInventory().getItemInMainHand(), "fire")
                || Bliss.isWieldingGemOrGold(player.getInventory().getItemInOffHand(), "fire");
    }
    private static boolean empty(ItemStack item) { return item == null || item.getType().isAir(); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player) || !hasGem(player)) return;
        try {
            ItemStack raw = event.getItem().getItemStack();
            if (!plain(raw)) return;
            ItemStack result = FireGemFeature.crispSmelt(raw);
            if (result == null || result.getType().isAir() || result.isSimilar(raw)) return;
            UUID id = player.getUniqueId();
            Map<Material, Batch> batches = pending.computeIfAbsent(id, ignored -> new HashMap<>());
            Batch batch = batches.get(raw.getType());
            if (batch == null) {
                ItemStack[] slots = player.getInventory().getStorageContents();
                boolean[] vacant = new boolean[slots.length];
                for (int i = 0; i < slots.length; i++) vacant[i] = empty(slots[i]);
                ItemStack input = raw.clone(); input.setAmount(1);
                batch = new Batch(player, input, result.clone(), vacant);
                batches.put(raw.getType(), batch);
                Batch scheduled = batch;
                try { Bukkit.getScheduler().runTask(plugin, () -> finish(id, scheduled)); }
                catch (RuntimeException ex) {
                    batches.remove(raw.getType(), batch);
                    if (batches.isEmpty()) pending.remove(id, batches);
                    plugin.getLogger().warning("Fire pickup conversion could not be scheduled: " + ex);
                    return;
                }
            }
            batch.pickups.add(new Pickup(event, raw.getAmount(), event.getRemaining()));
        } catch (RuntimeException ex) { plugin.getLogger().warning("Fire pickup preparation failed: " + ex); }
    }

    private void finish(UUID id, Batch batch) {
        Map<Material, Batch> batches = pending.get(id);
        if (batches == null || batches.get(batch.input.getType()) != batch) return;
        batches.remove(batch.input.getType());
        if (batches.isEmpty()) pending.remove(id, batches);
        Player player = batch.player;
        try {
            if (!player.isOnline() || player.isDead() || Bukkit.getPlayer(id) != player || !hasGem(player)) return;
            long remaining = 0;
            for (Pickup pickup : batch.pickups)
                remaining += FireGemSmeltRules.picked(pickup.amount(), pickup.remaining(), pickup.event().isCancelled());
            if (remaining <= 0) return;
            ItemStack[] after = player.getInventory().getStorageContents();
            int converted = 0;
            for (int slot = 0; slot < Math.min(batch.empty.length, after.length); slot++) {
                ItemStack input = after[slot];
                boolean matches = input != null && plain(input) && input.isSimilar(batch.input);
                int amount = matches ? input.getAmount() : 0;
                if (!FireGemSmeltRules.pickupSlot(batch.empty[slot], matches, amount, remaining,
                        batch.output.getMaxStackSize())) continue;
                ItemStack output = batch.output.clone(); output.setAmount(amount);
                try {
                    player.getInventory().setItem(slot, output);
                    if (!Objects.equals(output, player.getInventory().getItem(slot)))
                        throw new IllegalStateException("slot verification did not match");
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("Fire pickup slot " + slot + " for " + id
                            + " is unconfirmed; inspect inventory before replacing items: " + ex);
                    try { player.sendMessage("Fire pickup conversion could not be confirmed. Check your inventory."); }
                    catch (RuntimeException ignored) { }
                    return;
                }
                remaining -= amount;
                converted += amount;
            }
            if (converted > 0) showEffect(player);
        } catch (RuntimeException ex) { plugin.getLogger().warning("Fire pickup conversion stopped: " + ex); }
    }

    private void showEffect(Player player) {
        try {
            Location at = player.getLocation();
            at.getWorld().playSound(at, "block.fire.extinguish", 1.5f, 1f);
        } catch (RuntimeException ex) { plugin.getLogger().warning("Fire pickup sound failed: " + ex); }
        try {
            Location at = player.getLocation().add(0, .5, 0);
            at.getWorld().spawnParticle(Particle.FLAME, at, 5, .25, .4, .25, 0, null, true);
        } catch (RuntimeException ex) { plugin.getLogger().warning("Fire pickup particles failed: " + ex); }
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { pending.remove(event.getPlayer().getUniqueId()); }
    void disable() { HandlerList.unregisterAll(this); pending.clear(); }
}
