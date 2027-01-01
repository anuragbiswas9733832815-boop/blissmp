package com.blissmp.features.gems.speed;

final class SpeedStormCloudRules {
    static final int LIMIT = 64;
    private SpeedStormCloudRules() { }
    static boolean capacity(int active) { return active >= 0 && active < LIMIT; }
    static boolean continueCloud(boolean online, boolean alive, boolean sameWorld, boolean loaded) {
        return online && alive && sameWorld && loaded;
    }
}
