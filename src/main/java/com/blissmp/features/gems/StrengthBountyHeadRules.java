package com.blissmp.features.gems;

/** Only permit vanilla placement of one matching player head into an empty deposit slot. */
final class StrengthBountyHeadRules {
    private StrengthBountyHeadRules() { }
    static boolean allow(boolean targetHead, boolean emptySlot, int amount, boolean vanillaPlacement, boolean placeOne) {
        return targetHead && emptySlot && amount > 0 && vanillaPlacement && (amount == 1 || placeOne);
    }
}
