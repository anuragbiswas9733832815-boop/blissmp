package com.blissmp.features.gems;

import java.util.Objects;

/** Conservative equality checks for Crisp's temporary block changes. */
final class FireCrispBlockRules {
    private FireCrispBlockRules() { }
    static boolean mayWrite(boolean loaded, Object expected, Object current) {
        return loaded && expected != null && current != null && Objects.equals(expected, current);
    }
}
