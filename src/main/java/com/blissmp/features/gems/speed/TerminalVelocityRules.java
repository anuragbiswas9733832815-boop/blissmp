package com.blissmp.features.gems.speed;

import java.util.function.Consumer;

/** Cooldowns and conservative teleport decisions for Terminal Velocity. */
final class TerminalVelocityRules {
    enum TeleportOutcome { CONFIRMED, REJECTED, UNCERTAIN }
    private TerminalVelocityRules() { }

    static long cooldownMillis(boolean directionalKeys) {
        return directionalKeys ? 33_000L : 31_000L;
    }

    static TeleportOutcome teleportOutcome(boolean accepted, boolean sameOriginWorld, double originDistanceSquared,
                                            boolean sameDestinationWorld, double destinationDistanceSquared) {
        if (accepted && sameDestinationWorld && Double.isFinite(destinationDistanceSquared)
                && destinationDistanceSquared <= .25) return TeleportOutcome.CONFIRMED;
        if (!accepted && sameOriginWorld && Double.isFinite(originDistanceSquared)
                && originDistanceSquared <= .0001) return TeleportOutcome.REJECTED;
        return TeleportOutcome.UNCERTAIN;
    }

    /** Air interactions can already be item-denied by vanilla; a newly denied item is still rejected. */
    static boolean clickAllowed(boolean block, boolean initiallyItemDenied, boolean itemDenied, boolean blockDenied) {
        if (block) return !itemDenied && !blockDenied;
        return initiallyItemDenied || !itemDenied;
    }

    static void effects(Iterable<Runnable> effects, Consumer<RuntimeException> failure) {
        for (Runnable effect : effects) {
            try { effect.run(); }
            catch (RuntimeException ex) { failure.accept(ex); }
        }
    }
}
