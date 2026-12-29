package com.blissmp.features.gems;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AwakenedGoldItemsTest {
    @Test void validatesHarvestedListWithoutSilentlyChangingItems() {
        assertEquals(8, AwakenedGoldItems.parseHarvests(null).size());
        assertEquals(List.of(), AwakenedGoldItems.parseHarvests("none"));
        assertEquals(List.of("fire", "life"), AwakenedGoldItems.parseHarvests("FIRE,life"));
        assertNull(AwakenedGoldItems.parseHarvests("fire,fire"));
        assertNull(AwakenedGoldItems.parseHarvests("fire,"));
        assertNull(AwakenedGoldItems.parseHarvests("gold"));
    }
}
