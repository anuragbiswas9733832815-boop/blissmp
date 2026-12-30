package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conversion of {@code Events and Lore/energy_games.sk} — the Energy Games
 * event: two-team play ({@code {EnergyGames}}, {@code {participant::…}}),
 * the Energy Set (PDC-tagged pieces with short protection-conscious buffs),
 * the {@code /EnergyGames} subcommand tree (trade merchant, tracker, rule
 * requests with chat capture, glowing / double-energy / silence mini-events),
 * elimination death messages, the Player-Tracker compass GUI and its
 * countdown, and the villager trade setup (tracker for3 tokens, rule request
 * for2).
 *
 * <p>Skript quirks kept: rule capture re-reads the held paper after the one
 * tick wait (the item must still be held); the tracker picker stores its
 * slot map in temps cleared on inventory close; {@code {eg::rule::next}} is
 * a persistent counter; the team lists are scoreboard {@link Team} objects
 * owned by the (not yet converted) {@code prog.sk} — when they are absent
 * add/remove become no-ops, exactly like Skript's failed effect.</p>
 */
public final class EnergyGamesFeature implements Feature {

    /** {@code getRuleRequest()} — the paper. */
    static final String RULE_NAME = "ʀᴜʟᴇ ʀᴇǫᴜᴇsᴛ";

    private static final String[] TAB1 = {
            "Start", "End", "Tracker", "Give", "Rule", "Trade",
            "Event", "Glowing", "Double-Energy", "Silence", "Armor", "Armour"};
    private static final NamespacedKey PIECE_KEY =
            NamespacedKey.fromString("energygames:set_piece");

    private BlissMP plugin;
    private Listener listener;
    private BukkitTask setBuffTask;
    private BukkitTask setRefreshTask;
    private final EnergySetRefreshBatch setRefreshBatch = new EnergySetRefreshBatch();
    private BukkitTask countdownTask;
    private BukkitTask trackerTask;
    private BukkitTask armorRuleTask;
    private final EnergyRuleCapture ruleCapture = new EnergyRuleCapture();

    /** Tracker GUI slot maps — the Skript temps, alive until close. */
    private final Map<UUID, Inventory> openGuis = new ConcurrentHashMap<>();
    private final Map<UUID, Map<Integer, Player>> guiSlots =
            new ConcurrentHashMap<>();

    @Override
    public String name() {
        return "Events and Lore/energy_games.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        listener = new EnergyListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        plugin.getCommands().register(energyGamesHandler(),
                "energygames", "eg", "blissgems:energygames");

