package com.blissmp.features.gems;

/** Conservative count and slot decisions for Fire-gem smelting. */
final class FireGemSmeltRules {
    private FireGemSmeltRules() { }
    static int picked(int amount, int remaining, boolean cancelled) {
        if (cancelled || amount <= 0) return 0;
        return amount - Math.max(0, Math.min(amount, remaining));
    }
    static boolean pickupSlot(boolean wasEmpty, boolean matchesInput, int amount, long pickedRemaining, int outputLimit) {
        return wasEmpty && matchesInput && amount > 0 && amount <= pickedRemaining && amount <= outputLimit;
    }
    static int groundOutput(int input, int perItem, int limit) {
        long total = (long) input * perItem;
        return input > 0 && perItem > 0 && limit > 0 && total <= limit ? (int) total : 0;
    }
}
