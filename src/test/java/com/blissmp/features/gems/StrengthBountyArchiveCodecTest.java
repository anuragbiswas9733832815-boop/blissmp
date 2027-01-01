package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class StrengthBountyArchiveCodecTest {
    @Test void preservesSlotsAndBinaryBytes() {
        List<byte[]> input = Arrays.asList(new byte[] {0, -1, 2}, null, new byte[] {9}, null, null);
        List<String> encoded = StrengthBountyArchiveCodec.encode(input);
        var decoded = StrengthBountyArchiveCodec.decode(encoded);
        assertEquals(5, decoded.size());
        assertArrayEquals(input.get(0), decoded.get(0));
        assertNull(decoded.get(1));
        assertArrayEquals(input.get(2), decoded.get(2));
        assertNull(decoded.get(3));
        assertNull(decoded.get(4));
    }

    @Test void rejectsMalformedAndOversizedArchives() {
        assertThrows(IllegalArgumentException.class, () -> StrengthBountyArchiveCodec.encode(List.of(new byte[] {1})));
        assertThrows(IllegalArgumentException.class, () -> StrengthBountyArchiveCodec.decode(List.of("a")));
        assertThrows(IllegalArgumentException.class, () -> StrengthBountyArchiveCodec.decode(List.of("!", "", "", "", "")));
        assertThrows(IllegalArgumentException.class, () -> StrengthBountyArchiveCodec.decode(List.of(1, "", "", "", "")));
        assertThrows(IllegalArgumentException.class, () -> StrengthBountyArchiveCodec.encode(Arrays.asList(new byte[0], null, null, null, null)));
        var oversized = new ArrayList<>(List.of("x".repeat(StrengthBountyArchiveCodec.MAX_CHARS + 1), "", "", "", ""));
        assertThrows(IllegalArgumentException.class, () -> StrengthBountyArchiveCodec.decode(oversized));
    }
}
