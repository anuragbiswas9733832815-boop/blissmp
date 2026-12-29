package com.blissmp.features.mythical.prismatic;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Synchronous write-ahead snapshots for future temporary terrain edits. No Bukkit/world access. */
final class PrismaticCarveJournal implements PrismaticCarveRecovery.Store {
    private static final int MAGIC = 0x50454447;
    private static final int VERSION = 1;
    private static final int MAX_ENTRIES = 8192;
    private static final int MAX_BLOCK_DATA_LENGTH = 4096;
    record Position(UUID world, int x, int y, int z) {
        Position { Objects.requireNonNull(world, "world"); }
    }
    record Snapshot(String blockData, long restoreAtMillis) {
        Snapshot {
            Objects.requireNonNull(blockData, "blockData");
            if (blockData.isBlank() || blockData.length() > MAX_BLOCK_DATA_LENGTH || restoreAtMillis < 0)
                throw new IllegalArgumentException("invalid block snapshot");
        }
    }

    private final Path file;
    PrismaticCarveJournal(Path file) { this.file = Objects.requireNonNull(file).toAbsolutePath(); }

    @Override public Map<Position, Snapshot> read() throws IOException {
        if (Files.notExists(file)) return Map.of();
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (input.readInt() != MAGIC || input.readInt() != VERSION) throw new IOException("invalid carve journal header");
            int count = input.readInt();
            if (count < 0 || count > MAX_ENTRIES) throw new IOException("invalid carve journal count");
            Map<Position, Snapshot> result = new LinkedHashMap<>();
            for (int i = 0; i < count; i++) {
                Position key = new Position(new UUID(input.readLong(), input.readLong()), input.readInt(), input.readInt(), input.readInt());
                Snapshot value;
                try { value = new Snapshot(input.readUTF(), input.readLong()); }
                catch (IllegalArgumentException ex) { throw new IOException("invalid carve snapshot", ex); }
                if (result.putIfAbsent(key, value) != null) throw new IOException("duplicate carve position");
            }
            if (input.read() != -1) throw new IOException("trailing carve journal data");
            return Collections.unmodifiableMap(result);
        } catch (EOFException ex) {
            throw new IOException("truncated carve journal", ex);
        }
    }

    /** The caller must commit the journal before modifying blocks, and stop on any error. */
    @Override public void write(Map<Position, Snapshot> entries) throws IOException {
        Objects.requireNonNull(entries, "entries");
        if (entries.size() > MAX_ENTRIES) throw new IOException("too many pending carve blocks");
        Path directory = file.getParent();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "pedge-carve-", ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE);
                 DataOutputStream out = new DataOutputStream(Channels.newOutputStream(channel))) {
                out.writeInt(MAGIC);
                out.writeInt(VERSION);
                out.writeInt(entries.size());
                for (var entry : entries.entrySet()) {
                    Position p = Objects.requireNonNull(entry.getKey());
                    Snapshot s = Objects.requireNonNull(entry.getValue());
                    out.writeLong(p.world().getMostSignificantBits());
                    out.writeLong(p.world().getLeastSignificantBits());
                    out.writeInt(p.x()); out.writeInt(p.y()); out.writeInt(p.z());
                    out.writeUTF(s.blockData()); out.writeLong(s.restoreAtMillis());
                }
                out.flush();
                channel.force(true);
            }
            try { Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { throw new IOException("atomic carve journal replacement unavailable", ex); }
            try (FileChannel directoryChannel = FileChannel.open(directory, StandardOpenOption.READ)) {
                directoryChannel.force(true);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
