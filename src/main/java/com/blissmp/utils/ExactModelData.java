package com.blissmp.utils;

/** Strict conversion for item identities that must not round fractional model data. */
public final class ExactModelData {
    private ExactModelData() { }

    public static Integer integer(Float value) {
        if (value == null || !Float.isFinite(value)) return null;
        double number = value.doubleValue();
        if (number < Integer.MIN_VALUE || number > Integer.MAX_VALUE || number != Math.rint(number)) return null;
        return (int) number;
    }
}
