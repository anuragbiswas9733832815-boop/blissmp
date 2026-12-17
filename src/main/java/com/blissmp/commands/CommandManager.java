package com.blissmp.commands;

import com.blissmp.BlissMP;
import com.blissmp.utils.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Central command dispatcher. Every command declared in {@code plugin.yml} is bound
 * to this manager, which routes to the {@link CommandHandler} registered for the
 * (alias-aware) command name.
 *
 * <p>Legacy namespaced aliases (such as {@code astra:dagger}, {@code blissgems:bliss},
 * {@code goldengem:changeselected}, or {@code bliss:prog}) are registered directly
 * into Paper's {@link CommandMap} using their namespace as {@code fallbackPrefix}
 * because Paper 1.21 rejects colons inside {@code plugin.yml} command/alias names.</p>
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
    private final List<NamespacedAliasCommand> dynamicCommands = new ArrayList<>();

    public CommandManager(BlissMP plugin) {
        this.plugin = plugin;
    }

    /**
     * Registers a handler for a command and any of its aliases (including legacy
     * {@code namespace:command} aliases registered dynamically via Paper's {@link CommandMap}).
     */
    public void register(CommandHandler handler, String... names) {
        PluginCommand primaryCommand = null;
        List<String> namespacedAliases = null;

        for (String name : names) {
            if (name == null || name.isBlank()) {
                continue;
            }
            String key = name.toLowerCase(Locale.ROOT);
            handlers.put(key, handler);
            if (key.indexOf(':') >= 0) {
                if (namespacedAliases == null) {
                    namespacedAliases = new ArrayList<>();
                }
                namespacedAliases.add(key);
                continue;
            }
            PluginCommand command = plugin.getCommand(key);
            if (command != null) {
                command.setExecutor(this);
                command.setTabCompleter(this);
                if (primaryCommand == null) {
                    primaryCommand = command;
                }
            } else {
                plugin.getLogger().warning("Command '" + name + "' is not declared in plugin.yml");
            }
        }

        if (namespacedAliases != null) {
            CommandMap commandMap = plugin.getServer().getCommandMap();
            for (String full : namespacedAliases) {
                int colon = full.indexOf(':');
                String namespace = full.substring(0, colon);
                String subName = full.substring(colon + 1);
                if (namespace.isEmpty() || subName.isEmpty()) {
                    continue;
                }
                PluginCommand metaSource = plugin.getCommand(subName);
                if (metaSource == null) {
                    metaSource = primaryCommand;
                }
                String canonicalName = metaSource != null ? metaSource.getName() : subName;
                NamespacedAliasCommand aliasCmd = new NamespacedAliasCommand(
                        plugin, subName, canonicalName, handler, metaSource);
                commandMap.register(namespace, aliasCmd);
                dynamicCommands.add(aliasCmd);
            }
        }
    }

    /** Unregisters dynamically registered namespaced commands on plugin disable. */
    public void unregisterDynamic() {
        if (dynamicCommands.isEmpty()) {
            return;
        }
        CommandMap commandMap = plugin.getServer().getCommandMap();
        for (NamespacedAliasCommand cmd : dynamicCommands) {
            cmd.unregister(commandMap);
        }
        removeOwnedCommands(commandMap.getKnownCommands(), dynamicCommands);
        dynamicCommands.clear();
    }

    /**
     * Removes any entries in {@code known} whose value is one of {@code owned}.
     * Collects matching keys first and calls {@link Map#remove(Object)} instead of
     * {@link java.util.Iterator#remove()}, because Paper 1.21's Brigadier-backed
     * {@code KnownCommandMap} iterator does not support {@code remove()}.
     */
    public static void removeOwnedCommands(Map<String, Command> known,
                                           Collection<? extends Command> owned) {
        if (known == null || owned == null || owned.isEmpty()) {
            return;
        }
        Set<Command> ownedSet = Collections.newSetFromMap(new IdentityHashMap<>());
        ownedSet.addAll(owned);
        List<String> keysToRemove = new ArrayList<>();
        for (Map.Entry<String, Command> entry : known.entrySet()) {
            if (ownedSet.contains(entry.getValue())) {
                keysToRemove.add(entry.getKey());
            }
        }
        for (String key : keysToRemove) {
            try {
                known.remove(key);
            } catch (UnsupportedOperationException ex) {
                break;
            }
        }
    }

    public boolean isRegistered(String name) {
        return name != null && handlers.containsKey(name.toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String[] args) {
        String canonical = command.getName().toLowerCase(Locale.ROOT);
        CommandHandler handler = handlers.get(canonical);
        if (handler == null) {
            return false;
        }
        try {
            return handler.execute(sender, canonical, args);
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
        String canonical = command.getName().toLowerCase(Locale.ROOT);
        CommandHandler handler = handlers.get(canonical);
        if (handler == null) {
            return List.of();
        }
        try {
            List<String> result = handler.tabComplete(sender, canonical, args);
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

    /**
     * Lightweight {@link Command} proxy registered under a legacy Skript namespace
     * (e.g. {@code astra}, {@code blissgems}, {@code goldengem}, {@code bliss}).
     */
    private static final class NamespacedAliasCommand extends Command {
        private final BlissMP plugin;
        private final CommandHandler handler;
        private final String canonicalName;

        NamespacedAliasCommand(BlissMP plugin, String subName, String canonicalName,
                               CommandHandler handler, PluginCommand metaSource) {
            super(subName);
            this.plugin = plugin;
            this.handler = handler;
            this.canonicalName = canonicalName;
            if (metaSource != null) {
                if (metaSource.getDescription() != null) {
                    setDescription(metaSource.getDescription());
                }
                if (metaSource.getUsage() != null) {
                    setUsage(metaSource.getUsage());
                }
                if (metaSource.getPermission() != null) {
                    setPermission(metaSource.getPermission());
                }
            }
        }

        @Override
        public boolean execute(@NotNull CommandSender sender, @NotNull String label,
                               String[] args) {
            if (!plugin.isEnabled()) {
                return false;
            }
            if (!testPermission(sender)) {
                return true;
            }
            try {
                return handler.execute(sender, canonicalName, args);
            } catch (Exception ex) {
                plugin.getLogger().severe("Command /" + label + " failed: " + ex.getMessage());
                ex.printStackTrace();
                Text.send(sender, "&cAn internal error occurred while executing this command.");
                return true;
            }
        }

        @Override
        public @NotNull List<String> tabComplete(@NotNull CommandSender sender,
                                                 @NotNull String alias, String[] args) {
            if (!plugin.isEnabled() || !testPermissionSilent(sender)) {
                return List.of();
            }
            try {
                List<String> result = handler.tabComplete(sender, canonicalName, args);
                return result == null ? List.of() : new ArrayList<>(result);
            } catch (Exception ex) {
                plugin.getLogger().warning("Tab completion for /" + alias + " failed: "
                        + ex.getMessage());
                return List.of();
            }
        }
    }
}
