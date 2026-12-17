package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Gems/gold.sk} — the Gold Gem: harvesting enemy gems
 * on lethal hits (whitelist-gated via {@code /victim}), the absorbing
 * gem item (prismarine crystals, CMD4000+bitmask, {@code harvested:} /
 * {@code selected:} lore fields), passive buffs every3 seconds, the
 * per-fragment combat bonuses (fire ignite, puff immunities, life undead
 * bonus + wither cancel, astra phase, flux conduction/creeper guard),
 * {@code /changeselected}, {@code /mugmswitch}, the stage preview GUI
 * ({@code /goldgemgui}), and {@code /testSky}.
 *
 * <p>Skript quirks kept: the absorption {@code {_absHearts}} local is
 * computed but never used; {@code BCSecs} is undefined in the source (the
 * affected lines would parse-error) and is ported as seconds→ticks when
 * the config value exists, skipped otherwise; the custom {@code add
 * velocity/rotation} NMS effect at the file's end has no callers here and
 * lives in {@code ShakeDebugFeature} (made public); the flux shot flags
 * key projectiles by {@code String.valueOf(entity)}, matching how flux.sk
 * will read them.</p>
 */
public final class GoldGemFeature implements Feature {

    private static final String[] TAB_GEMS = {
            "strength", "fire", "speed", "wealth", "flux", "astra",
            "life", "puff"};
    private static final int BASE_CMD = 4000;

    private Listener listener;
    private BukkitTask passiveTask;

