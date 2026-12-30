package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TraderItemRulesTest {
    @Test void onlyExactTraderInstructionLoreMatches() {
        String line = "ʟᴇғᴛ ᴄʟɪᴄᴋ ғᴏʀ ᴜʟᴛɪᴍᴀᴛᴇ ᴛʀᴀᴅɪɴɢ ᴍᴇɴᴜ";
        assertTrue(TraderItemRules.hasTraderLore(List.of("other", line)));
        assertFalse(TraderItemRules.hasTraderLore(List.of()));
        assertFalse(TraderItemRules.hasTraderLore(List.of(line + " extra")));
        assertFalse(TraderItemRules.hasTraderLore(List.of("Trader")));
    }
}
