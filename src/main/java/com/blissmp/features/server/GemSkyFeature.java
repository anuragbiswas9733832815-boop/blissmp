package com.blissmp.features.server;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.dev.SkyFeature;
import com.blissmp.managers.Vars;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Native Paper implementation of updated/gemsky.sk. */
public final class GemSkyFeature implements Feature, Listener, CommandManager.CommandHandler {
    private static final List<String> GEMS = List.of("strength", "speed", "wealth", "astra", "flux", "life", "puff", "fire");
    private static final Set<String> GEM_SET = Set.copyOf(GEMS);
    private final Map<UUID, ItemDisplay> displays = new HashMap<>();
    private final Map<UUID, BukkitTask> joinTasks = new HashMap<>();
    private BlissMP plugin;
    private BukkitTask follower;

    @Override
    public String name() { return "gemsky.sk"; }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getCommands().register(this, "gemsky");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        follower = Bukkit.getScheduler().runTaskTimer(plugin, this::follow, 5L, 5L);
        for (Player player : Bukkit.getOnlinePlayers()) scheduleRestore(player);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        if (follower != null) follower.cancel();
        follower = null;
        for (BukkitTask task : joinTasks.values()) task.cancel();
        joinTasks.clear();
        for (ItemDisplay display : displays.values()) if (display.isValid()) display.remove();
        displays.clear();
        plugin = null;
    }

    static boolean validGem(String gem) { return gem != null && GEM_SET.contains(gem); }
    private static String tag(UUID id) { return "gem_sky_" + id; }

    /** Remove only the explicitly tagged gem sky for this player, never other entities. */
    public static void removeGemSky(UUID id) {
        String tag = tag(id);
        for (World world : Bukkit.getWorlds()) {
            for (ItemDisplay display : world.getEntitiesByClass(ItemDisplay.class)) {
                if (display.getScoreboardTags().contains(tag)) display.remove();
            }
        }
    }

    private void remove(Player player) {
        UUID id = player.getUniqueId();
        ItemDisplay old = displays.remove(id);
        if (old != null && old.isValid()) old.remove();
        removeGemSky(id);
    }

    private void spawn(Player player, String gem) {
        if (!validGem(gem)) return;
        remove(player);
        SkyFeature.removeSkyEntities(player);
        Vars.delete("skyon::" + player.getUniqueId());
        ItemStack model = new ItemStack(Material.PAPER);
        ItemMeta meta = model.getItemMeta();
        meta.setItemModel(new NamespacedKey("gemskies", gem + "_sky"));
        model.setItemMeta(meta);
        UUID id = player.getUniqueId();
        Location loc = player.getLocation().clone();
        loc.setYaw(0);
        loc.setPitch(0);
        ItemDisplay display = player.getWorld().spawn(loc, ItemDisplay.class, entity -> {
            entity.customName(Component.text(tag(id)));
            entity.addScoreboardTag("gem_sky");
            entity.addScoreboardTag(tag(id));
            entity.setItemStack(model);
            entity.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(-500f, -500f, -500f), new Quaternionf()));
            entity.setBrightness(new Display.Brightness(15, 15));
            entity.setViewRange(16f);
            entity.setDisplayWidth(0f);
            entity.setDisplayHeight(0f);
            entity.setTeleportDuration(5);
            entity.setPersistent(false);
        });
        displays.put(id, display);
        Vars.set("gemskyon::" + id, gem);
    }

    private void follow() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (!validGem(Vars.getString("gemskyon::" + id))) continue;
            ItemDisplay display = displays.get(id);
            if (display == null || !display.isValid()) continue;
            Location location = player.getLocation().clone();
            location.setYaw(0);
            location.setPitch(0);
            display.teleport(location);
        }
    }

    private void scheduleRestore(Player player) {
        UUID id = player.getUniqueId();
        BukkitTask old = joinTasks.remove(id);
        if (old != null) old.cancel();
        String gem = Vars.getString("gemskyon::" + id);
        if (!validGem(gem)) return;
        joinTasks.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
            joinTasks.remove(id);
            Player online = Bukkit.getPlayer(id);
            String current = Vars.getString("gemskyon::" + id);
            if (online != null && online.isOnline() && validGem(current)) spawn(online, current);
        }, 20L));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { scheduleRestore(event.getPlayer()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        BukkitTask task = joinTasks.remove(id);
        if (task != null) task.cancel();
        remove(event.getPlayer());
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("sky.admin")) {
            sender.sendMessage(Component.text("You do not have permission.", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0) return false;
        String gem = args[0].toLowerCase(Locale.ROOT);
        if (!gem.equals("off") && !validGem(gem)) {
            sender.sendMessage(Component.text("Unknown gem: " + gem, NamedTextColor.RED));
            return true;
        }
        List<Player> targets = new ArrayList<>();
        if (args.length > 1 && args[1].equalsIgnoreCase("all")) targets.addAll(Bukkit.getOnlinePlayers());
        else if (args.length > 1) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(Component.text("Player not found.", NamedTextColor.RED));
                return true;
            }
            targets.add(target);
        } else if (sender instanceof Player player) targets.add(player);
        else {
            sender.sendMessage(Component.text("Specify a player or all.", NamedTextColor.RED));
            return true;
        }
        for (Player target : targets) {
            BukkitTask task = joinTasks.remove(target.getUniqueId());
            if (task != null) task.cancel();
            if (gem.equals("off")) {
                remove(target);
                Vars.delete("gemskyon::" + target.getUniqueId());
            } else spawn(target, gem);
        }
        sender.sendMessage(Component.text("Gem sky " + gem + " for " + targets.size() + " player(s).", NamedTextColor.LIGHT_PURPLE));
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String label, String[] args) {
        if (args.length == 1) {
            List<String> choices = new ArrayList<>(GEMS);
            choices.add("off");
            return CommandManager.filter(choices, args[0]);
        }
        if (args.length == 2) {
            List<String> choices = new ArrayList<>();
            choices.add("all");
            for (Player player : Bukkit.getOnlinePlayers()) choices.add(player.getName());
            return CommandManager.filter(choices, args[1]);
        }
        return List.of();
    }
}
