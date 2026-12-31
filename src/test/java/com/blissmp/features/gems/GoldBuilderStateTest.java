package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldBuilderStateTest {
    @Test void awakeningRequiresAllEightAndCanBeToggled() {
        var state = new GoldBuilderState();
        assertFalse(state.toggleAwakened());
        for (int i = 0; i < 7; i++) state.toggleFragment(i);
        assertFalse(state.toggleAwakened());
        state.toggleFragment(7);
        assertEquals(255, state.mask());
        assertTrue(state.toggleAwakened());
        assertTrue(state.awakened());
        assertTrue(state.toggleAwakened());
        assertFalse(state.awakened());
    }

    @Test void deselectingOrClearingAlwaysDisablesAwakening() {
        var state = new GoldBuilderState();
        state.selectAll();
        assertTrue(state.toggleAwakened());
        state.toggleFragment(3);
        assertFalse(state.awakened());
        assertFalse(state.toggleAwakened());
        state.selectAll();
        assertFalse(state.awakened());
        assertTrue(state.toggleAwakened());
        state.selectAll();
        assertTrue(state.awakened());
        state.clear();
        assertEquals(0, state.mask());
        assertFalse(state.awakened());
    }

    @Test void invalidFragmentIndicesCannotCorruptState() {
        var state = new GoldBuilderState();
        assertThrows(IllegalArgumentException.class, () -> state.toggleFragment(-1));
        assertThrows(IllegalArgumentException.class, () -> state.toggleFragment(8));
        assertEquals(0, state.mask());
    }
}
