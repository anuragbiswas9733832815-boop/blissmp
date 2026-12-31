package com.blissmp.features.dev;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.BlissGemOps;
import com.blissmp.features.gems.GemInfoFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/**
 * Conversion of {@code Dev/menu.sk} — the {@code /Gems} and {@code /menu}
 * gem GUI plus its click handlers (LMB uses the gem, RMB hands out the
 * upgrade/trader/repair items, mythicals are op-only, obtain-lore items
 * dispense their template).
 *
 * <p>Notes: {@code menuGem} is shared with {@link GemInfoFeature}; the
 * {@code {-Bliss.*}/{-trader}/{-upgrader}} templates come from
 * {@code RecipesFeature}'s on-load (original {@code Main system/Recipes.sk});
 * {@code {villager.soul.N}} is stored by ItemsFeature as
 * {@code Villager.Soul.N} (Skript variable names are case-insensitive, so
 * this port reads the canonical key); {@code {-enchobi}} is set by
 * {@code progportal.sk} (not yet converted) so that slot/handler are inert
 * until then; and {@code openGoldGemGUI} belongs to {@code Gems/gold.sk} —
 * this feature exposes {@link #goldGuiHook} for it to fill in.</p>
 *
 * <p>The dead {@code tradeGem1} helper is ported byte-faithfully: its
 * {@code {_hasgem}} flag is only ever set back to {@code false}, so it always
 * hands out a random gem.</p>
 */
public final class MenuFeature implements Feature {

    /** Filled in by the gold.sk feature when it converts. */
    public static volatile BiConsumer<Player, Integer> goldGuiHook;
    private static final AtomicBoolean GOLD_HOOK_WARNED = new AtomicBoolean();
    private static final Set<Inventory> OPEN_MENUS =
            Collections.newSetFromMap(new WeakHashMap<>());

    private BlissMP plugin;
    private Listener listener;

    @Override
    public String name() {
        return "Dev/menu.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getCommands().register(new GemMenuCommand(), "gems", "menu");
        listener = new MenuListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        OPEN_MENUS.clear();
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private static void sound(Player p, String key) {
        p.playSound(net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key(key),
                net.kyori.adventure.sound.Sound.Source.MASTER, 1f, 1f));
    }

    /** {@code give X to player} from a temp template (amount as stored). */
    private static void giveTemplate(Player p, String key) {
        Object v = Vars.getTemp(key);
        if (v instanceof ItemStack template) {
            p.getInventory().addItem(template.clone());
        }
    }

    /** Resolves an item template from temp vars first, falling back to persistent vars (e.g. {@code Villager.Soul.N}). */
    private static ItemStack lookupItem(String key) {
        Object v = Vars.getTemp(key);
        if (v instanceof ItemStack item) {
            return item;
        }
        v = Vars.get(key);
        return v instanceof ItemStack item ? item : null;
    }

    /** {@code give 1 of X to player}. */
    private static void giveOne(Player p, String key) {
        ItemStack template = lookupItem(key);
        if (template != null) {
            ItemStack one = template.clone();
            one.setAmount(1);
            p.getInventory().addItem(one);
        }
    }

    private static boolean loreContains(ItemStack item, String needle) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        String plainNeedle = Text.plain(Text.mm(needle));
        for (var line : Bliss.loreOf(item)) {
            if (Text.plain(line).equals(plainNeedle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean nameContains(ItemStack item, String needle) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        return Text.plain(Bliss.itemName(item))
                .contains(Text.plain(Text.mm(needle)));
    }

    private static ItemStack slotItem(ItemStack template, String... lore) {
        if (template == null) {
            return null; // unset variable → Skript leaves the slot alone
        }
        ItemStack stack = template.clone();
        if (lore.length > 0) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) {
                meta.lore(java.util.Arrays.stream(lore).map(Text::mm).toList());
                stack.setItemMeta(meta);
            }
        }
        return stack;
    }

    private static ItemStack shard(String name, int cmd) {
        ItemStack stack = new ItemStack(Material.PRISMARINE_SHARD);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(name));
            meta.lore(List.of(Text.mm("<##ACFF82>&lᴛɪᴇʀ 1 &f| <##E9C2FF>&lᴛɪᴇʀ 2")));
            Bliss.setCustomModelData(meta, cmd);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    // ------------------------------------------------------------------
    // gemGui
    // ------------------------------------------------------------------

