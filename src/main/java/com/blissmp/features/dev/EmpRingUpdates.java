package com.blissmp.features.dev;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Deduplicated next-tick work for selected columns, bounded by the ring sample. */
final class EmpRingUpdates {
    private final Set<EmpRingRules.Offset> columns;
    private final Map<EmpRingRules.Offset, Integer> pending = new LinkedHashMap<>();

    EmpRingUpdates(List<EmpRingRules.Offset> columns) { this.columns = Set.copyOf(columns); }

    void mark(EmpRingRules.Offset offset, int tick) {
        if (!columns.contains(offset)) return;
        // Updating a column again postpones it until after the most recent event.
        pending.remove(offset);
        pending.put(offset, tick);
    }

    List<EmpRingRules.Offset> takeReady(int now, int budget) {
        List<EmpRingRules.Offset> ready = new ArrayList<>();
        var iterator = pending.entrySet().iterator();
        while (iterator.hasNext() && ready.size() < budget) {
            var entry = iterator.next();
            // Signed subtraction remains valid across int tick-counter wraparound.
            if (now - entry.getValue() <= 0) continue;
            ready.add(entry.getKey());
            iterator.remove();
        }
        return ready;
    }
}
