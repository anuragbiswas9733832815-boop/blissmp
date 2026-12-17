package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

/**
 * Conversion of {@code Main system/energy-bottle.sk} — the expiring energy-bottle
 * system (Skript core PDC data tags, per-minute expiry, world scan queue).
 *
 * <p>PDC keys are written exactly like Skript's {@code number data tag} /
 * {@code data tag}: whole numbers are stored as {@link PersistentDataType#INTEGER},
 * fractional numbers as {@link PersistentDataType#DOUBLE}, strings as
 * {@link PersistentDataType#STRING} — the same mapping {@code PDCSerializer}
 * derives from the stored value's class.</p>
 */
public final class EnergyBottleFeature implements Feature {

    static final String BOTTLE_NAME =
            "<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ";
    private static final String KEY_REMAINING = "bliss:energy_remaining";
    private static final String KEY_LAST_MINUTE = "bliss:energy_last_minute";
    private static final String KEY_OWNER = "bliss:energy_owner";

    private record ChunkCoord(String worldName, int x, int z) {
    }

    /** In-memory chunk scan queue (replaces persistent SQLite queue that leaked rows). */
    private static final Deque<ChunkCoord> SCAN_QUEUE = new ArrayDeque<>();
    private static final int CHUNKS_PER_TICK = 2;

    private BlissMP plugin;
    private Listener listener;
    private BukkitTask minuteTask;
    private BukkitTask scanTask;

