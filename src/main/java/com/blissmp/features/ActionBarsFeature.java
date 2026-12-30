package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.hooks.ActionBars;
import com.blissmp.hooks.ConfigTuning;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Conversion of {@code Main system/actionbars.sk} — the gem HUD pipeline:
 * change-detection with periodic resend, per-gem mode resolution, cooldown
 * rendering and per-player refresh loops. The resend uses a monotonic clock
 * rather than the source's non-advancing refresh-cycle variable.
 *
 * <p>{@code WealthAction} lives in {@code Gems/wealth.sk} and is registered
 * later via {@link #registerWealthAction}; until then it is a no-op.</p>
 */
public final class ActionBarsFeature implements Feature {

    /** Skript: {@code WealthAction} — registered by the wealth.sk conversion. */
    private static BiConsumer<Player, String> wealthAction = (player, itext) -> {
    };

    public static void registerWealthAction(BiConsumer<Player, String> impl) {
        wealthAction = impl != null ? impl : (player, itext) -> {
        };
    }

    private Listener listener;
    private final Map<UUID, BukkitTask> loops4 = new HashMap<>();
    private final Map<UUID, BukkitTask> loops40 = new HashMap<>();

    @Override
    public String name() {
        return "actionbars.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        listener = new BarListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        // functions.sk calls actionbarRefreshPlayer(p) after cooldown changes.
        ActionBars.registerRefresh(ActionBarsFeature::refreshPlayer);
        for (Player online : Bukkit.getOnlinePlayers()) {
            startLoops(online);
        }
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        for (BukkitTask task : loops4.values()) {
            task.cancel();
        }
        loops4.clear();
        for (BukkitTask task : loops40.values()) {
            task.cancel();
        }
        loops40.clear();
        ActionBars.registerRefresh(player -> {
        });
    }

    // ------------------------------------------------------------------
    // Small Skript-semantics helpers
    // ------------------------------------------------------------------

    /** Skript {@code is} for strings: case-insensitive, unset never equal. */
    private static boolean strIs(String a, String b) {
        return a != null && b != null && a.equalsIgnoreCase(b);
    }

    /** Skript {@code is not} for strings (unset == unset is "equal"). */
    private static boolean strIsNot(String a, String b) {
        if (a == null && b == null) {
            return false;
        }
        return !strIs(a, b);
    }

    /** Numeric equality for {@code is}/{@code is not} on possibly-unset values. */
    private static boolean numEq(Object a, Object b) {
        if (a == null && b == null) {
            return true;
        }
        if (a instanceof Number na && b instanceof Number nb) {
            return na.doubleValue() == nb.doubleValue();
        }
        return false;
    }

    private static boolean numIs(Object value, int expected) {
        return value instanceof Number n && n.intValue() == expected;
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static long nowMs() {
        return System.currentTimeMillis();
    }

    /** Skript's {@code hex code of rgb(r, g, b)} → RRGGBB, no leading #. */
    private static String hexCode(int r, int g, int b) {
        return String.format("%02x%02x%02x",
                clamp255(r), clamp255(g), clamp255(b));
    }

    private static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }

    // ------------------------------------------------------------------
    // actionbarSendIfChanged(p, message)
    // ------------------------------------------------------------------

    /** Skript: {@code actionbarSendIfChanged(p, message)}. */
    public static void sendIfChanged(Player p, String message) {
        if (p == null || !p.isOnline()) {
            return;
        }
        UUID uuid = p.getUniqueId();
        long now = System.nanoTime();
        String lastText = (String) Vars.getTemp("-ActionBarLastText::" + uuid);
        Object lastRaw = Vars.getTemp("-ActionBarLastSendNanos::" + uuid);
        Long lastSent = lastRaw instanceof Number n ? n.longValue() : null;
        Vars.setTemp("-ActionBarVisible::" + uuid, true);
        if (!ActionBarRefreshRules.shouldSend(lastText, message, lastSent, now)) return;
        Vars.setTemp("-ActionBarLastText::" + uuid, message);
        Vars.setTemp("-ActionBarLastSendNanos::" + uuid, now);
        p.sendActionBar(Text.parse(message));
    }

    // ------------------------------------------------------------------
    // Colour helpers
    // ------------------------------------------------------------------

    /** Skript: {@code ActionBarAuratusColor(remainingTicks, maximumTicks)}. */
    public static String auratusColor(double remainingTicks, double maximumTicks) {
        if (maximumTicks <= 0 || remainingTicks <= 0) {
            return "<##25FF55>";
        }
        if (remainingTicks > maximumTicks) {
            remainingTicks = maximumTicks;
        }
        double progress = (maximumTicks - remainingTicks) / maximumTicks;
        if (progress < 0) {
            progress = 0;
        }
        if (progress > 1) {
            progress = 1;
        }
        double smooth = progress * progress * progress
                * (progress * (progress * 6 - 15) + 10);
        int r = (int) Math.round(255 - (218 * smooth));
        int g = (int) Math.round(34 + (221 * smooth));
        int b = (int) Math.round(34 + (51 * smooth));
        return "<##" + hexCode(r, g, b) + ">";
    }

    /** Skript: {@code ActionBarAuratusCooldownColor(...)}. */
    public static String auratusCooldownColor(double remainingTicks,
                                              double maximumTicks) {
        if (maximumTicks <= 0 || remainingTicks <= 0) {
            return "<##25FF55>";
        }
        if (remainingTicks > maximumTicks) {
            remainingTicks = maximumTicks;
        }
        double elapsedTicks = maximumTicks - remainingTicks;
        if (elapsedTicks < 0) {
            elapsedTicks = 0;
        }
        double progress = elapsedTicks / maximumTicks;
        if (progress < 0) {
            progress = 0;
        }
        if (progress > 1) {
            progress = 1;
        }
        double smooth = progress * 0.90;
        if (smooth > 0.90) {
            smooth = 0.90;
        }
        int r = (int) Math.round(255 - (218 * smooth));
        int g = (int) Math.round(34 + (221 * smooth));
        int b = (int) Math.round(34 + (51 * smooth));
        return "<##" + hexCode(r, g, b) + ">";
    }

    /** Skript: {@code ActionBarHereticRechargeColor(...)}. */
    public static String hereticRechargeColor(double remainingTicks,
                                              double maximumTicks) {
        if (maximumTicks <= 0 || remainingTicks <= 0) {
            return "<##25FF55>";
        }
        if (remainingTicks > maximumTicks) {
            remainingTicks = maximumTicks;
        }
        double elapsedTicks = maximumTicks - remainingTicks;
        if (elapsedTicks < 0) {
            elapsedTicks = 0;
        }
        double cycle = Math.floor(elapsedTicks / 100);
        double phaseTicks = elapsedTicks - (cycle * 100);
        double progress = phaseTicks / 100;
        double smooth = progress * 0.92;
        if (smooth > 0.92) {
            smooth = 0.92;
        }
        int r = (int) Math.round(255 - (218 * smooth));
        int g = (int) Math.round(34 + (221 * smooth));
        int b = (int) Math.round(34 + (51 * smooth));
        return "<##" + hexCode(r, g, b) + ">";
    }

    /** Skript: {@code actionbarHereticCooldownColor(remainingSeconds, maximumSeconds)}. */
    public static String hereticCooldownColor(double remainingSeconds,
                                              double maximumSeconds) {
        return auratusColor(remainingSeconds * 20, maximumSeconds * 20);
    }

    // ------------------------------------------------------------------
    // Heretic timer machinery
    // ------------------------------------------------------------------

    /** Skript: {@code actionbarCooldownReset(p, key)}. */
    public static void cooldownReset(Player p, int key) {
        Vars.delete("MythicCooldownGradient::" + p.getUniqueId() + "::" + key + "::*");
    }

    /** Skript: {@code actionbarHereticSetDeadline(p, slot, seconds)}. */
    public static void hereticSetDeadline(Player p, int slot, double seconds) {
        long expiry = ((nowMs() / 1000L) + (long) seconds) * 1000L;
        Vars.setTemp("-ActionBarHereticExpiry::" + p.getUniqueId() + "::" + slot,
                expiry);
    }

    /** Skript: {@code actionbarHereticGetTicks(p, slot, seconds)}. */
    public static int hereticGetTicks(Player p, int slot, double seconds) {
        UUID id = p.getUniqueId();
        String expiryKey = "-ActionBarHereticExpiry::" + id + "::" + slot;
        String lastKey = "-ActionBarHereticLastSec::" + id + "::" + slot;
        String maxKey = "-ActionBarHereticMaxSec::" + id + "::" + slot;
        Object expiry = Vars.getTemp(expiryKey);
        Object last = Vars.getTemp(lastKey);

        if (seconds > 0) {
            if (last == null) {
                hereticSetDeadline(p, slot, seconds);
                Vars.setTemp(maxKey, seconds);
                expiry = Vars.getTemp(expiryKey);
            } else if (seconds > ((Number) last).doubleValue()) {
                hereticSetDeadline(p, slot, seconds);
                Vars.setTemp(maxKey, seconds);
                expiry = Vars.getTemp(expiryKey);
            }
            Vars.setTemp(lastKey, seconds);
        } else {
            if (expiry == null) {
                Vars.deleteTemp(lastKey);
                Vars.deleteTemp(maxKey);
                return 0;
            }
        }

        if (!(expiry instanceof Number number)) {
            return 0;
        }
        long ticks = (number.longValue() - nowMs()) / 50L;
        if (ticks <= 0) {
            Vars.deleteTemp(expiryKey);
            Vars.deleteTemp(lastKey);
            Vars.deleteTemp(maxKey);
            return 0;
        }
        return (int) ticks;
    }

    /** Skript: {@code actionbarHereticTimerText(p, slot, seconds, fallbackMaximum, rechargeColor)}. */
    public static String hereticTimerText(Player p, int slot, double seconds,
                                          double fallbackMaximum,
                                          boolean rechargeColor) {
        int ticks = hereticGetTicks(p, slot, seconds);
        if (ticks <= 0) {
            return "<##25FF55>Ready!";
        }
        Object maxObj = Vars.getTemp(
                "-ActionBarHereticMaxSec::" + p.getUniqueId() + "::" + slot);
        double maximum = maxObj instanceof Number n ? n.doubleValue()
                : fallbackMaximum;
        if (maximum <= 0) {
            maximum = seconds;
        }
        int shownSeconds = (int) Math.ceil(ticks / 20.0);
        if (shownSeconds < 1) {
            shownSeconds = 1;
        }
        int maxTicks = (int) (maximum * 20);
        if (maxTicks < 20) {
            maxTicks = 20;
        }
        String color = rechargeColor
                ? hereticRechargeColor(ticks, maxTicks)
                : auratusColor(ticks, maxTicks);
        if (shownSeconds >= 60) {
            int minutes = (int) Math.floor(shownSeconds / 60.0);
            int secondsPart = shownSeconds - (minutes * 60);
            if (secondsPart == 0) {
                return color + minutes + "m";
            }
            return color + minutes + "m " + secondsPart + "s";
        }
        return color + shownSeconds + "s";
    }

    /** Skript: {@code HereticAction(p)}. */
    public static void hereticAction(Player p) {
        UUID pUUID = p.getUniqueId();
        if (!Bliss.mythicIsGem(p.getInventory().getItemInMainHand(), "heretic")
                && !Bliss.mythicIsGem(p.getInventory().getItemInOffHand(), "heretic")) {
            return;
        }
        String name = p.getName();
        Object chargesObj = Vars.get("HereticCharges::" + name);
        int charges = chargesObj instanceof Number n ? n.intValue() : 2;

        String sawText;
        if (charges >= 2) {
            sawText = "<##25FF55>Ready!";
            Vars.deleteTemp("-ActionBarHereticExpiry::" + pUUID + "::1");
            Vars.deleteTemp("-ActionBarHereticLastSec::" + pUUID + "::1");
        } else {
            Object sawSecObj = Vars.get("HereticSec1." + name);
            double sawSec = sawSecObj instanceof Number n ? n.doubleValue() : 0;
            sawText = hereticTimerText(p, 1, sawSec, 15, true);
        }

        Object linkSecObj = Vars.get("HereticSec2." + name);
        Object linkMinObj = Vars.get("HereticMin2." + name);
        double linkSec = linkSecObj instanceof Number n ? n.doubleValue() : 0;
        double linkMin = linkMinObj instanceof Number n ? n.doubleValue() : 0;

        String linkText;
        String linkState = Vars.getString("HereticBloodLinkState::" + pUUID, null);
        if (strIs(linkState, "active")) {
            linkText = "&cActive...";
        } else if (strIs(linkState, "linked")) {
            linkText = "&4Blood linked";
        } else {
            double linkTotal = (linkMin * 60) + linkSec;
            if (linkTotal > 0) {
                linkText = hereticTimerText(p, 2, linkTotal, linkTotal, false);
            } else {
                linkText = "<##25FF55>Ready!";
            }
        }

        Object fountainSecObj = Vars.get("HereticSec3." + name);
        Object fountainMinObj = Vars.get("HereticMin3." + name);
        double fountainSec = fountainSecObj instanceof Number n ? n.doubleValue() : 0;
        double fountainMin = fountainMinObj instanceof Number n ? n.doubleValue() : 0;
        double fountainTotal = (fountainMin * 60) + fountainSec;

        String fountainText;
        if (fountainTotal > 0) {
            fountainText = hereticTimerText(p, 3, fountainTotal, fountainTotal, false);
        } else if (Vars.isSet("HereticFountainPreCooldown::" + name)) {
            double pre = Vars.getDouble("HereticFountainPreCooldown::" + name, 0);
            if (pre > 0) {
                fountainText = hereticTimerText(p, 4, pre, 5, false);
            } else {
                fountainText = "<##25FF55>Ready!";
            }
        } else {
            fountainText = "<##25FF55>Ready!";
        }

        Vars.setTemp("-ActionBarSent::" + pUUID, true);
        sendIfChanged(p, "󏿿󏿿󏿿󏿿󏿿󏿿󏿿󏿿" + String.valueOf(charges) + " " + sawText + " &f| &f" + fountainText + " &f &f" + linkText + "");
    }

    // ------------------------------------------------------------------
    // Per-gem action builders
    // ------------------------------------------------------------------

    /** Skript: {@code NemAstraAction(p)}. */
    public static void nemAstraAction(Player p) {
        UUID uuid = p.getUniqueId();
        if (!Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid))) {
            return;
        }
        String c;
        if (ConfigTuning.blocked("Drift::" + uuid)) {
            c = "<##C7C7C7>Disabled";
        } else if (Bliss.canUsePower("Drift::" + uuid)) {
            c = "<##8C29DE>Ready!";
        } else {
            int cs = Bliss.getCooldownSeconds("Drift::" + uuid);
            int cm = Bliss.getCooldownMinutes("Drift::" + uuid);
            c = null;
            if (cm > 0) {
                if (cs < 1) {
                    c = "<##C7C7C7>" + cm + "m";
                } else {
                    c = "<##C7C7C7>" + cm + "m " + cs + "s";
                }
            }
            if (cm < 1) {
                if (cs > 0) {
                    if (cs > 34) {
                        c = "<##C7C7C7>Active...";
                    }
                    if (cs < 35) {
                        c = "<##C7C7C7>" + cs + "s";
                    }
                }
            }
            if (c == null) {
                c = "<##8C29DE>Ready!";
            }
        }

        String fb = Bliss.getActionBarCooldown("Daggers::" + uuid);
        String cf = Bliss.getActionBarCooldown("Astral::" + uuid);
        fb = fb.replace("&a", "<##8C29DE>");
        cf = cf.replace("&a", "<##8C29DE>");
        fb = fb.replace("&b", "<##C7C7C7>");
        cf = cf.replace("&b", "<##C7C7C7>");
        fb = fb.replace("&c", "<##C7C7C7>");
        cf = cf.replace("&c", "<##C7C7C7>");

        if (Boolean.TRUE.equals(Vars.getTemp("-Daggers::" + uuid))) {
            fb = "<##C7C7C7>Active...";
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + uuid))) {
            cf = "<##C7C7C7>Active...";
        }
        if (Boolean.TRUE.equals(Vars.getTemp("-Unbounded::" + uuid))) {
            cf = "<##C7C7C7>Active...";
        }

        Vars.setTemp("-ActionBarSent::" + p.getUniqueId(), true);
        sendIfChanged(p, "&f\uD83D\uDD2A " + fb + "  <##A01FFF>\uD83D\uDD2E "
                + c + "  &f\uD83D\uDC7B " + cf);
    }

    /** Shared body of Astra/Fire's ready-vs-cooldown text. */
    private static String driftStyleText(String powerKey, int activeThreshold) {
        if (ConfigTuning.blocked(powerKey)) {
            return "&cDisabled";
        }
        String c;
        if (Bliss.canUsePower(powerKey)) {
            c = "&aReady!";
        } else {
            int cs = Bliss.getCooldownSeconds(powerKey);
            int cm = Bliss.getCooldownMinutes(powerKey);
            c = null;
            if (cm > 0) {
                if (cs < 1) {
                    c = "&b" + cm + "m";
                } else {
                    c = "&b" + cm + "m " + cs + "s";
                }
            }
            if (cm < 1) {
                if (cs > 0) {
                    if (cs > activeThreshold) {
                        c = "&cActive...";
                    }
                    if (cs < activeThreshold + 1) {
                        c = "&b" + cs + "s";
                    }
                }
            }
            if (c == null) {
                c = "&aReady!";
            }
        }
        return c;
    }

    /** Skript: {@code AstraAction(itext, p)}. */
    public static void astraAction(String itext, Player p) {
        UUID pUUID = p.getUniqueId();
        String c = driftStyleText("Drift::" + pUUID, 30);
        if (numIs(Vars.getTemp("-ActionBarTier::" + pUUID), 2)) {
            String fb = Bliss.getActionBarCooldown("Daggers::" + pUUID);
            String cf = Bliss.getActionBarCooldown("Astral::" + pUUID);
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "&f\uD83D\uDD2A " + fb + "  <##A01FFF>\uD83D\uDD2E "
                    + c + "  &f\uD83D\uDC7B " + cf);
        } else {
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "<##A01FFF>\uD83D\uDD3A " + c);
        }
    }

    /** Skript: {@code FireAction(itext, p)}. */
    public static void fireAction(String itext, Player p) {
        UUID pUUID = p.getUniqueId();
        String c = driftStyleText("Crisp::" + pUUID, 30);
        if (numIs(Vars.getTemp("-ActionBarTier::" + pUUID), 2)) {
            String fb = Bliss.getActionBarCooldown("Fireball::" + pUUID);
            String cf = Bliss.getActionBarCooldown("Campfire::" + pUUID);
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "&f\uD83E\uDDE8 " + fb + "  <##FE8120>\uD83D\uDD2E "
                    + c + "  &f\uD83E\uDD7E " + cf);
        } else {
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "<##FE8120>\uD83D\uDD3A " + c);
        }
    }

    /** Skript: {@code BindingVowFireAction(itext, p)}. */
    public static void bindingVowFireAction(String itext, Player p) {
        UUID pUUID = p.getUniqueId();
        String fb = Bliss.getActionBarCd("Fireball::" + pUUID);
        Vars.setTemp("-ActionBarSent::" + pUUID, true);
        sendIfChanged(p, "&f\uD83E\uDDE8 " + fb);
    }

    /** Skript: {@code LifeAction(itext, p)}. */
    public static void lifeAction(String itext, Player p) {
        UUID pUUID = p.getUniqueId();
        String v;
        if (ConfigTuning.blocked("Vitality::" + pUUID)) {
            v = "&cDisabled";
        } else if (Bliss.canUsePower("Vitality::" + pUUID)) {
            v = "&aReady!";
        } else {
            int vs = Bliss.getCooldownSeconds("Vitality::" + pUUID);
            int vm = Bliss.getCooldownMinutes("Vitality::" + pUUID);
            v = null;
            if (vm > 0) {
                if (vs < 1) {
                    v = "&b" + vm + "m";
                } else {
                    v = "&b" + vm + "m " + vs + "s";
                }
            }
            if (vm < 1) {
                if (vs > 0) {
                    if (vs > 30) {
                        v = "&cActive...";
                    } else {
                        v = "&b" + vs + "s";
                    }
                }
            }
            if (v == null) {
                v = "&aReady!";
            }
        }
        if (numIs(Vars.getTemp("-ActionBarTier::" + pUUID), 2)) {
            String lc = Bliss.getActionBarCooldown("LifeCircle::" + pUUID);
            String hp = Bliss.getActionBarCooldown("HeartPrecinct::" + pUUID);
            int hpM = Bliss.getCooldownMinutes("HeartPrecinct::" + pUUID);
            int hpS = Bliss.getCooldownSeconds("HeartPrecinct::" + pUUID);
            if (hpM == 0) {
                hp = "&b" + hpS + "s";
            } else {
                hp = "&b" + hpM + "m " + hpS + "s";
            }
            if (ConfigTuning.blocked("HeartPrecinct::" + pUUID)) {
                lc = "&cDisabled";
            } else if (!Bliss.isCooldownReady("HeartPrecinct::" + pUUID)) {
                lc = hp;
            }
            String hl = Bliss.getActionBarCooldown("HeartLock::" + pUUID);
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "&f\uD83D\uDC98 " + hl + "  <##FE04B4>\uD83D\uDD2E "
                    + v + "  &f\uD83D\uDC96 " + lc);
        } else {
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "<##FE04B4>\uD83D\uDD3A " + v);
        }
    }

    /** Skript: {@code actionbarStrengthBountyText(p)}. */
    public static String strengthBountyText(Player p) {
        UUID uuid = p.getUniqueId();
        String watched = (String) Vars.getTemp(
                "-StrengthBountyWatchedMessage::" + uuid);
        if (watched != null) {
            return watched;
        }
        String nearby = (String) Vars.getTemp(
                "-StrengthBountyNearbyMessage::" + uuid);
        if (nearby != null) {
            return nearby;
        }
        return "";
    }

    /** Skript: {@code StrengthAction(itext, p)}. */
    public static void strengthAction(String itext, Player p) {
        UUID pUUID = p.getUniqueId();
        String b = Bliss.getActionBarCooldown("Bounty::" + pUUID);
        if (Boolean.TRUE.equals(Vars.getTemp("-StrengthBountyActive::" + pUUID))) {
            b = "&cActive...";
        }
        if (numIs(Vars.getTemp("-ActionBarTier::" + pUUID), 2)) {
            String fr = Bliss.getActionBarCooldown("Frailer::" + pUUID);
            String cs = Bliss.getActionBarCooldown("ChadStrength::" + pUUID);
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "&f\uD83E\uDD3A " + fr + "  <##F10303>\uD83D\uDD2E "
                    + b + "  &f\u2694 " + cs);
        } else {
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "<##F10303>\uD83D\uDD3A " + b);
        }
    }

    /** Skript: {@code PuffAction(itext, p)}. */
    public static void puffAction(String itext, Player p) {
        UUID pUUID = p.getUniqueId();
        String d;
        if (ConfigTuning.blocked("DoubleJump::" + pUUID)) {
            d = "&cDisabled";
        } else if (Bliss.canUsePower("DoubleJump::" + pUUID)) {
            d = "&aReady!";
        } else {
            int ds = Bliss.getCooldownSeconds("DoubleJump::" + pUUID);
            int dm = Bliss.getCooldownMinutes("DoubleJump::" + pUUID);
            d = null;
            if (dm > 0) {
                if (ds < 1) {
                    d = "&b" + dm + "m";
                } else {
                    d = "&b" + dm + "m " + ds + "s";
                }
            }
            if (dm < 1) {
                if (ds > 0) {
                    if (ds > 5) {
                        d = "&cActive...";
                    }
                    if (ds < 6) {
                        d = "&b" + ds + "s";
                    }
                }
            }
            if (d == null) {
                d = "&aReady!";
            }
        }
        if (numIs(Vars.getTemp("-ActionBarTier::" + pUUID), 2)) {
            String bb = Bliss.getActionBarCooldown("BreezyBash::" + pUUID);
            String dash = Bliss.getActionBarCooldown("Dash::" + pUUID);
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "&f\u2601 " + bb + "  &f\uD83D\uDD2E " + d
                    + "  &f\u23EB " + dash);
        } else {
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "&f\uD83D\uDD3A " + d);
        }
    }

    /** Skript: {@code FluxAction(itext, p)}. */
    public static void fluxAction(String itext, Player p) {
        UUID pUUID = p.getUniqueId();
        String k;
        if (Bliss.canUsePower("KineticBurst::" + pUUID)) {
            k = Bliss.Format(Vars.get("damage::" + pUUID));
        } else {
            k = Bliss.getActionBarCooldown("KineticBurst::" + pUUID);
        }
        if (numIs(Vars.getTemp("-ActionBarTier::" + pUUID), 2)) {
            String eb = Bliss.getActionBarCooldown("EnergyBeam::" + pUUID);
            String kin = Bliss.getActionBarCooldown("KineticOverdrive::" + pUUID);
            String fluxKinetic = Bliss.Format(Vars.get("fluxKinetic::" + pUUID));
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "&f\u2604 " + eb + " <##5ED7FF>\uD83D\uDD2E &b" + k
                    + " <##5ED7FF>\uD83D\uDD2E &b" + fluxKinetic + " &f\uD83C\uDF00 "
                    + kin);
        } else {
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "<##5ED7FF>\uD83D\uDD3A " + k);
        }
    }

    /** Skript: {@code SpeedAction(itext, p)}. */
    public static void speedAction(String itext, Player p) {
        UUID pUUID = p.getUniqueId();
        String v;
        if (ConfigTuning.blocked("Thunder::" + pUUID)) {
            v = "&cDisabled";
        } else if (Bliss.canUsePower("Thunder::" + pUUID)) {
            v = "&aReady!";
        } else {
            int vs = Bliss.getCooldownSeconds("Thunder::" + pUUID);
            int vm = Bliss.getCooldownMinutes("Thunder::" + pUUID);
            v = null;
            if (vm > 0) {
                if (vs < 1) {
                    v = "&b" + vm + "m";
                } else {
                    v = "&b" + vm + "m " + vs + "s";
                }
            }
            if (vm < 1) {
                if (vs > 0) {
                    if (vs > 30) {
                        v = "&cActive...";
                    } else {
                        v = "&b" + vs + "s";
                    }
                }
            }
            if (v == null) {
                v = "&aReady!";
            }
        }
        if (numIs(Vars.getTemp("-ActionBarTier::" + pUUID), 2)) {
            String bl = Bliss.getActionBarCooldown("Blur::" + pUUID);
            Object cloudsObj = Vars.getTemp("-Clouds::" + pUUID);
            int clouds = cloudsObj instanceof Number n ? n.intValue() : 3;
            String pt;
            if (clouds >= 3) {
                pt = "&aReady!";
            } else {
                Object timeObj = Vars.getTemp("-CloudRecharge::" + pUUID);
                int time = timeObj instanceof Number n ? n.intValue() : 20;
                pt = "&b" + clouds + "/3 &b(" + time + "s)";
            }
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "&f\uD83C\uDFAF " + bl + "  <##E5EE2C>\uD83D\uDD2E "
                    + v + "  &f\uD83C\uDF29 " + pt);
        } else {
            Vars.setTemp("-ActionBarSent::" + pUUID, true);
            sendIfChanged(p, "<##E5EE2C>\uD83D\uDD3A " + v);
        }
    }

    // ------------------------------------------------------------------
    // Auratus machinery
    // ------------------------------------------------------------------

    /** Skript: {@code actionbarAuratusSetDeadline(p, slot, seconds)}. */
    public static void auratusSetDeadline(Player p, int slot, double seconds) {
        long expiry = ((nowMs() / 1000L) + (long) seconds) * 1000L;
        Vars.setTemp("-ActionBarAuratusExpiry::" + p.getUniqueId() + "::" + slot,
                expiry);
    }

    /** Skript: {@code actionbarAuratusGetTicks(p, slot, seconds)}. */
    public static int auratusGetTicks(Player p, int slot, double seconds) {
        String name = p.getName();
        Object expiryObj = Vars.get("AuratusExpiry" + slot + "." + name);
        if (expiryObj instanceof Number expiry) {
            long ticks = (expiry.longValue() - nowMs()) / 50L;
            if (ticks > 0) {
                return (int) ticks;
            }
            Vars.set("Auratus.cooldown" + slot + "::" + name, false);
            Vars.set("AuratusSec" + slot + "." + name, 0);
            Vars.delete("AuratusExpiry" + slot + "." + name);
            return 0;
        }
        if (Boolean.TRUE.equals(Vars.get("Auratus.cooldown" + slot + "::" + name))) {
            double sec = Vars.getDouble("AuratusSec" + slot + "." + name, 0);
            if (sec > 0) {
                long expiry = ((nowMs() / 1000L) + (long) sec) * 1000L;
                Vars.set("AuratusExpiry" + slot + "." + name, expiry);
                return (int) ((expiry - nowMs()) / 50L);
            }
        }
        return 0;
    }

    /** Skript: {@code AuratusAction(p)}. */
    public static void auratusAction(Player p) {
        ItemStack item = p.getInventory().getItemInMainHand();
        if (!isAuratusHudItem(item)) {
            item = p.getInventory().getItemInOffHand();
        }
        if (!isAuratusHudItem(item)) {
            return;
        }
        String name = p.getName();
        UUID uuid = p.getUniqueId();

        Object chargesObj = Vars.get("AuratusCharges::" + name);
        int c = chargesObj instanceof Number n ? n.intValue() : 2;
        boolean chainReady = c >= 2
                || !Boolean.TRUE.equals(Vars.get("Auratus.cooldown1::" + name));
        String chain;
        if (chainReady) {
            chain = c + " &aReady!";
            Vars.deleteTemp("-ActionBarAuratusExpiry::" + uuid + "::1");
            Vars.deleteTemp("-ActionBarAuratusLastSec::" + uuid + "::1");
        } else {
            Object secObj = Vars.get("AuratusSec1." + name);
            double sec = secObj instanceof Number n ? n.doubleValue() : 15;
            int ticks = auratusGetTicks(p, 1, sec);
            if (ticks <= 0) {
                chain = c + " &aReady!";
            } else {
                int shown = (int) Math.ceil(ticks / 20.0);
                Object maxObj = Vars.get("AuratusMax1." + name);
                double max = maxObj instanceof Number n ? n.doubleValue() : 15;
                if (max <= 0) {
                    max = 15;
                }
                chain = c + " " + auratusCooldownColor(ticks, max * 20) + shown + "s";
            }
        }

        Object skySecObj = Vars.get("AuratusSec3." + name);
        double skySec = skySecObj instanceof Number n ? n.doubleValue() : 0;
        String sky;
        if (!Boolean.TRUE.equals(Vars.get("Auratus.cooldown3::" + name))) {
            sky = "&aReady!";
            Vars.deleteTemp("-ActionBarAuratusExpiry::" + uuid + "::3");
            Vars.deleteTemp("-ActionBarAuratusLastSec::" + uuid + "::3");
        } else if (skySec <= 0) {
            sky = "&aReady!";
            Vars.deleteTemp("-ActionBarAuratusExpiry::" + uuid + "::3");
            Vars.deleteTemp("-ActionBarAuratusLastSec::" + uuid + "::3");
        } else {
            int skyTicks = auratusGetTicks(p, 3, skySec);
            if (skyTicks <= 0) {
                sky = "&aReady!";
            } else {
                int skySeconds = (int) Math.ceil(skyTicks / 20.0);
                Object skyMaxObj = Vars.get("AuratusMax3." + name);
                double skyMax = skyMaxObj instanceof Number n ? n.doubleValue() : 20;
                if (skyMax <= 0) {
                    skyMax = 20;
                }
                sky = auratusCooldownColor(skyTicks, skyMax * 20) + skySeconds + "s";
            }
        }

        String par;
        if (Boolean.TRUE.equals(Vars.getTemp("-AuratusParryActive::" + name))) {
            par = "<##7CFFB2>Parry";
        } else {
            Object parSecObj = Vars.get("AuratusSec2." + name);
            double parSec = parSecObj instanceof Number n ? n.doubleValue() : 0;
            if (!Boolean.TRUE.equals(Vars.get("Auratus.cooldown2::" + name))) {
                par = "&aReady!";
                Vars.deleteTemp("-ActionBarAuratusExpiry::" + uuid + "::2");
                Vars.deleteTemp("-ActionBarAuratusLastSec::" + uuid + "::2");
            } else if (parSec <= 0) {
                par = "&aReady!";
                Vars.deleteTemp("-ActionBarAuratusExpiry::" + uuid + "::2");
                Vars.deleteTemp("-ActionBarAuratusLastSec::" + uuid + "::2");
            } else {
                int parTicks = auratusGetTicks(p, 2, parSec);
                if (parTicks <= 0) {
                    par = "&aReady!";
                } else {
                    int parSeconds = (int) Math.ceil(parTicks / 20.0);
                    Object parMaxObj = Vars.get("AuratusMax2." + name);
                    double parMax = parMaxObj instanceof Number n ? n.doubleValue() : 7;
                    if (parMax <= 0) {
                        parMax = 7;
                    }
                    par = auratusCooldownColor(parTicks, parMax * 20) + parSeconds + "s";
                }
            }
        }

        Vars.setTemp("-ActionBarSent::" + p.getUniqueId(), true);
        sendIfChanged(p, "󏿿󏿿󏿿󏿿󏿿󏿿󏿿󏿿" + chain + "&f | " + sky + "&f  " + par + "");
    }

    // ------------------------------------------------------------------
    // Mode resolution & dispatch
    // ------------------------------------------------------------------

    /** Updated script checks model identity in addition to the legacy name fallback. */
    private static boolean isAuratusModel(ItemStack item) {
        if (item == null || (item.getType() != Material.COMMAND_BLOCK
                && item.getType() != Material.REPEATING_COMMAND_BLOCK)) return false;
        return AuratusHudRules.matchesModel(item.getType(), Bliss.getCustomModelData(item.getItemMeta()));
    }

    private static boolean isAuratusHudItem(ItemStack item) {
        return isAuratusModel(item) || Bliss.isAuratusGem(item);
    }

    /** Skript: {@code actionbarItemKey(i)}. */
    public static String itemKey(ItemStack i) {
        if (i == null || i.getType().isAir()) {
            return "air";
        }
        String type = i.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        String name = Bliss.itemName(i) == null ? "" : Text.plain(Bliss.itemName(i));
        if (Bliss.isGoldGem(i)) {
            String goldSelected = Bliss.goldGemField(i, "selected");
            return type + "|" + name + "|gold:" + goldSelected;
        }
        // Model changes can alter HUD eligibility even when type/name are unchanged.
        return type + "|" + name + "|auratus-model:" + isAuratusModel(i);
    }

    /** Skript: {@code actionbarGemType(i)}. */
    public static String gemType(ItemStack i) {
        if (i == null || i.getType().isAir()) {
            return "";
        }
        if (Bliss.isGoldGem(i)) {
            return Bliss.goldGemField(i, "selected");
        }
        if (Bliss.isGem(i)) {
            String gem = Bliss.getGem(i);
            if (!strIs(gem, "")) {
                return gem;
            }
        }
        return Bliss.getGem(i);
    }

    /** Skript: {@code actionbarResolveMode(p)}. */
    public static String resolveMode(Player p) {
        ItemStack h = p.getInventory().getItemInMainHand();
        ItemStack o = p.getInventory().getItemInOffHand();
        String heldGem = gemType(h);
        String offhandGem = gemType(o);

        if (isAuratusHudItem(h)) {
            return "auratus-held";
        }
        if (strIs(heldGem, "VowGem")) {
            return "vow-held";
        }
        if (strIs(heldGem, "speed")) {
            return "speed-held";
        }
        if (strIs(heldGem, "flux")) {
            return "flux-held";
        }
        if (strIs(heldGem, "wealth")) {
            return "wealth-held";
        }
        if (strIs(heldGem, "strength")) {
            return "strength-held";
        }
        if (strIs(heldGem, "life")) {
            return "life-held";
        }
        if (strIs(heldGem, "puff")) {
            return "puff-held";
        }
        if (strIs(heldGem, "fire")) {
            return "fire-held";
        }
        if (strIs(heldGem, "astra")) {
            return "astra-held";
        }
        if (strIs(Bliss.getMythical(h), "heretic")) {
            return "heretic-held";
        }

        if (isAuratusHudItem(o)) {
            return "auratus-offhand";
        }
        if (strIs(offhandGem, "VowGem")) {
            return "vow-offhand";
        }
        if (strIs(offhandGem, "speed")) {
            return "speed-offhand";
        }
        if (strIs(offhandGem, "flux")) {
            return "flux-offhand";
        }
        if (strIs(offhandGem, "wealth")) {
            return "wealth-offhand";
        }
        if (strIs(offhandGem, "strength")) {
            return "strength-offhand";
        }
        if (strIs(offhandGem, "life")) {
            return "life-offhand";
        }
        if (strIs(offhandGem, "puff")) {
            return "puff-offhand";
        }
        if (strIs(offhandGem, "fire")) {
            return "fire-offhand";
        }
        if (strIs(offhandGem, "astra")) {
            return "astra-offhand";
        }
        if (strIs(Bliss.getMythical(o), "heretic")) {
            return "heretic-offhand";
        }

        if (Boolean.TRUE.equals(Vars.get("AstraNemGem::" + p.getUniqueId()))) {
            return "nem-astra";
        }
        return "none";
    }

    /** Skript: {@code actionbarRunMode(p, mode)}. */
    public static void runMode(Player p, String mode) {
        UUID pUUID = p.getUniqueId();

        if (strIs(mode, "auratus-held")) {
            Integer energy = Bliss.getEnergy(p.getInventory().getItemInMainHand());
            if (energy != null && energy == 0) {
                Vars.setTemp("-ActionBarSent::" + pUUID, true);
                sendIfChanged(p, "&cBROKEN");
            } else {
                auratusAction(p);
            }
            return;
        }
        if (strIs(mode, "auratus-offhand")) {
            Integer energy = Bliss.getEnergy(p.getInventory().getItemInOffHand());
            if (energy != null && energy == 0) {
                Vars.setTemp("-ActionBarSent::" + pUUID, true);
                sendIfChanged(p, "&cBROKEN");
            } else {
                auratusAction(p);
            }
            return;
        }
        if (strIs(mode, "nem-astra")) {
            nemAstraAction(p);
            return;
        }
        if (strIs(mode, "heretic-held") || strIs(mode, "heretic-offhand")) {
            hereticAction(p);
            return;
        }
        if (strIs(mode, "astra-held")) {
            if (!Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + pUUID))) {
                astraAction("held", p);
            } else {
                Vars.setTemp("-ActionBarSent::" + pUUID, true);
                sendIfChanged(p, "&f\uD83E\uDDCA &bSPOOK  <##A01FFF>\uD83D\uDD2E  &f\uD83C\uDF1F&bTAG");
            }
            return;
        }
        if (strIs(mode, "astra-offhand")) {
            if (!Boolean.TRUE.equals(Vars.getTemp("-AstralProjection::" + pUUID))) {
                astraAction("offhand", p);
            } else {
                Vars.setTemp("-ActionBarSent::" + pUUID, true);
                sendIfChanged(p, "&f\uD83E\uDDCA &bSPOOK  <##A01FFF>\uD83D\uDD2E  &f\uD83C\uDF1F&bTAG");
            }
            return;
        }
        if (strIs(mode, "fire-held")) {
            fireAction("held", p);
            return;
        }
        if (strIs(mode, "fire-offhand")) {
            fireAction("offhand", p);
            return;
        }
        if (strIs(mode, "puff-held")) {
            puffAction("held", p);
            return;
        }
        if (strIs(mode, "puff-offhand")) {
            puffAction("offhand", p);
            return;
        }
        if (strIs(mode, "life-held")) {
            lifeAction("held", p);
            return;
        }
        if (strIs(mode, "life-offhand")) {
            lifeAction("offhand", p);
            return;
        }
        if (strIs(mode, "strength-held")) {
            strengthAction("held", p);
            return;
        }
        if (strIs(mode, "strength-offhand")) {
            strengthAction("offhand", p);
            return;
        }
        if (strIs(mode, "wealth-held")) {
            wealthAction.accept(p, "held");
            return;
        }
        if (strIs(mode, "wealth-offhand")) {
            wealthAction.accept(p, "offhand");
            return;
        }
        if (strIs(mode, "flux-held")) {
            fluxAction("held", p);
            return;
        }
        if (strIs(mode, "flux-offhand")) {
            fluxAction("offhand", p);
            return;
        }
        if (strIs(mode, "speed-held")) {
            speedAction("held", p);
            return;
        }
        if (strIs(mode, "speed-offhand")) {
            speedAction("offhand", p);
            return;
        }
        if (strIs(mode, "vow-held")) {
            bindingVowFireAction("held", p);
            return;
        }
        if (strIs(mode, "vow-offhand")) {
            bindingVowFireAction("offhand", p);
        }
    }

    // ------------------------------------------------------------------
    // Pipeline
    // ------------------------------------------------------------------

    /** Skript: {@code actionbarSyncBountyPlayer(p)}. */
    public static void syncBountyPlayer(Player p) {
        UUID uuid = p.getUniqueId();
        if (Vars.isTempSet("-StrengthBountyWatchedMessage::" + uuid)) {
            Vars.setTemp("-ActionBarBountyPlayers::" + uuid, p);
            Vars.setTemp("-ActionBarActivePlayers::" + uuid, p);
            return;
        }
        if (Vars.isTempSet("-StrengthBountyNearbyMessage::" + uuid)) {
            Vars.setTemp("-ActionBarBountyPlayers::" + uuid, p);
            Vars.setTemp("-ActionBarActivePlayers::" + uuid, p);
            return;
        }
        Vars.deleteTemp("-ActionBarBountyPlayers::" + uuid);
    }

    /** Skript: {@code actionbarUpdateMode(p)}. */
    public static void updateMode(Player p) {
        if (p == null || !p.isOnline()) {
            return;
        }
        UUID uuid = p.getUniqueId();
        String oldMode = (String) Vars.getTemp("-ActionBarMode::" + uuid);
        ItemStack held = p.getInventory().getItemInMainHand();
        ItemStack offhand = p.getInventory().getItemInOffHand();
        boolean nemState = Boolean.TRUE.equals(Vars.get("AstraNemGem::" + uuid));
        String signature = itemKey(held) + "~" + itemKey(offhand) + "~" + nemState;

        if (strIs(signature, (String) Vars.getTemp("-ActionBarSignature::" + uuid))) {
            if (oldMode != null) {
                Integer tier = null;
                if (oldMode.contains("-held")) {
                    tier = Bliss.getTier(held);
                } else if (oldMode.contains("-offhand")) {
                    tier = Bliss.getTier(offhand);
                }
                if (tier != null && !numEq(Vars.getTemp("-ActionBarTier::" + uuid), tier)) {
                    Vars.setTemp("-ActionBarTier::" + uuid, tier);
                    Vars.deleteTemp("-ActionBarLastText::" + uuid);
                }
            } else {
                if (Boolean.TRUE.equals(Vars.getTemp("-ActionBarVisible::" + uuid))) {
                    Vars.deleteTemp("-ActionBarVisible::" + uuid);
                    Vars.deleteTemp("-ActionBarLastText::" + uuid);
                    Vars.deleteTemp("-ActionBarLastSendNanos::" + uuid);
                }
                if (!Vars.isTempSet("-ActionBarBountyPlayers::" + uuid)) {
                    Vars.deleteTemp("-ActionBarActivePlayers::" + uuid);
                }
            }
            return;
        }

        Vars.setTemp("-ActionBarSignature::" + uuid, signature);
        Vars.deleteTemp("-ActionBarLastText::" + uuid);
        Vars.deleteTemp("-ActionBarLastSendNanos::" + uuid);
        String mode = resolveMode(p);

        if (strIs(mode, "none")) {
            Vars.deleteTemp("-ActionBarMode::" + uuid);
            Vars.deleteTemp("-ActionBarTier::" + uuid);
            Vars.deleteTemp("-ActionBarLastText::" + uuid);
            Vars.deleteTemp("-ActionBarSent::" + uuid);
            if (Vars.isTempSet("-StrengthBountyWatchedMessage::" + uuid)) {
                Vars.setTemp("-ActionBarActivePlayers::" + uuid, p);
            } else if (Vars.isTempSet("-StrengthBountyNearbyMessage::" + uuid)) {
                Vars.setTemp("-ActionBarActivePlayers::" + uuid, p);
            } else {
                Vars.deleteTemp("-ActionBarActivePlayers::" + uuid);
            }
            return;
        }

        Vars.setTemp("-ActionBarMode::" + uuid, mode);
        Vars.deleteTemp("-ActionBarTier::" + uuid);
        if (mode.contains("-held")) {
            Vars.setTemp("-ActionBarTier::" + uuid, Bliss.getTier(held));
        } else if (mode.contains("-offhand")) {
            Vars.setTemp("-ActionBarTier::" + uuid, Bliss.getTier(offhand));
        }

        if (strIsNot(oldMode, mode)) {
            Vars.deleteTemp("-ActionBarLastText::" + uuid);
            Vars.deleteTemp("-ActionBarSent::" + uuid);
        }
        Vars.setTemp("-ActionBarActivePlayers::" + uuid, p);
    }

    /** Skript: {@code actionbarRenderCached(p)}. */
    public static void renderCached(Player p) {
        if (p == null || !p.isOnline()) {
            return;
        }
        UUID uuid = p.getUniqueId();

        if (Vars.isTempSet("-ActionBarBountyPlayers::" + uuid)) {
            String bountyText = strengthBountyText(p);
            if (bountyText != null && !bountyText.isEmpty()) {
                Vars.setTemp("-ActionBarVisible::" + uuid, true);
                Vars.setTemp("-ActionBarLastText::" + uuid, bountyText);
                Vars.deleteTemp("-ActionBarLastSendNanos::" + uuid);
                Vars.deleteTemp("-AwakenedHudTime::" + uuid);
                Vars.deleteTemp("-AwakenedHudText::" + uuid);
                Vars.setTemp("-ActionBarSent::" + uuid, true);
                p.sendActionBar(Text.parse(bountyText));
                Vars.deleteTemp("-ActionBarSent::" + uuid);
                return;
            }
        }

        // Awakened Gold owns this slot while held; bounty and disabled states retain priority.
        if (!Bliss.isDisabled(p)) {
            String awakened = ActionBars.awakenedGoldText(p);
            if (awakened != null) {
                Vars.setTemp("-ActionBarVisible::" + uuid, true);
                // The ordinary HUD may have been displaced even if its text is unchanged.
                Vars.deleteTemp("-ActionBarLastText::" + uuid);
                Vars.deleteTemp("-ActionBarLastSendNanos::" + uuid);
                long now = nowMs();
                Object lastTime = Vars.getTemp("-AwakenedHudTime::" + uuid);
                Object lastText = Vars.getTemp("-AwakenedHudText::" + uuid);
                if (!awakened.equals(lastText) || !(lastTime instanceof Number n) || now - n.longValue() >= 500) {
                    p.sendActionBar(Text.parse(awakened));
                    Vars.setTemp("-AwakenedHudTime::" + uuid, now);
                    Vars.setTemp("-AwakenedHudText::" + uuid, awakened);
                }
                return;
            }
        }
        Vars.deleteTemp("-AwakenedHudTime::" + uuid);
        Vars.deleteTemp("-AwakenedHudText::" + uuid);
        String mode = (String) Vars.getTemp("-ActionBarMode::" + uuid);
        if (mode == null) {
            return;
        }

        ItemStack selectedItem = null;
        if (mode.contains("-held")) {
            selectedItem = p.getInventory().getItemInMainHand();
        } else if (mode.contains("-offhand")) {
            selectedItem = p.getInventory().getItemInOffHand();
        }

        String selectedGem = gemType(selectedItem);
        if (selectedGem != null) {
            if (selectedItem != null && !Bliss.isGoldGem(selectedItem)) {
                Integer selectedEnergy = Bliss.getEnergy(selectedItem);
                if (selectedEnergy != null && selectedEnergy == 0) {
                    Vars.setTemp("-ActionBarVisible::" + uuid, true);
                    Vars.setTemp("-ActionBarSent::" + uuid, true);
                    sendIfChanged(p, "&cBROKEN");
                    Vars.deleteTemp("-ActionBarSent::" + uuid);
                    return;
                }
            }
        }

        if (Bliss.isDisabled(p)) {
            Object disabledRaw = Vars.getTemp("-Disabled::" + uuid);
            String disabledText = disabledRaw == null ? "" : text(disabledRaw);
            String disabledBar = "&f&l\uD83D\uDD12 &8&lᴅɪsᴀʙʟᴇᴅ: &8&l" + disabledText;
            Vars.setTemp("-ActionBarVisible::" + uuid, true);
            Vars.setTemp("-ActionBarSent::" + uuid, true);
            sendIfChanged(p, disabledBar);
            Vars.deleteTemp("-ActionBarSent::" + uuid);
            return;
        }

        Vars.setTemp("-ActionBarVisible::" + uuid, true);
        Vars.deleteTemp("-ActionBarSent::" + uuid);
        runMode(p, mode);
        Vars.deleteTemp("-ActionBarSent::" + uuid);
    }

    /** Skript: {@code actionbarClearPlayer(p)}. */
    public static void clearPlayer(Player p) {
        UUID uuid = p.getUniqueId();
        Vars.deleteTemp("-ActionBarMode::" + uuid);
        Vars.deleteTemp("-ActionBarTier::" + uuid);
        Vars.deleteTemp("-AwakenedHudTime::" + uuid);
        Vars.deleteTemp("-AwakenedHudText::" + uuid);
        Vars.deleteTemp("-ActionBarLastText::" + uuid);
        Vars.deleteTemp("-ActionBarLastSendNanos::" + uuid);
        Vars.deleteTemp("-ActionBarSent::" + uuid);
        Vars.deleteTemp("-ActionBarSignature::" + uuid);
        Vars.deleteTemp("-ActionBarVisible::" + uuid);
        Vars.deleteTemp("-ActionBarRefreshQueued::" + uuid);
        Vars.deleteTemp("-ActionBarPendingRefresh::" + uuid);
        Vars.deleteTemp("-ActionBarBountyPlayers::" + uuid);
        Vars.deleteTemp("-ActionBarActivePlayers::" + uuid);
    }

    /** Skript: {@code actionbarQueueRefresh(p)}. */
    public static void queueRefresh(Player p) {
        if (p == null || !p.isOnline()) {
            return;
        }
        UUID uuid = p.getUniqueId();
        if (Boolean.TRUE.equals(Vars.getTemp("-ActionBarRefreshQueued::" + uuid))) {
            return;
        }
        Vars.setTemp("-ActionBarRefreshQueued::" + uuid, true);
        Vars.deleteTemp("-ActionBarSignature::" + uuid);
        Vars.setTemp("-ActionBarPendingRefresh::" + uuid, p);
    }

    /** Skript: {@code actionbarRefreshPlayer(p)}. */
    public static void refreshPlayer(Player p) {
        if (p == null || !p.isOnline()) {
            return;
        }
        syncBountyPlayer(p);
        updateMode(p);
        renderCached(p);
    }

    /** Skript: {@code actionbarCheckPlayer(p)}. */
    public static void checkPlayer(Player p) {
        UUID uuid = p.getUniqueId();
        if (Vars.isTempSet("-ActionBarPendingRefresh::" + uuid)) {
            Vars.deleteTemp("-ActionBarPendingRefresh::" + uuid);
            Vars.deleteTemp("-ActionBarRefreshQueued::" + uuid);
            if (p.isOnline()) {
                refreshPlayer(p);
            } else {
                clearPlayer(p);
            }
        }
        if (Vars.isTempSet("-ActionBarBountyPlayers::" + uuid)) {
            if (p.isOnline()) {
                renderCached(p);
            } else {
                clearPlayer(p);
            }
        }
    }

    /** Skript: {@code actionbarcheck2(p)}. */
    public static void check2(Player p) {
        UUID uuid = p.getUniqueId();
        if (!Vars.isTempSet("-ActionBarActivePlayers::" + uuid)) {
            return;
        }
        if (p.isOnline()) {
            String oldMode = (String) Vars.getTemp("-ActionBarMode::" + uuid);
            String oldSignature = (String) Vars.getTemp("-ActionBarSignature::" + uuid);
            Object oldTier = Vars.getTemp("-ActionBarTier::" + uuid);
            syncBountyPlayer(p);
            updateMode(p);
            boolean modeChanged = strIsNot(oldMode,
                            (String) Vars.getTemp("-ActionBarMode::" + uuid))
                    || strIsNot(oldSignature,
                            (String) Vars.getTemp("-ActionBarSignature::" + uuid))
                    || !numEq(oldTier, Vars.getTemp("-ActionBarTier::" + uuid));
            if (!Vars.isTempSet("-ActionBarBountyPlayers::" + uuid)) {
                if (modeChanged) {
                    renderCached(p);
                } else if (Vars.isTempSet("-ActionBarMode::" + uuid)) {
                    renderCached(p);
                } else {
                    Vars.deleteTemp("-ActionBarActivePlayers::" + uuid);
                }
            }
        } else {
            clearPlayer(p);
        }
    }

    // ------------------------------------------------------------------
    // Events & per-player loops
    // ------------------------------------------------------------------

    private final class BarListener implements Listener {

        @EventHandler(priority = EventPriority.MONITOR)
        public void onJoin(PlayerJoinEvent event) {
            queueRefresh(event.getPlayer());
            startLoops(event.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onQuit(PlayerQuitEvent event) {
            clearPlayer(event.getPlayer());
            stopLoops(event.getPlayer().getUniqueId());
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onHeldChange(PlayerItemHeldEvent event) {
            queueRefresh(event.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onSwapHands(PlayerSwapHandItemsEvent event) {
            queueRefresh(event.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onClick(InventoryClickEvent event) {
            if (event.getWhoClicked() instanceof Player player) {
                queueRefresh(player);
            }
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDrag(InventoryDragEvent event) {
            if (event.getWhoClicked() instanceof Player player) {
                queueRefresh(player);
            }
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onPickup(EntityPickupItemEvent event) {
            if (event.getEntity() instanceof Player player) {
                queueRefresh(player);
            }
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDrop(PlayerDropItemEvent event) {
            queueRefresh(event.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onClose(InventoryCloseEvent event) {
            if (event.getPlayer() instanceof Player player) {
                queueRefresh(player);
            }
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onRespawn(PlayerRespawnEvent event) {
            queueRefresh(event.getPlayer());
        }
    }

    private void startLoops(Player player) {
        UUID uuid = player.getUniqueId();
        stopLoops(uuid);

        // on join: while player is online — the 4-tick pipeline
        loops4.put(uuid, Bukkit.getScheduler().runTaskTimer(
                BlissMP.getInstance(), () -> {
                    Player online = Bukkit.getPlayer(uuid);
                    if (online == null || !online.isOnline()) {
                        BukkitTask self = loops4.remove(uuid);
                        if (self != null) {
                            self.cancel();
                        }
                        return;
                    }
                    // Single consolidated refresh per 4 ticks (eliminates 5x redundant
                    // updateMode / syncBountyPlayer / renderCached invocations).
                    Vars.deleteTemp("-ActionBarPendingRefresh::" + uuid);
                    Vars.deleteTemp("-ActionBarRefreshQueued::" + uuid);
                    refreshPlayer(online);
                }, 0L, 4L));

        // on join: while player is online — the 40-tick change detection
        loops40.put(uuid, Bukkit.getScheduler().runTaskTimer(
                BlissMP.getInstance(), () -> {
                    Player online = Bukkit.getPlayer(uuid);
                    if (online == null || !online.isOnline()) {
                        BukkitTask self = loops40.remove(uuid);
                        if (self != null) {
                            self.cancel();
                        }
                        return;
                    }
                    UUID id = online.getUniqueId();
                    String oldMode = (String) Vars.getTemp("-ActionBarMode::" + id);
                    String oldSignature =
                            (String) Vars.getTemp("-ActionBarSignature::" + id);
                    Object oldTier = Vars.getTemp("-ActionBarTier::" + id);
                    syncBountyPlayer(online);
                    updateMode(online);
                    if (strIsNot(oldMode,
                            (String) Vars.getTemp("-ActionBarMode::" + id))) {
                        if (!Vars.isTempSet("-ActionBarBountyPlayers::" + id)) {
                            renderCached(online);
                        }
                    } else if (strIsNot(oldSignature,
                            (String) Vars.getTemp("-ActionBarSignature::" + id))) {
                        if (!Vars.isTempSet("-ActionBarBountyPlayers::" + id)) {
                            renderCached(online);
                        }
                    } else if (!numEq(oldTier,
                            Vars.getTemp("-ActionBarTier::" + id))) {
                        if (!Vars.isTempSet("-ActionBarBountyPlayers::" + id)) {
                            renderCached(online);
                        }
                    }
                }, 0L, 40L));
    }

    private void stopLoops(UUID uuid) {
        BukkitTask task = loops4.remove(uuid);
        if (task != null) {
            task.cancel();
        }
        task = loops40.remove(uuid);
        if (task != null) {
            task.cancel();
        }
    }

    // ------------------------------------------------------------------
    // Message templates (extracted byte-exact from actionbars.sk)
    // ------------------------------------------------------------------

}
