package com.blissmp;

import com.blissmp.commands.CommandManager;
import com.blissmp.gui.GuiListener;
import com.blissmp.features.gems.AstraCaptureClaims;
import com.blissmp.managers.ConfigManager;
import com.blissmp.managers.MessageManager;
import com.blissmp.managers.Vars;
import com.blissmp.storage.SkriptVariablesImporter;
import com.blissmp.storage.VariableDatabase;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * BlissMP — native Java replacement for the complete Skript script collection
 * of the Bliss SMP server (47 {@code .sk} files).
 */
public final class BlissMP extends JavaPlugin {

    private static BlissMP instance;

    private VariableDatabase variables;
    private ConfigManager configManager;
    private MessageManager messageManager;
    private CommandManager commandManager;
    private AstraCaptureClaims astraCaptureClaims;
    private final List<Feature> features = new ArrayList<>();
    private boolean enabled = false;

    @Override
    public void onEnable() {
        instance = this;
        astraCaptureClaims = new AstraCaptureClaims();

        saveDefaultConfig();
        saveResourceIfMissing("messages.yml");

        configManager = new ConfigManager(this);
        messageManager = new MessageManager(this);

        variables = new VariableDatabase(this);
        try {
            variables.load();
        } catch (SQLException ex) {
            getLogger().severe("Could not open variable database: " + ex.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        variables.startAutoFlush();
        Vars.init(this);

        // One-time migration from a classic Skript variables.csv export, if present.
        File skriptCsv = new File(getDataFolder().getParentFile(),
                "Skript/variables.csv");
        if (skriptCsv.exists()) {
            int imported = SkriptVariablesImporter.importFile(this, skriptCsv);
            getLogger().info("Skript variables.csv migration: imported " + imported
                    + " variables");
        }

        commandManager = new CommandManager(this);
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);

        registerFeatures();
        for (Feature feature : features) {
            try {
                feature.enable(this);
                getLogger().info("Enabled feature: " + feature.name());
            } catch (Exception ex) {
                getLogger().severe("Feature '" + feature.name() + "' failed to enable: "
                        + ex.getMessage());
                ex.printStackTrace();
            }
        }

        enabled = true;
        getLogger().info("BlissMP enabled — " + features.size() + " features active.");
    }

    @Override
    public void onDisable() {
        enabled = false;
        for (int i = features.size() - 1; i >= 0; i--) {
            Feature feature = features.get(i);
            try {
                feature.disable();
            } catch (Exception ex) {
                getLogger().severe("Feature '" + feature.name() + "' failed to disable: "
                        + ex.getMessage());
            }
        }
        features.clear();
        try {
            if (commandManager != null) {
                commandManager.unregisterDynamic();
            }
        } catch (Exception ex) {
            getLogger().severe("Failed to unregister dynamic commands: " + ex.getMessage());
        } finally {
            Vars.clearTemporary();
            if (variables != null) {
                variables.close();
            }
            instance = null;
        }
        getLogger().info("BlissMP disabled.");
    }

    /**
     * Registers every converted feature. Order matters: options and shared functions
     * must be available before gameplay features read them.
     */
    private void registerFeatures() {
        // Populated during conversion — see CONVERSION_TRACKING.md
        com.blissmp.features.FeatureRegistration.registerAll(this, features);
    }

    private void saveResourceIfMissing(String name) {
        if (!new File(getDataFolder(), name).exists()) {
            saveResource(name, false);
        }
    }

    public static BlissMP getInstance() {
        return instance;
    }

    public boolean isEnabledFully() {
        return enabled;
    }

    public VariableDatabase getVariables() {
        return variables;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public MessageManager getMessages() {
        return messageManager;
    }

    public CommandManager getCommands() {
        return commandManager;
    }

    public AstraCaptureClaims getAstraCaptureClaims() {
        return astraCaptureClaims;
    }

    /** Binds a plugin.yml command to the central dispatcher. */
    public void bindCommand(String name) {
        PluginCommand command = getCommand(name);
        if (command != null) {
            command.setExecutor(commandManager);
            command.setTabCompleter(commandManager);
        } else {
            getLogger().warning("Command '" + name + "' missing from plugin.yml");
        }
    }
}
