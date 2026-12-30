package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.List;

/** Tracks unconfirmed fragment grants so an operator can retry only those IDs. */
final class GoldRitualDeliveryReport {
    private final List<Integer> unconfirmed = new ArrayList<>();
    void record(int id, boolean delivered) { if (!delivered) unconfirmed.add(id); }
    boolean complete() { return unconfirmed.isEmpty(); }
    List<Integer> unconfirmed() { return List.copyOf(unconfirmed); }
}
