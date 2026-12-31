package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Admin preview item, compatible with the updated script's CMD and lore fields. */
final class AwakenedGoldItems {
    private static final List<String> ALL = List.of("strength", "fire", "speed", "wealth", "flux", "astra", "life", "puff");
    private final BlissMP plugin;

    AwakenedGoldItems(BlissMP plugin) { this.plugin = plugin; }

    static List<String> parseHarvests(String input) {
        if (input == null) return ALL;
        if (input.equalsIgnoreCase("none")) return List.of();
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String part : input.split(",", -1)) {
            String gem = part.strip().toLowerCase(Locale.ROOT);
            if (!ALL.contains(gem) || !result.add(gem)) return null;
        }
        return List.copyOf(result);
    }

    static ItemStack create(List<String> harvested) {
        ItemStack item = new ItemStack(Material.PRISMARINE_CRYSTALS);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.mm("<##F1AF48>&lɢᴏʟᴅ&r <##FFD998>ɢᴇᴍ"));
        List<Component> lore = new ArrayList<>();
        for (String line : List.of("&f&lᴛʜᴇ ᴘɪɴɴᴀᴄʟᴇ ᴏꜰ ʙʟɪꜱꜱ", "<##E7D38F>(Awakened)", "",
                "<##FFC23A>🔮 <##FFECB9>ᴘᴀꜱꜱɪᴠᴇꜱ", "&7- <##FFECB9>ɪᴄʜᴏʀ", "&7- <##FFECB9>ᴍɪᴅᴀꜱ ᴛᴏᴜᴄʜ",
                "&7- <##FFECB9>ᴘʀᴏᴘʜᴇᴄʏ", "", "<##FFC23A>🔮 <##FF8057>ᴀʙɪʟɪᴛʏ",
                "&7- <##F89E3B>ɢɪʟᴅᴇᴅ ᴡʀᴀᴛʜ", "", "<##FFC23A>🔮 <##F6A849>ᴘᴏᴡᴇʀꜱ",
                "&7- &f <##F7E38A>ꜱɴᴀᴘ", "&7- <##F7E38A>ɢᴏʟᴅᴇɴ ᴅʀɪʟʟ",
                "&7- &f <##F7E38A>ᴘʀᴏᴘʜᴇᴛ'ꜱ ʟᴀᴅᴅᴇʀ", "", "&7- <##F6A849>ɢɪʟᴅᴇᴅ ʙʟɪᴛᴢ",
                "&7- &f <##F6A849>ʀᴀʏʟᴇʀ", "&7- <##F6A849>ɢɪʟᴅᴇᴅ ᴠɪᴏʟᴀ",
                "&7- &f <##F6A849>ᴍᴀʀᴋ ᴏꜰ ᴛʜᴇ ʙᴇᴀꜱᴛ", "", "&ePreview: Snap, Wrath and Rayler are partial; other powers are unfinished.")) {
            lore.add(Text.mm(line));
        }
        String names = harvested.isEmpty() ? "&7ɴᴏɴᴇ" : harvested.stream()
                .map(GoldGemFeature::goldGemDisplayName).collect(java.util.stream.Collectors.joining("&7, "));
        lore.add(Text.mm("<##F6A849>ʜᴀʀᴠᴇꜱᴛᴇᴅ: " + names));
        lore.add(Text.mm("&8agh:" + String.join(",", harvested)));
        lore.add(Text.mm("&8selected:"));
        meta.lore(lore);
        Bliss.setCustomModelData(meta, 4256);
        item.setItemMeta(meta);
        return item;
    }

    void register() {
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (args.length > 2) { Text.send(sender, "&cUsage: /" + label + " [player] [gem,gem,...|none]"); return true; }
                Player target = args.length == 0 && sender instanceof Player p ? p : args.length > 0 ? Bukkit.getPlayerExact(args[0]) : null;
                if (target == null) { Text.send(sender, "&cSpecify an online player."); return true; }
                List<String> harvested = parseHarvests(args.length == 2 ? args[1] : null);
                if (harvested == null) { Text.send(sender, "&cInvalid or duplicate gem. Use comma-separated gem names or none."); return true; }
                GoldAdminGrant.Result result = GoldAdminGrant.giveResult(target, create(harvested));
                if (result != GoldAdminGrant.Result.DELIVERED) {
                    if (!sender.equals(target)) Text.send(sender, GoldAdminGrant.failureForSender(result));
                    return true;
                }
                Text.send(sender, "&6Gave " + target.getName() + " an Awakened Gold preview. Some passives, Snap, Wrath and Rayler work; other powers are unfinished.");
                return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) return List.of();
                if (args.length == 1) return CommandManager.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[0]);
                if (args.length == 2) return CommandManager.filter(List.of("none", String.join(",", ALL)), args[1]);
                return List.of();
            }
        }, "awakenedgold");
    }
}
