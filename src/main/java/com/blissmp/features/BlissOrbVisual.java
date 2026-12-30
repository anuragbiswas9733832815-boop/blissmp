package com.blissmp.features;

/** Selects an explicit orb model without changing existing server defaults. */
final class BlissOrbVisual {
    enum Style { VANILLA, LEGACY_PACK, UPDATED_PACK }

    private BlissOrbVisual() { }

    static Style select(boolean usePack, String style) {
        if (!usePack) return Style.VANILLA;
        return style != null && style.trim().equalsIgnoreCase("updated")
                ? Style.UPDATED_PACK : Style.LEGACY_PACK;
    }
}
