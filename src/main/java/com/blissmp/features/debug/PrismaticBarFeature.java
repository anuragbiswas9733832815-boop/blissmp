package com.blissmp.features.debug;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Locale;

/** Port of updated/Debug/prismaticbar.sk, using Adventure instead of console commands. */
public final class PrismaticBarFeature implements Feature, Listener, CommandManager.CommandHandler {
    private static final Key TEXTURE_FONT = Key.key("mythichud", "layout/prismatic-layout/textures");
    private static final Key SPACE_FONT = Key.key("mythichud", "spaces");
    private BukkitTask task;

    @Override
    public String name() {
        return "Debug/prismaticbar.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        plugin.getCommands().register(this, "prismaticbar");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                String id = player.getUniqueId().toString();
                if (Vars.getBool("prismatic::on::" + id, false)) {
                    player.sendActionBar(bar(Vars.getInt("prismatic::pct::" + id, 100)));
                }
            }
        }, 5L, 5L);
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        HandlerList.unregisterAll(this);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Vars.delete("prismatic::on::" + event.getPlayer().getUniqueId());
    }

    static int barStep(int percent) {
        return (int) Math.round(Math.max(0, Math.min(100, percent)) / 5.0);
    }

    static Component bar(int percent) {
        int step = barStep(percent);
        Component result = Component.text("\uE00C").font(TEXTURE_FONT)
                .append(Component.text("\uF070").font(SPACE_FONT));
        if (step > 0) {
            result = result.append(Component.text(String.valueOf((char) (0xE00C + step))).font(TEXTURE_FONT))
                    .append(Component.text(String.valueOf((char) (0xF005 + 5 * step))).font(SPACE_FONT));
        }
        return result;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use this command.", NamedTextColor.RED));
            return true;
        }
        String id = player.getUniqueId().toString();
        String onKey = "prismatic::on::" + id;
        String percentKey = "prismatic::pct::" + id;
        String mode = args.length == 0 ? (Vars.getBool(onKey, false) ? "off" : "on")
                : args[0].toLowerCase(Locale.ROOT);
        if (mode.equals("off")) {
            Vars.delete(onKey);
            player.sendActionBar(Component.empty());
            player.sendMessage(Component.text("Prismatic bar disabled.", NamedTextColor.LIGHT_PURPLE));
        } else if (mode.equals("on")) {
            Vars.set(onKey, true);
            if (!Vars.isSet(percentKey)) Vars.set(percentKey, 100);
            player.sendMessage(Component.text("Prismatic bar enabled.", NamedTextColor.LIGHT_PURPLE));
        } else {
            try {
                int value = Math.max(0, Math.min(100, Integer.parseInt(mode)));
                Vars.set(percentKey, value);
                Vars.set(onKey, true);
                player.sendMessage(Component.text("Prismatic bar set to " + value + "%.", NamedTextColor.LIGHT_PURPLE));
            } catch (NumberFormatException ex) {
                player.sendMessage(Component.text("Usage: /prismaticbar <on|off|0-100>", NamedTextColor.RED));
            }
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String label, String[] args) {
        return args.length == 1 ? CommandManager.filter(List.of("on", "off", "0", "50", "100"), args[0]) : List.of();
    }
}
