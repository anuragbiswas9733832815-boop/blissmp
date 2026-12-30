package com.blissmp.features.dev;

/** Truthful descriptions of Control Room settings whose enforcement is not ported. */
final class ControlRoomLimitStatus {
    enum Kind {
        ENCHANTMENT("Enchantment"), POTION("Potion");
        final String label;
        Kind(String label) { this.label = label; }
    }

    private ControlRoomLimitStatus() { }

    static String openNotice(Kind kind) {
        return "&e" + kind.label + " limits are stored only and are not enforced yet.";
    }

    static String savedNotice(Kind kind) {
        return "&e" + kind.label + " limit saved, but " + kind.label.toLowerCase(java.util.Locale.ROOT)
                + " limits are not enforced yet.";
    }

    static String broadcast(Kind kind, String name, String value) {
        return "&e✦ &6" + kind.label + " Limit configured (not enforced): &e"
                + name + " &7→ &f" + value;
    }
}
