package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class AwakeningSchematicTest {
    @TempDir Path plugins;

    @Test void findsActualFilesInSourceLookupOrder() throws Exception {
        Path fawe = Files.createDirectories(plugins.resolve("FastAsyncWorldEdit/schematics"));
        Path worldedit = Files.createDirectories(plugins.resolve("WorldEdit/schematics"));
        Path first = Files.writeString(fawe.resolve("awakening.schem"), "fawe");
        Path second = Files.writeString(worldedit.resolve("awakening"), "worldedit");
        assertEquals(second.toRealPath(), AwakeningSchematic.find(plugins, "awakening"));
        Files.delete(second);
        assertEquals(first.toRealPath(), AwakeningSchematic.find(plugins, "awakening"));
        assertNull(AwakeningSchematic.find(plugins, "../outside"));
        assertNull(AwakeningSchematic.find(plugins, "absent"));
    }

    @Test void rejectsSchematicSymlinksOutsideTheDirectory() throws Exception {
        Path fawe = Files.createDirectories(plugins.resolve("FastAsyncWorldEdit/schematics"));
        Path outside = Files.writeString(plugins.resolve("outside.schem"), "outside");
        try {
            Files.createSymbolicLink(fawe.resolve("escape.schem"), outside);
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException ex) {
            org.junit.jupiter.api.Assumptions.abort("Symbolic links unavailable");
        }
        assertNull(AwakeningSchematic.find(plugins, "escape.schem"));
    }
}
