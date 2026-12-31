package com.blissmp.features.gems;

import java.util.function.BiConsumer;

/** Isolates pending returns and passive processing for each player. */
final class GoldPassiveCycle {
    private GoldPassiveCycle() { }

    static void run(Runnable returns, Runnable passives, BiConsumer<String, RuntimeException> failure) {
        try { returns.run(); }
        catch (RuntimeException ex) { failure.accept("pending return", ex); }
        try { passives.run(); }
        catch (RuntimeException ex) { failure.accept("passives", ex); }
    }
}
