package com.blissmp.features.gems;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Fixed five-slot binary archive format with a bounded encoded size. */
final class StrengthBountyArchiveCodec {
    static final int SLOTS = 5;
    static final int MAX_CHARS = 1_400_000;
    private StrengthBountyArchiveCodec() { }

    static List<String> encode(List<byte[]> slots) {
        if (slots == null || slots.size() != SLOTS) throw new IllegalArgumentException("expected five slots");
        List<String> result = new ArrayList<>(SLOTS);
        long total = 0;
        for (byte[] slot : slots) {
            if (slot != null && (slot.length == 0 || slot.length > MAX_CHARS * 3L / 4L))
                throw new IllegalArgumentException("invalid item encoding size");
            String value = slot == null ? "" : Base64.getEncoder().encodeToString(slot);
            total += value.length();
            if (total > MAX_CHARS) throw new IllegalArgumentException("archive too large");
            result.add(value);
        }
        return result;
    }

    static List<byte[]> decode(Object value) {
        if (!(value instanceof List<?> slots) || slots.size() != SLOTS) throw new IllegalArgumentException("invalid archive");
        List<byte[]> result = new ArrayList<>(SLOTS);
        long total = 0;
        for (Object raw : slots) {
            if (!(raw instanceof String encoded)) throw new IllegalArgumentException("invalid slot encoding");
            total += encoded.length();
            if (total > MAX_CHARS) throw new IllegalArgumentException("archive too large");
            if (encoded.isEmpty()) result.add(null);
            else {
                byte[] bytes = Base64.getDecoder().decode(encoded);
                if (bytes.length == 0) throw new IllegalArgumentException("empty item encoding");
                result.add(bytes);
            }
        }
        return result;
    }
}
