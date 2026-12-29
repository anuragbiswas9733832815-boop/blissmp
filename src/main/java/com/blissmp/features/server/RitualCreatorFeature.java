package com.blissmp.features.server;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.utils.Bliss;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;

/** Operator ritual display and countdown. The selected item stays in its original slot. */
public final class RitualCreatorFeature implements Feature, Listener, CommandManager.CommandHandler {
    private BlissMP plugin;
    private Session active;
    private BukkitTask ticker;

    private enum Page { MENU, SELECT }
    private static final class Menu implements InventoryHolder {
        final UUID owner;
        final Page page;
        final Inventory inventory;
        int selectedSlot = -1;
        ItemStack selected;
        Menu(Player player, Page page) {
            this.owner = player.getUniqueId();
            this.page = page;
            this.inventory = Bukkit.createInventory(this, 27, Component.text(
                    page == Page.MENU ? "Ritual Creator" : "Select a ritual item"));
        }
        @Override public Inventory getInventory() { return inventory; }
    }
    private static final class Session {
        final UUID owner;
        final int slot;
        final ItemStack item;
        final Component name;
        final Location location;
        final int duration;
        final ItemDisplay display;
        final TextDisplay text;
        final BossBar bar;
        int elapsed;
        Session(Player owner, int slot, ItemStack item, Location location, int duration,
                ItemDisplay display, TextDisplay text, BossBar bar) {
            this.owner = owner.getUniqueId();
            this.slot = slot;
            this.item = item.clone();
            Component named = Bliss.itemName(item);
            this.name = named != null ? named : Component.text(item.getType().name().replace('_', ' '));
            this.location = location.clone();
            this.duration = duration;
            this.display = display;
            this.text = text;
            this.bar = bar;
        }
    }

