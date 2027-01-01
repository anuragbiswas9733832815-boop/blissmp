package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AwakenedSnapBatchTest {
    @Test void targetFailureDoesNotBlockLaterTargets() {
        List<Integer> applied = new ArrayList<>();
        List<RuntimeException> failures = new ArrayList<>();
        AwakenedSnapBatch.each(List.of(1, 2, 3), id -> {
            if (id == 2) throw new IllegalStateException("target");
            applied.add(id);
        }, failures::add);
        assertEquals(List.of(1, 3), applied);
        assertEquals(1, failures.size());
    }
    @Test void failingOneFragmentEffectDoesNotSkipOtherEffects() {
        List<String> applied = new ArrayList<>();
        List<RuntimeException> failures = new ArrayList<>();
        List<Runnable> effects = List.of(() -> applied.add("fire"),
                () -> { throw new IllegalStateException("speed"); },
                () -> applied.add("strength"), () -> applied.add("flux"));
        AwakenedSnapBatch.each(effects, Runnable::run, failures::add);
        assertEquals(List.of("fire", "strength", "flux"), applied);
        assertEquals(1, failures.size());
    }
    @Test void snapDustFailureDoesNotSuppressItsEndRodCue() {
        List<String> applied = new ArrayList<>();
        List<RuntimeException> failures = new ArrayList<>();
        AwakenedSnapBatch.each(List.<Runnable>of(
                () -> { throw new IllegalStateException("dust"); },
                () -> applied.add("end rod")), Runnable::run, failures::add);
        assertEquals(List.of("end rod"), applied);
        assertEquals(1, failures.size());
    }
    @Test void ichorSoundFailureDoesNotPreventDustOrUndoAcquisition() {
        List<String> actions = new ArrayList<>();
        List<RuntimeException> failures = new ArrayList<>();
        actions.add("acquired");
        AwakenedSnapBatch.each(List.<Runnable>of(
                () -> { throw new IllegalStateException("sound"); },
                () -> actions.add("dust")), Runnable::run, failures::add);
        assertEquals(List.of("acquired", "dust"), actions);
        assertEquals(1, failures.size());
    }
    @Test void wrathDetonationEffectsContinueAfterAnIndividualFailure() {
        List<String> effects = new ArrayList<>();
        List<RuntimeException> failures = new ArrayList<>();
        AwakenedSnapBatch.each(List.<Runnable>of(
                () -> { throw new IllegalStateException("sonic boom"); },
                () -> effects.add("bell"), () -> effects.add("firework"),
                () -> effects.add("end rods"), () -> effects.add("wax")),
                Runnable::run, failures::add);
        assertEquals(List.of("bell", "firework", "end rods", "wax"), effects);
        assertEquals(1, failures.size());
    }
    @Test void failedReadyNoticeDoesNotPreventOtherAbilitiesOrPlayers() {
        List<String> notices = new ArrayList<>();
        List<RuntimeException> errors = new ArrayList<>();
        AwakenedSnapBatch.each(List.of("one", "two"), player ->
                AwakenedSnapBatch.each(List.<Runnable>of(
                        () -> { if (player.equals("one")) throw new IllegalStateException("notice");
                                notices.add(player + " snap"); },
                        () -> notices.add(player + " wrath")), Runnable::run, errors::add), errors::add);
        assertEquals(List.of("one wrath", "two snap", "two wrath"), notices);
        assertEquals(1, errors.size());
    }
    @Test void separateVisualAndMessagePassesCannotUndoGameplay() {
        List<Integer> marked = new ArrayList<>(), messaged = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        AwakenedSnapBatch.each(List.of(1, 2), marked::add, ex -> errors.add("mark"));
        AwakenedSnapBatch.each(marked, id -> { if (id == 1) throw new IllegalStateException("visual"); }, ex -> errors.add("visual"));
        AwakenedSnapBatch.each(marked, messaged::add, ex -> errors.add("message"));
        assertEquals(List.of(1, 2), marked);
        assertEquals(List.of(1, 2), messaged);
        assertEquals(List.of("visual"), errors);
    }
}