    public static void gemGui(Player p) {
        Inventory gui = Bukkit.createInventory(null, 54, Text.mm("<##FFD773>&lGems"));
        gui.setItem(11, shard("<##5ED7FF>&lғʟᴜx", 16));
        gui.setItem(12, shard("<##F10103>&lsᴛʀᴇɴɢᴛʜ", 10));
        gui.setItem(13, shard("<##FEFD17>&lsᴘᴇᴇᴅ", 8));
        gui.setItem(14, shard("<##EFEFEF>&lᴘᴜғғ", 6));
        gui.setItem(15, shard("<##A01FFF>&lᴀsᴛʀᴀ", 14));
        gui.setItem(21, shard("<##FE04B4>&lʟɪғᴇ", 4));
        gui.setItem(22, shard("<##0EC912>&lᴡᴇᴀʟᴛʜ", 12));
        gui.setItem(23, shard("<##FE8120>&lғɪʀᴇ", 2));

        setIfPresent(gui, 9, slotItem((ItemStack) Vars.getTemp("Bliss.Revive.3"),
                "<##96FFD9>&lᴄʟɪᴄᴋ ᴛᴏ ᴏʙᴛᴀɪɴ"));
        setIfPresent(gui, 17, slotItem((ItemStack) Vars.getTemp("trader"),
                "<##96FFD9>&lʀᴀɴᴅᴏᴍ &f| <##96FFD9>&lᴏʙᴛᴀɪɴ"));
        setIfPresent(gui, 18, slotItem((ItemStack) Vars.getTemp("Bliss.Repair.4"),
                "<##96FFD9>&lʀᴇᴘᴀɪʀ &f| <##96FFD9>&lᴏʙᴛᴀɪɴ"));
        setIfPresent(gui, 26, slotItem((ItemStack) Vars.getTemp("upgrader"),
                "<##96FFD9>&lᴜᴘɢʀᴀᴅᴇ &f| <##96FFD9>&lᴏʙᴛᴀɪɴ"));

        ItemStack fragment = new ItemStack(Material.NAUTILUS_SHELL);
        ItemMeta fragMeta = fragment.getItemMeta();
        if (fragMeta != null) {
            fragMeta.displayName(Text.mm("<##F878FF>ɢᴇᴍ &r&7ꜰʀᴀɢᴍᴇɴᴛ"));
            fragMeta.lore(List.of(Text.mm("<##96FFD9>&lᴄʟɪᴄᴋ ᴛᴏ ᴏʙᴛᴀɪɴ")));
            Bliss.setCustomModelData(fragMeta, 240);
            fragment.setItemMeta(fragMeta);
        }
        gui.setItem(27, fragment);

        setIfPresent(gui, 31, slotItem((ItemStack) Vars.getTemp("enchobi"),
                "<##FFE4AB>&lᴄʟɪᴄᴋ ᴛᴏ ᴏʙᴛᴀɪɴ"));

        ItemStack energyBottle = new ItemStack(Material.NAUTILUS_SHELL);
        ItemMeta ebMeta = energyBottle.getItemMeta();
        if (ebMeta != null) {
            ebMeta.displayName(Text.mm("<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ"));
            ebMeta.lore(List.of(Text.mm("<##96FFD9>&lᴄʟɪᴄᴋ ᴛᴏ ᴏʙᴛᴀɪɴ")));
            Bliss.setCustomModelData(ebMeta, 300);
            energyBottle.setItemMeta(ebMeta);
        }
        gui.setItem(35, energyBottle);

        setIfPresent(gui, 38, lookupItem("Villager.Soul.1"));
        setIfPresent(gui, 40, lookupItem("Villager.Soul.2"));
        setIfPresent(gui, 42, lookupItem("Villager.Soul.3"));
        setIfPresent(gui, 46, (ItemStack) Vars.getTemp("Bliss.Heretic.Gem"));
        setIfPresent(gui, 48, (ItemStack) Vars.getTemp("Bliss.Fire.Vow"));
        setIfPresent(gui, 50, (ItemStack) Vars.getTemp("Bliss.Auratus.Gem"));
        setIfPresent(gui, 52, (ItemStack) Vars.getTemp("Bliss.Gold.Full.Gem"));

        OPEN_MENUS.add(gui);
        p.openInventory(gui);
    }

    private static void setIfPresent(Inventory gui, int slot, ItemStack item) {
        if (item != null) {
            gui.setItem(slot, item.clone());
        }
    }

    // ------------------------------------------------------------------
    // SwitchTier / tradeGem1 (script functions)
    // ------------------------------------------------------------------

