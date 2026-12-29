package com.blissmp.features.gems.flux;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class VowOverdriveLinkTest {
    @Test void linksAreIndependentAndRemovable() {
        UUID target = UUID.randomUUID();
        VowOverdriveLink first = new VowOverdriveLink();
        VowOverdriveLink second = new VowOverdriveLink();
        first.link(target);
        second.link(target);
        first.unlink(target);
        assertFalse(first.contains(target));
        assertTrue(second.contains(target));
    }

    @Test void attackPointsReserveOnceAndCancellationRestoresThem() {
        VowOverdriveLink link = new VowOverdriveLink();
        assertEquals(1.0, link.reserveMultiplier());
        for (int i = 0; i < 6; i++) link.addAttackPoint();
        assertEquals(1.2, link.reserveMultiplier(), 1e-9);
        assertEquals(1.0, link.reserveMultiplier());
        link.settle(false);
        assertEquals(1.2, link.reserveMultiplier(), 1e-9);
        link.addAttackPoint();
        link.settle(true);
        assertEquals(1.0, link.reserveMultiplier());
        link.addAttackPoint();
        link.addAttackPoint();
        assertEquals(1.1, link.reserveMultiplier(), 1e-9);
    }

    @Test void miningThresholdsAndMultiplierCap() {
        VowOverdriveLink link = new VowOverdriveLink();
        for (int i = 1; i <= 30; i++) {
            assertEquals(i <= 25 && i % 5 == 0 ? i / 5 : 0, link.addMiningPoint());
            link.addAttackPoint();
        }
        assertEquals(1.5, link.reserveMultiplier(), 1e-9);
    }
}
