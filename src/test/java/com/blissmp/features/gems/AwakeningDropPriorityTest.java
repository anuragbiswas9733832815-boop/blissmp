package com.blissmp.features.gems;

import static org.junit.jupiter.api.Assertions.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.junit.jupiter.api.Test;

class AwakeningDropPriorityTest {
    @Test void awakeningRunsBeforeNoDupeWithoutOverridingExistingCancellation() throws Exception {
        EventHandler ritual = AwakeningRitual.class.getDeclaredMethod("onDrop", PlayerDropItemEvent.class)
                .getAnnotation(EventHandler.class);
        Class<?> guard = Class.forName("com.blissmp.features.NoDupeFeature$NoDupeListener");
        EventHandler noDupe = guard.getDeclaredMethod("onDrop", PlayerDropItemEvent.class)
                .getAnnotation(EventHandler.class);
        assertNotNull(ritual);
        assertNotNull(noDupe);
        assertEquals(EventPriority.HIGH, ritual.priority());
        assertEquals(EventPriority.HIGHEST, noDupe.priority());
        assertTrue(ritual.ignoreCancelled());
        assertTrue(noDupe.ignoreCancelled());
    }
}