        // The updated Skript checks armor every five ticks; short effects avoid
        // indefinite buffs and do not remove effects supplied by other plugins.
        setBuffTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::refreshSetBuffs, 5L, 5L);
        // every second — glowing / double-energy countdowns + action bars
        countdownTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::tickCountdowns, 20L, 20L);
        // The destructive inventory conversion is opt-in via an admin command.
        armorRuleTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::enforceArmorRule, 40L, 40L);
        // every10 ticks — player tracker updates
        trackerTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::tickTracker, 10L, 10L);
    }

    private final Map<UUID, Long> merchantCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, MerchantSession> activeMerchants = new java.util.HashMap<>();
    private static final class MerchantSession {
        final UUID owner;
        final Villager villager;
        BukkitTask opening;
        BukkitTask expiry;
        MerchantSession(UUID owner, Villager villager) {
            this.owner = owner;
            this.villager = villager;
        }
    }

    @Override
    public void disable() {
        ruleCapture.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Inventory gui = openGuis.get(player.getUniqueId());
            if (gui != null && player.getOpenInventory().getTopInventory() == gui) player.closeInventory();
        }
        openGuis.clear();
        guiSlots.clear();
        for (UUID id : java.util.Set.copyOf(activeMerchants.keySet())) closeMerchant(id);
        merchantCooldowns.clear();
        if (setRefreshTask != null) {
            setRefreshTask.cancel();
            setRefreshTask = null;
        }
        setRefreshBatch.clear();
        if (setBuffTask != null) {
            setBuffTask.cancel();
            setBuffTask = null;
        }
        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }
        if (trackerTask != null) {
            trackerTask.cancel();
            trackerTask = null;
        }
        if (armorRuleTask != null) {
            armorRuleTask.cancel();
            armorRuleTask = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // shared helpers
    // ------------------------------------------------------------------

    private static boolean isTrue(Object v) {
        return Boolean.TRUE.equals(v);
    }

    private static boolean isSet(Object v) {
        return v != null;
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

    private static void actionbar(Player player, String legacy) {
        player.sendActionBar(Text.mm(legacy));
    }

    private static void title(Player player, String main, String sub,
                              long stayMillis) {
        player.showTitle(Title.title(Text.mm(main), sub == null
                ? Component.empty() : Text.mm(sub), Title.Times.times(
                Duration.ofMillis(100), Duration.ofMillis(stayMillis),
                Duration.ofMillis(500))));
    }

    private static String plain(Component component) {
        return component == null ? "" : Text.plain(component);
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    /** {@code egTime(t)} — {@code "Xh Ym Zs"} from a millisecond span. */
    private static String egTime(long millis) {
        long seconds = (long) Math.ceil(millis / 1000.0);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long rest = seconds % 60;
        return hours + "h " + minutes + "m " + rest + "s";
    }

    /** {@code isAnyGem(i)} — Bliss gem predicates. */
    private static boolean isAnyGem(ItemStack item) {
        return Bliss.isGem(item) || Bliss.isGoldGem(item)
                || Bliss.isMythical(item);
    }

    /** {@code busyHand(p)} — a gem in either hand. */
    private static boolean busyHand(Player player) {
        return isAnyGem(player.getInventory().getItemInMainHand())
                || isAnyGem(player.getInventory().getItemInOffHand());
    }

    /** {@code getTracker()} */
    static ItemStack trackerItem() {
        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm("<##E30000>ᴘʟᴀʏ<##6B0202>ᴇʀ ᴛʀᴀ"
                    + "<##360000>ᴄᴋᴇʀ"));
            item.setItemMeta(meta);
        }
        return item;
    }

    /** {@code getRuleRequest()} */
    static ItemStack ruleRequestItem() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.mm(
                    "<##FFE359>ʀᴜʟ<##E8C517>ᴇ ʀᴇǫᴜᴇsᴛ"));
            item.setItemMeta(meta);
        }
        return item;
    }

    /** {@code getEnergyToken()} — from {@code prog.sk}; matches ItemsFeature template. */
    static ItemStack energyTokenItem() {
        Object templ = Vars.getTemp("energytoken");
        if (templ instanceof ItemStack stack) {
            return stack.clone();
        }
        return com.blissmp.utils.ItemBuilder.of(Material.NAUTILUS_SHELL)
                .name("§6§lᴇɴᴇʀɢʏ §6ᴛᴏᴋᴇɴ")
                .lore("§8[Left Click] energy bottle to obtain",
                        "§7Can be traded with special villagers.")
                .customModelData(301)
                .build();
    }

    /** Match the same item template used for expiry, ignoring only stack amount. */
    private static boolean isTracker(ItemStack item) {
        return item != null && item.getAmount() > 0 && item.isSimilar(trackerItem());
    }

    /** {@code isRuleRequest(i)} — paper named like {@code getRuleRequest()}. */
    private static boolean isRuleRequest(ItemStack item) {
        if (item == null || item.getType() != Material.PAPER || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && plain(meta.displayName()).equals(RULE_NAME);
    }

    /**
     * {@code tagEnergyPiece} / {@code energyPieceType} — the Energy Set PDC
     * tag ({@code energygames:set_piece}).
     */
    private static ItemStack tagEnergyPiece(ItemStack base, String piece) {
        ItemStack item = base.clone();
        ItemMeta meta = item.getItemMeta();
        if (meta != null && PIECE_KEY != null) {
            meta.getPersistentDataContainer().set(PIECE_KEY,
                    PersistentDataType.STRING, piece);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static String energyPieceType(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return "";
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || PIECE_KEY == null) {
            return "";
        }
        var pdc = meta.getPersistentDataContainer();
        if (!pdc.has(PIECE_KEY, PersistentDataType.STRING)) {
            return "";
        }
        String value = pdc.get(PIECE_KEY, PersistentDataType.STRING);
        return value == null ? "" : value;
    }

    public static ItemStack getEnergyHelmet() {
        return tagEnergyPiece(new ItemStack(Material.NETHERITE_HELMET), "helmet");
    }

    public static ItemStack getEnergyChestplate() {
        return tagEnergyPiece(new ItemStack(Material.NETHERITE_CHESTPLATE), "chestplate");
    }

    public static ItemStack getEnergyLeggings() {
        return tagEnergyPiece(new ItemStack(Material.NETHERITE_LEGGINGS), "leggings");
    }

    public static ItemStack getEnergyBoots() {
        return tagEnergyPiece(new ItemStack(Material.NETHERITE_BOOTS), "boots");
    }

    /** {@code giveEnergySet(p)} */
    public static void giveEnergySet(Player player) {
        player.getInventory().addItem(
                getEnergyHelmet(),
                getEnergyChestplate(),
                getEnergyLeggings(),
                getEnergyBoots());
    }

    /** Convert inventory, equipped armor and offhand; open containers are untouched. */
    private void enforceArmorRule() {
        if (!isTrue(Vars.get("eg::rule::nonetharmor"))) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            var inventory = player.getInventory();
            boolean changed = false;
            for (int slot = 0; slot <= 40; slot++) {
                ItemStack item = inventory.getItem(slot);
                if (item == null) continue;
                String replacement = EnergyGamesArmorRules.diamondType(item.getType().name());
                if (replacement == null) continue;
                inventory.setItem(slot, item.withType(Material.valueOf(replacement)));
                changed = true;
            }
            if (changed) player.playSound(player.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 0.6f, 1.4f);
        }
    }

    /** Periodic fallback also covers equipment changes made by other plugins. */
    private void refreshSetBuffs() {
        for (Player player : Bukkit.getOnlinePlayers()) refreshSetBuffs(player);
    }

    /** Refresh each bonus only when no existing effect would be displaced. */
    private static void refreshSetBuffs(Player player) {
        if (!player.isOnline() || player.isDead()) return;
        // Keep the legacy continuously refreshed Health Boost: allowing it
        // to expire between checks can repeatedly strip a player's health.
        if ("helmet".equals(energyPieceType(player.getInventory().getHelmet()))) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.HEALTH_BOOST, 60, 0));
        }
        applySetBuff(player, player.getInventory().getChestplate(), "chestplate", PotionEffectType.STRENGTH);
        applySetBuff(player, player.getInventory().getLeggings(), "leggings", PotionEffectType.WEAVING);
        applySetBuff(player, player.getInventory().getBoots(), "boots", PotionEffectType.SPEED);
    }

    /** Re-read equipment after event processing, batching multiple events per tick. */
    private void requestSetRefresh(Player player) {
        setRefreshBatch.mark(player.getUniqueId());
        if (setRefreshTask != null) return;
        setRefreshTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            setRefreshTask = null;
            for (UUID id : setRefreshBatch.drain()) {
                Player online = Bukkit.getPlayer(id);
                if (online != null) refreshSetBuffs(online);
            }
        }, 1L);
    }

    private static void applySetBuff(Player player, ItemStack item, String piece, PotionEffectType type) {
        if (EnergySetRules.shouldApply(piece, energyPieceType(item), player.hasPotionEffect(type))) {
            player.addPotionEffect(new PotionEffect(type, EnergySetRules.EFFECT_TICKS, 0, false, false, true));
        }
    }

    /** Every-second glowing / double-energy countdown + action bars. */
    private void tickCountdowns() {
        Object glowEnd = Vars.get("eg::glow::end");
        if (glowEnd instanceof Number end) {
            long endAt = end.longValue();
            if (now() >= endAt) {
                stopGlow();
            } else {
                long left = endAt - now();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    player.setGlowing(true);
                    if (!busyHand(player)) {
                        actionbar(player,
                                "&eGlowing: &e&l" + egTime(left));
                    }
                }
            }
        }
        Object doubleEnd = Vars.get("eg::double::end");
        if (doubleEnd instanceof Number end) {
            long endAt = end.longValue();
            if (now() >= endAt) {
                stopDouble();
            } else {
                long left = endAt - now();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (!busyHand(player)) {
                        actionbar(player, "<##45F5CC>Double Energy: &e&l"
                                + egTime(left));
                    }
                }
            }
        }
    }

    /** Every-10-tick player tracker tick. */
    private void tickTracker() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Object end = Vars.get("eg::track::end::"
                    + player.getUniqueId());
            if (!(end instanceof Number endNumber)) {
                continue;
            }
            long endAt = endNumber.longValue();
            Player target = asPlayer(
                    Vars.get("eg::track::target::" + player.getUniqueId()));
            long time = now();
            switch (EnergyTrackerRules.state(time, endAt, target != null && target.isOnline())) {
                case EXPIRED -> {
                    send(player, "&cYour tracker has expired.");
                    removeSimilar(player, trackerItem());
                    Vars.delete("eg::track::end::" + player.getUniqueId());
                    Vars.delete("eg::track::target::" + player.getUniqueId());
                }
                case TARGET_OFFLINE -> {
                    send(player, "&cYour target went offline.");
                    Vars.delete("eg::track::end::" + player.getUniqueId());
                    Vars.delete("eg::track::target::" + player.getUniqueId());
                }
                case TRACKING -> {
                    boolean sameWorld = player.getWorld().equals(target.getWorld());
                    if (sameWorld) player.setCompassTarget(target.getLocation());
                    if (!busyHand(player)) {
                        player.sendActionBar(EnergyTrackerMessages.hunterStatus(
                                target.getName(), sameWorld, egTime(endAt - time)));
                    }
                }
            }
        }
    }

    private static Player asPlayer(Object stored) {
        if (stored instanceof Player player) {
            return player;
        }
        if (stored instanceof String s) {
            try {
                return Bukkit.getPlayer(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
                return Bukkit.getPlayerExact(s);
            }
        }
        return null;
    }

    /** {@code remove1 of getTracker() from inventory}. */
    private static void removeSimilar(Player player, ItemStack template) {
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

    /** {@code egSetTeam(p)} — scoreboard teams live in unconverted prog.sk. */
    private static void egSetTeam(Player player) {
        if (!isTrue(Vars.get("EnergyGames"))) {
            removeTeamMember(player, Vars.getTemp("team-light-blue"));
            removeTeamMember(player, Vars.getTemp("team-red"));
            return;
        }
        if (Boolean.FALSE.equals(Vars.get(
                "participant::" + player.getUniqueId()))) {
            removeTeamMember(player, Vars.getTemp("team-light-blue"));
            addTeamMember(player, Vars.getTemp("team-red"));
        } else {
            removeTeamMember(player, Vars.getTemp("team-red"));
            addTeamMember(player, Vars.getTemp("team-light-blue"));
        }
    }

    private static void addTeamMember(Player player, Object teamObject) {
        if (teamObject instanceof Team team) {
            team.addEntry(player.getName());
        }
    }

    private static void removeTeamMember(Player player, Object teamObject) {
        if (teamObject instanceof Team team) {
            team.removeEntry(player.getName());
        }
    }

    /** {@code egGlowIntro(p)} */
    private static void egGlowIntro(Player player) {
        for (Player loop : Bukkit.getOnlinePlayers()) {
            send(player, "&a- " + loop.getName());
        }
        send(player, "&e(!) You are now Glowing.");
    }

    /** {@code egStopGlow()} */
    private static void stopGlow() {
        Vars.delete("eg::glow::end");
        for (Player loop : Bukkit.getOnlinePlayers()) {
            loop.setGlowing(false);
        }
    }

    /** {@code egStopDouble()} */
    private static void stopDouble() {
        Vars.delete("eg::double::end");
    }

    /** {@code egStopSilence()} */
    private static void stopSilence() {
        Vars.delete("eg::silence");
        for (Player loop : Bukkit.getOnlinePlayers()) {
            loop.removePotionEffect(PotionEffectType.INVISIBILITY);
        }
    }

    /** {@code setupTrades(v)} */
    private void setupTrades(AbstractVillager villager) {
        List<MerchantRecipe> recipes = new ArrayList<>();

        MerchantRecipe trade1 = new MerchantRecipe(trackerItem(), 999999);
        ItemStack token1 = energyTokenItem();
        token1.setAmount(EnergyGamesSettings.tokenCost(plugin.getConfig().getInt("energy-games.tracker-cost", 3)));
        trade1.addIngredient(token1);
        recipes.add(trade1);

        MerchantRecipe trade2 = new MerchantRecipe(ruleRequestItem(),
                999999);
        ItemStack token2 = energyTokenItem();
        token2.setAmount(EnergyGamesSettings.tokenCost(plugin.getConfig().getInt("energy-games.rule-cost", 2)));
        trade2.addIngredient(token2);
        recipes.add(trade2);

        villager.setRecipes(recipes);
    }

    // ------------------------------------------------------------------
    // /EnergyGames command
    // ------------------------------------------------------------------

    private CommandManager.CommandHandler energyGamesHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                energyGamesCommand(player, args);
                return true;
            }

            @Override
            public List<String> tabComplete(
                    org.bukkit.command.CommandSender sender, String label,
                    String[] args) {
                if (!Bliss.isOpOrAdmin(sender)) {
                    return args.length <= 1 ? List.of("Trade", "Armor", "Armour") : List.of();
                }
                if (args.length <= 1) {
                    return List.of(TAB1);
                }
                String first = args[0].toLowerCase(Locale.ROOT);
                if (args.length == 2) {
                    return switch (first) {
                        case "glowing", "double-energy", "silence" ->
                                List.of("Start", "End");
                        case "event", "subevent", "sub-event" -> List.of("Glowing", "Double-Energy", "Silence");
                        case "give" -> List.of("Set", "Tracker");
                        case "rule" -> List.of(
                                "Give", "List", "Accept", "Approve", "Deny", "Noneth", "Reset");
                        default -> List.of();
                    };
                }
                if (args.length == 3 && (first.equals("event") || first.equals("subevent") || first.equals("sub-event"))) {
                    return List.of("Start", "End");
                }
                if (args.length == 3 && first.equals("rule")) {
                    String second = args[1].toLowerCase(Locale.ROOT);
                    if (second.equals("approve") || second.equals("accept") || second.equals("deny")) {
                        return Vars.childKeys("eg::rule::pending::*");
                    }
                }
                return List.of();
            }
        };
    }

    private void energyGamesCommand(Player player, String[] args) {
        if (args.length == 0 || args[0].isEmpty()) {
            send(player, "&cIncorrect Argument");
            return;
        }
        args = EnergyGamesCommandRules.normalize(args);
        String sub = args[0].toLowerCase(Locale.ROOT);
        String sub2 = args.length >= 2
                ? args[1].toLowerCase(Locale.ROOT) : "";

        if (sub.equals("armor") || sub.equals("armour")) {
            armorDiagnostics(player);
            return;
        }

        if (sub.equals("trade")) {
            if (!isTrue(Vars.get("EnergyGames"))) {
                send(player, "&cEnergyGames is not running.");
                return;
            }
            spawnMerchant(player);
            return;
        }

        if (!Bliss.isOpOrAdmin(player)) {
            send(player, "&cYou don't have permission.");
            return;
        }

        switch (sub) {
            case "start" -> {
                if (isTrue(Vars.get("DragonGames"))) {
                    send(player, "&e(i)&f. &eYou cannot start energy games "
                            + "during &cDragonGames");
                    return;
                }
                Vars.set("EnergyGames", true);
                for (Player loop : Bukkit.getOnlinePlayers()) {
                    Vars.set("participant::" + loop.getUniqueId(), true);
                    egSetTeam(loop);
                    title(loop,
                            "<##C8FFF5>ᴇɴᴇʀɢʏ ɢᴀᴍᴇꜱ ʜᴀᴠᴇ ʙᴇɢᴜɴ",
                            null, 3000);
                    loop.playSound(loop.getLocation(),
                            Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.0f);
                }
            }
            case "end" -> {
                for (Player loop : Bukkit.getOnlinePlayers()) {
                    Vars.delete("participant::" + loop.getUniqueId());
                    removeTeamMember(loop, Vars.getTemp("team-light-blue"));
                    removeTeamMember(loop, Vars.getTemp("team-red"));
                }
                Vars.delete("EnergyGames");
                Vars.delete("eg::rule::nonetharmor");
                if (Vars.isSet("eg::glow::end")) {
                    stopGlow();
                }
                if (Vars.isSet("eg::double::end")) {
                    stopDouble();
                }
                if (isTrue(Vars.get("eg::silence"))) {
                    stopSilence();
                }
            }
            case "tracker" -> player.getInventory().addItem(trackerItem());
            case "give" -> {
                if (sub2.equals("set")) {
                    giveEnergySet(player);
                    send(player, "&a(!) You received the Energy Set.");
                } else if (sub2.equals("tracker")) {
                    player.getInventory().addItem(trackerItem());
                    send(player, "&a(!) You received the Energy Tracker.");
                } else {
                    send(player,
                            "&e(i). &fCorrect Usage /EnergyGames Give Set/Tracker");
                }
            }
            case "rule" -> ruleCommand(player, args);
            case "glowing" -> {
                if (sub2.equals("start")) {
                    if (Vars.isSet("eg::glow::end")) {
                        send(player,
                                "&cGlowing event is already running.");
                        return;
                    }
                    int hours = EnergyGamesSettings.hours(plugin.getConfig().getInt("energy-games.glow-hours", 5));
                    Vars.set("eg::glow::end", now() + EnergyGamesSettings.hoursMillis(hours));
                    for (Player loop : Bukkit.getOnlinePlayers()) {
                        title(loop, "&c&lʏᴏᴜ'ʀᴇ ɢʟᴏᴡɪɴɢ",
                                "&x&7&1&7&1&7&1ʏᴏᴜ ᴍᴜꜱᴛ ᴋɪʟʟ ᴀ ᴘʟᴀʏᴇʀ "
                                        + "ᴡɪᴛʜɪɴ &a" + hours + " "
                                        + "&x&7&1&7&1&7&1ʜᴏᴜʀꜱ", 5000);
                        egGlowIntro(loop);
                    }
                } else if (sub2.equals("end")) {
                    if (!Vars.isSet("eg::glow::end")) {
                        send(player, "&cGlowing event is not running.");
                        return;
                    }
                    stopGlow();
                } else {
                    send(player, "&e(i). &fCorrect Usage /EnergyGames "
                            + "Glowing [Start/End]");
                }
            }
            case "double-energy" -> {
                if (sub2.equals("start")) {
                    if (Vars.isSet("eg::double::end")) {
                        send(player,
                                "&cDouble Energy is already running.");
                        return;
                    }
                    Vars.set("eg::double::end",
                            now() + EnergyGamesSettings.hoursMillis(EnergyGamesSettings.hours(
                                    plugin.getConfig().getInt("energy-games.double-hours", 2))));
                    broadcast("&e(i). &b&lDouble Energy Event "
                            + "&a&lhas started.");
                } else if (sub2.equals("end")) {
                    if (!Vars.isSet("eg::double::end")) {
                        send(player, "&cDouble Energy is not running.");
                        return;
                    }
                    stopDouble();
                } else {
                    send(player, "&e(i). &fCorrect Usage /EnergyGames "
                            + "Double-Energy [Start/End]");
                }
            }
            case "silence" -> {
                if (sub2.equals("start")) {
                    Vars.set("eg::silence", true);
                    for (Player loop : Bukkit.getOnlinePlayers()) {
                        loop.addPotionEffect(new PotionEffect(
                                PotionEffectType.INVISIBILITY,
                                99999 * 20, 0));
                    }
                    broadcast("&x&F&F&D&F&8&CAll players have been muted "
                            + "and made invisible");
                } else if (sub2.equals("end")) {
                    if (!isTrue(Vars.get("eg::silence"))) {
                        send(player, "&cSilence is not active.");
                        return;
                    }
                    stopSilence();
                } else {
                    send(player, "&e(i). &fCorrect Usage /EnergyGames "
                            + "Silence [Start/End]");
                }
            }
            default -> send(player, "&cIncorrect Argument");
        }
    }

    /** Inspect current state without changing anyone's potion effects. */
    private static void armorDiagnostics(Player player) {
        String tag = energyPieceType(player.getInventory().getLeggings());
        PotionEffect effect = player.getPotionEffect(PotionEffectType.WEAVING);
        player.sendMessage(EnergyGamesArmorDiagnostics.leggingsTag(tag));
        player.sendMessage(EnergyGamesArmorDiagnostics.weaving(effect != null,
                effect != null && effect.isInfinite(), effect == null ? 0 : effect.getAmplifier(),
                effect == null ? 0 : effect.getDuration()));
    }

    private void ruleCommand(Player player, String[] args) {
        String sub2 = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        String sub3 = args.length >= 3 ? args[2] : "";
        if (sub2.equals("give")) {
            player.getInventory().addItem(ruleRequestItem());
            return;
        }
        if (sub2.equals("reset")) {
            Vars.delete("eg::rule::nonetharmor");
            send(player, "&e(i). &fRule effects turned off. Converted items are not restored.");
            return;
        }
        if (sub2.equals("noneth")) {
            if (isTrue(Vars.get("eg::rule::nonetharmor"))) {
                Vars.delete("eg::rule::nonetharmor");
                send(player, "&e(i). &fNo netherite armour is now &cOFF&f. Converted items are not restored.");
            } else {
                Vars.set("eg::rule::nonetharmor", true);
                enforceArmorRule();
                send(player, "&e(i). &fNo netherite armour is now &aON&f. Netherite armour is permanently converted to diamond.");
            }
            return;
        }
        if (sub2.equals("list")) {
            int count = 0;
            for (String index : Vars.childKeys("eg::rule::pending::*")) {
                Object value = Vars.get("eg::rule::pending::" + index);
                if (value == null || !EnergyGamesRuleCards.validId(index)) continue;
                count++;
                sendRuleCard(player, index, String.valueOf(value));
            }
            if (count == 0) {
                send(player, "&7No pending rule requests.");
            }
            return;
        }
        if (sub2.equals("approve") || sub2.equals("accept") || sub2.equals("deny")) {
            if (args.length < 3) {
                send(player, "&e(i). &fCorrect Usage /EnergyGames Rule "
                        + args[1] + " <id>");
                return;
            }
            String id = sub3;
            if (!EnergyGamesRuleCards.validId(id)) {
                send(player, "&cInvalid rule request id.");
                return;
            }
            Object ruleValue = Vars.get("eg::rule::pending::" + id);
            if (ruleValue == null) {
                send(player, "&cNo pending rule request with id " + id
                        + ".");
                return;
            }
            String rule = String.valueOf(ruleValue);
            Player owner = asPlayer(Vars.get("eg::rule::owner::" + id));
            Vars.delete("eg::rule::pending::" + id);
            Vars.delete("eg::rule::owner::" + id);
            Vars.delete("eg::rule::ownername::" + id);
            if (!sub2.equals("deny")) {
                Component announcement = Component.text("(!) ", net.kyori.adventure.text.format.NamedTextColor.YELLOW)
                        .append(Component.text(rule, net.kyori.adventure.text.format.NamedTextColor.YELLOW));
                for (Player online : Bukkit.getOnlinePlayers()) online.sendMessage(announcement);
                if (owner != null && owner.isOnline()) {
                    send(owner, "&aYour rule request #" + id
                            + " was approved.");
                }
            } else {
                send(player, "&e(i). &fDenied rule request #" + id + ".");
                if (owner != null && owner.isOnline()) {
                    send(owner, "&cYour rule request #" + id
                            + " was denied.");
                }
            }
            return;
        }
        send(player, "&e(i). &fCorrect Usage /EnergyGames Rule "
                + "[Give/List/Accept/Approve/Deny/Noneth/Reset] <id>");
    }

    private void sendRuleCard(Player recipient, String id, String rule) {
        Object savedName = Vars.get("eg::rule::ownername::" + id);
        Player owner = asPlayer(Vars.get("eg::rule::owner::" + id));
        String name = savedName instanceof String value ? value : owner != null ? owner.getName() : "Unknown";
        recipient.sendMessage(EnergyGamesRuleCards.description(id, name, rule));
        recipient.sendMessage(EnergyGamesRuleCards.controls(id));
    }

    private void closeMerchant(UUID id) {
        MerchantSession session = activeMerchants.remove(id);
        if (session == null) return;
        if (session.opening != null) session.opening.cancel();
        if (session.expiry != null) session.expiry.cancel();
        if (session.villager.isValid()) session.villager.remove();
    }

    private void closeOwnedMerchants(UUID owner) {
        for (MerchantSession session : List.copyOf(activeMerchants.values())) {
            if (session.owner.equals(owner)) closeMerchant(session.villager.getUniqueId());
        }
    }

    /** The {@code trade} branch — merchant villager. */
    private void spawnMerchant(Player player) {
        for (MerchantSession session : List.copyOf(activeMerchants.values())) {
            if (!session.villager.isValid()) closeMerchant(session.villager.getUniqueId());
        }
        long now = System.currentTimeMillis();
        boolean limited = !Bliss.isOpOrAdmin(player);
        if (limited) {
            Long last = merchantCooldowns.get(player.getUniqueId());
            if (last != null && now - last < 10_000L) {
                long remainSec = Math.max(1L, (10_000L - (now - last) + 999L) / 1000L);
                send(player, "&cPlease wait " + remainSec + "s before summoning another Energy Merchant.");
                return;
            }
            if (activeMerchants.size() >= 10) {
                send(player, "&cToo many Energy Merchants are active right now. Try again shortly.");
                return;
            }
        }
        Location spawnAt = player.getLocation();
        Villager villager = player.getWorld().spawn(spawnAt, Villager.class, v -> {
            v.customName(Text.mm("&e&lEnergy Merchant"));
            v.setCustomNameVisible(true);
            v.setProfession(Villager.Profession.TOOLSMITH);
            v.setVillagerLevel(5);
            v.setPersistent(false);
        });
        if (!villager.isValid()) {
            send(player, "&cUnable to summon an Energy Merchant here.");
            return;
        }
        if (limited) merchantCooldowns.put(player.getUniqueId(), now);
        UUID id = villager.getUniqueId();
        MerchantSession session = new MerchantSession(player.getUniqueId(), villager);
        activeMerchants.put(id, session);
        Vector dir = spawnAt.getDirection();
        villager.setVelocity(Bliss.safeNormalize(new Vector(dir.getX(), 0, dir.getZ())).multiply(0.4));
        // Register expiration before opening, so a failed setup cannot leak a villager.
        session.expiry = Bukkit.getScheduler().runTaskLater(plugin, () -> closeMerchant(id), 165L);
        session.opening = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            session.opening = null;
            if (!EnergyMerchantRules.mayOpen(villager.isValid(), player.isOnline(), !player.isDead(),
                    player.getWorld().equals(villager.getWorld()))) {
                closeMerchant(id);
                return;
            }
            try {
                setupTrades(villager);
                Bliss.openMerchant(player, villager);
            } catch (RuntimeException ex) {
                closeMerchant(id);
                plugin.getLogger().warning("Energy Merchant could not open: " + ex.getMessage());
            }
        }, 5L);
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class EnergyListener implements Listener {

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            requestSetRefresh(player);
            if (isTrue(Vars.get("EnergyGames"))) {
                if (!Vars.isSet("participant::" + player.getUniqueId())) {
                    Vars.set("participant::" + player.getUniqueId(), true);
                    send(player,
                            "&b&lYou are now a part of &e&lEnergyGames");
                }
            }
            egSetTeam(player);
            if (isTrue(Vars.get("eg::silence"))) {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.INVISIBILITY, 99999 * 20, 0));
            }
        }

        /** Elimination death message. */
        @EventHandler
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            if (!EnergyGamesElimination.shouldEliminate(isTrue(Vars.get("EnergyGames")),
                    Boolean.TRUE.equals(Vars.get("participant::" + victim.getUniqueId())))) return;
            Vars.set("participant::" + victim.getUniqueId(), false);
            Player attacker = victim.getKiller();
            if (attacker != null && attacker != victim) {
                ItemStack tool = attacker.getInventory().getItemInMainHand();
                ItemMeta toolMeta = !tool.getType().isAir() && tool.hasItemMeta() ? tool.getItemMeta() : null;
                String weapon = toolMeta == null || toolMeta.displayName() == null
                        ? tool.getType().name().toLowerCase(Locale.ROOT)
                                .replace('_', ' ')
                        : plain(toolMeta.displayName());
                event.deathMessage(EnergyGamesElimination.deathMessage(victim.getName(), attacker.getName(), weapon));
            }
            broadcast("&c&lA Player Has Been Eliminated");
            egSetTeam(victim);
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            closeOwnedMerchants(event.getPlayer().getUniqueId());
            setRefreshBatch.remove(event.getPlayer().getUniqueId());
            openGuis.remove(event.getPlayer().getUniqueId());
            guiSlots.remove(event.getPlayer().getUniqueId());
            ruleCapture.remove(event.getPlayer().getUniqueId());
        }

        @EventHandler
        public void onMerchantWorldChange(org.bukkit.event.player.PlayerChangedWorldEvent event) {
            closeOwnedMerchants(event.getPlayer().getUniqueId());
        }

        @EventHandler
        public void onMerchantOwnerDeath(PlayerDeathEvent event) {
            closeOwnedMerchants(event.getEntity().getUniqueId());
        }

        @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void onArmorClick(InventoryClickEvent event) {
            if (event.getWhoClicked() instanceof Player player) requestSetRefresh(player);
        }

        @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void onArmorDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
            if (event.getWhoClicked() instanceof Player player) requestSetRefresh(player);
        }

        @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void onArmorClose(InventoryCloseEvent event) {
            if (event.getPlayer() instanceof Player player) requestSetRefresh(player);
        }

        @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void onArmorInteract(PlayerInteractEvent event) {
            if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                    || event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK)
                requestSetRefresh(event.getPlayer());
        }

        @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void onArmorDrop(org.bukkit.event.player.PlayerDropItemEvent event) {
            requestSetRefresh(event.getPlayer());
        }

        @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void onArmorRespawn(org.bukkit.event.player.PlayerRespawnEvent event) {
            requestSetRefresh(event.getPlayer());
        }

        /** Rule request — type your rule in chat. */
        @EventHandler
        public void onRightClickPaper(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                    && event.getAction()
                    != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!isRuleRequest(held)) {
                return;
            }
            event.setCancelled(true);
            UUID uuid = player.getUniqueId();
            if (!ruleCapture.arm(uuid)) return;
            send(player, "&e(i). &fType your rule in chat. Type &ecancel "
                    + "&fto cancel.");
        }

        /** Player Tracker — pick a target. */
        @EventHandler
        public void onRightClickCompass(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                    && event.getAction()
                    != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!isTracker(held)) {
                return;
            }
            event.setCancelled(true);
            UUID uuid = player.getUniqueId();
            Inventory gui = Bukkit.createInventory(null, 54,
                    Text.mm("&bSelect &cTarget"));
            openGuis.put(uuid, gui);
            Map<Integer, Player> slots = new ConcurrentHashMap<>();
            guiSlots.put(uuid, slots);
            int slot = 0;
            for (Player loop : Bukkit.getOnlinePlayers()) {
                if (loop.equals(player)) {
                    continue;
                }
                if (slot >= gui.getSize()) {
                    break;
                }
                ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
                ItemMeta meta = skull.getItemMeta();
                if (meta instanceof org.bukkit.inventory.meta.SkullMeta
                        skullMeta) {
                    skullMeta.setPlayerProfile(Bukkit.createProfile(
                            loop.getUniqueId(), loop.getName()));
                    skullMeta.displayName(Text.mm("&e" + loop.getName()));
                    skullMeta.lore(List.of(Text.mm(
                            "&7Click to track this player")));
                    skull.setItemMeta(skullMeta);
                }
                gui.setItem(slot, skull);
                slots.put(slot, loop);
                slot++;
            }
            player.openInventory(gui);
        }

        @EventHandler
        public void onGuiClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            UUID uuid = player.getUniqueId();
            Inventory gui = openGuis.get(uuid);
            if (gui == null) {
                return;
            }
            if (!event.getInventory().equals(gui)) {
                return;
            }
            boolean previouslyCancelled = event.isCancelled();
            event.setCancelled(true);
            Player target = guiSlots.getOrDefault(uuid, Map.of()).get(event.getRawSlot());
            boolean normalClick = event.getClick() == org.bukkit.event.inventory.ClickType.LEFT
                    || event.getClick() == org.bukkit.event.inventory.ClickType.RIGHT;
            if (!EnergyTrackerRules.selectable(previouslyCancelled, event.getClickedInventory() == gui,
                    normalClick, target != null)) return;
            // Inventory views must not be closed inside the click event.
            Bukkit.getScheduler().runTask(plugin, () -> {
                boolean sameView = openGuis.get(uuid) == gui
                        && player.getOpenInventory().getTopInventory() == gui;
                boolean online = player.isOnline() && Bukkit.getPlayer(uuid) == player;
                if (!EnergyTrackerRules.canStart(online, sameView,
                        isTracker(player.getInventory().getItemInMainHand()))) {
                    if (online && sameView) {
                        player.closeInventory();
                        send(player, "&cHold your Player Tracker to select a target.");
                    }
                    return;
                }
                player.closeInventory();
                if (!target.isOnline() || Bukkit.getPlayer(target.getUniqueId()) != target) {
                    send(player, "&cThat player is no longer online.");
                    return;
                }
                int hours = EnergyGamesSettings.hours(plugin.getConfig().getInt("energy-games.tracker-hours", 1));
                Vars.set("eg::track::target::" + uuid, target.getUniqueId().toString());
                Vars.set("eg::track::end::" + uuid, now() + EnergyGamesSettings.hoursMillis(hours));
                send(player, "&aYour tracker is now pointing to &e"
                        + target.getName() + "&a for " + hours + (hours == 1 ? " hour." : " hours."));
            });
        }

        @EventHandler
        public void onGuiDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            Inventory gui = openGuis.get(player.getUniqueId());
            if (gui != null && event.getInventory().equals(gui)) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onGuiClose(InventoryCloseEvent event) {
            if (event.getPlayer() instanceof Player player) {
                UUID id = player.getUniqueId();
                if (openGuis.get(id) == event.getInventory()) {
                    openGuis.remove(id);
                    guiSlots.remove(id);
                }
            }
        }

        /** Chat: rule capture and silence mute. */
        @EventHandler
        public void onChat(AsyncChatEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            EnergyRuleCapture.Claim capture = ruleCapture.claim(uuid);
            if (capture.status() != EnergyRuleCapture.Status.NOT_ARMED) {
                event.setCancelled(true);
                if (capture.status() == EnergyRuleCapture.Status.ALREADY_CLAIMED) return;
                String message = plain(event.message());
                // Inventory and messaging work runs on the server thread. The token
                // prevents an old message surviving quit, disable, or a new session.
                try {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!ruleCapture.finish(uuid, capture.token()) || !player.isOnline()) return;
                        if (message.equals("cancel")) {
                            send(player, "&cRule request cancelled.");
                        } else {
                            finishRuleRequest(player, message);
                        }
                    }, 1L);
                } catch (org.bukkit.plugin.IllegalPluginAccessException ex) {
                    ruleCapture.finish(uuid, capture.token());
                }
                return;
            }
            if (isTrue(Vars.get("eg::silence")) && !Bliss.isOpOrAdmin(player)) {
                event.setCancelled(true);
                send(player, "&cYou are muted right now.");
            }
        }

        private void finishRuleRequest(Player player, String message) {
            if (!player.isOnline()) {
                return;
            }
            if (!isRuleRequest(
                    player.getInventory().getItemInMainHand())) {
                send(player, "&cYou need to hold your Rule Request. "
                        + "Request cancelled.");
                return;
            }
            long previous = Vars.get("eg::rule::next") instanceof Number n ? n.longValue() : 0L;
            if (previous < 0 || previous >= Integer.MAX_VALUE) {
                send(player, "&cNo rule request IDs are available. Contact an administrator.");
                return;
            }
            int next = (int) previous + 1;
            String id = String.valueOf(next);
            if (Vars.isSet("eg::rule::pending::" + id)) {
                send(player, "&cRule request ID is already in use. Contact an administrator.");
                return;
            }
            // Consume the item we validated, not a separate similar stack elsewhere.
            ItemStack held = player.getInventory().getItemInMainHand();
            if (held.getAmount() > 1) held.setAmount(held.getAmount() - 1);
            else player.getInventory().setItemInMainHand(null);
            Vars.set("eg::rule::next", next);
            Vars.set("eg::rule::pending::" + id, message);
            Vars.set("eg::rule::owner::" + id, player.getUniqueId().toString());
            Vars.set("eg::rule::ownername::" + id, player.getName());
            send(player, "&aYour rule request #" + id + " was sent to the admins:");
            player.sendMessage(Component.text(message));
            for (Player loop : Bukkit.getOnlinePlayers()) {
                if (Bliss.isOpOrAdmin(loop)) {
                    sendRuleCard(loop, id, message);
                    loop.playSound(loop.getLocation(), "block.note_block.pling", 1f, 1.5f);
                }
            }
        }
    }
}
