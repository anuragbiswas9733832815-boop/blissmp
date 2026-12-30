package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import org.bukkit.command.CommandSender;
import com.blissmp.managers.Vars;
import com.blissmp.features.gems.GoldTrader;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import com.destroystokyo.paper.event.player.PlayerJumpEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Conversion of the event/loop half of {@code Main system/bliss.sk}: join and
 * quit bookkeeping, death handling, trader/upgrader/energy-bottle right-click
 * flows, the token conversion left-click, protection guards (villager, crafts,
 * pearls, ignition), the trusted-players GUI, the Bliss point jump trigger,
 * and the global orb/spawn-disable/heart-lock loops.
 *
 * <p>Functions called by other not-yet-converted scripts
 * ({@code DragonGamesUpdateTab}, {@code doublejumpfix},
 * {@code BountyHunterThing}) are registered later via the
 * {@code register*} hooks and are no-ops until then. The identical
 * {@code on drop} guard from bliss.sk is already provided by
 * {@link NoDupeFeature} and is not registered twice.</p>
 */
public final class BlissCoreFeature implements Feature {

    // ---- hooks for scripts not yet converted --------------------------

    private static Consumer<Player> dragonGamesUpdateTab = p -> {
    };
    private static Consumer<Player> doubleJumpFix = p -> {
    };
    private static Consumer<Player> bountyHunterThing = p -> {
    };

    public static void registerDragonGamesUpdateTab(Consumer<Player> impl) {
        dragonGamesUpdateTab = impl != null ? impl : p -> {
        };
    }

    public static void registerDoubleJumpFix(Consumer<Player> impl) {
        doubleJumpFix = impl != null ? impl : p -> {
        };
    }

    public static void registerBountyHunterThing(Consumer<Player> impl) {
        bountyHunterThing = impl != null ? impl : p -> {
        };
    }

    static final SwapOfferBook<SwapGemSnapshot> SWAP_OFFERS = new SwapOfferBook<>();
    private BlissMP plugin;
    private Listener listener;
    private BukkitTask orbTick;
    private BukkitTask spawnDisableTick;
    private BukkitTask heartLockTick;
    private final Map<UUID, List<BukkitTask>> joinLoops = new HashMap<>();

