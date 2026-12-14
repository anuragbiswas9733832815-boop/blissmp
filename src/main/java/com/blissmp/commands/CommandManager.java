package com.blissmp.commands;

import com.blissmp.BlissMP;
import com.blissmp.utils.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Central command dispatcher. Every command declared in {@code plugin.yml} is bound
 * to this manager, which routes to the {@link CommandHandler} registered for the
 * (alias-aware) command name.
 */
public final class CommandManager implements CommandExecutor, TabCompleter {

    /** Handler contract for one command (or one command family). */
    public interface CommandHandler {
        boolean execute(CommandSender sender, String label, String[] args);

        default List<String> tabComplete(CommandSender sender, String label, String[] args) {
            return List.of();
        }
    }

    private final BlissMP plugin;
    private final Map<String, CommandHandler> handlers = new HashMap<>();

    public CommandManager(BlissMP plugin) {
        this.plugin = plugin;
    }

    /** Registers a handler for a command and all of its aliases. */
    public void register(CommandHandler handler, String... names) {
        for (String name : names) {
            String key = name.toLowerCase(Locale.ROOT);
            handlers.put(key, handler);
            PluginCommand command = plugin.getCommand(key);
            if (command != null) {
                command.setExecutor(this);
                command.setTabCompleter(this);
            } else {
                plugin.getLogger().warning("Command '" + name + "' is not declared in plugin.yml");
            }
        }
    }

    public boolean isRegistered(String name) {
        return handlers.containsKey(name.toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String[] args) {
        CommandHandler handler = handlers.get(command.getName().toLowerCase(Locale.ROOT));
        if (handler == null) {
            return false;
        }
        try {
            return handler.execute(sender, label, args);
        } catch (Exception ex) {
            plugin.getLogger().severe("Command /" + label + " failed: " + ex.getMessage());
            ex.printStackTrace();
            Text.send(sender, "&cAn internal error occurred while executing this command.");
            return true;
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, String[] args) {
        CommandHandler handler = handlers.get(command.getName().toLowerCase(Locale.ROOT));
        if (handler == null) {
            return List.of();
        }
        try {
            List<String> result = handler.tabComplete(sender, label, args);
            return result == null ? List.of() : new ArrayList<>(result);
        } catch (Exception ex) {
            plugin.getLogger().warning("Tab completion for /" + label + " failed: "
                    + ex.getMessage());
            return List.of();
        }
    }

    /** Common helper: filter candidates by the current prefix. */
    public static List<String> filter(List<String> options, String prefix) {
        String p = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(p)) {
                out.add(option);
            }
        }
        return out;
    }
}
