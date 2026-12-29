package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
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

/** Gold creation sequence. Ingredients are revalidated and consumed only on completion. */
final class GoldRitualWheelPreview implements Listener {
    private static final int LIMIT = 8;
    private static final long DURATION = 200;
    private static final long RITUAL_DURATION = 620;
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
        ItemDisplay gold;
        final List<ItemDisplay> orbiting = new ArrayList<>();
        final List<ItemDisplay> dome = new ArrayList<>();
        int frameStage = -1;
        final GoldRitualDroppedInputs dropped;
        final Runnable release;
        Wheel(Location center, List<ItemDisplay> displays, long started, GoldRitualDroppedInputs dropped, Runnable release) {
            this.center = center; this.displays = displays; this.started = started;
            this.dropped = dropped; this.release = release;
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
                || event.getAction() == Action.RIGHT_CLICK_BLOCK && event.useInteractedBlock() == Event.Result.DENY) return;
        Player player = event.getPlayer();
        if (!GoldRitualItems.isCore(player.getInventory().getItemInMainHand())) return;
        UUID id = player.getUniqueId();
        Wheel existing = wheels.get(id);
        if (existing == null && !GoldRitualItems.hasAllFragments(Arrays.asList(player.getInventory().getContents()))) return;
        event.setCancelled(true);
        if (existing != null) {
            if (!player.getWorld().equals(existing.center.getWorld())
                    || player.getLocation().distanceSquared(existing.center) > 5.5 * 5.5) {
                Text.send(player, "&eMove closer to the wheel to lodge the core.");
                return;
            }
            if (existing.lodgeAt >= 0) return;
            GoldRitualPlan.Result plan = GoldRitualInventory.inspect(player, existing.dropped != null);
            if (existing.dropped != null && !existing.dropped.valid()) { clear(id); Text.send(player, "&cDropped fragments are no longer available."); return; }
            if (plan.plan() == null) { Text.send(player, "&c" + plan.error()); return; }
            try {
                Location hand = player.getEyeLocation().add(player.getLocation().getDirection().multiply(.4)).add(0, -.2, 0);
                existing.flying = spawn(hand, GoldRitualItems.core(), .55f);
                existing.hand = hand;
                existing.lodgeAt = tick;
                Text.send(player, existing.dropped == null
                        ? "&eGold creation started. Keep the core in your main hand and ingredients in your inventory."
                        : "&eGold creation started. Hold the core and keep the seven fragments on the ground until completion.");
            } catch (RuntimeException ex) {
                clear(id);
                plugin.getLogger().warning("Gold ritual lodging failed: " + ex.getMessage());
                Text.send(player, "&cCould not start lodging. No items were consumed.");
            }
            return;
        }
        if (wheels.size() >= LIMIT) {
            Text.send(player, "&cThe ritual is busy. No items were consumed.");
            return;
        }
        GoldRitualPlan.Result plan = GoldRitualInventory.inspect(player);
        if (plan.plan() == null) { Text.send(player, "&c" + plan.error()); return; }
        Location center = player.getLocation().getBlock().getLocation().add(.5, 1.8, .5);
        List<ItemDisplay> displays = new ArrayList<>();
        try {
            displays.add(spawn(center, GoldRitualItems.core(721), .65f));
            for (int i = 1; i <= 7; i++) displays.add(spawn(center, GoldRitualItems.fragment(i), .42f));
            wheels.put(id, new Wheel(center, displays, tick, null, null));
            Text.send(player, "&eGold ritual ready: right-click again nearby to lodge the core and begin.");
        } catch (RuntimeException ex) {
            displays.forEach(ItemDisplay::remove);
            plugin.getLogger().warning("Gold ritual wheel failed: " + ex.getMessage());
            Text.send(player, "&cCould not start the ritual. No items were consumed.");
        }
    }
    boolean beginDropped(Player player, Location center, GoldRitualDroppedInputs dropped, Runnable release) {
        if (!player.isOnline() || player.isDead() || active(player.getUniqueId()) || wheels.size() >= LIMIT
                || !player.getWorld().equals(center.getWorld()) || !dropped.valid()) return false;
        GoldRitualPlan.Result plan = GoldRitualInventory.inspect(player, true);
        if (plan.plan() == null) { Text.send(player, "&c" + plan.error()); return false; }
        List<ItemDisplay> displays = new ArrayList<>();
        try {
            Location wheelCenter = center.clone().add(0, 1.8, 0);
            displays.add(spawn(wheelCenter, GoldRitualItems.core(721), .65f));
            for (int i = 1; i <= 7; i++) displays.add(spawn(wheelCenter, GoldRitualItems.fragment(i), .42f));
            wheels.put(player.getUniqueId(), new Wheel(wheelCenter, displays, tick, dropped, release));
            Text.send(player, "&eDropped fragments assembled. Keep them on the ground and right-click the core nearby to begin.");
            return true;
        } catch (RuntimeException ex) {
            displays.forEach(ItemDisplay::remove);
            plugin.getLogger().warning("Dropped Gold ritual wheel failed: " + ex.getMessage());
            return false;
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
                    || wheel.lodgeAt < 0 && tick - wheel.started >= DURATION
                    || player.getLocation().distanceSquared(wheel.center) > 32 * 32
                    || !GoldRitualItems.isCore(player.getInventory().getItemInMainHand())
                    || (wheel.dropped == null ? !GoldRitualItems.hasAllFragments(Arrays.asList(player.getInventory().getContents()))
                            : !wheel.dropped.valid())
                    || wheel.displays.stream().anyMatch(display -> !display.isValid())
                    || wheel.gold != null && !wheel.gold.isValid()
                    || wheel.orbiting.stream().anyMatch(display -> display != null && !display.isValid())) {
                if (player != null && player.isOnline() && wheel.lodgeAt >= 0)
                    Text.send(player, "&cGold ritual interrupted. No ingredients were consumed.");
                clear(id);
                continue;
            }
            try {
                if (wheel.lodgeAt >= 0) {
                    long elapsed = tick - wheel.lodgeAt;
                    if (elapsed >= RITUAL_DURATION) {
                        GoldRitualPlan.Result result = GoldRitualInventory.complete(player, wheel.dropped != null);
                        if (result.plan() != null && wheel.dropped != null) wheel.dropped.consume();
                        clear(id);
                        if (result.plan() == null) {
                            Text.send(player, "&cRitual cancelled: " + result.error() + " No items were consumed.");
                        } else {
                            try { GoldRitualTrim.apply(player); }
                            catch (RuntimeException ex) { plugin.getLogger().warning("Gold ritual armor trim failed: " + ex.getMessage()); }
                            Text.send(player, "&6Gold creation complete! Your " + result.plan().gemType() + " gem was absorbed.");
                            player.getWorld().spawnParticle(org.bukkit.Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1, 0), 60, .4, .4, .4, .3);
                            player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1.5f, 1f);
                        }
                        continue;
                    }
                    if (elapsed >= 8 && wheel.flying != null) {
                        wheel.flying.remove();
                        wheel.flying = null;
                        wheel.displays.get(0).setItemStack(GoldRitualItems.core());
                        ritualSound(wheel.center, "crown.core.place", 1.8f, 1f);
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
                if (wheel.lodgeAt >= 0 && tick - wheel.lodgeAt >= 20) {
                    long age = tick - wheel.lodgeAt - 20;
                    if (wheel.gold == null) {
                        for (ItemDisplay display : wheel.displays) display.remove();
                        wheel.displays.clear();
                        Location sky = c.clone().add(0, 7, 0);
                        if (!sky.getWorld().isChunkLoaded(sky.getBlockX() >> 4, sky.getBlockZ() >> 4)) { clear(id); continue; }
                        wheel.gold = spawn(sky, GoldRitualItems.frame(0), 1.35f);
                        wheel.gold.setTransformation(new Transformation(new Vector3f(),
                                new Quaternionf().rotateZ((float) (Math.PI / 4)), new Vector3f(1.35f), new Quaternionf()));
                        wheel.frameStage = 0;
                        for (int i = 1; i <= 7; i++) wheel.orbiting.add(spawn(sky, GoldRitualItems.fragment(i), .42f));
                        ritualSound(sky, "ritual.air_impact", 1.8f, .9f);
                        if (plugin.getConfig().getBoolean("gold-gem.ritual.resource-pack-dome", false)) {
                            try { wheel.dome.addAll(GoldRitualDome.spawn(sky)); }
                            catch (RuntimeException ex) { plugin.getLogger().warning("Gold ritual dome unavailable: " + ex.getMessage()); }
                        }
                    }
                    Location sky = c.clone().add(0, 7 + .3 * Math.sin(age * .045), 0);
                    if (age > RITUAL_DURATION - 90) {
                        double progress = Math.min(1, (age - (RITUAL_DURATION - 90)) / 70.0);
                        sky.add(player.getLocation().add(0, 1.2, 0).toVector().subtract(sky.toVector()).multiply(progress));
                    }
                    if (!sky.getWorld().isChunkLoaded(sky.getBlockX() >> 4, sky.getBlockZ() >> 4)) { clear(id); continue; }
                    wheel.gold.teleport(sky);
                    int stage = GoldRitualSequence.stage(age);
                    GoldRitualSequence.Visual visual = GoldRitualSequence.visual(age);
                    if (visual == GoldRitualSequence.Visual.FRAME && stage != wheel.frameStage) {
                        wheel.gold.setItemStack(GoldRitualItems.frame(stage));
                        wheel.frameStage = stage;
                        ritualSound(sky, "ritual.electric_impact", 1.2f, 1f);
                    }
                    if (visual == GoldRitualSequence.Visual.RECEPTACLE && wheel.frameStage != 9) {
                        wheel.gold.setItemStack(GoldRitualItems.receptacle());
                        wheel.frameStage = 9;
                        wheel.dome.forEach(ItemDisplay::remove);
                        wheel.dome.clear();
                        ritualSound(sky, "ritual.cage.shatter", 1.8f, 1f);
                    }
                    if (visual == GoldRitualSequence.Visual.REWARD && wheel.frameStage != 8) {
                        GoldRitualPlan.Result plan = GoldRitualInventory.inspect(player, wheel.dropped != null);
                        if (plan.plan() != null) {
                            wheel.gold.setItemStack(GoldGemFeature.buildGoldGem(List.of(plan.plan().gemType()), plan.plan().gemType()));
                            wheel.frameStage = 8;
                            ritualSound(sky, "ritual.gem.gem_explosion", 1.8f, 1f);
                        }
                    }
                    for (int i = 0; i < wheel.orbiting.size(); i++) {
                        ItemDisplay fragment = wheel.orbiting.get(i);
                        if (fragment == null) continue;
                        if (age >= GoldRitualSequence.impact(i)) {
                            fragment.remove(); wheel.orbiting.set(i, null); continue;
                        }
                        var point = GoldRitualSequence.fragment(age, i);
                        Location target = sky.clone().add(point.x(), point.y(), point.z());
                        if (!target.getWorld().isChunkLoaded(target.getBlockX() >> 4, target.getBlockZ() >> 4)) {
                            clear(id); break;
                        }
                        fragment.teleport(target);
                    }
                    if (!wheels.containsKey(id)) continue;
                    if (age % 4 == 0 && age < 500) {
                        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(247, 178, 41), .9f);
                        // Bounded Fibonacci-sphere sampling rather than the source's hundreds of particles per tick.
                        for (int i = 0; i < 16; i++) {
                            int n = (int) ((age * 29 + i * 47) % 720);
                            double y = 1 - n * 2.0 / 719;
                            double radius = Math.sqrt(Math.max(0, 1 - y * y));
                            double angle = n * Math.PI * (3 - Math.sqrt(5));
                            Location point = sky.clone().add(4.5 * radius * Math.cos(angle), 4.5 * y, 4.5 * radius * Math.sin(angle));
                            c.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
                        }
                    }
                    continue;
                }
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
                plugin.getLogger().warning("Gold ritual wheel stopped: " + ex.getMessage());
            }
        }
    }
    private static void ritualSound(Location location, String key, float volume, float pitch) {
        location.getWorld().playSound(location, "froggers:" + key, volume, pitch);
        location.getWorld().playSound(location, "ritualvfx:" + key, volume, pitch);
        location.getWorld().playSound(location, key, volume, pitch);
    }
    private void clear(UUID id) {
        Wheel wheel = wheels.remove(id);
        if (wheel != null) {
            wheel.displays.forEach(ItemDisplay::remove);
            if (wheel.flying != null) wheel.flying.remove();
            if (wheel.gold != null) wheel.gold.remove();
            for (ItemDisplay display : wheel.orbiting) if (display != null) display.remove();
            wheel.dome.forEach(ItemDisplay::remove);
            if (wheel.release != null) wheel.release.run();
        }
    }
}
