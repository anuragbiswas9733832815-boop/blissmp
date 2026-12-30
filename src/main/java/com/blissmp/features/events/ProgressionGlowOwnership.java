package com.blissmp.features.events;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Tracks the global glow flag set by progression, without claiming pre-existing glow. */
final class ProgressionGlowOwnership {
    enum Reason { OBSIDIAN, TIER_TWO_GEM }
    enum Change { NONE, ENABLE, DISABLE }
    private static final class State {
        final EnumSet<Reason> reasons = EnumSet.noneOf(Reason.class);
        boolean ownsFlag;
    }
    private final Map<UUID, State> players = new HashMap<>();

    Change update(UUID player, Reason reason, boolean active, boolean glowing, boolean otherNeedsGlow) {
        State state = players.get(player);
        if (state == null) {
            if (!active) return Change.NONE;
            state = new State();
            players.put(player, state);
        }
        if (active) state.reasons.add(reason); else state.reasons.remove(reason);
        if (state.reasons.isEmpty()) {
            players.remove(player);
            return state.ownsFlag && glowing && !otherNeedsGlow ? Change.DISABLE : Change.NONE;
        }
        if (!glowing) {
            state.ownsFlag = true;
            return Change.ENABLE;
        }
        return Change.NONE;
    }

    Change release(UUID player, boolean glowing, boolean otherNeedsGlow) {
        State state = players.remove(player);
        return state != null && state.ownsFlag && glowing && !otherNeedsGlow
                ? Change.DISABLE : Change.NONE;
    }
    void clear() { players.clear(); }
}
