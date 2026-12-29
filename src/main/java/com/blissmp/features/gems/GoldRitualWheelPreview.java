package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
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
    private record Wheel(Location center, List<ItemDisplay> displays, long started) { }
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
    @EventHandler public void onQuit(PlayerQuitEvent event) { clear(event.getPlayer().getUniqueId()); }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        Player player = event.getPlayer();
        if (!GoldRitualItems.isCore(player.getInventory().getItemInMainHand())
                || !GoldRitualItems.hasAllFragments(Arrays.asList(player.getInventory().getContents()))) return;
        event.setCancelled(true);
        UUID id = player.getUniqueId();
        if (wheels.containsKey(id)) {
            Text.send(player, "&eThis is only a preview; the Gold creation ritual is not implemented yet. No items were consumed.");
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
            Text.send(player, "&eGold ritual wheel preview only: no items consumed and no reward yet.");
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
            if (player == null || !player.isOnline() || player.isDead() || !player.getWorld().equals(wheel.center().getWorld())
                    || tick - wheel.started() >= DURATION
                    || player.getLocation().distanceSquared(wheel.center()) > 32 * 32
                    || !GoldRitualItems.isCore(player.getInventory().getItemInMainHand())
                    || !GoldRitualItems.hasAllFragments(Arrays.asList(player.getInventory().getContents()))
                    || wheel.displays().stream().anyMatch(display -> !display.isValid())) {
                clear(id);
                continue;
            }
            try {
                Location p = player.getLocation(), c = wheel.center();
                for (int i = 0; i < 7; i++) {
                    var offset = GoldRitualWheelGeometry.point(tick - wheel.started(), i, p.getX() - c.getX(), p.getZ() - c.getZ());
                    Location destination = c.clone().add(offset.x(), offset.y(), offset.z());
                    if (!c.getWorld().isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4)) {
                        clear(id);
                        break;
                    }
                    wheel.displays().get(i + 1).teleport(destination);
                }
            } catch (RuntimeException ex) {
                clear(id);
                plugin.getLogger().warning("Gold ritual wheel preview stopped: " + ex.getMessage());
            }
        }
    }
    private void clear(UUID id) {
        Wheel wheel = wheels.remove(id);
        if (wheel != null) wheel.displays().forEach(ItemDisplay::remove);
    }
}
