package com.blissmp.features.gems.astra;

import java.util.ArrayList;
import java.util.List;

/** Bounds and source amounts for ordinary Astra soul-orb sessions. */
final class AstraSoulOrbRules {
    static final int MAX_ORBS = 128;
    static final int MAX_PULSES = 60;
    private AstraSoulOrbRules() { }
    static boolean canStart(int count, boolean loaded) { return count >= 0 && count < MAX_ORBS && loaded; }
    static List<Object> capture(List<Object> prior, String type) {
        List<Object> result = prior == null ? new ArrayList<>() : new ArrayList<>(prior);
        if (result.size() >= 2) result.remove(1);
        result.add(type);
        return result;
    }
    static boolean canCollect(boolean sameWorld, double distanceSquared) {
        return sameWorld && Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= 1;
    }
}
