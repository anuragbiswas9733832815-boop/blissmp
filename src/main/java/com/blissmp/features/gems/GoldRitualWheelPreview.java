package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A non-consuming preview only; the creation ritual and reward are not yet available. */
final class GoldRitualWheelPreview implements Listener {
    private static final int LIMIT = 8;
    private static final long DURATION = 200;
    private final BlissMP plugin;
    private final Map<UUID, Wheel> wheels = new HashMap<>();
    private BukkitTask task;
    private static final class Wheel {
        final Location center;
        final List<ItemDisplay> displays;
        final long started;
        long lodgeAt = -1;
        Location hand;
        ItemDisplay flying;
        Wheel(Location center, List<ItemDisplay> displays, long started) {
            this.center = center; this.displays = displays; this.started = started;
        }
    }
    private long tick;
    GoldRitualWheelPreview(BlissMP plugin) { this.plugin = plugin; }
    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::update, 1L, 2L);
    }
    void disable() {
        if (task != null) task.cancel();
        HandlerList.unregisterAll(this);
        for (UUID id : List.copyOf(wheels.keySet())) clear(id);
    }
    boolean active(UUID id) { return wheels.containsKey(id); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { clear(event.getPlayer().getUniqueId()); }
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        // Bukkit may pre-cancel air interactions when no vanilla action is predicted.
        // Respect cancellations on blocks, where other plugins may protect interaction.
        if (event.useItemInHand() == Event.Result.DENY
                || event.getAction() == Action.RIGHT_CLICK_BLOCK && event.isCancelled()) return;
        Player player = event.getPlayer();
        if (!GoldRitualItems.isCore(player.getInventory().getItemInMainHand())
                || !GoldRitualItems.hasAllFragments(Arrays.asList(player.getInventory().getContents()))) return;
        event.setCancelled(true);
        UUID id = player.getUniqueId();
        Wheel existing = wheels.get(id);
        if (existing != null) {
            if (!player.getWorld().equals(existing.center.getWorld())
                    || player.getLocation().distanceSquared(existing.center) > 5.5 * 5.5) {
                Text.send(player, "&eMove closer to the wheel to preview lodging the core.");
                return;
            }
            if (existing.lodgeAt >= 0) return;
            try {
                Location hand = player.getEyeLocation().add(player.getLocation().getDirection().multiply(.4)).add(0, -.2, 0);
                existing.flying = spawn(hand, GoldRitualItems.core(), .55f);
                existing.hand = hand;
                existing.lodgeAt = tick;
                Text.send(player, "&eCore lodging preview only. No items were consumed and no reward will be given.");
            } catch (RuntimeException ex) {
                clear(id);
                plugin.getLogger().warning("Gold ritual lodging preview failed: " + ex.getMessage());
                Text.send(player, "&cCould not start lodging preview. No items were consumed.");
            }
            return;
        }
        if (wheels.size() >= LIMIT) {
            Text.send(player, "&cThe ritual preview is busy. No items were consumed.");
            return;
        }
        Location center = player.getLocation().getBlock().getLocation().add(.5, 1.8, .5);
        List<ItemDisplay> displays = new ArrayList<>();
        try {
            displays.add(spawn(center, GoldRitualItems.core(721), .65f));
            for (int i = 1; i <= 7; i++) displays.add(spawn(center, GoldRitualItems.fragment(i), .42f));
            wheels.put(id, new Wheel(center, displays, tick));
            Text.send(player, "&eGold ritual wheel preview only: right-click again nearby to preview lodging. No items consumed or reward given.");
        } catch (RuntimeException ex) {
            displays.forEach(ItemDisplay::remove);
            plugin.getLogger().warning("Gold ritual wheel preview failed: " + ex.getMessage());
            Text.send(player, "&cCould not start the preview. No items were consumed.");
        }
    }
    private ItemDisplay spawn(Location location, ItemStack item, float scale) {
        return location.getWorld().spawn(location, ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.addScoreboardTag("bliss_gold_ritual_wheel_preview");
            display.setItemStack(item);
            display.setBillboard(Display.Billboard.VERTICAL);
            display.setInvulnerable(true);
            display.setGlowing(true);
            display.setGlowColorOverride(Color.fromRGB(246, 197, 0));
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
        });
    }
    private void update() {
        tick += 2;
        for (UUID id : List.copyOf(wheels.keySet())) {
            Wheel wheel = wheels.get(id);
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isOnline() || player.isDead() || !player.getWorld().equals(wheel.center.getWorld())
                    || tick - wheel.started >= DURATION
                    || player.getLocation().distanceSquared(wheel.center) > 32 * 32
                    || !GoldRitualItems.isCore(player.getInventory().getItemInMainHand())
                    || !GoldRitualItems.hasAllFragments(Arrays.asList(player.getInventory().getContents()))
                    || wheel.displays.stream().anyMatch(display -> !display.isValid())) {
                clear(id);
                continue;
            }
            try {
                if (wheel.lodgeAt >= 0) {
                    long elapsed = tick - wheel.lodgeAt;
                    if (elapsed >= 20) { clear(id); continue; }
                    if (elapsed >= 8 && wheel.flying != null) {
                        wheel.flying.remove();
                        wheel.flying = null;
                        wheel.displays.get(0).setItemStack(GoldRitualItems.core());
                        player.getWorld().playSound(wheel.center, "crown.core.place", 1.8f, 1f);
                    } else if (wheel.flying != null) {
                        double progress = GoldRitualWheelGeometry.lodgeProgress(elapsed);
                        Location target = wheel.hand.clone().add(wheel.center.toVector().subtract(wheel.hand.toVector()).multiply(progress));
                        if (!target.getWorld().isChunkLoaded(target.getBlockX() >> 4, target.getBlockZ() >> 4)) {
                            clear(id); continue;
                        }
                        wheel.flying.teleport(target);
                    }
                }
                Location p = player.getLocation(), c = wheel.center;
                for (int i = 0; i < 7; i++) {
                    var offset = GoldRitualWheelGeometry.point(tick - wheel.started, i, p.getX() - c.getX(), p.getZ() - c.getZ());
                    Location destination = c.clone().add(offset.x(), offset.y(), offset.z());
                    if (!c.getWorld().isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4)) {
                        clear(id);
                        break;
                    }
                    wheel.displays.get(i + 1).teleport(destination);
                }
            } catch (RuntimeException ex) {
                clear(id);
                plugin.getLogger().warning("Gold ritual wheel preview stopped: " + ex.getMessage());
            }
        }
    }
    private void clear(UUID id) {
        Wheel wheel = wheels.remove(id);
        if (wheel != null) {
            wheel.displays.forEach(ItemDisplay::remove);
            if (wheel.flying != null) wheel.flying.remove();
        }
    }
}
