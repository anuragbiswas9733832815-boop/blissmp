package com.blissmp.features.events;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnergyRuleCaptureTest {
    @Test void cancellationIsCaseInsensitiveButRequiresTheWholeMessage() {
        assertTrue(EnergyRuleCapture.isCancellation("cancel"));
        assertTrue(EnergyRuleCapture.isCancellation("CANCEL"));
        assertTrue(EnergyRuleCapture.isCancellation("CaNcEl"));
        assertFalse(EnergyRuleCapture.isCancellation("cancel please"));
        assertFalse(EnergyRuleCapture.isCancellation(" cancel"));
        assertFalse(EnergyRuleCapture.isCancellation(null));
    }

    @Test void claimIsSingleUseAndInvalidatedBySessionReplacement() {
        var capture = new EnergyRuleCapture();
        UUID player = UUID.randomUUID();
        assertTrue(capture.arm(player));
        assertFalse(capture.arm(player));
        var first = capture.claim(player);
        assertEquals(EnergyRuleCapture.Status.CLAIMED, first.status());
        assertEquals(EnergyRuleCapture.Status.ALREADY_CLAIMED, capture.claim(player).status());
        capture.remove(player);
        assertTrue(capture.arm(player));
        var next = capture.claim(player);
        assertFalse(capture.finish(player, first.token()));
        assertTrue(capture.finish(player, next.token()));
        assertEquals(EnergyRuleCapture.Status.NOT_ARMED, capture.claim(player).status());
    }

    @Test void concurrentChatCanClaimOnlyOnce() throws Exception {
        var capture = new EnergyRuleCapture();
        UUID player = UUID.randomUUID();
        assertTrue(capture.arm(player));
        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            var first = pool.submit(() -> { start.await(); return capture.claim(player).status(); });
            var second = pool.submit(() -> { start.await(); return capture.claim(player).status(); });
            start.countDown();
            assertNotEquals(first.get(), second.get());
            assertTrue(java.util.Set.of(first.get(), second.get()).contains(EnergyRuleCapture.Status.CLAIMED));
            assertTrue(java.util.Set.of(first.get(), second.get()).contains(EnergyRuleCapture.Status.ALREADY_CLAIMED));
        }
        capture.clear();
        assertEquals(EnergyRuleCapture.Status.NOT_ARMED, capture.claim(player).status());
    }
}
