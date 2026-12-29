package com.blissmp.features.vows;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.commands.CommandManager;
import com.blissmp.features.BlissGemOps;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import com.blissmp.utils.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Trade Vow from updated/Binding Vows/-tradevow.sk. */
public final class TradeVowFeature implements Feature, Listener, CommandManager.CommandHandler {
    private static final long RISK_WINDOW = 180_000L;
    private static final long BREAK_DURATION = 300_000L;
    private static final List<String> GEMS = List.of("strength", "fire", "speed", "wealth", "flux", "astra", "puff", "life");
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, ArrayDeque<Long>> attempts = new HashMap<>();
    private BlissMP plugin;
    private BukkitTask restoreTask;

    private static final class Session {
        final int slot;
        final ItemStack original;
        BukkitTask task;
        int frame;
        Session(int slot, ItemStack original) {
            this.slot = slot;
            this.original = original;
        }
    }

    @Override public String name() { return "Binding Vows/-tradevow.sk"; }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        plugin.getCommands().register(this, "trade");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        restoreTask = Bukkit.getScheduler().runTaskTimer(plugin, this::restoreExpired, 100L, 100L);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        if (restoreTask != null) restoreTask.cancel();
        restoreTask = null;
        for (UUID id : List.copyOf(SESSIONS.keySet())) cancelSession(id);
        cooldowns.clear();
        attempts.clear();
        plugin = null;
    }

    static int cooldownSeconds(int energy) {
        return Math.max(30, (10 - energy) * 30);
    }

    static int riskPercent(int recentAttempts) {
        return (int) Math.min(100L, Math.max(0L, (long) recentAttempts) * 5L);
    }

    private static boolean hasVow(Player player) {
        return "trade".equalsIgnoreCase(Vars.getString("vow::of::" + player.getUniqueId(), ""));
    }

    private static String brokenKey(UUID id) { return "vow::trade::brokenUntil::" + id; }
    private static String tradingKey(UUID id) { return "-trading::" + id; }

    private static int gemSlot(Player player) {
        if (Bliss.isGem(player.getInventory().getItemInOffHand())) return 40;
        for (int i = 0; i < 36; i++) {
            if (Bliss.isGem(player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Text.send(sender, "&cOnly players can use this command.");
            return true;
        }
        if (!hasVow(player)) {
            Text.send(player, "&cOnly the Trade Vow can do this.");
            return true;
        }
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        long brokenUntil = Vars.getLong(brokenKey(id), 0L);
        if (brokenUntil > now) {
            long remaining = (brokenUntil - now + 999L) / 1000L;
            player.sendActionBar(Text.mm("&cʏᴏᴜʀ ɢᴇᴍ ɪꜱ ʙʀᴏᴋᴇɴ &7(" + remaining + "s)"));
            player.playSound(player.getLocation(), "block.note_block.bass", 1f, 0.5f);
            return true;
        }
        if (SESSIONS.containsKey(id) || Vars.isTempSet(tradingKey(id))) return true;
        int slot = gemSlot(player);
        ItemStack gem = slot < 0 ? null : player.getInventory().getItem(slot);
        if (gem == null) {
            player.sendActionBar(Text.mm("&cʏᴏᴜ ᴅᴏɴ'ᴛ ʜᴀᴠᴇ ᴀ ɢᴇᴍ"));
            return true;
        }
        if (BlissGemOps.blissHasRestrictedMythic(player) || !Bliss.isStandardEnergyGem(gem)) {
            Text.send(player, "&cYou need a standard gem and cannot trade while holding a mythic.");
            return true;
        }
        Integer energy = Bliss.getEnergy(gem);
        if (energy == null || !GEMS.contains(Bliss.getGem(gem))) {
            Text.send(player, "&cThis gem's energy or type could not be read; trade cancelled.");
            return true;
        }
        if (now < cooldowns.getOrDefault(id, 0L)) {
            ArrayDeque<Long> recent = attempts.computeIfAbsent(id, ignored -> new ArrayDeque<>());
            while (!recent.isEmpty() && now - recent.peekFirst() >= RISK_WINDOW) recent.removeFirst();
            recent.addLast(now);
            int risk = riskPercent(recent.size());
            player.sendActionBar(Text.mm("&cᴛʀᴀᴅᴇᴅ ᴏɴ ᴄᴏᴏʟᴅᴏᴡɴ &7- &f" + risk + "% &cʙʀᴇᴀᴋ ʀɪꜱᴋ"));
            if (ThreadLocalRandom.current().nextInt(100) < risk) {
                breakTrade(player, now);
                return true;
            }
        }
        cooldowns.put(id, now + cooldownSeconds(energy) * 1000L);
        Session session = new Session(slot, gem.clone());
        SESSIONS.put(id, session);
        Vars.setTemp(tradingKey(id), true);
        tickSession(id, session);
        return true;
    }

    private void breakTrade(Player player, long now) {
        UUID id = player.getUniqueId();
        attempts.remove(id);
        cooldowns.remove(id);
        Vars.set(brokenKey(id), now + BREAK_DURATION);
        player.playSound(player.getLocation(), "item.shield.break", 1f, 0.5f);
        player.playSound(player.getLocation(), "block.glass.break", 1f, 0.6f);
        player.getWorld().spawnParticle(Particle.DUST, player.getEyeLocation(), 30,
                0.5, 0.5, 0.5, 0, new Particle.DustOptions(Color.fromRGB(120, 120, 120), 1.4f));
        player.sendActionBar(Text.mm("&cʏᴏᴜʀ ɢᴇᴍ ʙʀᴏᴋᴇ"));
        Text.send(player, "<##FFD773>🔮 &cYour gem broke while trading. You can't trade for 5 minutes.");
    }

    private void tickSession(UUID id, Session session) {
        if (SESSIONS.get(id) != session) return;
        Player player = Bukkit.getPlayer(id);
        if (player == null || !player.isOnline() || player.isDead() || !hasVow(player)
                || !session.original.equals(player.getInventory().getItem(session.slot))) {
            if (player != null && player.isOnline()) Text.send(player, "&cTrade cancelled because the gem changed or moved.");
            cancelSession(id);
            return;
        }
        if (session.frame < 6) {
            // Do not mutate the real gem during animation. An interruption therefore cannot destroy it.
            player.playSound(player.getLocation(), "block.amethyst_block.break", 2f, 2f);
            session.frame++;
            session.task = Bukkit.getScheduler().runTaskLater(plugin, () -> tickSession(id, session), 10L);
            return;
        }
        String oldGem = Bliss.getGem(session.original);
        Integer energy = Bliss.getEnergy(session.original);
        List<String> options = new ArrayList<>(GEMS);
        options.remove(oldGem);
        List<ItemStack> candidates = new ArrayList<>();
        if (energy != null) {
            for (String gem : options) {
                ItemStack result = Bliss.gemTemplate(gem, Bliss.getTier(session.original), energy);
                if (result != null) candidates.add(result);
            }
        }
        if (candidates.isEmpty()) {
            Text.send(player, "&cGem templates are unavailable; your original gem was kept.");
            cancelSession(id);
            return;
        }
        ItemStack result = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        result.setAmount(session.original.getAmount());
        player.getInventory().setItem(session.slot, result);
        player.playSound(player.getLocation(), "entity.player.levelup", 1f, 1f);
        cancelSession(id);
        Bliss.resetCooldown(player);
    }

    /** Cancel only this feature's active trade, leaving the inventory untouched. */
    public static void cancelSession(UUID id) {
        Session session = SESSIONS.remove(id);
        if (session == null) return;
        if (session.task != null) session.task.cancel();
        Vars.deleteTemp(tradingKey(id));
    }

    private void restoreExpired() {
        long now = System.currentTimeMillis();
        cooldowns.entrySet().removeIf(entry -> entry.getValue() <= now);
        attempts.entrySet().removeIf(entry -> {
            ArrayDeque<Long> recent = entry.getValue();
            while (!recent.isEmpty() && now - recent.peekFirst() >= RISK_WINDOW) recent.removeFirst();
            return recent.isEmpty();
        });
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            long until = Vars.getLong(brokenKey(id), 0L);
            if (until <= 0 || now < until) continue;
            Vars.delete(brokenKey(id));
            player.playSound(player.getLocation(), "block.amethyst_block.resonate", 1f, 1.2f);
            player.sendActionBar(Text.mm("<##7CF2A0>ʏᴏᴜ ᴄᴀɴ ᴛʀᴀᴅᴇ ᴀɢᴀɪɴ"));
        }
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) { cancelSession(event.getPlayer().getUniqueId()); }
    @EventHandler public void onDeath(PlayerDeathEvent event) { cancelSession(event.getEntity().getUniqueId()); }
}
