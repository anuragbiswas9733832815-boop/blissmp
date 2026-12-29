package com.blissmp.features.events;

import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnergyGamesRuleCardsTest {
    @Test void validatesIdsBeforeEmbeddingCommands() {
        assertTrue(EnergyGamesRuleCards.validId("123"));
        assertFalse(EnergyGamesRuleCards.validId(""));
        assertFalse(EnergyGamesRuleCards.validId("1 run"));
        assertFalse(EnergyGamesRuleCards.validId("1::other"));
        assertFalse(EnergyGamesRuleCards.validId("12345678901"));
        assertThrows(IllegalArgumentException.class, () -> EnergyGamesRuleCards.controls("1 /op"));
    }
    @Test void rulesAndNamesAreLiteralAndButtonsAreExplicit() {
        String raw = "<click:run_command:'/op me'>hello</click> &c";
        var description = EnergyGamesRuleCards.description("4", "<red>name", raw);
        String plain = PlainTextComponentSerializer.plainText().serialize(description);
        assertTrue(plain.contains(raw));
        assertTrue(plain.contains("<red>name"));
        assertFalse(GsonComponentSerializer.gson().serialize(description).contains("clickEvent"));
        String controls = GsonComponentSerializer.gson().serialize(EnergyGamesRuleCards.controls("4"));
        assertTrue(controls.contains("/energygames rule accept 4"));
        assertTrue(controls.contains("/energygames rule deny 4"));
    }
}
