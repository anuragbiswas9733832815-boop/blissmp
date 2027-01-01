package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LifeHeartLockVisualTest {
    @Test void pointCountUsesSourceSpacingButRejectsInvalidAndHugeDistances() {
        assertEquals(0, LifeHeartLockVisual.points(.1));
        assertEquals(10, LifeHeartLockVisual.points(1));
        assertEquals(100, LifeHeartLockVisual.points(10));
        assertEquals(512, LifeHeartLockVisual.points(1_000_000));
        assertEquals(0, LifeHeartLockVisual.points(Double.NaN));
        assertEquals(0, LifeHeartLockVisual.points(Double.POSITIVE_INFINITY));
        assertEquals(0, LifeHeartLockVisual.points(-1));
    }

    @Test void oneViewerFailureDoesNotSuppressOtherViewers() {
        var drawn = new ArrayList<String>();
        var failures = new ArrayList<RuntimeException>();
        LifeHeartLockVisual.forViewers(List.of("first", "bad", "last"), viewer -> {
            if (viewer.equals("bad")) throw new IllegalStateException("particle");
            drawn.add(viewer);
        }, failures::add);
        assertEquals(List.of("first", "last"), drawn);
        assertEquals(1, failures.size());
    }
}
