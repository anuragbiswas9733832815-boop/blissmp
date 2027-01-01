package com.blissmp.features.gems;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.features.gems.astra.AstraDaggerSystem;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.WorldBorder;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Gems/NemAstra.sk} — the Nemesis Astra gem: phantom
 * daggers (5-shot sequence with armor-stand holsters and an aqua boss bar),
 * Dimensional Drift (invisibility + mounted horse dash), Unbounded
 * (spectator strike with a 15 s window), Astral Void / Astral Projection
 * (Citizens decoy + world border + dust loop), {@code captureplace}, the
 * phasing dodge passive and the mob-kill collection bookkeeping.
 *
 * <p>Shared pieces: the dagger projectiles come from
 * {@link AstraDaggerSystem} (extracted from {@code astra.sk}); Citizens NPCs
 * go through a reflective bridge (soft-dependency — absent Citizens degrades
 * to a projection without a decoy NPC); the {@code while} projection loop
 * polls the {@code {-AstralProjection}} flag every 10 ticks and only reaches
 * its post-loop cleanup when some other handler (astra.sk's spectating /
 * NPC-click flows) clears the flag — exactly the Skript structure.</p>
 */
public final class NemAstraFeature implements Feature {

    private Listener listener;
    private final NemAstralVoid astralVoids = new NemAstralVoid();
    private final List<BukkitTask> tasks = new ArrayList<>();

    @Override
    public String name() {
        return "Gems/NemAstra.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        listener = new NemListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        CommandManager commands = plugin.getCommands();
        commands.register(this::daggerCommand, "astra-dagger", "dagger",
                "astra:dagger");
        commands.register(this::driftCommand, "astra-drift", "drift",
                "astra:drift");
        commands.register(this::unboundedCommand, "astra-unbounded",
                "unbounded", "astra:unbounded");
        commands.register(this::projectAndVoidCommand, "astra-projectandvoid",
                "projectandvoid", "astra:projectandvoid");
        commands.register(this::capturePlaceCommand, "astra-captureplace",
                "captureplace", "astra:captureplace");
    }

