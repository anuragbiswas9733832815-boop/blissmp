package com.blissmp.features.gems;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.title.Title;

import java.time.Duration;

/** Resource-pack fullscreen overlays for Awakened Gold abilities. */
final class AwakenedGoldVisuals {
    private AwakenedGoldVisuals() { }

    static Title snapFlash() {
        Component flash = Component.text("").font(Key.key("skyboxes", "fullscreen_front"))
                .color(TextColor.color(16111502));
        return Title.title(flash, Component.empty(),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(250), Duration.ofMillis(900)));
    }
}
