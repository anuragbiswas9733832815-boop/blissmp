package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import com.destroystokyo.paper.profile.ProfileProperty;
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