    @Override
    public String name() {
        return "Gems/gold.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        listener = new GoldListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        CommandManager commands = plugin.getCommands();
        commands.register(victimHandler(), "victim", "blissgems:victim");
        commands.register(changeSelectedHandler(), "changeselected",
                "changegemselected", "goldengem:changeselected");
        commands.register(mugmSwitchHandler(), "mugmswitch");
        commands.register(goldGuiHandler(), "goldgemgui");
        commands.register(testSkyHandler(), "testsky");

        // every3 seconds — passive buffs from harvested fragments
        passiveTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::tickPassives, 60L, 60L);
        com.blissmp.features.dev.MenuFeature.goldGuiHook = GoldGemFeature::openGoldGemGUI;
    }

    private static final Set<Inventory> OPEN_GOLD_GUIS =
            Collections.newSetFromMap(new WeakHashMap<>());

    @Override
    public void disable() {
        com.blissmp.features.dev.MenuFeature.goldGuiHook = null;
        OPEN_GOLD_GUIS.clear();
        if (passiveTask != null) {
            passiveTask.cancel();
            passiveTask = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private static void send(Player player, String legacy) {
        player.sendMessage(Text.mm(legacy));
    }

    private static void broadcast(String legacy) {
        Component component = Text.mm(legacy);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(component);
        }
    }

    private static boolean isTrue(Object v) {
        return Boolean.TRUE.equals(v);
    }

    /** {@code goldGemDisplayName(gem)} */
    static String goldGemDisplayName(String gem) {
        if (gem == null) {
            return "";
        }
        return switch (gem) {
            case "astra" -> "<##A01FFF>&lᴀsᴛʀᴀ";
            case "wealth" -> "<##0EC912>&lᴡᴇᴀʟᴛʜ";
            case "puff" -> "<##EFEFEF>&lᴘᴜғғ";
            case "speed" -> "<##FEFD17>&lsᴘᴇᴇᴅ";
            case "life" -> "<##FE04B4>&lʟɪғᴇ";
            case "strength" -> "<##F10103>&lsᴛʀᴇɴɢᴛʜ";
            case "flux" -> "<##5ED7FF>&lғʟᴜx";
            case "fire" -> "<##FE8120>&lғɪʀᴇ";
            default -> gem;
        };
    }

    /** {@code gemOrGold(i)} */
    static String gemOrGold(ItemStack item) {
        if (Bliss.isGoldGem(item)) {
            String sel = Bliss.goldGemField(item, "selected");
            return sel.isEmpty() ? "" : sel;
        }
        return Bliss.getGem(item);
    }

    /** {@code tierOrGold(i)} */
    static int tierOrGold(ItemStack item) {
        if (Bliss.isGoldGem(item)) {
            return 2;
        }
        return Bliss.getTier(item);
    }

    /** {@code energyOrGold(i)} — config default0 when unset. */
    static int energyOrGold(ItemStack item) {
        if (Bliss.isGoldGem(item)) {
            Object cfg = Vars.get("bcfg::goldgem::goldgem-energy");
            return cfg instanceof Number n ? n.intValue() : 0;
        }
        Integer energy = Bliss.getEnergy(item);
        return energy == null ? 0 : energy;
    }

    /** {@code isGoldLocked(p)} */
    static boolean isGoldLocked(Player player) {
        return isTrue(Vars.getTemp(
                "-GoldLocked::" + player.getUniqueId()));
    }

    /** {@code goldGemIndex(list)} — bit mask. */
    static int goldGemIndex(List<String> list) {
        int n = 0;
        if (list.contains("strength")) {
            n += 1;
        }
        if (list.contains("fire")) {
            n += 2;
        }
        if (list.contains("speed")) {
            n += 4;
        }
        if (list.contains("wealth")) {
            n += 8;
        }
        if (list.contains("flux")) {
            n += 16;
        }
        if (list.contains("astra")) {
            n += 32;
        }
        if (list.contains("life")) {
            n += 64;
        }
        if (list.contains("puff")) {
            n += 128;
        }
        return n;
    }

    /** {@code nextGoldGem(list, current)} — circular next. */
    static String nextGoldGem(List<String> list, String current) {
        if (list.isEmpty()) {
            return "";
        }
        boolean found = false;
        for (String value : list) {
            if (found) {
                return value;
            }
            if (value.equals(current)) {
                found = true;
            }
        }
        return list.get(0);
    }

    /** {@code buildGoldGem(harvested, selected)} */
    static ItemStack buildGoldGem(List<String> harvested,
                                  String selected) {
        int index = goldGemIndex(harvested);
        int cmd = BASE_CMD + index;
        ItemStack item = new ItemStack(Material.PRISMARINE_CRYSTALS);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(
                    "&x&F&6&C&5&0&0&lɢᴏʟᴅ &x&F&F&D&7&7&3ɢᴇᴍ"));
            List<net.kyori.adventure.text.Component> lore =
                    new ArrayList<>();
            String[] lines = {
                    "&f&lᴡᴀᴛᴄʜ ᴛʜᴇ ʟɪɴᴇs ᴏғ ʀᴇᴀʟɪᴛʏ ғʀᴀʏ ᴀs ᴇɪɢʜᴛ "
                            + "sᴏᴜʟs ʙᴇᴄᴏᴍᴇ ᴏɴᴇ",
                    "&8(Dormant)",
                    "&f(&x&8&B&6&5&D&DMythic&f)",
                    "",
                    "&x&F&6&C&5&0&0🔮 &x&F&F&D&7&7&3ᴘᴀssɪᴠᴇs",
                    "&7- &x&B&C&B&C&B&C&keeeeeee21ff",
                    "&7- &x&B&C&B&C&B&C&ke214gfkff",
                    "&7- &x&B&C&B&C&B&C&keskibidf",
                    "&7- &x&B&C&B&C&B&C&keadsdkoesf",
                    "",
                    "&x&F&6&C&5&0&0🔮 &x&F&F&7&C&0&0&lᴀʙɪʟɪᴛʏ",
                    "&7- &x&F&F&7&C&0&0&keeeeeee21fa",
                    "",
                    "&x&F&6&C&5&0&0🔮 &x&F&F&B&B&0&2&lᴘᴏᴡᴇʀѕ",
                    "&7- &x&F&F&D&A&7&6&keedsqa",
                    "&7- &x&F&F&D&A&7&6&keedsqaad",
                    "",
                    "&7- &x&F&F&7&C&0&0&keeeeeee",
                    "&7- &F&F&9&9&9&keedsqa"};
            for (String line : lines) {
                lore.add(Text.mm(line));
            }
            StringBuilder joined = new StringBuilder();
            for (int i = 0; i < harvested.size(); i++) {
                if (i > 0) {
                    joined.append(',');
                }
                joined.append(harvested.get(i));
            }
            lore.add(Text.mm("&8harvested:" + joined));
            lore.add(Text.mm("&8selected:" + selected));
            meta.lore(lore);
            meta.setCustomModelData(cmd);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag
                    .HIDE_ENCHANTS);
            item.addUnsafeEnchantment(Enchantment.MENDING, 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    /** {@code goldGemHarvestList(index)} — bitmask → fragment list. */
    static List<String> goldGemHarvestList(int index) {
        List<String> h = new ArrayList<>();
        int n = index;
        String[] order = {"strength", "fire", "speed", "wealth", "flux",
                "astra", "life", "puff"};
        for (String gem : order) {
            if (n % 2 == 1) {
                h.add(gem);
            }
            n = n / 2;
        }
        return h;
    }

    /** {@code GiveGoldGem(p)} — absorbs the first gem in the inventory. */
    public static void giveGoldGem(Player p) {
        List<String> harvested = new ArrayList<>();
        String selected = "";
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null || !Bliss.isGem(item)) {
                continue;
            }
            String absorbed = Bliss.getGem(item);
            if (absorbed != null && !absorbed.isEmpty()) {
                harvested.add(absorbed);
                selected = absorbed;
            }
            p.getInventory().setItem(i, null);
            break;
        }
        p.getInventory().addItem(buildGoldGem(harvested, selected));
        send(p, "<##F6C500>🔮 &aYou have been granted the "
                + "&6&lGOLD GEM&a!");
        if (!selected.isEmpty()) {
            send(p, "<##F6C500>🔮 &7Your "
                    + goldGemDisplayName(selected)
                    + "&7 gem was absorbed into it.");
        }
    }

    /** {@code victimGoldTarget(victim, gg)} — unharvested gem to steal. */
    static ItemStack victimGoldTarget(Player victim, ItemStack gg) {
        String hf = Bliss.goldGemField(gg, "harvested");
        List<String> list = new ArrayList<>();
        if (hf != null && !hf.isEmpty()) {
            for (String part : hf.split(",")) {
                list.add(part);
            }
        }
        for (ItemStack item : victim.getInventory().getContents()) {
            if (item == null || !Bliss.isGem(item)) {
                continue;
            }
            String t = Bliss.getGem(item);
            if (t != null && !t.isEmpty() && !list.contains(t)) {
                return item;
            }
        }
        return null;
    }

    /** {@code BCSecs(x)} — undefined in source; seconds → ticks. */
    private static Long bcSecs(String configKey) {
        Object cfg = Vars.get(configKey);
        if (cfg instanceof Number n) {
            return (long) (n.doubleValue() * 20);
        }
        return null; // source line parse-errors when unset — skip
    }

    private static double cfg(String key) {
        Object cfg = Vars.get(key);
        return cfg instanceof Number n ? n.doubleValue() : Double.NaN;
    }

    // ------------------------------------------------------------------
    // harvest
    // ------------------------------------------------------------------

    /** {@code GoldGemHarvest(attacker, victim, victimGem)} */
    static void goldGemHarvest(Player attacker, Player victim,
                               ItemStack victimGem) {
        String gtype = Bliss.getGem(victimGem);
        if (gtype == null || gtype.isEmpty()) {
            return;
        }
        // remove the gem from the victim
        ItemStack[] contents = victim.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] != null && contents[i].isSimilar(victimGem)) {
                victim.getInventory().setItem(i, null);
                break;
            }
        }
        double maxhp = victim.getAttribute(Attribute.MAX_HEALTH)
                .getValue();
        victim.setHealth(Math.min(40.0, maxhp)); // Skript min(20 hearts, maxhp) = 40 HP
        double hold = cfg("bcfg::goldgem::goldgem-harvest-hold-ticks");
        double delay = cfg("bcfg::goldgem"
                + "::goldgem-harvest-final-delay-ticks");
        if (!Double.isNaN(hold) && !Double.isNaN(delay)) {
            victim.setNoDamageTicks((int) (hold + delay + 10));
        }
        if (isTrue(Vars.getTemp(
                "-Options::GoldGem::LockVictimGem"))) {
            Vars.setTemp("-GoldLocked::" + victim.getUniqueId(), true);
            List<Object> lockedBy = Vars.getTempList(
                    "-GoldLockedBy::" + attacker.getUniqueId() + "::*");
            List<Object> copy = lockedBy == null
                    ? new ArrayList<>() : new ArrayList<>(lockedBy);
            copy.add(victim.getUniqueId().toString());
            Vars.setTemp("-GoldLockedBy::" + attacker.getUniqueId()
                    + "::*", copy);
            send(victim, "<##F6C500>🔮 &cYour gem was fully harvested! "
                    + "You can't get a new gem until your harvester "
                    + "dies.");
        }
        // absorb the fragment into the attacker's gold gem
        ItemStack[] attackerContents = attacker.getInventory()
                .getContents();
        for (int i = 0; i < attackerContents.length; i++) {
            ItemStack loopItem = attackerContents[i];
            if (loopItem == null || !Bliss.isGoldGem(loopItem)) {
                continue;
            }
            String hf = Bliss.goldGemField(loopItem, "harvested");
            List<String> harvested = new ArrayList<>();
            if (hf != null && !hf.isEmpty()) {
                for (String part : hf.split(",")) {
                    harvested.add(part);
                }
            }
            harvested.add(gtype);
            String selected = Bliss.goldGemField(loopItem, "selected");
            if (selected.isEmpty()) {
                selected = gtype;
            }
            attacker.getInventory().setItem(i,
                    buildGoldGem(harvested, selected));
            break;
        }
        send(attacker, "<##F6C500>🔮 &6&lHARVEST! &r&7You harvested the "
                + goldGemDisplayName(gtype)
                + "&7 gem from &f" + victim.getName());
        broadcast("<##F6C500>🔮 &6&l" + attacker.getName()
                + " &7harvested the " + goldGemDisplayName(gtype)
                + "&7 gem from &f" + victim.getName() + "&7!");
        Vars.setTemp("-HarvestedBy::" + victim.getUniqueId(), attacker);
        // GoldGemHarvestAnimation — `stop` (no-op) in the source
        Vars.setTemp("-GoldHarvestKill::" + victim.getUniqueId(), true);
    }

    // ------------------------------------------------------------------
    // passives (every3 seconds)
    // ------------------------------------------------------------------

    private void tickPassives() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            ItemStack gg = Bliss.goldGemOf(player);
            if (gg == null) {
                continue;
            }
            if (Bliss.isDisabled(player)) {
                continue;
            }
            String hf = Bliss.goldGemField(gg, "harvested");
            List<String> h = new ArrayList<>();
            if (hf != null && !hf.isEmpty()) {
                for (String part : hf.split(",")) {
                    h.add(part);
                }
            }
            if (h.contains("fire")) {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.FIRE_RESISTANCE, 80, 0,
                        true, false, true), true);
            }
            if (h.contains("speed")) {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.SPEED, 80, 0,
                        true, false, true), true);
                if (isTrue(Vars.getTemp("-speed::dolphingrace"))
                        && player.isSwimming()) {
                    ItemStack boots = player.getInventory().getBoots();
                    if (boots == null || boots.getType().isAir()) {
                        Long ticks = bcSecs("bcfg::goldgem"
                                + "::dur-every02second-1");
                        if (ticks != null) {
                            player.addPotionEffect(new PotionEffect(
                                    PotionEffectType.DOLPHINS_GRACE,
                                    (int) (long) ticks, 0));
                        }
                    } else if (!boots.containsEnchantment(
                            Enchantment.DEPTH_STRIDER)) {
                        Long ticks = bcSecs("bcfg::goldgem"
                                + "::dur-every02second-2");
                        if (ticks != null) {
                            player.addPotionEffect(new PotionEffect(
                                    PotionEffectType.DOLPHINS_GRACE,
                                    (int) (long) ticks, 0));
                        }
                    }
                }
            }
            if (h.contains("strength")) {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.STRENGTH, 80, 0,
                        true, false, true), true);
            }
            if (h.contains("wealth")) {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.LUCK, 80, 0,
                        true, false, true), true);
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.HERO_OF_THE_VILLAGE, 80, 1,
                        true, false, true), true);
            }
            if (h.contains("flux")) {
                player.removePotionEffect(PotionEffectType.SLOWNESS);
                player.removePotionEffect(PotionEffectType.HUNGER);
                player.removePotionEffect(PotionEffectType.WEAKNESS);
            }
        }
    }

    // ------------------------------------------------------------------
    // preview GUI
    // ------------------------------------------------------------------

    /** {@code goldGemPreviewItem(index)} */
    static ItemStack goldGemPreviewItem(int index) {
        List<String> harvested = goldGemHarvestList(index);
        ItemStack item = buildGoldGem(harvested, "");
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            List<net.kyori.adventure.text.Component> lore =
                    new ArrayList<>(meta.lore() == null
                            ? List.of() : meta.lore());
            lore.add(Text.mm(""));
            lore.add(Text.mm("&e&l[Preview] &7Index: &f" + index
                    + " &7CMD: &f" + (BASE_CMD + index)));
            List<String> names = new ArrayList<>();
            for (String fragment : harvested) {
                names.add(goldGemDisplayName(fragment));
            }
            if (names.isEmpty()) {
                lore.add(Text.mm("&e[Preview] &7Fragments: &8none"));
            } else {
                lore.add(Text.mm("&e[Preview] &7Fragments: &f"
                        + String.join(", ", names)));
            }
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    /** {@code openGoldGemGUI(p, page)} */
    public static void openGoldGemGUI(Player p, int page) {
        int perPage = 45;
        int totalPages = 255 / perPage + 1;
        if (page < 1) {
            page = 1;
        }
        if (page > totalPages) {
            page = totalPages;
        }
        final int pageFinal = page;
        Inventory gui = Bukkit.createInventory(null, 54, Text.mm(
                "<##F6C500>&lGold Gem &7Stages &8(" + page + "/"
                        + totalPages + ")"));
        int start = (page - 1) * perPage;
        int slot = 0;
        for (int loop = 1; loop <= perPage; loop++) {
            int index = start + (loop - 1);
            if (index <= 255) {
                gui.setItem(slot, goldGemPreviewItem(index));
            }
            slot++;
        }
        for (int loop = 1; loop <= 9; loop++) {
            ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
            ItemMeta meta = pane.getItemMeta();
            if (meta != null) {
                meta.displayName(Text.mm(" "));
                pane.setItemMeta(meta);
            }
            gui.setItem(44 + loop, pane);
        }
        if (page > 1) {
            gui.setItem(45, named(new ItemStack(Material.ARROW),
                    "&a&l← Previous Page"));
        }
        ItemStack info = new ItemStack(Material.PAPER);
        ItemMeta infoMeta = info.getItemMeta();
        if (infoMeta != null) {
            infoMeta.displayName(Text.mm("&e&lPage " + page + " &7/ "
                    + totalPages));
            infoMeta.lore(List.of(Text.mm("&7256 possible gold gem "
                    + "stages"),
                    Text.mm("&7(every harvested-gem combination)")));
            info.setItemMeta(infoMeta);
        }
        gui.setItem(49, info);
        if (page < totalPages) {
            gui.setItem(53, named(new ItemStack(Material.ARROW),
                    "&a&lNext Page →"));
        }
        Vars.setTemp("-GoldGemGUIPage::" + p.getUniqueId(), pageFinal);
        OPEN_GOLD_GUIS.add(gui);
        p.openInventory(gui);
    }

    private static ItemStack named(ItemStack base, String name) {
        ItemStack item = base.clone();
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    // ------------------------------------------------------------------
    // commands
    // ------------------------------------------------------------------

    private CommandManager.CommandHandler victimHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                victimCommand(player, args);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                if (args.length <= 1) {
                    return List.of("add", "remove", "list");
                }
                if (args.length == 2) {
                    return playerNames();
                }
                return List.of();
            }
        };
    }

    private void victimCommand(Player player, String[] args) {
        if (Bliss.goldGemOf(player) == null) {
            send(player, "<##F6C500>🔮 &cYou need a Gold Gem to use "
                    + "this command!");
            return;
        }
        if (args.length == 0) {
            sendVictimUsage(player);
            return;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "list" -> victimList(player);
            case "add" -> {
                if (args.length < 2) {
                    send(player, "&cUsage: /victim add <player>");
                    return;
                }
                victimAdd(player, args[1]);
            }
            case "remove" -> {
                if (args.length < 2) {
                    send(player, "&cUsage: /victim remove <player>");
                    return;
                }
                victimRemove(player, args[1]);
            }
            default -> sendVictimUsage(player);
        }
    }

    private void sendVictimUsage(Player player) {
        send(player, "<##F6C500>🔮 &aVictim Whitelist Usage:");
        send(player, "&7  /victim list &8- view your whitelist");
        send(player, "&7  /victim add <player> &8- add player to "
                + "whitelist");
        send(player, "&7  /victim remove <player> &8- remove player "
                + "from whitelist");
        send(player, "&7&oNote: Leave list empty to allow harvesting "
                + "from anyone");
    }

    private void victimList(Player p) {
        String uuid = p.getUniqueId().toString();
        List<Object> victims = Vars.getTempList(
                "-VictimWhitelist::" + uuid + "::*");
        if (victims == null || victims.isEmpty()) {
            send(p, "<##F6C500>🔮 &7Your whitelist is empty. "
                    + "&aYou can harvest from anyone.");
            return;
        }
        send(p, "<##F6C500>🔮 &7Harvest Whitelist (&a"
                + victims.size() + "&7):");
        for (Object entry : victims) {
            String name = entry instanceof org.bukkit.OfflinePlayer off
                    ? off.getName() : String.valueOf(entry);
            if (name != null) {
                send(p, "&7  • &f" + name);
            }
        }
    }

    private void victimAdd(Player p, String targetName) {
        String uuid = p.getUniqueId().toString();
        org.bukkit.OfflinePlayer target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(targetName);
        }
        if (target == null) {
            send(p, "<##F6C500>🔮 &cPlayer &f" + targetName + " &chas never joined this server.");
            return;
        }
        if (target.getUniqueId().equals(p.getUniqueId())) {
            send(p, "<##F6C500>🔮 &cYou can't add yourself to your "
                    + "whitelist!");
            return;
        }
        List<Object> list = Vars.getTempList(
                "-VictimWhitelist::" + uuid + "::*");
        List<Object> copy = list == null ? new ArrayList<>()
                : new ArrayList<>(list);
        if (!containsOffline(copy, target.getUniqueId())) {
            copy.add(target);
        }
        Vars.setTemp("-VictimWhitelist::" + uuid + "::*", copy);
        send(p, "<##F6C500>🔮 &aAdded &f" + targetName + " &ato your "
                + "harvest whitelist.");
    }

    private void victimRemove(Player p, String targetName) {
        String uuid = p.getUniqueId().toString();
        org.bukkit.OfflinePlayer target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(targetName);
        }
        if (target == null) {
            send(p, "<##F6C500>🔮 &c" + targetName
                    + " &cis not on your whitelist.");
            return;
        }
        final UUID targetId = target.getUniqueId();
        List<Object> list = Vars.getTempList(
                "-VictimWhitelist::" + uuid + "::*");
        if (list == null
                || !containsOffline(list, targetId)) {
            send(p, "<##F6C500>🔮 &c" + targetName
                    + " &cis not on your whitelist.");
            return;
        }
        List<Object> copy = new ArrayList<>(list);
        copy.removeIf(entry -> sameOffline(entry, targetId));
        Vars.setTemp("-VictimWhitelist::" + uuid + "::*", copy);
        send(p, "<##F6C500>🔮 &aRemoved &f" + targetName
                + " &afrom your harvest whitelist.");
    }

    private static boolean sameOffline(Object entry, UUID id) {
        if (entry instanceof org.bukkit.OfflinePlayer offline) {
            return offline.getUniqueId().equals(id);
        }
        return String.valueOf(entry).equals(id.toString());
    }

    private static boolean containsOffline(List<Object> list, UUID id) {
        for (Object entry : list) {
            if (sameOffline(entry, id)) {
                return true;
            }
        }
        return false;
    }

    /** {@code isVictimWhitelisted(harvester, victim)} */
    static boolean isVictimWhitelisted(Player harvester, Player victim) {
        List<Object> victims = Vars.getTempList(
                "-VictimWhitelist::" + harvester.getUniqueId()
                        + "::*");
        if (victims == null || victims.isEmpty()) {
            return true;
        }
        return containsOffline(victims, victim.getUniqueId());
    }

    private CommandManager.CommandHandler changeSelectedHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                changeSelected(player, args);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                return args.length <= 1 ? List.of(TAB_GEMS) : List.of();
            }
        };
    }

    private void changeSelected(Player player, String[] args) {
        ItemStack gg = Bliss.goldGemOf(player);
        if (gg == null) {
            send(player, "<##F6C500>🔮 &cYou need the Gold Gem "
                    + "somewhere in your inventory!");
            return;
        }
        if (args.length == 0) {
            return;
        }
        String target = args[0].toLowerCase(Locale.ROOT);
        String hf = Bliss.goldGemField(gg, "harvested");
        List<String> harvested = new ArrayList<>();
        if (hf != null && !hf.isEmpty()) {
            for (String part : hf.split(",")) {
                harvested.add(part);
            }
        }
        if (!harvested.contains(target)) {
            send(player, "<##F6C500>🔮 &cYou haven't harvested the "
                    + goldGemDisplayName(target) + "&c gem yet!");
            if (player.hasPermission("op") || player.isOp()) {
                send(player, "<##F6C500>🔮 &8[debug] raw harvested "
                        + "field: '" + hf + "'");
            }
            return;
        }
        replaceGoldGem(player, gg, buildGoldGem(harvested, target));
        send(player, "<##F6C500>🔮 &aActive gem switched to "
                + goldGemDisplayName(target));
        player.playSound(player.getLocation(),
                "block.amethyst_block.resonate", 1.0f, 1.2f);
    }

    /** Replace the matching gold gem item in the inventory. */
    private static void replaceGoldGem(Player player, ItemStack match,
                                       ItemStack replacement) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] != null && contents[i].isSimilar(match)) {
                player.getInventory().setItem(i, replacement);
                return;
            }
        }
    }

    private CommandManager.CommandHandler mugmSwitchHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (sender instanceof Player player) {
                    mugmSwitch(player);
                }
                return true;
            }
        };
    }

    private void mugmSwitch(Player player) {
        ItemStack gg = Bliss.goldGemOf(player);
        if (gg == null) {
            send(player, "<##F6C500>🔮 &cYou need the Gold Gem "
                    + "somewhere in your inventory!");
            return;
        }
        String hf = Bliss.goldGemField(gg, "harvested");
        if (hf == null || hf.isEmpty()) {
            send(player, "<##F6C500>🔮 &cYou haven't harvested any "
                    + "gems yet!");
            return;
        }
        List<String> harvested = new ArrayList<>();
        for (String part : hf.split(",")) {
            harvested.add(part);
        }
        String current = Bliss.goldGemField(gg, "selected");
        String randomGem;
        if (harvested.size() == 1) {
            randomGem = harvested.get(0);
        } else {
            randomGem = harvested.get(0);
            for (int i = 0; i < 20; i++) {
                randomGem = harvested.get(
                        ThreadLocalRandom.current()
                                .nextInt(harvested.size()));
                if (!randomGem.equals(current)) {
                    break;
                }
            }
        }
        replaceGoldGem(player, gg, buildGoldGem(harvested, randomGem));
        send(player, "<##F6C500>🔮 &aRandomly switched to "
                + goldGemDisplayName(randomGem));
        player.playSound(player.getLocation(),
                "block.amethyst_block.resonate", 1.0f, 1.2f);
    }

    private CommandManager.CommandHandler goldGuiHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                if (args.length > 0) {
                    try {
                        openGoldGemGUI(player,
                                Integer.parseInt(args[0]));
                        return true;
                    } catch (NumberFormatException ignored) {
                        // fall through to page1
                    }
                }
                openGoldGemGUI(player, 1);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                return args.length <= 1
                        ? List.of("1", "2", "3", "4", "5", "6")
                        : List.of();
            }
        };
    }

    private CommandManager.CommandHandler testSkyHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (sender instanceof Player player) {
                    testSky(player.getLocation());
                }
                return true;
            }
        };
    }

    /** {@code testSky(l)} */
    private void testSky(org.bukkit.Location l) {
        org.bukkit.Location spawnAt = new org.bukkit.Location(
                l.getWorld(), l.getX(), l.getY() + 40, l.getZ());
        ItemDisplay e = spawnAt.getWorld().spawn(spawnAt,
                ItemDisplay.class);
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setCustomModelData(570);
            item.setItemMeta(meta);
        }
        e.setItemStack(item);
        e.setTransformation(new Transformation(
                new Vector3f(0, 0, 0), new Quaternionf(),
                new Vector3f(-600, -600, -600),
                new Quaternionf()));
        e.setViewRange(10);
        e.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
        Long ticks = bcSecs("bcfg::goldgem::len-testSky-1");
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(),
                e::remove, ticks == null ? 1L : ticks);
    }

    private static List<String> playerNames() {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return names;
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class GoldListener implements Listener {

        /** Lethal hit → harvest the victim's unharvested gem. */
        @EventHandler(ignoreCancelled = true)
        public void onLethal(EntityDamageByEntityEvent event) {
            if (!(event.getDamager() instanceof Player attacker)) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (attacker.equals(victim)) {
                return;
            }
            if (victim.getGameMode() != GameMode.SURVIVAL
                    && victim.getGameMode() != GameMode.ADVENTURE) {
                return;
            }
            ItemStack gg = Bliss.goldGemOf(attacker);
            if (gg == null) {
                return;
            }
            if (!isVictimWhitelisted(attacker, victim)) {
                return;
            }
            if (event.getFinalDamage() <= victim.getHealth()) {
                return;
            }
            ItemStack vgem = victimGoldTarget(victim, gg);
            if (vgem == null) {
                return;
            }
            event.setCancelled(true);
            goldGemHarvest(attacker, victim, vgem);
        }

        /** Harvest kill — death message. */
        @EventHandler
        public void onHarvestDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            if (!Vars.isTempSet(
                    "-GoldHarvestKill::" + victim.getUniqueId())) {
                return;
            }
            Vars.deleteTemp(
                    "-GoldHarvestKill::" + victim.getUniqueId());
            if (Vars.isTempSet(
                    "-HarvestedBy::" + victim.getUniqueId())) {
                event.deathMessage(Text.mm(
                        victim.getName() + "'s soul was repurposed"));
                Vars.deleteTemp(
                        "-HarvestedBy::" + victim.getUniqueId());
            }
        }

        /** Death — reset gold gems in inv/drops, unlock victims. */
        @EventHandler
        public void onDeathReset(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            List<String> none = new ArrayList<>();
            ItemStack[] contents = victim.getInventory().getContents();
            for (int i = 0; i < contents.length; i++) {
                if (contents[i] != null
                        && Bliss.isGoldGem(contents[i])) {
                    victim.getInventory().setItem(i,
                            buildGoldGem(none, ""));
                }
            }
            List<ItemStack> goldDrops = new ArrayList<>();
            for (ItemStack drop : event.getDrops()) {
                if (Bliss.isGoldGem(drop)) {
                    goldDrops.add(drop);
                }
            }
            for (ItemStack drop : goldDrops) {
                event.getDrops().remove(drop);
                event.getDrops().add(buildGoldGem(none, ""));
            }
            List<Object> lockedBy = Vars.getTempList(
                    "-GoldLockedBy::" + victim.getUniqueId() + "::*");
            if (lockedBy != null) {
                for (Object entry : lockedBy) {
                    Vars.deleteTemp("-GoldLocked::" + entry);
                }
            }
            Vars.deleteTemp(
                    "-GoldLockedBy::" + victim.getUniqueId() + "::*");
        }

        /** Fire fragment — ignite on melee (15%). */
        @EventHandler(ignoreCancelled = true)
        public void onFireMelee(EntityDamageByEntityEvent event) {
            if (event.getCause()
                    != EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                return;
            }
            if (!(event.getDamager() instanceof Player attacker)) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (attacker.equals(victim)) {
                return;
            }
            if (Bliss.isDisabled(attacker)) {
                return;
            }
            if (!Bliss.goldGemHasGem(attacker, "fire")) {
                return;
            }
            if (ThreadLocalRandom.current().nextInt(100) < 15) {
                victim.setFireTicks(80);
            }
        }

        /** Fire fragment — ignite arrows (15%). */
        @EventHandler
        public void onFireShoot(EntityShootBowEvent event) {
            if (!(event.getEntity() instanceof Player shooter)) {
                return;
            }
            if (Bliss.isDisabled(shooter)) {
                return;
            }
            if (!(event.getProjectile() instanceof Projectile)) {
                return;
            }
            if (!Bliss.goldGemHasGem(shooter, "fire")) {
                return;
            }
            if (ThreadLocalRandom.current().nextInt(100) < 15) {
                event.getProjectile().setFireTicks(80);
            }
        }

        /** Puff fragment — fall damage cancel. */
        @EventHandler
        public void onPuffFall(EntityDamageEvent event) {
            if (event.getCause()
                    != EntityDamageEvent.DamageCause.FALL) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (Bliss.goldGemHasGem(victim, "puff")) {
                event.setCancelled(true);
            }
        }

        /** Puff fragment — sculk tendrils cancel. */
        @EventHandler
        public void onPuffSculk(GenericGameEvent event) {
            if (event.getEvent()
                    != org.bukkit.GameEvent
                    .SCULK_SENSOR_TENDRILS_CLICKING) {
                return;
            }
            if (!(event.getEntity() instanceof Player player)) {
                return;
            }
            if (Bliss.goldGemHasGem(player, "puff")) {
                event.setCancelled(true);
            }
        }

        /** Puff fragment — farmland trample cancel. */
        @EventHandler
        public void onPuffTrample(EntityInteractEvent event) {
            if (!(event.getEntity() instanceof Player player)) {
                return;
            }
            if (Bliss.isDisabled(player)) {
                return;
            }
            if (Bliss.goldGemHasGem(player, "puff")) {
                event.setCancelled(true);
            }
        }

        /** Life fragment — bonus vs undead (+dust), wither cancel. */
        @EventHandler(ignoreCancelled = true)
        public void onLifeDamage(EntityDamageByEntityEvent event) {
            if (event.getCause()
                    != EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                return;
            }
            if (!(event.getDamager() instanceof Player attacker)) {
                return;
            }
            if (attacker.equals(event.getEntity())) {
                return;
            }
            if (Bliss.isDisabled(attacker)) {
                return;
            }
            if (!Bliss.goldGemHasGem(attacker, "life")) {
                return;
            }
            Entity victimEntity = event.getEntity();
            if (!isUndead(victimEntity)) {
                return;
            }
            Location above = victimEntity.getLocation().clone()
                    .add(0, 1, 0);
            above.getWorld().spawnParticle(Particle.DUST, above, 10,
                    0.3, 0.4, 0.3, 0,
                    new Particle.DustOptions(Color.fromRGB(254, 4, 180),
                            1));
            ItemStack offhand = attacker.getInventory().getItemInOffHand();
            if (!Bliss.isWieldingGemOrGold(offhand, "life")) {
                double bonus = cfg("bcfg::goldgem"
                        + "::goldgem-life-undead-bonus");
                if (!Double.isNaN(bonus)) {
                    event.setDamage(event.getDamage()
                            + event.getDamage() * bonus);
                }
            }
        }

        private boolean isUndead(Entity entity) {
            return switch (entity.getType()) {
                case WITHER_SKELETON, WITHER, ZOMBIE, STRAY, HUSK,
                        DROWNED, PHANTOM, SKELETON, ZOGLIN,
                        ZOMBIE_VILLAGER, ZOMBIFIED_PIGLIN -> true;
                default -> false;
            };
        }

        /** Life fragment — wither damage cancel. */
        @EventHandler
        public void onLifeWither(EntityDamageEvent event) {
            if (event.getCause()
                    != EntityDamageEvent.DamageCause.WITHER) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (Bliss.goldGemHasGem(victim, "life")) {
                event.setCancelled(true);
            }
        }

        /** Astra fragment — phase at low chance. */
        @EventHandler(ignoreCancelled = true)
        public void onAstraPhase(EntityDamageByEntityEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (Vars.isTempSet(
                    "-phasing::" + victim.getUniqueId())) {
                return;
            }
            // Skript `victim is not attacker` — no attacker (e.g. fall)
            // skips the branch entirely
            Entity damager = event.getDamager();
            if (damager == null || damager.equals(victim)) {
                return;
            }
            if (!Bliss.goldGemHasGem(victim, "astra")) {
                return;
            }
            if (victim.getHealth() < 4.0) { // Skript < 2 hearts = < 4 HP
                if (ThreadLocalRandom.current().nextInt(100) >= 10) {
                    return;
                }
                event.setCancelled(true);
                phase(victim);
                AdvancementsFeature.addProgress(victim, "bliss/phase",
                        1);
            } else {
                if (ThreadLocalRandom.current().nextInt(100) >= 10) {
                    return;
                }
                event.setCancelled(true);
                phase(victim);
            }
        }

        private void phase(Player victim) {
            Vars.setTemp("-phasing::" + victim.getUniqueId(), true);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!viewer.equals(victim)) {
                    viewer.hidePlayer(BlissMP.getInstance(), victim);
                }
            }
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(),
                    () -> {
                        for (Player viewer : Bukkit.getOnlinePlayers()) {
                            if (!viewer.equals(victim)) {
                                viewer.showPlayer(BlissMP.getInstance(),
                                        victim);
                            }
                        }
                        Vars.setTemp("-phasing::" + victim.getUniqueId(),
                                false);
                    }, 10L);
        }

        /** Flux fragment — charged arrow flag (20%). */
        @EventHandler
        public void onFluxShoot(EntityShootBowEvent event) {
            if (!(event.getEntity() instanceof Player shooter)) {
                return;
            }
            if (Bliss.isDisabled(shooter)) {
                return;
            }
            if (!(event.getProjectile() instanceof Projectile)) {
                return;
            }
            if (!Bliss.goldGemHasGem(shooter, "flux")) {
                return;
            }
            if (ThreadLocalRandom.current().nextInt(100) >= 20) {
                return;
            }
            Vars.setTemp("-fluxShot1::" + shooter.getUniqueId(), true);
            Vars.setTemp("-fluxShot::" + event.getProjectile().getUniqueId(), true);
        }

        /** Flux fragment — charged creeper cancel. */
        @EventHandler
        public void onFluxCreeper(EntityDamageByEntityEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (!(event.getDamager() instanceof Creeper creeper)
                    || !creeper.isPowered()) {
                return;
            }
            if (Bliss.goldGemHasGem(victim, "flux")) {
                event.setCancelled(true);
            }
        }

        /** Flux fragment — conduction stack on repeat hits. */
        @EventHandler(ignoreCancelled = true)
        public void onFluxConduction(EntityDamageByEntityEvent event) {
            if (!(event.getDamager() instanceof Player attacker)) {
                return;
            }
            if (event.getCause()
                    != EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                return;
            }
            if (!Bliss.goldGemHasGem(attacker, "flux")) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            UUID uuid = attacker.getUniqueId();
            double step = cfg("bcfg::goldgem"
                    + "::goldgem-flux-conduction-step");
            double max = cfg("bcfg::goldgem"
                    + "::goldgem-flux-conduction-max");
            if (Double.isNaN(step)) {
                return;
            }
            Object target = Vars.getTemp("-GoldFlowTarget::" + uuid);
            double stack;
            if (victim.equals(target)) {
                Object stackObj = Vars.getTemp(
                        "-GoldFlowStack::" + uuid);
                if (stackObj instanceof Number stackNum) {
                    stack = stackNum.doubleValue();
                    if (Double.isNaN(max) || stack < max) {
                        stack += step;
                    }
                } else {
                    stack = step;
                }
            } else {
                stack = step;
            }
            Vars.setTemp("-GoldFlowTarget::" + uuid, victim);
            Vars.setTemp("-GoldFlowStack::" + uuid, stack);
            event.setDamage(event.getDamage() + (stack * 2.0)); // Skript hearts -> HP
        }

        /** GUI — page arrows and stage give. */
        @EventHandler
        public void onGuiClick(InventoryClickEvent event) {
            Inventory top = event.getView().getTopInventory();
            if (!OPEN_GOLD_GUIS.contains(top)) {
                return;
            }
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            if (!player.isOp() && !player.hasPermission("op")
                    && !player.hasPermission("bliss.menu")) {
                player.closeInventory();
                return;
            }
            if (!top.equals(event.getClickedInventory())) {
                return;
            }
            ItemStack item = event.getCurrentItem();
            if (item == null || item.getType().isAir()) {
                return;
            }
            if (item.getType() == Material.ARROW) {
                Object pageObj = Vars.getTemp(
                        "-GoldGemGUIPage::" + player.getUniqueId());
                int page = pageObj instanceof Number n ? n.intValue() : 1;
                String name = item.hasItemMeta()
                        && item.getItemMeta().displayName() != null
                        ? Text.plain(item.getItemMeta().displayName())
                        : "";
                if (name.contains("Previous")) {
                    openGoldGemGUI(player, page - 1);
                } else if (name.contains("Next")) {
                    openGoldGemGUI(player, page + 1);
                }
                return;
            }
            if (item.getType() == Material.PRISMARINE_CRYSTALS) {
                ItemMeta meta = item.getItemMeta();
                if (meta == null || !meta.hasCustomModelData()
                        || meta.getCustomModelData() < BASE_CMD) {
                    return;
                }
                int idx = meta.getCustomModelData() - BASE_CMD;
                List<String> h = goldGemHarvestList(idx);
                String sel = h.isEmpty() ? "" : h.get(0);
                player.getInventory().addItem(
                        buildGoldGem(h, sel));
                send(player, "<##F6C500>🔮 &aGold gem stage &6" + idx
                        + "&a given.");
                player.playSound(player.getLocation(),
                        "entity.item.pickup", 1.0f, 1.4f);
            }
        }

        /** GUI — no drags. */
        @EventHandler
        public void onGuiDrag(InventoryDragEvent event) {
            if (OPEN_GOLD_GUIS.contains(event.getView().getTopInventory())) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onGuiClose(InventoryCloseEvent event) {
            OPEN_GOLD_GUIS.remove(event.getInventory());
        }
    }
}
