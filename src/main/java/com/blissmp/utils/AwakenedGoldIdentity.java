package com.blissmp.utils;

import java.util.List;

/** Conservative recognition of the updated Awakened Gold item, separate from ordinary Gold. */
public final class AwakenedGoldIdentity {
    private AwakenedGoldIdentity() { }

    public static boolean matches(boolean prismarineCrystals, Integer model, List<String> plainLore) {
        if (!prismarineCrystals) return false;
        if (Integer.valueOf(4256).equals(model)) return true;
        return plainLore != null && plainLore.stream().anyMatch(line -> line != null && line.contains("(Awakened)"));
    }
}
