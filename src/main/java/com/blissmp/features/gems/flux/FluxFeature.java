package com.blissmp.features.gems.flux;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.features.gems.speed.SpeedGemFeature;
import com.blissmp.features.particles.BeamsFeature;
import com.blissmp.commands.CommandManager.CommandHandler;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Conversion of {@code Gems/flux.sk} — the Flux Gem system:
 * kinetic charging & Watt Deposit GUI, flow-state walk/haste/melee scaling,
 * Energy Beam multi-tier firing (delegated to {@link BeamsFeature}),
 * overcharging countdown & 200% beam, Kinetic Burst, Kinetic Overdrive
 * (trusted flow-state & enemy entity-link variants), Ground stun/shuffle/pulse,
 * Flux arrow proc, and charged-creeper immunity.
 */
public final class FluxFeature implements Feature {

    private static final Color FLUX_CYAN = Color.fromRGB(94, 215, 255);
    private static final Particle.DustOptions DUST_0_8 = new Particle.DustOptions(FLUX_CYAN, 0.8f);
    private static final Particle.DustOptions DUST_0_9 = new Particle.DustOptions(FLUX_CYAN, 0.9f);
    private static final Particle.DustOptions DUST_1_0 = new Particle.DustOptions(FLUX_CYAN, 1.0f);
    private static final Particle.DustOptions DUST_1_45 = new Particle.DustOptions(FLUX_CYAN, 1.45f);
    private static final Particle.DustOptions DUST_2_0 = new Particle.DustOptions(FLUX_CYAN, 2.0f);
    private static final double TINY_EXTRA = 0.000000001;

    private static final List<String> WATTS_TABS = List.of(
            "start", "stop", "reset", "percent", "add", "remove", "set");

    private static BlissMP plugin;
    private static int session = 0;

    private FluxListener listener;
    private BukkitTask tickTask;
    private BukkitTask timer4Task;
    private BukkitTask secondTask;
    private BukkitTask overchargeTask;

    /** Guards against overlapping 5-second overcharge countdowns per player. */
    private static final Set<UUID> overchargeCountdowns = new HashSet<>();
    /** Independent per-projectile vow proc; prevents a different arrow consuming it. */
    private static final Set<UUID> vowChargedArrows = new HashSet<>();
    private static final Map<UUID, VowBurstLedger> vowBurstLedgers = new HashMap<>();
    private static final Map<UUID, VowOverdriveLink> vowOverdriveLinks = new HashMap<>();
    private static final Map<EntityDamageByEntityEvent, VowOverdriveLink> vowOverdriveClaims = new java.util.IdentityHashMap<>();

    @Override
    public String name() {
        return "Gems/flux.sk";
    }

