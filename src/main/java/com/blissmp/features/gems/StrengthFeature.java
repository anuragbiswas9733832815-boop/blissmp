package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.ActionBarsFeature;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.features.particles.LineParticlesFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Conversion of {@code Gems/strength.sk} — the Strength gem: the Bounty
 * Hunter (target picker → hopper deposit of the target's items → timed
 * trail + proximity alert action bars), Frailer (weakening + draining
 * boss bar + {@code strengthLine}), Nullify (AOE potion strip with a
 * per-caster drain bar and potion-use lockout), Chad Strength (solo/group
 * crit amplifier with smoke patterns), and the Bloodthorns low-health
 * damage bonus.
 *
 * <p>Skript quirks kept: the skull fill opens one player per tick; the
 * deposit hopper validates heads (owner) and named items on close and on
 * every click/drag; {@code strength.cooldown4.*} is written although
 * nothing reads it; the Frailer bar drains0.25%/tick for400 ticks and
 * uses a temporary armor modifier rather than overwriting the victim's armor base; the group-Chad
 * counter is never incremented (always smoke); {@code hit is critical}
 * has no Bukkit equivalent and is a no-op — the counter arithmetic still
 * runs.</p>
 */
public final class StrengthFeature implements Feature {

    public static final String GUI_TARGET = "&8Select Target";
    public static final String GUI_DEPOSIT =
            "&8Place Items Belonging To Target";
    static final String GUI_TARGET_PLAIN = "Select Target";
    static final String GUI_DEPOSIT_PLAIN = "Place Items Belonging To Target";

    private static final NamespacedKey BOUNTY_OWNER_UUID =
            new NamespacedKey("blissmp", "bounty_owner_uuid");
    private static final NamespacedKey BOUNTY_OWNER_NAME =
            new NamespacedKey("blissmp", "bounty_owner_name");
    private static final NamespacedKey BOUNTY_PICKER_UUID =
            new NamespacedKey("blissmp", "bounty_picker_uuid");

    private Listener listener;
    private boolean active;
    private final StrengthBountyDropPending pendingOwnerTags = new StrengthBountyDropPending();
    private BukkitTask chadTask;
    private final Map<UUID, FrailerLease> frailerLeases = new ConcurrentHashMap<>();

    private static final class FrailerLease {
        final Player victim;
        final String attackerId;
        final BossBar bar;
        final AttributeInstance armor;
        final AttributeModifier modifier;
        BukkitTask task;
        FrailerLease(Player victim, String attackerId, BossBar bar,
                     AttributeInstance armor, AttributeModifier modifier) {
            this.victim = victim;
            this.attackerId = attackerId;
            this.bar = bar;
            this.armor = armor;
            this.modifier = modifier;
        }
    }

    private void endFrailer(UUID id) {
        FrailerLease lease = frailerLeases.remove(id);
        if (lease == null) return;
        if (lease.task != null) lease.task.cancel();
        if (lease.armor != null && lease.modifier != null) lease.armor.removeModifier(lease.modifier);
        lease.victim.hideBossBar(lease.bar);
        String victimId = uuidKey(lease.victim);
        Vars.deleteTemp("-frailerbar::Attacker::" + lease.attackerId + "::Victim::" + victimId);
        Vars.deleteTemp("-StrengthFrailerActive::" + victimId + "::" + lease.attackerId);
        Vars.setTemp("-StrengthLine::" + lease.attackerId + "::" + victimId, false);
    }

    private void endFrailersFor(UUID victim) {
        for (Map.Entry<UUID, FrailerLease> entry : frailerLeases.entrySet()) {
            if (entry.getValue().victim.getUniqueId().equals(victim)) endFrailer(entry.getKey());
        }
    }

    /** GUI states — tracked explicitly alongside plain title matching. */
    private static final int MAX_BOUNTY_INVENTORIES = 512;
    private final Map<UUID, Inventory> targetGuis = new ConcurrentHashMap<>();
    private final Map<UUID, Inventory> depositGuis = new ConcurrentHashMap<>();
    private final Map<UUID, Inventory> bountyRecoveries = new ConcurrentHashMap<>();

