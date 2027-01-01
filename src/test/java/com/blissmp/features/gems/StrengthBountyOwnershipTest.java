package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class StrengthBountyOwnershipTest {
    @Test void headRequiresResolvedOwnerAndProfileTakesPrecedence() {
        UUID target = UUID.randomUUID(), other = UUID.randomUUID();
        assertTrue(StrengthBountyOwnership.head(target, target, null));
        assertTrue(StrengthBountyOwnership.head(target, null, target));
        assertFalse(StrengthBountyOwnership.head(target, other, target));
        assertFalse(StrengthBountyOwnership.head(target, null, other));
        assertFalse(StrengthBountyOwnership.head(target, null, null));
        assertFalse(StrengthBountyOwnership.head(null, target, target));
    }

    @Test void existingOwnerKeysAreNotOverwrittenEvenIfMalformed() {
        assertTrue(StrengthBountyOwnership.mayTag(false, false));
        assertFalse(StrengthBountyOwnership.mayTag(true, false));
        assertFalse(StrengthBountyOwnership.mayTag(false, true));
        assertFalse(StrengthBountyOwnership.mayTag(true, true));
    }

    @Test void uuidTagIsAuthoritativeAndNameOnlyIsExact() {
        UUID target = UUID.randomUUID(), other = UUID.randomUUID();
        assertTrue(StrengthBountyOwnership.tagged(true, target.toString(), true, "Other", target, "Alice"));
        assertFalse(StrengthBountyOwnership.tagged(true, other.toString(), true, "Alice", target, "Alice"));
        assertFalse(StrengthBountyOwnership.tagged(true, null, true, "Alice", target, "Alice"));
        assertTrue(StrengthBountyOwnership.tagged(false, null, true, "ALICE", target, "Alice"));
        assertFalse(StrengthBountyOwnership.tagged(false, null, true, "Alice Sword", target, "Alice"));
        assertFalse(StrengthBountyOwnership.tagged(false, null, false, null, target, "Alice"));
        assertFalse(StrengthBountyOwnership.tagged(false, null, true, "Alice", null, "Alice"));
    }
}
