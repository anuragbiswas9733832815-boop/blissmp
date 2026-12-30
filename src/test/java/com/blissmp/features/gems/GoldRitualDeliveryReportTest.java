package com.blissmp.features.gems;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualDeliveryReportTest {
    @Test void reportsOnlyUnconfirmedIdsInOrder() {
        var report = new GoldRitualDeliveryReport();
        assertTrue(report.complete());
        report.record(1, true);
        report.record(2, false);
        report.record(3, true);
        report.record(4, false);
        assertFalse(report.complete());
        assertEquals(List.of(2, 4), report.unconfirmed());
        assertThrows(UnsupportedOperationException.class, () -> report.unconfirmed().add(5));
    }
}
