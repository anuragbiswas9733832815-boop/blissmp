package com.blissmp.features.gems;

import java.util.List;

/** Recognizes the existing Trader's plain-text instruction lore. */
final class TraderItemRules {
    private static final String TRADER_LORE = "ʟᴇғᴛ ᴄʟɪᴄᴋ ғᴏʀ ᴜʟᴛɪᴍᴀᴛᴇ ᴛʀᴀᴅɪɴɢ ᴍᴇɴᴜ";
    private TraderItemRules() {}
    static boolean hasTraderLore(List<String> lines) { return lines.contains(TRADER_LORE); }
}
