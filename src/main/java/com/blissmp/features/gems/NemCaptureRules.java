package com.blissmp.features.gems;

/** Selection and conservative placement checks for Nem Astra captured mobs. */
final class NemCaptureRules {
    private NemCaptureRules() { }
    static int slot(Object first, Object second) { return second != null ? 2 : first != null ? 1 : 0; }
    static boolean location(boolean loaded, boolean inHeight, boolean inBorder,
                            boolean solidFloor, boolean clearFeet, boolean clearHead, boolean liquid) {
        return loaded && inHeight && inBorder && solidFloor && clearFeet && clearHead && !liquid;
    }
    static boolean entity(boolean livingType, boolean spawnable, boolean valid, boolean dead, boolean sameType) {
        return livingType && spawnable && valid && !dead && sameType;
    }
}
