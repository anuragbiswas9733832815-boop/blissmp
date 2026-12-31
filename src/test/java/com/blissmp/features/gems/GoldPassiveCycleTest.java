package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class GoldPassiveCycleTest {
    @Test void failedReturnsDoNotSkipPassivesOrOtherPlayers() {
        List<String> calls = new ArrayList<>();
        GoldPassiveCycle.run(() -> { throw new IllegalStateException(); }, () -> calls.add("passives 1"),
                (stage, ex) -> calls.add(stage));
        GoldPassiveCycle.run(() -> calls.add("returns 2"), () -> calls.add("passives 2"),
                (stage, ex) -> fail(stage));
        assertEquals(List.of("pending return", "passives 1", "returns 2", "passives 2"), calls);
    }
    @Test void individualPotionFailureDoesNotSkipOtherEffects() {
        List<String> events = new ArrayList<>();
        GoldPassiveCycle.runSteps(List.of(
                new GoldPassiveCycle.Step("fire", () -> events.add("fire")),
                new GoldPassiveCycle.Step("speed", () -> { throw new IllegalStateException(); }),
                new GoldPassiveCycle.Step("dolphin", () -> events.add("dolphin")),
                new GoldPassiveCycle.Step("flux", () -> events.add("flux"))),
                (stage, ex) -> events.add("failed " + stage));
        assertEquals(List.of("fire", "failed speed", "dolphin", "flux"), events);
    }
    @Test void passiveFailureIsReportedWithoutEscapingCycle() {
        List<String> errors = new ArrayList<>();
        GoldPassiveCycle.run(() -> {}, () -> { throw new IllegalStateException(); }, (stage, ex) -> errors.add(stage));
        assertEquals(List.of("passives"), errors);
    }
}
