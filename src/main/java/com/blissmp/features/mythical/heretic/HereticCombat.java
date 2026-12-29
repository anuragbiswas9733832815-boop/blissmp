package com.blissmp.features.mythical.heretic;

import org.bukkit.Location;

/** Pure calculations for the updated Heretic combat passives. */
final class HereticCombat {
    private HereticCombat() { }

    static double segmentHitDist(Location segStart,
                                         double dx, double dy, double dz, double lenSq,
                                         Location point,
                                         double hitRadius, double verticalRadius) {
        double t = 0.0;
        if (lenSq > 0.000001) {
            double px = point.getX() - segStart.getX();
            double py = point.getY() - segStart.getY();
            double pz = point.getZ() - segStart.getZ();
            t = (px * dx + py * dy + pz * dz) / lenSq;
            if (t < 0.0) {
                t = 0.0;
            } else if (t > 1.0) {
                t = 1.0;
            }
        }
        double sx = segStart.getX() + dx * t;
        double sy = segStart.getY() + dy * t;
        double sz = segStart.getZ() + dz * t;
        double hDx = point.getX() - sx;
        double hDz = point.getZ() - sz;
        double hDist = Math.sqrt(hDx * hDx + hDz * hDz);
        double vDist = Math.abs(point.getY() - sy);
        return (hDist <= hitRadius && vDist <= verticalRadius) ? hDist : 999999.0;
    }

    static int linkSteps(double distance) {
        return Math.max(2, Math.min(28, (int) Math.round(distance * 3.5)));
    }

    static double puddleProgress(int age) {
        int cycle = Math.floorMod(age, 64);
        if (cycle <= 16) return cycle / 16.0;
        if (cycle <= 32) return (32 - cycle) / 16.0;
        if (cycle <= 48) return (cycle - 32) / 16.0;
        return (64 - cycle) / 16.0;
    }

    static boolean launchThrowAt(int age) {
        return age >= 0 && age < 300 && age % 20 == 0;
    }

    static double throwProgress(int frame) {
        return Math.max(0.0, Math.min(1.0, (frame - 1.0) / 5.0));
    }

    static double hardeningCap(int roll) {
        return roll <= 60 ? 12.0 : 14.0;
    }

    static double damageMultiplier(boolean bleeding, boolean groundCrit) {
        return (bleeding ? 2.0 : 1.0) * (groundCrit ? 1.5 : 1.0);
    }
}
