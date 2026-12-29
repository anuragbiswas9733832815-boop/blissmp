package com.blissmp.features.gems.flux;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VowBurstLedgerTest {
    @Test void expiresAndConsumesOnlyRecentDamage() {
        VowBurstLedger ledger = new VowBurstLedger();
        ledger.record(10, 6);
        ledger.record(20, 12);
        assertEquals(2, ledger.consume(310), 1e-9);
        assertEquals(0, ledger.consume(311), 1e-9);
    }
    @Test void ignoresInvalidValuesAndHandlesExactBoundary() {
        VowBurstLedger ledger = new VowBurstLedger();
        ledger.record(0, Double.NaN);
        ledger.record(0, -6);
        ledger.record(0, 6);
        assertEquals(1, ledger.consume(299), 1e-9);
        ledger.record(400, 6);
        assertEquals(0, ledger.consume(700), 1e-9);
    }
    @Test void tickWrapDoesNotKeepOldDamageForever() {
        VowBurstLedger ledger = new VowBurstLedger();
        ledger.record(Integer.MAX_VALUE - 100, 6);
        assertEquals(0, ledger.consume(Integer.MIN_VALUE + 200), 1e-9);
    }
    @Test void convertsHeartsToBukkitDamage() {
        assertEquals(2.5, VowBurstLedger.damage(5, 20), 1e-9);
        assertEquals(0, VowBurstLedger.damage(-1, 20));
        assertEquals(0, VowBurstLedger.damage(Double.POSITIVE_INFINITY, 20));
        assertEquals(0, VowBurstLedger.damage(5, 0));
    }
}
