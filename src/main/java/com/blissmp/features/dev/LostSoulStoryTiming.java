package com.blissmp.features.dev;

import java.time.Duration;

/** Updated Lost Souls story uses 504 frames and title durations in ticks. */
final class LostSoulStoryTiming {
    static final int SONG_FRAMES = 504;
    static final Duration INTRO_STAY = Duration.ofMillis(20L * 50);
    static final Duration LINE_STAY = Duration.ofMillis(600L * 50);

    private LostSoulStoryTiming() { }

    static boolean finished(int elapsedFrame) { return elapsedFrame >= SONG_FRAMES - 1; }
}