    @Override
    public void disable() {
        astralVoids.clear();
        for (BukkitTask task : tasks) {
            task.cancel();
        }
        tasks.clear();
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    private BukkitTask later(long delay, Runnable body) {
        BukkitTask task = Bukkit.getScheduler().runTaskLater(
                BlissMP.getInstance(), body, delay);
        tasks.add(task);
        return task;
    }

    private BukkitTask timer(long delay, long period, java.util.function.Consumer<BukkitTask> body) {
        final BukkitTask[] box = new BukkitTask[1];
        box[0] = Bukkit.getScheduler().runTaskTimer(BlissMP.getInstance(), () -> {
            if (box[0] != null && box[0].isCancelled()) {
                return;
            }
            body.accept(box[0]);
        }, delay, period);
        tasks.add(box[0]);
        return box[0];
    }

    private static void send(Player player, String miniMessage) {
        player.sendMessage(Text.mm(miniMessage));
    }

    private static long ms(int minutes, int seconds) {
        return minutes * 60_000L + seconds * 1000L; // toMilliseconds()
    }

    // ------------------------------------------------------------------
    // /astra:dagger — phantom daggers
    // ------------------------------------------------------------------

    private boolean daggerCommand(org.bukkit.command.CommandSender sender,
                                  String label, String[] args) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        UUID uuid = player.getUniqueId();
        if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
            send(player, "<##A01FFF>🔮 &cYou aren't cursed.");
            return true;
        }
        if (player.getGameMode() == GameMode.SPECTATOR) return true;
        if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
            return true;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-Unbounded::" + uuid))) {
            return true;
        }
        if (Bliss.isDisabled(player)) {
            return true;
        }
        if (!Boolean.TRUE.equals(Vars.getTemp("-Daggers::" + uuid))) {
            String key = "Daggers::" + uuid;
            if (!Bliss.canUsePower(key)) {
                String message = Bliss.getActionBarCooldown(key);
                send(player, "<##A01FFF>🔮 <##C7C7C7>Phantom Daggers "
                        + "<##FF686F>are on cooldown for <##A01FFF>" + message);
                return true;
            }
            send(player, "<##A01FFF>🔮 <##B8FFFB>You have used "
                    + "<##C7C7C7>Phantom Daggers");
            Object existing = Vars.getTemp("-daggersBossBar::" + uuid);
            if (existing instanceof BossBar oldBar) {
                player.hideBossBar(oldBar);
            }
            // Skript `color aqua` → nearest bar colour by RGB = BLUE
            // (adventure/Bukkit bar colours have no aqua); Skript's
            // `solid bar` style = adventure Overlay.PROGRESS
            BossBar bar = BossBar.bossBar(Component.text("Daggers"), 1f,
                    net.kyori.adventure.bossbar.BossBar.Color.BLUE,
                    net.kyori.adventure.bossbar.BossBar.Overlay.PROGRESS);
            Vars.setTemp("-daggersBossBar::" + uuid, bar);
            Vars.setTemp("-daggersBossBarProgress::" + uuid, 100);
            player.showBossBar(bar);
            Vars.setTemp("-daggerAmount::" + uuid, 5);
            Vars.setTemp("-NemDaggerSession::" + uuid, UUID.randomUUID());
            Vars.setTemp("-Daggers::" + uuid, true);
            Vars.setTemp("-daggercooldown::" + uuid, false);
            List<Object> existingPlayers = Vars.getTempList("-AstraDaggerPlayers::*");
            List<Object> daggerPlayers = existingPlayers == null ? new ArrayList<>() : new ArrayList<>(existingPlayers);
            if (!daggerPlayers.contains(player)) daggerPlayers.add(player);
            Vars.setTemp("-AstraDaggerPlayers::*", daggerPlayers);
            for (int i = 1; i <= 5; i++) {
                Vars.setTemp("-ShotDagger" + i + "::" + uuid, false);
                spawnDaggerStand(player, i);
            }
            return true;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-daggercooldown::" + uuid))) {
            return true;
        }
        Object amountObj = Vars.getTemp("-daggerAmount::" + uuid);
        int amount = amountObj instanceof Number n ? n.intValue() : 0;
        int standIndex = NemAstraDaggerRules.standForAmount(amount);
        if (standIndex == 0) return true;
        player.playSound(player.getLocation(), "item.trident.throw", 1f, 2f);
        Vars.setTemp("-daggercooldown::" + uuid, true);
        Vars.setTemp("-daggerAmount::" + uuid, amount - 1);
        Vars.setTemp("-ShotDagger" + standIndex + "::" + uuid, true);
        killDaggerStand(player, standIndex);
        AstraDaggerSystem.launchDagger(player);
        if (amount == 1) {
            Vars.setTemp("-Daggers::" + uuid, false);
            Vars.deleteTemp("-NemDaggerSession::" + uuid);
            Vars.setTemp("-daggercooldown::" + uuid, false);
            Vars.deleteTemp("-daggersBossBarProgress::" + uuid);
            Object barObj = Vars.getTemp("-daggersBossBar::" + uuid);
            if (barObj instanceof BossBar bar) player.hideBossBar(bar);
            Bliss.blissSetCooldown("Daggers::" + uuid, ms(1, 30), player);
        } else {
            Object session = Vars.getTemp("-NemDaggerSession::" + uuid);
            later(NemAstraDaggerRules.SHOT_DELAY_TICKS, () -> {
                if (NemAstraDaggerRules.sameSession(session, Vars.getTemp("-NemDaggerSession::" + uuid))) {
                    Vars.setTemp("-daggercooldown::" + uuid, false);
                }
            });
        }
        return true;
    }

    private static ItemStack daggerHelmet() {
        ItemStack item = new ItemStack(Material.NAUTILUS_SHELL);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            com.blissmp.utils.Bliss.setCustomModelData(meta, 230);
            meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static void spawnDaggerStand(Player player, int index) {
        ItemStack helmet = daggerHelmet();
        ArmorStand stand = player.getWorld().spawn(player.getLocation(),
                ArmorStand.class, as -> {
                    as.setMarker(true);
                    as.setInvisible(true);
                    as.setInvulnerable(true);
                    as.setPersistent(false);
                    as.addScoreboardTag("astra_phantom_dagger_display");
                    as.addDisabledSlots(org.bukkit.inventory.EquipmentSlot.HEAD, org.bukkit.inventory.EquipmentSlot.CHEST,
                            org.bukkit.inventory.EquipmentSlot.LEGS, org.bukkit.inventory.EquipmentSlot.FEET,
                            org.bukkit.inventory.EquipmentSlot.HAND, org.bukkit.inventory.EquipmentSlot.OFF_HAND);
                    as.getEquipment().setHelmet(helmet.clone());
                });
        Vars.setTemp("-Dagger" + index + "::" + player.getUniqueId(), stand);
    }

    private static void killDaggerStand(Player player, int index) {
        Object stand = Vars.getTemp(
                "-Dagger" + index + "::" + player.getUniqueId());
        if (stand instanceof Entity entity && !entity.isDead()) {
            entity.remove();
        }
    }

    // ------------------------------------------------------------------
    // /astra:drift — dimensional drift
    // ------------------------------------------------------------------

    private boolean driftCommand(org.bukkit.command.CommandSender sender,
                                 String label, String[] args) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        UUID uuid = player.getUniqueId();
        if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
            send(player, "<##A01FFF>🔮 &cYou aren't cursed.");
            return true;
        }
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return true;
        }
        if (Bliss.isDisabled(player)) {
            return true;
        }
        String key = "Drift::" + uuid;
        if (!Bliss.canUsePower(key)) {
            String seconds = String.valueOf(Bliss.getCooldownSeconds(key));
            send(player, "<##A01FFF>🔮 <##FF686F>Your <##C7C7C7>"
                    + "Dimensional Drift <##FF686F>skill is on cooldown for "
                    + "<##A01FFF>" + seconds);
            return true;
        }
        if (player.isSneaking()) {
            return true;
        }

        Vars.setTemp("-jumpAmount::" + uuid, 2);
        Bliss.blissSetCooldown(key, ms(0, 40), player);
        player.addPotionEffect(
                new PotionEffect(PotionEffectType.INVISIBILITY, 200, 0));
        send(player, "<##A01FFF>🔮 <##FF686F>You used <##C7C7C7>"
                + "Dimensional Drift");

        Horse horse = player.getWorld().spawn(player.getLocation(), Horse.class);
        horse.setAdult();
        horse.setInvulnerable(true);
        horse.setInvisible(true);
        horse.setSilent(true);
        horse.setPersistent(false);
        horse.setCollidable(false);
        horse.setVisibleByDefault(false);
        Bukkit.getMobGoals().removeAllGoals(horse);
        var moveAttr = horse.getAttribute(Attribute.MOVEMENT_SPEED);
        if (moveAttr != null) moveAttr.setBaseValue(0.34);
        var hpAttr = horse.getAttribute(Attribute.MAX_HEALTH);
        if (hpAttr != null) hpAttr.setBaseValue(20.0);
        horse.setHealth(20.0);
        var stepAttr = horse.getAttribute(Attribute.STEP_HEIGHT);
        if (stepAttr != null) stepAttr.setBaseValue(1.25);
        var jumpAttr = horse.getAttribute(Attribute.JUMP_STRENGTH);
        if (jumpAttr != null) {
            jumpAttr.setBaseValue(1.2);
        }
        horse.setTamed(true);
        horse.setOwner(player);
        horse.addPassenger(player);
        int session = Vars.getTempInt("-driftSession::" + uuid, 0) + 1;
        Vars.setTemp("-driftSession::" + uuid, session);
        Vars.setTemp("-astraHorse::" + uuid, horse);
        Vars.setTemp("-driftActive::" + uuid, true);
        Vars.setTemp("-driftNoFall::" + uuid, true);
        com.blissmp.features.gems.astra.AstraFeature.addDriftPlayer(player);

        later(6L * 20L, () -> {
            if (Vars.getTempInt("-driftSession::" + uuid, -1) != session) {
                return;
            }
            Vars.setTemp("-driftActive::" + uuid, false);
            player.removePotionEffect(PotionEffectType.INVISIBILITY);
            Entity stored = Vars.getTemp("-astraHorse::" + uuid)
                    instanceof Entity e ? e : null;
            if (stored != null && !stored.isDead()) {
                stored.eject();
                stored.remove();
            }
            Vars.deleteTemp("-astraHorse::" + uuid);
            later(3L * 20L, () -> {
                if (Vars.getTempInt("-driftSession::" + uuid, -1) != session) {
                    return;
                }
                Entity still = Vars.getTemp("-astraHorse::" + uuid)
                        instanceof Entity e ? e : null;
                if (still != null && !still.isDead()) {
                    still.eject();
                    still.remove();
                }
                Vars.deleteTemp("-astraHorse::" + uuid);
                Vars.setTemp("-driftNoFall::" + uuid, false);
            });
        });
        return true;
    }

    // ------------------------------------------------------------------
    // /astra:unbounded
    // ------------------------------------------------------------------

    private boolean unboundedCommand(org.bukkit.command.CommandSender sender,
                                     String label, String[] args) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        UUID uuid = player.getUniqueId();
        if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
            // faithful typo: the original omits the leading '<'
            send(player, "##A01FFF>🔮 &cYou aren't cursed.");
            return true;
        }
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return true;
        }
        if (Bliss.isDisabled(player)) {
            return true;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-UnboundedArmed::" + uuid))) {
            Vars.setTemp("-UnboundedArmed::" + uuid, false);
            send(player, "<##A01FFF>🔮 <##B8FFFB>Unbounded is now "
                    + "<##FF686F>OFF.");
            return true;
        }
        String key = "Unbounded::" + uuid;
        if (!Bliss.canUsePower(key)) {
            String seconds = String.valueOf(Bliss.getCooldownSeconds(key));
            send(player, "<##A01FFF>🔮 <##C7C7C7>Unbounded "
                    + "<##FF686F>is on cooldown for <##A01FFF>" + seconds);
            return true;
        }
        Vars.setTemp("-UnboundedArmed::" + uuid, true);
        send(player, "<##A01FFF>🔮 <##B8FFFB>Unbounded is now "
                + "<##A01FFF>ON!");
        send(player, "<##A01FFF>🔮 <##B8FFFB>Next time you hit a player, "
                + "<##C7C7C7>Unbounded <##B8FFFB>will activate.");
        later(5L * 20L, () -> Vars.setTemp("-UnboundedArmed::" + uuid, false));
        return true;
    }

    // ------------------------------------------------------------------
    // /astra:projectandvoid
    // ------------------------------------------------------------------

    private boolean projectAndVoidCommand(org.bukkit.command.CommandSender sender,
                                          String label, String[] args) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        UUID uuid = player.getUniqueId();
        if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
            send(player, "<##A01FFF>🔮 <##B8FFFB>Run /nemgem first.");
            return true;
        }
        if (Bliss.isDisabled(player)) {
            return true;
        }
        RayTraceResult trace = player.rayTraceEntities(5);
        Entity target = trace != null ? trace.getHitEntity() : null;
        if (target != null) {
            String key = "Void::" + uuid;
            if (!Bliss.canUsePower(key)) {
                String seconds = String.valueOf(Bliss.getCooldownSeconds(key));
                send(player, "<##A01FFF>🔮 <##C7C7C7>Astral Void "
                        + "<##FF686F>is on cooldown for <##A01FFF>" + seconds);
                return true;
            }
            if (!astralVoids.start(player, target.getLocation())) {
                send(player, "&cAstral Void is unavailable (active limit, unloaded area, or scheduling failure).");
                return true;
            }
            try {
                Bliss.blissSetCooldown(key, ms(2, 30), player);
            } catch (RuntimeException ex) {
                astralVoids.stop(uuid);
                BlissMP.getInstance().getLogger().warning("Nem Astra Void cooldown was not confirmed for " + uuid + ": " + ex);
                send(player, "&cAstral Void cooldown could not be confirmed; inspect before retrying.");
                return true;
            }
            try { send(player, "<##A01FFF>🔮 <##B8FFFB>You have activated <##C7C7C7>Astral Void"); }
            catch (RuntimeException ex) { BlissMP.getInstance().getLogger().warning("Nem Astra Void notice failed: " + ex); }
            return true;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
            return true;
        }
        String astralKey = "Astral::" + uuid;
        if (!Bliss.canUsePower(astralKey)) {
            String seconds = String.valueOf(
                    Bliss.getCooldownSeconds(astralKey));
            send(player, "<##A01FFF>🔮 <##C7C7C7>Astral Projection "
                    + "<##FF686F>is on cooldown for <##A01FFF>" + seconds);
            return true;
        }
        Bliss.blissSetCooldown(astralKey, ms(4, 45), player);
        send(player, "<##A01FFF>🔮 <##B8FFFB>You have activated "
                + "<##C7C7C7>Astral Projection");
        Vars.setTemp("-Loc::" + uuid, player.getLocation());
        Object npc = CitizensBridge.spawnNpc(player.getLocation(), "&k???");
        if (npc != null) {
            CitizensBridge.setSkin(npc, player.getName());
            Vars.setTemp("-npc::" + uuid, npc);
            Entity npcEntity = CitizensBridge.entityOf(npc);
            if (npcEntity != null) {
                npcEntity.setGravity(false);
            }
        }
        Vars.setTemp("-AstralProjection::" + uuid, true);
        player.setGameMode(GameMode.SPECTATOR);
        personalBorder(player, 100);

        later(1L, () -> {
            if (!Boolean.TRUE.equals(
                    Vars.getTemp("-AstralProjection::" + uuid))) {
                return;
            }
            // Skript `while {-AstralProjection}` — polls every 10 ticks; the
            // flag is cleared by astra.sk's spectating/NPC handlers, which
            // also do that flow's cleanup. The post-loop `wait 15 seconds`
            // + guarded cleanup below mirrors the original structure.
            final BukkitTask[] loop = new BukkitTask[1];
            loop[0] = Bukkit.getScheduler().runTaskTimer(
                    BlissMP.getInstance(), () -> {
                        if (!Boolean.TRUE.equals(
                                Vars.getTemp("-AstralProjection::" + uuid))) {
                            loop[0].cancel();
                            later(15L * 20L, () -> {
                                if (Boolean.TRUE.equals(Vars.getTemp(
                                        "-AstralProjection::" + uuid))) {
                                    endProjection(player, uuid);
                                }
                            });
                            return;
                        }
                        Location current = player.getLocation();
                        Material block = current.getBlock().getType();
                        if (block != Material.AIR
                                && block != Material.WATER) {
                            player.addPotionEffect(new PotionEffect(
                                    PotionEffectType.BLINDNESS, 40, 4));
                        }
                        // `player is within 100 blocks of {_loc}` with
                        // {_loc} = the player's own location is always true
                        // in the original; the push branch stays unreachable.
                        if (current.toVector()
                                .subtract(current.toVector()).length() <= 100) {
                            player.spawnParticle(Particle.DUST,
                                    current, 10, 0.4, 0.4, 0.4, 0,
                                    new Particle.DustOptions(
                                            Color.fromRGB(156, 16, 255), 1f));
                        } else {
                            org.bukkit.util.Vector push =
                                    current.toVector().subtract(
                                            current.toVector());
                            if (push.lengthSquared() > 0) {
                                player.setVelocity(player.getVelocity()
                                        .add(push.normalize().multiply(0.5)));
                            }
                        }
                    }, 1L, 10L);
            tasks.add(loop[0]);
        });
        return true;
    }

    private static void endProjection(Player player, UUID uuid) {
        Vars.setTemp("-AstralProjection::" + uuid, false);
        player.setGameMode(GameMode.SURVIVAL);
        Object savedLoc = Vars.getTemp("-Loc::" + uuid);
        if (savedLoc instanceof Location loc) {
            player.teleport(loc);
        }
        player.setWorldBorder(player.getWorld().getWorldBorder());
        Object npc = Vars.getTemp("-npc::" + uuid);
        if (npc != null) {
            CitizensBridge.despawn(npc);
            Vars.deleteTemp("-npc::" + uuid);
        }
        send(player, "<##A01FFF>🔮 <##B8FFFB>Your <##C7C7C7>"
                + "Astral Projection <##B8FFFB>has ended");
    }

    /** Skript {@code NemAstraSetPersonalBorder(player, radius)}. */
    private static void personalBorder(Player player, double radius) {
        WorldBorder border = Bukkit.createWorldBorder();
        border.setCenter(player.getLocation());
        border.setSize(radius * 2); // Skript radius → Bukkit diameter
        border.setWarningDistance(5);
        border.setDamageBuffer(10);
        player.setWorldBorder(border);
    }

    // ------------------------------------------------------------------
    // /astra:captureplace
    // ------------------------------------------------------------------

    private boolean capturePlaceCommand(org.bukkit.command.CommandSender sender,
                                        String label, String[] args) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        UUID uuid = player.getUniqueId();
        if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
            send(player, "<##A01FFF>🔮 <##B8FFFB>Run /nemgem first.");
            return true;
        }
        String name = player.getName();
        Object second = Vars.getTemp("-mobkills::" + name + "::2");
        Object first = Vars.getTemp("-mobkills::" + name + "::1");
        if (second instanceof String typeName) {
            spawnCapturedType(player, typeName);
            Vars.deleteTemp("-mobkills::" + name + "::2");
            removeFromMobKills(player, typeName);
        } else if (first instanceof String typeName) {
            spawnCapturedType(player, typeName);
            Vars.deleteTemp("-mobkills::" + name + "::*");
        }
        return true;
    }

    private static void spawnCapturedType(Player player, String typeName) {
        EntityType type;
        try {
            type = EntityType.valueOf(typeName.toUpperCase());
        } catch (IllegalArgumentException ex) {
            return; // Skript's `parsed as entity type` would leave {_e} unset
        }
        Location front = player.getEyeLocation().add(
                player.getEyeLocation().getDirection().multiply(2));
        Entity spawned = player.getWorld().spawnEntity(front, type);
        Vars.setTemp("-AstraSpawning::" + spawned.getUniqueId(), 3);
    }

    private static void removeFromMobKills(Player player, String typeName) {
        List<Object> list = Vars.getTempList(
                "-mobkills::" + player.getName() + "::*");
        if (list != null) {
            list.remove(typeName);
            Vars.setTemp("-mobkills::" + player.getName() + "::*", list);
        }
    }

    // ------------------------------------------------------------------
    // events
    // ------------------------------------------------------------------

    private final class NemListener implements Listener {

        /** Unbounded activation on melee (NemAstra.sk on damage #1). */
        @EventHandler(ignoreCancelled = true)
        public void onDamageActivate(EntityDamageEvent raw) {
            if (!(raw instanceof EntityDamageByEntityEvent event)) {
                return;
            }
            if (!(event.getDamager() instanceof Player attacker)
                    || !(event.getEntity() instanceof Player victim)
                    || attacker.equals(victim)) {
                return;
            }
            UUID uuid = attacker.getUniqueId();
            if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
                return;
            }
            if (!Boolean.TRUE.equals(
                    Vars.getTemp("-UnboundedArmed::" + uuid))) {
                return;
            }
            if (Bliss.isDisabled(attacker)) {
                return;
            }
            if (!Bliss.canUsePower("Unbounded::" + uuid)) {
                return;
            }
            Vars.setTemp("-UnboundedArmed::" + uuid, false);
            Vars.setTemp("-Unbounded::" + uuid, true);
            Bliss.blissSetCooldown("Unbounded::" + uuid, ms(2, 15), attacker);
            event.setCancelled(true);
            if (!victim.isInvisible()) {
                send(attacker, "<##A01FFF>🔮 <##B8FFFB>You have used "
                        + "<##C7C7C7>Unbounded <##B8FFFB>on &2"
                        + victim.getName());
            } else {
                send(attacker, "<##A01FFF>🔮 <##B8FFFB>You have used "
                        + "<##C7C7C7>Unbounded <##B8FFFB>on &2&k???");
            }
            attacker.setGameMode(GameMode.SPECTATOR);
            attacker.teleport(victim);
            later(1L, () -> {
                if (attacker.getGameMode() == GameMode.SPECTATOR) {
                    attacker.setSpectatorTarget(victim);
                }
            });
            later(15L * 20L, () -> {
                if (Boolean.TRUE.equals(
                        Vars.getTemp("-Unbounded::" + uuid))) {
                    Vars.setTemp("-Unbounded::" + uuid, false);
                    attacker.setGameMode(GameMode.SURVIVAL);
                }
            });
        }

        /** Spectators near the victim get pulled out (on damage #2). */
        @EventHandler(ignoreCancelled = true)
        public void onDamageSpectators(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (other.getGameMode() != GameMode.SPECTATOR) {
                    continue;
                }
                if (!other.getWorld().equals(victim.getWorld())) {
                    continue;
                }
                if (other.getLocation().distance(victim.getLocation()) > 0.3) {
                    continue;
                }
                if (Boolean.TRUE.equals(
                        Vars.getTemp("-Unbounded::" + other.getUniqueId()))) {
                    Vars.setTemp(
                            "-Unbounded::" + other.getUniqueId(), false);
                    other.setGameMode(GameMode.SURVIVAL);
                }
            }
        }

        /** Phasing dodge passive (on damage #3). */
        @EventHandler(ignoreCancelled = true)
        public void onDamagePhase(EntityDamageEvent raw) {
            if (!(raw instanceof EntityDamageByEntityEvent event)) {
                return;
            }
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            Entity damager = event.getDamager();
            if (damager != null && damager.equals(victim)) {
                return;
            }
            UUID uuid = victim.getUniqueId();
            if (Boolean.TRUE.equals(Vars.getTemp("-phasing::" + uuid))) {
                return;
            }
            if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
                return;
            }
            if (ThreadLocalRandom.current().nextDouble() >= 0.10) {
                return;
            }
            event.setCancelled(true);
            Vars.setTemp("-phasing::" + uuid, true);
            victim.setVisibleByDefault(false);
            later(10L, () -> {
                victim.setVisibleByDefault(true);
                Vars.setTemp("-phasing::" + uuid, false);
                if (victim.getHealth() < 4.0) { // Skript < 2 hearts = < 4 HP
                    AdvancementsFeature.addProgress(
                            victim, "bliss/phase", 1);
                }
            });
        }

        /** No damage while phasing (on damage #4). */
        @EventHandler
        public void onDamagePhasingCancel(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            if (Boolean.TRUE.equals(
                    Vars.getTemp("-phasing::" + victim.getUniqueId()))) {
                event.setCancelled(true);
            }
        }

        /** {@code on player stop spectating} — end the Unbounded window. */
        @EventHandler
        public void onStopSpectating(
                com.destroystokyo.paper.event.player
                        .PlayerStopSpectatingEntityEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            if (Boolean.TRUE.equals(Vars.getTemp("-Unbounded::" + uuid))) {
                Vars.setTemp("-Unbounded::" + uuid, false);
                Bliss.blissSetCooldown(
                        "Unbounded::" + uuid, ms(2, 15), player);
                player.setGameMode(GameMode.SURVIVAL);
            }
        }

        /** {@code on disconnect} — Unbounded cleanup. */
        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            astralVoids.stop(uuid);
            if (Boolean.TRUE.equals(Vars.getTemp("-Unbounded::" + uuid))) {
                Vars.setTemp("-Unbounded::" + uuid, false);
                Bliss.blissSetCooldown(
                        "Unbounded::" + uuid, ms(2, 15), player);
            }
            Vars.deleteTemp("-UnboundedArmed::" + uuid);
        }

        /**
         * Mob-kill collection ({@code on death} in NemAstra.sk): heals the
         * killer near the corpse and keeps up to two captured mob types in
         * {@code {-mobkills::name::*}} for {@code /astra:captureplace}.
         */
        @EventHandler
        public void onDeath(EntityDeathEvent event) {
            Player attacker = event.getEntity().getKiller();
            if (attacker == null) {
                return;
            }
            if (!Boolean.TRUE.equals(Vars.get(
                    "AstraNemGem::" + attacker.getUniqueId()))) {
                return;
            }
            if (event.getEntity() instanceof Player) {
                return;
            }
            Location mobLoc = event.getEntity().getLocation();
            String mobType = event.getEntity().getType().name();

            List<Object> mobLocs = list("-mobLocs::*");
            List<Object> mobTypes = list("-mobTypes::*");
            mobLocs.add(mobLoc);
            mobTypes.add(mobType);
            Vars.setTemp("-mobLocs::*", mobLocs);
            Vars.setTemp("-mobTypes::*", mobTypes);

            final int[] iteration = {0};
            timer(1L, 10L, task -> { // loop 60 times, wait 0.5 s each pass
                if (++iteration[0] > 60) {
                    task.cancel();
                    return;
                }
                if (attacker.isDead() || !attacker.isValid()) {
                    task.cancel();
                    return;
                }
                if (attacker.getWorld().equals(mobLoc.getWorld())
                        && attacker.getLocation().distance(mobLoc) <= 1) {
                    var maxHpAttr = attacker.getAttribute(Attribute.MAX_HEALTH);
                    double maxHp = maxHpAttr != null ? maxHpAttr.getValue() : 20.0;
                    attacker.setHealth(Math.min(attacker.getHealth() + 4, maxHp));
                    attacker.setSaturation(attacker.getSaturation() + 4);

                    List<Object> locs = list("-mobLocs::*");
                    List<Object> types = list("-mobTypes::*");
                    int index = locs.indexOf(mobLoc);
                    String foundType = mobType;
                    if (index >= 0 && index < types.size()) {
                        foundType = String.valueOf(types.get(index));
                    }

                    List<Object> kills = list(
                            "-mobkills::" + attacker.getName() + "::");
                    if (kills.size() >= 2) {
                        Object secondValue = kills.get(1);
                        kills.remove(secondValue);
                        kills.add(foundType);
                        Vars.setTemp(
                                "-mobkills::" + attacker.getName() + "::", kills);
                        if (index >= 0) {
                            locs.remove(index);
                            Object typeEntry = index < types.size()
                                    ? types.get(index) : foundType;
                            types.remove(typeEntry);
                            Vars.setTemp("-mobLocs::*", locs);
                            Vars.setTemp("-mobTypes::*", types);
                        }
                        List<Object> collected = list("-collectedMobLocs::*");
                        collected.add(mobLoc);
                        Vars.setTemp("-collectedMobLocs::*", collected);
                        attacker.setHealth(Math.min(attacker.getHealth() + 4, maxHp));
                        attacker.setSaturation(attacker.getSaturation() + 3);
                        task.cancel();
                    } else {
                        attacker.spawnParticle(Particle.DUST,
                                mobLoc.clone().add(0, 1, 0),
                                180, 0.15, 0.15, 0.15, 0,
                                new Particle.DustOptions(
                                        Color.fromRGB(160, 31, 255), 1f));
                    }
                }
            });
        }

        private List<Object> list(String key) {
            List<Object> list = Vars.getTempList(key);
            return list != null ? list : new ArrayList<>();
        }
    }

    // ------------------------------------------------------------------
    // Citizens bridge (soft-dependency, reflective)
    // ------------------------------------------------------------------

    static final class CitizensBridge {

        private static boolean warned;
        private static Object cachedRegistry;

        private static Object inMemoryRegistry() throws ReflectiveOperationException {
            if (cachedRegistry != null) {
                return cachedRegistry;
            }
            Class<?> api = Class.forName("net.citizensnpcs.api.CitizensAPI");
            Object reg = null;
            try {
                reg = api.getMethod("getNamedNPCRegistry", String.class)
                        .invoke(null, "BlissNemAstra");
                if (reg == null) {
                    reg = api.getMethod("createInMemoryNPCRegistry", String.class)
                            .invoke(null, "BlissNemAstra");
                }
            } catch (NoSuchMethodException fallback) {
                reg = api.getMethod("getNPCRegistry").invoke(null);
            }
            cachedRegistry = reg;
            return reg;
        }

        /** {@code spawn a citizen named X at loc} → an NPC or null. */
        static Object spawnNpc(Location loc, String name) {
            try {
                Object registry = inMemoryRegistry();
                Object npc = null;
                for (Method m : registry.getClass().getMethods()) {
                    if (!m.getName().equals("createNPC")) {
                        continue;
                    }
                    Class<?>[] params = m.getParameterTypes();
                    try {
                        if (params.length == 2
                                && params[0] == EntityType.class
                                && params[1] == String.class) {
                            npc = m.invoke(registry, EntityType.PLAYER, name);
                        } else if (params.length == 3
                                && params[0].isEnum()
                                && params[1] == EntityType.class
                                && params[2] == String.class) {
                            Object type = java.lang.Enum.valueOf(
                                    (Class<Enum>) params[0].asSubclass(Enum.class),
                                    "HUMAN");
                            npc = m.invoke(registry, type,
                                    EntityType.PLAYER, name);
                        }
                    } catch (ReflectiveOperationException ignored) {
                        // try the next createNPC overload
                    }
                    if (npc != null) {
                        break;
                    }
                }
                if (npc == null) {
                    throw new NoSuchMethodException("createNPC");
                }
                npc.getClass().getMethod("spawn", Location.class)
                        .invoke(npc, loc);
                return npc;
            } catch (ReflectiveOperationException ex) {
                if (!warned) {
                    warned = true;
                    Bukkit.getLogger().warning("[BlissMP] Citizens not "
                            + "available; astral projection spawns without "
                            + "a decoy NPC (" + ex + ").");
                }
                return null;
            }
        }

        /** {@code set skin of citizen to <playerName>}. */
        static void setSkin(Object npc, String skinName) {
            try {
                Class<?> traitClass = Class.forName(
                        "net.citizensnpcs.npc.skin.SkinTrait");
                Class<?> npcClass = Class.forName(
                        "net.citizensnpcs.api.npc.NPC");
                Constructor<?> ctor = traitClass.getConstructor(npcClass);
                Object trait = ctor.newInstance(npc);
                traitClass.getMethod("setSkinName", String.class)
                        .invoke(trait, skinName);
                npc.getClass().getMethod("addTrait", Class.class)
                        .invoke(npc, traitClass);
            } catch (ReflectiveOperationException ex) {
                try {
                    Object data = npc.getClass().getMethod("data").invoke(npc);
                    data.getClass().getMethod("set", String.class,
                            Object.class).invoke(data, "skin", skinName);
                } catch (ReflectiveOperationException ignored) {
                    // skin is cosmetic; projection still works without it
                }
            }
        }

        static Entity entityOf(Object npc) {
            try {
                Object entity = npc.getClass().getMethod("getEntity")
                        .invoke(npc);
                return entity instanceof Entity e ? e : null;
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }

        /** {@code {npc}.despawn() + {npc}.destroy()}. */
        static void despawn(Object npc) {
            for (String method : new String[]{"despawn", "destroy"}) {
                try {
                    npc.getClass().getMethod(method).invoke(npc);
                } catch (ReflectiveOperationException ignored) {
                    // one of the two may be absent across Citizens versions
                }
            }
        }
    }
}