    @Override
    public void enable(BlissMP instance) {
        plugin = instance;
        session++;
        overchargeCountdowns.clear();

        // on script load (flux.sk:1118-1134)
        Vars.setTemp("-Options::KineticOverdriveTrustedVariant", true);
        if (Boolean.FALSE.equals(Vars.getTemp("-Options::KineticOverdriveTrustedVariant"))) {
            for (Player lp : Bukkit.getOnlinePlayers()) {
                resetFlowStateOnLoad(lp);
            }
        }

        for (Player lp : Bukkit.getOnlinePlayers()) {
            ensureKineticInit(lp);
        }

        listener = new FluxListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        // Register all 7 commands
        plugin.getCommands().register(new OpenWattGuiCommand(), "openwattgui");
        plugin.getCommands().register(new WattsCommand(), "watts");
        plugin.getCommands().register(new StartChargingCommand(), "startcharging");
        plugin.getCommands().register(new MaxWattsCommand(), "maxwatts");
        plugin.getCommands().register(new ResetWattsCommand(), "resetwatts");
        plugin.getCommands().register(new StopChargingCommand(), "stopcharging");
        plugin.getCommands().register(new ResetChargeCommand(), "reset-charge");

        // Repeating loops replacing the per-player on-join while loops + every 1.5s
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, FluxFeature::tickEvery1Tick, 1L, 1L);
        timer4Task = Bukkit.getScheduler().runTaskTimer(plugin, FluxFeature::tickEvery4Ticks, 4L, 4L);
        secondTask = Bukkit.getScheduler().runTaskTimer(plugin, FluxFeature::tickEvery1Second, 20L, 20L);
        overchargeTask = Bukkit.getScheduler().runTaskTimer(plugin, FluxFeature::tickOvercharge, 30L, 30L);
    }

    @Override
    public void disable() {
        session++;
        overchargeCountdowns.clear();
        vowChargedArrows.clear();
        vowBurstLedgers.clear();
        vowOverdriveLinks.clear();
        vowOverdriveClaims.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            // Settle open deposits while the close listener is still registered.
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof WattDepositHolder) {
                p.closeInventory();
            }
            String uuid = p.getUniqueId().toString();
            Vars.set("fluxShootingBeam." + uuid, false);
            if (p.getWalkSpeed() > 0.2f) {
                p.setWalkSpeed(0.2f);
            }
        }
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (timer4Task != null) {
            timer4Task.cancel();
            timer4Task = null;
        }
        if (secondTask != null) {
            secondTask.cancel();
            secondTask = null;
        }
        if (overchargeTask != null) {
            overchargeTask.cancel();
            overchargeTask = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        plugin = null;
    }

    // ------------------------------------------------------------------
    // Shared helpers
    // ------------------------------------------------------------------

    private static void later(long ticks, Runnable task) {
        final int sid = session;
        if (plugin == null || !plugin.isEnabled()) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (session == sid && plugin != null && plugin.isEnabled()) {
                task.run();
            }
        }, ticks);
    }

    private static void later(long ticks, int sid, Runnable task) {
        if (plugin == null || !plugin.isEnabled() || session != sid) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (session == sid && plugin != null && plugin.isEnabled()) {
                task.run();
            }
        }, ticks);
    }

    private static void soundAt(Location loc, String key, float vol, float pitch) {
        World w = loc.getWorld();
        if (w == null) {
            return;
        }
        w.playSound(Sound.sound(Bliss.soundKey(key),
                Sound.Source.MASTER, vol, pitch), loc.getX(), loc.getY(), loc.getZ());
    }

    private static void soundAt(Player p, String key, float vol, float pitch) {
        soundAt(p.getLocation(), key, vol, pitch);
    }

    private static int energyOf(ItemStack item) {
        Integer e = Bliss.getEnergy(item);
        return e != null ? e : 0;
    }

    private static boolean isTrusted(Player p, Entity target) {
        return target instanceof Player other && Bliss.isTrusted(p, other);
    }

    private static boolean isInvisible(Object obj) {
        return obj instanceof LivingEntity living
                && living.hasPotionEffect(PotionEffectType.INVISIBILITY);
    }

    private static Location inFrontAbove(Player p, double front, double up) {
        Location base = p.getLocation().clone().add(0.0, up, 0.0);
        return base.add(base.getDirection().multiply(front));
    }

    private static void drawDust(Location at, int count, double ox, double oy, double oz,
                                 double extra, Particle.DustOptions opt) {
        World w = at.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.DUST, at, count, ox, oy, oz, extra, opt, true);
        }
    }

    private static void drawSmoke(Location at, int count, double ox, double oy, double oz,
                                  double extra) {
        World w = at.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.SMOKE, at, count, ox, oy, oz, extra, null, true);
        }
    }

    private static void drawHappyVillager(Location at, int count, double extra) {
        World w = at.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.HAPPY_VILLAGER, at, count, 0, 0, 0, extra, null, true);
        }
    }

    private static List<Entity> entitiesWithin(Location center, double radius) {
        World w = center.getWorld();
        if (w == null) {
            return List.of();
        }
        double r2 = radius * radius;
        List<Entity> out = new ArrayList<>();
        for (Entity e : w.getNearbyEntities(center, radius, radius, radius)) {
            if (e.getLocation().distanceSquared(center) <= r2) {
                out.add(e);
            }
        }
        return out;
    }

    private static List<LivingEntity> livingWithin(Location center, double radius) {
        World w = center.getWorld();
        if (w == null) {
            return List.of();
        }
        double r2 = radius * radius;
        List<LivingEntity> out = new ArrayList<>();
        for (Entity e : w.getNearbyEntities(center, radius, radius, radius)) {
            if (e instanceof LivingEntity living
                    && e.getLocation().distanceSquared(center) <= r2) {
                out.add(living);
            }
        }
        return out;
    }

    private static List<Player> playersWithin(Location center, double radius) {
        World w = center.getWorld();
        if (w == null) {
            return List.of();
        }
        double r2 = radius * radius;
        List<Player> out = new ArrayList<>();
        for (Player pl : w.getPlayers()) {
            if (pl.getLocation().distanceSquared(center) <= r2) {
                out.add(pl);
            }
        }
        return out;
    }

    private static Player resolveAttacker(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            return p;
        }
        return null;
    }

    private static void ensureKineticInit(Player p) {
        String key = "fluxKinetic::" + p.getUniqueId();
        if (!Vars.isSet(key)) {
            Vars.set(key, 0.0);
        }
    }

    private static void resetFlowStateOnLoad(Player p) {
        String uuid = p.getUniqueId().toString();
        Vars.setTemp("-FluxFlowState::" + uuid, false);
        Vars.deleteTemp("-FluxFlowStateTime::" + uuid);
        Vars.deleteTemp("-FluxFlowStateSource::" + uuid);
        if (!Bliss.isWieldingGemOrGold(p.getInventory().getItemInOffHand(), "flux")) {
            p.setWalkSpeed(0.2f);
            Vars.setTemp("-fluxMoved::" + uuid, 0.0);
            Vars.setTemp("-fluxDamaged::" + uuid, 0.0);
            Vars.setTemp("-fluxBroken::" + uuid, 0.0);
            Vars.setTemp("-fluxMovedTimer::" + uuid, 0.0);
            Vars.setTemp("-fluxDamagedTimer::" + uuid, 0.0);
            Vars.setTemp("-fluxBrokenTimer::" + uuid, 0.0);
        }
    }

    private static String wattDisplay(String uuid) {
        Object val = Vars.get("fluxcharge::" + uuid);
        if (val == null) {
            return "0";
        }
        return Vars.string(val);
    }

    private static final class WattDepositHolder implements InventoryHolder {
        private final UUID owner;
        private final Inventory inventory;
        private final WattDepositSettlement settlement = new WattDepositSettlement();
        WattDepositHolder(Player player) {
            owner = player.getUniqueId();
            inventory = Bukkit.createInventory(this, 27,
                    Text.mm("&9Watt Deposit (" + wattDisplay(owner.toString()) + " watts)"));
        }
        @Override public Inventory getInventory() { return inventory; }
    }

    private static void openWattGui(Player p) {
        String uuid = p.getUniqueId().toString();
        if (!Vars.isSet("fluxcharge::" + uuid)) {
            Vars.set("fluxcharge::" + uuid, 0.0);
        }
        p.openInventory(new WattDepositHolder(p).getInventory());
    }

    public static void openVowWattDeposit(Player player) {
        openWattGui(player);
    }

    public static void toggleVowCharging(Player player) {
        String uuid = player.getUniqueId().toString();
        if (!Vars.isSet("fluxchargepercent::" + uuid)) Vars.set("fluxchargepercent::" + uuid, 0.0);
        if (Vars.getDouble("fluxchargepercent::" + uuid, 0.0) <= 0.0) {
            Text.send(player, "&cYou don't have enough energy to charge! Use Watt Deposit first.");
            return;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-fluxCharging::" + uuid))) {
            Vars.setTemp("-fluxCharging::" + uuid, false);
            Text.send(player, "&cCharging paused!");
        } else {
            Vars.setTemp("-fluxCharging::" + uuid, true);
            Vars.setTemp("-fluxOvercharging::" + uuid, false);
            Text.send(player, "&aCharging started!");
        }
    }

    /** Vow burst uses cancellable damage rather than the gem's direct health writes. */
    public static void castVowBurst(Player caster) {
        UUID id = caster.getUniqueId();
        String key = "KineticBurst::" + id;
        if (!Bliss.canUsePower(key)) {
            Text.send(caster, "<#03eaff>🔮 &cKinetic Burst is on cooldown for "
                    + Bliss.getCooldownSeconds(key) + "s");
            return;
        }
        Bliss.blissSetCooldown(key, 31_000L, caster);
        VowBurstLedger ledger = vowBurstLedgers.remove(id);
        double stored = ledger == null ? 0 : ledger.consume(Bukkit.getCurrentTick());
        Text.send(caster, "<#03eaff>🔮 You have activated <##FF686F>Kinetic Burst");
        Location center = caster.getLocation().clone();
        for (LivingEntity victim : livingWithin(center, 5.0)) {
            if (victim.equals(caster) || victim.isDead() || isTrusted(caster, victim)) continue;
            double amount = VowBurstLedger.damage(stored, victim.getHealth());
            if (amount <= 0) continue;
            double before = victim.getHealth() + victim.getAbsorptionAmount();
            victim.damage(amount, caster);
            // No forced knockback when the damage was cancelled or completely prevented.
            if (victim.isDead() || !victim.isValid() || victim.getWorld() != center.getWorld()
                    || victim.getHealth() + victim.getAbsorptionAmount() >= before) continue;
            Vector direction = victim.getLocation().toVector().subtract(center.toVector());
            if (direction.lengthSquared() > 1e-6) {
                victim.setVelocity(victim.getVelocity().add(direction.normalize().multiply(2.0)));
            }
        }
        final int sid = session;
        final int[] frame = {0};
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (frame[0] < 9) {
                fluxCircle(1.0 + frame[0] * 0.5, center);
                frame[0]++;
                later(1L, sid, step[0]);
            } else {
                fluxCircleLast(5.5, center);
            }
        };
        step[0].run();
    }

    /** Protection-conscious Ground: one target, no inventory shuffle or area stun. */
    public static void castVowGround(Player caster, Entity target) {
        if (!(target instanceof LivingEntity victim) || target.equals(caster)
                || target.isDead() || !target.isValid() || target.getWorld() != caster.getWorld()
                || (!(target instanceof Player) && Boolean.FALSE.equals(Vars.getTemp("-Options::FluxGroundForNonPlayers")))) {
            Text.send(caster, "&cLook at a valid living target or bind Ground to a hit.");
            return;
        }
        if (isTrusted(caster, target)) {
            Text.send(caster, "&cYou cannot cast Ground on allies.");
            return;
        }
        String uuid = caster.getUniqueId().toString();
        String cooldown = "EnergyBeam::" + uuid;
        if (!Bliss.canUsePower(cooldown)) {
            Text.send(caster, "<#03eaff>🔮 &cGround is on cooldown for " + Bliss.getActionBarCooldown(cooldown));
            return;
        }
        String chargeKey = "fluxKinetic::" + uuid;
        double charge = VowGroundRules.charge(Vars.getDouble(chargeKey, 0.0));
        if (charge <= 0) {
            Text.send(caster, "&cGround requires stored kinetic charge.");
            return;
        }
        Bliss.blissSetCooldown(cooldown, VowGroundRules.COOLDOWN_MS, caster);
        Text.send(caster, "<#03eaff>🔮 You used Ground (single target).");
        later(5L, () -> {
            if (!caster.isOnline() || caster.isDead() || !victim.isValid() || victim.isDead()
                    || caster.getWorld() != victim.getWorld() || isTrusted(caster, victim)
                    || !FluxVowRules.active(Vars.getString("vow::of::" + uuid, ""), Bliss.isDisabled(caster))) return;
            double current = Vars.getDouble(chargeKey, 0.0);
            if (!VowGroundRules.canReserve(current, charge)) {
                Text.send(caster, "&cGround was interrupted because its kinetic charge changed.");
                return;
            }
            // Reserve only the captured charge, preserving energy gained during the delay.
            Vars.set(chargeKey, current - charge);
            double before = victim.getHealth() + victim.getAbsorptionAmount();
            victim.damage(VowGroundRules.damage(charge, victim.getHealth()), caster);
            boolean damaged = victim.isDead() || victim.getHealth() + victim.getAbsorptionAmount() < before;
            if (!damaged) {
                double balance = Vars.getDouble(chargeKey, 0.0);
                if (Double.isFinite(balance)) Vars.set(chargeKey, balance + charge);
                return;
            }
            fluxGroundPulse(victim.getLocation(), VowGroundRules.radius(charge));
            if (victim.isValid() && !victim.isDead()) stun(victim, 4.0);
        });
    }

    /** Vow Overdrive: ally Flow without a target; isolated enemy links with one. */
    public static void castVowOverdrive(Player caster, Entity target) {
        boolean targeted = target != null && !target.equals(caster);
        if (targeted && (!(target instanceof LivingEntity) || !target.isValid() || target.isDead()
                || target.getWorld() != caster.getWorld() || isTrusted(caster, target))) {
            Text.send(caster, "&cChoose a living, untrusted target for Kinetic Overdrive.");
            return;
        }
        UUID casterId = caster.getUniqueId();
        String key = "KineticOverdrive::" + casterId;
        if (!Bliss.canUsePower(key)) {
            Text.send(caster, "<#03eaff>🔮 &cKinetic Overdrive is on cooldown for "
                    + Bliss.getActionBarCooldown(key));
            return;
        }
        Bliss.blissSetCooldown(key, FluxVowRules.OVERDRIVE_COOLDOWN_MS, caster);
        Text.send(caster, "<#03eaff>🔮 You have activated Kinetic Overdrive!");
        Location center = (targeted ? target.getLocation() : caster.getLocation()).clone();
        VowOverdriveLink link = targeted ? new VowOverdriveLink() : null;
        if (link != null) {
            link.link(target.getUniqueId());
            vowOverdriveLinks.put(casterId, link);
            if (target instanceof Player player)
                Text.send(player, "<#03eaff>🔮 You have been linked by " + caster.getName() + "'s Kinetic Overdrive!");
            later(600L, () -> vowOverdriveLinks.remove(casterId, link));
        }
        final int sid = session;
        final int[] frame = {0};
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (!caster.isOnline() || caster.isDead()
                    || !FluxVowRules.active(Vars.getString("vow::of::" + casterId, ""), Bliss.isDisabled(caster))) {
                if (link != null) vowOverdriveLinks.remove(casterId, link);
                return;
            }
            if (frame[0] < 5) {
                fluxCircleReal(1.5 + frame[0] * 0.5, center);
                frame[0]++;
                later(1L, sid, step[0]);
                return;
            }
            fluxCircleRealLast(FluxVowRules.OVERDRIVE_RADIUS, center);
            if (link != null) {
                if (vowOverdriveLinks.get(casterId) != link) return;
                for (Player enemy : playersWithin(caster.getLocation(), FluxVowRules.OVERDRIVE_RADIUS)) {
                    if (enemy.equals(caster) || isTrusted(caster, enemy)) continue;
                    if (!link.contains(enemy.getUniqueId())) {
                        link.link(enemy.getUniqueId());
                        Text.send(enemy, "<#03eaff>🔮 You have been linked by " + caster.getName() + "'s Kinetic Overdrive!");
                    }
                }
            } else {
                for (Player ally : playersWithin(center, FluxVowRules.OVERDRIVE_RADIUS)) {
                    if (ally.equals(caster) || !isTrusted(caster, ally)) continue;
                    UUID id = ally.getUniqueId();
                    Vars.setTemp("-FluxFlowState::" + id, true);
                    Vars.setTemp("-FluxFlowStateTime::" + id, FluxVowRules.FLOW_TICKS);
                    Vars.setTemp("-FluxFlowStateSource::" + id, caster);
                    tempListAdd("-FluxFlowPlayers::*", ally);
                    Text.send(ally, "<#03eaff>🔮 You have been affected with " + caster.getName() + "'s Kinetic Overdrive!");
                }
            }
        };
        step[0].run();
    }

    private static boolean validVowLink(Player caster) {
        return caster != null && caster.isOnline() && !caster.isDead()
                && FluxVowRules.active(Vars.getString("vow::of::" + caster.getUniqueId(), ""), Bliss.isDisabled(caster));
    }

    private static void removeVowLinksFor(UUID id) {
        vowOverdriveLinks.remove(id);
        for (VowOverdriveLink link : vowOverdriveLinks.values()) link.unlink(id);
    }

    private static void tempListAdd(String listKey, Object value) {
        List<Object> list = Vars.mutableList(Vars.getTempList(listKey));
        if (!list.contains(value)) {
            list.add(value);
            Vars.setTemp(listKey, list);
        }
    }

    private static void tempListRemove(String listKey, Object value) {
        List<Object> list = Vars.mutableList(Vars.getTempList(listKey));
        if (list.remove(value)) {
            if (list.isEmpty()) {
                Vars.deleteTemp(listKey);
            } else {
                Vars.setTemp(listKey, list);
            }
        }
    }

    private static void setEnergyBeamCooldown(Player p, int energy) {
        String cdKey = "EnergyBeam::" + p.getUniqueId();
        if (energy == 1) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(0, 50), p);
        } else if (energy == 2) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(0, 45), p);
        } else if (energy == 3) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(0, 40), p);
        } else if (energy == 4) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(0, 35), p);
        } else if (energy > 4) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(0, 30), p);
        }
    }

    private static double applyOverdriveCooldownAndRadius(Player p, int energy) {
        String cdKey = "KineticOverdrive::" + p.getUniqueId();
        if (energy == 1) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(2, 40), p);
            return 0.0;
        } else if (energy == 2) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(2, 30), p);
            return 0.5;
        } else if (energy == 3) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(2, 20), p);
            return 0.5;
        } else if (energy == 4) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(2, 10), p);
            return 1.5;
        } else if (energy > 4) {
            Bliss.blissSetCooldown(cdKey, Bliss.toMilliseconds(2, 0), p);
            return 1.5;
        }
        return 0.0;
    }

    // ------------------------------------------------------------------
    // Public static functions mirroring Gems/flux.sk
    // ------------------------------------------------------------------

    /** Skript: {@code updateFluxSpeed(p: player)}. */
    public static void updateFluxSpeed(Player p) {
        String uuid = p.getUniqueId().toString();
        double moved = Vars.getTempDouble("-fluxMoved::" + uuid, 0.0);
        int tier = (int) Math.floor(moved / 100.0);
        if (tier >= 20) {
            Vars.setTemp("-fluxMoved::" + uuid, 0.0);
            if (Math.abs(p.getWalkSpeed() - 0.2f) > 1e-4f) {
                p.setWalkSpeed(0.2f);
            }
            for (int i = 1; i <= 20; i++) {
                Vars.deleteTemp("-fluxSpeed" + i + "::" + uuid);
            }
        } else {
            float targetSpeed = (float) Math.min(1.0, Math.max(-1.0, 0.2 + (tier * 0.02)));
            if (Math.abs(p.getWalkSpeed() - targetSpeed) > 1e-4f) {
                p.setWalkSpeed(targetSpeed);
            }
            if (tier > 0) {
                String flagKey = "-fluxSpeed" + tier + "::" + uuid;
                if (!Boolean.TRUE.equals(Vars.getTemp(flagKey))) {
                    Text.send(p, "&7Now moving at +" + (tier * 10) + "% speed!");
                    Vars.setTemp(flagKey, true);
                }
            }
        }
    }

    /** Skript: {@code updateFluxDamage(attacker: player) :: number}. */
    public static double updateFluxDamage(Player attacker) {
        String uuid = attacker.getUniqueId().toString();
        double count = Vars.getTempDouble("-fluxDamaged::" + uuid, 0.0);
        return 0.8 + (Math.min(count, 21.0) / 21.0) * 0.7;
    }

    /** Skript: {@code removeDebuffEffects(p: player)}. */
    public static void removeDebuffEffects(Player p) {
        if (p.hasPotionEffect(PotionEffectType.SLOWNESS)) {
            p.removePotionEffect(PotionEffectType.SLOWNESS);
        }
        if (p.hasPotionEffect(PotionEffectType.HUNGER)) {
            p.removePotionEffect(PotionEffectType.HUNGER);
        }
        if (p.hasPotionEffect(PotionEffectType.WEAKNESS)) {
            p.removePotionEffect(PotionEffectType.WEAKNESS);
        }
    }

    /** Skript: {@code checkwalkstats(p: player)}. */
    public static void checkwalkstats(Player p) {
        String uuid = p.getUniqueId().toString();
        int sprint = p.getStatistic(Statistic.SPRINT_ONE_CM);
        int walk = p.getStatistic(Statistic.WALK_ONE_CM);
        int cm = sprint + walk;
        String key = "-oldsprintstats::" + uuid;
        if (!Vars.isTempSet(key)) {
            Vars.setTemp(key, cm);
        } else if (Vars.getTempInt(key, -1) != cm) {
            Vars.setTemp("-fluxMovedTimer::" + uuid, 6.0);
            Vars.setTemp("-fluxMoved::" + uuid,
                    Vars.getTempDouble("-fluxMoved::" + uuid, 0.0) + 2.0);
            updateFluxSpeed(p);
            Vars.setTemp(key, cm);
        }
    }

    /** Skript: {@code updateFluxCharging(p: player)}. */
    public static void updateFluxCharging(Player p) {
        String uuid = p.getUniqueId().toString();
        if (!Boolean.TRUE.equals(Vars.getTemp("-fluxCharging::" + uuid))) {
            return;
        }
        Location above = p.getLocation().clone().add(0.0, 1.0, 0.0);
        drawDust(above, 16, 0.4, 0.4, 0.4, 0.0, DUST_1_0);
        drawSmoke(above, 4, 0.5, 0.5, 0.5, 0.0);

        double pct = Vars.getDouble("fluxchargepercent::" + uuid, 0.0);
        double kin = Vars.getDouble("fluxKinetic::" + uuid, 0.0);
        if (pct > 0.667) {
            if (kin > 99.99) {
                Vars.set("fluxOverChargeTime." + uuid, 5);
                Vars.setTemp("-fluxOvercharging::" + uuid, true);
                Vars.setTemp("-fluxCharging::" + uuid, false);
            } else {
                Vars.set("fluxKinetic::" + uuid, kin + 0.667);
                Vars.set("fluxchargepercent::" + uuid, pct - 0.667);
                AdvancementsFeature.addProgress(p, "bliss/flux", 1);
            }
        } else {
            double newKin = kin + pct;
            Vars.set("fluxKinetic::" + uuid, newKin);
            Vars.set("fluxchargepercent::" + uuid, 0.0);
            Vars.setTemp("-fluxCharging::" + uuid, false);
            Vars.set("fluxcharge::" + uuid, 0.0);
            Text.send(p, "&f\uD83D\uDD2E You ran out of watts, your gem is charged at "
                    + Bliss.Format(newKin) + "%");
            if (newKin > 100.0) {
                Vars.setTemp("-fluxOvercharging::" + uuid, true);
            }
        }
    }

    /** Skript: {@code hasFluxGem(p: player) :: boolean}. */
    public static boolean hasFluxGem(Player p) {
        ItemStack main = p.getInventory().getItemInMainHand();
        ItemStack off = p.getInventory().getItemInOffHand();
        return Bliss.isWieldingGemOrGold(main, "flux")
                || Bliss.isWieldingGemOrGold(off, "flux");
    }

    /** Skript: {@code holdsflux(p: player) :: boolean}. */
    public static boolean holdsflux(Player p) {
        ItemStack main = p.getInventory().getItemInMainHand();
        ItemStack off = p.getInventory().getItemInOffHand();
        return Bliss.isWieldingGemOrGold(main, "flux")
                || Bliss.isWieldingGemOrGold(off, "flux")
                || "flux".equals(Bliss.getGem(main))
                || "flux".equals(Bliss.getGem(off));
    }

    /** Skript: {@code updateFluxHasteEffect(p: player)}. */
    public static void updateFluxHasteEffect(Player p) {
        String uuid = p.getUniqueId().toString();
        double broken = Vars.getTempDouble("-fluxBroken::" + uuid, 0.0);
        if (broken > 0.0) {
            int level = (int) Math.floor(broken / 4.0);
            if (level > 0) {
                if (level > 10) {
                    level = 10;
                }
                int amp = level - 1;
                PotionEffect existing = p.getPotionEffect(PotionEffectType.HASTE);
                if (existing != null && existing.getAmplifier() == amp && existing.getDuration() > 15) {
                    return;
                }
                PotionEffect effect = new PotionEffect(
                        PotionEffectType.HASTE, 40, amp, true, false, true);
                p.addPotionEffect(effect);
            }
        }
    }

    /** Skript: {@code stopCharging(p: player)}. */
    public static void stopCharging(Player p) {
        String uuid = p.getUniqueId().toString();
        if (Boolean.TRUE.equals(Vars.getTemp("-fluxCharging::" + uuid))) {
            Vars.setTemp("-fluxCharging::" + uuid, false);
            Text.send(p, "&cCharging paused!");
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-fluxOvercharging::" + uuid))) {
            Vars.setTemp("-fluxOvercharging::" + uuid, false);
            overchargeCountdowns.remove(p.getUniqueId());
            Text.send(p, "&cOvercharging stopped!");
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-fluxtrueOvercharging::" + uuid))) {
            Vars.setTemp("-fluxtrueOvercharging::" + uuid, false);
            Text.send(p, "&cOvercharging stopped!");
        }
    }

    /** Skript: {@code Groupflowstatefix(p: player)} (flux.sk:1138-1161). */
    public static void groupFlowStateFix(Player p) {
        if (p == null) {
            return;
        }
        String uuid = p.getUniqueId().toString();
        if (!p.isOnline()) {
            tempListRemove("-FluxFlowPlayers::*", p);
            return;
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-FluxFlowState::" + uuid))) {
            double rem = Vars.getTempDouble("-FluxFlowStateTime::" + uuid, 0.0);
            if (rem > 0.0) {
                rem -= 1.0;
                Vars.setTemp("-FluxFlowStateTime::" + uuid, rem);
            }
            if (rem <= 0.0) {
                Vars.setTemp("-FluxFlowState::" + uuid, false);
                if (!Bliss.isWieldingGemOrGold(p.getInventory().getItemInOffHand(), "flux")) {
                    if (Math.abs(p.getWalkSpeed() - 0.2f) > 1e-4f) {
                        p.setWalkSpeed(0.2f);
                    }
                    Vars.setTemp("-fluxMoved::" + uuid, 0.0);
                    Vars.setTemp("-fluxDamaged::" + uuid, 0.0);
                    Vars.setTemp("-fluxBroken::" + uuid, 0.0);
                    Vars.setTemp("-fluxMovedTimer::" + uuid, 0.0);
                    Vars.setTemp("-fluxDamagedTimer::" + uuid, 0.0);
                    Vars.setTemp("-fluxBrokenTimer::" + uuid, 0.0);
                    Vars.deleteTemp("-FluxFlowStateTime::" + uuid);
                    Vars.deleteTemp("-FluxFlowStateSource::" + uuid);
                }
                tempListRemove("-FluxFlowPlayers::*", p);
            }
        } else {
            tempListRemove("-FluxFlowPlayers::*", p);
        }
    }

    /** Advances Flow State once per tick only for players actually in Flow State (O(K), not O(N*K)). */
    private static void tickFlowStates() {
        if (!Vars.hasTempChildren("-FluxFlowPlayers::")) {
            return;
        }
        List<Object> players = Vars.getTempList("-FluxFlowPlayers::*");
        if (players == null || players.isEmpty()) {
            return;
        }
        for (Object obj : new ArrayList<>(players)) {
            if (obj instanceof Player fp) {
                groupFlowStateFix(fp);
            } else {
                tempListRemove("-FluxFlowPlayers::*", obj);
            }
        }
    }

    /** Skript: {@code FluxCircleReal(s: number, pl: location)}. */
    public static void fluxCircleReal(double s, Location pl) {
        if (pl == null) {
            return;
        }
        for (int deg = 1; deg <= 360; deg++) {
            Vector v = SpeedGemFeature.sphericalV(s, deg, 0.0);
            Location pt = pl.clone().add(v);
            drawDust(pt, 1, 0, 0, 0, 0.0, DUST_0_9);
            drawHappyVillager(pt, 1, 0.0);
        }
    }

    /** Skript: {@code FluxCircleRealLast(s: number, pl: location)}. */
    public static void fluxCircleRealLast(double s, Location pl) {
        if (pl == null) {
            return;
        }
        final Location origin = pl.clone();
        final int[] iter = {0};
        final int sid = session;
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (iter[0] >= 10) {
                return;
            }
            fluxCircleReal(s, origin);
            iter[0]++;
            if (iter[0] < 10) {
                later(6L, sid, step[0]);
            }
        };
        step[0].run();
    }

    /** Skript: {@code fluxGroundPulse(center: location, radius: number)}. */
    public static void fluxGroundPulse(Location center, double radius) {
        if (center == null) {
            return;
        }
        final Location origin = center.clone().add(0.0, 0.12, 0.0);
        final int[] ring = {1};
        final int sid = session;
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (ring[0] > 16) {
                return;
            }
            double ringRadius = radius * (ring[0] / 16.0);
            int points = (int) Math.floor((2.0 * Math.PI * ringRadius) / 0.12);
            if (points < 12) {
                points = 12;
            }
            for (int pt = 1; pt <= points; pt++) {
                double angle = (pt - 1) * 360.0 / points;
                Vector offset = SpeedGemFeature.sphericalV(ringRadius, angle, 0.0);
                Location point = origin.clone().add(offset);
                drawDust(point, 5, 0.08, 0.06, 0.08, 0.0, DUST_1_45);
                drawSmoke(point, 2, 0.04, 0.02, 0.04, 0.0);
            }
            ring[0]++;
            if (ring[0] <= 16) {
                later(1L, sid, step[0]);
            }
        };
        step[0].run();
    }

    /** Skript: {@code groundLine(attacker: entity, victim: entity)}. */
    public static void groundLine(Entity attacker, Entity victim) {
        if (attacker == null || victim == null
                || !attacker.getWorld().equals(victim.getWorld())) {
            return;
        }
        double dist = Math.min(20.0, attacker.getLocation().distance(victim.getLocation()));
        Location loc = attacker.getLocation().clone().add(0.0, 0.8, 0.0);
        Location end = victim.getLocation().clone().add(0.0, 0.8, 0.0);
        Vector v = end.toVector().subtract(loc.toVector());
        if (v.lengthSquared() <= 1e-8) {
            return;
        }
        v.normalize().multiply(0.1);
        int steps = (int) Math.floor(dist / 0.1);
        for (int i = 0; i < steps; i++) {
            drawDust(loc, 3, 0, 0, 0, 0.0, DUST_1_0);
            drawSmoke(loc, 1, 0, 0, 0, 0.0);
            loc.add(v);
        }
    }

    /** Skript: {@code groundEntity(entity: entity, caster: player)}. */
    public static void groundEntity(Entity entity, Player caster) {
        if (entity == null || caster == null) {
            return;
        }
        Vars.setTemp("-ground::" + entity.getUniqueId(), true);
        stun(entity, 3.0);
        ticklessDamage(entity);
        later(20L, () -> Vars.set("fluxKinetic::" + caster.getUniqueId(), 0.0));
    }

    /** Skript: {@code Stun(entity: entity, n: number)}. */
    public static void stun(Entity entity, double seconds) {
        if (entity == null || !entity.isValid() || entity.isDead()) {
            return;
        }
        final Location lock = entity.getLocation().clone();
        final int totalTicks = (int) Math.floor(seconds * 20.0);
        final int[] i = {0};
        final int sid = session;
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (i[0] >= totalTicks || !entity.isValid() || entity.isDead()) {
                return;
            }
            Location cur = entity.getLocation();
            if (Math.abs(cur.getX() - lock.getX()) > 0.005
                    || Math.abs(cur.getY() - lock.getY()) > 0.005
                    || Math.abs(cur.getZ() - lock.getZ()) > 0.005) {
                lock.setYaw(cur.getYaw());
                lock.setPitch(cur.getPitch());
                entity.teleport(lock);
            }
            i[0]++;
            if (i[0] < totalTicks) {
                later(1L, sid, step[0]);
            }
        };
        step[0].run();
    }

    /** Skript: {@code ticklessDamage(p: entity)}. */
    public static void ticklessDamage(Entity target) {
        if (target instanceof LivingEntity living && !living.isDead()) {
            living.setNoDamageTicks(0);
            living.damage(0.002);
        }
    }

    /**
     * Skript: {@code realDamage(p: entity, a: number)}.
     * Faithful quirk: {@code {_num}} is unset in the Skript source, so the
     * totem-check branch is never taken and health is reduced by {@code a} hearts.
     */
    public static void realDamage(Entity target, double hearts) {
        if (!(target instanceof LivingEntity living) || living.isDead()) {
            return;
        }
        living.damage(0.002);
        if (living.isDead()) {
            return;
        }
        AttributeInstance maxAttr = living.getAttribute(Attribute.MAX_HEALTH);
        double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
        double nextHp = Math.max(0.0, Math.min(maxHp, living.getHealth() - (hearts * 2.0)));
        living.setHealth(nextHp);
    }

    /** Skript: {@code FluxCircle(s: number, p: location)}. */
    public static void fluxCircle(double s, Location pl) {
        if (pl == null || s <= 0.0) {
            return;
        }
        if (s <= 0.0) {
            return;
        }
        double circumference = 2.0 * Math.PI * s;
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.getWorld().equals(pl.getWorld())) {
                continue;
            }
            String lvl = Vars.getString("particlelvl::" + viewer.getUniqueId());
            if ("default".equals(lvl)) {
                int num = (int) Math.floor(circumference / 0.1);
                for (int k = 1; k <= num; k++) {
                    double angle = k * 360.0 / num;
                    Location pt = pl.clone().add(SpeedGemFeature.sphericalV(s, angle, 0.0));
                    viewer.spawnParticle(Particle.DUST, pt, 1, 0, 0, 0, 0.0, DUST_1_0);
                    viewer.spawnParticle(Particle.SMOKE, pt, 1, 0, 0, 0, 0.0, null);
                }
            } else if ("less".equals(lvl)) {
                int num = (int) Math.floor(circumference / 0.15);
                for (int k = 1; k <= num; k++) {
                    double angle = k * 360.0 / num;
                    Location pt = pl.clone().add(SpeedGemFeature.sphericalV(s, angle, 0.0));
                    viewer.spawnParticle(Particle.DUST, pt, 1, 0, 0, 0, 0.0, DUST_1_0);
                }
            } else if ("none".equals(lvl)) {
                int num = (int) Math.floor(circumference / 0.5);
                for (int k = 1; k <= num; k++) {
                    double angle = k * 360.0 / num;
                    Location pt = pl.clone().add(SpeedGemFeature.sphericalV(s, angle, 0.0));
                    viewer.spawnParticle(Particle.DUST, pt, 1, 0, 0, 0, 0.0, DUST_1_0);
                }
            }
        }
    }

    /** Overload matching Skript {@code FluxCircle({_s}, player)}. */
    public static void fluxCircle(double s, Player p) {
        if (p != null) {
            fluxCircle(s, p.getLocation());
        }
    }

    /** Skript: {@code FluxCirclelast(s: number, p: location)}. */
    public static void fluxCircleLast(double s, Location pl) {
        if (pl == null) {
            return;
        }
        final Location origin = pl.clone();
        final int[] iter = {0};
        final int sid = session;
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (iter[0] >= 7) {
                return;
            }
            fluxCircle(s, origin);
            iter[0]++;
            if (iter[0] < 7) {
                later(6L, sid, step[0]);
            }
        };
        step[0].run();
    }

    /** Skript: {@code FluxCircleEXP(s: number, p: player)}. */
    public static void fluxCircleEXP(double s, Player p) {
        if (p == null) {
            return;
        }
        Location pl = p.getLocation();
        double step = 3.0;
        int iterations = (int) Math.floor(360.0 * s / step);
        for (int k = 1; k <= iterations; k++) {
            double angle = k * step;
            Vector v = SpeedGemFeature.sphericalV(s, angle, 0.0);
            drawHappyVillager(pl.clone().add(v), 1, TINY_EXTRA);
        }
    }

    /** Skript: {@code GroundShuffle(player: player)}. */
    public static void groundShuffle(Player player) {
        if (player == null) {
            return;
        }
        int count = ThreadLocalRandom.current().nextInt(1, 10);
        List<ItemStack> items = new ArrayList<>(count);
        for (int slot = 0; slot < count; slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            items.add(item != null ? item.clone() : null);
        }
        Collections.shuffle(items);
        for (int slot = 0; slot < count; slot++) {
            player.getInventory().setItem(slot, items.get(slot));
        }
    }

    // ------------------------------------------------------------------
    // Repeating ticks (flux.sk:788-968)
    // ------------------------------------------------------------------

    /** Replaces {@code on join} 1-tick loop (flux.sk:788-804). */
    private static void tickEvery1Tick() {
        tickFlowStates();
        vowOverdriveLinks.entrySet().removeIf(entry -> !validVowLink(Bukkit.getPlayer(entry.getKey())));
        for (Player p : Bukkit.getOnlinePlayers()) {
            ItemStack off = p.getInventory().getItemInOffHand();
            if (Bliss.isWieldingGemOrGold(off, "flux")) {
                if (!Bliss.isDisabled(p) && energyOf(off) > 1) {
                    checkwalkstats(p);
                    updateFluxHasteEffect(p);
                }
            } else if (Boolean.TRUE.equals(Vars.getTemp("-FluxFlowState::" + p.getUniqueId()))) {
                checkwalkstats(p);
                updateFluxHasteEffect(p);
            }
        }
    }

    /** Replaces {@code on join} 4-tick decay loop (flux.sk:852-877). */
    private static void tickEvery4Ticks() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            String uuid = p.getUniqueId().toString();

            double brokenTimer = Vars.getTempDouble("-fluxBrokenTimer::" + uuid, -1.0);
            if (brokenTimer > 0.0) {
                brokenTimer -= 1.0;
                Vars.setTemp("-fluxBrokenTimer::" + uuid, brokenTimer);
            }
            if (brokenTimer == 0.0) {
                Vars.setTemp("-fluxBroken::" + uuid, 0.0);
            }

            double dmgTimer = Vars.getTempDouble("-fluxDamagedTimer::" + uuid, -1.0);
            if (dmgTimer > 0.0) {
                dmgTimer = Math.max(0.0, dmgTimer - 0.4);
                Vars.setTemp("-fluxDamagedTimer::" + uuid, dmgTimer);
            }
            if (dmgTimer == 0.0) {
                Vars.setTemp("-fluxDamaged::" + uuid, 0.0);
            }

            double movedTimer = Vars.getTempDouble("-fluxMovedTimer::" + uuid, -1.0);
            if (movedTimer > 0.0) {
                movedTimer -= 1.0;
                Vars.setTemp("-fluxMovedTimer::" + uuid, movedTimer);
            }
            if (movedTimer == 0.0) {
                Vars.setTemp("-fluxMoved::" + uuid, 0.0);
                for (int i = 1; i <= 10; i++) {
                    Vars.setTemp("-fluxSpeed" + i + "::" + uuid, false);
                }
            }
        }
    }

    /** Replaces {@code on join} 1-second charging/debuff loop (flux.sk:818-837). */
    private static void tickEvery1Second() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            String uuid = p.getUniqueId().toString();
            boolean vowFlow = FluxVowRules.active(Vars.getString("vow::of::" + uuid, ""), Bliss.isDisabled(p));
            if (vowFlow) {
                // Reuse the existing shared flow state and its ordinary expiry/cleanup.
                Vars.setTemp("-FluxFlowState::" + uuid, true);
                Vars.setTemp("-FluxFlowStateTime::" + uuid, FluxVowRules.FLOW_TICKS);
                tempListAdd("-FluxFlowPlayers::*", p);
                removeDebuffEffects(p);
                ensureKineticInit(p);
                updateFluxCharging(p);
            }
            if (holdsflux(p)) {
                if (Bliss.isDisabled(p)) {
                    continue;
                }
                ItemStack main = p.getInventory().getItemInMainHand();
                if (Bliss.gemNotBroken(main) && Bliss.getTier(main) == 2) {
                    int e = energyOf(main);
                    if (e != 0) {
                        updateFluxCharging(p);
                    }
                    if (e > 4) {
                        removeDebuffEffects(p);
                    }
                }
                ItemStack off = p.getInventory().getItemInOffHand();
                if (Bliss.gemNotBroken(off)) {
                    int tier = Bliss.getTier(off);
                    int e = energyOf(off);
                    if (tier == 2) {
                        if (e != 0) {
                            updateFluxCharging(p);
                        }
                        if (e > 4) {
                            removeDebuffEffects(p);
                        }
                    }
                    if (tier == 1 && e > 4) {
                        removeDebuffEffects(p);
                    }
                }
            } else {
                if (!vowFlow && !Boolean.TRUE.equals(Vars.get("fluxDrop." + uuid))) {
                    stopCharging(p);
                }
            }
        }
    }

    /** Replaces {@code every 1.5 seconds:} overcharging sequence (flux.sk:908-968). */
    private static void tickOvercharge() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            String uuid = p.getUniqueId().toString();
            if (Boolean.TRUE.equals(Vars.getTemp("-fluxOvercharging::" + uuid))) {
                if (overchargeCountdowns.add(p.getUniqueId())) {
                    runOverchargeCountdown(p);
                }
            } else {
                if (!Boolean.TRUE.equals(Vars.getTemp("-fluxCharging::" + uuid))) {
                    stopCharging(p);
                }
            }

            if (Boolean.TRUE.equals(Vars.getTemp("-fluxtrueOvercharging::" + uuid))) {
                double kin = Vars.getDouble("fluxKinetic::" + uuid, 0.0);
                if (kin < 115.0) {
                    kin += 0.666666666667;
                    Vars.set("fluxKinetic::" + uuid, kin);
                    AdvancementsFeature.addProgress(p, "bliss/flux", 1);
                    Location above = p.getLocation().clone().add(0.0, 1.0, 0.0);
                    drawDust(above, 16, 0.4, 0.4, 0.4, 0.0, DUST_1_0);
                    drawSmoke(above, 4, 0.5, 0.5, 0.5, 0.0);
                    if (kin > 101.0 && kin < 121.0) {
                        p.damage(2.0);
                    }
                    if (kin > 121.0 && kin < 140.0) {
                        p.damage(4.0);
                    }
                    if (kin > 141.0 && kin < 161.0) {
                        p.damage(6.0);
                    }
                    if (kin > 161.0 && kin < 181.0) {
                        p.damage(8.0);
                    }
                    if (kin > 181.0 && kin < 201.0) {
                        p.damage(10.0);
                    }
                }
                if (kin >= 115.0) {
                    Location above = p.getLocation().clone().add(0.0, 1.0, 0.0);
                    drawDust(above, 15, 0.4, 0.4, 0.4, 0.0, DUST_0_8);
                    drawSmoke(above, 4, 0.5, 0.5, 0.5, 0.0);
                    p.damage(10.0);
                    Vars.set("fluxKinetic::" + uuid, 200.0);
                    Vars.set("fluxcharge::" + uuid, 0.0);
                    Vars.set("fluxchargepercent::" + uuid, 0.0);
                }
            }
        }
    }

    private static void runOverchargeCountdown(Player p) {
        final String uuid = p.getUniqueId().toString();
        final int sid = session;
        final Title.Times defaultTimes = Title.Times.times(
                Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofSeconds(1));
        final Title.Times oneSecTimes = Title.Times.times(
                Duration.ofMillis(250), Duration.ofSeconds(1), Duration.ofMillis(250));

        Text.send(p, "&c\u1d21\u1d00\u0280\u0274\u026a\u0274\u0262: \u1d05\u1d0f \u0274\u1d0f\u1d1b \u0280\u1d07\u029f\u1d07\u1d00s\u1d07 \u0299\u1d07\u1d00\u1d0d \u1d1c\u0274\u1d1b\u026a\u029f 200%");
        final int[] sec = {5};
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (!p.isOnline() || !overchargeCountdowns.contains(p.getUniqueId())) {
                overchargeCountdowns.remove(p.getUniqueId());
                return;
            }
            if (sec[0] >= 1) {
                Location above = p.getLocation().clone().add(0.0, 1.0, 0.0);
                drawDust(above, 16, 0.4, 0.4, 0.4, 0.0, DUST_1_0);
                Title.Times t = sec[0] == 1 ? oneSecTimes : defaultTimes;
                p.showTitle(Title.title(
                        Text.mm("&c&lWARNING"),
                        Text.mm("&6Overcharging begins in... " + sec[0]),
                        t));
                sec[0]--;
                later(20L, sid, step[0]);
            } else {
                overchargeCountdowns.remove(p.getUniqueId());
                Vars.setTemp("-fluxOvercharging::" + uuid, false);
                Vars.setTemp("-fluxtrueOvercharging::" + uuid, true);
            }
        };
        step[0].run();
    }

    // ------------------------------------------------------------------
    // Left-click Energy Beam sequence (flux.sk:184-614)
    // ------------------------------------------------------------------

    private static void fireEnergyBeam(Player p, int beamEnergy) {
        String uuid = p.getUniqueId().toString();
        setEnergyBeamCooldown(p, beamEnergy);
        if (beamEnergy == 0) {
            return;
        }
        Vars.setTemp("-fluxCharging::" + uuid, false);
        Vars.set("fluxchargeHidden::" + uuid, 0);
        Vars.setTemp("-fluxOvercharging::" + uuid, false);
        overchargeCountdowns.remove(p.getUniqueId());
        Vars.setTemp("-fluxtrueOvercharging::" + uuid, false);

        double kin = Vars.getDouble("fluxKinetic::" + uuid, 0.0);
        Vars.set("fluxKineticDMG::" + uuid, kin);
        Vars.delete("fluxBeamHit::" + uuid + "::*");
        Vars.setTemp("-dura", kin + 44.0);
        Vars.setTemp("-fluxKiller", p);

        if (kin == 0.0) {
            Location pl2 = p.getLocation().clone().add(0.0, 1.6, 0.0);
            soundAt(p, "entity.zombie_villager.converted", 20f, 1f);
            soundAt(p, "block.beacon.power_select", 20f, 1f);
            soundAt(p, "block.beacon.activate", 20f, 2f);
            soundAt(p, "block.respawn_anchor.deplete", 20f, 1f);
            soundAt(p, "block.respawn_anchor.set_spawn", 20f, 1f);
            soundAt(p, "entity.lightning_bolt.thunder", 20f, 0.8f);
            BeamsFeature.energyboom651(pl2, p);
            repeatAction(6, 3L, () -> BeamsFeature.energyboom6544844(pl2));
        } else if (kin >= 0.01 && kin <= 5.0) {
            Vars.set("fluxKinetic::" + uuid, 0.0);
            soundAt(p, "item.axe.scrape", 20f, 0.5f);
            later(14L, () -> {
                Location pl2 = inFrontAbove(p, 1.0, 1.6);
                playBeamBlastSounds(p);
                BeamsFeature.energyboom659(pl2, p);
                repeatAction(6, 3L, () -> BeamsFeature.energyboom654444(pl2));
            });
        } else if (kin > 5.0 && kin <= 11.0) {
            Vars.set("fluxKinetic::" + uuid, 0.0);
            soundAt(p, "item.axe.scrape", 20f, 0.5f);
            later(14L, () -> {
                Location pl2 = inFrontAbove(p, 1.0, 1.6);
                playBeamBlastSounds(p);
                BeamsFeature.energyboom654(pl2, p);
                repeatAction(6, 3L, () -> BeamsFeature.energyboom6544(pl2));
            });
        } else if (kin > 11.0 && kin <= 20.0) {
            Vars.set("fluxKinetic::" + uuid, 0.0);
            soundAt(p, "item.axe.scrape", 20f, 0.5f);
            later(14L, () -> {
                Location pl2 = inFrontAbove(p, 1.0, 1.6);
                playBeamBlastSounds(p);
                BeamsFeature.energyboom607(pl2, p);
                repeatAction(5, 5L, () -> BeamsFeature.energyboom6077(pl2));
            });
        } else if (kin > 20.0 && kin <= 41.0) {
            Vars.set("fluxKinetic::" + uuid, 0.0);
            soundAt(p, "item.axe.scrape", 20f, 0.5f);
            later(14L, () -> {
                Location pl2 = inFrontAbove(p, 1.0, 1.6);
                playBeamBlastSounds(p);
                BeamsFeature.beamImpact(pl2, p);
                BeamsFeature.energyboom609999(pl2, p);
                repeatAction(8, 3L, () -> BeamsFeature.energyboom60999(pl2));
            });
        } else if (kin > 41.0 && kin <= 56.0) {
            Vars.set("fluxKinetic::" + uuid, 0.0);
            soundAt(p, "item.axe.scrape", 20f, 0.5f);
            later(5L, () -> {
                soundAt(p, "item.axe.scrape", 20f, 0.5f);
                later(14L, () -> {
                    Location pl2 = inFrontAbove(p, 1.0, 1.6);
                    playBeamBlastSounds(p);
                    BeamsFeature.energyboom609(pl2, p);
                    repeatAction(8, 3L, () -> BeamsFeature.energyboom6099(pl2));
                });
            });
        } else if (kin > 56.0 && kin <= 65.0) {
            fireBeamTier56To65(p, uuid);
        } else if (kin > 65.0 && kin <= 76.0) {
            fireBeamTier65To76(p, uuid);
        } else if (kin > 76.0 && kin <= 85.0) {
            fireBeamTier76To85(p, uuid);
        } else if (kin > 85.0 && kin <= 100.1) {
            fireBeamTier85To100(p, uuid);
        } else if (kin > 100.1 && kin <= 199.99) {
            Vars.set("fluxKinetic::" + uuid, 0.0);
            Bliss.setEnergy(p, beamEnergy - 1);
            final double[] s = {0.5};
            repeatAction(20, 1L, () -> {
                s[0] += 0.5;
                fluxCircle(s[0], p);
            });
        } else if (kin == 200.0) {
            fireBeamTier200(p, uuid);
        }
    }

    private static void playBeamBlastSounds(Player p) {
        soundAt(p, "block.beacon.ambient", 50f, 1.6f);
        soundAt(p, "entity.warden.sonic_boom", 20f, 1f);
        soundAt(p, "entity.generic.explode", 20f, 0.75f);
    }

    private static void playTier200BeaconTrio(Player p) {
        soundAt(p, "block.beacon.power_select", 20f, 1.6f);
        soundAt(p, "block.beacon.deactivate", 20f, 2f);
        soundAt(p, "block.beacon.ambient", 50f, 1.6f);
    }

    private static void repeatAction(int times, long delayTicks, Runnable body) {
        final int[] i = {0};
        final int sid = session;
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (i[0] >= times) {
                return;
            }
            body.run();
            i[0]++;
            if (i[0] < times) {
                later(delayTicks, sid, step[0]);
            }
        };
        step[0].run();
    }

    private static void fireBeamTier56To65(Player p, String uuid) {
        Vars.set("fluxKinetic::" + uuid, 0.0);
        soundAt(p, "item.axe.scrape", 20f, 0.5f);
        later(5L, () -> {
            soundAt(p, "item.axe.scrape", 20f, 0.5f);
            later(14L, () -> {
                playBeamBlastSounds(p);
                soundAt(p, "entity.lightning_bolt.thunder", 20f, 0.8f);
                Vars.set("fluxShootingBeam." + uuid, true);
                Location pl2 = inFrontAbove(p, 1.0, 1.6);
                BeamsFeature.energyboom314dmg(pl2, p);
                BeamsFeature.energyboom314dmg(pl2, p);
                BeamsFeature.energyboom315dmg(pl2, p);
                BeamsFeature.energyboom316(pl2, p);
                BeamsFeature.energyboom1002(pl2, p);
                later(16L, () -> {
                    BeamsFeature.energyboom314dmg(pl2, p);
                    BeamsFeature.energyboom315dmg(pl2, p);
                    BeamsFeature.energyboom317(pl2, p);
                    BeamsFeature.energyboom1002(pl2, p);
                    later(4L, () -> {
                        soundAt(p, "block.beacon.ambient", 50f, 1.6f);
                        later(14L, () -> {
                            BeamsFeature.energyboom314dmg(pl2, p);
                            BeamsFeature.energyboom315dmg(pl2, p);
                            BeamsFeature.energyboom318(pl2, p);
                            BeamsFeature.energyboom1002(pl2, p);
                            later(4L, () -> Vars.set("fluxShootingBeam." + uuid, false));
                        });
                    });
                });
            });
        });
    }

    private static void playTripleChargeUp(Player p, long finalWaitTicks, float thirdPitch, Runnable then) {
        soundAt(p, "entity.warden.sonic_charge", 10f, 1f);
        soundAt(p, "item.axe.scrape", 20f, 0.5f);
        later(4L, () -> {
            soundAt(p, "item.axe.scrape", 20f, 0.5f);
            later(4L, () -> {
                soundAt(p, "item.axe.scrape", 20f, thirdPitch);
                later(finalWaitTicks, then);
            });
        });
    }

    private static void fireBeamTier65To76(Player p, String uuid) {
        Vars.set("fluxKinetic::" + uuid, 0.0);
        playTripleChargeUp(p, 26L, 0.5f, () -> {
            soundAt(p, "block.amethyst_block.break", 20f, 1.2f);
            Location pl2 = inFrontAbove(p, 1.0, 1.6);
            BeamsFeature.energyboom314dmg(pl2, p);
            BeamsFeature.energyboom314dmg(pl2, p);
            BeamsFeature.energyboom315dmg(pl2, p);
            BeamsFeature.energyboom1002(pl2, p);
            BeamsFeature.energyboom500(pl2, p);
            later(10L, () -> {
                playBeamBlastSounds(p);
                soundAt(p, "entity.lightning_bolt.thunder", 20f, 0.8f);
                Vars.set("fluxShootingBeam." + uuid, true);
                BeamsFeature.energyboom314dmg(pl2, p);
                BeamsFeature.energyboom315dmg(pl2, p);
                BeamsFeature.energyboom1002(pl2, p);
                later(16L, () -> {
                    BeamsFeature.energyboom314dmg(pl2, p);
                    BeamsFeature.energyboom315dmg(pl2, p);
                    BeamsFeature.energyboom1002(pl2, p);
                    later(4L, () -> {
                        soundAt(p, "block.beacon.ambient", 50f, 1.6f);
                        later(14L, () -> {
                            BeamsFeature.energyboom314dmg(pl2, p);
                            BeamsFeature.energyboom315dmg(pl2, p);
                            BeamsFeature.energyboom500(pl2, p);
                            BeamsFeature.energyboom1002(pl2, p);
                            later(4L, () -> Vars.set("fluxShootingBeam." + uuid, false));
                        });
                    });
                });
            });
        });
    }

    private static void fireBeamTier76To85(Player p, String uuid) {
        Vars.set("fluxKinetic::" + uuid, 0.0);
        playTripleChargeUp(p, 26L, 0.5f, () -> {
            soundAt(p, "block.amethyst_block.break", 20f, 1.2f);
            Location pl2 = inFrontAbove(p, 1.0, 1.6);
            BeamsFeature.beamImpact(pl2, p);
            BeamsFeature.energyboom3144dmg(pl2, p);
            BeamsFeature.energyboom3155dmg(pl2, p);
            BeamsFeature.energyboom1002(pl2, p);
            later(10L, () -> {
                playBeamBlastSounds(p);
                soundAt(p, "entity.lightning_bolt.thunder", 20f, 0.8f);
                Vars.set("fluxShootingBeam." + uuid, true);
                BeamsFeature.energyboom3144dmg(pl2, p);
                BeamsFeature.energyboom3155dmg(pl2, p);
                BeamsFeature.energyboom500(pl2, p);
                BeamsFeature.energyboom503(pl2, p);
                BeamsFeature.energyboom504(pl2, p);
                BeamsFeature.energyboom1002(pl2, p);
                later(16L, () -> {
                    BeamsFeature.energyboom3144dmg(pl2, p);
                    BeamsFeature.energyboom3155dmg(pl2, p);
                    BeamsFeature.energyboom501(pl2, p);
                    BeamsFeature.energyboom502(pl2, p);
                    BeamsFeature.energyboom1002(pl2, p);
                    later(4L, () -> {
                        soundAt(p, "block.beacon.ambient", 50f, 1.6f);
                        later(14L, () -> {
                            BeamsFeature.energyboom3144dmg(pl2, p);
                            BeamsFeature.energyboom3155dmg(pl2, p);
                            BeamsFeature.energyboom1002(pl2, p);
                            later(8L, () -> {
                                soundAt(p, "block.beacon.ambient", 50f, 1.6f);
                                later(8L, () -> {
                                    BeamsFeature.energyboom3144dmg(pl2, p);
                                    BeamsFeature.energyboom3155dmg(pl2, p);
                                    BeamsFeature.energyboom1002(pl2, p);
                                    later(4L, () -> Vars.set("fluxShootingBeam." + uuid, false));
                                });
                            });
                        });
                    });
                });
            });
        });
    }

    private static void fireBeamTier85To100(Player p, String uuid) {
        Vars.set("fluxBandMode::" + uuid, "100");
        Vars.set("fluxDmgOpen::" + uuid, false);
        Vars.set("fluxKinetic::" + uuid, 0.0);
        playTripleChargeUp(p, 26L, 0.5f, () -> {
            soundAt(p, "block.amethyst_block.break", 20f, 1.2f);
            Location pl2 = inFrontAbove(p, 2.0, 1.6);
            Location pl3 = inFrontAbove(p, 1.3, 1.6);
            BeamsFeature.beamImpact(pl2, p);
            BeamsFeature.energyboom31444dmg(pl2, p);
            BeamsFeature.energyboom3155dmg(pl3, p);
            BeamsFeature.energyboom1002(pl2, p);
            BeamsFeature.energyboom505(pl2, p);
            later(10L, () -> {
                playBeamBlastSounds(p);
                soundAt(p, "entity.lightning_bolt.thunder", 20f, 0.8f);
                Vars.set("fluxShootingBeam." + uuid, true);
                BeamsFeature.energyBeam100Waves(pl2, p);
                Vars.delete("fluxDmgHit::" + uuid + "::*");
                Vars.set("fluxDmgOpen::" + uuid, true);
                BeamsFeature.energyboom31444dmg(pl2, p);
                BeamsFeature.energyboom3155dmg(pl3, p);
                BeamsFeature.energyboom1002(pl2, p);
                Vars.set("fluxDmgOpen::" + uuid, false);
                later(16L, () -> {
                    BeamsFeature.energyboom31444dmg(pl2, p);
                    BeamsFeature.energyboom3155dmg(pl3, p);
                    BeamsFeature.energyboom505(pl2, p);
                    BeamsFeature.energyboom506(pl2, p);
                    BeamsFeature.energyboom507(pl2, p);
                    BeamsFeature.energyboom508(pl2, p);
                    BeamsFeature.energyboom509(pl2, p);
                    BeamsFeature.energyboom1002(pl2, p);
                    later(4L, () -> {
                        soundAt(p, "block.beacon.ambient", 50f, 1.6f);
                        later(14L, () -> {
                            BeamsFeature.energyboom31444dmg(pl2, p);
                            BeamsFeature.energyboom3155dmg(pl3, p);
                            BeamsFeature.energyboom1002(pl2, p);
                            BeamsFeature.energyboom505(pl2, p);
                            BeamsFeature.energyboom506(pl2, p);
                            BeamsFeature.energyboom507(pl2, p);
                            later(8L, () -> {
                                soundAt(p, "block.beacon.ambient", 50f, 1.6f);
                                later(8L, () -> {
                                    BeamsFeature.energyboom31444dmg(pl2, p);
                                    BeamsFeature.energyboom3155dmg(pl3, p);
                                    BeamsFeature.energyboom1002(pl2, p);
                                    BeamsFeature.energyboom508(pl2, p);
                                    BeamsFeature.energyboom509(pl2, p);
                                    later(4L, () -> {
                                        Vars.set("fluxShootingBeam." + uuid, false);
                                        Vars.delete("fluxBandMode::" + uuid);
                                        Vars.delete("fluxDmgOpen::" + uuid);
                                        Vars.delete("fluxDmgHit::" + uuid + "::*");
                                    });
                                });
                            });
                        });
                    });
                });
            });
        });
    }

    private static void fireTier200FullVolley(Location pl, Location pl2, Player p, boolean extra5132) {
        BeamsFeature.energyboom313(pl2, p);
        BeamsFeature.energyboom312(pl, p);
        BeamsFeature.energyboom1001(pl2, p);
        BeamsFeature.energyboom510(pl2, p);
        BeamsFeature.energyboom5102(pl2, p);
        BeamsFeature.energyboom511(pl2, p);
        BeamsFeature.energyboom5112(pl2, p);
        BeamsFeature.energyboom513(pl2, p);
        BeamsFeature.energyboom5132(pl2, p);
        if (extra5132) {
            BeamsFeature.energyboom5132(pl2, p);
        }
    }

    private static void fireBeamTier200(Player p, String uuid) {
        Vars.setTemp("-flux200WaveActive::" + uuid, true);
        Vars.set("fluxShootingBeam." + uuid, true);
        Vars.set("fluxKinetic::" + uuid, 0.0);
        playTripleChargeUp(p, 28L, 0.75f, () -> {
            if (!p.isOnline()) {
                Vars.set("fluxShootingBeam." + uuid, false);
                Vars.deleteTemp("-flux200WaveActive::" + uuid);
                return;
            }
            if (!p.isDead()) {
                p.damage(0.002);
                if (!p.isDead()) {
                    p.setHealth(0.2); // 0.1 hearts
                }
            }
            soundAt(p, "block.amethyst_block.break", 20f, 1.2f);
            Location pl = inFrontAbove(p, 3.0, 1.6);
            Location pl2 = inFrontAbove(p, 2.0, 1.6);
            BeamsFeature.energyboom313(pl2, p);
            BeamsFeature.energyboom312(pl, p);
            Vector back = p.getLocation().getDirection().multiply(-4.0);
            p.setVelocity(p.getVelocity().add(new Vector(0.0, 2.0, 0.0)).add(back));
            later(10L, () -> {
                if (!p.isOnline()) {
                    Vars.set("fluxShootingBeam." + uuid, false);
                    Vars.deleteTemp("-flux200WaveActive::" + uuid);
                    return;
                }
                BeamsFeature.energyboom313(pl2, p);
                BeamsFeature.energyboom312(pl, p);
                BeamsFeature.energyboom1001(pl2, p);
                BeamsFeature.energyboom513(pl2, p);
                BeamsFeature.energyboom5132(pl2, p);
                playBeamBlastSounds(p);
                later(14L, () -> {
                    if (!p.isOnline()) {
                        Vars.set("fluxShootingBeam." + uuid, false);
                        Vars.deleteTemp("-flux200WaveActive::" + uuid);
                        return;
                    }
                    BeamsFeature.energyboom313(pl2, p);
                    BeamsFeature.energyboom312(pl, p);
                    BeamsFeature.energyboom1001(pl2, p);
                    BeamsFeature.energyboom510(pl2, p);
                    BeamsFeature.energyboom5102(pl2, p);
                    BeamsFeature.energyboom513(pl2, p);
                    BeamsFeature.energyboom5132(pl2, p);
                    later(8L, () -> {
                        if (!p.isOnline()) {
                            Vars.set("fluxShootingBeam." + uuid, false);
                            Vars.deleteTemp("-flux200WaveActive::" + uuid);
                            return;
                        }
                        playTier200BeaconTrio(p);
                        later(4L, () -> {
                            if (!p.isOnline()) {
                                Vars.set("fluxShootingBeam." + uuid, false);
                                Vars.deleteTemp("-flux200WaveActive::" + uuid);
                                return;
                            }
                            fireTier200FullVolley(pl, pl2, p, false);
                            later(14L, () -> {
                                if (!p.isOnline()) {
                                    Vars.set("fluxShootingBeam." + uuid, false);
                                    Vars.deleteTemp("-flux200WaveActive::" + uuid);
                                    return;
                                }
                                fireTier200FullVolley(pl, pl2, p, true);
                                later(4L, () -> {
                                    if (!p.isOnline()) {
                                        Vars.set("fluxShootingBeam." + uuid, false);
                                        Vars.deleteTemp("-flux200WaveActive::" + uuid);
                                        return;
                                    }
                                    playTier200BeaconTrio(p);
                                    later(8L, () -> {
                                        if (!p.isOnline()) {
                                            Vars.set("fluxShootingBeam." + uuid, false);
                                            Vars.deleteTemp("-flux200WaveActive::" + uuid);
                                            return;
                                        }
                                        fireTier200FullVolley(pl, pl2, p, false);
                                        later(14L, () -> {
                                            if (!p.isOnline()) {
                                                Vars.set("fluxShootingBeam." + uuid, false);
                                                Vars.deleteTemp("-flux200WaveActive::" + uuid);
                                                return;
                                            }
                                            fireTier200FullVolley(pl, pl2, p, false);
                                            playTier200BeaconTrio(p);
                                            later(4L, () -> {
                                                Vars.set("fluxShootingBeam." + uuid, false);
                                                Vars.deleteTemp("-flux200WaveActive::" + uuid);
                                            });
                                        });
                                    });
                                });
                            });
                        });
                    });
                });
            });
        });
    }

    // ------------------------------------------------------------------
    // Listeners
    // ------------------------------------------------------------------

    private final class FluxListener implements Listener {

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player p = event.getPlayer();
            ensureKineticInit(p);
            Vars.set("fluxShootingBeam." + p.getUniqueId(), false);
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            Player p = event.getPlayer();
            String uuid = p.getUniqueId().toString();
            overchargeCountdowns.remove(p.getUniqueId());
            vowBurstLedgers.remove(p.getUniqueId());
            removeVowLinksFor(p.getUniqueId());
            Vars.set("fluxShootingBeam." + uuid, false);
            Vars.deleteTemp("-flux200WaveActive::" + uuid);
            stopCharging(p);
            if (p.getWalkSpeed() > 0.2f) {
                p.setWalkSpeed(0.2f);
            }
        }

        // ---- Shoot & Projectile Hit (flux.sk:78-105) ----

        @EventHandler(ignoreCancelled = true)
        public void onShoot(ProjectileLaunchEvent event) {
            if (!(event.getEntity() instanceof Arrow arrow)) {
                return;
            }
            if (!(arrow.getShooter() instanceof Player shooter)) {
                return;
            }
            if (Bliss.isDisabled(shooter)) {
                return;
            }
            ItemStack off = shooter.getInventory().getItemInOffHand();
            boolean gem = Bliss.isWieldingGemOrGold(off, "flux");
            boolean vow = FluxVowRules.active(Vars.getString("vow::of::" + shooter.getUniqueId(), ""), false);
            if (!gem && !vow) return;
            UUID arrowId = arrow.getUniqueId();
            String arrowKey = "-fluxShot::" + arrowId;
            if (vow && FluxVowRules.arrowProc(ThreadLocalRandom.current().nextInt(100))) {
                vowChargedArrows.add(arrowId);
                // Bound retained state even if the arrow never collides or despawns unusually.
                later(1200L, () -> vowChargedArrows.remove(arrowId));
            }
            if (gem && energyOf(off) > 3 && Bliss.gemNotBroken(off)) {
                if (ThreadLocalRandom.current().nextInt(100) < 15) {
                    Vars.setTemp("-fluxShot1::" + shooter.getUniqueId(), true);
                    Vars.setTemp(arrowKey, true);
                }
            }
            // Trail task (100 ticks, checking every tick)
            final int[] tick = {0};
            final int sid = session;
            final Runnable[] step = new Runnable[1];
            step[0] = () -> {
                if (tick[0] >= 100 || !arrow.isValid() || arrow.isDead()) {
                    return;
                }
                if (Boolean.TRUE.equals(Vars.getTemp(arrowKey)) || vowChargedArrows.contains(arrowId)) {
                    drawDust(arrow.getLocation(), 1, 0, 0, 0, TINY_EXTRA, DUST_2_0);
                    tick[0]++;
                    if (tick[0] < 100) {
                        later(1L, sid, step[0]);
                    }
                }
            };
            later(1L, sid, step[0]);
        }

        @EventHandler
        public void onProjectileHit(ProjectileHitEvent event) {
            if (event.getEntity() instanceof Arrow arrow) {
                Vars.setTemp("-fluxShot::" + arrow.getUniqueId(), false);
                // The hit callback may precede the damage callback for entity collisions.
                UUID arrowId = arrow.getUniqueId();
                later(1L, () -> vowChargedArrows.remove(arrowId));
            }
        }

        /** Reserve the owning caster's points until the damage event has fully resolved. */
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onVowOverdriveBoost(EntityDamageByEntityEvent event) {
            Player attacker = resolveAttacker(event.getDamager());
            if (attacker == null || attacker.equals(event.getEntity())) return;
            VowOverdriveLink link = vowOverdriveLinks.get(attacker.getUniqueId());
            if (link == null || !validVowLink(attacker)) return;
            double multiplier = link.reserveMultiplier();
            if (multiplier <= 1.0) return;
            event.setDamage(event.getDamage() * multiplier);
            vowOverdriveClaims.put(event, link);
        }

        /** Award points and settle a reserved bonus only after later listeners can cancel. */
        @EventHandler(priority = EventPriority.MONITOR)
        public void onVowOverdriveDamage(EntityDamageByEntityEvent event) {
            VowOverdriveLink claim = vowOverdriveClaims.remove(event);
            Entity actor = event.getDamager();
            if (actor instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) actor = shooter;
            UUID actorId = actor.getUniqueId();
            Entity resolvedActor = actor;
            Map<UUID, VowOverdriveLink> links = new HashMap<>();
            for (Map.Entry<UUID, VowOverdriveLink> entry : vowOverdriveLinks.entrySet()) {
                if (!entry.getKey().equals(actorId) && entry.getValue().contains(actorId))
                    links.put(entry.getKey(), entry.getValue());
            }
            if (claim == null && links.isEmpty()) return;
            later(1L, () -> {
                boolean applied = !event.isCancelled() && event.getFinalDamage() > 0;
                if (claim != null) {
                    claim.settle(applied);
                    Entity victim = event.getEntity();
                    if (applied && vowOverdriveLinks.get(actorId) == claim && victim.isValid()
                            && !victim.isDead() && resolvedActor.isValid()
                            && victim.getWorld() == resolvedActor.getWorld()) {
                        Vector direction = victim.getLocation().toVector().subtract(resolvedActor.getLocation().toVector());
                        if (direction.lengthSquared() > 1e-6)
                            victim.setVelocity(victim.getVelocity().add(direction.normalize().multiply(0.7)));
                    }
                }
                if (!applied) return;
                for (Map.Entry<UUID, VowOverdriveLink> entry : links.entrySet()) {
                    Player owner = Bukkit.getPlayer(entry.getKey());
                    VowOverdriveLink link = entry.getValue();
                    if (vowOverdriveLinks.get(entry.getKey()) != link || !validVowLink(owner)
                            || entry.getKey().equals(actorId) || !link.contains(actorId)
                            || isTrusted(owner, resolvedActor)) continue;
                    int points = link.addAttackPoint();
                    if (points <= 15 && points % 3 == 0)
                        Text.send(owner, "&7You have &b" + points + " &cATTACK &7points.");
                }
            });
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onVowOverdriveMining(BlockBreakEvent event) {
            Player miner = event.getPlayer();
            UUID minerId = miner.getUniqueId();
            Map<UUID, VowOverdriveLink> links = new HashMap<>();
            for (Map.Entry<UUID, VowOverdriveLink> entry : vowOverdriveLinks.entrySet()) {
                if (!entry.getKey().equals(minerId) && entry.getValue().contains(minerId))
                    links.put(entry.getKey(), entry.getValue());
            }
            if (links.isEmpty()) return;
            later(1L, () -> {
                if (event.isCancelled()) return;
                for (Map.Entry<UUID, VowOverdriveLink> entry : links.entrySet()) {
                    Player owner = Bukkit.getPlayer(entry.getKey());
                    VowOverdriveLink link = entry.getValue();
                    if (vowOverdriveLinks.get(entry.getKey()) != link || !validVowLink(owner)
                            || entry.getKey().equals(minerId) || !link.contains(minerId)
                            || isTrusted(owner, miner)) continue;
                    int level = link.addMiningPoint();
                    if (level == 0) continue;
                    int duration = level * 400;
                    PotionEffect current = owner.getPotionEffect(PotionEffectType.HASTE);
                    if (current == null || current.getAmplifier() < level - 1
                            || current.getAmplifier() == level - 1 && current.getDuration() < duration) {
                        owner.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, duration, level - 1));
                    }
                    Text.send(owner, "&7You have &b" + level + " &eMINING &7points.");
                }
            });
        }

        // ---- Damage handlers (flux.sk:108-177, 1068-1110, 1276-1361) ----

        @EventHandler(ignoreCancelled = true)
        public void onDamageByEntity(EntityDamageByEntityEvent event) {
            Entity victim = event.getEntity();

            // 1. Charged creeper protection (flux.sk:165-177)
            if (victim instanceof Player vp && !Bliss.isDisabled(vp)
                    && event.getDamager() instanceof Creeper creeper && creeper.isPowered()) {
                ItemStack off = vp.getInventory().getItemInOffHand();
                ItemStack main = vp.getInventory().getItemInMainHand();
                boolean offProt = Bliss.getTier(off) == 2
                        && Bliss.isWieldingGemOrGold(off, "flux") && energyOf(off) > 4;
                boolean mainProt = Bliss.getTier(main) == 2
                        && Bliss.isWieldingGemOrGold(main, "flux") && energyOf(main) > 4;
                if (offProt || mainProt) {
                    event.setCancelled(true);
                    return;
                }
            }

            // 2. Flux arrow lightning + stun proc (flux.sk:108-118)
            if (event.getDamager() instanceof Arrow arrow
                    && arrow.getShooter() instanceof Player shooter
                    && !Bliss.isDisabled(shooter)
                    && (Boolean.TRUE.equals(Vars.getTemp("-fluxShot1::" + shooter.getUniqueId()))
                        || vowChargedArrows.contains(arrow.getUniqueId()))) {
                boolean vowProc = vowChargedArrows.remove(arrow.getUniqueId());
                boolean gemProc = Boolean.TRUE.equals(Vars.getTemp("-fluxShot1::" + shooter.getUniqueId()));
                if (vowProc && !gemProc) {
                    // Keep the vow's bonus inside the damage event so protections can cancel it.
                    event.setDamage(event.getDamage() + 1.0);
                    later(1L, () -> {
                        if (event.isCancelled() || !victim.isValid() || victim.isDead()) return;
                        victim.getWorld().strikeLightningEffect(victim.getLocation());
                        soundAt(victim.getLocation(), "block.beacon.activate", 10f, 1f);
                        stun(victim, 2.0);
                    });
                } else {
                    victim.getWorld().strikeLightningEffect(victim.getLocation());
                    soundAt(victim.getLocation(), "block.beacon.activate", 10f, 1f);
                    if (victim instanceof LivingEntity living && !living.isDead()) {
                        living.setHealth(Math.max(0.0, living.getHealth() - 1.0)); // existing gem behavior
                    }
                    stun(victim, 2.0);
                }
                Vars.setTemp("-fluxShot::" + arrow.getUniqueId(), false);
                Vars.setTemp("-fluxShot1::" + shooter.getUniqueId(), false);
            }

            Player attacker = resolveAttacker(event.getDamager());

            // 3. Kinetic Overdrive ALT attack points (flux.sk:1068-1085)
            if (attacker != null
                    && Boolean.TRUE.equals(Vars.getTemp("-KinOvALT::" + attacker.getUniqueId()))) {
                for (Player lp : Bukkit.getOnlinePlayers()) {
                    if (lp.equals(attacker)) {
                        continue;
                    }
                    String lpId = lp.getUniqueId().toString();
                    if (Boolean.TRUE.equals(Vars.getTemp("-KinOvMAIN::" + lpId))) {
                        int cnt = Vars.getTempInt("-KinOvMAINCOUNTER::" + lpId, 0) + 1;
                        Vars.setTemp("-KinOvMAINCOUNTER::" + lpId, cnt);
                        if (cnt == 3) {
                            Text.send(lp, "&7You have &b3 &cATTACK &7points. &7Your next hit will do &b1.1x damage.");
                        } else if (cnt == 6) {
                            Text.send(lp, "&7You have &b6 &cATTACK &7points. &7Your next hit will do &b1.2x damage.");
                        } else if (cnt == 9) {
                            Text.send(lp, "&7You have &b9 &cATTACK &7points. &7Your next hit will do &b1.3x damage.");
                        } else if (cnt == 12) {
                            Text.send(lp, "&7You have &b12 &cATTACK &7points. &7Your next hit will do &b1.4x damage.");
                        } else if (cnt == 15) {
                            Text.send(lp, "&7You have &b15 &cATTACK &7points. &7Your next hit will do &b1.5x damage.");
                        }
                    }
                }
            }

            // 4. Kinetic Overdrive MAIN multiplier (flux.sk:1088-1110)
            if (attacker != null
                    && Boolean.TRUE.equals(Vars.getTemp("-KinOvMAIN::" + attacker.getUniqueId()))) {
                String aId = attacker.getUniqueId().toString();
                double cnt = Vars.getTempDouble("-KinOvMAINCOUNTER::" + aId, 0.0);
                double mult = 0.0;
                if (cnt >= 15.0) {
                    mult = 1.5;
                } else if (cnt >= 12.0) {
                    mult = 1.4;
                } else if (cnt >= 9.0) {
                    mult = 1.3;
                } else if (cnt >= 6.0) {
                    mult = 1.2;
                } else if (cnt >= 3.0) {
                    mult = 1.1;
                }
                if (mult > 0.0) {
                    event.setDamage(event.getDamage() * mult);
                    Vector kb = victim.getLocation().toVector()
                            .subtract(attacker.getLocation().toVector());
                    if (kb.lengthSquared() > 1e-6) {
                        victim.setVelocity(victim.getVelocity().add(kb.normalize().multiply(0.7)));
                    }
                    Vars.setTemp("-KinOvMAINCOUNTER::" + aId, 0);
                }
            }

            // Melee-only handlers below
            if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                return;
            }
            if (!(event.getDamager() instanceof Player meleeAttacker)) {
                return;
            }
            if (meleeAttacker.equals(victim)) {
                return;
            }

            // 5. Flux flow melee bonus + victim reset (flux.sk:121-161)
            if (!Bliss.isDisabled(meleeAttacker)) {
                String vId = victim.getUniqueId().toString();
                String aId = meleeAttacker.getUniqueId().toString();
                Vars.setTemp("-fluxMoved::" + vId, 0.0);
                Vars.setTemp("-fluxDamaged::" + vId, 0.0);
                if (victim instanceof Player vp) {
                    vp.setWalkSpeed(0.2f);
                }
                ItemStack off = meleeAttacker.getInventory().getItemInOffHand();
                boolean offFlux = Bliss.isWieldingGemOrGold(off, "flux")
                        && (Bliss.isGoldGem(off) || energyOf(off) > 1);
                boolean flowState = Boolean.TRUE.equals(Vars.getTemp("-FluxFlowState::" + aId));
                if (offFlux || flowState) {
                    Vars.setTemp("-fluxDamagedTimer::" + aId, 3.0);
                    double cnt = Vars.getTempDouble("-fluxDamaged::" + aId, 0.0) + 1.0;
                    Vars.setTemp("-fluxDamaged::" + aId, cnt);
                    double dmgHearts = 0.8 + (Math.min(cnt, 21.0) / 21.0) * 0.7;
                    event.setDamage(event.getDamage() + (dmgHearts * 2.0));
                    String cdKey = "-fluxMsgCooldown::" + aId;
                    if (!Vars.isTempSet(cdKey)) {
                        Text.send(meleeAttacker,
                                "&7Damage increased by " + Bliss.Format(dmgHearts) + "!");
                        Vars.setTemp(cdKey, true);
                        later(40L, () -> Vars.deleteTemp(cdKey));
                    }
                }
            }

            // 6. Ground power on melee hit with tier-2 Flux gem (flux.sk:1276-1361)
            if (Boolean.FALSE.equals(Vars.getTemp("-Options::FluxGroundForNonPlayers"))
                    && !(victim instanceof Player)) {
                return;
            }
            if (Bliss.isDisabled(meleeAttacker)) {
                return;
            }
            ItemStack main = meleeAttacker.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(main, "flux")
                    || Bliss.getTier(main) != 2
                    || !Bliss.gemNotBroken(main)) {
                return;
            }
            String aId = meleeAttacker.getUniqueId().toString();
            String vId = victim.getUniqueId().toString();
            if (Bliss.canUsePower("EnergyBeam::" + aId)) {
                if (isTrusted(meleeAttacker, victim)) {
                    Text.send(meleeAttacker,
                            "<##FFD773>\uD83D\uDD2E &fYou cannot cast negative powers on allies!");
                } else {
                    if (isInvisible(victim)) {
                        Text.send(meleeAttacker,
                                "<#03eaff>\uD83D\uDD2E You have used Ground on <##0EC912>&k???");
                    } else {
                        Text.send(meleeAttacker,
                                "<#03eaff>\uD83D\uDD2E You have used Ground on <##0EC912>" + victim.getName());
                    }
                    if (victim instanceof Player vp) {
                        if (isInvisible(meleeAttacker)) {
                            Text.send(vp,
                                    "<#03eaff>\uD83D\uDD2E You have been affected with Ground by <##0EC912>&b&k???");
                        } else {
                            Text.send(vp,
                                    "<#03eaff>\uD83D\uDD2E You have been affected with Ground by <##0EC912>&b"
                                            + meleeAttacker.getName());
                        }
                    }
                    setEnergyBeamCooldown(meleeAttacker, energyOf(main));
                    double groundCharge = Vars.getDouble("fluxKinetic::" + aId, 0.0);
                    if (groundCharge > 100.0) {
                        groundCharge = 100.0;
                    }
                    if (groundCharge < 0.0) {
                        groundCharge = 0.0;
                    }
                    final double finalCharge = groundCharge;
                    later(5L, () -> {
                        if (finalCharge > 0.0 && victim instanceof Player vp) {
                            groundShuffle(vp);
                        }
                        Vars.setTemp("-ground::" + vId, true);
                        int groundRadius = Math.min(5, (int) Math.floor(finalCharge / 20.0));
                        fluxGroundPulse(victim.getLocation(), groundRadius);
                        if (groundRadius > 0) {
                            for (LivingEntity near : livingWithin(victim.getLocation(), groundRadius)) {
                                if (near.equals(meleeAttacker) || near.equals(victim)) {
                                    continue;
                                }
                                if (near instanceof Player np && isTrusted(meleeAttacker, np)) {
                                    continue;
                                }
                                stun(near, 4.0);
                            }
                        }
                        Vars.setTemp("-fluxKiller", meleeAttacker);
                        stun(victim, 4.0);
                        if (victim instanceof LivingEntity vl && !vl.isDead()) {
                            double dHearts = (finalCharge / 100.0) * (vl.getHealth() / 2.0);
                            realDamage(victim, dHearts / 2.0);
                        }
                        if (Boolean.TRUE.equals(Vars.getTemp("-Options::FluxGroundDamage"))) {
                            ticklessDamage(victim);
                        }
                        later(80L, () -> {
                            Vars.deleteTemp("-fluxKiller");
                            Vars.deleteTemp("-ground::" + vId);
                            Vars.set("fluxKinetic::" + aId, 0.0);
                            Vars.deleteTemp("-fluxLine::" + vId);
                        });
                    });
                }
            } else {
                String msg = Bliss.getActionBarCooldown("EnergyBeam::" + aId);
                Text.send(meleeAttacker,
                        "<#03eaff>\uD83D\uDD2E <##FF686F>Your Ground is on cooldown for <##0EC912>" + msg);
            }
        }

        // 7. Kinetic Burst damage accumulator (flux.sk:1514-1522)
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDamageAccumulate(EntityDamageEvent event) {
            if (!(event.getEntity() instanceof Player victim)) {
                return;
            }
            UUID victimId = victim.getUniqueId();
            if (FluxVowRules.active(Vars.getString("vow::of::" + victimId, ""), Bliss.isDisabled(victim))) {
                vowBurstLedgers.computeIfAbsent(victimId, ignored -> new VowBurstLedger())
                        .record(Bukkit.getCurrentTick(), event.getFinalDamage());
            }
            if (!Bliss.isWieldingGemOrGold(victim.getInventory().getItemInOffHand(), "flux")) {
                return;
            }
            String vId = victimId.toString();
            double finalDmgHearts = (event.getFinalDamage() / 2.0) / 3.0;
            Vars.set("damage::" + vId, Vars.getDouble("damage::" + vId, 0.0) + finalDmgHearts);
            Vars.set("timesHit::" + vId, 0);
            later(300L, () -> Vars.set("damage::" + vId,
                    Vars.getDouble("damage::" + vId, 0.0) - finalDmgHearts));
        }

        // ---- Left-click & Right-click (flux.sk:184-614, 976-1065, 1163-1216) ----

        @EventHandler
        public void onInteract(PlayerInteractEvent event) {
            Player p = event.getPlayer();
            Action action = event.getAction();

            // Left-click: Energy Beam
            if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
                if (event.getHand() != EquipmentSlot.HAND) {
                    return;
                }
                if (!Bliss.isDisabled(p)) {
                    ItemStack main = p.getInventory().getItemInMainHand();
                    if (Bliss.isWieldingGemOrGold(main, "flux")
                            && Bliss.getTier(main) == 2
                            && Bliss.canUsePower("EnergyBeam::" + p.getUniqueId())) {
                        String dropKey = "-player_dropping::" + p.getName();
                        if (!Vars.isTempSet(dropKey)) {
                            if (!Boolean.TRUE.equals(Vars.getTemp("-invdropping::" + p.getName()))) {
                                fireEnergyBeam(p, energyOf(main));
                            }
                        } else {
                            Vars.deleteTemp(dropKey);
                        }
                    }
                }
                return;
            }

            if (!Bliss.isPrimaryRightClick(event)) {
                return;
            }

            String uuid = p.getUniqueId().toString();
            ItemStack main = p.getInventory().getItemInMainHand();
            ItemStack off = p.getInventory().getItemInOffHand();

            // Right-click 1: Diamond block watt deposit (flux.sk:976-1002)
            if (Bliss.isWieldingGemOrGold(off, "flux") && Bliss.getTier(off) == 2) {
                if (Vars.isSet("fluxcharge::" + uuid)) {
                    if (main.getType() == Material.DIAMOND_BLOCK) {
                        double charge = Vars.getDouble("fluxcharge::" + uuid, 0.0);
                        if (charge < 2000000.0) {
                            double next = Math.min(2000000.0, charge + 17352.0);
                            Vars.set("fluxcharge::" + uuid, next);
                            p.getInventory().removeItem(new ItemStack(Material.DIAMOND_BLOCK, 1));
                            double pct = (next / 2000000.0) * 100.0;
                            Vars.set("fluxchargepercent::" + uuid, pct);
                            Vars.set("fluxchargeHidden::" + uuid, next);
                            String msg = "&f\uD83D\uDD2E You now have " + wattDisplay(uuid)
                                    + " watts, up to " + Bliss.Format(pct) + "% charge.";
                            // Faithful: flux.sk:992 & 997 both send the confirmation line
                            Text.send(p, msg);
                            Text.send(p, msg);
                        }
                    }
                } else {
                    Vars.set("fluxcharge::" + uuid, 0.0);
                }
            }

            // Right-click 2: Kinetic Burst double-click (500ms window, proper cooldown feedback)
            if ((Bliss.isSword(main) || Bliss.isAxe(main) || main.getType().isAir())
                    && Bliss.isWieldingGemOrGold(off, "flux")
                    && Bliss.gemNotBroken(off)
                    && !p.isSneaking()) {
                String dblKey = "-FluxKineticDblClick::" + uuid;
                long now = System.currentTimeMillis();
                Object prevClick = Vars.getTemp(dblKey);
                Long lastMs = prevClick instanceof Number n ? n.longValue() : null;
                if (lastMs == null || now - lastMs > 500L) {
                    Vars.setTemp(dblKey, now);
                } else {
                    Vars.deleteTemp(dblKey);
                    if (Bliss.canUsePower("KineticBurst::" + uuid)) {
                        if (energyOf(off) > 0) {
                            Bliss.blissSetCooldown("KineticBurst::" + uuid,
                                    Bliss.toMilliseconds(0, 31), p);
                        }
                        Text.send(p, "<#03eaff>\uD83D\uDD2E You have activated <##FF686F>Kinetic Burst");
                        for (Entity e : entitiesWithin(p.getLocation(), 5.0)) {
                            if (e.equals(p)) {
                                continue;
                            }
                            if (!isTrusted(p, e)) {
                                Vector dir = e.getLocation().toVector()
                                        .subtract(p.getLocation().toVector());
                                if (e instanceof LivingEntity living && !living.isDead()) {
                                    double stored = Vars.getDouble("damage::" + uuid, 0.0);
                                    double dHearts = (stored * 5.0 / 100.0) * (living.getHealth() / 2.0);
                                    realDamage(e, dHearts / 2.0);
                                }
                                if (dir.lengthSquared() > 1e-6) {
                                    e.setVelocity(e.getVelocity().add(dir.normalize().multiply(2.0)));
                                }
                            } else {
                                Text.send(p,
                                        "<##FFD773>\uD83D\uDD2E &fYou cannot cast negative powers on allies!");
                            }
                        }
                        final Location loc = p.getLocation().clone();
                        final double[] s = {1.0};
                        final int[] iter = {1};
                        final int sid = session;
                        final Runnable[] step = new Runnable[1];
                        step[0] = () -> {
                            if (iter[0] < 10) {
                                fluxCircle(s[0], loc);
                                s[0] += 0.5;
                                iter[0]++;
                                later(1L, sid, step[0]);
                            } else {
                                fluxCircleLast(s[0], loc);
                                Vars.set("damage::" + uuid, 0.0);
                            }
                        };
                        step[0].run();
                    } else {
                        int secs = Bliss.getCooldownSeconds("KineticBurst::" + uuid);
                        Text.send(p, "<#03eaff>\uD83D\uDD2E <##FF686F> Kinetic Burst is on cooldown for <##0EC912>"
                                + secs + "s");
                    }
                }
            }

            // Right-click 3: Kinetic Overdrive trusted variant (flux.sk:1163-1216)
            if (Boolean.TRUE.equals(Vars.getTemp("-Options::KineticOverdriveTrustedVariant"))
                    && action == Action.RIGHT_CLICK_AIR
                    && p.getTargetEntity(5) == null
                    && !Bliss.isDisabled(p)
                    && Bliss.isWieldingGemOrGold(main, "flux")
                    && Bliss.getTier(main) == 2
                    && Bliss.canUsePower("KineticOverdrive::" + uuid)
                    && Bliss.gemNotBroken(main)) {
                double initNum = applyOverdriveCooldownAndRadius(p, energyOf(main));
                Location loc = p.getLocation().clone();
                Text.send(p, "<#03eaff>\uD83D\uDD2E You have activated Kinetic Overdrive!");
                final double[] num = {initNum};
                final int[] iter = {0};
                final int sid = session;
                final Runnable[] step = new Runnable[1];
                step[0] = () -> {
                    if (iter[0] < 5) {
                        fluxCircleReal(num[0], loc);
                        num[0] += 0.5;
                        iter[0]++;
                        later(1L, sid, step[0]);
                    } else {
                        fluxCircleRealLast(num[0], loc);
                        for (Player lp : playersWithin(loc, num[0])) {
                            if (lp.equals(p) || !isTrusted(p, lp)) {
                                continue;
                            }
                            String lpId = lp.getUniqueId().toString();
                            Vars.setTemp("-FluxFlowState::" + lpId, true);
                            tempListAdd("-FluxFlowPlayers::*", lp);
                            Vars.setTemp("-FluxFlowStateTime::" + lpId, 60.0);
                            Vars.setTemp("-FluxFlowStateSource::" + lpId, p);
                            Vars.setTemp("-fluxMoved::" + lpId, 0.0);
                            Vars.setTemp("-fluxDamaged::" + lpId, 0.0);
                            Vars.setTemp("-fluxBroken::" + lpId, 0.0);
                            Vars.setTemp("-fluxMovedTimer::" + lpId, 0.0);
                            Vars.setTemp("-fluxDamagedTimer::" + lpId, 0.0);
                            Vars.setTemp("-fluxBrokenTimer::" + lpId, 0.0);
                            lp.setWalkSpeed(0.2f);
                            int curStats = lp.getStatistic(Statistic.SPRINT_ONE_CM)
                                    + lp.getStatistic(Statistic.WALK_ONE_CM);
                            Vars.setTemp("-oldsprintstats::" + lpId, curStats);
                            Text.send(lp, "<#03eaff>\uD83D\uDD2E You have been affected with "
                                    + p.getName() + "'s Kinetic Overdrive!");
                        }
                    }
                };
                step[0].run();
            }
        }

        // Right-click on entity: Kinetic Overdrive entity variant (flux.sk:1217-1258)
        @EventHandler
        public void onInteractEntity(PlayerInteractEntityEvent event) {
            if (event.getHand() != EquipmentSlot.HAND) {
                return;
            }
            Player p = event.getPlayer();
            if (Bliss.isDisabled(p)) {
                return;
            }
            ItemStack main = p.getInventory().getItemInMainHand();
            if (!Bliss.isWieldingGemOrGold(main, "flux") || Bliss.getTier(main) != 2) {
                return;
            }
            String uuid = p.getUniqueId().toString();
            if (Bliss.canUsePower("KineticOverdrive::" + uuid)) {
                if (!Bliss.gemNotBroken(main)) {
                    return;
                }
                double initNum = applyOverdriveCooldownAndRadius(p, energyOf(main));
                Entity target = event.getRightClicked();
                String targetId = target.getUniqueId().toString();
                Text.send(p, "<#03eaff>\uD83D\uDD2E You have activated Kinetic Overdrive!");
                Vars.setTemp("-KinOvMAIN::" + uuid, true);
                Vars.setTemp("-KinOvALT::" + targetId, true);
                Vars.setTemp("-KinOvMAINCOUNTER::" + uuid, 0);
                if (target instanceof Player tp) {
                    Text.send(tp, "<#03eaff>\uD83D\uDD2E You have been affected with "
                            + p.getName() + "'s Kinetic Overdrive! &7Radius " + initNum);
                }
                final Location targetLoc = target.getLocation().clone();
                final double[] num = {initNum};
                final int[] iter = {0};
                final int sid = session;
                final Runnable[] step = new Runnable[1];
                step[0] = () -> {
                    if (iter[0] < 5) {
                        fluxCircleReal(num[0], targetLoc);
                        num[0] += 0.5;
                        iter[0]++;
                        later(1L, sid, step[0]);
                    } else {
                        fluxCircleRealLast(num[0], targetLoc);
                        for (Player lp : playersWithin(p.getLocation(), num[0])) {
                            if (lp.equals(p) || isTrusted(p, lp)) {
                                continue;
                            }
                            String lpId = lp.getUniqueId().toString();
                            Vars.setTemp("-KinOvALT::" + lpId, true);
                            Text.send(lp, "<#03eaff>\uD83D\uDD2E You have been affected with "
                                    + p.getName() + "'s Kinetic Overdrive! &7Radius " + num[0]);
                            later(600L, () -> Vars.setTemp("-KinOvALT::" + lpId, false));
                        }
                        later(600L, () -> {
                            Vars.setTemp("-KinOvALT::" + targetId, false);
                            Vars.setTemp("-KinOvMAIN::" + uuid, false);
                            Vars.deleteTemp("-KinOvMAINCOUNTER::" + uuid);
                            p.removePotionEffect(PotionEffectType.HASTE);
                            Vars.set("fluxBroken." + uuid, 0);
                        });
                    }
                };
                step[0].run();
            } else {
                String bb = Bliss.getActionBarCooldown("KineticOverdrive::" + uuid);
                Text.send(p, "<#03eaff>\uD83D\uDD2E <##FF686F>Your Kinetic Energy is on cooldown for <##0EC912>"
                        + bb);
            }
        }

        // ---- Watt Deposit GUI close & inventory-drop click (flux.sk:617-666) ----

        @EventHandler
        public void onInventoryClose(InventoryCloseEvent event) {
            if (!(event.getPlayer() instanceof Player p)) {
                return;
            }
            String uuid = p.getUniqueId().toString();
            if (!(event.getInventory().getHolder() instanceof WattDepositHolder holder)
                    || !holder.owner.equals(p.getUniqueId())) {
                return;
            }
            if (!holder.settlement.begin()) return;
            ItemStack[] contents = event.getInventory().getContents();
            // Remove the settled contents before returning items or notifying the player.
            event.getInventory().clear();
            double charge = Vars.getDouble("fluxcharge::" + uuid, 0.0);
            for (ItemStack item : contents) {
                if (item == null || item.getType().isAir()) continue;
                int value = WattDepositSettlement.wattsPerItem(item.getType(), item.hasItemMeta());
                if (value > 0) {
                    charge += (double) item.getAmount() * value;
                } else {
                    // Preserve non-fuel and custom items, including when inventory space is full.
                    Map<Integer, ItemStack> left = p.getInventory().addItem(item.clone());
                    for (ItemStack drop : left.values()) {
                        p.getWorld().dropItemNaturally(p.getLocation(), drop);
                    }
                }
            }
            Vars.set("fluxcharge::" + uuid, charge);
            double pct = charge / 20000.0;
            Vars.set("fluxchargepercent::" + uuid, pct);
            Text.send(p, "&f\uD83D\uDD2E You now have " + wattDisplay(uuid)
                    + " watts, up to " + Bliss.Format(pct) + "% charge.");
        }

        @EventHandler
        public void onInventoryClick(InventoryClickEvent event) {
            if (!(event.getWhoClicked() instanceof Player p)) {
                return;
            }
            InventoryAction action = event.getAction();
            if (action != InventoryAction.DROP_ONE_SLOT
                    && action != InventoryAction.DROP_ALL_SLOT) {
                return;
            }
            ItemStack item = event.getCurrentItem();
            if (!"flux".equals(Bliss.getGem(item))) {
                return;
            }
            event.setCancelled(true);
            if (Bliss.getTier(item) == 2 && energyOf(item) != 0) {
                String guardKey = "-invdropping::" + p.getName();
                Vars.setTemp(guardKey, true);
                later(1L, () -> openWattGui(p));
                later(60L, () -> Vars.setTemp(guardKey, false));
            }
        }

        // ---- Drop charging toggle (flux.sk:668-685) ----

        @EventHandler
        public void onDrop(PlayerDropItemEvent event) {
            Player p = event.getPlayer();
            ItemStack item = event.getItemDrop().getItemStack();
            if (!"flux".equals(Bliss.getGem(item))
                    || Bliss.getTier(item) != 2
                    || energyOf(item) == 0) {
                return;
            }
            String uuid = p.getUniqueId().toString();
            Vars.setTemp("-player_dropping::" + p.getName(), true);
            if (Vars.getDouble("fluxchargepercent::" + uuid, 0.0) > 0.0) {
                if (!Boolean.TRUE.equals(Vars.getTemp("-fluxCharging::" + uuid))) {
                    Text.send(p, "&aCharging started!");
                    Vars.setTemp("-fluxCharging::" + uuid, true);
                    Vars.set("fluxDrop." + uuid, true);
                    Vars.setTemp("-fluxOvercharging::" + uuid, false);
                    later(40L, () -> Vars.set("fluxDrop." + uuid, false));
                } else {
                    Text.send(p, "&cCharging paused!");
                    Vars.setTemp("-fluxCharging::" + uuid, false);
                }
            } else {
                Text.send(p, "&cYou don't have enough energy to charge!");
            }
        }

        // ---- Block break (flux.sk:806-815, 1112-1135) ----

        @EventHandler(ignoreCancelled = true)
        public void onBlockBreak(BlockBreakEvent event) {
            Player p = event.getPlayer();
            String uuid = p.getUniqueId().toString();
            if (!Bliss.isDisabled(p)) {
                ItemStack off = p.getInventory().getItemInOffHand();
                if (Bliss.isWieldingGemOrGold(off, "flux") && Bliss.gemNotBroken(off)) {
                    Vars.setTemp("-fluxBrokenTimer::" + uuid, 6.0);
                    Vars.setTemp("-fluxBroken::" + uuid,
                            Vars.getTempDouble("-fluxBroken::" + uuid, 0.0) + 1.0);
                }
            }
            if (Boolean.TRUE.equals(Vars.getTemp("-FluxFlowState::" + uuid))) {
                Vars.setTemp("-fluxBrokenTimer::" + uuid, 6.0);
                Vars.setTemp("-fluxBroken::" + uuid,
                        Vars.getTempDouble("-fluxBroken::" + uuid, 0.0) + 1.0);
            }

            // Kinetic Overdrive ALT mining points
            if (Boolean.TRUE.equals(Vars.getTemp("-KinOvALT::" + uuid))) {
                for (Player lp : Bukkit.getOnlinePlayers()) {
                    if (lp.equals(p)) {
                        continue;
                    }
                    String lpId = lp.getUniqueId().toString();
                    if (!Boolean.TRUE.equals(Vars.getTemp("-KinOvMAIN::" + lpId))) {
                        continue;
                    }
                    int broken = Vars.getInt("fluxBroken." + lpId, 0) + 1;
                    Vars.set("fluxBroken." + lpId, broken);
                    if (broken == 5) {
                        Text.send(lp, "&7You have &b1 &eMINING &7point, giving you Haste level &b1 &7for &b20s&7.");
                        lp.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 20 * 20, 0));
                    } else if (broken == 10) {
                        Text.send(lp, "&7You have &b2 &eMINING &7points, giving you Haste level &b2 &7for &b40s&7.");
                        lp.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 40 * 20, 1));
                    } else if (broken == 15) {
                        Text.send(lp, "&7You have &b3 &eMINING &7points, giving you Haste level &b3 &7for &b60s&7.");
                        lp.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60 * 20, 2));
                    } else if (broken == 20) {
                        Text.send(lp, "&7You have &b4 &eMINING &7points, giving you Haste level &b4 &7for &b80s&7.");
                        lp.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 80 * 20, 3));
                    } else if (broken == 25) {
                        Text.send(lp, "&7You have &b5 &eMINING &7points, giving you Haste level &b5 &7for &b100s&7.");
                        lp.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 100 * 20, 4));
                    }
                }
            }
        }

        @EventHandler
        public void onVowLinkedMobDeath(EntityDeathEvent event) {
            if (!(event.getEntity() instanceof Player)) removeVowLinksFor(event.getEntity().getUniqueId());
        }

        // ---- Death & custom death messages (flux.sk:903-906, 970-974, 1425-1439) ----

        @EventHandler
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            vowBurstLedgers.remove(victim.getUniqueId());
            removeVowLinksFor(victim.getUniqueId());
            String uuid = victim.getUniqueId().toString();
            Vars.set("fluxKinetic::" + uuid, 0.0);
            stopCharging(victim);
            Vars.setTemp("-fluxtrueOvercharging::" + uuid, false);
            Vars.setTemp("-fluxCharging::" + uuid, false);

            Object killer = Vars.getTemp("-fluxKiller");
            if (Boolean.TRUE.equals(Vars.getTemp("-damaged::" + uuid))) {
                Vars.deleteTemp("-damaged::" + uuid);
                if (isInvisible(killer)) {
                    event.deathMessage(Text.mm(victim.getName() + " was obliterated by &k???"));
                } else {
                    event.deathMessage(Text.mm(victim.getName() + " was obliterated by "
                            + Vars.string(killer)));
                }
            }
            if (Boolean.TRUE.equals(Vars.getTemp("-ground::" + uuid))) {
                Vars.deleteTemp("-ground::" + uuid);
                if (isInvisible(killer)) {
                    event.deathMessage(Text.mm(victim.getName()
                            + " experienced high voltage from &k???"));
                } else {
                    event.deathMessage(Text.mm(victim.getName()
                            + " experienced high voltage from " + Vars.string(killer)));
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Commands (flux.sk:687-754)
    // ------------------------------------------------------------------

    private static final class OpenWattGuiCommand implements CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!(sender instanceof Player p)) {
                return true;
            }
            if (hasFluxGem(p)) {
                openWattGui(p);
            } else {
                Text.send(p, "&cYou need a Flux gem to open the Watt Deposit!");
            }
            return true;
        }
    }

    private static final class WattsCommand implements CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /watts.");
                return true;
            }
            String sub = args.length >= 1 ? args[0].toLowerCase(Locale.ROOT) : "";
            Player target = sender instanceof Player p ? p : null;
            if (("reset".equals(sub) || "percent".equals(sub)) && args.length >= 2) {
                Player resolved = Bliss.resolveOnlinePlayer(args[1]);
                if (resolved != null) {
                    target = resolved;
                }
            } else if (args.length >= 3) {
                Player resolved = Bliss.resolveOnlinePlayer(args[2]);
                if (resolved != null) {
                    target = resolved;
                }
            }
            if (target == null) {
                Text.send(sender, "&cUsage: /watts <reset|percent|add|remove|set> [amount] [player]");
                return true;
            }
            String uuid = target.getUniqueId().toString();
            switch (sub) {
                case "reset" -> {
                    Vars.set("fluxcharge::" + uuid, 0.0);
                    Vars.set("fluxchargepercent::" + uuid, 0.0);
                    Text.send(sender, "&cReset &f" + target.getName() + "&c's watts to 0.");
                }
                case "add" -> {
                    if (args.length < 2) {
                        Text.send(sender, "&cYou need to specify an amount of watts to add!");
                        return true;
                    }
                    Double n = parseNum(args[1]);
                    if (n == null) {
                        Text.send(sender, "&cAmount must be a valid number.");
                        return true;
                    }
                    double next = Vars.getDouble("fluxcharge::" + uuid, 0.0) + n;
                    Vars.set("fluxcharge::" + uuid, next);
                    Vars.set("fluxchargepercent::" + uuid, next / 20000.0);
                    Text.send(sender, "&aAdded " + n + " watts to &f" + target.getName() + "&a!");
                }
                case "remove" -> {
                    if (args.length < 2) {
                        Text.send(sender, "&cYou need to specify an amount of watts to remove!");
                        return true;
                    }
                    Double n = parseNum(args[1]);
                    if (n == null) {
                        Text.send(sender, "&cAmount must be a valid number.");
                        return true;
                    }
                    double next = Math.max(0.0, Vars.getDouble("fluxcharge::" + uuid, 0.0) - n);
                    Vars.set("fluxcharge::" + uuid, next);
                    Vars.set("fluxchargepercent::" + uuid, next / 20000.0);
                    Text.send(sender, "&aRemoved " + n + " watts from &f" + target.getName() + "&a!");
                }
                case "set" -> {
                    if (args.length < 2) {
                        Text.send(sender, "&cYou need to specify an amount of watts to set!");
                        return true;
                    }
                    Double n = parseNum(args[1]);
                    if (n == null) {
                        Text.send(sender, "&cAmount must be a valid number.");
                        return true;
                    }
                    double clamped = Math.max(0.0, n);
                    Vars.set("fluxcharge::" + uuid, clamped);
                    Vars.set("fluxchargepercent::" + uuid, clamped / 20000.0);
                    Text.send(sender, "&aSet &f" + target.getName() + "&a's watts to " + clamped + "!");
                }
                default -> {
                    double pct = Vars.getDouble("fluxchargepercent::" + uuid, 0.0);
                    Text.send(sender, "&f\uD83D\uDD2E &e" + target.getName() + " &fnow has "
                            + wattDisplay(uuid) + " watts, up to " + Bliss.Format(pct) + "% charge.");
                }
            }
            return true;
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String label, String[] args) {
            if (args.length == 1) {
                String pfx = args[0].toLowerCase(Locale.ROOT);
                List<String> out = new ArrayList<>();
                for (String s : WATTS_TABS) {
                    if (s.startsWith(pfx)) {
                        out.add(s);
                    }
                }
                return out;
            }
            return List.of();
        }

        private static Double parseNum(String s) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
    }

    private static final class StartChargingCommand implements CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!(sender instanceof Player p)) {
                Text.send(sender, "&cOnly players can use /startcharging.");
                return true;
            }
            if (!hasFluxGem(p)) {
                Text.send(p, "&cYou need a Flux gem to charge!");
                return true;
            }
            String uuid = p.getUniqueId().toString();
            if (Vars.getDouble("fluxchargepercent::" + uuid, 0.0) > 0.0) {
                Text.send(p, "&aCharging started!");
                Vars.setTemp("-fluxCharging::" + uuid, true);
                Vars.setTemp("-fluxOvercharging::" + uuid, false);
            } else {
                Text.send(p, "&cYou don't have enough energy to charge!");
            }
            return true;
        }
    }

    private static final class MaxWattsCommand implements CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /maxwatts.");
                return true;
            }
            Player target = args.length >= 1
                    ? Bliss.resolveOnlinePlayer(args[0])
                    : (sender instanceof Player p ? p : null);
            if (target == null) {
                Text.send(sender, "&cUsage: /maxwatts [player]");
                return true;
            }
            String uuid = target.getUniqueId().toString();
            Vars.set("fluxcharge::" + uuid, 2000000.0);
            Vars.set("fluxchargepercent::" + uuid, 100.0);
            Text.send(sender, "&aSet &f" + target.getName() + "&a's Flux watts to max (&b2,000,000&a / 100%).");
            return true;
        }
    }

    private static final class ResetWattsCommand implements CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /resetwatts.");
                return true;
            }
            Player target = args.length >= 1
                    ? Bliss.resolveOnlinePlayer(args[0])
                    : (sender instanceof Player p ? p : null);
            if (target == null) {
                Text.send(sender, "&cUsage: /resetwatts [player]");
                return true;
            }
            String uuid = target.getUniqueId().toString();
            Vars.set("fluxcharge::" + uuid, 0.0);
            Vars.set("fluxchargepercent::" + uuid, 0.0);
            Text.send(sender, "&cReset &f" + target.getName() + "&c's Flux watts to 0.");
            return true;
        }
    }

    private static final class StopChargingCommand implements CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (sender instanceof Player p) {
                stopCharging(p);
                Text.send(p, "&eFlux charging stopped.");
            }
            return true;
        }
    }

    private static final class ResetChargeCommand implements CommandHandler {
        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!Bliss.isOpOrAdmin(sender)) {
                Text.send(sender, "&cOnly operators can use /reset-charge.");
                return true;
            }
            // Reset all stored kinetic entries + currently online players without
            // calling Bukkit.getOfflinePlayers() on the main thread.
            for (String childKey : Vars.childKeys("fluxKinetic::*")) {
                Vars.set("fluxKinetic::" + childKey, 0.0);
            }
            for (Player online : Bukkit.getOnlinePlayers()) {
                Vars.set("fluxKinetic::" + online.getUniqueId(), 0.0);
            }
            Text.send(sender, "&aReset Flux kinetic charge for all players.");
            return true;
        }
    }
}