    private static void switchTier(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it == null || !Bliss.isGem(it)) {
                continue;
            }
            int tier = Bliss.getTier(it);
            if (tier == 1) {
                Bliss.setTier(p, 2);
            } else if (tier == 2) {
                Bliss.setTier(p, 1);
            }
            sound(p, "entity.player.levelup");
        }
    }

    @SuppressWarnings("unused")
    private static void tradeGem1(Player p, int t, int energy) {
        // {_hasgem} is only ever assigned `false` in the source, so the
        // post-loop branch always runs and always picks a random gem.
        boolean hasGem = false;
        for (ItemStack it : p.getInventory().getContents()) {
            if (!hasGem && it != null && Bliss.isGem(it)) {
                hasGem = false;
            }
        }
        if (!hasGem) {
            String gem = switch (ThreadLocalRandom.current().nextInt(1, 9)) {
                case 1 -> "strength";
                case 2 -> "speed";
                case 3 -> "fire";
                case 4 -> "life";
                case 5 -> "puff";
                case 6 -> "wealth";
                case 7 -> "astra";
                default -> "flux";
            };
            Object template = Vars.getTemp("gem::" + gem + "::" + t + "::" + energy);
            if (template instanceof ItemStack item) {
                p.getInventory().addItem(item.clone());
            }
        }
    }

    // ------------------------------------------------------------------
    // command + listeners
    // ------------------------------------------------------------------

    private final class GemMenuCommand implements CommandManager.CommandHandler {
        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            if (sender instanceof Player p) {
                gemGui(p);
            }
            return true;
        }
    }

    private static boolean hasMenuAccess(Player p) {
        return p.isOp() || p.hasPermission("op") || p.hasPermission("bliss.menu");
    }

    private final class MenuListener implements Listener {

        @EventHandler
        public void onGemsMenuClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player p)) {
                return;
            }
            Inventory top = event.getView().getTopInventory();
            if (!OPEN_MENUS.contains(top)) {
                return;
            }
            boolean alreadyCancelled = event.isCancelled();
            event.setCancelled(true);
            if (!hasMenuAccess(p)) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (listener != null && p.isOnline() && p.getOpenInventory().getTopInventory() == top) p.closeInventory();
                });
                return;
            }
            if (!GemMenuRules.activate(alreadyCancelled, top == event.getClickedInventory(), event.getClick())) {
                return;
            }
            ItemStack current = event.getCurrentItem();

            if (event.getClick().isLeftClick()) {
                if (loreContains(current, "<##96FFD9>&lʀᴀɴᴅᴏᴍ &f| <##96FFD9>&lᴏʙᴛᴀɪɴ")) {
                    BlissGemOps.randomGem(p);
                }
                if (loreContains(current, "<##96FFD9>&lᴜᴘɢʀᴀᴅᴇ &f| <##96FFD9>&lᴏʙᴛᴀɪɴ")) {
                    switchTier(p);
                }
                if (loreContains(current, "<##96FFD9>&lʀᴇᴘᴀɪʀ &f| <##96FFD9>&lᴏʙᴛᴀɪɴ")) {
                    Bliss.setEnergy(p, 5);
                    sound(p, "entity.player.levelup");
                }
                if (current != null && current.getType() == Material.PRISMARINE_SHARD) {
                    String gem = GemInfoFeature.menuGem(current);
                    if ("VowGem".equals(gem)) {
                        if (Bliss.isOpOrAdmin(p)) {
                            giveOne(p, "Bliss.Fire.Vow");
                            sound(p, "entity.player.levelup");
                        } else {
                            Text.send(p, "&cOnly operators can take this gem.");
                            sound(p, "entity.villager.no");
                        }
                    } else if (gem != null) {
                        sound(p, "entity.player.levelup");
                        giveTemplate(p, "gem::" + gem + "::1::10");
                        Vars.set("Energy::" + p.getUniqueId(), 10);
                    }
                }
            }

            if (event.getClick().isRightClick()) {
                if (loreContains(current, "<##96FFD9>&lʀᴀɴᴅᴏᴍ &f| <##96FFD9>&lᴏʙᴛᴀɪɴ")) {
                    giveOne(p, "trader");
                    sound(p, "entity.player.levelup");
                }
                if (loreContains(current, "<##96FFD9>&lᴜᴘɢʀᴀᴅᴇ &f| <##96FFD9>&lᴏʙᴛᴀɪɴ")) {
                    giveOne(p, "upgrader");
                    sound(p, "entity.player.levelup");
                }
                if (loreContains(current, "<##96FFD9>&lʀᴇᴘᴀɪʀ &f| <##96FFD9>&lᴏʙᴛᴀɪɴ")) {
                    giveOne(p, "Bliss.Repair.4");
                    sound(p, "entity.player.levelup");
                }
                if (current != null && current.getType() == Material.PRISMARINE_SHARD) {
                    String gem = GemInfoFeature.menuGem(current);
                    if ("VowGem".equals(gem)) {
                        if (Bliss.isOpOrAdmin(p)) {
                            giveOne(p, "Bliss.Fire.Vow");
                            sound(p, "entity.player.levelup");
                        } else {
                            Text.send(p, "&cOnly operators can take this gem.");
                            sound(p, "entity.villager.no");
                        }
                    } else if (gem != null) {
                        sound(p, "entity.player.levelup");
                        giveTemplate(p, "gem::" + gem + "::2::10");
                        Vars.set("Energy::" + p.getUniqueId(), 10);
                    }
                }
            }

            if (current != null && Bliss.isMythical(current)) {
                if (!Bliss.isOpOrAdmin(p)) {
                    Text.send(p, "&cOnly operators can take mythic gems.");
                    sound(p, "entity.villager.no");
                    return; // else: stop
                }
                String mythical = Bliss.getMythical(current);
                if ("heretic".equals(mythical)) {
                    giveOne(p, "Bliss.Heretic.Gem");
                    sound(p, "entity.player.levelup");
                }
                if ("gold".equals(mythical)) {
                    if (goldGuiHook != null) {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (listener != null && GemMenuRules.deferred(p.isOnline(), Bukkit.getPlayer(p.getUniqueId()) == p,
                                    hasMenuAccess(p) && Bliss.isOpOrAdmin(p),
                                    OPEN_MENUS.contains(top) && p.getOpenInventory().getTopInventory() == top)) {
                                BiConsumer<Player, Integer> hook = goldGuiHook;
                                if (hook != null) hook.accept(p, 1);
                            }
                        });
                    } else if (GOLD_HOOK_WARNED.compareAndSet(false, true)) {
                        plugin.getLogger().warning(
                                "menu.sk: openGoldGemGUI hook not registered yet "
                                        + "(Gems/gold.sk pending)");
                    }
                }
                if ("auratus".equals(mythical)) {
                    giveOne(p, "Bliss.Auratus.Gem");
                    sound(p, "entity.player.levelup");
                }
            }

            if (itemEqualsVar(current, "enchobi")) {
                giveTemplate(p, "enchobi");
                sound(p, "entity.player.levelup");
            }
            for (int i = 1; i <= 3; i++) {
                if (itemEqualsVar(current, "Villager.Soul." + i)) {
                    if (Bliss.isOpOrAdmin(p)) {
                        giveOne(p, "Villager.Soul." + i);
                        sound(p, "entity.player.levelup");
                    } else {
                        Text.send(p, "&cOnly operators can take this item.");
                        sound(p, "entity.villager.no");
                    }
                }
            }

            if (loreContains(current, "<##96FFD9>&lᴄʟɪᴄᴋ ᴛᴏ ᴏʙᴛᴀɪɴ")) {
                sound(p, "entity.player.levelup");
                if (nameContains(current, "&dRestoration &fItem")) {
                    giveOne(p, "Bliss.Revive.3");
                }
                if (nameContains(current, "<##96FFD9>&lᴇɴᴇʀɢʏ")) {
                    giveOne(p, "energyitem::none::5");
                }
                if (nameContains(current, "<##F878FF>ɢᴇᴍ &r&7ꜰʀᴀɢᴍᴇɴᴛ")) {
                    giveOne(p, "Bliss.Fragment");
                }
            }
        }

        /** Skript {@code event-item is {var}} — exact item similarity or matching type + name. */
        private boolean itemEqualsVar(ItemStack current, String key) {
            ItemStack template = lookupItem(key);
            if (template == null || current == null) {
                return false;
            }
            if (current.isSimilar(template)) {
                return true;
            }
            return current.getType() == template.getType()
                    && Text.serialize(Bliss.itemName(current))
                            .equals(Text.serialize(Bliss.itemName(template)));
        }

        @EventHandler
        public void onQuicklyGetGems(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player p)) {
                return;
            }
            if (!hasMenuAccess(p) || event.isCancelled()) {
                return;
            }
            ItemStack current = event.getCurrentItem();
            if (current == null || current.getType().isAir()) {
                return; // event-item is set → guard
            }
            if (loreContains(current, "&7quickly get gems")) {
                event.setCancelled(true);
                Inventory previous = event.getView().getTopInventory();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (listener != null && GemMenuRules.deferred(p.isOnline(), Bukkit.getPlayer(p.getUniqueId()) == p,
                            hasMenuAccess(p), p.getOpenInventory().getTopInventory() == previous)) gemGui(p);
                });
            }
        }

        @EventHandler
        public void onGemsMenuDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
            if (OPEN_MENUS.contains(event.getView().getTopInventory())) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onGemsMenuClose(InventoryCloseEvent event) {
            OPEN_MENUS.remove(event.getInventory());
        }
    }
}
