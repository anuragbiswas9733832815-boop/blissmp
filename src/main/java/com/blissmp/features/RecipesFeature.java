package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.gui.BlissGui;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import com.destroystokyo.paper.profile.ProfileProperty;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Conversion of {@code Main system/Recipes.sk} — recipe item templates
 * ({@code on load}), the shaped-recipe registrations (with the
 * {@code {Trader}/{Upgrader}/{RepairKit}/{Restoration}} enable flags), the
 * {@code /recipe} toggle command and its tab completion.
 *
 * <p>Paper 1.21 registers Minecraft's vanilla {@code /recipe} command before
 * {@code POSTWORLD} plugins load, which causes {@link org.bukkit.command.SimpleCommandMap}
 * to leave bare {@code /recipe} bound to {@code minecraft:recipe}. This feature
 * claims the root {@code recipe} mapping (and intercepts {@code /recipe} as a
 * fallback) while forwarding vanilla {@code /recipe give|take} subcommands back
 * to {@code minecraft:recipe}.</p>
 */
public final class RecipesFeature implements Feature {

    private static final String TRADER_SKIN =
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYmY2MjRhNDRlNzdiOTVkYmUxY2M3MzU1MzY5NTNlODQwYmE2YzE5YjAxNTdjNTQ5ZDliODI1MzQ2NDhjOGNlNCJ9fX0=";
    private static final String UPGRADER_SKIN =
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZDk5MmU0YThmNDNjNzdhYzJlMmQ3OTJkOTYwNGY2MWYzNDM4N2M4NzdhYmEzNzEyZTQwNDdiNzQwYzU3OCJ9fX0=";

    private static volatile RecipesFeature instance;

    private BlissMP plugin;
    private Handler listener;
    private BukkitTask initRecipesTask;
    private BukkitTask claimCommandTask;
    private ItemStack fragment;
    private ItemStack restorationCore;
    private ItemStack[] revive = new ItemStack[4]; // index = attempts
    private ItemStack repairKit;
    private ItemStack trader;
    private ItemStack upgrader;

    @Override
    public String name() {
        return "Recipes.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        instance = this;
        buildItems();
        plugin.getCommands().register(new RecipeCommand(),
                "recipe", "blissgems:recipe");
        plugin.getCommands().register(new ItemRecipeCommand(),
                "itemrecipe", "itemrecipes", "blissrecipes", "blissgems:itemrecipe");

        listener = new Handler();
        Bukkit.getPluginManager().registerEvents(listener, plugin);

        // Claim bare /recipe after plugin enable + on ServerLoadEvent so vanilla
        // minecraft:recipe does not shadow /recipe <upgrader|trader|repair|restoration>.
        claimCommandTask = Bukkit.getScheduler().runTask(plugin, this::claimRootRecipeCommand);

        // on load: wait 5 seconds, then register the recipes
        initRecipesTask = Bukkit.getScheduler().runTaskLater(plugin, this::registerInitialRecipes, 100L);
    }

