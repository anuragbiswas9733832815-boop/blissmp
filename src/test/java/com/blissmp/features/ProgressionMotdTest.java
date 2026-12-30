package com.blissmp.features;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProgressionMotdTest {
    @Test void latestActivePhaseTakesPrecedence() {
        assertEquals(0, ProgressionMotd.phase(i -> false));
        assertEquals(1, ProgressionMotd.phase(i -> i == 1));
        assertEquals(4, ProgressionMotd.phase(i -> i == 2 || i == 4));
        assertEquals(5, ProgressionMotd.phase(i -> true));
    }

    @Test void defaultLabelsAndDetailsAreValidMiniMessage() {
        var plain = PlainTextComponentSerializer.plainText();
        for (int phase = 0; phase <= 5; phase++) {
            String label = plain.serialize(MiniMessage.miniMessage().deserialize(ProgressionMotd.defaultLabel(phase)));
            assertEquals(phase == 0 ? "Starting soon" : "Progression " + phase, label);
        }
        assertEquals("The balance will be tested", plain.serialize(MiniMessage.miniMessage().deserialize(ProgressionMotd.defaultDetail(5))));
        assertEquals(ProgressionMotd.defaultLabel(0), ProgressionMotd.defaultLabel(6));
    }
}
