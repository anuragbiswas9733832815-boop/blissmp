package com.blissmp.managers;

import com.blissmp.BlissMP;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.logging.Level;

/**
 * Centralised configuration access: {@code config.yml} (plugin behaviour) plus
 * {@code messages.yml} (overridable player-facing strings with bundled defaults).
 */
public final class ConfigManager {

    private static final String PROGRESSION_SECTION_MARKER =
            "# ==============================================================================\n"
                    + "# Progression System (Prog 1 - Prog 5)";

    private static final String GOLD_GEM_SECTION_MARKER =
            "# ==============================================================================\n"
                    + "# Gold Gem Harvest Settings";

    private final BlissMP plugin;
    private FileConfiguration messages;

    public ConfigManager(BlissMP plugin) {
        this.plugin = plugin;
        ensureProgressionConfigPresent();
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

    /**
     * Reloads both {@code config.yml} and {@code messages.yml} from disk while
     * keeping bundled defaults merged for any keys omitted by the admin.
     */
    public void reload() {
        plugin.reloadConfig();
        reloadMessages();
    }

    /**
     * Ensures servers upgrading from an older {@code config.yml} receive the full
     * commented {@code progression:} section without stripping existing comments
     * or overwriting existing settings.
     */
    public void ensureProgressionConfigPresent() {
        File configFile = new File(plugin.getDataFolder(), "config.yml");
        if (!configFile.exists()) {
            return;
        }
        try {
            String existing = Files.readString(configFile.toPath(), StandardCharsets.UTF_8);
            try (InputStream in = plugin.getResource("config.yml")) {
                if (in == null) {
                    return;
                }
                String bundled = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                String updated = appendProgressionSectionIfMissing(existing, bundled);
                updated = appendGoldGemSectionIfMissing(updated, bundled);
                if (!updated.equals(existing)) {
                    Files.writeString(configFile.toPath(), updated, StandardCharsets.UTF_8);
                    plugin.reloadConfig();
                    plugin.getLogger().info(
                            "Added missing default sections (progression/gold-gem) to existing config.yml.");
                }
            }
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not migrate progression section into config.yml", ex);
        }
    }

    /**
     * Pure helper: if {@code existingYaml} lacks a top-level {@code progression:}
     * key, appends the commented progression block extracted from {@code bundledYaml}.
     */
    public static String appendProgressionSectionIfMissing(
            String existingYaml, String bundledYaml) {
        if (existingYaml == null || bundledYaml == null) {
            return existingYaml == null ? "" : existingYaml;
        }
        if (hasTopLevelProgressionKey(existingYaml)) {
            return existingYaml;
        }
        int start = bundledYaml.indexOf(PROGRESSION_SECTION_MARKER);
        if (start < 0) {
            start = bundledYaml.indexOf("\nprogression:");
            if (start >= 0) {
                start++; // skip leading newline
            }
        }
        if (start < 0) {
            return existingYaml;
        }
        String suffix = bundledYaml.substring(start);
        String sep = existingYaml.endsWith("\n\n") ? ""
                : (existingYaml.endsWith("\n") ? "\n" : "\n\n");
        return existingYaml + sep + suffix;
    }

    private static boolean hasTopLevelProgressionKey(String yaml) {
        for (String line : yaml.split("\r?\n")) {
            if (line.startsWith("progression:")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pure helper: if {@code existingYaml} lacks a top-level {@code gold-gem:}
     * key, appends the commented Gold Gem harvest block extracted from
     * {@code bundledYaml}.
     */
    public static String appendGoldGemSectionIfMissing(
            String existingYaml, String bundledYaml) {
        if (existingYaml == null || bundledYaml == null) {
            return existingYaml == null ? "" : existingYaml;
        }
        for (String line : existingYaml.split("\r?\n")) {
            if (line.startsWith("gold-gem:")) {
                return existingYaml;
            }
        }
        int start = bundledYaml.indexOf(GOLD_GEM_SECTION_MARKER);
        if (start < 0) {
            start = bundledYaml.indexOf("\ngold-gem:");
            if (start >= 0) {
                start++;
            }
        }
        if (start < 0) {
            return existingYaml;
        }
        String suffix = bundledYaml.substring(start);
        String sep = existingYaml.endsWith("\n\n") ? ""
                : (existingYaml.endsWith("\n") ? "\n" : "\n\n");
        return existingYaml + sep + suffix;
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
