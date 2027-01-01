package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Bounded, nonpersistent operator preview of the source Gold sky model. */
final class GoldTestSky implements Listener {
    private static final int MAX_PREVIEWS = 8;
    private final BlissMP plugin;
    private final Map<UUID, Preview> previews = new HashMap<>();
    private static final class Preview {
        final ItemDisplay display;
        BukkitTask expiry;
        Preview(ItemDisplay display) { this.display = display; }
    }

    GoldTestSky(BlissMP plugin) { this.plugin = plugin; }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(org.bukkit.command.CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (!(sender instanceof Player player)) { Text.send(sender, "&cOnly players can preview the sky."); return true; }
                if (args.length != 0) { Text.send(sender, "&cUsage: /testsky"); return true; }
                start(player);
                return true;
            }
        }, "testsky");
    }

    static long durationTicks(Object legacySeconds, double configuredSeconds) {
        double seconds = legacySeconds instanceof Number n ? n.doubleValue() : configuredSeconds;
        if (!Double.isFinite(seconds)) seconds = 10;
        return Math.max(20, Math.min(1200, Math.round(seconds * 20)));
    }

    static boolean validPosition(double x, double y, double z, int minHeight, int maxHeight, boolean loaded) {
        return loaded && Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
                && y >= minHeight && y < maxHeight;
    }

    private void start(Player player) {
        UUID id = player.getUniqueId();
        if (previews.containsKey(id)) { Text.send(player, "&eYour sky preview is already active."); return; }
        if (previews.size() >= MAX_PREVIEWS) { Text.send(player, "&cToo many sky previews are active."); return; }
        Location at = player.getLocation().add(0, 40, 0);
        var world = at.getWorld();
        if (world == null || !validPosition(at.getX(), at.getY(), at.getZ(), world.getMinHeight(),
                world.getMaxHeight(), world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4))) {
            Text.send(player, "&cThe sky preview position is outside the world or in an unloaded chunk.");
            return;
        }
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        Bliss.setCustomModelData(meta, 570);
        item.setItemMeta(meta);
        ItemDisplay[] created = new ItemDisplay[1];
        ItemDisplay display;
        try {
            display = world.spawn(at, ItemDisplay.class, entity -> {
                created[0] = entity;
                entity.setPersistent(false);
                entity.addScoreboardTag("bliss_gold_test_sky");
                entity.setItemStack(item);
                entity.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                        new Vector3f(-600, -600, -600), new Quaternionf()));
                entity.setViewRange(10);
                entity.setBrightness(new Display.Brightness(15, 15));
            });
        } catch (RuntimeException ex) {
            if (created[0] != null) {
                try { created[0].remove(); }
                catch (RuntimeException cleanup) { plugin.getLogger().warning("Could not remove failed Gold sky display: " + cleanup); }
            }
            plugin.getLogger().warning("Gold sky display setup failed: " + ex);
            Text.send(player, "&cThe sky preview could not be started.");
            return;
        }
        if (!display.isValid() || display.isDead()) {
            display.remove();
            Text.send(player, "&cThe sky display could not be spawned; no preview was started.");
            return;
        }
        Preview preview = new Preview(display);
        previews.put(id, preview);
        try {
            long duration = durationTicks(Vars.get("bcfg::goldgem::len-testSky-1"),
                    plugin.getConfig().getDouble("gold-gem.test-sky-duration-seconds", 10));
            preview.expiry = Bukkit.getScheduler().runTaskLater(plugin, () -> stop(id), duration);
        } catch (RuntimeException ex) {
            stop(id);
            plugin.getLogger().warning("Gold sky preview expiry could not be scheduled: " + ex);
            Text.send(player, "&cThe sky preview could not be started.");
            return;
        }
        Text.send(player, "&aSky preview started and may be visible to nearby players. The resource pack must provide paper model 570.");
    }

    private void stop(UUID id) {
        Preview preview = previews.remove(id);
        if (preview == null) return;
        if (preview.expiry != null) preview.expiry.cancel();
        try { preview.display.remove(); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Could not remove Gold sky preview: " + ex); }
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) { stop(event.getPlayer().getUniqueId()); }
    @EventHandler(ignoreCancelled = true) public void onWorldUnload(WorldUnloadEvent event) {
        for (UUID id : java.util.Set.copyOf(previews.keySet())) {
            Preview preview = previews.get(id);
            if (preview != null && event.getWorld().equals(preview.display.getWorld())) stop(id);
        }
    }
    void disable() {
        HandlerList.unregisterAll(this);
        for (UUID id : java.util.Set.copyOf(previews.keySet())) stop(id);
    }
}
