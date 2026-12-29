package com.blissmp.features.gems;

final class PuffGemDashRules {
    private PuffGemDashRules() { }
    static boolean impact(boolean wasAirborne, int tick) { return wasAirborne || tick >= 8; }
}
