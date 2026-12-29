package com.blissmp.features.vows;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Soul Compass tracking from updated/Binding Vows/-trackvow.sk. */
public final class TrackVowFeature implements Feature, Listener, CommandManager.CommandHandler {
    private static final String TAG = "VowTrack";
    private static final String OWNER_PREFIX = "VowTrack:";
    private static final NamespacedKey COMPASS_KEY = new NamespacedKey("blissmp", "vow_track_compass");
    private static final NamespacedKey TARGET_KEY = new NamespacedKey("blissmp", "vow_track_target");
    private static final Map<UUID, Displays> ACTIVE = new HashMap<>();
    private final Map<UUID, Integer> spins = new HashMap<>();
    private final Map<UUID, Integer> pulses = new HashMap<>();
    private BukkitTask task;

    private record Displays(ItemDisplay item, TextDisplay text, Interaction hitbox) { }

    private static final class Menu implements InventoryHolder {
        private final UUID owner;
        private Inventory inventory;
        Menu(UUID owner) { this.owner = owner; }
        @Override public @NotNull Inventory getInventory() { return inventory; }
    }

    @Override public String name() { return "Binding Vows/-trackvow.sk"; }

    @Override
    public void enable(BlissMP plugin) {
        clearTaggedEntities();
        plugin.getCommands().register(this, "track", "trackclear");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) tick(player);
        }, 2L, 2L);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        if (task != null) task.cancel();
        task = null;
        for (UUID id : List.copyOf(ACTIVE.keySet())) removeDisplays(id);
        spins.clear();
        pulses.clear();
    }

    static boolean validTargetSelection(UUID owner, UUID target) {
        return owner != null && target != null && !owner.equals(target);
    }

    private static boolean hasVow(Player p) {
        return "track".equalsIgnoreCase(Vars.getString("vow::of::" + p.getUniqueId(), ""));
    }

    private static String locationKey(UUID id) { return "vow::track::cloc::" + id; }
    private static String targetKey(UUID id) { return "vow::track::target::" + id; }
    private static String targetNameKey(UUID id) { return "vow::track::tname::" + id; }

    private static ItemStack compass() {
        ItemStack item = new ItemStack(Material.RECOVERY_COMPASS);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.mm("<##7FF0FF>&lꜱᴏᴜʟ ᴄᴏᴍᴘᴀꜱꜱ"));
        meta.lore(List.of(Text.mm("&7Right click to place it."),
                Text.mm("&7Shift right click it to pick who to track."),
                Text.mm("&7Right click it to pick it up.")));
        meta.getPersistentDataContainer().set(COMPASS_KEY, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private static boolean isCompass(ItemStack item) {
        if (item == null || item.getType() != Material.RECOVERY_COMPASS || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta.getPersistentDataContainer().has(COMPASS_KEY, PersistentDataType.BYTE)) return true;
        return meta.displayName() != null && Text.plain(meta.displayName()).contains("ꜱᴏᴜʟ ᴄᴏᴍᴘᴀꜱꜱ");
    }

    private static void giveCompass(Player player) {
        for (ItemStack remaining : player.getInventory().addItem(compass()).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), remaining);
        }
    }

    private static void removeDisplays(UUID id) {
        Displays displays = ACTIVE.remove(id);
        if (displays == null) return;
        displays.item().remove();
        displays.text().remove();
        displays.hitbox().remove();
    }

    private static int clearTaggedEntities() {
        int removed = 0;
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if ((entity instanceof ItemDisplay || entity instanceof TextDisplay || entity instanceof Interaction)
                        && entity.getScoreboardTags().contains(TAG)) {
                    entity.remove();
                    removed++;
                }
            }
        }
        ACTIVE.clear();
        return removed;
    }

    /** Remove a player's placed compass and target when their vow is lifted. */
    public static void clearPlayer(Player player) {
        UUID id = player.getUniqueId();
        removeDisplays(id);
        Vars.delete(locationKey(id));
        Vars.delete(targetKey(id));
        Vars.delete(targetNameKey(id));
    }

    private static void spawn(Player player, Location location) {
        UUID id = player.getUniqueId();
        removeDisplays(id);
        World world = location.getWorld();
        if (world == null) return;
        ItemDisplay item = world.spawn(location, ItemDisplay.class, entity -> {
            entity.setItemStack(new ItemStack(Material.RECOVERY_COMPASS));
            entity.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(0.9f), new Quaternionf()));
            entity.setBrightness(new Display.Brightness(15, 15));
            entity.setTeleportDuration(2);
            entity.setGlowing(true);
            entity.setGlowColorOverride(Color.fromRGB(127, 240, 255));
            entity.addScoreboardTag(TAG);
            entity.setPersistent(false);
        });
        TextDisplay text = world.spawn(location.clone().add(0, 0.75, 0), TextDisplay.class, entity -> {
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(0.7f), new Quaternionf()));
            entity.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            entity.setShadowed(true);
            entity.setBrightness(new Display.Brightness(15, 15));
            entity.addScoreboardTag(TAG);
            entity.setPersistent(false);
        });
        Interaction hit = world.spawn(location.clone().add(0, -0.45, 0), Interaction.class, entity -> {
            entity.setInteractionWidth(0.9f);
            entity.setInteractionHeight(0.9f);
            entity.addScoreboardTag(TAG);
            entity.addScoreboardTag(OWNER_PREFIX + id);
            entity.setPersistent(false);
        });
        ACTIVE.put(id, new Displays(item, text, hit));
    }

    private void tick(Player player) {
        UUID id = player.getUniqueId();
        Location location = Vars.getLocation(locationKey(id));
        if (location == null || location.getWorld() == null) return;
        if (!hasVow(player)) {
            clearPlayer(player);
            return;
        }
        Displays displays = ACTIVE.get(id);
        if (displays == null || !displays.item().isValid() || !displays.text().isValid() || !displays.hitbox().isValid()) {
            spawn(player, location);
            return;
        }
        int spin = (spins.getOrDefault(id, 0) + 6) % 360;
        spins.put(id, spin);
        Location facing = location.clone();
        facing.setYaw(spin);
        facing.setPitch(0);
        displays.item().teleport(facing);
        UUID targetId = LinkVowFeature.parsePartner(Vars.get(targetKey(id)));
        if (targetId == null) {
            displays.text().text(Text.mm("<##7FF0FF>ꜱᴏᴜʟ ᴄᴏᴍᴘᴀꜱꜱ\n<##8A8A8A>ꜱʜɪꜰᴛ ʀɪɢʜᴛ ᴄʟɪᴄᴋ ᴛᴏ ᴛʀᴀᴄᴋ"));
            return;
        }
        String name = Vars.getString(targetNameKey(id), "Unknown");
        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !target.isOnline()) {
            displays.text().text(Text.mm("<##FF5555>" + name + "\n<##8A8A8A>ᴏꜰꜰʟɪɴᴇ"));
            return;
        }
        if (!target.getWorld().equals(location.getWorld())) {
            displays.text().text(Text.mm("<##FF5555>" + name + "\n<##B48CFF>ᴅɪꜰꜰᴇʀᴇɴᴛ ᴅɪᴍᴇɴꜱɪᴏɴ"));
            return;
        }
        Vector direction = target.getLocation().clone().add(0, 1, 0).toVector().subtract(location.toVector());
        double distance = direction.length();
        displays.text().text(Text.mm("<##FF5555>" + name + "\n<##7FF0FF>" + Math.round(distance) + "ᴍ"));
        if (distance < 0.5) return;
        direction.normalize();
        for (int i = 1; i <= 10; i++) {
            location.getWorld().spawnParticle(Particle.END_ROD, location.clone().add(direction.clone().multiply(i * 0.3)), 1, 0, 0, 0, 0);
        }
        int pulse = pulses.getOrDefault(id, 0) + 1;
        pulses.put(id, pulse);
        if (pulse % 10 == 0) {
            location.getWorld().spawnParticle(Particle.SOUL, location.clone().add(direction.multiply(3)), 3, 0.08, 0.08, 0.08, 0.01);
        }
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        String command = label.toLowerCase(java.util.Locale.ROOT);
        int colon = command.indexOf(':');
        if (colon >= 0) command = command.substring(colon + 1);
        if (command.equals("trackclear")) {
            if (!sender.isOp()) return true;
            sender.sendMessage(Text.mm("&aRemoved " + clearTaggedEntities() + " Soul Compass entities."));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.mm("&cOnly players can use this command."));
            return true;
        }
        if (!hasVow(player)) {
            player.sendMessage(Text.mm("&cOnly the Track Vow can do this."));
            return true;
        }
        giveCompass(player);
        player.sendActionBar(Text.mm("<##7FF0FF>ʏᴏᴜ ɢᴏᴛ ʏᴏᴜʀ ꜱᴏᴜʟ ᴄᴏᴍᴘᴀꜱꜱ"));
        return true;
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInteract(PlayerInteractEvent event) {
        // Paper may pre-cancel right-click-air when vanilla has no action.
        if (event.useInteractedBlock() == Event.Result.DENY && event.getAction() != Action.RIGHT_CLICK_AIR) return;
        if (!Bliss.isPrimaryRightClick(event)) return;
        Player player = event.getPlayer();
        boolean holdingCompass = isCompass(player.getInventory().getItemInMainHand());
        if (holdingCompass) {
            event.setCancelled(true);
            if (!hasVow(player) || lookingAtCompass(player)) return;
            Block block = player.getTargetBlockExact(6);
            Location location = block != null && !block.getType().isAir()
                    ? block.getLocation().add(0.5, 1.6, 0.5)
                    : player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(2));
            ItemStack hand = player.getInventory().getItemInMainHand();
            hand.setAmount(hand.getAmount() - 1);
            player.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);
            Vars.set(locationKey(player.getUniqueId()), location);
            spawn(player, location);
            player.getWorld().playSound(location, "item.lodestone_compass.lock", 1f, 1f);
            player.getWorld().playSound(location, "particle.soul_escape", 1f, 1f);
        } else if (hasVow(player) && lookingAtCompass(player)) {
            event.setCancelled(true);
            if (player.isSneaking()) openMenu(player);
            else pickup(player);
        }
    }

    private static boolean lookingAtCompass(Player player) {
        Location location = Vars.getLocation(locationKey(player.getUniqueId()));
        Location eye = player.getEyeLocation();
        if (location == null || location.getWorld() == null || !location.getWorld().equals(eye.getWorld())) return false;
        Vector direction = location.toVector().subtract(eye.toVector());
        double distance = direction.length();
        if (distance > 5) return false;
        if (distance < 0.2) return true;
        return direction.normalize().dot(eye.getDirection()) > 0.93;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onEntityClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !event.getRightClicked().getScoreboardTags().contains(TAG)) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!event.getRightClicked().getScoreboardTags().contains(OWNER_PREFIX + player.getUniqueId())) {
            player.sendActionBar(Text.mm("&cThis isn't your Soul Compass."));
            return;
        }
        if (!hasVow(player)) return;
        if (player.isSneaking()) openMenu(player);
        else pickup(player);
    }

    private static void pickup(Player player) {
        UUID id = player.getUniqueId();
        if (Vars.getLocation(locationKey(id)) == null) return;
        removeDisplays(id);
        Vars.delete(locationKey(id));
        giveCompass(player);
        player.playSound(player.getLocation(), "entity.item.pickup", 1f, 1f);
        player.sendActionBar(Text.mm("<##7FF0FF>ꜱᴏᴜʟ ᴄᴏᴍᴘᴀꜱꜱ ᴘɪᴄᴋᴇᴅ ᴜᴘ"));
    }

    private static void openMenu(Player player) {
        Menu holder = new Menu(player.getUniqueId());
        Inventory inventory = Bukkit.createInventory(holder, 54, Text.mm("<##7FF0FF>ꜱᴏᴜʟ ᴄᴏᴍᴘᴀꜱꜱ"));
        holder.inventory = inventory;
        int slot = 0;
        for (Player candidate : Bukkit.getOnlinePlayers()) {
            if (candidate.getUniqueId().equals(player.getUniqueId()) || slot >= 45) continue;
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(candidate);
            meta.displayName(Text.mm("<##FF5555>" + candidate.getName()));
            meta.lore(List.of(Text.mm("&7Click to track.")));
            meta.getPersistentDataContainer().set(TARGET_KEY, PersistentDataType.STRING, candidate.getUniqueId().toString());
            head.setItemMeta(meta);
            inventory.setItem(slot++, head);
        }
        ItemStack stop = new ItemStack(Material.BARRIER);
        ItemMeta meta = stop.getItemMeta();
        meta.displayName(Text.mm("&cStop tracking"));
        stop.setItemMeta(meta);
        inventory.setItem(49, stop);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !menu.owner.equals(player.getUniqueId()) || !hasVow(player)) return;
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize()) return;
        ItemStack item = event.getCurrentItem();
        if (item == null) return;
        UUID owner = player.getUniqueId();
        if (event.getRawSlot() == 49 && item.getType() == Material.BARRIER) {
            Vars.delete(targetKey(owner));
            player.closeInventory();
            player.sendActionBar(Text.mm("&7ᴛʀᴀᴄᴋɪɴɢ ꜱᴛᴏᴘᴘᴇᴅ"));
            return;
        }
        if (item.getType() != Material.PLAYER_HEAD || !item.hasItemMeta()) return;
        String value = item.getItemMeta().getPersistentDataContainer().get(TARGET_KEY, PersistentDataType.STRING);
        UUID id = LinkVowFeature.parsePartner(value);
        Player target = id == null ? null : Bukkit.getPlayer(id);
        if (target == null || !target.isOnline() || !validTargetSelection(owner, target.getUniqueId())) return;
        Vars.set(targetKey(owner), id.toString());
        Vars.set(targetNameKey(owner), target.getName());
        player.closeInventory();
        player.playSound(player.getLocation(), "item.lodestone_compass.lock", 1f, 1.2f);
        player.sendActionBar(Text.mm("<##7FF0FF>ɴᴏᴡ ᴛʀᴀᴄᴋɪɴɢ <##FF5555>" + target.getName()));
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        removeDisplays(id);
        spins.remove(id);
        pulses.remove(id);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player attacker = event.getEntity().getKiller();
        if (attacker == null || !hasVow(attacker)) return;
        UUID selected = LinkVowFeature.parsePartner(Vars.get(targetKey(attacker.getUniqueId())));
        if (event.getEntity().getUniqueId().equals(selected)) Vars.delete(targetKey(attacker.getUniqueId()));
    }
}
