package com.blissmp.features.gems;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;

class AwakenedGoldVisualsTest {
    @Test void snapFlashUsesTheSourceFontColorAndTimings() {
        var title = AwakenedGoldVisuals.snapFlash();
        assertEquals(Component.text("").font(Key.key("skyboxes", "fullscreen_front"))
                .color(TextColor.color(16111502)), title.title());
        assertEquals(Component.empty(), title.subtitle());
        assertNotNull(title.times());
        assertEquals(Duration.ZERO, title.times().fadeIn());
        assertEquals(Duration.ofMillis(250), title.times().stay());
        assertEquals(Duration.ofMillis(900), title.times().fadeOut());
    }
}
