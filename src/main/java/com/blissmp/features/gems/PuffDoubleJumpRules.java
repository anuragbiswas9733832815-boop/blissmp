package com.blissmp.features.gems;

import org.bukkit.util.Vector;

/** Updated Puff gem jump strength and launch vector. */
final class PuffDoubleJumpRules {
    private PuffDoubleJumpRules() { }

    static Double strength(int energy) {
        return switch (energy) {
            case 1 -> 0.4;
            case 2 -> 0.5;
            case 3 -> 0.6;
            case 4 -> 0.7;
            default -> energy > 4 ? 1.0 : null;
        };
    }

    static boolean shouldRecheckJump(boolean online, boolean alive, boolean sameWorld) {
        return online && alive && sameWorld;
    }

    static boolean expired(long armedAt, long now) {
        return now >= armedAt && now - armedAt > 3_000L;
    }

    static boolean endTrail(boolean online, boolean onGround, int ticks) {
        return !online || onGround || ticks >= 40;
    }

    static Vector velocity(Vector look, double power, boolean gliding) {
        if (gliding) return new Vector(look.getX() * 1.9, look.getY() * 1.3 + 0.18, look.getZ() * 1.9);
        return new Vector(look.getX(), power, look.getZ());
    }
}
