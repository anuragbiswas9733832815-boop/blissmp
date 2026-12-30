package com.blissmp.features.gems;

/** Guards deferred inventory actions against duplicate clicks and closed menus. */
final class GoldMenuActionGate {
    private Object pending;

    Object begin() {
        if (pending != null) return null;
        pending = new Object();
        return pending;
    }

    boolean finish(Object token, boolean stillValid) {
        if (token == null || token != pending) return false;
        pending = null;
        return stillValid;
    }

    void cancel() { pending = null; }
}
