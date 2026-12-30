package com.blissmp.features;

import com.blissmp.BlissMP;
import com.blissmp.Feature;
import com.blissmp.managers.Vars;
import com.blissmp.utils.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.server.ServerListPingEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;

/**
 * Conversion of {@code options.sk}.
 *
 * <ul>
 *   <li>{@code on load} — initialises every global option variable.</li>
 *   <li>{@code on server list ping} — optional custom MOTD (two gradient lines).</li>
 *   <li>{@code on craft} / {@code on crafter craft} — mace crafting restriction.</li>
 *   <li>{@code on damage} — normal-villager protection with named-NPC exemptions,
 *       plus re-assertion of the merged/energy/vows option defaults exactly as the
 *       original script did on every damage event.</li>
 * </ul>
 */
public final class OptionsFeature implements Feature {

    private BlissMP plugin;
    private Listener listener;

    @Override
    public String name() {
        return "options.sk";
    }

    @Override
    public void enable(BlissMP plugin) {
        this.plugin = plugin;
        setLoadOptions();
        listener = new OptionsListener();
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void disable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
    }

    /** Values from the script's {@code on load} block. */
    private void setLoadOptions() {
        Vars.setTemp("-Options::MultipleGems", true);
        Vars.setTemp("-speed::dolphingrace", true);
        Vars.setTemp("-strength::bountyhunter::itemtagtrack", true);
        Vars.setTemp("-strength::bloodthorns", true);
        Vars.setTemp("-fire::shower", true);
        Vars.setTemp("-Options::FluxGroundForNonPlayers", true);
        Vars.setTemp("-Gold::Effects::INV", false);
        Vars.setTemp("-Options::FluxGroundDamage", true);
        Vars.setTemp("-webhook", plugin.getConfigManager()
                .getString("webhook", "Your Discord Webhook Url"));
        Vars.setTemp("-mace::crafting", false);
        Vars.setTemp("-mace::gui", false);
        Vars.setTemp("-dragon::egggui", false);
        Vars.setTemp("-protect::normal::villager", false);
        Vars.setTemp("-prog::enchant::limits",
                com.blissmp.managers.ProgressionConfig.rules().enchantLimits());
        // Plain (persistent) option — the only non-temporary variable in this file.
        if (!Vars.isSet("BlissMotd")) {
            Vars.set("BlissMotd", false);
        }
        setDamageScopeOptions();
        syncGoldGemHarvestOptions(plugin);
    }

    /** Re-syncs config.yml-backed temporary options after a live reload. */
    public static void syncConfigOptions(BlissMP plugin) {
        if (plugin == null || plugin.getConfigManager() == null) {
            return;
        }
        Vars.setTemp("-webhook", plugin.getConfigManager()
                .getString("webhook", "Your Discord Webhook Url"));
        Vars.setTemp("-prog::enchant::limits",
                com.blissmp.managers.ProgressionConfig.rules().enchantLimits());
        syncGoldGemHarvestOptions(plugin);
        // Clear any stale variables.db option overrides for gold-gem settings so
        // manual edits in config.yml take effect immediately on /bliss reload.
        for (String optId : new String[]{
                "goldremove", "goldcopykill", "goldcopyenergy",
                "goldreturn", "goldlock", "goldresetdeath"}) {
            Vars.delete("bliss::cfg::opt::" + optId);
        }
    }

    /** Loads all {@code gold-gem.harvest.*} flags from {@code config.yml} into runtime vars. */
    public static void syncGoldGemHarvestOptions(BlissMP plugin) {
        if (plugin == null || plugin.getConfigManager() == null) {
            return;
        }
        var cfg = plugin.getConfigManager();
        Vars.setTemp("-Options::GoldGem::RemoveVictimGem",
                cfg.getBool("gold-gem.harvest.remove-victim-gem", false));
        Vars.setTemp("-Options::GoldGem::KillVictimInCopyMode",
                cfg.getBool("gold-gem.harvest.kill-victim-in-copy-mode", false));
        Vars.setTemp("-Options::GoldGem::DrainVictimEnergyInCopyMode",
                cfg.getBool("gold-gem.harvest.drain-victim-energy-in-copy-mode", false));
        Vars.setTemp("-Options::GoldGem::ReturnGemOnHarvesterDeath",
                cfg.getBool("gold-gem.harvest.return-gem-on-harvester-death", true));
        Vars.setTemp("-Options::GoldGem::LockVictimGem",
                cfg.getBool("gold-gem.harvest.lock-victim-gem", false));
        Vars.setTemp("-Options::GoldGem::ResetGoldGemOnDeath",
                cfg.getBool("gold-gem.harvest.reset-gold-gem-on-death", true));
        Vars.setTemp("-Options::GoldGem::AllowHarvestVowGem",
                cfg.getBool("gold-gem.harvest.allow-harvest-vow-gem", false));
        Vars.setTemp("-Options::GoldGem::BroadcastHarvest",
                cfg.getBool("gold-gem.harvest.broadcast-harvest", true));
    }

