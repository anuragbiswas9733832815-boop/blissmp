package com.blissmp.features.gems;

final class FireVowRules {
    private FireVowRules() { }

    static boolean duplicateTick(Integer lastTick, int currentTick) {
        return lastTick != null && lastTick == currentTick;
    }

    static boolean canContinue(boolean vowOrigin, boolean holdingGem, boolean activeVow) {
        return vowOrigin ? activeVow : holdingGem;
    }
}
