package com.blissmp.features.gems.astra;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The phantom-dagger projectile subsystem shared by {@code Gems/astra.sk} and
 * {@code Gems/NemAstra.sk} (conversion of {@code astraLaunchDagger},
 * {@code astraClearDaggerProjectile}, {@code astraDaggerDealDamage},
 * {@code astraDaggerHit}, the every-2-ticks lifetime sweep, the projectile
 * hit/collide listeners, the dagger death messages and the join reset of
 * {@code {-daggercooldown}}).
 *
 * <p>Launches a gravity-free snowball rendered as a glinting nautilus shell
 * (CMD 230) through a one-tick NMS {@code setItem} bridge (falls back to the
 * plain snowball with a one-time warning if the NMS lookup fails), tracks it
 * in {@code {-AstraDaggerProjectiles::*}}, damages the first living hit
 * target through {@link Bliss#tDamage} and applies the dagger disable flags.
 * {@code /daggercooldown} itself belongs to {@code astra.sk} and is
 * registered when that file is converted.</p>
 */
public final class AstraDaggerSystem implements Feature {

    static final String TAG = "astra_phantom_dagger";
    private static final String[] TEMP_PREFIXES = {
            "-AstraDaggerProjectiles::", "-AstraDaggerShooter::",
            "-AstraDaggerSpawnedAt::", "-AstraDaggerHit::",
            "-AstraDaggerProcessing::"};

    private Listener listener;
    private BukkitTask sweep;

    @Override
    public String name() {
        return "Gems/astra.sk (dagger projectile subsystem)";
    }

    @Override
    public void enable(BlissMP plugin) {
        listener = new DaggerListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        // every 2 ticks — lifetime sweep of the tracked projectiles
        sweep = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            List<Object> snapshot = Vars.getTempList("-AstraDaggerProjectiles::*");
            if (snapshot == null || snapshot.isEmpty()) {
                return;
            }
            for (Object entry : new ArrayList<>(snapshot)) {
                if (!(entry instanceof Entity projectile)) {
                    List<Object> list = Vars.getTempList("-AstraDaggerProjectiles::*");
                    if (list != null) {
                        list.remove(entry);
                        Vars.setTemp("-AstraDaggerProjectiles::*", list);
                    }
                    continue;
                }
                if (projectile.isDead() || !projectile.isValid()) {
                    clearProjectile(projectile);
                    continue;
                }
                UUID uuid = projectile.getUniqueId();
                Object spawnedAt = Vars.getTemp("-AstraDaggerSpawnedAt::" + uuid);
                if (!(spawnedAt instanceof Long since)
                        || System.currentTimeMillis() - since > 18_000L) {
                    clearProjectile(projectile);
                }
            }
        }, 2L, 2L);
    }

    @Override
    public void disable() {
        if (sweep != null) {
            sweep.cancel();
            sweep = null;
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    // ------------------------------------------------------------------
    // launch / clear
    // ------------------------------------------------------------------

    /** Skript {@code astraLaunchDagger(p)}. */
    public static void launchDagger(Player p) {
        Snowball projectile = p.launchProjectile(Snowball.class);
        if (projectile == null) {
            return;
        }
        projectile.setGravity(false);
        ItemStack daggerItem = daggerItem();
        applyNmsItem(projectile, daggerItem);
        projectile.addScoreboardTag(TAG);

        Location eye = p.getEyeLocation();
        org.bukkit.util.Vector direction = eye.getDirection().normalize();
        double negX = -direction.getX();
        org.bukkit.util.Vector left = new org.bukkit.util.Vector(
                direction.getZ(), 0, negX);
        if (left.length() > 0) {
            left = left.normalize();
        }
        Location spawnLoc = eye.clone()
                .add(direction.clone().multiply(0.1))
                .add(left.clone().multiply(0.2));
        projectile.teleport(spawnLoc);
        projectile.setVelocity(direction.multiply(2.5));
        projectile.setShooter(p);

        UUID uuid = projectile.getUniqueId();
        Vars.setTemp("-AstraDaggerShooter::" + uuid, p);
        Vars.setTemp("-AstraDaggerSpawnedAt::" + uuid,
                System.currentTimeMillis());
        Vars.deleteTemp("-AstraDaggerHit::" + uuid);
        List<Object> list = Vars.getTempList("-AstraDaggerProjectiles::*");
        if (list == null) {
            list = new ArrayList<>();
        }
        list.add(projectile);
        Vars.setTemp("-AstraDaggerProjectiles::*", list);
    }

    private static ItemStack daggerItem() {
        ItemStack item = new ItemStack(Material.NAUTILUS_SHELL);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setCustomModelData(230);
            meta.setEnchantmentGlintOverride(true); // `with enchantment glint`
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * Skript {@code CraftItemStack.asNMSCopy + getHandle().setItem} — renders
     * the snowball as the dagger item. Reflective (no NMS compile dep); on
     * failure the plain snowball is kept and a warning logged once.
     */
    private static boolean nmsWarned;

    private static void applyNmsItem(Snowball projectile, ItemStack item) {
        try {
            Class<?> craftStack = Class.forName(
                    "org.bukkit.craftbukkit.inventory.CraftItemStack");
            Method asNMSCopy = craftStack.getMethod("asNMSCopy",
                    org.bukkit.inventory.ItemStack.class);
            Object nmsStack = asNMSCopy.invoke(null, item);
            Method getHandle = projectile.getClass().getMethod("getHandle");
            Object handle = getHandle.invoke(projectile);
            for (Method m : handle.getClass().getMethods()) {
                if (m.getName().equals("setItem") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0].isInstance(nmsStack)) {
                    m.invoke(handle, nmsStack);
                    return;
                }
            }
            throw new NoSuchMethodException("setItem");
        } catch (ReflectiveOperationException ex) {
            if (!nmsWarned) {
                nmsWarned = true;
                Bukkit.getLogger().warning("[BlissMP] NMS dagger item bridge "
                        + "unavailable (" + ex + "); phantom daggers render "
                        + "as snowballs.");
            }
        }
    }

    /** Skript {@code astraClearDaggerProjectile(projectile)}. */
    public static void clearProjectile(Entity projectile) {
        UUID uuid = projectile.getUniqueId();
        projectile.removeScoreboardTag(TAG);
        projectile.remove();
        List<Object> list = Vars.getTempList("-AstraDaggerProjectiles::*");
        if (list != null) {
            list.remove(projectile);
            Vars.setTemp("-AstraDaggerProjectiles::*", list);
        }
        Vars.deleteTemp("-AstraDaggerShooter::" + uuid);
        Vars.deleteTemp("-AstraDaggerSpawnedAt::" + uuid);
        Vars.deleteTemp("-AstraDaggerHit::" + uuid);
        Vars.deleteTemp("-AstraDaggerProcessing::" + uuid);
    }

    private static boolean isPhantomDaggerDisplay(Entity target) {
        return target instanceof org.bukkit.entity.ArmorStand
                && target.getScoreboardTags().contains("astra_phantom_dagger_display");
    }

    // ------------------------------------------------------------------
    // damage / hit
    // ------------------------------------------------------------------

    /** Skript {@code astraDaggerDealDamage(shooter, target)}. */
    private static boolean dealDamage(Player shooter, Entity target) {
        if (!(target instanceof LivingEntity living)) {
            return false;
        }
        if (target.equals(shooter)) {
            return false;
        }
        if (target.isDead()) {
            return false;
        }
        UUID targetUuid = target.getUniqueId();
        double beforeHealth = living.getHealth();
        Vars.setTemp("-AstraDaggerDamage::" + shooter.getUniqueId(), true);
        Vars.setTemp("-AstraDaggerDeathShooter::" + targetUuid, shooter);
        Vars.setTemp("-AstraDaggerDeathTarget::" + targetUuid, true);
        Vars.setTemp("-AstraDaggerForceDeath::" + targetUuid, true);
        living.setNoDamageTicks(0);
        Bliss.tDamage(shooter, target, 2.5, "disable", 60);
        living.setNoDamageTicks(0);
        if (!target.isDead() && living.getHealth() >= beforeHealth) {
            living.setNoDamageTicks(0);
            living.damage(2.5);
            living.setNoDamageTicks(0);
        }
        if (living.getHealth() > 0) {
            Vars.deleteTemp("-AstraDaggerDeathShooter::" + targetUuid);
            Vars.deleteTemp("-AstraDaggerDeathTarget::" + targetUuid);
            Vars.deleteTemp("-AstraDaggerForceDeath::" + targetUuid);
        }
        Vars.deleteTemp("-AstraDaggerDamage::" + shooter.getUniqueId());
        return true;
    }

    /** Skript {@code astraDaggerHit(shooter, projectile, target)}. */
    private static boolean daggerHit(Player shooter, Entity projectile,
                                     Entity target) {
        UUID projectileUuid = projectile.getUniqueId();
        if (Boolean.TRUE.equals(
                Vars.getTemp("-AstraDaggerHit::" + projectileUuid))) {
            return false;
        }
        if (!(target instanceof LivingEntity)) {
            clearProjectile(projectile);
            return false;
        }
        if (target.equals(shooter)) {
            clearProjectile(projectile);
            return false;
        }
        if (isPhantomDaggerDisplay(target)) {
            clearProjectile(projectile);
            return false;
        }
        if (target instanceof Player player
                && Bliss.isTrusted(shooter, player)) {
            clearProjectile(projectile);
            return false;
        }
        Vars.setTemp("-AstraDaggerHit::" + projectileUuid, true);
        if (dealDamage(shooter, target)) {
            clearProjectile(projectile);
            if (target instanceof Player player) {
                Vars.setTemp("-beingDaggered::" + player.getUniqueId(), true);
                Vars.setTemp("-Daggering::" + player.getUniqueId(), player);
                // faithful lowercase key: written, never read (as in Skript)
                Vars.setTemp("-disabled::" + player.getUniqueId(), 10);
                AdvancementsFeature.addProgress(shooter, "bliss/dagger", 1);
            } else {
                Vars.setTemp("-disabled::" + target.getUniqueId(), 10);
            }
            return true;
        }
        clearProjectile(projectile);
        return false;
    }

    // ------------------------------------------------------------------
    // listeners
    // ------------------------------------------------------------------

    private final class DaggerListener implements Listener {

        @EventHandler
        public void onCollide(ProjectileHitEvent event) {
            if (event.getHitEntity() == null) {
                return; // handled by onHit (block hits)
            }
            Projectile raw = event.getEntity();
            if (!raw.getScoreboardTags().contains(TAG)) {
                return;
            }
            UUID uuid = raw.getUniqueId();
            if (Boolean.TRUE.equals(Vars.getTemp("-AstraDaggerHit::" + uuid))) {
                event.setCancelled(true);
                return;
            }
            if (Boolean.TRUE.equals(
                    Vars.getTemp("-AstraDaggerProcessing::" + uuid))) {
                event.setCancelled(true);
                return;
            }
            Entity target = event.getHitEntity();
            if (target == null) {
                return;
            }
            if (isPhantomDaggerDisplay(target)) {
                event.setCancelled(true);
                return;
            }
            Object stored = Vars.getTemp("-AstraDaggerShooter::" + uuid);
            Player shooter = stored instanceof Player p ? p : null;
            if (shooter == null && raw.getShooter() instanceof Player sp) {
                shooter = sp;
            }
            if (shooter == null) {
                event.setCancelled(true);
                Vars.setTemp("-AstraDaggerProcessing::" + uuid, true);
                Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                    clearProjectile(raw);
                    Vars.deleteTemp("-AstraDaggerProcessing::" + uuid);
                }, 1L);
                return;
            }
            if (target.equals(shooter)) {
                event.setCancelled(true);
                return;
            }
            if (!(target instanceof LivingEntity)) {
                event.setCancelled(true);
                return;
            }
            event.setCancelled(true);
            Vars.setTemp("-AstraDaggerProcessing::" + uuid, true);
            final Player shooterFinal = shooter;
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                Vars.deleteTemp("-AstraDaggerProcessing::" + uuid);
                daggerHit(shooterFinal, raw, target);
            }, 1L);
        }

        @EventHandler
        public void onHit(ProjectileHitEvent event) {
            if (event.getHitBlock() == null) {
                return; // entity hits handled by onCollide
            }
            Projectile raw = event.getEntity();
            if (!raw.getScoreboardTags().contains(TAG)) {
                return;
            }
            UUID uuid = raw.getUniqueId();
            if (Boolean.TRUE.equals(
                    Vars.getTemp("-AstraDaggerProcessing::" + uuid))) {
                return;
            }
            Vars.setTemp("-AstraDaggerProcessing::" + uuid, true);
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                clearProjectile(raw);
                Vars.deleteTemp("-AstraDaggerProcessing::" + uuid);
            }, 1L);
        }

        @EventHandler
        public void onDeath(EntityDeathEvent event) {
            UUID victimUuid = event.getEntity().getUniqueId();
            Object shooterObj =
                    Vars.getTemp("-AstraDaggerDeathShooter::" + victimUuid);
            if (shooterObj == null) {
                return;
            }
            boolean daggerDeath = shooterObj.equals(event.getEntity().getKiller());
            if (Boolean.TRUE.equals(
                    Vars.getTemp("-AstraDaggerForceDeath::" + victimUuid))) {
                daggerDeath = true;
            }
            if (daggerDeath && event.getEntity() instanceof Player victim) {
                String victimName = displayName(victim);
                String shooterName = shooterObj instanceof Player s
                        ? displayName(s) : null;
                boolean victimHidden = victim.isInvisible();
                boolean shooterHidden = shooterObj instanceof Player s
                        && s.isInvisible();
                String message;
                if (!victimHidden && !shooterHidden) {
                    message = victimName + " was pierced by " + shooterName;
                } else if (!victimHidden) {
                    message = victimName + " was pierced by &k???";
                } else if (!shooterHidden) {
                    message = "&k??? was pierced by " + victimName;
                } else {
                    message = "&k??? was pierced by &k???";
                }
                if (event instanceof org.bukkit.event.entity.PlayerDeathEvent pd) {
                    pd.deathMessage(net.kyori.adventure.text.serializer.legacy
                            .LegacyComponentSerializer.legacySection()
                            .deserialize(message.replace('&', '§')));
                }
            }
            Vars.deleteTemp("-AstraDaggerDeathShooter::" + victimUuid);
            Vars.deleteTemp("-AstraDaggerDeathTarget::" + victimUuid);
            Vars.deleteTemp("-AstraDaggerForceDeath::" + victimUuid);
        }

        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Vars.setTemp("-daggercooldown::"
                    + event.getPlayer().getUniqueId(), false);
        }

        private String displayName(Entity entity) {
            String name = entity.getName();
            return name != null && !name.isEmpty()
                    ? name : entity.getType().name();
        }
    }
}
