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

    @Test void harvestCannotTargetAwakenedOrStackedGems() {
        assertTrue(GoldSelection.harvestDestination(true, false, 1));
        assertFalse(GoldSelection.harvestDestination(true, true, 1));
        assertFalse(GoldSelection.harvestDestination(true, false, 2));
        assertFalse(GoldSelection.harvestDestination(false, false, 1));
    }

    @Test void harvestingAndDeathResetKeepUnrelatedLore() {
        Component custom = Text.mm("&dServer custom lore");
        var original = List.of(custom, Text.mm("&8harvested:fire"), Text.mm("&8selected:fire"));
        var updated = GoldSelection.harvestLore(original, List.of("fire", "life"), "fire");
        assertEquals(custom, updated.get(0));
        assertEquals("harvested:fire,life", Text.plain(updated.get(1)));
        assertEquals("selected:fire", Text.plain(updated.get(2)));
        var cleared = GoldSelection.harvestLore(updated, List.of(), "");
        assertEquals(custom, cleared.get(0));
        assertEquals("harvested:", Text.plain(cleared.get(1)));
        assertEquals("selected:", Text.plain(cleared.get(2)));
        assertEquals("harvested:fire", Text.plain(original.get(1)));
    }

    @Test void awakenedHarvestUpdatesLoreWithoutChangingSelectionOrCustomFields() {
        Component custom = Component.text("custom metadata");
        var input = List.of(custom, Text.mm("&8selected:fire"), Text.mm("&8agh:fire"));
        var output = GoldSelection.awakenedHarvestLore(input, List.of("fire", "life"));
        assertEquals(custom, output.get(0));
        assertEquals("selected:fire", Text.plain(output.get(1)));
        assertEquals("agh:fire,life", Text.plain(output.get(2)));
        assertEquals("agh:fire", Text.plain(input.get(2)));
        var legacy = GoldSelection.awakenedHarvestLore(List.of(Component.text("harvested:fire")), List.of("fire", "life"));
        assertEquals("harvested:fire", Text.plain(legacy.get(0)));
        assertEquals("agh:fire,life", Text.plain(legacy.get(1)));
    }

    @Test void missingSelectionIsAppendedAndCanBeCleared() {
        assertEquals("selected:", Text.plain(GoldSelection.lore(null, "").get(0)));
        var result = GoldSelection.lore(List.of(Component.text("unchanged")), "fire");
        assertEquals("unchanged", Text.plain(result.get(0)));
        assertEquals("selected:fire", Text.plain(result.get(1)));
    }
}
