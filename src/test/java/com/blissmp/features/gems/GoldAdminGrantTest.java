package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldAdminGrantTest {
    private static final class FakeSlots implements GoldAdminGrant.Slots<String> {
        final String[] items;
        boolean failBefore, throwAfterWrite, replaceAfterWrite, fillBeforeWrite;
        int reads;
        FakeSlots(String... items) { this.items = items; }
        @Override public int size() { if (failBefore) throw new IllegalStateException(); return items.length; }
        @Override public String get(int slot) {
            if (fillBeforeWrite && ++reads == 2) items[slot] = "other";
            return items[slot];
        }
        @Override public boolean empty(String value) { return value == null; }
        @Override public String copy(String value) { return value; }
        @Override public void put(int slot, String value) {
            items[slot] = replaceAfterWrite ? "changed" : value;
            if (throwAfterWrite) throw new IllegalStateException();
        }
    }
    @Test void remoteOperatorReceivesOutcomeSpecificFailure() {
        assertTrue(GoldAdminGrant.failureForSender(GoldAdminGrant.Result.FULL).contains("no free storage"));
        assertTrue(GoldAdminGrant.failureForSender(GoldAdminGrant.Result.FAILED).contains("no inventory write"));
        assertTrue(GoldAdminGrant.failureForSender(GoldAdminGrant.Result.UNCERTAIN).contains("Inspect"));
        assertEquals("", GoldAdminGrant.failureForSender(GoldAdminGrant.Result.DELIVERED));
    }
    @Test void writesOnlyOneEmptySlotAndVerifiesResult() {
        FakeSlots slots = new FakeSlots("old", null, null);
        assertEquals(GoldAdminGrant.Result.DELIVERED, GoldAdminGrant.place("gold", slots));
        assertArrayEquals(new String[]{"old", "gold", null}, slots.items);
    }
    @Test void fullAndChangedSlotsDoNotOverwrite() {
        FakeSlots full = new FakeSlots("a", "b");
        assertEquals(GoldAdminGrant.Result.FULL, GoldAdminGrant.place("gold", full));
        assertArrayEquals(new String[]{"a", "b"}, full.items);
        FakeSlots changed = new FakeSlots((String) null);
        changed.fillBeforeWrite = true;
        assertEquals(GoldAdminGrant.Result.FAILED, GoldAdminGrant.place("gold", changed));
        assertEquals("other", changed.items[0]);
    }
    @Test void distinguishesPrewriteFailureFromAmbiguousWrites() {
        FakeSlots before = new FakeSlots((String) null);
        before.failBefore = true;
        assertEquals(GoldAdminGrant.Result.FAILED, GoldAdminGrant.place("gold", before));
        FakeSlots exception = new FakeSlots((String) null);
        exception.throwAfterWrite = true;
        assertEquals(GoldAdminGrant.Result.UNCERTAIN, GoldAdminGrant.place("gold", exception));
        assertEquals("gold", exception.items[0]);
        FakeSlots modified = new FakeSlots((String) null);
        modified.replaceAfterWrite = true;
        assertEquals(GoldAdminGrant.Result.UNCERTAIN, GoldAdminGrant.place("gold", modified));
    }
}
