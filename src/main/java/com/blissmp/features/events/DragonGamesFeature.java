package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Conversion of {@code Events and Lore/dragon_games.sk} — the Dragon Games
 * event: {@code /DragonGames Start|End|Revive} with per-player world borders
 * centred on {@code {PedestalLoc}}, the {@code /shop} point shop, the
 * {@code /points} and {@code /Worth} admin commands, kill rewards and heart
 * drops, Extra-Heart and Player-Tracker right-click items, the Blood Moon
 * ({@code /bloodmoonstart|end}, powered zombies, midnight lock) with its
 * per-player boss bars, and the compass anti-move protections.
 *
 * <p>Skript quirks kept: the shop's glass fill skips slot 0 (its index was
 * unset on the first loop pass — slot 0 is set explicitly afterwards anyway);
 * {@code /Worth}'s confirmation message reads {@code {points}} instead of
 * {@code {worth}}; {@code {-tracker}} / {@code {-player-tracker}} are never
 * set anywhere, so slot 32 stays empty and tracker purchases give nothing;
 * the tracker picker re-opens the inventory after every player (one per
 * tick), exactly like the loop with its embedded {@code wait}.</p>
 */
public final class DragonGamesFeature implements Feature {

    private static final String[] POINTS_TAB1 =
            {"Set", "Add", "Check", "Remove"};
    private static final String[] GAMES_TAB1 =
            {"Start", "End", "Revive"};

    private Listener listener;
    private BukkitTask midnightTask;

    @Override
    public String name() {
        return "Events and Lore/dragon_games.sk";
    }

    private static final Set<Inventory> OPEN_SHOP_GUIS =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<Inventory> OPEN_TRACKER_GUIS =
            Collections.newSetFromMap(new WeakHashMap<>());

