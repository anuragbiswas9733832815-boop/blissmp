package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.BlissPedestalData;
import com.blissmp.features.EmbedFeature;
import com.blissmp.features.EnergyBottleFeature;
import com.blissmp.features.gems.astra.AstraFeature;
import com.blissmp.integrations.DiscordWebhook;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.GlowingLib;
import com.blissmp.utils.Text;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.AbstractWindCharge;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Complete native Java implementation of the Bliss Pedestal system
 * ({@code Events and Lore/revival.sk} + pedestal layout commands from
 * {@code Main system/bliss.sk}).
 *
 * <p>Supports {@code /bliss pedestal} and {@code /pedestal}
 * ({@code set|activate|deactivate|status}), Ancient Debris + Beacon
 * activation with native Paper {@link EnderCrystal} sky beams, Repair Rituals,
 * Restoration Rituals with 5-energy deposits and parallel 8-gem orbital
 * cutscene, break-durability interruption with item refunds, and full
 * disconnect/disable cleanup.</p>
 */
public class RevivalFeature implements Feature {

    private static final String CRYSTAL_TAG = "bliss_pedestal_crystal";
    private static final String SHARD_TAG = "bliss_pedestal_shard";
    private static final String RITUAL_ITEM_TAG = "bliss_pedestal_ritual_item";
    private static final double RITUAL_DROP_RADIUS = 8.5;
    private static final double CUTSCENE_STAND_RADIUS = 2.5;

    private static final List<BukkitTask> TIMER_TASKS = new ArrayList<>();
    private static final List<BukkitTask> RITUAL_TASKS = new ArrayList<>();
    private static final Map<UUID, Boolean> PREV_ALLOW_FLIGHT = new ConcurrentHashMap<>();
    private static boolean energyDepositPending = false;

    private Listener listener;

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    private static BlissMP plugin() {
        return BlissMP.getInstance();
    }

    private static BukkitTask later(long ticks, Runnable r) {
        BlissMP p = plugin();
        if (p == null || !p.isEnabled()) {
            return null;
        }
        if (ticks <= 0) {
            r.run();
            return null;
        }
        BukkitTask t = Bukkit.getScheduler().runTaskLater(p, r, ticks);
        RITUAL_TASKS.add(t);
        return t;
    }

    private static void cancelRitualTasks() {
        for (BukkitTask t : RITUAL_TASKS) {
            if (t != null && !t.isCancelled()) {
                t.cancel();
            }
        }
        RITUAL_TASKS.clear();
        energyDepositPending = false;
    }

