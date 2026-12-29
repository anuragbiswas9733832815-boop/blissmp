package com.blissmp.features.dev;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class EmpRingUpdatesTest {
    @Test void selectedColumnsAreDeduplicatedDelayedAndBudgeted() {
        var a = new EmpRingRules.Offset(1, 2);
        var b = new EmpRingRules.Offset(2, 3);
        var other = new EmpRingRules.Offset(3, 4);
        var queue = new EmpRingUpdates(List.of(a, b));
        queue.mark(a, 4);
        queue.mark(other, 4);
        queue.mark(b, 4);
        assertTrue(queue.takeReady(4, 8).isEmpty());
        queue.mark(a, 5);
        assertEquals(List.of(b), queue.takeReady(5, 8));
        assertTrue(queue.takeReady(5, 8).isEmpty());
        assertEquals(List.of(a), queue.takeReady(6, 1));
        assertTrue(queue.takeReady(7, 1).isEmpty());
    }
    @Test void tickWrapStillWaitsOneTick() {
        var a = new EmpRingRules.Offset(0, 0);
        var queue = new EmpRingUpdates(List.of(a));
        queue.mark(a, Integer.MAX_VALUE);
        assertTrue(queue.takeReady(Integer.MAX_VALUE, 8).isEmpty());
        assertEquals(List.of(a), queue.takeReady(Integer.MIN_VALUE, 8));
    }
}
