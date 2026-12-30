package com.blissmp.features;

import java.util.Locale;

/** Command routing without taking over the existing /trade command. */
final class GemTradeCommand {
    enum Action { HELP, SEND, ACCEPT, DECLINE }
    private GemTradeCommand() {}

    static Action parse(String label, String[] args) {
        if ("gemtradeaccept".equalsIgnoreCase(label)) return Action.ACCEPT;
        if (args.length == 0) return Action.HELP;
        return switch (args[0].toLowerCase(Locale.ROOT)) {
            case "accept" -> Action.ACCEPT;
            case "decline", "deny" -> Action.DECLINE;
            default -> Action.SEND;
        };
    }
}
