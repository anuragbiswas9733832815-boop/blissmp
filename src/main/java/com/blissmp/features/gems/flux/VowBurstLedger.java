package com.blissmp.features.gems.flux;

import java.util.ArrayDeque;
import java.util.Deque;

/** Per-player rolling 15-second damage ledger; all calls are on the server thread. */
final class VowBurstLedger {
    static final int WINDOW_TICKS = 300;
    private record Entry(int tick, double hearts) { }
    private final Deque<Entry> entries = new ArrayDeque<>();

    void record(int tick, double finalDamage) {
        expire(tick);
        if (Double.isFinite(finalDamage) && finalDamage > 0) {
            // Skript stores a third of final damage, in hearts; Bukkit uses half-hearts.
            entries.addLast(new Entry(tick, finalDamage / 6.0));
        }
    }

    double consume(int tick) {
        expire(tick);
        double total = 0;
        for (Entry entry : entries) total += entry.hearts();
        entries.clear();
        return total;
    }

    private void expire(int tick) {
        while (!entries.isEmpty() && tick - entries.peekFirst().tick() >= WINDOW_TICKS)
            entries.removeFirst();
    }

    static double damage(double storedHearts, double targetHealth) {
        if (!Double.isFinite(storedHearts) || !Double.isFinite(targetHealth)
                || storedHearts <= 0 || targetHealth <= 0) return 0;
        double value = storedHearts * 0.025 * targetHealth;
        return Double.isFinite(value) ? value : 0;
    }
}
