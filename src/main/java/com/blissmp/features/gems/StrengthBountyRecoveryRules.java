package com.blissmp.features.gems;

/** Conservative deposit and withdrawal decisions; no inventory writes occur here. */
final class StrengthBountyRecoveryRules {
    private StrengthBountyRecoveryRules() { }
    static boolean validDeposit(boolean head, boolean belongs, int amount) {
        return belongs && amount > 0 && (!head || amount == 1);
    }
    static boolean sameSlot(Object snapshot, Object current) {
        return java.util.Objects.equals(snapshot, current);
    }
    static boolean allowWithdrawal(boolean topSlot, boolean cursorEmpty, boolean pickupAction) {
        return topSlot && cursorEmpty && pickupAction;
    }
}
