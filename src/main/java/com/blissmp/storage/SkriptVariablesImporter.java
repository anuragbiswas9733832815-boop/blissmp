package com.blissmp.storage;

import com.blissmp.BlissMP;

import java.io.File;

/**
 * One-shot migration of a classic Skript {@code variables.csv} export into the
 * SQLite-backed variable store. Existing keys are never overwritten, so running
 * the import twice (or after live data exists) cannot destroy anything.
 */
public final class SkriptVariablesImporter {

    private SkriptVariablesImporter() {
    }

    /**
     * Imports the given CSV. Returns the number of newly imported rows
     * (0 when the file does not exist).
     */
    public static int importFile(BlissMP plugin, File csv) {
        if (csv == null || !csv.exists()) {
            return 0;
        }
        try {
            int imported = plugin.getVariables().importSkriptCsv(csv);
            if (imported > 0) {
                // Keep a backup of the original export next to our database.
                File backup = new File(plugin.getDataFolder(), "variables-imported.csv.bak");
                if (!backup.exists()) {
                    java.nio.file.Files.copy(csv.toPath(), backup.toPath());
                }
                plugin.getLogger().info("Imported " + imported
                        + " variables from " + csv.getPath());
            }
            return imported;
        } catch (Exception ex) {
            plugin.getLogger().severe("Skript variables import failed: " + ex.getMessage());
            return -1;
        }
    }

    /** Locates the standard Skript variables.csv relative to the plugins folder. */
    public static File findDefault(BlissMP plugin) {
        return new File(plugin.getDataFolder().getParentFile(), "Skript/variables.csv");
    }
}
