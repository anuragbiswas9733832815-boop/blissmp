package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** Updated shard reference and admin builder; no display items can be removed. */
final class GoldGemMenus implements Listener {
    private final BlissMP plugin;
    private static final class Menu implements InventoryHolder {
        final boolean builder;
        final Inventory inventory;
        final GoldMenuActionGate gate = new GoldMenuActionGate();
        final GoldBuilderState state = new GoldBuilderState();
        Menu(boolean builder) {
            this.builder = builder;
            this.inventory = Bukkit.createInventory(this, builder ? 36 : 45,
                    Text.mm(builder ? "&6&lGold Builder" : "&b&lGem Shards"));
        }
        @Override public Inventory getInventory() { return inventory; }
    }

    GoldGemMenus(BlissMP plugin) { this.plugin = plugin; }

    void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(org.bukkit.command.CommandSender sender, String label, String[] args) {
                if (sender instanceof Player player) openShards(player);
                else Text.send(sender, "&cOnly players can open the shard guide.");
                return true;
            }
        }, "gemshards");
    }

    private static ItemStack named(Material type, String name, String... lore) {
        ItemStack item = new ItemStack(type);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.mm(name));
        if (lore.length > 0) meta.lore(java.util.Arrays.stream(lore).map(Text::mm).toList());
        item.setItemMeta(meta);
        return item;
    }

    private void openShards(Player player) {
        Menu menu = new Menu(false);
        for (int i = 0; i < menu.inventory.getSize(); i++) menu.inventory.setItem(i, named(Material.GRAY_STAINED_GLASS_PANE, " "));
        for (int i = 0; i < GoldShardModels.GEMS.size(); i++) {
            String gem = GoldShardModels.GEMS.get(i);
            for (int stage = 1; stage <= 4; stage++) {
                ItemStack shard = GoldShardItems.create(gem, stage);
                menu.inventory.setItem(GoldShardModels.slot(i, stage), shard);
            }
        }
        menu.inventory.setItem(40, named(Material.BOOK, "&e&lShard Guide", "&7Each row is a stage (1-4)", "&7Harvests use stages 1-3"));
        player.openInventory(menu.inventory);
    }

    void openBuilder(Player player) {
        Menu menu = new Menu(true);
        for (int i = 0; i < menu.inventory.getSize(); i++) menu.inventory.setItem(i, named(Material.GRAY_STAINED_GLASS_PANE, " "));
        menu.inventory.setItem(29, named(Material.BARRIER, "&c&lClear all", "&7Turn every gem off"));
        menu.inventory.setItem(33, named(Material.DIAMOND, "&b&lSelect all", "&7Turn every gem on"));
        menu.inventory.setItem(35, named(Material.BOOK, "&e&lStage Viewer", "&7Browse all 256 Gold Gem stages"));
        renderBuilder(menu);
        player.openInventory(menu.inventory);
    }

    private static void renderBuilder(Menu menu) {
        List<String> selected = GoldGemFeature.goldGemHarvestList(menu.state.mask());
        for (int i = 0; i < 8; i++) {
            String gem = GoldGemFeature.goldGemHarvestList(1 << i).get(0);
            boolean enabled = (menu.state.mask() & (1 << i)) != 0;
            Object existing = Vars.getTemp(enabled ? "-gem::" + gem + "::2::10" : "-tradegui::" + gem + "2::02");
            ItemStack icon = existing instanceof ItemStack item && !item.getType().isAir()
                    ? item.clone() : named(enabled ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
                    GoldGemFeature.goldGemDisplayName(gem));
            ItemMeta meta = icon.getItemMeta();
            meta.lore(List.of(Text.mm(enabled ? "&aSelected" : "&7Not selected")));
            icon.setItemMeta(meta);
            menu.inventory.setItem(9 + i, icon);
        }
        String first = selected.isEmpty() ? "" : selected.get(0);
        menu.inventory.setItem(4, menu.state.awakened()
                ? AwakenedGoldItems.create(selected) : GoldGemFeature.buildGoldGem(selected, first));
        menu.inventory.setItem(17, named(menu.state.awakened() ? Material.GLOWSTONE_DUST : Material.GOLD_INGOT,
                menu.state.awakened() ? "&6&lAwakened preview selected" : "&6&lAwakened preview",
                menu.state.mask() == 255 ? "&7Click to toggle Awakened Gold" : "&cSelect all eight gems first",
                "&eAwakened abilities remain partial."));
        menu.inventory.setItem(31, named(Material.EMERALD, menu.state.awakened() ? "&6&lGive Awakened Gold preview"
                        : selected.isEmpty() ? "&a&lGive empty Gold Gem" : "&a&lGive Gold Gem",
                menu.state.awakened() ? "&eSome abilities are unfinished" : "&7Gives a Gold Gem with &f" + selected.size() + "&7 gem(s)"));
    }

    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!menu.builder || !(event.getWhoClicked() instanceof Player player) || !player.isOp()) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= menu.inventory.getSize()) return;
        if (!((slot >= 9 && slot <= 17) || slot == 29 || slot == 31 || slot == 33 || slot == 35)) return;
        Object token = menu.gate.begin();
        if (token == null) return;
        // Bukkit inventory views and their contents must not be changed during a click transaction.
        Bukkit.getScheduler().runTask(plugin, () -> {
            boolean valid = player.isOnline() && player.isOp()
                    && player.getOpenInventory().getTopInventory() == menu.inventory;
            if (!menu.gate.finish(token, valid)) return;
            handleBuilderAction(player, menu, slot);
        });
    }

    private void handleBuilderAction(Player player, Menu menu, int slot) {
        if (slot >= 9 && slot <= 16) {
            menu.state.toggleFragment(slot - 9);
            player.playSound(player.getLocation(), "block.amethyst_block.chime", 1f, 1.2f);
            renderBuilder(menu);
        } else if (slot == 17) {
            if (!menu.state.toggleAwakened()) Text.send(player, "&cSelect all eight gems first.");
            renderBuilder(menu);
        } else if (slot == 29 || slot == 33) {
            if (slot == 29) menu.state.clear(); else menu.state.selectAll();
            renderBuilder(menu);
        } else if (slot == 35) {
            GoldGemFeature.openGoldGemGUI(player, 1);
        } else if (slot == 31) {
            List<String> selected = GoldGemFeature.goldGemHarvestList(menu.state.mask());
            boolean awakened = menu.state.awakened();
            ItemStack gem = awakened ? AwakenedGoldItems.create(selected)
                    : GoldGemFeature.buildGoldGem(selected, selected.isEmpty() ? "" : selected.get(0));
            if (!GoldAdminGrant.give(player, gem)) return;
            player.closeInventory();
            if (awakened) Text.send(player, "<##F6C500>🔮 &aGave an Awakened Gold preview. &eSome abilities are unfinished.");
            else Text.send(player, "<##F6C500>🔮 &aGave a Gold Gem with &f" + selected.size() + "&a fragment(s).");
            player.playSound(player.getLocation(), "entity.item.pickup", 1f, 1.4f);
        }
    }

    @EventHandler public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Menu menu) menu.gate.cancel();
    }

    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }

    void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu) player.closeInventory();
        }
    }
}
