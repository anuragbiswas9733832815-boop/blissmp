package com.blissmp.features.events;

import java.util.Arrays;
import java.util.Locale;

/** Normalizes updated event command aliases without changing legacy forms. */
final class EnergyGamesCommandRules {
    private EnergyGamesCommandRules() { }

    static String[] normalize(String[] args) {
        if (args.length == 0) return args;
        String first = args[0].toLowerCase(Locale.ROOT);
        if (!first.equals("event") && !first.equals("subevent") && !first.equals("sub-event")) return args;
        String[] result = args.length > 1 ? Arrays.copyOfRange(args, 1, args.length) : new String[] {""};
        String event = result[0].toLowerCase(Locale.ROOT);
        if (event.equals("double")) result[0] = "double-energy";
        else if (!event.equals("glowing") && !event.equals("double-energy") && !event.equals("silence")) result[0] = "";
        return result;
    }
}