    @Override public String name() { return "Server Stuff/Ritual.sk"; }
    @Override public void enable(BlissMP plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.getCommands().register(this, "rcreator", "ritualcreator", "creator");
    }
    @Override public void disable() {
        end(false, "Ritual cancelled: plugin disabled.");
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu) player.closeInventory();
        }
        HandlerList.unregisterAll(this);
        plugin = null;
    }

    @Override public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can use the ritual creator.", NamedTextColor.RED));
        } else if (!player.isOp()) {
            player.sendMessage(Component.text("Only operators can use the ritual creator.", NamedTextColor.RED));
        } else {
            open(player, Page.MENU);
        }
        return true;
    }

    private static ItemStack button(Material type, String name) {
        ItemStack item = new ItemStack(type);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name));
        item.setItemMeta(meta);
        return item;
    }
    private void open(Player player, Page page) {
        Menu menu = new Menu(player, page);
        ItemStack filler = button(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < menu.inventory.getSize(); i++) menu.inventory.setItem(i, filler);
        if (page == Page.MENU) {
            menu.inventory.setItem(10, button(Material.RED_CONCRETE, "Cancel active ritual"));
            menu.inventory.setItem(13, button(Material.PLAYER_HEAD, "Create ritual"));
            menu.inventory.setItem(16, button(Material.GREEN_CONCRETE, "Finish active ritual"));
        } else {
            menu.inventory.setItem(13, button(Material.BARRIER, "Select an item below"));
            menu.inventory.setItem(22, button(Material.LIME_CONCRETE, "Start ritual"));
        }
        player.openInventory(menu.inventory);
        if (page == Page.SELECT)
            player.sendMessage(Component.text("The item stays in its slot and must remain unchanged. Completion does not drop it.", NamedTextColor.YELLOW));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!menu.owner.equals(player.getUniqueId()) || !player.isOp()) return;
        if (event.getClickedInventory() == null) return;
        if (event.getClickedInventory().equals(menu.inventory)) {
            int slot = event.getRawSlot();
            // Opening or closing an inventory during InventoryClickEvent is unsafe.
            // Recheck the view and permissions when the deferred action runs so a
            // stale click cannot start, finish or cancel another session.
            if ((menu.page == Page.MENU && (slot == 10 || slot == 13 || slot == 16))
                    || (menu.page == Page.SELECT && slot == 22)) {
                Bukkit.getScheduler().runTask(plugin, () -> handleMenuAction(player, menu, slot));
            }
        } else if (menu.page == Page.SELECT && event.getClickedInventory().equals(player.getInventory())
                && RitualCreatorRules.storageSlot(event.getSlot())) {
            ItemStack item = event.getCurrentItem();
            if (item == null || item.getType().isAir() || item.getAmount() <= 0) return;
            menu.selectedSlot = event.getSlot();
            menu.selected = item.clone();
            menu.inventory.setItem(13, item.clone());
        }
    }
    private void handleMenuAction(Player player, Menu menu, int slot) {
        if (!player.isOnline() || !player.isOp() || !menu.owner.equals(player.getUniqueId())
                || player.getOpenInventory().getTopInventory() != menu.inventory) return;
        if (menu.page == Page.SELECT) {
            if (slot == 22) start(player, menu);
        } else if (slot == 10) {
            end(false, "Ritual cancelled by an operator.");
            player.closeInventory();
        } else if (slot == 13) {
            if (active == null) open(player, Page.SELECT);
            else player.sendMessage(Component.text("A ritual is already active.", NamedTextColor.RED));
        } else if (slot == 16) {
            finish(player);
            player.closeInventory();
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }
    @EventHandler public void onJoin(PlayerJoinEvent event) { if (active != null) active.bar.addViewer(event.getPlayer()); }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        if (active == null) return;
        active.bar.removeViewer(event.getPlayer());
        if (active.owner.equals(event.getPlayer().getUniqueId())) end(false, "Ritual cancelled: its owner left.");
    }
    @EventHandler public void onDeath(PlayerDeathEvent event) {
        if (active != null && active.owner.equals(event.getEntity().getUniqueId())) end(false, "Ritual cancelled: its owner died.");
    }

    private void start(Player player, Menu menu) {
        if (active != null) { player.sendMessage(Component.text("A ritual is already active.", NamedTextColor.RED)); return; }
        if (menu.selected == null || !RitualCreatorRules.storageSlot(menu.selectedSlot)
                || !menu.selected.equals(player.getInventory().getItem(menu.selectedSlot))) {
            player.sendMessage(Component.text("Select an unchanged item in your inventory first.", NamedTextColor.RED));
            return;
        }
        Location location = player.getLocation().clone();
        World world = location.getWorld();
        if (world == null || !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return;
        int duration = RitualCreatorRules.durationSeconds(plugin.getConfig().getInt("ritual-creator.duration-seconds", 120));
        ItemDisplay display = null;
        TextDisplay text = null;
        try {
            display = world.spawn(location.clone().add(0, 1.5, 0), ItemDisplay.class, entity -> {
                entity.setPersistent(false);
                entity.setTeleportDuration(2);
                entity.setItemStack(menu.selected.clone());
            });
            text = world.spawn(location.clone().add(0, 2.4, 0), TextDisplay.class, entity -> {
                entity.setPersistent(false);
                entity.setBillboard(Display.Billboard.CENTER);
                entity.setShadowed(true);
                entity.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            });
            if (!display.isValid() || !text.isValid()) throw new IllegalStateException("display spawn cancelled");
            Component itemName = Bliss.itemName(menu.selected);
            if (itemName == null) itemName = Component.text(menu.selected.getType().name().replace('_', ' '));
            Component title = itemName.append(Component.text(" ritual at ", NamedTextColor.YELLOW))
                    .append(Component.text(location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ()));
            BossBar bar = BossBar.bossBar(title, 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
            active = new Session(player, menu.selectedSlot, menu.selected, location, duration, display, text, bar);
            for (Player online : Bukkit.getOnlinePlayers()) bar.addViewer(online);
            updateText(active);
            ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
            player.closeInventory();
            Bukkit.broadcast(Component.text(player.getName() + " started a ritual at " + world.getName() + " ["
                    + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ() + "].", NamedTextColor.GOLD));
            for (Player online : Bukkit.getOnlinePlayers()) {
                online.playSound(online.getLocation(), "block.end_portal.spawn", 1f, 1f);
                Component subtitle = online.getUniqueId().equals(player.getUniqueId())
                        ? Component.text("Defend the ritual as it charges!", NamedTextColor.GRAY)
                        : Component.text(world.getName() + " [" + location.getBlockX() + ", "
                                + location.getBlockY() + ", " + location.getBlockZ() + "]", NamedTextColor.GRAY);
                online.showTitle(Title.title(active.name.append(Component.text(" ritual", NamedTextColor.GOLD)), subtitle));
            }
        } catch (RuntimeException ex) {
            if (display != null) display.remove();
            if (text != null) text.remove();
            end(false, null);
            player.sendMessage(Component.text("Could not start the ritual display.", NamedTextColor.RED));
            plugin.getLogger().warning("Ritual display failed: " + ex.getMessage());
        }
    }

    private boolean valid(Session session) {
        Player owner = Bukkit.getPlayer(session.owner);
        World world = session.location.getWorld();
        return owner != null && owner.isOnline() && !owner.isDead() && world != null
                && owner.getWorld().equals(world)
                && world.isChunkLoaded(session.location.getBlockX() >> 4, session.location.getBlockZ() >> 4)
                && session.item.equals(owner.getInventory().getItem(session.slot))
                && session.display.isValid() && session.text.isValid();
    }
    private void tick() {
        Session session = active;
        if (session == null) return;
        if (!valid(session)) { end(false, "Ritual cancelled: the owner, item or display is no longer available."); return; }
        session.elapsed += 2;
        Location spin = session.location.clone().add(0, 1.5, 0);
        spin.setYaw((session.elapsed * 6) % 360);
        session.display.teleport(spin);
        if (session.elapsed % 10 == 0) {
            for (double height : new double[] {1, 1.5, 2})
                session.location.getWorld().spawnParticle(Particle.FLAME,
                        session.location.clone().add(0, height, 0), 1, .3, 0, .3, 0);
        }
        if (session.elapsed % 20 == 0) {
            updateText(session);
            session.bar.progress(Math.max(0f, 1f - session.elapsed / (session.duration * 20f)));
        }
        if (session.elapsed >= session.duration * 20) end(true, "Ritual completed. The item remains in its owner's inventory.");
    }
    private static void updateText(Session session) {
        int remaining = RitualCreatorRules.remainingSeconds(session.duration, session.elapsed);
        session.text.text(session.name.append(Component.text("\n(" + RitualCreatorRules.time(remaining) + " left)", NamedTextColor.RED)));
    }
    private void finish(Player player) {
        if (active == null) { player.sendMessage(Component.text("There is no active ritual.", NamedTextColor.RED)); return; }
        if (!valid(active)) { end(false, "Ritual cancelled: the owner, item or display is no longer available."); return; }
        end(true, "Ritual completed. The item remains in its owner's inventory.");
    }
    private void end(boolean success, String message) {
        Session session = active;
        active = null;
        if (ticker != null) { ticker.cancel(); ticker = null; }
        if (session == null) return;
        session.display.remove();
        session.text.remove();
        for (Player player : Bukkit.getOnlinePlayers()) session.bar.removeViewer(player);
        if (message != null) {
            Bukkit.broadcast(Component.text(message, success ? NamedTextColor.GREEN : NamedTextColor.RED));
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.playSound(player.getLocation(), success ? "block.beacon.power_select" : "block.beacon.deactivate",
                        success ? 1f : .2f, 2f);
                player.showTitle(Title.title(Component.text(success ? "Charging complete" : "Ritual stopped",
                        success ? NamedTextColor.GOLD : NamedTextColor.RED),
                        success ? Component.text("Ritual protected successfully", NamedTextColor.GRAY) : Component.empty()));
            }
        }
    }
}
