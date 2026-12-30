package com.blissmp.features.events;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProgressionTabRulesTest {
    @Test void eventAndPhasePrecedence() {
        assertNull(ProgressionTabRules.color(true, true, true, true, true, true, "fire", null));
        assertEquals(0x7CDFFF, ProgressionTabRules.color(false, true, true, true, true, true, "fire", null));
        assertEquals(0xFF6B6B, ProgressionTabRules.color(false, true, false, true, true, true, "fire", null));
        assertEquals(0xFFE55C, ProgressionTabRules.color(false, false, false, true, true, true, "fire", null));
        assertNull(ProgressionTabRules.color(false, false, false, true, false, true, "fire", null));
        assertNull(ProgressionTabRules.color(false, false, false, false, false, false, "fire", null));
    }

    @Test void gemNamesUseLeadingValidHexOrFallback() {
        assertEquals(0xFE8120, ProgressionTabRules.color(false, false, false, false, false, true, "fire", "<##FE8120>&lFire"));
        assertEquals(0x112233, ProgressionTabRules.color(false, false, false, false, false, true, "FIRE", "<#112233>Fire"));
        assertEquals(0xFF8126, ProgressionTabRules.color(false, false, false, false, false, true, "fire", "<##invalid>Fire"));
        assertNull(ProgressionTabRules.color(false, false, false, false, false, true, "unknown", "<#123456>"));
    }
    @Test void parsesLeadingLegacyColorsWithoutDecorations() {
        assertEquals(0x123AbC, ProgressionTabRules.leadingColor("&x&1&2&3&a&b&c&lGem"));
        assertEquals(0xFE8120, ProgressionTabRules.leadingColor("§x§F§E§8§1§2§0§oGem"));
        assertEquals(0xFF5555, ProgressionTabRules.leadingColor("&l&cGem"));
        assertEquals(0xFFFFFF, ProgressionTabRules.leadingColor("&4&rGem"));
        assertNull(ProgressionTabRules.leadingColor("&lGem"));
        assertNull(ProgressionTabRules.leadingColor("Gem &c"));
        assertNull(ProgressionTabRules.leadingColor("&x&1&2broken"));
    }

    @Test void respectsExternalNameOwnership() {
        var plain = net.kyori.adventure.text.Component.text("Player");
        var ours = net.kyori.adventure.text.Component.text("Player", net.kyori.adventure.text.format.NamedTextColor.GOLD);
        var external = net.kyori.adventure.text.Component.text("[VIP] Player");
        assertTrue(ProgressionTabRules.mayClaim(null, plain));
        assertTrue(ProgressionTabRules.mayClaim(plain, plain));
        assertFalse(ProgressionTabRules.mayClaim(external, plain));
        assertTrue(ProgressionTabRules.stillOwned(ours, ours));
        assertFalse(ProgressionTabRules.stillOwned(external, ours));
        assertFalse(ProgressionTabRules.stillOwned(null, ours));
    }
}
