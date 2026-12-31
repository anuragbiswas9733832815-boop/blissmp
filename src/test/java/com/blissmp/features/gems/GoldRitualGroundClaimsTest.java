package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GoldRitualGroundClaimsTest {
    private final List<UUID> ids = List.of(
            UUID.fromString("00000000-0000-0000-0000-000000000001"),
            UUID.fromString("00000000-0000-0000-0000-000000000002"),
            UUID.fromString("00000000-0000-0000-0000-000000000003"),
            UUID.fromString("00000000-0000-0000-0000-000000000004"),
            UUID.fromString("00000000-0000-0000-0000-000000000005"),
            UUID.fromString("00000000-0000-0000-0000-000000000006"),
            UUID.fromString("00000000-0000-0000-0000-000000000007"));

    @Test void readsExistingClaimFormats() {
        assertEquals(Set.copyOf(ids), GoldRitualGroundClaims.parse("attempt=a,world=world,ground=" + ids).orElseThrow());
        assertEquals(Set.of(), GoldRitualGroundClaims.parse("attempt=a,ground=none").orElseThrow());
    }
    @Test void combinesAllClaimsAndFailsClosedOnAnyUnknown() {
        String token = "attempt=a,ground=" + ids;
        assertEquals(Set.copyOf(ids), GoldRitualGroundClaims.collect(List.of("attempt=b,ground=none", token)).orElseThrow());
        assertEquals(Set.of(), GoldRitualGroundClaims.collect(List.of()).orElseThrow());
        assertTrue(GoldRitualGroundClaims.collect(List.of(token, "corrupt")).isEmpty());
    }
    @Test void incompleteOrCorruptClaimsFailClosed() {
        assertTrue(GoldRitualGroundClaims.parse(null).isEmpty());
        assertTrue(GoldRitualGroundClaims.parse("old-format").isEmpty());
        assertTrue(GoldRitualGroundClaims.parse("attempt=a,ground=none,extra=true").isEmpty());
        assertTrue(GoldRitualGroundClaims.parse("attempt=a,ground=[" + ids.get(0) + "]").isEmpty());
        assertTrue(GoldRitualGroundClaims.parse("attempt=a,ground=[" + String.join(", ", java.util.Collections.nCopies(7, ids.get(0).toString())) + "]").isEmpty());
        assertTrue(GoldRitualGroundClaims.parse("attempt=a,ground=[1, 2, 3, 4, 5, 6, 7]").isEmpty());
    }
}
