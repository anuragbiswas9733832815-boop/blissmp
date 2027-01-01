package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StrengthBountyRecoveryRulesTest {
    @Test void depositRequiresVerifiedPositiveAmountsAndSingleHeads() {
        assertTrue(StrengthBountyRecoveryRules.validDeposit(true, true, 1));
        assertTrue(StrengthBountyRecoveryRules.validDeposit(false, true, 64));
        assertFalse(StrengthBountyRecoveryRules.validDeposit(true, true, 2));
        assertFalse(StrengthBountyRecoveryRules.validDeposit(false, false, 1));
        assertFalse(StrengthBountyRecoveryRules.validDeposit(false, true, 0));
        assertFalse(StrengthBountyRecoveryRules.validDeposit(true, true, -1));
    }

    @Test void snapshotRequiresUnchangedSlotValues() {
        assertTrue(StrengthBountyRecoveryRules.sameSlot(null, null));
        assertTrue(StrengthBountyRecoveryRules.sameSlot("item", new String("item")));
        assertFalse(StrengthBountyRecoveryRules.sameSlot("item", null));
        assertFalse(StrengthBountyRecoveryRules.sameSlot(null, "item"));
        assertFalse(StrengthBountyRecoveryRules.sameSlot("item", "changed"));
    }

    @Test void recoveryAllowsOnlyEmptyCursorPickupFromTop() {
        assertTrue(StrengthBountyRecoveryRules.allowWithdrawal(true, true, true));
        assertFalse(StrengthBountyRecoveryRules.allowWithdrawal(false, true, true));
        assertFalse(StrengthBountyRecoveryRules.allowWithdrawal(true, false, true));
        assertFalse(StrengthBountyRecoveryRules.allowWithdrawal(true, true, false));
    }
}
