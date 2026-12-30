package com.blissmp.features;

/** Honors the announced swap cost and never introduces an unannounced new charge. */
final class SwapPaymentRules {
    enum Action { FREE, CONSUME, REOFFER }
    private SwapPaymentRules() {}

    static Action resolve(boolean offeredWithTrader, boolean currentlyRequiresTrader) {
        if (!offeredWithTrader && currentlyRequiresTrader) return Action.REOFFER;
        return offeredWithTrader ? Action.CONSUME : Action.FREE;
    }
}
