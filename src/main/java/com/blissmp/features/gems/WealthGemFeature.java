package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.ActionBarsFeature;
import com.blissmp.features.particles.LineParticlesFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Java port of {@code Gems/wealth.sk} — the Wealth gem (tier 2): XP/ore
 * doubling, armor shred, Item Lock / Unfortunate / Rich Rush / Amplification
 * powers, the "Pockets" dropper stash, and the WealthAmp enchant-preservation
 * system (PDC tags + {@code WAMP#} lore fallback) that survives inventory
 * shuffles, drops and rejoins.
 * {@code hit is critical} has no Bukkit API — no-op, sprinting still triggers.
 */
public class WealthGemFeature implements Feature {

    static final String COOL_UNFORTUNATE = "Unfortunate::";
    static final String COOL_RICHRUSH = "RichRush::";

    /* Power flags */
    static final Set<UUID> UNFORTUNATE = ConcurrentHashMap.newKeySet();
    static final Set<UUID> RICHRUSH = ConcurrentHashMap.newKeySet();
    static final Set<UUID> DOUBLE_CLICK = ConcurrentHashMap.newKeySet();

    /* Amplification session state */
    static String ampSession = "";
    static final Set<UUID> AMP_ACTIVE = ConcurrentHashMap.newKeySet();
    static final Set<UUID> AMP_WATCH_PLAYERS = ConcurrentHashMap.newKeySet();
    static final Set<UUID> AMP_WATCH_DROPS = ConcurrentHashMap.newKeySet();

    static final Map<UUID, BossBar> ITEMLOCK_BARS = new ConcurrentHashMap<>();
    static final Map<UUID, BossBar> UNFORTUNATE_BARS = new ConcurrentHashMap<>();

    static BlissMP plugin;
    private Listener listener;
    private final List<org.bukkit.scheduler.BukkitTask> scheduledTasks = new ArrayList<>();

    @Override
    public String name() {
        return "Gems/wealth.sk";
    }

    @Override
    public void enable(BlissMP p) {
        plugin = p;
        ampSession = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE) + "-"
                + ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
        AMP_ACTIVE.clear();
        AMP_WATCH_PLAYERS.clear();
        AMP_WATCH_DROPS.clear();

        listener = new Handler();
        Bukkit.getPluginManager().registerEvents(listener, plugin);

        // ActionBarsFeature hook (WealthAction("held"/"offhand", player))
        ActionBarsFeature.registerWealthAction((player, itext) -> wealthAction(itext, player));

        // on load: restore every player (staggered 1 tick) then sweep drops (32/tick without blocking main thread)
        scheduledTasks.add(Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player pl : Bukkit.getOnlinePlayers()) {
                wealthAmpRestore(pl, true);
            }
            List<Item> drops = allItemEntities();
            if (!drops.isEmpty()) {
                new org.bukkit.scheduler.BukkitRunnable() {
                    int idx = 0;

                    @Override
                    public void run() {
                        int end = Math.min(idx + 32, drops.size());
                        for (; idx < end; idx++) {
                            Item drop = drops.get(idx);
                            if (drop != null && drop.isValid()) {
                                ItemStack stack = drop.getItemStack();
                                if (!wealthAmpTagId(stack).isEmpty()) {
                                    drop.setItemStack(wealthAmpRestoreItem(stack, true));
                                }
                            }
                        }
                        if (idx >= drops.size()) {
                            cancel();
                        }
                    }
                }.runTaskTimer(plugin, 1L, 1L);
            }
        }, 1L));

        // every 1 second: expire active amp players
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (AMP_ACTIVE.isEmpty()) return;
            for (UUID uuid : List.copyOf(AMP_ACTIVE)) {
                Player pl = Bukkit.getPlayer(uuid);
                if (pl == null || !pl.isOnline()) { AMP_ACTIVE.remove(uuid); continue; }
                Object exp = Vars.getTemp("wealthAmp::playerExpires::" + uuid);
                if (exp == null) { AMP_ACTIVE.remove(uuid); continue; }
                if (exp instanceof java.time.Instant inst && inst.isBefore(java.time.Instant.now())) {
                    wealthAmpRestore(pl, false);
                }
            }
        }, 20L, 20L));

        // every 5 seconds: sweep watch players and watched drops
        scheduledTasks.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID uuid : List.copyOf(AMP_WATCH_PLAYERS)) {
                Player pl = Bukkit.getPlayer(uuid);
                if (pl == null || !pl.isOnline() || !wealthAmpSweepPlayer(pl)) {
                    AMP_WATCH_PLAYERS.remove(uuid);
                }
            }
            for (UUID id : List.copyOf(AMP_WATCH_DROPS)) {
                Item drop = findItem(id);
                if (drop == null || !drop.isValid()) { AMP_WATCH_DROPS.remove(id); continue; }
                if (wealthAmpTagId(drop.getItemStack()).isEmpty()) {
                    AMP_WATCH_DROPS.remove(id);
                    continue;
                }
                ItemStack restored = wealthAmpRestoreItem(drop.getItemStack(), false);
                drop.setItemStack(restored);
                if (wealthAmpTagId(restored).isEmpty()) AMP_WATCH_DROPS.remove(id);
            }
        }, 100L, 100L));
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (org.bukkit.scheduler.BukkitTask t : scheduledTasks) {
            if (t != null && !t.isCancelled()) {
                t.cancel();
            }
        }
        scheduledTasks.clear();
        UNFORTUNATE.clear();
        RICHRUSH.clear();
        DOUBLE_CLICK.clear();
        AMP_ACTIVE.clear();
        AMP_WATCH_PLAYERS.clear();
        AMP_WATCH_DROPS.clear();
        ITEMLOCK_BARS.forEach((id, bar) -> { Player p = Bukkit.getPlayer(id); if (p != null) bar.removeViewer(p); });
        UNFORTUNATE_BARS.forEach((id, bar) -> { Player p = Bukkit.getPlayer(id); if (p != null) bar.removeViewer(p); });
        ITEMLOCK_BARS.clear();
        UNFORTUNATE_BARS.clear();
    }

    static long ms(int minutes, int seconds) {
        return minutes * 60_000L + seconds * 1000L;
    }

    /* ------------------------------------------------------------------ */
    /* WealthAction (action bar) — hooked into ActionBarsFeature          */
    /* ------------------------------------------------------------------ */

    static void wealthAction(String itext, Player p) {
        String uuid = p.getUniqueId().toString();
        if (itext.equals("held")) {
            ItemStack i = p.getInventory().getItemInMainHand();
            int tier = Bliss.getTier(i);
            if (tier == 2) {
                String un = Bliss.getActionBarCooldown(COOL_UNFORTUNATE + uuid);
                String rr = Bliss.getActionBarCooldown(COOL_RICHRUSH + uuid);
                p.sendActionBar(Text.mm("&f🍀 " + un + " <##0EC912>🔵 &f💸 " + rr));
                return;
            }
        } else if (itext.equals("offhand")) {
            ItemStack i = p.getInventory().getItemInOffHand();
            int tier = Bliss.getTier(i);
            if (tier == 2) {
                String un = Bliss.getActionBarCooldown(COOL_UNFORTUNATE + uuid);
                String rr = Bliss.getActionBarCooldown(COOL_RICHRUSH + uuid);
                p.sendActionBar(Text.mm("&f🍀 " + un + " <##0EC912>🔵 &f💸 " + rr));
                return;
            }
        }
        p.sendActionBar(Text.mm("<##0EC912>\u05b2"));
    }

    /* ------------------------------------------------------------------ */
    /* Circle particle helpers (perf-level aware)                         */
    /* ------------------------------------------------------------------ */

    /** Skript {@code spherical vector with radius r, yaw a, pitch 0}. */
    static Vector spherical(double r, double skriptYaw) {
        double yaw = skriptYaw > 270 ? skriptYaw - 270 : skriptYaw + 90;
        double phi = Math.toRadians(90); // pitch 0 + 90
        double theta = Math.toRadians(yaw);
        return new Vector(
                r * Math.sin(phi) * Math.cos(theta),
                r * Math.cos(phi),
                r * Math.sin(phi) * Math.sin(theta));
    }

    static final Color WEALTH_GREEN = Color.fromRGB(0, 166, 44);

    static void wealthCircle(double s, org.bukkit.Location pl, boolean exp) {
        double circumference = 2 * Math.PI * s;
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Object lvlObj = Vars.get("particlelvl::" + viewer.getUniqueId());
            String lvl = lvlObj instanceof String ss ? ss : null;
            if (lvl == null) continue;
            double spacing = switch (lvl) {
                case "default" -> 0.1;
                case "less" -> 0.15;
                case "none" -> 0.5;
                default -> -1;
            };
            if (spacing < 0) continue;
            int num = (int) Math.floor(circumference / spacing);
            for (int n = 1; n <= num; n++) {
                double angle = n * 360.0 / num;
                Vector v = spherical(s, angle);
                org.bukkit.Location at = pl.clone().add(v);
                viewer.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0,
                        new Particle.DustOptions(WEALTH_GREEN, 1f));
                if (lvl.equals("default")) {
                    if (exp) viewer.spawnParticle(Particle.HAPPY_VILLAGER, at, 1, 0, 0, 0, 0);
                    else viewer.spawnParticle(Particle.SMOKE, at, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    /** WealthCircleEXP/WealthCircle ×2 + WealthCirclelast (7 × 0.3s). */
    static void wealthCircleRamp(double num0, org.bukkit.Location loc, boolean exp, Runnable done) {
        new org.bukkit.scheduler.BukkitRunnable() {
            double num = num0;
            int step = 0;

            @Override
            public void run() {
                if (step < 2) {
                    wealthCircle(num, loc, exp);
                    num += 0.5;
                    step++;
                } else {
                    cancel();
                    double finalNum = num;
                    new org.bukkit.scheduler.BukkitRunnable() {
                        int i = 0;

                        @Override
                        public void run() {
                            wealthCircle(finalNum, loc, exp);
                            i++;
                            if (i >= 7) {
                                cancel();
                                if (done != null) done.run();
                            }
                        }
                    }.runTaskTimer(plugin, 6L, 6L); // 0.3 seconds
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /* ------------------------------------------------------------------ */
    /* Events                                                              */
    /* ------------------------------------------------------------------ */

    static final class Handler implements Listener {

        /* --- experience doubling --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onExpIncrease(PlayerExpChangeEvent e) {
            Player p = e.getPlayer();
            if (Bliss.isDisabled(p)) return;
            if (Bliss.isWieldingGemOrGold(p.getInventory().getItemInOffHand(), "wealth")) {
                e.setAmount(e.getAmount() * 2);
            }
        }

        /* --- block breaks: ore double / cooldown gate / debris / rich rush --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onBreak(BlockBreakEvent e) {
            Player p = e.getPlayer();
            Material m = e.getBlock().getType();
            boolean ore = isOre(m);

            // cooldown gate (registered before powers in source order)
            if (ore || m == Material.ANCIENT_DEBRIS) {
                if (Bliss.hasItemCooldown(p, p.getInventory().getItemInMainHand().getType())) {
                    e.setCancelled(true);
                    return;
                }
            }

            if (Bliss.isDisabled(p)) return;
            ItemStack off = p.getInventory().getItemInOffHand();

            // 25% double drop (not ancient debris)
            if (ore && Bliss.gemNotBroken(off)
                    && Bliss.isWieldingGemOrGold(off, "wealth")
                    && m != Material.ANCIENT_DEBRIS) {
                if (ThreadLocalRandom.current().nextInt(100) < 25) {
                    for (ItemStack drop : e.getBlock().getDrops(p.getInventory().getItemInMainHand())) {
                        e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation(), drop);
                    }
                }
            }

            // ancient debris → 2 netherite scrap (tier 2 offhand)
            if (m == Material.ANCIENT_DEBRIS
                    && Bliss.isWieldingGemOrGold(off, "wealth")
                    && Bliss.getTier(off) == 2) {
                e.setCancelled(true);
                org.bukkit.Location loc = e.getBlock().getLocation().add(0.5, 0.5, 0.5);
                e.getBlock().setType(Material.AIR);
                e.getBlock().getWorld().dropItemNaturally(loc, new ItemStack(Material.NETHERITE_SCRAP, 2));
                return;
            }

            // Rich Rush: ore break bonus drops
            if (ore && RICHRUSH.contains(p.getUniqueId()) && m != Material.ANCIENT_DEBRIS) {
                e.getBlock().getWorld().spawnParticle(Particle.DUST,
                        e.getBlock().getLocation().add(0.5, 0.5, 0.5), 30,
                        0.15, 0.15, 0.15, 0, new Particle.DustOptions(Color.fromRGB(14, 201, 18), 1f));
                if (p.getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)) {
                    e.setDropItems(false);
                } else {
                    for (ItemStack drop : e.getBlock().getDrops(p.getInventory().getItemInMainHand())) {
                        e.getBlock().getWorld().dropItemNaturally(e.getBlock().getLocation(), drop);
                    }
                }
            }
        }

        /* --- armor shred on crit/sprint hit --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageShred(EntityDamageByEntityEvent e) {
            if (!(e.getDamager() instanceof Player attacker)) return;
            if (Bliss.isDisabled(attacker)) return;
            ItemStack off = attacker.getInventory().getItemInOffHand();
            if (!Bliss.gemNotBroken(off) || !Bliss.isWieldingGemOrGold(off, "wealth")) return;
            if (!e.isCritical() && !attacker.isSprinting()) return;
            if (!(e.getEntity() instanceof Player victim)) return;
            damageArmor(victim.getInventory().getHelmet());
            damageArmor(victim.getInventory().getChestplate());
            damageArmor(victim.getInventory().getLeggings());
            damageArmor(victim.getInventory().getBoots());
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageToolCooldown(EntityDamageByEntityEvent e) {
            if (!(e.getDamager() instanceof Player attacker)) return;
            ItemStack tool = attacker.getInventory().getItemInMainHand();
            if (Bliss.hasItemCooldown(attacker, tool.getType())) e.setCancelled(true);
        }

        /* --- Unfortunate power on hit --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDamageUnfortunate(EntityDamageByEntityEvent e) {
            if (!(e.getDamager() instanceof Player attacker)) return;
            if (Bliss.isDisabled(attacker)) return;
            ItemStack held = attacker.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "wealth") || Bliss.getTier(held) != 2) return;
            if (!Bliss.gemNotBroken(held)) return;
            if (!Bliss.canUsePower(COOL_UNFORTUNATE + attacker.getUniqueId())) return;
            if (!(e.getEntity() instanceof Player victim)) return;

            setUnfortunateCooldown(attacker, held);
            applyUnfortunate(attacker, victim);
        }

        /* --- Rich Rush death drops --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onRichRushDeath(EntityDeathEvent e) {
            Player attacker = e.getEntity().getKiller();
            if (attacker == null) return;
            if (!RICHRUSH.contains(attacker.getUniqueId())) return;
            org.bukkit.entity.Entity victim = e.getEntity();
            if (victim instanceof Player || victim.getType() == org.bukkit.entity.EntityType.MULE
                    || victim.getType() == org.bukkit.entity.EntityType.DONKEY
                    || victim.getType() == org.bukkit.entity.EntityType.LLAMA
                    || victim.getType() == org.bukkit.entity.EntityType.TRADER_LLAMA
                    || victim.getType() == org.bukkit.entity.EntityType.FOX
                    || victim.getType() == org.bukkit.entity.EntityType.PIGLIN
                    || victim.getType() == org.bukkit.entity.EntityType.ARMOR_STAND
                    || victim.getType() == org.bukkit.entity.EntityType.HORSE
                    || victim.getType() == org.bukkit.entity.EntityType.ALLAY) {
                return;
            }
            // Skript `drop the drops` — relocate the event drops to the victim
            List<ItemStack> drops = new ArrayList<>(e.getDrops());
            e.getDrops().clear();
            for (ItemStack d : drops) {
                victim.getWorld().dropItemNaturally(victim.getLocation(), d);
            }
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onFizzleDamageBy(EntityDamageByEntityEvent e) {
            if (!(e.getDamager() instanceof Player attacker)) return;
            if (!UNFORTUNATE.contains(attacker.getUniqueId())) return;
            if (ThreadLocalRandom.current().nextInt(100) < 33) {
                e.setCancelled(true);
                attacker.playSound(attacker.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
            }
        }

        @EventHandler(priority = EventPriority.HIGH)
        public void onLeftClick(PlayerInteractEvent e) {
            if (e.getAction() != Action.LEFT_CLICK_AIR && e.getAction() != Action.LEFT_CLICK_BLOCK) return;
            Player p = e.getPlayer();
            if (e.getHand() != EquipmentSlot.HAND) return;
            ItemStack held = p.getInventory().getItemInMainHand();

            // 1) Item Lock power (source order: power first)
            if (!Bliss.isDisabled(p)
                    && Bliss.isWieldingGemOrGold(held, "wealth") && Bliss.getTier(held) == 2
                    && Bliss.canUsePower(COOL_UNFORTUNATE + p.getUniqueId())
                    && Bliss.gemNotBroken(held)) {
                itemLock(p, held);
            }
            // 2) cooldown gate
            if (Bliss.hasItemCooldown(p, held.getType())) {
                e.setCancelled(true);
                return;
            }
            // 3) fizzle 33%
            if (UNFORTUNATE.contains(p.getUniqueId())
                    && ThreadLocalRandom.current().nextInt(100) < 33) {
                e.setCancelled(true);
                p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
            }
        }

        /* --- fizzle on shoot --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onFizzleShoot(ProjectileLaunchEvent e) {
            if (!(e.getEntity().getShooter() instanceof Player shooter)) return;
            if (!UNFORTUNATE.contains(shooter.getUniqueId())) return;
            if (ThreadLocalRandom.current().nextInt(100) < 33) {
                e.setCancelled(true);
                shooter.playSound(shooter.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
            }
        }

        /* --- cooldown gates: right click / consume / tool on damage --- */
        @EventHandler(priority = EventPriority.HIGH)
        public void onRightClickCooldown(PlayerInteractEvent e) {
            if (!Bliss.isPrimaryRightClick(e)) return;
            Player p = e.getPlayer();
            ItemStack held = p.getInventory().getItemInMainHand();

            // 1) Pockets: sneak + offhand wealth + gemNotBroken + handCheck → double click
            if (p.isSneaking()
                    && Bliss.isWieldingGemOrGold(p.getInventory().getItemInOffHand(), "wealth")
                    && Bliss.gemNotBroken(p.getInventory().getItemInOffHand())
                    && Bliss.handCheck(held)) {
                UUID uuid = p.getUniqueId();
                if (!DOUBLE_CLICK.contains(uuid)) {
                    DOUBLE_CLICK.add(uuid);
                } else {
                    DOUBLE_CLICK.remove(uuid);
                    openPockets(p);
                }
                // fall through — source runs the cooldown gate after Pockets
            }
            // 2) cooldown gate
            if (Bliss.hasItemCooldown(p, held.getType())) {
                e.setCancelled(true);
                return;
            }
            // 3) fizzle: Unfortunate victim's right click 33%
            if (UNFORTUNATE.contains(p.getUniqueId())
                    && ThreadLocalRandom.current().nextInt(100) < 33) {
                e.setCancelled(true);
                p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 1f, 1f);
                return;
            }
            if (Bliss.isDisabled(p)) return;
            boolean tier2 = Bliss.isWieldingGemOrGold(held, "wealth") && Bliss.getTier(held) == 2;
            if (!tier2 || !Bliss.gemNotBroken(held)) return;

            // 4) Rich Rush: right click when Amplification didn't handle an entity click this tick
            Object ampTick = Vars.getTemp("-WealthAmpTick::" + p.getUniqueId());
            boolean ampHandled = ampTick instanceof Integer at && at == Bukkit.getCurrentTick();
            if (!ampHandled && Bliss.canUsePower(COOL_RICHRUSH + p.getUniqueId())) {
                activateRichRush(p);
                setRichRushCooldown(p, held);
            }
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onConsume(PlayerItemConsumeEvent e) {
            Player p = e.getPlayer();
            if (Bliss.hasItemCooldown(p, p.getInventory().getItemInMainHand().getType())) {
                e.setCancelled(true);
                return;
            }
            if (Bliss.hasItemCooldown(p, p.getInventory().getItemInOffHand().getType())) {
                e.setCancelled(true);
            }
        }

        /* --- Amplification on entity right click --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onAmplify(PlayerInteractEntityEvent e) {
            if (e.getHand() != EquipmentSlot.HAND) return;
            Player p = e.getPlayer();
            if (Bliss.isDisabled(p)) return;
            ItemStack held = p.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "wealth") || Bliss.getTier(held) != 2) return;
            if (!Bliss.gemNotBroken(held)) return;
            Vars.setTemp("-WealthAmpTick::" + p.getUniqueId(), Bukkit.getCurrentTick());
            if (!Bliss.canUsePower(COOL_RICHRUSH + p.getUniqueId())) return;

            setRichRushCooldown(p, held);
            activateAmplification(p, e.getRightClicked());
        }

        /* --- furnace / blast furnace extract: double Netherite Scrap with Wealth gem in offhand --- */
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onFurnaceExtract(org.bukkit.event.inventory.FurnaceExtractEvent e) {
            if (e.getItemType() != Material.NETHERITE_SCRAP) return;
            int amount = e.getItemAmount();
            if (amount <= 0) return;
            Player p = e.getPlayer();
            if (!Bliss.isWieldingGemOrGold(p.getInventory().getItemInOffHand(), "wealth")) return;
            Map<Integer, ItemStack> overflow = p.getInventory().addItem(
                    new ItemStack(Material.NETHERITE_SCRAP, amount));
            for (ItemStack leftover : overflow.values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), leftover);
            }
        }

        /* --- inventory click: pockets cancel / amp sweep --- */
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onInventoryClick(InventoryClickEvent e) {
            // 1) Pockets: block moving mythicals in (click, shift-click, cursor, hotbar number key, offhand swap)
            if (e.getWhoClicked() instanceof Player p2) {
                Component title = e.getView().title();
                if (title != null && Text.plain(title).contains("Pockets")) {
                    Inventory top = e.getView().getTopInventory();
                    Inventory clicked = e.getClickedInventory();
                    boolean clickedTop = clicked != null && clicked.equals(top);
                    ItemStack cur = e.getCurrentItem();
                    ItemStack cursor = e.getCursor();
                    ItemStack swapItem = e.getClick() == org.bukkit.event.inventory.ClickType.NUMBER_KEY
                            && e.getHotbarButton() >= 0 && e.getHotbarButton() < 9
                            ? p2.getInventory().getItem(e.getHotbarButton())
                            : (e.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND
                                    ? p2.getInventory().getItemInOffHand()
                                    : null);
                    boolean curMyth = cur != null && cur.hasItemMeta() && Bliss.isMythical(cur);
                    boolean cursorMyth = cursor != null && cursor.hasItemMeta() && Bliss.isMythical(cursor);
                    boolean swapMyth = swapItem != null && swapItem.hasItemMeta() && Bliss.isMythical(swapItem);
                    if (curMyth || (clickedTop && (cursorMyth || swapMyth))) {
                        e.setCancelled(true);
                        return;
                    }
                }
            }
            // 2) amp sweep one tick after the click settles
            if (e.getWhoClicked() instanceof Player p3) {
                UUID uuid = p3.getUniqueId();
                Inventory inv = e.getInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    for (int slot = 0; slot < inv.getSize(); slot++) {
                        ItemStack it = inv.getItem(slot);
                        if (it == null || wealthAmpTagId(it).isEmpty()) continue;
                        inv.setItem(slot, wealthAmpRestoreItem(it, false));
                    }
                    for (int slot = 0; slot < p3.getInventory().getSize(); slot++) {
                        ItemStack it = p3.getInventory().getItem(slot);
                        if (it == null || wealthAmpTagId(it).isEmpty()) continue;
                        String owner = wealthAmpOwnerId(it);
                        boolean force = !owner.equals(uuid.toString());
                        p3.getInventory().setItem(slot, wealthAmpRestoreItem(it, force));
                    }
                    ItemStack cursor = p3.getItemOnCursor();
                    if (cursor != null && !wealthAmpTagId(cursor).isEmpty()) {
                        String owner = wealthAmpOwnerId(cursor);
                        boolean force = !owner.equals(uuid.toString());
                        p3.setItemOnCursor(wealthAmpRestoreItem(cursor, force));
                    }
                    if (wealthAmpSweepPlayer(p3)) AMP_WATCH_PLAYERS.add(uuid);
                    else AMP_WATCH_PLAYERS.remove(uuid);
                }, 1L);
            }
        }

        /* --- Pockets close: save 9 slots persistently --- */
        @EventHandler(priority = EventPriority.MONITOR)
        public void onClose(InventoryCloseEvent e) {
            Component title = e.getView().title();
            if (title == null || !Text.plain(title).contains("Pockets")) return;
            if (!(e.getPlayer() instanceof Player p)) return;
            String key = "wealthInv::" + p.getUniqueId() + "::";
            for (int i = 1; i <= 9; i++) {
                Vars.delete(key + i);
                Vars.deleteTemp(key + i);
            }
            Inventory inv = e.getInventory();
            for (int i = 0; i < 9 && i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i);
                if (it != null && it.getType() != Material.AIR) {
                    Vars.set(key + (i + 1), it.clone());
                }
            }
        }

        /* --- amp: join / drop / pickup / open / drag --- */
        @EventHandler(priority = EventPriority.MONITOR)
        public void onJoin(PlayerJoinEvent e) {
            Player p = e.getPlayer();
            UUID uuid = p.getUniqueId();
            Object session = Vars.getTemp("wealthAmp::playerSession::" + uuid);
            if (!Objects.equals(session, ampSession)) {
                Vars.deleteTemp("wealthAmp::active::" + uuid);
                Vars.deleteTemp("wealthAmp::playerExpires::" + uuid);
                Vars.deleteTemp("wealthAmp::playerSession::" + uuid);
                AMP_ACTIVE.remove(uuid);
            }
            wealthAmpRestore(p, false);
            if (wealthAmpSweepPlayer(p)) AMP_WATCH_PLAYERS.add(uuid);
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onDrop(PlayerDropItemEvent e) {
            Item drop = e.getItemDrop();
            UUID id = drop.getUniqueId();
            if (!wealthAmpTagId(drop.getItemStack()).isEmpty()) {
                drop.setItemStack(wealthAmpRestoreItem(drop.getItemStack(), false));
                if (!wealthAmpTagId(drop.getItemStack()).isEmpty()) AMP_WATCH_DROPS.add(id);
            }
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onPickup(org.bukkit.event.entity.EntityPickupItemEvent e) {
            if (!(e.getEntity() instanceof Player p)) return;
            Item drop = e.getItem();
            AMP_WATCH_DROPS.remove(drop.getUniqueId());
            ItemStack stack = drop.getItemStack();
            if (!wealthAmpTagId(stack).isEmpty()) {
                boolean force = !wealthAmpOwnerId(stack).equals(p.getUniqueId().toString());
                drop.setItemStack(wealthAmpRestoreItem(stack, force));
            }
            if (!wealthAmpTagId(drop.getItemStack()).isEmpty()) AMP_WATCH_PLAYERS.add(p.getUniqueId());
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onOpen(InventoryOpenEvent e) {
            if (!(e.getPlayer() instanceof Player p)) return;
            boolean tagged = false;
            for (ItemStack it : e.getInventory().getContents()) {
                if (it == null || wealthAmpTagId(it).isEmpty()) continue;
                // restore in place
                int idx = indexOf(e.getInventory(), it);
                if (idx < 0) continue;
                e.getInventory().setItem(idx, wealthAmpRestoreItem(it, false));
                ItemStack after = e.getInventory().getItem(idx);
                if (after != null && !wealthAmpTagId(after).isEmpty()) tagged = true;
            }
            if (tagged) AMP_WATCH_PLAYERS.add(p.getUniqueId());
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDrag(InventoryDragEvent e) {
            if (!(e.getWhoClicked() instanceof Player p)) return;
            Component title = e.getView().title();
            ItemStack dragged = e.getOldCursor();
            if (title != null && Text.plain(title).contains("Pockets")
                    && dragged != null && dragged.hasItemMeta() && Bliss.isMythical(dragged)) {
                int topSize = e.getView().getTopInventory().getSize();
                for (int rawSlot : e.getRawSlots()) {
                    if (rawSlot < topSize) {
                        e.setCancelled(true);
                        return;
                    }
                }
            }
            UUID uuid = p.getUniqueId();
            Inventory inv = e.getInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (int slot = 0; slot < inv.getSize(); slot++) {
                    ItemStack it = inv.getItem(slot);
                    if (it == null || wealthAmpTagId(it).isEmpty()) continue;
                    inv.setItem(slot, wealthAmpRestoreItem(it, false));
                }
                for (int slot = 0; slot < p.getInventory().getSize(); slot++) {
                    ItemStack it = p.getInventory().getItem(slot);
                    if (it == null || wealthAmpTagId(it).isEmpty()) continue;
                    boolean force = !wealthAmpOwnerId(it).equals(uuid.toString());
                    p.getInventory().setItem(slot, wealthAmpRestoreItem(it, force));
                }
                ItemStack cursor = p.getItemOnCursor();
                if (cursor != null && !wealthAmpTagId(cursor).isEmpty()) {
                    boolean force = !wealthAmpOwnerId(cursor).equals(uuid.toString());
                    p.setItemOnCursor(wealthAmpRestoreItem(cursor, force));
                }
                if (wealthAmpSweepPlayer(p)) AMP_WATCH_PLAYERS.add(uuid);
                else AMP_WATCH_PLAYERS.remove(uuid);
            }, 1L);
        }
    }

    /* ------------------------------------------------------------------ */
    /* Helpers                                                             */
    /* ------------------------------------------------------------------ */

    static boolean isOre(Material m) {
        return switch (m) {
            case COAL_ORE, DEEPSLATE_COAL_ORE, IRON_ORE, DEEPSLATE_IRON_ORE,
                 COPPER_ORE, DEEPSLATE_COPPER_ORE, GOLD_ORE, DEEPSLATE_GOLD_ORE,
                 REDSTONE_ORE, DEEPSLATE_REDSTONE_ORE, EMERALD_ORE, DEEPSLATE_EMERALD_ORE,
                 DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE, LAPIS_ORE, DEEPSLATE_LAPIS_ORE,
                 NETHER_QUARTZ_ORE, NETHER_GOLD_ORE, ANCIENT_DEBRIS -> true;
            default -> false;
        };
    }

    /** durability -= 2 (damage component += 2) on damageable armor pieces. */
    /** Apply the vow's two points of wear without replacing unrelated item metadata. */
    public static void applyVowArmorWear(org.bukkit.entity.LivingEntity victim) {
        org.bukkit.inventory.EntityEquipment equipment = victim.getEquipment();
        if (equipment == null) return;
        ItemStack helmet = equipment.getHelmet(), chest = equipment.getChestplate();
        ItemStack legs = equipment.getLeggings(), boots = equipment.getBoots();
        damageArmor(helmet); damageArmor(chest); damageArmor(legs); damageArmor(boots);
        if (helmet != null) equipment.setHelmet(helmet);
        if (chest != null) equipment.setChestplate(chest);
        if (legs != null) equipment.setLeggings(legs);
        if (boots != null) equipment.setBoots(boots);
    }

    static void damageArmor(ItemStack armor) {
        if (armor == null || armor.getType().isAir()) return;
        int maxDura = armor.getType().getMaxDurability();
        if (maxDura <= 0) return;
        ItemMeta meta = armor.getItemMeta();
        if (meta == null || meta.isUnbreakable()) return;
        int dmg = armor.getData(DataComponentTypes.DAMAGE) != null
                ? armor.getData(DataComponentTypes.DAMAGE) : 0;
        armor.setData(DataComponentTypes.DAMAGE, Math.min(maxDura, dmg + 2));
    }

    static void setUnfortunateCooldown(Player p, ItemStack held) {
        String key = COOL_UNFORTUNATE + p.getUniqueId();
        int energy = Bliss.energyOrZero(held);
        long v;
        if (energy == 1) v = ms(1, 30);
        else if (energy == 2) v = ms(1, 25);
        else if (energy == 3) v = ms(1, 20);
        else if (energy == 4) v = ms(1, 15);
        else if (energy > 4) v = ms(1, 10);
        else v = ms(1, 30);
        if (Bliss.isGoldGem(held)) v = ms(1, 10);
        Bliss.blissSetCooldown(key, v, p);
    }

    /** Uses the source's energy-10 amplification cooldown, shared with Rich Rush. */
    public static void castVowAmplify(Player player) {
        org.bukkit.entity.Entity target = player.getTargetEntity(5);
        if (target == null) {
            player.sendMessage(Text.mm("<##0EC912>🔮 &cLook at a target to use Amplification."));
            return;
        }
        String key = COOL_RICHRUSH + player.getUniqueId();
        if (!Bliss.canUsePower(key)) {
            player.sendMessage(Text.mm("<##0EC912>🔮 &cAmplification is on cooldown for " + Bliss.getActionBarCooldown(key)));
            return;
        }
        Bliss.blissSetCooldown(key, WealthVowRules.AMPLIFICATION_COOLDOWN_MS, player);
        activateAmplification(player, target);
    }

    private static void activateAmplification(Player p, org.bukkit.entity.Entity target) {
        String targetName = target.customName() != null
                ? Text.plain(target.customName()) : "";
        if (targetName.isEmpty()) targetName = target.getType().name();
        p.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>You have used <##0EC912>Amplification <##B8FFFB>on <##0EC912>" + targetName));

        org.bukkit.Location loc = target.getLocation();

        java.time.Instant expires = java.time.Instant.now().plusSeconds(60);
        Vars.setTemp("wealthAmp::playerExpires::" + p.getUniqueId(), expires);
        Vars.setTemp("wealthAmp::active::" + p.getUniqueId(), true);
        wealthAmpTrack(p);
        Vars.setTemp("wealthAmp::playerSession::" + p.getUniqueId(), ampSession);
        wealthAmpStore(p);
        com.blissmp.features.events.AdvancementsFeature.addProgress(p, "bliss/wealth", 1);

        UUID pUUID = p.getUniqueId();
        wealthCircleRamp(1, loc, false, () -> {
            for (Player other : loc.getWorld().getNearbyPlayers(loc, 2.5)) {
                if (other.getUniqueId().equals(pUUID)) continue;
                if (!Bliss.isTrusted(p, other)) continue;
                other.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>You have been affected with <##0EC912>Amplification <##B8FFFB>by <##0EC912>" + p.getName()));
                com.blissmp.features.events.AdvancementsFeature.addProgress(other, "bliss/wealth", 1);
                Vars.setTemp("wealthAmp::playerExpires::" + other.getUniqueId(), expires);
                Vars.setTemp("wealthAmp::active::" + other.getUniqueId(), true);
                wealthAmpTrack(other);
                Vars.setTemp("wealthAmp::playerSession::" + other.getUniqueId(), ampSession);
                wealthAmpStore(other);
                wealthAmpEnchantInventory(other, false);
            }
            wealthAmpEnchantInventory(p, true);
        });
    }

    public static void castVowUnfortunate(Player attacker, org.bukkit.entity.Entity target) {
        if (!(target instanceof Player victim) || victim.equals(attacker)) {
            attacker.sendMessage(Text.mm("<##0EC912>🔮 &cLook at another player or bind Unfortunate to a hit."));
            return;
        }
        String key = COOL_UNFORTUNATE + attacker.getUniqueId();
        if (!Bliss.canUsePower(key)) {
            attacker.sendMessage(Text.mm("<##0EC912>🔮 &cUnfortunate is on cooldown for " + Bliss.getActionBarCooldown(key)));
            return;
        }
        Bliss.blissSetCooldown(key, WealthVowRules.UNFORTUNATE_COOLDOWN_MS, attacker);
        applyUnfortunate(attacker, victim);
    }

    private static void applyUnfortunate(Player attacker, Player victim) {
        UUID victimId = victim.getUniqueId();
        UNFORTUNATE.add(victimId);
        LineParticlesFeature.wealthLine(attacker, victim);

        if (victim.isInvisible()) {
            attacker.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>You have used &f🍀<##0EC912>Unfortunate <##B8FFFB>on &e&k???"));
        } else {
            attacker.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>You have used &f🍀<##0EC912>Unfortunate <##B8FFFB>on &e" + victim.getName()));
        }
        if (attacker.isInvisible()) {
            victim.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>You have been affected with &f🍀<##0EC912>Unfortunate <##B8FFFB>by &e&k???"));
        } else {
            victim.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>You have been affected with &f🍀<##0EC912>Unfortunate <##B8FFFB>by &e" + attacker.getName()));
        }

        BossBar bar = BossBar.bossBar(Text.mm("&fUnfortunate"), 1f,
                BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
        BossBar previous = UNFORTUNATE_BARS.put(victimId, bar);
        if (previous != null) previous.removeViewer(victim);
        bar.addViewer(victim);
        new org.bukkit.scheduler.BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                if (UNFORTUNATE_BARS.get(victimId) != bar) { cancel(); return; }
                i++;
                bar.progress(Math.max(0f, (160 - i) / 160f));
                if (i >= WealthVowRules.UNFORTUNATE_DURATION_TICKS / 5) {
                    cancel();
                    bar.removeViewer(victim);
                    if (UNFORTUNATE_BARS.remove(victimId, bar)) UNFORTUNATE.remove(victimId);
                }
            }
        }.runTaskTimer(plugin, 5L, 5L);
    }

    /** Vow uses an energy-10 Wealth gem and the normal Wealth Rush state. */
    public static void castVowRichRush(Player p) {
        String key = COOL_RICHRUSH + p.getUniqueId();
        if (!Bliss.canUsePower(key)) {
            p.sendMessage(Text.mm("<##0EC912>🔮 &cRich Rush is on cooldown for "
                    + Bliss.getActionBarCooldown(key)));
            return;
        }
        activateRichRush(p);
        Bliss.blissSetCooldown(key, WealthVowRules.RICH_RUSH_COOLDOWN_MS, p);
    }

    private static void activateRichRush(Player p) {
        RICHRUSH.add(p.getUniqueId());
        p.addPotionEffect(new org.bukkit.potion.PotionEffect(
                org.bukkit.potion.PotionEffectType.HASTE, 150 * 20, 1));
        p.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>You have used &f💸<##0EC912>Rich Rush <##B8FFFB>for <##0EC912>5 minutes"));
        org.bukkit.Location above = p.getLocation().add(0, 1, 0);
        p.getWorld().spawnParticle(Particle.DUST, above, 10, 0.3, 0.3, 0.3, 0,
                new Particle.DustOptions(Color.fromRGB(14, 201, 18), 1f));
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, above, 5, 0.4, 0.4, 0.4, 0);
        UUID uuid = p.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> RICHRUSH.remove(uuid), 5 * 60 * 20L);
    }

    static void setRichRushCooldown(Player p, ItemStack held) {
        String key = COOL_RICHRUSH + p.getUniqueId();
        int energy = Bliss.energyOrZero(held);
        long v;
        if (energy == 1) v = ms(10, 40);
        else if (energy == 2) v = ms(10, 30);
        else if (energy == 3) v = ms(10, 20);
        else if (energy == 4) v = ms(10, 10);
        else if (energy > 4) v = ms(10, 0);
        else v = ms(10, 40);
        if (Bliss.isGoldGem(held)) v = ms(10, 0);
        Bliss.blissSetCooldown(key, v, p);
    }

    /** Item Lock: freeze nearby players' held items 30s with a countdown bar. */
    static void itemLock(Player p, ItemStack held) {
        setUnfortunateCooldown(p, held);
        activateItemLock(p);
    }

    public static void castVowItemLock(Player p) {
        String key = COOL_UNFORTUNATE + p.getUniqueId();
        if (!Bliss.canUsePower(key)) {
            p.sendMessage(Text.mm("<##0EC912>🔮 &cItem Lock is on cooldown for " + Bliss.getActionBarCooldown(key)));
            return;
        }
        Bliss.blissSetCooldown(key, WealthVowRules.UNFORTUNATE_COOLDOWN_MS, p);
        activateItemLock(p);
    }

    private static void activateItemLock(Player p) {
        p.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>You have used &f🍀<##0EC912>Item Lock"));
        org.bukkit.Location loc = p.getLocation();
        double num = 1;
        wealthCircleRamp(num, loc, true, () -> {
            for (Player other : loc.getWorld().getNearbyPlayers(loc, 2)) {
                if (other.getUniqueId().equals(p.getUniqueId())) continue;
                ItemStack otherHeld = other.getInventory().getItemInMainHand();
                Material om = otherHeld.getType();
                if (om.isAir() || !om.isItem()
                        || om == Material.PRISMARINE_SHARD || om == Material.AMETHYST_SHARD) continue;
                Bliss.setItemCooldown(other, om, WealthVowRules.ITEM_LOCK_DURATION_TICKS);
                if (!p.isInvisible()) {
                    other.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>Your held item has been locked for <##0EC912>30 seconds <##B8FFFB>by <##0EC912>" + p.getName()));
                } else {
                    other.sendMessage(Text.mm("<##0EC912>🔺 <##B8FFFB>Your held item has been locked for <##0EC912>30 seconds <##B8FFFB>by <##0EC912>&k???"));
                }
                UUID ouuid = other.getUniqueId();
                BossBar bar = BossBar.bossBar(Text.mm("&fItem Lock"), 1f,
                        BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
                BossBar previous = ITEMLOCK_BARS.put(ouuid, bar);
                if (previous != null) previous.removeViewer(other);
                bar.addViewer(other);
                new org.bukkit.scheduler.BukkitRunnable() {
                    int i = 0;

                    @Override
                    public void run() {
                        if (ITEMLOCK_BARS.get(ouuid) != bar) { cancel(); return; }
                        i++;
                        bar.progress(Math.max(0f, (120 - i) / 120f));
                        if (i >= 120) {
                            cancel();
                            bar.removeViewer(other);
                            ITEMLOCK_BARS.remove(ouuid, bar);
                        }
                    }
                }.runTaskTimer(plugin, 5L, 5L);
            }
        });
    }

    public static void openPockets(Player p) {
        // Do not reload the persisted snapshot before the currently open pouch has saved.
        if (Text.plain(p.getOpenInventory().title()).contains("Pockets")) return;
        DOUBLE_CLICK.remove(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(null, InventoryType.DROPPER, Text.mm("Pockets"));
        String key = "wealthInv::" + p.getUniqueId() + "::";
        for (int i = 1; i <= 9; i++) {
            Object slot = Vars.get(key + i);
            if (!(slot instanceof ItemStack)) {
                slot = Vars.getTemp(key + i);
            }
            if (slot instanceof ItemStack it) inv.setItem(i - 1, it.clone());
        }
        p.openInventory(inv);
    }

    static int indexOf(Inventory inv, ItemStack it) {
        for (int i = 0; i < inv.getSize(); i++) {
            if (Objects.equals(inv.getItem(i), it)) return i;
        }
        return -1;
    }

    static List<Item> allItemEntities() {
        List<Item> out = new ArrayList<>();
        for (org.bukkit.World w : Bukkit.getWorlds()) {
            for (org.bukkit.entity.Entity en : w.getEntities()) {
                if (en instanceof Item ie) out.add(ie);
            }
        }
        return out;
    }

    static Item findItem(UUID id) {
        for (org.bukkit.World w : Bukkit.getWorlds()) {
            org.bukkit.entity.Entity en = w.getEntity(id);
            if (en instanceof Item ie) return ie;
        }
        return null;
    }

    /* ------------------------------------------------------------------ */
    /* WealthAmp system                                                    */
    /* ------------------------------------------------------------------ */

    static final NamespacedKey KEY_ID = new NamespacedKey("minecraft", "wealthamp_id");
    static final NamespacedKey KEY_EPOCH = new NamespacedKey("minecraft", "wealthamp_epoch");
    static final NamespacedKey KEY_OWNER = new NamespacedKey("minecraft", "wealthamp_owner");
    static final NamespacedKey KEY_CODES = new NamespacedKey("minecraft", "wealthamp_codes");

    static String pdcGet(ItemStack item, NamespacedKey key) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        var pdc = meta.getPersistentDataContainer();
        if (!pdc.has(key, PersistentDataType.STRING)) return null;
        return pdc.get(key, PersistentDataType.STRING);
    }

    static void pdcSet(ItemStack item, NamespacedKey key, String value) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, value);
        item.setItemMeta(meta);
    }

    static void pdcDelete(ItemStack item, NamespacedKey key) {
        if (item == null || !item.hasItemMeta()) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        meta.getPersistentDataContainer().remove(key);
        item.setItemMeta(meta);
    }

    /** WealthAmpTagID */
    static String wealthAmpTagId(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return "";
        String id = pdcGet(item, KEY_ID);
        if (id != null && !id.isEmpty()) return id;
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasLore()) {
            for (Component line : meta.lore()) {
                String l = Text.plain(line);
                if (l.startsWith("WAMP#")) {
                    String[] parts = l.split("#", -1);
                    if (parts.length >= 3) return parts[2];
                }
            }
        }
        return "";
    }

    /** WealthAmpOwnerID */
    static String wealthAmpOwnerId(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return "";
        String owner = pdcGet(item, KEY_OWNER);
        if (owner != null && !owner.isEmpty()) return owner;
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasLore()) {
            for (Component line : meta.lore()) {
                String l = Text.plain(line);
                if (l.startsWith("WAMP#")) {
                    String[] parts = l.split("#", -1);
                    if (parts.length >= 4) return parts[3];
                }
            }
        }
        return "";
    }

    static void wealthAmpTrack(Player p) {
        AMP_ACTIVE.add(p.getUniqueId());
    }

    /** Codes currently on the item (WealthAmpStore's {_codes::*}). */
    static List<String> ampCodes(ItemStack it) {
        List<String> codes = new ArrayList<>();
        addCode(codes, it, Enchantment.SHARPNESS, 5, "sh5");
        addCode(codes, it, Enchantment.SHARPNESS, 4, "sh4");
        addCode(codes, it, Enchantment.SHARPNESS, 3, "sh3");
        addCode(codes, it, Enchantment.UNBREAKING, 3, "un3");
        addCode(codes, it, Enchantment.MENDING, 1, "me1");
        addCode(codes, it, Enchantment.PROTECTION, 4, "pr4");
        addCode(codes, it, Enchantment.PROTECTION, 3, "pr3");
        addCode(codes, it, Enchantment.PROJECTILE_PROTECTION, 4, "pp4");
        addCode(codes, it, Enchantment.FIRE_PROTECTION, 4, "fp4");
        addCode(codes, it, Enchantment.BLAST_PROTECTION, 4, "bp4");
        addCode(codes, it, Enchantment.LOOTING, 3, "lo3");
        addCode(codes, it, Enchantment.SWEEPING_EDGE, 3, "sw3");
        addCode(codes, it, Enchantment.FIRE_ASPECT, 2, "fa2");
        addCode(codes, it, Enchantment.DEPTH_STRIDER, 3, "ds3");
        addCode(codes, it, Enchantment.FEATHER_FALLING, 4, "ff4");
        addCode(codes, it, Enchantment.SWIFT_SNEAK, 3, "ss3");
        addCode(codes, it, Enchantment.SOUL_SPEED, 3, "so3");
        addCode(codes, it, Enchantment.RESPIRATION, 3, "re3");
        addCode(codes, it, Enchantment.AQUA_AFFINITY, 1, "aa1");
        addCode(codes, it, Enchantment.THORNS, 3, "th3");
        addCode(codes, it, Enchantment.EFFICIENCY, 5, "ef5");
        addCode(codes, it, Enchantment.FORTUNE, 3, "fo3");
        addCode(codes, it, Enchantment.SILK_TOUCH, 1, "st1");
        addCode(codes, it, Enchantment.POWER, 5, "po5");
        addCode(codes, it, Enchantment.POWER, 4, "po4");
        addCode(codes, it, Enchantment.INFINITY, 1, "in1");
        addCode(codes, it, Enchantment.FLAME, 1, "fl1");
        addCode(codes, it, Enchantment.MULTISHOT, 1, "mu1");
        addCode(codes, it, Enchantment.PUNCH, 2, "pu2");
        addCode(codes, it, Enchantment.QUICK_CHARGE, 3, "qc3");
        addCode(codes, it, Enchantment.LURE, 3, "lu3");
        addCode(codes, it, Enchantment.LUCK_OF_THE_SEA, 3, "ls3");
        addCode(codes, it, Enchantment.LOYALTY, 3, "ly3");
        addCode(codes, it, Enchantment.IMPALING, 5, "im5");
        addCode(codes, it, Enchantment.RIPTIDE, 3, "ri3");
        addCode(codes, it, Enchantment.CHANNELING, 1, "ch1");
        addCode(codes, it, Enchantment.PIERCING, 4, "pi4");
        return codes;
    }

    static void addCode(List<String> codes, ItemStack it, Enchantment e, int lvl, String code) {
        if (it.containsEnchantment(e) && it.getEnchantmentLevel(e) == lvl) codes.add(code);
    }

    /** WealthAmpStore — tag enchanted items with id/epoch/owner/codes. */
    static void wealthAmpStore(Player p) {
        UUID pUUID = p.getUniqueId();
        AMP_WATCH_PLAYERS.add(pUUID);
        Object exp = Vars.getTemp("wealthAmp::playerExpires::" + pUUID);
        if (exp == null) {
            exp = java.time.Instant.now().plusSeconds(60);
            Vars.setTemp("wealthAmp::playerExpires::" + pUUID, exp);
        }
        wealthAmpTrack(p);
        for (int slot = 0; slot < p.getInventory().getSize(); slot++) {
            ItemStack loopItem = p.getInventory().getItem(slot);
            if (loopItem == null || loopItem.getType().isAir()) continue;
            String tagId = wealthAmpTagId(loopItem);
            if (!tagId.isEmpty()) {
                if (!wealthAmpOwnerId(loopItem).equals(pUUID.toString())) {
                    loopItem = wealthAmpRestoreItem(loopItem, true);
                } else {
                    loopItem = wealthAmpRestoreItem(loopItem, false);
                }
                p.getInventory().setItem(slot, loopItem);
            }
            if (loopItem.getType().isAir() || loopItem.getEnchantments().isEmpty()) continue;
            String id = wealthAmpTagId(loopItem);
            if (!id.isEmpty()) {
                Vars.setTemp("wealthAmp::expires::" + id, exp);
            } else {
                Object next = Vars.getTemp("wealthAmp::nextId");
                long nextId = (next instanceof Number n) ? n.longValue() : 0;
                nextId++;
                Vars.setTemp("wealthAmp::nextId", nextId);
                id = ampSession + "-" + nextId;
                String codeText = String.join(",", ampCodes(loopItem));
                pdcSet(loopItem, KEY_ID, id);
                pdcSet(loopItem, KEY_EPOCH, ampSession);
                pdcSet(loopItem, KEY_OWNER, pUUID.toString());
                pdcSet(loopItem, KEY_CODES, codeText);
                p.getInventory().setItem(slot, loopItem);
                Vars.setTemp("wealthAmp::expires::" + id, exp);
            }
        }
    }

    /** WealthAmpEnchantInventory */
    static void wealthAmpEnchantInventory(Player p, boolean upgradePowerFour) {
        for (int slot = 0; slot < p.getInventory().getSize(); slot++) {
            ItemStack it = p.getInventory().getItem(slot);
            if (it == null || it.getType() == Material.AIR) continue;
            if (it.getEnchantments().isEmpty()) continue;
            String ampId = wealthAmpTagId(it);
            if (ampId.isEmpty()) continue;
            if (Vars.isSet("wealthAmp::applied::" + ampId)) continue;
            upgrade(it, Enchantment.SHARPNESS, 5, 6);
            upgrade(it, Enchantment.SHARPNESS, 4, 5);
            upgrade(it, Enchantment.SHARPNESS, 3, 4);
            upgrade(it, Enchantment.UNBREAKING, 3, 4);
            upgrade(it, Enchantment.MENDING, 1, 2);
            upgrade(it, Enchantment.PROTECTION, 4, 5);
            upgrade(it, Enchantment.PROTECTION, 3, 4);
            upgrade(it, Enchantment.PROJECTILE_PROTECTION, 4, 5);
            upgrade(it, Enchantment.FIRE_PROTECTION, 4, 5);
            upgrade(it, Enchantment.BLAST_PROTECTION, 4, 5);
            upgrade(it, Enchantment.LOOTING, 3, 4);
            upgrade(it, Enchantment.SWEEPING_EDGE, 3, 4);
            upgrade(it, Enchantment.FIRE_ASPECT, 2, 3);
            upgrade(it, Enchantment.DEPTH_STRIDER, 3, 4);
            upgrade(it, Enchantment.FEATHER_FALLING, 4, 5);
            upgrade(it, Enchantment.SWIFT_SNEAK, 3, 4);
            upgrade(it, Enchantment.SOUL_SPEED, 3, 4);
            upgrade(it, Enchantment.RESPIRATION, 3, 4);
            upgrade(it, Enchantment.AQUA_AFFINITY, 1, 2);
            upgrade(it, Enchantment.THORNS, 3, 4);
            upgrade(it, Enchantment.EFFICIENCY, 5, 6);
            upgrade(it, Enchantment.FORTUNE, 3, 4);
            upgrade(it, Enchantment.SILK_TOUCH, 1, 2);
            upgrade(it, Enchantment.POWER, 5, 6);
            if (upgradePowerFour) upgrade(it, Enchantment.POWER, 4, 5);
            upgrade(it, Enchantment.INFINITY, 1, 2);
            upgrade(it, Enchantment.FLAME, 1, 2);
            upgrade(it, Enchantment.MULTISHOT, 1, 2);
            upgrade(it, Enchantment.PUNCH, 2, 3);
            upgrade(it, Enchantment.QUICK_CHARGE, 3, 4);
            upgrade(it, Enchantment.LURE, 3, 4);
            upgrade(it, Enchantment.LUCK_OF_THE_SEA, 3, 4);
            upgrade(it, Enchantment.LOYALTY, 3, 4);
            upgrade(it, Enchantment.IMPALING, 5, 6);
            upgrade(it, Enchantment.RIPTIDE, 3, 4);
            upgrade(it, Enchantment.CHANNELING, 1, 2);
            upgrade(it, Enchantment.PIERCING, 4, 5);
            p.getInventory().setItem(slot, it);
            Vars.set("wealthAmp::applied::" + ampId, true);
        }
    }

    static void upgrade(ItemStack it, Enchantment e, int from, int to) {
        if (it == null || e == null || to <= 0) return;
        if (it.containsEnchantment(e) && it.getEnchantmentLevel(e) == from) {
            it.addUnsafeEnchantment(e, to);
        }
    }

    /** WealthAmpRestoreItem */
    static ItemStack wealthAmpRestoreItem(ItemStack i, boolean force) {
        if (i == null || i.getType() == Material.AIR) return i;
        String id = wealthAmpTagId(i);
        if (id.isEmpty()) return i;

        String itemEpoch = pdcGet(i, KEY_EPOCH);
        String ownerId = pdcGet(i, KEY_OWNER);
        String codeText = pdcGet(i, KEY_CODES);

        // legacy lore fallback
        if (itemEpoch == null || codeText == null) {
            ItemMeta meta = i.getItemMeta();
            if (meta != null && meta.hasLore()) {
                for (Component line : meta.lore()) {
                    String l = Text.plain(line);
                    if (l.startsWith("WAMP#")) {
                        String[] parts = l.split("#", -1);
                        if (parts.length >= 5 && parts[2].equals(id)) {
                            itemEpoch = parts[1];
                            ownerId = parts[3];
                            codeText = parts[4];
                            break;
                        }
                    }
                }
            }
        }

        if (!force) {
            if (Objects.equals(itemEpoch, ampSession)) {
                Object exp = Vars.getTemp("wealthAmp::expires::" + id);
                if (exp instanceof java.time.Instant inst && inst.isAfter(java.time.Instant.now())) {
                    return i; // still amplified this session — leave untouched
                }
            }
        }

        if (codeText != null) {
            for (String code : codeText.split(",")) {
                applyCode(i, code);
            }
        }

        // strip WAMP# lore lines
        ItemMeta meta = i.getItemMeta();
        if (meta != null && meta.hasLore()) {
            List<Component> clean = new ArrayList<>();
            for (Component line : meta.lore()) {
                if (!Text.plain(line).startsWith("WAMP#")) clean.add(line);
            }
            if (!clean.isEmpty()) meta.lore(clean);
            else meta.lore(null);
            i.setItemMeta(meta);
        }
        pdcDelete(i, KEY_ID);
        pdcDelete(i, KEY_EPOCH);
        pdcDelete(i, KEY_OWNER);
        pdcDelete(i, KEY_CODES);
        Vars.deleteTemp("wealthAmp::expires::" + id);
        Vars.delete("wealthAmp::applied::" + id);
        return i;
    }

    static void applyCode(ItemStack i, String code) {
        switch (code) {
            case "sh5" -> setIfPresent(i, Enchantment.SHARPNESS, 5);
            case "sh4" -> setIfPresent(i, Enchantment.SHARPNESS, 4);
            case "sh3" -> setIfPresent(i, Enchantment.SHARPNESS, 3);
            case "un3" -> setIfPresent(i, Enchantment.UNBREAKING, 3);
            case "me1" -> setIfPresent(i, Enchantment.MENDING, 1);
            case "pr4" -> setIfPresent(i, Enchantment.PROTECTION, 4);
            case "pr3" -> setIfPresent(i, Enchantment.PROTECTION, 3);
            case "pp4" -> setIfPresent(i, Enchantment.PROJECTILE_PROTECTION, 4);
            case "fp4" -> setIfPresent(i, Enchantment.FIRE_PROTECTION, 4);
            case "bp4" -> setIfPresent(i, Enchantment.BLAST_PROTECTION, 4);
            case "lo3" -> setIfPresent(i, Enchantment.LOOTING, 3);
            case "sw3" -> setIfPresent(i, Enchantment.SWEEPING_EDGE, 3);
            case "fa2" -> setIfPresent(i, Enchantment.FIRE_ASPECT, 2);
            case "ds3" -> setIfPresent(i, Enchantment.DEPTH_STRIDER, 3);
            case "ff4" -> setIfPresent(i, Enchantment.FEATHER_FALLING, 4);
            case "ss3" -> setIfPresent(i, Enchantment.SWIFT_SNEAK, 3);
            case "so3" -> setIfPresent(i, Enchantment.SOUL_SPEED, 3);
            case "re3" -> setIfPresent(i, Enchantment.RESPIRATION, 3);
            case "aa1" -> setIfPresent(i, Enchantment.AQUA_AFFINITY, 1);
            case "th3" -> setIfPresent(i, Enchantment.THORNS, 3);
            case "ef5" -> setIfPresent(i, Enchantment.EFFICIENCY, 5);
            case "fo3" -> setIfPresent(i, Enchantment.FORTUNE, 3);
            case "st1" -> setIfPresent(i, Enchantment.SILK_TOUCH, 1);
            case "po5" -> setIfPresent(i, Enchantment.POWER, 5);
            case "po4" -> setIfPresent(i, Enchantment.POWER, 4);
            case "in1" -> setIfPresent(i, Enchantment.INFINITY, 1);
            case "fl1" -> setIfPresent(i, Enchantment.FLAME, 1);
            case "mu1" -> setIfPresent(i, Enchantment.MULTISHOT, 1);
            case "pu2" -> setIfPresent(i, Enchantment.PUNCH, 2);
            case "qc3" -> setIfPresent(i, Enchantment.QUICK_CHARGE, 3);
            case "lu3" -> setIfPresent(i, Enchantment.LURE, 3);
            case "ls3" -> setIfPresent(i, Enchantment.LUCK_OF_THE_SEA, 3);
            case "ly3" -> setIfPresent(i, Enchantment.LOYALTY, 3);
            case "im5" -> setIfPresent(i, Enchantment.IMPALING, 5);
            case "ri3" -> setIfPresent(i, Enchantment.RIPTIDE, 3);
            case "ch1" -> setIfPresent(i, Enchantment.CHANNELING, 1);
            case "pi4" -> setIfPresent(i, Enchantment.PIERCING, 4);
            default -> { }
        }
    }

    /** Skript: `if i is enchanted with X: enchant i with X N` (any-level gate). */
    static void setIfPresent(ItemStack i, Enchantment e, int lvl) {
        if (i == null || e == null || lvl <= 0) return;
        if (i.containsEnchantment(e)) i.addUnsafeEnchantment(e, lvl);
    }

    /** WealthAmpSweepPlayer */
    static boolean wealthAmpSweepPlayer(Player p) {
        UUID pUUID = p.getUniqueId();
        boolean hasTagged = false;
        for (int slot = 0; slot < p.getInventory().getSize(); slot++) {
            ItemStack it = p.getInventory().getItem(slot);
            if (it == null) continue;
            if (!wealthAmpTagId(it).isEmpty()) {
                boolean force = !wealthAmpOwnerId(it).equals(pUUID.toString());
                it = wealthAmpRestoreItem(it, force);
                p.getInventory().setItem(slot, it);
            }
            if (!wealthAmpTagId(it).isEmpty()) hasTagged = true;
        }
        Inventory open = p.getOpenInventory().getTopInventory();
        for (int slot = 0; slot < open.getSize(); slot++) {
            ItemStack it = open.getItem(slot);
            if (it == null) continue;
            if (!wealthAmpTagId(it).isEmpty()) {
                it = wealthAmpRestoreItem(it, false);
                open.setItem(slot, it);
            }
            if (!wealthAmpTagId(it).isEmpty()) hasTagged = true;
        }
        return hasTagged;
    }

    /** WealthAmpRestore */
    static void wealthAmpRestore(Player p, boolean force) {
        UUID pUUID = p.getUniqueId();
        for (int slot = 0; slot < p.getInventory().getSize(); slot++) {
            ItemStack it = p.getInventory().getItem(slot);
            if (it == null || wealthAmpTagId(it).isEmpty()) continue;
            p.getInventory().setItem(slot, wealthAmpRestoreItem(it, force));
        }
        if (force) {
            Vars.deleteTemp("wealthAmp::active::" + pUUID);
            Vars.deleteTemp("wealthAmp::playerExpires::" + pUUID);
            Vars.deleteTemp("wealthAmp::playerSession::" + pUUID);
            AMP_ACTIVE.remove(pUUID);
        } else {
            Object exp = Vars.getTemp("wealthAmp::playerExpires::" + pUUID);
            if (exp instanceof java.time.Instant inst && inst.isBefore(java.time.Instant.now())) {
                Vars.deleteTemp("wealthAmp::active::" + pUUID);
                Vars.deleteTemp("wealthAmp::playerExpires::" + pUUID);
                Vars.deleteTemp("wealthAmp::playerSession::" + pUUID);
                AMP_ACTIVE.remove(pUUID);
            } else if (exp == null) {
                AMP_ACTIVE.remove(pUUID);
            }
        }
    }
}
