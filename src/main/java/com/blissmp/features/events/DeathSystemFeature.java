package com.blissmp.features.events;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.BlissGemOps;
import com.blissmp.features.EnergyBottleFeature;
import com.blissmp.hooks.ActionBars;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conversion of {@code Events and Lore/death_system.sk} — player death gem
 * energy exchange, gem preservation, shattered advancement check, and
 * skull/lightning/wither-sound flourish.
 *
 * <p>Guarantees on every non-cancelled player death:</p>
 * <ul>
 *   <li>Every gem carried by the victim (inventory, offhand, armor, cursor, or
 *       drops) is stripped from {@code event.getDrops()} and preserved via
 *       Paper's {@link PlayerDeathEvent#getItemsToKeep()} plus a non-duplicating
 *       respawn/join recovery guard (or updated in-place when
 *       {@code keepInventory} is enabled).</li>
 *   <li>Each standard energy gem loses at most {@code 1} energy (down to
 *       {@code 0}), never corrupted by empty/non-gem slots or attacker energy.
 *       Gold Gems and Fire Binding Vow gems never lose energy or drop
 *       upgraders.</li>
 *   <li>At most {@code 1} energy transfer happens per death: a PvP killer with
 *       a standard gem at energy {@code 1..9} gains {@code +1} energy (including
 *       {@code 9 -> 10}) with {@code 0} bottles dropped; otherwise (maxed
 *       {@code 10}, broken {@code 0}, no standard gem, {@code NoGem::}, self-kill,
 *       or PvE death) exactly {@code 1} properly tagged energy bottle drops —
 *       never multiple bottles for multiple gems.</li>
 * </ul>
 */
public final class DeathSystemFeature implements Feature {

    private BlissMP plugin;
    private Listener listener;
    private final Map<UUID, List<ItemStack>> pendingRespawnGems = new ConcurrentHashMap<>();

    @Override
    public String name() {
        return "Events and Lore/death_system.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        listener = new DeathListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        pendingRespawnGems.clear();
    }

    // ------------------------------------------------------------------
    // Pure decision helpers (package/public static for headless JUnit 5)
    // ------------------------------------------------------------------

    /** Outcome of the single energy exchange allowed per player death. */
    public enum ExchangeType {
        /** Victim lost no energy (or victim had {@code NoGem::}): no gain, no bottle. */
        NONE,
        /** Attacker's standard gem at {@code targetGemIndex} upgrades to {@code newEnergy}. */
        GAIN_ENERGY,
        /** Drop exactly one 60-minute energy bottle at the victim's death location. */
        DROP_SINGLE_BOTTLE
    }

    /** Deterministic result of resolving killer/victim death energy exchange. */
    public record AttackerExchange(ExchangeType type, int targetGemIndex, int newEnergy) {
        public static final AttackerExchange NONE =
                new AttackerExchange(ExchangeType.NONE, -1, -1);
        public static final AttackerExchange DROP_SINGLE_BOTTLE =
                new AttackerExchange(ExchangeType.DROP_SINGLE_BOTTLE, -1, -1);
    }

    /**
     * Computes a victim standard gem's post-death energy (always decreases by 1,
     * clamped to {@code 0..10}; unchanged when protected by Vow).
     */
    public static int nextVictimEnergy(int currentEnergy, boolean isVow) {
        int clamped = Math.max(0, Math.min(Bliss.MAX_ENERGY, currentEnergy));
        if (isVow) {
            return clamped;
        }
        return Math.max(0, clamped - 1);
    }

    /**
     * Resolves the single killer/victim energy exchange for a player death.
     *
     * <p>Conserves energy strictly: at most one attacker gem gains {@code +1}
     * (when its energy is in {@code 1..9}, upgrading up to {@code 10}) with
     * {@code 0} bottles dropped; otherwise if the victim actually lost energy,
     * exactly {@code 1} energy bottle drops.</p>
     */
    public static AttackerExchange resolveAttackerExchange(
            boolean victimLostEnergy,
            boolean isPvpKill,
            boolean attackerNoGem,
            boolean victimNoGem,
            List<Integer> attackerStandardGemEnergies) {
        if (!victimLostEnergy || victimNoGem) {
            return AttackerExchange.NONE;
        }
        if (isPvpKill && !attackerNoGem && attackerStandardGemEnergies != null) {
            for (int i = 0; i < attackerStandardGemEnergies.size(); i++) {
                Integer energy = attackerStandardGemEnergies.get(i);
                if (energy != null && energy >= 1 && energy < Bliss.MAX_ENERGY) {
                    return new AttackerExchange(ExchangeType.GAIN_ENERGY, i, energy + 1);
                }
            }
        }
        return AttackerExchange.DROP_SINGLE_BOTTLE;
    }

