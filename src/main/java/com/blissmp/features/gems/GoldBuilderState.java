package com.blissmp.features.gems;

/** Per-view builder selection, independent of inventory items and click timing. */
final class GoldBuilderState {
    private int mask;
    private boolean awakened;

    int mask() { return mask; }
    boolean awakened() { return awakened; }

    void toggleFragment(int index) {
        if (index < 0 || index >= 8) throw new IllegalArgumentException("fragment index");
        mask ^= 1 << index;
        if (mask != 255) awakened = false;
    }

    void clear() { mask = 0; awakened = false; }
    void selectAll() { mask = 255; }

    /** Returns false if awakening is locked; otherwise toggles it. */
    boolean toggleAwakened() {
        if (!awakened && mask != 255) return false;
        awakened = !awakened;
        return true;
    }
}
