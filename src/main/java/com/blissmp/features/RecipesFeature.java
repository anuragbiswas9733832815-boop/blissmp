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
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.ShapedRecipe;

import java.util.ArrayList;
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
 * <p>Skript shaped recipes are material-based, so ingredients that are custom
 * items (the nautilus fragment/repair/revive items) map to their base material
 * — identical to the original behaviour.</p>
 */
public final class RecipesFeature implements Feature {

    private static final String TRADER_SKIN =
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYmY2MjRhNDRlNzdiOTVkYmUxY2M3MzU1MzY5NTNlODQwYmE2YzE5YjAxNTdjNTQ5ZDliODI1MzQ2NDhjOGNlNCJ9fX0=";
    private static final String UPGRADER_SKIN =
            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZDk5MmU0YThmNDNjNzdhYzJlMmQ3OTJkOTYwNGY2MWYzNDM4N2M4NzdhYmEzNzEyZTQwNDdiNzQwYzU3OCJ9fX0=";

    private BlissMP plugin;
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
        buildItems();
        plugin.getCommands().register(new RecipeCommand(),
                "recipe", "blissgems:recipe");

        // on load: wait 5 seconds, then register the recipes
        Bukkit.getScheduler().runTaskLater(plugin, this::registerInitialRecipes, 100L);
    }

    @Override
    public void disable() {
        // Recipes live only in the in-memory recipe book; nothing to clean up
        // (the original scripts did not remove them on stop either).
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
            meta.setCustomModelData(cmd);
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
    }

    private void registerShapedChoices(String id, ItemStack result,
                                       String[] shape, Map<Character, RecipeChoice> ingredients) {
        NamespacedKey key = new NamespacedKey(plugin, id.toLowerCase(Locale.ROOT));
        Bukkit.removeRecipe(key);
        ShapedRecipe recipe = new ShapedRecipe(key, result.clone());
        recipe.shape(shape);
        ingredients.forEach(recipe::setIngredient);
        Bukkit.addRecipe(recipe);
    }

    private void removeRecipe(String id) {
        Bukkit.removeRecipe(new NamespacedKey(plugin, id.toLowerCase(Locale.ROOT)));
    }

    // ------------------------------------------------------------------
    // /recipe command
    // ------------------------------------------------------------------

    private static void broadcast(String message) {
        var component = Text.parse(message);
        for (var player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(component);
        }
        Bukkit.getConsoleSender().sendMessage(component);
    }

    private final class RecipeCommand implements CommandManager.CommandHandler {

        @Override
        public boolean execute(org.bukkit.command.CommandSender sender, String label,
                               String[] args) {
            if (args.length < 2) {
                return true;
            }
            String target = args[0].toLowerCase(Locale.ROOT);
            String state = args[1].toUpperCase(Locale.ROOT);
            switch (target) {
                case "upgrader" -> {
                    if (state.equals("ON")) {
                        Vars.set("Upgrader", true);
                        broadcast("&e(i)&f. <##ACFF82>&lᴜᴘɢʀᴀᴅᴇʀ &erecipe is now &a&lenabled");
                        registerUpgraderRecipe();
                    } else if (state.equals("OFF")) {
                        removeRecipe("upgrader");
                        Vars.set("Upgrader", false);
                        broadcast("&e(i)&f. <##ACFF82>&lᴜᴘɢʀᴀᴅᴇʀ &erecipe is now &c&ldisabled");
                    }
                }
                case "trader" -> {
                    if (state.equals("ON")) {
                        Vars.set("Trader", true);
                        broadcast("&e(i)&f. <##E9C2FF>&lᴛʀᴀᴅᴇʀ &erecipe is now &a&lenabled");
                        registerTraderRecipe();
                    } else if (state.equals("OFF")) {
                        broadcast("&e(i)&f. <##E9C2FF>&lᴛʀᴀᴅᴇʀ &erecipe is now &c&ldisabled");
                        Vars.set("Trader", false);
                        removeRecipe("trader");
                    }
                }
                case "repair" -> {
                    if (state.equals("ON")) {
                        Vars.set("RepairKit", true);
                        broadcast("&e(i)&f. &7&lʀᴇᴘᴀɪʀ ᴋɪᴛ &erecipe is now &a&lenabled");
                        registerRepairRecipe();
                    } else if (state.equals("OFF")) {
                        broadcast("&e(i)&f. &7&lʀᴇᴘᴀɪʀ ᴋɪᴛ &erecipe is now &c&ldisabled");
                        Vars.set("RepairKit", false);
                        removeRecipe("repairkit");
                    }
                }
                case "restoration" -> {
                    if (state.equals("ON")) {
                        Vars.set("Restoration", true);
                        broadcast("&e(i)&f. &dRestoration &fItem recipe is now &aenabled");
                        registerRestorationRecipe();
                    } else if (state.equals("OFF")) {
                        broadcast("&e(i)&f. &dRestoration &fItem recipe is now &cdisabled");
                        Vars.set("Restoration", false);
                        removeRecipe("restorationitem");
                    }
                }
                default -> {
                }
            }
            return true;
        }

        @Override
        public List<String> tabComplete(org.bukkit.command.CommandSender sender,
                                        String label, String[] args) {
            if (args.length == 1) {
                return filter(args[0], List.of("upgrader", "trader", "repair", "restoration"));
            }
            if (args.length == 2) {
                String target = args[0].toLowerCase(Locale.ROOT);
                if (target.equals("upgrader") || target.equals("trader")
                        || target.equals("repair") || target.equals("restoration")) {
                    return filter(args[1], List.of("ON", "OFF"));
                }
            }
            return List.of();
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