    /**
     * Multiset subtraction {@code expected - present} used by the respawn/join
     * recovery guard so missing gems are restored without ever duplicating gems
     * already preserved by Paper's {@code event.getItemsToKeep()}.
     */
    public static List<String> computeMissingGemIdentities(
            List<String> expectedIdentities,
            List<String> presentIdentities) {
        List<String> remaining = new ArrayList<>();
        if (presentIdentities != null) {
            remaining.addAll(presentIdentities);
        }
        List<String> missing = new ArrayList<>();
        if (expectedIdentities == null) {
            return missing;
        }
        for (String expected : expectedIdentities) {
            if (!remaining.remove(expected)) {
                missing.add(expected);
            }
        }
        return missing;
    }

    /** Consume up to requested matching units and return the unmatched remainder. */
    public static int consumeAvailableGemUnits(Map<String, Integer> available, String identity, int requested) {
        int count = Math.max(0, requested);
        int present = Math.max(0, available.getOrDefault(identity, 0));
        int matched = Math.min(count, present);
        if (matched != 0) available.put(identity, present - matched);
        return count - matched;
    }

    /** Different Gold variants must not mask one another during death recovery. */
    public static String goldIdentity(boolean awakened) { return awakened ? "gold:awakened" : "gold"; }

    /**
     * Returns whether a victim's gem should drop a Tier-2 Upgrader on death.
     * Only standard Tier-2 gems drop upgraders, and only when not Vow-protected
     * and {@code keepInventory} is {@code false}.
     */
    static boolean shouldDropUpgrader(ItemStack item, boolean hasVow, boolean keepInventory) {
        return !keepInventory
                && !hasVow
                && Bliss.isStandardEnergyGem(item)
                && Bliss.getTier(item) == 2;
    }

