package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.commands.CommandManager;
import com.blissmp.managers.Vars;
import com.blissmp.hooks.ActionBars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Entity;
import org.bukkit.command.CommandSender;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Awakened input with Snap and a partial Gilded Wrath implementation. */
final class AwakenedGoldSnap implements Listener {
    private static final long DURATION_MS = 30_000;
    private static final long COOLDOWN_MS = 120_000;
    private static final long WRATH_COOLDOWN_MS = 50_000;
    private static final long RAYLER_COOLDOWN_MS = 90_000;
    private static final long BEAST_COOLDOWN_MS = 45_000;
    private static final long MARK_DURATION_MS = 6_000;
    private static final long LADDER_COOLDOWN_MS = 120_000;
    private final BlissMP plugin;
    private final Map<UUID, Long> snapped = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> wrathCooldowns = new HashMap<>();
    private final Map<UUID, Long> raylerCooldowns = new HashMap<>();
    private final Map<UUID, Long> beastCooldowns = new HashMap<>();
    private final Map<UUID, Long> ladderCooldowns = new HashMap<>();
    private final Map<UUID, BukkitTask> ladderCasts = new HashMap<>();
    private final Map<UUID, AwakenedLadderVisual> ladderVisuals = new HashMap<>();
    private final Map<UUID, GoldDamageGate<EntityDamageEvent>> pendingDamage = new HashMap<>();
    private record Mark(UUID target, long expires) { }
    private final Map<UUID, Mark> marks = new HashMap<>();
    private final Map<UUID, BukkitTask> markVisuals = new HashMap<>();
    private final Map<UUID, BukkitTask> wrathCasts = new HashMap<>();
    private final Map<UUID, BukkitTask> wrathAftermath = new HashMap<>();
    private final Map<UUID, BukkitTask> raylerCasts = new HashMap<>();
    private final Map<UUID, BukkitTask> raylerAftermath = new HashMap<>();
    private BukkitTask cleanup;
    private BukkitTask readyNotices;

