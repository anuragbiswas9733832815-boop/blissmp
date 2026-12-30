package com.blissmp.features.server;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Ports the dragon-egg roll, carrier glow and broadcast server utilities. */
public final class ServerUtilityFeature implements Feature, Listener, CommandManager.CommandHandler {
    private BlissMP plugin;
    private final Map<UUID, BukkitTask> joinTeleports = new HashMap<>();
    private BukkitTask glowTask;
    private BukkitTask rollTask;
    private UUID winnerId;
    private List<UUID> participants = List.of();
    private int rollStep;

    @Override
    public String name() {
        return "Server Stuff/Join and broadcast";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getCommands().register(this, "eggroll", "broadcast", "discord");
        glowTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getInventory().contains(Material.DRAGON_EGG)) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 100, 0));
                }
            }
        }, 20L, 20L);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        for (BukkitTask task : joinTeleports.values()) task.cancel();
        joinTeleports.clear();
        if (glowTask != null) {
            glowTask.cancel();
            glowTask = null;
        }
        clearRoll();
        plugin = null;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!plugin.getConfig().getBoolean("server.join-teleport.enabled", false)) return;
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        cancelJoinTeleport(id);
        joinTeleports.put(id, Bukkit.getScheduler().runTaskLater(plugin, () -> {
            joinTeleports.remove(id);
            if (!player.isOnline() || player.isDead() || Bukkit.getPlayer(id) != player
                    || !plugin.getConfig().getBoolean("server.join-teleport.enabled", false)) return;
            String path = "server.join-teleport.";
            World world = Bukkit.getWorld(plugin.getConfig().getString(path + "world", "world"));
            if (world == null) {
                plugin.getLogger().warning("Join teleport skipped: configured world is not loaded.");
                return;
            }
            double x = plugin.getConfig().getDouble(path + "x", 691.5);
            double y = plugin.getConfig().getDouble(path + "y", 244.0);
            double z = plugin.getConfig().getDouble(path + "z", 298.5);
            if (!JoinTeleportRules.validCoordinates(x, y, z, world.getMinHeight(), world.getMaxHeight())) {
                plugin.getLogger().warning("Join teleport skipped: invalid coordinates or world height.");
                return;
            }
            Location destination = new Location(world, x, y, z, player.getLocation().getYaw(), player.getLocation().getPitch());
            if (!world.getWorldBorder().isInside(destination)) {
                plugin.getLogger().warning("Join teleport skipped: destination is outside the world border.");
                return;
            }
            // Respect cancellations or redirects by other teleport listeners.
            player.teleport(destination);
        }, 1L));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { cancelJoinTeleport(event.getPlayer().getUniqueId()); }

    private void cancelJoinTeleport(UUID id) {
        BukkitTask task = joinTeleports.remove(id);
        if (task != null) task.cancel();
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        String command = label.toLowerCase(java.util.Locale.ROOT);
        int colon = command.indexOf(':');
        if (colon >= 0) command = command.substring(colon + 1);
        if (command.equals("discord")) {
            sender.sendMessage(Component.empty());
            sender.sendMessage(Component.text("Discord", NamedTextColor.BLUE, TextDecoration.BOLD));
            String url = plugin.getConfig().getString("server.discord-url", "https://discord.gg");
            sender.sendMessage(Component.text("Join our Discord: ", NamedTextColor.WHITE)
                    .append(Component.text(url, NamedTextColor.AQUA, TextDecoration.UNDERLINED)));
            sender.sendMessage(Component.empty());
            if (sender instanceof Player player) {
                player.playSound(player.getLocation(), "block.note_block.pling", 1f, 1f);
            }
            return true;
        }
        if (!sender.isOp()) {
            sender.sendMessage(Component.text("You do not have permission to use this command.", NamedTextColor.RED));
            return true;
        }
        if (command.equals("broadcast")) {
            if (args.length == 0) return false;
            Bukkit.broadcast(Component.empty());
            Bukkit.broadcast(Component.text("Broadcast ", NamedTextColor.YELLOW, TextDecoration.BOLD)
                    .append(Component.text(String.join(" ", args), NamedTextColor.WHITE)));
            Bukkit.broadcast(Component.empty());
            playForAll("block.note_block.pling");
            return true;
        }
        if (!command.equals("eggroll")) return false;
        if (rollTask != null) {
            sender.sendMessage(Component.text("A dragon egg roll is already running.", NamedTextColor.RED));
            return true;
        }
        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());
        if (players.isEmpty()) {
            sender.sendMessage(Component.text("No players online.", NamedTextColor.RED));
            return true;
        }
        participants = players.stream().map(Player::getUniqueId).toList();
        winnerId = participants.get(ThreadLocalRandom.current().nextInt(participants.size()));
        rollStep = 0;
        rollTask = Bukkit.getScheduler().runTask(plugin, this::advanceRoll);
        return true;
    }

    /** The Skript waits after each of its 24 animation frames. */
    static long delayAfterFrame(int frame) {
        if (frame < 10) return 2L;
        if (frame < 16) return 3L;
        if (frame < 20) return 5L;
        return 8L;
    }

    private void advanceRoll() {
        if (rollStep < 24) {
            UUID id = participants.get(ThreadLocalRandom.current().nextInt(participants.size()));
            Player displayed = Bukkit.getPlayer(id);
            String name = displayed != null ? displayed.getName() : null;
            showTitle(name != null ? name : "...", false);
            playForAll("block.note_block.hat");
            rollStep++;
            rollTask = Bukkit.getScheduler().runTaskLater(plugin, this::advanceRoll, delayAfterFrame(rollStep));
            return;
        }
        Player winner = Bukkit.getPlayer(winnerId);
        if (winner == null || !winner.isOnline()) {
            Bukkit.broadcast(Component.text("Dragon egg roll cancelled: the selected player left.", NamedTextColor.RED));
            clearRoll();
            return;
        }
        if (!deliverEgg(winner)) {
            Bukkit.broadcast(Component.text("Dragon egg roll cancelled: the egg could not be delivered.", NamedTextColor.RED));
            clearRoll();
            return;
        }
        // The winner's eggs were already removed (or the new egg was dropped).
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player != winner) player.getInventory().remove(Material.DRAGON_EGG);
        }
        showTitle(winner.getName(), true);
        playForAll("entity.ender_dragon.growl");
        clearRoll();
    }

    /** Deliver first so cancelled world drops do not destroy the old eggs. */
    private boolean deliverEgg(Player winner) {
        PlayerInventory inventory = winner.getInventory();
        ItemStack[] storage = inventory.getStorageContents();
        if (!EggRollDeliveryRules.fitsInStorage(storage.length, slot -> {
            ItemStack item = storage[slot];
            return item == null || item.getType().isAir() || item.getType() == Material.DRAGON_EGG;
        })) {
            Item dropped;
            try {
                dropped = winner.getWorld().dropItemNaturally(winner.getLocation(), new ItemStack(Material.DRAGON_EGG));
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Dragon egg roll drop failed: " + ex.getMessage());
                return false;
            }
            if (!dropped.isValid() || dropped.isDead()) return false;
            if (!winner.isOnline()) { dropped.remove(); return false; }
            ItemStack[] original = snapshot(inventory);
            try {
                inventory.remove(Material.DRAGON_EGG);
                return true;
            } catch (RuntimeException ex) {
                dropped.remove();
                inventory.setContents(original);
                plugin.getLogger().warning("Dragon egg roll inventory cleanup failed: " + ex.getMessage());
                return false;
            }
        }

        ItemStack[] original = snapshot(inventory);
        try {
            inventory.remove(Material.DRAGON_EGG);
            if (inventory.addItem(new ItemStack(Material.DRAGON_EGG)).isEmpty()) return true;
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Dragon egg roll inventory delivery failed: " + ex.getMessage());
        }
        inventory.setContents(original);
        return false;
    }

    private static ItemStack[] snapshot(PlayerInventory inventory) {
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] != null) contents[i] = contents[i].clone();
        }
        return contents;
    }

    private static void showTitle(String name, boolean result) {
        Title.Times times = result
                ? Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(4), Duration.ofSeconds(1))
                : Title.Times.times(Duration.ZERO, Duration.ofSeconds(1), Duration.ZERO);
        Title title = Title.title(Component.text("Dragon Egg", NamedTextColor.YELLOW),
                Component.text(name, NamedTextColor.LIGHT_PURPLE), times);
        for (Player player : Bukkit.getOnlinePlayers()) player.showTitle(title);
    }

    private static void playForAll(String sound) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playSound(player.getLocation(), sound, 1f, 1f);
        }
    }

    private void clearRoll() {
        if (rollTask != null) {
            rollTask.cancel();
            rollTask = null;
        }
        participants = List.of();
        winnerId = null;
        rollStep = 0;
    }
}
