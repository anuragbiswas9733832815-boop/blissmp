package com.blissmp.features.events;

import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnergyGamesArmorDiagnosticsTest {
    private static String text(net.kyori.adventure.text.Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }
    @Test void tagsAreLiteralAndBounded() {
        String raw = "<click:run_command:'/op me'>test</click>";
        var result = EnergyGamesArmorDiagnostics.leggingsTag(raw);
        assertTrue(text(result).contains(raw));
        assertFalse(GsonComponentSerializer.gson().serialize(result).contains("clickEvent"));
        assertEquals("Leggings tag: none", text(EnergyGamesArmorDiagnostics.leggingsTag("")));
        assertTrue(text(EnergyGamesArmorDiagnostics.leggingsTag("a".repeat(200))).length() < 100);
    }
    @Test void describesInactiveFiniteAndInfiniteEffects() {
        assertEquals("Weaving is not active.", text(EnergyGamesArmorDiagnostics.weaving(false, false, 0, 0)));
        assertEquals("Weaving active: amplifier 1, 30 ticks remaining.", text(EnergyGamesArmorDiagnostics.weaving(true, false, 1, 30)));
        assertEquals("Weaving active: amplifier 0, infinite.", text(EnergyGamesArmorDiagnostics.weaving(true, true, 0, -1)));
    }
}
