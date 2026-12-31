package com.blissmp.features.gems;

/** Choose a recovery hint without treating an unset arrival as a loaded world. */
final class AwakeningArrivalRules {
    enum State { WORLD_UNLOADED, ARRIVAL_UNSET, ARRIVAL_WRONG_WORLD, ARRIVAL_UNSAFE, READY }
    private AwakeningArrivalRules() {}
    static boolean seedArrival(boolean matchesConfiguredWorld, boolean hasSavedValue, boolean manual) {
        return matchesConfiguredWorld && !hasSavedValue && !manual;
    }
    static boolean updateBuiltArrival(boolean hasSavedValue, boolean sameWorld, boolean manual) {
        return !manual && (!hasSavedValue || sameWorld);
    }
    static boolean useBuiltWorld(String configured, String builtWorld) {
        return builtWorld != null && !builtWorld.isBlank()
                && (configured == null || configured.isBlank() || configured.equals(builtWorld));
    }
    static State state(boolean worldLoaded, boolean arrivalPresent, boolean sameWorld, boolean safe) {
        if (!worldLoaded) return State.WORLD_UNLOADED;
        if (!arrivalPresent) return State.ARRIVAL_UNSET;
        if (!sameWorld) return State.ARRIVAL_WRONG_WORLD;
        return safe ? State.READY : State.ARRIVAL_UNSAFE;
    }
}
