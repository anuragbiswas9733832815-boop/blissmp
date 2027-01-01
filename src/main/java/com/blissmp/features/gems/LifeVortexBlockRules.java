package com.blissmp.features.gems;

import java.util.Objects;

/** Conservative block-data checks for an existing Vitality Vortex cast. */
final class LifeVortexBlockRules {
    private LifeVortexBlockRules() { }

    static boolean convert(boolean loaded, Object original, Object current, Object proposed) {
        return loaded && original != null && current != null && proposed != null
                && Objects.equals(original, current) && !Objects.equals(original, proposed);
    }

    static boolean restore(boolean loaded, Object original, Object written, Object current) {
        return loaded && original != null && written != null && current != null
                && Objects.equals(written, current);
    }
}