    @Override
    public void disable() {
        if (initRecipesTask != null) {
            initRecipesTask.cancel();
            initRecipesTask = null;
        }
        if (claimCommandTask != null) {
            claimCommandTask.cancel();
            claimCommandTask = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        if (instance == this) {
            instance = null;
        }
    }

    /**
     * Direct programmatic entry point used by internal commands ({@code /prog},
     * {@code /bliss}, {@code /blissdev recipe}) so they never collide with
     * vanilla {@code minecraft:recipe}.
     */
    public static boolean executeCommand(CommandSender sender, String... args) {
        RecipesFeature active = instance;
        if (active == null) {
            if (sender != null) {
                Text.send(sender, "&cRecipes feature is not currently enabled.");
            }
            return false;
        }
        return active.handleRecipeArgs(sender, args == null ? new String[0] : args);
    }

    // ------------------------------------------------------------------
    // Claim root /recipe over vanilla minecraft:recipe
    // ------------------------------------------------------------------

    private void claimRootRecipeCommand() {
        if (plugin == null || !plugin.isEnabled()) {
            return;
        }
        PluginCommand recipeCmd = plugin.getCommand("recipe");
        if (recipeCmd == null) {
            return;
        }
        try {
            CommandMap commandMap = Bukkit.getServer().getCommandMap();
            Map<String, Command> known = commandMap.getKnownCommands();
            Command existing = known.get("recipe");
            if (existing != recipeCmd) {
                known.remove("recipe");
                known.put("recipe", recipeCmd);
                syncCommandsSafely();
            }
        } catch (Throwable ignored) {
            // CommandPreprocessEvent / ServerCommandEvent fallback still handles /recipe.
        }
    }

    private static void syncCommandsSafely() {
        try {
            Method sync = Bukkit.getServer().getClass().getMethod("syncCommands");
            sync.invoke(Bukkit.getServer());
        } catch (Throwable ignored) {
            // Not required on servers without CraftServer#syncCommands
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            try {
                p.updateCommands();
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------------
    // on load — item templates
    // ------------------------------------------------------------------

    private void buildItems() {
        // (templates are additionally stored under the original Skript
        //  variable names so menu.sk / BlissCommands can read them)
        // set {-Bliss.Fragment} to nautilus shell named ... with lore ... with custom model data 240
        fragment = item(Material.NAUTILUS_SHELL,
                "<##F878FF>ɢᴇᴍ &r&7ꜰʀᴀɢᴍᴇɴᴛ",
                List.of("&7Only for recipes!"), 240);

        // set {-Bliss.Restoration.Core} to nether star named ... with lore ...
        restorationCore = item(Material.NETHER_STAR,
                "<##FF33FF>&lʀᴇꜱᴛᴏʀᴀᴛɪᴏɴ ᴄᴏʀᴇ",
                List.of("&7Used to craft the <##FF33FF>restoration &7item."), null);

        // loop 3, 2, 1: set {-Bliss.Revive.%loop-value%} ...
        for (int attempts = 3; attempts >= 1; attempts--) {
            revive[attempts] = item(Material.NAUTILUS_SHELL,
                    "&dRestoration &fItem",
                    List.of("&7Attempts: " + attempts), 210);
        }
        // set {-Bliss.Revive.0} ...
        revive[0] = item(Material.NAUTILUS_SHELL,
                "&dRestoration &fItem",
                List.of("&7Attempts: 0 : Usless"), 210);

        // set {-Bliss.Repair.4} ...
        repairKit = item(Material.NAUTILUS_SHELL,
                "&7&lʀᴇᴘᴀɪʀ ᴋɪᴛ",
                List.of("&7 Player Capacity : &f 10 "), 200);

        // set {-trader} to head from value "..." then name/lore
        trader = playerHead(TRADER_SKIN);
        setNameLore(trader, "<##E9C2FF>&lᴛʀᴀᴅᴇʀ", List.of(
                "&7ʟᴇғᴛ ᴄʟɪᴄᴋ ғᴏʀ ᴜʟᴛɪᴍᴀᴛᴇ ᴛʀᴀᴅɪɴɢ ᴍᴇɴᴜ",
                "&7ʀɪɢʜᴛ-ᴄʟɪᴄᴋ ᴛᴏ ʀᴇᴄᴇɪᴠᴇ ᴀ ʀᴀɴᴅᴏᴍ ɢᴇᴍ",
                "",
                "&cᴡᴀʀɴɪɴɢ: ᴜsɪɴɢ ᴛʜɪs ᴡɪʟʟ ʟᴏsᴇ ʏᴏᴜʀ ᴄᴜʀʀᴇɴᴛ ɢᴇᴍ"));

        // set {-upgrader} to head from value "..." then name/lore
        upgrader = playerHead(UPGRADER_SKIN);
        setNameLore(upgrader, "<##ACFF82>&lᴜᴘɢʀᴀᴅᴇʀ", List.of(
                "&7ʀɪɢʜᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴜᴘɢʀᴀᴅᴇ ʏᴏᴜʀ ɢᴇᴍ",
                "&f",
                "&cᴡᴀʀɴɪɴɢ: ᴜᴘɢʀᴀᴅᴇʀ ᴡɪʟʟ ᴅʀᴏᴘ ᴏɴ ᴅᴇᴀᴛʜ"));

        // original variables ({-Bliss.*}, {-trader}, {-upgrader}, …)
        Vars.setTemp("Bliss.Fragment", fragment);
        Vars.setTemp("Bliss.Restoration.Core", restorationCore);
        for (int i = 0; i <= 3; i++) {
            Vars.setTemp("Bliss.Revive." + i, revive[i]);
        }
        Vars.setTemp("Bliss.Repair.4", repairKit);
        Vars.setTemp("trader", trader);
        Vars.setTemp("upgrader", upgrader);
    }

    private static ItemStack item(Material material, String name,
                                  List<String> lore, Integer cmd) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.parse(name));
        meta.lore(lore.stream().map(Text::parse).toList());
        if (cmd != null) {
            com.blissmp.utils.Bliss.setCustomModelData(meta, cmd);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack playerHead(String base64) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        var profile = Bukkit.createProfile(UUID.randomUUID(), "bliss");
        profile.setProperty(new ProfileProperty("textures", base64));
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setPlayerProfile(profile);
        head.setItemMeta(meta);
        return head;
    }

    private static void setNameLore(ItemStack stack, String name, List<String> lore) {
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.parse(name));
        meta.lore(lore.stream().map(Text::parse).toList());
        stack.setItemMeta(meta);
    }

    // ------------------------------------------------------------------
    // Recipe registration
    // ------------------------------------------------------------------

    /** on load (after 5 seconds) — the conditional initial registrations. */
    private void registerInitialRecipes() {
        registerShaped("gemfrag", fragment,
                new String[]{"MEM", "AIA", "MEM"},
                Map.of('M', Material.DIAMOND, 'E', Material.EMERALD,
                        'A', Material.AMETHYST_CLUSTER, 'I', Material.IRON_BLOCK));
        registerShapedChoices("core", restorationCore,
                new String[]{"NHN", "RCR", "NHN"},
                Map.of('N', new RecipeChoice.ExactChoice(fragment),
                        'H', new RecipeChoice.MaterialChoice(Material.DRAGON_HEAD),
                        'R', new RecipeChoice.ExactChoice(repairKit),
                        'C', new RecipeChoice.MaterialChoice(Material.RECOVERY_COMPASS)));

        if (Vars.getBool("Trader", false)) {
            registerTraderRecipe();
        }
        if (Vars.getBool("Upgrader", false)) {
            registerUpgraderRecipe();
        }
        if (Vars.getBool("RepairKit", false)) {
            registerRepairRecipe();
        }
        if (Vars.getBool("Restoration", false)) {
            registerRestorationRecipe();
        }
    }

    private void registerTraderRecipe() {
        registerShaped("trader", trader,
                new String[]{"DBD", "BSB", "DBD"},
                Map.of('D', Material.DIAMOND_BLOCK, 'B', Material.DRAGON_BREATH,
                        'S', Material.SCULK_CATALYST));
    }

    private void registerUpgraderRecipe() {
        registerShapedChoices("upgrader", upgrader,
                new String[]{"BNB", "NWN", "BNB"},
                Map.of('B', new RecipeChoice.MaterialChoice(Material.DRAGON_BREATH),
                        'N', new RecipeChoice.ExactChoice(fragment),
                        'W', new RecipeChoice.MaterialChoice(Material.WITHER_SKELETON_SKULL)));
    }

    private void registerRepairRecipe() {
        registerShapedChoices("repairkit", repairKit,
                new String[]{"NAN", "ITI", "NAN"},
                Map.of('N', new RecipeChoice.ExactChoice(fragment),
                        'A', new RecipeChoice.MaterialChoice(Material.ANVIL),
                        'I', new RecipeChoice.MaterialChoice(Material.NETHERITE_INGOT),
                        'T', new RecipeChoice.MaterialChoice(Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE)));
    }

    private void registerRestorationRecipe() {
        registerShapedChoices("restorationitem", revive[3],
                new String[]{"RLB", "PCU", "YWO"},
                Map.of('R', new RecipeChoice.MaterialChoice(Material.RED_CANDLE),
                        'L', new RecipeChoice.MaterialChoice(Material.LIME_CANDLE),
                        'B', new RecipeChoice.MaterialChoice(Material.LIGHT_BLUE_CANDLE),
                        'P', new RecipeChoice.MaterialChoice(Material.PINK_CANDLE),
                        'C', new RecipeChoice.ExactChoice(restorationCore),
                        'U', new RecipeChoice.MaterialChoice(Material.PURPLE_CANDLE),
                        'Y', new RecipeChoice.MaterialChoice(Material.YELLOW_CANDLE),
                        'W', new RecipeChoice.MaterialChoice(Material.WHITE_CANDLE),
                        'O', new RecipeChoice.MaterialChoice(Material.ORANGE_CANDLE)));
    }

    private void registerShaped(String id, ItemStack result,
                                String[] shape, Map<Character, Material> ingredients) {
        NamespacedKey key = new NamespacedKey(plugin, id.toLowerCase(Locale.ROOT));
        Bukkit.removeRecipe(key);
        ShapedRecipe recipe = new ShapedRecipe(key, result.clone());
        recipe.shape(shape);
        ingredients.forEach(recipe::setIngredient);
        Bukkit.addRecipe(recipe);
        discoverForAll(key);
    }

    private void registerShapedChoices(String id, ItemStack result,
                                       String[] shape, Map<Character, RecipeChoice> ingredients) {
        NamespacedKey key = new NamespacedKey(plugin, id.toLowerCase(Locale.ROOT));
        Bukkit.removeRecipe(key);
        ShapedRecipe recipe = new ShapedRecipe(key, result.clone());
        recipe.shape(shape);
        ingredients.forEach(recipe::setIngredient);
        Bukkit.addRecipe(recipe);
        discoverForAll(key);
    }

    private void removeRecipe(String id) {
        NamespacedKey key = new NamespacedKey(plugin, id.toLowerCase(Locale.ROOT));
        Bukkit.removeRecipe(key);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.undiscoverRecipe(key);
        }
    }

    private static void discoverForAll(NamespacedKey key) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.discoverRecipe(key);
        }
    }

    private void discoverActiveForPlayer(Player player) {
        if (plugin == null || player == null) {
            return;
        }
        player.discoverRecipe(new NamespacedKey(plugin, "gemfrag"));
        player.discoverRecipe(new NamespacedKey(plugin, "core"));
        if (Vars.getBool("Trader", false)) {
            player.discoverRecipe(new NamespacedKey(plugin, "trader"));
        }
        if (Vars.getBool("Upgrader", false)) {
            player.discoverRecipe(new NamespacedKey(plugin, "upgrader"));
        }
        if (Vars.getBool("RepairKit", false)) {
            player.discoverRecipe(new NamespacedKey(plugin, "repairkit"));
        }
        if (Vars.getBool("Restoration", false)) {
            player.discoverRecipe(new NamespacedKey(plugin, "restorationitem"));
        }
    }

    // ------------------------------------------------------------------
    // /recipe command parsing & execution
    // ------------------------------------------------------------------

    /** Normalizes a recipe target argument to its canonical name, or {@code null} if unknown. */
    public static String parseTarget(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "upgrader" -> "upgrader";
            case "trader" -> "trader";
            case "repair", "repairkit", "repair_kit" -> "repair";
            case "restoration", "restorationitem", "restoration_item", "revive" -> "restoration";
            case "all" -> "all";
            case "status", "list" -> "status";
            default -> null;
        };
    }

    /** Parses an enable/disable argument into {@code Boolean.TRUE}/{@code Boolean.FALSE}, or {@code null}. */
    public static Boolean parseToggle(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "on", "true", "enable", "enabled", "1" -> Boolean.TRUE;
            case "off", "false", "disable", "disabled", "0" -> Boolean.FALSE;
            default -> null;
        };
    }

    /** Returns {@code true} if the first argument targets vanilla {@code /recipe give|take}. */
    public static boolean isVanillaRecipeSubcommand(String firstArg) {
        if (firstArg == null) {
            return false;
        }
        return firstArg.equalsIgnoreCase("give") || firstArg.equalsIgnoreCase("take");
    }

    private static void broadcast(String message) {
        var component = Text.parse(message);
        for (var player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(component);
        }
        Bukkit.getConsoleSender().sendMessage(component);
    }

    private void sendStatus(CommandSender sender) {
        Text.send(sender, "&e&lBliss Recipes Status:");
        Text.send(sender, " &8- <##ACFF82>&lᴜᴘɢʀᴀᴅᴇʀ&7: "
                + (Vars.getBool("Upgrader", false) ? "&a&lON" : "&c&lOFF"));
        Text.send(sender, " &8- <##E9C2FF>&lᴛʀᴀᴅᴇʀ&7: "
                + (Vars.getBool("Trader", false) ? "&a&lON" : "&c&lOFF"));
        Text.send(sender, " &8- &7&lʀᴇᴘᴀɪʀ ᴋɪᴛ&7: "
                + (Vars.getBool("RepairKit", false) ? "&a&lON" : "&c&lOFF"));
        Text.send(sender, " &8- &dRestoration &fItem&7: "
                + (Vars.getBool("Restoration", false) ? "&a&lON" : "&c&lOFF"));
        Text.send(sender, "&7Usage: &f/recipe <upgrader|trader|repair|restoration|all> <ON|OFF>");
    }

    private void applyToggle(String target, boolean enable) {
        switch (target) {
            case "upgrader" -> {
                if (enable) {
                    Vars.set("Upgrader", true);
                    broadcast("&e(i)&f. <##ACFF82>&lᴜᴘɢʀᴀᴅᴇʀ &erecipe is now &a&lenabled");
                    registerUpgraderRecipe();
                } else {
                    removeRecipe("upgrader");
                    Vars.set("Upgrader", false);
                    broadcast("&e(i)&f. <##ACFF82>&lᴜᴘɢʀᴀᴅᴇʀ &erecipe is now &c&ldisabled");
                }
            }
            case "trader" -> {
                if (enable) {
                    Vars.set("Trader", true);
                    broadcast("&e(i)&f. <##E9C2FF>&lᴛʀᴀᴅᴇʀ &erecipe is now &a&lenabled");
                    registerTraderRecipe();
                } else {
                    broadcast("&e(i)&f. <##E9C2FF>&lᴛʀᴀᴅᴇʀ &erecipe is now &c&ldisabled");
                    Vars.set("Trader", false);
                    removeRecipe("trader");
                }
            }
            case "repair" -> {
                if (enable) {
                    Vars.set("RepairKit", true);
                    broadcast("&e(i)&f. &7&lʀᴇᴘᴀɪʀ ᴋɪᴛ &erecipe is now &a&lenabled");
                    registerRepairRecipe();
                } else {
                    broadcast("&e(i)&f. &7&lʀᴇᴘᴀɪʀ ᴋɪᴛ &erecipe is now &c&ldisabled");
                    Vars.set("RepairKit", false);
                    removeRecipe("repairkit");
                }
            }
            case "restoration" -> {
                if (enable) {
                    Vars.set("Restoration", true);
                    broadcast("&e(i)&f. &dRestoration &fItem recipe is now &aenabled");
                    registerRestorationRecipe();
                } else {
                    broadcast("&e(i)&f. &dRestoration &fItem recipe is now &cdisabled");
                    Vars.set("Restoration", false);
                    removeRecipe("restorationitem");
                }
            }
            default -> {
            }
        }
    }

    private boolean handleRecipeArgs(CommandSender sender, String[] args) {
        if (!Bliss.isOpOrAdmin(sender)) {
            Text.send(sender, "&cOnly operators can manage Bliss recipes.");
            return true;
        }
        if (args.length == 0) {
            sendStatus(sender);
            return true;
        }
        // Preserve vanilla /recipe give|take by delegating explicitly to minecraft:recipe.
        if (isVanillaRecipeSubcommand(args[0])) {
            Bukkit.dispatchCommand(sender, "minecraft:recipe " + String.join(" ", args));
            return true;
        }

        String target = parseTarget(args[0]);
        if ("status".equals(target)) {
            sendStatus(sender);
            return true;
        }
        if (target == null) {
            Text.send(sender, "&cUnknown recipe &7" + args[0]
                    + "&c. Usage: &f/recipe <upgrader|trader|repair|restoration|all|status> [ON|OFF]");
            return true;
        }
        Boolean enable;
        if (args.length < 2) {
            enable = switch (target) {
                case "upgrader" -> !Vars.getBool("Upgrader", false);
                case "trader" -> !Vars.getBool("Trader", false);
                case "repair" -> !Vars.getBool("RepairKit", false);
                case "restoration" -> !Vars.getBool("Restoration", false);
                case "all" -> !(Vars.getBool("Upgrader", false)
                        && Vars.getBool("Trader", false)
                        && Vars.getBool("RepairKit", false)
                        && Vars.getBool("Restoration", false));
                default -> Boolean.TRUE;
            };
        } else {
            enable = parseToggle(args[1]);
        }
        if (enable == null) {
            Text.send(sender, "&cInvalid state &7" + args[1]
                    + "&c. Use &aON &cor &cOFF&c.");
            return true;
        }
        if ("all".equals(target)) {
            applyToggle("upgrader", enable);
            applyToggle("trader", enable);
            applyToggle("repair", enable);
            applyToggle("restoration", enable);
            return true;
        }
        applyToggle(target, enable);
        return true;
    }

    private final class RecipeCommand implements CommandManager.CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            return handleRecipeArgs(sender, args);
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (args.length == 1) {
                return filter(args[0], List.of(
                        "upgrader", "trader", "repair", "restoration", "all", "status"));
            }
            if (args.length == 2) {
                String target = parseTarget(args[0]);
                if (target != null && !"status".equals(target)) {
                    return filter(args[1], List.of("ON", "OFF"));
                }
            }
            return List.of();
        }
    }

    // ------------------------------------------------------------------
    // Fallback interceptors + ServerLoadEvent claim + join discovery
    // ------------------------------------------------------------------

    private final class Handler implements Listener {

        @EventHandler
        public void onServerLoad(ServerLoadEvent event) {
            claimRootRecipeCommand();
        }

        @EventHandler
        public void onPlayerJoin(PlayerJoinEvent event) {
            discoverActiveForPlayer(event.getPlayer());
        }

        /**
         * Safety net if another plugin (or vanilla Brigadier) still holds bare
         * {@code /recipe}: intercepts player {@code /recipe ...} unless the
         * first argument is vanilla {@code give} or {@code take}.
         */
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
            String raw = event.getMessage();
            if (raw == null || raw.length() < 7 || raw.charAt(0) != '/') {
                return;
            }
            String trimmed = raw.substring(1).trim();
            if (trimmed.isEmpty()) {
                return;
            }
            String[] parts = trimmed.split("\\s+");
            if (!parts[0].equalsIgnoreCase("recipe")) {
                return;
            }
            String[] args = parts.length > 1
                    ? Arrays.copyOfRange(parts, 1, parts.length)
                    : new String[0];
            if (args.length > 0 && isVanillaRecipeSubcommand(args[0])) {
                return;
            }
            event.setCancelled(true);
            Player player = event.getPlayer();
            if (!player.isOp() && !player.hasPermission("op")) {
                Text.send(player, "&cYou don't have permission to use this command.");
                return;
            }
            handleRecipeArgs(player, args);
        }

        /** Same safety net for console {@code recipe ...} commands. */
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onServerCommand(ServerCommandEvent event) {
            String trimmed = event.getCommand().trim();
            if (trimmed.startsWith("/")) {
                trimmed = trimmed.substring(1).trim();
            }
            if (trimmed.isEmpty()) {
                return;
            }
            String[] parts = trimmed.split("\\s+");
            if (!parts[0].equalsIgnoreCase("recipe")) {
                return;
            }
            String[] args = parts.length > 1
                    ? Arrays.copyOfRange(parts, 1, parts.length)
                    : new String[0];
            if (args.length > 0 && isVanillaRecipeSubcommand(args[0])) {
                return;
            }
            event.setCancelled(true);
            handleRecipeArgs(event.getSender(), args);
        }
    }

    // ------------------------------------------------------------------
    // /itemrecipe catalog + interactive GUI (overview + 3x3 detail view)
    // ------------------------------------------------------------------

    /**
     * Catalog of every custom craftable Bliss item displayed in {@code /itemrecipe}.
     */
    public enum RecipeCatalog {
        GEM_FRAGMENT(
                "gemfrag",
                "Gem Fragment",
                "<##FFE4AB>&lɢᴇᴍ ꜰʀᴀɢᴍᴇɴᴛ",
                null,
                null,
                true,
                12,
                21,
                "Core crafting ingredient used in Upgrader, Repair Kit & Restoration Core."),
        RESTORATION_CORE(
                "core",
                "Restoration Core",
                "<##FFB3F5>&lʀᴇꜱᴛᴏʀᴀᴛɪᴏɴ ᴄᴏʀᴇ",
                null,
                null,
                true,
                14,
                23,
                "Core crafting ingredient required to craft the Restoration Item."),
        UPGRADER(
                "upgrader",
                "Upgrader",
                "<##ACFF82>&lᴜᴘɢʀᴀᴅᴇʀ",
                "Upgrader",
                "upgrader",
                false,
                28,
                37,
                "Right-click to upgrade your Tier 1 Gem to Tier 2."),
        TRADER(
                "trader",
                "Trader",
                "<##E9C2FF>&lᴛʀᴀᴅᴇʀ",
                "Trader",
                "trader",
                false,
                30,
                39,
                "Right-click for a random Gem or left-click for the Trading Menu."),
        REPAIR_KIT(
                "repairkit",
                "Repair Kit",
                "&7&lʀᴇᴘᴀɪʀ ᴋɪᴛ",
                "RepairKit",
                "repair",
                false,
                32,
                41,
                "Used at the Restoration Pedestal to repair broken or damaged Gems."),
        RESTORATION_ITEM(
                "restorationitem",
                "Restoration Item",
                "&dRestoration &fItem",
                "Restoration",
                "restoration",
                false,
                34,
                43,
                "Used at the Restoration Pedestal to revive eliminated players (3 attempts).");

        private final String recipeKey;
        private final String plainName;
        private final String styledName;
        private final String flagKey;
        private final String toggleTarget;
        private final boolean alwaysEnabled;
        private final int itemSlot;
        private final int statusSlot;
        private final String summary;

        RecipeCatalog(String recipeKey, String plainName, String styledName,
                      String flagKey, String toggleTarget, boolean alwaysEnabled,
                      int itemSlot, int statusSlot, String summary) {
            this.recipeKey = recipeKey;
            this.plainName = plainName;
            this.styledName = styledName;
            this.flagKey = flagKey;
            this.toggleTarget = toggleTarget;
            this.alwaysEnabled = alwaysEnabled;
            this.itemSlot = itemSlot;
            this.statusSlot = statusSlot;
            this.summary = summary;
        }

        public String recipeKey() {
            return recipeKey;
        }

        public String plainName() {
            return plainName;
        }

        public String styledName() {
            return styledName;
        }

        public String flagKey() {
            return flagKey;
        }

        public String toggleTarget() {
            return toggleTarget;
        }

        public boolean alwaysEnabled() {
            return alwaysEnabled;
        }

        public int itemSlot() {
            return itemSlot;
        }

        public int statusSlot() {
            return statusSlot;
        }

        public String summary() {
            return summary;
        }

        public boolean isEnabled() {
            return alwaysEnabled || (flagKey != null && Vars.getBool(flagKey, false));
        }

        public static RecipeCatalog byOverviewSlot(int slot) {
            for (RecipeCatalog entry : values()) {
                if (entry.itemSlot == slot || entry.statusSlot == slot) {
                    return entry;
                }
            }
            return null;
        }

        public static RecipeCatalog parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String norm = raw.toLowerCase(Locale.ROOT)
                    .replace("_", "")
                    .replace("-", "")
                    .replace(" ", "");
            return switch (norm) {
                case "gemfrag", "fragment", "gemfragment", "frag" -> GEM_FRAGMENT;
                case "core", "restorationcore" -> RESTORATION_CORE;
                case "upgrader", "upgrade" -> UPGRADER;
                case "trader", "trade" -> TRADER;
                case "repair", "repairkit" -> REPAIR_KIT;
                case "restoration", "restorationitem", "revive", "revival" -> RESTORATION_ITEM;
                default -> null;
            };
        }
    }

    /** Opens the main {@code /itemrecipe} overview GUI for a player. */
    public static void openRecipeGui(Player player) {
        RecipesFeature active = instance;
        if (active == null) {
            Text.send(player, "&cRecipes feature is not currently enabled.");
            return;
        }
        active.new ItemRecipeMenu().open(player);
    }

    /** Opens the 3×3 crafting detail GUI for a specific recipe entry. */
    public static void openRecipeDetailGui(Player player, RecipeCatalog entry) {
        RecipesFeature active = instance;
        if (active == null) {
            Text.send(player, "&cRecipes feature is not currently enabled.");
            return;
        }
        active.new RecipeDetailMenu(entry, null).open(player);
    }

    private ItemStack resultTemplate(RecipeCatalog entry) {
        return switch (entry) {
            case GEM_FRAGMENT -> fragment.clone();
            case RESTORATION_CORE -> restorationCore.clone();
            case UPGRADER -> upgrader.clone();
            case TRADER -> trader.clone();
            case REPAIR_KIT -> repairKit.clone();
            case RESTORATION_ITEM -> revive[3].clone();
        };
    }

    /**
     * Returns the 9 slots (row-major 3×3) of crafting ingredients for {@code entry}.
     * Custom ingredients also register a drill-down target in {@code drillTargets}
     * keyed by grid index {@code 0..8}.
     */
    private ItemStack[] recipeGrid(RecipeCatalog entry, Map<Integer, RecipeCatalog> drillTargets) {
        ItemStack[] grid = new ItemStack[9];
        switch (entry) {
            case GEM_FRAGMENT -> {
                // MEM / AIA / MEM
                grid[0] = vanillaIng(Material.DIAMOND);
                grid[1] = vanillaIng(Material.EMERALD);
                grid[2] = vanillaIng(Material.DIAMOND);
                grid[3] = vanillaIng(Material.AMETHYST_CLUSTER);
                grid[4] = vanillaIng(Material.IRON_BLOCK);
                grid[5] = vanillaIng(Material.AMETHYST_CLUSTER);
                grid[6] = vanillaIng(Material.DIAMOND);
                grid[7] = vanillaIng(Material.EMERALD);
                grid[8] = vanillaIng(Material.DIAMOND);
            }
            case RESTORATION_CORE -> {
                // NHN / RCR / NHN
                grid[0] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[1] = vanillaIng(Material.DRAGON_HEAD);
                grid[2] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[3] = customIng(RecipeCatalog.REPAIR_KIT);
                grid[4] = vanillaIng(Material.RECOVERY_COMPASS);
                grid[5] = customIng(RecipeCatalog.REPAIR_KIT);
                grid[6] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[7] = vanillaIng(Material.DRAGON_HEAD);
                grid[8] = customIng(RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(0, RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(2, RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(3, RecipeCatalog.REPAIR_KIT);
                drillTargets.put(5, RecipeCatalog.REPAIR_KIT);
                drillTargets.put(6, RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(8, RecipeCatalog.GEM_FRAGMENT);
            }
            case TRADER -> {
                // DBD / BSB / DBD
                grid[0] = vanillaIng(Material.DIAMOND_BLOCK);
                grid[1] = vanillaIng(Material.DRAGON_BREATH);
                grid[2] = vanillaIng(Material.DIAMOND_BLOCK);
                grid[3] = vanillaIng(Material.DRAGON_BREATH);
                grid[4] = vanillaIng(Material.SCULK_CATALYST);
                grid[5] = vanillaIng(Material.DRAGON_BREATH);
                grid[6] = vanillaIng(Material.DIAMOND_BLOCK);
                grid[7] = vanillaIng(Material.DRAGON_BREATH);
                grid[8] = vanillaIng(Material.DIAMOND_BLOCK);
            }
            case UPGRADER -> {
                // BNB / NWN / BNB
                grid[0] = vanillaIng(Material.DRAGON_BREATH);
                grid[1] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[2] = vanillaIng(Material.DRAGON_BREATH);
                grid[3] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[4] = vanillaIng(Material.WITHER_SKELETON_SKULL);
                grid[5] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[6] = vanillaIng(Material.DRAGON_BREATH);
                grid[7] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[8] = vanillaIng(Material.DRAGON_BREATH);
                drillTargets.put(1, RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(3, RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(5, RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(7, RecipeCatalog.GEM_FRAGMENT);
            }
            case REPAIR_KIT -> {
                // NAN / ITI / NAN
                grid[0] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[1] = vanillaIng(Material.ANVIL);
                grid[2] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[3] = vanillaIng(Material.NETHERITE_INGOT);
                grid[4] = vanillaIng(Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
                grid[5] = vanillaIng(Material.NETHERITE_INGOT);
                grid[6] = customIng(RecipeCatalog.GEM_FRAGMENT);
                grid[7] = vanillaIng(Material.ANVIL);
                grid[8] = customIng(RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(0, RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(2, RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(6, RecipeCatalog.GEM_FRAGMENT);
                drillTargets.put(8, RecipeCatalog.GEM_FRAGMENT);
            }
            case RESTORATION_ITEM -> {
                // RLB / PCU / YWO
                grid[0] = vanillaIng(Material.RED_CANDLE);
                grid[1] = vanillaIng(Material.LIME_CANDLE);
                grid[2] = vanillaIng(Material.LIGHT_BLUE_CANDLE);
                grid[3] = vanillaIng(Material.PINK_CANDLE);
                grid[4] = customIng(RecipeCatalog.RESTORATION_CORE);
                grid[5] = vanillaIng(Material.PURPLE_CANDLE);
                grid[6] = vanillaIng(Material.YELLOW_CANDLE);
                grid[7] = vanillaIng(Material.WHITE_CANDLE);
                grid[8] = vanillaIng(Material.ORANGE_CANDLE);
                drillTargets.put(4, RecipeCatalog.RESTORATION_CORE);
            }
        }
        return grid;
    }

    private static ItemStack vanillaIng(Material mat) {
        return new ItemStack(mat);
    }

    private ItemStack customIng(RecipeCatalog ing) {
        ItemStack stack = resultTemplate(ing);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            List<Component> lore = meta.hasLore() && meta.lore() != null
                    ? new ArrayList<>(meta.lore())
                    : new ArrayList<>();
            lore.add(Component.empty());
            lore.add(Text.parse("&7Recipe Status: "
                    + (ing.isEnabled() ? "&a✔ ENABLED" : "&c✖ DISABLED")));
            lore.add(Text.parse("&e▸ Click to view " + ing.plainName() + " recipe"));
            meta.lore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static ItemStack guiItem(Material mat, String name, List<String> lore) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.parse(name));
            if (lore != null && !lore.isEmpty()) {
                meta.lore(lore.stream().map(Text::parse).toList());
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static void playClickSound(Player player, boolean positive) {
        player.playSound(net.kyori.adventure.sound.Sound.sound(
                Bliss.soundKey(positive
                        ? "minecraft:block.note_block.pling"
                        : "minecraft:ui.button.click"),
                net.kyori.adventure.sound.Sound.Source.MASTER, 0.7f, positive ? 1.4f : 1.0f));
    }

    private final class ItemRecipeCommand implements CommandManager.CommandHandler {

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!(sender instanceof Player player)) {
                sendStatus(sender);
                return true;
            }
            if (args.length > 0) {
                RecipeCatalog entry = RecipeCatalog.parse(args[0]);
                if (entry != null) {
                    new RecipeDetailMenu(entry, null).open(player);
                    return true;
                }
                Text.send(player, "&cUnknown recipe &7" + args[0]
                        + "&c. Opening all Bliss item recipes...");
            }
            new ItemRecipeMenu().open(player);
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (args.length == 1) {
                return filter(args[0], List.of(
                        "gemfrag", "core", "upgrader", "trader", "repairkit", "restoration"));
            }
            return List.of();
        }
    }

    /** Main 54-slot {@code /itemrecipe} GUI showing every craftable Bliss item and its live status. */
    private final class ItemRecipeMenu extends BlissGui {

        private static final int SLOT_HEADER = 4;
        private static final int SLOT_SYNC_BOOK = 45;
        private static final int SLOT_CLOSE = 49;
        private static final int SLOT_TOGGLE_ALL = 53;

        ItemRecipeMenu() {
            super("<##FFD773>&l✦ Bliss Item Recipes ✦", 54);
        }

        @Override
        public void populate(Player viewer) {
            boolean isAdmin = Bliss.isOpOrAdmin(viewer);
            ItemStack border = guiItem(Material.BLACK_STAINED_GLASS_PANE, " ", null);
            ItemStack fill = guiItem(Material.GRAY_STAINED_GLASS_PANE, " ", null);
            for (int slot = 0; slot < 54; slot++) {
                int row = slot / 9;
                int col = slot % 9;
                boolean edge = row == 0 || row == 5 || col == 0 || col == 8;
                set(slot, edge ? border : fill);
            }

            int enabledCount = 0;
            for (RecipeCatalog entry : RecipeCatalog.values()) {
                if (entry.isEnabled()) {
                    enabledCount++;
                }
            }

            List<String> headerLore = new ArrayList<>();
            headerLore.add("&7Active Recipes: &a" + enabledCount + " &7/ &f"
                    + RecipeCatalog.values().length);
            headerLore.add("");
            headerLore.add("&e▸ Left-Click any item &7to inspect its 3×3 recipe.");
            if (isAdmin) {
                headerLore.add("&b▸ Right-Click toggleable items &7to turn ON/OFF live.");
            }
            set(SLOT_HEADER, guiItem(Material.CRAFTING_TABLE,
                    "<##FFD773>&lBliss Crafting Recipes", headerLore));

            for (RecipeCatalog entry : RecipeCatalog.values()) {
                boolean enabled = entry.isEnabled();
                ItemStack icon = resultTemplate(entry);
                ItemMeta meta = icon.getItemMeta();
                if (meta != null) {
                    List<Component> lore = new ArrayList<>();
                    lore.add(Text.parse("&7" + entry.summary()));
                    lore.add(Component.empty());
                    if (entry.alwaysEnabled()) {
                        lore.add(Text.parse("&7Status: &a&l✔ ENABLED &8(Always On)"));
                    } else if (enabled) {
                        lore.add(Text.parse("&7Status: &a&l✔ ENABLED"));
                    } else {
                        lore.add(Text.parse("&7Status: &c&l✖ DISABLED"));
                    }
                    lore.add(Component.empty());
                    lore.add(Text.parse("&e▸ Left-Click: &fView 3×3 Crafting Grid"));
                    if (isAdmin && !entry.alwaysEnabled()) {
                        lore.add(Text.parse("&b▸ Right-Click: &fToggle "
                                + (enabled ? "&cOFF" : "&aON")));
                    }
                    meta.lore(lore);
                    icon.setItemMeta(meta);
                }
                set(entry.itemSlot(), icon);

                Material badgeMat = enabled ? Material.LIME_DYE : Material.RED_DYE;
                String badgeTitle = enabled
                        ? (entry.alwaysEnabled() ? "&a&l✔ ENABLED &8(Core)" : "&a&l✔ ENABLED")
                        : "&c&l✖ DISABLED";
                List<String> badgeLore = new ArrayList<>();
                badgeLore.add("&7Item: " + entry.styledName());
                if (isAdmin && !entry.alwaysEnabled()) {
                    badgeLore.add("&b▸ Click to toggle " + (enabled ? "&cOFF" : "&aON"));
                } else {
                    badgeLore.add("&e▸ Click to view 3×3 recipe");
                }
                set(entry.statusSlot(), guiItem(badgeMat, badgeTitle, badgeLore));
            }

            set(SLOT_SYNC_BOOK, guiItem(Material.KNOWLEDGE_BOOK,
                    "&e&lUnlock in Recipe Book",
                    List.of("&7Syncs all currently enabled Bliss recipes",
                            "&7into your Minecraft crafting book.",
                            "",
                            "&e▸ Click to unlock")));

            set(SLOT_CLOSE, guiItem(Material.BARRIER, "&c&lClose",
                    List.of("&7Close the recipe guide.")));

            if (isAdmin) {
                set(SLOT_TOGGLE_ALL, guiItem(Material.LEVER,
                        "&6&lAdmin: Toggle All Recipes",
                        List.of("&7Quickly enable or disable all 4 toggleable",
                                "&7Bliss progression recipes at once.",
                                "",
                                "&a▸ Left-Click: &fEnable All",
                                "&c▸ Right-Click: &fDisable All")));
            }
        }

        @Override
        public boolean onClick(Player viewer, int slot, ItemStack clicked, ClickType type) {
            if (slot == SLOT_CLOSE) {
                viewer.closeInventory();
                return false;
            }
            if (slot == SLOT_SYNC_BOOK) {
                discoverActiveForPlayer(viewer);
                playClickSound(viewer, true);
                Text.send(viewer, "<##FFD773>🔮 &aSynced all enabled Bliss recipes to your recipe book!");
                return false;
            }
            boolean isAdmin = Bliss.isOpOrAdmin(viewer);
            if (slot == SLOT_TOGGLE_ALL && isAdmin) {
                boolean enable = !type.isRightClick();
                applyToggle("upgrader", enable);
                applyToggle("trader", enable);
                applyToggle("repair", enable);
                applyToggle("restoration", enable);
                playClickSound(viewer, enable);
                return true;
            }

            RecipeCatalog entry = RecipeCatalog.byOverviewSlot(slot);
            if (entry == null) {
                return false;
            }
            boolean clickedBadge = (slot == entry.statusSlot());
            if (isAdmin && !entry.alwaysEnabled() && (type.isRightClick() || clickedBadge)) {
                boolean next = !entry.isEnabled();
                applyToggle(entry.toggleTarget(), next);
                playClickSound(viewer, next);
                return true;
            }
            playClickSound(viewer, false);
            new RecipeDetailMenu(entry, null).open(viewer);
            return false;
        }
    }

    /** 45-slot 3×3 crafting grid detail view for a single {@link RecipeCatalog} entry. */
    private final class RecipeDetailMenu extends BlissGui {

        private static final int[] GRID_SLOTS = {10, 11, 12, 19, 20, 21, 28, 29, 30};
        private static final int SLOT_CRAFT_INFO = 23;
        private static final int SLOT_RESULT = 25;
        private static final int SLOT_BACK = 36;
        private static final int SLOT_UNLOCK = 40;
        private static final int SLOT_ADMIN_TOGGLE = 42;
        private static final int SLOT_CLOSE = 44;

        private final RecipeCatalog entry;
        private final RecipeCatalog parentEntry;
        private final Map<Integer, RecipeCatalog> slotDrillTargets = new java.util.HashMap<>();

        RecipeDetailMenu(RecipeCatalog entry, RecipeCatalog parentEntry) {
            super("<##FFD773>&lRecipe: &f" + entry.plainName(), 45);
            this.entry = entry;
            this.parentEntry = parentEntry;
        }

        @Override
        public void populate(Player viewer) {
            slotDrillTargets.clear();
            boolean isAdmin = Bliss.isOpOrAdmin(viewer);
            boolean enabled = entry.isEnabled();

            ItemStack border = guiItem(Material.BLACK_STAINED_GLASS_PANE, " ", null);
            ItemStack fill = guiItem(Material.GRAY_STAINED_GLASS_PANE, " ", null);
            for (int slot = 0; slot < 45; slot++) {
                int row = slot / 9;
                int col = slot % 9;
                boolean edge = row == 0 || row == 4 || col == 0 || col == 8;
                set(slot, edge ? border : fill);
            }

            Map<Integer, RecipeCatalog> gridDrills = new java.util.HashMap<>();
            ItemStack[] grid = recipeGrid(entry, gridDrills);
            for (int i = 0; i < 9; i++) {
                set(GRID_SLOTS[i], grid[i]);
                RecipeCatalog drill = gridDrills.get(i);
                if (drill != null) {
                    slotDrillTargets.put(GRID_SLOTS[i], drill);
                }
            }

            List<String> infoLore = new ArrayList<>();
            infoLore.add("&7Status: " + (enabled ? "&a&l✔ ENABLED" : "&c&l✖ DISABLED"));
            infoLore.add("");
            infoLore.add(enabled
                    ? "&aThis recipe can currently be crafted"
                    : "&cThis recipe is currently locked");
            infoLore.add(enabled
                    ? "&ain any standard 3×3 Crafting Table."
                    : "&cand cannot be crafted right now.");
            if (!entry.alwaysEnabled()) {
                infoLore.add("");
                infoLore.add("&8Controlled via &f/recipe " + entry.toggleTarget() + " <ON|OFF>");
            }
            set(SLOT_CRAFT_INFO, guiItem(Material.CRAFTING_TABLE,
                    "&e&l3×3 Shaped Crafting ➔", infoLore));

            ItemStack result = resultTemplate(entry);
            ItemMeta resultMeta = result.getItemMeta();
            if (resultMeta != null) {
                List<Component> lore = resultMeta.hasLore() && resultMeta.lore() != null
                        ? new ArrayList<>(resultMeta.lore())
                        : new ArrayList<>();
                lore.add(Component.empty());
                lore.add(Text.parse("&7Recipe Status: "
                        + (enabled ? "&a&l✔ ENABLED" : "&c&l✖ DISABLED")));
                resultMeta.lore(lore);
                result.setItemMeta(resultMeta);
            }
            set(SLOT_RESULT, result);

            set(SLOT_BACK, guiItem(Material.ARROW,
                    parentEntry != null
                            ? "&7← Back to " + parentEntry.plainName()
                            : "&7← Back to All Recipes",
                    List.of("&7Return to the previous recipe view.")));

            set(SLOT_UNLOCK, guiItem(Material.KNOWLEDGE_BOOK,
                    "&e&lUnlock in Recipe Book",
                    enabled
                            ? List.of("&7Adds this recipe directly to your",
                                    "&7Minecraft crafting recipe book.",
                                    "",
                                    "&e▸ Click to unlock")
                            : List.of("&cThis recipe is currently disabled",
                                    "&cand cannot be unlocked yet.")));

            if (isAdmin && !entry.alwaysEnabled()) {
                set(SLOT_ADMIN_TOGGLE, guiItem(
                        enabled ? Material.LIME_DYE : Material.RED_DYE,
                        "&b&lAdmin: " + (enabled ? "&aENABLED" : "&cDISABLED"),
                        List.of("&7Click to toggle " + entry.plainName() + " recipe",
                                enabled ? "&cOFF &7server-wide." : "&aON &7server-wide.")));
            }

            set(SLOT_CLOSE, guiItem(Material.BARRIER, "&c&lClose",
                    List.of("&7Close the recipe guide.")));
        }

        @Override
        public boolean onClick(Player viewer, int slot, ItemStack clicked, ClickType type) {
            if (slot == SLOT_CLOSE) {
                viewer.closeInventory();
                return false;
            }
            if (slot == SLOT_BACK) {
                playClickSound(viewer, false);
                if (parentEntry != null) {
                    new RecipeDetailMenu(parentEntry, null).open(viewer);
                } else {
                    new ItemRecipeMenu().open(viewer);
                }
                return false;
            }
            if (slot == SLOT_UNLOCK) {
                if (entry.isEnabled()) {
                    NamespacedKey key = new NamespacedKey(plugin, entry.recipeKey());
                    viewer.discoverRecipe(key);
                    playClickSound(viewer, true);
                    Text.send(viewer, "<##FFD773>🔮 &aUnlocked &f" + entry.plainName()
                            + " &ain your crafting recipe book!");
                } else {
                    playClickSound(viewer, false);
                    Text.send(viewer, "&c" + entry.plainName() + " recipe is currently disabled.");
                }
                return false;
            }
            if (slot == SLOT_ADMIN_TOGGLE && !entry.alwaysEnabled() && Bliss.isOpOrAdmin(viewer)) {
                boolean next = !entry.isEnabled();
                applyToggle(entry.toggleTarget(), next);
                playClickSound(viewer, next);
                return true;
            }
            RecipeCatalog drill = slotDrillTargets.get(slot);
            if (drill != null) {
                playClickSound(viewer, false);
                new RecipeDetailMenu(drill, entry).open(viewer);
                return false;
            }
            return false;
        }
    }

    private static List<String> filter(String prefix, List<String> options) {
        List<String> out = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT)
                    .startsWith(prefix.toLowerCase(Locale.ROOT))) {
                out.add(option);
            }
        }
        return out;
    }
}
