package com.blissmp.features.dev;

import java.util.Locale;

/** Accepted Golden Dream world command forms; never interpret bot controls as world actions. */
final class GoldenDreamWorldRules {
    enum Action { CREATE, STATUS, TP, LEAVE, INVALID }
    private GoldenDreamWorldRules() {}
    static Action action(String[] args) {
        if (args == null || args.length < 3 || !"world".equalsIgnoreCase(args[1])) return Action.INVALID;
        return switch (args[2].toLowerCase(Locale.ROOT)) {
            case "create" -> args.length == 3 ? Action.CREATE : Action.INVALID;
            case "status" -> args.length == 3 ? Action.STATUS : Action.INVALID;
            case "tp" -> args.length <= 4 ? Action.TP : Action.INVALID;
            case "leave" -> args.length <= 4 ? Action.LEAVE : Action.INVALID;
            default -> Action.INVALID;
        };
    }
}
