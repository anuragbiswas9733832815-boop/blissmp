package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.integrations.DiscordWebhook;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.GlowingLib;
import com.blissmp.utils.Text;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Events and Lore/revival.sk} — restoration/repair pedestal
 * rituals: tomb drops, energy deposits, break-durability protection, and the
 * full revival cutscene (orbiting gem displays, energy timeline, glow updates).
 *
 * <p>The {@code /pedestal set|activate|deactivate} layout itself already lives in
 * {@code BlissCommands} (shared with bliss.sk); this feature registers the
 * direct {@code /pedestal} and {@code /Restoraionitems} commands from
 * revival.sk and owns every ritual event. Shared Vars keys ({@code PedestalLoc},
 * {@code Beacon}, {@code Debris}, {@code {-Reviving}}, {@code {-attempts::*}},
 * {@code RevivalLocked.<name>}) keep their Skript names exactly.</p>
 */
public class RevivalFeature implements Feature {
    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------
    private static BlissMP plugin() {
        return BlissMP.getPlugin(BlissMP.class);
    }

    private static void later(long ticks, Runnable r) {
        if (ticks <= 0) {
            r.run();
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin(), r, ticks);
    }

    private static void broadcast(String s) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(Text.mm(s));
        }
    }

    private static void msg(Player p, String s) {
        p.sendMessage(Text.mm(s));
    }

    private static void soundAll(String key, float vol, float pitch) {
        Sound snd = Sound.sound(Bliss.soundKey(key), Sound.Source.MASTER, vol, pitch);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(snd);
        }
    }

    private static void soundAt(Location l, String key, float vol, float pitch) {
        World w = l.getWorld();
        if (w == null) return;
        w.playSound(Sound.sound(Bliss.soundKey(key), Sound.Source.MASTER, vol, pitch),
                l.getX(), l.getY(), l.getZ());
    }

    private static void soundPlayer(Player p, String key, float vol, float pitch) {
        p.playSound(Sound.sound(Bliss.soundKey(key), Sound.Source.MASTER, vol, pitch));
    }

    private static void console(String cmd) {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    private static Location pedestal() {
        return Vars.getLocation("PedestalLoc");
    }

    private static org.bukkit.util.BoundingBox pedestalBox(Location c, double r) {
        return new org.bukkit.util.BoundingBox(
                c.getX() - r, c.getY() - r, c.getZ() - r,
                c.getX() + r, c.getY() + r, c.getZ() + r);
    }

    private static Location debrisLoc() {
        return Vars.getLocation("DebrisLoc");
    }

    private static boolean boolVar(String key) {
        return Boolean.TRUE.equals(Vars.get(key));
    }

    private static int intVar(String key) {
        return Vars.getInt(key, 0);
    }

    /** {@code player is within n blocks around loc}. */
    private static boolean within(Player p, Location l, double r) {
        if (l == null || !p.getWorld().equals(l.getWorld())) return false;
        return p.getLocation().distance(l) <= r;
    }

    private static boolean blockWithin(Block b, Location l, double r) {
        if (l == null || !b.getWorld().equals(l.getWorld())) return false;
        return b.getLocation().add(0.5, 0.5, 0.5).distance(l) <= r;
    }

    private static void strikeEffect(Location l) {
        World w = l.getWorld();
        if (w != null) w.strikeLightningEffect(l);
    }

    private static void setBlock(Location l, Material m) {
        if (l == null) return;
        l.getBlock().setType(m);
    }

    private static void setBlockData(Location l, String data) {
        if (l == null) return;
        try {
            l.getBlock().setBlockData(Bukkit.createBlockData(data));
        } catch (IllegalArgumentException ignored) {
        }
    }

    private static void dropItem(Location l, ItemStack it, int count) {
        if (l == null || l.getWorld() == null || it == null) return;
        ItemStack c = it.clone();
        c.setAmount(count);
        l.getWorld().dropItemNaturally(l, c);
    }

    private static ItemStack template(String key) {
        Object v = Vars.getTemp(key);
        return v instanceof ItemStack it ? it.clone() : null;
    }

    /** First gem in the player's inventory, or null. */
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
        ItemMeta im = it.getItemMeta();
        if (im == null || !im.hasCustomModelData()) return -1;
        return im.getCustomModelData();
    }

    private static void setGemCmd(ItemStack it, int cmd) {
        if (it == null) return;
        ItemMeta im = it.getItemMeta();
        if (im == null) return;
        im.setCustomModelData(cmd);
        it.setItemMeta(im);
    }

    /** Skript {@code {Gems}} — 4 blocks below the pedestal (only revival.sk uses it). */
    private static Location gemsLoc() {
        Location p = pedestal();
        return p == null ? null : p.clone().subtract(0, 4, 0);
    }

    // ------------------------------------------------------------------
    // Webhook pings (revival.sk: revivalPing / repairlPing — footer, author
    // and fields are unset locals in the source, so they are omitted)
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
    // Commands
    // ------------------------------------------------------------------
    /** {@code /Restoraionitems <text>} — revival.sk:3. */
    public static class RestorationItemsCommand
            implements com.blissmp.commands.CommandManager.CommandHandler {
        @Override public boolean execute(CommandSender s, String label, String[] args) {
            if (!(s instanceof Player p) || args.length == 0) return true;
            String key = switch (args[0]) {
                case "RestoraionTomb0" -> "Bliss.Revive.0";
                case "RestoraionTomb1" -> "Bliss.Revive.1";
                case "RestoraionTomb2" -> "Bliss.Revive.2";
                case "RestoraionTomb3" -> "Bliss.Revive.3";
                case "Repairkit" -> "Bliss.Repair.4";
                case "GemFragment" -> "Bliss.Fragment";
                default -> null;
            };
            if (key == null) return true;
            ItemStack t = template(key);
            if (t != null) p.getInventory().addItem(t);
            return true;
        }

        @Override public List<String> tabComplete(CommandSender s, String label, String[] args) {
            if (args.length == 1) {
                return List.of("RestoraionTomb0", "RestoraionTomb1", "RestoraionTomb2",
                        "RestoraionTomb3", "Repairkit", "GemFragment");
            }
            return List.of();
        }
    }

    /**
     * {@code /pedestal <set|activate|deactivate>} — revival.sk:44. The layout
     * logic lives in {@code BlissCommands} (shared with bliss.sk); this adds the
     * state resets revival.sk performs beyond that shared implementation.
     */
    public static class PedestalCommand
            implements com.blissmp.commands.CommandManager.CommandHandler {
        @Override public boolean execute(CommandSender s, String label, String[] args) {
            if (!(s instanceof Player p)) return true;
            if (args.length == 0) {
                msg(p, "&cUse activate/deactivate/set");
                return true;
            }
            String a = args[0].toLowerCase(Locale.ROOT);
            switch (a) {
                case "set" -> console("bliss pedestal set");
                case "activate" -> {
                    console("bliss pedestal activate");
                    Vars.set("PedestalBusy", false);
                    Vars.setTemp("-Reviving", false);
                    for (Player pl : Bukkit.getOnlinePlayers()) {
                        Vars.set("RevivalLocked." + pl.getName(), false);
                        Vars.setTemp("-attempts." + pl.getUniqueId(), 0);
                    }
                }
                case "deactivate" -> {
                    console("bliss pedestal deactivate");
                    Vars.setTemp("-Reviving", false);
                    console("weather clear");
                    for (Player pl : Bukkit.getOnlinePlayers()) {
                        Vars.setTemp("-attempts." + pl.getUniqueId(), 0);
                    }
                }
                default -> msg(p, "&cUse activate/deactivate/set");
            }
            return true;
        }

        @Override public List<String> tabComplete(CommandSender s, String label, String[] args) {
            if (args.length == 1) return List.of("set", "activate", "deactivate");
            return List.of();
        }
    }

    // ==================================================================
    // Ritual: tomb / repair-kit drops (revival.sk:155)
    // ==================================================================
    private static void handleRitualDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        ItemStack it = e.getItemDrop().getItemStack();
        Location ped = pedestal();
        if (ped == null || !within(p, ped, 3)) return;

        int attempts = -1;
        for (int tier = 3; tier >= 1; tier--) {
            ItemStack t = template("Bliss.Revive." + tier);
            if (t != null && it.isSimilar(t)) {
                attempts = tier;
                break;
            }
        }
        ItemStack repairKit = template("Bliss.Repair.4");
        boolean isRepair = repairKit != null && it.isSimilar(repairKit);
        if (attempts < 0 && !isRepair) return;

        if (!boolVar("Beacon")) {
            msg(p, "&4You Must Place Beacon First");
            return;
        }
        if (!boolVar("Debris")) {
            msg(p, "&4You Must Place Ancient Debris First");
            return;
        }

        if (!isRepair) {
            // ---- Restoration tomb (tiers 3/2/1 — tier 0 has no drop branch)
            Vars.setTemp("-attempts." + p.getUniqueId(), attempts);
            if (!boolVar("PedestalActive")) return;
            ItemStack gem = null;
            for (ItemStack g : p.getInventory().getContents()) {
                Integer en = itemEnergy(g);
                if (g != null && Bliss.isGem(g) && en != null && en == 0) {
                    gem = g;
                    break; // Skript would repeat per gem; first match is the ritual
                }
            }
            if (gem == null || boolVar("PedestalRepair")) return;
            Vars.set("PedestalActive", true);
            Vars.setTemp("-Reviving", p.getName());
            Vars.set("PedestalRevive", true);
            Vars.set("PedestalRepair", false);
            final Item dropped = e.getItemDrop();
            later(20L, () -> {
                Vars.set("PedestalDura", 3);
                if (dropped.isValid()) dropped.remove();
                soundAll("block.beacon.activate", 30f, 1f);
                broadcast("&d" + p.getName() + " has started a restoration ritual!");
                revivalPing(p);
            });
            return;
        }

        // ---- Repair kit
        if (!Boolean.FALSE.equals(Vars.getTemp("-Reviving"))) return;
        if (!boolVar("PedestalActive")) return;
        Vars.set("PedestalRepair", true);
        ItemStack gem = null;
        for (ItemStack g : p.getInventory().getContents()) {
            Integer en = itemEnergy(g);
            if (g != null && Bliss.isGem(g) && en != null && en != 0) {
                gem = g;
                break;
            }
        }
        if (gem == null) return;
        Vars.setTemp("-Reviving", false);
        final Item dropped = e.getItemDrop();
        later(20L, () -> {
            Vars.set("PedestalDura", 5);
            soundAll("block.beacon.activate", 30f, 1f);
            broadcast("&d" + p.getName() + " has started a repair ritual!");
            repairPing(p);
            repairLoop(p, dropped, 1, new int[]{0});
        });
    }

    /**
     * {@code loop 10 times: wait 10 seconds; heal gems within 7 blocks} —
     * each iteration is one 10-second scheduler step; {@code {_en}} accumulates
     * across iterations exactly as the Skript local did.
     */
    private static void repairLoop(Player starter, Item dropped, int iteration, int[] en) {
        if (iteration > 10) {
            console("pedestal activate");
            if (dropped != null && dropped.isValid()) dropped.remove();
            return;
        }
        if (!boolVar("PedestalRepair")) return; // Skript: stop
        later(200L, () -> {
            if (!boolVar("PedestalRepair")) return;
            Location ped = pedestal();
            if (ped != null) {
                for (Player pl : ped.getWorld().getNearbyPlayers(ped, 7)) {
                    for (ItemStack g : pl.getInventory().getContents()) {
                        Integer e = itemEnergy(g);
                        if (e == null || e <= 0) continue;
                        if (e >= 5) {
                            return; // Skript: stop — aborts the whole repair
                        }
                        en[0]++;
                        Bliss.addEnergy(pl, en[0]);
                        // Skript reads the loop item after AddEnergy; the pre-add
                        // energy is what the (now replaced) stack reported.
                        int energy = e;
                        String energyMsg = switch (energy) {
                            case 5 -> "<##57FFC7>Pristine";
                            case 4 -> "<##57FF8F>Scratched";
                            case 3 -> "<##7958DB>Cracked";
                            case 2 -> "<##FFC929>Damaged";
                            case 1 -> "<##FF1111>Ruined";
                            default -> "";
                        };
                        if (energy != 5) {
                            broadcast("<##FFD773>Healed " + pl.getName()
                                    + "'s gem. They are not at " + energyMsg);
                            soundAll("minecraft:ui.toast.challenge_complete", 1f, 1f);
                        } else {
                            // Unreachable while energy < 5; kept for fidelity.
                            if (!replenished(en)) {
                                AdvancementsFeature.addProgress(pl, "bliss/repair", 1);
                                broadcast("<##FFD773>Replenished " + pl.getName()
                                        + "'s gem. They are not at " + energyMsg);
                                setReplenished(en);
                                soundAll("minecraft:ui.toast.challenge_complete", 1f, 1f);
                            }
                        }
                    }
                }
            }
            repairLoop(starter, dropped, iteration + 1, en);
        });
    }

    // replenished flag piggybacks on en[1]
    private static boolean replenished(int[] en) {
        return en.length > 1 && en[1] == 1;
    }

    private static void setReplenished(int[] en) {
        if (en.length > 1) en[1] = 1;
    }

    // ==================================================================
    // Nautilus energy deposit (revival.sk:627)
    // ==================================================================
    private static void handleEnergyDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        ItemStack it = e.getItemDrop().getItemStack();
        if (it.getType() != Material.NAUTILUS_SHELL) return;
        ItemMeta im = it.getItemMeta();
        if (im == null || !im.hasCustomModelData() || im.getCustomModelData() != 300) return;
        if (!boolVar("Beacon") || !boolVar("Debris") || boolVar("PedestalRepair")) return;
        Location ped = pedestal();
        if (ped == null || !within(p, ped, 3)) return;
        if (intVar("PedestalTimer") != 0) return;

        console("weather thunder 200s");
        soundAt(ped, "block.beacon.ambient", 40f, 1.6f);
        int count = intVar("PedestalCount");
        final Item dropped = e.getItemDrop();
        if (count == 4) {
            Object reviving = Vars.getTemp("-Reviving");
            if (Boolean.FALSE.equals(reviving)) return;
            console("weather set thunder 200s");
            later(20L, () -> {
                if (dropped.isValid()) dropped.remove();
                soundAt(ped, "item.axe.scrape", 10f, 0.5f);
                soundAt(ped, "block.amethyst_block.break", 20f, 1.2f);
                console("weather set thunder 100");
                // loop 3 times: strike, wait 1 tick
                strikeLoop(ped, 1, 3, () -> {
                    Vars.set("PedestalCount", 5);
                    for (Player pl : ped.getWorld().getNearbyPlayers(ped, 8)) {
                        msg(pl, "<##FFD773>Energy deposit requirement has been fulfilled!");
                        msg(pl, "<##96FFD9>Please stand on the pedestal center!");
                    }
                });
            });
            return;
        }
        if (count < 0 || count > 3) return;
        // counts 3, 2, 1, 0 share one shape
        later(20L, () -> {
            if (dropped.isValid()) dropped.remove();
            soundAt(ped, "item.axe.scrape", 10f, 0.5f);
            soundAt(ped, "block.amethyst_block.break", 20f, 1.2f);
            later(1L, () -> {
                Vars.set("PedestalCount", count + 1);
                Vars.set("PedestalTimer", 5);
                for (Player pl : ped.getWorld().getNearbyPlayers(ped, 8)) {
                    // loop 3 times: strikes then messages, per player
                    strikeLoop(ped, 1, 3, () -> {
                        msg(pl, "<##96FFD9>" + (count + 1) + "/5 energy deposited!");
                        msg(pl, "&cPlease wait for pedestal cooldown...");
                        if (count == 0) {
                            console("weather set thunder 20s");
                        }
                    });
                }
            });
        });
    }

    private static void strikeLoop(Location ped, int i, int total, Runnable done) {
        Location loc = randomStrikeLoc(ped);
        strikeEffect(loc);
        if (i >= total) {
            done.run();
            return;
        }
        later(1L, () -> strikeLoop(ped, i + 1, total, done));
    }

    /** Skript's four random offsets (left/right/infront/behind) — one is picked. */
    private static Location randomStrikeLoc(Location ped) {
        int r1 = ThreadLocalRandom.current().nextInt(7, 16);
        int r2 = ThreadLocalRandom.current().nextInt(7, 16);
        int r3 = ThreadLocalRandom.current().nextInt(7, 16);
        int r4 = ThreadLocalRandom.current().nextInt(7, 16);
        Location loc1 = offsetLoc(ped, r2, r4, true);   // left + infront
        Location loc2 = offsetLoc(ped, r1, r3, false);  // right + behind
        Location loc3 = offsetLoc(ped, r1, r4, false);  // right + infront
        Location loc4 = offsetLoc(ped, r2, r3, true);   // left + behind
        return switch (ThreadLocalRandom.current().nextInt(4)) {
            case 0 -> loc1;
            case 1 -> loc2;
            case 2 -> loc3;
            default -> loc4;
        };
    }

    /** Skript's left/right/infront/behind are relative to the location's facing. */
    private static Location offsetLoc(Location ped, int side, int ahead, boolean left) {
        Location l = ped.clone();
        double yaw = Math.toRadians(l.getYaw());
        // forward = (−sin yaw, cos yaw) in MC; right = (cos yaw, sin yaw)
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double rx = Math.cos(yaw);
        double rz = Math.sin(yaw);
        double s = left ? -side : side;
        l.add(rx * s + fx * ahead, 0, rz * s + fz * ahead);
        return l;
    }

    // ==================================================================
    // Break protection (revival.sk:444, 545)
    // ==================================================================
    private static final Set<Material> PROTECTED = Set.of(
            Material.GOLD_BLOCK, Material.GILDED_BLACKSTONE, Material.RAW_GOLD_BLOCK,
            Material.CHERRY_STAIRS, Material.CHERRY_LOG, Material.CHERRY_PLANKS,
            Material.STRIPPED_CHERRY_LOG, Material.QUARTZ_BRICKS,
            Material.SMOOTH_QUARTZ_STAIRS, Material.BLACKSTONE,
            Material.NETHERITE_BLOCK, Material.BASALT, Material.POLISHED_BASALT,
            Material.POLISHED_DEEPSLATE, Material.DEEPSLATE_TILES,
            Material.POLISHED_BLACKSTONE_BRICKS, Material.BLACKSTONE_STAIRS,
            Material.REINFORCED_DEEPSLATE, Material.DEEPSLATE_BRICKS,
            Material.DEEPSLATE_TILE_SLAB, Material.DEEPSLATE_TILE_STAIRS);

    private static void handlePedestalBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Location ped = pedestal();
        Location deb = debrisLoc();

        if (blockWithin(b, ped, 0.8)) {
            if (!boolVar("PedestalRepair") && b.getType() == Material.BEACON) {
                if (boolVar("PedestalActive") && p.getGameMode() != org.bukkit.GameMode.CREATIVE) {
                    int dura = intVar("PedestalDura");
                    if (dura > 1) {
                        if (intVar("PedestalBreakTimer") == 0) {
                            e.setCancelled(true);
                            Vars.set("PedestalBreakTimer", 1);
                            Vars.set("PedestalDura", dura - 1);
                            broadcast("&cPedestal break attempt, durability is " + (dura - 1));
                        } else {
                            msg(p, "&cPedestal break cooldown! " + intVar("PedestalBreakTimer")
                                    + " &a Seconds");
                            e.setCancelled(true);
                        }
                    } else {
                        breakInterruption(p, false);
                    }
                } else {
                    e.setCancelled(true);
                }
            } else if (boolVar("PedestalRepair") && b.getType() == Material.BEACON) {
                if (boolVar("PedestalActive") && p.getGameMode() != org.bukkit.GameMode.CREATIVE) {
                    int dura = intVar("PedestalDura");
                    if (dura > 1) {
                        if (intVar("PedestalBreakTimer") == 0) {
                            e.setCancelled(true);
                            Vars.set("PedestalBreakTimer", 1);
                            Vars.set("PedestalDura", dura - 1);
                            broadcast("&cPedestal break attempt, durability is " + (dura - 1));
                        } else {
                            msg(p, "&cPedestal break cooldown! " + intVar("PedestalBreakTimer")
                                    + " &a Seconds");
                            e.setCancelled(true);
                        }
                    } else {
                        breakInterruption(p, true);
                    }
                } else {
                    e.setCancelled(true);
                }
            }
        }

        if (blockWithin(b, deb, 0.8) && b.getType() == Material.ANCIENT_DEBRIS) {
            if (boolVar("Debris") && boolVar("PedestalActive")
                    && p.getGameMode() != org.bukkit.GameMode.CREATIVE) {
                int dura = intVar("PedestalDura");
                if (dura > 1) {
                    if (intVar("PedestalBreakTimer") == 0) {
                        e.setCancelled(true);
                        Vars.set("PedestalBreakTimer", 1);
                        Vars.set("PedestalDura", dura - 1);
                        broadcast("&cPedestal break attempt, durability is " + (dura - 1));
                    } else {
                        msg(p, "&cPedestal break cooldown! " + intVar("PedestalBreakTimer")
                                + " &a Seconds");
                        e.setCancelled(true);
                    }
                } else {
                    debrisInterruption(p);
                }
            } else {
                e.setCancelled(true);
            }
        }
    }

    /** Beacon break with durability exhausted. */
    private static void breakInterruption(Player p, boolean repairPath) {
        Location ped = pedestal();
        Vars.set("Beacon", false);
        Object reviving = Vars.getTemp("-Reviving");
        boolean revivingSet = reviving != null && !Boolean.FALSE.equals(reviving);
        String revivingName = reviving instanceof String s ? s : "";
        if (repairPath ? boolVar("PedestalRepair") : revivingSet) {
            if (repairPath) {
                Object repair = Vars.get("Repair");
                broadcast("&cPedestal was broken! " + (repair instanceof String r ? r : repair)
                        + "'s Restoraion Ritual was interrupted");
            } else {
                broadcast("&cPedestal was broken! " + revivingName
                        + "'s Restoraion Ritual was interrupted");
            }
            soundAll("block.beacon.deactivate", 2f, 0.5f);
            Vars.set("PedestalActive", true);
            Vars.set("PedestalRevive", false);
            Vars.set("PedestalTimer", 0);
            Vars.set("PedestalBreakTimer", 0);
            Vars.set("PedestalDura", 0);
            later(10L, () -> {
                dropEnergyItems(ped, revivingName);
                killEndCrystals(ped);
                later(20L, () -> {
                    if (!repairPath) {
                        dropNextTomb(ped, revivingName);
                    }
                    console("weather clear");
                    Vars.set("PedestalCount", 0);
                    Vars.setTemp("-Reviving", false);
                    if (repairPath) Vars.set("PedestalRepair", false);
                    console("pedestal activate");
                });
            });
        } else {
            broadcast("&cPedestal was broken!");
            soundAll("block.beacon.deactivate", 2f, 0.5f);
            Vars.set("PedestalActive", true);
            Vars.set("PedestalRevive", false);
            Vars.set("PedestalCount", 0);
            Vars.set("PedestalTimer", 0);
            Vars.set("PedestalBreakTimer", 0);
            Vars.set("PedestalDura", 0);
            Vars.setTemp("-Reviving", false);
            for (Player pl : Bukkit.getOnlinePlayers()) {
                Vars.setTemp("-attempts." + pl.getUniqueId(), 0);
            }
            console("pedestal activate");
            dropItem(ped, new ItemStack(Material.BEACON), 1);
            killEndCrystals(ped);
        }
    }

    /** Ancient-debris break with durability exhausted. */
    private static void debrisInterruption(Player p) {
        Location ped = pedestal();
        Vars.set("Debris", false);
        if (boolVar("PedestalRepair")) {
            Object repair = Vars.get("Repair");
            broadcast("&cPedestal was broken! " + (repair instanceof String r ? r : repair)
                    + "'s Restoraion Ritual was interrupted");
            soundAll("block.beacon.deactivate", 2f, 0.5f);
            Vars.set("PedestalActive", true);
            Vars.set("PedestalRevive", false);
            Vars.set("PedestalTimer", 0);
            Vars.set("PedestalBreakTimer", 0);
            Vars.set("PedestalDura", 0);
            later(10L, () -> {
                dropEnergyItems(ped, "");
                killEndCrystals(ped);
                later(20L, () -> {
                    console("weather clear");
                    Vars.set("PedestalCount", 0);
                    Vars.setTemp("-Reviving", false);
                    Vars.set("PedestalRepair", false);
                    console("pedestal activate");
                });
            });
        } else {
            broadcast("&cPedestal was broken!");
            soundAll("block.beacon.deactivate", 2f, 0.5f);
            Vars.set("PedestalActive", true);
            Vars.set("PedestalRevive", false);
            Vars.set("PedestalCount", 0);
            Vars.set("PedestalTimer", 0);
            Vars.set("PedestalBreakTimer", 0);
            Vars.set("PedestalDura", 0);
            Vars.setTemp("-Reviving", false);
            if (boolVar("Beacon")) {
                dropItem(ped, new ItemStack(Material.BEACON), 1);
            }
            later(20L, () -> {
                console("pedestal activate");
                killEndCrystals(ped);
            });
        }
    }

    private static void dropEnergyItems(Location ped, String revivingName) {
        int count = intVar("PedestalCount");
        if (count <= 0 || ped == null) return;
        ItemStack energy = template("-energyitem::" + revivingName + "::60");
        if (energy != null) dropItem(ped, energy, count);
    }

    private static void dropNextTomb(Location ped, String revivingName) {
        if (ped == null) return;
        UUID uuid;
        try {
            // attempts are keyed by the reviving player's uuid — resolve by name
            uuid = null;
            for (Player pl : Bukkit.getOnlinePlayers()) {
                if (pl.getName().equals(revivingName)) {
                    uuid = pl.getUniqueId();
                    break;
                }
            }
        } catch (Exception ex) {
            uuid = null;
        }
        int attempts = uuid != null ? Vars.getTempInt("-attempts." + uuid, 0) : 0;
        if (attempts == 3) {
            dropItem(ped, template("Bliss.Revive.2"), 1);
        } else if (attempts == 2) {
            dropItem(ped, template("Bliss.Revive.1"), 1);
        } else if (attempts == 1) {
            dropItem(ped, template("Bliss.Revive.0"), 1);
        }
        if (uuid != null) Vars.deleteTemp("-attempts." + uuid);
    }

    private static void killEndCrystals(Location ped) {
        if (ped == null || ped.getWorld() == null) return;
        for (Entity ent : ped.getWorld().getNearbyEntities(pedestalBox(ped, 500))) {
            if (ent.getType() == EntityType.END_CRYSTAL) ent.remove();
        }
    }

    // ==================================================================
    // Beacon / debris placement (revival.sk:575)
    // ==================================================================
    private static void handleBeaconPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Location ped = pedestal();
        if (ped == null || !blockWithin(b, ped, 0.8)) return;
        ItemStack hand = e.getItemInHand();
        if (hand != null && hand.getType() == Material.ANCIENT_DEBRIS) return;
        if (b.getType() != Material.BEACON) return;
        if (!boolVar("Debris")) {
            e.setCancelled(true);
            msg(p, "&4Place Ancient Debris First");
            return;
        }
        if (boolVar("Beacon")) {
            e.setCancelled(true);
            return;
        }
        if (!boolVar("PedestalActive")) {
            e.setCancelled(true);
            return;
        }
        soundAt(ped, "block.beacon.power_select", 5f, 2f);
        Vars.set("PedestalDura", 0);
        later(10L, () -> {
            Vars.set("Beacon", true);
            summonCrystal(ped.getX(), ped, p.getUniqueId());
        });
    }

    private static void handleDebrisPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Location deb = debrisLoc();
        if (deb == null || !blockWithin(b, deb, 0.8)) return;
        if (b.getType() == Material.ANCIENT_DEBRIS) {
            if (boolVar("Debris")) {
                e.setCancelled(true);
                return;
            }
            if (!boolVar("PedestalActive")) {
                e.setCancelled(true);
                return;
            }
            soundAt(deb, "block.beacon.power_select", 5f, 2f);
            Vars.set("PedestalDura", 0);
            Location blockLoc = b.getLocation().add(0.5, 0, 0.5);
            later(10L, () -> {
                Vars.set("Debris", true);
                summonCrystalAt(blockLoc, p.getUniqueId());
            });
        } else {
            msg(p, "&cYou Need A &7 Ancient debris &fDummy!");
        }
    }

    private static void summonCrystal(double x, Location beamTo, UUID tag) {
        summonCrystalAt(new Location(beamTo.getWorld(), x, 0, beamTo.getZ()), tag, beamTo);
    }

    private static void summonCrystalAt(Location at, UUID tag) {
        summonCrystalAt(at, tag, at);
    }

    private static void summonCrystalAt(Location at, UUID tag, Location beam) {
        String cmd = String.format(Locale.ROOT,
                "summon minecraft:end_crystal %.0f 319 %.0f "
                        + "{BeamTarget:{X:%d, Y:%d, Z:%d}, Tags:\"RestorationTag%s\"}",
                at.getX(), at.getZ(),
                (int) Math.floor(beam.getX()), (int) Math.floor(beam.getY()),
                (int) Math.floor(beam.getZ()), tag);
        console(cmd);
    }

    // ==================================================================
    // Timers (revival.sk:140, 616, 987)
    // ==================================================================
    private static final List<BukkitTask> TIMER_TASKS = new ArrayList<>();
    private Listener listener;

    private static void startTimers() {
        stopTimers();
        // every 7 seconds — placeholder glass while the pit is open
        TIMER_TASKS.add(new BukkitRunnable() {
            @Override public void run() {
                if (!boolVar("Debris") && !boolVar("Beacon")) {
                    setBlock(debrisLoc(), Material.BLACK_STAINED_GLASS);
                }
            }
        }.runTaskTimer(plugin(), 140L, 140L));

        // every 1 second — cooldown counters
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
        }.runTaskTimer(plugin(), 20L, 20L));

        // every 5 seconds — ambient strikes while charging
        TIMER_TASKS.add(new BukkitRunnable() {
            @Override public void run() {
                Location ped = pedestal();
                if (ped == null || intVar("PedestalCount") <= 0) return;
                ambientStrikes(ped, 1);
            }
        }.runTaskTimer(plugin(), 100L, 100L));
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
        later(1L, () -> ambientStrikes(ped, i + 1));
    }

    private static void drawDustSmoke(Location at) {
        if (at.getWorld() == null) return;
        at.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at, 3,
                0.8, 0.5, 0.6, 0);
    }

    /**
     * {@code loop 5 times} cluster puffs — the source computes random cluster
     * offsets but always draws 2 blocks above the pedestal (Skript quirk kept).
     */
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
    // Glow update (revival.sk: GlowUpdateRevival)
    // ==================================================================
    private static void glowUpdateRevival(Player p) {
        Object rt = Vars.getTemp("-rt");
        Object reviving = Vars.getTemp("-Reviving");
        if (rt != null && p.getName().equals(reviving)) {
            ChatColor color = null;
            for (ItemStack it : p.getInventory().getContents()) {
                if (it == null || !Bliss.isGem(it)) continue;
                int cmd = gemCmd(it);
                color = switch (cmd) {
                    case 1 -> ChatColor.YELLOW;
                    case 3 -> ChatColor.LIGHT_PURPLE;
                    case 5 -> ChatColor.WHITE;
                    case 7 -> ChatColor.GOLD;
                    case 9 -> ChatColor.RED;
                    case 11 -> ChatColor.GREEN;
                    case 13 -> ChatColor.DARK_PURPLE;
                    case 15 -> ChatColor.AQUA;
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

    // ==================================================================
    // Stun (ported from Gems/flux.sk — that file's own port comes later)
    // ==================================================================
    private static void stun(Entity entity, double seconds) {
        Location loc = entity.getLocation().clone();
        long total = (long) (seconds * 20);
        final long[] i = {0};
        new BukkitRunnable() {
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
        }.runTaskTimer(plugin(), 1L, 1L);
    }

    // ==================================================================
    // The revival cutscene (revival.sk: on player move)
    // ==================================================================
    private static void handleMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (e.getTo() == null) return;
        Object reviving = Vars.getTemp("-Reviving");
        if (!p.getName().equals(reviving)) return;
        Vars.setTemp("-rt", true);
        if (intVar("PedestalCount") != 5) return;
        if (boolVar("PedestalBusy")) return;
        Location ped1 = Vars.getLocation("PedestalLoc1");
        if (!within(p, ped1, 1.5)) return;
        startCutscene(p);
    }

    private static void startCutscene(Player p) {
        Location ped = pedestal();
        Location ped1 = Vars.getLocation("PedestalLoc1");
        Location gems = gemsLoc();
        if (ped == null || ped1 == null || gems == null) return;
        Vars.set("PedestalBusy", true);
        Vars.set("RevivalLocked." + p.getName(), true);
        Vars.set("Rolling", false);
        p.setGravity(false);
        Vars.setTemp("-Disabled::" + p.getUniqueId(), 15);
        Bliss.setTier(p, 1);

        // ---- spawn the eight orbiting gem displays
        spawnShards(p);

        later(20L, () -> risePhase(p, ped, 1));
    }

    private static void risePhase(Player p, Location ped, int i) {
        if (i > 60) {
            holdPhase(p, ped, 1);
            return;
        }
        for (String gem : GEMS) {
            Entity shard = resolveShard(p, gem);
            if (shard != null) {
                shard.teleport(shard.getLocation().add(0, 0.08, 0));
            }
        }
        p.teleport(ped.clone().add(0, 1, 0));
        later(1L, () -> risePhase(p, ped, i + 1));
    }

    private static void holdPhase(Player p, Location ped, int i) {
        if (i > 10) {
            ItemStack gem = findGem(p);
            if (gem == null) {
                finishWithoutGem(p, ped);
                return;
            }
            outerPhase(p, gem, 1);
            return;
        }
        p.teleport(ped.clone().add(0, 1, 0));
        later(10L, () -> holdPhase(p, ped, i + 1));
    }

    private static final List<String> GEMS = List.of(
            "life", "puff", "speed", "strength", "flux", "astra", "wealth", "fire");

    private static final double[] SPACING = {0, 3, 5, 7, 9, 11, -3, -5};
    private static final double[] DECAY = {0.00677, 0.00667, 0.00667, 0.00667,
            0.00667, 0.00667, 0.00667, 0.00667};

    /** {@code loop 25 times: 8 gem circles + wait 3.5s + 238-step timeline}. */
    private static void outerPhase(Player p, ItemStack gem, int outer) {
        if (outer > 25) {
            completionPhase(p, gem);
            return;
        }
        circleChain(p, 0, outer, () -> {
            later(70L, () -> timelinePhase(p, gem, 1, () -> outerPhase(p, gem, outer + 1)));
        });
    }

    /** Runs the eight gem circles sequentially (each 1500 steps, 4 per tick). */
    private static void circleChain(Player p, int idx, int outer, Runnable done) {
        if (idx >= GEMS.size()) {
            done.run();
            return;
        }
        gemsCircle(p, GEMS.get(idx), 7, SPACING[idx], DECAY[idx], outer,
                () -> circleChain(p, idx + 1, outer, done));
    }

    /**
     * {@code function <gem>gemsCircle(s, p)} — 1500 iterations, waiting one tick
     * every 4th step. {@code loop-value-2} is the caller's 25-loop value (the
     * angle advances once per outer iteration).
     */
    private static void gemsCircle(Player p, String gem, double s, double spacing,
                                   double decay, int outerVal, Runnable done) {
        double circumference = 2 * Math.PI * s;
        double numarm = spacing == 0 ? 0 : Math.floor(circumference / spacing);
        final double[] radius = {s};
        final int[] iter = {0};
        new BukkitRunnable() {
            @Override public void run() {
                for (int k = 0; k < 4 && iter[0] < 1500; k++) {
                    iter[0]++;
                    double angle = numarm == 0 ? 0 : outerVal * 360.0 / numarm;
                    org.bukkit.util.Vector v = sphericalV(radius[0], angle, -1.5);
                    Location pl = p.getLocation().clone().subtract(0, 0.2, 0);
                    if (radius[0] > 0.1) {
                        radius[0] -= decay;
                    } else {
                        radius[0] = 0;
                    }
                    Entity shard = resolveShard(p, gem);
                    if (shard != null) {
                        shard.teleport(pl.add(v));
                    }
                }
                if (iter[0] >= 1500) {
                    cancel();
                    done.run();
                }
            }
        }.runTaskTimer(plugin(), 1L, 1L);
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

    /** The 238-step energy timeline (1 tick per step, 2 on sound steps). */
    private static void timelinePhase(Player p, ItemStack gem, int i, Runnable done) {
        if (i > 238) {
            done.run();
            return;
        }
        glowUpdateRevival(p);
        Vars.setTemp("-Disabled::" + p.getUniqueId(), 5);
        Vars.setTemp("-Disabled::" + p.getUniqueId(), 1);
        Vars.setTemp("-armorStands." + p.getUniqueId(), true);
        p.teleport(p.getLocation().add(0, 0.04202, 0));

        ItemStack live = findGem(p) != null ? findGem(p) : gem;
        long delay = 1;
        switch (i) {
            case 100 -> Bliss.setEnergy(p, 1);
            case 118 -> Bliss.setEnergy(p, 1);
            case 134 -> Bliss.setEnergy(p, 2);
            case 148 -> Bliss.setEnergy(p, 2);
            case 160 -> {
                Bliss.setEnergy(p, 3);
                setGemCmd(live, 1);
            }
            case 170 -> {
                Bliss.setEnergy(p, 3);
                setGemCmd(live, 3);
            }
            case 178 -> {
                Bliss.setEnergy(p, 4);
                setGemCmd(live, 5);
            }
            case 184 -> Bliss.setEnergy(p, 4);
            case 189 -> {
                Bliss.setEnergy(p, 5);
                setGemCmd(live, 7);
            }
            case 192 -> {
                for (String g : GEMS) {
                    Entity shard = resolveShard(p, g);
                    if (shard != null) shard.remove();
                }
            }
            case 193 -> {
                setGemCmd(live, 1);
                timelineSounds(p);
                delay = 2;
            }
            case 200 -> {
                setGemCmd(live, 3);
                timelineSounds(p);
                delay = 2;
            }
            case 210 -> {
                setGemCmd(live, 5);
                timelineSounds(p);
                delay = 2;
            }
            case 216 -> {
                setGemCmd(live, 7);
                timelineSounds(p);
                delay = 2;
            }
            case 220 -> {
                setGemCmd(live, 9);
                timelineSounds(p);
                delay = 2;
            }
            case 226 -> {
                setGemCmd(live, ThreadLocalRandom.current().nextInt(3) == 0 ? 11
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

    /** Final gem-coloured burst + ritual completion (inside the inventory loop). */
    private static void completionPhase(Player p, ItemStack gem) {
        Location ped = pedestal();
        String gemName = Bliss.getGem(gem);
        if (gemName != null) {
            ChatColor glow = switch (gemName) {
                case "strength" -> ChatColor.RED;
                case "fire" -> ChatColor.YELLOW;
                case "wealth" -> ChatColor.GREEN;
                case "speed" -> ChatColor.GOLD;
                case "puff" -> ChatColor.WHITE;
                case "astra" -> ChatColor.DARK_PURPLE;
                case "life" -> ChatColor.LIGHT_PURPLE;
                case "flux" -> ChatColor.AQUA;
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
            if (dust != null && ped != null && ped.getWorld() != null) {
                ped.getWorld().spawnParticle(Particle.DUST, ped.clone().add(0, 1, 0), 350,
                        1.5, 1.5, 1.5, 0, new Particle.DustOptions(dust, 4f));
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
            Location center = Vars.getLocation("PedestalLoc1") != null
                    ? Vars.getLocation("PedestalLoc1") : ped;
            for (Entity ent : ped.getWorld().getNearbyEntities(pedestalBox(center, 10))) {
                if (ent instanceof Player other) {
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
        for (Player pl : Bukkit.getOnlinePlayers()) {
            msg(pl, "&a" + p.getName() + " has succesfully completed their Restoration ritual!");
        }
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
        Vars.set("PedestalRevive", false);
        later(20L, () -> {
            msg(p, "&r&7The Prophet whispers to you: " + p.getName()
                    + "... yes... the fracture mended.");
            soundPlayer(p, "block.respawn_anchor.deplete", 2f, 1f);
            console("pedestal activate");
            if (ped != null) p.teleport(ped.clone().add(0, 10, 0));
            p.setGravity(true);
            console("/weather clear");
            Vars.set("RevivalLocked." + p.getName(), false);
            Vars.deleteTemp("-rt");
        });
    }

    private static void finishWithoutGem(Player p, Location ped) {
        // No gem found — the Skript script would simply fall through the loop.
        console("pedestal activate");
        if (ped != null) p.teleport(ped.clone().add(0, 10, 0));
        p.setGravity(true);
        console("/weather clear");
        Vars.set("RevivalLocked." + p.getName(), false);
        Vars.deleteTemp("-rt");
    }

    // ------------------------------------------------------------------
    // Shard display bookkeeping — {-<gem>Armor.%uuid%}
    // ------------------------------------------------------------------
    private static void spawnShards(Player p) {
        Location gems = gemsLoc();
        if (gems == null) return;
        String uuid = p.getUniqueId().toString();
        record Shard(String gem, Location loc, int cmd, String team) { }
        List<Shard> plan = List.of(
                new Shard("puff", gems.clone().add(0, 0, 6), 6, null),
                new Shard("flux", gems.clone().add(6, 0, 0), 16, "-team-light-blue"),
                new Shard("astra", gems.clone().add(0, 0, -6), 14, "-team-purple"),
                new Shard("strength", gems.clone().add(-4, 0, 4), 10, "-team-red"),
                new Shard("life", gems.clone().add(4, 0, 4), 4, "-team-light-purple"),
                new Shard("speed", gems.clone().add(-4, 0, -4), 8, "-team-yellow"),
                new Shard("fire", gems.clone().add(4, 0, -4), 2, "-team-gold"),
                new Shard("wealth", gems.clone().add(-6, 0, 0), 12, "-team-lime"));
        for (Shard s : plan) {
            ItemDisplay disp = (ItemDisplay) gems.getWorld().spawnEntity(
                    s.loc(), EntityType.ITEM_DISPLAY);
            ItemStack it = new ItemStack(Material.PRISMARINE_SHARD);
            ItemMeta im = it.getItemMeta();
            if (im != null) {
                im.setCustomModelData(s.cmd());
                it.setItemMeta(im);
            }
            disp.setItemStack(it);
            disp.setGravity(false);
            disp.setGlowing(true);
            disp.setTransformation(new org.bukkit.util.Transformation(
                    new Vector3f(0, 0, 0), new AxisAngle4f(0, 0, 0, 1),
                    new Vector3f(1, 1, 1), new AxisAngle4f(0, 0, 0, 1)));
            Vars.setTemp("-" + s.gem() + "Armor::" + uuid, disp.getUniqueId().toString());
            if (s.team() != null) {
                List<Object> team = Vars.getTempList(s.team() + "::*");
                List<Object> next = team == null ? new ArrayList<>() : new ArrayList<>(team);
                if (!next.contains(disp.getUniqueId().toString())) {
                    next.add(disp.getUniqueId().toString());
                }
                Vars.setTemp(s.team() + "::*", next);
            }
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
        p.getCommands().register(new RestorationItemsCommand(), "restoraionitems");
        p.getCommands().register(new PedestalCommand(), "pedestal");
        startTimers();
    }

    @Override
    public void disable() {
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
            ItemStack it = e.getItem().getItemStack();
            ItemStack kit = template("Bliss.Repair.4");
            if (kit != null && it.isSimilar(kit) && boolVar("PedestalRepair")) {
                e.setCancelled(true);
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
            if (ped == null) return;
            Location loc = e.getLocation();
            if (loc.getWorld().equals(ped.getWorld()) && loc.distance(ped) <= 30) {
                e.setCancelled(true);
            }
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
    }
}
