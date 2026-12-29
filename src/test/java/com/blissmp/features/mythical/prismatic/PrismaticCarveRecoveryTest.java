package com.blissmp.features.mythical.prismatic;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PrismaticCarveRecoveryTest {
    static final class Store implements PrismaticCarveRecovery.Store {
        Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> data = new LinkedHashMap<>();
        boolean fail;
        int writes;
        @Override public Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> read() { return Map.copyOf(data); }
        @Override public void write(Map<PrismaticCarveJournal.Position, PrismaticCarveJournal.Snapshot> entries) throws IOException {
            writes++;
            if (fail) throw new IOException("simulated journal failure");
            data = new LinkedHashMap<>(entries);
        }
    }
    static final class World implements PrismaticCarveRecovery.WorldAccess {
        Map<PrismaticCarveJournal.Position, State> states = new LinkedHashMap<>();
        int restorations, saves;
        boolean failSave, changeAtRestore, unloadAtRestore;
        @Override public State inspect(PrismaticCarveJournal.Position p, PrismaticCarveJournal.Snapshot s) { return states.getOrDefault(p, State.UNAVAILABLE); }
        @Override public RestoreResult restore(PrismaticCarveJournal.Position p, PrismaticCarveJournal.Snapshot s) {
            if (unloadAtRestore) { states.put(p, State.UNAVAILABLE); return RestoreResult.UNAVAILABLE; }
            if (changeAtRestore) { states.put(p, State.CHANGED); return RestoreResult.CHANGED; }
            assertEquals(State.PLACEHOLDER, states.get(p));
            states.put(p, State.ORIGINAL);
            restorations++;
            return RestoreResult.RESTORED;
        }
        @Override public void save(UUID world) throws IOException { saves++; if (failSave) throw new IOException("save failed"); }
    }
    private final UUID worldId = UUID.randomUUID();
    private PrismaticCarveJournal.Position pos(int x) { return new PrismaticCarveJournal.Position(worldId, x, 65, 2); }
    private PrismaticCarveJournal.Snapshot snapshot() { return new PrismaticCarveJournal.Snapshot("minecraft:stone", 200); }

    @Test void paperAdapterOnlyRestoresAirAndDoesNotTouchOtherBlocks() {
        assertEquals(World.State.ORIGINAL, PrismaticCarveWorld.classify(false, true));
        assertEquals(World.State.PLACEHOLDER, PrismaticCarveWorld.classify(true, false));
        assertEquals(World.State.CHANGED, PrismaticCarveWorld.classify(false, false));
    }

    @Test void writesBeforeMutationAndRejectsOverlappingSnapshots() throws IOException {
        Store store = new Store();
        var recovery = new PrismaticCarveRecovery(store);
        recovery.prepare(Map.of(pos(1), snapshot()));
        assertEquals(snapshot(), store.data.get(pos(1)));
        assertThrows(IllegalArgumentException.class, () -> recovery.prepare(Map.of(pos(1), snapshot())));
        assertEquals(1, store.writes);
    }

    @Test void expiredAirRestoresChangedBlocksAreUntouchedAndUnloadedBlocksRemain() throws IOException {
        Store store = new Store();
        var recovery = new PrismaticCarveRecovery(store);
        recovery.prepare(Map.of(pos(1), snapshot(), pos(2), snapshot(), pos(3), snapshot()));
        World world = new World();
        world.states.put(pos(1), World.State.PLACEHOLDER);
        world.states.put(pos(2), World.State.CHANGED);
        recovery.recover(world, 199, false);
        assertEquals(0, world.saves);
        recovery.recover(world, 200, false);
        assertEquals(1, world.restorations);
        assertEquals(1, world.saves);
        assertEquals(World.State.CHANGED, world.states.get(pos(2)));
        assertEquals(Set.of(pos(3)), recovery.pending().keySet());
        assertEquals(recovery.pending(), store.data);
    }

    @Test void failedWorldSaveKeepsJournalAndRetryIsIdempotent() throws IOException {
        Store store = new Store();
        var recovery = new PrismaticCarveRecovery(store);
        recovery.prepare(Map.of(pos(1), snapshot()));
        World world = new World();
        world.states.put(pos(1), World.State.PLACEHOLDER);
        world.failSave = true;
        assertThrows(IOException.class, () -> recovery.recover(world, 0, true));
        assertEquals(1, store.data.size());
        assertEquals(1, world.restorations);
        world.failSave = false;
        recovery.recover(world, 0, true);
        assertTrue(store.data.isEmpty());
        assertEquals(1, world.restorations);
    }

    @Test void userEditRetiresPendingBeforeItCanBeAllowed() throws IOException {
        Store store = new Store();
        var recovery = new PrismaticCarveRecovery(store);
        recovery.prepare(Map.of(pos(1), snapshot(), pos(2), snapshot()));
        recovery.forgetBeforeEdit(Set.of(pos(1)));
        assertFalse(store.data.containsKey(pos(1)));
        store.fail = true;
        assertThrows(IOException.class, () -> recovery.forgetBeforeEdit(Set.of(pos(2))));
        assertTrue(recovery.pending().containsKey(pos(2)));
        store.fail = false;
        assertThrows(IOException.class, () -> recovery.forgetBeforeEdit(Set.of(pos(2))));
    }

    @Test void unavailableAtRestoreIsKeptForLater() throws IOException {
        Store store = new Store();
        var recovery = new PrismaticCarveRecovery(store);
        recovery.prepare(Map.of(pos(1), snapshot()));
        World world = new World();
        world.states.put(pos(1), World.State.PLACEHOLDER);
        world.unloadAtRestore = true;
        recovery.recover(world, 0, true);
        assertTrue(recovery.pending().containsKey(pos(1)));
        assertEquals(0, world.saves);
        world.unloadAtRestore = false;
        world.states.put(pos(1), World.State.PLACEHOLDER);
        recovery.recover(world, 0, true);
        assertTrue(recovery.pending().isEmpty());
        assertEquals(1, world.restorations);
    }

    @Test void capacityAndFailuresPreventNewCarveAttempts() throws IOException {
        Store store = new Store();
        var recovery = new PrismaticCarveRecovery(store);
        assertTrue(recovery.hasCapacity(8192));
        assertFalse(recovery.hasCapacity(8193));
        recovery.prepare(Map.of(pos(1), snapshot()));
        assertFalse(recovery.hasCapacity(8192));
        store.fail = true;
        assertThrows(IOException.class, () -> recovery.prepare(Map.of(pos(2), snapshot())));
        assertFalse(recovery.hasCapacity(1));
    }

    @Test void changedBetweenInspectionAndRestoreIsNeverReplaced() throws IOException {
        Store store = new Store();
        var recovery = new PrismaticCarveRecovery(store);
        recovery.prepare(Map.of(pos(1), snapshot()));
        World world = new World();
        world.states.put(pos(1), World.State.PLACEHOLDER);
        world.changeAtRestore = true;
        recovery.recover(world, 0, true);
        assertEquals(World.State.CHANGED, world.states.get(pos(1)));
        assertEquals(0, world.restorations);
        assertTrue(recovery.pending().isEmpty());
    }
}
