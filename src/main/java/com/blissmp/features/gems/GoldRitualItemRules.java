package com.blissmp.features.gems;

import java.util.Locale;

/** Pure legacy/PDC compatibility rules for the updated Gold ritual items. */
final class GoldRitualItemRules {
    private GoldRitualItemRules() { }

    static int fragmentId(boolean amethyst, String type, Integer pdcId, Integer model, String plainName) {
        boolean tagged = "WIRE_FRAGMENT".equals(type);
        String name = plainName == null ? "" : plainName.toLowerCase(Locale.ROOT);
        boolean modelMatch = amethyst && model != null && model >= 708 && model <= 714;
        boolean nameMatch = name.contains("wire fragment") || name.contains("ᴡɪʀᴇ ғʀᴀɢᴍᴇɴᴛ");
        if (!tagged && !modelMatch && !nameMatch) return -1;
        if (pdcId != null) return pdcId;
        return model != null && model >= 708 && model <= 714 ? model - 707 : -1;
    }

    static boolean core(String type, Integer model, String plainName) {
        if ("FRAGMENT_CORE".equals(type)) return true;
        if (model != null && (model == 720 || model == 721 || model == 1001)) return true;
        String name = plainName == null ? "" : plainName.toLowerCase(Locale.ROOT);
        return name.contains("ʀᴇꜱᴛᴏʀᴀᴛɪᴏɴ ᴄᴏʀᴇ") || name.contains("fragment core");
    }

    static boolean allSeven(Iterable<Integer> ids) {
        int mask = 0;
        for (Integer id : ids) if (id != null && id >= 1 && id <= 7) mask |= 1 << (id - 1);
        return mask == 127;
    }
}