    /**
     * Option defaults that the original script re-asserted inside {@code on damage}.
     * Kept once on enable to preserve runtime behaviour while allowing live overrides.
     */
    static void setDamageScopeOptions() {
        Vars.setTemp("-Options::Merged::UsePlayerEnergy", true);
        Vars.setTemp("-Options::Merged::Energy", 5);
        Vars.setTemp("-Options::Merged::CanBreak", false);
        Vars.setTemp("-Options::Merged::Reach", 5);
        Vars.setTemp("-Options::Fireball::Trail", true);
        Vars.setTemp("-Options::Fireball::ExplosionFX", true);
        Vars.setTemp("-Options::Fireball::BreakBlocks", true);
        Vars.setTemp("-Vows::trade::enabled", true);
        Vars.setTemp("-Vows::trade::range", 10);
        Vars.setTemp("-Vows::trade::ritual", 4);
        Vars.setTemp("-Vows::trade::timeout", 30);
        Vars.setTemp("-Vows::trade::announce", false);
        Vars.setTemp("-Vows::link::enabled", true);
        Vars.setTemp("-Vows::link::range", 0);
        Vars.setTemp("-Vows::link::effects", true);
        Vars.setTemp("-Vows::link::shareddeath", true);
        Vars.setTemp("-Vows::hotbar::enabled", true);
        Vars.setTemp("-Vows::hotbar::range", 0);
        Vars.setTemp("-Vows::prophet::limit", 1);
    }

    private final class OptionsListener implements Listener {

        @EventHandler
        public void onServerListPing(ServerListPingEvent event) {
            if (!Vars.getBool("BlissMotd", false)) {
                return;
            }
            if (plugin.getConfig().getBoolean("progression.motd.enabled", false)) {
                int phase = ProgressionMotd.phase(i -> Vars.getBool("Prog" + i, false));
                String key = phase == 0 ? "starting" : "phase-" + phase;
                String header = plugin.getMessages().message("motd.progression.header",
                        "<gray>BlissMP</gray> <dark_gray>|</dark_gray> ");
                String label = plugin.getMessages().message("motd.progression." + key + ".label",
                        ProgressionMotd.defaultLabel(phase));
                String detail = plugin.getMessages().message("motd.progression." + key + ".detail",
                        ProgressionMotd.defaultDetail(phase));
                event.motd(MiniMessage.miniMessage().deserialize(header + label + "\n" + detail));
                return;
            }
            String line1 = plugin.getMessages().message("motd.line-1",
                    "<gradient:#E43A96:#FF81C5>ʙʟɪѕѕ ѕᴍ</gradient>"
                            + "<gradient:#FF81C5:#FFFFFF>ᴘ →</gradient>"
                            + "<gradient:#FFFFFF:#FF93E2> </gradient>"
                            + "<gradient:#FF93E2:#FF93E2>ᴄʜᴀᴘᴛᴇʀ 3</gradient>");
            String line2 = plugin.getMessages().message("motd.line-2",
                    "<gradient:#64F5E3:#8EC6F3>ʀᴇɴʏᴏᴡʜɪ</gradient>"
                            + "<gradient:#8EC6F3:#C9E4DE>ʟᴇ ʏᴏᴜ ᴄᴀɴ</gradient>");
            Component motd = MiniMessage.miniMessage().deserialize(
                    line1 + " \n" + line2);
            event.motd(motd);
        }

        @EventHandler
        public void onCraft(CraftItemEvent event) {
            ItemStack result = event.getRecipe().getResult();
            if (result.getType() != Material.MACE) {
                return;
            }
            if (Vars.getTempBool("-mace::crafting", false)) {
                return;
            }
            event.setCancelled(true);
            if (event.getWhoClicked() instanceof org.bukkit.entity.Player player) {
                Text.send(player, plugin.getMessages().message("crafting.mace-blocked",
                        "<##FF686F>❌ <##C7C7C7>You cannot craft this item!"));
            }
        }

        @EventHandler
        public void onCrafterCraft(CrafterCraftEvent event) {
            Recipe recipe = event.getRecipe();
            if (recipe == null || recipe.getResult().getType() != Material.MACE) {
                return;
            }
            if (!Vars.getTempBool("-mace::crafting", false)) {
                event.setCancelled(true);
            }
        }

        @EventHandler
        public void onDamage(EntityDamageEvent event) {
            // Damage-scope defaults are initialized once on enable in setLoadOptions()
            // so runtime admin config changes are preserved instead of overwritten per hit.

            if (!(event.getEntity() instanceof Villager villager)) {
                return;
            }
            if (!Vars.getTempBool("-protect::normal::villager", false)) {
                return;
            }
            String name = entityName(villager);
            if (name.contains("DukeDennis") || name.contains("DarrenWatkins")
                    || name.contains("KaiCenat")) {
                return;
            }
            event.setCancelled(true);
        }
    }

    /** Exposed for other features that read these option flags. */
    public static boolean maceCraftingAllowed() {
        return Vars.getTempBool("-mace::crafting", false);
    }

    public static boolean villagerProtection() {
        return Vars.getTempBool("-protect::normal::villager", false);
    }

    /** Entity name helper shared with other converted files. */
    public static String entityName(Entity entity) {
        if (entity.customName() != null) {
            return net.kyori.adventure.text.serializer.legacy
                    .LegacyComponentSerializer.legacySection()
                    .serialize(entity.customName());
        }
        return entity.getType().name();
    }
}
