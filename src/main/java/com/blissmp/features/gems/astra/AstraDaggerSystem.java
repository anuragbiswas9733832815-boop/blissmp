package com.blissmp.features.gems.astra;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.features.events.AdvancementsFeature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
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
 * (CMD 230) via the Paper projectile item API, tracks it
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
    private BlissMP plugin;
    private boolean sweepFailureLogged;

    @Override
    public String name() {
        return "Gems/astra.sk (dagger projectile subsystem)";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        sweepFailureLogged = false;
        listener = new DaggerListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        // every 2 ticks — lifetime sweep of the tracked projectiles
        sweep = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            List<Object> snapshot = Vars.getTempList("-AstraDaggerProjectiles::*");
            if (snapshot == null || snapshot.isEmpty()) {
                return;
            }
            AstraDaggerBatch.forEach(new ArrayList<>(snapshot), entry -> {
                if (!(entry instanceof Entity projectile)) {
                    List<Object> list = Vars.getTempList("-AstraDaggerProjectiles::*");
                    if (list != null) {
                        list.remove(entry);
                        Vars.setTemp("-AstraDaggerProjectiles::*", list);
                    }
                    return;
                }
                if (projectile.isDead() || !projectile.isValid()) {
                    clearProjectile(projectile);
                    return;
                }
                UUID uuid = projectile.getUniqueId();
                Object spawnedAt = Vars.getTemp("-AstraDaggerSpawnedAt::" + uuid);
                if (!(spawnedAt instanceof Long since)
                        || System.currentTimeMillis() - since > 18_000L) {
                    clearProjectile(projectile);
                }
            }, ex -> {
                if (!sweepFailureLogged) {
                    sweepFailureLogged = true;
                    plugin.getLogger().warning("Astra dagger sweep entry failed (further sweep warnings suppressed): " + ex);
                }
            });
        }, 2L, 2L);
    }

    @Override
    public void disable() {
        if (sweep != null) {
            sweep.cancel();
            sweep = null;
        }
        List<Object> snapshot = Vars.getTempList("-AstraDaggerProjectiles::*");
        if (snapshot != null) {
            AstraDaggerBatch.forEach(new ArrayList<>(snapshot), entry -> {
                if (entry instanceof Entity projectile) clearProjectile(projectile);
            }, ex -> {
                if (plugin != null) plugin.getLogger().warning("Astra dagger disable cleanup failed: " + ex);
            });
        }
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        plugin = null;
    }

    // ------------------------------------------------------------------
    // launch / clear
    // ------------------------------------------------------------------

    /** Skript {@code astraLaunchDagger(p)}. Failed setup consumes the already-fired shot. */
    public static void launchDagger(Player p) {
        List<Object> tracked = Vars.getTempList("-AstraDaggerProjectiles::*");
        if (!AstraDaggerLaunchRules.hasCapacity(tracked == null ? 0 : tracked.size())) {
            try { Text.send(p, "&cToo many dagger projectiles are active; this shot was spent."); }
            catch (RuntimeException ignored) { }
            return;
        }
        Snowball projectile = null;
        try {
            projectile = p.launchProjectile(Snowball.class);
            if (projectile == null) return;
            projectile.setGravity(false);
            projectile.setPersistent(false);
            projectile.setItem(daggerItem());
            if (!projectile.addScoreboardTag(TAG)) {
                throw new IllegalStateException("dagger tag was not added");
            }

            Location eye = p.getEyeLocation();
            org.bukkit.util.Vector direction = eye.getDirection().normalize();
            org.bukkit.util.Vector left = new org.bukkit.util.Vector(
                    direction.getZ(), 0, -direction.getX());
            if (left.length() > 0) left = left.normalize();
            Location spawnLoc = eye.clone()
                    .add(direction.clone().multiply(0.1))
                    .add(left.clone().multiply(0.2));
            if (!projectile.teleport(spawnLoc) || !projectile.isValid() || projectile.isDead()) {
                throw new IllegalStateException("dagger spawn position was not confirmed");
            }
            projectile.setVelocity(direction.multiply(2.5));
            projectile.setShooter(p);

            UUID uuid = projectile.getUniqueId();
            Vars.setTemp("-AstraDaggerShooter::" + uuid, p);
            Vars.setTemp("-AstraDaggerSpawnedAt::" + uuid, System.currentTimeMillis());
            Vars.deleteTemp("-AstraDaggerHit::" + uuid);
            List<Object> list = Vars.getTempList("-AstraDaggerProjectiles::*");
            if (list == null) list = new ArrayList<>();
            list.add(projectile);
            Vars.setTemp("-AstraDaggerProjectiles::*", list);
        } catch (RuntimeException ex) {
            BlissMP.getInstance().getLogger().warning("Astra dagger launch failed for "
                    + p.getUniqueId() + ": " + ex);
            if (projectile != null) {
                try { clearProjectile(projectile); }
                catch (RuntimeException cleanup) {
                    BlissMP.getInstance().getLogger().warning("Astra dagger cleanup failed: " + cleanup);
                    try { projectile.remove(); } catch (RuntimeException ignored) { }
                }
            }
        }
    }

    private static ItemStack daggerItem() {
        ItemStack item = new ItemStack(Material.NAUTILUS_SHELL);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            com.blissmp.utils.Bliss.setCustomModelData(meta, 230);
            meta.setEnchantmentGlintOverride(true); // `with enchantment glint`
            item.setItemMeta(meta);
        }
        return item;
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
            living.damage(5.0); // Skript damage by 2.5 hearts = 5.0 HP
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
            }
            // Vars normalizes case, so this is the same shared timer as -Disabled.
            String disabled = "-Disabled::" + target.getUniqueId();
            if (AstraDaggerHitRules.mayApplyDisable(Vars.getTemp(disabled))) {
                Vars.setTemp(disabled, 10);
            }
            if (target instanceof Player) {
                AdvancementsFeature.addProgress(shooter, "bliss/dagger", 1);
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
            org.bukkit.World collisionWorld = raw.getWorld();
            Bukkit.getScheduler().runTaskLater(BlissMP.getInstance(), () -> {
                Vars.deleteTemp("-AstraDaggerProcessing::" + uuid);
                boolean sameWorld = raw.getWorld().equals(collisionWorld)
                        && shooterFinal.getWorld().equals(collisionWorld)
                        && target.getWorld().equals(collisionWorld);
                if (!AstraDaggerHitRules.eligible(raw.isValid() && !raw.isDead(),
                        raw.getScoreboardTags().contains(TAG), shooterFinal.isOnline(),
                        !shooterFinal.isDead(), target.isValid(), !target.isDead(), sameWorld)) {
                    clearProjectile(raw);
                    return;
                }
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
                    message = "&k??? &fwas pierced by " + shooterName;
                } else {
                    message = "&k??? &fwas pierced by &k???";
                }
                if (event instanceof org.bukkit.event.entity.PlayerDeathEvent pd) {
                    pd.deathMessage(Text.parse(message));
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
