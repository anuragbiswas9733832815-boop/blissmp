package com.blissmp.features.gems;

/** Session and world checks for Cozy Campfire's timer. */
final class FireCampfireRules {
    private FireCampfireRules() { }
    static boolean ownsSession(boolean sameStand, boolean sameLocation) { return sameStand && sameLocation; }
    static boolean present(boolean chunkLoaded, boolean campfirePresent, boolean standValid) {
        return chunkLoaded && campfirePresent && standValid;
    }
}