    @Override
    public String name() {
        return "bliss.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        CoreListener core = new CoreListener();
        listener = core;
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        plugin.getCommands().register(core, "gemtrade", "gemtradeaccept");
        plugin.getCommands().register(BlissCommands.INSTANCE,
                "bliss", "blissgems", "blissgems:bliss", "blissgems:blissgems",
                "swapgem", "set-tier", "addenergy",
                "withdraw", "blissgems:withdraw",
                "set-energy", "blissgems:set-energy",
                "cooldown", "blissgems:cooldown", "blissgems:cd", "cd",
                "trust", "blissgems:trust");
        orbTick = Bukkit.getScheduler().runTaskTimer(plugin, BlissOrbSystem::tick, 1L, 1L);
        spawnDisableTick = Bukkit.getScheduler().runTaskTimer(plugin,
                this::spawnDisableTick, 60L, 60L);
        heartLockTick = Bukkit.getScheduler().runTaskTimer(plugin,
                this::heartLockTick, 20L, 20L);
        if (listener instanceof CoreListener coreListener) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                coreListener.startLoops(online);
            }
        }
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        cancel(orbTick);
        cancel(spawnDisableTick);
        cancel(heartLockTick);
        orbTick = null;
        spawnDisableTick = null;
        heartLockTick = null;
        for (List<BukkitTask> tasks : joinLoops.values()) {
            for (BukkitTask task : tasks) {
                cancel(task);
            }
        }
        joinLoops.clear();
        BlissCommands.OPEN_TRUSTED_GUIS.clear();
        SWAP_OFFERS.clear();
    }

    private static void cancel(BukkitTask task) {
        if (task != null) {
            task.cancel();
        }
    }

    // ------------------------------------------------------------------
    // global loops
    // ------------------------------------------------------------------

    /** Skript: {@code every 3 seconds} — spawn disable around the pedestal. */
    private void spawnDisableTick() {
        if (!Boolean.TRUE.equals(Vars.get("spawnDisable"))) {
            return;
        }
        Location pedestal = Vars.getLocation("PedestalLoc");
        if (pedestal == null) {
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Bliss.sameWorld(p.getLocation(), pedestal)
                    && p.getLocation().distanceSquared(pedestal) <= 100 * 100) {
                com.blissmp.features.gems.astra.AstraFeature.astraSetDisabled(p, 5);
            }
        }
    }

    /** Skript: {@code every 1 second} — the heart-lock boss bar ticker. */
    private void heartLockTick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            String name = p.getName();
            Object dagger = Vars.getTemp("-DaggerBarPro::" + name);
            // Skript: `is not 0` is true when unset.
            if (!(dagger instanceof Number n) || n.doubleValue() != 0) {
                Object current = Vars.getTemp("-HeartLockPro::" + name);
                if (!(current instanceof Number c) || c.doubleValue() <= 0) {
                    continue;
                }
                double value = Math.max(0.0, c.doubleValue() - 2.0);
                Vars.setTemp("-HeartLockPro::" + name, value);
                if (value < 1) {
                    Object locking = Vars.getTemp("-HeartLocking");
                    if (!(locking instanceof Boolean b && !b)) {
                        Object bar = Vars.getTemp("-HeartLockBar");
                        if (bar instanceof org.bukkit.boss.BossBar bossBar) {
                            bossBar.removePlayer(p);
                        }
                        Vars.setTemp("-HeartLocking", false);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // shared helpers
    // ------------------------------------------------------------------

    private static boolean tempFlag(String key) {
        return Boolean.TRUE.equals(Vars.getTemp(key));
    }

    private static boolean tempNotSet(String key) {
        return !Vars.isTempSet(key);
    }

    private static boolean persistentFalse(String key) {
        return Boolean.FALSE.equals(Vars.get(key));
    }

    private static void sound(Player p, String key, float volume, float pitch) {
        p.playSound(net.kyori.adventure.sound.Sound.sound(
                net.kyori.adventure.key.Key.key(key),
                net.kyori.adventure.sound.Sound.Source.MASTER, volume, pitch));
    }

    private static String plainName(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return "";
        }
        var name = Bliss.itemName(item);
        return name == null ? "" : Text.plain(name);
    }

    private static boolean heldNameIs(Player p, String miniMessage) {
        return plainName(p.getInventory().getItemInMainHand())
                .equals(Text.plain(Text.mm(miniMessage)));
    }

    private static boolean heldNameContains(Player p, String miniMessage) {
        return plainName(p.getInventory().getItemInMainHand())
                .contains(Text.plain(Text.mm(miniMessage)));
    }

    /** Skript {@code remove1 of X from player's inventory}. */
    private static void removeOne(Player p, ItemStack template) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && !it.getType().isAir() && it.isSimilar(template)) {
                if (it.getAmount() <= 1) {
                    inv.setItem(i, new ItemStack(Material.AIR));
                } else {
                    it.setAmount(it.getAmount() - 1);
                    inv.setItem(i, it);
                }
                return;
            }
        }
    }

    /** Skript {@code event-entity/target entity} — short ray trace. */
    private static Entity targetEntity(Player p) {
        return p.getTargetEntity(10);
    }

    // ------------------------------------------------------------------
    // listener
    // ------------------------------------------------------------------

    static boolean swapEnabled() {
        BlissMP instance = BlissMP.getInstance();
        return instance != null && instance.getConfig().getBoolean("trading.swap.enabled", true);
    }

    private final class CoreListener implements Listener, CommandManager.CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!(sender instanceof Player player)) {
                Text.send(sender, "&cOnly players can use gem swaps.");
                return true;
            }
            switch (GemTradeCommand.parse(label, args)) {
                case ACCEPT: return respondToOffer(player, true);
                case DECLINE: return respondToOffer(player, false);
                case HELP:
                    Text.send(player, "&e/gemtrade <player> &7| &e/gemtrade accept &7| &e/gemtrade decline");
                    return true;
                case SEND: break;
            }
            Player target = Bukkit.getPlayerExact(args[0]);
            if (target == null || !target.isOnline()) {
                Text.send(player, "<##FFE188>🔮 &cThat player isn't online.");
                return true;
            }
            sendSwapOffer(player, target);
            return true;
        }

        private boolean respondToOffer(Player player, boolean accept) {
            var offer = SWAP_OFFERS.peek(player.getUniqueId());
            if (offer == null) {
                Text.send(player, "<##FFE188>🔮 &cYou don't have an active swap offer.");
                return true;
            }
            Player requester = Bukkit.getPlayer(offer.sender());
            if (requester == null || !requester.isOnline()) {
                SWAP_OFFERS.take(player.getUniqueId(), offer.sender(), offer.id().toString());
                Text.send(player, "<##FFE188>🔮 &cThat player is no longer online.");
                return true;
            }
            String[] args = accept ? new String[]{requester.getName(), offer.id().toString()}
                    : new String[]{"decline", requester.getName(), offer.id().toString()};
            return BlissCommands.INSTANCE.swapgem(player, args);
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (!label.equalsIgnoreCase("gemtrade") || args.length != 1) return List.of();
            List<String> choices = new ArrayList<>(List.of("accept", "decline", "deny"));
            for (Player online : Bukkit.getOnlinePlayers()) choices.add(online.getName());
            return CommandManager.filter(choices, args[0]);
        }


        // ---- join / quit / jump --------------------------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onJoin(PlayerJoinEvent event) {
            Player p = event.getPlayer();
            UUID uuid = p.getUniqueId();

            // Skript: mirror {Trusted::uuid::*} into the temp list.
            if (Vars.isSet("Trusted::" + uuid + "::*")) {
                Vars.setTemp("-Trusted::" + uuid + "::*",
                        new ArrayList<>(Vars.getList("Trusted::" + uuid + "::*")));
            }

            Vars.set("damage::" + uuid, 0);
            Vars.deleteTemp("-atenergy::" + uuid);
            if (!Vars.isSet("particlelvl::" + uuid)) {
                Vars.set("particlelvl::" + uuid, "default");
            }

            // Pre-build the per-player energy bottle templates (0..60 minutes).
            for (int minutes = 0; minutes <= 60; minutes++) {
                ItemStack bottle = new ItemStack(Material.NAUTILUS_SHELL);
                ItemMeta meta = bottle.getItemMeta();
                if (meta != null) {
                    Bliss.setCustomModelData(meta, 300);
                    meta.displayName(Text.mm(
                            "<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ"));
                    meta.lore(List.of(
                            Text.mm("<##96FFD9>&lFrom: <##FFE4AB>" + p.getName()),
                            Text.mm("&7Expires in: &f&l" + minutes + " <##FFE4AB>minutes")));
                    bottle.setItemMeta(meta);
                }
                Vars.setTemp("energyitem::" + uuid + "::" + minutes, bottle);
            }

            startLoops(p);
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onQuit(PlayerQuitEvent event) {
            Player p = event.getPlayer();
            SWAP_OFFERS.removePlayer(p.getUniqueId());
            List<BukkitTask> tasks = joinLoops.remove(p.getUniqueId());
            if (tasks != null) {
                for (BukkitTask task : tasks) {
                    cancel(task);
                }
            }
            BlissOrbSystem.onQuit(p);
            Vars.deleteTemp("energyitem::" + p.getUniqueId() + "::*");
            // Trusted mirror written back to persistence.
            String tempKey = "-Trusted::" + p.getUniqueId() + "::*";
            if (Vars.isTempSet(tempKey)) {
                Vars.set("Trusted::" + p.getUniqueId() + "::*",
                        new ArrayList<>(Vars.getTempList(tempKey) == null
                                ? List.of() : Vars.getTempList(tempKey)));
            }
        }

        private void startLoops(Player p) {
            List<BukkitTask> tasks = new ArrayList<>(3);
            // while player is online: AutoEnchanting; wait 5 seconds
            tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!p.isOnline()) {
                    return;
                }
                BlissGemOps.autoEnchanting(p);
            }, 0L, 100L));
            // while player is online: 1-tick jump/bounty hooks + 5-tick AutoEffects & tab
            int[] tickCounter = {0};
            tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!p.isOnline()) {
                    return;
                }
                if (tickCounter[0]++ % 5 == 0) {
                    BlissGemOps.autoEffects(p);
                    dragonGamesUpdateTab.accept(p);
                }
                doubleJumpFix.accept(p);
                bountyHunterThing.accept(p);
            }, 0L, 1L));
            // while player is online: SpeedStormRecharge + fixCooldowns; wait 1 second
            tasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!p.isOnline()) {
                    return;
                }
                BlissGemOps.speedStormRecharge(p);
                BlissGemOps.fixCooldowns(p);
            }, 0L, 20L));
            joinLoops.put(p.getUniqueId(), tasks);
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onJump(PlayerJumpEvent event) {
            BlissOrbSystem.onJump(event.getPlayer());
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onToggleGlide(EntityToggleGlideEvent event) {
            if (event.getEntity() instanceof Player p
                    && !event.isGliding()
                    && BlissOrbSystem.isGliding(p)) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onBlissOrbFallDamage(EntityDamageEvent event) {
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                    && event.getEntity() instanceof Player p
                    && BlissOrbSystem.hasNoFallDamage(p)) {
                event.setCancelled(true);
            }
        }

        // ---- deaths ---------------------------------------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            UUID uuid = victim.getUniqueId();

            // Skript: trading death → mark died, clear after 5 seconds.
            if (tempFlag("-trading::" + uuid)) {
                Vars.setTemp("-died::" + uuid, true);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    Vars.deleteTemp("-trading::" + uuid);
                    Vars.deleteTemp("-died::" + uuid);
                }, 100L);
            }

            // Skript: second death handler — reset damage, cloak killer names.
            Vars.set("damage::" + uuid, 0);
            Player killer = victim.getKiller();
            if (killer != null
                    && killer.hasPotionEffect(org.bukkit.potion.PotionEffectType.INVISIBILITY)) {
                event.deathMessage(Text.parse(victim.getName() + " was slain by &k123"));
            }
        }

        // ---- inventory clicks ----------------------------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onInventoryClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            org.bukkit.inventory.Inventory top = event.getView().getTopInventory();
            String topTitle = Text.plain(event.getView().title());

            // Skript: trading GUI — no prismarine shards / gems may leave.
            if (topTitle.equals(Text.plain(Text.mm("<##FFE4AB>ᴛʀᴀᴅᴇʀ ʟᴏᴄᴀᴛɪᴏɴ")))) {
                ItemStack current = event.getCurrentItem();
                ItemStack cursor = event.getCursor();
                ItemStack swap = event.getClick() == org.bukkit.event.inventory.ClickType.NUMBER_KEY
                        && event.getHotbarButton() >= 0 && event.getHotbarButton() < 9
                        ? player.getInventory().getItem(event.getHotbarButton())
                        : (event.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND
                                ? player.getInventory().getItemInOffHand()
                                : null);
                for (ItemStack candidate : new ItemStack[]{current, cursor, swap}) {
                    if (candidate != null && (candidate.getType() == Material.PRISMARINE_SHARD
                            || Bliss.isGem(candidate))) {
                        event.setCancelled(true);
                        break;
                    }
                }
            }

            // Skript: trusted players GUI (tracked + top-inventory only).
            if (BlissCommands.OPEN_TRUSTED_GUIS.contains(top)) {
                event.setCancelled(true);
                if (!top.equals(event.getClickedInventory())) {
                    return;
                }
                ItemStack current = event.getCurrentItem();
                if (current != null && current.getType() == Material.PLAYER_HEAD) {
                    String playerName = plainName(current);
                    UUID targetId = BlissCommands.offlineUuid(playerName);
                    Vars.setTemp("-Trusted::" + player.getUniqueId() + "::*",
                            removeUuid(BlissCommands.tempTrustedList(player), targetId));
                    Text.send(player, "<##FFD773>🔮 &cUntrusted <##B8FFFB>" + playerName);
                    if (event.getSlot() >= 0) {
                        event.setCurrentItem(new ItemStack(Material.AIR));
                    }
                }
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onInventoryDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
            org.bukkit.inventory.Inventory top = event.getView().getTopInventory();
            String topTitle = Text.plain(event.getView().title());
            if (BlissCommands.OPEN_TRUSTED_GUIS.contains(top)
                    || topTitle.equals(Text.plain(Text.mm("<##FFE4AB>ᴛʀᴀᴅᴇʀ ʟᴏᴄᴀᴛɪᴏɴ")))) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onTrustedGuiClose(org.bukkit.event.inventory.InventoryCloseEvent event) {
            BlissCommands.OPEN_TRUSTED_GUIS.remove(event.getInventory());
        }

        private List<Object> removeUuid(List<Object> list, UUID id) {
            list.removeIf(v -> String.valueOf(v).equals(id.toString()));
            return list;
        }

        // ---- right/left clicks ---------------------------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onInteract(PlayerInteractEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            if (event.useItemInHand() == org.bukkit.event.Event.Result.DENY) {
                return;
            }
            Player p = event.getPlayer();
            Action action = event.getAction();
            if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
                onRightClick(p, event);
            } else if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
                onLeftClick(p, event);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onInteractEntity(PlayerInteractEntityEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            if (event.getRightClicked() instanceof Villager && persistentFalse("Villagers")) {
                event.setCancelled(true);
                return;
            }
            if (event.getRightClicked() instanceof Player other) {
                Player p = event.getPlayer();
                String uuid = p.getUniqueId().toString();
                if (tempNotSet("-trading::" + uuid)
                        && heldNameContains(p, "<##E9C2FF>&lᴛʀᴀᴅᴇʀ")
                        && !hasNoTraderCurse(uuid)) {
                    event.setCancelled(true);
                    sendSwapOffer(p, other);
                }
            }
        }

        private boolean hasNoTraderCurse(String uuid) {
            return Vars.isSet("NoTrader::" + uuid) || !tempNotSet("-NoTrader::" + uuid);
        }

        private boolean hasNoUpgraderCurse(String uuid) {
            return Vars.isSet("NoUpgrader::" + uuid) || !tempNotSet("-NoUpgrader::" + uuid);
        }

        private void sendSwapOffer(Player p, Player other) {
            if (!swapEnabled() || p.isDead() || other.isDead() || hasNoTraderCurse(p.getUniqueId().toString())
                    || !tempNotSet("-trading::" + p.getUniqueId())) {
                Text.send(p, "<##FFE188>🔮 &cGem swaps are unavailable right now.");
                return;
            }
            if (p.equals(other)) {
                Text.send(p, "<##FFE188>🔮 &cYou can't swap with yourself.");
                return;
            }
            if (BlissGemOps.blissHasRestrictedMythic(p)) {
                Text.send(p, "You have a mythic gem, you can't trade it");
                return;
            }
            if (BlissGemOps.blissHasRestrictedMythic(other)) {
                Text.send(p, "That player has a mythic gem, they can't trade it");
                return;
            }
            if (BlissCommands.findSwapTrader(p) < 0) {
                Text.send(p, "<##FFE188>🔮 &cYou need a Trader to send a gem swap.");
                return;
            }
            SwapGemSnapshot senderGem = SwapGemSnapshot.capture(p);
            SwapGemSnapshot recipientGem = SwapGemSnapshot.capture(other);
            if (senderGem == null || recipientGem == null) {
                Text.send(p, "<##FFE188>🔮 &cBoth players need a gem to swap!");
                return;
            }
            if (senderGem.item().getAmount() != 1 || recipientGem.item().getAmount() != 1) {
                Text.send(p, "<##FFE188>🔮 &cStacked gems cannot be swapped.");
                return;
            }
            String gem1 = BlissGemOps.gemText(p, senderGem.item());
            String gem2 = BlissGemOps.gemText(other, recipientGem.item());
            if (gem1 == null || gem1.isEmpty() || gem2 == null || gem2.isEmpty()) {
                Text.send(p, "<##FFE188>🔮 &cBoth players need a recognizable gem to swap!");
                return;
            }
            var offer = SWAP_OFFERS.put(p.getUniqueId(), other.getUniqueId(), senderGem, recipientGem);
            Text.send(other, "<##FFE188>🔮 🔒 ᴛʀᴀᴅᴇ ᴏꜰꜰᴇʀ 🔒");
            Text.send(other, "<##FFE188>🔮 &e" + p.getName() + " &bwants to trade <##FFE188>gems");
            Text.send(other, "<##FFE188>🔮 &bYou receive a " + fmt(gem1)
                    + " &7Tier &b" + Bliss.getTier(senderGem.item()) + " <##FFE188>gem");
            Text.send(other, "<##FFE188>🔮 &bThey receive your " + fmt(gem2)
                    + " &7Tier &b" + Bliss.getTier(recipientGem.item()) + " <##FFE188>gem");
            Text.send(other, "<click:run_command:'/swapgem " + p.getName() + " " + offer.id()
                    + "'><hover:show_text:'&aClick to accept!'>"
                    + "<##FFE188>&aAccept</hover></click> &7| <click:run_command:'/swapgem decline "
                    + p.getName() + " " + offer.id() + "'><hover:show_text:'&cClick to decline'>"
                    + "<##FFE188>&cDecline</hover></click>");
            Text.send(p, "<##FFE188>🔮 Sent gem swap request to " + fmt(other.getName()));
            int seconds = Math.max(1, Math.min(300, plugin.getConfig().getInt("trading.swap.offer-seconds", 10)));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!SWAP_OFFERS.expire(offer)) return;
                Player sender = Bukkit.getPlayer(offer.sender());
                Player recipient = Bukkit.getPlayer(offer.recipient());
                if (sender != null && sender.isOnline()) Text.send(sender, "<##FFE188>🔮 &cSwap offer has expired");
                if (recipient != null && recipient.isOnline()) Text.send(recipient, "<##FFE188>🔮 &cSwap offer has expired");
            }, seconds * 20L);
        }

        private void onRightClick(Player p, PlayerInteractEvent event) {
            String uuid = p.getUniqueId().toString();

            // --- trader, no target: random re-roll animation (line 426) ---
            if (targetEntity(p) == null
                    && tempNotSet("-trading::" + uuid)
                    && heldNameContains(p, "<##E9C2FF>&lᴛʀᴀᴅᴇʀ")
                    && !hasNoTraderCurse(uuid)) {
                event.setCancelled(true);
                GoldTrader.Plan gold = GoldTrader.prepare(p);
                if (gold.status() == GoldTrader.Status.BLOCKED) {
                    Text.send(p, "&cYou cannot trade while carrying an awakened, restricted or invalid mythic gem.");
                    return;
                }
                ItemStack held = p.getInventory().getItemInMainHand();
                if (gold.status() == GoldTrader.Status.READY) {
                    // Prepare both replacements first; no inventory is removed during an animation.
                    ItemStack trader = held.clone();
                    trader.setAmount(trader.getAmount() - 1);
                    p.getInventory().setItem(gold.slot(), gold.result());
                    p.getInventory().setItemInMainHand(trader.getAmount() == 0 ? null : trader);
                    sound(p, "entity.player.levelup", 1f, 1f);
                    Text.send(p, "<##FFD773>🔮 <##A4FEF1>Your gold gem's unlocked gems were rerolled");
                    Bliss.resetCooldown(p);
                    BlissGemOps.advance(p, "bliss/trader");
                    return;
                }
                if (BlissGemOps.blissHasRestrictedMythic(p)) {
                    Text.send(p, "You have a mythic gem, you can't trade it");
                    return;
                }
                if (!tempFlag("-trading::" + uuid)) {
                    List<int[]> actions = new ArrayList<>(); // {tier, useOffhand}
                    for (ItemStack it : p.getInventory().getContents()) {
                        if (it == null || !Bliss.isGem(it)) {
                            continue;
                        }
                        int tier = Bliss.getTier(it);
                        if (tier == 2 || tier == 1) {
                            boolean offhandIsGem = Bliss.isGem(
                                    p.getInventory().getItemInOffHand());
                            actions.add(new int[]{tier, offhandIsGem ? 1 : 0});
                        }
                    }
                    if (actions.isEmpty()) {
                        Text.send(p, "<##FFD773>🔮 <##FF686F>You don't have a gem to trade");
                        return;
                    }
                    Vars.setTemp("-trading::" + uuid, true);
                    removeOne(p, held);
                    Vars.setTemp("-gemnames::" + uuid + "::*", new ArrayList<>(List.of(
                            "strength", "fire", "speed", "wealth", "flux", "astra",
                            "puff", "life")));
                    runTraderAnimation(p, actions, 0);
                }
                return;
            }

            // --- trader with target: swap offer (line 487) ---
            Entity target = targetEntity(p);
            if (target != null
                    && tempNotSet("-trading::" + uuid)
                    && heldNameContains(p, "<##E9C2FF>&lᴛʀᴀᴅᴇʀ")
                    && target instanceof Player other
                    && !hasNoTraderCurse(uuid)) {
                event.setCancelled(true);
                sendSwapOffer(p, other);
                return;
            }

            // --- upgrader (line 608) ---
            if (tempNotSet("-trading::" + uuid)
                    && (loreContains(p.getInventory().getItemInMainHand(),
                    "&7ʀɪɢʜᴛ-ᴄʟɪᴄᴋ ᴛᴏ ᴜᴘɢʀᴀᴅᴇ ʏᴏᴜʀ ɢᴇᴍ")
                    || loreContains(p.getInventory().getItemInMainHand(),
                    "&7ʀɪɢʜᴛ-ᴄʟɪᴄᴋ ᴜᴘɢʀᴀᴅᴇ ʏᴏᴜʀ ɢᴇᴍ"))) {
                event.setCancelled(true);
                if (BlissGemOps.blissHasRestrictedMythic(p)) {
                    Text.send(p, "You have a mythic gem, it's not upgradable");
                    return;
                }
                if (!hasNoUpgraderCurse(uuid)) {
                    ItemStack held = p.getInventory().getItemInMainHand();
                    var inv = p.getInventory();
                    for (int i = 0; i < inv.getSize(); i++) {
                        ItemStack it = inv.getItem(i);
                        if (it == null || !Bliss.isGem(it)) {
                            continue;
                        }
                        if (Bliss.getTier(it) != 1) {
                            Text.send(p, "<##FFD773>🔮 <##FF686F>Your gem is already upgraded");
                            continue;
                        }
                        Integer energy = Bliss.getEnergy(it);
                        String gem = Bliss.getGem(it);
                        if (energy == null || gem == null || gem.isEmpty()) {
                            continue;
                        }
                        ItemStack newGem = (ItemStack) Vars.getTemp(
                                "gem::" + gem + "::2::" + energy);
                        if (newGem == null) {
                            continue;
                        }
                        removeOne(p, held);
                        sound(p, "entity.player.levelup", 1f, 1f);
                        newGem = newGem.clone();
                        if (Boolean.TRUE.equals(
                                Vars.getTemp("-Options::UpdateGemNameOnUpgrade"))) {
                            ItemMeta meta = newGem.getItemMeta();
                            if (meta != null) {
                                meta.displayName(Bliss.itemName(it));
                                newGem.setItemMeta(meta);
                            }
                        }
                        inv.setItem(i, newGem);
                        BlissGemOps.advance(p, "bliss/next_level");
                        EmbedFeature.upgradeEmbed(p);
                        Text.send(p, "<##FFD773>🔮 <##B8FFFB>You have upgraded your gem "
                                + "to tier 2");
                        break;
                    }
                }
                return;
            }

            // --- energy bottle absorb (line 638) ---
            if (tempNotSet("-trading::" + uuid)
                    && heldNameIs(p, "<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")) {
                event.setCancelled(true);
                for (ItemStack it : p.getInventory().getContents()) {
                    if (it == null || !Bliss.isStandardEnergyGem(it)) {
                        continue;
                    }
                    Integer currentEnergy = Bliss.getEnergy(it);
                    if (currentEnergy == null || currentEnergy > 10) {
                        continue;
                    }
                    int energy = currentEnergy + 1;
                    String energyMsg = energyMessage(energy);
                    if (currentEnergy < 10) {
                        if (currentEnergy != 0) {
                            removeOne(p, p.getInventory().getItemInMainHand());
                            Bliss.setEnergy(p, energy);
                            Text.send(p, "<##FFD773>🔮 <##96FFD9>&lᴇɴᴇʀɢʏ &fabsorbed, "
                                    + "your gem is now at " + energyMsg);
                        } else {
                            Text.send(p, "<##B8FFFB>An energy bottle in your inventory "
                                    + "has expired!");
                            removeOne(p, p.getInventory().getItemInMainHand());
                            sound(p, "entity.allay.death", 1f, 1f);
                            sound(p, "entity.allay.ambient_without_item", 1f, 1f);
                        }
                        break;
                    }
                }
                // fall through: the original's separate overflow handler also runs
            }

            // --- overflow advancement (line ~683) ---
            if (tempNotSet("-trading::" + uuid)
                    && heldNameIs(p, "<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")) {
                for (ItemStack it : p.getInventory().getContents()) {
                    if (it != null && Bliss.isGem(it)
                            && Integer.valueOf(10).equals(Bliss.getEnergy(it))) {
                        BlissGemOps.advance(p, "bliss/overflowing");
                    }
                }
            }
        }

        private String fmt(String s) {
            return s == null ? "" : s;
        }

        private String energyMessage(int energy) {
            return switch (energy) {
                case 10 -> "<##57FFC7>Pristine &f+ <##96FFD9>5";
                case 9 -> "<##57FFC7>Pristine &f+ <##96FFD9>4";
                case 8 -> "<##57FFC7>Pristine &f+ <##96FFD9>3";
                case 7 -> "<##57FFC7>Pristine &f+ <##96FFD9>2";
                case 6 -> "<##57FFC7>Pristine &f+ <##96FFD9>1";
                case 5 -> "<##57FFC7>Pristine";
                case 4 -> "<##57FF8F>Scratched";
                case 3 -> "<##7958DB>Cracked";
                case 2 -> "<##FFC929>Damaged";
                case 1 -> "<##FF1111>Ruined";
                case 0 -> "&7Broken";
                default -> "N/A";
            };
        }

        private boolean loreContains(ItemStack item, String needle) {
            if (item == null || item.getType().isAir()) {
                return false;
            }
            for (var line : Bliss.loreOf(item)) {
                if (Text.plain(line).equals(Text.plain(Text.mm(needle)))) {
                    return true;
                }
            }
            return false;
        }

        private void onLeftClick(Player p, PlayerInteractEvent event) {
            String uuid = p.getUniqueId().toString();
            if (!heldNameIs(p, "<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ")) {
                return;
            }
            if (!p.isSneaking()) {
                return;
            }
            if (tempNotSet("-tokencd::" + uuid)) {
                Vars.setTemp("-tokencd::" + uuid, true);
                sound(p, "ritualvfx:unlock", 2f, 1f);
                Text.send(p, "&e(i)&f. <##FFD773>🔮 &aRepeat to convert Energy");
                Bukkit.getScheduler().runTaskLater(plugin, () ->
                        Vars.deleteTemp("-tokencd::" + uuid), 100L);
            } else {
                ItemStack token = (ItemStack) Vars.getTemp("energytoken");
                if (token == null) {
                    return;
                }
                ItemStack held = p.getInventory().getItemInMainHand();
                removeOne(p, held);
                if (!Bliss.canHold(p, token)) {
                    p.getWorld().dropItemNaturally(p.getLocation(), token.clone());
                } else {
                    ItemStack give = token.clone();
                    give.setAmount(1);
                    p.getInventory().addItem(give);
                }
            }
        }

        // ---- trader animation chain ----------------------------------

        /**
         * Skript: the six-step {@code loop6 times} CMD shuffle, chained with
         * 0.5 s waits, then {@code RandomGem} + reset + advancement.
         */
        private void runTraderAnimation(Player p, List<int[]> actions, int actionIndex) {
            if (actionIndex >= actions.size()) {
                BlissGemOps.randomGem(p);
                sound(p, "entity.player.levelup", 1f, 1f);
                String uuid = p.getUniqueId().toString();
                Vars.deleteTemp("-trading::" + uuid);
                Bliss.resetCooldown(p);
                BlissGemOps.advance(p, "bliss/trader");
                return;
            }
            int[] action = actions.get(actionIndex);
            int tier = action[0];
            boolean useOffhand = action[1] == 1;
            // Find the current gem stack matching this tier.
            ItemStack newGem = null;
            for (ItemStack it : p.getInventory().getContents()) {
                if (it != null && Bliss.isGem(it) && Bliss.getTier(it) == tier) {
                    newGem = it.clone();
                    break;
                }
            }
            if (newGem == null) {
                runTraderAnimation(p, actions, actionIndex + 1);
                return;
            }
            int[] finalCmd = {tier == 2 ? 2 : 1};
            stepTrader(p, actions, actionIndex, tier, useOffhand, newGem, finalCmd, 0);
        }

        private void stepTrader(Player p, List<int[]> actions, int actionIndex, int tier,
                                boolean useOffhand, ItemStack newGem, int[] cmd, int step) {
            String uuid = p.getUniqueId().toString();
            if (!p.isOnline()) {
                Vars.deleteTemp("-trading::" + uuid);
                return;
            }
            if (step >= 6) {
                runTraderAnimation(p, actions, actionIndex + 1);
                return;
            }
            boolean died = tempFlag("-died::" + uuid);
            if (!died) {
                removeOne(p, newGem);
                ItemMeta meta = newGem.getItemMeta();
                if (meta != null) {
                    int base = tier == 2 ? 2 : 1;
                    int[] choices = tier == 2
                            ? new int[]{2, 4, 6, 8, 10, 12, 14, 16}
                            : new int[]{1, 3, 5, 7, 9, 11, 13, 15};
                    int pick = choices[java.util.concurrent.ThreadLocalRandom.current()
                            .nextInt(choices.length)];
                    Bliss.setCustomModelData(meta, pick);
                    newGem.setItemMeta(meta);
                    cmd[0] = pick;
                }
                if (useOffhand) {
                    p.getInventory().setItemInOffHand(newGem.clone());
                } else {
                    p.getInventory().addItem(newGem.clone());
                }
                sound(p, "block.amethyst_block.break", 20f, 2f);
            }
            Bukkit.getScheduler().runTaskLater(plugin, () ->
                    stepTrader(p, actions, actionIndex, tier, useOffhand, newGem, cmd,
                            step + 1), 10L);
        }

        // ---- protection guards ---------------------------------------

        @EventHandler(priority = EventPriority.NORMAL)
        public void onVillagerInteract(EntityInteractEvent event) {
            if (!(event.getEntity() instanceof Villager)) {
                return;
            }
            if (persistentFalse("Villagers")) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onCraft(CraftItemEvent event) {
            if (event.getRecipe().getResult().getType() == Material.GOLDEN_APPLE
                    && persistentFalse("Gaps")) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onCrafterCraft(CrafterCraftEvent event) {
            if (event.getRecipe() != null
                    && event.getRecipe().getResult().getType() == Material.GOLDEN_APPLE
                    && persistentFalse("Gaps")) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onShoot(ProjectileLaunchEvent event) {
            if (event.getEntity() instanceof EnderPearl && persistentFalse("Pearls")) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.NORMAL)
        public void onIgnite(BlockIgniteEvent event) {
            // Skript: "on ignition" binds to BlockIgniteEvent.
            if (Boolean.TRUE.equals(Vars.getTemp("-BlurringIgniteFalse"))) {
                event.setCancelled(true);
            }
        }
    }

}
