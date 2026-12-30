package com.blissmp.features.dev;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpecialWorldAutoLoadTest {
    @Test void requiresOptInAndAnExistingUnloadedWorld() {
        assertFalse(SpecialWorldAutoLoad.shouldLoad(false, false, true));
        assertFalse(SpecialWorldAutoLoad.shouldLoad(true, true, true));
        assertFalse(SpecialWorldAutoLoad.shouldLoad(true, false, false));
        assertTrue(SpecialWorldAutoLoad.shouldLoad(true, false, true));
    }
}
