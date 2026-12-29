package com.blissmp.features.gems;

import java.util.Locale;

final class GoldRitualCommandRules {
    enum Action { START, DROP, DROPSTOP, STOP, STATUS, INVALID }
    private GoldRitualCommandRules() { }
    static Action parse(String text) {
        if (text == null) return Action.INVALID;
        return switch (text.toLowerCase(Locale.ROOT)) {
            case "start" -> Action.START;
            case "drop" -> Action.DROP;
            case "dropstop" -> Action.DROPSTOP;
            case "stop", "end" -> Action.STOP;
            case "status" -> Action.STATUS;
            default -> Action.INVALID;
        };
    }
}
