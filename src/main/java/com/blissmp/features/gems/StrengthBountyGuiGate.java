package com.blissmp.features.gems;

import java.util.Objects;

/** Identity and session checks for the Bounty picker-to-deposit handoff. */
final class StrengthBountyGuiGate {
    private StrengthBountyGuiGate() { }

    static boolean matches(Object tracked, Object actual) {
        return tracked != null && actual != null && Objects.equals(tracked, actual);
    }

    static boolean open(boolean sameSession, boolean online, boolean alive, boolean pickerVisible,
                        boolean pendingCurrent, boolean targetOnline, boolean sameTarget, boolean bountyActive) {
        return sameSession && online && alive && pickerVisible && pendingCurrent
                && targetOnline && sameTarget && !bountyActive;
    }
}
