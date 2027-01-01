package com.blissmp.features.gems;

/** Conservative deposit and withdrawal decisions; no inventory writes occur here. */
final class StrengthBountyRecoveryRules {
    private StrengthBountyRecoveryRules() { }
    static boolean validDeposit(boolean head, boolean belongs, int amount) {
        return belongs && amount > 0 && (!head || amount == 1);
    }
    static boolean allowWithdrawal(boolean topSlot, boolean cursorEmpty, boolean pickupAction) {
        return topSlot && cursorEmpty && pickupAction;
    }
}
