package com.blissmp.features.dev;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class EmpRingWaitlistTest {
    @Test void fifoDeduplicatesAndSupportsCancellation() {
        EmpRingWaitlist q = new EmpRingWaitlist();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        assertTrue(q.offer(a, 1));
        assertTrue(q.offer(b, 2));
        assertTrue(q.offer(a, 3));
        assertTrue(q.offer(c, 4));
        q.remove(b);
        assertEquals(new EmpRingWaitlist.Candidate(a, 1), q.poll());
        assertEquals(new EmpRingWaitlist.Candidate(c, 4), q.poll());
        assertNull(q.poll());
    }
    @Test void capAndClearBoundStorage() {
        EmpRingWaitlist q = new EmpRingWaitlist();
        UUID first = UUID.randomUUID();
        assertTrue(q.offer(first, 1));
        for (int i = 1; i < EmpRingWaitlist.LIMIT; i++) assertTrue(q.offer(UUID.randomUUID(), 1));
        assertTrue(q.offer(first, 1));
        assertFalse(q.offer(UUID.randomUUID(), 1));
        q.clear();
        assertNull(q.poll());
        assertTrue(q.offer(UUID.randomUUID(), 1));
    }
}
