package com.blissmp.managers;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class VarsTemporaryScanTest {
    @Test void scansOnlyMatchingTemporarySubtreeValues() {
        String prefix = "-testrestore::" + UUID.randomUUID() + "::";
        try {
            Vars.setTemp(prefix + "one::*", List.of("victim-a", "victim-b"));
            assertTrue(Vars.hasTempDescendantValue(prefix, "victim-b"));
            assertFalse(Vars.hasTempDescendantValue(prefix, "victim-c"));
            assertFalse(Vars.hasTempDescendantValue("-somewhere-else::", "victim-b"));
            assertFalse(Vars.hasTempDescendantValue("", "victim-b"));
        } finally { Vars.deleteTempPrefix(prefix); }
    }
}
