package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/** Item identity and operator item-giving commands for the Gold ritual. */
final class GoldRitualItems {
    private static final NamespacedKey TYPE = new NamespacedKey("goldgem_ritual", "ritual_item_type");
    private static final NamespacedKey FRAGMENT = new NamespacedKey("goldgem_ritual", "wire_fragment_id");
    private final BlissMP plugin;

    GoldRitualItems(BlissMP plugin) { this.plugin = plugin; }

    void register() {
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.hasPermission("ritual.admin")) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (!(sender instanceof Player player)) { Text.send(sender, "&cOnly players can receive ritual items."); return true; }
                if (args.length > 1) { Text.send(sender, "&cUsage: /" + label + " [1-7|all]"); return true; }
                GoldRitualDeliveryReport report = new GoldRitualDeliveryReport();
                if (args.length == 0 || args[0].equalsIgnoreCase("all")) {
                    for (int id = 1; id <= 7; id++) report.record(id, give(player, fragment(id)));
                } else {
                    int id;
                    try { id = Integer.parseInt(args[0]); }
                    catch (NumberFormatException ex) { Text.send(sender, "&cUsage: /" + label + " [1-7|all]"); return true; }
                    if (id < 1 || id > 7) { Text.send(sender, "&cFragment ID must be 1 through 7."); return true; }
                    report.record(id, give(player, fragment(id)));
                }
                if (report.complete()) Text.send(sender, "&6Wire fragment(s) given or dropped nearby.");
                else Text.send(sender, "&cCould not confirm delivery of fragment IDs " + report.unconfirmed()
                        + ". Check your inventory and nearby drops before retrying each ID.");
                return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                return args.length == 1 ? CommandManager.filter(List.of("all", "1", "2", "3", "4", "5", "6", "7"), args[0]) : List.of();
            }
        }, "wirefragments", "goldgem_ritual:wirefragments");
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.hasPermission("ritual.admin")) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (!(sender instanceof Player player)) { Text.send(sender, "&cOnly players can receive ritual items."); return true; }
                if (args.length > 0) { Text.send(sender, "&cUsage: /" + label); return true; }
                if (give(player, core())) Text.send(sender, "&6Fragment Core given or dropped nearby.");
                else Text.send(sender, "&cCould not confirm delivery. Check your inventory and nearby drops before retrying.");
                return true;
            }
        }, "fragmentcore", "goldgem_ritual:fragmentcore");
    }

    private boolean give(Player player, ItemStack item) {
        try {
            for (ItemStack left : player.getInventory().addItem(item).values()) {
                Item dropped = player.getWorld().dropItemNaturally(player.getLocation(), left);
                if (dropped == null || !dropped.isValid() || dropped.isDead()) return false;
            }
            return true;
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not confirm Gold ritual item delivery: " + ex.getMessage());
            return false;
        }
    }

    static ItemStack fragment(int id) {
        if (id < 1 || id > 7) throw new IllegalArgumentException("fragment ID must be 1-7");
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta meta = item.getItemMeta();
        Bliss.setCustomModelData(meta, GoldRitualModels.fragment(id));
        meta.displayName(Text.mm("<##F7B43D>&lᴡɪʀᴇ ғʀᴀɢᴍᴇɴᴛ"));
        meta.lore(List.of(Text.mm("<##FFD773>A fragment with unspoken potential")));
        meta.getPersistentDataContainer().set(TYPE, PersistentDataType.STRING, "WIRE_FRAGMENT");
        meta.getPersistentDataContainer().set(FRAGMENT, PersistentDataType.INTEGER, id);
        item.setItemMeta(meta);
        return item;
    }

    /** Display-only Gold frame models, not a usable Gold Gem. */
    static ItemStack frame(int stage) {
        if (stage < 0 || stage > 7) throw new IllegalArgumentException("frame stage must be 0-7");
        ItemStack item = new ItemStack(Material.PRISMARINE_SHARD);
        ItemMeta meta = item.getItemMeta();
        Bliss.setCustomModelData(meta, GoldRitualModels.frame(stage));
        meta.displayName(Text.mm("&6Gold Gem Frame &e[" + stage + "/7]"));
        item.setItemMeta(meta);
        return item;
    }

    /** Display-only receptacle model used before the harvested gem is shown. */
    static ItemStack receptacle() {
        ItemStack item = new ItemStack(Material.PRISMARINE_CRYSTALS);
        ItemMeta meta = item.getItemMeta();
        Bliss.setCustomModelData(meta, GoldRitualModels.RECEPTACLE);
        meta.displayName(Text.mm("&6Gold Gem (Receptacle)"));
        item.setItemMeta(meta);
        return item;
    }

    static ItemStack shard(String gem, int stage) {
        ItemStack item = GoldShardItems.create(gem, stage);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(TYPE, PersistentDataType.STRING, "GEM_SHARD");
        meta.getPersistentDataContainer().set(new NamespacedKey("goldgem_ritual", "gem_type"),
                PersistentDataType.STRING, gem.toUpperCase(java.util.Locale.ROOT));
        item.setItemMeta(meta);
        return item;
    }

    static ItemStack core() { return core(GoldRitualModels.CORE); }

    static ItemStack core(int model) {
        ItemStack item = new ItemStack(Material.PRISMARINE_SHARD);
        ItemMeta meta = item.getItemMeta();
        Bliss.setCustomModelData(meta, model);
        meta.displayName(Text.mm("<##F7B43D>&lғʀᴀɢᴍᴇɴᴛ ᴄᴏʀᴇ"));
        meta.lore(List.of(Text.mm("<##F4E8BD>A centerpiece of divine masterpiece")));
        meta.setEnchantmentGlintOverride(false);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(TYPE, PersistentDataType.STRING, "FRAGMENT_CORE");
        item.setItemMeta(meta);
        return item;
    }

    static int fragmentId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return -1;
        ItemMeta meta = item.getItemMeta();
        return GoldRitualItemRules.fragmentId(item.getType() == Material.AMETHYST_SHARD,
                meta.getPersistentDataContainer().get(TYPE, PersistentDataType.STRING),
                meta.getPersistentDataContainer().get(FRAGMENT, PersistentDataType.INTEGER),
                Bliss.getExactCustomModelData(meta), meta.displayName() == null ? "" : Text.plain(meta.displayName()));
    }

    static boolean isCore(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return GoldRitualItemRules.core(meta.getPersistentDataContainer().get(TYPE, PersistentDataType.STRING),
                Bliss.getExactCustomModelData(meta), meta.displayName() == null ? "" : Text.plain(meta.displayName()));
    }

    static boolean hasAllFragments(Iterable<ItemStack> items) {
        List<Integer> ids = new ArrayList<>();
        for (ItemStack item : items) ids.add(fragmentId(item));
        return GoldRitualItemRules.allSeven(ids);
    }
}
