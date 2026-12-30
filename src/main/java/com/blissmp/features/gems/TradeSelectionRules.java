package com.blissmp.features.gems;

/** Selection limits for the ultimate Trader's displayed gem pool. */
final class TradeSelectionRules {
    enum Action { NONE, EXCLUDE, INCLUDE }
    private TradeSelectionRules() {}

    static Action choose(boolean owned, boolean inPool, int poolSize, int energy, int spent) {
        if (owned) return Action.NONE;
        if (inPool) return poolSize > 1 && energy > 0 ? Action.EXCLUDE : Action.NONE;
        return spent > 0 ? Action.INCLUDE : Action.NONE;
    }
}