    /** Stable identity string for matching gems across death and respawn. */
    static String gemIdentity(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return "";
        }
        if (Bliss.isGoldGem(item)) {
            return goldIdentity(Bliss.isAwakenedGoldGem(item));
        }
        String gem = Bliss.getGem(item);
        if (gem != null && !gem.isEmpty()) {
            return gem;
        }
        return item.getType().name();
    }

    // ------------------------------------------------------------------
    // shared display/drop helpers
    // ------------------------------------------------------------------

    static String gemLabel(String gem) {
        if (gem == null) {
            return null;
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
            default -> null;
        };
    }

    /** The {@code {_energymsg}} ladder (energy -> status line). */
    static String energyMsg(int energy) {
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

    /** Drops a single 60-minute PDC-tagged energy bottle at the victim's location. */
    private static void dropEnergyBottle(Player victim) {
        ItemStack bottle = EnergyBottleFeature.createEnergyBottle(victim.getName(), 60);
        bottle.setAmount(1);
        victim.getWorld().dropItemNaturally(victim.getLocation(), bottle);
    }

    /** Captures where a victim's gem came from so {@code keepInventory} can update it in place. */
    private record CapturedGem(int inventorySlot, boolean fromCursor, ItemStack item) { }

    // ------------------------------------------------------------------
    // listener — death handling, respawn recovery, shattered, flourish
    // ------------------------------------------------------------------

    private final class DeathListener implements Listener {

        // ---- handler 1: gem preservation + energy exchange -------------

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            Player attacker = victim.getKiller();
            UUID victimUuid = victim.getUniqueId();
            String victimId = victimUuid.toString();
            boolean keepInventory = event.getKeepInventory();
            boolean victimNoGem = Vars.isSet("NoGem::" + victimId);

            // Phase 1: Capture EVERY gem the victim carries (inventory, offhand,
            // armor, cursor) and strip ALL gems from event.getDrops() so none can
            // ever fall on the ground or disappear.
            List<CapturedGem> capturedGems = new ArrayList<>();
            Map<String, Integer> capturedUnits = new HashMap<>();
            PlayerInventory victimInv = victim.getInventory();
            ItemStack[] victimContents = victimInv.getContents();
            for (int slot = 0; slot < victimContents.length; slot++) {
                ItemStack item = victimContents[slot];
                if (item != null && !item.getType().isAir() && Bliss.isGem(item)) {
                    capturedGems.add(new CapturedGem(slot, false, item.clone()));
                    capturedUnits.merge(gemIdentity(item), item.getAmount(), Integer::sum);
                }
            }
            ItemStack cursor = victim.getItemOnCursor();
            if (cursor != null && !cursor.getType().isAir() && Bliss.isGem(cursor)) {
                capturedGems.add(new CapturedGem(-1, true, cursor.clone()));
                capturedUnits.merge(gemIdentity(cursor), cursor.getAmount(), Integer::sum);
            }

            List<ItemStack> strippedDropGems = new ArrayList<>();
            Iterator<ItemStack> dropIt = event.getDrops().iterator();
            while (dropIt.hasNext()) {
                ItemStack drop = dropIt.next();
                if (drop != null && !drop.getType().isAir() && Bliss.isGem(drop)) {
                    strippedDropGems.add(drop.clone());
                    dropIt.remove();
                }
            }

            // Reconcile any gem that appeared ONLY in event.getDrops() (e.g. a
            // cursor item already moved into drops) without double-counting gems
            // already captured from the victim's inventory/cursor.
            Map<String, Integer> unmatchedCaptured = new HashMap<>(capturedUnits);
            for (ItemStack dropGem : strippedDropGems) {
                int extra = consumeAvailableGemUnits(unmatchedCaptured, gemIdentity(dropGem), dropGem.getAmount());
                if (extra > 0) {
                    ItemStack copy = dropGem.clone();
                    copy.setAmount(extra);
                    capturedGems.add(new CapturedGem(-1, false, copy));
                }
            }

            boolean hasVow = false;
            for (CapturedGem cg : capturedGems) {
                if ("VowGem".equals(Bliss.getGem(cg.item()))) {
                    hasVow = true;
                    break;
                }
            }

            // Phase 2: Transform each captured victim gem independently (no shared
            // energyBox, no AIR corruption, Gold/Vow exempt from energy/upgrader loss).
            boolean victimLostEnergy = false;
            List<CapturedGem> returnedEntries = new ArrayList<>(capturedGems.size());

            for (CapturedGem cg : capturedGems) {
                ItemStack gemItem = cg.item();
                String gemName = Bliss.getGem(gemItem);

                if ("VowGem".equals(gemName)) {
                    Object vowTemplate = Vars.getTemp("Bliss.Fire.Vow");
                    ItemStack returned = (vowTemplate instanceof ItemStack t)
                            ? t.clone() : gemItem.clone();
                    returned.setAmount(gemItem.getAmount());
                    returnedEntries.add(new CapturedGem(cg.inventorySlot(), cg.fromCursor(), returned));
                    continue;
                }

                if (Bliss.isGoldGem(gemItem)) {
                    ItemStack returned = gemItem.clone();
                    returned.setAmount(gemItem.getAmount());
                    returnedEntries.add(new CapturedGem(cg.inventorySlot(), cg.fromCursor(), returned));
                    continue;
                }

                if (Bliss.isStandardEnergyGem(gemItem)) {
                    if (shouldDropUpgrader(gemItem, hasVow, keepInventory)) {
                        Object upgrader = Vars.getTemp("upgrader");
                        if (upgrader instanceof ItemStack u) {
                            ItemStack upDrop = u.clone();
                            upDrop.setAmount(1);
                            event.getDrops().add(upDrop);
                        }
                    }

                    Integer rawEnergy = Bliss.getEnergy(gemItem);
                    int currentEnergy;
                    if (rawEnergy != null) {
                        currentEnergy = Math.max(0, Math.min(Bliss.MAX_ENERGY, rawEnergy));
                    } else {
                        currentEnergy = Math.max(0, Math.min(Bliss.MAX_ENERGY,
                                (int) Math.round(Vars.getDouble("Energy::" + victimId, 5))));
                    }

                    int newEnergy = victimNoGem
                            ? currentEnergy
                            : nextVictimEnergy(currentEnergy, hasVow);

                    if (!victimNoGem && !hasVow && newEnergy < currentEnergy) {
                        victimLostEnergy = true;
                        Vars.set("Energy::" + victimId, newEnergy);
                        Text.send(victim, "<##B8FFFB>You lost &cenergy<##B8FFFB>, your gem is now at "
                                + energyMsg(newEnergy));
                    } else if (!victimNoGem && !hasVow && currentEnergy == 0) {
                        Vars.set("Energy::" + victimId, 0);
                    }

                    int currentTier = Bliss.getTier(gemItem);
                    int targetTier = (keepInventory || hasVow) ? currentTier : 1;
                    ItemStack template = Bliss.gemTemplate(gemName, targetTier, newEnergy);
                    ItemStack returned = template != null ? template : gemItem.clone();
                    returned.setAmount(gemItem.getAmount());
                    returnedEntries.add(new CapturedGem(cg.inventorySlot(), cg.fromCursor(), returned));
                    continue;
                }

                // Any other unrecognized gem matching Bliss.isGem: preserve intact.
                ItemStack fallback = gemItem.clone();
                fallback.setAmount(gemItem.getAmount());
                returnedEntries.add(new CapturedGem(cg.inventorySlot(), cg.fromCursor(), fallback));
            }

            // Victim had no gems at all: preserve stored Energy:: decrement without
            // granting free killer energy or dropping free energy bottles.
            if (capturedGems.isEmpty() && !victimNoGem && !hasVow) {
                Object stored = Vars.get("Energy::" + victimId);
                if (stored instanceof Number n) {
                    int energy = Math.max(0, Math.min(Bliss.MAX_ENERGY, n.intValue() - 1));
                    Vars.set("Energy::" + victimId, energy);
                    Text.send(victim, "<##B8FFFB>You lost &cenergy<##B8FFFB>, your N/A <##B8FFFB>gem is now at "
                            + energyMsg(energy));
                }
            }

            // Phase 3: Resolve the SINGLE killer/victim energy exchange (at most
            // +1 attacker energy OR 1 energy bottle drop — never 9 bottles).
            boolean isPvpKill = attacker != null && !attacker.equals(victim);
            boolean attackerNoGem = isPvpKill && Vars.isSet("NoGem::" + attacker.getUniqueId());

            List<Integer> attackerGemSlots = new ArrayList<>();
            List<Integer> attackerGemEnergies = new ArrayList<>();
            ItemStack[] attackerContents = isPvpKill
                    ? attacker.getInventory().getContents() : null;
            if (attackerContents != null) {
                for (int slot = 0; slot < attackerContents.length; slot++) {
                    ItemStack item = attackerContents[slot];
                    if (Bliss.isStandardEnergyGem(item)) {
                        Integer e = Bliss.getEnergy(item);
                        if (e != null && e >= 0 && e <= Bliss.MAX_ENERGY) {
                            attackerGemSlots.add(slot);
                            attackerGemEnergies.add(e);
                        }
                    }
                }
            }

            AttackerExchange exchange = resolveAttackerExchange(
                    victimLostEnergy, isPvpKill, attackerNoGem, victimNoGem, attackerGemEnergies);

            if (exchange.type() == ExchangeType.GAIN_ENERGY && attacker != null && attackerContents != null) {
                int targetSlot = attackerGemSlots.get(exchange.targetGemIndex());
                ItemStack targetGem = attackerContents[targetSlot];
                String gemName = Bliss.getGem(targetGem);
                int tier = Bliss.getTier(targetGem);
                int newEnergy = exchange.newEnergy();
                ItemStack upgraded = Bliss.gemTemplate(gemName, tier, newEnergy);
                if (upgraded != null) {
                    attacker.getInventory().setItem(targetSlot, upgraded);
                } else {
                    Bliss.setEnergy(attacker, newEnergy);
                }
                Vars.set("Energy::" + attacker.getUniqueId(), newEnergy);
                ActionBars.refreshPlayer(attacker);
                if (newEnergy >= Bliss.MAX_ENERGY) {
                    BlissGemOps.advance(attacker, "bliss/overflowing");
                }
                String label = gemLabel(gemName);
                Text.send(attacker, "<##B8FFFB>You &agained <##B8FFFB>energy, your "
                        + (label == null ? "" : label)
                        + " <##B8FFFB>gem is now at " + energyMsg(newEnergy));
            } else if (exchange.type() == ExchangeType.DROP_SINGLE_BOTTLE) {
                dropEnergyBottle(victim);
            }

            // Phase 4: Preserve gems and keep an in-memory respawn recovery snapshot.
            if (!returnedEntries.isEmpty()) {
                if (keepInventory) {
                    for (CapturedGem entry : returnedEntries) {
                        if (entry.inventorySlot() >= 0) {
                            victimInv.setItem(entry.inventorySlot(), entry.item().clone());
                        } else if (entry.fromCursor()) {
                            victim.setItemOnCursor(entry.item().clone());
                        } else {
                            Map<Integer, ItemStack> overflow = victimInv.addItem(entry.item().clone());
                            for (ItemStack rem : overflow.values()) {
                                victim.getWorld().dropItemNaturally(victim.getLocation(), rem);
                            }
                        }
                    }
                    ActionBars.refreshPlayer(victim);
                } else {
                    List<ItemStack> recoverySnapshot = new ArrayList<>(returnedEntries.size());
                    for (CapturedGem entry : returnedEntries) {
                        ItemStack kept = entry.item().clone();
                        event.getItemsToKeep().add(kept);
                        recoverySnapshot.add(kept.clone());
                    }
                    pendingRespawnGems.put(victimUuid, recoverySnapshot);
                }
            }
        }

        /**
         * Verifies that every expected gem is present in the live respawned
         * player's inventory and restores missing gem units by identity (e.g. if
         * another plugin cleared {@code event.getItemsToKeep()}). This is an
         * in-memory guard, not crash-durable or an exact custom-metadata comparison.
         * It retains the recovery entry while the player is offline or dead.
         */
        private void verifyAndRestorePendingGems(UUID playerId) {
            List<ItemStack> expected = pendingRespawnGems.get(playerId);
            if (expected == null || expected.isEmpty()) {
                pendingRespawnGems.remove(playerId);
                return;
            }
            Player live = Bukkit.getPlayer(playerId);
            if (live == null || !live.isOnline() || live.isDead()) {
                return;
            }

            Map<String, Integer> presentUnits = new HashMap<>();
            for (ItemStack item : live.getInventory().getContents()) {
                if (item != null && !item.getType().isAir() && Bliss.isGem(item)) {
                    presentUnits.merge(gemIdentity(item), item.getAmount(), Integer::sum);
                }
            }
            ItemStack cursor = live.getItemOnCursor();
            if (cursor != null && !cursor.getType().isAir() && Bliss.isGem(cursor)) {
                presentUnits.merge(gemIdentity(cursor), cursor.getAmount(), Integer::sum);
            }

            boolean restored = false;
            for (ItemStack item : expected) {
                int missing = consumeAvailableGemUnits(presentUnits, gemIdentity(item), item.getAmount());
                if (missing == 0) continue;
                ItemStack replacement = item.clone();
                replacement.setAmount(missing);
                Map<Integer, ItemStack> overflow = live.getInventory().addItem(replacement);
                for (ItemStack rem : overflow.values()) {
                    live.getWorld().dropItemNaturally(live.getLocation(), rem);
                }
                restored = true;
            }
            if (restored) ActionBars.refreshPlayer(live);

            pendingRespawnGems.remove(playerId);
        }

        @EventHandler(priority = EventPriority.HIGH)
        public void onRespawn(PlayerRespawnEvent event) {
            UUID uuid = event.getPlayer().getUniqueId();
            if (pendingRespawnGems.containsKey(uuid)) {
                Bukkit.getScheduler().runTaskLater(plugin,
                        () -> verifyAndRestorePendingGems(uuid), 1L);
            }
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            if (pendingRespawnGems.containsKey(uuid) && !player.isDead()) {
                verifyAndRestorePendingGems(uuid);
            }
        }

        // ---- handler 2: shattered advancement (2 seconds later) --------

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDeathShattered(PlayerDeathEvent event) {
            UUID victimId = event.getEntity().getUniqueId();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Player online = Bukkit.getPlayer(victimId);
                if (online == null || !online.isOnline()) {
                    return;
                }
                for (ItemStack item : online.getInventory().getContents()) {
                    if (Bliss.isStandardEnergyGem(item)) {
                        Integer energy = Bliss.getEnergy(item);
                        if (energy != null && energy == 0) {
                            BlissGemOps.advance(online, "bliss/shattered");
                            break;
                        }
                    }
                }
            }, 40L);
        }

        // ---- handler 3: skull drop, lightning, wither sound ------------

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDeathFlourish(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            Location loc = victim.getLocation();
            if (loc.getWorld() == null) {
                return;
            }

            ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
            var profile = Bukkit.createProfile(victim.getUniqueId(), victim.getName());
            var meta = (SkullMeta) skull.getItemMeta();
            if (meta != null) {
                meta.setPlayerProfile(profile);
                skull.setItemMeta(meta);
            }
            loc.getWorld().dropItemNaturally(loc, skull);

            loc.getWorld().strikeLightningEffect(loc);

            var sound = net.kyori.adventure.sound.Sound.sound(
                    net.kyori.adventure.key.Key.key("entity.wither.spawn"),
                    net.kyori.adventure.sound.Sound.Source.MASTER, 3f, 2f);
            for (Player p : loc.getWorld().getPlayers()) {
                if (p.getLocation().distance(loc) <= 25) {
                    p.playSound(sound, (float) loc.getX(), (float) loc.getY(),
                            (float) loc.getZ());
                }
            }
        }
    }
}
