package com.blissmp.features.gems.astra;

/** Pure decisions for the ordinary Astra capture's selected slot. */
final class AstraCaptureRules {
    private AstraCaptureRules() { }
    static int slot(Object first, Object second) { return second != null ? 2 : first != null ? 1 : 0; }
    static boolean sameCaptures(Object first, Object second, Object currentFirst, Object currentSecond) {
        return java.util.Objects.equals(first, currentFirst) && java.util.Objects.equals(second, currentSecond);
    }
    static boolean confirmed(boolean aliveType, boolean spawnable, boolean valid, boolean dead, boolean sameType) {
        return aliveType && spawnable && valid && !dead && sameType;
    }
}
