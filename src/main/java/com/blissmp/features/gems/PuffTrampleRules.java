package com.blissmp.features.gems;

/** Each hand's energy must belong to its own Puff gem. */
final class PuffTrampleRules {
    private PuffTrampleRules() { }
    static boolean guards(boolean mainPuff, int mainEnergy, boolean offPuff, int offEnergy) {
        return (mainPuff && mainEnergy > 1) || (offPuff && offEnergy > 1);
    }
}
