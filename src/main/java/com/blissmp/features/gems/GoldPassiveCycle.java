package com.blissmp.features.gems;

import java.util.function.BiConsumer;

/** Isolates pending returns and passive processing for each player. */
final class GoldPassiveCycle {
    record Step(String name, Runnable action) { }
    private GoldPassiveCycle() { }

    static void runSteps(Iterable<Step> steps, BiConsumer<String, RuntimeException> failure) {
        for (Step step : steps) {
            try { step.action().run(); }
            catch (RuntimeException ex) { failure.accept(step.name(), ex); }
        }
    }

    static void run(Runnable returns, Runnable passives, BiConsumer<String, RuntimeException> failure) {
        try { returns.run(); }
        catch (RuntimeException ex) { failure.accept("pending return", ex); }
        try { passives.run(); }
        catch (RuntimeException ex) { failure.accept("passives", ex); }
    }
}