    AwakenedGoldSnap(BlissMP plugin) { this.plugin = plugin; }
    void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        registerReset();
        ActionBars.registerAwakenedGold(this::actionbar);
        readyNotices = Bukkit.getScheduler().runTaskTimer(plugin, this::notifyReady, 10L, 10L);
        cleanup = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            snapped.values().removeIf(expiry -> expiry <= now);
            pruneOffline(cooldowns, now);
            pruneOffline(wrathCooldowns, now);
            pruneOffline(raylerCooldowns, now);
            pruneOffline(beastCooldowns, now);
            pruneOffline(ladderCooldowns, now);
            marks.values().removeIf(mark -> mark.expires() <= now);
        }, 1200L, 1200L);
    }
    private static void pruneOffline(Map<UUID, Long> deadlines, long now) {
        deadlines.entrySet().removeIf(entry -> {
            Player player = Bukkit.getPlayer(entry.getKey());
            return AwakenedGoldRules.pruneOfflineCooldown(player != null && player.isOnline(), now, entry.getValue());
        });
    }

    private void registerReset() {
        plugin.getCommands().register(new CommandManager.CommandHandler() {
            @Override public boolean execute(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) { Text.send(sender, "&cYou do not have permission."); return true; }
                if (args.length > 2) { Text.send(sender, "&cUsage: /" + label + " [player] [snap|wrath|rayler|beast|ladder|all]"); return true; }
                Player target = args.length == 0 && sender instanceof Player player ? player
                        : args.length > 0 ? Bukkit.getPlayerExact(args[0]) : null;
                if (target == null) { Text.send(sender, "&cSpecify an online player."); return true; }
                String ability = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "all";
                if (!List.of("snap", "wrath", "rayler", "beast", "ladder", "all").contains(ability)) {
                    Text.send(sender, "&cUnknown ability; choose snap, wrath, rayler, beast, ladder or all.");
                    return true;
                }
                if (ability.equals("all") || ability.equals("snap")) cooldowns.remove(target.getUniqueId());
                if (ability.equals("all") || ability.equals("wrath")) wrathCooldowns.remove(target.getUniqueId());
                if (ability.equals("all") || ability.equals("rayler")) raylerCooldowns.remove(target.getUniqueId());
                if (ability.equals("all") || ability.equals("beast")) beastCooldowns.remove(target.getUniqueId());
                if (ability.equals("all") || ability.equals("ladder")) ladderCooldowns.remove(target.getUniqueId());
                Text.send(sender, "&6Reset " + ability + " cooldown(s) for " + target.getName() + ".");
                return true;
            }
            @Override public List<String> tabComplete(CommandSender sender, String label, String[] args) {
                if (!sender.isOp()) return List.of();
                if (args.length == 1) return CommandManager.filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[0]);
                if (args.length == 2) return CommandManager.filter(List.of("snap", "wrath", "rayler", "beast", "ladder", "all"), args[1]);
                return List.of();
            }
        }, "aggreset");
    }

    void disable() {
        ActionBars.registerAwakenedGold(null);
        HandlerList.unregisterAll(this);
        if (readyNotices != null) readyNotices.cancel();
        if (cleanup != null) cleanup.cancel();
        for (BukkitTask task : wrathCasts.values()) task.cancel();
        wrathCasts.clear();
        for (BukkitTask task : wrathAftermath.values()) task.cancel();
        wrathAftermath.clear();
        for (BukkitTask task : raylerCasts.values()) task.cancel();
        raylerCasts.clear();
        for (BukkitTask task : raylerAftermath.values()) task.cancel();
        raylerAftermath.clear();
        for (BukkitTask task : ladderCasts.values()) task.cancel();
        ladderCasts.clear();
        for (UUID id : Set.copyOf(ladderVisuals.keySet())) clearLadderVisual(id);
        pendingDamage.clear();
        for (BukkitTask task : markVisuals.values()) task.cancel();
        markVisuals.clear();
        marks.clear();
        snapped.clear();
        cooldowns.clear();
        wrathCooldowns.clear();
        raylerCooldowns.clear();
        beastCooldowns.clear();
        ladderCooldowns.clear();
    }
    private String actionbar(Player player) {
        ItemStack held = heldAwakened(player);
        if (held == null || !Bliss.goldGemField(held, "selected").isEmpty()) return null;
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        String wrath = AwakenedGoldRules.cooldownText(now, wrathCooldowns.getOrDefault(id, 0L));
        if (Vars.getInt("agg::set::" + id, 1) == 2) {
            return "&f " + AwakenedGoldRules.cooldownText(now, ladderCooldowns.getOrDefault(id, 0L))
                    + "  <##FFC23A>🔮 " + wrath + "  &f "
                    + AwakenedGoldRules.cooldownText(now, beastCooldowns.getOrDefault(id, 0L));
        }
        return "&f " + AwakenedGoldRules.cooldownText(now, raylerCooldowns.getOrDefault(id, 0L))
                + "  <##FFC23A>🔮 " + wrath + "  &f "
                + AwakenedGoldRules.cooldownText(now, cooldowns.getOrDefault(id, 0L));
    }

    private void notifyReady() {
        long now = System.currentTimeMillis();
        AwakenedSnapBatch.each(Bukkit.getOnlinePlayers(), player ->
                AwakenedSnapBatch.each(List.<Runnable>of(
                        () -> ready(player, cooldowns, now, "&f <##E7D38F>Snap is Ready"),
                        () -> ready(player, wrathCooldowns, now, "&6🔮 <##E7D38F>Gilded Wrath is Ready"),
                        () -> ready(player, raylerCooldowns, now, "&f <##E7D38F>Rayler is Ready"),
                        () -> ready(player, beastCooldowns, now, "&f <##E7D38F>Mark of the Beast is Ready"),
                        () -> ready(player, ladderCooldowns, now, "&f <##E7D38F>Prophet's Ladder is Ready")
                ), Runnable::run, ex -> plugin.getLogger().warning("Awakened Gold ready notice failed: " + ex)),
                ex -> plugin.getLogger().warning("Awakened Gold ready update failed: " + ex));
    }

    private static void ready(Player player, Map<UUID, Long> deadlines, long now, String message) {
        Long deadline = deadlines.get(player.getUniqueId());
        if (deadline != null && deadline <= now) {
            deadlines.remove(player.getUniqueId());
            Text.send(player, message);
        }
    }

    private void notifySafely(Runnable notification) {
        try { notification.run(); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Awakened Gold notification failed: " + ex); }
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

    private boolean blocksGemInteraction(Player player) {
        if (!isSnapped(player, System.currentTimeMillis())) return false;
        return AwakenedGoldRules.snapBlocks(true, gemNamed(player.getInventory().getItemInMainHand()),
                gemNamed(player.getInventory().getItemInOffHand()));
    }

    private void snapWarning(Player player) {
        try { player.sendActionBar(Text.mm("&f <##F6A849>ʏᴏᴜʀ ɢᴇᴍꜱ ᴀʀᴇ ꜱɴᴀᴘᴘᴇᴅ")); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Snap warning failed: " + ex); }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void blockInteraction(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK
                && action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (!blocksGemInteraction(event.getPlayer())) return;
        event.setCancelled(true);
        snapWarning(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void blockEntityInteraction(PlayerInteractEntityEvent event) {
        if (!blocksGemInteraction(event.getPlayer())) return;
        event.setCancelled(true);
        snapWarning(event.getPlayer());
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
        if (event.useInteractedBlock() == Event.Result.DENY && event.getAction() == Action.RIGHT_CLICK_BLOCK) return;
        Player caster = event.getPlayer();
        ItemStack item = heldAwakened(caster);
        if (item == null) return;
        long now = System.currentTimeMillis();
        boolean selected = !Bliss.goldGemField(item, "selected").isEmpty();
        if (AwakenedGoldRules.cancelAwakenedMainUse(Bliss.isAwakenedGoldGem(caster.getInventory().getItemInMainHand()), selected)) {
            event.setCancelled(true);
        }
        if (selected || isSnapped(caster, now)) return;
        if (caster.isSneaking()) {
            if (now < wrathCooldowns.getOrDefault(caster.getUniqueId(), 0L)
                    || wrathCasts.containsKey(caster.getUniqueId()) || wrathCasts.size() >= 32) return;
            wrathCooldowns.put(caster.getUniqueId(), now + WRATH_COOLDOWN_MS);
            startWrath(caster);
            return;
        }
        if (Vars.getInt("agg::set::" + caster.getUniqueId(), 1) == 2) {
            castBeast(caster, now);
            return;
        }
        if (!AwakenedGoldRules.snapReady(true, selected, caster.isSneaking(), isSnapped(caster, now),
                now, cooldowns.getOrDefault(caster.getUniqueId(), 0L))) return;
        cooldowns.put(caster.getUniqueId(), now + COOLDOWN_MS);
        List<Player> targets = new ArrayList<>();
        Set<String> types = new HashSet<>();
        Location origin = caster.getLocation();
        // Apply gameplay state to every eligible target before rendering or inspecting inventories.
        AwakenedSnapBatch.each(caster.getWorld().getPlayers(), target -> {
            boolean sameWorld = origin.getWorld().equals(target.getWorld());
            double distance = sameWorld ? origin.distanceSquared(target.getLocation()) : Double.NaN;
            if (!AwakenedGoldRules.snapTarget(target.equals(caster), target.isOnline(), target.isValid(),
                    target.isDead(), sameWorld, distance)) return;
            snapped.put(target.getUniqueId(), now + DURATION_MS);
            targets.add(target);
        }, ex -> plugin.getLogger().warning("Snap target could not be applied: " + ex));
        AwakenedSnapBatch.each(targets, target -> {
            for (ItemStack carried : target.getInventory().getContents()) {
                if (carried != null && carried.hasItemMeta() && carried.getItemMeta().displayName() != null)
                    types.addAll(AwakenedGoldRules.snapGemTypes(Text.plain(carried.getItemMeta().displayName())));
            }
        }, ex -> plugin.getLogger().warning("Snap could not inspect one target's gems: " + ex));
        String names = AwakenedGoldRules.snapGemList(types);
        String message = "&f &fSnap disabled " + names;
        AwakenedSnapBatch.each(targets, target -> {
            Location location = target.getLocation().add(0, 1, 0);
            var world = location.getWorld();
            if (world == null || !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return;
            AwakenedSnapBatch.each(List.<Runnable>of(
                    () -> world.spawnParticle(Particle.DUST, location, 25, .5, .5, .5, 0,
                            new Particle.DustOptions(Color.fromRGB(242, 200, 110), 2), true),
                    () -> world.spawnParticle(Particle.END_ROD, location, 12, .4, .6, .4, .05, null, true)),
                    Runnable::run, ex -> plugin.getLogger().warning("Snap particle cue failed: " + ex));
        }, ex -> plugin.getLogger().warning("Snap target particles failed: " + ex));
        AwakenedSnapBatch.each(targets, target -> Text.send(target, message),
                ex -> plugin.getLogger().warning("Snap target notification failed: " + ex));
        AwakenedSnapBatch.each(targets, target -> target.showTitle(AwakenedGoldVisuals.snapFlash()),
                ex -> plugin.getLogger().warning("Snap target flash failed: " + ex));
        try { Text.send(caster, message); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Snap caster notification failed: " + ex); }
        try { caster.showTitle(AwakenedGoldVisuals.snapFlash()); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Snap caster flash failed: " + ex); }
        AwakenedGoldSounds.play(plugin, origin, AwakenedGoldSounds.SNAP_OPEN);
    }
    /** An active mark takes precedence over aimed or nearby targets. */
    private LivingEntity pickTarget(Player caster, int radius, boolean preferMark, long now) {
        if (preferMark) {
            Mark mark = marks.get(caster.getUniqueId());
            Entity entity = mark == null ? null : Bukkit.getEntity(mark.target());
            if (entity instanceof LivingEntity living && mark != null
                    && AwakenedGoldRules.validMark(living.isValid() && !living.isDead(),
                    living.getWorld().equals(caster.getWorld()), now, mark.expires())) return living;
        }
        Entity aimed = caster.getTargetEntity(radius);
        if (aimed instanceof LivingEntity living && AwakenedGoldRules.targetCandidate(living.equals(caster),
                living.isValid(), living.isDead(), living.getWorld().equals(caster.getWorld()))) return living;
        LivingEntity nearest = null;
        double best = radius * radius;
        Location from = caster.getLocation();
        for (Entity entity : caster.getNearbyEntities(radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living) || !AwakenedGoldRules.targetCandidate(living.equals(caster),
                    living.isValid(), living.isDead(), living.getWorld().equals(caster.getWorld()))) continue;
            double distance = from.distanceSquared(living.getLocation());
            if (Double.isFinite(distance) && distance <= best) { nearest = living; best = distance; }
        }
        return nearest;
    }

    private void castBeast(Player caster, long now) {
        UUID id = caster.getUniqueId();
        if (now < beastCooldowns.getOrDefault(id, 0L)) return;
        BukkitTask previousVisual = markVisuals.remove(id);
        if (previousVisual != null) previousVisual.cancel();
        marks.remove(id);
        LivingEntity target = pickTarget(caster, 25, false, now);
        if (target == null) { caster.sendActionBar(Text.mm("&cNo one to mark.")); return; }
        beastCooldowns.put(id, now + BEAST_COOLDOWN_MS);
        Mark activeMark = new Mark(target.getUniqueId(), now + MARK_DURATION_MS);
        marks.put(id, activeMark);
        notifySafely(() -> Text.send(caster, "&6🔮 Mark of the Beast: &f" + target.getName()));
        try { AwakenedGoldSounds.play(plugin, target.getLocation(), AwakenedGoldSounds.BEAST_OPEN); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Mark of the Beast sound setup failed: " + ex); }
        // The visual budget must not prevent the six-second mark from working.
        if (!AwakenedGoldRules.markVisualAllowed(markVisuals.size())) {
            notifySafely(() -> Text.send(caster, "&eYour mark is active, but its visual was skipped because too many effects are running."));
            return;
        }
        BukkitRunnable visual = new BukkitRunnable() {
            private int tick;
            @Override public void run() {
                try { advance(); }
                catch (RuntimeException ex) {
                    stopMarkVisual(id, this);
                    plugin.getLogger().warning("Mark of the Beast visual stopped: " + ex.getMessage());
                }
            }
            private void advance() {
                Mark mark = marks.get(id);
                long current = System.currentTimeMillis();
                if (mark != activeMark) { stopMarkVisual(id, this); return; }
                if (!caster.isOnline() || !AwakenedGoldRules.validMark(target.isValid() && !target.isDead(),
                        caster.getWorld().equals(target.getWorld()), current, mark.expires())) {
                    marks.remove(id, activeMark);
                    stopMarkVisual(id, this);
                    return;
                }
                if (tick >= 120) { stopMarkVisual(id, this); return; }
                tick++;
                Location center = target.getLocation();
                Particle.DustOptions magenta = new Particle.DustOptions(Color.fromRGB(205, 20, 160), 1.4f);
                for (int arc = 1; arc <= 3; arc++) {
                    for (int i = 1; i <= 8; i++) {
                        beastDust(center, BeastMarkGeometry.arc(tick, arc, i), magenta, .04);
                    }
                }
                if (tick % 2 == 0) {
                    Particle.DustOptions white = new Particle.DustOptions(Color.WHITE, .9f);
                    Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(230, 185, 60), 1.1f);
                    for (int i = 1; i <= 24; i++) beastDust(center, BeastMarkGeometry.whiteRing(tick, i), white, 0);
                    for (int i = 1; i <= 14; i++) beastDust(center, BeastMarkGeometry.goldRing(tick, i), gold, .03);
                }
                if (tick % 20 == 0) center.getWorld().playSound(center, "block.beacon.ambient", .8f, 1.8f);
            }
        };
        try { markVisuals.put(id, visual.runTaskTimer(plugin, 1L, 1L)); }
        catch (RuntimeException ex) {
            plugin.getLogger().warning("Mark of the Beast visual could not start: " + ex.getMessage());
            notifySafely(() -> Text.send(caster, "&eYour mark is active, but its visual could not start."));
        }
    }

    private void stopMarkVisual(UUID id, BukkitRunnable visual) {
        BukkitTask current = markVisuals.get(id);
        if (current != null && current.getTaskId() == visual.getTaskId()) markVisuals.remove(id);
        visual.cancel();
    }

    private static void beastDust(Location center, BeastMarkGeometry.Point point,
                                  Particle.DustOptions color, double spread) {
        Location at = center.clone().add(point.x(), point.y(), point.z());
        if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
        at.getWorld().spawnParticle(Particle.DUST, at, 1, spread, spread, spread, 0, color, true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void castRayler(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.LEFT_CLICK_AIR && event.getAction() != Action.LEFT_CLICK_BLOCK) return;
        if (event.useInteractedBlock() == Event.Result.DENY && event.getAction() == Action.LEFT_CLICK_BLOCK) return;
        Player caster = event.getPlayer();
        ItemStack item = heldAwakened(caster);
        long now = System.currentTimeMillis();
        if (item == null || !Bliss.goldGemField(item, "selected").isEmpty() || isSnapped(caster, now)) return;
        if (Vars.getInt("agg::set::" + caster.getUniqueId(), 1) == 2) {
            castLadder(caster, now);
            return;
        }
        if (now < raylerCooldowns.getOrDefault(caster.getUniqueId(), 0L)
                || raylerCasts.containsKey(caster.getUniqueId()) || raylerCasts.size() >= 32) return;
        raylerCooldowns.put(caster.getUniqueId(), now + RAYLER_COOLDOWN_MS);
        startRayler(caster);
    }

    private void castLadder(Player caster, long now) {
        UUID id = caster.getUniqueId();
        if (now < ladderCooldowns.getOrDefault(id, 0L) || ladderCasts.containsKey(id) || ladderCasts.size() >= 32) return;
        LivingEntity target = pickTarget(caster, 30, true, now);
        if (target == null) { caster.sendActionBar(Text.mm("&cNo one to judge.")); return; }
        ladderCooldowns.put(id, now + LADDER_COOLDOWN_MS);
        UUID originalWorld = caster.getWorld().getUID();
        notifySafely(() -> Text.send(caster, "&6🔮 You have activated Prophet's Ladder"));
        Location at = target.getLocation();
        AwakenedGoldSounds.play(plugin, at, AwakenedGoldSounds.LADDER_OPEN);
        try {
            Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(250, 200, 40), 1.3f);
            for (int spoke = 1; spoke <= 24; spoke++) for (int ring = 1; ring <= 5; ring++) {
                LadderGeometry.Point point = LadderGeometry.opening(spoke, ring);
                Location sample = at.clone().add(point.x(), point.y(), point.z());
                if (!sample.getWorld().isChunkLoaded(sample.getBlockX() >> 4, sample.getBlockZ() >> 4)) continue;
                sample.getWorld().spawnParticle(Particle.DUST, sample, 1, 0, 0, 0, 0, gold, true);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Prophet's Ladder opening particles failed: " + ex.getMessage());
        }
        try { ladderVisuals.put(id, AwakenedLadderVisual.spawn(plugin, target)); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Prophet's Ladder display failed: " + ex.getMessage()); }
        BukkitRunnable cast = new BukkitRunnable() {
            private int tick;
            private Location lastCenter = at.clone();
            private boolean particlesActive = true;
            @Override public void run() {
                try { advance(); }
                catch (RuntimeException ex) {
                    clearLadderVisual(id);
                    ladderCasts.remove(id);
                    cancel();
                    plugin.getLogger().warning("Prophet's Ladder stopped after an error: " + ex.getMessage());
                }
            }
            private void advance() {
                if (!caster.isOnline() || caster.isDead() || !target.isValid() || target.isDead()
                        || !caster.getWorld().getUID().equals(originalWorld)
                        || !caster.getWorld().equals(target.getWorld())) {
                    clearLadderVisual(id);
                    ladderCasts.remove(id);
                    cancel();
                    return;
                }
                tick++;
                Location center = target.getLocation();
                if (tick <= 60) lastCenter = center.clone();
                AwakenedLadderVisual visual = ladderVisuals.get(id);
                if (visual != null) {
                    try {
                        if (tick == 1) visual.expand();
                        if (tick <= 60) visual.follow(target);
                        if (tick == LadderGeometry.RETRACT_TICK) visual.retract();
                    } catch (RuntimeException ex) {
                        clearLadderVisual(id);
                        plugin.getLogger().warning("Prophet's Ladder display stopped: " + ex.getMessage());
                    }
                }
                if (particlesActive && LadderGeometry.columnPulse(tick)) {
                    try {
                        var random = java.util.concurrent.ThreadLocalRandom.current();
                        for (int particle = 0; particle < 4; particle++) {
                            var offset = LadderGeometry.column(random.nextDouble(Math.PI * 2), random.nextDouble(6));
                            Location point = center.clone().add(offset.x(), offset.y(), offset.z());
                            if (!point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) continue;
                            var dust = new Particle.DustOptions(Color.fromRGB(255, 236, 170), (float) random.nextDouble(.7, 1.2));
                            point.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust, true);
                        }
                    } catch (RuntimeException ex) {
                        particlesActive = false;
                        plugin.getLogger().warning("Prophet's Ladder particles stopped: " + ex.getMessage());
                    }
                }
                if (AwakenedGoldRules.ladderPulse(tick)) {
                    ladderDamagePulse(target);
                    AwakenedGoldSounds.play(plugin, center, AwakenedGoldSounds.LADDER_PULSE);
                }
                if (tick == LadderGeometry.RETRACT_TICK) {
                    try { lastCenter.getWorld().playSound(lastCenter, "block.beacon.deactivate", 1.4f, 1f); }
                    catch (RuntimeException ex) { plugin.getLogger().warning("Prophet's Ladder end sound failed: " + ex.getMessage()); }
                }
                if (tick >= LadderGeometry.CLEANUP_TICK) {
                    clearLadderVisual(id);
                    ladderCasts.remove(id);
                    cancel();
                }
            }
        };
        try { ladderCasts.put(id, cast.runTaskTimer(plugin, 1L, 1L)); }
        catch (RuntimeException ex) {
            clearLadderVisual(id);
            plugin.getLogger().warning("Prophet's Ladder could not start: " + ex.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void observeGoldAbilityDamage(EntityDamageEvent event) {
        GoldDamageGate<EntityDamageEvent> gate = pendingDamage.get(event.getEntity().getUniqueId());
        if (gate != null) gate.observe(event);
    }

    private boolean confirmedAbilityDamage(LivingEntity target, double amount) {
        UUID id = target.getUniqueId();
        // A nested hit still deals normal damage, but never claims follow-up effects.
        if (pendingDamage.containsKey(id)) { target.damage(amount); return false; }
        GoldDamageGate<EntityDamageEvent> gate = new GoldDamageGate<>();
        pendingDamage.put(id, gate);
        try { target.damage(amount); }
        finally { pendingDamage.remove(id, gate); }
        EntityDamageEvent event = gate.single();
        return event != null && gate.allows(target.getLastDamageCause(), event.isCancelled(), event.getFinalDamage(),
                target.isValid() && !target.isDead());
    }

    private void ladderDamagePulse(LivingEntity target) {
        List<EquipmentSlot> slots = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
        var equipment = target.getEquipment();
        Map<EquipmentSlot, ItemStack> before = new java.util.EnumMap<>(EquipmentSlot.class);
        if (equipment != null) for (EquipmentSlot slot : slots) {
            ItemStack item = equipment.getItem(slot);
            if (item != null && !item.getType().isAir()) before.put(slot, item.clone());
        }
        if (!confirmedAbilityDamage(target, 2)) return; // One Skript heart, without an attacker.
        equipment = target.getEquipment();
        if (equipment == null) return;
        for (EquipmentSlot slot : slots) {
            ItemStack snapshot = before.get(slot);
            if (GoldDamageGate.unchanged(snapshot, equipment.getItem(slot))) target.damageItemStack(slot, 100);
        }
    }

    private void clearLadderVisual(UUID id) {
        AwakenedLadderVisual visual = ladderVisuals.remove(id);
        if (visual != null) {
            try { visual.close(); }
            catch (RuntimeException ex) { plugin.getLogger().warning("Prophet's Ladder display cleanup failed: " + ex.getMessage()); }
        }
    }

    private void startRayler(Player caster) {
        UUID id = caster.getUniqueId();
        Location origin = caster.getEyeLocation();
        UUID world = origin.getWorld().getUID();
        Vector direction = origin.getDirection().normalize();
        Vector referenceUp = Math.abs(direction.getY()) > .95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector right = direction.clone().crossProduct(referenceUp).normalize();
        Vector up = right.clone().crossProduct(direction).normalize();
        Set<UUID> hit = new HashSet<>();
        hit.add(id);
        notifySafely(() -> Text.send(caster, "&6🔮 You have activated Rayler"));
        try {
            origin.getWorld().playSound(origin, "block.beacon.power_select", 1.5f, 1.4f);
            origin.getWorld().playSound(origin, "entity.illusioner.cast_spell", 1.2f, .8f);
            origin.getWorld().playSound(origin, "block.amethyst_block.resonate", 1.5f, .6f);
        } catch (RuntimeException ex) { plugin.getLogger().warning("Rayler opening sound failed: " + ex.getMessage()); }
        BukkitRunnable cast = new BukkitRunnable() {
            private double head = 1.5;
            private int tick;
            private boolean visualsActive = true;
            @Override public void run() {
                try { advance(); }
                catch (RuntimeException ex) {
                    raylerCasts.remove(id);
                    cancel();
                    plugin.getLogger().warning("Rayler stopped after an error: " + ex.getMessage());
                }
            }
            private void advance() {
                if (!caster.isOnline() || caster.isDead() || !caster.getWorld().getUID().equals(world)) {
                    raylerCasts.remove(id);
                    cancel();
                    return;
                }
                double next = AwakenedGoldRules.raylerNext(head);
                Location at = origin.clone().add(direction.clone().multiply(next));
                if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) {
                    raylerCasts.remove(id);
                    cancel(); // Do not load chunks or detonate beyond the loaded world.
                    return;
                }
                if (visualsActive) {
                    try {
                        RaylerVisuals.cast(origin, direction, right, up, tick + 1, next);
                        RaylerVisuals.segment(origin, direction, right, up, head, next);
                        RaylerVisuals.front(at);
                        if ((tick + 1) % 3 == 0) {
                            at.getWorld().playSound(at, "block.amethyst_block.chime", 1f, .6f + (tick + 1) * .04f);
                            at.getWorld().playSound(at, "entity.firework_rocket.twinkle_far", .6f, 1.4f);
                        }
                    } catch (RuntimeException ex) {
                        visualsActive = false;
                        plugin.getLogger().warning("Rayler visuals stopped: " + ex.getMessage());
                    }
                }
                head = next;
                tick++;
                raylerHit(at, caster, direction, hit, 3, true);
                if (head >= 36 || at.getBlock().getType().isSolid()) {
                    raylerCasts.remove(id);
                    cancel();
                    try {
                        at.getWorld().playSound(at, "entity.generic.explode", 1.2f, 1.3f);
                        at.getWorld().playSound(at, "entity.firework_rocket.large_blast", 1.5f, .9f);
                        at.getWorld().playSound(at, "block.amethyst_block.resonate", 1.5f, 1.6f);
                    } catch (RuntimeException ex) { plugin.getLogger().warning("Rayler end sound failed: " + ex.getMessage()); }
                    raylerHit(at, caster, direction, hit, 4, false);
                    startRaylerAftermath(caster, origin, at, direction, right, up, head);
                }
            }
        };
        try { raylerCasts.put(id, cast.runTaskTimer(plugin, 1L, 1L)); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Rayler could not start: " + ex.getMessage()); }
    }

    private void startRaylerAftermath(Player caster, Location origin, Location end, Vector direction,
                                       Vector right, Vector up, double head) {
        UUID id = caster.getUniqueId();
        BukkitTask old = raylerAftermath.remove(id);
        if (old != null) old.cancel();
        if (raylerAftermath.size() >= 32) return;
        Location start = origin.clone(), center = end.clone();
        Vector axis = direction.clone(), horizontal = right.clone(), vertical = up.clone();
        UUID world = center.getWorld().getUID();
        BukkitRunnable effect = new BukkitRunnable() {
            private int tick;
            @Override public void run() {
                try {
                    if (!caster.isOnline() || caster.isDead() || !caster.getWorld().getUID().equals(world)
                            || !center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) {
                        raylerAftermath.remove(id); cancel(); return;
                    }
                    tick++;
                    if (RaylerAftermathGeometry.burstTick(tick)) RaylerVisuals.ending(center, axis);
                    if (RaylerAftermathGeometry.traceTick(tick)) RaylerVisuals.segment(start, axis, horizontal, vertical, 1, head);
                    if (tick >= 30) { raylerAftermath.remove(id); cancel(); }
                } catch (RuntimeException ex) {
                    raylerAftermath.remove(id);
                    cancel();
                    plugin.getLogger().warning("Rayler aftermath stopped: " + ex.getMessage());
                }
            }
        };
        try { raylerAftermath.put(id, effect.runTaskTimer(plugin, 1L, 1L)); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Rayler aftermath could not start: " + ex.getMessage()); }
    }

    private void raylerHit(Location center, Player caster, Vector direction, Set<UUID> hit, double radius, boolean knockback) {
        for (Entity entity : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target)) continue;
            try {
                if (!AwakenedGoldRules.raylerTarget(target.equals(caster), !target.isDead(), hit.contains(target.getUniqueId()),
                        center.distanceSquared(target.getLocation()), radius)) continue;
                hit.add(target.getUniqueId());
                boolean damaged = confirmedAbilityDamage(target, 8); // Four Skript hearts, without an attacker.
                if (AwakenedGoldRules.raylerKnockback(knockback, damaged, center.getWorld().equals(target.getWorld()))) {
                    target.setVelocity(direction.clone().multiply(.8).add(new Vector(0, .3, 0)));
                    try { target.getWorld().playSound(target.getLocation(), "entity.firework_rocket.blast", 1f, 1.2f); }
                    catch (RuntimeException ex) { plugin.getLogger().warning("Rayler hit sound failed: " + ex.getMessage()); }
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Rayler target effect failed for " + target.getUniqueId() + ": " + ex.getMessage());
            }
        }
    }

    private void startWrath(Player caster) {
        UUID id = caster.getUniqueId();
        UUID world = caster.getWorld().getUID();
        notifySafely(() -> Text.send(caster, "&6🔮 You have activated Gilded Wrath"));
        Location origin = caster.getLocation();
        try {
            caster.getWorld().playSound(origin, "block.beacon.activate", 1.5f, 1.5f);
            caster.getWorld().playSound(origin, "block.amethyst_block.resonate", 1.5f, .8f);
            caster.getWorld().playSound(origin, "block.respawn_anchor.charge", 1.2f, .7f);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Wrath opening sound failed: " + ex.getMessage());
        }
        BukkitRunnable cast = new BukkitRunnable() {
            private int tick;
            private boolean visualsEnabled = true;
            @Override public void run() {
                try { advance(); }
                catch (RuntimeException ex) {
                    wrathCasts.remove(id);
                    cancel();
                    plugin.getLogger().warning("Wrath stopped after an error: " + ex.getMessage());
                }
            }
            private void advance() {
                if (!caster.isOnline() || caster.isDead() || !caster.getWorld().getUID().equals(world)) {
                    wrathCasts.remove(id);
                    cancel();
                    return;
                }
                Location center = caster.getLocation();
                if (++tick <= 21) {
                    if (visualsEnabled) {
                        try { WrathVisual.windup(center, tick); }
                        catch (RuntimeException ex) {
                            visualsEnabled = false;
                            plugin.getLogger().warning("Wrath windup visual failed: " + ex.getMessage());
                        }
                    }
                    return;
                }
                wrathCasts.remove(id);
                cancel();
                detonate(caster, center);
                startWrathAftermath(id, center);
            }
        };
        try { wrathCasts.put(id, cast.runTaskTimer(plugin, 1L, 1L)); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Wrath could not start: " + ex.getMessage()); }
    }

    private void startWrathAftermath(UUID id, Location origin) {
        BukkitTask previous = wrathAftermath.remove(id);
        if (previous != null) previous.cancel();
        Location center = origin.clone();
        try { WrathVisual.burst(center); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Wrath burst visual failed: " + ex.getMessage()); }
        if (wrathAftermath.size() >= 32) return;
        BukkitRunnable visual = new BukkitRunnable() {
            private int tick;
            @Override public void run() {
                if (!center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) {
                    wrathAftermath.remove(id); cancel(); return;
                }
                try { WrathVisual.aftermath(center, ++tick); }
                catch (RuntimeException ex) {
                    plugin.getLogger().warning("Wrath aftermath visual stopped: " + ex.getMessage());
                    wrathAftermath.remove(id); cancel(); return;
                }
                if (tick >= 40) { wrathAftermath.remove(id); cancel(); }
            }
        };
        try { wrathAftermath.put(id, visual.runTaskTimer(plugin, 1L, 1L)); }
        catch (RuntimeException ex) { plugin.getLogger().warning("Wrath aftermath could not start: " + ex.getMessage()); }
    }

    private void detonate(Player caster, Location center) {
        AwakenedSnapBatch.each(List.<Runnable>of(
                () -> center.getWorld().playSound(center, "entity.warden.sonic_boom", 1f, 1.6f),
                () -> center.getWorld().playSound(center, "item.mace.smash_ground_heavy", 1.2f, .7f),
                () -> center.getWorld().playSound(center, "block.bell.resonate", 1.2f, 1.3f),
                () -> center.getWorld().playSound(center, "entity.firework_rocket.large_blast", 1.2f, .8f),
                () -> center.getWorld().spawnParticle(Particle.END_ROD, center.clone().add(0, 1, 0),
                        40, .5, .5, .5, .35, null, true),
                () -> center.getWorld().spawnParticle(Particle.WAX_ON, center.clone().add(0, 1.5, 0),
                        20, 2.5, 1.2, 2.5, 0, null, true)
        ), Runnable::run, ex -> plugin.getLogger().warning("Wrath detonation effect failed: " + ex.getMessage()));
        for (Entity entity : center.getWorld().getNearbyEntities(center, 7, 7, 7)) {
            if (!(entity instanceof LivingEntity target)) continue;
            try {
                double distance = center.distanceSquared(target.getLocation());
                if (!AwakenedGoldRules.wrathTarget(target.equals(caster), !target.isDead(), distance)) continue;
                if (!confirmedAbilityDamage(target, 6) || !center.getWorld().equals(target.getWorld())) continue;
                Vector direction = target.getLocation().toVector().subtract(center.toVector()).setY(0);
                if (direction.lengthSquared() > .0001) target.setVelocity(direction.normalize().multiply(1.3).setY(.6));
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Wrath target effect failed for " + target.getUniqueId() + ": " + ex.getMessage());
            }
        }
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        BukkitTask task = wrathCasts.remove(event.getPlayer().getUniqueId());
        if (task != null) task.cancel();
        BukkitTask aftermath = wrathAftermath.remove(event.getPlayer().getUniqueId());
        if (aftermath != null) aftermath.cancel();
        BukkitTask ladder = ladderCasts.remove(event.getPlayer().getUniqueId());
        if (ladder != null) ladder.cancel();
        clearLadderVisual(event.getPlayer().getUniqueId());
        BukkitTask rayler = raylerCasts.remove(event.getPlayer().getUniqueId());
        if (rayler != null) rayler.cancel();
        BukkitTask raylerEnd = raylerAftermath.remove(event.getPlayer().getUniqueId());
        if (raylerEnd != null) raylerEnd.cancel();
        UUID id = event.getPlayer().getUniqueId();
        BukkitTask mark = markVisuals.remove(id);
        if (mark != null) mark.cancel();
        marks.remove(id);
    }

}
