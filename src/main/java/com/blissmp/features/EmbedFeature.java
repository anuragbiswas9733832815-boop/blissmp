package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.integrations.DiscordWebhook;
import com.blissmp.integrations.DiscordWebhook.Embed;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Bliss;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * Conversion of {@code Main system/embed.sk}: broken-gem death webhook, join
 * state tracking, and the pedestal/upgrade embeds used by
 * {@code Main system/bliss.sk}.
 *
 * <p>The original used a Discord webhook addon ({@code create a new embed:} /
 * {@code create a new webhook message:}); this implementation posts the identical
 * payload natively over HTTP, asynchronously.</p>
 */
public final class EmbedFeature implements Feature {

    private BlissMP plugin;
    private Listener listener;

    @Override
    public String name() {
        return "embed.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        listener = new EmbedListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    private static String webhookUrl() {
        return Vars.getTempString("webhook", "");
    }

    // ------------------------------------------------------------------
    // sendEmbed(p, p2) — broken-gem death notification
    // ------------------------------------------------------------------

    /** Skript: {@code sendEmbed(p, p2)}. */
    public static void sendEmbed(Player p, Entity p2) {
        String attackerName = p2 != null
                ? (p2 instanceof Player attacker ? attacker.getName()
                : p2.getType().name())
                : "";
        Embed embed = DiscordWebhook.embed()
                .title(p.getName() + "'s gem was broken😭")
                .description("`" + p.getName() + " was slain by " + attackerName + "`")
                .color("#cc0b0b")
                .timestamp(true)
                .thumbnail("https://static.wikia.nocookie.net/blisssmp/images/2/29/Mugm.png/revision/latest/scale-to-width-down/350?cb=20230307142110")
                .build();
        DiscordWebhook.sendAsync(webhookUrl(), "@everyone", "SMP Leaks 🥶",
                "https://static.wikia.nocookie.net/blisssmp/images/3/39/Site-community-image/revision/latest?cb=20230524102827",
                embed);
    }

    // ------------------------------------------------------------------
    // pedestaldeactiveEmbed() / pedestalactiveEmbed() / upgradeEmbed(p)
    // ------------------------------------------------------------------

    /** Skript: {@code pedestaldeactiveEmbed()}. */
    public static void pedestalDeactiveEmbed() {
        Embed embed = DiscordWebhook.embed()
                .title("Pedestal has Closed")
                .description("Pedestal has closed and can no longer be used for any rituals")
                .color("#4d4d4d")
                .timestamp(true)
                .thumbnail("https://media.discordapp.net/attachments/1218269569798373427/1531634466219491601/pedistalclosed.png?ex=6a75cac1&is=6a747941&hm=a6846eace196aff238fa7218366812909435715896d954596b4e5a79f4f204cf&=&format=webp&quality=lossless&width=1536&height=864")
                .build();
        DiscordWebhook.sendAsync(webhookUrl(), "@everyone", "SMP Leaks 🥶",
                "https://static.wikia.nocookie.net/blisssmp/images/3/39/Site-community-image/revision/latest?cb=20230524102827",
                embed);
    }

    /** Skript: {@code pedestalactiveEmbed()}. */
    public static void pedestalActiveEmbed() {
        Embed embed = DiscordWebhook.embed()
                .title("Pedestal has Opened")
                .description("Pedestal is now open and can be used for repair and restoration rituals")
                .color("#d6008f")
                .timestamp(true)
                .thumbnail("https://media.discordapp.net/attachments/1218269569798373427/1531634545835905104/pedistalopen.png?ex=6a75cad4&is=6a747954&hm=e9432f7186a50aa39b55d35186cd124843c4bc69ac785b7faa508a53fc727a9e&=&format=webp&quality=lossless&width=512&height=288")
                .build();
        DiscordWebhook.sendAsync(webhookUrl(), "@everyone", "SMP Leaks 🥶",
                "https://static.wikia.nocookie.net/blisssmp/images/3/39/Site-community-image/revision/latest?cb=20230524102827",
                embed);
    }

    /** Skript: {@code upgradeEmbed(p)}. */
    public static void upgradeEmbed(Player p) {
        Embed embed = DiscordWebhook.embed()
                .title(p.getName() + "'s has upgraded their gem to tier 2")
                .description("`" + p.getName() + " used upgrader`")
                .color("#ff0000")
                .timestamp(true)
                .thumbnail("https://static.wikia.nocookie.net/blisssmp/images/f/f8/Upgrader.webp/revision/latest?cb=20231230112313")
                .build();
        DiscordWebhook.sendAsync(webhookUrl(), "Smp notification", "SMP Leaks 🥶",
                "https://static.wikia.nocookie.net/blisssmp/images/3/39/Site-community-image/revision/latest?cb=20230524102827",
                embed);
    }

    // ------------------------------------------------------------------
    // Listeners
    // ------------------------------------------------------------------

    private final class EmbedListener implements Listener {

        /** on death of player → wait 1 second → maybe sendEmbed(victim, attacker). */
        @EventHandler(priority = EventPriority.NORMAL)
        public void onDeath(PlayerDeathEvent event) {
            Player victim = event.getEntity();
            UUID uuid = victim.getUniqueId();
            Entity attacker = victim.getKiller();
            if (attacker == null
                    && victim.getLastDamageCause()
                            instanceof org.bukkit.event.entity.EntityDamageByEntityEvent byEntity) {
                attacker = byEntity.getDamager();
            }
            final Entity deathAttacker = attacker;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!victim.isOnline()) {
                    return;
                }
                boolean brokenGem = false;
                for (ItemStack item : victim.getInventory().getContents()) {
                    if (item != null && Bliss.isGem(item)) {
                        Integer energy = Bliss.getEnergy(item);
                        if (energy != null && energy == 0) {
                            brokenGem = true;
                            break;
                        }
                    }
                }
                if (!brokenGem) {
                    return;
                }
                if (!Vars.isSet("send::" + uuid)) {
                    sendEmbed(victim, deathAttacker);
                }
                Vars.set("send::" + uuid, true);
            }, 20L);
        }

        /** on join → reset/keep the {send::uuid} gate based on current gem energy. */
        @EventHandler(priority = EventPriority.NORMAL)
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            UUID uuid = player.getUniqueId();
            // Original: every gem updates the gate — the last gem decides.
            for (ItemStack item : player.getInventory().getContents()) {
                if (item != null && Bliss.isGem(item)) {
                    Integer energy = Bliss.getEnergy(item);
                    if (energy != null && energy > 0) {
                        Vars.delete("send::" + uuid);
                    } else {
                        Vars.set("send::" + uuid, true);
                    }
                }
            }
        }
    }
}
