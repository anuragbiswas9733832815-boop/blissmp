package com.blissmp.managers;

import com.blissmp.BlissMP;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

/**
 * Centralised configuration access: {@code config.yml} (plugin behaviour) plus
 * {@code messages.yml} (overridable player-facing strings with bundled defaults).
 */
public final class ConfigManager {

    private final BlissMP plugin;
    private FileConfiguration messages;

    public ConfigManager(BlissMP plugin) {
        this.plugin = plugin;
        reloadMessages();
    }

    public FileConfiguration config() {
        return plugin.getConfig();
    }

    public String getString(String path, String def) {
        return config().getString(path, def);
    }

    public boolean getBool(String path, boolean def) {
        return config().getBoolean(path, def);
    }

    public int getInt(String path, int def) {
        return config().getInt(path, def);
    }

    public double getDouble(String path, double def) {
        return config().getDouble(path, def);
    }

    public void reloadMessages() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        messages = YamlConfiguration.loadConfiguration(file);
        // Merge defaults shipped inside the jar so new keys appear after upgrades.
        try (InputStream in = plugin.getResource("messages.yml")) {
            if (in != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(in, StandardCharsets.UTF_8));
                messages.setDefaults(defaults);
            }
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not load default messages", ex);
        }
    }

    /**
     * Returns a message from {@code messages.yml} with {@code %player%} and
     * {@code %prefix%} placeholders resolved; falls back to the hardcoded default.
     */
    public String message(String key, String defaultText) {
        String raw = messages.getString(key, defaultText);
        if (raw == null) {
            raw = defaultText;
        }
        return raw.replace("%prefix%", messages.getString("prefix", "&8[&dBliss&8] &r"));
    }
}
