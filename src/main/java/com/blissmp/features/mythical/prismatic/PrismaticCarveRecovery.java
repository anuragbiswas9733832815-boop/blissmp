package com.blissmp.features.mythical.prismatic;

import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Write-ahead and recovery state machine. The caller must run this on the world thread.
 * The world adapter is responsible for protection checks, availability and durable world saves.
 */
final class PrismaticCarveRecovery {
    interface Store {
        Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> read() throws IOException;
        void write(Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> entries) throws IOException;
    }
    interface WorldAccess {
        enum State { UNAVAILABLE, ORIGINAL, PLACEHOLDER, CHANGED }
        State inspect(PrismaticCarveJournal.Position pos, PrismaticCarveJournal.Snapshot snapshot) throws IOException;
        enum RestoreResult { RESTORED, CHANGED, UNAVAILABLE }
        /** Restore only if the block is still our placeholder. */
        RestoreResult restore(PrismaticCarveJournal.Position pos, PrismaticCarveJournal.Snapshot snapshot) throws IOException;
        /** Persist the restored or observed world state before the journal forgets it. */
        void save(UUID world) throws IOException;
    }

    private final Store store;
    private Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> pending;
    private boolean failed;

    PrismaticCarveRecovery(Store store) throws IOException {
        this.store = store;
        this.pending = new LinkedHashMap<>(store.read());
    }

    boolean contains(PrismaticCarveJournal.Position position) { return pending.containsKey(position); }

    boolean hasCapacity(int maximumNewEntries) {
        return !failed && maximumNewEntries >= 0 && maximumNewEntries <= PrismaticCarveJournal.MAX_ENTRIES - pending.size();
    }

    Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> pending() {
        return Map.copyOf(pending);
    }

    /** Persist all snapshots before the caller changes any corresponding blocks. */
    void prepare(Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> additions) throws IOException {
        checkHealthy();
        Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> next = new LinkedHashMap<>(pending);
        for (var entry : additions.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || next.putIfAbsent(entry.getKey(), entry.getValue()) != null)
                throw new IllegalArgumentException("null or overlapping carve snapshot");
        }
        if (!additions.isEmpty()) commit(next);
    }

    /** Retire a slot before allowing another actor to replace it; cancel their edit if this fails. */
    void forgetBeforeEdit(Collection<PrismaticCarveJournal.Position> positions) throws IOException {
        checkHealthy();
        Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> next = new LinkedHashMap<>(pending);
        boolean changed = false;
        for (var pos : positions) if (next.remove(pos) != null) changed = true;
        if (changed) commit(next);
    }

    /** Unavailable worlds/chunks stay pending; changed blocks are never overwritten. */
    void recover(WorldAccess world, long now, boolean force) throws IOException {
        checkHealthy();
        Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> next = new LinkedHashMap<>(pending);
        Set<UUID> affectedWorlds = new LinkedHashSet<>();
        for (var entry : pending.entrySet()) {
            var pos = entry.getKey();
            var snapshot = entry.getValue();
            if (!force && snapshot.restoreAtMillis() > now) continue;
            WorldAccess.State state = world.inspect(pos, snapshot);
            if (state == WorldAccess.State.UNAVAILABLE) continue;
            if (state == WorldAccess.State.PLACEHOLDER
                    && world.restore(pos, snapshot) == WorldAccess.RestoreResult.UNAVAILABLE) continue;
            // CHANGED means the block changed after inspection; leave it alone.
            affectedWorlds.add(pos.world());
            next.remove(pos);
        }
        if (affectedWorlds.isEmpty()) return;
        for (UUID worldId : affectedWorlds) world.save(worldId);
        commit(next);
    }

    private void checkHealthy() throws IOException {
        if (failed) throw new IOException("carve journal is unavailable until reloaded");
    }

    private void commit(Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> next) throws IOException {
        try {
            store.write(next);
            pending = next;
        } catch (IOException ex) {
            // A failed atomic replacement may already have reached the filesystem. Do not
            // continue with an in-memory view that could differ from the on-disk journal.
            failed = true;
            throw ex;
        }
    }
}
