package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Snap's first-set input and temporary interaction lock; other awakened powers are separate. */
final class AwakenedGoldSnap implements Listener {
    private static final long DURATION_MS = 30_000;
    private static final long COOLDOWN_MS = 120_000;
    private final BlissMP plugin;
    private final Map<UUID, Long> snapped = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private BukkitTask cleanup;

    AwakenedGoldSnap(BlissMP plugin) { this.plugin = plugin; }
    void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        registerReset();
        cleanup = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            snapped.values().removeIf(expiry -> expiry <= now);
            cooldowns.values().removeIf(expiry -> expiry <= now);
        }, 1200L, 1200L);
    }
    private void registerReset() {
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (args.length > 2) { Text.send(sender, "&cUsage: /" + label + " [player] [snap|all]"); return true; }
                Player target = args.length == 0 && sender instanceof Player player ? player
                        : args.length > 0 ? Bukkit.getPlayerExact(args[0]) : null;
                if (target == null) { Text.send(sender, "&cSpecify an online player."); return true; }
                String ability = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "all";
                if (!ability.equals("snap") && !ability.equals("all")) {
                    Text.send(sender, "&cOnly Snap has a resettable Awakened ability cooldown so far.");
                    return true;
                }
                cooldowns.remove(target.getUniqueId());
                Text.send(sender, "&6Reset Snap cooldown for " + target.getName() + ".");
                return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) return List.of();
                if (args.length == 1) return CommandManager.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[0]);
                if (args.length == 2) return CommandManager.filter(List.of("snap", "all"), args[1]);
                return List.of();
            }
        }, "aggreset");
    }

    void disable() {
        HandlerList.unregisterAll(this);
        if (cleanup != null) cleanup.cancel();
        snapped.clear();
        cooldowns.clear();
    }
    private boolean isSnapped(Player player, long now) {
        return snapped.getOrDefault(player.getUniqueId(), 0L) > now;
    }
    private static boolean gemNamed(ItemStack item) {
        if (item == null || !item.hasItemMeta() || item.getItemMeta().displayName() == null) return false;
        String name = Text.plain(item.getItemMeta().displayName()).toLowerCase(Locale.ROOT);
        return name.contains("ɢᴇᴍ") || name.contains("gem");
    }
    private static ItemStack heldAwakened(Player player) {
        ItemStack main = player.getInventory().getItemInMainHand();
        if (Bliss.isAwakenedGoldGem(main)) return main;
        ItemStack off = player.getInventory().getItemInOffHand();
        return Bliss.isAwakenedGoldGem(off) ? off : null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void blockInteraction(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!isSnapped(player, System.currentTimeMillis())) return;
        Action action = event.getAction();
        if (action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK
                && action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (gemNamed(player.getInventory().getItemInMainHand()) || gemNamed(player.getInventory().getItemInOffHand())) {
            event.setCancelled(true);
            player.sendActionBar(Text.mm("&f <##F6A849>ʏᴏᴜʀ ɢᴇᴍꜱ ᴀʀᴇ ꜱɴᴀᴘᴘᴇᴅ"));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void blockSwap(PlayerSwapHandItemsEvent event) {
        if (isSnapped(event.getPlayer(), System.currentTimeMillis())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void cast(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        // Bukkit can pre-cancel air interactions when vanilla predicts no action.
        if (event.isCancelled() && event.getAction() == Action.RIGHT_CLICK_BLOCK) return;
        Player caster = event.getPlayer();
        ItemStack item = heldAwakened(caster);
        if (item == null) return;
        long now = System.currentTimeMillis();
        boolean selected = !Bliss.goldGemField(item, "selected").isEmpty();
        if (!AwakenedGoldRules.snapReady(true, selected, caster.isSneaking(), isSnapped(caster, now),
                now, cooldowns.getOrDefault(caster.getUniqueId(), 0L))) return;
        event.setCancelled(true);
        cooldowns.put(caster.getUniqueId(), now + COOLDOWN_MS);
        List<Player> targets = new ArrayList<>();
        Set<String> types = new HashSet<>();
        for (Player target : caster.getWorld().getPlayers()) {
            if (target.equals(caster) || caster.getLocation().distanceSquared(target.getLocation()) > 144) continue;
            snapped.put(target.getUniqueId(), now + DURATION_MS);
            targets.add(target);
            for (ItemStack carried : target.getInventory().getContents()) {
                if (carried != null && carried.hasItemMeta() && carried.getItemMeta().displayName() != null) {
                    types.addAll(AwakenedGoldRules.snapGemTypes(Text.plain(carried.getItemMeta().displayName())));
                }
            }
            Location location = target.getLocation().add(0, 1, 0);
            target.getWorld().spawnParticle(Particle.DUST, location, 25, .5, .5, .5, 0,
                    new Particle.DustOptions(Color.fromRGB(242, 200, 110), 2));
            target.getWorld().spawnParticle(Particle.END_ROD, location, 12, .4, .6, .4, .05);
        }
        List<String> parts = new ArrayList<>();
        for (String type : List.of("wealth", "puff", "astra", "fire", "flux", "life", "speed", "strength")) {
            if (types.contains(type)) parts.add(GoldGemFeature.goldGemDisplayName(type));
        }
        String names = parts.isEmpty() ? "&7&lɴᴏ ɢᴇᴍꜱ" : String.join("&f, ", parts);
        String message = "&f &fSnap disabled " + names;
        Text.send(caster, message);
        for (Player target : targets) Text.send(target, message);
        Location origin = caster.getLocation();
        caster.getWorld().playSound(origin, "block.amethyst_block.break", 1.2f, 1.6f);
        caster.getWorld().playSound(origin, "block.bell.use", 1f, 1.8f);
        caster.getWorld().playSound(origin, "entity.zombie_villager.cure", .6f, 2f);
    }
}
