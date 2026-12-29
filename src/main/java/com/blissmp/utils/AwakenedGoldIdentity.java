package com.blissmp.utils;

import java.util.List;

/** Conservative recognition of Awakened Gold, including the original ritual marker. */
public final class AwakenedGoldIdentity {
    private AwakenedGoldIdentity() { }

    public static boolean matches(boolean prismarineCrystals, Integer model, List<String> plainLore, boolean ritualMarker) {
        if (!prismarineCrystals) return false;
        if (ritualMarker || Integer.valueOf(4256).equals(model)) return true;
        return plainLore != null && plainLore.stream().anyMatch(line -> line != null && line.contains("(Awakened)"));
    }

    /** The source ritual retained harvested: rather than creating agh:. Explicit agh: always wins. */
    public static String harvests(List<String> lore, boolean ritualMarker) {
        if (lore == null) return "";
        for (String line : lore) {
            if (line != null && line.startsWith("agh:")) return line.substring(4).trim();
        }
        if (ritualMarker) {
            for (String line : lore) {
                if (line != null && line.startsWith("harvested:")) return line.substring(10).trim();
            }
        }
        return "";
    }
}
