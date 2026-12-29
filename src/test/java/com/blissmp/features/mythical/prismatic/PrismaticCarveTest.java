package com.blissmp.features.mythical.prismatic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PrismaticCarveTest {
    @TempDir Path dir;

    @Test void journalRoundTripsAndReplacesSnapshots() throws IOException {
        var journal = new PrismaticCarveJournal(dir.resolve("carve.dat"));
        var pos = new PrismaticCarveJournal.Position(UUID.randomUUID(), -20, 63, 17);
        var state = new PrismaticCarveJournal.Snapshot("minecraft:oak_log[axis=x]", 1234);
        assertTrue(journal.read().isEmpty());
        journal.write(Map.of(pos, state));
        assertEquals(Map.of(pos, state), journal.read());
        assertThrows(UnsupportedOperationException.class, () -> journal.read().clear());
        journal.write(Map.of());
        assertTrue(journal.read().isEmpty());
    }

    @Test void rejectsTruncatedAndUnrecognizedJournals() throws IOException {
        Path file = dir.resolve("bad.dat");
        var journal = new PrismaticCarveJournal(file);
        Files.write(file, new byte[]{1, 2});
        assertThrows(IOException.class, journal::read);
        try (var out = new DataOutputStream(Files.newOutputStream(file))) {
            out.writeInt(0x50454447); out.writeInt(1); out.writeInt(9000);
        }
        assertThrows(IOException.class, journal::read);
        assertThrows(IllegalArgumentException.class, () -> new PrismaticCarveJournal.Snapshot("", 1));
    }

    @Test void terrainWhitelistExcludesContainersOresAndGravityBlocks() {
        assertTrue(PrismaticCarving.isNatural("STONE"));
        assertTrue(PrismaticCarving.isNatural("GRASS_BLOCK"));
        assertFalse(PrismaticCarving.isNatural("DIAMOND_ORE"));
        assertFalse(PrismaticCarving.isNatural("CHEST"));
        assertFalse(PrismaticCarving.isNatural("SAND"));
        assertFalse(PrismaticCarving.isNatural("OBSIDIAN"));
    }

    @Test void worldSlashSamplesScriptDistanceAndNegativeFloor() {
        var steps = PrismaticCarveGeometry.worldSlash(-.1, -.1, 0, 1);
        assertEquals(3, steps.size());
        assertEquals(new PrismaticCarveGeometry.Column(-1, 1), steps.get(0).primary());
        assertEquals(new PrismaticCarveGeometry.Column(-1, 1), steps.get(1).primary());
        assertEquals(new PrismaticCarveGeometry.Column(-1, 2), steps.get(2).primary());
        assertNull(steps.get(0).secondary());
        var turned = PrismaticCarveGeometry.worldSlash(0, 0, 90, 1);
        assertEquals(new PrismaticCarveGeometry.Column(-2, 0), turned.get(0).primary());
    }

    @Test void longSlashHasPairedSamplesAndRejectsUnboundedGeometry() {
        var steps = PrismaticCarveGeometry.longSlash(0, 0, 0, 6, 0);
        assertEquals(13, steps.size());
        assertEquals(new PrismaticCarveGeometry.Column(0, 4), steps.get(6).primary());
        assertEquals(new PrismaticCarveGeometry.Column(0, 5), steps.get(6).secondary());
        assertThrows(IllegalArgumentException.class, () -> PrismaticCarveGeometry.longSlash(0, 0, 0, 33, 0));
        assertThrows(IllegalArgumentException.class, () -> PrismaticCarveGeometry.worldSlash(Double.NaN, 0, 0, 6));
    }
}
