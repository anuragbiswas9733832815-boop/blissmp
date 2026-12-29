package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class GoldTraderRulesTest {
    @Test void onlyValidDistinctPartialHarvestsAreAccepted() {
        assertEquals(List.of("life", "fire"), GoldTraderRules.parse("life,fire"));
        for (String invalid : List.of("", "fire,fire", "fire,unknown", "fire,", String.join(",", GoldTraderRules.POOL))) {
            assertTrue(GoldTraderRules.parse(invalid).isEmpty(), invalid);
        }
    }
    @Test void replacingFieldsPreservesOtherLore() {
        Component custom = Component.text("Custom server lore");
        var result = GoldTrader.fields(List.of(custom, Text.mm("&8harvested:fire"), Text.mm("&8selected:fire")),
                List.of("life", "speed"), "speed");
        assertEquals(custom, result.get(0));
        assertEquals("harvested:life,speed", Text.plain(result.get(1)));
        assertEquals("selected:speed", Text.plain(result.get(2)));
    }
    @Test void randomRerollsKeepCountAndNeverDuplicate() {
        for (int count = 1; count <= 7; count++) {
            var result = GoldTraderRules.roll(count, new Random(count));
            assertEquals(count, result.size());
            assertEquals(count, new HashSet<>(result).size());
            assertTrue(GoldTraderRules.POOL.containsAll(result));
        }
        assertThrows(IllegalArgumentException.class, () -> GoldTraderRules.roll(8, new Random()));
    }
}
