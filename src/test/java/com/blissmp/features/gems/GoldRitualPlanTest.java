package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualPlanTest {
    private static GoldRitualPlan.Slot slot(GoldRitualPlan.Kind k, int n, int id, String gem) { return new GoldRitualPlan.Slot(k, n, id, gem); }
    private static List<GoldRitualPlan.Slot> ready(int amount) {
        var s = new ArrayList<GoldRitualPlan.Slot>();
        s.add(slot(GoldRitualPlan.Kind.CORE, amount, 0, null));
        for (int i = 1; i <= 7; i++) s.add(slot(GoldRitualPlan.Kind.FRAGMENT, amount, i, null));
        s.add(slot(GoldRitualPlan.Kind.STANDARD_GEM, amount, 0, "flux"));
        s.add(slot(GoldRitualPlan.Kind.OTHER, 1, 0, null)); // offhand
        return s;
    }
    @Test void selectsDistinctFragmentsAndAnEmptiedSlot() {
        var p = GoldRitualPlan.create(ready(1), 0).plan();
        assertNotNull(p); assertEquals(7, p.fragments().size()); assertEquals(0, p.output()); assertEquals("flux", p.gemType());
    }
    @Test void stackedInputsRequireAnEmptyStorageSlot() {
        var s = ready(2);
        assertNull(GoldRitualPlan.create(s, 0).plan());
        s.add(9, slot(GoldRitualPlan.Kind.EMPTY, 0, 0, null));
        assertEquals(9, GoldRitualPlan.create(s, 0).plan().output());
    }
    @Test void rejectsMissingDuplicatesAndAwakenedOrStackedGold() {
        var s = ready(1);
        s.set(7, s.get(6)); assertNull(GoldRitualPlan.create(s, 0).plan());
        s = ready(1); s.set(9, slot(GoldRitualPlan.Kind.AWAKENED_GOLD, 1, 0, null));
        assertNull(GoldRitualPlan.create(s, 0).plan());
        s = ready(1); s.set(9, slot(GoldRitualPlan.Kind.GOLD, 2, 0, null));
        assertNull(GoldRitualPlan.create(s, 0).plan());
    }
    @Test void externalFragmentsAreNotTakenFromInventory() {
        var s = ready(1);
        for (int i = 1; i <= 7; i++) s.set(i, slot(GoldRitualPlan.Kind.OTHER, 1, 0, null));
        assertNull(GoldRitualPlan.create(s, 0).plan());
        var p = GoldRitualPlan.create(s, 0, true).plan();
        assertNotNull(p);
        assertTrue(p.fragments().isEmpty());
        assertEquals(0, p.output());
    }
    @Test void existingGoldReceivesTheRewardWithoutAnEmptySlot() {
        var s = ready(2); s.set(9, slot(GoldRitualPlan.Kind.GOLD, 1, 0, null));
        var p = GoldRitualPlan.create(s, 0).plan();
        assertNotNull(p); assertEquals(9, p.gold()); assertEquals(9, p.output());
    }
}