    @Override
    public String name() {
        return "energy-bottle.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;

        // Purge any legacy persisted scan queue rows that previous versions leaked into SQLite.
        SCAN_QUEUE.clear();
        int purged = Vars.deletePrefix("bliss::energyScanQueue::");
        if (purged > 0) {
            plugin.getLogger().info("Purged " + purged
                    + " legacy bliss::energyScanQueue::* entries from variables.db.");
        }
        Vars.delete("bliss::energyScanCursor");
        Vars.delete("bliss::energyScanBuilding");
        Vars.delete("bliss::energyTimerRunning");

        listener = new BottleListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        // every 60 seconds:
        minuteTask = Bukkit.getScheduler().runTaskTimer(plugin, this::everyMinute,
                20L * 60, 20L * 60);
        // every 1 tick:
        scanTask = Bukkit.getScheduler().runTaskTimer(plugin, this::scanTick,
                1L, 1L);
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        if (minuteTask != null) {
            minuteTask.cancel();
            minuteTask = null;
        }
        if (scanTask != null) {
            scanTask.cancel();
            scanTask = null;
        }
        SCAN_QUEUE.clear();
        // on skript stop: migrate temp Trusted lists to persistent storage
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            List<Object> tempTrusted = Vars.getTempList("-Trusted::" + uuid + "::*");
            if (tempTrusted != null) {
                Vars.set("Trusted::" + uuid + "::*", tempTrusted);
            }
        }
        Vars.deletePrefix("bliss::energyScanQueue::");
        Vars.delete("bliss::energyScanCursor");
        Vars.delete("bliss::energyScanBuilding");
        Vars.delete("bliss::energyTimerRunning");
    }

    // ------------------------------------------------------------------
    // PDC helpers (Skript "number data tag" / "data tag" semantics)
    // ------------------------------------------------------------------

    private static org.bukkit.NamespacedKey pdcKey(String key) {
        return new org.bukkit.NamespacedKey("bliss", key.substring("bliss:".length()));
    }

    static void setNumber(ItemStack item, String key, double value) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        if (value == Math.floor(value) && !Double.isInfinite(value)) {
            meta.getPersistentDataContainer().set(pdcKey(key),
                    PersistentDataType.INTEGER, (int) value);
        } else {
            meta.getPersistentDataContainer().set(pdcKey(key),
                    PersistentDataType.DOUBLE, value);
        }
        item.setItemMeta(meta);
    }

    static Double getNumber(ItemStack item, String key) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        var container = meta.getPersistentDataContainer();
        org.bukkit.NamespacedKey namespacedKey = pdcKey(key);
        if (container.has(namespacedKey, PersistentDataType.INTEGER)) {
            Integer intValue = container.get(namespacedKey, PersistentDataType.INTEGER);
            if (intValue != null) {
                return intValue.doubleValue();
            }
        }
        if (container.has(namespacedKey, PersistentDataType.DOUBLE)) {
            return container.get(namespacedKey, PersistentDataType.DOUBLE);
        }
        return null;
    }

    static void setString(ItemStack item, String key, String value) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        meta.getPersistentDataContainer().set(pdcKey(key),
                PersistentDataType.STRING, value);
        item.setItemMeta(meta);
    }

    static String getString(ItemStack item, String key) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        var container = meta.getPersistentDataContainer();
        org.bukkit.NamespacedKey namespacedKey = pdcKey(key);
        if (!container.has(namespacedKey, PersistentDataType.STRING)) {
            return null;
        }
        return container.get(namespacedKey, PersistentDataType.STRING);
    }

    // ------------------------------------------------------------------
    // Bottle helpers
    // ------------------------------------------------------------------

    public static boolean isBottle(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        // Skript: name of {_i} is "<##96FFD9>&lᴇɴᴇʀɢʏ <##FFE4AB>ɪɴ ᴀ ʙᴏᴛᴛʟᴇ"
        var name = Bliss.itemName(item);
        if (name == null) {
            return false;
        }
        return Text.canonicalNeedle(BOTTLE_NAME).equals(Text.serialize(name));
    }

    /** Skript: {@code createEnergyBottle(owner, mins)}. */
    public static ItemStack createEnergyBottle(String owner, int mins) {
        if (!Vars.isSet("bliss::energyMinute")) {
            Vars.set("bliss::energyMinute", 0);
        }
        ItemStack nautilus = new ItemStack(Material.NAUTILUS_SHELL);
        ItemMeta meta = nautilus.getItemMeta();
        meta.displayName(Text.parse(BOTTLE_NAME));
        meta.lore(List.of(
                Text.parse("<##96FFD9>&lFrom: <##FFE4AB>" + owner),
                Text.parse("&7Expires in: &f&l" + mins + "<##FFE4AB> minutes")));
        nautilus.setItemMeta(meta);
        setNumber(nautilus, KEY_REMAINING, mins);
        setNumber(nautilus, KEY_LAST_MINUTE, Vars.getInt("bliss::energyMinute", 0));
        setString(nautilus, KEY_OWNER, owner);
        nautilus = applyModelData(nautilus, 300);
        return nautilus;
    }

    private static ItemStack applyModelData(ItemStack item, int data) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            Bliss.setCustomModelData(meta, data);
            item.setItemMeta(meta);
        }
        return item;
    }

    /** Skript: {@code giveEnergyBottles(p, owner, quantity, mins)}. */
    public static void giveEnergyBottles(Player player, String owner,
                                         int quantity, int mins) {
        int left = (int) Math.floor(quantity);
        while (left > 0) {
            ItemStack stack = createEnergyBottle(owner, mins);
            if (left > 64) {
                stack.setAmount(64);
                left -= 64;
            } else {
                stack.setAmount(left);
                left = 0;
            }
            player.getInventory().addItem(stack);
        }
    }

    /** Formats a whole number without decimals (Skript's {@code %number%}). */
    static String numberString(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }

    /**
     * Skript: {@code updateEnergyBottle(i)} — ticks one bottle's expiration and
     * returns the updated item, or AIR when it expired.
     */
    public static ItemStack updateEnergyBottle(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return new ItemStack(Material.AIR);
        }
        if (!isBottle(item)) {
            return item;
        }
        if (!Vars.isSet("bliss::energyMinute")) {
            Vars.set("bliss::energyMinute", 0);
        }
        int minuteNow = Vars.getInt("bliss::energyMinute", 0);
        Double remaining = getNumber(item, KEY_REMAINING);
        Double lastMinute = getNumber(item, KEY_LAST_MINUTE);
        String owner = getString(item, KEY_OWNER);

        if (remaining == null) {
            remaining = 60d;
            // Recover the remaining minutes from the lore (both spacing variants).
            List<net.kyori.adventure.text.Component> lore = Bliss.loreOf(item);
            for (int candidate = 0; candidate <= 60; candidate++) {
                String withSpace = Text.plain(Text.parse(
                        "&7Expires in: &f&l" + candidate + " <##FFE4AB> minutes"));
                String noSpace = Text.plain(Text.parse(
                        "&7Expires in: &f&l" + candidate + "<##FFE4AB> minutes"));
                boolean found = false;
                for (var line : lore) {
                    String flat = Text.plain(line);
                    if (flat.contains(withSpace) || flat.contains(noSpace)) {
                        remaining = (double) candidate;
                        found = true;
                        break;
                    }
                }
                if (found) {
                    break;
                }
            }
            if (Vars.getBool("bliss::energyTimerRunning", false)) {
                remaining -= 1;
            }
            lastMinute = (double) minuteNow;
        } else {
            if (lastMinute == null) {
                lastMinute = (double) minuteNow;
            }
            double elapsedMinutes = minuteNow - lastMinute;
            if (elapsedMinutes > 0) {
                remaining -= elapsedMinutes;
                lastMinute = (double) minuteNow;
            }
        }

        remaining = Math.floor(remaining);
        if (remaining <= 0) {
            return new ItemStack(Material.AIR);
        }

        if (owner == null) {
            owner = "None";
            for (var line : Bliss.loreOf(item)) {
                String flat = Text.plain(line);
                if (flat.contains("From:")) {
                    flat = flat.replace("<##96FFD9>&lFrom: <##FFE4AB>", "");
                    flat = flat.replace("<##96FFD9>&lFrom: ", "");
                    flat = flat.replace("From: ", "");
                    owner = flat;
                    break;
                }
            }
            setString(item, KEY_OWNER, owner);
        }

        setNumber(item, KEY_REMAINING, remaining);
        setNumber(item, KEY_LAST_MINUTE, lastMinute);

        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.lore(List.of(
                    Text.parse("<##96FFD9>&lFrom: <##FFE4AB>" + owner),
                    Text.parse("&7Expires in: &f&l" + numberString(remaining)
                            + "<##FFE4AB> minutes")));
            item.setItemMeta(meta);
        }
        return item;
    }

    private static void playAllay(Player player) {
        player.playSound(net.kyori.adventure.sound.Sound.sound(
                Key.key("entity.allay.death"),
                net.kyori.adventure.sound.Sound.Source.MASTER, 1f, 1f));
        player.playSound(net.kyori.adventure.sound.Sound.sound(
                Key.key("entity.allay.ambient_without_item"),
                net.kyori.adventure.sound.Sound.Source.MASTER, 1f, 1f));
    }

    /** Skript: {@code updateEnergyBottleInventory(inv, notify)}. */
    public static void updateEnergyBottleInventory(Inventory inventory, String notify) {
        int size = inventory.getSize();
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack == null || stack.getType().isAir()) {
                continue;
            }
            if (isBottle(stack)) {
                ItemStack updated = updateEnergyBottle(stack);
                inventory.setItem(slot, updated);
                if (updated.getType().isAir() && !"silent".equals(notify)) {
                    Player notified = Bukkit.getPlayer(notify);
                    if (notified != null) {
                        notified.sendMessage(Text.parse(
                                "<##B8FFFB>An energy bottle has expired!"));
                        playAllay(notified);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // World scan queue
    // ------------------------------------------------------------------

    /** Skript: {@code queueEnergyBottleScan()} — lightweight in-memory chunk queue. */
    public static void queueEnergyBottleScan(BlissMP plugin) {
        if (!SCAN_QUEUE.isEmpty()) {
            return;
        }
        for (World world : Bukkit.getWorlds()) {
            String worldName = world.getName();
            for (Chunk chunk : world.getLoadedChunks()) {
                SCAN_QUEUE.addLast(new ChunkCoord(worldName, chunk.getX(), chunk.getZ()));
            }
        }
    }

    /** The {@code every 1 tick} scan processor: gently drains up to 2 chunks per tick. */
    private void scanTick() {
        if (SCAN_QUEUE.isEmpty()) {
            return;
        }
        for (int i = 0; i < CHUNKS_PER_TICK; i++) {
            ChunkCoord coord = SCAN_QUEUE.pollFirst();
            if (coord == null) {
                Vars.delete("bliss::energyTimerRunning");
                return;
            }
            World world = Bukkit.getWorld(coord.worldName());
            if (world != null && world.isChunkLoaded(coord.x(), coord.z())) {
                Chunk chunk = world.getChunkAt(coord.x(), coord.z());
                // Paper useSnapshot=false avoids deep-cloning every chest/hopper BlockState.
                for (BlockState state : chunk.getTileEntities(false)) {
                    if (state instanceof org.bukkit.inventory.InventoryHolder holder) {
                        String typeName = state.getType().name();
                        boolean matches = typeName.equals("CHEST")
                                || typeName.equals("TRAPPED_CHEST")
                                || typeName.equals("BARREL")
                                || typeName.equals("HOPPER")
                                || typeName.equals("DISPENSER")
                                || typeName.equals("DROPPER")
                                || typeName.equals("FURNACE")
                                || typeName.equals("BLAST_FURNACE")
                                || typeName.equals("SMOKER")
                                || typeName.equals("BREWING_STAND")
                                || typeName.equals("CRAFTER")
                                || typeName.contains("SHULKER_BOX");
                        if (matches) {
                            updateEnergyBottleInventory(holder.getInventory(), "silent");
                        }
                    }
                }
                for (Entity entity : chunk.getEntities()) {
                    if (entity instanceof Item itemEntity) {
                        ItemStack stack = itemEntity.getItemStack();
                        if (isBottle(stack)) {
                            ItemStack updated = updateEnergyBottle(stack);
                            if (updated.getType().isAir()) {
                                itemEntity.remove();
                            } else {
                                itemEntity.setItemStack(updated);
                            }
                        }
                    } else if (entity instanceof org.bukkit.inventory.InventoryHolder holder) {
                        String entityTypeName = entity.getType().name();
                        if (entityTypeName.equals("MINECART_CHEST")
                                || entityTypeName.equals("MINECART_HOPPER")) {
                            updateEnergyBottleInventory(holder.getInventory(), "silent");
                        }
                    }
                }
            }
            if (SCAN_QUEUE.isEmpty()) {
                Vars.delete("bliss::energyTimerRunning");
                return;
            }
        }
    }

    // ------------------------------------------------------------------
    // Timers
    // ------------------------------------------------------------------

    private void everyMinute() {
        if (!Vars.isSet("bliss::energyMinute")) {
            Vars.set("bliss::energyMinute", 0);
        }
        Vars.set("bliss::energyMinute", Vars.getInt("bliss::energyMinute", 0) + 1);
        Vars.set("bliss::energyTimerRunning", true);
        for (Player player : Bukkit.getOnlinePlayers()) {
            updateEnergyBottleInventory(player.getInventory(), player.getName());
            updateEnergyBottleInventory(player.getEnderChest(), player.getName());
        }
        if (SCAN_QUEUE.isEmpty()) {
            queueEnergyBottleScan(plugin);
        }
    }

    // ------------------------------------------------------------------
    // Listeners
    // ------------------------------------------------------------------

    private final class BottleListener implements Listener {

        /** on inventory open → update the opened inventory. */
        @EventHandler(priority = EventPriority.NORMAL)
        public void onInventoryOpen(InventoryOpenEvent event) {
            updateEnergyBottleInventory(event.getInventory(),
                    event.getPlayer().getName());
        }

        /** on right click → update/cancel with the held energy bottle (LOW so expiry runs before absorption). */
        @EventHandler(priority = EventPriority.LOW)
        public void onRightClick(PlayerInteractEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                    && event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!isBottle(held)) {
                return;
            }
            ItemStack bottle = updateEnergyBottle(held.clone());
            if (bottle.getType().isAir()) {
                player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
                event.setCancelled(true);
                player.sendMessage(Text.parse(
                        "<##B8FFFB>An energy bottle has expired!"));
                playAllay(player);
                return;
            }
            player.getInventory().setItemInMainHand(bottle);
        }

        /** on join (both handlers). */
        @EventHandler(priority = EventPriority.NORMAL)
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            if (!Vars.isSet("particlelvl::" + uuid)) {
                Vars.set("particlelvl::" + uuid, "default");
            }
            updateEnergyBottleInventory(player.getInventory(), player.getName());
            updateEnergyBottleInventory(player.getEnderChest(), player.getName());
            Vars.deleteTemp("-atenergy::" + uuid);
        }
    }
}