    @Override
    public void enable(BlissMP plugin) {
        listener = new GamesListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        CommandManager commands = plugin.getCommands();
        commands.register(shopHandler(), "shop", "blissgems:shop");
        commands.register(pointsHandler(), "points", "blissgems:points");
        commands.register(gamesHandler(), "dragongames", "blissgems:dragongames");
        commands.register(worthHandler(), "worth", "blissgems:worth");
        commands.register(idkHandler(), "idkdidk");

        // on load — Extra Heart template (dash-less key, template convention)
        ItemStack heart = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = heart.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm("&cExtra Heart"));
            meta.lore(List.of(Text.mm("&aRight Click to consume")));
            Bliss.setCustomModelData(meta, 16);
            heart.setItemMeta(meta);
        }
        Vars.setTemp("heart", heart);

        // every10 seconds — Blood Moon keeps every world at midnight (18000 ticks)
        midnightTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, () -> {
                    if (isTrue(Vars.get("DragonGames"))
                            && isTrue(Vars.get("BloodMoon"))) {
                        for (World world : Bukkit.getWorlds()) {
                            world.setTime(18000L);
                        }
                    }
                }, 10L * 20L, 10L * 20L);
        com.blissmp.features.BlissCoreFeature.registerDragonGamesUpdateTab(
                DragonGamesFeature::dragonGamesUpdateTab);
    }

    @Override
    public void disable() {
        com.blissmp.features.BlissCoreFeature.registerDragonGamesUpdateTab(null);
        OPEN_SHOP_GUIS.clear();
        OPEN_TRACKER_GUIS.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            hideTrackedBars(p);
        }
        if (midnightTask != null) {
            midnightTask.cancel();
            midnightTask = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    private static void hideTrackedBars(Player p) {
        String id = p.getUniqueId().toString();
        for (String key : Vars.tempChildKeys("-dg.bar::" + id + "::*")) {
            Object barObj = Vars.getTemp("-dg.bar::" + id + "::" + key);
            if (barObj instanceof BossBar bar) {
                p.hideBossBar(bar);
            }
            Vars.deleteTemp("-dg.bar::" + id + "::" + key);
        }
    }

    // ------------------------------------------------------------------
    // shared helpers
    // ------------------------------------------------------------------

    private static boolean isTrue(Object v) {
        return Boolean.TRUE.equals(v);
    }

    private static void send(Player player, String legacy) {
        player.sendMessage(Text.mm(legacy));
    }

    private static void broadcast(String legacy) {
        Component component = Text.mm(legacy);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(component);
        }
    }

    /** Skript {@code X parsed as player} — exact, then prefix match. */
    private static Player parsePlayer(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        Player exact = Bukkit.getPlayerExact(name);
        return exact != null ? exact : Bukkit.getPlayer(name);
    }

    /** Skript {@code X parsed as integer}. */
    private static Integer parseInt(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception ex) {
            return null;
        }
    }

    private static int pointsGet(UUID uuid) {
        Object v = Vars.get("points::" + uuid);
        return v instanceof Number n ? n.intValue() : 0;
    }

    private static void pointsAdd(UUID uuid, int delta) {
        Vars.set("points::" + uuid, pointsGet(uuid) + delta);
    }

    private static int intVar(String key) {
        Object v = Vars.get(key);
        return v instanceof Number n ? n.intValue() : 0;
    }

    /** Plain text of an item/inventory name (codes stripped). */
    private static String plain(Component component) {
        return component == null ? "" : Text.plain(component);
    }

    /** All lore lines flattened to plain text (codes stripped). */
    private static String plainLore(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return "";
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return "";
        }
        List<Component> lore = meta.lore();
        if (lore == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (Component line : lore) {
            out.append(Text.plain(line)).append('\n');
        }
        return out.toString();
    }

    private static String plainName(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return "";
        }
        ItemMeta meta = item.getItemMeta();
        return meta == null ? "" : plain(meta.displayName());
    }

    /** {@code remove1 of template from inventory} — by similarity. */
    private static void removeSimilar(Player player, ItemStack template) {
        if (template == null) {
            return;
        }
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack stack = contents[i];
            if (stack != null && stack.isSimilar(template)) {
                if (stack.getAmount() > 1) {
                    stack.setAmount(stack.getAmount() - 1);
                } else {
                    player.getInventory().setItem(i, null);
                }
                return;
            }
        }
    }

    private static ItemStack named(ItemStack base, String name,
                                   List<String> lore) {
        ItemStack item = base.clone();
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(name));
            if (lore != null) {
                List<Component> components = new ArrayList<>();
                for (String line : lore) {
                    components.add(Text.mm(line));
                }
                meta.lore(components);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack hideFlags(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.values());
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack splash(PotionType type) {
        ItemStack item = new ItemStack(Material.SPLASH_POTION);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof PotionMeta potionMeta) {
            potionMeta.setBasePotionType(type);
            item.setItemMeta(potionMeta);
        }
        return item;
    }

    // ------------------------------------------------------------------
    // commands
    // ------------------------------------------------------------------

    private CommandManager.CommandHandler shopHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                openShop(player);
                return true;
            }
        };
    }

    /**
     * Configurable items sold in the Dragon Games {@code /shop}. Each entry maps
     * to {@code shop.items.<configKey>.enabled} and {@code shop.items.<configKey>.price}
     * in {@code config.yml}.
     */
    public enum ShopItem {
        TOTEM_OF_UNDYING("totem_of_undying", 11, 75, "<#fc1100>", "Totem Of Undying"),
        TURTLE_MASTER("turtle_master", 12, 50, "&a", "Turtle Master"),
        COBWEBS("cobwebs", 13, 30, "&a", "64 Cobwebs"),
        GOLDEN_APPLES("golden_apples", 14, 15, "<#5DF9CF>", "64 Golden Apples"),
        STRENGTH_POTION("strength_potion", 15, 25, "&a", "Strength"),
        EXTRA_HEARTS("extra_hearts", 20, 75, "<#fc1100>", "2+ Hearts"),
        TRADERS("traders", 22, 30, "&a", "2 Traders"),
        EXPERIENCE_BOTTLES("experience_bottles", 23, 15, "<#5DF9CF>", "128 Experience Bottles"),
        SPEED_POTION("speed_potion", 24, 25, "&a", "Speed"),
        ENCHANTED_GOLDEN_APPLE("enchanted_golden_apple", 29, 75, "<#fc1100>", "Enchanted Golden Apple"),
        PLAYER_TRACKER("player_tracker", 32, 15, "<#5DF9CF>", "Player Tracker"),
        FIRE_RESISTANCE("fire_resistance", 33, 25, "&a", "Fire Resistance"),
        RESTOCK_SHULKER_BOX("restock_shulker_box", 38, 75, "<#fc1100>", "Restock Shulker Box");

        private final String configKey;
        private final int slot;
        private final int defaultPrice;
        private final String colorPrefix;
        private final String displayLabel;

        ShopItem(String configKey, int slot, int defaultPrice,
                 String colorPrefix, String displayLabel) {
            this.configKey = configKey;
            this.slot = slot;
            this.defaultPrice = defaultPrice;
            this.colorPrefix = colorPrefix;
            this.displayLabel = displayLabel;
        }

        public String configKey() {
            return configKey;
        }

        public int slot() {
            return slot;
        }

        public int defaultPrice() {
            return defaultPrice;
        }

        public String displayLabel() {
            return displayLabel;
        }

        public String formattedTitle(int price) {
            return colorPrefix + "$" + price + " | " + displayLabel;
        }

        public static ShopItem bySlot(int slot) {
            for (ShopItem item : values()) {
                if (item.slot == slot) {
                    return item;
                }
            }
            return null;
        }
    }

    public static boolean isShopEnabled(FileConfiguration cfg) {
        return cfg == null || cfg.getBoolean("shop.enabled", true);
    }

    public static boolean showDisabledShopItems(FileConfiguration cfg) {
        return cfg != null && cfg.getBoolean("shop.show-disabled-items", false);
    }

    public static boolean isShopItemEnabled(FileConfiguration cfg, String itemKey) {
        if (cfg == null || itemKey == null || itemKey.isBlank()) {
            return true;
        }
        return cfg.getBoolean("shop.items." + itemKey + ".enabled", true);
    }

    public static int shopItemPrice(FileConfiguration cfg, String itemKey, int defaultPrice) {
        if (cfg == null || itemKey == null || itemKey.isBlank()) {
            return Math.max(0, defaultPrice);
        }
        return Math.max(0, cfg.getInt("shop.items." + itemKey + ".price", defaultPrice));
    }

    public static int killReward(FileConfiguration cfg) {
        if (cfg == null) {
            return 35;
        }
        return Math.max(0, cfg.getInt("shop.kill-reward", 35));
    }

    private static FileConfiguration currentConfig() {
        BlissMP plugin = BlissMP.getInstance();
        return plugin != null ? plugin.getConfig() : null;
    }

    private static ItemStack defaultPlayerTracker() {
        return named(new ItemStack(Material.COMPASS),
                "<#5DF9CF>&lPlayer Tracker",
                List.of("&7Right Click to select a player to track",
                        "&8Lasts for 1 hours"));
    }

    private static ItemStack buildShopDisplay(ShopItem shopItem, int price) {
        String title = shopItem.formattedTitle(price);
        return switch (shopItem) {
            case TOTEM_OF_UNDYING -> named(new ItemStack(Material.TOTEM_OF_UNDYING),
                    title, List.of("", "&8&oDragon Games Only"));
            case TURTLE_MASTER -> hideFlags(named(splash(PotionType.TURTLE_MASTER),
                    title, null));
            case COBWEBS -> named(new ItemStack(Material.COBWEB),
                    title, List.of("&7Gives 64x Cobweb"));
            case GOLDEN_APPLES -> named(new ItemStack(Material.GOLDEN_APPLE),
                    title, List.of("&7Gives 64x Golden Apple"));
            case STRENGTH_POTION -> hideFlags(named(splash(PotionType.STRENGTH),
                    title, null));
            case EXTRA_HEARTS -> {
                Object templateHeart = Vars.getTemp("heart");
                ItemStack base = templateHeart instanceof ItemStack h
                        ? h.clone()
                        : new ItemStack(Material.RED_DYE);
                yield named(base, title, List.of("&7Gives 2x Extra Heart (+1 max heart each)"));
            }
            case TRADERS -> {
                Object trader = Vars.getTemp("trader");
                ItemStack base = trader instanceof ItemStack t
                        ? t.clone()
                        : new ItemStack(Material.PLAYER_HEAD);
                yield named(base, title, List.of("&7Gives 2x Trader"));
            }
            case EXPERIENCE_BOTTLES -> named(new ItemStack(Material.EXPERIENCE_BOTTLE),
                    title, List.of("&7Gives 128x Bottle o' Enchanting"));
            case SPEED_POTION -> hideFlags(named(splash(PotionType.SWIFTNESS),
                    title, null));
            case ENCHANTED_GOLDEN_APPLE -> hideFlags(named(
                    new ItemStack(Material.ENCHANTED_GOLDEN_APPLE),
                    title, null));
            case PLAYER_TRACKER -> {
                Object tracker = Vars.getTemp("tracker");
                if (!(tracker instanceof ItemStack)) {
                    tracker = Vars.getTemp("player-tracker");
                }
                ItemStack base = tracker instanceof ItemStack t
                        ? t.clone()
                        : defaultPlayerTracker();
                yield named(base, title, List.of("&7Right Click to track any online player"));
            }
            case FIRE_RESISTANCE -> hideFlags(named(splash(PotionType.FIRE_RESISTANCE),
                    title, null));
            case RESTOCK_SHULKER_BOX -> named(new ItemStack(Material.SHULKER_BOX),
                    title, null);
        };
    }

    private static ItemStack balanceIndicator(Player player, FileConfiguration cfg) {
        int balance = pointsGet(player.getUniqueId());
        int reward = killReward(cfg);
        return named(new ItemStack(Material.EMERALD),
                "&a&lYour Balance: &2$" + balance,
                List.of(
                        "&7Earn &e$" + reward + " &7per kill in Dragon Games",
                        "&7(or the player's custom &f/worth &7bounty).",
                        "&8Check anytime with &f/points check"));
    }

    private void openShop(Player player) {
        if (!isTrue(Vars.get("DragonGames"))
                || !isTrue(Vars.get("dragongames::" + player.getUniqueId()))) {
            send(player, "&cYou can only open /shop while participating in an active Dragon Games event.");
            return;
        }
        FileConfiguration cfg = currentConfig();
        if (!isShopEnabled(cfg)) {
            send(player, "&cThe Dragon Games shop is currently disabled in config.yml.");
            return;
        }
        Inventory shop = Bukkit.createInventory(null, 54, Text.mm("&7Shop"));
        ItemStack pane = named(new ItemStack(Material.GRAY_STAINED_GLASS_PANE),
                "&7 ", null);
        ItemStack pane0 = named(new ItemStack(Material.GRAY_STAINED_GLASS_PANE),
                "&7", List.of("", "&8&oDragon Game Only"));
        for (int slot = 1; slot <= 53; slot++) {
            shop.setItem(slot, pane.clone());
        }
        shop.setItem(0, pane0);
        boolean showDisabled = showDisabledShopItems(cfg);
        for (ShopItem shopItem : ShopItem.values()) {
            if (isShopItemEnabled(cfg, shopItem.configKey())) {
                int price = shopItemPrice(cfg, shopItem.configKey(), shopItem.defaultPrice());
                shop.setItem(shopItem.slot(), buildShopDisplay(shopItem, price));
            } else if (showDisabled) {
                shop.setItem(shopItem.slot(), named(new ItemStack(Material.BARRIER),
                        "&c✖ " + shopItem.displayLabel() + " &7(Disabled)",
                        List.of("&7Disabled in config.yml")));
            }
        }
        shop.setItem(49, balanceIndicator(player, cfg));
        OPEN_SHOP_GUIS.add(shop);
        player.openInventory(shop);
    }

    private CommandManager.CommandHandler pointsHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                pointsCommand(sender, args);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                String cur = args.length > 0 ? args[args.length - 1] : "";
                return switch (args.length) {
                    case 1 -> CommandManager.filter(List.of(POINTS_TAB1), cur);
                    case 2 -> switch (args[0].toLowerCase(Locale.ROOT)) {
                        case "set", "add", "remove" -> CommandManager.filter(playerNames(), cur);
                        case "check" -> Bliss.isOpOrAdmin(sender)
                                ? CommandManager.filter(playerNames(), cur) : List.of();
                        default -> List.of();
                    };
                    case 3 -> {
                        String first = args[0].toLowerCase(Locale.ROOT);
                        yield first.equals("set") || first.equals("add")
                                || first.equals("remove")
                                ? List.of("<number>") : List.of();
                    }
                    default -> List.of();
                };
            }
        };
    }

    private void pointsCommand(org.bukkit.command.CommandSender sender, String[] args) {
        if (!isTrue(Vars.get("DragonGames"))) {
            Text.send(sender, "&cDragon Games is not currently running.");
            return;
        }
        if (args.length == 0) {
            Text.send(sender, "&cUsage: /points <Set|Add|Remove|Check> [player] [amount]");
            return;
        }
        String op = args[0].toLowerCase(Locale.ROOT);
        switch (op) {
            case "set" -> {
                if (!Bliss.isOpOrAdmin(sender)) {
                    Text.send(sender, "&cOnly operators can use /points set.");
                    return;
                }
                if (args.length < 3) {
                    Text.send(sender, "&cUsage: /points Set <player> <amount>");
                    return;
                }
                Player target = Bliss.resolveOnlinePlayer(args[1]);
                Integer value = parseInt(args[2]);
                if (target == null) {
                    Text.send(sender, "&cPlayer &f" + args[1] + " &cis not online.");
                    return;
                }
                if (value == null) {
                    Text.send(sender, "&cAmount must be a whole number.");
                    return;
                }
                Vars.set("points::" + target.getUniqueId(), value);
                Text.send(sender, "&aSet &f" + target.getName() + "&a's balance to &2" + value + "$");
            }
            case "add" -> {
                if (!Bliss.isOpOrAdmin(sender)) {
                    Text.send(sender, "&cOnly operators can use /points add.");
                    return;
                }
                if (args.length < 3) {
                    Text.send(sender, "&cUsage: /points Add <player> <amount>");
                    return;
                }
                Player target = Bliss.resolveOnlinePlayer(args[1]);
                Integer value = parseInt(args[2]);
                if (target == null) {
                    Text.send(sender, "&cPlayer &f" + args[1] + " &cis not online.");
                    return;
                }
                if (value == null) {
                    Text.send(sender, "&cAmount must be a whole number.");
                    return;
                }
                pointsAdd(target.getUniqueId(), value);
                Text.send(sender, "&aAdded &2" + value + "$ &ato &f" + target.getName()
                        + "&a (now &2" + pointsGet(target.getUniqueId()) + "$&a).");
            }
            case "remove" -> {
                if (!Bliss.isOpOrAdmin(sender)) {
                    Text.send(sender, "&cOnly operators can use /points remove.");
                    return;
                }
                if (args.length < 3) {
                    Text.send(sender, "&cUsage: /points Remove <player> <amount>");
                    return;
                }
                Player target = Bliss.resolveOnlinePlayer(args[1]);
                Integer value = parseInt(args[2]);
                if (target == null) {
                    Text.send(sender, "&cPlayer &f" + args[1] + " &cis not online.");
                    return;
                }
                if (value == null) {
                    Text.send(sender, "&cAmount must be a whole number.");
                    return;
                }
                pointsAdd(target.getUniqueId(), -value);
                Text.send(sender, "&aRemoved &2" + value + "$ &afrom &f" + target.getName()
                        + "&a (now &2" + pointsGet(target.getUniqueId()) + "$&a).");
            }
            case "check" -> {
                if (args.length < 2) {
                    if (!(sender instanceof Player player)) {
                        Text.send(sender, "&cUsage: /points Check <player>");
                        return;
                    }
                    Object balance = Vars.get("points::" + player.getUniqueId());
                    send(player, "&aYour Current Balance is &2"
                            + (balance instanceof Number n ? n.intValue() : 0) + "$");
                    return;
                }
                if (!Bliss.isOpOrAdmin(sender)) {
                    Text.send(sender, "&cOnly operators can check another player's balance.");
                    return;
                }
                Player target = Bliss.resolveOnlinePlayer(args[1]);
                if (target == null) {
                    Text.send(sender, "&cPlayer &f" + args[1] + " &cis not online.");
                    return;
                }
                Object balance = Vars.get("points::" + target.getUniqueId());
                Text.send(sender, "&a" + target.getName()
                        + "'s Current Balance is &2"
                        + (balance instanceof Number n ? n.intValue() : 0) + "$");
            }
            default -> Text.send(sender, "&cUsage: /points <Set|Add|Remove|Check> [player] [amount]");
        }
    }

    private CommandManager.CommandHandler gamesHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                gamesCommand(sender, args);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                if (args.length <= 1) {
                    return CommandManager.filter(List.of(GAMES_TAB1),
                            args.length == 1 ? args[0] : "");
                }
                if (args.length == 2 && "revive".equalsIgnoreCase(args[0])) {
                    return CommandManager.filter(playerNames(), args[1]);
                }
                return List.of();
            }
        };
    }

    private void gamesCommand(org.bukkit.command.CommandSender sender, String[] args) {
        if (!Bliss.isOpOrAdmin(sender)) {
            Text.send(sender, "&cOnly operators can use /DragonGames.");
            return;
        }
        if (args.length == 0) {
            Text.send(sender, "&fCorrect Usage: /DragonGames <Start|End|Revive>");
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> {
                Vars.set("DragonGames", true);
                for (Player loop : Bukkit.getOnlinePlayers()) {
                    Vars.set("dragongames::" + loop.getUniqueId(), true);
                    Vars.set("points::" + loop.getUniqueId(), 0);
                    Vars.set("hearts::" + loop.getUniqueId(), 0);
                    dragonGamesBorder(loop, 1000);
                    dragonGamesUpdateTab(loop);
                }
                Text.send(sender, "&aDragon Games started for all online players!");
            }
            case "end" -> {
                dragonGamesEnd();
                Text.send(sender, "&eDragon Games ended.");
            }
            case "revive" -> {
                if (args.length < 2) {
                    Text.send(sender, "&cUsage: /DragonGames Revive <player>");
                    return;
                }
                Player target = Bliss.resolveOnlinePlayer(args[1]);
                if (target == null) {
                    Text.send(sender, "&cPlayer &f" + args[1] + " &cis not online.");
                    return;
                }
                if (Vars.isSet("dragongames::" + target.getUniqueId())) {
                    Text.send(sender, "&e" + target.getName() + " is already alive in Dragon Games.");
                    return;
                }
                Vars.set("dragongames::" + target.getUniqueId(), true);
                var maxHpAttr = target.getAttribute(Attribute.MAX_HEALTH);
                if (maxHpAttr != null) {
                    maxHpAttr.setBaseValue(20.0); // Skript max health 10 hearts = 20 HP
                }
                dragonGamesBorder(target, 1000);
                Text.send(sender, "&aRevived &f" + target.getName() + " &ain Dragon Games.");
            }
            default -> Text.send(sender, "&fCorrect Usage: /DragonGames <Start|End|Revive>");
        }
    }

    private CommandManager.CommandHandler worthHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                worthCommand(sender, args);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                if (args.length <= 1) {
                    return CommandManager.filter(playerNames(),
                            args.length == 1 ? args[0] : "");
                }
                return args.length == 2 ? List.of("<number>") : List.of();
            }
        };
    }

    private void worthCommand(org.bukkit.command.CommandSender sender, String[] args) {
        if (!Bliss.isOpOrAdmin(sender)) {
            Text.send(sender, "&cOnly operators can use /worth.");
            return;
        }
        if (!isTrue(Vars.get("DragonGames"))) {
            Text.send(sender, "&cDragon Games is not currently running.");
            return;
        }
        if (args.length == 0) {
            Text.send(sender, "&cUsage: /worth <player> [amount]");
            return;
        }
        Player target = Bliss.resolveOnlinePlayer(args[0]);
        if (target == null) {
            Text.send(sender, "&cPlayer &f" + args[0] + " &cis not online.");
            return;
        }
        UUID uuid = target.getUniqueId();
        if (args.length >= 2) {
            Integer value = parseInt(args[1]);
            if (value == null) {
                Text.send(sender, "&cAmount must be a whole number.");
                return;
            }
            Vars.set("worth::" + uuid, value);
            Text.send(sender, "&a" + target.getName() + "'s Current Worth is &2"
                    + value + "$");
        } else {
            Object worth = Vars.get("worth::" + uuid);
            Text.send(sender, "&a" + target.getName() + "'s Current Worth is &2"
                    + (worth instanceof Number n ? n.intValue() : 0)
                    + "$");
        }
    }

    private CommandManager.CommandHandler idkHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (sender instanceof Player player) {
                    startCooldownBar(player, "Skibidi Cooldown", "skib", 3,
                            BossBar.Color.PURPLE);
                }
                return true;
            }
        };
    }

    private static List<String> playerNames() {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return names;
    }

    // ------------------------------------------------------------------
    // functions
    // ------------------------------------------------------------------

    /** {@code DragonGamesBorder(player, radius)}. */
    public static void dragonGamesBorder(Player player, double radius) {
        WorldBorderHolder.border(player, radius);
    }

    /** Small indirection so the PedestalLoc read stays in one place. */
    private static final class WorldBorderHolder {
        static void border(Player player, double radius) {
            org.bukkit.WorldBorder border = Bukkit.createWorldBorder();
            border.setSize(radius * 2); // Skript radius → Bukkit diameter
            border.setWarningDistance(5);
            border.setDamageBuffer(10);
            Object pedestal = Vars.get("PedestalLoc");
            if (pedestal instanceof Location loc) {
                border.setCenter(loc); // Skript: center = {PedestalLoc}
            }
            player.setWorldBorder(border);
        }
    }

    /** {@code DragonGamesUpdateTab(p)}. */
    public static void dragonGamesUpdateTab(Player p) {
        if (isTrue(Vars.get("DragonGames"))) {
            boolean playing = isTrue(
                    Vars.get("dragongames::" + p.getUniqueId()));
            String desired = (playing ? "&a" : "&c") + p.getName();
            String cacheKey = "-DragonGamesTab::" + p.getUniqueId();
            if (!desired.equals(Vars.getTempString(cacheKey, null))) {
                Vars.setTemp(cacheKey, desired);
                p.playerListName(Text.mm(desired));
            }
        }
    }

    /** {@code DragonGamesEnd()}. */
    public static void dragonGamesEnd() {
        Vars.set("DragonGames", false);
        for (Player loop : Bukkit.getOnlinePlayers()) {
            loop.setWorldBorder(loop.getWorld().getWorldBorder());
            loop.playerListName(Text.mm("&f" + loop.getName()));
            Vars.deleteTemp("-DragonGamesTab::" + loop.getUniqueId());
            Vars.delete("dragongames::" + loop.getUniqueId());
            Vars.delete("heart::" + loop.getUniqueId());
            Vars.delete("hearts::" + loop.getUniqueId());
            Vars.delete("points::" + loop.getUniqueId());
            Vars.delete("worth::" + loop.getUniqueId());
            var maxHpAttr = loop.getAttribute(Attribute.MAX_HEALTH);
            if (maxHpAttr != null) {
                maxHpAttr.setBaseValue(20.0); // Skript max health 10 hearts = 20 HP
            }
        }
    }

    /** {@code startCooldownBar(p, t, v, l, c)} — Skript boss bar countdown. */
    public static void startCooldownBar(Player p, String title, String key,
                                        int seconds, BossBar.Color color) {
        String barKey = "-dg.bar::" + p.getUniqueId() + "::" + key;
        Object old = Vars.getTemp(barKey);
        if (old instanceof BossBar oldBar) {
            p.hideBossBar(oldBar);
        }
        BossBar bar = BossBar.bossBar(Text.mm(title), 1f, color,
                BossBar.Overlay.PROGRESS);
        Vars.setTemp(barKey, bar);
        p.showBossBar(bar);
        int total = Math.max(1, seconds * 20);
        final int[] iteration = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    if (!p.isOnline() || Vars.getTemp(barKey) != bar) {
                        p.hideBossBar(bar);
                        if (Vars.getTemp(barKey) == bar) {
                            Vars.deleteTemp(barKey);
                        }
                        task[0].cancel();
                        return;
                    }
                    double progress =
                            ((total - iteration[0]) / (double) total) * 100;
                    bar.progress((float) Math.max(0,
                            Math.min(100, progress)) / 100f);
                    if (++iteration[0] >= total) {
                        task[0].cancel();
                        p.hideBossBar(bar);
                        if (Vars.getTemp(barKey) == bar) {
                            Vars.deleteTemp(barKey);
                        }
                    }
                }, 1L, 1L);
    }

    /** {@code startBloodMoonBar(p)} — runs while {BloodMoon} is true. */
    public static void startBloodMoonBar(Player p) {
        String barKey = "-dg.bar::" + p.getUniqueId() + "::bloodmoon";
        Object old = Vars.getTemp(barKey);
        if (old instanceof BossBar oldBar) {
            p.hideBossBar(oldBar);
        }
        BossBar bar = BossBar.bossBar(
                Text.mm("§x§F§F§0§0§0§0§lʙʟᴏᴏᴅ ᴍᴏᴏɴ"), 1f,
                BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        Vars.setTemp(barKey, bar);
        p.showBossBar(bar);
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    if (!p.isOnline()
                            || Vars.getTemp(barKey) != bar
                            || !isTrue(Vars.get("BloodMoon"))
                            || !isTrue(Vars.get(
                                    "dragongames::" + p.getUniqueId()))) {
                        p.hideBossBar(bar);
                        if (Vars.getTemp(barKey) == bar) {
                            Vars.deleteTemp(barKey);
                        }
                        task[0].cancel();
                    }
                }, 1L, 1L);
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class GamesListener implements Listener {

        /** Right click — consume an Extra Heart. */
        @EventHandler
        public void onHeartUse(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.RIGHT_CLICK_AIR
                    && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!plainLore(held).contains("Right Click to consume")) {
                return;
            }
            if (!isTrue(Vars.get("DragonGames"))
                    || !isTrue(Vars.get(
                            "dragongames::" + player.getUniqueId()))) {
                return;
            }
            org.bukkit.attribute.AttributeInstance maxHealth =
                    player.getAttribute(Attribute.MAX_HEALTH);
            if (maxHealth != null) {
                maxHealth.setBaseValue(maxHealth.getBaseValue() + 2.0); // +1 heart = +2 HP
            }
            removeSimilar(player, (ItemStack) Vars.getTemp("heart"));
            int nextHearts = intVar("hearts::" + player.getUniqueId()) + 1;
            Vars.set("hearts::" + player.getUniqueId(), nextHearts);
            Vars.set("heart::" + player.getUniqueId(), nextHearts);
        }

        /** Right click — open the Player Tracker target picker. */
        @EventHandler
        public void onTrackerUse(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.RIGHT_CLICK_AIR
                    && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            ItemStack held = player.getInventory().getItemInMainHand();
            String lore = plainLore(held);
            if (!lore.contains("Lasts for 1 hours") && !lore.contains("Lasts for1 hours")) {
                return;
            }
            if (!isTrue(Vars.get(
                    "dragongames::" + player.getUniqueId()))) {
                return;
            }
            if (Bliss.hasItemCooldown(player, held.getType())) {
                return;
            }
            Inventory tracking = Bukkit.createInventory(null, 36,
                    Text.mm("&cSelect Target"));
            OPEN_TRACKER_GUIS.add(tracking);
            // Skript fills one slot per tick (the `wait` lives inside the
            // loop) and re-opens after every player — ported as-is.
            List<Player> others = new ArrayList<>();
            for (Player loop : Bukkit.getOnlinePlayers()) {
                if (!loop.equals(player) && others.size() < 36) {
                    others.add(loop);
                }
            }
            final int[] index = {0};
            final BukkitTask[] task = new BukkitTask[1];
            task[0] = Bukkit.getScheduler().runTaskTimer(
                    BlissMP.getInstance(), () -> {
                        if (!player.isOnline() || index[0] >= others.size()) {
                            task[0].cancel();
                            return;
                        }
                        Player loop = others.get(index[0]++);
                        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
                        ItemMeta meta = skull.getItemMeta();
                        if (meta instanceof org.bukkit.inventory.meta.SkullMeta
                                skullMeta) {
                            skullMeta.setPlayerProfile(Bukkit.createProfile(
                                    loop.getUniqueId(), loop.getName()));
                            skullMeta.displayName(Text.mm(loop.getName()));
                            skull.setItemMeta(skullMeta);
                        }
                        tracking.setItem(index[0] - 1, skull);
                        player.openInventory(tracking);
                    }, 1L, 1L);
        }

        /** The shop — every purchase. */
        @EventHandler
        public void onShopClick(InventoryClickEvent event) {
            Inventory top = event.getView().getTopInventory();
            if (!OPEN_SHOP_GUIS.contains(top)) {
                return;
            }
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            if (!isTrue(Vars.get("DragonGames"))
                    || !isTrue(Vars.get("dragongames::" + player.getUniqueId()))) {
                player.closeInventory();
                return;
            }
            if (!top.equals(event.getClickedInventory())) {
                return;
            }
            ShopItem shopItem = ShopItem.bySlot(event.getRawSlot());
            if (shopItem == null) {
                return;
            }
            FileConfiguration cfg = currentConfig();
            if (!isShopEnabled(cfg)) {
                send(player, "&cThe Dragon Games shop is currently disabled.");
                player.closeInventory();
                return;
            }
            if (!isShopItemEnabled(cfg, shopItem.configKey())) {
                send(player, "&c" + shopItem.displayLabel() + " is currently disabled in config.yml.");
                return;
            }
            int price = shopItemPrice(cfg, shopItem.configKey(), shopItem.defaultPrice());
            int balance = pointsGet(player.getUniqueId());
            if (balance < price) {
                send(player, "&cInsufficient balance! You need &e$" + price
                        + " &c(you have &2$" + balance + "&c).");
                return;
            }
            handlePurchase(player, shopItem, price);
            top.setItem(49, balanceIndicator(player, cfg));
        }

        @EventHandler
        public void onGuiDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
            Inventory top = event.getView().getTopInventory();
            if (OPEN_SHOP_GUIS.contains(top) || OPEN_TRACKER_GUIS.contains(top)) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onGuiClose(InventoryCloseEvent event) {
            OPEN_SHOP_GUIS.remove(event.getInventory());
            OPEN_TRACKER_GUIS.remove(event.getInventory());
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            hideTrackedBars(event.getPlayer());
        }

        private void handlePurchase(Player player, ShopItem shopItem, int price) {
            switch (shopItem) {
                case TOTEM_OF_UNDYING -> give(player, new ItemStack(Material.TOTEM_OF_UNDYING));
                case TURTLE_MASTER -> give(player, splash(PotionType.TURTLE_MASTER));
                case COBWEBS -> give(player, new ItemStack(Material.COBWEB, 64));
                case GOLDEN_APPLES -> give(player, new ItemStack(Material.GOLDEN_APPLE, 64));
                case STRENGTH_POTION -> give(player, splash(PotionType.STRENGTH));
                case EXTRA_HEARTS -> {
                    Object heartTemplate = Vars.getTemp("heart");
                    if (heartTemplate instanceof ItemStack heart) {
                        ItemStack two = heart.clone();
                        two.setAmount(2);
                        give(player, two);
                    }
                }
                case TRADERS -> {
                    Object trader = Vars.getTemp("trader");
                    if (trader instanceof ItemStack traderItem) {
                        for (int i = 0; i < 2; i++) {
                            give(player, traderItem.clone());
                        }
                    }
                }
                case EXPERIENCE_BOTTLES -> {
                    give(player, new ItemStack(Material.EXPERIENCE_BOTTLE, 64));
                    give(player, new ItemStack(Material.EXPERIENCE_BOTTLE, 64));
                }
                case SPEED_POTION -> give(player, splash(PotionType.SWIFTNESS));
                case ENCHANTED_GOLDEN_APPLE -> give(player,
                        new ItemStack(Material.ENCHANTED_GOLDEN_APPLE));
                case PLAYER_TRACKER -> {
                    Object tracker = Vars.getTemp("player-tracker");
                    if (!(tracker instanceof ItemStack)) {
                        tracker = Vars.getTemp("tracker");
                    }
                    ItemStack toGive = tracker instanceof ItemStack trackerItem
                            ? trackerItem.clone()
                            : defaultPlayerTracker();
                    give(player, toGive);
                }
                case FIRE_RESISTANCE -> give(player, splash(PotionType.FIRE_RESISTANCE));
                case RESTOCK_SHULKER_BOX -> give(player, new ItemStack(Material.SHULKER_BOX));
            }
            pointsAdd(player.getUniqueId(), -price);
            send(player, "&a✓ Purchased " + shopItem.displayLabel() + " for &e$" + price + "!");
        }

        private void give(Player player, ItemStack item) {
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
            for (ItemStack rem : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rem);
            }
        }

        /** Compasses can't be moved around in inventories during Dragon Games. */
        @EventHandler
        public void onCompassClick(InventoryClickEvent event) {
            if (!isTrue(Vars.get("DragonGames"))) {
                return;
            }
            if (!(event.getWhoClicked() instanceof Player p)
                    || !isTrue(Vars.get("dragongames::" + p.getUniqueId()))) {
                return;
            }
            Inventory clicked = event.getClickedInventory();
            if (clicked == null) {
                return;
            }
            // `player's open inventory = event-inventory`
            boolean topIsOpen = clicked.equals(event.getView().getTopInventory());
            ClickType click = event.getClick();
            if (topIsOpen && (click == ClickType.LEFT
                    || click == ClickType.RIGHT)) {
                if (event.getCursor() != null
                        && event.getCursor().getType() == Material.COMPASS) {
                    event.setCancelled(true);
                }
            }
            if (topIsOpen && click == ClickType.SWAP_OFFHAND
                    && event.getWhoClicked().getInventory()
                            .getItemInOffHand().getType() == Material.COMPASS) {
                event.setCancelled(true);
            }
            if (topIsOpen && click == ClickType.NUMBER_KEY
                    && event.getHotbarButton() >= 0) {
                ItemStack hotbar = event.getWhoClicked().getInventory()
                        .getItem(event.getHotbarButton());
                if (hotbar != null && hotbar.getType() == Material.COMPASS) {
                    event.setCancelled(true);
                }
            }
            if (clicked.equals(event.getView().getBottomInventory())
                    && (click == ClickType.SHIFT_LEFT
                    || click == ClickType.SHIFT_RIGHT)) {
                if (event.getCurrentItem() != null
                        && event.getCurrentItem().getType()
                                == Material.COMPASS) {
                    event.setCancelled(true);
                }
            }
        }

        /** Blood Moon zombies. */
        @EventHandler
        public void onZombieSpawn(EntitySpawnEvent event) {
            if (!(event.getEntity() instanceof Zombie zombie)) {
                return;
            }
            if (!isTrue(Vars.get("DragonGames"))
                    || !isTrue(Vars.get("BloodMoon"))) {
                return;
            }
            zombie.addPotionEffect(new PotionEffect(
                    PotionEffectType.STRENGTH, 999_999 * 20, 2));
            zombie.addPotionEffect(new PotionEffect(
                    PotionEffectType.SPEED, 999_999 * 20, 1));
            ItemStack axe = new ItemStack(Material.DIAMOND_AXE);
            axe.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
            zombie.getEquipment().setItemInMainHand(axe);
            ItemStack[] armor = {
                    new ItemStack(Material.DIAMOND_BOOTS),
                    new ItemStack(Material.DIAMOND_LEGGINGS),
                    new ItemStack(Material.DIAMOND_CHESTPLATE),
                    new ItemStack(Material.DIAMOND_HELMET)};
            for (ItemStack piece : armor) {
                piece.addUnsafeEnchantment(Enchantment.PROTECTION, 4);
            }
            zombie.getEquipment().setArmorContents(armor);
        }

        /** Join — restore / apply the event border (first handler). */
        @EventHandler
        public void onJoinBorder(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            player.setWorldBorder(player.getWorld().getWorldBorder());
            if (isTrue(Vars.get(
                    "dragongames::" + player.getUniqueId()))) {
                dragonGamesBorder(player, 1000);
            }
        }

        /** Join — non-participants get flagged false (second handler). */
        @EventHandler
        public void onJoinFlags(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            if (isTrue(Vars.get("DragonGames"))) {
                if (!Vars.isSet("dragongames::" + player.getUniqueId())) {
                    Vars.delete("heart::" + player.getUniqueId());
                    player.setWorldBorder(player.getWorld().getWorldBorder());
                }
            } else {
                Vars.set("dragongames::" + player.getUniqueId(), false);
                player.setWorldBorder(player.getWorld().getWorldBorder());
            }
        }

        /** Kill rewards / eliminations. */
        @EventHandler
        public void onDeath(PlayerDeathEvent event) {
            if (!isTrue(Vars.get("DragonGames"))) {
                return;
            }
            Player victim = event.getEntity();
            if (!isTrue(Vars.get(
                    "dragongames::" + victim.getUniqueId()))) {
                return;
            }
            Player attacker = victim.getKiller();
            if (attacker != null && attacker != victim
                    && isTrue(Vars.get(
                            "dragongames::" + attacker.getUniqueId()))) {
                int count = intVar("heart::" + victim.getUniqueId());
                Object heartTemplate = Vars.getTemp("heart");
                if (count > 0 && heartTemplate instanceof ItemStack template) {
                    ItemStack drop = new ItemStack(template.getType(), count);
                    if (template.hasItemMeta()) {
                        drop.setItemMeta(template.getItemMeta());
                    }
                    victim.getWorld().dropItemNaturally(
                            victim.getLocation(), drop);
                }
                Vars.delete("dragongames::" + victim.getUniqueId());
                Vars.delete("heart::" + victim.getUniqueId());
                Vars.delete("points::" + victim.getUniqueId());
                victim.setWorldBorder(victim.getWorld().getWorldBorder());
                Object worth = Vars.get("worth::" + victim.getUniqueId());
                if (worth instanceof Number value) {
                    int bounty = value.intValue();
                    pointsAdd(attacker.getUniqueId(), bounty);
                    Vars.delete("worth::" + victim.getUniqueId());
                    send(attacker, "&c🗡 You killed " + victim.getName()
                            + " and gained &e$" + bounty + "!");
                } else {
                    int reward = killReward(currentConfig());
                    pointsAdd(attacker.getUniqueId(), reward);
                    send(attacker, "&c🗡 You killed " + victim.getName()
                            + " and gained &e$" + reward + "!");
                }
            } else {
                Vars.delete("dragongames::" + victim.getUniqueId());
                Vars.delete("heart::" + victim.getUniqueId());
                Vars.delete("points::" + victim.getUniqueId());
                victim.setWorldBorder(victim.getWorld().getWorldBorder());
                Vars.delete("worth::" + victim.getUniqueId());
            }
        }
    }
}
