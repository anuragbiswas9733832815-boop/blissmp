package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Source drop trigger with non-consuming windup and revalidated ground inputs. */
final class GoldRitualDrops implements Listener {
    private static final int MAX_WINDUPS = 8;
    private final BlissMP plugin;
    private final GoldRitualWheelPreview wheel;
    private final Map<UUID, BukkitTask> checks = new HashMap<>();
    private final Map<UUID, BukkitTask> windups = new HashMap<>();
    private final Map<UUID, GoldRitualDroppedInputs> windupInputs = new HashMap<>();
    private final Set<UUID> reserved = new HashSet<>();
    GoldRitualDrops(BlissMP plugin, GoldRitualWheelPreview wheel) { this.plugin = plugin; this.wheel = wheel; }
    void enable() { Bukkit.getPluginManager().registerEvents(this, plugin); }
    void disable() {
        HandlerList.unregisterAll(this);
        checks.values().forEach(BukkitTask::cancel);
        windups.values().forEach(BukkitTask::cancel);
        checks.clear(); windups.clear(); windupInputs.clear(); reserved.clear();
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { cancelPending(event.getPlayer().getUniqueId()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        Item dropped = event.getItemDrop();
        int fragment = GoldRitualItems.fragmentId(dropped.getItemStack());
        UUID id = player.getUniqueId();
        if (fragment < 1 || fragment > 7 || wheel.blocked(id) || wheel.active(id) || windups.containsKey(id)) return;
        ItemStack snapshot = dropped.getItemStack().clone();
        BukkitTask old = checks.remove(id);
        if (old != null) old.cancel();
        BukkitTask task = new BukkitRunnable() {
            int age;
            int ground = -1;
            @Override public void run() {
                try {
                    boolean valid = dropped.isValid() && !dropped.isDead();
                    boolean unchanged = valid && snapshot.equals(dropped.getItemStack());
                    if (!GoldRitualDropCheckRules.continueWaiting(event.isCancelled(), player.isOnline(), valid, unchanged, age++)) {
                        finish(); return;
                    }
                    if (ground < 0 && (dropped.isOnGround() || age >= 80)) ground = age;
                    if (ground >= 0 && age >= ground + 2) {
                        finish();
                        if (player.getWorld().equals(dropped.getWorld())) check(player, dropped.getLocation());
                    }
                } catch (RuntimeException ex) {
                    finish();
                    plugin.getLogger().warning("Gold fragment drop check stopped: " + ex.getMessage());
                }
            }
            private void finish() { checks.remove(id); cancel(); }
        }.runTaskTimer(plugin, 1L, 1L);
        checks.put(id, task);
    }
    boolean check(Player player, Location location) {
        UUID playerId = player.getUniqueId();
        if (wheel.blocked(playerId) || wheel.active(playerId) || windups.size() >= MAX_WINDUPS || windups.containsKey(playerId)) return false;
        java.util.Optional<Set<UUID>> protectedIds;
        try { protectedIds = wheel.claims().protectedGround(); }
        catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not inspect Gold ritual ground claims: " + ex);
            Text.send(player, "&cCould not check Gold ritual claims. Ask an administrator to inspect the log.");
            return false;
        }
        if (protectedIds.isEmpty()) {
            Text.send(player, "&cAn unresolved Gold ritual claim has unreadable ground data. Ask an administrator to review it.");
            return false;
        }
        Item[] found = new Item[7];
        for (Entity entity : location.getWorld().getNearbyEntities(location, 2.5, 2, 2.5)) {
            if (!(entity instanceof Item item) || reserved.contains(item.getUniqueId())
                    || protectedIds.get().contains(item.getUniqueId())) continue;
            int id = GoldRitualItems.fragmentId(item.getItemStack());
            if (id >= 1 && id <= 7 && found[id - 1] == null) found[id - 1] = item;
        }
        List<Item> items = new ArrayList<>();
        for (Item item : found) { if (item == null) return false; items.add(item); }
        GoldRitualDroppedInputs inputs = new GoldRitualDroppedInputs(location.getWorld(), items);
        if (!inputs.valid()) return false;
        reserved.addAll(inputs.ids());
        windupInputs.put(playerId, inputs);
        Location center = location.getBlock().getLocation().add(.5, .2, .5);
        BukkitRunnable windup = new BukkitRunnable() {
            int age;
            boolean visuals = true;
            @Override public void run() {
                try { advance(); }
                catch (RuntimeException ex) {
                    finish();
                    if (!wheel.active(playerId)) release(inputs);
                    plugin.getLogger().warning("Gold fragment assembly stopped: " + ex);
                    if (player.isOnline()) Text.send(player, "&cFragment assembly stopped; no items were consumed.");
                }
            }
            private void advance() {
                if (!player.isOnline() || player.isDead() || !player.getWorld().equals(center.getWorld())
                        || player.getLocation().distanceSquared(center) > 32 * 32 || !inputs.valid()) {
                    finish(); release(inputs);
                    if (player.isOnline()) Text.send(player, "&cDropped-fragment assembly interrupted. No items were consumed.");
                    return;
                }
                age += 2;
                if (visuals && age % 8 == 0) {
                    try {
                        double angle = age * .08;
                        for (int i = 0; i < 7; i++) {
                            double a = angle + i * Math.PI * 2 / 7;
                            Location point = center.clone().add(Math.cos(a) * 1.1, .7 + .3 * Math.sin(angle), Math.sin(a) * 1.1);
                            center.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0,
                                    new Particle.DustOptions(Color.fromRGB(246, 197, 0), 1f));
                        }
                    } catch (RuntimeException ex) {
                        visuals = false;
                        plugin.getLogger().warning("Gold fragment assembly visuals stopped: " + ex);
                    }
                }
                if (age >= 216) {
                    finish();
                    if (!wheel.beginDropped(player, center, inputs, () -> release(inputs))) {
                        release(inputs);
                        Text.send(player, "&cCould not start the dropped-fragment wheel. No items were consumed.");
                    }
                }
            }
            private void finish() { windups.remove(playerId); windupInputs.remove(playerId); cancel(); }
        };
        try { windups.put(playerId, windup.runTaskTimer(plugin, 1L, 2L)); }
        catch (RuntimeException ex) {
            windupInputs.remove(playerId);
            release(inputs);
            plugin.getLogger().warning("Gold fragment assembly could not start: " + ex);
            return false;
        }
        try { Text.send(player, "&6Seven dropped fragments detected. Leave them on the ground and hold a Fragment Core."); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Gold fragment assembly notification failed: " + ex.getMessage()); }
        return true;
    }
    boolean assembling(UUID id) { return windups.containsKey(id); }
    String state(UUID id) {
        if (windups.containsKey(id)) return "dropped-fragment assembly";
        if (checks.containsKey(id)) return "waiting for dropped fragment";
        return "none";
    }
    int stopAll() {
        Set<UUID> players = new HashSet<>(checks.keySet());
        players.addAll(windups.keySet());
        for (UUID id : players) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && player.isOnline()) Text.send(player, "&cGold fragment assembly stopped by an administrator. No items were consumed.");
            cancelPending(id);
        }
        return players.size();
    }
    private void release(GoldRitualDroppedInputs inputs) { reserved.removeAll(inputs.ids()); }
    boolean cancelPending(UUID id) {
        BukkitTask check = checks.remove(id); if (check != null) check.cancel();
        BukkitTask windup = windups.remove(id); if (windup != null) windup.cancel();
        GoldRitualDroppedInputs inputs = windupInputs.remove(id); if (inputs != null) release(inputs);
        return check != null || windup != null;
    }
}
