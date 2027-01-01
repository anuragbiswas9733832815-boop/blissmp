package com.blissmp.features.gems;

import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashSet;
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

    static long cooldownSeconds(long now, long deadline) {
        if (deadline <= now) return 0;
        long difference = deadline - now;
        if (difference < 0) return Long.MAX_VALUE / 1000;
        return difference / 1000 + (difference % 1000 == 0 ? 0 : 1);
    }

    static String cooldownText(long now, long deadline) {
        long seconds = cooldownSeconds(now, deadline);
        if (seconds <= 0) return "&aReady!";
        if (seconds >= 60) return "<##FFE9B0>" + (seconds / 60) + "m " + (seconds % 60) + "s";
        return "<##FFE9B0>" + seconds + "s";
    }

    /** Cycle in the source order: both movesets, followed by harvested fragments. */
    static String nextSelection(String field, String selected, int currentSet) {
        LinkedHashSet<String> choices = new LinkedHashSet<>(List.of("goldgem1", "goldgem2"));
        if (field != null) {
            for (String gem : field.split(",")) if (GEMS.contains(gem)) choices.add(gem);
        }
        List<String> ordered = List.copyOf(choices);
        String current = selected == null || selected.isEmpty() ? "goldgem" + (currentSet == 2 ? 2 : 1) : selected;
        int index = ordered.indexOf(current);
        return ordered.get(index < 0 ? 0 : (index + 1) % ordered.size());
    }

    static boolean canSelect(String field, String target) {
        return "goldgem1".equals(target) || "goldgem2".equals(target) || harvests(field).contains(target);
    }

    static Set<String> snapGemTypes(String plainName) {
        if (plainName == null) return Set.of();
        String name = plainName.toLowerCase(java.util.Locale.ROOT);
        if (!name.contains("ɢᴇᴍ") && !name.contains("gem")) return Set.of();
        String normalized = name.replace('ꜰ', 'ғ').replace('ꜱ', 's');
        String[] labels = {"wealth", "puff", "astra", "fire", "flux", "life", "speed", "strength"};
        String[] small = {"ᴡᴇᴀʟᴛʜ", "ᴘᴜғғ", "ᴀsᴛʀᴀ", "ғɪʀᴇ", "ғʟᴜx", "ʟɪғᴇ", "sᴘᴇᴇᴅ", "sᴛʀᴇɴɢᴛʜ"};
        Set<String> result = new java.util.HashSet<>();
        for (int i = 0; i < labels.length; i++) {
            if (normalized.contains(labels[i]) || normalized.contains(small[i])) result.add(labels[i]);
        }
        return Set.copyOf(result);
    }

    /** Snap's feedback uses its own source palette and uppercase names, not the Gold item labels. */
    static String snapGemList(Set<String> types) {
        String[] names = {"wealth", "puff", "astra", "fire", "flux", "life", "speed", "strength"};
        String[] colors = {"2EE85A", "FFFFFF", "A64DFF", "FF7A1A", "3FD0FF", "FF5FA8", "FFE13A", "E0242A"};
        List<String> parts = new java.util.ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            if (types.contains(names[i])) parts.add("<##" + colors[i] + ">&l" + names[i].toUpperCase(java.util.Locale.ROOT));
        }
        return parts.isEmpty() ? "&7&lɴᴏ ɢᴇᴍꜱ" : String.join("&f, ", parts);
    }

    static boolean ladderPulse(int tick) { return tick >= 20 && tick <= 60 && tick % 20 == 0; }

    static boolean markVisualAllowed(int activeVisuals) {
        return activeVisuals >= 0 && activeVisuals < 32;
    }

    static boolean validMark(boolean alive, boolean sameWorld, long now, long expiry) {
        return alive && sameWorld && now < expiry;
    }

    static boolean targetCandidate(boolean self, boolean valid, boolean dead, boolean sameWorld) {
        return !self && valid && !dead && sameWorld;
    }

    static double raylerNext(double head) { return Math.min(36, head + 1.1); }

    static boolean raylerTarget(boolean self, boolean alive, boolean hitBefore, double distanceSquared, double radius) {
        return !self && alive && !hitBefore && Double.isFinite(distanceSquared)
                && distanceSquared >= 0 && distanceSquared <= radius * radius;
    }

    static boolean raylerKnockback(boolean beamHit, boolean confirmedDamage, boolean sameWorld) {
        return beamHit && confirmedDamage && sameWorld;
    }

    static boolean wrathTarget(boolean self, boolean alive, double distanceSquared) {
        return !self && alive && Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= 49;
    }

    static boolean snapTarget(boolean self, boolean online, boolean valid, boolean dead,
                              boolean sameWorld, double distanceSquared) {
        return !self && online && valid && !dead && sameWorld && Double.isFinite(distanceSquared)
                && distanceSquared >= 0 && distanceSquared <= 144;
    }

    static boolean snapBlocks(boolean snapped, boolean mainGem, boolean offGem) {
        return snapped && (mainGem || offGem);
    }

    static boolean cancelAwakenedMainUse(boolean awakenedMain, boolean selected) {
        return awakenedMain && !selected;
    }

    static boolean pruneOfflineCooldown(boolean online, long now, long deadline) {
        return !online && deadline <= now;
    }

    static boolean snapReady(boolean holding, boolean selected, boolean sneaking, boolean blocked, long now, long expires) {
        return holding && !selected && !sneaking && !blocked && now >= expires;
    }

    static boolean protectInventoryMove(boolean personalCrafting, boolean current, boolean cursor,
                                        boolean hotbarOrOffhand) {
        return !personalCrafting && (current || cursor || hotbarOrOffhand);
    }

    static double blackFlashDamage(double damage) {
        if (!Double.isFinite(damage) || damage < 0) return Double.NaN;
        double result = damage + 6; // Three Skript hearts.
        return Double.isFinite(result) ? result : Double.NaN;
    }

    static boolean blackFlashTriggers(boolean carries, boolean coolingDown, int roll) {
        return carries && !coolingDown && roll >= 0 && roll < 10;
    }

    static boolean blackFlashVisual(boolean active, boolean cancelled, double finalDamage,
                                    boolean sameSession, boolean sameWorld, boolean targetValid) {
        return active && !cancelled && Double.isFinite(finalDamage) && finalDamage > 0
                && sameSession && sameWorld && targetValid;
    }

    static boolean phaseTriggers(boolean hasAstra, boolean alreadyPhasing, boolean selfDamage, int roll) {
        return hasAstra && !alreadyPhasing && !selfDamage && roll >= 0 && roll < 10;
    }

    static boolean ichorOwner(boolean online, boolean valid, boolean dead, boolean carries) {
        return online && valid && !dead && carries;
    }

    static boolean ichorProjectile(boolean valid, boolean dead) { return valid && !dead; }

    static boolean ichorAcquire(String type, boolean owned, double distanceSquared) {
        return !owned && ("ENDER_PEARL".equals(type) || "WIND_CHARGE".equals(type))
                && Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= 16;
    }

    static boolean ichorKeep(boolean ownerAvailable, boolean sameWorld, double distanceSquared) {
        return ownerAvailable && sameWorld && Double.isFinite(distanceSquared)
                && distanceSquared >= 0 && distanceSquared <= 20.25;
    }

    /** Missing values use the Skript default; invalid configured values disable this bonus. */
    static double combatSetting(Object value, double fallback) {
        if (value == null) return fallback;
        if (!(value instanceof Number n)) return Double.NaN;
        double result = n.doubleValue();
        return Double.isFinite(result) && result >= 0 ? result : Double.NaN;
    }

    static double conduction(double previous, boolean sameTarget, double step, double maximum) {
        if (!Double.isFinite(step) || step < 0 || !Double.isFinite(maximum) || maximum < 0)
            return Double.NaN;
        if (!Double.isFinite(previous) || previous < 0) previous = 0;
        if (!sameTarget) return step;
        double sum = previous + step;
        return Double.isFinite(sum) ? Math.min(maximum, sum) : Double.NaN;
    }

    static boolean conductionCommit(boolean enabled, boolean cancelled, double finalDamage,
                                    boolean sameOwnerSession, boolean sameWorld, boolean unchanged) {
        return enabled && !cancelled && Double.isFinite(finalDamage) && finalDamage > 0
                && sameOwnerSession && sameWorld && unchanged;
    }

    static double conductionDamage(double damage, double stack) {
        if (!Double.isFinite(damage) || damage < 0 || !Double.isFinite(stack) || stack < 0) return Double.NaN;
        double result = damage + stack * 2; // Skript hearts to Bukkit damage points.
        return Double.isFinite(result) ? result : Double.NaN;
    }

    static boolean midasCommit(boolean sameGeneration, boolean cancelled, boolean ownerEligible,
                               boolean sameSession, boolean sameWorld, boolean dropValid, boolean exactSnapshot) {
        return sameGeneration && !cancelled && ownerEligible && sameSession && sameWorld && dropValid && exactSnapshot;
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