    private static void broadcast(String s) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(Text.mm(s));
        }
    }

    private static void msg(CommandSender s, String text) {
        if (s != null) {
            Text.send(s, text);
        }
    }

    private static void soundAll(String key, float vol, float pitch) {
        Sound snd = Sound.sound(Bliss.soundKey(key), Sound.Source.MASTER, vol, pitch);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(snd);
        }
    }

    private static void soundAt(Location l, String key, float vol, float pitch) {
        if (l == null || l.getWorld() == null) return;
        l.getWorld().playSound(Sound.sound(Bliss.soundKey(key), Sound.Source.MASTER, vol, pitch),
                l.getX(), l.getY(), l.getZ());
    }

    private static void soundPlayer(Player p, String key, float vol, float pitch) {
        p.playSound(Sound.sound(Bliss.soundKey(key), Sound.Source.MASTER, vol, pitch));
    }

    private static Location pedestal() {
        return Vars.getLocation("PedestalLoc");
    }

    private static Location debrisLoc() {
        Location d = Vars.getLocation("DebrisLoc");
        if (d != null) return d;
        Location p = pedestal();
        return p == null ? null : p.clone().subtract(0, 1, 0);
    }

    private static Location pedestalAbove() {
        Location p1 = Vars.getLocation("PedestalLoc1");
        if (p1 != null) return p1;
        Location p = pedestal();
        return p == null ? null : p.clone().add(0, 1, 0);
    }

    private static Location gemsLoc() {
        Location p = pedestal();
        return p == null ? null : p.clone().subtract(0, 4, 0);
    }

    private static org.bukkit.util.BoundingBox pedestalBox(Location c, double r) {
        return new org.bukkit.util.BoundingBox(
                c.getX() - r, c.getY() - r, c.getZ() - r,
                c.getX() + r, c.getY() + r, c.getZ() + r);
    }

    private static boolean boolVar(String key) {
        return Boolean.TRUE.equals(Vars.get(key));
    }

    private static int intVar(String key) {
        return Vars.getInt(key, 0);
    }

    /** True when a player name is currently stored in {@code -Reviving}. */
    public static boolean isRevivingActive() {
        Object reviving = Vars.getTemp("-Reviving");
        return reviving instanceof String s && !s.isBlank();
    }

    private static String revivingPlayerName() {
        Object reviving = Vars.getTemp("-Reviving");
        return reviving instanceof String s ? s : "";
    }

    /** Exact block-coordinate match — immune to fractional player positions. */
    public static boolean sameBlock(Location a, Location b) {
        if (a == null || b == null) return false;
        if (!Objects.equals(a.getWorld(), b.getWorld())) return false;
        return a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ();
    }

    private static boolean sameBlock(Block b, Location l) {
        return b != null && sameBlock(b.getLocation(), l);
    }

    private static boolean within(Player p, Location l, double r) {
        if (l == null || l.getWorld() == null || !p.getWorld().equals(l.getWorld())) return false;
        return p.getLocation().distance(l) <= r;
    }

    private static boolean blockWithin(Block b, Location l, double r) {
        if (l == null || l.getWorld() == null || !b.getWorld().equals(l.getWorld())) return false;
        return b.getLocation().add(0.5, 0.5, 0.5).distance(l) <= r;
    }

    private static void strikeEffect(Location l) {
        if (l != null && l.getWorld() != null) {
            l.getWorld().strikeLightningEffect(l);
        }
    }

    private static void setPedestalThunder(Location ped, int seconds) {
        if (ped == null || ped.getWorld() == null) return;
        World w = ped.getWorld();
        int ticks = Math.max(20, seconds * 20);
        w.setStorm(true);
        w.setThundering(true);
        w.setWeatherDuration(ticks);
        w.setThunderDuration(ticks);
    }

    private static void clearPedestalWeather(Location ped) {
        World w = ped != null ? ped.getWorld() : null;
        if (w != null) {
            w.setStorm(false);
            w.setThundering(false);
            w.setThunderDuration(0);
        } else {
            for (World world : Bukkit.getWorlds()) {
                world.setStorm(false);
                world.setThundering(false);
                world.setThunderDuration(0);
            }
        }
    }

    private static void setBlock(Location l, Material m) {
        if (l == null || l.getWorld() == null) return;
        l.getBlock().setType(m);
    }

    private static void setBlockData(Location l, String data) {
        if (l == null || l.getWorld() == null || data == null) return;
        try {
            l.getBlock().setBlockData(Bukkit.createBlockData(data));
        } catch (IllegalArgumentException ignored) {
        }
    }

    private static void dropItem(Location l, ItemStack it, int count) {
        if (l == null || l.getWorld() == null || it == null || count <= 0) return;
        ItemStack c = it.clone();
        c.setAmount(count);
        l.getWorld().dropItemNaturally(l, c);
    }

    /** Consumes 1 item from a dropped {@link Item} entity without deleting the rest of a stack. */
    private static void consumeOneDropped(Item dropped) {
        if (dropped == null || !dropped.isValid()) return;
        ItemStack stack = dropped.getItemStack();
        if (stack.getAmount() > 1) {
            stack.setAmount(stack.getAmount() - 1);
            dropped.setItemStack(stack);
        } else {
            dropped.remove();
        }
    }

    private static ItemStack template(String key) {
        Object v = Vars.getTemp(key);
        return v instanceof ItemStack it ? it.clone() : null;
    }

    private static ItemStack findGem(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && Bliss.isGem(it)) return it;
        }
        return null;
    }

    private static Integer itemEnergy(ItemStack it) {
        return it == null ? null : Bliss.getEnergy(it);
    }

    private static int gemCmd(ItemStack it) {
        if (it == null) return -1;
        Integer cmd = Bliss.getExactCustomModelData(it.getItemMeta());
        return cmd != null ? cmd : -1;
    }

    private static void setGemCmd(ItemStack it, int cmd) {
        if (it == null) return;
        ItemMeta im = it.getItemMeta();
        if (im == null) return;
        Bliss.setCustomModelData(im, cmd);
        it.setItemMeta(im);
    }

    /** Display label for a gem's energy level (1..5+). */
    public static String energyStateName(int energy) {
        return switch (Math.min(5, Math.max(0, energy))) {
            case 5 -> "<##57FFC7>Pristine";
            case 4 -> "<##57FF8F>Scratched";
            case 3 -> "<##7958DB>Cracked";
            case 2 -> "<##FFC929>Damaged";
            case 1 -> "<##FF1111>Ruined";
            default -> "&7Broken";
        };
    }

    /**
     * Detects Restoration Tomb attempts tier ({@code 0..3}) or {@code -1} if not a tomb.
     * Matches both exact template similarity and fallback {@code NAUTILUS_SHELL} CMD 210.
     */
    private static int detectTombAttempts(ItemStack it) {
        if (it == null || it.getType() != Material.NAUTILUS_SHELL) return -1;
        for (int tier = 3; tier >= 0; tier--) {
            ItemStack t = template("Bliss.Revive." + tier);
            if (t != null && it.isSimilar(t)) {
                return tier;
            }
        }
        ItemMeta meta = it.getItemMeta();
        if (Bliss.hasCustomModelData(meta, 210)) {
            List<net.kyori.adventure.text.Component> lore = meta.lore();
            if (lore != null) {
                for (var line : lore) {
                    String plain = Text.plain(line).toLowerCase(Locale.ROOT);
                    if (plain.contains("attempts: 3")) return 3;
                    if (plain.contains("attempts: 2")) return 2;
                    if (plain.contains("attempts: 1")) return 1;
                    if (plain.contains("attempts: 0")) return 0;
                }
            }
        }
        return -1;
    }

    /**
     * Resolves a user-supplied ritual/bliss item name (case-insensitive, supporting
     * both the legacy {@code RestoraionTomb*} typo and properly spelled
     * {@code RestorationTomb*}) to its template key (or {@code "energy"} for
     * per-player Energy Bottles).
     */
    public static String resolveRitualItemKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "restoraiontomb0", "restorationtomb0", "tomb0", "revive0" -> "Bliss.Revive.0";
            case "restoraiontomb1", "restorationtomb1", "tomb1", "revive1" -> "Bliss.Revive.1";
            case "restoraiontomb2", "restorationtomb2", "tomb2", "revive2" -> "Bliss.Revive.2";
            case "restoraiontomb3", "restorationtomb3", "restorationitem",
                 "restoration_item", "restoration", "tomb3", "tomb", "revive3" -> "Bliss.Revive.3";
            case "repairkit", "repair_kit", "repair" -> "Bliss.Repair.4";
            case "gemfragment", "gem_fragment", "fragment" -> "Bliss.Fragment";
            case "restorationcore", "restoration_core", "core" -> "Bliss.Restoration.Core";
            case "trader" -> "trader";
            case "upgrader" -> "upgrader";
            case "remote", "menu" -> "menu";
            case "energy", "energybottle", "energy_bottle" -> "energy";
            default -> null;
        };
    }

    private static boolean isRepairKit(ItemStack it) {
        if (it == null || it.getType() != Material.NAUTILUS_SHELL) return false;
        ItemStack t = template("Bliss.Repair.4");
        if (t != null && it.isSimilar(t)) return true;
        return Bliss.hasCustomModelData(it.getItemMeta(), 200);
    }

    private static boolean isEnergyBottle(ItemStack it) {
        if (it == null || it.getType() != Material.NAUTILUS_SHELL) return false;
        return Bliss.hasCustomModelData(it.getItemMeta(), 300)
                || EnergyBottleFeature.isBottle(it);
    }

    private static boolean isRestorationCore(ItemStack it) {
        if (it == null || it.getType() != Material.NETHER_STAR) return false;
        ItemStack t = template("Bliss.Restoration.Core");
        if (t != null && it.isSimilar(t)) return true;
        if (!it.hasItemMeta() || it.getItemMeta() == null || !it.getItemMeta().hasDisplayName()) {
            return false;
        }
        String plain = Text.plain(Bliss.itemName(it)).toLowerCase(Locale.ROOT);
        return plain.contains("restoration core") || plain.contains("ʀᴇꜱᴛᴏʀᴀᴛɪᴏɴ ᴄᴏʀᴇ");
    }

    /**
     * Reconciles {@code Debris} / {@code Beacon} state flags with the actual blocks
     * currently placed in the pedestal pit (only when the pedestal chunk is loaded).
     *
     * <p><strong>Do not call inside {@link BlockPlaceEvent}</strong>: Bukkit mutates the
     * target block in the world to the placed material <em>before</em> firing
     * {@code BlockPlaceEvent}, so calling this helper inside a place listener causes the
     * freshly placed block to mark itself as "already placed" and self-cancel.
     */
    private static void syncPedestalBlockFlags() {
        Location ped = pedestal();
        Location deb = debrisLoc();
        if (ped == null || deb == null || ped.getWorld() == null) return;
        if (!ped.getWorld().isChunkLoaded(ped.getBlockX() >> 4, ped.getBlockZ() >> 4)) return;
        if (!boolVar("PedestalActive")) return;
        boolean hasDebrisBlock = deb.getBlock().getType() == Material.ANCIENT_DEBRIS;
        boolean hasBeaconBlock = ped.getBlock().getType() == Material.BEACON;
        if (hasDebrisBlock && !boolVar("Debris")) {
            Vars.set("Debris", true);
        } else if (!hasDebrisBlock && boolVar("Debris")) {
            Vars.set("Debris", false);
        }
        if (hasBeaconBlock && hasDebrisBlock && !boolVar("Beacon")) {
            Vars.set("Beacon", true);
        } else if ((!hasBeaconBlock || !hasDebrisBlock) && boolVar("Beacon")) {
            Vars.set("Beacon", false);
        }
    }

    /**
     * Clears orphaned persistent ritual flags left behind after a server crash or restart
     * (when transient {@code -Reviving} / scheduled tasks were wiped).
     */
    private static void recoverStaleRitualState() {
        if (!isRevivingActive()
                && (boolVar("PedestalRevive") || boolVar("PedestalRepair") || boolVar("PedestalBusy"))) {
            Vars.set("PedestalRevive", false);
            Vars.set("PedestalRepair", false);
            Vars.set("PedestalBusy", false);
            Vars.set("PedestalCount", 0);
            Vars.set("PedestalTimer", 0);
            Vars.set("PedestalBreakTimer", 0);
            Vars.set("PedestalDura", 0);
            Vars.set("Repair", "");
            Vars.deleteTemp("-rt");
            Location ped = pedestal();
            if (ped != null && ped.getWorld() != null
                    && ped.getWorld().isChunkLoaded(ped.getBlockX() >> 4, ped.getBlockZ() >> 4)) {
                killPedestalShards(ped);
                killRitualItems(ped);
            }
        }
        syncPedestalBlockFlags();
    }

    private static void killRitualItems(Location ped) {
        if (ped == null || ped.getWorld() == null) return;
        for (Entity ent : ped.getWorld().getEntitiesByClass(Item.class)) {
            if (ent.getScoreboardTags().contains(RITUAL_ITEM_TAG)) {
                ent.remove();
            }
        }
    }

    /**
     * Locks a single ritual item on the ground so no player can steal it mid-ritual
     * and returns any extra items in a dropped stack back to {@code p}.
     */
    private static void lockSingleDroppedItem(Player p, Item dropped,
                                              Location floatAt, boolean persistent) {
        if (dropped == null || !dropped.isValid()) return;
        ItemStack stack = dropped.getItemStack();
        if (stack.getAmount() > 1 && p != null && p.isOnline()) {
            int extra = stack.getAmount() - 1;
            ItemStack refund = stack.clone();
            refund.setAmount(1);
            stack.setAmount(1);
            dropped.setItemStack(stack);
            Bliss.giveStacks(p, refund, extra);
        }
        dropped.setPickupDelay(Integer.MAX_VALUE);
        dropped.addScoreboardTag(RITUAL_ITEM_TAG);
        if (persistent) {
            dropped.setUnlimitedLifetime(true);
            dropped.setInvulnerable(true);
            dropped.setGlowing(true);
            dropped.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            if (floatAt != null && floatAt.getWorld() != null) {
                dropped.teleport(floatAt);
            }
        }
    }

    private static void enableCutsceneFlight(Player p) {
        if (p == null) return;
        PREV_ALLOW_FLIGHT.putIfAbsent(p.getUniqueId(), p.getAllowFlight());
        p.setAllowFlight(true);
        p.setFallDistance(0f);
    }

    private static void restoreCutsceneFlight(Player p) {
        if (p == null) return;
        Boolean prev = PREV_ALLOW_FLIGHT.remove(p.getUniqueId());
        if (prev != null) {
            if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) {
                p.setAllowFlight(true);
            } else {
                p.setAllowFlight(prev);
                if (!prev) {
                    p.setFlying(false);
                }
            }
        }
        p.setFallDistance(0f);
    }

    // ------------------------------------------------------------------
    // Unified Pedestal Admin API (shared by /bliss pedestal & /pedestal)
    // ------------------------------------------------------------------

    /** Sets the pedestal center to the block directly beneath {@code player}'s feet. */
    public static void setPedestal(Player player) {
        Location pLoc = player.getLocation();
        Location center = new Location(
                pLoc.getWorld(),
                pLoc.getBlockX() + 0.5,
                pLoc.getBlockY() - 1 + 0.5,
                pLoc.getBlockZ() + 0.5);

        Vars.set("PedestalLoc", center);
        Vars.set("ParticleLoc", center.clone().add(0, 1, 0));
        Vars.set("PedestalLoc1", center.clone().add(0, 1, 0));
        Vars.set("DebrisLoc", center.clone().subtract(0, 1, 0));
        Vars.set("Gems", center.clone().subtract(0, 4, 0));
        for (var entry : BlissPedestalData.OFFSETS.entrySet()) {
            int[] off = entry.getValue();
            Vars.set(entry.getKey(), center.clone().add(off[0], off[1], off[2]));
        }

        cancelRitualTasks();
        Vars.deleteTemp("-rt");
        Vars.set("Beacon", false);
        Vars.set("Debris", false);
        Vars.set("PedestalRepair", false);
        Vars.set("PedestalCount", 0);
        Vars.set("PedestalTimer", 0);
        Vars.set("PedestalBreakTimer", 0);
        Vars.set("PedestalDura", 0);
        Vars.set("PedestalRevive", false);
        Vars.set("PedestalBusy", false);
        Vars.set("RevivalProgress", false);
        Vars.setTemp("-Reviving", false);

        msg(player, "<##5ED7FF>Pedestal center set at &f"
                + center.getBlockX() + ", " + center.getBlockY() + ", " + center.getBlockZ()
                + " &7(world: &f" + center.getWorld().getName()
                + "&7). Run &e/bliss pedestal activate &7to open it!");
    }

    /**
     * Builds/resets the activated 11×11 pedestal layout and clears all ritual state.
     * Safe to invoke from players, console, or internal ritual resets.
     */
    public static void activatePedestal(CommandSender sender, boolean announce) {
        Location loc = pedestal();
        if (loc == null || loc.getWorld() == null) {
            msg(sender, "&cPedestal location is not set yet! Stand on the center block and run &e/bliss pedestal set");
            return;
        }

        cancelRitualTasks();
        releaseLockedPlayers();
        killPedestalCrystals(loc);
        killPedestalShards(loc);
        killRitualItems(loc);

        // Normalize PedestalLoc / DebrisLoc / PedestalLoc1 if stored before block-center fix
        Location center = new Location(loc.getWorld(),
                loc.getBlockX() + 0.5, loc.getBlockY() + 0.5, loc.getBlockZ() + 0.5);
        Vars.set("PedestalLoc", center);
        Vars.set("DebrisLoc", center.clone().subtract(0, 1, 0));
        Vars.set("PedestalLoc1", center.clone().add(0, 1, 0));
        Vars.set("ParticleLoc", center.clone().add(0, 1, 0));

        setBlockData(center, BlissPedestalData.ACTIVATE_PEDESTAL);
        Location debris = center.clone().subtract(0, 1, 0);
        setBlockData(debris, BlissPedestalData.ACTIVATE_DEBRIS);
        setBlockData(debris.clone().subtract(0, 1, 0), BlissPedestalData.ACTIVATE_DEBRIS_BELOW);

        for (var entry : BlissPedestalData.ACTIVATE.entrySet()) {
            int[] off = BlissPedestalData.OFFSETS.get(entry.getKey());
            if (off != null) {
                setBlockData(center.clone().add(off[0], off[1], off[2]), entry.getValue());
            }
        }

        Vars.deleteTemp("-rt");
        Vars.set("PedestalActive", true);
        Vars.set("PedestalBusy", false);
        Vars.set("PedestalRepair", false);
        Vars.set("PedestalRevive", false);
        Vars.set("RevivalProgress", false);
        Vars.set("PedestalCount", 0);
        Vars.set("PedestalTimer", 0);
        Vars.set("PedestalBreakTimer", 0);
        Vars.set("PedestalDura", 0);
        Vars.set("Beacon", false);
        Vars.set("Debris", false);
        Vars.set("Repair", "");
        Vars.setTemp("-Reviving", false);
        for (Player pl : Bukkit.getOnlinePlayers()) {
            Vars.set("RevivalLocked." + pl.getName(), false);
            Vars.setTemp("-attempts." + pl.getUniqueId(), 0);
            Vars.setTemp("-armorStands." + pl.getUniqueId(), false);
        }

        soundAt(center, "block.beacon.ambient", 40f, 1.6f);
        if (announce) {
            EmbedFeature.pedestalActiveEmbed();
            broadcast("<##FE8120>Pedestal has &2Opened");
        }
    }

    /** Closes the pedestal, swaps it to dark blackstone/netherite blocks, and resets state. */
    public static void deactivatePedestal(CommandSender sender) {
        Location loc = pedestal();
        if (loc == null || loc.getWorld() == null) {
            msg(sender, "&cPedestal location is not set yet!");
            return;
        }

        cancelRitualTasks();
        releaseLockedPlayers();
        killPedestalCrystals(loc);
        killPedestalShards(loc);
        killRitualItems(loc);
        clearPedestalWeather(loc);

        Location center = new Location(loc.getWorld(),
                loc.getBlockX() + 0.5, loc.getBlockY() + 0.5, loc.getBlockZ() + 0.5);
        setBlockData(center, BlissPedestalData.DEACTIVATE_PEDESTAL);
        setBlockData(center.clone().subtract(0, 1, 0), BlissPedestalData.DEACTIVATE_DEBRIS);

        for (var entry : BlissPedestalData.DEACTIVATE.entrySet()) {
            int[] off = BlissPedestalData.OFFSETS.get(entry.getKey());
            if (off != null) {
                setBlockData(center.clone().add(off[0], off[1], off[2]), entry.getValue());
            }
        }

        Vars.deleteTemp("-rt");
        Vars.set("PedestalActive", false);
        Vars.set("PedestalBusy", false);
        Vars.set("PedestalRepair", false);
        Vars.set("PedestalRevive", false);
        Vars.set("RevivalProgress", false);
        Vars.set("PedestalCount", 0);
        Vars.set("PedestalTimer", 0);
        Vars.set("PedestalBreakTimer", 0);
        Vars.set("PedestalDura", 0);
        Vars.set("Beacon", false);
        Vars.set("Debris", false);
        Vars.set("Repair", "");
        Vars.setTemp("-Reviving", false);
        for (Player pl : Bukkit.getOnlinePlayers()) {
            Vars.set("RevivalLocked." + pl.getName(), false);
            Vars.setTemp("-attempts." + pl.getUniqueId(), 0);
            Vars.setTemp("-armorStands." + pl.getUniqueId(), false);
        }

        EmbedFeature.pedestalDeactiveEmbed();
        broadcast("<##FE8120>Pedestal has &cClosed");
    }

    /** Prints current pedestal diagnostics for admins. */
    public static void sendPedestalStatus(CommandSender sender) {
        Location ped = pedestal();
        if (ped == null || ped.getWorld() == null) {
            msg(sender, "&cPedestal location is not set. Run &e/bliss pedestal set");
            return;
        }
        syncPedestalBlockFlags();
        String ritual = boolVar("PedestalRepair")
                ? "&eRepair (" + Vars.getString("Repair", "?") + ")"
                : (isRevivingActive()
                ? "&dRestoration (" + revivingPlayerName() + ")"
                : "&7None");
        msg(sender, "<##FFD773>=== Pedestal Status ===");
        msg(sender, "&7Location: &f" + ped.getWorld().getName() + " ("
                + ped.getBlockX() + ", " + ped.getBlockY() + ", " + ped.getBlockZ() + ")");
        msg(sender, "&7State: " + (boolVar("PedestalActive") ? "&aOpen" : "&cClosed")
                + " &8| &7Ancient Debris: " + (boolVar("Debris") ? "&aPlaced" : "&cMissing")
                + " &8| &7Beacon: " + (boolVar("Beacon") ? "&aPlaced" : "&cMissing"));
        msg(sender, "&7Ritual: " + ritual
                + " &8| &7Energy: &b" + intVar("PedestalCount") + "/5"
                + " &8| &7Durability: &f" + intVar("PedestalDura"));
        if (!boolVar("PedestalActive")) {
            msg(sender, "&7Next step: &e/pedestal activate &7to open the pedestal.");
        } else if (!boolVar("Debris")) {
            msg(sender, "&7Next step: &ePlace Ancient Debris &7in the center pit.");
        } else if (!boolVar("Beacon")) {
            msg(sender, "&7Next step: &ePlace a Beacon &7directly on top of the Ancient Debris.");
        } else if (!boolVar("PedestalRepair") && !isRevivingActive()) {
            msg(sender, "&7Ready! Drop (or right-click the beacon with) a &dRestoration Item &7or &fRepair Kit&7.");
        }
    }

    private static void releaseLockedPlayers() {
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (Boolean.TRUE.equals(Vars.get("RevivalLocked." + pl.getName()))) {
                pl.setGravity(true);
                restoreCutsceneFlight(pl);
                Vars.set("RevivalLocked." + pl.getName(), false);
                AstraFeature.clearDisabled(pl.getUniqueId());
            } else if (PREV_ALLOW_FLIGHT.containsKey(pl.getUniqueId())) {
                restoreCutsceneFlight(pl);
            }
            if (!pl.hasGravity()) {
                pl.setGravity(true);
            }
        }
    }

    // ------------------------------------------------------------------
    // Webhook pings
    // ------------------------------------------------------------------

    private static void revivalPing(Player p) {
        DiscordWebhook.Embed embed = DiscordWebhook.embed()
                .title(p.getName() + "'s has started a restoration Ritual")
                .description("`" + p.getName() + " is trying to restore their gem`")
                .color("#00aeff")
                .timestamp(true)
                .thumbnail("https://static.wikia.nocookie.net/blisssmp/images/2/29/Mugm.png/revision/latest/scale-to-width-down/350?cb=20230307142110")
                .build();
        DiscordWebhook.sendAsync(webhookUrl(), "@everyone", "Smp Leaks 🥶",
                "https://static.wikia.nocookie.net/blisssmp/images/3/39/Site-community-image/revision/latest?cb=20230524102827",
                embed);
    }

    private static void repairPing(Player p) {
        DiscordWebhook.Embed embed = DiscordWebhook.embed()
                .title(p.getName() + "'s has started a repair Ritual")
                .description("`" + p.getName() + " is trying to repair their gem`")
                .color("#00334b")
                .timestamp(true)
                .thumbnail("https://static.wikia.nocookie.net/blisssmp/images/2/29/Mugm.png/revision/latest/scale-to-width-down/350?cb=20230307142110")
                .build();
        DiscordWebhook.sendAsync(webhookUrl(), "@everyone", "Smp Leaks 🥶",
                "https://static.wikia.nocookie.net/blisssmp/images/3/39/Site-community-image/revision/latest?cb=20230524102827",
                embed);
    }

    private static String webhookUrl() {
        return Vars.getTempString("webhook", "");
    }

    // ------------------------------------------------------------------
    // Commands: /restoraionitems & /pedestal
    // ------------------------------------------------------------------

    /** {@code /restoraionitems <item>} / {@code /restorationitems <item>} — revival.sk. */
    public static class RestorationItemsCommand
            implements com.blissmp.commands.CommandManager.CommandHandler {
        private static final List<String> TAB_ITEMS = List.of(
                "RestorationTomb3", "RestorationTomb2", "RestorationTomb1", "RestorationTomb0",
                "RepairKit", "GemFragment", "RestorationCore", "Energy", "Trader", "Upgrader");

        @Override public boolean execute(CommandSender s, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(s)) {
                msg(s, "&cOnly operators can use this command.");
                return true;
            }
            if (args.length == 0) {
                msg(s, "&cUsage: &f/" + label
                        + " <RestorationTomb0-3|RepairKit|GemFragment|RestorationCore|Energy|Trader|Upgrader> [player] [amount]");
                return true;
            }
            String key = resolveRitualItemKey(args[0]);
            if (key == null) {
                msg(s, "&cUnknown item &7" + args[0]
                        + "&c. Use: &fRestorationTomb0-3, RepairKit, GemFragment, RestorationCore, Energy, Trader, Upgrader");
                return true;
            }
            Player target = args.length >= 2
                    ? Bliss.resolveOnlinePlayer(args[1])
                    : (s instanceof Player p ? p : null);
            int qty = 1;
            if (args.length >= 2 && target == null && s instanceof Player self) {
                try {
                    qty = Math.max(1, Math.min(64, Integer.parseInt(args[1])));
                    target = self;
                } catch (NumberFormatException ignored) {
                }
            } else if (args.length >= 3) {
                try {
                    qty = Math.max(1, Math.min(64, Integer.parseInt(args[2])));
                } catch (NumberFormatException ex) {
                    msg(s, "&cQuantity must be a number between 1 and 64.");
                    return true;
                }
            }
            if (target == null) {
                msg(s, "&cPlayer not found. Usage: &f/" + label + " <item> <player> [amount]");
                return true;
            }
            ItemStack item;
            if ("energy".equals(key)) {
                item = template("energyitem::" + target.getUniqueId() + "::60");
                if (item == null) {
                    item = template("energyitem::none::60");
                }
                if (item == null) {
                    item = EnergyBottleFeature.createEnergyBottle(target.getName(), 60);
                }
            } else {
                item = template(key);
            }
            if (item == null) {
                msg(s, "&cItem template &7" + key + " &cis not loaded.");
                return true;
            }
            Bliss.giveStacks(target, item, qty);
            msg(s, "<##96FFD9>Gave &f" + qty + "x &e" + args[0] + " <##96FFD9>to &f" + target.getName() + "<##96FFD9>.");
            return true;
        }

        @Override public List<String> tabComplete(CommandSender s, String label, String[] args) {
            if (args.length == 1) {
                return com.blissmp.commands.CommandManager.filter(TAB_ITEMS, args[0]);
            }
            if (args.length == 2) {
                List<String> names = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
                return com.blissmp.commands.CommandManager.filter(names, args[1]);
            }
            if (args.length == 3) {
                return com.blissmp.commands.CommandManager.filter(List.of("1", "5", "10"), args[2]);
            }
            return List.of();
        }
    }

    /** {@code /pedestal <set|activate|deactivate|status>} — unified with {@code /bliss pedestal}. */
    public static class PedestalCommand
            implements com.blissmp.commands.CommandManager.CommandHandler {
        @Override public boolean execute(CommandSender s, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(s)) {
                msg(s, "&cOnly operators can use /pedestal.");
                return true;
            }
            if (args.length == 0) {
                msg(s, "&cUse activate/deactivate/set/status");
                return true;
            }
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "set" -> {
                    if (!(s instanceof Player p)) {
                        msg(s, "&cOnly players can set the pedestal location.");
                        return true;
                    }
                    setPedestal(p);
                }
                case "activate" -> activatePedestal(s, true);
                case "deactivate" -> deactivatePedestal(s);
                case "status" -> sendPedestalStatus(s);
                default -> msg(s, "&cUse activate/deactivate/set/status");
            }
            return true;
        }

        @Override public List<String> tabComplete(CommandSender s, String label, String[] args) {
            if (args.length == 1) {
                return com.blissmp.commands.CommandManager.filter(
                        List.of("set", "activate", "deactivate", "status"), args[0]);
            }
            return List.of();
        }
    }

    // ==================================================================
    // Ritual: tomb / repair-kit drops & beacon right-click
    // ==================================================================

    private static boolean hasDamagedGem(Player p) {
        if (p == null) return false;
        for (ItemStack g : p.getInventory().getContents()) {
            Integer en = itemEnergy(g);
            if (g != null && Bliss.isGem(g) && en != null && en > 0 && en < 5) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasBrokenGem(Player p) {
        if (p == null) return false;
        for (ItemStack g : p.getInventory().getContents()) {
            Integer en = itemEnergy(g);
            if (g != null && Bliss.isGem(g) && en != null && en == 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean anyNearbyDamagedGem(Player initiator, Location ped) {
        if (hasDamagedGem(initiator)) return true;
        if (ped != null && ped.getWorld() != null) {
            for (Player pl : ped.getWorld().getNearbyPlayers(ped, RITUAL_DROP_RADIUS)) {
                if (hasDamagedGem(pl)) return true;
            }
        }
        return false;
    }

    private static void handleRitualDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        Item dropped = e.getItemDrop();
        ItemStack it = dropped.getItemStack();
        int attempts = detectTombAttempts(it);
        boolean isRepair = isRepairKit(it);
        boolean isCore = isRestorationCore(it);
        if (attempts < 0 && !isRepair && !isCore) return;

        Location ped = pedestal();
        if (ped == null) {
            msg(p, "&cNo pedestal has been set up yet! Ask an operator to run &e/pedestal set &cand &e/pedestal activate&c.");
            return;
        }
        if (!within(p, ped, RITUAL_DROP_RADIUS)) return;

        if (isCore) {
            msg(p, "&eThat is a &dRestoration Core&e! Craft it with 8 colored candles into a &dRestoration Item &efirst (&f/recipe restoration ON&e).");
            return;
        }

        if (!isRepair) {
            tryStartRestorationRitual(p, attempts, dropped, null);
        } else {
            tryStartRepairRitual(p, dropped, null);
        }
    }

    /**
     * Allows players to right-click the active pedestal Beacon while holding a
     * Restoration Item, Repair Kit, Restoration Core, or (during an active
     * Restoration Ritual) an Energy Bottle, cancelling the vanilla Beacon GUI.
     */
    private static boolean handleBeaconInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return false;
        if (e.getHand() != EquipmentSlot.HAND && e.getHand() != EquipmentSlot.OFF_HAND) return false;
        Block clicked = e.getClickedBlock();
        Location ped = pedestal();
        if (clicked == null || ped == null || !sameBlock(clicked, ped)
                || clicked.getType() != Material.BEACON) {
            return false;
        }
        ItemStack held = e.getItem();
        if (held == null || held.getType().isAir()) return false;

        Player p = e.getPlayer();
        int attempts = detectTombAttempts(held);
        boolean isRepair = isRepairKit(held);
        boolean isCore = isRestorationCore(held);
        boolean isBottle = isEnergyBottle(held);

        if (isCore) {
            e.setUseItemInHand(Event.Result.DENY);
            e.setUseInteractedBlock(Event.Result.DENY);
            msg(p, "&eThat is a &dRestoration Core&e! Craft it with 8 colored candles into a &dRestoration Item &efirst (&f/recipe restoration ON&e).");
            return true;
        }
        if (attempts >= 0) {
            e.setUseItemInHand(Event.Result.DENY);
            e.setUseInteractedBlock(Event.Result.DENY);
            EquipmentSlot hand = e.getHand();
            tryStartRestorationRitual(p, attempts, null, () -> consumeFromHand(p, hand));
            return true;
        }
        if (isRepair) {
            e.setUseItemInHand(Event.Result.DENY);
            e.setUseInteractedBlock(Event.Result.DENY);
            EquipmentSlot hand = e.getHand();
            tryStartRepairRitual(p, null, () -> consumeFromHand(p, hand));
            return true;
        }
        if (isBottle && boolVar("PedestalRevive") && isRevivingActive()) {
            e.setUseItemInHand(Event.Result.DENY);
            e.setUseInteractedBlock(Event.Result.DENY);
            EquipmentSlot hand = e.getHand();
            tryDepositEnergyBottle(p, null, () -> consumeFromHand(p, hand));
            return true;
        }
        return false;
    }

    private static void consumeFromHand(Player p, EquipmentSlot hand) {
        if (p == null || !p.isOnline()) return;
        ItemStack stack = hand == EquipmentSlot.OFF_HAND
                ? p.getInventory().getItemInOffHand()
                : p.getInventory().getItemInMainHand();
        if (stack == null || stack.getType().isAir()) return;
        if (stack.getAmount() <= 1) {
            if (hand == EquipmentSlot.OFF_HAND) {
                p.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
            } else {
                p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
            }
        } else {
            stack.setAmount(stack.getAmount() - 1);
            if (hand == EquipmentSlot.OFF_HAND) {
                p.getInventory().setItemInOffHand(stack);
            } else {
                p.getInventory().setItemInMainHand(stack);
            }
        }
    }

    private static boolean checkPedestalReady(Player p) {
        syncPedestalBlockFlags();
        if (!boolVar("PedestalActive")) {
            msg(p, "&cThe Pedestal is currently closed! An operator must run &e/pedestal activate&c.");
            return false;
        }
        if (!boolVar("Debris")) {
            msg(p, "&4You Must Place Ancient Debris First");
            return false;
        }
        if (!boolVar("Beacon")) {
            msg(p, "&4You Must Place Beacon First");
            return false;
        }
        return true;
    }

    private static void tryStartRestorationRitual(Player p, int attempts,
                                                  Item dropped, Runnable consumeHand) {
        if (!checkPedestalReady(p)) return;
        if (attempts == 0) {
            msg(p, "&cThis Restoration Item has 0 attempts left and cannot be used!");
            return;
        }
        if (boolVar("PedestalRepair") || boolVar("PedestalRevive") || boolVar("PedestalBusy")
                || isRevivingActive()) {
            msg(p, "&cA ritual is already active on the pedestal!");
            return;
        }
        if (!hasBrokenGem(p)) {
            msg(p, "&cYou need a &7Broken (0 energy) &cgem in your inventory to start a Restoration Ritual! &7(Use a Repair Kit for 1–4 energy gems.)");
            return;
        }

        Location ped = pedestal();
        Location floatAt = ped != null ? ped.clone().add(0, 1.15, 0) : null;
        if (dropped != null) {
            lockSingleDroppedItem(p, dropped, floatAt, false);
        } else if (consumeHand != null) {
            consumeHand.run();
        }

        Vars.setTemp("-attempts." + p.getUniqueId(), attempts);
        Vars.set("PedestalActive", true);
        Vars.setTemp("-Reviving", p.getName());
        Vars.set("PedestalRevive", true);
        Vars.set("PedestalRepair", false);
        Vars.set("PedestalCount", 0);
        Vars.set("PedestalTimer", 0);
        later(20L, () -> {
            if (!boolVar("PedestalRevive")) return;
            Vars.set("PedestalDura", 3);
            consumeOneDropped(dropped);
            soundAll("block.beacon.activate", 30f, 1f);
            broadcast("&d" + p.getName() + " has started a restoration ritual!");
            msg(p, "<##96FFD9>Drop (or right-click the beacon with) &f5 Energy Bottles &7(one at a time) &9to charge it!");
            revivalPing(p);
        });
    }

    private static void tryStartRepairRitual(Player p, Item dropped, Runnable consumeHand) {
        if (!checkPedestalReady(p)) return;
        if (isRevivingActive() || boolVar("PedestalRevive") || boolVar("PedestalBusy")) {
            msg(p, "&cA Restoration Ritual is already in progress!");
            return;
        }
        if (boolVar("PedestalRepair")) {
            msg(p, "&cA Repair Ritual is already in progress!");
            return;
        }
        Location ped = pedestal();
        if (!anyNearbyDamagedGem(p, ped)) {
            msg(p, "&cYou (or a nearby player) need a damaged &7(1–4 energy, non-broken) &cgem to start a Repair Ritual! &7(Use a Restoration Item for 0-energy broken gems.)");
            return;
        }

        Location floatAt = ped != null ? ped.clone().add(0, 1.25, 0) : null;
        Item visualItem = dropped;
        if (visualItem != null) {
            lockSingleDroppedItem(p, visualItem, floatAt, true);
        } else {
            if (consumeHand != null) {
                consumeHand.run();
            }
            if (floatAt != null && floatAt.getWorld() != null) {
                ItemStack displayKit = template("Bliss.Repair.4");
                if (displayKit != null) {
                    displayKit.setAmount(1);
                    visualItem = floatAt.getWorld().dropItem(floatAt, displayKit);
                    lockSingleDroppedItem(p, visualItem, floatAt, true);
                }
            }
        }

        Vars.set("PedestalRepair", true);
        Vars.set("Repair", p.getName());
        Vars.setTemp("-Reviving", false);
        final Item activeDropped = visualItem;
        final Set<UUID> replenishedPlayers = new HashSet<>();
        later(20L, () -> {
            if (!boolVar("PedestalRepair")) return;
            Vars.set("PedestalDura", 5);
            soundAll("block.beacon.activate", 30f, 1f);
            broadcast("&d" + p.getName() + " has started a repair ritual!");
            msg(p, "<##96FFD9>Stand within &f7 blocks &9of the pedestal — damaged gems heal &a+1 energy &9every 10 seconds!");
            repairPing(p);
            startRepairVfx();
            repairLoop(activeDropped, 1, replenishedPlayers);
        });
    }

    /** Ambient golden/emerald particles rising from the pedestal while a Repair Ritual runs. */
    private static void startRepairVfx() {
        BlissMP pl = plugin();
        if (pl == null || !pl.isEnabled()) return;
        BukkitTask task = new BukkitRunnable() {
            @Override public void run() {
                if (!boolVar("PedestalRepair")) {
                    cancel();
                    return;
                }
                Location ped = pedestal();
                if (ped == null || ped.getWorld() == null) {
                    cancel();
                    return;
                }
                Location top = ped.clone().add(0, 1.4, 0);
                ped.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, top, 12,
                        1.4, 0.8, 1.4, 0);
                ped.getWorld().spawnParticle(Particle.END_ROD, top, 6,
                        0.6, 1.0, 0.6, 0.02);
            }
        }.runTaskTimer(pl, 0L, 20L);
        RITUAL_TASKS.add(task);
    }

    /**
     * Heals every non-broken gem below Pristine (energy 1..4) on players within 7 blocks
     * by +1 energy every 10 seconds, up to 10 pulses, then cleanly resets the pedestal.
     */
    private static void repairLoop(Item dropped, int iteration, Set<UUID> replenishedPlayers) {
        if (!boolVar("PedestalRepair")) {
            return;
        }
        if (iteration > 10) {
            consumeOneDropped(dropped);
            broadcast("<##FFD773>The Repair Ritual has concluded!");
            activatePedestal(null, false);
            return;
        }
        later(200L, () -> {
            if (!boolVar("PedestalRepair")) return;
            Location ped = pedestal();
            boolean anyHealed = false;
            int healedCount = 0;
            if (ped != null && ped.getWorld() != null) {
                for (Player pl : ped.getWorld().getNearbyPlayers(ped, 7.5)) {
                    if (healedCount >= 10) break; // Player Capacity : 10
                    int newEnergy = Bliss.repairDamagedGems(pl, 1);
                    if (newEnergy < 0) continue;

                    healedCount++;
                    anyHealed = true;
                    String stateMsg = energyStateName(newEnergy);
                    if (newEnergy < 5) {
                        broadcast("<##FFD773>Healed " + pl.getName()
                                + "'s gem. They are now at " + stateMsg);
                        soundAll("minecraft:ui.toast.challenge_complete", 1f, 1f);
                    } else if (replenishedPlayers.add(pl.getUniqueId())) {
                        AdvancementsFeature.addProgress(pl, "bliss/repair", 1);
                        broadcast("<##FFD773>Replenished " + pl.getName()
                                + "'s gem. They are now at " + stateMsg);
                        soundAll("minecraft:ui.toast.challenge_complete", 1f, 1f);
                    }
                }
            }
            if (!anyHealed && !replenishedPlayers.isEmpty()) {
                // Everyone nearby has reached Pristine — finish cleanly
                consumeOneDropped(dropped);
                broadcast("<##FFD773>All nearby gems are fully repaired!");
                activatePedestal(null, false);
                return;
            }
            repairLoop(dropped, iteration + 1, replenishedPlayers);
        });
    }

    // ==================================================================
    // Energy Bottle deposit (NAUTILUS_SHELL CMD 300)
    // ==================================================================

    private static void handleEnergyDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        Item dropped = e.getItemDrop();
        ItemStack it = dropped.getItemStack();
        if (!isEnergyBottle(it)) return;
        Location ped = pedestal();
        if (ped == null || !within(p, ped, RITUAL_DROP_RADIUS)) return;
        syncPedestalBlockFlags();
        if (!boolVar("PedestalActive") || !boolVar("Beacon") || !boolVar("Debris")) return;
        if (boolVar("PedestalRepair")) return;

        tryDepositEnergyBottle(p, dropped, null);
    }

    private static void tryDepositEnergyBottle(Player p, Item dropped, Runnable consumeHand) {
        Location ped = pedestal();
        if (ped == null) return;
        if (!boolVar("PedestalRevive") || !isRevivingActive()) {
            msg(p, "&cDrop a &dRestoration Item &cfirst to begin a Restoration Ritual!");
            return;
        }
        int count = intVar("PedestalCount");
        if (count >= 5) {
            msg(p, "<##96FFD9>Energy deposit is already full (5/5) — stand on the pedestal center!");
            tryAutoStartCutscene();
            return;
        }
        int timer = intVar("PedestalTimer");
        if (timer > 0 || energyDepositPending) {
            msg(p, "&cPlease wait for the pedestal cooldown (" + Math.max(1, timer) + "s)...");
            return;
        }

        energyDepositPending = true;
        Location floatAt = ped.clone().add(0, 1.15, 0);
        if (dropped != null) {
            lockSingleDroppedItem(p, dropped, floatAt, false);
        } else if (consumeHand != null) {
            consumeHand.run();
        }
        setPedestalThunder(ped, 200);
        soundAt(ped, "block.beacon.ambient", 40f, 1.6f);

        if (count == 4) {
            later(20L, () -> {
                energyDepositPending = false;
                if (!boolVar("PedestalRevive")) return;
                consumeOneDropped(dropped);
                soundAt(ped, "item.axe.scrape", 10f, 0.5f);
                soundAt(ped, "block.amethyst_block.break", 20f, 1.2f);
                setPedestalThunder(ped, 100);
                strikeLoop(ped, 1, 3, () -> {
                    Vars.set("PedestalCount", 5);
                    if (ped.getWorld() != null) {
                        for (Player pl : ped.getWorld().getNearbyPlayers(ped, 10.0)) {
                            msg(pl, "<##FFD773>Energy deposit requirement has been fulfilled!");
                            msg(pl, "<##96FFD9>Please stand on the pedestal center!");
                        }
                    }
                    later(20L, RevivalFeature::tryAutoStartCutscene);
                });
            });
            return;
        }

        later(20L, () -> {
            energyDepositPending = false;
            if (!boolVar("PedestalRevive")) return;
            consumeOneDropped(dropped);
            soundAt(ped, "item.axe.scrape", 10f, 0.5f);
            soundAt(ped, "block.amethyst_block.break", 20f, 1.2f);
            later(1L, () -> {
                int next = count + 1;
                Vars.set("PedestalCount", next);
                Vars.set("PedestalTimer", 5);
                strikeLoop(ped, 1, 3, () -> {
                    if (ped.getWorld() != null) {
                        for (Player pl : ped.getWorld().getNearbyPlayers(ped, 10.0)) {
                            msg(pl, "<##96FFD9>" + next + "/5 energy deposited!");
                            msg(pl, "&cPlease wait for pedestal cooldown...");
                        }
                    }
                });
            });
        });
    }

    /** Automatically launches the restoration cutscene if the reviving player is already standing on the center. */
    private static void tryAutoStartCutscene() {
        if (!boolVar("PedestalRevive") || boolVar("PedestalBusy") || intVar("PedestalCount") != 5) {
            return;
        }
        String reviverName = revivingPlayerName();
        if (reviverName.isEmpty()) return;
        Player reviver = Bukkit.getPlayerExact(reviverName);
        if (reviver == null || !reviver.isOnline()) return;
        Location ped = pedestal();
        Location ped1 = pedestalAbove();
        if ((ped1 != null && within(reviver, ped1, CUTSCENE_STAND_RADIUS))
                || (ped != null && within(reviver, ped, CUTSCENE_STAND_RADIUS))) {
            startCutscene(reviver);
        }
    }

    private static void strikeLoop(Location ped, int i, int total, Runnable done) {
        strikeEffect(randomStrikeLoc(ped));
        if (i >= total) {
            done.run();
            return;
        }
        later(2L, () -> strikeLoop(ped, i + 1, total, done));
    }

    private static Location randomStrikeLoc(Location ped) {
        int r1 = ThreadLocalRandom.current().nextInt(7, 16);
        int r2 = ThreadLocalRandom.current().nextInt(7, 16);
        int r3 = ThreadLocalRandom.current().nextInt(7, 16);
        int r4 = ThreadLocalRandom.current().nextInt(7, 16);
        Location loc1 = offsetLoc(ped, r2, r4, true);
        Location loc2 = offsetLoc(ped, r1, r3, false);
        Location loc3 = offsetLoc(ped, r1, r4, false);
        Location loc4 = offsetLoc(ped, r2, r3, true);
        return switch (ThreadLocalRandom.current().nextInt(4)) {
            case 0 -> loc1;
            case 1 -> loc2;
            case 2 -> loc3;
            default -> loc4;
        };
    }

    private static Location offsetLoc(Location ped, int side, int ahead, boolean left) {
        Location l = ped.clone();
        double yaw = Math.toRadians(l.getYaw());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double rx = Math.cos(yaw);
        double rz = Math.sin(yaw);
        double s = left ? -side : side;
        l.add(rx * s + fx * ahead, 0, rz * s + fz * ahead);
        return l;
    }

    // ==================================================================
    // Break protection & ritual interruption
    // ==================================================================

    private static final Set<Material> PROTECTED = Set.of(
            Material.GOLD_BLOCK, Material.GILDED_BLACKSTONE, Material.RAW_GOLD_BLOCK,
            Material.CHERRY_STAIRS, Material.CHERRY_LOG, Material.CHERRY_PLANKS,
            Material.STRIPPED_CHERRY_LOG, Material.QUARTZ_BRICKS,
            Material.SMOOTH_QUARTZ_STAIRS, Material.SMOOTH_QUARTZ_SLAB,
            Material.BLACKSTONE, Material.NETHERITE_BLOCK, Material.BASALT,
            Material.POLISHED_BASALT, Material.POLISHED_DEEPSLATE, Material.DEEPSLATE_TILES,
            Material.POLISHED_BLACKSTONE_BRICKS, Material.POLISHED_BLACKSTONE_SLAB,
            Material.BLACKSTONE_STAIRS, Material.REINFORCED_DEEPSLATE,
            Material.DEEPSLATE_BRICKS, Material.DEEPSLATE_TILE_SLAB,
            Material.DEEPSLATE_TILE_STAIRS);

    private static void handlePedestalBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Location ped = pedestal();
        Location deb = debrisLoc();

        if (sameBlock(b, ped) && b.getType() == Material.BEACON) {
            if (!boolVar("PedestalActive") || p.getGameMode() == GameMode.CREATIVE) {
                e.setCancelled(true);
                return;
            }
            boolean repairPath = boolVar("PedestalRepair");
            int dura = intVar("PedestalDura");
            if (dura > 1) {
                if (intVar("PedestalBreakTimer") == 0) {
                    e.setCancelled(true);
                    Vars.set("PedestalBreakTimer", 1);
                    Vars.set("PedestalDura", dura - 1);
                    broadcast("&cPedestal break attempt, durability is " + (dura - 1));
                } else {
                    msg(p, "&cPedestal break cooldown! " + intVar("PedestalBreakTimer")
                            + " &aSeconds");
                    e.setCancelled(true);
                }
            } else {
                breakInterruption(repairPath);
            }
            return;
        }

        if (sameBlock(b, deb) && b.getType() == Material.ANCIENT_DEBRIS) {
            if (!boolVar("Debris") || !boolVar("PedestalActive")
                    || p.getGameMode() == GameMode.CREATIVE) {
                e.setCancelled(true);
                return;
            }
            int dura = intVar("PedestalDura");
            if (dura > 1) {
                if (intVar("PedestalBreakTimer") == 0) {
                    e.setCancelled(true);
                    Vars.set("PedestalBreakTimer", 1);
                    Vars.set("PedestalDura", dura - 1);
                    broadcast("&cPedestal break attempt, durability is " + (dura - 1));
                } else {
                    msg(p, "&cPedestal break cooldown! " + intVar("PedestalBreakTimer")
                            + " &aSeconds");
                    e.setCancelled(true);
                }
            } else {
                debrisInterruption();
            }
        }
    }

    private static void breakInterruption(boolean repairPath) {
        Location ped = pedestal();
        boolean hadReviving = isRevivingActive();
        String revivingName = revivingPlayerName();
        String repairName = Vars.getString("Repair", "");
        int deposited = intVar("PedestalCount");

        cancelRitualTasks();
        releaseLockedPlayers();
        killRitualItems(ped);
        Vars.set("Beacon", false);

        if (repairPath || hadReviving) {
            String owner = repairPath ? repairName : revivingName;
            String label = repairPath ? "Repair" : "Restoration";
            broadcast("&cPedestal was broken! " + owner + "'s " + label + " Ritual was interrupted");
            soundAll("block.beacon.deactivate", 2f, 0.5f);
            Vars.set("PedestalRevive", false);
            Vars.set("PedestalRepair", false);
            Vars.set("PedestalTimer", 0);
            Vars.set("PedestalBreakTimer", 0);
            Vars.set("PedestalDura", 0);
            later(10L, () -> {
                dropEnergyItems(ped, revivingName, deposited);
                killPedestalCrystals(ped);
                killPedestalShards(ped);
                later(20L, () -> {
                    if (!repairPath) {
                        dropNextTomb(ped, revivingName);
                    }
                    clearPedestalWeather(ped);
                    activatePedestal(null, false);
                });
            });
        } else {
            broadcast("&cPedestal was broken!");
            soundAll("block.beacon.deactivate", 2f, 0.5f);
            clearPedestalWeather(ped);
            dropItem(ped, new ItemStack(Material.BEACON), 1);
            activatePedestal(null, false);
        }
    }

    private static void debrisInterruption() {
        Location ped = pedestal();
        boolean hadBeacon = boolVar("Beacon");
        boolean repairPath = boolVar("PedestalRepair");
        boolean hadReviving = isRevivingActive();
        String revivingName = revivingPlayerName();
        String repairName = Vars.getString("Repair", "");
        int deposited = intVar("PedestalCount");

        cancelRitualTasks();
        releaseLockedPlayers();
        killRitualItems(ped);
        Vars.set("Debris", false);

        if (repairPath || hadReviving) {
            String owner = repairPath ? repairName : revivingName;
            String label = repairPath ? "Repair" : "Restoration";
            broadcast("&cPedestal was broken! " + owner + "'s " + label + " Ritual was interrupted");
            soundAll("block.beacon.deactivate", 2f, 0.5f);
            Vars.set("PedestalRevive", false);
            Vars.set("PedestalRepair", false);
            Vars.set("PedestalTimer", 0);
            Vars.set("PedestalBreakTimer", 0);
            Vars.set("PedestalDura", 0);
            later(10L, () -> {
                dropEnergyItems(ped, revivingName, deposited);
                killPedestalCrystals(ped);
                killPedestalShards(ped);
                later(20L, () -> {
                    if (!repairPath) {
                        dropNextTomb(ped, revivingName);
                    }
                    if (hadBeacon) {
                        dropItem(ped, new ItemStack(Material.BEACON), 1);
                    }
                    clearPedestalWeather(ped);
                    activatePedestal(null, false);
                });
            });
        } else {
            broadcast("&cPedestal was broken!");
            soundAll("block.beacon.deactivate", 2f, 0.5f);
            if (hadBeacon) {
                dropItem(ped, new ItemStack(Material.BEACON), 1);
            }
            later(20L, () -> {
                clearPedestalWeather(ped);
                activatePedestal(null, false);
            });
        }
    }

    private static void dropEnergyItems(Location ped, String revivingName, int count) {
        if (count <= 0 || ped == null) return;
        ItemStack energy = null;
        if (revivingName != null && !revivingName.isEmpty()) {
            Player pl = Bukkit.getPlayerExact(revivingName);
            if (pl != null) {
                energy = template("energyitem::" + pl.getUniqueId() + "::60");
            }
        }
        if (energy == null) {
            energy = template("energyitem::none::60");
        }
        if (energy != null) {
            dropItem(ped, energy, count);
        }
    }

    private static void dropNextTomb(Location ped, String revivingName) {
        if (ped == null) return;
        UUID uuid = null;
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.getName().equals(revivingName)) {
                uuid = pl.getUniqueId();
                break;
            }
        }
        int attempts = uuid != null ? Vars.getTempInt("-attempts." + uuid, 0) : 0;
        if (attempts == 3) {
            dropItem(ped, template("Bliss.Revive.2"), 1);
        } else if (attempts == 2) {
            dropItem(ped, template("Bliss.Revive.1"), 1);
        } else if (attempts == 1) {
            dropItem(ped, template("Bliss.Revive.0"), 1);
        }
        if (uuid != null) {
            Vars.deleteTemp("-attempts." + uuid);
        }
    }

    private static void killPedestalCrystals(Location ped) {
        if (ped == null || ped.getWorld() == null) return;
        World w = ped.getWorld();
        for (Entity ent : w.getEntitiesByClass(EnderCrystal.class)) {
            boolean ours = ent.getScoreboardTags().contains(CRYSTAL_TAG);
            if (!ours) {
                for (String tag : ent.getScoreboardTags()) {
                    if (tag.startsWith("RestorationTag")) {
                        ours = true;
                        break;
                    }
                }
            }
            if (ours) {
                ent.remove();
            }
        }
    }

    private static void killPedestalShards(Location ped) {
        if (ped == null || ped.getWorld() == null) return;
        for (Entity ent : ped.getWorld().getEntitiesByClass(ItemDisplay.class)) {
            if (ent.getScoreboardTags().contains(SHARD_TAG)) {
                ent.remove();
            }
        }
    }

    // ==================================================================
    // Ancient Debris & Beacon placement
    // ==================================================================

    /**
     * Returns {@code true} when an {@link EntityExplodeEvent} near the Bliss Pedestal
     * should be cancelled. Never cancels {@link AbstractWindCharge} bursts (player
     * Wind Charges and Breeze Wind Charges), because they cannot destroy blocks and
     * cancelling {@code EntityExplodeEvent} kills their wind-jump knockback, sound,
     * and particles on Paper 1.21+.
     */
    public static boolean shouldCancelPedestalExplosion(Entity entity) {
        return !(entity instanceof AbstractWindCharge);
    }

    /** Pure decision outcome for pedestal block placement events (unit-testable headless). */
    public enum PlacementDecision {
        ALLOW_AND_ACTIVATE,
        CANCEL_PEDESTAL_CLOSED,
        CANCEL_NEED_DEBRIS_FIRST,
        CANCEL_ALREADY_PRESENT,
        CANCEL_WRONG_BLOCK_IN_DEBRIS_PIT,
        IGNORE
    }

    /**
     * Pure placement decision for {@link BlockPlaceEvent} at {@code DebrisLoc}.
     * Evaluates {@code replacedBlockType} (the block that occupied {@code DebrisLoc}
     * <em>before</em> this placement) rather than reading the already-mutated live world
     * block, preventing {@link #syncPedestalBlockFlags()} from self-cancelling placement.
     */
    public static PlacementDecision evaluateDebrisPlacement(
            boolean pedestalActive,
            Material placedType,
            Material replacedBlockType) {
        if (placedType == Material.ANCIENT_DEBRIS) {
            if (!pedestalActive) {
                return PlacementDecision.CANCEL_PEDESTAL_CLOSED;
            }
            if (replacedBlockType == Material.ANCIENT_DEBRIS) {
                return PlacementDecision.CANCEL_ALREADY_PRESENT;
            }
            return PlacementDecision.ALLOW_AND_ACTIVATE;
        }
        if (pedestalActive && replacedBlockType != Material.ANCIENT_DEBRIS) {
            return PlacementDecision.CANCEL_WRONG_BLOCK_IN_DEBRIS_PIT;
        }
        return PlacementDecision.IGNORE;
    }

    /**
     * Pure placement decision for {@link BlockPlaceEvent} at {@code PedestalLoc}.
     * Checks the actual block beneath ({@code debrisSlotBlockType}) and the block that
     * occupied {@code PedestalLoc} <em>before</em> placement ({@code replacedBlockType}),
     * ensuring placing a Beacon on top of Ancient Debris is never self-cancelled by
     * {@link #syncPedestalBlockFlags()} or blocked by a stale {@code Beacon} flag.
     */
    public static PlacementDecision evaluateBeaconPlacement(
            boolean pedestalActive,
            Material placedType,
            Material replacedBlockType,
            Material debrisSlotBlockType) {
        if (placedType != Material.BEACON) {
            return PlacementDecision.IGNORE;
        }
        if (!pedestalActive) {
            return PlacementDecision.CANCEL_PEDESTAL_CLOSED;
        }
        if (debrisSlotBlockType != Material.ANCIENT_DEBRIS) {
            return PlacementDecision.CANCEL_NEED_DEBRIS_FIRST;
        }
        if (replacedBlockType == Material.BEACON) {
            return PlacementDecision.CANCEL_ALREADY_PRESENT;
        }
        return PlacementDecision.ALLOW_AND_ACTIVATE;
    }

    /**
     * Fallback for placing a Beacon when the player stands inside or overlapping
     * the sunken 1x1 pedestal pit and right-clicks the Ancient Debris with a Beacon
     * (in vanilla Minecraft, overlapping the target air block prevents
     * {@link BlockPlaceEvent} from firing). When the player is outside the pit,
     * returns {@code false} so normal {@link BlockPlaceEvent} handles placement.
     */
    private static boolean handleBeaconPlaceInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return false;
        if (e.getHand() != EquipmentSlot.HAND && e.getHand() != EquipmentSlot.OFF_HAND) return false;
        if (e.useInteractedBlock() == Event.Result.DENY) return false;
        ItemStack hand = e.getItem();
        if (hand == null || hand.getType() != Material.BEACON) return false;

        Block clicked = e.getClickedBlock();
        Location ped = pedestal();
        Location deb = debrisLoc();
        if (clicked == null || ped == null || deb == null || ped.getWorld() == null) return false;
        if (!sameBlock(clicked, deb)) return false;

        Material debType = deb.getBlock().getType();
        Material pedType = ped.getBlock().getType();
        if (debType != Material.ANCIENT_DEBRIS || !pedType.isAir()) return false;

        Player p = e.getPlayer();
        org.bukkit.util.BoundingBox pedBox = new org.bukkit.util.BoundingBox(
                ped.getBlockX(), ped.getBlockY(), ped.getBlockZ(),
                ped.getBlockX() + 1.0, ped.getBlockY() + 1.0, ped.getBlockZ() + 1.0);
        if (!p.getBoundingBox().overlaps(pedBox)) {
            return false; // Standard BlockPlaceEvent -> handleBeaconPlace will handle it
        }

        if (!boolVar("PedestalActive")) {
            e.setCancelled(true);
            msg(p, "&cThe Pedestal is currently closed!");
            return true;
        }

        Block head1 = ped.getWorld().getBlockAt(ped.getBlockX(), ped.getBlockY() + 1, ped.getBlockZ());
        Block head2 = ped.getWorld().getBlockAt(ped.getBlockX(), ped.getBlockY() + 2, ped.getBlockZ());
        if (!head1.isPassable() || !head2.isPassable()) {
            e.setCancelled(true);
            msg(p, "&eStep out of the pedestal pit to place the Beacon!");
            return true;
        }

        e.setCancelled(true);
        Location pLoc = p.getLocation();
        if (pLoc.getY() < ped.getBlockY() + 1.0) {
            pLoc.setY(ped.getBlockY() + 1.0);
            p.teleport(pLoc);
        }
        if (p.getGameMode() != GameMode.CREATIVE) {
            consumeFromHand(p, e.getHand());
        }
        ped.getBlock().setType(Material.BEACON);
        activateBeaconSlot(p, ped);
        return true;
    }

    /**
     * Allows right-clicking the black-glass pit (or bedrock below) with Ancient Debris
     * so players don't get stuck trying to break the regenerating glass first.
     */
    private static void handleDebrisInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND && e.getHand() != EquipmentSlot.OFF_HAND) return;
        ItemStack hand = e.getItem();
        if (hand == null || hand.getType() != Material.ANCIENT_DEBRIS) return;
        syncPedestalBlockFlags();
        if (!boolVar("PedestalActive") || boolVar("Debris")) return;

        Block clicked = e.getClickedBlock();
        Location deb = debrisLoc();
        Location ped = pedestal();
        if (clicked == null || deb == null || ped == null) return;

        Location debBelow = deb.clone().subtract(0, 1, 0);
        boolean clickedPit = sameBlock(clicked, deb)
                || sameBlock(clicked, debBelow)
                || (sameBlock(clicked, ped) && deb.getBlock().getType() == Material.BLACK_STAINED_GLASS);
        if (!clickedPit) return;

        // Only intercept if the pit has BLACK_STAINED_GLASS (or air clicked on bedrock below)
        Material current = deb.getBlock().getType();
        if (current != Material.BLACK_STAINED_GLASS && current != Material.AIR) return;

        e.setCancelled(true);
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.CREATIVE) {
            consumeFromHand(p, e.getHand());
        }
        deb.getBlock().setType(Material.ANCIENT_DEBRIS);
        activateDebrisSlot(p, deb);
    }

    private static void handleDebrisPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Location deb = debrisLoc();
        if (deb == null || !sameBlock(b, deb)) return;

        Material replacedType = e.getBlockReplacedState().getType();
        PlacementDecision decision = evaluateDebrisPlacement(
                boolVar("PedestalActive"), b.getType(), replacedType);
        switch (decision) {
            case ALLOW_AND_ACTIVATE -> activateDebrisSlot(p, deb);
            case CANCEL_PEDESTAL_CLOSED -> {
                e.setCancelled(true);
                msg(p, "&cThe Pedestal is currently closed!");
            }
            case CANCEL_ALREADY_PRESENT -> e.setCancelled(true);
            case CANCEL_WRONG_BLOCK_IN_DEBRIS_PIT -> {
                e.setCancelled(true);
                msg(p, "&cYou Need A &7Ancient Debris &fDummy!");
            }
            case CANCEL_NEED_DEBRIS_FIRST, IGNORE -> { }
        }
    }

    private static void activateDebrisSlot(Player p, Location deb) {
        soundAll("block.beacon.power_select", 5f, 2f);
        Vars.set("PedestalDura", 0);
        Vars.set("Debris", true);
        msg(p, "<##96FFD9>Ancient Debris placed! &7Now place a &eBeacon &7directly on top of it.");
        Location blockCenter = new Location(deb.getWorld(),
                deb.getBlockX() + 0.5, deb.getBlockY() + 0.5, deb.getBlockZ() + 0.5);
        later(10L, () -> {
            if (!boolVar("PedestalActive") || !boolVar("Debris")) return;
            summonCrystalAt(blockCenter, p.getUniqueId(), blockCenter);
        });
    }

    private static void handleBeaconPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Location ped = pedestal();
        if (ped == null || !sameBlock(b, ped)) return;
        ItemStack hand = e.getItemInHand();
        if (hand != null && hand.getType() == Material.ANCIENT_DEBRIS) return;

        Location deb = debrisLoc();
        Material debType = (deb != null && deb.getWorld() != null)
                ? deb.getBlock().getType() : Material.AIR;
        Material replacedType = e.getBlockReplacedState().getType();

        PlacementDecision decision = evaluateBeaconPlacement(
                boolVar("PedestalActive"), b.getType(), replacedType, debType);
        switch (decision) {
            case ALLOW_AND_ACTIVATE -> activateBeaconSlot(p, ped);
            case CANCEL_PEDESTAL_CLOSED -> {
                e.setCancelled(true);
                msg(p, "&cThe Pedestal is currently closed!");
            }
            case CANCEL_NEED_DEBRIS_FIRST -> {
                Vars.set("Debris", false);
                Vars.set("Beacon", false);
                e.setCancelled(true);
                msg(p, "&4Place Ancient Debris First");
            }
            case CANCEL_ALREADY_PRESENT -> e.setCancelled(true);
            case CANCEL_WRONG_BLOCK_IN_DEBRIS_PIT, IGNORE -> { }
        }
    }

    private static void activateBeaconSlot(Player p, Location ped) {
        soundAll("block.beacon.power_select", 5f, 2f);
        Vars.set("Debris", true);
        Vars.set("PedestalDura", 0);
        Vars.set("Beacon", true);
        msg(p, "<##96FFD9>Beacon activated! &7Drop (or right-click the beacon with) a &dRestoration Item &7or &fRepair Kit &7to start a ritual.");
        Location pedCenter = new Location(ped.getWorld(),
                ped.getBlockX() + 0.5, ped.getBlockY() + 0.5, ped.getBlockZ() + 0.5);
        later(10L, () -> {
            if (!boolVar("PedestalActive") || !boolVar("Beacon")) return;
            summonCrystalAt(pedCenter, p.getUniqueId(), pedCenter);
        });
    }

    /** Spawns a high-altitude invulnerable {@link EnderCrystal} beaming down onto {@code beam}. */
    private static void summonCrystalAt(Location at, UUID tag, Location beam) {
        if (at == null || at.getWorld() == null || beam == null) return;
        World w = at.getWorld();
        double skyY = Math.min(w.getMaxHeight() - 2, 319);
        Location spawnLoc = new Location(w, at.getBlockX() + 0.5, skyY, at.getBlockZ() + 0.5);
        Location target = new Location(w, beam.getBlockX(), beam.getBlockY(), beam.getBlockZ());
        w.spawn(spawnLoc, EnderCrystal.class, crystal -> {
            crystal.setShowingBottom(false);
            crystal.setInvulnerable(true);
            crystal.setBeamTarget(target);
            crystal.addScoreboardTag(CRYSTAL_TAG);
            crystal.addScoreboardTag("RestorationTag" + tag);
        });
    }

    // ==================================================================
    // Timers
    // ==================================================================

    private static void startTimers() {
        stopTimers();
        BlissMP p = plugin();
        if (p == null) return;

        // every 7 seconds — decorative black glass in the open pit while empty
        TIMER_TASKS.add(new BukkitRunnable() {
            @Override public void run() {
                if (!boolVar("PedestalActive") || boolVar("Debris") || boolVar("Beacon")) {
                    return;
                }
                Location deb = debrisLoc();
                if (deb != null && deb.getWorld() != null
                        && deb.getBlock().getType() == Material.AIR) {
                    deb.getBlock().setType(Material.BLACK_STAINED_GLASS);
                }
            }
        }.runTaskTimer(p, 140L, 140L));

        // every 1 second — deposit & break cooldown counters
        TIMER_TASKS.add(new BukkitRunnable() {
            @Override public void run() {
                int timer = intVar("PedestalTimer");
                if (timer > 1) {
                    Vars.set("PedestalTimer", timer - 1);
                } else if (timer == 1) {
                    Vars.set("PedestalTimer", 0);
                    broadcast("&6Pedestal cooldown is over. <##96FFD9>Please deposit 1 &lᴇɴᴇʀɢʏ!");
                }
                int breakTimer = intVar("PedestalBreakTimer");
                if (breakTimer > 0) {
                    Vars.set("PedestalBreakTimer", breakTimer - 1);
                }
            }
        }.runTaskTimer(p, 20L, 20L));

        // every 5 seconds — ambient lightning & smoke while energy is charging
        TIMER_TASKS.add(new BukkitRunnable() {
            @Override public void run() {
                Location ped = pedestal();
                if (ped == null || !boolVar("PedestalActive") || intVar("PedestalCount") <= 0) {
                    return;
                }
                ambientStrikes(ped, 1);
            }
        }.runTaskTimer(p, 100L, 100L));
    }

    private static void stopTimers() {
        for (BukkitTask t : TIMER_TASKS) {
            if (t != null && !t.isCancelled()) {
                t.cancel();
            }
        }
        TIMER_TASKS.clear();
    }

    private static void ambientStrikes(Location ped, int i) {
        strikeEffect(randomStrikeLoc(ped));
        drawDustSmoke(ped.clone().add(0, 1, 0));
        if (i >= 3) {
            ambientCluster(ped, 1);
            return;
        }
        later(2L, () -> ambientStrikes(ped, i + 1));
    }

    private static void drawDustSmoke(Location at) {
        if (at == null || at.getWorld() == null) return;
        at.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at, 3,
                0.8, 0.5, 0.6, 0);
    }

    private static void ambientCluster(Location ped, int cluster) {
        if (cluster > 5) return;
        ambientPuff(ped, 1, () -> ambientCluster(ped, cluster + 1));
    }

    private static void ambientPuff(Location ped, int i, Runnable done) {
        if (i > 5) {
            done.run();
            return;
        }
        drawDustSmoke(ped.clone().add(0, 2, 0));
        later(1L, () -> ambientPuff(ped, i + 1, done));
    }

    // ==================================================================
    // Glow update & stun
    // ==================================================================

    private static void glowUpdateRevival(Player p) {
        Object rt = Vars.getTemp("-rt");
        if (rt != null && p.getName().equals(revivingPlayerName())) {
            NamedTextColor color = null;
            for (ItemStack it : p.getInventory().getContents()) {
                if (it == null || !Bliss.isGem(it)) continue;
                int cmd = gemCmd(it);
                color = switch (cmd) {
                    case 1 -> NamedTextColor.YELLOW;
                    case 3 -> NamedTextColor.LIGHT_PURPLE;
                    case 5 -> NamedTextColor.WHITE;
                    case 7 -> NamedTextColor.GOLD;
                    case 9 -> NamedTextColor.RED;
                    case 11 -> NamedTextColor.GREEN;
                    case 13 -> NamedTextColor.DARK_PURPLE;
                    case 15 -> NamedTextColor.AQUA;
                    default -> color;
                };
            }
            if (color != null) {
                for (Player viewer : Bukkit.getOnlinePlayers()) {
                    GlowingLib.setGlowing(p, viewer, color);
                }
            }
        } else if (!Boolean.TRUE.equals(Vars.get("Prog2"))) {
            for (Player a : Bukkit.getOnlinePlayers()) {
                for (Player b : Bukkit.getOnlinePlayers()) {
                    GlowingLib.unsetGlowing(a, b);
                }
            }
        }
    }

    private static void stun(Entity entity, double seconds) {
        BlissMP p = plugin();
        if (p == null || !p.isEnabled()) return;
        Location loc = entity.getLocation().clone();
        long total = (long) (seconds * 20);
        final long[] i = {0};
        BukkitTask task = new BukkitRunnable() {
            @Override public void run() {
                if (!entity.isValid() || i[0] >= total) {
                    cancel();
                    return;
                }
                Location cur = entity.getLocation();
                if (Math.abs(cur.getX() - loc.getX()) > 0.005
                        || Math.abs(cur.getY() - loc.getY()) > 0.005
                        || Math.abs(cur.getZ() - loc.getZ()) > 0.005) {
                    loc.setYaw(cur.getYaw());
                    loc.setPitch(cur.getPitch());
                    entity.teleport(loc);
                }
                i[0]++;
            }
        }.runTaskTimer(p, 1L, 1L);
        RITUAL_TASKS.add(task);
    }

    // ==================================================================
    // Restoration cutscene (all 8 gem shards orbit in parallel + 238-tick timeline)
    // ==================================================================

    private static final List<String> GEMS = List.of(
            "life", "puff", "speed", "strength", "flux", "astra", "wealth", "fire");

    private static void handleMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (e.getTo() == null) return;
        if (!boolVar("PedestalRevive") || !p.getName().equals(revivingPlayerName())) return;
        if (intVar("PedestalCount") != 5) return;
        if (boolVar("PedestalBusy")) return;
        Location ped = pedestal();
        Location ped1 = pedestalAbove();
        if ((ped1 != null && within(p, ped1, CUTSCENE_STAND_RADIUS))
                || (ped != null && within(p, ped, CUTSCENE_STAND_RADIUS))) {
            startCutscene(p);
        }
    }

    private static void startCutscene(Player p) {
        Location ped = pedestal();
        Location ped1 = pedestalAbove();
        Location gems = gemsLoc();
        if (ped == null || ped1 == null || gems == null) return;

        Vars.setTemp("-rt", true);
        Vars.set("PedestalBusy", true);
        Vars.set("RevivalLocked." + p.getName(), true);
        Vars.set("Rolling", false);
        enableCutsceneFlight(p);
        p.setGravity(false);
        p.teleport(ped1);
        AstraFeature.astraSetDisabled(p, 25);
        Bliss.setTier(p, 1);

        spawnShards(p);
        later(20L, () -> risePhase(p, ped, 1));
    }

    private static void risePhase(Player p, Location ped, int i) {
        if (!p.isOnline() || !boolVar("PedestalBusy")) {
            cleanupAbortedCutscene(p);
            return;
        }
        if (i > 60) {
            holdPhase(p, ped, 1);
            return;
        }
        for (String gem : GEMS) {
            Entity shard = resolveShard(p, gem);
            if (shard != null && shard.isValid()) {
                shard.teleport(shard.getLocation().add(0, 0.08, 0));
            }
        }
        p.setFallDistance(0f);
        p.teleport(ped.clone().add(0, 1, 0));
        later(1L, () -> risePhase(p, ped, i + 1));
    }

    private static void holdPhase(Player p, Location ped, int i) {
        if (!p.isOnline() || !boolVar("PedestalBusy")) {
            cleanupAbortedCutscene(p);
            return;
        }
        if (i > 5) {
            ItemStack gem = findGem(p);
            if (gem == null) {
                finishWithoutGem(p, ped);
                return;
            }
            // Start all 8 orbiting gem shards spiraling inward IN PARALLEL
            startParallelSpiral(p);
            // After 3.5s (70 ticks), run the 238-tick energy & restoration timeline ONCE
            later(70L, () -> timelinePhase(p, gem, 1, () -> completionPhase(p)));
            return;
        }
        p.setFallDistance(0f);
        p.teleport(ped.clone().add(0, 1, 0));
        later(10L, () -> holdPhase(p, ped, i + 1));
    }

    /**
     * Orbits all 8 gem shard displays simultaneously around {@code p}, spiraling
     * inward from radius 7.0 down to 0.0 over ~262 ticks (~13s) until tick 192
     * of the timeline converges and removes them.
     */
    private static void startParallelSpiral(Player p) {
        BlissMP pl = plugin();
        if (pl == null || !pl.isEnabled()) return;
        final double[] radius = {7.0};
        final double[] baseAngle = {0.0};
        final int[] tick = {0};
        BukkitTask task = new BukkitRunnable() {
            @Override public void run() {
                if (!p.isOnline() || !boolVar("PedestalBusy") || tick[0] >= 265) {
                    cancel();
                    return;
                }
                tick[0]++;
                baseAngle[0] += 8.0; // smooth full rotation every ~2.25s
                radius[0] = Math.max(0.0, radius[0] - (7.0 / 260.0));
                Location center = p.getLocation().clone().add(0, 0.6, 0);
                for (int idx = 0; idx < GEMS.size(); idx++) {
                    Entity shard = resolveShard(p, GEMS.get(idx));
                    if (shard == null || !shard.isValid()) continue;
                    double angle = baseAngle[0] + idx * (360.0 / GEMS.size());
                    org.bukkit.util.Vector offset = sphericalV(radius[0], angle, -1.5);
                    shard.teleport(center.clone().add(offset));
                }
            }
        }.runTaskTimer(pl, 1L, 1L);
        RITUAL_TASKS.add(task);
    }

    /** Skript spherical vector (radius, Skript yaw, Skript pitch). */
    private static org.bukkit.util.Vector sphericalV(double r, double yawDeg, double pitchDeg) {
        double yaw = yawDeg > 270 ? yawDeg - 270 : yawDeg + 90;
        double phi = Math.toRadians(pitchDeg + 90);
        double theta = Math.toRadians(yaw);
        return new org.bukkit.util.Vector(
                r * Math.sin(phi) * Math.cos(theta),
                r * Math.cos(phi),
                r * Math.sin(phi) * Math.sin(theta));
    }

    /** The 238-step energy & model-cycle timeline (1 tick per step, 2 on chime steps). */
    private static void timelinePhase(Player p, ItemStack gem, int i, Runnable done) {
        if (!p.isOnline() || !boolVar("PedestalBusy")) {
            cleanupAbortedCutscene(p);
            return;
        }
        if (i > 238) {
            done.run();
            return;
        }
        glowUpdateRevival(p);
        AstraFeature.astraSetDisabled(p, 5);
        Vars.setTemp("-armorStands." + p.getUniqueId(), true);
        p.setFallDistance(0f);
        p.teleport(p.getLocation().add(0, 0.04202, 0));

        long delay = 1;
        switch (i) {
            case 100, 118 -> Bliss.setEnergy(p, 1);
            case 134, 148 -> Bliss.setEnergy(p, 2);
            case 160 -> {
                Bliss.setEnergy(p, 3);
                setGemCmd(findGem(p), 1);
            }
            case 170 -> {
                Bliss.setEnergy(p, 3);
                setGemCmd(findGem(p), 3);
            }
            case 178 -> {
                Bliss.setEnergy(p, 4);
                setGemCmd(findGem(p), 5);
            }
            case 184 -> Bliss.setEnergy(p, 4);
            case 189 -> {
                Bliss.setEnergy(p, 5);
                setGemCmd(findGem(p), 7);
            }
            case 192 -> removePlayerShards(p);
            case 193 -> {
                setGemCmd(findGem(p), 1);
                timelineSounds(p);
                delay = 2;
            }
            case 200 -> {
                setGemCmd(findGem(p), 3);
                timelineSounds(p);
                delay = 2;
            }
            case 210 -> {
                setGemCmd(findGem(p), 5);
                timelineSounds(p);
                delay = 2;
            }
            case 216 -> {
                setGemCmd(findGem(p), 7);
                timelineSounds(p);
                delay = 2;
            }
            case 220 -> {
                setGemCmd(findGem(p), 9);
                timelineSounds(p);
                delay = 2;
            }
            case 226 -> {
                setGemCmd(findGem(p), ThreadLocalRandom.current().nextInt(3) == 0 ? 11
                        : ThreadLocalRandom.current().nextInt(2) == 0 ? 13 : 15);
                timelineSounds(p);
                Vars.setTemp("-rt", true);
                delay = 2;
            }
            case 232 -> {
                Bliss.restoreGem(p);
                soundPlayer(p, "block.amethyst_block.break", 20f, 2f);
                delay = 2;
            }
            default -> { }
        }
        later(delay, () -> timelinePhase(p, gem, i + 1, done));
    }

    private static void timelineSounds(Player p) {
        soundPlayer(p, "block.amethyst_block.break", 20f, 2f);
        soundPlayer(p, "entity.player.levelup", 1f, 1f);
    }

    /** Final gem-coloured burst + ritual completion using the freshly restored gem. */
    private static void completionPhase(Player p) {
        Location ped = pedestal();
        ItemStack restored = findGem(p);
        String gemName = restored != null ? Bliss.getGem(restored) : null;
        if (gemName != null) {
            NamedTextColor glow = switch (gemName) {
                case "strength" -> NamedTextColor.RED;
                case "fire" -> NamedTextColor.YELLOW;
                case "wealth" -> NamedTextColor.GREEN;
                case "speed" -> NamedTextColor.GOLD;
                case "puff" -> NamedTextColor.WHITE;
                case "astra" -> NamedTextColor.DARK_PURPLE;
                case "life" -> NamedTextColor.LIGHT_PURPLE;
                case "flux" -> NamedTextColor.AQUA;
                default -> null;
            };
            Color dust = switch (gemName) {
                case "strength" -> Color.fromRGB(241, 3, 3);
                case "fire" -> Color.fromRGB(254, 129, 32);
                case "wealth" -> Color.fromRGB(0, 166, 44);
                case "speed" -> Color.fromRGB(254, 253, 23);
                case "puff" -> Color.fromRGB(239, 239, 239);
                case "astra" -> Color.fromRGB(160, 31, 255);
                case "life" -> Color.fromRGB(255, 20, 147);
                case "flux" -> Color.fromRGB(94, 215, 255);
                default -> null;
            };
            if (glow != null) {
                for (Player viewer : Bukkit.getOnlinePlayers()) {
                    GlowingLib.setGlowing(p, viewer, glow);
                }
            }
            if (dust != null && p.getWorld() != null) {
                p.getWorld().spawnParticle(Particle.DUST, p.getLocation().clone().add(0, 1, 0),
                        350, 1.5, 1.5, 1.5, 0, new Particle.DustOptions(dust, 4f), true);
            }
        }

        if (ped != null) {
            p.teleport(ped.clone().add(0, 10, 0));
        }
        Vars.set("PedestalRevive", false);
        Vars.set("PedestalCount", 0);
        Vars.setTemp("-Reviving", false);
        Vars.set("PedestalBusy", false);
        Vars.setTemp("-armorStands." + p.getUniqueId(), false);

        if (ped != null && ped.getWorld() != null) {
            Location center = pedestalAbove() != null ? pedestalAbove() : ped;
            for (Entity ent : ped.getWorld().getNearbyEntities(pedestalBox(center, 10))) {
                if (ent instanceof Player other && !other.equals(p)) {
                    org.bukkit.util.Vector v = other.getLocation().toVector()
                            .subtract(ped.toVector());
                    other.setVelocity(other.getVelocity().clone()
                            .add(new org.bukkit.util.Vector(0, 1.5, 0)));
                    if (v.lengthSquared() > 1.0e-9) {
                        other.setVelocity(other.getVelocity()
                                .add(v.normalize().multiply(2.5)));
                    }
                }
            }
            p.teleport(ped.clone().add(0, 10, 0));
            stun(p, 4);
        }

        broadcast("&a" + p.getName() + " has successfully completed their Restoration ritual!");
        AdvancementsFeature.addProgress(p, "bliss/restoration", 1);
        soundPlayer(p, "entity.warden.sonic_boom", 2f, 1f);
        soundPlayer(p, "entity.ender_dragon.growl", 2f, 1f);
        soundPlayer(p, "block.bell.resonate", 2f, 1f);
        soundPlayer(p, "block.beacon.activate", 2f, 1f);
        soundPlayer(p, "entity.generic.explode", 2f, 1f);
        soundPlayer(p, "entity.wither.spawn", 0.5f, 0.5f);
        soundPlayer(p, "entity.experience_orb.pickup", 1f, 0.5f);
        setBlock(ped, Material.AIR);
        Vars.set("Beacon", false);

        later(20L, () -> {
            if (p.isOnline()) {
                msg(p, "&r&7The Prophet whispers to you: " + p.getName()
                        + "... yes... the fracture mended.");
                soundPlayer(p, "block.respawn_anchor.deplete", 2f, 1f);
                p.addPotionEffect(new PotionEffect(
                        PotionEffectType.SLOW_FALLING, 120, 0, false, false, false));
                p.setGravity(true);
                restoreCutsceneFlight(p);
            }
            AstraFeature.clearDisabled(p.getUniqueId());
            clearPedestalWeather(ped);
            Vars.set("RevivalLocked." + p.getName(), false);
            Vars.deleteTemp("-rt");
            activatePedestal(null, false);
        });
    }

    private static void finishWithoutGem(Player p, Location ped) {
        removePlayerShards(p);
        clearPedestalWeather(ped);
        p.setGravity(true);
        restoreCutsceneFlight(p);
        AstraFeature.clearDisabled(p.getUniqueId());
        if (ped != null) p.teleport(ped.clone().add(0, 2, 0));
        Vars.set("RevivalLocked." + p.getName(), false);
        Vars.deleteTemp("-rt");
        activatePedestal(null, false);
    }

    private static void cleanupAbortedCutscene(Player p) {
        if (p != null) {
            removePlayerShards(p);
            p.setGravity(true);
            restoreCutsceneFlight(p);
            AstraFeature.clearDisabled(p.getUniqueId());
            Vars.set("RevivalLocked." + p.getName(), false);
            Vars.setTemp("-armorStands." + p.getUniqueId(), false);
        }
        Vars.deleteTemp("-rt");
        Vars.set("PedestalBusy", false);
    }

    // ------------------------------------------------------------------
    // Shard display bookkeeping
    // ------------------------------------------------------------------

    private static void spawnShards(Player p) {
        Location gems = gemsLoc();
        if (gems == null || gems.getWorld() == null) return;
        String uuid = p.getUniqueId().toString();
        for (RevivalShardModels.Shard shard : RevivalShardModels.PLAN) {
            Location at = gems.clone().add(shard.x(), 0, shard.z());
            if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) continue;
            ItemDisplay display = null;
            try {
                display = (ItemDisplay) at.getWorld().spawnEntity(at, EntityType.ITEM_DISPLAY);
                display.setPersistent(false);
                display.addScoreboardTag(SHARD_TAG);
                ItemStack item = new ItemStack(Material.PRISMARINE_SHARD);
                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    Bliss.setCustomModelData(meta, shard.model());
                    item.setItemMeta(meta);
                }
                display.setItemStack(item);
                display.setGravity(false);
                display.setGlowing(true);
                display.setTransformation(new org.bukkit.util.Transformation(
                        new Vector3f(0, 0, 0), new AxisAngle4f(0, 0, 0, 1),
                        new Vector3f(1, 1, 1), new AxisAngle4f(0, 0, 0, 1)));
                Vars.setTemp("-" + shard.gem() + "Armor::" + uuid, display.getUniqueId().toString());
                if (shard.team() != null) {
                    List<Object> team = Vars.getTempList(shard.team() + "::*");
                    List<Object> next = team == null ? new ArrayList<>() : new ArrayList<>(team);
                    if (!next.contains(display.getUniqueId().toString())) next.add(display.getUniqueId().toString());
                    Vars.setTemp(shard.team() + "::*", next);
                }
            } catch (RuntimeException ex) {
                if (display != null) {
                    try { display.remove(); }
                    catch (RuntimeException cleanup) { ex.addSuppressed(cleanup); }
                }
                try { Vars.deleteTemp("-" + shard.gem() + "Armor::" + uuid); }
                catch (RuntimeException cleanup) { ex.addSuppressed(cleanup); }
                BlissMP instance = plugin();
                if (instance != null) instance.getLogger().warning("Revival shard " + shard.gem() + " failed: " + ex.getMessage());
            }
        }
    }

    private static void removePlayerShards(Player p) {
        if (p == null) return;
        for (String g : GEMS) {
            Entity shard = resolveShard(p, g);
            if (shard != null && shard.isValid()) {
                shard.remove();
            }
            Vars.deleteTemp("-" + g + "Armor::" + p.getUniqueId());
        }
    }

    private static Entity resolveShard(Player p, String gem) {
        Object v = Vars.getTemp("-" + gem + "Armor::" + p.getUniqueId());
        if (v instanceof String id) {
            try {
                return Bukkit.getEntity(UUID.fromString(id));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return null;
    }

    // ==================================================================
    // Feature wiring
    // ==================================================================

    @Override
    public String name() { return "revival"; }

    @Override
    public void enable(BlissMP p) {
        listener = new Handler();
        Bukkit.getPluginManager().registerEvents(listener, p);
        p.getCommands().register(new RestorationItemsCommand(),
                "restoraionitems", "restorationitems");
        p.getCommands().register(new PedestalCommand(), "pedestal");
        recoverStaleRitualState();
        startTimers();
    }

    @Override
    public void disable() {
        cancelRitualTasks();
        releaseLockedPlayers();
        PREV_ALLOW_FLIGHT.clear();
        Location ped = pedestal();
        killPedestalShards(ped);
        killRitualItems(ped);
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        stopTimers();
    }

    // ==================================================================
    // Event handler
    // ==================================================================

    static final class Handler implements Listener {

        @EventHandler
        public void onDrop(PlayerDropItemEvent e) {
            handleRitualDrop(e);
            handleEnergyDrop(e);
        }

        @EventHandler(ignoreCancelled = true)
        public void onPickup(EntityPickupItemEvent e) {
            if (!(e.getEntity() instanceof Player)) return;
            if (e.getItem().getScoreboardTags().contains(RITUAL_ITEM_TAG)) {
                e.setCancelled(true);
                return;
            }
            ItemStack it = e.getItem().getItemStack();
            if (isRepairKit(it) && boolVar("PedestalRepair")) {
                e.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.LOW)
        public void onInteract(PlayerInteractEvent e) {
            if (!handleBeaconInteract(e) && !handleBeaconPlaceInteract(e)) {
                handleDebrisInteract(e);
            }
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onBreak(BlockBreakEvent e) {
            handlePedestalBreak(e);
        }

        @EventHandler(ignoreCancelled = true)
        public void onBreakProtect(BlockBreakEvent e) {
            Location ped = pedestal();
            if (ped == null) return;
            if (!blockWithin(e.getBlock(), ped, 10)) return;
            if (PROTECTED.contains(e.getBlock().getType())) {
                e.setCancelled(true);
            }
        }

        @EventHandler(ignoreCancelled = true)
        public void onPlaceProtect(BlockPlaceEvent e) {
            Location ped = pedestal();
            if (ped == null) return;
            if (!blockWithin(e.getBlock(), ped, 10)) return;
            if (PROTECTED.contains(e.getBlock().getType())) {
                e.setCancelled(true);
            }
        }

        @EventHandler(ignoreCancelled = true)
        public void onPlace(BlockPlaceEvent e) {
            handleBeaconPlace(e);
            handleDebrisPlace(e);
        }

        @EventHandler(ignoreCancelled = true)
        public void onExplode(EntityExplodeEvent e) {
            Location ped = pedestal();
            if (ped == null || ped.getWorld() == null) return;
            Location loc = e.getLocation();
            if (!loc.getWorld().equals(ped.getWorld()) || loc.distance(ped) > 30) {
                return;
            }
            if (!shouldCancelPedestalExplosion(e.getEntity())) {
                // Keep Wind Charge knockback/wind-jump/burst intact; only clear affected
                // redstone blocks inside the immediate 10-block pedestal footprint.
                if (loc.distance(ped) <= 10) {
                    e.blockList().clear();
                }
                return;
            }
            e.setCancelled(true);
        }

        @EventHandler
        public void onSwap(PlayerSwapHandItemsEvent e) {
            if (Boolean.TRUE.equals(Vars.get("RevivalLocked." + e.getPlayer().getName()))) {
                e.setCancelled(true);
            }
        }

        @EventHandler
        public void onInvClick(InventoryClickEvent e) {
            if (e.getWhoClicked() instanceof Player p
                    && Boolean.TRUE.equals(Vars.get("RevivalLocked." + p.getName()))) {
                e.setCancelled(true);
            }
        }

        @EventHandler(ignoreCancelled = true)
        public void onMove(PlayerMoveEvent e) {
            if (e.getTo() == null) return;
            if (e.getFrom().getX() == e.getTo().getX()
                    && e.getFrom().getY() == e.getTo().getY()
                    && e.getFrom().getZ() == e.getTo().getZ()) {
                return;
            }
            handleMove(e);
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent e) {
            Player p = e.getPlayer();
            if (p.getName().equals(revivingPlayerName()) && boolVar("PedestalBusy")) {
                cleanupAbortedCutscene(p);
                clearPedestalWeather(pedestal());
                activatePedestal(null, false);
            } else if (Boolean.TRUE.equals(Vars.get("RevivalLocked." + p.getName()))) {
                p.setGravity(true);
                restoreCutsceneFlight(p);
                AstraFeature.clearDisabled(p.getUniqueId());
                Vars.set("RevivalLocked." + p.getName(), false);
            } else if (PREV_ALLOW_FLIGHT.containsKey(p.getUniqueId())) {
                restoreCutsceneFlight(p);
            }
        }

        @EventHandler
        public void onJoin(PlayerJoinEvent e) {
            Player p = e.getPlayer();
            if (!boolVar("PedestalBusy") && Boolean.TRUE.equals(Vars.get("RevivalLocked." + p.getName()))) {
                p.setGravity(true);
                restoreCutsceneFlight(p);
                AstraFeature.clearDisabled(p.getUniqueId());
                Vars.set("RevivalLocked." + p.getName(), false);
            }
        }
    }
}