    @Override
    public String name() {
        return "Gems/strength.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        active = true;
        listener = new StrengthListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        plugin.getCommands().register(testBountyHandler(), "testbounty");
        plugin.getCommands().register(checkTargetHandler(), "checktarget");
        plugin.getCommands().register(checkCounterHandler(), "checkcounter");
        plugin.getCommands().register(this::bountyRecoveryCommand, "bountyrecover");

        // every tick — Chad Strength smoke/dust patterns
        chadTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, () -> {
                    try { tickChad(); }
                    catch (RuntimeException ex) { warnStrengthVisual(ex); }
                }, 1L, 1L);
        com.blissmp.features.BlissCoreFeature.registerBountyHunterThing(
                StrengthFeature::bountyHunterThing);
    }

    @Override
    public void disable() {
        active = false;
        pendingOwnerTags.clear();
        closeBountyViewsForShutdown();
        archiveBountyDeposits();
        com.blissmp.features.BlissCoreFeature.registerBountyHunterThing(null);
        for (UUID id : List.copyOf(frailerLeases.keySet())) endFrailer(id);
        if (chadTask != null) {
            chadTask.cancel();
            chadTask = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private void closeBountyViewsForShutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                UUID id = player.getUniqueId();
                if (isDepositGui(id, player.getOpenInventory()) || isBountyRecoveryGui(id, player.getOpenInventory())) {
                    player.closeInventory();
                }
            } catch (RuntimeException ex) {
                BlissMP.getInstance().getLogger().severe("Could not close Bounty view for " + player.getUniqueId() + ": " + ex);
            }
        }
    }

    private void archiveBountyDeposits() {
        java.util.Set<UUID> owners = new java.util.HashSet<>(depositGuis.keySet());
        owners.addAll(bountyRecoveries.keySet());
        for (UUID id : owners) {
            try {
                Inventory open = depositGuis.get(id), retained = bountyRecoveries.get(id);
                boolean conflict = open != null && retained != null && !StrengthBountyGuiGate.matches(open, retained);
                Inventory inventory = retained != null ? retained : open;
                // Never snapshot a live view: after handlers unregister it could still be changed.
                boolean hasViewers = inventory != null && !inventory.getViewers().isEmpty();
                if (!StrengthBountyShutdownRules.canArchive(inventory != null, conflict, hasViewers)) {
                    BlissMP.getInstance().getLogger().severe("Bounty inventory unavailable, conflicting or still viewed for "
                            + id + "; no archive created. Inspect manually before reload.");
                    continue;
                }
                StrengthBountyArchive.save(id, inventory);
            } catch (RuntimeException ex) {
                BlissMP.getInstance().getLogger().severe("Could not archive Bounty deposit for " + id + ": " + ex);
            }
        }
    }

    private static String uuidKey(Player player) {
        return player.getUniqueId().toString();
    }

    private static void send(Player player, String legacy) {
        player.sendMessage(Text.mm(legacy));
    }

    private static void actionbar(Player player, String legacy) {
        player.sendActionBar(Text.mm(legacy));
    }

    private static boolean isTrue(Object v) {
        return Boolean.TRUE.equals(v);
    }

    private static int energyOf(ItemStack item) {
        Integer value = Bliss.getEnergy(item);
        return value == null ? 0 : value;
    }

    private static long nowSeconds() {
        return System.currentTimeMillis() / 1000L;
    }

    private static void sound(Player player, String key, float volume,
                              float pitch) {
        player.playSound(player.getLocation(), key, volume, pitch);
    }

    private static Color redDust() {
        return Color.fromRGB(241, 3, 3);
    }

    private static void drawDust(Location at, double ox, double oy,
                                 double oz, int count, Player forWhom) {
        Particle.DustOptions dust = new Particle.DustOptions(redDust(), 1);
        if (forWhom != null) {
            forWhom.spawnParticle(Particle.DUST, at, count, ox, oy, oz, 0,
                    dust);
        } else {
            at.getWorld().spawnParticle(Particle.DUST, at, count,
                    ox, oy, oz, 0, dust);
        }
    }

    private static void drawSmoke(Location at, double ox, double oy,
                                  double oz, Player forWhom) {
        if (forWhom != null) {
            forWhom.spawnParticle(Particle.SMOKE, at, 1, ox, oy, oz, 0);
        } else {
            at.getWorld().spawnParticle(Particle.SMOKE, at, 1,
                    ox, oy, oz, 0);
        }
    }

    /** True when {@code plainTitle} matches the Bounty Hunter target picker. */
    public static boolean matchesTargetGuiTitle(String plainTitle) {
        return GUI_TARGET_PLAIN.equals(plainTitle);
    }

    /** True when {@code plainTitle} matches the Bounty Hunter deposit hopper. */
    public static boolean matchesDepositGuiTitle(String plainTitle) {
        return GUI_DEPOSIT_PLAIN.equals(plainTitle);
    }

    private boolean isTargetPickerGui(UUID playerId, InventoryView view) {
        if (view == null) {
            return false;
        }
        return StrengthBountyGuiGate.matches(targetGuis.get(playerId), view.getTopInventory());
    }

    private boolean isDepositGui(UUID playerId, InventoryView view) {
        if (view == null) {
            return false;
        }
        return StrengthBountyGuiGate.matches(depositGuis.get(playerId), view.getTopInventory());
    }

    private boolean isBountyRecoveryGui(UUID playerId, InventoryView view) {
        return view != null && StrengthBountyGuiGate.matches(bountyRecoveries.get(playerId), view.getTopInventory());
    }

    private static boolean bountyRecoveryEmpty(Inventory inventory) {
        for (ItemStack item : inventory.getContents()) {
            if (item != null && !item.getType().isAir()) return false;
        }
        return true;
    }

    /** True when item-tag bounty tracking is enabled (defaults to {@code true}). */
    public static boolean isItemTagTrackEnabled() {
        Object flag = Vars.getTemp("-strength::bountyhunter::itemtagtrack");
        return flag == null || Boolean.TRUE.equals(flag);
    }

    /**
     * Stamps invisible PDC owner metadata on {@code item} if it is a normal
     * item without an existing owner tag (never touches Bliss gems, mythics,
     * player heads, or ritual items).
     */
    private static void tagOwnerIfUntagged(ItemStack item, Player owner) {
        if (!isItemTagTrackEnabled() || owner == null || item == null
                || item.getType().isAir()) {
            return;
        }
        Material type = item.getType();
        if (type == Material.PLAYER_HEAD || type == Material.NAUTILUS_SHELL
                || Bliss.isGem(item) || Bliss.isMythical(item)) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (!StrengthBountyOwnership.mayTag(pdc.has(BOUNTY_OWNER_UUID), pdc.has(BOUNTY_OWNER_NAME))) {
            return;
        }
        pdc.set(BOUNTY_OWNER_UUID, PersistentDataType.STRING,
                owner.getUniqueId().toString());
        pdc.set(BOUNTY_OWNER_NAME, PersistentDataType.STRING,
                owner.getName());
        item.setItemMeta(meta);
    }

    /** Skript {@code X belongs to player} (non-head items). */
    private static boolean belongsTo(ItemStack item, Player target) {
        if (!isItemTagTrackEnabled() || item == null || item.getType().isAir()
                || target == null) {
            return false;
        }
        if (!item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean hasUuid = pdc.has(BOUNTY_OWNER_UUID);
        boolean hasName = pdc.has(BOUNTY_OWNER_NAME);
        String taggedUuid = pdc.has(BOUNTY_OWNER_UUID, PersistentDataType.STRING)
                ? pdc.get(BOUNTY_OWNER_UUID, PersistentDataType.STRING) : null;
        String taggedName = pdc.has(BOUNTY_OWNER_NAME, PersistentDataType.STRING)
                ? pdc.get(BOUNTY_OWNER_NAME, PersistentDataType.STRING) : null;
        return StrengthBountyOwnership.tagged(hasUuid, taggedUuid, hasName, taggedName,
                target.getUniqueId(), target.getName());
    }

    /** True when {@code target} is far enough away to start a Bounty Hunter hunt. */
    public static boolean canStartBountyAtDistance(boolean sameWorld, double distanceBlocks) {
        return !sameWorld || distanceBlocks > 16.0;
    }

    /** Computes Bounty Hunter tracking duration in seconds for {@code validItemCount} items. */
    public static double bountyDurationSeconds(int validItemCount) {
        return Math.max(0, validItemCount) * 30.0;
    }

    private static void returnItemSafely(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.getType().isAir()) {
            return;
        }
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack.clone());
        for (ItemStack rem : overflow.values()) {
            if (rem != null && !rem.getType().isAir()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rem);
            }
        }
    }

    private static Player resolveTrackedTarget(UUID hunterUuid) {
        Object idObj = Vars.getTemp("-Tuuid::" + hunterUuid);
        if (idObj instanceof String raw) {
            try {
                Player live = Bukkit.getPlayer(UUID.fromString(raw));
                if (live != null) {
                    Vars.setTemp("-Tplayer::" + hunterUuid, live);
                    return live;
                }
            } catch (IllegalArgumentException ignored) {
                // fall through
            }
        }
        Object targetObj = Vars.getTemp("-Tplayer::" + hunterUuid);
        if (targetObj instanceof Player tracked) {
            Player live = Bukkit.getPlayer(tracked.getUniqueId());
            return live != null ? live : tracked;
        }
        return null;
    }

    /** Matches a player head by resolved skull-owner UUID, never by display name. */
    private static boolean isTargetHead(ItemStack item, Player target) {
        if (target == null || !isHead(item) || !item.hasItemMeta()) {
            return false;
        }
        if (!(item.getItemMeta() instanceof SkullMeta skull)) {
            return false;
        }
        com.destroystokyo.paper.profile.PlayerProfile profile = skull.getPlayerProfile();
        UUID profileId = profile != null ? profile.getId() : null;
        OfflinePlayer owner = profileId == null ? skull.getOwningPlayer() : null;
        return StrengthBountyOwnership.head(target.getUniqueId(), profileId,
                owner != null ? owner.getUniqueId() : null);
    }

    private static boolean isHead(ItemStack item) {
        return item != null && item.getType() == Material.PLAYER_HEAD;
    }

    /** {@code skull of player} for GUI slots / death drops. */
    private static ItemStack skullOf(Player player) {
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = skull.getItemMeta();
        if (meta instanceof SkullMeta skullMeta) {
            skullMeta.setPlayerProfile(Bukkit.createProfile(
                    player.getUniqueId(), player.getName()));
            skull.setItemMeta(skullMeta);
        }
        return skull;
    }

    /** {@code removePots(v, length)} — strip, wait, restore. */
    private static void removePots(Player victim, long millis) {
        List<PotionEffect> effects = new ArrayList<>(
                victim.getActivePotionEffects());
        victim.clearActivePotionEffects();
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            if (victim.isOnline()) {
                for (PotionEffect effect : effects) {
                    victim.addPotionEffect(effect);
                }
            }
        }, millis / 50L);
    }

    // ------------------------------------------------------------------
    // bounty system
    // ------------------------------------------------------------------

    /** Entry point for the Strength vow, using the same tracked picker and cooldown. */
    public void castVowBounty(Player player) {
        String key = "Bounty::" + uuidKey(player);
        if (!Bliss.canUsePower(key)) {
            send(player, "<##F10303>🔮 &cBounty Hunter is on cooldown for "
                    + Bliss.getActionBarCooldown(key));
            return;
        }
        openTargetPicker(player);
    }

    /** Energy-10 Strength vow Nullify; shares the Frailer cooldown. */
    public void castVowNullify(Player player) {
        String key = "Frailer::" + uuidKey(player);
        if (!Bliss.canUsePower(key)) {
            send(player, "<##F10303>🔮 &cNullify is on cooldown for " + Bliss.getActionBarCooldown(key));
            return;
        }
        send(player, "<##F10303>🔮 <##B8FFFB>You have used &f🤺<##F10303>Nullify &7(radius 5)");
        Bliss.blissSetCooldown(key, 120_000L, player);
        castNullify(player, 5);
    }

    /** Energy-10 Strength vow Chad uses the existing solo/group damage state. */
    public void castVowChad(Player player) {
        String key = "ChadStrength::" + uuidKey(player);
        if (!Bliss.canUsePower(key)) {
            send(player, "<##F10303>🔮 &cChad Strength is on cooldown for " + Bliss.getActionBarCooldown(key));
            return;
        }
        Entity target = player.getTargetEntity(5);
        if (target == null) activateChad(player, true);
        else activateChadGroup(player, target, true);
    }

    /** Open the target picker immediately (capped at 54 slots, zero race/leak). */
    private void openTargetPicker(Player player) {
        UUID hunterUuid = player.getUniqueId();
        if (bountyRecoveries.containsKey(hunterUuid)) {
            send(player, "&cWithdraw your retained Bounty deposit with /bountyrecover first.");
            return;
        }
        if (Vars.isSet(StrengthBountyArchive.key(hunterUuid)) || Vars.isSet(StrengthBountyArchive.claimKey(hunterUuid))) {
            send(player, "&cA Bounty archive requires operator review before a new deposit.");
            return;
        }
        if (isTrue(Vars.getTemp("-StrengthBountyActive::" + hunterUuid))) {
            Player existing = resolveTrackedTarget(hunterUuid);
            String who = existing != null ? existing.getName() : "your target";
            send(player, "<##F10303>🔮 &cYou are already tracking <##F10303>"
                    + who + "&c!");
            return;
        }
        List<Player> others = new ArrayList<>();
        for (Player loop : Bukkit.getOnlinePlayers()) {
            if (!loop.equals(player) && others.size() < 54) {
                others.add(loop);
            }
        }
        if (others.isEmpty()) {
            send(player, "<##F10303>🔮 &cNo other players are online to track!");
            return;
        }
        Inventory gui = Bukkit.createInventory(null, 54,
                Text.mm(GUI_TARGET));
        for (int i = 0; i < others.size(); i++) {
            Player loop = others.get(i);
            ItemStack skull = skullOf(loop);
            ItemMeta meta = skull.getItemMeta();
            if (meta != null) {
                meta.displayName(Text.mm(loop.getName()));
                meta.getPersistentDataContainer().set(
                        BOUNTY_PICKER_UUID, PersistentDataType.STRING,
                        loop.getUniqueId().toString());
                skull.setItemMeta(meta);
            }
            gui.setItem(i, skull);
        }
        targetGuis.put(hunterUuid, gui);
        player.openInventory(gui);
    }

    /** Source Bounty trail geometry, retaining the existing two-tick throttle. */
    public static void bountyHunter(Player hunter, Player target) {
        try {
            if (!hunter.isOnline() || !target.isOnline() || !hunter.getWorld().equals(target.getWorld())) return;
            UUID hunterUuid = hunter.getUniqueId();
            int tick = Vars.getTempInt("-StrengthBountyTick::" + hunterUuid, 0) + 1;
            Vars.setTemp("-StrengthBountyTick::" + hunterUuid, tick);
            if ((tick & 1) != 0) return;
            Location start = hunter.getEyeLocation();
            Location end = target.getEyeLocation();
            Location feet = target.getLocation();
            if (!strengthCircleCenter(start) || !strengthCircleCenter(end) || !strengthCircleCenter(feet)
                    || !start.getWorld().equals(end.getWorld()) || !start.getWorld().equals(feet.getWorld())) return;
            double[] step = StrengthBountyTrail.step(end.getX() - start.getX(), end.getY() - start.getY(),
                    end.getZ() - start.getZ());
            if (step == null) return;
            Location sample = start.clone().add(0, -.7, 0);
            double distance = StrengthBountyTrail.distance(feet.getX() - sample.getX(),
                    feet.getY() - sample.getY(), feet.getZ() - sample.getZ());
            int count = StrengthBountyTrail.steps(distance);
            List<Object> trusted = Vars.getTempList("-StrengthBountyTrusted::" + hunterUuid + "::*");
            Particle.DustOptions dust = new Particle.DustOptions(redDust(), 1f);
            for (int i = 0; i < count; i++) {
                if (strengthVisualLoaded(sample)) {
                    if (trusted != null) {
                        int limit = Math.min(trusted.size(), StrengthBountyTrail.MAX_TRUSTED_ENTRIES);
                        for (int j = 0; j < limit; j++) {
                            Object entry = trusted.get(j);
                            if (entry instanceof Player viewer) bountyParticle(viewer, sample, 3, dust);
                        }
                    }
                    bountyParticle(hunter, sample, 2, dust);
                }
                sample.add(step[0], step[1], step[2]);
            }
        } catch (RuntimeException ex) { warnStrengthVisual(ex); }
    }

    private static void bountyParticle(Player viewer, Location sample, int count, Particle.DustOptions dust) {
        try {
            if (viewer.isOnline() && viewer.getWorld().equals(sample.getWorld()))
                viewer.spawnParticle(Particle.DUST, sample, count, 0, 0, 0, 0, dust, true);
        } catch (RuntimeException ex) { warnStrengthVisual(ex); }
    }

    /** {@code StrengthBountyRefreshVictimAlert(t)} */
    public static void refreshVictimAlert(Player target) {
        UUID targetUuid = target.getUniqueId();
        Vars.deleteTemp("-StrengthBountyWatchedMessage::" + targetUuid);
        Vars.deleteTemp("-StrengthBountyVictimOf::" + targetUuid);
        if (!target.isOnline()) {
            return;
        }
        List<Object> hunters = Vars.getTempList(
                "-StrengthBountyActivePlayers::*");
        if (hunters != null) {
            for (Object entry : hunters) {
                if (!(entry instanceof Player hunter)
                        || !hunter.isOnline()) {
                    continue;
                }
                UUID hunterUuid = hunter.getUniqueId();
                if (!isTrue(Vars.getTemp(
                        "-StrengthBountyActive::" + hunterUuid))) {
                    continue;
                }
                if (!isTrue(Vars.getTemp(
                        "-StrengthBountyRangeAlert::" + hunterUuid))) {
                    continue;
                }
                Player tracked = resolveTrackedTarget(hunterUuid);
                if (tracked == null || !tracked.getUniqueId().equals(targetUuid)) {
                    continue;
                }
                if (!hunter.getWorld().equals(target.getWorld())) {
                    continue;
                }
                if (hunter.getLocation().distance(
                        target.getLocation()) <= 100) {
                    Vars.setTemp("-StrengthBountyWatchedMessage::"
                            + targetUuid,
                            "<##F10303>You feel like you're being "
                                    + "watched...");
                    Vars.setTemp("-StrengthBountyVictimOf::"
                            + targetUuid, hunter);
                    break;
                }
            }
        }
        if (Vars.isTempSet(
                "-StrengthBountyWatchedMessage::" + targetUuid)) {
            ActionBarsFeature.refreshPlayer(target);
        } else {
            actionbar(target, "");
            ActionBarsFeature.refreshPlayer(target);
        }
    }

    /** {@code StrengthBountyUpdateRange(h, t)} */
    public static void updateRange(Player hunter, Player target) {
        UUID hunterUuid = hunter.getUniqueId();
        boolean inRange = false;
        int distBlocks = 0;
        if (hunter.getWorld().equals(target.getWorld())) {
            double dist = hunter.getLocation().distance(target.getLocation());
            if (dist <= 100) {
                inRange = true;
                distBlocks = (int) Math.round(dist);
            }
        }
        if (inRange) {
            boolean entered = false;
            if (!isTrue(Vars.getTemp(
                    "-StrengthBountyRangeAlert::" + hunterUuid))) {
                Vars.setTemp("-StrengthBountyRangeAlert::" + hunterUuid,
                        true);
                entered = true;
            }
            String nearbyMsg = "<##F10303>You feel your victim is nearby... &7("
                    + distBlocks + "m)";
            Object prev = Vars.getTemp("-StrengthBountyNearbyMessage::" + hunterUuid);
            if (!nearbyMsg.equals(prev)) {
                Vars.setTemp("-StrengthBountyNearbyMessage::" + hunterUuid, nearbyMsg);
                ActionBarsFeature.refreshPlayer(hunter);
            }
            if (entered) {
                ActionBarsFeature.refreshPlayer(hunter);
                refreshVictimAlert(target);
            }
        } else {
            if (Vars.isTempSet(
                    "-StrengthBountyRangeAlert::" + hunterUuid)) {
                Vars.deleteTemp(
                        "-StrengthBountyRangeAlert::" + hunterUuid);
                Vars.deleteTemp(
                        "-StrengthBountyNearbyMessage::" + hunterUuid);
                actionbar(hunter, "");
                ActionBarsFeature.refreshPlayer(hunter);
                refreshVictimAlert(target);
            }
        }
    }

    /** {@code StrengthStopBounty(p)} */
    public static void stopBounty(Player hunter) {
        UUID uuid = hunter.getUniqueId();
        Player target = resolveTrackedTarget(uuid);
        if (target != null) {
            Vars.deleteTemp("-played::" + target.getUniqueId());
        }
        Vars.deleteTemp("-StrengthBountyActive::" + uuid);
        Vars.deleteTemp("-StrengthBountyExpire::" + uuid);
        Vars.deleteTemp("-BountyCounter::" + uuid);
        Vars.deleteTemp("-StrengthBountyActivePlayers::" + uuid);
        Vars.deleteTemp("-StrengthBountyTrusted::" + uuid + "::*");
        Vars.deleteTemp("-StrengthBountyActionbarTick::" + uuid);
        Vars.deleteTemp("-StrengthBountyTick::" + uuid);
        Vars.deleteTemp("-StrengthBountyRangeAlert::" + uuid);
        Vars.deleteTemp("-StrengthBountyNearbyMessage::" + uuid);
        Vars.deleteTemp("-T::" + uuid);
        Vars.deleteTemp("-Tplayer::" + uuid);
        Vars.deleteTemp("-Tuuid::" + uuid);
        if (hunter.isOnline()) {
            actionbar(hunter, "");
            ActionBarsFeature.refreshPlayer(hunter);
        }
        if (target != null) {
            refreshVictimAlert(target);
        }
    }

    /**
     * {@code BountyHunterThing(p)} — per-tick bounty driver (called from
     * {@code BlissCoreFeature}'s tick loop).
     */
    public static void bountyHunterThing(Player p) {
        UUID uuid = p.getUniqueId();
        if (!Vars.isTempSet(
                "-StrengthBountyActivePlayers::" + uuid)) {
            return;
        }
        Player hunter = p;
        if (!hunter.isOnline()) {
            stopBounty(hunter);
            return;
        }
        Player target = resolveTrackedTarget(uuid);
        if (target == null || !target.isOnline()) {
            send(hunter, "<##F10303>🔮 &7Your bounty target went offline.");
            stopBounty(hunter);
            return;
        }
        Object expireObj = Vars.getTemp("-StrengthBountyExpire::" + uuid);
        if (!(expireObj instanceof Number expire)) {
            stopBounty(hunter);
            return;
        }
        if (expire.longValue() <= nowSeconds()) {
            send(hunter, "<##F10303>🔮 &7Your Bounty Hunter trail has expired.");
            stopBounty(hunter);
            return;
        }
        if (hunter.getWorld().equals(target.getWorld())) {
            if (StrengthBountyCompletion.reached(true, hunter.getLocation().distance(target.getLocation()))) {
                StrengthBountyCompletion.complete(
                        () -> send(hunter, "<##F10303>🔮 <##B8FFFB>You have reached your "
                                + "bounty target <##F10303>" + target.getName() + "<##B8FFFB>!"),
                        () -> stopBounty(hunter),
                        () -> Bliss.blissSetCooldown("Bounty::" + uuid, StrengthBountyCompletion.COOLDOWN_MILLIS, hunter),
                        ex -> BlissMP.getInstance().getLogger().warning("Bounty completion step failed: " + ex));
            } else {
                updateRange(hunter, target);
                bountyHunter(hunter, target);
            }
        } else {
            updateRange(hunter, target);
        }
    }

    private void retainBountyDeposit(Player player, Inventory inventory, String reason) {
        UUID id = player.getUniqueId();
        Inventory existing = bountyRecoveries.putIfAbsent(id, inventory);
        if (existing != null && !StrengthBountyGuiGate.matches(existing, inventory)) {
            depositGuis.putIfAbsent(id, inventory);
            BlissMP.getInstance().getLogger().severe("Conflicting Bounty recovery inventory for " + id + "; inspect before restart.");
            return;
        }
        Vars.deleteTemp("-T::" + id);
        Vars.deleteTemp("-Tplayer::" + id);
        Vars.deleteTemp("-Tuuid::" + id);
        try { send(player, "&c" + reason + " Deposit retained in memory; use /bountyrecover before a restart."); }
        catch (RuntimeException ex) { BlissMP.getInstance().getLogger().warning("Bounty recovery notice failed: " + ex); }
    }

    /** Validate the deposit on close before the existing valid-item settlement. */
    private void processDepositClose(Player player, Inventory inventory) {
        UUID uuid = player.getUniqueId();
        if (!depositGuis.remove(uuid, inventory)) return;
        Player target = resolveTrackedTarget(uuid);
        if (target == null || !target.isOnline()) {
            retainBountyDeposit(player, inventory, "The bounty target is offline.");
            return;
        }

        // Prevent consuming items + wasting 6m30s cooldown if target is already within 16 blocks
        boolean sameWorld = player.getWorld().equals(target.getWorld());
        double dist = sameWorld ? player.getLocation().distance(target.getLocation()) : Double.POSITIVE_INFINITY;
        if (!canStartBountyAtDistance(sameWorld, dist)) {
            retainBountyDeposit(player, inventory, "The bounty target is already within 16 blocks.");
            return;
        }

        // Validate the entire deposit before consuming anything; reject it as a unit.
        try {
            for (int slot = 0; slot < 5; slot++) {
                ItemStack stored = inventory.getItem(slot);
                if (stored == null || stored.getType().isAir()) continue;
                boolean head = isHead(stored);
                boolean belongs = head ? isTargetHead(stored, target) : belongsTo(stored, target);
                if (!StrengthBountyRecoveryRules.validDeposit(head, belongs, stored.getAmount())) {
                    retainBountyDeposit(player, inventory, "A deposited item could not be verified.");
                    return;
                }
            }
        } catch (RuntimeException ex) {
            BlissMP.getInstance().getLogger().warning("Bounty deposit validation failed: " + ex);
            retainBountyDeposit(player, inventory, "The deposit could not be checked.");
            return;
        }

        int validCount = 0;
        for (int slot = 0; slot < 5; slot++) {
            ItemStack stored = inventory.getItem(slot);
            if (stored == null || stored.getType().isAir()) {
                continue;
            }
            if (isHead(stored)) {
                if (isTargetHead(stored, target)) {
                    validCount += 1;
                    if (stored.getAmount() > 1) {
                        ItemStack extra = stored.clone();
                        extra.setAmount(stored.getAmount() - 1);
                        returnItemSafely(player, extra);
                    }
                    inventory.setItem(slot, null);
                } else {
                    returnItemSafely(player, stored);
                    inventory.setItem(slot, null);
                    actionbar(player, "<##F10303>That item does not "
                            + "belong to the selected target. The "
                            + "item was returned.");
                }
            } else {
                if (belongsTo(stored, target)) {
                    validCount += stored.getAmount();
                    inventory.setItem(slot, null);
                } else {
                    returnItemSafely(player, stored);
                    inventory.setItem(slot, null);
                    actionbar(player, "<##F10303>That item does not "
                            + "belong to the selected target. The item "
                            + "was returned.");
                }
            }
        }
        double duration = bountyDurationSeconds(validCount);
        Vars.setTemp("-BountyCounter::" + uuid, duration);
        if (duration <= 0) {
            actionbar(player,
                    "<##F10303>🔮 &cInsufficient amount of valid "
                            + "items.");
            Vars.deleteTemp("-T::" + uuid);
            Vars.deleteTemp("-Tplayer::" + uuid);
            Vars.deleteTemp("-Tuuid::" + uuid);
            return;
        }
        send(player, "<##F10303>🔮 <##B8FFFB>Activated "
                + "<##F10303>Bounty Hunter &7(" + target.getName()
                + " • " + (long) duration + "s)");
        actionbar(player, "<##F10303>🔮 &cActivated "
                + "<##F10303>Bounty Hunter <##F10303>("
                + (long) duration + "s)");
        Bliss.blissSetCooldown("Bounty::" + uuid,
                StrengthBountyCompletion.COOLDOWN_MILLIS, player);
        sound(player, "entity.warden.heartbeat", 4.0f, 1.0f);
        sound(player, "block.bell.use", 10.0f, 0.8f);
        sound(player, "block.bell.use", 10.0f, 0.8f);
        sound(player, "ambient.cave", 8.0f, 0.8f);
        Vars.set("strength.cooldown4." + player.getName(), true);
        Vars.set("StrengthMin4." + player.getName(), 3);
        Vars.set("StrengthSec4." + player.getName(), 0);
        Vars.setTemp("-StrengthBountyActive::" + uuid, true);
        Vars.setTemp("-StrengthBountyExpire::" + uuid,
                nowSeconds() + (long) duration);
        Vars.setTemp("-StrengthBountyActivePlayers::" + uuid, player);
        Vars.deleteTemp("-StrengthBountyTrusted::" + uuid + "::*");
        List<Object> trusted = new ArrayList<>();
        for (Player loop : Bukkit.getOnlinePlayers()) {
            if (!loop.equals(player) && Bliss.isTrusted(player, loop)) {
                trusted.add(loop);
            }
        }
        Vars.setTemp("-StrengthBountyTrusted::" + uuid + "::*", trusted);
        AdvancementsFeature.addProgress(player, "bliss/track", 1);
        Vars.deleteTemp("-T::" + uuid);
        updateRange(player, target);
        ActionBarsFeature.refreshPlayer(player);
    }

    // ------------------------------------------------------------------
    // Frailer
    // ------------------------------------------------------------------

    public void castVowFrailer(Player attacker, Entity target) {
        if (!(target instanceof Player victim) || victim.equals(attacker)) {
            send(attacker, "<##F10303>🔮 &cLook at an enemy player or bind Frailer to a hit.");
            return;
        }
        applyFrailer(attacker, victim, true);
    }

    private void applyFrailer(Player attacker, Player victim) { applyFrailer(attacker, victim, false); }

    private void applyFrailer(Player attacker, Player victim, boolean vow) {
        String aUuid = uuidKey(attacker);
        String vUuid = uuidKey(victim);
        if (!Bliss.isTrusted(attacker, victim)) {
            if (!Bliss.canUsePower("Frailer::" + aUuid)) {
                String fr = Bliss.getActionBarCooldown(
                        "Frailer::" + aUuid);
                send(attacker, "<##F10303>🔮 &cYour &f🤺"
                        + "<##F10303>Frailer &cskill is on cooldown for "
                        + "<##F10303>" + fr);
                return;
            }
            ItemStack held = attacker.getInventory()
                    .getItemInMainHand();
            if (!vow && !Bliss.gemNotBroken(held)) {
                return;
            }
            // A cooldown override can permit a second cast from the same attacker;
            // replace the old lease before writing its shared per-pair state.
            for (Map.Entry<UUID, FrailerLease> active : frailerLeases.entrySet()) {
                FrailerLease existing = active.getValue();
                if (existing.attackerId.equals(aUuid) && existing.victim.getUniqueId().equals(victim.getUniqueId()))
                    endFrailer(active.getKey());
            }
            if (!attacker.isInvisible()) {
                send(victim, "<##F10303>🔮 <##B8FFFB>You have been "
                        + "affected with &f🤺<##F10303>Frailer "
                        + "<##B8FFFB>by <##F10303>"
                        + attacker.getName());
            } else {
                send(victim, "<##F10303>🔮 <##B8FFFB>You have been "
                        + "affected with &f🤺<##F10303>Frailer "
                        + "<##B8FFFB>by <##F10303>&k???");
            }
            if (!victim.isInvisible()) {
                send(attacker, "<##F10303>🔮 <##B8FFFB>You have "
                        + "activated &f🤺<##F10303>Frailer "
                        + "<##B8FFFB>skill on <##F10303>"
                        + victim.getName());
            } else {
                send(attacker, "<##F10303>🔮 <##B8FFFB>You have "
                        + "activated &f🤺<##F10303>Frailer "
                        + "<##B8FFFB>skill on <##F10303>&k???");
            }
            victim.addPotionEffect(new PotionEffect(
                    PotionEffectType.WEAKNESS, 20 * 20, 0));
            int energy = energyOf(held);
            long ms;
            if (vow || Bliss.isGoldGem(held) || energy > 4) {
                ms = 90_000;
            } else if (energy == 4) {
                ms = 95_000;
            } else if (energy == 3) {
                ms = 100_000;
            } else if (energy == 2) {
                ms = 105_000;
            } else {
                ms = 110_000;
            }
            Bliss.blissSetCooldown("Frailer::" + aUuid, ms, attacker);
            Vars.setTemp("-StrengthLine::" + aUuid + "::" + vUuid, true);
            Vars.setTemp("-StrengthFrailerActive::" + vUuid + "::"
                    + aUuid, attacker);
            BossBar bar = BossBar.bossBar(Text.mm("Frailer"), 1f,
                    BossBar.Color.RED, BossBar.Overlay.PROGRESS);
            Vars.setTemp("-frailerbar::Attacker::" + aUuid + "::Victim::"
                    + vUuid, bar);
            victim.showBossBar(bar);
            bar.progress(1f);
            LineParticlesFeature.strengthLine(attacker, victim);
            Vars.setTemp("-strengthLine::" + vUuid, true);
            AttributeInstance armor = victim.getAttribute(Attribute.ARMOR);
            UUID leaseId = UUID.randomUUID();
            AttributeModifier modifier = null;
            if (armor != null) {
                modifier = new AttributeModifier(new NamespacedKey("blissmp", "frailer_" + leaseId),
                        -3, AttributeModifier.Operation.ADD_NUMBER);
                armor.addTransientModifier(modifier);
            }
            FrailerLease lease = new FrailerLease(victim, aUuid, bar, armor, modifier);
            frailerLeases.put(leaseId, lease);
            // Each cast owns its modifier, so overlapping effects cannot reset another plugin's armor.
            final int[] iteration = {0};
            lease.task = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(), () -> {
                iteration[0]++;
                bar.progress(FrailerTiming.progress(iteration[0]));
                if (iteration[0] == FrailerTiming.LINE_TICKS) Vars.setTemp("-StrengthLine::" + aUuid + "::" + vUuid, false);
                if (iteration[0] >= FrailerTiming.DURATION_TICKS) endFrailer(leaseId);
            }, 1L, 1L);
        } else {
            send(attacker, "<##FFD773>🔮 <##FFE4AB>You cannot cast "
                    + "negative skills on allies!");
        }
    }

    // ------------------------------------------------------------------
    // Nullify
    // ------------------------------------------------------------------

    private void castNullify(Player player, double num) {
        Location loc = player.getLocation();
        double[] rad = {0.5};
        int rounds = (int) (num + num);
        final int[] round = {0};
        final BukkitTask[] circleTask = new BukkitTask[1];
        circleTask[0] = Bukkit.getScheduler().runTaskTimer(
                BlissMP.getInstance(), () -> {
                    if (round[0] >= rounds) {
                        circleTask[0].cancel();
                        strengthCircleLast(rad[0], loc);
                        Bukkit.getScheduler().runTask(
                                BlissMP.getInstance(),
                                () -> applyNullify(player, num, loc));
                        return;
                    }
                    round[0]++;
                    strengthCircle(rad[0], loc);
                    rad[0] += 0.5;
                }, 0L, 1L);
    }

    private void applyNullify(Player player, double num, Location loc) {
        if (loc.getWorld() == null) return;
        for (Entity loop : loc.getWorld().getNearbyEntities(
                loc, num, num, num)) {
            if (loop.equals(player) || loop.getLocation().distanceSquared(loc) > num * num) {
                continue;
            }
            if (!(loop instanceof Player victim)) {
                continue;
            }
            if (Bliss.isTrusted(player, victim)) {
                continue;
            }
            String perfUuid = uuidKey(victim);
            if (!player.isInvisible()) {
                send(victim, "<##F10303>🔮 <##B8FFFB>You have been "
                        + "affected with &f🤺<##F10303>Nullify "
                        + "<##B8FFFB>by <##F10303>" + player.getName());
            } else {
                send(victim, "<##F10303>🔮 <##B8FFFB>You have been "
                        + "affected with &f🤺<##F10303>Nullify "
                        + "<##B8FFFB>by <##F10303>&k???");
            }
            removePots(victim, 20_000);
            Vars.setTemp("-Nulify::" + perfUuid, true);
            String barKey = "-Nullify::Bar::" + uuidKey(player);
            BossBar bar = (BossBar) Vars.getTemp(barKey);
            if (bar == null) {
                bar = BossBar.bossBar(Text.mm("Nullify"), 1f,
                        BossBar.Color.RED, BossBar.Overlay.PROGRESS);
                Vars.setTemp(barKey, bar);
            }
            bar.progress(1f);
            victim.showBossBar(bar);
            //600-tick drain of the shared bar — one chain per victim
            final BossBar sharedBar = bar;
            final Player victimFinal = victim;
            final String nulifyUuid = perfUuid;
            final int[] tick = {0};
            final BukkitTask[] task = new BukkitTask[1];
            task[0] = Bukkit.getScheduler().runTaskTimer(
                    BlissMP.getInstance(), () -> {
                        tick[0]++;
                        sharedBar.progress((float) Math.max(0,
                                (sharedBar.progress() * 100f - 0.167)
                                        / 100f));
                        if (tick[0] >= 600) {
                            task[0].cancel();
                            victimFinal.hideBossBar(sharedBar);
                            Vars.setTemp("-Nulify::" + nulifyUuid,
                                    false);
                        }
                    }, 1L, 1L);
        }
    }

    private static long nextStrengthVisualWarning;

    private static void warnStrengthVisual(RuntimeException ex) {
        long now = System.currentTimeMillis();
        if (now < nextStrengthVisualWarning) return;
        nextStrengthVisualWarning = now + 10_000L;
        BlissMP.getInstance().getLogger().warning("Strength visual failed: " + ex);
    }

    private static boolean strengthCircleCenter(Location center) {
        return center != null && center.getWorld() != null && Double.isFinite(center.getX())
                && Double.isFinite(center.getY()) && Double.isFinite(center.getZ());
    }

    /** {@code StrengthCircle(s, p)} — source per-viewer density and forced smoke. */
    private static boolean strengthVisualLoaded(Location at) {
        return strengthCircleCenter(at) && at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private static void strengthCircle(double radius, Location center) {
        if (!strengthCircleCenter(center) || StrengthCircleRules.samples(radius, "default") == 0) return;
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            try {
                if (!viewer.getWorld().equals(center.getWorld())) continue;
                Object setting = Vars.get("particlelvl::" + viewer.getUniqueId());
                String level = setting == null ? "" : String.valueOf(setting);
                int count = StrengthCircleRules.samples(radius, level);
                for (int n = 1; n <= count; n++) {
                    Location at = center.clone().add(spherical(radius, n * 360.0 / count, 0));
                    if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) continue;
                    viewer.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0,
                            new Particle.DustOptions(redDust(), 1));
                    if (level.equals("default")) {
                        viewer.spawnParticle(Particle.SMOKE, at, 1, 0, 0, 0, 0, null, true);
                    }
                }
            } catch (RuntimeException ex) { warnStrengthVisual(ex); }
        }
    }

    private static void strengthCircleLast(double s, Location p) {
        final int[] round = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    if (round[0] >= 7) {
                        task[0].cancel();
                        return;
                    }
                    round[0]++;
                    strengthCircle(s, p);
                }, 0L, 6L);
    }

    /** {@code StrengthCircleEXP} — source density and forced happy particles. */
    private static void strengthCircleExp(double radius, Location center) {
        int count = StrengthCircleRules.samples(radius, "exp");
        if (count == 0 || !strengthCircleCenter(center)) return;
        for (int n = 1; n <= count; n++) {
            try {
                Location at = center.clone().add(spherical(radius, n * 360.0 / count, 0));
                if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) continue;
                try {
                    at.getWorld().spawnParticle(Particle.DUST, at, 1,
                            0, 0, 0, 0, new Particle.DustOptions(redDust(), 1));
                } catch (RuntimeException ex) { warnStrengthVisual(ex); }
                try {
                    at.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, at, 1,
                            0, 0, 0, 0, null, true);
                } catch (RuntimeException ex) { warnStrengthVisual(ex); }
            } catch (RuntimeException ex) { warnStrengthVisual(ex); }
        }
    }

    private static void strengthCircleLastExp(double s, Location p) {
        final int[] round = {0};
        final BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(),
                () -> {
                    if (round[0] >= 7) {
                        task[0].cancel();
                        return;
                    }
                    round[0]++;
                    strengthCircleExp(s, p);
                }, 0L, 6L);
    }

    /** Skript {@code spherical vector with radius, yaw, pitch0}. */
    private static Vector spherical(double radius, double yawDeg,
                                    double pitchDeg) {
        double theta = Math.toRadians(yawDeg > 270
                ? yawDeg - 270 : yawDeg + 90);
        double phi = Math.toRadians(pitchDeg + 90);
        double sinPhi = Math.sin(phi);
        return new Vector(radius * sinPhi * Math.cos(theta),
                radius * Math.cos(phi),
                radius * sinPhi * Math.sin(theta));
    }

    // ------------------------------------------------------------------
    // Chad Strength
    // ------------------------------------------------------------------

    private void activateChad(Player player) { activateChad(player, false); }

    private void activateChad(Player player, boolean vow) {
        String uuid = uuidKey(player);
        ItemStack held = player.getInventory().getItemInMainHand();
        send(player, "<##F10303>🔮 <##B8FFFB>You have activated "
                + "&f⚔<##F10303>Chad Strength");
        int energy = energyOf(held);
        long ms;
        if (vow || Bliss.isGoldGem(held) || energy > 4) {
            ms = 150_000;
        } else if (energy == 4) {
            ms = 155_000;
        } else if (energy == 3) {
            ms = 160_000;
        } else if (energy == 2) {
            ms = 165_000;
        } else {
            ms = 170_000;
        }
        Bliss.blissSetCooldown("ChadStrength::" + uuid, ms, player);
        try {
            Location above = player.getLocation().clone().add(0, 1, 0);
            if (strengthVisualLoaded(above)) {
                try {
                    above.getWorld().spawnParticle(Particle.DUST, above, 5,
                            0.3, 0.4, 0.3, 0, new Particle.DustOptions(redDust(), 1), true);
                } catch (RuntimeException ex) { warnStrengthVisual(ex); }
                try {
                    above.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, above, 5,
                            0.3, 0.4, 0.3, 0, null, true);
                } catch (RuntimeException ex) { warnStrengthVisual(ex); }
            }
        } catch (RuntimeException ex) { warnStrengthVisual(ex); }
        Vars.setTemp("-ChadCounter::" + uuid, 0);
        Vars.setTemp("-ChadActive::" + uuid, true);
        Vars.setTemp("-StrengthChadActivePlayers::" + uuid, player);
        Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
            Vars.deleteTemp("-ChadActive::" + uuid);
            Vars.deleteTemp("-ChadCounter::" + uuid);
            Vars.deleteTemp("-StrengthChadActivePlayers::" + uuid);
        }, 60L * 20L);
    }

    private void activateChadGroup(Player player) {
        activateChadGroup(player, player.getTargetEntity(5));
    }

    private void activateChadGroup(Player player, Entity explicitTarget) { activateChadGroup(player, explicitTarget, false); }

    private void activateChadGroup(Player player, Entity explicitTarget, boolean vow) {
        String uuid = uuidKey(player);
        ItemStack held = player.getInventory().getItemInMainHand();
        Vars.deleteTemp("-ChadCounter::" + uuid);
        Vars.setTemp("-ChadActive2::" + uuid, true);
        Vars.setTemp("-ChadCounter2::" + uuid, 0);
        Vars.setTemp("-StrengthChadActivePlayers2::" + uuid, player);
        Vars.setTemp("-StrengthChadGroupPlayers::" + uuid + "::" + uuid,
                player);
        send(player, "<##F10303>🔮 <##B8FFFB>You have used group "
                + "&f⚔<##F10303>Chad Strength &7(radius 2)");
        int energy = energyOf(held);
        long ms;
        if (vow || Bliss.isGoldGem(held) || energy > 4) {
            ms = 150_000;
        } else if (energy == 4) {
            ms = 155_000;
        } else if (energy == 3) {
            ms = 160_000;
        } else if (energy == 2) {
            ms = 165_000;
        } else {
            ms = 170_000;
        }
        Bliss.blissSetCooldown("ChadStrength::" + uuid, ms, player);
        Entity target = explicitTarget != null ? explicitTarget : player.getTargetEntity(5);
        if (target == null) {
            return;
        }
        Location loc = target.getLocation();
        double[] num = {0.5};
        final int[] round = {0};
        final BukkitTask[] circleTask = new BukkitTask[1];
        circleTask[0] = Bukkit.getScheduler().runTaskTimer(
                BlissMP.getInstance(), () -> {
                    if (round[0] >= 7) {
                        circleTask[0].cancel();
                        strengthCircleLastExp(num[0], loc);
                        for (Player loop : loc.getWorld().getNearbyPlayers(
                                loc, 4)) {
                            if (loop.equals(player)) {
                                continue;
                            }
                            if (Bliss.isTrusted(player, loop)) {
                                String loopUuid = uuidKey(loop);
                                Vars.setTemp("-ChadActive2::" + loopUuid,
                                        true);
                                Vars.setTemp("-ChadCounter2::" + loopUuid,
                                        0);
                                Vars.setTemp(
                                        "-StrengthChadActivePlayers2::"
                                                + loopUuid, loop);
                                Vars.setTemp(
                                        "-StrengthChadGroupPlayers::"
                                                + uuid + "::" + loopUuid,
                                        loop);
                            }
                        }
                        Bukkit.getScheduler().runTaskLater(
                                BlissMP.getInstance(), () -> {
                                    List<Object> group = Vars.getTempList(
                                            "-StrengthChadGroupPlayers::"
                                                    + uuid + "::*");
                                    if (group != null) {
                                        for (Object member : group) {
                                            if (member instanceof Player mp) {
                                                String mu = uuidKey(mp);
                                                Vars.deleteTemp(
                                                        "-ChadActive2::"
                                                                + mu);
                                                Vars.deleteTemp(
                                                        "-ChadCounter2::"
                                                                + mu);
                                                Vars.deleteTemp(
                                                        "-StrengthChad"
                                                                + "ActivePlayers2::"
                                                                + mu);
                                            }
                                        }
                                    }
                                    Vars.deleteTemp(
                                            "-StrengthChadGroupPlayers::"
                                                    + uuid + "::*");
                                }, 60L * 20L);
                        return;
                    }
                    round[0]++;
                    strengthCircleExp(num[0], loc);
                    num[0] += 0.5;
                }, 0L, 1L);
    }

    /** Every-tick Chad smoke/dust patterns. */
    private void tickChad() {
        List<Object> solo = Vars.getTempList("-StrengthChadActivePlayers::*");
        List<Object> group = Vars.getTempList("-StrengthChadActivePlayers2::*");
        if (solo != null) for (Object entry : solo) {
            try {
                if (!(entry instanceof Player player) || !player.isOnline() || Bliss.isDisabled(player)) continue;
                Object value = Vars.getTemp("-ChadCounter::" + uuidKey(player));
                int counter = value instanceof Number n ? n.intValue() : -1;
                Location base = player.getLocation();
                for (int index = 0; index < 3; index++) {
                    Boolean dust = StrengthChadVisualRules.dust(counter, index);
                    if (dust == null) continue;
                    double forward = index == 0 ? 0.6 : 0.4;
                    double sideways = index == 1 ? 0.5 : index == 2 ? -0.5 : 0;
                    double[] offset = StrengthChadVisualRules.offset(base.getYaw(), forward, sideways);
                    if (offset != null) chadParticle(base.clone().add(offset[0], 1.1, offset[1]), dust, false);
                }
            } catch (RuntimeException ex) { warnStrengthVisual(ex); }
        }
        if (group != null) for (Object entry : group) {
            try {
                if (!(entry instanceof Player player) || !player.isOnline() || Bliss.isDisabled(player)) continue;
                Object counter = Vars.getTemp("-ChadCounter2::" + uuidKey(player));
                boolean dust = counter instanceof Number n && n.intValue() == 8;
                chadParticle(player.getLocation().clone().add(0, 2.5, 0), dust, true);
            } catch (RuntimeException ex) { warnStrengthVisual(ex); }
        }
    }

    private static void chadParticle(Location at, boolean dust, boolean dark) {
        try {
            if (!strengthVisualLoaded(at)) return;
            if (!dust) drawSmoke(at, 0, 0, 0, null);
            else if (!dark) drawDust(at, 0, 0, 0, 1, null);
            else at.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0,
                        new Particle.DustOptions(Color.fromRGB(126, 2, 2), 1));
        } catch (RuntimeException ex) { warnStrengthVisual(ex); }
    }

    // ------------------------------------------------------------------
    // commands
    // ------------------------------------------------------------------

    private boolean bountyRecoveryCommand(org.bukkit.command.CommandSender sender, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("archive")) return bountyArchiveCommand(sender, args);
        if (!(sender instanceof Player player)) { sender.sendMessage("This command requires a player."); return true; }
        if (args.length != 0) { send(player, "&eUse /bountyrecover."); return true; }
        UUID id = player.getUniqueId();
        Inventory inventory = bountyRecoveries.get(id);
        if (inventory == null) { send(player, "&eNo retained Bounty deposit is tracked this session."); return true; }
        if (!active || !player.isOnline() || !player.isValid() || player.isDead() || depositGuis.containsKey(id)) {
            send(player, "&cYou cannot open the retained deposit right now."); return true;
        }
        if (isBountyRecoveryGui(id, player.getOpenInventory())) return true;
        try { player.openInventory(inventory); }
        catch (RuntimeException ex) {
            BlissMP.getInstance().getLogger().warning("Bounty recovery inventory could not open for " + id + ": " + ex);
            send(player, "&cThe retained deposit could not open; ask an operator before restarting.");
        }
        return true;
    }

    private boolean bountyArchiveCommand(org.bukkit.command.CommandSender sender, String[] args) {
        if (!sender.isOp()) { Text.send(sender, "&cOnly operators may review Bounty archives."); return true; }
        if (args.length == 1) {
            List<String> ids = Vars.childKeys("BountyRecoveryArchive::*");
            Text.send(sender, "&eBounty archives: " + ids.size() + " (first 20 shown).");
            ids.stream().limit(20).forEach(id -> Text.send(sender, "&7- " + id));
            Text.send(sender, "&cInspect player inventories, cursor and old deposit state before restoring.");
            return true;
        }
        boolean review = args[1].equalsIgnoreCase("review");
        boolean restore = args[1].equalsIgnoreCase("restore");
        boolean clear = args[1].equalsIgnoreCase("clear");
        if ((!review && !restore && !clear) || (review && args.length != 3)
                || ((restore || clear) && (args.length != 4 || !args[3].equalsIgnoreCase("confirm")))) {
            Text.send(sender, "&eUse /bountyrecover archive [review <uuid>|restore <uuid> confirm|clear <uuid> confirm].");
            return true;
        }
        UUID id;
        try { id = UUID.fromString(args[2]); }
        catch (IllegalArgumentException ex) { Text.send(sender, "&cInvalid UUID."); return true; }
        String key = StrengthBountyArchive.key(id), claim = StrengthBountyArchive.claimKey(id);
        try {
            if (review) {
                Text.send(sender, "&eArchive " + (Vars.isSet(key) ? "present" : "absent")
                        + "; claim " + (Vars.isSet(claim) ? "present" : "absent") + ".");
                if (Vars.isSet(key)) {
                    ItemStack[] items = StrengthBountyArchive.read(id);
                    for (int i = 0; i < items.length; i++) if (items[i] != null)
                        Text.send(sender, "&7Slot " + (i + 1) + ": " + items[i].getType() + " ×" + items[i].getAmount());
                }
                Text.send(sender, "&cInspect existing items and metadata before restoring; snapshots may be incomplete or duplicated.");
            } else if (restore) {
                if (!Vars.isSet(key) || Vars.isSet(claim) || bountyRecoveries.containsKey(id)
                        || depositGuis.containsKey(id) || targetGuis.containsKey(id)
                        || depositGuis.size() + bountyRecoveries.size() >= MAX_BOUNTY_INVENTORIES) {
                    Text.send(sender, "&cArchive unavailable, already claimed, owner busy, or recovery capacity reached."); return true;
                }
                ItemStack[] items = StrengthBountyArchive.read(id);
                Inventory inventory = Bukkit.createInventory(null, InventoryType.HOPPER, Text.mm(GUI_DEPOSIT));
                for (int i = 0; i < items.length; i++) if (items[i] != null) inventory.setItem(i, items[i].clone());
                Vars.set(claim, true);
                if (!Boolean.TRUE.equals(Vars.get(claim)) || bountyRecoveries.putIfAbsent(id, inventory) != null) {
                    Text.send(sender, "&cRestore is uncertain; claim retained for review."); return true;
                }
                BlissMP.getInstance().getLogger().warning("Bounty archive restored to withdrawal inventory by " + sender.getName() + " for " + id);
                Text.send(sender, "&eWithdrawal inventory prepared. The player may use /bountyrecover; archive claim remains.");
            } else {
                if (bountyRecoveries.containsKey(id) || depositGuis.containsKey(id)) {
                    Text.send(sender, "&cOwner still has an open or retained deposit; do not clear yet."); return true;
                }
                Vars.delete(key);
                if (Vars.isSet(key)) { Text.send(sender, "&cArchive deletion uncertain; claim retained."); return true; }
                Vars.delete(claim);
                BlissMP.getInstance().getLogger().warning("Bounty archive cleared by " + sender.getName() + " for " + id);
                Text.send(sender, "&eArchive and claim cleared; no items were granted or changed.");
            }
        } catch (RuntimeException ex) {
            BlissMP.getInstance().getLogger().warning("Bounty archive operation failed for " + id + ": " + ex);
            Text.send(sender, "&cArchive operation failed or is uncertain; inspect the server log before retrying.");
        }
        return true;
    }

    private CommandManager.CommandHandler testBountyHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (sender instanceof Player player) {
                    openTargetPicker(player);
                }
                return true;
            }
        };
    }

    private CommandManager.CommandHandler checkTargetHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (sender instanceof Player player) {
                    String uuid = uuidKey(player);
                    player.sendMessage(Text.mm(String.valueOf(
                            Vars.getTemp("-T::" + uuid))));
                    player.sendMessage(Text.mm(String.valueOf(
                            Vars.getTemp("-Tplayer::" + uuid))));
                }
                return true;
            }
        };
    }

    private CommandManager.CommandHandler checkCounterHandler() {
        return new CommandManager.CommandHandler() {
            @Override
            public boolean execute(org.bukkit.command.CommandSender sender,
                                   String label, String[] args) {
                if (sender instanceof Player player) {
                    player.sendMessage(Text.mm(String.valueOf(
                            Vars.getTemp("-BountyCounter::"
                                    + uuidKey(player)))));
                }
                return true;
            }
        };
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class StrengthListener implements Listener {

        /** Right click — open the bounty target picker (debounced). */
        @EventHandler
        public void onRightClick(PlayerInteractEvent event) {
            if (!Bliss.isPrimaryRightClick(event)) {
                return;
            }
            Player player = event.getPlayer();
            if (Bliss.isDisabled(player)) {
                return;
            }
            ItemStack offhand =
                    player.getInventory().getItemInOffHand();
            if (!Bliss.isWieldingGemOrGold(offhand, "strength")) {
                return;
            }
            if (!player.isSneaking()) {
                return;
            }
            if (!Bliss.gemNotBroken(offhand)) {
                return;
            }
            if (!Bliss.handCheck(
                    player.getInventory().getItemInMainHand())) {
                return;
            }
            if (!Bliss.canUsePower("Bounty::" + uuidKey(player))) {
                String rem = Bliss.getActionBarCooldown(
                        "Bounty::" + uuidKey(player));
                send(player, "<##F10303>🔮 &cYour <##F10303>Bounty Hunter "
                        + "&cability is on cooldown for <##F10303>" + rem);
                return;
            }
            Object dbc = Vars.getTemp(
                    "-StrengthDBC::" + player.getName());
            if (dbc instanceof Number last
                    && Math.abs(System.currentTimeMillis()
                    - last.longValue()) < 700) {
                Vars.deleteTemp("-StrengthDBC::" + player.getName());
                openTargetPicker(player);
            } else {
                Vars.setTemp("-StrengthDBC::" + player.getName(),
                        System.currentTimeMillis());
            }
        }

        /** Left click — tier gate message. */
        @EventHandler
        public void onLeftClick(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.LEFT_CLICK_AIR
                    && event.getAction() != Action.LEFT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            if (Bliss.isDisabled(player)) {
                return;
            }
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "strength")) {
                return;
            }
            if (!Bliss.gemNotBroken(held)) {
                return;
            }
            if (Bliss.getGemTier(held) == 1) {
                send(player, "<##F10303>🔺 <##FD8988>You need tier 2 "
                        + "gem to cast this skill!");
            }
        }

        /** Target picker → deposit hopper. */
        @EventHandler
        public void onTargetClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            if (!isTargetPickerGui(player.getUniqueId(), event.getView())) {
                return;
            }
            event.setCancelled(true);
            if (event.getRawSlot() < 0
                    || event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
                return;
            }
            ItemStack item = event.getCurrentItem();
            if (!isHead(item)) {
                return;
            }
            String uuid = uuidKey(player);
            ItemMeta meta = item.getItemMeta();
            Player parsed = null;
            if (meta != null) {
                String taggedId = meta.getPersistentDataContainer().get(
                        BOUNTY_PICKER_UUID, PersistentDataType.STRING);
                if (taggedId != null) {
                    try {
                        parsed = Bukkit.getPlayer(UUID.fromString(taggedId));
                    } catch (IllegalArgumentException ignored) {
                        // fallback to display name
                    }
                }
                if (parsed == null && meta.displayName() != null) {
                    String name = Text.plain(meta.displayName());
                    parsed = Bukkit.getPlayerExact(name);
                    if (parsed == null) {
                        parsed = Bukkit.getPlayer(name);
                    }
                }
            }
            if (parsed == null || !parsed.isOnline()) {
                send(player, "<##F10303>🔮 &cThat player is no longer online!");
                player.closeInventory();
                return;
            }
            UUID hunterId = player.getUniqueId();
            if (depositGuis.containsKey(hunterId)) return;
            if (bountyRecoveries.containsKey(hunterId)) {
                send(player, "&cWithdraw your retained Bounty deposit with /bountyrecover first.");
                return;
            }
            if (Vars.isSet(StrengthBountyArchive.key(hunterId)) || Vars.isSet(StrengthBountyArchive.claimKey(hunterId))) {
                send(player, "&cA Bounty archive requires operator review before a new deposit.");
                return;
            }
            if (depositGuis.size() + bountyRecoveries.size() >= MAX_BOUNTY_INVENTORIES) {
                send(player, "&cBounty deposits are temporarily at capacity.");
                return;
            }
            Player selected = parsed;
            Vars.setTemp("-T::" + uuid, selected.getName());
            Vars.setTemp("-Tplayer::" + uuid, selected);
            Vars.setTemp("-Tuuid::" + uuid, selected.getUniqueId().toString());
            Vars.setTemp("-BountyCounter::" + uuid, 0);
            Inventory picker = event.getView().getTopInventory();
            Inventory hopper = Bukkit.createInventory(null, InventoryType.HOPPER, Text.mm(GUI_DEPOSIT));
            depositGuis.put(hunterId, hopper);
            try {
                Bukkit.getScheduler().runTask(BlissMP.getInstance(), () -> {
                    boolean opened = false;
                    try {
                        boolean pickerVisible = StrengthBountyGuiGate.matches(picker, player.getOpenInventory().getTopInventory())
                                && StrengthBountyGuiGate.matches(targetGuis.get(hunterId), picker);
                        if (!StrengthBountyGuiGate.open(Bukkit.getPlayer(hunterId) == player, player.isOnline(),
                                player.isValid() && !player.isDead(), pickerVisible,
                                StrengthBountyGuiGate.matches(depositGuis.get(hunterId), hopper),
                                selected.isOnline() && Bukkit.getPlayer(selected.getUniqueId()) == selected,
                                selected.getUniqueId().toString().equals(Vars.getTemp("-Tuuid::" + uuid)),
                                !active || Vars.isSet(StrengthBountyArchive.key(hunterId))
                                        || Vars.isSet(StrengthBountyArchive.claimKey(hunterId))
                                        || isTrue(Vars.getTemp("-StrengthBountyActive::" + uuid)))) return;
                        player.openInventory(hopper);
                        opened = StrengthBountyGuiGate.matches(player.getOpenInventory().getTopInventory(), hopper);
                    } catch (RuntimeException ex) {
                        BlissMP.getInstance().getLogger().warning("Bounty deposit could not open: " + ex);
                    } finally {
                        if (!opened) depositGuis.remove(hunterId, hopper);
                    }
                });
            } catch (RuntimeException ex) {
                depositGuis.remove(hunterId, hopper);
                BlissMP.getInstance().getLogger().warning("Bounty deposit handoff could not be scheduled: " + ex);
            }
        }

        /** Target picker / deposit hopper close cleanup & activation. */
        @EventHandler
        public void onDepositClose(InventoryCloseEvent event) {
            if (!(event.getPlayer() instanceof Player player)) {
                return;
            }
            if (isTargetPickerGui(player.getUniqueId(), event.getView())) {
                targetGuis.remove(player.getUniqueId());
                return;
            }
            // Shutdown closes views before snapshots; keep the tracked hopper untouched.
            if (!active) return;
            if (isBountyRecoveryGui(player.getUniqueId(), event.getView())) {
                try {
                    if (bountyRecoveryEmpty(event.getInventory()))
                        bountyRecoveries.remove(player.getUniqueId(), event.getInventory());
                } catch (RuntimeException ex) {
                    BlissMP.getInstance().getLogger().warning("Bounty recovery close check failed: " + ex);
                }
                return;
            }
            if (!isDepositGui(player.getUniqueId(), event.getView())) {
                return;
            }
            processDepositClose(player, event.getInventory());
        }

        /** Retained deposits are withdrawal-only; vanilla handles the actual transfer. */
        @EventHandler
        public void onBountyRecoveryClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)
                    || !isBountyRecoveryGui(player.getUniqueId(), event.getView())) return;
            int raw = event.getRawSlot(), size = event.getView().getTopInventory().getSize();
            InventoryAction action = event.getAction();
            if (event.getClick() == ClickType.NUMBER_KEY || event.getClick() == ClickType.SWAP_OFFHAND
                    || event.getClick() == ClickType.DOUBLE_CLICK || action == InventoryAction.COLLECT_TO_CURSOR) {
                event.setCancelled(true);
                return;
            }
            if (raw < 0) return;
            if (raw >= size) {
                if (event.isShiftClick()) event.setCancelled(true);
                return;
            }
            ItemStack cursor = event.getCursor(), current = event.getCurrentItem();
            boolean emptyCursor = cursor == null || cursor.getType().isAir();
            boolean pickup = action == InventoryAction.PICKUP_ALL || action == InventoryAction.PICKUP_HALF
                    || action == InventoryAction.PICKUP_ONE || action == InventoryAction.PICKUP_SOME
                    || action == InventoryAction.MOVE_TO_OTHER_INVENTORY;
            if (current == null || current.getType().isAir()
                    || !StrengthBountyRecoveryRules.allowWithdrawal(true, emptyCursor, pickup)) event.setCancelled(true);
        }

        @EventHandler
        public void onBountyRecoveryDrag(InventoryDragEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)
                    || !isBountyRecoveryGui(player.getUniqueId(), event.getView())) return;
            int size = event.getView().getTopInventory().getSize();
            for (int raw : event.getRawSlots()) if (raw >= 0 && raw < size) {
                event.setCancelled(true);
                return;
            }
        }

        /** Deposit hopper click rules. */
        @EventHandler(ignoreCancelled = true)
        public void onDepositClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            if (!isDepositGui(player.getUniqueId(), event.getView())) {
                return;
            }
            Player target = resolveTrackedTarget(player.getUniqueId());
            if (target == null) {
                event.setCancelled(true);
                return;
            }
            int rawSlot = event.getRawSlot();
            org.bukkit.event.inventory.ClickType click = event.getClick();
            if (click == org.bukkit.event.inventory.ClickType.NUMBER_KEY
                    || click == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND
                    || click == org.bukkit.event.inventory.ClickType.DOUBLE_CLICK
                    || click == org.bukkit.event.inventory.ClickType.DROP
                    || click == org.bukkit.event.inventory.ClickType.CONTROL_DROP) {
                event.setCancelled(true);
                return;
            }
            if (rawSlot >= 0 && rawSlot <= 4) {
                ItemStack cursor = event.getCursor();
                if (cursor == null || cursor.getType().isAir()) {
                    return;
                }
                if (isHead(cursor)) {
                    boolean matches = isTargetHead(cursor, target);
                    ItemStack existing = event.getCurrentItem();
                    InventoryAction action = event.getAction();
                    boolean placeOne = action == InventoryAction.PLACE_ONE;
                    boolean vanillaPlacement = placeOne || action == InventoryAction.PLACE_ALL
                            || action == InventoryAction.PLACE_SOME;
                    if (!StrengthBountyHeadRules.allow(matches, existing == null || existing.getType().isAir(),
                            cursor.getAmount(), vanillaPlacement, placeOne)) {
                        event.setCancelled(true);
                        actionbar(player, matches
                                ? "<##F10303>Place one head in an empty hopper slot; right-click a stack."
                                : "<##F10303>That item does not belong to the selected target.");
                    }
                } else {
                    if (!belongsTo(cursor, target)) {
                        event.setCancelled(true);
                        actionbar(player, "<##F10303>That item does not "
                                + "belong to the selected target.");
                    }
                }
                return;
            }
            if (rawSlot > 4) {
                boolean shift = click
                        == org.bukkit.event.inventory.ClickType.SHIFT_LEFT
                        || click
                        == org.bukkit.event.inventory.ClickType.SHIFT_RIGHT;
                if (shift) {
                    ItemStack current = event.getCurrentItem();
                    if (current == null || current.getType().isAir()) {
                        return;
                    }
                    if (isHead(current)) {
                        event.setCancelled(true);
                        actionbar(player, "<##F10303>Move heads with the cursor, one per empty hopper slot.");
                    } else {
                        if (!belongsTo(current, target)) {
                            event.setCancelled(true);
                            actionbar(player, "<##F10303>That item does "
                                    + "not belong to the selected "
                                    + "target.");
                        }
                    }
                }
            }
        }

        /** Deposit hopper — no drags. */
        @EventHandler
        public void onDepositDrag(InventoryDragEvent event) {
            if (!(event.getWhoClicked() instanceof Player player)) {
                return;
            }
            if (!isDepositGui(player.getUniqueId(), event.getView())) {
                return;
            }
            event.setCancelled(true);
            actionbar(player, "<##F10303>Place bounty items using "
                    + "individual clicks.");
        }

        /** Tag only a still-valid unchanged drop after cancellation has settled. */
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onItemDropTag(PlayerDropItemEvent event) {
            try {
                if (!isItemTagTrackEnabled()) return;
                Player player = event.getPlayer();
                org.bukkit.entity.Item drop = event.getItemDrop();
                UUID owner = player.getUniqueId(), dropId = drop.getUniqueId();
                UUID world = player.getWorld().getUID();
                ItemStack snapshot = drop.getItemStack().clone();
                Object token = pendingOwnerTags.begin(dropId);
                if (token == null) return;
                try {
                    Bukkit.getScheduler().runTask(BlissMP.getInstance(), () -> {
                        if (!pendingOwnerTags.finish(dropId, token)) return;
                        try {
                            boolean valid = drop.isValid() && !drop.isDead();
                            boolean sameWorld = world.equals(player.getWorld().getUID())
                                    && world.equals(drop.getWorld().getUID());
                            boolean exact = valid && snapshot.equals(drop.getItemStack());
                            if (!StrengthBountyDropPending.ready(active, event.isCancelled(), player.isOnline(),
                                    player.isValid() && !player.isDead(), Bukkit.getPlayer(owner) == player,
                                    sameWorld, valid, exact)) return;
                            ItemStack tagged = snapshot.clone();
                            tagOwnerIfUntagged(tagged, player);
                            if (!snapshot.equals(tagged)) drop.setItemStack(tagged);
                        } catch (RuntimeException ex) {
                            BlissMP.getInstance().getLogger().warning("Bounty drop tagging failed or is uncertain: " + ex);
                        }
                    });
                } catch (RuntimeException ex) {
                    pendingOwnerTags.finish(dropId, token);
                    BlissMP.getInstance().getLogger().warning("Bounty drop tagging could not be scheduled: " + ex);
                }
            } catch (RuntimeException ex) {
                BlissMP.getInstance().getLogger().warning("Bounty drop tagging check failed: " + ex);
            }
        }

        @EventHandler
        public void onJoinCleanup(PlayerJoinEvent event) {
            Vars.deleteTemp("-played::"
                    + event.getPlayer().getUniqueId());
        }

        @EventHandler
        public void onJoinLogout(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            if (Vars.isSet("logout::" + uuid)) {
                Vars.delete("logout::" + uuid);
                Object players = Vars.get("players::*");
                if (players instanceof List<?> list
                        && list.contains(player)) {
                    // Skript: `add player to {players::*}` — no-op when
                    // already present; kept verbatim
                    List<Object> copy = new ArrayList<>();
                    for (Object entry : list) {
                        copy.add(entry);
                    }
                    copy.add(player);
                    Vars.set("players::*", copy);
                }
            }
        }

        @EventHandler
        public void onDisconnect(PlayerQuitEvent event) {
            Player player = event.getPlayer();
            targetGuis.remove(player.getUniqueId());
            // Keep an open deposit tracked until its close event, regardless of quit-event ordering.
            if (!isDepositGui(player.getUniqueId(), player.getOpenInventory())) depositGuis.remove(player.getUniqueId());
            if (isTrue(Vars.getTemp(
                    "-StrengthBountyActive::" + uuidKey(player)))) {
                stopBounty(player);
            }
            Vars.set("logout::" + player.getUniqueId(),
                    player.getLocation());
        }

        /** Melee hit — Frailer. */
        @EventHandler(ignoreCancelled = true)
        public void onMelee(EntityDamageByEntityEvent event) {
            if (!(event.getDamager() instanceof Player attacker)) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (attacker.equals(victim)) {
                return;
            }
            if (Bliss.isDisabled(attacker)) {
                return;
            }
            ItemStack held = attacker.getInventory()
                    .getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "strength")) {
                return;
            }
            if (Bliss.getGemTier(held) != 2) {
                send(attacker, "<##F10303>🔺 <##FD8988>You need tier 2 "
                        + "gem to cast this skill!");
                return;
            }
            applyFrailer(attacker, victim);
        }

        /** Left click — Nullify AOE. */
        @EventHandler
        public void onNullifyClick(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.LEFT_CLICK_AIR
                    && event.getAction() != Action.LEFT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            if (Bliss.isDisabled(player)) {
                return;
            }
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "strength")) {
                return;
            }
            if (Bliss.getTier(held) != 2) {
                return;
            }
            if (!Bliss.gemNotBroken(held)) {
                return;
            }
            if (!Bliss.canUsePower(
                    "Frailer::" + uuidKey(player))) {
                return;
            }
            event.setCancelled(true);
            send(player, "<##F10303>🔮 <##B8FFFB>You have used "
                    + "&f🤺<##F10303>Nullify &7(radius 5)");
            int energy = energyOf(held);
            double num;
            long ms;
            if (Bliss.isGoldGem(held) || energy > 4) {
                ms = 120_000;
                num = 5;
            } else if (energy == 4) {
                ms = 125_000;
                num = 4.5;
            } else if (energy == 3) {
                ms = 130_000;
                num = 3.5;
            } else if (energy == 2) {
                ms = 135_000;
                num = 2.5;
            } else {
                ms = 140_000;
                num = 1.5;
            }
            Bliss.blissSetCooldown("Frailer::" + uuidKey(player), ms,
                    player);
            castNullify(player, num);
        }

        /** Potion use blocked while Nullified. */
        @EventHandler
        public void onConsume(PlayerItemConsumeEvent event) {
            if (isTrue(Vars.getTemp(
                    "-Nulify::" + uuidKey(event.getPlayer())))) {
                event.setCancelled(true);
            }
        }

        /** Splash/lingering throw blocked while Nullified. */
        @EventHandler
        public void onPotionThrow(PlayerInteractEvent event) {
            if (event.getAction() != Action.RIGHT_CLICK_AIR
                    && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            if (!isTrue(Vars.getTemp(
                    "-Nulify::" + uuidKey(player)))) {
                return;
            }
            Material type = player.getInventory().getItemInMainHand()
                    .getType();
            Material offhandType = player.getInventory().getItemInOffHand()
                    .getType();
            if (type == Material.SPLASH_POTION
                    || type == Material.LINGERING_POTION
                    || offhandType == Material.SPLASH_POTION
                    || offhandType == Material.LINGERING_POTION) {
                event.setCancelled(true);
            }
        }

        /** Right click on entity — Group Chad Strength. */
        @EventHandler
        public void onChadEntityClick(PlayerInteractEntityEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            Player player = event.getPlayer();
            if (Bliss.isDisabled(player)) {
                return;
            }
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "strength")) {
                return;
            }
            if (Bliss.getTier(held) != 2) {
                return;
            }
            if (!Bliss.canUsePower(
                    "ChadStrength::" + uuidKey(player))) {
                return;
            }
            if (!Bliss.gemNotBroken(held)) {
                return;
            }
            activateChadGroup(player, event.getRightClicked());
        }

        /** Right click — Chad Strength (solo or group). */
        @EventHandler
        public void onChadClick(PlayerInteractEvent event) {
            if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
                return;
            }
            if (event.getAction() != Action.RIGHT_CLICK_AIR
                    && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
                return;
            }
            Player player = event.getPlayer();
            if (Bliss.isDisabled(player)) {
                return;
            }
            ItemStack held = player.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(held, "strength")) {
                return;
            }
            if (Bliss.getTier(held) != 2) {
                return;
            }
            if (!Bliss.canUsePower(
                    "ChadStrength::" + uuidKey(player))) {
                return;
            }
            if (!Bliss.gemNotBroken(held)) {
                return;
            }
            Entity target = player.getTargetEntity(5);
            if (target == null) {
                activateChad(player);
            } else {
                activateChadGroup(player, target);
            }
        }

        /** Chad crit/amplifier hits. */
        @EventHandler(ignoreCancelled = true)
        public void onChadDamage(EntityDamageByEntityEvent event) {
            if (!(event.getDamager() instanceof Player attacker)) {
                return;
            }
            if (Bliss.isDisabled(attacker)) {
                return;
            }
            String uuid = uuidKey(attacker);
            if (isTrue(Vars.getTemp("-ChadActive::" + uuid))
                    && Vars.getTemp("-ChadCounter::" + uuid)
                    instanceof Number counter) {
                if (counter.intValue() < 3) {
                    if (event.isCritical()) {
                        Vars.setTemp("-ChadCounter::" + uuid,
                                counter.intValue() + 1);
                    }
                } else {
                    event.setDamage(event.getDamage()
                            + event.getDamage() / 2);
                    Vars.setTemp("-ChadCounter::" + uuid, 0);
                }
            }
            if (isTrue(Vars.getTemp("-ChadActive2::" + uuid))
                    && Vars.getTemp("-ChadCounter2::" + uuid)
                    instanceof Number counter2) {
                if (counter2.intValue() < 8) {
                    if (event.isCritical()) {
                        Vars.setTemp("-ChadCounter2::" + uuid,
                                counter2.intValue() + 1);
                    }
                } else {
                    event.setDamage(event.getDamage()
                            + event.getDamage() / 2);
                    Vars.setTemp("-ChadCounter2::" + uuid, 0);
                }
            }
        }

        /** Death — loot owner tagging and bounty kill credit (DeathSystemFeature drops the player head). */
        @EventHandler(ignoreCancelled = true)
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            for (ItemStack drop : event.getDrops()) {
                tagOwnerIfUntagged(drop, victim);
            }
            List<Object> hunters = Vars.getTempList(
                    "-StrengthBountyActivePlayers::*");
            if (hunters == null) {
                return;
            }
            Player attacker = victim.getKiller();
            for (Object entry : hunters) {
                if (!(entry instanceof Player hunter)) {
                    continue;
                }
                Player tracked = resolveTrackedTarget(hunter.getUniqueId());
                if (tracked != null
                        && tracked.getUniqueId().equals(victim.getUniqueId())
                        && attacker != null
                        && attacker.getUniqueId().equals(hunter.getUniqueId())) {
                    send(hunter, "<##F10303>🔮 <##B8FFFB>You eliminated your "
                            + "bounty target <##F10303>" + victim.getName()
                            + "<##B8FFFB>!");
                    stopBounty(hunter);
                }
            }
        }

        @EventHandler
        public void onFrailerQuit(PlayerQuitEvent event) {
            endFrailersFor(event.getPlayer().getUniqueId());
        }

        /** Death — Frailer bar cleanup for the victim's bars. */
        @EventHandler(ignoreCancelled = true)
        public void onFrailerDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            endFrailersFor(victim.getUniqueId());
            List<Object> actives = Vars.getTempList(
                    "-StrengthFrailerActive::" + victim.getUniqueId()
                            + "::*");
            if (actives == null) {
                return;
            }
            for (Object entry : actives) {
                if (!(entry instanceof Player frailerAttacker)) {
                    continue;
                }
                String aUuid = uuidKey(frailerAttacker);
                String vUuid = uuidKey(victim);
                Object bar = Vars.getTemp(
                        "-frailerbar::Attacker::" + aUuid
                                + "::Victim::" + vUuid);
                if (bar instanceof BossBar bossBar) {
                    frailerAttacker.hideBossBar(bossBar);
                    victim.hideBossBar(bossBar);
                    Vars.deleteTemp("-frailerbar::Attacker::" + aUuid
                            + "::Victim::" + vUuid);
                }
                Vars.setTemp("-StrengthLine::" + aUuid + "::" + vUuid,
                        false);
                Vars.deleteTemp("-StrengthFrailerActive::" + vUuid
                        + "::" + aUuid);
            }
        }

        /** Bloodthorns — bonus damage at low attacker health. */
        @EventHandler(ignoreCancelled = true)
        public void onBloodthorns(EntityDamageEvent event) {
            if (!isTrue(Vars.getTemp("-strength::bloodthorns"))) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (!(event instanceof EntityDamageByEntityEvent byEntity)) {
                return;
            }
            if (!(byEntity.getDamager() instanceof Player attacker)) {
                return;
            }
            if (Bliss.isDisabled(attacker)) {
                return;
            }
            if (attacker.equals(victim)) {
                return;
            }
            double attackerHealth = attacker.getHealth() / 2.0; // Skript hearts
            double bloodExtra = 0;
            if (attackerHealth >= 6 && attackerHealth <= 7) {
                bloodExtra = 0.5;
            }
            if (attackerHealth >= 5 && attackerHealth <= 6) {
                bloodExtra = 1;
            }
            if (attackerHealth >= 4 && attackerHealth <= 5) {
                bloodExtra = 1.5;
            }
            if (attackerHealth >= 3 && attackerHealth <= 4) {
                bloodExtra = 2;
            }
            if (attackerHealth < 3) {
                bloodExtra = 2.5;
            }
            if (bloodExtra <= 0) {
                return;
            }
            ItemStack offhand =
                    attacker.getInventory().getItemInOffHand();
            if (Bliss.isWieldingGemOrGold(offhand, "strength")
                    && Bliss.getTier(offhand) == 2
                    && (Bliss.isGoldGem(offhand)
                    || energyOf(offhand) > 3)) {
                event.setDamage(event.getDamage() + (bloodExtra * 2.0));
            }
            ItemStack held = attacker.getInventory()
                    .getItemInMainHand();
            if (Bliss.isWieldingGemOrGold(held, "strength")
                    && Bliss.getTier(held) == 2
                    && (Bliss.isGoldGem(held)
                    || energyOf(held) > 3)) {
                event.setDamage(event.getDamage() + (bloodExtra * 2.0));
            }
        }
    }
}
