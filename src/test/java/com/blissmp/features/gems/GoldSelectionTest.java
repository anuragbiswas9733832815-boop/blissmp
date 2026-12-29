package com.blissmp.features.gems;

import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class GoldSelectionTest {
    @Test void normalGoldCyclesInHarvestOrder() {
        List<String> order = List.of("fire", "life", "flux");
        assertEquals("life", GoldGemFeature.nextGoldGem(order, "fire"));
        assertEquals("fire", GoldGemFeature.nextGoldGem(order, "flux"));
        assertEquals("fire", GoldGemFeature.nextGoldGem(order, ""));
        assertEquals("fire", GoldGemFeature.nextGoldGem(order, "missing"));
        assertEquals("", GoldGemFeature.nextGoldGem(List.of(), "fire"));
    }

    @Test void selectionReplacesFieldsWithoutRebuildingOtherLore() {
        Component custom = Text.mm("&dCustom lore");
        Component harvest = Text.mm("&8harvested:fire,life");
        List<Component> original = List.of(custom, Text.mm("&8selected:fire"), harvest,
                Text.mm("&8selected:life"));
        List<Component> result = GoldSelection.lore(original, "life");
        assertEquals(custom, result.get(0));
        assertEquals(harvest, result.get(2));
        assertEquals("selected:life", Text.plain(result.get(1)));
        assertEquals("selected:life", Text.plain(result.get(3)));
        assertEquals("selected:fire", Text.plain(original.get(1)));
    }

    @Test void missingSelectionIsAppendedAndCanBeCleared() {
        assertEquals("selected:", Text.plain(GoldSelection.lore(null, "").get(0)));
        var result = GoldSelection.lore(List.of(Component.text("unchanged")), "fire");
        assertEquals("unchanged", Text.plain(result.get(0)));
        assertEquals("selected:fire", Text.plain(result.get(1)));
    }
}
