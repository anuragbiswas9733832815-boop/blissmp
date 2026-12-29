package com.blissmp.features.gems;

import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Prepares a non-destructive ordinary Gold Gem trader reroll. */
public final class GoldTrader {
    private GoldTrader() { }
    public enum Status { NONE, BLOCKED, READY }
    public record Plan(Status status, int slot, ItemStack result) { }

    public static Plan prepare(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        int selected = -1;
        // As in the source, prefer an eligible offhand item, then storage slots.
        if (eligible(player.getInventory().getItemInOffHand())) selected = 40;
        for (int i = 0; i < Math.min(36, contents.length); i++) {
            if (selected < 0 && eligible(contents[i])) selected = i;
        }
        for (ItemStack item : contents) {
            if (Bliss.isAwakenedGoldGem(item)) return new Plan(Status.BLOCKED, -1, null);
            if (item != null && Bliss.isMythical(item) && !eligible(item)) return new Plan(Status.BLOCKED, -1, null);
        }
        String uuid = player.getUniqueId().toString();
        if (Boolean.TRUE.equals(Vars.get("Mythical::" + uuid)) && Vars.isSet("Gem::" + uuid)
                && Bliss.isMythical(Vars.getItem("Gem::" + uuid))) return new Plan(Status.BLOCKED, -1, null);
        if (selected < 0) return new Plan(Status.NONE, -1, null);
        ItemStack original = player.getInventory().getItem(selected);
        List<String> old = GoldTraderRules.parse(Bliss.goldGemField(original, "harvested"));
        List<String> rolled = GoldTraderRules.roll(old.size(), ThreadLocalRandom.current());
        String selection = rolled.get(ThreadLocalRandom.current().nextInt(rolled.size()));
        ItemStack result = original.clone();
        ItemMeta meta = result.getItemMeta();
        meta.lore(fields(meta.lore(), rolled, selection));
        Bliss.setCustomModelData(meta, 4000 + GoldGemFeature.goldGemIndex(rolled));
        result.setItemMeta(meta);
        return new Plan(Status.READY, selected, result);
    }

    private static boolean eligible(ItemStack item) {
        if (item == null || item.getAmount() != 1 || !Bliss.isGoldGem(item) || Bliss.isAwakenedGoldGem(item)) return false;
        List<Component> lore = item.getItemMeta().lore();
        if (lore == null) return false;
        int harvestFields = 0;
        for (Component line : lore) {
            String plain = Text.plain(line);
            // Reject ambiguous embedded or repeated fields rather than leaving stale state behind.
            if (plain.contains("harvested:")) {
                if (!plain.startsWith("harvested:")) return false;
                harvestFields++;
            }
            if (plain.contains("selected:") && !plain.startsWith("selected:")) return false;
        }
        return harvestFields == 1 && !GoldTraderRules.parse(Bliss.goldGemField(item, "harvested")).isEmpty();
    }

    static List<Component> fields(List<Component> lore, List<String> gems, String selected) {
        List<Component> out = new ArrayList<>();
        if (lore != null) for (Component line : lore) {
            String plain = Text.plain(line);
            if (!plain.startsWith("harvested:") && !plain.startsWith("selected:")) out.add(line);
        }
        out.add(Text.mm("&8harvested:" + String.join(",", gems)));
        out.add(Text.mm("&8selected:" + selected));
        return out;
    }
}
