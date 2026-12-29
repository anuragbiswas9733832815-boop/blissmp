package com.blissmp.features.gems;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** Pure item-state rules shared by Awakened Gold passives. */
final class AwakenedGoldRules {
    private static final Set<String> GEMS = Set.of("strength", "fire", "speed", "wealth", "flux", "astra", "life", "puff");
    private AwakenedGoldRules() { }

    static Set<String> harvests(String field) {
        if (field == null || field.isEmpty()) return Set.of();
        return Arrays.stream(field.split(",")).filter(GEMS::contains).collect(Collectors.toUnmodifiableSet());
    }

    static boolean snapReady(boolean holding, boolean selected, boolean sneaking, boolean blocked, long now, long expires) {
        return holding && !selected && !sneaking && !blocked && now >= expires;
    }

    static boolean protectInventoryMove(boolean personalCrafting, boolean current, boolean cursor,
                                        boolean hotbarOrOffhand) {
        return !personalCrafting && (current || cursor || hotbarOrOffhand);
    }

    static boolean blackFlashTriggers(boolean carries, boolean coolingDown, int roll) {
        return carries && !coolingDown && roll >= 0 && roll < 10;
    }

    static boolean phaseTriggers(boolean hasAstra, boolean alreadyPhasing, boolean selfDamage, int roll) {
        return hasAstra && !alreadyPhasing && !selfDamage && roll >= 0 && roll < 10;
    }

    static boolean ichorAcquire(String type, boolean owned, double distanceSquared) {
        return !owned && ("ENDER_PEARL".equals(type) || "WIND_CHARGE".equals(type))
                && Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= 16;
    }

    static boolean ichorKeep(boolean ownerAvailable, boolean sameWorld, double distanceSquared) {
        return ownerAvailable && sameWorld && Double.isFinite(distanceSquared)
                && distanceSquared >= 0 && distanceSquared <= 20.25;
    }

    static double conduction(double previous, boolean sameTarget, double step, double maximum) {
        if (!Double.isFinite(step) || step < 0) step = .5;
        if (!Double.isFinite(maximum) || maximum < 0) maximum = 4;
        if (!Double.isFinite(previous) || previous < 0) previous = 0;
        return sameTarget ? Math.min(maximum, previous + step) : step;
    }

    static String midas(String material, boolean hasMetadata) {
        if (hasMetadata) return null; // Do not destroy custom names, PDC, or other plugin data.
        return switch (material) {
            case "APPLE" -> "GOLDEN_APPLE";
            case "GOLDEN_APPLE" -> "ENCHANTED_GOLDEN_APPLE";
            case "CARROT" -> "GOLDEN_CARROT";
            default -> null;
        };
    }
}
