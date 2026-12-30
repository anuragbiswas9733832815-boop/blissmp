package com.blissmp.features.gems;

/** Maps only rendered stage-viewer slots to valid actions. */
final class GoldStageViewRules {
    private GoldStageViewRules() {}

    static int stage(int page, int slot) {
        if (page < 1 || page > 6 || slot < 0 || slot >= 45) return -1;
        int index = (page - 1) * 45 + slot;
        return index <= 255 ? index : -1;
    }

    static boolean isAction(int page, int slot) {
        return stage(page, slot) >= 0 || (page > 1 && page <= 6 && slot == 45)
                || (page >= 1 && page < 6 && slot == 53);
    }
}
